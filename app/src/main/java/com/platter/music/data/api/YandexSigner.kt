package com.platter.music.data.api

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic signatures required by Yandex Music internal endpoints (get-file-info, lyrics, legacy XML links).
 */
object YandexSigner {
    const val SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
    const val DEFAULT_SIGN_KEY = "p93jhgh689SBReK6ghtw62"
    const val DESKTOP_SIGN_KEY = "kzqU4XhfCaY6B6JTHODeq5"
    const val DESKTOP_CLIENT = "YandexMusicDesktopAppWindows/5.95.0"
    const val ANDROID_CLIENT = "YandexMusicAndroid/24023621"

    data class SignedTimestamp(
        val timestampSec: Long,
        val sign: String,
    )

    fun signFileInfo(
        trackId: String,
        quality: String,
        codecs: List<String>,
        transport: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        key: String = DESKTOP_SIGN_KEY,
    ): SignedTimestamp {
        val message = "$timestampSec$trackId$quality${codecs.joinToString("")}$transport"
        val rawBase64 = hmacSha256Base64(message, key)
        // Server rejects trailing Base64 padding '=' on /get-file-info signatures.
        val trimmed = if (rawBase64.endsWith("=")) rawBase64.dropLast(1) else rawBase64
        return SignedTimestamp(timestampSec, trimmed)
    }

    fun signLyrics(
        trackId: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        key: String = DEFAULT_SIGN_KEY,
    ): SignedTimestamp {
        val numericId = trackId.substringBefore(":")
        val message = "$numericId$timestampSec"
        return SignedTimestamp(timestampSec, hmacSha256Base64(message, key))
    }

    fun signLegacyDownloadUrl(
        host: String,
        path: String,
        ts: String,
        s: String,
    ): String {
        val cleanPath = path.removePrefix("/")
        val md5Hex = md5Hex("$SIGN_SALT$cleanPath$s")
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        return "https://$host/get-mp3/$md5Hex/$ts$normalizedPath"
    }

    private fun hmacSha256Base64(message: String, key: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest)
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
