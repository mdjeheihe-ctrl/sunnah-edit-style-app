package com.example.ui.components

import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.media.MediaMetadataHelper
import com.example.media.MotionCardKind
import com.example.media.MotionGraphicsRenderer
import com.example.model.AnimationPreset
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun StudioPreviewPlayer(
    project: StudioProject,
    scenes: List<SceneClip>,
    subtitles: List<SubtitleCue>,
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    videoPlayer: ExoPlayer,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit
) {
    val activeScene = scenes
        .filter { it.trackIndex == 0L }
        .firstOrNull { playheadMs in it.startMs..it.endMs }
        ?: scenes.filter { it.trackIndex == 0L }.firstOrNull()

    val activeBroll = scenes
        .filter { it.trackIndex == 1L && !it.assetUri.isNullOrBlank() }
        .firstOrNull { playheadMs in it.startMs..it.endMs }

    val activeGraphic = scenes
        .filter { it.trackIndex == 2L && !it.assetUri.isNullOrBlank() }
        .firstOrNull { playheadMs in it.startMs..it.endMs }

    val activeSubtitle = if (project.subtitlesEnabled) {
        subtitles.firstOrNull { playheadMs in it.startMs..it.endMs }
    } else null

    val isVideoAsset = activeScene != null && !activeScene.assetUri.isNullOrBlank() &&
        !MediaMetadataHelper.isImageMime(activeScene.assetMimeType, activeScene.assetUri)

    val progressInScene = if (activeScene != null && activeScene.durationMs > 0L) {
        ((playheadMs - activeScene.startMs).toFloat() / activeScene.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animatedScale = if (activeScene != null) {
        val base = activeScene.cropScale.toFloat().coerceIn(1f, 2.2f)
        when (activeScene.animationEnum) {
            AnimationPreset.KEN_BURNS -> base * (1f + 0.08f * progressInScene)
            AnimationPreset.PUNCH_ZOOM -> base * if (progressInScene < 0.25f) 1.12f else 1.04f
            AnimationPreset.HIGHLIGHT_PULSE -> base * (1f + 0.04f * kotlin.math.sin(progressInScene * Math.PI).toFloat())
            else -> base
        }
    } else 1f

    val aspect = project.videoFormatEnum.aspectFloat().coerceIn(0.5f, 2.0f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (isFullscreen) 460.dp else 230.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioBlack),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0E131E)),
                    contentAlignment = Alignment.Center
                ) {
                    if (activeScene != null && isVideoAsset) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    player = videoPlayer
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { view ->
                                if (view.player !== videoPlayer) view.player = videoPlayer
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(activeScene.opacity.toFloat().coerceIn(0.1f, 1f))
                                .graphicsLayer {
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                }
                        )
                    } else if (activeScene != null && !activeScene.assetUri.isNullOrBlank()) {
                        AsyncImage(
                            model = activeScene.assetUri,
                            contentDescription = activeScene.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(activeScene.opacity.toFloat().coerceIn(0.1f, 1f))
                                .graphicsLayer {
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                }
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = activeScene?.title ?: "No scenes yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            if (activeScene != null) {
                                Text(
                                    text = "Missing visual asset • Tap scene to attach media",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Live Track 2 B-Roll PiP overlay (top-right)
                    if (activeBroll != null) {
                        val brollLocalMs = (playheadMs - activeBroll.startMs).coerceAtLeast(0L)
                        val brollRemMs = (activeBroll.endMs - playheadMs).coerceAtLeast(0L)
                        val brollAlpha = minOf(
                            (brollLocalMs / 250f).coerceIn(0f, 1f),
                            (brollRemMs / 250f).coerceIn(0f, 1f)
                        ) * activeBroll.opacity.toFloat().coerceIn(0.2f, 1f)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StudioBlack,
                            border = BorderStroke(1.5.dp, ElectricBlueBright.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 28.dp, end = 8.dp)
                                .size(width = 76.dp, height = 46.dp)
                                .alpha(brollAlpha)
                        ) {
                            AsyncImage(
                                model = activeBroll.assetThumbnailUri ?: activeBroll.assetUri,
                                contentDescription = activeBroll.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Live Track 3 Graphic / Image overlay (bottom-right)
                    if (activeGraphic != null) {
                        val gfxLocalMs = (playheadMs - activeGraphic.startMs).coerceAtLeast(0L)
                        val gfxRemMs = (activeGraphic.endMs - playheadMs).coerceAtLeast(0L)
                        val gfxAlpha = minOf(
                            (gfxLocalMs / 250f).coerceIn(0f, 1f),
                            (gfxRemMs / 250f).coerceIn(0f, 1f)
                        ) * activeGraphic.opacity.toFloat().coerceIn(0.2f, 1f)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 8.dp, bottom = 34.dp)
                                .size(54.dp)
                                .alpha(gfxAlpha)
                        ) {
                            AsyncImage(
                                model = activeGraphic.assetThumbnailUri ?: activeGraphic.assetUri,
                                contentDescription = activeGraphic.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Live animated Motion Graphics card preview
                    val motionCard = activeScene?.onScreenText?.let { MotionGraphicsRenderer.parseCard(it) }
                    if (activeScene != null && motionCard != null) {
                        val localMs = (playheadMs - activeScene.startMs).coerceAtLeast(0L)
                        val remMs = (activeScene.endMs - playheadMs).coerceAtLeast(0L)
                        val enterP = (localMs / 450f).coerceIn(0f, 1f)
                        val easedEnter = 1f - (1f - enterP) * (1f - enterP)
                        val exitAlpha = (remMs / 300f).coerceIn(0f, 1f)
                        val cardAlpha = (easedEnter * exitAlpha).coerceIn(0f, 1f)
                        val slidePx = (1f - easedEnter) * -28f

                        when (motionCard.kind) {
                            MotionCardKind.LOWER_THIRD -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xDC11151D),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .graphicsLayer {
                                            alpha = cardAlpha
                                            translationX = slidePx
                                        }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(if (motionCard.secondary.isNotBlank()) 36.dp else 24.dp)
                                                .background(ElectricBlue)
                                        )
                                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Text(
                                                text = motionCard.primary,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            if (motionCard.secondary.isNotBlank()) {
                                                Text(
                                                    text = motionCard.secondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            MotionCardKind.STAT_CALLOUT -> {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xE00C101A),
                                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .graphicsLayer {
                                            alpha = cardAlpha
                                            translationX = slidePx
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = motionCard.primary,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricBlueBright
                                        )
                                        if (motionCard.secondary.isNotBlank()) {
                                            Text(
                                                text = motionCard.secondary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width((72f * easedEnter).dp)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(ElectricBlue)
                                        )
                                    }
                                }
                            }
                            MotionCardKind.BULLET_CARD -> {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xDE0F141E),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .graphicsLayer {
                                            alpha = cardAlpha
                                            translationX = slidePx
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = motionCard.primary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricBlueBright
                                        )
                                        motionCard.bullets.forEachIndexed { idx, bullet ->
                                            val stagger = ((localMs - idx * 240L) / 320f).coerceIn(0f, 1f)
                                            if (stagger > 0.05f) {
                                                Text(
                                                    text = "• $bullet",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    modifier = Modifier.alpha(stagger)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            MotionCardKind.TITLE_CARD -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xDD0A0E18),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 18.dp)
                                        .graphicsLayer { alpha = cardAlpha }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width((48f * easedEnter).dp)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(ElectricBlue)
                                        )
                                        Text(
                                            text = motionCard.primary,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                        if (motionCard.secondary.isNotBlank()) {
                                            Text(
                                                text = motionCard.secondary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live synced subtitle overlay
                    if (activeSubtitle != null) {
                        val align = when (activeSubtitle.positionEnum) {
                            SubtitlePosition.TOP -> Alignment.TopCenter
                            SubtitlePosition.CENTER -> Alignment.Center
                            SubtitlePosition.BOTTOM -> Alignment.BottomCenter
                        }
                        val fontFamily = when (activeSubtitle.fontStyleEnum) {
                            SubtitleFontStyle.EDITORIAL_SERIF -> PlayfairDisplayFontFamily
                            SubtitleFontStyle.TECH_DISPLAY -> SpaceGroteskFontFamily
                            SubtitleFontStyle.MONO_CAPTION -> FontFamily.Monospace
                            SubtitleFontStyle.CLEAN_SANS -> FontFamily.SansSerif
                        }
                        val styledText = buildAnnotatedString {
                            val txt = activeSubtitle.text
                            val kw = activeSubtitle.highlightWord
                            val idx = if (kw.isNotBlank()) txt.indexOf(kw, ignoreCase = true) else -1
                            if (idx >= 0) {
                                append(txt.substring(0, idx))
                                withStyle(SpanStyle(color = ElectricBlueBright, fontWeight = FontWeight.Bold)) {
                                    append(txt.substring(idx, (idx + kw.length).coerceAtMost(txt.length)))
                                }
                                append(txt.substring((idx + kw.length).coerceAtMost(txt.length)))
                            } else {
                                append(txt)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xCC0A0C10),
                            modifier = Modifier
                                .align(align)
                                .padding(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = styledText,
                                fontFamily = fontFamily,
                                fontSize = (activeSubtitle.fontSizeSp.toFloat() * 0.72f).coerceIn(11f, 20f).sp,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Top-right ratio pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${project.videoFormatEnum.ratioLabel} • ${project.qualityEnum.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Transport Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("preview_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = formatTimeMsPrecise(playheadMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )

                Slider(
                    value = playheadMs.toFloat().coerceIn(0f, totalDurationMs.toFloat().coerceAtLeast(1f)),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..totalDurationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricBlueBright,
                        activeTrackColor = ElectricBlue,
                        inactiveTrackColor = StudioPanelElevated
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .testTag("preview_seek_slider")
                )

                Text(
                    text = formatTimeMs(totalDurationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )

                IconButton(
                    onClick = { onToggleFullscreen(!isFullscreen) },
                    modifier = Modifier.testTag("preview_fullscreen_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Toggle fullscreen preview",
                        tint = TextSecondary
                    )
                }
            }
        }
    }
}
