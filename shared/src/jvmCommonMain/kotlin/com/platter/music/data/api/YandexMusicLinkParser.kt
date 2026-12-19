package com.platter.music.data.api

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed class YandexMusicDeepLink {
    data class TrackLink(val trackId: String, val albumId: String? = null) : YandexMusicDeepLink()
    data class AlbumLink(val albumId: Long) : YandexMusicDeepLink()
    data class ArtistLink(val artistId: Long) : YandexMusicDeepLink()
    data class PlaylistLink(
        val ownerLoginOrUid: String? = null,
        val kind: Int? = null,
        val playlistUuid: String? = null,
    ) : YandexMusicDeepLink()
    data object MyWaveLink : YandexMusicDeepLink()
    data class DeferredRedirect(val url: String) : YandexMusicDeepLink()
    data class SoundCloudUrl(val url: String) : YandexMusicDeepLink()
}

object YandexMusicLinkParser {
    private val YANDEX_MUSIC_HOSTS = setOf(
        "music.yandex.ru",
        "music.yandex.com",
        "music.ya.ru",
        "music.yandex.by",
        "music.yandex.kz",
        "music.yandex.uz",
    )

    private val ONELINK_HOSTS = setOf(
        "music.onelink.me",
    )

    private val URL_SCAN_REGEX = Regex("""(?i)\b(?:https?://[^\s"'<>]+|yandexmusic://[^\s"'<>]+|soundcloud://[^\s"'<>]+)""")
    private val HTML_YM_URL_REGEX = Regex("""(?i)(?:https?://(?:[\w.-]*\.)?music\.(?:yandex\.[a-z]{2,3}|ya\.ru)|yandexmusic://)[^\s"'<>\\]+""")
    private val SOUNDCLOUD_HOSTS = setOf(
        "soundcloud.com",
        "on.soundcloud.com",
    )
    private val SOUNDCLOUD_IGNORED_SEGMENTS = setOf("signin", "signup", "login", "logout", "settings", "notifications")
    private val LOCALE_PREFIXES = setOf("ru", "en", "uk", "kk", "uz", "be", "tr")

    fun parse(rawInput: String, depth: Int = 0): YandexMusicDeepLink? {
        if (depth > 3) return null
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val candidateUrl = (if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("yandexmusic://", ignoreCase = true) ||
            trimmed.startsWith("soundcloud://", ignoreCase = true)
        ) {
            trimmed
        } else {
            URL_SCAN_REGEX.find(trimmed)?.value ?: return null
        }).trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}', '>', '"', '\'')

        val uri = runCatching { URI(candidateUrl) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val queryParams = parseQueryParams(uri.rawQuery)

        if (scheme == "http" || scheme == "https") {
            if (host in SOUNDCLOUD_HOSTS || host.endsWith(".soundcloud.com")) {
                val firstSeg = uri.path?.split('/')?.firstOrNull { it.isNotBlank() }?.lowercase()
                if (firstSeg != null && firstSeg !in SOUNDCLOUD_IGNORED_SEGMENTS) {
                    val pathPart = uri.rawPath.orEmpty()
                    val secretToken = queryParams["secret_token"]?.takeIf { it.isNotBlank() }
                    val cleanScUrl = buildString {
                        append("https://")
                        append(host)
                        append(pathPart)
                        if (secretToken != null) {
                            append("?secret_token=")
                            append(secretToken)
                        }
                    }
                    return YandexMusicDeepLink.SoundCloudUrl(cleanScUrl)
                }
                return null
            }
            if (host in ONELINK_HOSTS) {
                for (key in listOf("af_web_dp", "af_dp", "af_r", "deep_link_value")) {
                    val embedded = queryParams[key] ?: continue
                    val parsed = parse(embedded, depth + 1)
                    if (parsed != null && parsed !is YandexMusicDeepLink.DeferredRedirect) {
                        return parsed
                    }
                }
                return YandexMusicDeepLink.DeferredRedirect(candidateUrl)
            }
            if (host !in YANDEX_MUSIC_HOSTS && !host.endsWith(".music.yandex.ru")) {
                return null
            }
        } else if (scheme == "soundcloud") {
            val cleanedPath = listOfNotNull(host.takeIf { it.isNotBlank() }, uri.path?.trimStart('/')?.takeIf { it.isNotBlank() })
                .joinToString("/")
            if (cleanedPath.isBlank()) return null
            return YandexMusicDeepLink.SoundCloudUrl("https://soundcloud.com/$cleanedPath")
        } else if (scheme != "yandexmusic") {
            return null
        }

        val rawSegments = buildList {
            if (scheme == "yandexmusic" && host.isNotBlank()) {
                add(host)
            }
            uri.path?.split('/')?.filter { it.isNotBlank() }?.forEach(::add)
        }
        val segments = if (rawSegments.firstOrNull()?.lowercase() in LOCALE_PREFIXES) {
            rawSegments.drop(1)
        } else {
            rawSegments
        }
        if (segments.isEmpty()) {
            return YandexMusicDeepLink.MyWaveLink
        }

        return parseSegments(segments, queryParams)
    }

    fun extractEmbeddedYandexUrl(htmlOrText: String): String? {
        val raw = HTML_YM_URL_REGEX.find(htmlOrText)?.value ?: return null
        return raw.replace("&amp;", "&")
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}', '>', '"', '\'')
    }

    private fun parseSegments(
        segments: List<String>,
        queryParams: Map<String, String>,
    ): YandexMusicDeepLink? {
        val first = segments.first().lowercase()
        when (first) {
            "album", "albums" -> {
                val albumStr = segments.getOrNull(1)?.trim() ?: return null
                val third = segments.getOrNull(2)?.lowercase()
                if ((third == "track" || third == "tracks") && segments.size >= 4) {
                    val trackId = segments[3].substringBefore(":").takeIf { isSafeId(it) } ?: return null
                    val albumId = albumStr.takeIf { isSafeId(it) }
                    return YandexMusicDeepLink.TrackLink(trackId = trackId, albumId = albumId)
                }
                val albumId = albumStr.toLongOrNull() ?: return null
                return YandexMusicDeepLink.AlbumLink(albumId)
            }

            "track", "tracks" -> {
                val rawTrack = segments.getOrNull(1)?.trim() ?: return null
                val parts = rawTrack.split(":")
                val trackId = parts.firstOrNull()?.takeIf { isSafeId(it) } ?: return null
                val albumFromColon = parts.getOrNull(1)?.takeIf { isSafeId(it) }
                val albumFromQuery = (queryParams["albumId"] ?: queryParams["album_id"])?.takeIf { isSafeId(it) }
                return YandexMusicDeepLink.TrackLink(
                    trackId = trackId,
                    albumId = albumFromColon ?: albumFromQuery,
                )
            }

            "artist", "artists" -> {
                val artistId = segments.getOrNull(1)?.toLongOrNull() ?: return null
                return YandexMusicDeepLink.ArtistLink(artistId)
            }

            "users" -> {
                val owner = segments.getOrNull(1)?.let(::urlDecode)?.takeIf { isSafePathSegment(it) } ?: return null
                val plSegment = segments.getOrNull(2)?.lowercase()
                if ((plSegment == "playlists" || plSegment == "playlist") && segments.size >= 4) {
                    val kind = segments[3].toIntOrNull()
                    if (kind != null) {
                        return YandexMusicDeepLink.PlaylistLink(ownerLoginOrUid = owner, kind = kind)
                    }
                    val uuid = segments[3].takeIf { isSafePathSegment(it) } ?: return null
                    return YandexMusicDeepLink.PlaylistLink(playlistUuid = uuid)
                }
                return null
            }

            "playlists", "playlist" -> {
                val idPart = segments.getOrNull(1)?.let(::urlDecode)?.takeIf { isSafePathSegment(it) } ?: return null
                val colonParts = idPart.split(":")
                if (colonParts.size == 2) {
                    val kind = colonParts[1].toIntOrNull()
                    if (kind != null && isSafePathSegment(colonParts[0])) {
                        return YandexMusicDeepLink.PlaylistLink(ownerLoginOrUid = colonParts[0], kind = kind)
                    }
                }
                return YandexMusicDeepLink.PlaylistLink(playlistUuid = idPart)
            }

            "radio", "vibe", "wave", "flow", "home", "mymusic" -> {
                return YandexMusicDeepLink.MyWaveLink
            }
        }
        return null
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val value = if (eq >= 0) pair.substring(eq + 1) else ""
            val decodedKey = urlDecode(key)
            val decodedVal = urlDecode(value)
            if (decodedKey.isNotBlank() && decodedVal.isNotBlank()) {
                out[decodedKey] = decodedVal
            }
        }
        return out
    }

    private fun isSafeId(raw: String): Boolean = raw.isNotEmpty() && raw.all { it.isDigit() }

    private fun isSafePathSegment(raw: String): Boolean =
        raw.isNotEmpty() &&
            raw.length <= 128 &&
            !raw.contains("..") &&
            raw.none { it == '/' || it == '\\' || it == '?' || it == '#' || it.isWhitespace() }

    private fun urlDecode(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
