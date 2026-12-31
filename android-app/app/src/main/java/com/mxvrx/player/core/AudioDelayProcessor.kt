package com.mxvrx.player.core

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong

/**
 * Live PCM16 Audio Delay processor applied right inside Media3's `DefaultAudioSink`
 * without restarting playback.
 *
 * - Positive delay (`> 0 ms`): injects a dynamic silent delay buffer shifting audio later.
 * - Negative delay (`< 0 ms`): smoothly trims queued PCM frames so audio pulls earlier relative to video.
 * - Zero delay (`0 ms`): pure pass-through with zero allocation overhead.
 */
@UnstableApi
class AudioDelayProcessor(
    private val delayMsRef: AtomicLong = AtomicLong(0L)
) : BaseAudioProcessor() {

    private var sampleRate = 48_000
    private var channelCount = 2
    private var bytesPerFrame = 4

    // Dynamic ring buffer holding delayed audio frames (positive delay)
    private var ringBuffer = ByteArray(0)
    private var ringHead = 0
    private var ringSize = 0
    private var activeDelayMs = 0L
    private var pendingDropFrames = 0L

    fun setDelayMs(delayMs: Long) {
        delayMsRef.set(delayMs.coerceIn(-3_000L, 3_000L))
    }

    fun getDelayMs(): Long = delayMsRef.get()

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        bytesPerFrame = channelCount * 2
        // Pre-allocate ring buffer up to 3 seconds max delay (e.g., 48kHz * 2ch * 2B * 3s ≈ 576 KB)
        val maxBytes = (sampleRate * bytesPerFrame * 3L).toInt().coerceAtMost(2 * 1024 * 1024)
        ringBuffer = ByteArray(maxBytes)
        ringHead = 0
        ringSize = 0
        activeDelayMs = 0L
        pendingDropFrames = 0L
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val targetDelayMs = delayMsRef.get().coerceIn(-3_000L, 3_000L)

        // Track live changes to delay without interrupting playback
        if (targetDelayMs != activeDelayMs) {
            val deltaMs = targetDelayMs - activeDelayMs
            if (deltaMs < 0L) {
                // Pulling audio earlier: schedule frame drop across incoming buffers
                pendingDropFrames += ((-deltaMs) * sampleRate) / 1000L
            }
            activeDelayMs = targetDelayMs
        }

        // Pure pass-through when neutral and buffer drained
        if (activeDelayMs == 0L && ringSize == 0 && pendingDropFrames == 0L) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        // Negative delay transition: smoothly consume incoming frames to shift audio earlier
        if (pendingDropFrames > 0L) {
            val availableFrames = (remaining / bytesPerFrame).toLong()
            val toDrop = minOf(availableFrames, pendingDropFrames)
            if (toDrop > 0L) {
                val dropBytes = (toDrop * bytesPerFrame).toInt()
                inputBuffer.position(inputBuffer.position() + dropBytes)
                pendingDropFrames -= toDrop
            }
            val left = inputBuffer.remaining()
            if (left <= 0) return
            if (activeDelayMs <= 0L && ringSize == 0) {
                val out = replaceOutputBuffer(left)
                out.put(inputBuffer)
                out.flip()
                return
            }
        }

        // Positive delay: push incoming bytes through circular delay line
        val targetBytes = if (activeDelayMs > 0L) {
            ((activeDelayMs * sampleRate) / 1000L * bytesPerFrame).toInt()
                .coerceIn(0, ringBuffer.size)
        } else 0

        if (ringBuffer.isEmpty() || (targetBytes == 0 && ringSize == 0)) {
            val left = inputBuffer.remaining()
            if (left > 0) {
                val out = replaceOutputBuffer(left)
                out.put(inputBuffer)
                out.flip()
            }
            return
        }

        val incoming = inputBuffer.remaining()
        val tempIn = ByteArray(incoming)
        inputBuffer.get(tempIn)

        // If increasing delay, prepend silence up to targetBytes difference
        if (ringSize < targetBytes) {
            val needSilence = minOf(targetBytes - ringSize, ringBuffer.size - ringSize)
            val alignedSilence = (needSilence / bytesPerFrame) * bytesPerFrame
            repeat(alignedSilence) {
                writeRingByte(0)
            }
        }

        // Enqueue incoming audio bytes into ring buffer
        val outMax = incoming + maxOf(0, ringSize - targetBytes)
        val out = replaceOutputBuffer(outMax).order(ByteOrder.LITTLE_ENDIAN)

        for (b in tempIn) {
            if (ringSize >= targetBytes && ringSize > 0) {
                out.put(readRingByte())
            }
            if (ringSize < ringBuffer.size) {
                writeRingByte(b)
            } else {
                out.put(b)
            }
        }
        out.flip()
    }

    private fun writeRingByte(b: Byte) {
        val tail = (ringHead + ringSize) % ringBuffer.size
        ringBuffer[tail] = b
        ringSize++
    }

    private fun readRingByte(): Byte {
        val b = ringBuffer[ringHead]
        ringHead = (ringHead + 1) % ringBuffer.size
        ringSize--
        return b
    }

    override fun onFlush() {
        ringHead = 0
        ringSize = 0
        pendingDropFrames = 0L
    }

    override fun onReset() {
        ringBuffer = ByteArray(0)
        ringHead = 0
        ringSize = 0
        activeDelayMs = 0L
        pendingDropFrames = 0L
    }
}
