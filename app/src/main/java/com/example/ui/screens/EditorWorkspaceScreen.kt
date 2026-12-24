package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.media.BuiltInSfx
import com.example.model.AiTaskState
import com.example.model.AssetStatus
import com.example.model.EditingStyle
import com.example.model.EditorStage
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import com.example.model.VideoFormat
import com.example.model.VideoQuality
import com.example.ui.StudioUiState
import com.example.ui.components.AudioMixerPanel
import com.example.ui.components.ExportRenderPanel
import com.example.ui.components.MultiTrackTimelinePanel
import com.example.ui.components.StudioPreviewPlayer
import com.example.ui.components.SubtitlesEditorPanel
import com.example.ui.components.formatTimeMsPrecise
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.CinemaRedContainer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun EditorWorkspaceScreen(
    state: StudioUiState,
    project: StudioProject,
    videoPlayer: ExoPlayer,
    onBack: () -> Unit,
    onSelectStage: (EditorStage) -> Unit,
    onSwitchMode: (EditingStyle) -> Unit,
    onSaveTemplate: (String, String) -> Unit,
    onUpdateBrief: (String, String, String, VideoFormat, EditingStyle, VideoQuality, String) -> Unit,
    onAnalyzeScript: () -> Unit,
    onRegenerateSceneVisuals: (SceneClip) -> Unit,
    onOpenAssetPicker: (SceneClip) -> Unit,
    onToggleApproveScene: (SceneClip) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onSelectScene: (String?) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddClip: (Long) -> Unit,
    onSplitScene: (SceneClip) -> Unit,
    onDuplicateScene: (SceneClip) -> Unit,
    onDeleteScene: (SceneClip) -> Unit,
    onUpdateScene: (SceneClip) -> Unit,
    onMoveOrder: (SceneClip, Boolean) -> Unit,
    onRebuildVideo: () -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onTranscribeAudio: () -> Unit,
    onAddSubtitle: () -> Unit,
    onUpdateSubtitle: (SubtitleCue) -> Unit,
    onDeleteSubtitle: (SubtitleCue) -> Unit,
    onImportSrt: (Uri) -> Unit,
    onExportSrt: () -> String,
    onAttachVoiceover: (Uri) -> Unit,
    onAttachMusic: (Uri?) -> Unit,
    onAutoFillStock: () -> Unit,
    onStartMic: () -> Unit,
    onStopMic: () -> Unit,
    onCancelMic: () -> Unit,
    onGenerateTts: (Float) -> Unit,
    onAddSfx: (BuiltInSfx) -> Unit,
    onUpdateAudioMix: (Boolean?, Float?, Float?, Float?, Float?, Long?, Long?) -> Unit,
    onStartExport: (VideoQuality) -> Unit,
    onCancelExport: () -> Unit
) {
    BackHandler {
        if (state.fullscreenPreview) onToggleFullscreen(false) else onBack()
    }

    var timelineSubTab by remember { mutableStateOf(0) } // 0=Timeline, 1=Subtitles, 2=Audio

    Column(modifier = Modifier.fillMaxSize()) {
        // Editor Header
        Surface(color = StudioPanel, border = BorderStroke(0.5.dp, StudioBorder)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back to projects", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${project.videoFormatEnum.ratioLabel} • ${project.editingStyleEnum.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright
                    )
                }
                IconButton(
                    onClick = { onSaveTemplate("${project.name} Preset", "${project.editingStyleEnum.label} preset") },
                    modifier = Modifier.testTag("save_as_template_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save as template", tint = TextSecondary)
                }
            }
        }

        // Stage Stepper Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorStage.entries.forEach { stage ->
                FilterChip(
                    selected = state.editorStage == stage,
                    onClick = { onSelectStage(stage) },
                    label = { Text("${stage.index + 1}. ${stage.label}") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = ElectricBlueBright
                    ),
                    modifier = Modifier.height(48.dp).testTag("stage_${stage.name}")
                )
            }
        }

        // AI Status Banner
        when (val ai = state.aiTaskState) {
            is AiTaskState.Running -> Surface(
                color = ElectricBlueContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricBlueBright)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(ai.status, style = MaterialTheme.typography.bodyMedium, color = ElectricBlueBright)
                }
            }
            is AiTaskState.Error -> Surface(
                color = CinemaRedContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(ai.message, style = MaterialTheme.typography.bodyMedium, color = CinemaRed, modifier = Modifier.padding(10.dp))
            }
            is AiTaskState.Success -> Surface(
                color = EmeraldContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(ai.message, style = MaterialTheme.typography.bodyMedium, color = EmeraldReady, modifier = Modifier.padding(10.dp))
            }
            AiTaskState.Idle -> {}
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Real-time Preview Player (always visible on Storyboard / Assets / Timeline / Export)
            if (state.editorStage != EditorStage.BRIEF) {
                item {
                    StudioPreviewPlayer(
                        project = project,
                        scenes = state.scenes,
                        subtitles = state.subtitles,
                        playheadMs = state.playheadMs,
                        totalDurationMs = state.totalDurationMs,
                        isPlaying = state.isPlaying,
                        isFullscreen = state.fullscreenPreview,
                        videoPlayer = videoPlayer,
                        onTogglePlay = onTogglePlay,
                        onSeek = onSeek,
                        onToggleFullscreen = onToggleFullscreen
                    )
                }
            }

            // Editing Mode Quick Switcher
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(EditingStyle.DOCUMENTARY, EditingStyle.DYNAMIC_YOUTUBE).forEach { mode ->
                        val active = project.editingStyleEnum == mode
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) ElectricBlueContainer else StudioPanel,
                            border = BorderStroke(1.dp, if (active) ElectricBlue else StudioBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { onSwitchMode(mode) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label.substringBefore(" /"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) ElectricBlueBright else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            when (state.editorStage) {
                EditorStage.BRIEF -> item {
                    BriefEditCard(
                        project = project,
                        onSave = onUpdateBrief,
                        onAnalyze = onAnalyzeScript,
                        onAttachVoiceover = onAttachVoiceover
                    )
                }

                EditorStage.STORYBOARD, EditorStage.ASSETS -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.editorStage == EditorStage.STORYBOARD) "AI Scene Storyboard (${state.scenes.size})" else "Assign Visual Assets",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onAddClip(0L) }, modifier = Modifier.height(44.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Scene")
                                }
                                Button(
                                    onClick = onAnalyzeScript,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier.height(44.dp).testTag("run_ai_storyboard_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Analyze")
                                }
                            }
                        }
                        // One-tap Stock Media Auto-Fill panel with progress & review summary
                        val missingCount = state.scenes.count { it.trackIndex == 0L && it.assetUri.isNullOrBlank() }
                        val providerText = state.activeStockProviderLabel.takeIf { it.isNotBlank() }?.let { " via $it" }.orEmpty()
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanel,
                            border = BorderStroke(1.dp, if (state.isStockConfigured) ElectricBlue.copy(alpha = 0.55f) else StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Stock Auto-Fill$providerText",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White
                                        )
                                        Text(
                                            text = if (missingCount > 0) {
                                                "$missingCount scene(s) need visuals • Review before export"
                                            } else {
                                                "All Track 1 scenes have assigned visuals"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = onAutoFillStock,
                                        enabled = state.autoFillState !is AiTaskState.Running && missingCount > 0,
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier.height(48.dp).testTag("auto_fill_stock_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Auto-Fill Stock")
                                    }
                                }
                                if (!state.isStockConfigured) {
                                    Text(
                                        text = "Add PIXABAY_API_KEY or PEXELS_API_KEY in AI Studio Secrets to enable stock search.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberWarning
                                    )
                                }
                                when (val fill = state.autoFillState) {
                                    is AiTaskState.Running -> Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ElectricBlueBright)
                                        Text(fill.status, style = MaterialTheme.typography.bodySmall, color = ElectricBlueBright)
                                    }
                                    is AiTaskState.Success -> Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = EmeraldContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(fill.message, style = MaterialTheme.typography.bodySmall, color = EmeraldReady, modifier = Modifier.padding(8.dp))
                                    }
                                    is AiTaskState.Error -> Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CinemaRedContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(fill.message, style = MaterialTheme.typography.bodySmall, color = CinemaRed, modifier = Modifier.padding(8.dp))
                                    }
                                    AiTaskState.Idle -> {}
                                }
                            }
                        }

                        if (!project.aiNotes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Text(
                                    text = "Director Notes: ${project.aiNotes}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    if (state.scenes.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = StudioPanel,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No storyboard scenes yet", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                    Text(
                                        "Tap Analyze to let Gemini split your narration script into timed visual scenes, or add one manually.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        state.scenes.filter { it.trackIndex == 0L }.sortedBy { it.orderIndex }.forEach { scene ->
                            item(key = scene.id) {
                                StoryboardSceneCard(
                                    scene = scene,
                                    selected = scene.id == state.selectedSceneId,
                                    onSelect = {
                                        onSelectScene(scene.id)
                                        onSeek(scene.startMs)
                                    },
                                    onPickAsset = { onOpenAssetPicker(scene) },
                                    onRegenerateVisuals = { onRegenerateSceneVisuals(scene) },
                                    onToggleApprove = { onToggleApproveScene(scene) }
                                )
                            }
                        }
                    }
                }

                EditorStage.TIMELINE -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("7-Track Timeline", "Subtitles", "Audio Mix").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = timelineSubTab == idx,
                                    onClick = { timelineSubTab = idx },
                                    label = { Text(label) },
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }
                    item {
                        when (timelineSubTab) {
                            0 -> MultiTrackTimelinePanel(
                                project = project,
                                scenes = state.scenes,
                                subtitles = state.subtitles,
                                selectedSceneId = state.selectedSceneId,
                                selectedSubtitleId = state.selectedSubtitleId,
                                playheadMs = state.playheadMs,
                                totalDurationMs = state.totalDurationMs,
                                canUndo = state.canUndo,
                                canRedo = state.canRedo,
                                onSelectScene = onSelectScene,
                                onSelectSubtitle = onSelectSubtitle,
                                onSeek = onSeek,
                                onUndo = onUndo,
                                onRedo = onRedo,
                                onAddClip = onAddClip,
                                onSplitScene = onSplitScene,
                                onDuplicateScene = onDuplicateScene,
                                onDeleteScene = onDeleteScene,
                                onUpdateScene = onUpdateScene,
                                onReplaceMedia = onOpenAssetPicker,
                                onMoveOrder = onMoveOrder,
                                onRebuildVideo = onRebuildVideo
                            )
                            1 -> SubtitlesEditorPanel(
                                project = project,
                                subtitles = state.subtitles,
                                onToggleEnabled = onToggleSubtitles,
                                onTranscribeAudio = onTranscribeAudio,
                                onAddCue = onAddSubtitle,
                                onUpdateCue = onUpdateSubtitle,
                                onDeleteCue = onDeleteSubtitle,
                                onImportSrt = onImportSrt,
                                onExportSrt = onExportSrt
                            )
                            else -> AudioMixerPanel(
                                project = project,
                                isRecordingMic = state.isRecordingMic,
                                micElapsedMs = state.micElapsedMs,
                                ttsState = state.ttsState,
                                onAttachVoiceover = onAttachVoiceover,
                                onAttachMusic = onAttachMusic,
                                onStartMic = onStartMic,
                                onStopMic = onStopMic,
                                onCancelMic = onCancelMic,
                                onGenerateTts = onGenerateTts,
                                onAddSfx = onAddSfx,
                                onUpdateAudioMix = onUpdateAudioMix
                            )
                        }
                    }
                }

                EditorStage.EXPORT -> item {
                    ExportRenderPanel(
                        project = project,
                        sceneCount = state.scenes.count { it.trackIndex == 0L },
                        renderState = state.renderJobState,
                        onStartExport = onStartExport,
                        onCancelExport = onCancelExport
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun BriefEditCard(
    project: StudioProject,
    onSave: (String, String, String, VideoFormat, EditingStyle, VideoQuality, String) -> Unit,
    onAnalyze: () -> Unit,
    onAttachVoiceover: (Uri) -> Unit
) {
    var name by remember(project.id, project.name) { mutableStateOf(project.name) }
    var topic by remember(project.id, project.topic) { mutableStateOf(project.topic) }
    var script by remember(project.id, project.script) { mutableStateOf(project.script) }
    var format by remember(project.id, project.format) { mutableStateOf(project.videoFormatEnum) }
    var style by remember(project.id, project.editingStyle) { mutableStateOf(project.editingStyleEnum) }
    var quality by remember(project.id, project.quality) { mutableStateOf(project.qualityEnum) }
    var language by remember(project.id, project.language) { mutableStateOf(project.language) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Project Brief & Script", style = MaterialTheme.typography.titleMedium, color = Color.White)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Topic") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = script, onValueChange = { script = it }, label = { Text("Full Narration Script") }, minLines = 5, maxLines = 12, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = language, onValueChange = { language = it }, label = { Text("Language") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoFormat.entries.forEach { f ->
                    FilterChip(selected = format == f, onClick = { format = f }, label = { Text(f.ratioLabel) }, modifier = Modifier.height(48.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSave(name, topic, script, format, style, quality, language) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Save Brief")
                }
                Button(
                    onClick = {
                        onSave(name, topic, script, format, style, quality, language)
                        onAnalyze()
                    },
                    enabled = script.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.weight(1.2f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Analyze Script")
                }
            }
        }
    }
}

@Composable
private fun StoryboardSceneCard(
    scene: SceneClip,
    selected: Boolean,
    onSelect: () -> Unit,
    onPickAsset: () -> Unit,
    onRegenerateVisuals: () -> Unit,
    onToggleApprove: () -> Unit
) {
    val (statusBg, statusFg) = when (scene.assetStatusEnum) {
        AssetStatus.READY -> EmeraldContainer to EmeraldReady
        AssetStatus.PLACEHOLDER -> ElectricBlueContainer to ElectricBlueBright
        else -> AmberContainer to AmberWarning
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ElectricBlue else StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 82.dp, height = 56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioPanelElevated)
                        .clickable(onClick = onPickAsset),
                    contentAlignment = Alignment.Center
                ) {
                    if (!scene.assetThumbnailUri.isNullOrBlank()) {
                        AsyncImage(
                            model = scene.assetThumbnailUri,
                            contentDescription = scene.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.Image, contentDescription = "Pick asset", tint = TextMuted)
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Scene ${scene.orderIndex + 1} • ${scene.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${formatTimeMsPrecise(scene.startMs)} → ${formatTimeMsPrecise(scene.endMs)} • ${scene.assetTypeEnum.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(shape = RoundedCornerShape(5.dp), color = statusBg) {
                        Text(
                            "${scene.assetStatusEnum.label} • ${scene.assetSource}",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
                IconButton(onClick = onToggleApprove) {
                    Icon(
                        imageVector = if (scene.approved) Icons.Rounded.Verified else Icons.Rounded.CheckCircle,
                        contentDescription = "Approve scene",
                        tint = if (scene.approved) EmeraldReady else TextMuted
                    )
                }
            }

            if (scene.narrationSegment.isNotBlank()) {
                Text("\"${scene.narrationSegment}\"", style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
            if (scene.visualDescription.isNotBlank()) {
                Text("Visual: ${scene.visualDescription}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            if (scene.onScreenText.isNotBlank()) {
                Text("Overlay: ${scene.onScreenText}", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPickAsset,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("pick_asset_scene_${scene.orderIndex}")
                ) {
                    Text("Find / Upload Asset", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onRegenerateVisuals,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp).testTag("regen_visuals_scene_${scene.orderIndex}")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("REGENERATE VISUALS", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
