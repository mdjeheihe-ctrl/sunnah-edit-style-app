package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.SavedStudioDefaults
import com.example.data.ServiceConfigStatus
import com.example.data.ServiceStatusKind
import com.example.data.TemplatesCatalog
import com.example.model.BuiltInTemplatePreset
import com.example.model.EditingStyle
import com.example.model.ExportJobStatus
import com.example.model.ExportRecord
import com.example.model.MediaAssetType
import com.example.model.MediaLibraryItem
import com.example.model.StudioProject
import com.example.model.StudioTemplate
import com.example.model.VideoQuality
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimeMs
import com.example.ui.components.formatTimestampShort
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
fun MyProjectsScreen(
    projects: List<StudioProject>,
    onOpenProject: (StudioProject) -> Unit,
    onDuplicateProject: (StudioProject) -> Unit,
    onDeleteProject: (StudioProject) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("My Projects", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                "All projects autosave to your private cloud workspace.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        if (projects.isEmpty()) {
            item {
                EmptyStateCard("No saved projects", "Tap New Project to start building your first video.")
            }
        } else {
            items(projects, key = { it.id }) { project ->
                ProjectListCard(
                    project = project,
                    onClick = { onOpenProject(project) },
                    trailing = {
                        Row {
                            IconButton(
                                onClick = { onDuplicateProject(project) },
                                modifier = Modifier.testTag("duplicate_project_${project.id}")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate project", tint = TextSecondary)
                            }
                            IconButton(
                                onClick = { onDeleteProject(project) },
                                modifier = Modifier.testTag("delete_project_${project.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = CinemaRed)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun MediaLibraryScreen(
    items: List<MediaLibraryItem>,
    onUploadAsset: (Uri, MediaAssetType) -> Unit,
    onDeleteAsset: (MediaLibraryItem) -> Unit
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadAsset(uri, MediaAssetType.IMAGE)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadAsset(uri, MediaAssetType.SCREEN_RECORDING)
    }
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onUploadAsset(uri, MediaAssetType.AUDIO)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Media Library", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                "Upload images, screenshots, screen recordings, voiceovers & music.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("library_upload_image")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Image")
                }
                OutlinedButton(
                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("library_upload_video")
                ) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Video")
                }
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("library_upload_audio")
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Audio")
                }
            }
        }

        if (items.isEmpty()) {
            item {
                EmptyStateCard("Media library is empty", "Uploaded clips, AI images, and downloaded stock media appear here.")
            }
        } else {
            items(items, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioPanel,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioPanelElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            when (item.assetTypeEnum) {
                                MediaAssetType.AUDIO, MediaAssetType.SFX ->
                                    Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = ElectricBlueBright)
                                else -> AsyncImage(
                                    model = item.uri,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.assetTypeEnum.label} • ${item.source} • ${formatBytes(item.sizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1
                            )
                            Text(item.license, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        IconButton(onClick = { onDeleteAsset(item) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove media", tint = CinemaRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TemplatesScreen(
    customTemplates: List<StudioTemplate>,
    onUsePreset: (BuiltInTemplatePreset) -> Unit,
    onDeleteTemplate: (StudioTemplate) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Templates", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                "Start fast with production-tuned aspect ratios, pacing, and audio ducking.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        items(TemplatesCatalog.builtInPresets, key = { it.id }) { preset ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(preset.name, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                        Text("${preset.format.ratioLabel} • ${preset.quality.shortLabel}", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(preset.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onUsePreset(preset) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.height(48.dp).testTag("use_template_${preset.id}")
                    ) {
                        Text("Use Template")
                    }
                }
            }
        }
        if (customTemplates.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Your Saved Presets", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            items(customTemplates, key = { it.id }) { tpl ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioPanel,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                "${tpl.formatEnum.ratioLabel} • ${tpl.editingStyleEnum.label} • Ducking ${(tpl.audioDuckingAmount * 100).toInt()}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = { onDeleteTemplate(tpl) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete template", tint = CinemaRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExportHistoryScreen(
    exports: List<ExportRecord>,
    onDeleteExport: (ExportRecord) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Export History", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                "Finished MP4 reels are saved to Movies/AIVideoStudio on your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        if (exports.isEmpty()) {
            item {
                EmptyStateCard("No exports yet", "Render any project from the Timeline or Export stage to see it here.")
            }
        } else {
            items(exports, key = { it.id }) { rec ->
                val badgeColors = when (rec.statusEnum) {
                    ExportJobStatus.COMPLETED -> EmeraldContainer to EmeraldReady
                    ExportJobStatus.FAILED -> CinemaRedContainer to CinemaRed
                    else -> AmberContainer to AmberWarning
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioPanel,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(badgeColors.first),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = badgeColors.second
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.projectName, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                "${rec.formatEnum.ratioLabel} • ${rec.qualityEnum.shortLabel} • ${formatTimeMs(rec.durationMs)} • ${formatBytes(rec.sizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Text(
                                "${rec.statusEnum.label} • ${formatTimestampShort(rec.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColors.second
                            )
                            if (!rec.errorMessage.isNullOrBlank()) {
                                Text(rec.errorMessage, style = MaterialTheme.typography.labelSmall, color = CinemaRed)
                            }
                        }
                        if (!rec.galleryUri.isNullOrBlank()) {
                            IconButton(onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, Uri.parse(rec.galleryUri))
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Share Exported MP4"))
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share MP4", tint = ElectricBlueBright)
                            }
                        }
                        IconButton(onClick = { onDeleteExport(rec) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove export log", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    userEmail: String?,
    defaults: SavedStudioDefaults,
    serviceStatuses: List<ServiceConfigStatus>,
    onSaveDefaults: (SavedStudioDefaults) -> Unit,
    onSignOut: () -> Unit
) {
    var quality by remember(defaults) { mutableStateOf(defaults.defaultQuality) }
    var style by remember(defaults) { mutableStateOf(defaults.defaultStyle) }
    var voVol by remember(defaults) { mutableFloatStateOf(defaults.voiceoverVolume) }
    var bgVol by remember(defaults) { mutableFloatStateOf(defaults.bgMusicVolume) }
    var ducking by remember(defaults) { mutableFloatStateOf(defaults.audioDuckingAmount) }
    var autoSubs by remember(defaults) { mutableStateOf(defaults.autoSubtitles) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings & Services", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                userEmail ?: "Signed in with Google",
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricBlueBright
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Default Studio Preferences", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoQuality.entries.forEach { q ->
                            val sel = quality == q
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) ElectricBlueContainer else StudioPanelElevated,
                                border = BorderStroke(1.dp, if (sel) ElectricBlue else StudioBorder),
                                modifier = Modifier.clickable { quality = q }.padding(0.dp)
                            ) {
                                Text(q.shortLabel, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = Color.White)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditingStyle.entries.forEach { s ->
                            val sel = style == s
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) ElectricBlueContainer else StudioPanelElevated,
                                border = BorderStroke(1.dp, if (sel) ElectricBlue else StudioBorder),
                                modifier = Modifier.clickable { style = s }
                            ) {
                                Text(s.label.substringBefore(" "), modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                    SliderLabel("Default Voiceover Volume", voVol) { voVol = it }
                    SliderLabel("Default Background Music Volume", bgVol) { bgVol = it }
                    SliderLabel("Default Audio Ducking", ducking, max = 1f) { ducking = it }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Subtitles by Default", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                        Switch(checked = autoSubs, onCheckedChange = { autoSubs = it })
                    }
                    Button(
                        onClick = {
                            onSaveDefaults(
                                SavedStudioDefaults(
                                    defaultQuality = quality,
                                    defaultStyle = style,
                                    voiceoverVolume = voVol,
                                    bgMusicVolume = bgVol,
                                    audioDuckingAmount = ducking,
                                    autoSubtitles = autoSubs
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_settings_button")
                    ) {
                        Text("Save Defaults")
                    }
                }
            }
        }

        item {
            Text("API & Engine Status", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                "No simulated services. Configure optional stock API keys in the AI Studio Secrets panel (never paste secrets in the app).",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        items(serviceStatuses, key = { it.name }) { item ->
            val (icon, tint, bg) = when (item.status) {
                ServiceStatusKind.CONFIGURED -> Triple(Icons.Rounded.CheckCircle, EmeraldReady, EmeraldContainer)
                ServiceStatusKind.OPTIONAL_MISSING -> Triple(Icons.Rounded.WarningAmber, AmberWarning, AmberContainer)
                ServiceStatusKind.UNAVAILABLE -> Triple(Icons.Rounded.ErrorOutline, CinemaRed, CinemaRedContainer)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(item.purpose, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CinemaRed),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, tint = CinemaRed, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", color = CinemaRed)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SliderLabel(label: String, value: Float, max: Float = 1.5f, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..max,
            colors = SliderDefaults.colors(thumbColor = ElectricBlueBright, activeTrackColor = ElectricBlue)
        )
    }
}

@Composable
private fun EmptyStateCard(title: String, message: String) {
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
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
