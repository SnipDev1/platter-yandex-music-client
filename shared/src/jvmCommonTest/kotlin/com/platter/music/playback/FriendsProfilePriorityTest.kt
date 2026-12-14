package com.platter.music.playback

import com.platter.music.data.api.FriendSelfProfileDto
import com.platter.music.data.api.FriendsApi
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.local.AppPreferences
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.platform.KeyValueStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendsProfilePriorityTest {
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
    fun `playlist sync never overwrites custom nickname or avatar with Yandex defaults`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val serverProfileJson = """
                {
                  "uid": 12345,
                  "display_name": "PlatterCustomNick",
                  "handle": "custom",
                  "friend_code": "AB12CD34",
                  "share_url": "https://example.com/f/AB12CD34",
                  "deep_link": "platter://friend/AB12CD34",
                  "avatar_url": "https://cdn.platter.test/v1/avatars/custom.jpg",
                  "privacy": {},
                  "playlists_count": 1,
                  "hidden_playlist_kinds": []
                }
            """.trimIndent()
            server.enqueue(MockResponse().setResponseCode(200).setBody(serverProfileJson))

            val prefs = AppPreferences(memoryKv())
            prefs.setAccountInfo(
                AccountInfo(
                    uid = 12345L,
                    login = "yandex_login",
                    displayName = "YandexRealName",
                    avatarUrl = "https://avatars.yandex.net/get-yapic/yandex/orig",
                ),
            )
            val http = OkHttpClient()
            val friendsApi = FriendsApi(
                httpClient = http,
                jwtProvider = { "test-jwt" },
                baseUrl = server.url("/").toString(),
            )
            val controller = FriendsController(
                friendsApi = friendsApi,
                yandexApi = YandexMusicApi(tokenProvider = { "ya-tok" }, client = http),
                cloudSyncClient = com.platter.music.data.api.CloudPlaybackSyncClient(
                    httpClient = http,
                    jwtProvider = { "test-jwt" },
                    deviceIdProvider = { "dev-1" },
                    deviceNameProvider = { "Pixel" },
                    deviceTypeProvider = { "ANDROID" },
                ),
                prefs = prefs,
            )

            // Cold start BEFORE refreshAll: me == null! Syncing playlists must NOT send Yandex display_name/avatar_url.
            assertNull(controller.state.value.me)
            controller.syncMyProfileAndPlaylistsSuspend(
                displayName = "YandexRealName",
                accountUid = 12345L,
                crates = listOf(Crate(id = "likes", type = CrateType.LIKES, title = "Мне нравится")),
                defaultAvatarUrl = "https://avatars.yandex.net/get-yapic/yandex/orig",
            )

            assertEquals(1, server.requestCount)
            val recordedBody = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertFalse("display_name must not be sent on routine playlist sync", recordedBody.containsKey("display_name"))
            assertFalse("avatar_url must not be sent on routine playlist sync", recordedBody.containsKey("avatar_url"))
            assertTrue("playlists should still sync", recordedBody.containsKey("playlists"))

            // Custom profile returned by server is now active AND cached in AppPreferences
            assertEquals("PlatterCustomNick", controller.state.value.me?.displayName)
            assertEquals("https://cdn.platter.test/v1/avatars/custom.jpg", controller.state.value.me?.avatarUrl)
            assertEquals("PlatterCustomNick", prefs.getPreferredNickname(12345L, "YandexRealName"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `playlist sync seeds Yandex defaults only when server profile fields are blank`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val blankProfileJson = """
                {
                  "uid": 54321,
                  "display_name": "",
                  "friend_code": "CD56EF78",
                  "avatar_url": null,
                  "privacy": {},
                  "playlists_count": 0,
                  "hidden_playlist_kinds": []
                }
            """.trimIndent()
            val seededProfileJson = """
                {
                  "uid": 54321,
                  "display_name": "YandexSeedName",
                  "friend_code": "CD56EF78",
                  "avatar_url": "https://avatars.yandex.net/seed.jpg",
                  "privacy": {},
                  "playlists_count": 0,
                  "hidden_playlist_kinds": []
                }
            """.trimIndent()
            server.enqueue(MockResponse().setResponseCode(200).setBody(blankProfileJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody(seededProfileJson))

            val prefs = AppPreferences(memoryKv())
            val http = OkHttpClient()
            val friendsApi = FriendsApi(
                httpClient = http,
                jwtProvider = { "test-jwt" },
                baseUrl = server.url("/").toString(),
            )
            val controller = FriendsController(
                friendsApi = friendsApi,
                yandexApi = YandexMusicApi(tokenProvider = { "ya-tok" }, client = http),
                cloudSyncClient = com.platter.music.data.api.CloudPlaybackSyncClient(
                    httpClient = http,
                    jwtProvider = { "test-jwt" },
                    deviceIdProvider = { "dev-1" },
                    deviceNameProvider = { "Pixel" },
                    deviceTypeProvider = { "ANDROID" },
                ),
                prefs = prefs,
            )

            controller.syncMyProfileAndPlaylistsSuspend(
                displayName = "YandexSeedName",
                accountUid = 54321L,
                crates = listOf(Crate(id = "likes", type = CrateType.LIKES, title = "Мне нравится")),
                defaultAvatarUrl = "https://avatars.yandex.net/seed.jpg",
            )

            assertEquals(2, server.requestCount)
            server.takeRequest() // initial playlists-only PATCH
            val seedReq = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertTrue(seedReq.containsKey("display_name"))
            assertTrue(seedReq.containsKey("avatar_url"))
            assertEquals("YandexSeedName", controller.state.value.me?.displayName)
        } finally {
            server.shutdown()
        }
    }
}
