package com.example.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.SubtitleCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * Hardware-accelerated on-device Media3 Transformer MP4 render engine.
 * Composites all 7 timeline tracks:
 * - Track 1: Main video/image/placeholder scenes with real clip speed
 * - Track 2: B-roll PiP overlays
 * - Track 3: Images & graphics overlays
 * - Track 4: Animated motion graphic cards + styled timed subtitles
 * - Track 5: Preserved Voiceover with real fade-in/out envelopes
 * - Track 6: Ducked Background Music with real fade-in/out envelopes
 * - Track 7: Mixed SFX cues positioned at exact timestamps
 */
@OptIn(UnstableApi::class)
class StudioExportEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    fun startExport(
        project: StudioProject,
        scenes: List<SceneClip>,
        subtitles: List<SubtitleCue>,
        scope: CoroutineScope,
        onProgress: (percent: Int, stage: String) -> Unit,
        onSuccess: (outputFile: File, fileSizeBytes: Long, durationMs: Long, galleryUri: Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val mainTrackScenes = scenes
            .filter { it.trackIndex == 0L }
            .sortedBy { it.orderIndex }
        if (mainTrackScenes.isEmpty()) {
            onError("No scenes on Track 1 (Main Video). Generate or add at least one scene first.")
            return
        }

        scope.launch {
            var loadedOverlays: List<LoadedOverlayLayer> = emptyList()
            try {
                onProgress(3, "Preparing all 7 tracks (${project.videoFormatEnum.ratioLabel} ${project.qualityEnum.shortLabel})...")

                val format = project.videoFormatEnum
                val quality = project.qualityEnum
                val outW = format.widthFor(quality)
                val outH = format.heightFor(quality)

                val serifTf = runCatching { ResourcesCompat.getFont(context, R.font.playfair_display) }.getOrNull()
                val displayTf = runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
                val monoTf = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()

                // Preload Track 2 (B-roll) & Track 3 (Graphics) overlay bitmaps on IO thread
                val overlayClips = scenes.filter { (it.trackIndex == 1L || it.trackIndex == 2L) && !it.assetUri.isNullOrBlank() }
                loadedOverlays = withContext(Dispatchers.IO) {
                    StudioVideoEffects.loadOverlayLayers(context, overlayClips, outW, outH)
                }

                val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
                exportsDir.listFiles()?.forEach { old ->
                    if (System.currentTimeMillis() - old.lastModified() > 3_600_000L) {
                        old.delete()
                    }
                }
                val safeSlug = project.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "studio_video" }
                val outputFile = File(exportsDir, "${safeSlug}_${System.currentTimeMillis()}.mp4")

                var offsetMs = 0L
                val visualItems = mutableListOf<EditedMediaItem>()
                val hasSeparateVoiceover = !project.voiceoverUri.isNullOrBlank()

                for (scene in mainTrackScenes) {
                    val rawClipDurMs = scene.durationMs.coerceAtLeast(1_000L)
                    val speed = scene.speed.toFloat().coerceIn(0.25f, 4.0f)
                    val resolvedUri: Uri
                    val isImage: Boolean

                    if (!scene.assetUri.isNullOrBlank()) {
                        resolvedUri = Uri.parse(scene.assetUri)
                        isImage = MediaMetadataHelper.isImageMime(scene.assetMimeType, scene.assetUri)
                    } else {
                        resolvedUri = MediaMetadataHelper.createPlaceholderCardUri(context, scene, format)
                        isImage = true
                    }

                    val renderedDurMs = if (isImage) {
                        rawClipDurMs
                    } else {
                        (rawClipDurMs / speed).toLong().coerceAtLeast(500L)
                    }

                    val videoEffects = StudioVideoEffects.buildSceneVideoEffects(
                        scene = scene,
                        sceneTimelineOffsetMs = offsetMs,
                        subtitles = subtitles,
                        subtitlesEnabled = project.subtitlesEnabled,
                        overlayLayers = loadedOverlays,
                        isVideoClip = !isImage,
                        format = format,
                        quality = quality,
                        serifTypeface = serifTf,
                        displayTypeface = displayTf,
                        monoTypeface = monoTf
                    )
                    offsetMs += renderedDurMs

                    val itemBuilder = MediaItem.Builder().setUri(resolvedUri)
                    val editedBuilder = if (isImage) {
                        itemBuilder.setImageDurationMs(rawClipDurMs)
                        EditedMediaItem.Builder(itemBuilder.build())
                            .setFrameRate(30)
                            .setRemoveAudio(true)
                            .setEffects(Effects(emptyList(), videoEffects))
                    } else {
                        itemBuilder.setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(0L)
                                .setEndPositionMs(rawClipDurMs)
                                .build()
                        )
                        val clipGain = if (scene.muted) 0f else scene.volume.toFloat().coerceIn(0f, 1.5f)
                        val audioEffects = mutableListOf<AudioProcessor>()
                        if (kotlin.math.abs(speed - 1.0f) > 0.03f) {
                            audioEffects.add(SonicAudioProcessor().apply { setSpeed(speed) })
                        }
                        val effectiveGain = if (hasSeparateVoiceover) clipGain * 0.22f else clipGain
                        audioEffects.add(
                            FadeAndGainAudioProcessor(
                                gain = effectiveGain,
                                fadeInMs = 120L,
                                fadeOutMs = 120L,
                                totalDurationMs = renderedDurMs
                            )
                        )
                        EditedMediaItem.Builder(itemBuilder.build())
                            .setRemoveAudio(scene.muted || (hasSeparateVoiceover && clipGain <= 0.01f))
                            .setEffects(Effects(audioEffects, videoEffects))
                    }
                    visualItems.add(editedBuilder.build())
                }

                val sequences = mutableListOf<EditedMediaItemSequence>()
                sequences.add(EditedMediaItemSequence.Builder(visualItems).build())

                // Track 5: Voiceover with real PCM fade-in / fade-out envelopes (pitch & speed preserved)
                if (hasSeparateVoiceover) {
                    val voUri = Uri.parse(project.voiceoverUri)
                    val voDur = project.voiceoverDurationMs.takeIf { it > 0L } ?: offsetMs
                    val voProcessor = FadeAndGainAudioProcessor(
                        gain = project.voiceoverVolume.toFloat().coerceIn(0f, 1.5f),
                        fadeInMs = project.fadeInMs.coerceIn(0L, 5_000L),
                        fadeOutMs = project.fadeOutMs.coerceIn(0L, 5_000L),
                        totalDurationMs = voDur,
                        reverbWet = 0f
                    )
                    val voItem = EditedMediaItem.Builder(MediaItem.fromUri(voUri))
                        .setRemoveVideo(true)
                        .setEffects(Effects(listOf(voProcessor), emptyList()))
                        .build()
                    sequences.add(EditedMediaItemSequence.Builder(listOf(voItem)).build())
                }

                // Track 6: Background music with real fade-in / fade-out + ducking
                if (project.bgMusicEnabled && project.bgMusicVolume > 0.01) {
                    val bgUri = if (!project.bgMusicUri.isNullOrBlank()) {
                        Uri.parse(project.bgMusicUri)
                    } else {
                        AmbientAudioGenerator.ensureAmbientTrackUri(context)
                    }
                    val duckFactor = if (hasSeparateVoiceover) {
                        (1.0 - project.audioDuckingAmount.coerceIn(0.0, 0.9)).toFloat()
                    } else {
                        1.0f
                    }
                    val effectiveBgGain = (project.bgMusicVolume.toFloat() * duckFactor).coerceIn(0f, 1.2f)
                    val bgProcessor = FadeAndGainAudioProcessor(
                        gain = effectiveBgGain,
                        fadeInMs = project.fadeInMs.coerceIn(0L, 8_000L),
                        fadeOutMs = project.fadeOutMs.coerceIn(0L, 8_000L),
                        totalDurationMs = offsetMs,
                        reverbWet = 0.25f
                    )
                    val bgItem = EditedMediaItem.Builder(MediaItem.fromUri(bgUri))
                        .setRemoveVideo(true)
                        .setEffects(Effects(listOf(bgProcessor), emptyList()))
                        .build()
                    sequences.add(
                        EditedMediaItemSequence.Builder(listOf(bgItem))
                            .setIsLooping(true)
                            .build()
                    )
                }

                // Track 7: Mixed Sound Effects (SFX) WAV positioned at exact cue timestamps
                val sfxClips = scenes.filter { it.trackIndex == 6L }
                val mixedSfxUri = SfxLibrary.buildMixedSfxTrackWav(
                    context = context,
                    sfxClips = sfxClips,
                    totalDurationMs = offsetMs,
                    masterSfxVolume = project.sfxVolume.toFloat().coerceIn(0f, 1.5f)
                )
                if (mixedSfxUri != null) {
                    val sfxItem = EditedMediaItem.Builder(MediaItem.fromUri(mixedSfxUri))
                        .setRemoveVideo(true)
                        .build()
                    sequences.add(EditedMediaItemSequence.Builder(listOf(sfxItem)).build())
                }

                val composition = Composition.Builder(sequences).build()
                val layersRef = loadedOverlays
                withContext(Dispatchers.Main) {
                    launchTransformer(
                        composition = composition,
                        outputFile = outputFile,
                        expectedDurationMs = offsetMs,
                        scope = scope,
                        onCleanup = { layersRef.forEach { runCatching { it.bitmap.recycle() } } },
                        onProgress = onProgress,
                        onSuccess = onSuccess,
                        onError = onError
                    )
                }
            } catch (e: Exception) {
                loadedOverlays.forEach { runCatching { it.bitmap.recycle() } }
                onError(e.localizedMessage ?: "Failed to assemble composition for export.")
            }
        }
    }

    private fun launchTransformer(
        composition: Composition,
        outputFile: File,
        expectedDurationMs: Long,
        scope: CoroutineScope,
        onCleanup: () -> Unit,
        onProgress: (Int, String) -> Unit,
        onSuccess: (File, Long, Long, Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        stopPolling()
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    activeTransformer = null
                    onCleanup()
                    scope.launch {
                        val galleryUri = saveMp4ToGallery(outputFile)
                        onSuccess(
                            outputFile,
                            outputFile.length(),
                            exportResult.durationMs.takeIf { it > 0L } ?: expectedDurationMs,
                            galleryUri
                        )
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopPolling()
                    activeTransformer = null
                    onCleanup()
                    onError(exportException.localizedMessage ?: "Hardware MP4 render failed.")
                }
            })
            .build()

        activeTransformer = transformer
        transformer.start(composition, outputFile.absolutePath)

        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val active = activeTransformer ?: return
                val state = active.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    val stage = when {
                        pct < 25 -> "Compositing Tracks 1–3 & motion graphics..."
                        pct < 75 -> "Encoding H.264 video, fades, ducked BGM & SFX..."
                        else -> "Finalizing MP4 container..."
                    }
                    onProgress(pct, stage)
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 200L)
    }

    fun cancelExport() {
        mainHandler.post {
            stopPolling()
            runCatching { activeTransformer?.cancel() }
            activeTransformer = null
        }
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private suspend fun saveMp4ToGallery(file: File): Uri? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AIVideoStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out, bufferSize = 32_768)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrNull()
    }
}
