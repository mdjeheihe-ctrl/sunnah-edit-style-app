package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.media.BuiltInSfx
import com.example.model.AiTaskState
import com.example.model.RenderJobState
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import com.example.model.VideoQuality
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
fun SubtitlesEditorPanel(
    project: StudioProject,
    subtitles: List<SubtitleCue>,
    onToggleEnabled: (Boolean) -> Unit,
    onTranscribeAudio: () -> Unit,
    onAddCue: () -> Unit,
    onUpdateCue: (SubtitleCue) -> Unit,
    onDeleteCue: (SubtitleCue) -> Unit,
    onImportSrt: (Uri) -> Unit,
    onExportSrt: () -> String
) {
    val context = LocalContext.current
    val srtPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportSrt(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subtitles (${subtitles.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (project.subtitlesEnabled) "On" else "Off", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = project.subtitlesEnabled, onCheckedChange = onToggleEnabled)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onTranscribeAudio,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("transcribe_audio_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("AI Transcribe")
                    }
                    OutlinedButton(
                        onClick = onAddCue,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add subtitle")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { srtPicker.launch(arrayOf("text/*", "application/x-subrip", "*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import SRT")
                    }
                    OutlinedButton(
                        onClick = {
                            val srt = onExportSrt()
                            if (srt.isNotBlank()) {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, srt)
                                }
                                context.startActivity(Intent.createChooser(send, "Export SRT Subtitles"))
                            }
                        },
                        enabled = subtitles.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export SRT")
                    }
                }
            }
        }

        subtitles.forEach { cue ->
            var text by remember(cue.id, cue.text) { mutableStateOf(cue.text) }
            var highlight by remember(cue.id, cue.highlightWord) { mutableStateOf(cue.highlightWord) }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${formatTimeMsPrecise(cue.startMs)} → ${formatTimeMsPrecise(cue.endMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricBlueBright,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteCue(cue) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete subtitle", tint = CinemaRed)
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Caption Text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = highlight,
                        onValueChange = { highlight = it },
                        label = { Text("Highlight Keyword") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SubtitlePosition.entries.forEach { pos ->
                            FilterChip(
                                selected = cue.positionEnum == pos,
                                onClick = { onUpdateCue(cue.copy(position = pos.name)) },
                                label = { Text(pos.label) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                        SubtitleFontStyle.entries.forEach { fs ->
                            FilterChip(
                                selected = cue.fontStyleEnum == fs,
                                onClick = { onUpdateCue(cue.copy(fontStyle = fs.name)) },
                                label = { Text(fs.label.substringBefore(" ")) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { onUpdateCue(cue.copy(text = text, highlightWord = highlight)) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.align(Alignment.End).height(44.dp)
                    ) {
                        Text("Save Cue")
                    }
                }
            }
        }
    }
}

@Composable
fun AudioMixerPanel(
    project: StudioProject,
    isRecordingMic: Boolean,
    micElapsedMs: Long,
    ttsState: AiTaskState,
    onAttachVoiceover: (Uri) -> Unit,
    onAttachMusic: (Uri?) -> Unit,
    onStartMic: () -> Unit,
    onStopMic: () -> Unit,
    onCancelMic: () -> Unit,
    onGenerateTts: (Float) -> Unit,
    onAddSfx: (BuiltInSfx) -> Unit,
    onUpdateAudioMix: (
        bgEnabled: Boolean?,
        voVolume: Float?,
        bgVolume: Float?,
        sfxVolume: Float?,
        ducking: Float?,
        fadeInMs: Long?,
        fadeOutMs: Long?
    ) -> Unit
) {
    val context = LocalContext.current
    val voPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachVoiceover(uri)
    }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachMusic(uri)
    }
    var micPermissionDenied by remember { mutableStateOf(false) }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartMic()
        } else {
            micPermissionDenied = true
        }
    }

    var voVol by remember(project.id, project.voiceoverVolume) { mutableFloatStateOf(project.voiceoverVolume.toFloat()) }
    var bgVol by remember(project.id, project.bgMusicVolume) { mutableFloatStateOf(project.bgMusicVolume.toFloat()) }
    var sfxVol by remember(project.id, project.sfxVolume) { mutableFloatStateOf(project.sfxVolume.toFloat()) }
    var ducking by remember(project.id, project.audioDuckingAmount) { mutableFloatStateOf(project.audioDuckingAmount.toFloat()) }
    var fadeInSec by remember(project.id, project.fadeInMs) { mutableFloatStateOf((project.fadeInMs / 1000f).coerceIn(0f, 5f)) }
    var fadeOutSec by remember(project.id, project.fadeOutMs) { mutableFloatStateOf((project.fadeOutMs / 1000f).coerceIn(0f, 5f)) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Voiceover Creation Card (Mic Recorder + Offline TTS Generator)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Create Voiceover", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Record straight from your microphone or synthesize narration from your project script offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                if (isRecordingMic) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CinemaRedContainer,
                        border = BorderStroke(1.dp, CinemaRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(CinemaRed)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Recording ${formatTimeMs(micElapsedMs)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onStopMic,
                                    colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("stop_mic_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Stop & Attach")
                                }
                                OutlinedButton(
                                    onClick = onCancelMic,
                                    modifier = Modifier.height(48.dp).testTag("cancel_mic_button")
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                micPermissionDenied = false
                                onStartMic()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_mic_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Record Mic Voiceover")
                    }
                }

                if (micPermissionDenied) {
                    Text(
                        "Microphone permission is required to record voiceover. You can upload an audio file or generate TTS below instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CinemaRed
                    )
                }

                MixSlider(
                    label = "TTS Speech Rate",
                    pct = "${String.format("%.2f", speechRate)}x",
                    value = speechRate,
                    max = 1.4f,
                    min = 0.7f
                ) { speechRate = it }

                OutlinedButton(
                    onClick = { onGenerateTts(speechRate) },
                    enabled = project.script.isNotBlank() && ttsState !is AiTaskState.Running,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_tts_button")
                ) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate TTS from Script")
                }

                when (ttsState) {
                    is AiTaskState.Running -> Surface(
                        color = ElectricBlueContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricBlueBright)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(ttsState.status, style = MaterialTheme.typography.bodyMedium, color = ElectricBlueBright)
                        }
                    }
                    is AiTaskState.Success -> Surface(
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(ttsState.message, style = MaterialTheme.typography.bodyMedium, color = EmeraldReady, modifier = Modifier.padding(10.dp))
                    }
                    is AiTaskState.Error -> Surface(
                        color = CinemaRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(ttsState.message, style = MaterialTheme.typography.bodyMedium, color = CinemaRed, modifier = Modifier.padding(10.dp))
                    }
                    AiTaskState.Idle -> {}
                }
            }
        }

        // Track 7 Built-in SFX Quick Add Strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = CinemaRed, modifier = Modifier.size(18.dp))
                    Text("Track 7 Sound Effects", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Text(
                    "Tap to drop a synthesized cue at the current playhead. All cues are mixed into the final MP4.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuiltInSfx.entries.forEach { sfx ->
                        FilterChip(
                            selected = false,
                            onClick = { onAddSfx(sfx) },
                            label = { Text(sfx.label) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.height(48.dp).testTag("add_sfx_${sfx.id}")
                        )
                    }
                }
            }
        }

        // Audio Mixing, Ducking & Fade Envelopes
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Audio Mixing & Fade Envelopes", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Original voiceover is always preserved intact. Ducking lowers background music automatically while narration plays.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { voPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (project.voiceoverUri != null) "Replace VO" else "Upload VO")
                    }
                    OutlinedButton(
                        onClick = { bgPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Custom Music")
                    }
                }
                OutlinedButton(
                    onClick = { onAttachMusic(null) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Use Built-In Ambient Pad")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Background Music Enabled", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = project.bgMusicEnabled,
                        onCheckedChange = { onUpdateAudioMix(it, null, null, null, null, null, null) }
                    )
                }

                MixSlider("Voiceover Volume", "${(voVol * 100).toInt()}%", voVol, 1.5f) { voVol = it }
                MixSlider("Background Music Volume", "${(bgVol * 100).toInt()}%", bgVol, 1.5f) { bgVol = it }
                MixSlider("Sound Effects Volume", "${(sfxVol * 100).toInt()}%", sfxVol, 1.5f) { sfxVol = it }
                MixSlider("Auto-Ducking Strength", "${(ducking * 100).toInt()}%", ducking, 1f) { ducking = it }
                MixSlider("Fade-In Duration", "${String.format("%.1f", fadeInSec)}s", fadeInSec, 5f) { fadeInSec = it }
                MixSlider("Fade-Out Duration", "${String.format("%.1f", fadeOutSec)}s", fadeOutSec, 5f) { fadeOutSec = it }

                Button(
                    onClick = {
                        onUpdateAudioMix(
                            null,
                            voVol,
                            bgVol,
                            sfxVol,
                            ducking,
                            (fadeInSec * 1000f).toLong(),
                            (fadeOutSec * 1000f).toLong()
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_audio_mix_button")
                ) {
                    Text("Save Audio Mix")
                }
            }
        }
    }
}

@Composable
private fun MixSlider(
    label: String,
    pct: String,
    value: Float,
    max: Float,
    min: Float = 0f,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(pct, style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = ElectricBlueBright, activeTrackColor = ElectricBlue)
        )
    }
}

@Composable
fun ExportRenderPanel(
    project: StudioProject,
    sceneCount: Int,
    renderState: RenderJobState,
    onStartExport: (VideoQuality) -> Unit,
    onCancelExport: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember(project.quality) { mutableStateOf(project.qualityEnum) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Render & MP4 Export", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(
                "${project.videoFormatEnum.label} (${project.videoFormatEnum.ratioLabel}) • $sceneCount timeline clips • H.264 / AAC",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioPanelElevated,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Remote FFmpeg cloud rendering is not configured. Using real hardware-accelerated Media3 Transformer on this device (720p & 1080p MP4).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoQuality.entries.forEach { q ->
                    FilterChip(
                        selected = selectedQuality == q,
                        onClick = { selectedQuality = q },
                        label = { Text(q.label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            when (renderState) {
                is RenderJobState.Idle -> {
                    Button(
                        onClick = { onStartExport(selectedQuality) },
                        enabled = sceneCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("export_mp4_button")
                    ) {
                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Render & Save MP4 (${selectedQuality.shortLabel})")
                    }
                }
                is RenderJobState.Rendering -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(renderState.stage, style = MaterialTheme.typography.bodyMedium, color = ElectricBlueBright)
                            Text("${renderState.progressPercent}%", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                        LinearProgressIndicator(
                            progress = { renderState.progressPercent / 100f },
                            color = ElectricBlue,
                            trackColor = StudioBorder,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        OutlinedButton(
                            onClick = onCancelExport,
                            border = BorderStroke(1.dp, CinemaRed),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cancel_export_button")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = CinemaRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Render", color = CinemaRed)
                        }
                    }
                }
                is RenderJobState.Completed -> {
                    Surface(shape = RoundedCornerShape(10.dp), color = EmeraldContainer) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldReady)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("MP4 Saved to Movies/AIVideoStudio", color = EmeraldReady, style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                "${formatTimeMs(renderState.durationMs)} • ${formatBytes(renderState.outputSizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!renderState.galleryUri.isNullOrBlank()) {
                                    Button(
                                        onClick = {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, Uri.parse(renderState.galleryUri))
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share MP4"))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.Black)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share MP4", color = Color.Black)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onStartExport(selectedQuality) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Re-Export")
                                }
                            }
                        }
                    }
                }
                is RenderJobState.Failed -> {
                    Surface(shape = RoundedCornerShape(10.dp), color = CinemaRedContainer) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Render Failed: ${renderState.message}", style = MaterialTheme.typography.bodyMedium, color = CinemaRed)
                            Button(
                                onClick = { onStartExport(selectedQuality) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Retry Export")
                            }
                        }
                    }
                }
            }
        }
    }
}
