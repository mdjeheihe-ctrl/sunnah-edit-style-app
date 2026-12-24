package com.example.media

import android.content.Context
import android.net.Uri
import com.example.model.SceneClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class BuiltInSfx(val id: String, val label: String, val durationMs: Long, val description: String) {
    WHOOSH("whoosh", "Whoosh Transition", 550L, "Smooth airy sweep for cuts & slide-ins"),
    POP("pop", "UI Pop", 180L, "Crisp pop accent for callouts & bullets"),
    IMPACT("impact", "Soft Impact Hit", 650L, "Sub bass punch for stat reveals & hooks"),
    CHIME("chime", "Bright Chime", 700L, "Subtle harmonic ping for key takeaways")
}

/**
 * Generates crisp stereo WAV sound effects locally and mixes all Track 7 SFX cues
 * at exact millisecond offsets into a single PCM WAV track for reliable Media3 MP4 export.
 */
object SfxLibrary {

    private const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2

    fun sfxUriFor(sfx: BuiltInSfx): String = "builtin_sfx://${sfx.id}"

    fun parseBuiltInSfx(uri: String?): BuiltInSfx? {
        if (uri == null || !uri.startsWith("builtin_sfx://")) return null
        val id = uri.removePrefix("builtin_sfx://")
        return BuiltInSfx.entries.firstOrNull { it.id == id }
    }

    suspend fun ensureSfxFile(context: Context, sfx: BuiltInSfx): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        val file = File(dir, "sfx_${sfx.id}.wav")
        if (file.exists() && file.length() > 1_000L) return@withContext file
        val samples = synthesizeMonoSamples(sfx)
        writeStereoWav(file, samples, samples)
        file
    }

    /**
     * Mixes built-in Track 7 SFX clips into one stereo WAV track spanning [totalDurationMs].
     * Returns null if there are no active unmuted SFX cues.
     */
    suspend fun buildMixedSfxTrackWav(
        context: Context,
        sfxClips: List<SceneClip>,
        totalDurationMs: Long,
        masterSfxVolume: Float
    ): Uri? = withContext(Dispatchers.IO) {
        val active = sfxClips.filter { !it.muted && it.volume > 0.01 && parseBuiltInSfx(it.assetUri) != null }
        if (active.isEmpty() || masterSfxVolume <= 0.01f) return@withContext null

        val clampedTotalMs = totalDurationMs.coerceIn(1_000L, 600_000L)
        val totalSamples = ((clampedTotalMs * SAMPLE_RATE) / 1000L).toInt()
        val mix = FloatArray(totalSamples)

        val cachedWaveforms = mutableMapOf<BuiltInSfx, FloatArray>()
        for (clip in active) {
            val sfx = parseBuiltInSfx(clip.assetUri) ?: continue
            val wave = cachedWaveforms.getOrPut(sfx) { synthesizeMonoSamples(sfx) }
            val startIdx = ((clip.startMs.coerceAtLeast(0L) * SAMPLE_RATE) / 1000L).toInt()
            val clipGain = (clip.volume.toFloat() * masterSfxVolume).coerceIn(0f, 1.5f)
            for (i in wave.indices) {
                val target = startIdx + i
                if (target >= totalSamples) break
                mix[target] = (mix[target] + wave[i] * clipGain).coerceIn(-1.0f, 1.0f)
            }
        }

        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        val outFile = File(dir, "track7_mix_${System.currentTimeMillis()}.wav")
        // Clean stale mixes
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("track7_mix_") && System.currentTimeMillis() - f.lastModified() > 600_000L) {
                f.delete()
            }
        }
        writeStereoWav(outFile, mix, mix)
        Uri.fromFile(outFile)
    }

    private fun synthesizeMonoSamples(sfx: BuiltInSfx): FloatArray {
        val count = ((sfx.durationMs * SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(100)
        val out = FloatArray(count)
        val rng = Random(42)
        var lp = 0f

        for (i in 0 until count) {
            val u = i.toFloat() / count.toFloat()
            val t = i.toDouble() / SAMPLE_RATE.toDouble()
            val sample = when (sfx) {
                BuiltInSfx.WHOOSH -> {
                    val noise = (rng.nextFloat() * 2f - 1f)
                    val alpha = 0.04f + 0.35f * sin(PI * u).toFloat()
                    lp += alpha * (noise - lp)
                    val env = sin(PI * u).toFloat()
                    lp * env * 0.85f
                }
                BuiltInSfx.POP -> {
                    val freq = 180.0 + (480.0 * exp(-u * 12.0))
                    val env = exp(-u * 10.0).toFloat()
                    sin(2.0 * PI * freq * t).toFloat() * env * 0.72f
                }
                BuiltInSfx.IMPACT -> {
                    val freq = 48.0 + 92.0 * exp(-u * 9.0)
                    val env = exp(-u * 5.2).toFloat()
                    val body = sin(2.0 * PI * freq * t).toFloat()
                    val click = (rng.nextFloat() * 2f - 1f) * exp(-u * 35.0).toFloat() * 0.25f
                    (body * 0.8f + click) * env
                }
                BuiltInSfx.CHIME -> {
                    val env = exp(-u * 4.5).toFloat() * (u * 25f).coerceAtMost(1f)
                    val f1 = sin(2.0 * PI * 880.0 * t).toFloat()
                    val f2 = sin(2.0 * PI * 1318.5 * t).toFloat() * 0.55f
                    (f1 + f2) * env * 0.36f
                }
            }
            out[i] = sample.coerceIn(-1f, 1f)
        }
        return out
    }

    private fun writeStereoWav(file: File, left: FloatArray, right: FloatArray) {
        val totalSamples = minOf(left.size, right.size)
        val dataBytes = totalSamples * CHANNELS * 2
        val byteRate = SAMPLE_RATE * CHANNELS * 2

        BufferedOutputStream(FileOutputStream(file), 16_384).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataBytes)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(CHANNELS.toShort())
                putInt(SAMPLE_RATE)
                putInt(byteRate)
                putShort((CHANNELS * 2).toShort())
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataBytes)
            }
            out.write(header.array())

            val buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until totalSamples) {
                val ls = (left[i] * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()
                val rs = (right[i] * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()
                if (buf.remaining() < 4) {
                    out.write(buf.array(), 0, buf.position())
                    buf.clear()
                }
                buf.putShort(ls)
                buf.putShort(rs)
            }
            if (buf.position() > 0) {
                out.write(buf.array(), 0, buf.position())
            }
        }
    }
}
