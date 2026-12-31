package com.mxvrx.player.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.mxvrx.player.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight foreground media service enabling true Background Playback for MXG
 * with rich lock-screen / shade MediaStyle notification controls (Play/Pause, -10s, +10s, Stop).
 */
class MxgMediaService : Service() {

    private var mediaSession: MediaSessionCompat? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        mediaSession = MediaSessionCompat(this, "MXGMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    activeCallbacks?.onTogglePlayPause(true)
                }

                override fun onPause() {
                    activeCallbacks?.onTogglePlayPause(false)
                }

                override fun onRewind() {
                    activeCallbacks?.onSeekDelta(-10_000L)
                }

                override fun onFastForward() {
                    activeCallbacks?.onSeekDelta(10_000L)
                }

                override fun onStop() {
                    activeCallbacks?.onStopBackground()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                val shouldPlay = !_isPlayingFlow.value
                activeCallbacks?.onTogglePlayPause(shouldPlay)
                _isPlayingFlow.value = shouldPlay
            }
            ACTION_REWIND -> activeCallbacks?.onSeekDelta(-10_000L)
            ACTION_FORWARD -> activeCallbacks?.onSeekDelta(10_000L)
            ACTION_STOP -> {
                activeCallbacks?.onStopBackground()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: _activeTitle.value
                val playing = intent.getBooleanExtra(EXTRA_PLAYING, _isPlayingFlow.value)
                _activeTitle.value = title
                _isPlayingFlow.value = playing
            }
        }
        val notif = buildNotification(_activeTitle.value, _isPlayingFlow.value)
        runCatching { startForeground(NOTIFICATION_ID, notif) }
        return START_STICKY
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPi(action: String, code: Int): PendingIntent {
            val i = Intent(this, MxgMediaService::class.java).setAction(action)
            return PendingIntent.getService(
                this,
                code,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        mediaSession?.let { session ->
            val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
            session.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_PLAY_PAUSE or
                            PlaybackStateCompat.ACTION_REWIND or
                            PlaybackStateCompat.ACTION_FAST_FORWARD or
                            PlaybackStateCompat.ACTION_STOP
                    )
                    .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f)
                    .build()
            )
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title.ifBlank { "MXG Playback" })
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "MXG")
                    .build()
            )
        }

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title.ifBlank { "MXG Playback" })
            .setContentText(if (isPlaying) "Playing in background" else "Paused")
            .setContentIntent(contentPi)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "-10s", actionPi(ACTION_REWIND, 1))
            .addAction(playPauseIcon, playPauseLabel, actionPi(ACTION_PLAY_PAUSE, 2))
            .addAction(android.R.drawable.ic_media_ff, "+10s", actionPi(ACTION_FORWARD, 3))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", actionPi(ACTION_STOP, 4))
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    interface Callbacks {
        fun onTogglePlayPause(play: Boolean)
        fun onSeekDelta(deltaMs: Long)
        fun onStopBackground()
    }

    companion object {
        private const val CHANNEL_ID = "mxg_background_playback"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_UPDATE = "com.mxvrx.player.action.UPDATE"
        private const val ACTION_PLAY_PAUSE = "com.mxvrx.player.action.PLAY_PAUSE"
        private const val ACTION_REWIND = "com.mxvrx.player.action.REWIND"
        private const val ACTION_FORWARD = "com.mxvrx.player.action.FORWARD"
        private const val ACTION_STOP = "com.mxvrx.player.action.STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PLAYING = "playing"

        @Volatile
        var activeCallbacks: Callbacks? = null

        private val _isPlayingFlow = MutableStateFlow(false)
        val isPlayingFlow: StateFlow<Boolean> = _isPlayingFlow.asStateFlow()

        private val _activeTitle = MutableStateFlow("")
        val activeTitle: StateFlow<String> = _activeTitle.asStateFlow()

        fun startOrUpdate(context: Context, title: String, isPlaying: Boolean) {
            _activeTitle.value = title
            _isPlayingFlow.value = isPlaying
            runCatching {
                val i = Intent(context, MxgMediaService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_PLAYING, isPlaying)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, i)
                } else {
                    context.startService(i)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MxgMediaService::class.java))
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val ch = NotificationChannel(
                        CHANNEL_ID,
                        "MXG Background Playback",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Media controls while video plays in the background"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(ch)
                }
            }
        }
    }
}
