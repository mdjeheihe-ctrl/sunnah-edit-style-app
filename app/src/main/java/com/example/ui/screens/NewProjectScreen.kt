package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.media.MediaMetadataHelper
import com.example.model.EditingStyle
import com.example.model.VideoFormat
import com.example.model.VideoQuality
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewProjectScreen(
    defaultQuality: VideoQuality,
    defaultStyle: EditingStyle,
    onCreateProject: (
        name: String,
        topic: String,
        script: String,
        format: VideoFormat,
        style: EditingStyle,
        quality: VideoQuality,
        language: String,
        voiceoverUri: Uri?,
        voiceoverName: String?,
        voiceoverDurationMs: Long,
        runAiNow: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var script by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(VideoFormat.LANDSCAPE_16_9) }
    var selectedStyle by remember { mutableStateOf(defaultStyle) }
    var selectedQuality by remember { mutableStateOf(defaultQuality) }
    var language by remember { mutableStateOf("English") }

    var voiceoverUri by remember { mutableStateOf<Uri?>(null) }
    var voiceoverName by remember { mutableStateOf<String?>(null) }
    var voiceoverDurationMs by remember { mutableLongStateOf(0L) }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            MediaMetadataHelper.takePersistableReadPermission(context, uri)
            voiceoverUri = uri
            scope.launch {
                val meta = MediaMetadataHelper.readMetadata(context, uri)
                voiceoverName = meta.displayName
                voiceoverDurationMs = meta.durationMs
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricBlue,
        unfocusedBorderColor = StudioBorder,
        focusedContainerColor = StudioPanel,
        unfocusedContainerColor = StudioPanel,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = ElectricBlueBright,
        unfocusedLabelColor = TextSecondary
    )

    val languages = listOf("English", "Hindi", "Bengali", "Spanish", "Arabic")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "New Video Project",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
            Text(
                text = "Import your script and voiceover to build an AI-planned storyboard and editable timeline.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("A. Project Name") },
            placeholder = { Text("e.g., How Solar Panels Actually Work") },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_project_name_input")
        )

        OutlinedTextField(
            value = topic,
            onValueChange = { topic = it },
            label = { Text("B. Video Topic") },
            placeholder = { Text("Main theme, audience & visual tone") },
            colors = fieldColors,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_project_topic_input")
        )

        OutlinedTextField(
            value = script,
            onValueChange = { script = it },
            label = { Text("C. Full Narration Script") },
            placeholder = { Text("Paste your complete voiceover script here...") },
            minLines = 5,
            maxLines = 12,
            colors = fieldColors,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_project_script_input")
        )

        // D. Voiceover Audio Upload
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { audioLauncher.launch(arrayOf("audio/*")) }
                .testTag("upload_voiceover_button")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (voiceoverUri != null) Icons.Rounded.AudioFile else Icons.Rounded.UploadFile,
                    contentDescription = "Upload voiceover audio",
                    tint = ElectricBlueBright,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = voiceoverName ?: "D. Upload Voiceover Audio (MP3 / WAV / M4A)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = if (voiceoverDurationMs > 0L) {
                            "Duration: ${formatTimeMs(voiceoverDurationMs)} • Original voiceover preserved"
                        } else {
                            "Optional now — scenes will sync precisely once attached"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // E. Video Format
        SectionLabel("E. Video Format")
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            VideoFormat.entries.forEach { format ->
                val selected = selectedFormat == format
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) ElectricBlueContainer else StudioPanel,
                    border = BorderStroke(1.dp, if (selected) ElectricBlue else StudioBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .clickable { selectedFormat = format }
                        .testTag("format_${format.name}")
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(format.ratioLabel, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(
                            format.label.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) ElectricBlueBright else TextMuted
                        )
                    }
                }
            }
        }

        // F. Editing Style
        SectionLabel("F. Editing Style")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditingStyle.entries.forEach { style ->
                val selected = selectedStyle == style
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) ElectricBlueContainer else StudioPanel,
                    border = BorderStroke(1.dp, if (selected) ElectricBlue else StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedStyle = style }
                        .testTag("style_${style.name}")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(style.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(style.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }

        // G. Video Quality (Honest 4K note)
        SectionLabel("G. Export Quality")
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            VideoQuality.entries.forEach { quality ->
                val selected = selectedQuality == quality
                FilterChip(
                    selected = selected,
                    onClick = { selectedQuality = quality },
                    label = { Text(quality.shortLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = ElectricBlueBright
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("quality_${quality.name}")
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = StudioPanelElevated,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "4K export requires an external cloud FFmpeg render server (not configured). On-device Media3 supports 720p & 1080p MP4.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // H. Language
        SectionLabel("H. Narration Language")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            languages.forEach { lang ->
                FilterChip(
                    selected = language == lang,
                    onClick = { language = lang },
                    label = { Text(lang) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = ElectricBlueBright
                    ),
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = {
                    onCreateProject(
                        name.ifBlank { topic.ifBlank { "Untitled Video" } },
                        topic,
                        script,
                        selectedFormat,
                        selectedStyle,
                        selectedQuality,
                        language,
                        voiceoverUri,
                        voiceoverName,
                        voiceoverDurationMs,
                        false
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("save_draft_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Draft")
            }

            Button(
                onClick = {
                    onCreateProject(
                        name.ifBlank { topic.ifBlank { "Untitled Video" } },
                        topic,
                        script,
                        selectedFormat,
                        selectedStyle,
                        selectedQuality,
                        language,
                        voiceoverUri,
                        voiceoverName,
                        voiceoverDurationMs,
                        true
                    )
                },
                enabled = script.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .weight(1.3f)
                    .height(52.dp)
                    .testTag("create_and_analyze_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Analyze with AI")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = ElectricBlueBright
    )
}
