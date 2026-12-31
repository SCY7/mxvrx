package com.mxvrx.player.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import kotlin.math.abs

enum class WatchPartyAction {
    PLAY, PAUSE, SEEK, SPEED, HEARTBEAT
}

data class WatchPartyPayload(
    val senderId: String,
    val nickname: String,
    val action: WatchPartyAction,
    val positionMs: Long,
    val isPlaying: Boolean,
    val playbackSpeed: Float,
    val sentAtEpochMs: Long
)

data class WatchPartyMember(
    val senderId: String,
    val nickname: String,
    val isHost: Boolean,
    val online: Boolean
)

enum class WatchPartyConnectionState {
    IDLE, CONNECTING, CONNECTED, RECONNECTING, ERROR
}

data class WatchPartyUiState(
    val active: Boolean = false,
    val connection: WatchPartyConnectionState = WatchPartyConnectionState.IDLE,
    val roomCode: String = "",
    val isHost: Boolean = false,
    val sharedControl: Boolean = false,
    val nickname: String = "",
    val members: List<WatchPartyMember> = emptyList(),
    val errorMessage: String? = null
) {
    val memberCount: Int get() = members.count { it.online }.coerceAtLeast(if (active) 1 else 0)
}

sealed interface DriftCorrection {
    data object None : DriftCorrection
    data class SpeedNudge(val temporarySpeed: Float) : DriftCorrection
    data class DirectSeek(val targetPosMs: Long) : DriftCorrection
}

/**
 * Pure Kotlin Watch Party sync math (100% JVM unit-testable):
 * room codes, JSON payload serialization, latency compensation & tiered drift correction.
 */
object WatchPartySyncMath {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val rng = SecureRandom()

    fun generateRoomCode(length: Int = 6): String = buildString(length) {
        repeat(length) {
            append(CODE_ALPHABET[rng.nextInt(CODE_ALPHABET.length)])
        }
    }

    fun normalizeRoomCode(raw: String): String =
        raw.trim().uppercase().filter { it.isLetterOrDigit() }.take(6)

    fun encodePayload(p: WatchPartyPayload): String = JSONObject().apply {
        put("senderId", p.senderId)
        put("nickname", p.nickname)
        put("action", p.action.name)
        put("positionMs", p.positionMs)
        put("isPlaying", p.isPlaying)
        put("playbackSpeed", p.playbackSpeed.toDouble())
        put("sentAtEpochMs", p.sentAtEpochMs)
    }.toString()

    fun decodePayload(json: String): WatchPartyPayload? = runCatching {
        val o = JSONObject(json)
        WatchPartyPayload(
            senderId = o.getString("senderId"),
            nickname = o.optString("nickname", "Guest"),
            action = WatchPartyAction.valueOf(o.getString("action")),
            positionMs = o.optLong("positionMs", 0L).coerceAtLeast(0L),
            isPlaying = o.optBoolean("isPlaying", false),
            playbackSpeed = o.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.25f, 4.0f),
            sentAtEpochMs = o.optLong("sentAtEpochMs", System.currentTimeMillis())
        )
    }.getOrNull()

    /**
     * Latency compensation:
     *   `targetPos = positionMs + (now - sentAtEpochMs) * speed` when playing.
     */
    fun computeTargetPositionMs(
        positionMs: Long,
        isPlaying: Boolean,
        playbackSpeed: Float,
        sentAtEpochMs: Long,
        nowEpochMs: Long
    ): Long {
        if (!isPlaying) return positionMs.coerceAtLeast(0L)
        val transitMs = (nowEpochMs - sentAtEpochMs).coerceIn(0L, 10_000L)
        return (positionMs + (transitMs * playbackSpeed).toLong()).coerceAtLeast(0L)
    }

    /**
     * Tiered drift correction:
     * - `< 250ms` -> None (avoid micro-stutters)
     * - `250ms..1500ms` -> Subtle temporary speed nudge (`1.05x` / `0.95x`)
     * - `> 1500ms` or explicit `SEEK` -> Immediate direct seek
     */
    fun decideDriftCorrection(
        currentPosMs: Long,
        targetPosMs: Long,
        baseSpeed: Float,
        explicitSeek: Boolean
    ): DriftCorrection {
        if (explicitSeek) return DriftCorrection.DirectSeek(targetPosMs)
        val driftMs = targetPosMs - currentPosMs
        val absDrift = abs(driftMs)
        return when {
            absDrift < 250L -> DriftCorrection.None
            absDrift <= 1_500L -> {
                val factor = if (driftMs > 0L) 1.05f else 0.95f
                DriftCorrection.SpeedNudge((baseSpeed * factor).coerceIn(0.25f, 4.0f))
            }
            else -> DriftCorrection.DirectSeek(targetPosMs)
        }
    }
}

/**
 * Serverless Watch Party Phase 1 engine using encrypted async MQTT over TLS
 * (`ssl://broker.emqx.io:8883`), LWT presence tracking, 4-second host heartbeat,
 * self-echo suppression, and tiered drift correction.
 */
class WatchPartyManager(
    private val onRemoteSync: (WatchPartyPayload, targetPosMs: Long, correction: DriftCorrection) -> Unit,
    private val currentPlaybackState: () -> Triple<Long, Boolean, Float> // (posMs, isPlaying, speed)
) {
    private val brokerUrl = "ssl://broker.emqx.io:8883"
    private val mySenderId = UUID.randomUUID().toString().take(12)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var client: MqttAsyncClient? = null
    private var heartbeatJob: Job? = null
    @Volatile
    private var lastRemoteApplyEpochMs = 0L

    private val memberMap = linkedMapOf<String, WatchPartyMember>()

    private val _state = MutableStateFlow(WatchPartyUiState())
    val state: StateFlow<WatchPartyUiState> = _state.asStateFlow()

    val isActive: Boolean get() = _state.value.active
    val isApplyingRemote: Boolean get() = (System.currentTimeMillis() - lastRemoteApplyEpochMs) < 350L

    private fun syncTopic(room: String) = "mxg/watchparty/$room/sync"
    private fun presencePrefix(room: String) = "mxg/watchparty/$room/presence"
    private fun myPresenceTopic(room: String) = "${presencePrefix(room)}/$mySenderId"

    fun hostRoom(nickname: String, sharedControl: Boolean) {
        val code = WatchPartySyncMath.generateRoomCode()
        connectAndJoin(code, isHost = true, nickname = nickname.ifBlank { "Host" }, sharedControl = sharedControl)
    }

    fun joinRoom(rawCode: String, nickname: String) {
        val code = WatchPartySyncMath.normalizeRoomCode(rawCode)
        if (code.length < 4) {
            _state.value = _state.value.copy(
                connection = WatchPartyConnectionState.ERROR,
                errorMessage = "Enter a valid 6-character room code"
            )
            return
        }
        connectAndJoin(code, isHost = false, nickname = nickname.ifBlank { "Guest" }, sharedControl = false)
    }

    fun setSharedControl(enabled: Boolean) {
        if (!_state.value.isHost) return
        _state.value = _state.value.copy(sharedControl = enabled)
    }

    private fun connectAndJoin(room: String, isHost: Boolean, nickname: String, sharedControl: Boolean) {
        leaveRoom()
        synchronized(memberMap) {
            memberMap.clear()
            memberMap[mySenderId] = WatchPartyMember(mySenderId, nickname, isHost, online = true)
        }
        _state.value = WatchPartyUiState(
            active = true,
            connection = WatchPartyConnectionState.CONNECTING,
            roomCode = room,
            isHost = isHost,
            sharedControl = sharedControl,
            nickname = nickname,
            members = listOf(WatchPartyMember(mySenderId, nickname, isHost, online = true)),
            errorMessage = null
        )

        scope.launch {
            runCatching {
                val clientId = "mxg_${mySenderId}_${System.currentTimeMillis() % 10000}"
                val mqtt = MqttAsyncClient(brokerUrl, clientId, MemoryPersistence())
                client = mqtt

                mqtt.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        _state.value = _state.value.copy(
                            connection = WatchPartyConnectionState.CONNECTED,
                            errorMessage = null
                        )
                        subscribeAndAnnounce(mqtt, room, nickname, isHost)
                    }

                    override fun connectionLost(cause: Throwable?) {
                        if (_state.value.active) {
                            _state.value = _state.value.copy(
                                connection = WatchPartyConnectionState.RECONNECTING
                            )
                        }
                    }

                    override fun messageArrived(topic: String, message: MqttMessage) {
                        val text = String(message.payload, Charsets.UTF_8)
                        when {
                            topic == syncTopic(room) -> handleIncomingSync(text)
                            topic.startsWith(presencePrefix(room)) -> handleIncomingPresence(text)
                        }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                val lwtJson = JSONObject().apply {
                    put("senderId", mySenderId)
                    put("nickname", nickname)
                    put("isHost", isHost)
                    put("online", false)
                }.toString().toByteArray(Charsets.UTF_8)

                val opts = MqttConnectOptions().apply {
                    isAutomaticReconnect = true
                    isCleanSession = true
                    connectionTimeout = 10
                    keepAliveInterval = 20
                    setWill(myPresenceTopic(room), lwtJson, 1, true)
                }

                mqtt.connect(opts, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        if (client === mqtt && isHost) startHostHeartbeat(room)
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        _state.value = _state.value.copy(
                            connection = WatchPartyConnectionState.ERROR,
                            errorMessage = exception?.message ?: "Could not connect to Watch Party broker"
                        )
                    }
                })
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    connection = WatchPartyConnectionState.ERROR,
                    errorMessage = err.message ?: "MQTT init failed"
                )
            }
        }
    }

    private fun subscribeAndAnnounce(mqtt: MqttAsyncClient, room: String, nickname: String, isHost: Boolean) {
        runCatching {
            mqtt.subscribe(syncTopic(room), 1)
            mqtt.subscribe("${presencePrefix(room)}/+", 1)
            val onlineJson = JSONObject().apply {
                put("senderId", mySenderId)
                put("nickname", nickname)
                put("isHost", isHost)
                put("online", true)
            }.toString()
            mqtt.publish(myPresenceTopic(room), MqttMessage(onlineJson.toByteArray(Charsets.UTF_8)).apply {
                qos = 1
                isRetained = true
            })
        }
    }

    private fun startHostHeartbeat(room: String) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && _state.value.active && _state.value.isHost) {
                delay(4_000L)
                if (!isActive || !_state.value.active || !_state.value.isHost) break
                val (pos, playing, speed) = withContext(Dispatchers.Main.immediate) {
                    currentPlaybackState()
                }
                if (playing) {
                    publishSync(WatchPartyAction.HEARTBEAT, pos, true, speed, force = true)
                }
            }
        }
    }

    fun publishLocalAction(action: WatchPartyAction, positionMs: Long, isPlaying: Boolean, speed: Float) {
        val st = _state.value
        if (!st.active || isApplyingRemote) return
        if (!st.isHost && !st.sharedControl && action != WatchPartyAction.HEARTBEAT) return
        publishSync(action, positionMs, isPlaying, speed, force = false)
    }

    fun requestResync() {
        val st = _state.value
        if (!st.active) return
        scope.launch {
            val (pos, playing, speed) = withContext(Dispatchers.Main.immediate) {
                currentPlaybackState()
            }
            publishSync(WatchPartyAction.SEEK, pos, playing, speed, force = true)
        }
    }

    private fun publishSync(
        action: WatchPartyAction,
        positionMs: Long,
        isPlaying: Boolean,
        speed: Float,
        force: Boolean
    ) {
        val st = _state.value
        val mqtt = client ?: return
        if (!st.active || !mqtt.isConnected) return
        if (!force && isApplyingRemote) return

        val payload = WatchPartyPayload(
            senderId = mySenderId,
            nickname = st.nickname,
            action = action,
            positionMs = positionMs.coerceAtLeast(0L),
            isPlaying = isPlaying,
            playbackSpeed = speed.coerceIn(0.25f, 4.0f),
            sentAtEpochMs = System.currentTimeMillis()
        )
        scope.launch {
            runCatching {
                val bytes = WatchPartySyncMath.encodePayload(payload).toByteArray(Charsets.UTF_8)
                if (client === mqtt && mqtt.isConnected) {
                    mqtt.publish(syncTopic(st.roomCode), MqttMessage(bytes).apply { qos = 1 })
                }
            }
        }
    }

    private fun handleIncomingSync(raw: String) {
        val payload = WatchPartySyncMath.decodePayload(raw) ?: return
        if (payload.senderId == mySenderId) return // Ignore self-echo!

        scope.launch(Dispatchers.Main.immediate) {
            if (!_state.value.active) return@launch
            val (curPos, _, curSpeed) = currentPlaybackState()
            val targetPos = WatchPartySyncMath.computeTargetPositionMs(
                positionMs = payload.positionMs,
                isPlaying = payload.isPlaying,
                playbackSpeed = payload.playbackSpeed,
                sentAtEpochMs = payload.sentAtEpochMs,
                nowEpochMs = System.currentTimeMillis()
            )
            val correction = WatchPartySyncMath.decideDriftCorrection(
                currentPosMs = curPos,
                targetPosMs = targetPos,
                baseSpeed = if (payload.playbackSpeed > 0f) payload.playbackSpeed else curSpeed,
                explicitSeek = payload.action == WatchPartyAction.SEEK
            )
            lastRemoteApplyEpochMs = System.currentTimeMillis()
            onRemoteSync(payload, targetPos, correction)
        }
    }

    private fun handleIncomingPresence(raw: String) {
        runCatching {
            val o = JSONObject(raw)
            val id = o.getString("senderId")
            val member = WatchPartyMember(
                senderId = id,
                nickname = o.optString("nickname", "Guest"),
                isHost = o.optBoolean("isHost", false),
                online = o.optBoolean("online", false)
            )
            synchronized(memberMap) {
                if (member.online) {
                    memberMap[id] = member
                } else {
                    memberMap.remove(id)
                }
                _state.value = _state.value.copy(members = memberMap.values.toList())
            }
        }
    }

    fun leaveRoom() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        val oldRoom = _state.value.roomCode
        val oldNick = _state.value.nickname
        val oldHost = _state.value.isHost
        val mqtt = client
        client = null

        if (mqtt != null && oldRoom.isNotBlank()) {
            scope.launch {
                runCatching {
                    if (mqtt.isConnected) {
                        val offJson = JSONObject().apply {
                            put("senderId", mySenderId)
                            put("nickname", oldNick)
                            put("isHost", oldHost)
                            put("online", false)
                        }.toString().toByteArray(Charsets.UTF_8)
                        mqtt.publish(myPresenceTopic(oldRoom), MqttMessage(offJson).apply {
                            qos = 1
                            isRetained = true
                        })
                        mqtt.disconnect(500L)
                    }
                    mqtt.close()
                }
            }
        }
        synchronized(memberMap) { memberMap.clear() }
        _state.value = WatchPartyUiState()
    }

    fun release() {
        leaveRoom()
    }
}
