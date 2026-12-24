package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.MotionCardKind
import com.example.media.MotionGraphicsRenderer
import com.example.model.AnimationPreset
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import com.example.model.TransitionPreset
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackAmber
import com.example.ui.theme.TrackCyan
import com.example.ui.theme.TrackEmerald
import com.example.ui.theme.TrackPink
import com.example.ui.theme.TrackPurple

private data class TrackSpec(val index: Int, val label: String, val color: Color)

private val studioTracks = listOf(
    TrackSpec(0, "1 Video", ElectricBlue),
    TrackSpec(1, "2 B-Roll", TrackCyan),
    TrackSpec(2, "3 Images", TrackPurple),
    TrackSpec(3, "4 Text/Sub", TrackAmber),
    TrackSpec(4, "5 Voice", TrackEmerald),
    TrackSpec(5, "6 Music", TrackPink),
    TrackSpec(6, "7 SFX", CinemaRed)
)

@Composable
fun MultiTrackTimelinePanel(
    project: StudioProject,
    scenes: List<SceneClip>,
    subtitles: List<SubtitleCue>,
    selectedSceneId: String?,
    selectedSubtitleId: String?,
    playheadMs: Long,
    totalDurationMs: Long,
    canUndo: Boolean,
    canRedo: Boolean,
    onSelectScene: (String?) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onSeek: (Long) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddClip: (Long) -> Unit,
    onSplitScene: (SceneClip) -> Unit,
    onDuplicateScene: (SceneClip) -> Unit,
    onDeleteScene: (SceneClip) -> Unit,
    onUpdateScene: (SceneClip) -> Unit,
    onReplaceMedia: (SceneClip) -> Unit,
    onMoveOrder: (SceneClip, Boolean) -> Unit,
    onRebuildVideo: () -> Unit
) {
    val selectedScene = scenes.firstOrNull { it.id == selectedSceneId }
    val selectedSubtitle = subtitles.firstOrNull { it.id == selectedSubtitleId }
    val pixelsPerSecondDp = 28f
    val timelineWidthDp = ((totalDurationMs.coerceAtLeast(10_000L) / 1000f) * pixelsPerSecondDp).coerceAtLeast(360f).dp
    val hScroll = rememberScrollState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Timeline Toolbar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("timeline_undo_button")) {
                    Icon(Icons.Rounded.Undo, contentDescription = "Undo", tint = if (canUndo) Color.White else TextMuted)
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("timeline_redo_button")) {
                    Icon(Icons.Rounded.Redo, contentDescription = "Redo", tint = if (canRedo) Color.White else TextMuted)
                }
                if (selectedScene != null) {
                    IconButton(onClick = { onSplitScene(selectedScene) }, modifier = Modifier.testTag("timeline_split_button")) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = "Split clip", tint = ElectricBlueBright)
                    }
                    IconButton(onClick = { onDuplicateScene(selectedScene) }, modifier = Modifier.testTag("timeline_duplicate_button")) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate clip", tint = Color.White)
                    }
                    IconButton(onClick = { onReplaceMedia(selectedScene) }, modifier = Modifier.testTag("timeline_replace_button")) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Replace media", tint = Color.White)
                    }
                    IconButton(onClick = { onDeleteScene(selectedScene) }, modifier = Modifier.testTag("timeline_delete_button")) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete clip", tint = CinemaRed)
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onRebuildVideo,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp).testTag("rebuild_video_button")
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("REBUILD VIDEO", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // 7-Track Scrollable Timeline Grid
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioCharcoal,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // Fixed Left Track Headers
                Column(
                    modifier = Modifier
                        .width(86.dp)
                        .background(StudioPanel)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.height(22.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                        Text("TIME", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    studioTracks.forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clickable { onAddClip(track.index.toLong()) }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = track.color,
                                maxLines = 1
                            )
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Add clip to ${track.label}",
                                tint = TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Horizontally Scrollable Lanes
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .padding(vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.width(timelineWidthDp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Ruler
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(StudioBlack)
                        ) {
                            val totalSec = (totalDurationMs / 1000L).coerceAtLeast(10L)
                            val stepSec = if (totalSec > 90) 10L else 5L
                            var sec = 0L
                            while (sec <= totalSec) {
                                Text(
                                    text = formatTimeMs(sec * 1000L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    modifier = Modifier
                                        .width((stepSec * pixelsPerSecondDp).dp)
                                        .clickable { onSeek(sec * 1000L) }
                                        .padding(start = 4.dp, top = 4.dp)
                                )
                                sec += stepSec
                            }
                        }

                        // 7 Tracks
                        studioTracks.forEach { track ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .background(StudioPanelElevated.copy(alpha = 0.55f))
                            ) {
                                when (track.index) {
                                    3 -> { // Subtitles & text track
                                        subtitles.forEach { cue ->
                                            val leftDp = ((cue.startMs / 1000f) * pixelsPerSecondDp).dp
                                            val widthDp = (((cue.endMs - cue.startMs).coerceAtLeast(800L) / 1000f) * pixelsPerSecondDp).dp
                                            val sel = cue.id == selectedSubtitleId
                                            TimelineClipBar(
                                                label = cue.text,
                                                color = track.color,
                                                selected = sel,
                                                modifier = Modifier
                                                    .padding(start = leftDp, top = 4.dp, bottom = 4.dp)
                                                    .width(widthDp)
                                                    .clickable { onSelectSubtitle(cue.id) }
                                            )
                                        }
                                    }
                                    4 -> { // Voiceover Track
                                        if (!project.voiceoverUri.isNullOrBlank()) {
                                            val durMs = project.voiceoverDurationMs.takeIf { it > 0L } ?: totalDurationMs
                                            val w = ((durMs / 1000f) * pixelsPerSecondDp).dp
                                            TimelineClipBar(
                                                label = "VO: ${project.voiceoverName ?: "Voiceover"}",
                                                color = track.color,
                                                selected = false,
                                                modifier = Modifier
                                                    .padding(vertical = 4.dp)
                                                    .width(w)
                                            )
                                        }
                                    }
                                    5 -> { // Background Music Track
                                        if (project.bgMusicEnabled) {
                                            val w = ((totalDurationMs / 1000f) * pixelsPerSecondDp).dp
                                            TimelineClipBar(
                                                label = "BGM: ${project.bgMusicName ?: "Ambient Pad"} (Duck ${(project.audioDuckingAmount * 100).toInt()}%)",
                                                color = track.color,
                                                selected = false,
                                                modifier = Modifier
                                                    .padding(vertical = 4.dp)
                                                    .width(w)
                                            )
                                        }
                                    }
                                    else -> { // Tracks 1, 2, 3, 7 (Scene Clips)
                                        val clips = scenes.filter { it.trackIndex.toInt() == track.index }
                                        clips.forEach { clip ->
                                            val leftDp = ((clip.startMs / 1000f) * pixelsPerSecondDp).dp
                                            val widthDp = ((clip.durationMs.coerceAtLeast(1000L) / 1000f) * pixelsPerSecondDp).dp
                                            val sel = clip.id == selectedSceneId
                                            TimelineClipBar(
                                                label = clip.title,
                                                color = track.color,
                                                selected = sel,
                                                modifier = Modifier
                                                    .padding(start = leftDp, top = 4.dp, bottom = 4.dp)
                                                    .width(widthDp)
                                                    .clickable { onSelectScene(clip.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Red Playhead Line
                    val playheadOffset = ((playheadMs / 1000f) * pixelsPerSecondDp).dp
                    Box(
                        modifier = Modifier
                            .padding(start = playheadOffset)
                            .width(2.dp)
                            .height(352.dp)
                            .background(CinemaRed)
                    )
                }
            }
        }

        // Dynamic Properties Inspector
        if (selectedScene != null) {
            ClipPropertiesInspector(
                scene = selectedScene,
                onUpdate = onUpdateScene,
                onReplaceMedia = { onReplaceMedia(selectedScene) },
                onMoveEarlier = { onMoveOrder(selectedScene, true) },
                onMoveLater = { onMoveOrder(selectedScene, false) }
            )
        } else if (selectedSubtitle != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Selected Subtitle Cue", style = MaterialTheme.typography.titleSmall, color = TrackAmber)
                    Text(
                        "${formatTimeMsPrecise(selectedSubtitle.startMs)} → ${formatTimeMsPrecise(selectedSubtitle.endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Text(selectedSubtitle.text, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun TimelineClipBar(
    label: String,
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = if (selected) 0.42f else 0.22f),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color.White else color),
        modifier = modifier.height(34.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ClipPropertiesInspector(
    scene: SceneClip,
    onUpdate: (SceneClip) -> Unit,
    onReplaceMedia: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit
) {
    var title by remember(scene.id, scene.title) { mutableStateOf(scene.title) }
    var onScreenText by remember(scene.id, scene.onScreenText) { mutableStateOf(scene.onScreenText) }
    var durationSec by remember(scene.id, scene.endMs, scene.startMs) {
        mutableFloatStateOf((scene.durationMs / 1000f).coerceIn(1f, 60f))
    }
    var volume by remember(scene.id, scene.volume) { mutableFloatStateOf(scene.volume.toFloat()) }
    var opacity by remember(scene.id, scene.opacity) { mutableFloatStateOf(scene.opacity.toFloat()) }
    var cropScale by remember(scene.id, scene.cropScale) { mutableFloatStateOf(scene.cropScale.toFloat()) }
    var speed by remember(scene.id, scene.speed) { mutableFloatStateOf(scene.speed.toFloat()) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Properties • Track ${scene.trackIndex + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricBlueBright,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onUpdate(scene.copy(muted = !scene.muted)) }) {
                    Icon(
                        if (scene.muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = "Mute clip",
                        tint = if (scene.muted) CinemaRed else Color.White
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Clip Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = onScreenText,
                onValueChange = { onScreenText = it },
                label = { Text("Motion Graphic / On-Screen Text") },
                supportingText = {
                    Text(
                        "Use | for subtitle (e.g. STAT: 82% | Growth) or ; for bullets",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val currentKind = MotionGraphicsRenderer.parseCard(onScreenText)?.kind
            Text("Card Style", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MotionCardKind.entries.forEach { kind ->
                    FilterChip(
                        selected = currentKind == kind && onScreenText.isNotBlank(),
                        onClick = {
                            val existing = MotionGraphicsRenderer.parseCard(onScreenText)
                            val newFormatted = when (kind) {
                                MotionCardKind.LOWER_THIRD -> MotionGraphicsRenderer.formatTemplate(
                                    kind,
                                    existing?.primary?.takeIf { it.isNotBlank() && it != "KEY POINTS" } ?: title.ifBlank { "Speaker Name" },
                                    existing?.secondary?.takeIf { it.isNotBlank() } ?: "Role or Context"
                                )
                                MotionCardKind.STAT_CALLOUT -> MotionGraphicsRenderer.formatTemplate(
                                    kind,
                                    existing?.primary?.takeIf { it.isNotBlank() && it != "KEY POINTS" } ?: "82%",
                                    existing?.secondary?.takeIf { it.isNotBlank() } ?: "Key Metric"
                                )
                                MotionCardKind.BULLET_CARD -> MotionGraphicsRenderer.formatTemplate(
                                    kind,
                                    "",
                                    existing?.bullets?.takeIf { it.isNotEmpty() }?.joinToString("; ")
                                        ?: "Point one; Point two; Point three"
                                )
                                MotionCardKind.TITLE_CARD -> MotionGraphicsRenderer.formatTemplate(
                                    kind,
                                    existing?.primary?.takeIf { it.isNotBlank() && it != "KEY POINTS" } ?: title.ifBlank { "Chapter Title" },
                                    existing?.secondary?.takeIf { it.isNotBlank() } ?: "Subtitle"
                                )
                            }
                            onScreenText = newFormatted
                            onUpdate(scene.copy(onScreenText = newFormatted))
                        },
                        label = { Text(kind.label) },
                        modifier = Modifier.height(48.dp).testTag("card_style_${kind.name.lowercase()}")
                    )
                }
            }

            PropertySlider("Duration", "${String.format("%.1f", durationSec)}s", durationSec, 1f..30f) { durationSec = it }
            PropertySlider("Clip Volume", "${(volume * 100).toInt()}%", volume, 0f..1.5f) { volume = it }
            PropertySlider("Opacity", "${(opacity * 100).toInt()}%", opacity, 0.1f..1f) { opacity = it }
            PropertySlider("Crop / Zoom", "${String.format("%.2f", cropScale)}x", cropScale, 1f..2.2f) { cropScale = it }
            PropertySlider("Speed", "${String.format("%.2f", speed)}x", speed, 0.5f..2.0f) { speed = it }

            Text("Motion Preset", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnimationPreset.entries.forEach { anim ->
                    FilterChip(
                        selected = scene.animationEnum == anim,
                        onClick = { onUpdate(scene.copy(animationSuggestion = anim.name)) },
                        label = { Text(anim.label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            Text("Transition", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TransitionPreset.entries.forEach { tr ->
                    FilterChip(
                        selected = scene.transitionEnum == tr,
                        onClick = { onUpdate(scene.copy(transitionSuggestion = tr.name)) },
                        label = { Text(tr.label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onMoveEarlier, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Move ←")
                }
                OutlinedButton(onClick = onMoveLater, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Move →")
                }
                OutlinedButton(onClick = onReplaceMedia, modifier = Modifier.weight(1.2f).height(48.dp)) {
                    Text("Replace")
                }
            }

            Button(
                onClick = {
                    val newEnd = scene.startMs + (durationSec * 1000L).toLong().coerceAtLeast(1000L)
                    onUpdate(
                        scene.copy(
                            title = title.ifBlank { scene.title },
                            onScreenText = onScreenText,
                            endMs = newEnd,
                            volume = volume.toDouble(),
                            opacity = opacity.toDouble(),
                            cropScale = cropScale.toDouble(),
                            speed = speed.toDouble()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("apply_clip_properties_button")
            ) {
                Text("Apply Clip Changes")
            }
        }
    }
}

@Composable
private fun PropertySlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = ElectricBlueBright, activeTrackColor = ElectricBlue)
        )
    }
}
