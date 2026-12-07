package com.platter.music.data.local

import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveTuning
import com.platter.music.platform.KeyValueStore
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryKeyValueStore : KeyValueStore {
    val strings = mutableMapOf<String, String>()
    private val booleans = mutableMapOf<String, Boolean>()
    private val longs = mutableMapOf<String, Long>()
    private val stringSets = mutableMapOf<String, Set<String>>()

    override fun getString(key: String, defaultValue: String?): String? = strings[key] ?: defaultValue
    override fun putString(key: String, value: String) { strings[key] = value }
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = booleans[key] ?: defaultValue
    override fun putBoolean(key: String, value: Boolean) { booleans[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
    override fun putLong(key: String, value: Long) { longs[key] = value }
    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> = stringSets[key] ?: defaultValue
    override fun putStringSet(key: String, value: Set<String>) { stringSets[key] = value }
    override fun remove(key: String) {
        strings.remove(key)
        booleans.remove(key)
        longs.remove(key)
        stringSets.remove(key)
    }
}

class AppPreferencesBlobTest {

    @Test
    fun `file-backed blobs migrate legacy store keys, persist atomically, and clean up on clear`() {
        val tempDir = Files.createTempDirectory("platter-prefs-blob-test").toFile()
        try {
            val store = InMemoryKeyValueStore()
            store.putLong("cached_cloud_stats_uid", 42L)
            store.putString("cached_cloud_stats_json", """{"uid":42,"total":10}""")

            val prefs = AppPreferences(store, blobDir = tempDir)

            // Migrated from legacy KeyValueStore entry into dedicated file and stripped from store
            assertEquals("""{"uid":42,"total":10}""", prefs.getCachedCloudStatsJson(42L))
            assertFalse(store.strings.containsKey("cached_cloud_stats_json"))
            assertTrue(File(tempDir, "cloud_stats_cache.json").isFile)

            // Artist avatars + resume snapshot persist into dedicated files without writing blobs to store
            prefs.saveCachedArtistAvatars(42L, mapOf(100L to "https://img/a.jpg"))
            assertEquals(mapOf(100L to "https://img/a.jpg"), prefs.getCachedArtistAvatars(42L))
            assertFalse(store.strings.containsKey("cached_artist_avatars_json"))

            val track = Track(
                id = "t1",
                title = "Song",
                artists = "Artist",
                artistRefs = listOf(ArtistRef(1L, "Artist")),
                durationMs = 180_000L,
            )
            val snapshot = PlaybackResumeSnapshot(
                uid = 42L,
                deviceId = prefs.getOrCreateDeviceId(),
                updatedAtMs = 123456L,
                positionMs = 12_000L,
                currentIndex = 0,
                crate = Crate(id = "c1", type = CrateType.LIKES, title = "Likes"),
                queue = listOf(track),
            )
            prefs.savePlaybackResumeSnapshot(snapshot)
            assertFalse(store.strings.containsKey("playback_resume_json"))

            // New AppPreferences instance reads persisted files + stable cached device ID
            val reloaded = AppPreferences(store, blobDir = tempDir)
            assertEquals(snapshot.deviceId, reloaded.getOrCreateDeviceId())
            val loadedResume = reloaded.getPlaybackResumeSnapshot(42L)
            assertNotNull(loadedResume)
            assertEquals(12_000L, loadedResume?.positionMs)

            reloaded.clearCachedCloudStats()
            reloaded.clearCachedArtistAvatars()
            reloaded.clearPlaybackResumeSnapshot()
            assertNull(reloaded.getCachedCloudStatsJson(42L))
            assertTrue(reloaded.getCachedArtistAvatars(42L).isEmpty())
            assertNull(reloaded.getPlaybackResumeSnapshot(42L))
            assertFalse(File(tempDir, "cloud_stats_cache.json").exists())
            assertFalse(File(tempDir, "artist_avatars_cache.json").exists())
            assertFalse(File(tempDir, "playback_resume_cache.json").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `wave presets persist per uid and canonicalCoverKey normalizes cover sizes`() {
        val tempDir = Files.createTempDirectory("platter-wave-presets-test").toFile()
        try {
            val prefs = AppPreferences(InMemoryKeyValueStore(), blobDir = tempDir)
            val p = WavePreset("wp1", "Drive", WaveTuning(moodEnergy = "active", diversity = "popular"))
            prefs.saveWavePresets(77L, listOf(p))
            assertEquals(listOf(p), prefs.getWavePresets(77L))
            assertTrue(prefs.getWavePresets(88L).isEmpty())

            val key200 = OfflineDownloadManager.canonicalCoverKey("https://avatars.yandex.net/get-music-content/1/abc/200x200")
            val key600 = OfflineDownloadManager.canonicalCoverKey("https://avatars.yandex.net/get-music-content/1/abc/600x600")
            val keyTemplate = OfflineDownloadManager.canonicalCoverKey("avatars.yandex.net/get-music-content/1/abc/%%")
            assertNotNull(key200)
            assertEquals(key200, key600)
            assertEquals(key200, keyTemplate)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
