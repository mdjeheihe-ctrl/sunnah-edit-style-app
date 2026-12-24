package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File

/**
 * Clean MediaRecorder wrapper for capturing in-app microphone voiceovers (.m4a AAC).
 * Caller must verify RECORD_AUDIO runtime permission before invoking start().
 */
class VoiceoverRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): Result<File> = runCatching {
        stopInternal(deleteFile = true)
        val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
        val file = File(dir, "mic_vo_${System.currentTimeMillis()}.m4a")

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
        startedAtMs = System.currentTimeMillis()
        file
    }

    fun elapsedMs(): Long =
        if (recorder != null) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L

    fun stopAndSave(): Result<Pair<Uri, Long>> = runCatching {
        val file = outputFile ?: throw IllegalStateException("No active recording.")
        val dur = elapsedMs().coerceAtLeast(500L)
        stopInternal(deleteFile = false)
        if (!file.exists() || file.length() < 512L) {
            throw IllegalStateException("Recorded audio file is empty. Please try speaking closer to the mic.")
        }
        Uri.fromFile(file) to dur
    }

    fun cancel() {
        stopInternal(deleteFile = true)
    }

    fun release() {
        stopInternal(deleteFile = false)
    }

    private fun stopInternal(deleteFile: Boolean) {
        val mr = recorder
        recorder = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        if (deleteFile) {
            runCatching { outputFile?.delete() }
            outputFile = null
        }
    }
}
