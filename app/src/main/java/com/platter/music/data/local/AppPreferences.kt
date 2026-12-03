package com.platter.music.data.local

import android.content.Context
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val audioQuality: AudioQuality = AudioQuality.LOSSLESS,
    val hapticsEnabled: Boolean = true,
    val needleSoundEnabled: Boolean = true,
    val vinylCrackleEnabled: Boolean = false,
    val accountInfo: AccountInfo? = null,
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setAudioQuality(quality: AudioQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _settings.value = _settings.value.copy(audioQuality = quality)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        _settings.value = _settings.value.copy(hapticsEnabled = enabled)
    }

    fun setNeedleSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NEEDLE_SOUND, enabled).apply()
        _settings.value = _settings.value.copy(needleSoundEnabled = enabled)
    }

    fun setVinylCrackleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CRACKLE, enabled).apply()
        _settings.value = _settings.value.copy(vinylCrackleEnabled = enabled)
    }

    fun setAccountInfo(info: AccountInfo?) {
        val editor = prefs.edit()
        if (info == null) {
            editor.remove(KEY_ACCOUNT)
        } else {
            editor.putString(KEY_ACCOUNT, json.encodeToString(info))
        }
        editor.apply()
        _settings.value = _settings.value.copy(accountInfo = info)
    }

    fun getHiddenHistoryTrackIds(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_HISTORY, emptySet())?.toSet().orEmpty()

    fun getHiddenHistoryTimestamps(): Map<String, Long> {
        val raw = prefs.getString(KEY_HIDDEN_HISTORY_TS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    fun hideHistoryTrack(trackId: String, removedAtMs: Long = System.currentTimeMillis()) {
        val updated = getHiddenHistoryTrackIds().toMutableSet().apply { add(trackId) }
        val tsMap = getHiddenHistoryTimestamps().toMutableMap().apply { put(trackId, removedAtMs) }
        prefs.edit()
            .putStringSet(KEY_HIDDEN_HISTORY, updated)
            .putString(KEY_HIDDEN_HISTORY_TS, json.encodeToString(tsMap))
            .apply()
    }

    fun unhideHistoryTrack(trackId: String) {
        val cur = getHiddenHistoryTrackIds()
        if (!cur.contains(trackId)) return
        val tsMap = getHiddenHistoryTimestamps().toMutableMap().apply { remove(trackId) }
        prefs.edit()
            .putStringSet(KEY_HIDDEN_HISTORY, cur - trackId)
            .putString(KEY_HIDDEN_HISTORY_TS, json.encodeToString(tsMap))
            .apply()
    }

    fun clearHiddenHistoryTracks() {
        prefs.edit()
            .remove(KEY_HIDDEN_HISTORY)
            .remove(KEY_HIDDEN_HISTORY_TS)
            .apply()
    }

    fun saveCachedCloudStatsJson(uid: Long, payloadJson: String) {
        if (uid <= 0L) return
        prefs.edit()
            .putLong(KEY_CLOUD_STATS_UID, uid)
            .putString(KEY_CLOUD_STATS_JSON, payloadJson)
            .apply()
    }

    fun getCachedCloudStatsJson(expectedUid: Long): String? {
        if (expectedUid <= 0L) return null
        if (prefs.getLong(KEY_CLOUD_STATS_UID, 0L) != expectedUid) return null
        return prefs.getString(KEY_CLOUD_STATS_JSON, null)
    }

    fun clearCachedCloudStats() {
        prefs.edit()
            .remove(KEY_CLOUD_STATS_UID)
            .remove(KEY_CLOUD_STATS_JSON)
            .apply()
    }

    fun saveCachedArtistAvatars(uid: Long, avatars: Map<Long, String>) {
        if (uid <= 0L) return
        val existing = getCachedArtistAvatars(uid).toMutableMap()
        avatars.forEach { (id, uri) ->
            if (uri.isNotBlank()) existing[id] = uri
        }
        val strMap = existing.entries.take(500).associate { it.key.toString() to it.value }
        prefs.edit()
            .putLong(KEY_ARTIST_AVATARS_UID, uid)
            .putString(KEY_ARTIST_AVATARS_JSON, json.encodeToString(strMap))
            .apply()
    }

    fun getCachedArtistAvatars(expectedUid: Long): Map<Long, String> {
        if (expectedUid <= 0L) return emptyMap()
        if (prefs.getLong(KEY_ARTIST_AVATARS_UID, 0L) != expectedUid) return emptyMap()
        val raw = prefs.getString(KEY_ARTIST_AVATARS_JSON, null) ?: return emptyMap()
        val strMap = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        return strMap.entries.mapNotNull { (k, v) ->
            val id = k.toLongOrNull() ?: return@mapNotNull null
            if (v.isBlank()) null else id to v
        }.toMap()
    }

    fun clearCachedArtistAvatars() {
        prefs.edit()
            .remove(KEY_ARTIST_AVATARS_UID)
            .remove(KEY_ARTIST_AVATARS_JSON)
            .apply()
    }

    private fun readSettings(): AppSettings {
        val themeMode = prefs.getString(KEY_THEME_MODE, null)?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

        val quality = prefs.getString(KEY_QUALITY, null)?.let { name ->
            AudioQuality.entries.firstOrNull { it.name == name }
        } ?: AudioQuality.LOSSLESS

        val account = prefs.getString(KEY_ACCOUNT, null)?.let { raw ->
            runCatching { json.decodeFromString<AccountInfo>(raw) }.getOrNull()
        }

        return AppSettings(
            themeMode = themeMode,
            audioQuality = quality,
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            needleSoundEnabled = prefs.getBoolean(KEY_NEEDLE_SOUND, true),
            vinylCrackleEnabled = prefs.getBoolean(KEY_CRACKLE, false),
            accountInfo = account,
        )
    }

    private companion object {
        const val PREFS_NAME = "platter_app_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_QUALITY = "audio_quality"
        const val KEY_HAPTICS = "haptics_enabled"
        const val KEY_NEEDLE_SOUND = "needle_sound_enabled"
        const val KEY_CRACKLE = "vinyl_crackle_enabled"
        const val KEY_ACCOUNT = "account_info"
        const val KEY_HIDDEN_HISTORY = "hidden_history_track_ids"
        const val KEY_HIDDEN_HISTORY_TS = "hidden_history_track_ts"
        const val KEY_CLOUD_STATS_UID = "cached_cloud_stats_uid"
        const val KEY_CLOUD_STATS_JSON = "cached_cloud_stats_json"
        const val KEY_ARTIST_AVATARS_UID = "cached_artist_avatars_uid"
        const val KEY_ARTIST_AVATARS_JSON = "cached_artist_avatars_json"
    }
}
