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

    fun hideHistoryTrack(trackId: String) {
        val updated = getHiddenHistoryTrackIds().toMutableSet().apply { add(trackId) }
        prefs.edit().putStringSet(KEY_HIDDEN_HISTORY, updated).apply()
    }

    fun unhideHistoryTrack(trackId: String) {
        val cur = getHiddenHistoryTrackIds()
        if (!cur.contains(trackId)) return
        prefs.edit().putStringSet(KEY_HIDDEN_HISTORY, cur - trackId).apply()
    }

    fun clearHiddenHistoryTracks() {
        prefs.edit().remove(KEY_HIDDEN_HISTORY).apply()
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
    }
}
