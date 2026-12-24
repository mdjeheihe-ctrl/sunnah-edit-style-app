package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ExportRecord
import com.example.model.MediaLibraryItem
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.StudioTemplate
import com.example.model.SubtitleCue
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StudioRepository(context: Context) {

    private val appContext = context.applicationContext

    /**
     * When Firebase isn't bundled in the build (no google-services.json), every call is served
     * by an on-device store instead of Firestore, so the app works offline instead of crashing.
     */
    private val local: LocalStudioStore? =
        if (FirebaseAvailability.isConfigured(appContext)) null else LocalStudioStore.get(appContext)

    /** True when projects are stored on this device only (Firebase not configured). */
    val isLocalMode: Boolean get() = local != null

    private val databaseId = appContext.getString(R.string.firestore_database_id)

    // Lazy: FirebaseFirestore.getInstance() throws when Firebase isn't initialized.
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance(databaseId) }

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your studio.")

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun unwrapFirestoreFailure(cause: Throwable): Throwable {
        if (cause is CancellationException) {
            val fsError = generateSequence(cause as Throwable?) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fsError != null) return fsError
        }
        return cause
    }

    private fun userProjectsRef(uid: String) = db.collection("users").document(uid).collection("projects")
    private fun projectScenesRef(uid: String, projectId: String) = userProjectsRef(uid).document(projectId).collection("scenes")
    private fun projectSubtitlesRef(uid: String, projectId: String) = userProjectsRef(uid).document(projectId).collection("subtitles")
    private fun userMediaRef(uid: String) = db.collection("users").document(uid).collection("media")
    private fun userExportsRef(uid: String) = db.collection("users").document(uid).collection("exports")
    private fun userTemplatesRef(uid: String) = db.collection("users").document(uid).collection("templates")

    // -------- Projects --------

    fun observeProjects(uid: String): Flow<List<StudioProject>> = local?.observeProjects(uid) ?:
        userProjectsRef(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(StudioProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/projects")
                emit(emptyList())
            }

    suspend fun createProject(project: StudioProject): Result<StudioProject> = local?.createProject(project) ?: try {
        val uid = requireUserId()
        val id = project.id.takeIf { it.isNotBlank() } ?: newDocId("proj")
        val path = "users/$uid/projects/$id"
        val payload = buildProjectCreateMap(uid, project)
        userProjectsRef(uid).document(id).set(payload).await()
        Result.success(project.copy(id = id, userId = uid))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/current/projects")
        Result.failure(e)
    }

    suspend fun updateProject(projectId: String, updates: Map<String, Any?>): Result<Unit> = local?.updateProject(projectId, updates) ?: try {
        val uid = requireUserId()
        val safeUpdates = updates.toMutableMap().apply {
            remove("id")
            remove("userId")
            remove("createdAt")
            this["updatedAt"] = FieldValue.serverTimestamp()
        }
        val cleanUpdates = safeUpdates.entries.associate { (k, v) -> k to v }
        userProjectsRef(uid).document(projectId).update(cleanUpdates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/current/projects/$projectId")
        Result.failure(e)
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = local?.deleteProject(projectId) ?: try {
        val uid = requireUserId()
        // Delete child scenes & subtitles first in bounded batches
        val scenes = projectScenesRef(uid, projectId).get().await().documents
        val subs = projectSubtitlesRef(uid, projectId).get().await().documents
        val refs = scenes.map { it.reference } + subs.map { it.reference } + userProjectsRef(uid).document(projectId)
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/projects/$projectId")
        Result.failure(e)
    }

    private fun buildProjectCreateMap(uid: String, p: StudioProject): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to p.name.trim().take(120).ifEmpty { "Untitled Video" },
        "topic" to p.topic.trim().take(240),
        "script" to p.script.take(30000),
        "format" to p.format,
        "editingStyle" to p.editingStyle,
        "quality" to p.quality,
        "language" to p.language.trim().take(40).ifEmpty { "English" },
        "voiceoverUri" to p.voiceoverUri?.take(1000),
        "voiceoverName" to p.voiceoverName?.take(200),
        "voiceoverDurationMs" to p.voiceoverDurationMs.coerceAtLeast(0L),
        "bgMusicUri" to p.bgMusicUri?.take(1000),
        "bgMusicName" to p.bgMusicName?.take(200),
        "bgMusicEnabled" to p.bgMusicEnabled,
        "voiceoverVolume" to p.voiceoverVolume.coerceIn(0.0, 1.5),
        "bgMusicVolume" to p.bgMusicVolume.coerceIn(0.0, 1.5),
        "sfxVolume" to p.sfxVolume.coerceIn(0.0, 1.5),
        "audioDuckingAmount" to p.audioDuckingAmount.coerceIn(0.0, 1.0),
        "fadeInMs" to p.fadeInMs.coerceIn(0L, 15000L),
        "fadeOutMs" to p.fadeOutMs.coerceIn(0L, 15000L),
        "subtitlesEnabled" to p.subtitlesEnabled,
        "status" to p.status,
        "currentStage" to p.currentStage.coerceIn(0L, 9L),
        "thumbnailUri" to p.thumbnailUri?.take(1000),
        "aiNotes" to p.aiNotes?.take(2000),
        "sceneCount" to p.sceneCount.coerceIn(0L, 200L),
        "lastExportPath" to p.lastExportPath?.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    // -------- Scenes --------

    fun observeScenes(uid: String, projectId: String): Flow<List<SceneClip>> = local?.observeScenes(uid, projectId) ?:
        projectScenesRef(uid, projectId)
            .orderBy("orderIndex", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(SceneClip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/projects/$projectId/scenes")
                emit(emptyList())
            }

    suspend fun upsertScene(projectId: String, scene: SceneClip): Result<SceneClip> = local?.upsertScene(projectId, scene) ?: try {
        val uid = requireUserId()
        val id = scene.id.takeIf { it.isNotBlank() } ?: newDocId("scn")
        val ref = projectScenesRef(uid, projectId).document(id)
        if (scene.id.isBlank() || scene.createdAt == null) {
            ref.set(buildSceneCreateMap(uid, projectId, scene)).await()
        } else {
            val updateMap = buildSceneUpdateMap(scene)
            ref.update(updateMap).await()
        }
        Result.success(scene.copy(id = id, userId = uid, projectId = projectId))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/current/projects/$projectId/scenes")
        Result.failure(e)
    }

    suspend fun updateSceneFields(projectId: String, sceneId: String, updates: Map<String, Any?>): Result<Unit> = local?.updateSceneFields(projectId, sceneId, updates) ?: try {
        val uid = requireUserId()
        val safeUpdates = updates.toMutableMap().apply {
            remove("id")
            remove("userId")
            remove("projectId")
            remove("createdAt")
            this["updatedAt"] = FieldValue.serverTimestamp()
        }
        projectScenesRef(uid, projectId).document(sceneId).update(safeUpdates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/current/projects/$projectId/scenes/$sceneId")
        Result.failure(e)
    }

    suspend fun replaceAllScenes(projectId: String, newScenes: List<SceneClip>): Result<List<SceneClip>> = local?.replaceAllScenes(projectId, newScenes) ?: try {
        val uid = requireUserId()
        val existingDocs = projectScenesRef(uid, projectId).get().await().documents
        val assigned = newScenes.take(200).mapIndexed { index, sc ->
            val id = sc.id.takeIf { it.isNotBlank() } ?: newDocId("scn")
            sc.copy(id = id, userId = uid, projectId = projectId, orderIndex = index.toLong())
        }
        val batch = db.batch()
        existingDocs.forEach { batch.delete(it.reference) }
        assigned.forEach { sc ->
            batch.set(projectScenesRef(uid, projectId).document(sc.id), buildSceneCreateMap(uid, projectId, sc))
        }
        batch.update(
            userProjectsRef(uid).document(projectId),
            mapOf(
                "sceneCount" to assigned.size.toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(assigned)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/current/projects/$projectId/scenes")
        Result.failure(e)
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> = local?.deleteScene(projectId, sceneId) ?: try {
        val uid = requireUserId()
        projectScenesRef(uid, projectId).document(sceneId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/projects/$projectId/scenes/$sceneId")
        Result.failure(e)
    }

    private fun buildSceneCreateMap(uid: String, projectId: String, s: SceneClip): Map<String, Any> = mapOf(
        "userId" to uid,
        "projectId" to projectId,
        "orderIndex" to s.orderIndex.coerceIn(0L, 500L),
        "trackIndex" to s.trackIndex.coerceIn(0L, 6L),
        "title" to s.title.trim().take(120).ifEmpty { "Scene" },
        "startMs" to s.startMs.coerceAtLeast(0L),
        "endMs" to s.endMs.coerceAtLeast(s.startMs.coerceAtLeast(0L)),
        "narrationSegment" to s.narrationSegment.take(4000),
        "visualDescription" to s.visualDescription.take(2000),
        "searchKeywords" to s.searchKeywords.take(400),
        "recommendedAssetType" to s.recommendedAssetType,
        "onScreenText" to s.onScreenText.take(300),
        "animationSuggestion" to s.animationSuggestion,
        "transitionSuggestion" to s.transitionSuggestion,
        "assetSource" to s.assetSource.take(120),
        "assetStatus" to s.assetStatus,
        "assetUri" to s.assetUri?.take(1000),
        "assetThumbnailUri" to s.assetThumbnailUri?.take(1000),
        "assetMimeType" to s.assetMimeType?.take(100),
        "assetCredit" to s.assetCredit?.take(300),
        "approved" to s.approved,
        "volume" to s.volume.coerceIn(0.0, 1.5),
        "muted" to s.muted,
        "opacity" to s.opacity.coerceIn(0.0, 1.0),
        "speed" to s.speed.coerceIn(0.25, 4.0),
        "cropScale" to s.cropScale.coerceIn(1.0, 2.5),
        "textColorHex" to s.textColorHex.take(16).ifEmpty { "#FFFFFF" },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    private fun buildSceneUpdateMap(s: SceneClip): Map<String, Any?> = mapOf(
        "orderIndex" to s.orderIndex.coerceIn(0L, 500L),
        "trackIndex" to s.trackIndex.coerceIn(0L, 6L),
        "title" to s.title.trim().take(120).ifEmpty { "Scene" },
        "startMs" to s.startMs.coerceAtLeast(0L),
        "endMs" to s.endMs.coerceAtLeast(s.startMs.coerceAtLeast(0L)),
        "narrationSegment" to s.narrationSegment.take(4000),
        "visualDescription" to s.visualDescription.take(2000),
        "searchKeywords" to s.searchKeywords.take(400),
        "recommendedAssetType" to s.recommendedAssetType,
        "onScreenText" to s.onScreenText.take(300),
        "animationSuggestion" to s.animationSuggestion,
        "transitionSuggestion" to s.transitionSuggestion,
        "assetSource" to s.assetSource.take(120),
        "assetStatus" to s.assetStatus,
        "assetUri" to s.assetUri?.take(1000),
        "assetThumbnailUri" to s.assetThumbnailUri?.take(1000),
        "assetMimeType" to s.assetMimeType?.take(100),
        "assetCredit" to s.assetCredit?.take(300),
        "approved" to s.approved,
        "volume" to s.volume.coerceIn(0.0, 1.5),
        "muted" to s.muted,
        "opacity" to s.opacity.coerceIn(0.0, 1.0),
        "speed" to s.speed.coerceIn(0.25, 4.0),
        "cropScale" to s.cropScale.coerceIn(1.0, 2.5),
        "textColorHex" to s.textColorHex.take(16).ifEmpty { "#FFFFFF" },
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // -------- Subtitles --------

    fun observeSubtitles(uid: String, projectId: String): Flow<List<SubtitleCue>> = local?.observeSubtitles(uid, projectId) ?:
        projectSubtitlesRef(uid, projectId)
            .orderBy("startMs", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(SubtitleCue::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/projects/$projectId/subtitles")
                emit(emptyList())
            }

    suspend fun upsertSubtitle(projectId: String, cue: SubtitleCue): Result<SubtitleCue> = local?.upsertSubtitle(projectId, cue) ?: try {
        val uid = requireUserId()
        val id = cue.id.takeIf { it.isNotBlank() } ?: newDocId("sub")
        val ref = projectSubtitlesRef(uid, projectId).document(id)
        if (cue.id.isBlank() || cue.createdAt == null) {
            ref.set(buildSubtitleCreateMap(uid, projectId, cue)).await()
        } else {
            ref.update(
                mapOf(
                    "startMs" to cue.startMs.coerceAtLeast(0L),
                    "endMs" to cue.endMs.coerceAtLeast(cue.startMs.coerceAtLeast(0L)),
                    "text" to cue.text.trim().take(500).ifEmpty { " " },
                    "position" to cue.position,
                    "fontStyle" to cue.fontStyle,
                    "fontSizeSp" to cue.fontSizeSp.coerceIn(10L, 42L),
                    "textColorHex" to cue.textColorHex.take(16).ifEmpty { "#FFFFFF" },
                    "bgColorHex" to cue.bgColorHex.take(16).ifEmpty { "#CC0A0C10" },
                    "highlightWord" to cue.highlightWord.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(cue.copy(id = id, userId = uid, projectId = projectId))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/current/projects/$projectId/subtitles")
        Result.failure(e)
    }

    suspend fun replaceAllSubtitles(projectId: String, cues: List<SubtitleCue>): Result<List<SubtitleCue>> = local?.replaceAllSubtitles(projectId, cues) ?: try {
        val uid = requireUserId()
        val existingDocs = projectSubtitlesRef(uid, projectId).get().await().documents
        val assigned = cues.filter { it.text.isNotBlank() }.take(300).map { cue ->
            val id = cue.id.takeIf { it.isNotBlank() } ?: newDocId("sub")
            cue.copy(id = id, userId = uid, projectId = projectId)
        }
        val batch = db.batch()
        existingDocs.forEach { batch.delete(it.reference) }
        assigned.forEach { cue ->
            batch.set(projectSubtitlesRef(uid, projectId).document(cue.id), buildSubtitleCreateMap(uid, projectId, cue))
        }
        batch.commit().await()
        Result.success(assigned)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/current/projects/$projectId/subtitles")
        Result.failure(e)
    }

    suspend fun deleteSubtitle(projectId: String, subtitleId: String): Result<Unit> = local?.deleteSubtitle(projectId, subtitleId) ?: try {
        val uid = requireUserId()
        projectSubtitlesRef(uid, projectId).document(subtitleId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/projects/$projectId/subtitles/$subtitleId")
        Result.failure(e)
    }

    private fun buildSubtitleCreateMap(uid: String, projectId: String, cue: SubtitleCue): Map<String, Any> = mapOf(
        "userId" to uid,
        "projectId" to projectId,
        "startMs" to cue.startMs.coerceAtLeast(0L),
        "endMs" to cue.endMs.coerceAtLeast(cue.startMs.coerceAtLeast(0L)),
        "text" to cue.text.trim().take(500).ifEmpty { "Caption" },
        "position" to cue.position,
        "fontStyle" to cue.fontStyle,
        "fontSizeSp" to cue.fontSizeSp.coerceIn(10L, 42L),
        "textColorHex" to cue.textColorHex.take(16).ifEmpty { "#FFFFFF" },
        "bgColorHex" to cue.bgColorHex.take(16).ifEmpty { "#CC0A0C10" },
        "highlightWord" to cue.highlightWord.take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // -------- Media Library --------

    fun observeMedia(uid: String): Flow<List<MediaLibraryItem>> = local?.observeMedia(uid) ?:
        userMediaRef(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(MediaLibraryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/media")
                emit(emptyList())
            }

    suspend fun addMediaAsset(item: MediaLibraryItem): Result<MediaLibraryItem> = local?.addMediaAsset(item) ?: try {
        val uid = requireUserId()
        val id = item.id.takeIf { it.isNotBlank() } ?: newDocId("med")
        val payload = mapOf(
            "userId" to uid,
            "title" to item.title.trim().take(200).ifEmpty { "Asset" },
            "uri" to item.uri.take(1000),
            "assetType" to item.assetType,
            "mimeType" to item.mimeType.take(100),
            "durationMs" to item.durationMs.coerceAtLeast(0L),
            "width" to item.width.coerceAtLeast(0L),
            "height" to item.height.coerceAtLeast(0L),
            "sizeBytes" to item.sizeBytes.coerceAtLeast(0L),
            "source" to item.source.take(120),
            "license" to item.license.take(200),
            "createdAt" to FieldValue.serverTimestamp()
        )
        userMediaRef(uid).document(id).set(payload).await()
        Result.success(item.copy(id = id, userId = uid))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/current/media")
        Result.failure(e)
    }

    suspend fun deleteMediaAsset(mediaId: String): Result<Unit> = local?.deleteMediaAsset(mediaId) ?: try {
        val uid = requireUserId()
        userMediaRef(uid).document(mediaId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/media/$mediaId")
        Result.failure(e)
    }

    // -------- Exports --------

    fun observeExports(uid: String): Flow<List<ExportRecord>> = local?.observeExports(uid) ?:
        userExportsRef(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(ExportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/exports")
                emit(emptyList())
            }

    suspend fun createExportRecord(record: ExportRecord): Result<ExportRecord> = local?.createExportRecord(record) ?: try {
        val uid = requireUserId()
        val id = record.id.takeIf { it.isNotBlank() } ?: newDocId("exp")
        val payload = mapOf(
            "userId" to uid,
            "projectId" to record.projectId,
            "projectName" to record.projectName.trim().take(120).ifEmpty { "Export" },
            "outputFilePath" to record.outputFilePath?.take(1000),
            "galleryUri" to record.galleryUri?.take(1000),
            "format" to record.format,
            "quality" to record.quality,
            "durationMs" to record.durationMs.coerceAtLeast(0L),
            "sizeBytes" to record.sizeBytes.coerceAtLeast(0L),
            "status" to record.status,
            "errorMessage" to record.errorMessage?.take(1000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }
        userExportsRef(uid).document(id).set(payload).await()
        Result.success(record.copy(id = id, userId = uid))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/current/exports")
        Result.failure(e)
    }

    suspend fun updateExportRecord(exportId: String, updates: Map<String, Any?>): Result<Unit> = local?.updateExportRecord(exportId, updates) ?: try {
        val uid = requireUserId()
        val safeUpdates = updates.toMutableMap().apply {
            remove("id")
            remove("userId")
            remove("projectId")
            remove("createdAt")
            this["updatedAt"] = FieldValue.serverTimestamp()
        }
        userExportsRef(uid).document(exportId).update(safeUpdates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/current/exports/$exportId")
        Result.failure(e)
    }

    suspend fun deleteExportRecord(exportId: String): Result<Unit> = local?.deleteExportRecord(exportId) ?: try {
        val uid = requireUserId()
        userExportsRef(uid).document(exportId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/exports/$exportId")
        Result.failure(e)
    }

    // -------- Templates --------

    fun observeTemplates(uid: String): Flow<List<StudioTemplate>> = local?.observeTemplates(uid) ?:
        userTemplatesRef(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(StudioTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { raw ->
                val cause = unwrapFirestoreFailure(raw)
                if (cause is CancellationException) throw cause
                handleFirestoreError(cause, OperationType.LIST, "users/$uid/templates")
                emit(emptyList())
            }

    suspend fun saveTemplate(template: StudioTemplate): Result<StudioTemplate> = local?.saveTemplate(template) ?: try {
        val uid = requireUserId()
        val id = template.id.takeIf { it.isNotBlank() } ?: newDocId("tpl")
        val payload = mapOf(
            "userId" to uid,
            "name" to template.name.trim().take(100).ifEmpty { "Custom Template" },
            "description" to template.description.take(400),
            "format" to template.format,
            "editingStyle" to template.editingStyle,
            "quality" to template.quality,
            "audioDuckingAmount" to template.audioDuckingAmount.coerceIn(0.0, 1.0),
            "bgMusicVolume" to template.bgMusicVolume.coerceIn(0.0, 1.5),
            "voiceoverVolume" to template.voiceoverVolume.coerceIn(0.0, 1.5),
            "createdAt" to FieldValue.serverTimestamp()
        )
        userTemplatesRef(uid).document(id).set(payload).await()
        Result.success(template.copy(id = id, userId = uid))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/current/templates")
        Result.failure(e)
    }

    suspend fun deleteTemplate(templateId: String): Result<Unit> = local?.deleteTemplate(templateId) ?: try {
        val uid = requireUserId()
        userTemplatesRef(uid).document(templateId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/current/templates/$templateId")
        Result.failure(e)
    }
}
