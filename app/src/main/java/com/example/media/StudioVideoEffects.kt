package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import com.example.model.AnimationPreset
import com.example.model.SceneClip
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import com.example.model.TransitionPreset
import com.example.model.VideoFormat
import com.example.model.VideoQuality

data class LoadedOverlayLayer(
    val clip: SceneClip,
    val bitmap: Bitmap
)

/**
 * Builds Media3 1.6.1 effects for each scene clip:
 * - Aspect-ratio scaling (16:9 / 9:16 / 1:1)
 * - Clip speed control (SpeedChangeEffect)
 * - Crop / Documentary vs Dynamic zoom motion
 * - Track 2 (B-Roll PiP) & Track 3 (Images/Graphics) composited overlays
 * - Animated Motion Graphic cards (Lower-Third, Stat Callout, Bullet List, Title Banner)
 * - Timed, styled subtitles with keyword highlights
 */
@OptIn(UnstableApi::class)
object StudioVideoEffects {

    fun loadOverlayLayers(
        context: Context,
        overlayClips: List<SceneClip>,
        outW: Int,
        outH: Int
    ): List<LoadedOverlayLayer> {
        val loaded = mutableListOf<LoadedOverlayLayer>()
        val targetMax = (minOf(outW, outH) * 0.65f).toInt().coerceIn(240, 720)

        for (clip in overlayClips) {
            val uriStr = clip.assetUri ?: continue
            val uri = Uri.parse(uriStr)
            val isImg = MediaMetadataHelper.isImageMime(clip.assetMimeType, uriStr)
            val bmp = runCatching {
                if (isImg) {
                    decodeScaledBitmap(context, uri, targetMax)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null && maxOf(frame.width, frame.height) > targetMax) {
                            val scale = targetMax.toFloat() / maxOf(frame.width, frame.height).toFloat()
                            val scaled = Bitmap.createScaledBitmap(
                                frame,
                                (frame.width * scale).toInt().coerceAtLeast(1),
                                (frame.height * scale).toInt().coerceAtLeast(1),
                                true
                            )
                            if (scaled !== frame) frame.recycle()
                            scaled
                        } else {
                            frame
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()

            if (bmp != null) {
                loaded.add(LoadedOverlayLayer(clip, bmp))
            }
        }
        return loaded
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val rawMax = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (rawMax / sampleSize > maxDim * 2) sampleSize *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }

    fun buildSceneVideoEffects(
        scene: SceneClip,
        sceneTimelineOffsetMs: Long,
        subtitles: List<SubtitleCue>,
        subtitlesEnabled: Boolean,
        overlayLayers: List<LoadedOverlayLayer>,
        isVideoClip: Boolean,
        format: VideoFormat,
        quality: VideoQuality,
        serifTypeface: Typeface?,
        displayTypeface: Typeface?,
        monoTypeface: Typeface?
    ): List<Effect> {
        val outW = format.widthFor(quality)
        val outH = format.heightFor(quality)
        val speed = scene.speed.toFloat().coerceIn(0.25f, 4.0f)

        val effects = mutableListOf<Effect>()
        effects.add(Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))

        // Apply real clip speed change for video clips when != 1.0x
        if (isVideoClip && kotlin.math.abs(speed - 1.0f) > 0.03f) {
            effects.add(SpeedChangeEffect(speed))
        }

        val userCrop = scene.cropScale.toFloat().coerceIn(1.0f, 2.5f)
        val motionBoost = when (scene.animationEnum) {
            AnimationPreset.PUNCH_ZOOM -> 1.12f
            AnimationPreset.KEN_BURNS -> 1.06f
            AnimationPreset.HIGHLIGHT_PULSE -> 1.04f
            else -> 1.0f
        }
        val finalScale = (userCrop * motionBoost).coerceIn(1.0f, 2.5f)
        if (finalScale > 1.005f) {
            effects.add(ScaleAndRotateTransformation.Builder().setScale(finalScale, finalScale).build())
        }

        val renderedDurationMs = if (isVideoClip) {
            (scene.durationMs / speed).toLong().coerceAtLeast(500L)
        } else {
            scene.durationMs.coerceAtLeast(500L)
        }

        val endLimit = sceneTimelineOffsetMs + renderedDurationMs
        val relevantSubs = if (subtitlesEnabled) {
            subtitles.filter { it.endMs > sceneTimelineOffsetMs && it.startMs < endLimit }
        } else {
            emptyList()
        }

        val relevantOverlays = overlayLayers.filter {
            it.clip.endMs > sceneTimelineOffsetMs && it.clip.startMs < endLimit
        }

        val hasOnScreenText = scene.onScreenText.isNotBlank()
        val transitionFlash = scene.transitionEnum == TransitionPreset.FLASH
        val transitionDip = scene.transitionEnum == TransitionPreset.DIP_BLACK

        if (relevantSubs.isNotEmpty() || hasOnScreenText || relevantOverlays.isNotEmpty() || transitionFlash || transitionDip || scene.opacity < 0.99) {
            val overlay = DynamicSceneOverlay(
                width = outW,
                height = outH,
                sceneOffsetMs = sceneTimelineOffsetMs,
                sceneDurationMs = renderedDurationMs,
                onScreenText = scene.onScreenText,
                onScreenColorHex = scene.textColorHex,
                opacity = scene.opacity.toFloat().coerceIn(0f, 1f),
                flashStart = transitionFlash,
                dipStart = transitionDip,
                overlayLayers = relevantOverlays,
                subtitles = relevantSubs,
                serifTypeface = serifTypeface,
                displayTypeface = displayTypeface,
                monoTypeface = monoTypeface
            )
            effects.add(OverlayEffect(listOf(overlay)))
        }

        return effects
    }

    private class DynamicSceneOverlay(
        private val width: Int,
        private val height: Int,
        private val sceneOffsetMs: Long,
        private val sceneDurationMs: Long,
        private val onScreenText: String,
        private val onScreenColorHex: String,
        private val opacity: Float,
        private val flashStart: Boolean,
        private val dipStart: Boolean,
        private val overlayLayers: List<LoadedOverlayLayer>,
        private val subtitles: List<SubtitleCue>,
        private val serifTypeface: Typeface?,
        private val displayTypeface: Typeface?,
        private val monoTypeface: Typeface?
    ) : BitmapOverlay() {

        private val reusableBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val reusableCanvas = Canvas(reusableBitmap)
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val rect = RectF()
        private val srcRect = Rect()

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            if (reusableBitmap.isRecycled) return reusableBitmap
            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
            val globalMs = sceneOffsetMs + localMs
            reusableBitmap.eraseColor(Color.TRANSPARENT)

            if (flashStart && localMs < 200L) {
                val alpha = ((1f - localMs / 200f) * 180f).toInt().coerceIn(0, 200)
                reusableCanvas.drawColor(Color.argb(alpha, 255, 255, 255))
            } else if (dipStart && localMs < 320L) {
                val alpha = ((1f - localMs / 320f) * 235f).toInt().coerceIn(0, 240)
                reusableCanvas.drawColor(Color.argb(alpha, 0, 0, 0))
            }

            if (opacity < 0.99f) {
                val dimAlpha = ((1f - opacity) * 255f).toInt().coerceIn(0, 255)
                reusableCanvas.drawColor(Color.argb(dimAlpha, 10, 12, 16))
            }

            // Composite Track 2 (B-Roll PiP) & Track 3 (Images/Graphics) overlays
            for (layer in overlayLayers) {
                val clip = layer.clip
                if (globalMs !in clip.startMs..clip.endMs) continue
                val enter = ((globalMs - clip.startMs).toFloat() / 280f).coerceIn(0f, 1f)
                val exit = ((clip.endMs - globalMs).toFloat() / 280f).coerceIn(0f, 1f)
                val layerAlpha = (clip.opacity.toFloat().coerceIn(0.1f, 1f) * minOf(enter, exit))
                drawOverlayLayer(layer, layerAlpha)
            }

            // Animated motion graphics card (Lower Third, Stat Callout, Bullet List, Title Banner)
            if (onScreenText.isNotBlank()) {
                MotionGraphicsRenderer.drawAnimatedCard(
                    canvas = reusableCanvas,
                    rawText = onScreenText,
                    accentHex = onScreenColorHex,
                    width = width,
                    height = height,
                    localMs = localMs,
                    sceneDurationMs = sceneDurationMs,
                    displayTypeface = displayTypeface
                )
            }

            val activeCue = subtitles.firstOrNull { globalMs in it.startMs..it.endMs }
            if (activeCue != null) {
                drawSubtitleCue(activeCue)
            }

            return reusableBitmap
        }

        override fun release() {
            super.release()
            if (!reusableBitmap.isRecycled) {
                reusableBitmap.recycle()
            }
        }

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
            StaticOverlaySettings.Builder().build()

        private fun drawOverlayLayer(layer: LoadedOverlayLayer, alpha: Float) {
            val bmp = layer.bitmap
            if (bmp.isRecycled) return
            val isTrack2Broll = layer.clip.trackIndex == 1L
            val margin = width * 0.045f

            val targetW = if (isTrack2Broll) {
                (width * 0.34f * layer.clip.cropScale.toFloat().coerceIn(0.8f, 1.8f)).coerceAtMost(width * 0.85f)
            } else {
                (width * 0.28f * layer.clip.cropScale.toFloat().coerceIn(0.8f, 1.8f)).coerceAtMost(width * 0.72f)
            }
            val aspect = (bmp.height.toFloat() / bmp.width.coerceAtLeast(1)).coerceIn(0.45f, 1.6f)
            val targetH = (targetW * aspect).coerceAtMost(height * 0.50f)

            // Track 2 B-roll sits top-right PiP; Track 3 Graphic sits bottom-right above subtitles
            val left = width - margin - targetW
            val top = if (isTrack2Broll) margin + 12f else height * 0.72f - targetH
            rect.set(left, top, left + targetW, top + targetH)
            srcRect.set(0, 0, bmp.width, bmp.height)

            bgPaint.color = Color.argb((alpha * 220).toInt().coerceIn(0, 225), 59, 130, 246)
            reusableCanvas.drawRoundRect(
                left - 3f, top - 3f, rect.right + 3f, rect.bottom + 3f, 14f, 14f, bgPaint
            )
            bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            reusableCanvas.drawBitmap(bmp, srcRect, rect, bitmapPaint)
        }

        private fun drawSubtitleCue(cue: SubtitleCue) {
            val basePx = (minOf(width, height) * (cue.fontSizeSp.toFloat() / 390f)).coerceIn(22f, 64f)
            val tf = when (cue.fontStyleEnum) {
                SubtitleFontStyle.EDITORIAL_SERIF -> serifTypeface ?: Typeface.SERIF
                SubtitleFontStyle.TECH_DISPLAY -> displayTypeface ?: Typeface.DEFAULT_BOLD
                SubtitleFontStyle.MONO_CAPTION -> monoTypeface ?: Typeface.MONOSPACE
                SubtitleFontStyle.CLEAN_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = safeColor(cue.textColorHex, Color.WHITE)
                textSize = basePx
                typeface = tf
            }

            val spannable = SpannableString(cue.text)
            if (cue.highlightWord.isNotBlank()) {
                val idx = cue.text.indexOf(cue.highlightWord, ignoreCase = true)
                if (idx >= 0) {
                    spannable.setSpan(
                        ForegroundColorSpan(Color.parseColor("#60A5FA")),
                        idx,
                        (idx + cue.highlightWord.length).coerceAtMost(cue.text.length),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }

            val maxW = (width * 0.84f).toInt()
            val layout = StaticLayout.Builder.obtain(spannable, 0, spannable.length, paint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .build()

            val lineMaxW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 100f
            val boxW = lineMaxW + 44f
            val boxH = layout.height + 28f
            val centerX = width / 2f
            val topY = when (cue.positionEnum) {
                SubtitlePosition.TOP -> height * 0.14f
                SubtitlePosition.CENTER -> (height - boxH) / 2f
                SubtitlePosition.BOTTOM -> height * 0.84f - boxH
            }

            rect.set(centerX - boxW / 2f, topY, centerX + boxW / 2f, topY + boxH)
            bgPaint.color = safeColor(cue.bgColorHex, Color.argb(204, 10, 12, 16))
            reusableCanvas.drawRoundRect(rect, 14f, 14f, bgPaint)

            reusableCanvas.save()
            reusableCanvas.translate(centerX - maxW / 2f, topY + 14f)
            layout.draw(reusableCanvas)
            reusableCanvas.restore()
        }

        private fun safeColor(hex: String, fallback: Int): Int =
            runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    }
}
