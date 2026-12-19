package com.platter.music.data.local

import androidx.compose.runtime.Immutable
import com.platter.music.data.api.FriendSelfProfileDto
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.SearchSourceFilter
import com.platter.music.domain.model.SoundCloudAccountInfo
import com.platter.music.domain.model.SoundCloudRoutingMode
import com.platter.music.domain.model.ThemeMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveSourceMode
import com.platter.music.platform.KeyValueStore
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PlaybackResumeSnapshot(
    val uid: Long,
    val deviceId: String,
    val updatedAtMs: Long,
    val positionMs: Long,
    val currentIndex: Int,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffle: Boolean = false,
    val isReverseOrder: Boolean = false,
    val crate: Crate,
    val queue: List<Track>,
)

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val coverAccentEnabled: Boolean = true,
    val autoThemeFromCover: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val audioQuality: AudioQuality = AudioQuality.LOSSLESS,
    val hapticsEnabled: Boolean = true,
    val needleSoundEnabled: Boolean = true,
    val vinylCrackleEnabled: Boolean = false,
    val tiltLightingEnabled: Boolean = true,
    val bpmDiscSpeedEnabled: Boolean = true,
    val moderateGlassEnabled: Boolean = false,
    val autoSyncAcrossDevices: Boolean = true,
    val cloudStatsEnabled: Boolean = true,
    val fckCensorEnabled: Boolean = true,
    val fckCensorMirrorUrl: String = "",
    val autoPreloadQueueEnabled: Boolean = true,
    val autoPreloadTrackCount: Int = 5,
    val autoPreloadWifiOnly: Boolean = false,
    val holidayThemeEnabled: Boolean = true,
    val holidayBlizzardIntroSeen: Boolean = false,
    val accountInfo: AccountInfo? = null,
    val soundCloudAccountInfo: SoundCloudAccountInfo? = null,
    val soundCloudRoutingMode: SoundCloudRoutingMode = SoundCloudRoutingMode.DIRECT,
    val soundCloudProxyUrl: String = "",
    val soundCloudGoFallbackEnabled: Boolean = true,
    val waveSourceMode: WaveSourceMode = WaveSourceMode.AUTO,
    val collectionSourceFilter: SearchSourceFilter = SearchSourceFilter.ALL,
    val searchSourceFilter: SearchSourceFilter = SearchSourceFilter.ALL,
)

class AppPreferences(
    private val store: KeyValueStore,
    private val blobDir: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val blobLock = Any()
    private val prefsWriteLock = Any()

    @Volatile
    private var cachedDeviceId: String? = null

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        store.putString(KEY_THEME_MODE, mode.name)
        _settings.update { it.copy(themeMode = mode) }
    }

    fun setCoverAccentEnabled(enabled: Boolean) {
        store.putBoolean(KEY_COVER_ACCENT, enabled)
        _settings.update { it.copy(coverAccentEnabled = enabled) }
    }

    fun setAutoThemeFromCover(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_THEME_FROM_COVER, enabled)
        _settings.update { it.copy(autoThemeFromCover = enabled) }
    }

    fun setAppLanguage(language: AppLanguage) {
        store.putString(KEY_APP_LANGUAGE, language.name)
        _settings.update { it.copy(appLanguage = language) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        store.putString(KEY_QUALITY, quality.name)
        _settings.update { it.copy(audioQuality = quality) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        store.putBoolean(KEY_HAPTICS, enabled)
        _settings.update { it.copy(hapticsEnabled = enabled) }
    }

    fun setNeedleSoundEnabled(enabled: Boolean) {
        store.putBoolean(KEY_NEEDLE_SOUND, enabled)
        _settings.update { it.copy(needleSoundEnabled = enabled) }
    }

    fun setVinylCrackleEnabled(enabled: Boolean) {
        store.putBoolean(KEY_CRACKLE, enabled)
        _settings.update { it.copy(vinylCrackleEnabled = enabled) }
    }

    fun setTiltLightingEnabled(enabled: Boolean) {
        store.putBoolean(KEY_TILT_LIGHTING, enabled)
        _settings.update { it.copy(tiltLightingEnabled = enabled) }
    }

    fun setBpmDiscSpeedEnabled(enabled: Boolean) {
        store.putBoolean(KEY_BPM_DISC_SPEED, enabled)
        _settings.update { it.copy(bpmDiscSpeedEnabled = enabled) }
    }

    fun setModerateGlassEnabled(enabled: Boolean) {
        store.putBoolean(KEY_MODERATE_GLASS, enabled)
        _settings.update { it.copy(moderateGlassEnabled = enabled) }
    }

    fun setAutoSyncAcrossDevicesEnabled(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_SYNC_ACROSS_DEVICES, enabled)
        _settings.update { it.copy(autoSyncAcrossDevices = enabled) }
    }

    fun setCloudStatsEnabled(enabled: Boolean) {
        store.putBoolean(KEY_CLOUD_STATS_ENABLED, enabled)
        _settings.update { it.copy(cloudStatsEnabled = enabled) }
    }

    fun setFckCensorEnabled(enabled: Boolean) {
        store.putBoolean(KEY_FCK_CENSOR_ENABLED, enabled)
        _settings.update { it.copy(fckCensorEnabled = enabled) }
    }

    fun setFckCensorMirrorUrl(url: String) {
        val cleaned = url.trim().take(300)
        if (cleaned.isEmpty()) {
            store.remove(KEY_FCK_CENSOR_MIRROR_URL)
        } else {
            store.putString(KEY_FCK_CENSOR_MIRROR_URL, cleaned)
        }
        _settings.update { it.copy(fckCensorMirrorUrl = cleaned) }
    }

    fun setAutoPreloadQueueEnabled(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_PRELOAD_QUEUE_ENABLED, enabled)
        _settings.update { it.copy(autoPreloadQueueEnabled = enabled) }
    }

    fun setAutoPreloadTrackCount(count: Int) {
        val clamped = count.coerceIn(1, 15)
        store.putLong(KEY_AUTO_PRELOAD_TRACK_COUNT, clamped.toLong())
        _settings.update { it.copy(autoPreloadTrackCount = clamped) }
    }

    fun setAutoPreloadWifiOnly(wifiOnly: Boolean) {
        store.putBoolean(KEY_AUTO_PRELOAD_WIFI_ONLY, wifiOnly)
        _settings.update { it.copy(autoPreloadWifiOnly = wifiOnly) }
    }

    fun setHolidayThemeEnabled(enabled: Boolean) {
        store.putBoolean(KEY_HOLIDAY_THEME_ENABLED, enabled)
        _settings.update { it.copy(holidayThemeEnabled = enabled) }
    }

    fun setHolidayBlizzardIntroSeen(seen: Boolean) {
        store.putBoolean(KEY_HOLIDAY_BLIZZARD_INTRO_SEEN, seen)
        _settings.update { it.copy(holidayBlizzardIntroSeen = seen) }
    }

    fun setAccountInfo(info: AccountInfo?) {
        if (info == null) {
            store.remove(KEY_ACCOUNT)
        } else {
            store.putString(KEY_ACCOUNT, json.encodeToString(info))
        }
        _settings.update { it.copy(accountInfo = info) }
    }

    fun setSoundCloudAccountInfo(info: SoundCloudAccountInfo?) {
        if (info == null) {
            store.remove(KEY_SC_ACCOUNT)
        } else {
            store.putString(KEY_SC_ACCOUNT, json.encodeToString(info))
        }
        _settings.update { it.copy(soundCloudAccountInfo = info) }
    }

    fun setSoundCloudRoutingMode(mode: SoundCloudRoutingMode) {
        store.putString(KEY_SC_ROUTING_MODE, mode.name)
        _settings.update { it.copy(soundCloudRoutingMode = mode) }
    }

    fun setSoundCloudProxyUrl(url: String) {
        val cleaned = url.trim().take(240)
        if (cleaned.isEmpty()) {
            store.remove(KEY_SC_PROXY_URL)
        } else {
            store.putString(KEY_SC_PROXY_URL, cleaned)
        }
        _settings.update { it.copy(soundCloudProxyUrl = cleaned) }
    }

    fun setSoundCloudGoFallbackEnabled(enabled: Boolean) {
        store.putBoolean(KEY_SC_GO_FALLBACK_ENABLED, enabled)
        _settings.update { it.copy(soundCloudGoFallbackEnabled = enabled) }
    }

    fun setWaveSourceMode(mode: WaveSourceMode) {
        store.putString(KEY_WAVE_SOURCE_MODE, mode.name)
        _settings.update { it.copy(waveSourceMode = mode) }
    }

    fun getCachedSoundCloudClientId(): String? =
        store.getString(KEY_SC_CLIENT_ID, null)?.takeIf { it.isNotBlank() }

    fun saveCachedSoundCloudClientId(clientId: String) {
        val cleaned = clientId.trim()
        if (cleaned.isNotEmpty()) {
            store.putString(KEY_SC_CLIENT_ID, cleaned)
        }
    }

    fun getHiddenHistoryTrackIds(): Set<String> =
        store.getStringSet(KEY_HIDDEN_HISTORY, emptySet())

    fun getHiddenHistoryTimestamps(): Map<String, Long> {
        val raw = store.getString(KEY_HIDDEN_HISTORY_TS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    fun hideHistoryTrack(trackId: String, removedAtMs: Long = System.currentTimeMillis()) {
        synchronized(prefsWriteLock) {
            val updated = getHiddenHistoryTrackIds().toMutableSet().apply { add(trackId) }
            val tsMap = getHiddenHistoryTimestamps().toMutableMap().apply { put(trackId, removedAtMs) }
            store.putStringSet(KEY_HIDDEN_HISTORY, updated)
            store.putString(KEY_HIDDEN_HISTORY_TS, json.encodeToString(tsMap))
        }
    }

    fun unhideHistoryTrack(trackId: String) {
        synchronized(prefsWriteLock) {
            val cur = getHiddenHistoryTrackIds()
            if (!cur.contains(trackId)) return
            val tsMap = getHiddenHistoryTimestamps().toMutableMap().apply { remove(trackId) }
            store.putStringSet(KEY_HIDDEN_HISTORY, cur - trackId)
            store.putString(KEY_HIDDEN_HISTORY_TS, json.encodeToString(tsMap))
        }
    }

    fun clearHiddenHistoryTracks() {
        store.remove(KEY_HIDDEN_HISTORY)
        store.remove(KEY_HIDDEN_HISTORY_TS)
    }

    fun saveCachedCloudStatsJson(uid: Long, payloadJson: String) {
        if (uid <= 0L) return
        store.putLong(KEY_CLOUD_STATS_UID, uid)
        writeBlob(FILE_CLOUD_STATS, KEY_CLOUD_STATS_JSON, payloadJson)
    }

    fun getCachedCloudStatsJson(expectedUid: Long): String? {
        if (expectedUid <= 0L) return null
        if (store.getLong(KEY_CLOUD_STATS_UID, 0L) != expectedUid) return null
        return readBlob(FILE_CLOUD_STATS, KEY_CLOUD_STATS_JSON)
    }

    fun clearCachedCloudStats() {
        store.remove(KEY_CLOUD_STATS_UID)
        deleteBlob(FILE_CLOUD_STATS, KEY_CLOUD_STATS_JSON)
    }

    fun saveCachedArtistAvatars(uid: Long, avatars: Map<Long, String>) {
        if (uid <= 0L) return
        synchronized(prefsWriteLock) {
            val existing = getCachedArtistAvatars(uid).toMutableMap()
            avatars.forEach { (id, uri) ->
                if (uri.isNotBlank()) existing[id] = uri
            }
            val strMap = existing.entries.toList().takeLast(500).associate { it.key.toString() to it.value }
            store.putLong(KEY_ARTIST_AVATARS_UID, uid)
            writeBlob(FILE_ARTIST_AVATARS, KEY_ARTIST_AVATARS_JSON, json.encodeToString(strMap))
        }
    }

    fun getCachedArtistAvatars(expectedUid: Long): Map<Long, String> {
        if (expectedUid <= 0L) return emptyMap()
        if (store.getLong(KEY_ARTIST_AVATARS_UID, 0L) != expectedUid) return emptyMap()
        val raw = readBlob(FILE_ARTIST_AVATARS, KEY_ARTIST_AVATARS_JSON) ?: return emptyMap()
        val strMap = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        return strMap.entries.mapNotNull { (k, v) ->
            val id = k.toLongOrNull() ?: return@mapNotNull null
            if (v.isBlank()) null else id to v
        }.toMap()
    }

    fun clearCachedArtistAvatars() {
        store.remove(KEY_ARTIST_AVATARS_UID)
        deleteBlob(FILE_ARTIST_AVATARS, KEY_ARTIST_AVATARS_JSON)
    }

    fun getOrCreateDeviceId(): String {
        cachedDeviceId?.let { return it }
        val existing = store.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) {
            cachedDeviceId = existing
            return existing
        }
        val generated = "platter-${UUID.randomUUID()}"
        store.putString(KEY_DEVICE_ID, generated)
        cachedDeviceId = generated
        return generated
    }

    fun getRoomNickname(fallback: String? = null): String {
        val saved = store.getString(KEY_ROOM_NICKNAME, null)?.trim().orEmpty()
        if (saved.isNotEmpty()) return saved.take(40)
        return fallback?.trim()?.takeIf { it.isNotEmpty() }?.take(40) ?: "Listener"
    }

    fun setRoomNickname(nickname: String) {
        val cleaned = nickname.trim().take(40)
        if (cleaned.isEmpty()) {
            store.remove(KEY_ROOM_NICKNAME)
        } else {
            store.putString(KEY_ROOM_NICKNAME, cleaned)
        }
    }

    fun getCachedFriendProfile(uid: Long? = null): FriendSelfProfileDto? {
        val raw = store.getString(KEY_CACHED_FRIEND_PROFILE_JSON, null) ?: return null
        val parsed = runCatching { json.decodeFromString<FriendSelfProfileDto>(raw) }.getOrNull() ?: return null
        if (uid != null && uid > 0L && parsed.uid != uid) return null
        return parsed
    }

    fun saveCachedFriendProfile(profile: FriendSelfProfileDto) {
        if (profile.uid <= 0L) return
        store.putString(KEY_CACHED_FRIEND_PROFILE_JSON, json.encodeToString(profile))
    }

    fun clearCachedFriendProfile() {
        store.remove(KEY_CACHED_FRIEND_PROFILE_JSON)
    }

    fun getPreferredNickname(uid: Long? = _settings.value.accountInfo?.uid, yandexFallback: String? = null): String? {
        val cachedFriendName = getCachedFriendProfile(uid)?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        return cachedFriendName ?: yandexFallback?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun savePlaybackResumeSnapshot(snapshot: PlaybackResumeSnapshot) {
        if (snapshot.uid <= 0L || snapshot.queue.isEmpty()) return
        writeBlob(FILE_RESUME_SNAPSHOT, KEY_RESUME_JSON, json.encodeToString(snapshot))
    }

    fun getPlaybackResumeSnapshot(expectedUid: Long? = null): PlaybackResumeSnapshot? {
        val raw = readBlob(FILE_RESUME_SNAPSHOT, KEY_RESUME_JSON) ?: return null
        val snap = runCatching { json.decodeFromString<PlaybackResumeSnapshot>(raw) }.getOrNull() ?: return null
        if (expectedUid != null && expectedUid > 0L && snap.uid != expectedUid) return null
        if (snap.queue.isEmpty() || snap.currentIndex !in snap.queue.indices) return null
        return snap
    }

    fun clearPlaybackResumeSnapshot() {
        deleteBlob(FILE_RESUME_SNAPSHOT, KEY_RESUME_JSON)
    }

    fun saveWavePresets(uid: Long, presets: List<com.platter.music.domain.model.WavePreset>) {
        if (uid <= 0L) return
        writeBlob(fileForWavePresets(uid), legacyKeyForWavePresets(uid), json.encodeToString(presets))
    }

    fun getWavePresets(uid: Long): List<com.platter.music.domain.model.WavePreset> {
        if (uid <= 0L) return emptyList()
        val raw = readBlob(fileForWavePresets(uid), legacyKeyForWavePresets(uid)) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<com.platter.music.domain.model.WavePreset>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun fileForWavePresets(uid: Long): String = "wave_presets_$uid.json"
    private fun legacyKeyForWavePresets(uid: Long): String = "wave_presets_json_$uid"

    private fun writeBlob(fileName: String, legacyKey: String, payload: String) {
        val dir = blobDir
        if (dir == null) {
            store.putString(legacyKey, payload)
            return
        }
        synchronized(blobLock) {
            runCatching {
                dir.mkdirs()
                val target = File(dir, fileName)
                val tmp = File(dir, "$fileName.tmp")
                tmp.writeText(payload)
                runCatching {
                    Files.move(
                        tmp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                }.onFailure {
                    Files.move(
                        tmp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                }
                if (store.getString(legacyKey, null) != null) {
                    store.remove(legacyKey)
                }
            }.onFailure {
                runCatching { File(dir, "$fileName.tmp").delete() }
            }
        }
    }

    private fun readBlob(fileName: String, legacyKey: String): String? {
        val dir = blobDir ?: return store.getString(legacyKey, null)
        synchronized(blobLock) {
            val target = File(dir, fileName)
            if (target.isFile) {
                return runCatching { target.readText() }.getOrNull()
            }
            val legacy = store.getString(legacyKey, null) ?: return null
            // One-time migration off SharedPreferences XML onto dedicated file storage.
            writeBlob(fileName, legacyKey, legacy)
            return legacy
        }
    }

    private fun deleteBlob(fileName: String, legacyKey: String) {
        store.remove(legacyKey)
        val dir = blobDir ?: return
        synchronized(blobLock) {
            runCatching {
                File(dir, fileName).delete()
                File(dir, "$fileName.tmp").delete()
            }
        }
    }

    fun getCustomPlaylistCovers(): Map<String, String> {
        val raw = store.getString(KEY_CUSTOM_PLAYLIST_COVERS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    fun setCustomPlaylistCover(crateId: String, coverUri: String) {
        synchronized(prefsWriteLock) {
            val updated = getCustomPlaylistCovers().toMutableMap().apply { put(crateId, coverUri) }
            store.putString(KEY_CUSTOM_PLAYLIST_COVERS, json.encodeToString(updated))
        }
    }

    fun clearCustomPlaylistCover(crateId: String) {
        synchronized(prefsWriteLock) {
            val cur = getCustomPlaylistCovers()
            if (!cur.containsKey(crateId)) return
            val updated = cur.toMutableMap().apply { remove(crateId) }
            store.putString(KEY_CUSTOM_PLAYLIST_COVERS, json.encodeToString(updated))
        }
    }

    fun clearAllCustomPlaylistCovers() {
        synchronized(prefsWriteLock) {
            store.remove(KEY_CUSTOM_PLAYLIST_COVERS)
        }
    }

    fun getLocalMusicFolders(): List<String> {
        val raw = store.getString(KEY_DESKTOP_MUSIC_FOLDERS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    fun setLocalMusicFolders(folders: List<String>) {
        store.putString(KEY_DESKTOP_MUSIC_FOLDERS, json.encodeToString(folders.distinct()))
    }

    fun isMinimizeToTrayEnabled(): Boolean =
        store.getBoolean(KEY_DESKTOP_MINIMIZE_TO_TRAY, true)

    fun setMinimizeToTrayEnabled(enabled: Boolean) {
        store.putBoolean(KEY_DESKTOP_MINIMIZE_TO_TRAY, enabled)
    }

    fun getDesktopVolume(): Float =
        store.getLong(KEY_DESKTOP_VOLUME_PERMIL, 1000L).coerceIn(0L, 1000L) / 1000f

    fun setCollectionSourceFilter(filter: SearchSourceFilter) {
        store.putString(KEY_COLLECTION_SOURCE_FILTER, filter.name)
        _settings.update { it.copy(collectionSourceFilter = filter) }
    }

    fun setSearchSourceFilter(filter: SearchSourceFilter) {
        store.putString(KEY_SEARCH_SOURCE_FILTER, filter.name)
        _settings.update { it.copy(searchSourceFilter = filter) }
    }

    fun setDesktopVolume(volume: Float) {
        store.putLong(KEY_DESKTOP_VOLUME_PERMIL, (volume.coerceIn(0f, 1f) * 1000f).toLong())
    }

    fun getChatDraft(chatId: Long): String {
        val raw = store.getString(KEY_CHAT_DRAFTS, null) ?: return ""
        val map = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        return map[chatId.toString()].orEmpty()
    }

    fun setChatDraft(chatId: Long, text: String) {
        val raw = store.getString(KEY_CHAT_DRAFTS, null)
        val map = (if (raw != null) {
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }).toMutableMap()
        val key = chatId.toString()
        if (text.isBlank()) {
            map.remove(key)
        } else {
            map[key] = text.take(1500)
        }
        while (map.size > 50) {
            val firstKey = map.keys.firstOrNull() ?: break
            map.remove(firstKey)
        }
        store.putString(KEY_CHAT_DRAFTS, json.encodeToString(map))
    }

    private fun readSettings(): AppSettings {
        val themeMode = store.getString(KEY_THEME_MODE, null)?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

        val appLanguage = store.getString(KEY_APP_LANGUAGE, null)?.let { name ->
            AppLanguage.entries.firstOrNull { it.name == name }
        } ?: AppLanguage.SYSTEM

        val quality = store.getString(KEY_QUALITY, null)?.let { name ->
            AudioQuality.entries.firstOrNull { it.name == name }
        } ?: AudioQuality.LOSSLESS

        val account = store.getString(KEY_ACCOUNT, null)?.let { raw ->
            runCatching { json.decodeFromString<AccountInfo>(raw) }.getOrNull()
        }

        val scAccount = store.getString(KEY_SC_ACCOUNT, null)?.let { raw ->
            runCatching { json.decodeFromString<SoundCloudAccountInfo>(raw) }.getOrNull()
        }

        val scRoutingMode = store.getString(KEY_SC_ROUTING_MODE, null)?.let { name ->
            SoundCloudRoutingMode.entries.firstOrNull { it.name == name }
        } ?: SoundCloudRoutingMode.DIRECT

        val waveSourceMode = store.getString(KEY_WAVE_SOURCE_MODE, null)?.let { name ->
            WaveSourceMode.entries.firstOrNull { it.name == name }
        } ?: WaveSourceMode.AUTO

        val collectionSourceFilter = store.getString(KEY_COLLECTION_SOURCE_FILTER, null)?.let { name ->
            SearchSourceFilter.entries.firstOrNull { it.name == name }
        } ?: SearchSourceFilter.ALL

        val searchSourceFilter = store.getString(KEY_SEARCH_SOURCE_FILTER, null)?.let { name ->
            SearchSourceFilter.entries.firstOrNull { it.name == name }
        } ?: SearchSourceFilter.ALL

        return AppSettings(
            themeMode = themeMode,
            coverAccentEnabled = store.getBoolean(KEY_COVER_ACCENT, true),
            autoThemeFromCover = store.getBoolean(KEY_AUTO_THEME_FROM_COVER, true),
            appLanguage = appLanguage,
            audioQuality = quality,
            hapticsEnabled = store.getBoolean(KEY_HAPTICS, true),
            needleSoundEnabled = store.getBoolean(KEY_NEEDLE_SOUND, true),
            vinylCrackleEnabled = store.getBoolean(KEY_CRACKLE, false),
            tiltLightingEnabled = store.getBoolean(KEY_TILT_LIGHTING, true),
            bpmDiscSpeedEnabled = store.getBoolean(KEY_BPM_DISC_SPEED, true),
            moderateGlassEnabled = store.getBoolean(KEY_MODERATE_GLASS, false),
            autoSyncAcrossDevices = store.getBoolean(KEY_AUTO_SYNC_ACROSS_DEVICES, true),
            cloudStatsEnabled = store.getBoolean(KEY_CLOUD_STATS_ENABLED, true),
            fckCensorEnabled = store.getBoolean(KEY_FCK_CENSOR_ENABLED, true),
            fckCensorMirrorUrl = store.getString(KEY_FCK_CENSOR_MIRROR_URL, null).orEmpty(),
            autoPreloadQueueEnabled = store.getBoolean(KEY_AUTO_PRELOAD_QUEUE_ENABLED, true),
            autoPreloadTrackCount = store.getLong(KEY_AUTO_PRELOAD_TRACK_COUNT, 5L).toInt().coerceIn(1, 15),
            autoPreloadWifiOnly = store.getBoolean(KEY_AUTO_PRELOAD_WIFI_ONLY, false),
            holidayThemeEnabled = store.getBoolean(KEY_HOLIDAY_THEME_ENABLED, true),
            holidayBlizzardIntroSeen = store.getBoolean(KEY_HOLIDAY_BLIZZARD_INTRO_SEEN, false),
            accountInfo = account,
            soundCloudAccountInfo = scAccount,
            soundCloudRoutingMode = scRoutingMode,
            soundCloudProxyUrl = store.getString(KEY_SC_PROXY_URL, null).orEmpty(),
            soundCloudGoFallbackEnabled = store.getBoolean(KEY_SC_GO_FALLBACK_ENABLED, true),
            waveSourceMode = waveSourceMode,
            collectionSourceFilter = collectionSourceFilter,
            searchSourceFilter = searchSourceFilter,
        )
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_COVER_ACCENT = "cover_accent_enabled"
        const val KEY_AUTO_THEME_FROM_COVER = "auto_theme_from_cover"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_QUALITY = "audio_quality"
        const val KEY_HAPTICS = "haptics_enabled"
        const val KEY_NEEDLE_SOUND = "needle_sound_enabled"
        const val KEY_CRACKLE = "vinyl_crackle_enabled"
        const val KEY_TILT_LIGHTING = "tilt_lighting_enabled"
        const val KEY_BPM_DISC_SPEED = "bpm_disc_speed_enabled"
        const val KEY_MODERATE_GLASS = "moderate_glass_enabled"
        const val KEY_ACCOUNT = "account_info"
        const val KEY_HIDDEN_HISTORY = "hidden_history_track_ids"
        const val KEY_HIDDEN_HISTORY_TS = "hidden_history_track_ts"
        const val KEY_CLOUD_STATS_UID = "cached_cloud_stats_uid"
        const val KEY_CLOUD_STATS_JSON = "cached_cloud_stats_json"
        const val KEY_ARTIST_AVATARS_UID = "cached_artist_avatars_uid"
        const val KEY_ARTIST_AVATARS_JSON = "cached_artist_avatars_json"
        const val KEY_DEVICE_ID = "platter_device_id"
        const val KEY_RESUME_JSON = "playback_resume_json"
        const val KEY_CUSTOM_PLAYLIST_COVERS = "custom_playlist_covers_json"
        const val KEY_ROOM_NICKNAME = "listening_room_nickname"
        const val KEY_CACHED_FRIEND_PROFILE_JSON = "cached_friend_profile_json"
        const val KEY_DESKTOP_MUSIC_FOLDERS = "desktop_local_music_folders"
        const val KEY_DESKTOP_MINIMIZE_TO_TRAY = "desktop_minimize_to_tray"
        const val KEY_AUTO_SYNC_ACROSS_DEVICES = "auto_sync_across_devices"
        const val KEY_CLOUD_STATS_ENABLED = "cloud_stats_enabled"
        const val KEY_FCK_CENSOR_ENABLED = "fck_censor_enabled"
        const val KEY_FCK_CENSOR_MIRROR_URL = "fck_censor_mirror_url"
        const val KEY_AUTO_PRELOAD_QUEUE_ENABLED = "auto_preload_queue_enabled"
        const val KEY_AUTO_PRELOAD_TRACK_COUNT = "auto_preload_track_count"
        const val KEY_AUTO_PRELOAD_WIFI_ONLY = "auto_preload_wifi_only"
        const val KEY_HOLIDAY_THEME_ENABLED = "holiday_theme_enabled"
        const val KEY_HOLIDAY_BLIZZARD_INTRO_SEEN = "holiday_blizzard_intro_seen"
        const val KEY_SC_ACCOUNT = "sc_account_info"
        const val KEY_SC_ROUTING_MODE = "sc_routing_mode"
        const val KEY_SC_PROXY_URL = "sc_proxy_url"
        const val KEY_SC_GO_FALLBACK_ENABLED = "sc_go_fallback_enabled"
        const val KEY_WAVE_SOURCE_MODE = "wave_source_mode"
        const val KEY_COLLECTION_SOURCE_FILTER = "collection_source_filter"
        const val KEY_SEARCH_SOURCE_FILTER = "search_source_filter"
        const val KEY_SC_CLIENT_ID = "sc_client_id"
        const val KEY_DESKTOP_VOLUME_PERMIL = "desktop_volume_permil"
        const val KEY_CHAT_DRAFTS = "chat_drafts_json"
        const val FILE_CLOUD_STATS = "cloud_stats_cache.json"
        const val FILE_ARTIST_AVATARS = "artist_avatars_cache.json"
        const val FILE_RESUME_SNAPSHOT = "playback_resume_cache.json"
    }
}
