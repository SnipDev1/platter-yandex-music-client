package com.platter.music.data.local

import com.platter.music.data.api.YandexMusicApi
import com.platter.music.platform.KeyValueStore
import com.platter.music.platform.PlatformPaths
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDownloadManagerTest {
    private fun fakeDao(): PlatterDao = Proxy.newProxyInstance(
        PlatterDao::class.java.classLoader,
        arrayOf(PlatterDao::class.java),
    ) { _, method, _ ->
        when {
            method.returnType == kotlinx.coroutines.flow.Flow::class.java -> emptyFlow<Any>()
            method.returnType == Boolean::class.javaPrimitiveType -> false
            method.returnType == Int::class.javaPrimitiveType -> 0
            method.returnType == Long::class.javaPrimitiveType -> 0L
            method.returnType == List::class.java -> emptyList<Any>()
            else -> null
        }
    } as PlatterDao

    private fun memoryKv(): KeyValueStore = object : KeyValueStore {
        private val map = HashMap<String, Any>()
        override fun getString(key: String, defaultValue: String?) = map[key] as? String ?: defaultValue
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean) = map[key] as? Boolean ?: defaultValue
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getLong(key: String, defaultValue: Long) = map[key] as? Long ?: defaultValue
        override fun putLong(key: String, value: Long) { map[key] = value }
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defaultValue: Set<String>) = map[key] as? Set<String> ?: defaultValue
        override fun putStringSet(key: String, value: Set<String>) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    @Test
    fun `init indexes cached covers and cleans orphaned tmp files`() = runBlocking {
        val root = Files.createTempDirectory("offline-mgr-test").toFile()
        val cache = Files.createTempDirectory("offline-cache-test").toFile()
        try {
            val audioDir = File(root, "offline_audio").apply { mkdirs() }
            val coversDir = File(root, "offline_covers").apply { mkdirs() }
            val staleAudioTmp = File(audioDir, "42.m4a.tmp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val staleCoverTmp = File(coversDir, "abc.img.tmp").apply { writeBytes(byteArrayOf(4, 5)) }

            val coverUrl = "https://avatars.yandex.net/get-music-content/1/2/300x300"
            val key = OfflineDownloadManager.canonicalCoverKey(coverUrl)!!
            val coverFile = File(coversDir, "$key.img").apply { writeBytes(byteArrayOf(7, 8, 9)) }

            val paths = object : PlatformPaths {
                override val filesDir: File = root
                override val cacheDir: File = cache
            }
            val manager = OfflineDownloadManager(
                paths = paths,
                api = YandexMusicApi(tokenProvider = { null }),
                dao = fakeDao(),
                prefs = AppPreferences(memoryKv()),
            )
            // Poll briefly for background init cleanup & index
            repeat(40) {
                if (!staleAudioTmp.exists() && !staleCoverTmp.exists()) return@repeat
                delay(25L)
            }
            assertFalse(staleAudioTmp.exists())
            assertFalse(staleCoverTmp.exists())
            val resolved = manager.resolveOfflineCoverFile("https://avatars.yandex.net/get-music-content/1/2/600x600")
            assertNotNull(resolved)
            assertEquals(coverFile.canonicalPath, resolved?.canonicalPath)
            assertNull(manager.resolveOfflineCoverFile("https://avatars.yandex.net/get-music-content/99/99/300x300"))
        } finally {
            root.deleteRecursively()
            cache.deleteRecursively()
        }
    }
}
