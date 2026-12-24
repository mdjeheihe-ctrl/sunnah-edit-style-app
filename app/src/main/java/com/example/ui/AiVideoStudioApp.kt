package com.example.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.NavSection
import com.example.ui.components.AssetDiscoveryDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorWorkspaceScreen
import com.example.ui.screens.ExportHistoryScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.NewProjectScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.TextMuted

private fun NavSection.icon(): ImageVector = when (this) {
    NavSection.DASHBOARD -> Icons.Rounded.Dashboard
    NavSection.NEW_PROJECT -> Icons.Rounded.AddBox
    NavSection.MY_PROJECTS -> Icons.Rounded.Folder
    NavSection.MEDIA_LIBRARY -> Icons.Rounded.PermMedia
    NavSection.TEMPLATES -> Icons.Rounded.AutoAwesome
    NavSection.EXPORTS -> Icons.Rounded.History
    NavSection.SETTINGS -> Icons.Rounded.Settings
}

@Composable
fun AiVideoStudioApp(
    userId: String,
    userDisplayName: String,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val application = LocalContext.current.applicationContext as Application
    val viewModel: StudioAppViewModel = viewModel(
        key = userId,
        factory = StudioAppViewModel.provideFactory(application, userId)
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val mediaItems by viewModel.mediaLibrary.collectAsStateWithLifecycle()
    val exports by viewModel.exportHistory.collectAsStateWithLifecycle()
    val templates by viewModel.savedTemplates.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    val activeProject = state.activeProject

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBlack)
    ) {
        val useRail = maxWidth >= 760.dp
        val showPrimaryNav = activeProject == null

        Scaffold(
            containerColor = StudioBlack,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showPrimaryNav && !useRail) {
                    val primaryTabs = listOf(
                        NavSection.DASHBOARD,
                        NavSection.NEW_PROJECT,
                        NavSection.MY_PROJECTS,
                        NavSection.MEDIA_LIBRARY,
                        NavSection.EXPORTS
                    )
                    NavigationBar(containerColor = StudioPanel) {
                        primaryTabs.forEach { section ->
                            NavigationBarItem(
                                selected = state.navSection == section,
                                onClick = { viewModel.navigateTo(section) },
                                icon = { Icon(section.icon(), contentDescription = section.label) },
                                label = { Text(section.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showPrimaryNav && useRail) {
                    NavigationRail(
                        containerColor = StudioPanel,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavSection.entries.forEach { section ->
                            NavigationRailItem(
                                selected = state.navSection == section,
                                onClick = { viewModel.navigateTo(section) },
                                icon = { Icon(section.icon(), contentDescription = section.label) },
                                label = { Text(section.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Compact secondary nav strip on mobile for Templates & Settings
                    if (showPrimaryNav && !useRail) {
                        Surface(color = StudioPanel) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(NavSection.TEMPLATES, NavSection.SETTINGS).forEach { sec ->
                                    val selected = state.navSection == sec
                                    androidx.compose.material3.FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(sec) },
                                        label = { Text(sec.label) },
                                        leadingIcon = {
                                            Icon(sec.icon(), contentDescription = null, modifier = Modifier.width(16.dp))
                                        },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (activeProject != null) {
                        EditorWorkspaceScreen(
                            state = state,
                            project = activeProject,
                            videoPlayer = viewModel.previewVideoPlayer,
                            onBack = { viewModel.closeEditor() },
                            onSelectStage = { viewModel.setEditorStage(it) },
                            onSwitchMode = { viewModel.switchEditingMode(it) },
                            onSaveTemplate = { n, d -> viewModel.saveProjectAsTemplate(n, d) },
                            onUpdateBrief = { n, t, s, f, st, q, l ->
                                viewModel.updateProjectBrief(n, t, s, f, st, q, l)
                            },
                            onAnalyzeScript = { viewModel.analyzeScriptAndBuildStoryboard() },
                            onRegenerateSceneVisuals = { viewModel.regenerateSelectedSceneVisuals(it) },
                            onOpenAssetPicker = { viewModel.openAssetPickerForScene(it) },
                            onToggleApproveScene = { sc -> viewModel.updateScene(sc.copy(approved = !sc.approved)) },
                            onTogglePlay = { viewModel.togglePlayPause() },
                            onSeek = { viewModel.seekTo(it) },
                            onToggleFullscreen = { viewModel.toggleFullscreenPreview(it) },
                            onSelectScene = { viewModel.selectScene(it) },
                            onSelectSubtitle = { viewModel.selectSubtitle(it) },
                            onUndo = { viewModel.undo() },
                            onRedo = { viewModel.redo() },
                            onAddClip = { viewModel.addTimelineClip(it) },
                            onSplitScene = { viewModel.splitSceneAtPlayhead(it) },
                            onDuplicateScene = { viewModel.duplicateScene(it) },
                            onDeleteScene = { viewModel.deleteScene(it) },
                            onUpdateScene = { viewModel.updateScene(it) },
                            onMoveOrder = { sc, earlier -> viewModel.moveSceneOrder(sc, earlier) },
                            onRebuildVideo = { viewModel.rebuildVideoTimeline() },
                            onToggleSubtitles = { viewModel.toggleSubtitlesEnabled(it) },
                            onTranscribeAudio = { viewModel.transcribeVoiceoverSubtitles() },
                            onAddSubtitle = { viewModel.addEmptySubtitleAtPlayhead() },
                            onUpdateSubtitle = { viewModel.upsertSubtitle(it) },
                            onDeleteSubtitle = { viewModel.deleteSubtitle(it) },
                            onImportSrt = { viewModel.importSrtFromUri(it) },
                            onExportSrt = { viewModel.exportSrtToShare() },
                            onAttachVoiceover = { viewModel.attachVoiceover(it) },
                            onAttachMusic = { viewModel.attachBackgroundMusic(it) },
                            onAutoFillStock = { viewModel.autoFillMissingScenesWithStock() },
                            onStartMic = { viewModel.startMicRecording() },
                            onStopMic = { viewModel.stopMicRecordingAndAttach() },
                            onCancelMic = { viewModel.cancelMicRecording() },
                            onGenerateTts = { rate -> viewModel.generateTtsVoiceover(rate) },
                            onAddSfx = { sfx -> viewModel.addBuiltInSfxCue(sfx) },
                            onUpdateAudioMix = { bgOn, vo, bg, sfx, duck, fi, fo ->
                                viewModel.updateAudioMix(bgOn, vo, bg, sfx, duck, fi, fo)
                            },
                            onStartExport = { viewModel.startMp4Export(it) },
                            onCancelExport = { viewModel.cancelExport() }
                        )
                    } else {
                        when (state.navSection) {
                            NavSection.DASHBOARD -> DashboardScreen(
                                projects = projects,
                                mediaItems = mediaItems,
                                exports = exports,
                                renderState = state.renderJobState,
                                userDisplayName = userDisplayName,
                                onCreateNew = { viewModel.navigateTo(NavSection.NEW_PROJECT) },
                                onOpenProject = { viewModel.openProject(it) },
                                onBrowseTemplates = { viewModel.navigateTo(NavSection.TEMPLATES) },
                                onOpenExports = { viewModel.navigateTo(NavSection.EXPORTS) }
                            )
                            NavSection.NEW_PROJECT -> NewProjectScreen(
                                defaultQuality = state.defaultPrefs.defaultQuality,
                                defaultStyle = state.defaultPrefs.defaultStyle,
                                onCreateProject = { n, t, s, f, st, q, l, uri, voName, dur, aiNow ->
                                    viewModel.createProject(n, t, s, f, st, q, l, uri, voName, dur, aiNow)
                                }
                            )
                            NavSection.MY_PROJECTS -> MyProjectsScreen(
                                projects = projects,
                                onOpenProject = { viewModel.openProject(it) },
                                onDuplicateProject = { viewModel.duplicateProject(it) },
                                onDeleteProject = { viewModel.deleteProject(it) }
                            )
                            NavSection.MEDIA_LIBRARY -> MediaLibraryScreen(
                                items = mediaItems,
                                onUploadAsset = { uri, type -> viewModel.uploadMediaToLibrary(uri, type) },
                                onDeleteAsset = { viewModel.deleteMediaLibraryItem(it) }
                            )
                            NavSection.TEMPLATES -> TemplatesScreen(
                                customTemplates = templates,
                                onUsePreset = { viewModel.createFromTemplate(it) },
                                onDeleteTemplate = { viewModel.deleteTemplate(it) }
                            )
                            NavSection.EXPORTS -> ExportHistoryScreen(
                                exports = exports,
                                onDeleteExport = { viewModel.deleteExportRecord(it) }
                            )
                            NavSection.SETTINGS -> SettingsScreen(
                                userEmail = userEmail,
                                defaults = state.defaultPrefs,
                                serviceStatuses = state.serviceStatuses,
                                onSaveDefaults = { viewModel.saveUserDefaults(it) },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    // Asset Discovery Dialog when a scene is active
    val stockScene = state.activeStockSceneId?.let { id -> state.scenes.firstOrNull { it.id == id } }
    if (stockScene != null) {
        AssetDiscoveryDialog(
            scene = stockScene,
            stockState = state.stockSearchState,
            imageGenState = state.imageGenState,
            onDismiss = { viewModel.closeAssetPicker() },
            onSearchStock = { viewModel.searchStockForQuery(it) },
            onSelectStock = { viewModel.applyStockResultToScene(stockScene, it) },
            onGenerateAiImage = { prompt -> viewModel.generateAiImageForScene(stockScene, prompt) },
            onAttachLocalMedia = { uri, type -> viewModel.attachLocalMediaToScene(stockScene, uri, type) },
            onKeepPlaceholder = { viewModel.keepSceneAsPlaceholder(stockScene) }
        )
    }
}
