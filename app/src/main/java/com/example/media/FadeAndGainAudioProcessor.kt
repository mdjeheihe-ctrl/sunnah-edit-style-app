package com.example.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Real-time PCM AudioProcessor applying gain, smooth fade-in/fade-out envelopes,
 * and optional ambient damping reverb for voiceover and background music tracks.
 */
@OptIn(UnstableApi::class)
class FadeAndGainAudioProcessor(
    @Volatile var gain: Float = 1.0f,
    @Volatile var fadeInMs: Long = 0L,
    @Volatile var fadeOutMs: Long = 0L,
    @Volatile var totalDurationMs: Long = 0L,
    @Volatile var reverbWet: Float = 0.0f
) : BaseAudioProcessor() {

    private var sampleRate: Int = 44_100
    private var channelCount: Int = 2
    private var processedFrames: Long = 0L
    private var totalFrames: Long = 0L
    private var fadeInFrames: Long = 0L
    private var fadeOutFrames: Long = 0L

    private var delayBuffers: Array<FloatArray> = emptyArray()
    private var delayIndices: IntArray = IntArray(0)
    private var lowPassState: Float = 0f

    private val tapDelaysMs = intArrayOf(29, 43, 61, 89)
    private val tapFeedbacks = floatArrayOf(0.54f, 0.48f, 0.42f, 0.36f)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        processedFrames = 0L
        totalFrames = if (totalDurationMs > 0L) (totalDurationMs * sampleRate) / 1000L else 0L
        fadeInFrames = (fadeInMs.coerceAtLeast(0L) * sampleRate) / 1000L
        fadeOutFrames = (fadeOutMs.coerceAtLeast(0L) * sampleRate) / 1000L

        delayBuffers = Array(tapDelaysMs.size) { tapIdx ->
            val len = ((sampleRate * tapDelaysMs[tapIdx]) / 1000) * channelCount
            FloatArray(len.coerceAtLeast(channelCount))
        }
        delayIndices = IntArray(tapDelaysMs.size)
        lowPassState = 0f
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val inSlice = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)

        val currentGain = gain.coerceIn(0f, 1.5f)
        val wet = reverbWet.coerceIn(0f, 0.8f)
        val dry = 1.0f - (wet * 0.35f)
        val useReverb = wet > 0.01f && delayBuffers.isNotEmpty()
        val frameByteSize = channelCount * 2

        while (inSlice.remaining() >= frameByteSize) {
            val env = computeFadeEnvelope(processedFrames, totalFrames, fadeInFrames, fadeOutFrames)
            val effectiveGain = currentGain * env

            for (ch in 0 until channelCount) {
                val rawSample = inSlice.short.toFloat() / 32768f
                val processed = if (useReverb) {
                    var reverbSum = 0f
                    for (t in delayBuffers.indices) {
                        val buf = delayBuffers[t]
                        val idx = delayIndices[t]
                        val delayed = buf[idx]
                        val damped = delayed * 0.82f + lowPassState * 0.18f
                        lowPassState = damped
                        buf[idx] = (rawSample + damped * tapFeedbacks[t]).coerceIn(-1.2f, 1.2f)
                        delayIndices[t] = (idx + 1) % buf.size
                        reverbSum += delayed
                    }
                    val wetSample = reverbSum / delayBuffers.size.toFloat()
                    (rawSample * dry + wetSample * wet) * effectiveGain
                } else {
                    rawSample * effectiveGain
                }
                val clamped = (processed * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                outBuffer.putShort(clamped)
            }
            processedFrames++
        }

        inputBuffer.position(inputBuffer.limit())
        outBuffer.flip()
    }

    override fun onFlush() {
        processedFrames = 0L
        for (buf in delayBuffers) buf.fill(0f)
        delayIndices.fill(0)
        lowPassState = 0f
    }

    override fun onReset() {
        processedFrames = 0L
        delayBuffers = emptyArray()
        delayIndices = IntArray(0)
        lowPassState = 0f
    }

    companion object {
        fun computeFadeEnvelope(
            frameIndex: Long,
            totalFrames: Long,
            fadeInFrames: Long,
            fadeOutFrames: Long
        ): Float {
            var env = 1.0f
            if (fadeInFrames > 0L && frameIndex < fadeInFrames) {
                env = (frameIndex.toFloat() / fadeInFrames.toFloat()).coerceIn(0f, 1f)
            }
            if (fadeOutFrames > 0L && totalFrames > fadeOutFrames) {
                val fadeOutStart = totalFrames - fadeOutFrames
                if (frameIndex >= fadeOutStart) {
                    val rem = (totalFrames - frameIndex).toFloat() / fadeOutFrames.toFloat()
                    env = minOf(env, rem.coerceIn(0f, 1f))
                }
            }
            return env
        }
    }
}
