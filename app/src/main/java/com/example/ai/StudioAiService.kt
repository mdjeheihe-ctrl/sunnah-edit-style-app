package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.model.AnimationPreset
import com.example.model.AssetStatus
import com.example.model.EditingStyle
import com.example.model.SceneAssetType
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import com.example.model.TransitionPreset
import com.example.model.VideoFormat
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val TAG = "StudioAiService"
private const val ANALYSIS_MODEL = "gemini-3.8-flash"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // Safe inline payload ceiling

data class ScriptAnalysisOutput(
    val resolvedStyle: EditingStyle,
    val aiNotes: String,
    val scenes: List<SceneClip>,
    val subtitles: List<SubtitleCue>
)

data class GeneratedImageResult(
    val file: File,
    val uri: Uri,
    val width: Int,
    val height: Int
)

class StudioAiService {

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "resolvedStyle" to Schema.string("Best editing style: DOCUMENTARY or DYNAMIC_YOUTUBE"),
            "aiNotes" to Schema.string("Concise production plan notes and pacing rationale"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string("Short scene title"),
                        "startMs" to Schema.integer("Start timestamp in milliseconds"),
                        "endMs" to Schema.integer("End timestamp in milliseconds"),
                        "narrationSegment" to Schema.string("Exact narration text for this scene"),
                        "visualDescription" to Schema.string("Concrete, relevant visual direction (never generic filler)"),
                        "searchKeywords" to Schema.string("3-5 concise stock search keywords"),
                        "recommendedAssetType" to Schema.string("STOCK_VIDEO, IMAGE, AI_IMAGE, SCREEN_RECORDING, SCREENSHOT, or MOTION_GRAPHIC"),
                        "onScreenText" to Schema.string("Short optional lower-third or motion graphic label"),
                        "animationSuggestion" to Schema.string("NONE, KEN_BURNS, PUNCH_ZOOM, SLIDE_UP, FADE_IN, or HIGHLIGHT_PULSE"),
                        "transitionSuggestion" to Schema.string("CUT, CROSSFADE, FLASH, DIP_BLACK, or SLIDE")
                    )
                ),
                description = "Ordered list of narration-synchronized scenes with non-equal durations matching meaning and pacing."
            ),
            "subtitles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer("Start ms"),
                        "endMs" to Schema.integer("End ms"),
                        "text" to Schema.string("Readable subtitle phrase (max 12 words)"),
                        "highlightWord" to Schema.string("One important keyword to emphasize, or empty string")
                    )
                ),
                description = "Synchronized sentence/phrase subtitles covering the full narration."
            )
        )
    )

    private val singleSceneSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Updated short scene title"),
            "visualDescription" to Schema.string("Fresh, concrete visual concept"),
            "searchKeywords" to Schema.string("3-5 targeted stock search keywords"),
            "recommendedAssetType" to Schema.string("STOCK_VIDEO, IMAGE, AI_IMAGE, SCREEN_RECORDING, SCREENSHOT, or MOTION_GRAPHIC"),
            "onScreenText" to Schema.string("Short crisp on-screen label or key stat"),
            "animationSuggestion" to Schema.string("NONE, KEN_BURNS, PUNCH_ZOOM, SLIDE_UP, FADE_IN, or HIGHLIGHT_PULSE"),
            "transitionSuggestion" to Schema.string("CUT, CROSSFADE, FLASH, DIP_BLACK, or SLIDE")
        )
    )

    private val subtitleSchema = Schema.obj(
        properties = mapOf(
            "subtitles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer("Start ms"),
                        "endMs" to Schema.integer("End ms"),
                        "text" to Schema.string("Transcribed caption line"),
                        "highlightWord" to Schema.string("Key emphasis word or empty")
                    )
                )
            )
        )
    )

    suspend fun analyzeScriptAndPlanScenes(
        projectId: String,
        topic: String,
        script: String,
        voiceoverDurationMs: Long,
        format: VideoFormat,
        requestedStyle: EditingStyle,
        language: String
    ): Result<ScriptAnalysisOutput> = try {
        val wordCount = script.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
        val estimatedTotalMs = if (voiceoverDurationMs >= 2000L) {
            voiceoverDurationMs
        } else {
            ((wordCount / 2.4) * 1000.0).toLong().coerceIn(8_000L, 600_000L)
        }

        val model = Firebase.ai.generativeModel(
            modelName = ANALYSIS_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                temperature = 0.45f
            }
        )

        val prompt = """
            You are a senior video director and editor creating a production storyboard.
            Language: $language
            Video Topic: ${topic.ifBlank { "General explainer" }}
            Aspect Ratio: ${format.ratioLabel} (${format.label})
            Requested Style: ${requestedStyle.name} (${requestedStyle.description})
            Target Total Duration: ${estimatedTotalMs} ms (${estimatedTotalMs / 1000.0}s)

            Full Narration Script:
            \"\"\"
            $script
            \"\"\"

            Rules:
            1. Divide the script into meaningful visual scenes based on narrative shifts (NOT equal lengths).
            2. Scene 1 starts at 0 ms and the final scene ends at $estimatedTotalMs ms with zero gaps or overlaps.
            3. For DOCUMENTARY: prefer relevant B-roll, slow KEN_BURNS, clean CROSSFADE/CUT transitions, restrained on-screen labels.
            4. For DYNAMIC_YOUTUBE: allow slightly faster visual beats, PUNCH_ZOOM / HIGHLIGHT_PULSE, punchy on-screen callouts, FLASH/SLIDE accents.
            5. If Requested Style is AUTO, pick DOCUMENTARY or DYNAMIC_YOUTUBE based on tone.
            6. Provide concrete visual descriptions and specific search keywords — never generic filler.
            7. Generate tight, readable subtitles (3-10 words per cue) synchronized from 0 ms to $estimatedTotalMs ms.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val rawText = response.text?.trim().orEmpty()
        if (rawText.isBlank()) {
            return Result.failure(IllegalStateException("Gemini returned an empty storyboard response."))
        }

        val parsed = parseAnalysisJson(rawText, projectId, estimatedTotalMs, requestedStyle)
        Result.success(parsed)
    } catch (e: TimeoutCancellationException) {
        Result.failure(IllegalStateException("AI analysis timed out after 60 seconds. Please retry."))
    } catch (e: QuotaExceededException) {
        Result.failure(IllegalStateException("AI quota limit reached. Please wait a moment and try again."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "analyzeScriptAndPlanScenes failed", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to analyze narration script."))
    }

    suspend fun regenerateSingleScene(
        project: StudioProject,
        scene: SceneClip
    ): Result<SceneClip> = try {
        val model = Firebase.ai.generativeModel(
            modelName = ANALYSIS_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = singleSceneSchema
                temperature = 0.7f
            }
        )

        val prompt = """
            Refresh the visual concept for ONE scene in an existing video project.
            Do NOT alter the narration text or timestamps.
            Topic: ${project.topic}
            Style: ${project.editingStyle}
            Format: ${project.videoFormatEnum.ratioLabel}
            Language: ${project.language}
            Scene Title: ${scene.title}
            Narration Segment: "${scene.narrationSegment}"
            Previous Visual Idea: "${scene.visualDescription}"

            Provide a stronger, more specific, fresh visual direction, targeted search keywords, crisp on-screen text, animation, and transition.
        """.trimIndent()

        val response = withTimeout(45_000L) {
            model.generateContent(prompt)
        }
        val rawText = response.text?.trim().orEmpty()
        if (rawText.isBlank()) {
            return Result.failure(IllegalStateException("Gemini returned an empty scene refresh."))
        }
        val obj = JSONObject(rawText)
        val refreshed = scene.copy(
            title = obj.optString("title", scene.title).take(120).ifBlank { scene.title },
            visualDescription = obj.optString("visualDescription", scene.visualDescription).take(2000),
            searchKeywords = obj.optString("searchKeywords", scene.searchKeywords).take(400),
            recommendedAssetType = parseAssetType(obj.optString("recommendedAssetType", scene.recommendedAssetType)).name,
            onScreenText = obj.optString("onScreenText", scene.onScreenText).take(300),
            animationSuggestion = parseAnimation(obj.optString("animationSuggestion", scene.animationSuggestion)).name,
            transitionSuggestion = parseTransition(obj.optString("transitionSuggestion", scene.transitionSuggestion)).name
        )
        Result.success(refreshed)
    } catch (e: TimeoutCancellationException) {
        Result.failure(IllegalStateException("Scene visual refresh timed out."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "regenerateSingleScene failed", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to refresh scene visuals."))
    }

    suspend fun transcribeAudioToSubtitles(
        context: Context,
        audioUri: Uri,
        projectId: String,
        durationMs: Long,
        language: String
    ): Result<List<SubtitleCue>> = try {
        val (bytes, mimeType) = withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(audioUri) ?: "audio/mpeg"
            val stream = context.contentResolver.openInputStream(audioUri)
                ?: throw IllegalStateException("Could not open the selected voiceover file.")
            val data = stream.use { it.readBytes() }
            if (data.size > MAX_INLINE_AUDIO_BYTES) {
                throw IllegalStateException(
                    "Voiceover is ${data.size / (1024 * 1024)} MB (over the 18 MB inline AI transcription limit). Please import an .SRT file or generate subtitles from your script."
                )
            }
            data to mime
        }

        val model = Firebase.ai.generativeModel(
            modelName = ANALYSIS_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = subtitleSchema
                temperature = 0.2f
            }
        )

        val prompt = """
            Transcribe this $language voiceover accurately into concise subtitle cues.
            Total duration: $durationMs ms.
            Keep cues 3-10 words each with accurate startMs and endMs timestamps within 0..$durationMs.
            Include a single highlightWord per cue when a key noun/verb stands out.
        """.trimIndent()

        val response = withTimeout(90_000L) {
            model.generateContent(
                content {
                    inlineData(bytes, mimeType)
                    text(prompt)
                }
            )
        }
        val raw = response.text?.trim().orEmpty()
        if (raw.isBlank()) {
            return Result.failure(IllegalStateException("Gemini returned empty transcription output."))
        }
        val arr = JSONObject(raw).optJSONArray("subtitles")
        val cues = mutableListOf<SubtitleCue>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val text = item.optString("text", "").trim()
                if (text.isBlank()) continue
                val start = item.optLong("startMs", 0L).coerceAtLeast(0L)
                val end = item.optLong("endMs", start + 2500L).coerceAtLeast(start + 400L)
                cues.add(
                    SubtitleCue(
                        projectId = projectId,
                        startMs = start,
                        endMs = end,
                        text = text.take(500),
                        position = SubtitlePosition.BOTTOM.name,
                        fontStyle = SubtitleFontStyle.CLEAN_SANS.name,
                        highlightWord = item.optString("highlightWord", "").take(60)
                    )
                )
            }
        }
        if (cues.isEmpty()) {
            Result.failure(IllegalStateException("No speech cues were detected in the voiceover audio."))
        } else {
            Result.success(cues)
        }
    } catch (e: TimeoutCancellationException) {
        Result.failure(IllegalStateException("Audio transcription timed out. Try a shorter clip or import SRT."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "transcribeAudioToSubtitles failed", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "Audio transcription failed."))
    }

    suspend fun generateSceneImage(
        context: Context,
        prompt: String,
        format: VideoFormat
    ): Result<GeneratedImageResult> = try {
        val ratio = when (format) {
            VideoFormat.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            VideoFormat.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            VideoFormat.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val model = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = config
        )

        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
            ?: return Result.failure(
                IllegalStateException("No image was returned by Gemini. Confirm your Firebase project is on the Blaze plan.")
            )

        val file = withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "ai_assets").apply { mkdirs() }
            val out = File(dir, "scene_ai_${System.currentTimeMillis()}.jpg")
            FileOutputStream(out).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
            }
            out
        }
        Result.success(
            GeneratedImageResult(
                file = file,
                uri = Uri.fromFile(file),
                width = bitmap.width,
                height = bitmap.height
            )
        )
    } catch (e: TimeoutCancellationException) {
        Result.failure(IllegalStateException("AI image generation timed out after 60 seconds."))
    } catch (e: QuotaExceededException) {
        Result.failure(
            IllegalStateException("AI image quota exceeded or Blaze plan billing required. Please check Firebase billing.")
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "generateSceneImage failed", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "AI image generation failed."))
    }

    private fun parseAnalysisJson(
        rawJson: String,
        projectId: String,
        totalDurationMs: Long,
        requestedStyle: EditingStyle
    ): ScriptAnalysisOutput {
        val root = JSONObject(rawJson)
        val styleRaw = root.optString("resolvedStyle", "")
        val resolvedStyle = when {
            requestedStyle != EditingStyle.AUTO -> requestedStyle
            styleRaw.contains("DYNAMIC", ignoreCase = true) -> EditingStyle.DYNAMIC_YOUTUBE
            else -> EditingStyle.DOCUMENTARY
        }
        val aiNotes = root.optString("aiNotes", "Storyboard generated from narration script.").take(2000)

        val scenesArr = root.optJSONArray("scenes")
        val scenes = mutableListOf<SceneClip>()
        var cursorMs = 0L

        if (scenesArr != null) {
            for (i in 0 until scenesArr.length()) {
                val obj = scenesArr.optJSONObject(i) ?: continue
                val start = obj.optLong("startMs", cursorMs).coerceAtLeast(cursorMs)
                val rawEnd = obj.optLong("endMs", start + 4000L)
                val end = if (i == scenesArr.length() - 1) {
                    totalDurationMs.coerceAtLeast(start + 1500L)
                } else {
                    rawEnd.coerceAtLeast(start + 1500L)
                }
                cursorMs = end
                scenes.add(
                    SceneClip(
                        projectId = projectId,
                        orderIndex = i.toLong(),
                        trackIndex = 0L,
                        title = obj.optString("title", "Scene ${i + 1}").take(120).ifBlank { "Scene ${i + 1}" },
                        startMs = start,
                        endMs = end,
                        narrationSegment = obj.optString("narrationSegment", "").take(4000),
                        visualDescription = obj.optString("visualDescription", "").take(2000),
                        searchKeywords = obj.optString("searchKeywords", "").take(400),
                        recommendedAssetType = parseAssetType(obj.optString("recommendedAssetType", "STOCK_VIDEO")).name,
                        onScreenText = obj.optString("onScreenText", "").take(300),
                        animationSuggestion = parseAnimation(obj.optString("animationSuggestion", "KEN_BURNS")).name,
                        transitionSuggestion = parseTransition(obj.optString("transitionSuggestion", "CROSSFADE")).name,
                        assetSource = "Pending Selection",
                        assetStatus = AssetStatus.MISSING.name,
                        approved = false
                    )
                )
            }
        }

        if (scenes.isEmpty()) {
            throw IllegalStateException("Gemini did not produce any scenes from the script.")
        }

        val subsArr = root.optJSONArray("subtitles")
        val subtitles = mutableListOf<SubtitleCue>()
        val fontStyle = if (resolvedStyle == EditingStyle.DOCUMENTARY) {
            SubtitleFontStyle.EDITORIAL_SERIF.name
        } else {
            SubtitleFontStyle.TECH_DISPLAY.name
        }

        if (subsArr != null) {
            for (i in 0 until subsArr.length()) {
                val obj = subsArr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "").trim()
                if (text.isBlank()) continue
                val start = obj.optLong("startMs", 0L).coerceAtLeast(0L)
                val end = obj.optLong("endMs", start + 2500L).coerceAtLeast(start + 400L)
                subtitles.add(
                    SubtitleCue(
                        projectId = projectId,
                        startMs = start,
                        endMs = end,
                        text = text.take(500),
                        position = SubtitlePosition.BOTTOM.name,
                        fontStyle = fontStyle,
                        fontSizeSp = if (resolvedStyle == EditingStyle.DYNAMIC_YOUTUBE) 20L else 18L,
                        highlightWord = obj.optString("highlightWord", "").take(60)
                    )
                )
            }
        }

        return ScriptAnalysisOutput(
            resolvedStyle = resolvedStyle,
            aiNotes = aiNotes,
            scenes = scenes,
            subtitles = subtitles
        )
    }

    private fun parseAssetType(raw: String): SceneAssetType = when {
        raw.contains("STOCK", true) -> SceneAssetType.STOCK_VIDEO
        raw.contains("AI_IMAGE", true) -> SceneAssetType.AI_IMAGE
        raw.contains("SCREEN_REC", true) -> SceneAssetType.SCREEN_RECORDING
        raw.contains("SCREENSHOT", true) -> SceneAssetType.SCREENSHOT
        raw.contains("MOTION", true) -> SceneAssetType.MOTION_GRAPHIC
        raw.contains("VEO", true) || raw.contains("AI_VIDEO", true) -> SceneAssetType.AI_VIDEO
        else -> SceneAssetType.IMAGE
    }

    private fun parseAnimation(raw: String): AnimationPreset =
        AnimationPreset.entries.firstOrNull { raw.equals(it.name, ignoreCase = true) }
            ?: AnimationPreset.KEN_BURNS

    private fun parseTransition(raw: String): TransitionPreset =
        TransitionPreset.entries.firstOrNull { raw.equals(it.name, ignoreCase = true) }
            ?: TransitionPreset.CROSSFADE
}
