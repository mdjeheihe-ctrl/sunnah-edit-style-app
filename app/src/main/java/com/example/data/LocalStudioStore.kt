package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.ExportRecord
import com.example.model.MediaLibraryItem
import com.example.model.SceneClip
import com.example.model.StudioProject
import com.example.model.StudioTemplate
import com.example.model.SubtitleCue
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * On-device replacement for the Firestore backend, used when Firebase is not
 * configured in the build (see [FirebaseAvailability]).
 *
 * Documents are kept as field maps – exactly like Firestore documents – so the
 * partial `updates` maps the ViewModel sends to `updateProject(...)` etc. can be
 * applied as-is. Everything is persisted to a single JSON file in the app's
 * private storage, so projects survive app restarts.
 */
class LocalStudioStore private constructor(private val file: File) {

    private val lock = Any()

    /** collection key -> (document id -> fields). */
    private val collections = LinkedHashMap<String, LinkedHashMap<String, MutableMap<String, Any?>>>()

    /** Bumped after every mutation; observers re-read their collection. */
    private val version = MutableStateFlow(0L)

    init {
        load()
    }

    // ---------------------------------------------------------------- Projects

    fun observeProjects(uid: String): Flow<List<StudioProject>> =
        observe(PROJECTS) { docs -> docs.map(::projectFromMap).sortedByDescending { it.updatedAt } }

    suspend fun createProject(project: StudioProject): Result<StudioProject> = write {
        val id = project.id.ifBlank { newDocId("proj") }
        val saved = project.copy(id = id, userId = LOCAL_USER_ID)
        put(PROJECTS, id, projectToMap(saved), isCreate = true)
        saved
    }

    suspend fun updateProject(projectId: String, updates: Map<String, Any?>): Result<Unit> = write {
        patch(PROJECTS, projectId, updates, "id", "userId", "createdAt")
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = write {
        collections.remove(scenesKey(projectId))
        collections.remove(subtitlesKey(projectId))
        collections[PROJECTS]?.remove(projectId)
        Unit
    }

    // ------------------------------------------------------------------ Scenes

    fun observeScenes(uid: String, projectId: String): Flow<List<SceneClip>> =
        observe(scenesKey(projectId)) { docs -> docs.map(::sceneFromMap).sortedBy { it.orderIndex } }

    suspend fun upsertScene(projectId: String, scene: SceneClip): Result<SceneClip> = write {
        val id = scene.id.ifBlank { newDocId("scn") }
        val saved = scene.copy(id = id, userId = LOCAL_USER_ID, projectId = projectId)
        put(scenesKey(projectId), id, sceneToMap(saved), isCreate = false)
        saved
    }

    suspend fun updateSceneFields(projectId: String, sceneId: String, updates: Map<String, Any?>): Result<Unit> = write {
        patch(scenesKey(projectId), sceneId, updates, "id", "userId", "projectId", "createdAt")
    }

    suspend fun replaceAllScenes(projectId: String, newScenes: List<SceneClip>): Result<List<SceneClip>> = write {
        val assigned = newScenes.take(200).mapIndexed { index, sc ->
            sc.copy(
                id = sc.id.ifBlank { newDocId("scn") },
                userId = LOCAL_USER_ID,
                projectId = projectId,
                orderIndex = index.toLong()
            )
        }
        collections.remove(scenesKey(projectId))
        assigned.forEach { put(scenesKey(projectId), it.id, sceneToMap(it), isCreate = true) }
        if (collections[PROJECTS]?.containsKey(projectId) == true) {
            patch(PROJECTS, projectId, mapOf("sceneCount" to assigned.size.toLong()))
        }
        assigned
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> = write {
        collections[scenesKey(projectId)]?.remove(sceneId)
        Unit
    }

    // --------------------------------------------------------------- Subtitles

    fun observeSubtitles(uid: String, projectId: String): Flow<List<SubtitleCue>> =
        observe(subtitlesKey(projectId)) { docs -> docs.map(::subtitleFromMap).sortedBy { it.startMs } }

    suspend fun upsertSubtitle(projectId: String, cue: SubtitleCue): Result<SubtitleCue> = write {
        val id = cue.id.ifBlank { newDocId("sub") }
        val saved = cue.copy(id = id, userId = LOCAL_USER_ID, projectId = projectId)
        put(subtitlesKey(projectId), id, subtitleToMap(saved), isCreate = false)
        saved
    }

    suspend fun replaceAllSubtitles(projectId: String, cues: List<SubtitleCue>): Result<List<SubtitleCue>> = write {
        val assigned = cues.filter { it.text.isNotBlank() }.take(300).map { cue ->
            cue.copy(id = cue.id.ifBlank { newDocId("sub") }, userId = LOCAL_USER_ID, projectId = projectId)
        }
        collections.remove(subtitlesKey(projectId))
        assigned.forEach { put(subtitlesKey(projectId), it.id, subtitleToMap(it), isCreate = true) }
        assigned
    }

    suspend fun deleteSubtitle(projectId: String, subtitleId: String): Result<Unit> = write {
        collections[subtitlesKey(projectId)]?.remove(subtitleId)
        Unit
    }

    // ----------------------------------------------------------- Media library

    fun observeMedia(uid: String): Flow<List<MediaLibraryItem>> =
        observe(MEDIA) { docs -> docs.map(::mediaFromMap).sortedByDescending { it.createdAt } }

    suspend fun addMediaAsset(item: MediaLibraryItem): Result<MediaLibraryItem> = write {
        val id = item.id.ifBlank { newDocId("med") }
        val saved = item.copy(id = id, userId = LOCAL_USER_ID)
        put(MEDIA, id, mediaToMap(saved), isCreate = true)
        saved
    }

    suspend fun deleteMediaAsset(mediaId: String): Result<Unit> = write {
        collections[MEDIA]?.remove(mediaId)
        Unit
    }

    // ----------------------------------------------------------------- Exports

    fun observeExports(uid: String): Flow<List<ExportRecord>> =
        observe(EXPORTS) { docs -> docs.map(::exportFromMap).sortedByDescending { it.createdAt } }

    suspend fun createExportRecord(record: ExportRecord): Result<ExportRecord> = write {
        val id = record.id.ifBlank { newDocId("exp") }
        val saved = record.copy(id = id, userId = LOCAL_USER_ID)
        put(EXPORTS, id, exportToMap(saved), isCreate = true)
        saved
    }

    suspend fun updateExportRecord(exportId: String, updates: Map<String, Any?>): Result<Unit> = write {
        patch(EXPORTS, exportId, updates, "id", "userId", "projectId", "createdAt")
    }

    suspend fun deleteExportRecord(exportId: String): Result<Unit> = write {
        collections[EXPORTS]?.remove(exportId)
        Unit
    }

    // --------------------------------------------------------------- Templates

    fun observeTemplates(uid: String): Flow<List<StudioTemplate>> =
        observe(TEMPLATES) { docs -> docs.map(::templateFromMap).sortedByDescending { it.createdAt } }

    suspend fun saveTemplate(template: StudioTemplate): Result<StudioTemplate> = write {
        val id = template.id.ifBlank { newDocId("tpl") }
        val saved = template.copy(id = id, userId = LOCAL_USER_ID)
        put(TEMPLATES, id, templateToMap(saved), isCreate = true)
        saved
    }

    suspend fun deleteTemplate(templateId: String): Result<Unit> = write {
        collections[TEMPLATES]?.remove(templateId)
        Unit
    }

    // ---------------------------------------------------------------- Internals

    private fun <T> observe(key: String, transform: (List<Map<String, Any?>>) -> List<T>): Flow<List<T>> =
        version
            .map { transform(snapshot(key)) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    private fun snapshot(key: String): List<Map<String, Any?>> = synchronized(lock) {
        collections[key]?.map { (id, fields) -> HashMap(fields).apply { this["id"] = id } }.orEmpty()
    }

    /** Runs [block] under the lock, persists the store and notifies observers. */
    private suspend fun <T> write(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            val value = synchronized(lock) {
                val v = block()
                persistLocked()
                v
            }
            version.update { it + 1 }
            Result.success(value)
        } catch (e: Exception) {
            Log.e(TAG, "Local store write failed", e)
            Result.failure(e)
        }
    }

    private fun put(key: String, id: String, fields: MutableMap<String, Any?>, isCreate: Boolean) {
        val now = System.currentTimeMillis()
        val docs = collections.getOrPut(key) { LinkedHashMap() }
        val existingCreatedAt = docs[id]?.get("createdAt")
        fields.remove("id")
        fields["createdAt"] = existingCreatedAt ?: fields["createdAt"].takeUnless { isCreate } ?: now
        fields["updatedAt"] = now
        docs[id] = fields
    }

    private fun patch(key: String, id: String, updates: Map<String, Any?>, vararg protected: String) {
        val doc = collections[key]?.get(id)
            ?: throw IllegalStateException("Document $key/$id not found")
        updates.forEach { (k, v) -> if (k !in protected) doc[k] = normalize(v) }
        doc["updatedAt"] = System.currentTimeMillis()
    }

    private fun persistLocked() {
        val root = JSONObject()
        collections.forEach { (key, docs) ->
            val docsJson = JSONObject()
            docs.forEach { (id, fields) ->
                val fieldsJson = JSONObject()
                fields.forEach { (k, v) -> if (v != null) fieldsJson.put(k, v) }
                docsJson.put(id, fieldsJson)
            }
            root.put(key, docsJson)
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(root.toString())
            tmp.delete()
        }
    }

    private fun load() {
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText())
            synchronized(lock) {
                root.keys().forEach { key ->
                    val docsJson = root.getJSONObject(key)
                    val docs = LinkedHashMap<String, MutableMap<String, Any?>>()
                    docsJson.keys().forEach { id ->
                        val fieldsJson = docsJson.getJSONObject(id)
                        val fields = HashMap<String, Any?>()
                        fieldsJson.keys().forEach { k ->
                            val v = fieldsJson.get(k)
                            fields[k] = if (v == JSONObject.NULL || v is JSONObject || v is JSONArray) null else v
                        }
                        docs[id] = fields
                    }
                    collections[key] = docs
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read local studio data; starting fresh.", e)
            file.renameTo(File(file.parentFile, file.name + ".corrupt"))
        }
    }

    companion object {
        private const val TAG = "LocalStudioStore"
        private const val FILE_NAME = "local_studio_store.json"
        private const val PROJECTS = "projects"
        private const val MEDIA = "media"
        private const val EXPORTS = "exports"
        private const val TEMPLATES = "templates"

        private fun scenesKey(projectId: String) = "scenes/$projectId"
        private fun subtitlesKey(projectId: String) = "subtitles/$projectId"

        @Volatile
        private var instance: LocalStudioStore? = null

        /** Fresh instance backed by [file]; used by tests to simulate an app restart. */
        @androidx.annotation.VisibleForTesting
        internal fun openForTest(file: File): LocalStudioStore = LocalStudioStore(file)

        fun get(context: Context): LocalStudioStore =
            instance ?: synchronized(this) {
                instance ?: LocalStudioStore(File(context.applicationContext.filesDir, FILE_NAME)).also { instance = it }
            }

        private fun newDocId(prefix: String): String =
            "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        /** Coerces values coming from update maps into JSON-friendly primitives. */
        private fun normalize(v: Any?): Any? = when (v) {
            null -> null
            is Timestamp -> v.toDate().time
            is Date -> v.time
            is Int -> v.toLong()
            is Short -> v.toLong()
            is Byte -> v.toLong()
            is Float -> v.toDouble()
            is Enum<*> -> v.name
            is String, is Long, is Double, is Boolean -> v
            else -> v.toString()
        }

        // ------------------------------------------------------- field helpers

        private fun Map<String, Any?>.str(k: String, def: String): String = this[k] as? String ?: def
        private fun Map<String, Any?>.strOrNull(k: String): String? = this[k] as? String
        private fun Map<String, Any?>.long(k: String, def: Long): Long = (this[k] as? Number)?.toLong() ?: def
        private fun Map<String, Any?>.dbl(k: String, def: Double): Double = (this[k] as? Number)?.toDouble() ?: def
        private fun Map<String, Any?>.bool(k: String, def: Boolean): Boolean = this[k] as? Boolean ?: def
        private fun Map<String, Any?>.ts(k: String): Timestamp? =
            (this[k] as? Number)?.let { Timestamp(Date(it.toLong())) }

        private fun Timestamp?.millis(): Long? = this?.toDate()?.time

        // ----------------------------------------------------------- mappers

        private fun projectToMap(p: StudioProject): MutableMap<String, Any?> = hashMapOf(
            "userId" to p.userId,
            "name" to p.name.trim().take(120).ifEmpty { "Untitled Video" },
            "topic" to p.topic,
            "script" to p.script,
            "format" to p.format,
            "editingStyle" to p.editingStyle,
            "quality" to p.quality,
            "language" to p.language,
            "voiceoverUri" to p.voiceoverUri,
            "voiceoverName" to p.voiceoverName,
            "voiceoverDurationMs" to p.voiceoverDurationMs,
            "bgMusicUri" to p.bgMusicUri,
            "bgMusicName" to p.bgMusicName,
            "bgMusicEnabled" to p.bgMusicEnabled,
            "voiceoverVolume" to p.voiceoverVolume,
            "bgMusicVolume" to p.bgMusicVolume,
            "sfxVolume" to p.sfxVolume,
            "audioDuckingAmount" to p.audioDuckingAmount,
            "fadeInMs" to p.fadeInMs,
            "fadeOutMs" to p.fadeOutMs,
            "subtitlesEnabled" to p.subtitlesEnabled,
            "status" to p.status,
            "currentStage" to p.currentStage,
            "thumbnailUri" to p.thumbnailUri,
            "aiNotes" to p.aiNotes,
            "sceneCount" to p.sceneCount,
            "lastExportPath" to p.lastExportPath,
            "createdAt" to p.createdAt.millis()
        )

        private fun projectFromMap(m: Map<String, Any?>): StudioProject {
            val d = StudioProject()
            return StudioProject(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                name = m.str("name", d.name),
                topic = m.str("topic", d.topic),
                script = m.str("script", d.script),
                format = m.str("format", d.format),
                editingStyle = m.str("editingStyle", d.editingStyle),
                quality = m.str("quality", d.quality),
                language = m.str("language", d.language),
                voiceoverUri = m.strOrNull("voiceoverUri"),
                voiceoverName = m.strOrNull("voiceoverName"),
                voiceoverDurationMs = m.long("voiceoverDurationMs", d.voiceoverDurationMs),
                bgMusicUri = m.strOrNull("bgMusicUri"),
                bgMusicName = m.strOrNull("bgMusicName"),
                bgMusicEnabled = m.bool("bgMusicEnabled", d.bgMusicEnabled),
                voiceoverVolume = m.dbl("voiceoverVolume", d.voiceoverVolume),
                bgMusicVolume = m.dbl("bgMusicVolume", d.bgMusicVolume),
                sfxVolume = m.dbl("sfxVolume", d.sfxVolume),
                audioDuckingAmount = m.dbl("audioDuckingAmount", d.audioDuckingAmount),
                fadeInMs = m.long("fadeInMs", d.fadeInMs),
                fadeOutMs = m.long("fadeOutMs", d.fadeOutMs),
                subtitlesEnabled = m.bool("subtitlesEnabled", d.subtitlesEnabled),
                status = m.str("status", d.status),
                currentStage = m.long("currentStage", d.currentStage),
                thumbnailUri = m.strOrNull("thumbnailUri"),
                aiNotes = m.strOrNull("aiNotes"),
                sceneCount = m.long("sceneCount", d.sceneCount),
                lastExportPath = m.strOrNull("lastExportPath"),
                createdAt = m.ts("createdAt"),
                updatedAt = m.ts("updatedAt")
            )
        }

        private fun sceneToMap(s: SceneClip): MutableMap<String, Any?> = hashMapOf(
            "userId" to s.userId,
            "projectId" to s.projectId,
            "orderIndex" to s.orderIndex,
            "trackIndex" to s.trackIndex,
            "title" to s.title,
            "startMs" to s.startMs,
            "endMs" to s.endMs,
            "narrationSegment" to s.narrationSegment,
            "visualDescription" to s.visualDescription,
            "searchKeywords" to s.searchKeywords,
            "recommendedAssetType" to s.recommendedAssetType,
            "onScreenText" to s.onScreenText,
            "animationSuggestion" to s.animationSuggestion,
            "transitionSuggestion" to s.transitionSuggestion,
            "assetSource" to s.assetSource,
            "assetStatus" to s.assetStatus,
            "assetUri" to s.assetUri,
            "assetThumbnailUri" to s.assetThumbnailUri,
            "assetMimeType" to s.assetMimeType,
            "assetCredit" to s.assetCredit,
            "approved" to s.approved,
            "volume" to s.volume,
            "muted" to s.muted,
            "opacity" to s.opacity,
            "speed" to s.speed,
            "cropScale" to s.cropScale,
            "textColorHex" to s.textColorHex,
            "createdAt" to s.createdAt.millis()
        )

        private fun sceneFromMap(m: Map<String, Any?>): SceneClip {
            val d = SceneClip()
            return SceneClip(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                projectId = m.str("projectId", d.projectId),
                orderIndex = m.long("orderIndex", d.orderIndex),
                trackIndex = m.long("trackIndex", d.trackIndex),
                title = m.str("title", d.title),
                startMs = m.long("startMs", d.startMs),
                endMs = m.long("endMs", d.endMs),
                narrationSegment = m.str("narrationSegment", d.narrationSegment),
                visualDescription = m.str("visualDescription", d.visualDescription),
                searchKeywords = m.str("searchKeywords", d.searchKeywords),
                recommendedAssetType = m.str("recommendedAssetType", d.recommendedAssetType),
                onScreenText = m.str("onScreenText", d.onScreenText),
                animationSuggestion = m.str("animationSuggestion", d.animationSuggestion),
                transitionSuggestion = m.str("transitionSuggestion", d.transitionSuggestion),
                assetSource = m.str("assetSource", d.assetSource),
                assetStatus = m.str("assetStatus", d.assetStatus),
                assetUri = m.strOrNull("assetUri"),
                assetThumbnailUri = m.strOrNull("assetThumbnailUri"),
                assetMimeType = m.strOrNull("assetMimeType"),
                assetCredit = m.strOrNull("assetCredit"),
                approved = m.bool("approved", d.approved),
                volume = m.dbl("volume", d.volume),
                muted = m.bool("muted", d.muted),
                opacity = m.dbl("opacity", d.opacity),
                speed = m.dbl("speed", d.speed),
                cropScale = m.dbl("cropScale", d.cropScale),
                textColorHex = m.str("textColorHex", d.textColorHex),
                createdAt = m.ts("createdAt"),
                updatedAt = m.ts("updatedAt")
            )
        }

        private fun subtitleToMap(c: SubtitleCue): MutableMap<String, Any?> = hashMapOf(
            "userId" to c.userId,
            "projectId" to c.projectId,
            "startMs" to c.startMs,
            "endMs" to c.endMs,
            "text" to c.text,
            "position" to c.position,
            "fontStyle" to c.fontStyle,
            "fontSizeSp" to c.fontSizeSp,
            "textColorHex" to c.textColorHex,
            "bgColorHex" to c.bgColorHex,
            "highlightWord" to c.highlightWord,
            "createdAt" to c.createdAt.millis()
        )

        private fun subtitleFromMap(m: Map<String, Any?>): SubtitleCue {
            val d = SubtitleCue()
            return SubtitleCue(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                projectId = m.str("projectId", d.projectId),
                startMs = m.long("startMs", d.startMs),
                endMs = m.long("endMs", d.endMs),
                text = m.str("text", d.text),
                position = m.str("position", d.position),
                fontStyle = m.str("fontStyle", d.fontStyle),
                fontSizeSp = m.long("fontSizeSp", d.fontSizeSp),
                textColorHex = m.str("textColorHex", d.textColorHex),
                bgColorHex = m.str("bgColorHex", d.bgColorHex),
                highlightWord = m.str("highlightWord", d.highlightWord),
                createdAt = m.ts("createdAt"),
                updatedAt = m.ts("updatedAt")
            )
        }

        private fun mediaToMap(i: MediaLibraryItem): MutableMap<String, Any?> = hashMapOf(
            "userId" to i.userId,
            "title" to i.title.trim().ifEmpty { "Asset" },
            "uri" to i.uri,
            "assetType" to i.assetType,
            "mimeType" to i.mimeType,
            "durationMs" to i.durationMs,
            "width" to i.width,
            "height" to i.height,
            "sizeBytes" to i.sizeBytes,
            "source" to i.source,
            "license" to i.license,
            "createdAt" to i.createdAt.millis()
        )

        private fun mediaFromMap(m: Map<String, Any?>): MediaLibraryItem {
            val d = MediaLibraryItem()
            return MediaLibraryItem(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                title = m.str("title", d.title),
                uri = m.str("uri", d.uri),
                assetType = m.str("assetType", d.assetType),
                mimeType = m.str("mimeType", d.mimeType),
                durationMs = m.long("durationMs", d.durationMs),
                width = m.long("width", d.width),
                height = m.long("height", d.height),
                sizeBytes = m.long("sizeBytes", d.sizeBytes),
                source = m.str("source", d.source),
                license = m.str("license", d.license),
                createdAt = m.ts("createdAt")
            )
        }

        private fun exportToMap(r: ExportRecord): MutableMap<String, Any?> = hashMapOf(
            "userId" to r.userId,
            "projectId" to r.projectId,
            "projectName" to r.projectName.trim().ifEmpty { "Export" },
            "outputFilePath" to r.outputFilePath,
            "galleryUri" to r.galleryUri,
            "format" to r.format,
            "quality" to r.quality,
            "durationMs" to r.durationMs,
            "sizeBytes" to r.sizeBytes,
            "status" to r.status,
            "errorMessage" to r.errorMessage,
            "createdAt" to r.createdAt.millis()
        )

        private fun exportFromMap(m: Map<String, Any?>): ExportRecord {
            val d = ExportRecord()
            return ExportRecord(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                projectId = m.str("projectId", d.projectId),
                projectName = m.str("projectName", d.projectName),
                outputFilePath = m.strOrNull("outputFilePath"),
                galleryUri = m.strOrNull("galleryUri"),
                format = m.str("format", d.format),
                quality = m.str("quality", d.quality),
                durationMs = m.long("durationMs", d.durationMs),
                sizeBytes = m.long("sizeBytes", d.sizeBytes),
                status = m.str("status", d.status),
                errorMessage = m.strOrNull("errorMessage"),
                createdAt = m.ts("createdAt"),
                updatedAt = m.ts("updatedAt")
            )
        }

        private fun templateToMap(t: StudioTemplate): MutableMap<String, Any?> = hashMapOf(
            "userId" to t.userId,
            "name" to t.name.trim().ifEmpty { "Custom Template" },
            "description" to t.description,
            "format" to t.format,
            "editingStyle" to t.editingStyle,
            "quality" to t.quality,
            "audioDuckingAmount" to t.audioDuckingAmount,
            "bgMusicVolume" to t.bgMusicVolume,
            "voiceoverVolume" to t.voiceoverVolume,
            "createdAt" to t.createdAt.millis()
        )

        private fun templateFromMap(m: Map<String, Any?>): StudioTemplate {
            val d = StudioTemplate()
            return StudioTemplate(
                id = m.str("id", d.id),
                userId = m.str("userId", d.userId),
                name = m.str("name", d.name),
                description = m.str("description", d.description),
                format = m.str("format", d.format),
                editingStyle = m.str("editingStyle", d.editingStyle),
                quality = m.str("quality", d.quality),
                audioDuckingAmount = m.dbl("audioDuckingAmount", d.audioDuckingAmount),
                bgMusicVolume = m.dbl("bgMusicVolume", d.bgMusicVolume),
                voiceoverVolume = m.dbl("voiceoverVolume", d.voiceoverVolume),
                createdAt = m.ts("createdAt")
            )
        }
    }
}
