package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VideoFormat(val label: String, val ratioLabel: String, val w720: Int, val h720: Int, val w1080: Int, val h1080: Int) {
    LANDSCAPE_16_9("YouTube Landscape", "16:9", 1280, 720, 1920, 1080),
    PORTRAIT_9_16("YouTube Shorts / Reels", "9:16", 720, 1280, 1080, 1920),
    SQUARE_1_1("Square Social", "1:1", 720, 720, 1080, 1080);

    fun widthFor(quality: VideoQuality): Int = if (quality == VideoQuality.FHD_1080P) w1080 else w720
    fun heightFor(quality: VideoQuality): Int = if (quality == VideoQuality.FHD_1080P) h1080 else h720
    fun aspectFloat(): Float = w720.toFloat() / h720.toFloat()

    companion object {
        fun fromRaw(raw: String?): VideoFormat = entries.firstOrNull { it.name == raw } ?: LANDSCAPE_16_9
    }
}

enum class EditingStyle(val label: String, val description: String) {
    DOCUMENTARY("Documentary / Explainer", "Cinematic B-roll, slow Ken Burns motion, clean diagrams & minimal cuts."),
    DYNAMIC_YOUTUBE("Dynamic YouTube", "Faster visual pacing, punch-in zooms, bold highlights & energetic transitions."),
    AUTO("Automatic Style", "Gemini picks the best pacing & motion profile from your narration script.");

    companion object {
        fun fromRaw(raw: String?): EditingStyle = entries.firstOrNull { it.name == raw } ?: DOCUMENTARY
    }
}

enum class VideoQuality(val label: String, val shortLabel: String) {
    HD_720P("720p HD (Fast • Low RAM)", "720p"),
    FHD_1080P("1080p Full HD (Sharp Export)", "1080p");

    companion object {
        fun fromRaw(raw: String?): VideoQuality = entries.firstOrNull { it.name == raw } ?: HD_720P
    }
}

enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    ANALYZED("Analyzed"),
    STORYBOARD_READY("Storyboard Ready"),
    ASSEMBLED("Assembled"),
    RENDERING("Rendering"),
    EXPORTED("Exported"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus = entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class SceneAssetType(val label: String) {
    STOCK_VIDEO("Stock Video"),
    IMAGE("Image"),
    AI_IMAGE("AI Image"),
    SCREEN_RECORDING("Screen Rec"),
    SCREENSHOT("Screenshot"),
    MOTION_GRAPHIC("Motion Graphic"),
    AI_VIDEO("AI Video (Veo)"),
    PLACEHOLDER("Placeholder");

    companion object {
        fun fromRaw(raw: String?): SceneAssetType = entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class MediaAssetType(val label: String) {
    STOCK_VIDEO("Stock Video"),
    IMAGE("Image"),
    AI_IMAGE("AI Image"),
    SCREEN_RECORDING("Screen Rec"),
    SCREENSHOT("Screenshot"),
    AUDIO("Audio"),
    SFX("SFX");

    companion object {
        fun fromRaw(raw: String?): MediaAssetType = entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class AssetStatus(val label: String) {
    PENDING("Pending"),
    READY("Ready"),
    MISSING("Missing"),
    PLACEHOLDER("Placeholder"),
    GENERATING("Generating"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): AssetStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AnimationPreset(val label: String) {
    NONE("Static"),
    KEN_BURNS("Ken Burns"),
    PUNCH_ZOOM("Punch Zoom"),
    SLIDE_UP("Slide Up"),
    FADE_IN("Fade In"),
    HIGHLIGHT_PULSE("Highlight Pulse");

    companion object {
        fun fromRaw(raw: String?): AnimationPreset = entries.firstOrNull { it.name == raw } ?: KEN_BURNS
    }
}

enum class TransitionPreset(val label: String) {
    CUT("Hard Cut"),
    CROSSFADE("Crossfade"),
    FLASH("Flash Beat"),
    DIP_BLACK("Dip Black"),
    SLIDE("Smooth Slide");

    companion object {
        fun fromRaw(raw: String?): TransitionPreset = entries.firstOrNull { it.name == raw } ?: CUT
    }
}

enum class SubtitlePosition(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom");

    companion object {
        fun fromRaw(raw: String?): SubtitlePosition = entries.firstOrNull { it.name == raw } ?: BOTTOM
    }
}

enum class SubtitleFontStyle(val label: String) {
    CLEAN_SANS("Clean Sans"),
    EDITORIAL_SERIF("Editorial Serif"),
    TECH_DISPLAY("Tech Display"),
    MONO_CAPTION("Mono Caption");

    companion object {
        fun fromRaw(raw: String?): SubtitleFontStyle = entries.firstOrNull { it.name == raw } ?: CLEAN_SANS
    }
}

enum class ExportJobStatus(val label: String) {
    QUEUED("Queued"),
    RENDERING("Rendering"),
    COMPLETED("Completed"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ExportJobStatus = entries.firstOrNull { it.name == raw } ?: QUEUED
    }
}

enum class NavSection(val label: String) {
    DASHBOARD("Dashboard"),
    NEW_PROJECT("New"),
    MY_PROJECTS("Projects"),
    MEDIA_LIBRARY("Media"),
    TEMPLATES("Templates"),
    EXPORTS("Exports"),
    SETTINGS("Settings")
}

enum class EditorStage(val label: String, val index: Int) {
    BRIEF("Brief", 0),
    STORYBOARD("Storyboard", 1),
    ASSETS("Assets", 2),
    TIMELINE("Timeline", 3),
    EXPORT("Export", 4)
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val topic: String = "",
    val script: String = "",
    val format: String = VideoFormat.LANDSCAPE_16_9.name,
    val editingStyle: String = EditingStyle.DOCUMENTARY.name,
    val quality: String = VideoQuality.HD_720P.name,
    val language: String = "English",
    val voiceoverUri: String? = null,
    val voiceoverName: String? = null,
    val voiceoverDurationMs: Long = 0L,
    val bgMusicUri: String? = null,
    val bgMusicName: String? = null,
    val bgMusicEnabled: Boolean = true,
    val voiceoverVolume: Double = 1.0,
    val bgMusicVolume: Double = 0.28,
    val sfxVolume: Double = 0.65,
    val audioDuckingAmount: Double = 0.60,
    val fadeInMs: Long = 500L,
    val fadeOutMs: Long = 1000L,
    val subtitlesEnabled: Boolean = true,
    val status: String = ProjectStatus.DRAFT.name,
    val currentStage: Long = 0L,
    val thumbnailUri: String? = null,
    val aiNotes: String? = null,
    val sceneCount: Long = 0L,
    val lastExportPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val videoFormatEnum: VideoFormat get() = VideoFormat.fromRaw(format)
    val editingStyleEnum: EditingStyle get() = EditingStyle.fromRaw(editingStyle)
    val qualityEnum: VideoQuality get() = VideoQuality.fromRaw(quality)
    val statusEnum: ProjectStatus get() = ProjectStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class SceneClip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val trackIndex: Long = 0L, // 0=Main Video, 1=B-Roll, 2=Images/Graphics, 3=Text, 4=VO, 5=BGM, 6=SFX
    val title: String = "Scene",
    val startMs: Long = 0L,
    val endMs: Long = 5000L,
    val narrationSegment: String = "",
    val visualDescription: String = "",
    val searchKeywords: String = "",
    val recommendedAssetType: String = SceneAssetType.STOCK_VIDEO.name,
    val onScreenText: String = "",
    val animationSuggestion: String = AnimationPreset.KEN_BURNS.name,
    val transitionSuggestion: String = TransitionPreset.CROSSFADE.name,
    val assetSource: String = "Unassigned",
    val assetStatus: String = AssetStatus.PENDING.name,
    val assetUri: String? = null,
    val assetThumbnailUri: String? = null,
    val assetMimeType: String? = null,
    val assetCredit: String? = null,
    val approved: Boolean = false,
    val volume: Double = 0.25,
    val muted: Boolean = false,
    val opacity: Double = 1.0,
    val speed: Double = 1.0,
    val cropScale: Double = 1.0,
    val textColorHex: String = "#FFFFFF",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    val assetTypeEnum: SceneAssetType get() = SceneAssetType.fromRaw(recommendedAssetType)
    val assetStatusEnum: AssetStatus get() = AssetStatus.fromRaw(assetStatus)
    val animationEnum: AnimationPreset get() = AnimationPreset.fromRaw(animationSuggestion)
    val transitionEnum: TransitionPreset get() = TransitionPreset.fromRaw(transitionSuggestion)
}

@Keep
@IgnoreExtraProperties
data class SubtitleCue(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 3000L,
    val text: String = "",
    val position: String = SubtitlePosition.BOTTOM.name,
    val fontStyle: String = SubtitleFontStyle.CLEAN_SANS.name,
    val fontSizeSp: Long = 18L,
    val textColorHex: String = "#FFFFFF",
    val bgColorHex: String = "#CC0A0C10",
    val highlightWord: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val positionEnum: SubtitlePosition get() = SubtitlePosition.fromRaw(position)
    val fontStyleEnum: SubtitleFontStyle get() = SubtitleFontStyle.fromRaw(fontStyle)
}

@Keep
@IgnoreExtraProperties
data class MediaLibraryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val uri: String = "",
    val assetType: String = MediaAssetType.IMAGE.name,
    val mimeType: String = "",
    val durationMs: Long = 0L,
    val width: Long = 0L,
    val height: Long = 0L,
    val sizeBytes: Long = 0L,
    val source: String = "User Upload",
    val license: String = "User Owned",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val assetTypeEnum: MediaAssetType get() = MediaAssetType.fromRaw(assetType)
}

@Keep
@IgnoreExtraProperties
data class ExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val outputFilePath: String? = null,
    val galleryUri: String? = null,
    val format: String = VideoFormat.LANDSCAPE_16_9.name,
    val quality: String = VideoQuality.HD_720P.name,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val status: String = ExportJobStatus.QUEUED.name,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ExportJobStatus get() = ExportJobStatus.fromRaw(status)
    val formatEnum: VideoFormat get() = VideoFormat.fromRaw(format)
    val qualityEnum: VideoQuality get() = VideoQuality.fromRaw(quality)
}

@Keep
@IgnoreExtraProperties
data class StudioTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val format: String = VideoFormat.LANDSCAPE_16_9.name,
    val editingStyle: String = EditingStyle.DOCUMENTARY.name,
    val quality: String = VideoQuality.HD_720P.name,
    val audioDuckingAmount: Double = 0.60,
    val bgMusicVolume: Double = 0.25,
    val voiceoverVolume: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val formatEnum: VideoFormat get() = VideoFormat.fromRaw(format)
    val editingStyleEnum: EditingStyle get() = EditingStyle.fromRaw(editingStyle)
    val qualityEnum: VideoQuality get() = VideoQuality.fromRaw(quality)
}

data class BuiltInTemplatePreset(
    val id: String,
    val name: String,
    val description: String,
    val format: VideoFormat,
    val style: EditingStyle,
    val quality: VideoQuality,
    val duckingAmount: Float,
    val bgMusicVolume: Float,
    val sampleTopic: String
)

data class StockMediaResult(
    val id: String,
    val title: String,
    val isVideo: Boolean,
    val previewUrl: String,
    val downloadUrl: String,
    val width: Int,
    val height: Int,
    val durationSec: Int,
    val author: String,
    val source: String,
    val license: String
)

sealed interface StockSearchState {
    data object Idle : StockSearchState
    data object Loading : StockSearchState
    data class NotConfigured(val message: String) : StockSearchState
    data class Results(val items: List<StockMediaResult>) : StockSearchState
    data class Error(val message: String) : StockSearchState
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val status: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface RenderJobState {
    data object Idle : RenderJobState
    data class Rendering(val exportId: String, val progressPercent: Int, val stage: String) : RenderJobState
    data class Completed(
        val exportId: String,
        val outputFilePath: String,
        val outputSizeBytes: Long,
        val durationMs: Long,
        val galleryUri: String?
    ) : RenderJobState
    data class Failed(val exportId: String?, val message: String) : RenderJobState
}
