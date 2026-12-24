package com.example.media

import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TtsAudioResult(
    val uri: Uri,
    val file: File,
    val durationMs: Long
)

/**
 * Generates an offline WAV narration voiceover from a project script using Android TextToSpeech.
 * Works with zero API keys and produces a real audio file that plugs directly into Track 5.
 */
object TtsVoiceoverGenerator {

    suspend fun synthesizeScriptToWav(
        context: Context,
        script: String,
        languageName: String,
        speechRate: Float = 1.0f
    ): Result<TtsAudioResult> = withContext(Dispatchers.Main) {
        val cleanText = script.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add a narration script before generating TTS voiceover."))
        }
        // Android TTS comfortably synthesizes ~3800 chars in one utterance; trim safely if oversized
        val boundedText = cleanText.take(3_800)

        try {
            val outFile = withContext(Dispatchers.IO) {
                val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
                File(dir, "tts_vo_${System.currentTimeMillis()}.wav")
            }

            withTimeout(90_000L) {
                suspendCancellableCoroutine { cont ->
                    var ttsRef: TextToSpeech? = null
                    val utteranceId = "studio_tts_${UUID.randomUUID()}"

                    val cleanup: () -> Unit = {
                        runCatching {
                            ttsRef?.stop()
                            ttsRef?.shutdown()
                        }
                        ttsRef = null
                    }

                    cont.invokeOnCancellation {
                        cleanup()
                        runCatching { outFile.delete() }
                    }

                    ttsRef = TextToSpeech(context.applicationContext) { status ->
                        if (status != TextToSpeech.SUCCESS) {
                            cleanup()
                            if (cont.isActive) {
                                cont.resumeWithException(
                                    IllegalStateException("Device Text-to-Speech engine is unavailable.")
                                )
                            }
                            return@TextToSpeech
                        }
                        val engine = ttsRef ?: return@TextToSpeech
                        val locale = localeForLanguage(languageName)
                        val langResult = engine.setLanguage(locale)
                        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale.US)
                        }
                        engine.setSpeechRate(speechRate.coerceIn(0.65f, 1.5f))

                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {}

                            override fun onDone(id: String?) {
                                if (id == utteranceId) {
                                    cleanup()
                                    if (cont.isActive) cont.resume(outFile)
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                if (id == utteranceId) {
                                    cleanup()
                                    if (cont.isActive) {
                                        cont.resumeWithException(IllegalStateException("TTS synthesis failed."))
                                    }
                                }
                            }

                            override fun onError(id: String?, errorCode: Int) {
                                if (id == utteranceId) {
                                    cleanup()
                                    if (cont.isActive) {
                                        cont.resumeWithException(
                                            IllegalStateException("TTS synthesis failed (code $errorCode).")
                                        )
                                    }
                                }
                            }
                        })

                        val synthStatus = engine.synthesizeToFile(boundedText, null, outFile, utteranceId)
                        if (synthStatus != TextToSpeech.SUCCESS) {
                            cleanup()
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Could not start TTS file synthesis."))
                            }
                        }
                    }
                }
            }

            if (!outFile.exists() || outFile.length() < 1000L) {
                return@withContext Result.failure(
                    IllegalStateException("TTS produced an empty audio file. Check device TTS voice data.")
                )
            }
            val uri = Uri.fromFile(outFile)
            val meta = MediaMetadataHelper.readMetadata(context, uri)
            val dur = meta.durationMs.takeIf { it > 0L } ?: estimateSpeechDurationMs(boundedText, speechRate)
            Result.success(TtsAudioResult(uri = uri, file = outFile, durationMs = dur))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "TTS voiceover generation failed."))
        }
    }

    private fun localeForLanguage(name: String): Locale = when {
        name.contains("Hindi", true) -> Locale("hi", "IN")
        name.contains("Bengali", true) || name.contains("Bangla", true) -> Locale("bn", "BD")
        name.contains("Spanish", true) -> Locale("es", "ES")
        name.contains("Arabic", true) -> Locale("ar", "SA")
        else -> Locale.US
    }

    private fun estimateSpeechDurationMs(text: String, rate: Float): Long {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
        return ((words / (2.5 * rate.coerceAtLeast(0.5f))) * 1000.0).toLong().coerceAtLeast(1_500L)
    }
}
