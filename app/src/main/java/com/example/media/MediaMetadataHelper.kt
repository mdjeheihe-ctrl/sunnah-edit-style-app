package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.SceneClip
import com.example.model.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedMediaMetadata(
    val displayName: String,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

object MediaMetadataHelper {

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun readMetadata(context: Context, uri: Uri): ImportedMediaMetadata =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment ?: "media_file"
            var sizeBytes = 0L
            val mimeType = resolver.getType(uri) ?: guessMimeFromUri(uri)

            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) cursor.getString(nameIdx)?.let { displayName = it }
                            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
            }

            if (sizeBytes == 0L && uri.scheme == "file") {
                sizeBytes = uri.path?.let { File(it).length() } ?: 0L
            }

            var durationMs = 0L
            var width = 0
            var height = 0

            if (mimeType.startsWith("audio/") || mimeType.startsWith("video/")) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                } catch (_: Exception) {
                } finally {
                    runCatching { retriever.release() }
                }
            } else if (mimeType.startsWith("image/")) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    width = opts.outWidth.coerceAtLeast(0)
                    height = opts.outHeight.coerceAtLeast(0)
                }
            }

            ImportedMediaMetadata(
                displayName = displayName,
                mimeType = mimeType,
                durationMs = durationMs.coerceAtLeast(0L),
                width = width,
                height = height,
                sizeBytes = sizeBytes.coerceAtLeast(0L)
            )
        }

    fun isImageMime(mimeType: String?, uriString: String?): Boolean {
        if (!mimeType.isNullOrBlank()) {
            if (mimeType.startsWith("image/")) return true
            if (mimeType.startsWith("video/")) return false
        }
        val lower = uriString.orEmpty().lowercase()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
    }

    private fun guessMimeFromUri(uri: Uri): String {
        val lower = uri.toString().lowercase()
        return when {
            lower.endsWith(".mp4") || lower.endsWith(".mov") -> "video/mp4"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".mp3") -> "audio/mpeg"
            else -> "application/octet-stream"
        }
    }

    /**
     * Generates an explicit slate card PNG when the user intentionally keeps a placeholder
     * or renders a scene that does not yet have a visual asset assigned.
     */
    suspend fun createPlaceholderCardUri(
        context: Context,
        scene: SceneClip,
        format: VideoFormat
    ): Uri = withContext(Dispatchers.IO) {
        val width = format.w720
        val height = format.h720
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.parseColor("#0F1522"),
                Color.parseColor("#182135"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle studio grid
        val gridPaint = Paint().apply {
            color = Color.argb(24, 96, 165, 250)
            strokeWidth = 2f
        }
        val step = (width / 12).coerceAtLeast(48)
        var x = 0f
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
            x += step
        }
        var y = 0f
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            y += step
        }

        // Accent bar
        val barPaint = Paint().apply { color = Color.parseColor("#3B82F6") }
        val pad = width * 0.09f
        canvas.drawRoundRect(pad, height * 0.24f, pad + width * 0.14f, height * 0.24f + 8f, 4f, 4f, barPaint)

        // Tag label
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#60A5FA")
            textSize = (width * 0.026f).coerceAtLeast(20f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val label = if (scene.assetStatus == "PLACEHOLDER") {
            "SCENE ${scene.orderIndex + 1} • MOTION SLATE"
        } else {
            "SCENE ${scene.orderIndex + 1} • PLACEHOLDER"
        }
        canvas.drawText(label, pad, height * 0.29f, tagPaint)

        // Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F6FA")
            textSize = (width * 0.052f).coerceAtLeast(30f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(scene.title.ifBlank { "Untitled Scene" }, 0, scene.title.ifBlank { "Untitled Scene" }.length, titlePaint, (width - pad * 2).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(pad, height * 0.34f)
        titleLayout.draw(canvas)
        canvas.restore()

        // Description
        val bodyText = scene.onScreenText.ifBlank { scene.visualDescription }.ifBlank { scene.narrationSegment }.take(180)
        if (bodyText.isNotBlank()) {
            val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A0ABBE")
                textSize = (width * 0.029f).coerceAtLeast(22f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val descLayout = StaticLayout.Builder
                .obtain(bodyText, 0, bodyText.length, descPaint, (width - pad * 2).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(4)
                .build()
            canvas.save()
            canvas.translate(pad, height * 0.50f)
            descLayout.draw(canvas)
            canvas.restore()
        }

        val dir = File(context.filesDir, "placeholders").apply { mkdirs() }
        val safeId = scene.id.ifBlank { "scn_${scene.orderIndex}" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(dir, "${safeId}_${format.name}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bmp.recycle()
        Uri.fromFile(file)
    }
}
