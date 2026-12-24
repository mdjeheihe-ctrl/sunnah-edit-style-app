package com.example.data

import com.example.BuildConfig
import com.example.model.BuiltInTemplatePreset
import com.example.model.EditingStyle
import com.example.model.VideoFormat
import com.example.model.VideoQuality

enum class ServiceStatusKind {
    CONFIGURED,
    OPTIONAL_MISSING,
    UNAVAILABLE
}

data class ServiceConfigStatus(
    val name: String,
    val purpose: String,
    val status: ServiceStatusKind,
    val detail: String
)

object TemplatesCatalog {

    val builtInPresets: List<BuiltInTemplatePreset> = listOf(
        BuiltInTemplatePreset(
            id = "preset_doc_explainer",
            name = "Documentary Explainer",
            description = "16:9 widescreen with slow Ken Burns motion, clean serif captions, subtle crossfades, and ducked ambient score.",
            format = VideoFormat.LANDSCAPE_16_9,
            style = EditingStyle.DOCUMENTARY,
            quality = VideoQuality.HD_720P,
            duckingAmount = 0.65f,
            bgMusicVolume = 0.24f,
            sampleTopic = "How ancient trade routes transformed global knowledge"
        ),
        BuiltInTemplatePreset(
            id = "preset_yt_dynamic",
            name = "Dynamic YouTube Fast-Cut",
            description = "16:9 high-retention pacing with punch-in zooms, highlighted keyword captions, and crisp flash transitions.",
            format = VideoFormat.LANDSCAPE_16_9,
            style = EditingStyle.DYNAMIC_YOUTUBE,
            quality = VideoQuality.FHD_1080P,
            duckingAmount = 0.55f,
            bgMusicVolume = 0.28f,
            sampleTopic = "5 productivity breakthroughs reshaping modern software teams"
        ),
        BuiltInTemplatePreset(
            id = "preset_vertical_short",
            name = "Vertical Shorts Story",
            description = "9:16 portrait layout optimized for YouTube Shorts and Reels with centered bold subtitles and quick visual beats.",
            format = VideoFormat.PORTRAIT_9_16,
            style = EditingStyle.DYNAMIC_YOUTUBE,
            quality = VideoQuality.HD_720P,
            duckingAmount = 0.60f,
            bgMusicVolume = 0.26f,
            sampleTopic = "Why deep focus beats multitasking in 60 seconds"
        ),
        BuiltInTemplatePreset(
            id = "preset_podcast_square",
            name = "Square Visual Essay",
            description = "1:1 square frame ideal for LinkedIn and social feeds combining narration, key-stat overlays, and gentle ambient music.",
            format = VideoFormat.SQUARE_1_1,
            style = EditingStyle.DOCUMENTARY,
            quality = VideoQuality.HD_720P,
            duckingAmount = 0.70f,
            bgMusicVolume = 0.20f,
            sampleTopic = "Lessons from building resilient products on small budgets"
        )
    )

    fun serviceStatuses(): List<ServiceConfigStatus> {
        fun isSet(raw: String): Boolean {
            val cleaned = raw.trim().trim('"').trim('\'').trim()
            return cleaned.isNotBlank() && !cleaned.startsWith("YOUR_", ignoreCase = true)
        }
        val pexelsReady = isSet(BuildConfig.PEXELS_API_KEY)
        val pixabayReady = isSet(BuildConfig.PIXABAY_API_KEY)

        return listOf(
            ServiceConfigStatus(
                name = "Gemini Script & Storyboard AI",
                purpose = "Narration analysis, scene planning & audio transcription via Firebase AI Logic",
                status = ServiceStatusKind.CONFIGURED,
                detail = "Active with App Check protection (gemini-3.8-flash). No manual API key needed."
            ),
            ServiceConfigStatus(
                name = "Gemini AI Image Generation",
                purpose = "Original scene visuals via Firebase AI Logic",
                status = ServiceStatusKind.CONFIGURED,
                detail = "Wired to gemini-nano-banana-2.1. Requires Firebase Blaze plan billing to generate images."
            ),
            ServiceConfigStatus(
                name = "Cloud Firestore & Google Sign-In",
                purpose = "Multi-user isolated projects, scenes, subtitles, media metadata & export history",
                status = ServiceStatusKind.CONFIGURED,
                detail = "Connected to dedicated Firestore database with zero-trust owner security rules."
            ),
            ServiceConfigStatus(
                name = "Media3 Hardware MP4 Export",
                purpose = "On-device H.264/AAC rendering (720p & 1080p, 16:9 / 9:16 / 1:1)",
                status = ServiceStatusKind.CONFIGURED,
                detail = "Active fallback for cloud rendering — saves finished MP4 files to Movies/AIVideoStudio."
            ),
            ServiceConfigStatus(
                name = "Pixabay Stock Media",
                purpose = "Licensed stock video and photo discovery for scenes",
                status = if (pixabayReady) ServiceStatusKind.CONFIGURED else ServiceStatusKind.OPTIONAL_MISSING,
                detail = if (pixabayReady) {
                    "PIXABAY_API_KEY configured — active stock provider."
                } else {
                    "Set PIXABAY_API_KEY in AI Studio Secrets panel to enable Pixabay search."
                }
            ),
            ServiceConfigStatus(
                name = "Pexels Stock Video & Photos",
                purpose = "Optional secondary stock B-roll provider",
                status = if (pexelsReady) ServiceStatusKind.CONFIGURED else ServiceStatusKind.OPTIONAL_MISSING,
                detail = when {
                    pexelsReady -> "PEXELS_API_KEY configured."
                    pixabayReady -> "Optional — not needed while Pixabay is active. Add PEXELS_API_KEY anytime for extra results."
                    else -> "Set PEXELS_API_KEY in AI Studio Secrets panel to enable Pexels stock search."
                }
            ),
            ServiceConfigStatus(
                name = "Google Veo Video Generation",
                purpose = "AI-generated short video clips per scene",
                status = ServiceStatusKind.UNAVAILABLE,
                detail = "Not available through the client Firebase AI Logic SDK yet. Use AI Image Gen, Stock Search, or Upload."
            ),
            ServiceConfigStatus(
                name = "Remote FFmpeg Cloud Render & 4K",
                purpose = "Server-side 4K rendering cluster",
                status = ServiceStatusKind.UNAVAILABLE,
                detail = "No external FFmpeg render server is attached in this Android app; rendering runs locally via Media3 (720p/1080p)."
            )
        )
    }
}
