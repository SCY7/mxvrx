package com.mxvrx.player.core

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Media3 AudioProcessor forwarding live interleaved PCM16 audio frames through our Rust
 * 10-band biquad EQ, Night Mode compressor, stereo balance, and 200% boost soft-knee limiter.
 *
 * Each ExoPlayer owns its own instance (sharing only [bypassFlag]) so decoder switches never
 * race on BaseAudioProcessor internal ByteBuffers. Non-PCM16 encodings gracefully pass through
 * via AudioFormat.NOT_SET.
 */
@UnstableApi
class RustDspAudioProcessor(
    private val bypassFlag: AtomicBoolean = AtomicBoolean(true),
    private val dspInvoker: (ShortArray, Int) -> Unit = MxvRxNative::processPcm16,
    private val onConfigureCallback: (sampleRate: Int, channels: Int) -> Unit = MxvRxNative::configureAudioDsp,
    private val isBackendReady: () -> Boolean = { MxvRxNative.isLoaded }
) : BaseAudioProcessor() {

    private var scratch = ShortArray(4096)

    var isBypassed: Boolean
        get() = bypassFlag.get()
        set(value) {
            bypassFlag.set(value)
        }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            return AudioFormat.NOT_SET
        }
        runCatching { onConfigureCallback(inputAudioFormat.sampleRate, inputAudioFormat.channelCount) }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (bypassFlag.get() || remaining < 2 || !isBackendReady()) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sampleCount = remaining / 2
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        out.order(ByteOrder.LITTLE_ENDIAN)

        if (scratch.size < sampleCount) {
            scratch = ShortArray(sampleCount)
        }
        val pos = inputBuffer.position()
        for (i in 0 until sampleCount) {
            scratch[i] = inputBuffer.getShort(pos + i * 2)
        }
        runCatching { dspInvoker(scratch, sampleCount) }
        for (i in 0 until sampleCount) {
            out.putShort(scratch[i])
        }
        inputBuffer.position(pos + sampleCount * 2)
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }

    override fun onReset() {
        scratch = ShortArray(4096)
    }
}
