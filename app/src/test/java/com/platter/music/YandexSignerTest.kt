package com.platter.music.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class YandexSignerTest {

    @Test
    fun `signFileInfo strips trailing padding and matches expected HMAC`() {
        val codecs = listOf("flac", "flac-mp4", "mp3")
        val signed = YandexSigner.signFileInfo(
            trackId = "12345",
            quality = "lossless",
            codecs = codecs,
            transport = "raw",
            timestampSec = 1700000000L,
        )

        val expectedMsg = "170000000012345losslessflacflac-mp4mp3raw"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(YandexSigner.DESKTOP_SIGN_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val raw = Base64.getEncoder().encodeToString(mac.doFinal(expectedMsg.toByteArray(Charsets.UTF_8)))
        assertEquals(raw.dropLast(1), signed.sign)
        assertFalse(signed.sign.endsWith("="))
    }

    @Test
    fun `signLyrics strips album id suffix and produces valid HMAC`() {
        val signed = YandexSigner.signLyrics(
            trackId = "987654:112233",
            timestampSec = 1700000100L,
        )

        val expectedMsg = "9876541700000100"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(YandexSigner.DEFAULT_SIGN_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val expected = Base64.getEncoder().encodeToString(mac.doFinal(expectedMsg.toByteArray(Charsets.UTF_8)))
        assertEquals(expected, signed.sign)
    }

    @Test
    fun `signLegacyDownloadUrl computes MD5 with leading slash stripped`() {
        val url = YandexSigner.signLegacyDownloadUrl(
            host = "s123.storage.yandex.net",
            path = "/rmusic/songs/abc.mp3",
            ts = "00061234",
            s = "secret_s",
        )
        val md5 = MessageDigest.getInstance("MD5")
            .digest("${YandexSigner.SIGN_SALT}rmusic/songs/abc.mp3secret_s".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals("https://s123.storage.yandex.net/get-mp3/$md5/00061234/rmusic/songs/abc.mp3", url)
        assertTrue(url.startsWith("https://s123.storage.yandex.net/get-mp3/"))
    }
}
