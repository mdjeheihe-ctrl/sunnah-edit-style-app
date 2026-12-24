package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EditingStyle
import com.example.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "ai_video_studio_prefs")

data class SavedStudioDefaults(
    val defaultQuality: VideoQuality = VideoQuality.HD_720P,
    val defaultStyle: EditingStyle = EditingStyle.DOCUMENTARY,
    val voiceoverVolume: Float = 1.0f,
    val bgMusicVolume: Float = 0.25f,
    val audioDuckingAmount: Float = 0.60f,
    val autoSubtitles: Boolean = true
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val QUALITY = stringPreferencesKey("default_quality")
        val STYLE = stringPreferencesKey("default_style")
        val VO_VOL = floatPreferencesKey("vo_volume")
        val BG_VOL = floatPreferencesKey("bg_volume")
        val DUCKING = floatPreferencesKey("audio_ducking")
        val AUTO_SUBS = booleanPreferencesKey("auto_subtitles")
    }

    val defaultsFlow: Flow<SavedStudioDefaults> = context.studioDataStore.data.map { prefs ->
        SavedStudioDefaults(
            defaultQuality = VideoQuality.fromRaw(prefs[Keys.QUALITY]),
            defaultStyle = EditingStyle.fromRaw(prefs[Keys.STYLE]),
            voiceoverVolume = prefs[Keys.VO_VOL] ?: 1.0f,
            bgMusicVolume = prefs[Keys.BG_VOL] ?: 0.25f,
            audioDuckingAmount = prefs[Keys.DUCKING] ?: 0.60f,
            autoSubtitles = prefs[Keys.AUTO_SUBS] ?: true
        )
    }

    suspend fun saveDefaults(defaults: SavedStudioDefaults) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.QUALITY] = defaults.defaultQuality.name
            prefs[Keys.STYLE] = defaults.defaultStyle.name
            prefs[Keys.VO_VOL] = defaults.voiceoverVolume.coerceIn(0f, 1.5f)
            prefs[Keys.BG_VOL] = defaults.bgMusicVolume.coerceIn(0f, 1.5f)
            prefs[Keys.DUCKING] = defaults.audioDuckingAmount.coerceIn(0f, 1f)
            prefs[Keys.AUTO_SUBS] = defaults.autoSubtitles
        }
    }
}
