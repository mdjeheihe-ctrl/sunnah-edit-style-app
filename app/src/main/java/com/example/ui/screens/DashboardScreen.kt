package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ExportJobStatus
import com.example.model.ExportRecord
import com.example.model.MediaLibraryItem
import com.example.model.ProjectStatus
import com.example.model.RenderJobState
import com.example.model.StudioProject
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CinemaRed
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
fun DashboardScreen(
    projects: List<StudioProject>,
    mediaItems: List<MediaLibraryItem>,
    exports: List<ExportRecord>,
    renderState: RenderJobState,
    userDisplayName: String,
    onCreateNew: () -> Unit,
    onOpenProject: (StudioProject) -> Unit,
    onBrowseTemplates: () -> Unit,
    onOpenExports: () -> Unit
) {
    val totalStorageBytes = mediaItems.sumOf { it.sizeBytes } + exports.sumOf { it.sizeBytes }
    val storageQuotaBytes = 500L * 1024L * 1024L // 500 MB local studio budget indicator
    val storageFraction = (totalStorageBytes.toFloat() / storageQuotaBytes.toFloat()).coerceIn(0f, 1f)
    val completedExports = exports.count { it.statusEnum == ExportJobStatus.COMPLETED }
    val activeQueueCount = exports.count {
        it.statusEnum == ExportJobStatus.QUEUED || it.statusEnum == ExportJobStatus.RENDERING
    } + if (renderState is RenderJobState.Rendering) 1 else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                color = StudioPanel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(ElectricBlueContainer, StudioPanel, StudioPanelElevated)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            text = "WELCOME BACK, ${userDisplayName.uppercase().take(18)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlueBright
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "AI Video Studio",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Script to storyboard, visual assets, 7-track editable timeline, and hardware MP4 export.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onCreateNew,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_new_project_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("New Project", maxLines = 1)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable(onClick = onBrowseTemplates)
                                    .testTag("dashboard_templates_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = ElectricBlueBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Templates", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Studio metrics strip (Storage & Processing Queue)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Storage,
                    iconTint = ElectricBlueBright,
                    label = "STORAGE USED",
                    value = formatBytes(totalStorageBytes),
                    sub = "${mediaItems.size} media • $completedExports MP4s",
                    progress = storageFraction
                )
                MetricCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenExports),
                    icon = Icons.Rounded.CloudQueue,
                    iconTint = if (activeQueueCount > 0) AmberWarning else EmeraldReady,
                    label = "RENDER QUEUE",
                    value = if (renderState is RenderJobState.Rendering) "${renderState.progressPercent}%" else "$activeQueueCount Active",
                    sub = if (renderState is RenderJobState.Rendering) renderState.stage else "$completedExports completed"
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Projects",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "${projects.size} total",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }

        if (projects.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioPanel,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Create your first video project with a narration script and voiceover to launch the AI storyboard workflow.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(projects.take(10), key = { it.id }) { project ->
                ProjectListCard(project = project, onClick = { onOpenProject(project) })
            }
        }
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sub: String,
    progress: Float? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                sub,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress != null) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = ElectricBlue,
                    trackColor = StudioBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
fun ProjectListCard(
    project: StudioProject,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 86.dp, height = 60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioPanelElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!project.thumbnailUri.isNullOrBlank()) {
                    AsyncImage(
                        model = project.thumbnailUri,
                        contentDescription = "${project.name} thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = project.videoFormatEnum.ratioLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${project.editingStyleEnum.label} • ${project.sceneCount} scenes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusChip(status = project.statusEnum)
                    Text(
                        text = formatTimestampShort(project.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            if (trailing != null) {
                trailing()
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Open project",
                    tint = ElectricBlueBright,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun StatusChip(status: ProjectStatus) {
    val (bg, fg) = when (status) {
        ProjectStatus.EXPORTED -> EmeraldContainer to EmeraldReady
        ProjectStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to CinemaRed
        ProjectStatus.RENDERING -> Color(0xFF3B2808) to AmberWarning
        ProjectStatus.STORYBOARD_READY, ProjectStatus.ASSEMBLED -> ElectricBlueContainer to ElectricBlueBright
        else -> StudioPanelElevated to TextSecondary
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (status == ProjectStatus.EXPORTED) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
            }
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
