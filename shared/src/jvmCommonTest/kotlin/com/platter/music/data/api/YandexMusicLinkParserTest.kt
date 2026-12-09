package com.platter.music.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YandexMusicLinkParserTest {
    @Test
    fun parsesAllYandexDomainsAndEntityLinks() {
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "38222696", albumId = "4875040"),
            YandexMusicLinkParser.parse("https://music.yandex.ru/album/4875040/track/38222696?utm_medium=copy_link"),
        )
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "158329501", albumId = "44979262"),
            YandexMusicLinkParser.parse("https://music.yandex.ru/album/44979262/track/158329501"),
        )
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "38222696", albumId = null),
            YandexMusicLinkParser.parse("https://music.ya.ru/track/38222696"),
        )
        assertEquals(
            YandexMusicDeepLink.AlbumLink(4875040L),
            YandexMusicLinkParser.parse("https://music.yandex.com/album/4875040"),
        )
        assertEquals(
            YandexMusicDeepLink.ArtistLink(41052L),
            YandexMusicLinkParser.parse("https://music.yandex.kz/artist/41052/tracks"),
        )
        assertEquals(
            YandexMusicDeepLink.PlaylistLink(ownerLoginOrUid = "yamusic-bestsongs", kind = 1002),
            YandexMusicLinkParser.parse("https://music.yandex.by/users/yamusic-bestsongs/playlists/1002"),
        )
        assertEquals(
            YandexMusicDeepLink.PlaylistLink(ownerLoginOrUid = "103766879", kind = 3),
            YandexMusicLinkParser.parse("https://music.yandex.uz/users/103766879/playlists/3"),
        )
        assertEquals(
            YandexMusicDeepLink.PlaylistLink(playlistUuid = "lk.54166d15-aaaa-4444-bbbb-111122223333"),
            YandexMusicLinkParser.parse("https://music.yandex.ru/playlists/lk.54166d15-aaaa-4444-bbbb-111122223333"),
        )
        assertEquals(
            YandexMusicDeepLink.MyWaveLink,
            YandexMusicLinkParser.parse("https://music.yandex.ru/radio"),
        )
    }

    @Test
    fun parsesCustomSchemeAndOneLinkRedirects() {
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "38222696", albumId = "4875040"),
            YandexMusicLinkParser.parse("yandexmusic://album/4875040/track/38222696"),
        )
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "38222696", albumId = "4875040"),
            YandexMusicLinkParser.parse("https://music.onelink.me/123456?af_dp=yandexmusic%3A%2F%2Ftrack%2F38222696%3FalbumId%3D4875040"),
        )
        val deferred = YandexMusicLinkParser.parse("https://music.onelink.me/1a2B3c")
        assertTrue(deferred is YandexMusicDeepLink.DeferredRedirect)

        val extracted = YandexMusicLinkParser.extractEmbeddedYandexUrl(
            "<meta property=\"og:url\" content=\"https://music.yandex.ru/album/12/track/34\"/>",
        )
        assertEquals("https://music.yandex.ru/album/12/track/34", extracted)
        assertEquals(
            YandexMusicDeepLink.TrackLink(trackId = "38222696", albumId = "4875040"),
            YandexMusicLinkParser.parse("https://music.yandex.ru/album/4875040/track/38222696)."),
        )
        assertEquals(
            "https://music.yandex.ru/album/12/track/34",
            YandexMusicLinkParser.extractEmbeddedYandexUrl("Listen: https://music.yandex.ru/album/12/track/34, thanks!"),
        )
        assertNull(YandexMusicLinkParser.parse("https://passport.yandex.ru/auth"))
        assertNull(YandexMusicLinkParser.parse("https://platter.dmitry.dprits.ru:8443/r/AB23CD"))
    }
}
