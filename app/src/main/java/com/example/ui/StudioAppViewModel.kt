package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.ai.StudioAiService
import com.example.data.SavedStudioDefaults
import com.example.data.ServiceConfigStatus
import com.example.data.StudioPreferences
import com.example.data.StudioRepository
import com.example.data.TemplatesCatalog
import com.example.media.AmbientAudioGenerator
import com.example.media.BuiltInSfx
import com.example.media.MediaMetadataHelper
import com.example.media.SfxLibrary
import com.example.media.SrtHelper
import com.example.media.StockMediaClient
import com.example.media.StudioExportEngine
import com.example.media.TtsVoiceoverGenerator
import com.example.media.VoiceoverRecorder
import com.example.model.AiTaskState
import com.example.model.AnimationPreset
import com.example.model.AssetStatus
import com.example.model.BuiltInTemplatePreset
import com.example.model.EditingStyle
import com.example.model.EditorStage
import com.example.model.ExportJobStatus
import com.example.model.ExportRecord
import com.example.model.MediaAssetType
import com.example.model.MediaLibraryItem
import com.example.model.NavSection
import com.example.model.ProjectStatus
import com.example.model.RenderJobState
import com.example.model.SceneAssetType
import com.example.model.SceneClip
import com.example.model.StockMediaResult
import com.example.model.StockSearchState
import com.example.model.StudioProject
import com.example.model.StudioTemplate
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import com.example.model.TransitionPreset
import com.example.model.VideoFormat
import com.example.model.VideoQuality
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class EditorSnapshot(
    val scenes: List<SceneClip>,
    val subtitles: List<SubtitleCue>
)

data class StudioUiState(
    val navSection: NavSection = NavSection.DASHBOARD,
    val activeProject: StudioProject? = null,
    val editorStage: EditorStage = EditorStage.BRIEF,
    val scenes: List<SceneClip> = emptyList(),
    val subtitles: List<SubtitleCue> = emptyList(),
    val selectedSceneId: String? = null,
    val selectedSubtitleId: String? = null,
    val playheadMs: Long = 0L,
    val totalDurationMs: Long = 15_000L,
    val isPlaying: Boolean = false,
    val fullscreenPreview: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val aiTaskState: AiTaskState = AiTaskState.Idle,
    val imageGenState: AiTaskState = AiTaskState.Idle,
    val autoFillState: AiTaskState = AiTaskState.Idle,
    val ttsState: AiTaskState = AiTaskState.Idle,
    val isRecordingMic: Boolean = false,
    val micElapsedMs: Long = 0L,
    val isStockConfigured: Boolean = false,
    val activeStockProviderLabel: String = "",
    val stockSearchState: StockSearchState = StockSearchState.Idle,
    val renderJobState: RenderJobState = RenderJobState.Idle,
    val activeStockSceneId: String? = null,
    val snackbarMessage: String? = null,
    val defaultPrefs: SavedStudioDefaults = SavedStudioDefaults(),
    val serviceStatuses: List<ServiceConfigStatus> = TemplatesCatalog.serviceStatuses(),
    val exportedSrtPreview: String? = null
)

class StudioAppViewModel(
    application: Application,
    private val userId: String
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = StudioRepository(appContext)
    private val preferences = StudioPreferences(appContext)
    private val aiService = StudioAiService()
    private val stockClient = StockMediaClient()
    private val exportEngine = StudioExportEngine(appContext)

    val projects: StateFlow<List<StudioProject>> = repository.observeProjects(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaLibrary: StateFlow<List<MediaLibraryItem>> = repository.observeMedia(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val exportHistory: StateFlow<List<ExportRecord>> = repository.observeExports(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedTemplates: StateFlow<List<StudioTemplate>> = repository.observeTemplates(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(
        StudioUiState(
            isStockConfigured = stockClient.isAnyProviderConfigured,
            activeStockProviderLabel = stockClient.activeProvidersLabel
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    // Live ExoPlayers for synchronized timeline preview (video clip + voiceover + BGM + SFX)
    val previewVideoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val voiceoverPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val bgMusicPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }
    private val sfxPreviewPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val voiceoverRecorder = VoiceoverRecorder(appContext)

    private var scenesJob: Job? = null
    private var subtitlesJob: Job? = null
    private var playbackTickerJob: Job? = null
    private var micTickerJob: Job? = null
    private var lastTriggeredSfxIds = mutableSetOf<String>()
    private var currentLoadedVideoUri: String? = null
    private var currentLoadedVoUri: String? = null
    private var currentLoadedBgUri: String? = null

    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()

    init {
        if (repository.isLocalMode) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Offline mode: Firebase isn't set up in this build, so projects are saved on this device and AI features are unavailable."
                )
            }
        }
        viewModelScope.launch {
            preferences.defaultsFlow.collect { defaults ->
                _uiState.update { it.copy(defaultPrefs = defaults) }
            }
        }
        viewModelScope.launch {
            projects.collect { list ->
                val activeId = _uiState.value.activeProject?.id ?: return@collect
                val updated = list.firstOrNull { it.id == activeId }
                if (updated != null) {
                    _uiState.update { it.copy(activeProject = updated) }
                    syncAudioPlayersWithProject(updated)
                }
            }
        }
    }

    fun navigateTo(section: NavSection) {
        pausePreview()
        _uiState.update {
            it.copy(
                navSection = section,
                activeProject = if (section != NavSection.NEW_PROJECT && it.activeProject != null && section != it.navSection) null else it.activeProject,
                fullscreenPreview = false
            )
        }
    }

    fun closeEditor() {
        pausePreview()
        scenesJob?.cancel()
        subtitlesJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                activeProject = null,
                scenes = emptyList(),
                subtitles = emptyList(),
                selectedSceneId = null,
                selectedSubtitleId = null,
                playheadMs = 0L,
                canUndo = false,
                canRedo = false,
                fullscreenPreview = false,
                activeStockSceneId = null,
                stockSearchState = StockSearchState.Idle
            )
        }
    }

    fun setEditorStage(stage: EditorStage) {
        _uiState.update { it.copy(editorStage = stage) }
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            repository.updateProject(proj.id, mapOf("currentStage" to stage.index.toLong()))
        }
    }

    fun openProject(project: StudioProject, stage: EditorStage? = null) {
        pausePreview()
        scenesJob?.cancel()
        subtitlesJob?.cancel()
        undoStack.clear()
        redoStack.clear()

        val initialStage = stage ?: EditorStage.entries.firstOrNull { it.index == project.currentStage.toInt() }
            ?: EditorStage.STORYBOARD

        _uiState.update {
            it.copy(
                activeProject = project,
                editorStage = initialStage,
                scenes = emptyList(),
                subtitles = emptyList(),
                selectedSceneId = null,
                selectedSubtitleId = null,
                playheadMs = 0L,
                totalDurationMs = project.voiceoverDurationMs.coerceAtLeast(15_000L),
                canUndo = false,
                canRedo = false,
                aiTaskState = AiTaskState.Idle,
                imageGenState = AiTaskState.Idle,
                stockSearchState = StockSearchState.Idle,
                renderJobState = RenderJobState.Idle
            )
        }

        syncAudioPlayersWithProject(project)

        scenesJob = viewModelScope.launch {
            repository.observeScenes(userId, project.id).collect { list ->
                val maxEnd = list.filter { it.trackIndex == 0L }.maxOfOrNull { it.endMs } ?: 0L
                val voDur = _uiState.value.activeProject?.voiceoverDurationMs ?: 0L
                _uiState.update { state ->
                    val selected = state.selectedSceneId?.takeIf { id -> list.any { it.id == id } }
                        ?: list.firstOrNull()?.id
                    state.copy(
                        scenes = list,
                        selectedSceneId = selected,
                        totalDurationMs = maxOf(maxEnd, voDur, 5_000L)
                    )
                }
            }
        }
        subtitlesJob = viewModelScope.launch {
            repository.observeSubtitles(userId, project.id).collect { subs ->
                _uiState.update { it.copy(subtitles = subs) }
            }
        }
    }

    fun createProject(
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
    ) {
        val prefs = _uiState.value.defaultPrefs
        viewModelScope.launch {
            val newProject = StudioProject(
                userId = userId,
                name = name.trim().ifEmpty { "Untitled Studio Video" },
                topic = topic.trim(),
                script = script.trim(),
                format = format.name,
                editingStyle = style.name,
                quality = quality.name,
                language = language.ifBlank { "English" },
                voiceoverUri = voiceoverUri?.toString(),
                voiceoverName = voiceoverName,
                voiceoverDurationMs = voiceoverDurationMs.coerceAtLeast(0L),
                bgMusicEnabled = true,
                voiceoverVolume = prefs.voiceoverVolume.toDouble(),
                bgMusicVolume = prefs.bgMusicVolume.toDouble(),
                audioDuckingAmount = prefs.audioDuckingAmount.toDouble(),
                subtitlesEnabled = prefs.autoSubtitles,
                status = ProjectStatus.DRAFT.name,
                currentStage = EditorStage.STORYBOARD.index.toLong()
            )
            val result = repository.createProject(newProject)
            result.onSuccess { created ->
                openProject(created, stage = EditorStage.STORYBOARD)
                if (voiceoverUri != null) {
                    registerMediaItem(voiceoverUri, MediaAssetType.AUDIO, source = "Voiceover Upload")
                }
                if (runAiNow && created.script.isNotBlank()) {
                    analyzeScriptAndBuildStoryboard(created)
                } else {
                    postMessage("Project saved. Add your script or tap Analyze to plan scenes.")
                }
            }.onFailure { err ->
                postMessage("Could not save project: ${err.localizedMessage}")
            }
        }
    }

    fun createFromTemplate(preset: BuiltInTemplatePreset) {
        viewModelScope.launch {
            val proj = StudioProject(
                userId = userId,
                name = preset.name,
                topic = preset.sampleTopic,
                script = "",
                format = preset.format.name,
                editingStyle = preset.style.name,
                quality = preset.quality.name,
                language = "English",
                bgMusicEnabled = true,
                bgMusicVolume = preset.bgMusicVolume.toDouble(),
                audioDuckingAmount = preset.duckingAmount.toDouble(),
                status = ProjectStatus.DRAFT.name,
                currentStage = EditorStage.BRIEF.index.toLong()
            )
            repository.createProject(proj)
                .onSuccess { openProject(it, EditorStage.BRIEF) }
                .onFailure { postMessage("Failed to create from template: ${it.localizedMessage}") }
        }
    }

    fun saveProjectAsTemplate(name: String, description: String) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            val tpl = StudioTemplate(
                userId = userId,
                name = name.ifBlank { "${proj.name} Preset" },
                description = description.ifBlank { "${proj.videoFormatEnum.ratioLabel} • ${proj.editingStyleEnum.label}" },
                format = proj.format,
                editingStyle = proj.editingStyle,
                quality = proj.quality,
                audioDuckingAmount = proj.audioDuckingAmount,
                bgMusicVolume = proj.bgMusicVolume,
                voiceoverVolume = proj.voiceoverVolume
            )
            repository.saveTemplate(tpl)
                .onSuccess { postMessage("Saved template \"${tpl.name}\".") }
                .onFailure { postMessage("Could not save template: ${it.localizedMessage}") }
        }
    }

    fun duplicateProject(project: StudioProject) {
        viewModelScope.launch {
            val copy = project.copy(
                id = "",
                name = "${project.name} (Copy)".take(120),
                status = ProjectStatus.DRAFT.name,
                lastExportPath = null,
                createdAt = null,
                updatedAt = null
            )
            repository.createProject(copy)
                .onSuccess { postMessage("Duplicated \"${project.name}\".") }
                .onFailure { postMessage("Duplicate failed: ${it.localizedMessage}") }
        }
    }

    fun deleteProject(project: StudioProject) {
        viewModelScope.launch {
            repository.deleteProject(project.id)
                .onSuccess {
                    if (_uiState.value.activeProject?.id == project.id) closeEditor()
                    postMessage("Deleted \"${project.name}\".")
                }
                .onFailure { postMessage("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun updateProjectBrief(
        name: String,
        topic: String,
        script: String,
        format: VideoFormat,
        style: EditingStyle,
        quality: VideoQuality,
        language: String
    ) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            repository.updateProject(
                proj.id,
                mapOf(
                    "name" to name.trim().take(120).ifEmpty { proj.name },
                    "topic" to topic.trim().take(240),
                    "script" to script.take(30000),
                    "format" to format.name,
                    "editingStyle" to style.name,
                    "quality" to quality.name,
                    "language" to language.trim().take(40).ifEmpty { "English" }
                )
            ).onSuccess { postMessage("Project settings saved.") }
                .onFailure { postMessage("Save failed: ${it.localizedMessage}") }
        }
    }

    fun switchEditingMode(style: EditingStyle) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            repository.updateProject(proj.id, mapOf("editingStyle" to style.name))
            postMessage("Switched mode to ${style.label}.")
        }
    }

    fun attachVoiceover(uri: Uri) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
            val meta = MediaMetadataHelper.readMetadata(appContext, uri)
            repository.updateProject(
                proj.id,
                mapOf(
                    "voiceoverUri" to uri.toString(),
                    "voiceoverName" to meta.displayName.take(200),
                    "voiceoverDurationMs" to meta.durationMs
                )
            )
            registerMediaItem(uri, MediaAssetType.AUDIO, source = "Voiceover Upload")
            postMessage("Attached voiceover: ${meta.displayName}")
        }
    }

    fun attachBackgroundMusic(uri: Uri?) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            if (uri == null) {
                repository.updateProject(
                    proj.id,
                    mapOf("bgMusicUri" to null, "bgMusicName" to "Built-in Ambient Pad", "bgMusicEnabled" to true)
                )
                postMessage("Switched to built-in ambient music pad.")
            } else {
                MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
                val meta = MediaMetadataHelper.readMetadata(appContext, uri)
                repository.updateProject(
                    proj.id,
                    mapOf(
                        "bgMusicUri" to uri.toString(),
                        "bgMusicName" to meta.displayName.take(200),
                        "bgMusicEnabled" to true
                    )
                )
                registerMediaItem(uri, MediaAssetType.AUDIO, source = "Music Upload")
                postMessage("Attached music: ${meta.displayName}")
            }
        }
    }

    fun updateAudioMix(
        bgEnabled: Boolean? = null,
        voVolume: Float? = null,
        bgVolume: Float? = null,
        sfxVolume: Float? = null,
        ducking: Float? = null,
        fadeInMs: Long? = null,
        fadeOutMs: Long? = null
    ) {
        val proj = _uiState.value.activeProject ?: return
        val updates = mutableMapOf<String, Any?>()
        bgEnabled?.let { updates["bgMusicEnabled"] = it }
        voVolume?.let { updates["voiceoverVolume"] = it.toDouble().coerceIn(0.0, 1.5) }
        bgVolume?.let { updates["bgMusicVolume"] = it.toDouble().coerceIn(0.0, 1.5) }
        sfxVolume?.let { updates["sfxVolume"] = it.toDouble().coerceIn(0.0, 1.5) }
        ducking?.let { updates["audioDuckingAmount"] = it.toDouble().coerceIn(0.0, 1.0) }
        fadeInMs?.let { updates["fadeInMs"] = it.coerceIn(0L, 15_000L) }
        fadeOutMs?.let { updates["fadeOutMs"] = it.coerceIn(0L, 15_000L) }
        if (updates.isEmpty()) return
        viewModelScope.launch {
            repository.updateProject(proj.id, updates)
        }
    }

    fun toggleSubtitlesEnabled(enabled: Boolean) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            repository.updateProject(proj.id, mapOf("subtitlesEnabled" to enabled))
        }
    }

    // -------- AI Script & Storyboard --------

    fun analyzeScriptAndBuildStoryboard(projectOverride: StudioProject? = null) {
        val proj = projectOverride ?: _uiState.value.activeProject ?: return
        if (proj.script.isBlank()) {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Error("Add a narration script before running AI analysis.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Running("Analyzing script & planning scenes with Gemini...")) }
            val result = aiService.analyzeScriptAndPlanScenes(
                projectId = proj.id,
                topic = proj.topic,
                script = proj.script,
                voiceoverDurationMs = proj.voiceoverDurationMs,
                format = proj.videoFormatEnum,
                requestedStyle = proj.editingStyleEnum,
                language = proj.language
            )
            result.onSuccess { output ->
                pushUndoSnapshot()
                repository.replaceAllScenes(proj.id, output.scenes)
                if (output.subtitles.isNotEmpty()) {
                    repository.replaceAllSubtitles(proj.id, output.subtitles)
                }
                repository.updateProject(
                    proj.id,
                    mapOf(
                        "editingStyle" to output.resolvedStyle.name,
                        "aiNotes" to output.aiNotes,
                        "status" to ProjectStatus.STORYBOARD_READY.name,
                        "currentStage" to EditorStage.STORYBOARD.index.toLong()
                    )
                )
                _uiState.update {
                    it.copy(
                        editorStage = EditorStage.STORYBOARD,
                        aiTaskState = AiTaskState.Success("Planned ${output.scenes.size} scenes & ${output.subtitles.size} subtitle cues.")
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(aiTaskState = AiTaskState.Error(err.localizedMessage ?: "AI analysis failed."))
                }
            }
        }
    }

    fun regenerateSelectedSceneVisuals(scene: SceneClip) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Running("Refreshing visual direction for \"${scene.title}\"...")) }
            aiService.regenerateSingleScene(proj, scene)
                .onSuccess { refreshed ->
                    pushUndoSnapshot()
                    repository.upsertScene(proj.id, refreshed)
                    _uiState.update { it.copy(aiTaskState = AiTaskState.Success("Updated visuals for \"${refreshed.title}\".")) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(aiTaskState = AiTaskState.Error(err.localizedMessage ?: "Visual refresh failed.")) }
                }
        }
    }

    fun transcribeVoiceoverSubtitles() {
        val proj = _uiState.value.activeProject ?: return
        val voUriStr = proj.voiceoverUri
        if (voUriStr.isNullOrBlank()) {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Error("Upload a voiceover audio file first to transcribe subtitles.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Running("Transcribing voiceover audio with Gemini...")) }
            aiService.transcribeAudioToSubtitles(
                context = appContext,
                audioUri = Uri.parse(voUriStr),
                projectId = proj.id,
                durationMs = proj.voiceoverDurationMs.coerceAtLeast(10_000L),
                language = proj.language
            ).onSuccess { cues ->
                pushUndoSnapshot()
                repository.replaceAllSubtitles(proj.id, cues)
                _uiState.update { it.copy(aiTaskState = AiTaskState.Success("Transcribed ${cues.size} synced subtitles.")) }
            }.onFailure { err ->
                _uiState.update { it.copy(aiTaskState = AiTaskState.Error(err.localizedMessage ?: "Transcription failed.")) }
            }
        }
    }

    fun generateAiImageForScene(scene: SceneClip, customPrompt: String? = null) {
        val proj = _uiState.value.activeProject ?: return
        val prompt = customPrompt?.takeIf { it.isNotBlank() }
            ?: "${scene.visualDescription.ifBlank { scene.title }}. Cinematic ${proj.editingStyleEnum.label} visual for ${proj.topic}, clean composition, no watermarks."
        viewModelScope.launch {
            _uiState.update { it.copy(imageGenState = AiTaskState.Running("Generating AI image (may take 30-60s)...")) }
            aiService.generateSceneImage(appContext, prompt, proj.videoFormatEnum)
                .onSuccess { img ->
                    pushUndoSnapshot()
                    repository.upsertScene(
                        proj.id,
                        scene.copy(
                            assetUri = img.uri.toString(),
                            assetThumbnailUri = img.uri.toString(),
                            assetMimeType = "image/jpeg",
                            assetSource = "Gemini AI Image",
                            assetCredit = "Generated with gemini-nano-banana-2.1",
                            recommendedAssetType = SceneAssetType.AI_IMAGE.name,
                            assetStatus = AssetStatus.READY.name
                        )
                    )
                    repository.addMediaAsset(
                        MediaLibraryItem(
                            userId = userId,
                            title = "AI: ${scene.title}".take(120),
                            uri = img.uri.toString(),
                            assetType = MediaAssetType.AI_IMAGE.name,
                            mimeType = "image/jpeg",
                            width = img.width.toLong(),
                            height = img.height.toLong(),
                            sizeBytes = img.file.length(),
                            source = "Gemini AI Image",
                            license = "Generated Asset"
                        )
                    )
                    updateProjectThumbnailIfMissing(proj, img.uri.toString())
                    _uiState.update { it.copy(imageGenState = AiTaskState.Success("AI image attached to \"${scene.title}\".")) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(imageGenState = AiTaskState.Error(err.localizedMessage ?: "AI image generation failed.")) }
                }
        }
    }

    fun clearAiMessages() {
        _uiState.update { it.copy(aiTaskState = AiTaskState.Idle, imageGenState = AiTaskState.Idle) }
    }

    // -------- Stock Asset Discovery --------

    fun openAssetPickerForScene(scene: SceneClip) {
        _uiState.update {
            it.copy(
                activeStockSceneId = scene.id,
                selectedSceneId = scene.id,
                stockSearchState = StockSearchState.Idle,
                imageGenState = AiTaskState.Idle
            )
        }
    }

    fun closeAssetPicker() {
        _uiState.update { it.copy(activeStockSceneId = null, stockSearchState = StockSearchState.Idle) }
    }

    fun searchStockForQuery(query: String, videosOnly: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(stockSearchState = StockSearchState.Loading) }
            val result = stockClient.searchMedia(query, videosOnly)
            _uiState.update { it.copy(stockSearchState = result) }
        }
    }

    fun applyStockResultToScene(scene: SceneClip, stock: StockMediaResult) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(stockSearchState = StockSearchState.Loading) }
            stockClient.downloadToCache(appContext, stock)
                .onSuccess { localUri ->
                    pushUndoSnapshot()
                    val mime = if (stock.isVideo) "video/mp4" else "image/jpeg"
                    val assetType = if (stock.isVideo) SceneAssetType.STOCK_VIDEO else SceneAssetType.IMAGE
                    // Preserve existing timeline position & duration!
                    repository.upsertScene(
                        proj.id,
                        scene.copy(
                            assetUri = localUri.toString(),
                            assetThumbnailUri = stock.previewUrl.ifBlank { localUri.toString() },
                            assetMimeType = mime,
                            assetSource = stock.source,
                            assetCredit = "${stock.author} • ${stock.license}".take(300),
                            recommendedAssetType = assetType.name,
                            assetStatus = AssetStatus.READY.name
                        )
                    )
                    repository.addMediaAsset(
                        MediaLibraryItem(
                            userId = userId,
                            title = stock.title.take(120),
                            uri = localUri.toString(),
                            assetType = if (stock.isVideo) MediaAssetType.STOCK_VIDEO.name else MediaAssetType.IMAGE.name,
                            mimeType = mime,
                            durationMs = stock.durationSec * 1000L,
                            width = stock.width.toLong(),
                            height = stock.height.toLong(),
                            source = stock.source,
                            license = stock.license
                        )
                    )
                    updateProjectThumbnailIfMissing(proj, stock.previewUrl.ifBlank { localUri.toString() })
                    closeAssetPicker()
                    postMessage("Attached ${stock.source} asset to \"${scene.title}\".")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(stockSearchState = StockSearchState.Error(err.localizedMessage ?: "Download failed.")) }
                }
        }
    }

    fun attachLocalMediaToScene(scene: SceneClip, uri: Uri, forcedType: SceneAssetType? = null) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
            val meta = MediaMetadataHelper.readMetadata(appContext, uri)
            val isImg = MediaMetadataHelper.isImageMime(meta.mimeType, uri.toString())
            val type = forcedType ?: if (isImg) SceneAssetType.IMAGE else SceneAssetType.SCREEN_RECORDING
            pushUndoSnapshot()
            // Preserve scene position and duration unless user explicitly trims
            repository.upsertScene(
                proj.id,
                scene.copy(
                    assetUri = uri.toString(),
                    assetThumbnailUri = uri.toString(),
                    assetMimeType = meta.mimeType,
                    assetSource = "User Upload (${type.label})",
                    assetCredit = meta.displayName.take(200),
                    recommendedAssetType = type.name,
                    assetStatus = AssetStatus.READY.name
                )
            )
            val libType = when (type) {
                SceneAssetType.SCREEN_RECORDING -> MediaAssetType.SCREEN_RECORDING
                SceneAssetType.SCREENSHOT -> MediaAssetType.SCREENSHOT
                SceneAssetType.IMAGE, SceneAssetType.AI_IMAGE -> MediaAssetType.IMAGE
                else -> MediaAssetType.STOCK_VIDEO
            }
            registerMediaItem(uri, libType, source = "User Upload")
            updateProjectThumbnailIfMissing(proj, uri.toString())
            closeAssetPicker()
            postMessage("Attached \"${meta.displayName}\" to scene.")
        }
    }

    fun keepSceneAsPlaceholder(scene: SceneClip) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            val slateUri = MediaMetadataHelper.createPlaceholderCardUri(appContext, scene, proj.videoFormatEnum)
            pushUndoSnapshot()
            repository.upsertScene(
                proj.id,
                scene.copy(
                    assetUri = slateUri.toString(),
                    assetThumbnailUri = slateUri.toString(),
                    assetMimeType = "image/png",
                    assetSource = "Motion Slate",
                    assetCredit = "Explicit placeholder card",
                    recommendedAssetType = SceneAssetType.PLACEHOLDER.name,
                    assetStatus = AssetStatus.PLACEHOLDER.name
                )
            )
            closeAssetPicker()
            postMessage("Kept explicit motion slate placeholder for \"${scene.title}\".")
        }
    }

    // -------- One-Tap Stock Media Auto-Fill (with review before export) --------

    fun autoFillMissingScenesWithStock() {
        val proj = _uiState.value.activeProject ?: return
        if (!stockClient.isAnyProviderConfigured) {
            _uiState.update {
                it.copy(
                    autoFillState = AiTaskState.Error(
                        "Add PIXABAY_API_KEY or PEXELS_API_KEY in the AI Studio Secrets panel to enable one-tap stock auto-fill."
                    )
                )
            }
            return
        }
        val targets = _uiState.value.scenes
            .filter { it.trackIndex == 0L }
            .sortedBy { it.orderIndex }
            .filter { it.assetUri.isNullOrBlank() || it.assetStatus == AssetStatus.MISSING.name || it.assetStatus == AssetStatus.PENDING.name }

        if (targets.isEmpty()) {
            _uiState.update { it.copy(autoFillState = AiTaskState.Success("All main scenes already have visuals assigned.")) }
            return
        }

        viewModelScope.launch {
            pushUndoSnapshot()
            var filledCount = 0
            var failedCount = 0
            val usedIds = mutableSetOf<String>()
            var lastError: String? = null

            targets.forEachIndexed { idx, scene ->
                _uiState.update {
                    it.copy(autoFillState = AiTaskState.Running("Auto-filling scene ${idx + 1}/${targets.size}: ${scene.title}..."))
                }
                val query = scene.searchKeywords.ifBlank { scene.title }.take(100)
                val preferVideo = scene.assetTypeEnum == SceneAssetType.STOCK_VIDEO
                val searchRes = stockClient.searchMedia(query, videosOnly = false)
                when (searchRes) {
                    is StockSearchState.Results -> {
                        val candidates = searchRes.items
                        val picked = candidates.firstOrNull { it.isVideo == preferVideo && it.id !in usedIds }
                            ?: candidates.firstOrNull { it.id !in usedIds }
                            ?: candidates.firstOrNull()
                        if (picked != null) {
                            val dl = stockClient.downloadToCache(appContext, picked)
                            dl.onSuccess { localUri ->
                                usedIds.add(picked.id)
                                val mime = if (picked.isVideo) "video/mp4" else "image/jpeg"
                                val type = if (picked.isVideo) SceneAssetType.STOCK_VIDEO else SceneAssetType.IMAGE
                                repository.upsertScene(
                                    proj.id,
                                    scene.copy(
                                        assetUri = localUri.toString(),
                                        assetThumbnailUri = picked.previewUrl.ifBlank { localUri.toString() },
                                        assetMimeType = mime,
                                        assetSource = "${picked.source} (Auto)",
                                        assetCredit = "${picked.author} • ${picked.license}".take(300),
                                        recommendedAssetType = type.name,
                                        assetStatus = AssetStatus.READY.name,
                                        approved = false // Require user review before export
                                    )
                                )
                                updateProjectThumbnailIfMissing(proj, picked.previewUrl.ifBlank { localUri.toString() })
                                filledCount++
                            }.onFailure { err ->
                                failedCount++
                                lastError = err.localizedMessage
                            }
                        } else {
                            failedCount++
                        }
                    }
                    is StockSearchState.NotConfigured -> {
                        _uiState.update { it.copy(autoFillState = AiTaskState.Error(searchRes.message)) }
                        return@launch
                    }
                    is StockSearchState.Error -> {
                        failedCount++
                        lastError = searchRes.message
                    }
                    else -> failedCount++
                }
            }

            if (filledCount > 0) {
                _uiState.update {
                    it.copy(
                        autoFillState = AiTaskState.Success(
                            "Auto-filled $filledCount/${targets.size} scenes — review or replace any clip before exporting." +
                                if (failedCount > 0) " ($failedCount unmatched)" else ""
                        )
                    )
                }
            } else {
                _uiState.update {
                    it.copy(autoFillState = AiTaskState.Error(lastError ?: "No matching stock clips found. Try editing scene keywords."))
                }
            }
        }
    }

    // -------- In-App Mic Recorder & Offline TTS Voiceover --------

    fun startMicRecording() {
        val result = voiceoverRecorder.start()
        result.onSuccess {
            pausePreview()
            _uiState.update { it.copy(isRecordingMic = true, micElapsedMs = 0L) }
            micTickerJob?.cancel()
            micTickerJob = viewModelScope.launch {
                while (isActive && voiceoverRecorder.isRecording) {
                    _uiState.update { it.copy(micElapsedMs = voiceoverRecorder.elapsedMs()) }
                    delay(120L)
                }
            }
        }.onFailure { err ->
            postMessage("Could not start recording: ${err.localizedMessage}")
        }
    }

    fun stopMicRecordingAndAttach() {
        micTickerJob?.cancel()
        val result = voiceoverRecorder.stopAndSave()
        _uiState.update { it.copy(isRecordingMic = false, micElapsedMs = 0L) }
        val proj = _uiState.value.activeProject ?: return
        result.onSuccess { (uri, durMs) ->
            viewModelScope.launch {
                repository.updateProject(
                    proj.id,
                    mapOf(
                        "voiceoverUri" to uri.toString(),
                        "voiceoverName" to "Mic Recording (${durMs / 1000}s)",
                        "voiceoverDurationMs" to durMs
                    )
                )
                registerMediaItem(uri, MediaAssetType.AUDIO, source = "Mic Voiceover")
                postMessage("Attached microphone voiceover (${durMs / 1000}s).")
            }
        }.onFailure { err ->
            postMessage(err.localizedMessage ?: "Recording failed.")
        }
    }

    fun cancelMicRecording() {
        micTickerJob?.cancel()
        voiceoverRecorder.cancel()
        _uiState.update { it.copy(isRecordingMic = false, micElapsedMs = 0L) }
    }

    fun generateTtsVoiceover(speechRate: Float = 1.0f) {
        val proj = _uiState.value.activeProject ?: return
        if (proj.script.isBlank()) {
            _uiState.update { it.copy(ttsState = AiTaskState.Error("Add a narration script in Brief before generating TTS voiceover.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(ttsState = AiTaskState.Running("Synthesizing offline TTS narration...")) }
            TtsVoiceoverGenerator.synthesizeScriptToWav(
                context = appContext,
                script = proj.script,
                languageName = proj.language,
                speechRate = speechRate
            ).onSuccess { tts ->
                repository.updateProject(
                    proj.id,
                    mapOf(
                        "voiceoverUri" to tts.uri.toString(),
                        "voiceoverName" to "TTS Voiceover (${proj.language})",
                        "voiceoverDurationMs" to tts.durationMs
                    )
                )
                registerMediaItem(tts.uri, MediaAssetType.AUDIO, source = "Device TTS")
                _uiState.update {
                    it.copy(ttsState = AiTaskState.Success("Generated ${tts.durationMs / 1000}s TTS voiceover on Track 5!"))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(ttsState = AiTaskState.Error(err.localizedMessage ?: "TTS generation failed."))
                }
            }
        }
    }

    // -------- Track 7 Sound Effects (SFX) --------

    fun addBuiltInSfxCue(sfx: BuiltInSfx) {
        val proj = _uiState.value.activeProject ?: return
        val startMs = _uiState.value.playheadMs.coerceAtLeast(0L)
        viewModelScope.launch {
            SfxLibrary.ensureSfxFile(appContext, sfx)
            val clip = SceneClip(
                projectId = proj.id,
                orderIndex = _uiState.value.scenes.size.toLong(),
                trackIndex = 6L, // Track 7: SFX
                title = sfx.label,
                startMs = startMs,
                endMs = startMs + sfx.durationMs,
                recommendedAssetType = SceneAssetType.MOTION_GRAPHIC.name,
                assetSource = "Built-in SFX",
                assetStatus = AssetStatus.READY.name,
                assetUri = SfxLibrary.sfxUriFor(sfx),
                assetMimeType = "audio/wav",
                volume = 0.8
            )
            pushUndoSnapshot()
            repository.upsertScene(proj.id, clip).onSuccess {
                postMessage("Added \"${sfx.label}\" to Track 7 at ${startMs / 1000.0}s.")
            }
        }
    }

    private fun registerMediaItem(uri: Uri, type: MediaAssetType, source: String) {
        viewModelScope.launch {
            val meta = MediaMetadataHelper.readMetadata(appContext, uri)
            repository.addMediaAsset(
                MediaLibraryItem(
                    userId = userId,
                    title = meta.displayName.take(200),
                    uri = uri.toString(),
                    assetType = type.name,
                    mimeType = meta.mimeType,
                    durationMs = meta.durationMs,
                    width = meta.width.toLong(),
                    height = meta.height.toLong(),
                    sizeBytes = meta.sizeBytes,
                    source = source,
                    license = "User Owned"
                )
            )
        }
    }

    fun uploadMediaToLibrary(uri: Uri, type: MediaAssetType) {
        MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
        registerMediaItem(uri, type, source = "Library Upload")
        postMessage("Added asset to your Media Library.")
    }

    fun deleteMediaLibraryItem(item: MediaLibraryItem) {
        viewModelScope.launch {
            repository.deleteMediaAsset(item.id)
                .onSuccess { postMessage("Removed \"${item.title}\" from library.") }
        }
    }

    private suspend fun updateProjectThumbnailIfMissing(project: StudioProject, uri: String) {
        if (project.thumbnailUri.isNullOrBlank()) {
            repository.updateProject(project.id, mapOf("thumbnailUri" to uri.take(1000)))
        }
    }

    // -------- 7-Track Timeline Operations & Undo/Redo --------

    fun selectScene(sceneId: String?) {
        _uiState.update { it.copy(selectedSceneId = sceneId, selectedSubtitleId = null) }
    }

    fun selectSubtitle(subtitleId: String?) {
        _uiState.update { it.copy(selectedSubtitleId = subtitleId, selectedSceneId = null) }
    }

    fun addTimelineClip(trackIndex: Long = 0L, title: String = "New Clip") {
        val proj = _uiState.value.activeProject ?: return
        val existingOnTrack = _uiState.value.scenes.filter { it.trackIndex == trackIndex }
        val start = existingOnTrack.maxOfOrNull { it.endMs } ?: _uiState.value.playheadMs
        val newClip = SceneClip(
            projectId = proj.id,
            orderIndex = _uiState.value.scenes.size.toLong(),
            trackIndex = trackIndex.coerceIn(0L, 6L),
            title = title,
            startMs = start,
            endMs = start + 4_000L,
            recommendedAssetType = if (trackIndex == 2L) SceneAssetType.IMAGE.name else SceneAssetType.STOCK_VIDEO.name,
            assetStatus = AssetStatus.MISSING.name
        )
        viewModelScope.launch {
            pushUndoSnapshot()
            repository.upsertScene(proj.id, newClip).onSuccess { saved ->
                _uiState.update { it.copy(selectedSceneId = saved.id) }
            }
        }
    }

    fun updateScene(scene: SceneClip, recordUndo: Boolean = true) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            if (recordUndo) pushUndoSnapshot()
            repository.upsertScene(proj.id, scene)
        }
    }

    fun duplicateScene(scene: SceneClip) {
        val proj = _uiState.value.activeProject ?: return
        val dur = scene.durationMs.coerceAtLeast(1_000L)
        val clone = scene.copy(
            id = "",
            title = "${scene.title} Copy".take(120),
            startMs = scene.endMs,
            endMs = scene.endMs + dur,
            orderIndex = _uiState.value.scenes.size.toLong(),
            createdAt = null,
            updatedAt = null
        )
        viewModelScope.launch {
            pushUndoSnapshot()
            repository.upsertScene(proj.id, clone).onSuccess {
                postMessage("Duplicated clip on Track ${scene.trackIndex + 1}.")
            }
        }
    }

    fun splitSceneAtPlayhead(scene: SceneClip) {
        val proj = _uiState.value.activeProject ?: return
        val cutMs = _uiState.value.playheadMs
        val splitPoint = if (cutMs > scene.startMs + 500L && cutMs < scene.endMs - 500L) {
            cutMs
        } else {
            scene.startMs + (scene.durationMs / 2L)
        }
        if (splitPoint <= scene.startMs + 400L || splitPoint >= scene.endMs - 400L) {
            postMessage("Clip is too short to split.")
            return
        }
        viewModelScope.launch {
            pushUndoSnapshot()
            val updatedList = _uiState.value.scenes.toMutableList()
            val idx = updatedList.indexOfFirst { it.id == scene.id }
            if (idx == -1) return@launch
            val firstHalf = scene.copy(endMs = splitPoint)
            val secondHalf = scene.copy(
                id = "",
                title = "${scene.title} (Pt 2)".take(120),
                startMs = splitPoint,
                endMs = scene.endMs,
                createdAt = null,
                updatedAt = null
            )
            updatedList[idx] = firstHalf
            updatedList.add(idx + 1, secondHalf)
            repository.replaceAllScenes(proj.id, updatedList)
            postMessage("Split clip at ${splitPoint / 1000.0}s.")
        }
    }

    fun deleteScene(scene: SceneClip) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            pushUndoSnapshot()
            repository.deleteScene(proj.id, scene.id)
            postMessage("Deleted \"${scene.title}\".")
        }
    }

    fun moveSceneOrder(scene: SceneClip, moveEarlier: Boolean) {
        val proj = _uiState.value.activeProject ?: return
        val trackScenes = _uiState.value.scenes.filter { it.trackIndex == scene.trackIndex }.sortedBy { it.orderIndex }.toMutableList()
        val idx = trackScenes.indexOfFirst { it.id == scene.id }
        val target = if (moveEarlier) idx - 1 else idx + 1
        if (idx == -1 || target !in trackScenes.indices) return

        viewModelScope.launch {
            pushUndoSnapshot()
            val tmp = trackScenes[idx]
            trackScenes[idx] = trackScenes[target]
            trackScenes[target] = tmp

            // Reflow sequentially with zero black gaps
            var cursor = 0L
            val reflowedTrack = trackScenes.mapIndexed { i, sc ->
                val dur = sc.durationMs.coerceAtLeast(1_000L)
                val out = sc.copy(orderIndex = i.toLong(), startMs = cursor, endMs = cursor + dur)
                cursor += dur
                out
            }
            val others = _uiState.value.scenes.filter { it.trackIndex != scene.trackIndex }
            repository.replaceAllScenes(proj.id, reflowedTrack + others)
        }
    }

    fun rebuildVideoTimeline() {
        val proj = _uiState.value.activeProject ?: return
        val main = _uiState.value.scenes.filter { it.trackIndex == 0L }.sortedBy { it.orderIndex }
        if (main.isEmpty()) {
            postMessage("Add or analyze scenes before rebuilding the video timeline.")
            return
        }
        viewModelScope.launch {
            pushUndoSnapshot()
            val totalMainDur = main.sumOf { it.durationMs.coerceAtLeast(1_000L) }
            val targetDur = proj.voiceoverDurationMs.takeIf { it >= 2_000L } ?: totalMainDur
            val scale = targetDur.toDouble() / totalMainDur.coerceAtLeast(1L).toDouble()

            var cursor = 0L
            val reflowed = main.mapIndexed { idx, sc ->
                val scaledDur = if (idx == main.lastIndex) {
                    (targetDur - cursor).coerceAtLeast(1_000L)
                } else {
                    (sc.durationMs.coerceAtLeast(1_000L) * scale).toLong().coerceAtLeast(1_000L)
                }
                val updated = sc.copy(orderIndex = idx.toLong(), startMs = cursor, endMs = cursor + scaledDur)
                cursor += scaledDur
                updated
            }
            val otherTracks = _uiState.value.scenes.filter { it.trackIndex != 0L }
            repository.replaceAllScenes(proj.id, reflowed + otherTracks)
            repository.updateProject(proj.id, mapOf("status" to ProjectStatus.ASSEMBLED.name))
            postMessage("Rebuilt timeline cleanly with zero gaps (${cursor / 1000}s total).")
        }
    }

    private fun pushUndoSnapshot() {
        val state = _uiState.value
        undoStack.addLast(EditorSnapshot(state.scenes, state.subtitles))
        if (undoStack.size > 25) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    fun undo() {
        val proj = _uiState.value.activeProject ?: return
        if (undoStack.isEmpty()) return
        val current = EditorSnapshot(_uiState.value.scenes, _uiState.value.subtitles)
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        viewModelScope.launch {
            repository.replaceAllScenes(proj.id, prev.scenes)
            repository.replaceAllSubtitles(proj.id, prev.subtitles)
        }
    }

    fun redo() {
        val proj = _uiState.value.activeProject ?: return
        if (redoStack.isEmpty()) return
        val current = EditorSnapshot(_uiState.value.scenes, _uiState.value.subtitles)
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        viewModelScope.launch {
            repository.replaceAllScenes(proj.id, next.scenes)
            repository.replaceAllSubtitles(proj.id, next.subtitles)
        }
    }

    // -------- Subtitles & SRT --------

    fun upsertSubtitle(cue: SubtitleCue) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            pushUndoSnapshot()
            repository.upsertSubtitle(proj.id, cue)
        }
    }

    fun deleteSubtitle(cue: SubtitleCue) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            pushUndoSnapshot()
            repository.deleteSubtitle(proj.id, cue.id)
        }
    }

    fun addEmptySubtitleAtPlayhead() {
        val proj = _uiState.value.activeProject ?: return
        val start = _uiState.value.playheadMs
        val cue = SubtitleCue(
            projectId = proj.id,
            startMs = start,
            endMs = start + 3_000L,
            text = "New subtitle caption",
            position = SubtitlePosition.BOTTOM.name,
            fontStyle = SubtitleFontStyle.CLEAN_SANS.name
        )
        upsertSubtitle(cue)
    }

    fun importSrtFromUri(uri: Uri) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            val text = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val parsed = SrtHelper.parseFromSrt(text, proj.id)
            if (parsed.isEmpty()) {
                postMessage("No valid SRT subtitle cues found in that file.")
            } else {
                pushUndoSnapshot()
                repository.replaceAllSubtitles(proj.id, parsed)
                postMessage("Imported ${parsed.size} subtitles from SRT.")
            }
        }
    }

    fun exportSrtToShare(): String {
        val srt = SrtHelper.exportToSrt(_uiState.value.subtitles)
        _uiState.update { it.copy(exportedSrtPreview = srt) }
        return srt
    }

    // -------- Real-Time Preview Player --------

    private fun syncAudioPlayersWithProject(project: StudioProject) {
        if (project.voiceoverUri != currentLoadedVoUri) {
            currentLoadedVoUri = project.voiceoverUri
            if (!project.voiceoverUri.isNullOrBlank()) {
                voiceoverPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(project.voiceoverUri)))
                voiceoverPlayer.prepare()
            } else {
                voiceoverPlayer.clearMediaItems()
            }
        }
        voiceoverPlayer.volume = project.voiceoverVolume.toFloat().coerceIn(0f, 1f)

        viewModelScope.launch {
            val targetBgUri = if (project.bgMusicEnabled) {
                project.bgMusicUri ?: AmbientAudioGenerator.ensureAmbientTrackUri(appContext).toString()
            } else {
                null
            }
            if (targetBgUri != currentLoadedBgUri) {
                currentLoadedBgUri = targetBgUri
                if (targetBgUri != null) {
                    bgMusicPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(targetBgUri)))
                    bgMusicPlayer.prepare()
                } else {
                    bgMusicPlayer.clearMediaItems()
                }
            }
            applyLiveDucking(project)
        }
    }

    private fun applyLiveDucking(project: StudioProject) {
        val duckFactor = if (!project.voiceoverUri.isNullOrBlank()) {
            (1.0 - project.audioDuckingAmount.coerceIn(0.0, 0.9)).toFloat()
        } else {
            1.0f
        }
        bgMusicPlayer.volume = (project.bgMusicVolume.toFloat() * duckFactor).coerceIn(0f, 1f)
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pausePreview() else startPreview()
    }

    private fun startPreview() {
        val state = _uiState.value
        val startAt = if (state.playheadMs >= state.totalDurationMs - 200L) 0L else state.playheadMs
        _uiState.update { it.copy(isPlaying = true, playheadMs = startAt) }
        syncPreviewVideoClipAt(startAt)
        if (!currentLoadedVoUri.isNullOrBlank()) {
            voiceoverPlayer.seekTo(startAt)
            voiceoverPlayer.play()
        }
        if (state.activeProject?.bgMusicEnabled == true && currentLoadedBgUri != null) {
            bgMusicPlayer.seekTo(startAt % 16_000L)
            bgMusicPlayer.play()
        }

        lastTriggeredSfxIds.clear()
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (isActive && _uiState.value.isPlaying) {
                delay(66L) // ~15Hz smooth UI playhead updates
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceAtLeast(16L)
                lastTick = now

                val cur = _uiState.value
                val prevMs = cur.playheadMs
                val nextMs = if (!currentLoadedVoUri.isNullOrBlank() && voiceoverPlayer.isPlaying) {
                    voiceoverPlayer.currentPosition.coerceAtLeast(0L)
                } else {
                    cur.playheadMs + delta
                }
                if (nextMs >= cur.totalDurationMs) {
                    pausePreview()
                    _uiState.update { it.copy(playheadMs = 0L) }
                } else {
                    _uiState.update { it.copy(playheadMs = nextMs) }
                    syncPreviewVideoClipAt(nextMs)
                    maybeTriggerSfxPreview(prevMs, nextMs)
                }
            }
        }
    }

    private fun maybeTriggerSfxPreview(prevMs: Long, curMs: Long) {
        val proj = _uiState.value.activeProject ?: return
        val sfxClips = _uiState.value.scenes.filter { it.trackIndex == 6L && !it.muted }
        for (clip in sfxClips) {
            if (clip.id in lastTriggeredSfxIds) continue
            if (clip.startMs in prevMs..curMs) {
                val sfx = SfxLibrary.parseBuiltInSfx(clip.assetUri) ?: continue
                lastTriggeredSfxIds.add(clip.id)
                viewModelScope.launch {
                    val file = SfxLibrary.ensureSfxFile(appContext, sfx)
                    sfxPreviewPlayer.volume = (clip.volume.toFloat() * proj.sfxVolume.toFloat()).coerceIn(0f, 1f)
                    sfxPreviewPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    sfxPreviewPlayer.prepare()
                    sfxPreviewPlayer.play()
                }
            }
        }
    }

    fun pausePreview() {
        playbackTickerJob?.cancel()
        previewVideoPlayer.pause()
        voiceoverPlayer.pause()
        bgMusicPlayer.pause()
        sfxPreviewPlayer.pause()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceIn(0L, _uiState.value.totalDurationMs)
        _uiState.update { it.copy(playheadMs = clamped) }
        if (!currentLoadedVoUri.isNullOrBlank()) {
            voiceoverPlayer.seekTo(clamped)
        }
        syncPreviewVideoClipAt(clamped)
    }

    fun toggleFullscreenPreview(fullscreen: Boolean) {
        _uiState.update { it.copy(fullscreenPreview = fullscreen) }
    }

    private fun syncPreviewVideoClipAt(playheadMs: Long) {
        val activeScene = _uiState.value.scenes
            .filter { it.trackIndex == 0L }
            .firstOrNull { playheadMs in it.startMs..it.endMs }
            ?: _uiState.value.scenes.filter { it.trackIndex == 0L }.firstOrNull()
        val uriStr = activeScene?.assetUri
        val isVideo = activeScene != null && !uriStr.isNullOrBlank() &&
            !MediaMetadataHelper.isImageMime(activeScene.assetMimeType, uriStr)

        if (isVideo && uriStr != null) {
            if (currentLoadedVideoUri != uriStr) {
                currentLoadedVideoUri = uriStr
                previewVideoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
                previewVideoPlayer.prepare()
            }
            previewVideoPlayer.volume = if (_uiState.value.activeProject?.voiceoverUri.isNullOrBlank()) {
                activeScene.volume.toFloat().coerceIn(0f, 1f)
            } else 0f
            val localPos = (playheadMs - activeScene.startMs).coerceAtLeast(0L)
            if (kotlin.math.abs(previewVideoPlayer.currentPosition - localPos) > 450L) {
                previewVideoPlayer.seekTo(localPos)
            }
            if (_uiState.value.isPlaying && !previewVideoPlayer.isPlaying) {
                previewVideoPlayer.play()
            }
        } else {
            previewVideoPlayer.pause()
        }
    }

    // -------- Media3 Render & Export --------

    fun startMp4Export(qualityOverride: VideoQuality? = null) {
        val proj = _uiState.value.activeProject ?: return
        val scenes = _uiState.value.scenes
        val subs = _uiState.value.subtitles
        if (scenes.none { it.trackIndex == 0L }) {
            postMessage("Add or generate at least one scene before exporting.")
            return
        }
        pausePreview()
        val effectiveQuality = qualityOverride ?: proj.qualityEnum

        viewModelScope.launch {
            val exportDoc = repository.createExportRecord(
                ExportRecord(
                    userId = userId,
                    projectId = proj.id,
                    projectName = proj.name,
                    format = proj.format,
                    quality = effectiveQuality.name,
                    status = ExportJobStatus.RENDERING.name
                )
            ).getOrNull()
            val exportId = exportDoc?.id ?: "local_${UUID.randomUUID().toString().take(8)}"

            _uiState.update {
                it.copy(renderJobState = RenderJobState.Rendering(exportId, 2, "Initializing Media3 renderer..."))
            }
            repository.updateProject(proj.id, mapOf("status" to ProjectStatus.RENDERING.name))

            exportEngine.startExport(
                project = proj.copy(quality = effectiveQuality.name),
                scenes = scenes,
                subtitles = subs,
                scope = viewModelScope,
                onProgress = { pct, stage ->
                    _uiState.update {
                        it.copy(renderJobState = RenderJobState.Rendering(exportId, pct, stage))
                    }
                },
                onSuccess = { outFile, bytes, durationMs, galleryUri ->
                    viewModelScope.launch {
                        repository.updateExportRecord(
                            exportId,
                            mapOf(
                                "outputFilePath" to outFile.absolutePath,
                                "galleryUri" to galleryUri?.toString(),
                                "durationMs" to durationMs,
                                "sizeBytes" to bytes,
                                "status" to ExportJobStatus.COMPLETED.name
                            )
                        )
                        repository.updateProject(
                            proj.id,
                            mapOf(
                                "status" to ProjectStatus.EXPORTED.name,
                                "lastExportPath" to (galleryUri?.toString() ?: outFile.absolutePath)
                            )
                        )
                    }
                    _uiState.update {
                        it.copy(
                            renderJobState = RenderJobState.Completed(
                                exportId = exportId,
                                outputFilePath = outFile.absolutePath,
                                outputSizeBytes = bytes,
                                durationMs = durationMs,
                                galleryUri = galleryUri?.toString()
                            )
                        )
                    }
                },
                onError = { message ->
                    viewModelScope.launch {
                        repository.updateExportRecord(
                            exportId,
                            mapOf("status" to ExportJobStatus.FAILED.name, "errorMessage" to message.take(1000))
                        )
                        repository.updateProject(proj.id, mapOf("status" to ProjectStatus.FAILED.name))
                    }
                    _uiState.update { it.copy(renderJobState = RenderJobState.Failed(exportId, message)) }
                }
            )
        }
    }

    fun cancelExport() {
        val current = _uiState.value.renderJobState
        exportEngine.cancelExport()
        if (current is RenderJobState.Rendering) {
            viewModelScope.launch {
                repository.updateExportRecord(
                    current.exportId,
                    mapOf("status" to ExportJobStatus.FAILED.name, "errorMessage" to "Cancelled by user")
                )
            }
        }
        _uiState.update { it.copy(renderJobState = RenderJobState.Idle) }
        postMessage("Render cancelled.")
    }

    fun deleteExportRecord(record: ExportRecord) {
        viewModelScope.launch {
            repository.deleteExportRecord(record.id)
        }
    }

    fun saveUserDefaults(defaults: SavedStudioDefaults) {
        viewModelScope.launch {
            preferences.saveDefaults(defaults)
            postMessage("Studio defaults saved.")
        }
    }

    fun deleteTemplate(template: StudioTemplate) {
        viewModelScope.launch {
            repository.deleteTemplate(template.id)
        }
    }

    fun postMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearSrtPreview() {
        _uiState.update { it.copy(exportedSrtPreview = null) }
    }

    override fun onCleared() {
        super.onCleared()
        playbackTickerJob?.cancel()
        micTickerJob?.cancel()
        voiceoverRecorder.release()
        exportEngine.cancelExport()
        previewVideoPlayer.release()
        voiceoverPlayer.release()
        bgMusicPlayer.release()
        sfxPreviewPlayer.release()
    }

    companion object {
        fun provideFactory(application: Application, userId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StudioAppViewModel(application, userId) as T
                }
            }
    }
}
