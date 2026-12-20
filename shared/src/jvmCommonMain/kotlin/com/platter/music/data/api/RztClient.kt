package com.platter.music.data.api

import com.platter.music.domain.model.Track
import com.platter.music.platform.AppConfig
import com.platter.music.platform.readPlatformRztCookies
import com.platter.music.platform.readPlatformRztUserAgent
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

enum class RztMatchType {
    TRACK,
    ALBUM,
}

data class RztCriterion(
    val name: String,
    val score: Int,
    val maxScore: Int = 10,
)

data class RztReview(
    val author: String,
    val score: Int? = null,
    val date: String? = null,
    val text: String,
)

data class RztReleaseInfo(
    val id: String? = null,
    val title: String,
    val artist: String,
    val coverUrl: String? = null,
    val url: String,
    val totalScore: Int? = null,
    val flomasterScore: Int? = null,
    val communityScore: Int? = null,
    val criteria: List<RztCriterion> = emptyList(),
    val reviews: List<RztReview> = emptyList(),
)

sealed interface RztLookupState {
    data object Idle : RztLookupState
    data object Loading : RztLookupState
    data class Found(val release: RztReleaseInfo, val matchType: RztMatchType) : RztLookupState
    data class NotFound(val searchUrl: String) : RztLookupState
    data class CaptchaRequired(val searchUrl: String) : RztLookupState
    data class Unavailable(val searchUrl: String) : RztLookupState
}

@Serializable
internal data class RztBackendCriterionDto(
    val name: String,
    val score: Int,
    @SerialName("max_score") val maxScore: Int = 10,
)

@Serializable
internal data class RztBackendReviewDto(
    val author: String,
    val score: Int? = null,
    val date: String? = null,
    val text: String,
)

@Serializable
internal data class RztBackendReleaseDto(
    val id: String? = null,
    val title: String,
    val artist: String = "",
    @SerialName("cover_url") val coverUrl: String? = null,
    val url: String,
    @SerialName("total_score") val totalScore: Int? = null,
    @SerialName("flomaster_score") val flomasterScore: Int? = null,
    @SerialName("community_score") val communityScore: Int? = null,
    val criteria: List<RztBackendCriterionDto> = emptyList(),
    val reviews: List<RztBackendReviewDto> = emptyList(),
)

@Serializable
internal data class RztBackendLookupResponseDto(
    val status: String,
    @SerialName("match_type") val matchType: String? = null,
    val release: RztBackendReleaseDto? = null,
    @SerialName("search_url") val searchUrl: String = RZT_BASE_URL,
)

private const val RZT_BASE_URL = "https://risazatvorchestvo.com"
private const val DEFAULT_MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

class RztClient(
    httpClient: OkHttpClient? = null,
    private val jwtProvider: suspend (Boolean) -> String? = { null },
    private val statsBaseUrl: String = AppConfig.STATS_SERVER_URL,
    private val cookieReader: () -> String? = { readPlatformRztCookies() },
    private val userAgentReader: () -> String? = { readPlatformRztUserAgent() },
) {
    private val client: OkHttpClient = (httpClient ?: OkHttpClient()).newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val cache: MutableMap<String, RztLookupState> = Collections.synchronizedMap(
        object : LinkedHashMap<String, RztLookupState>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RztLookupState>): Boolean = size > 120
        },
    )

    fun clearCache() {
        cache.clear()
    }

    fun peekCached(track: Track): RztLookupState? {
        if (track.id.startsWith("local_") || track.id.startsWith("up_") || (track.title.isBlank() && track.albumTitle.isNullOrBlank())) {
            return RztLookupState.NotFound(buildPreferredWebUrl(track))
        }
        val key = "${normalizeQuery(track.artists)}|${normalizeQuery(track.title)}|${normalizeQuery(track.albumTitle)}"
        val userCookie = cookieReader()?.takeIf { it.isNotBlank() }
        return cache[key]?.takeUnless { it is RztLookupState.CaptchaRequired && userCookie != null }
    }

    suspend fun lookupTrack(
        track: Track,
        forceRefresh: Boolean = false,
    ): RztLookupState = withContext(Dispatchers.IO) {
        val searchUrl = buildPreferredWebUrl(track)
        if (track.id.startsWith("local_") || track.id.startsWith("up_") || (track.title.isBlank() && track.albumTitle.isNullOrBlank())) {
            return@withContext RztLookupState.NotFound(searchUrl)
        }
        val key = "${normalizeQuery(track.artists)}|${normalizeQuery(track.title)}|${normalizeQuery(track.albumTitle)}"
        val userCookie = cookieReader()?.takeIf { it.isNotBlank() }
        if (forceRefresh) {
            cache.remove(key)
        } else {
            cache[key]?.let { cached ->
                if (!(cached is RztLookupState.CaptchaRequired && userCookie != null)) {
                    return@withContext cached
                }
            }
        }

        if (userCookie != null) {
            val direct = fetchDirectPublic(track.artists, track.title, track.albumTitle, cookie = userCookie)
            if (direct is RztLookupState.Found || direct is RztLookupState.NotFound || direct is RztLookupState.CaptchaRequired) {
                if (direct !is RztLookupState.CaptchaRequired) {
                    cache[key] = direct
                }
                return@withContext direct
            }
        }

        val backendResult = fetchFromBackend(track, searchUrl)
        if (backendResult != null) {
            if (backendResult !is RztLookupState.Unavailable && backendResult !is RztLookupState.CaptchaRequired) {
                cache[key] = backendResult
            }
            return@withContext backendResult
        }

        val fallback = fetchDirectPublic(track.artists, track.title, track.albumTitle, cookie = null)
        if (fallback !is RztLookupState.Unavailable && fallback !is RztLookupState.CaptchaRequired) {
            cache[key] = fallback
        }
        fallback
    }

    private suspend fun fetchFromBackend(track: Track, searchUrl: String): RztLookupState? {
        val base = statsBaseUrl.trimEnd('/')
        if (base.isBlank()) return null
        val jwt = jwtProvider(false) ?: return null
        val url = "$base/v1/rzt/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("artist", track.artists)
            .addQueryParameter("title", track.title)
            .apply { track.albumTitle?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) } }
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        val res = runCatching { executeRequest(req) }.getOrNull() ?: return null
        if (res.statusCode == 404 || res.statusCode >= 500) return null
        if (res.statusCode !in 200..299) return null
        return parseBackendResponse(res.body, searchUrl)
    }

    private fun buildRztRequest(url: String, cookie: String?): Request {
        val ua = userAgentReader()?.takeIf { it.isNotBlank() } ?: DEFAULT_MOBILE_USER_AGENT
        return Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
            .header("Referer", "$RZT_BASE_URL/")
            .apply { if (!cookie.isNullOrBlank()) header("Cookie", cookie) }
            .get()
            .build()
    }

    private suspend fun fetchAndParseReleasePage(
        url: String,
        artist: String,
        title: String,
        cookie: String?,
    ): Pair<RztReleaseInfo?, Boolean> {
        val resp = runCatching { executeRequest(buildRztRequest(url, cookie)) }.getOrNull()
            ?: return null to false
        if (detectSmartCaptcha(resp.statusCode, resp.finalUrl, resp.captchaHeader, resp.body)) {
            return null to true
        }
        if (resp.statusCode != 200) return null to false
        val info = parseReleaseFromNextOrHtml(resp.body, resp.finalUrl.ifBlank { url }, artist, title)
        return info to false
    }

    private suspend fun fetchDirectPublic(
        artist: String,
        title: String,
        album: String?,
        cookie: String?,
    ): RztLookupState {
        val candidates = buildList {
            if (normalizeQuery(title).isNotBlank()) add(RztMatchType.TRACK to title)
            val normAlb = normalizeQuery(album)
            if (normAlb.isNotBlank() && normAlb != normalizeQuery(title)) add(RztMatchType.ALBUM to album.orEmpty())
        }
        val baseSearchUrl = buildSearchUrl(artist, title, album)
        var captchaUrl: String? = null

        for ((matchType, targetTitle) in candidates) {
            // 1. Fast direct release slug probe (e.g. /release/dlya-lyudey-rudolf-strausov)
            for (directUrl in buildDirectReleaseUrls(artist, targetTitle)) {
                val (directInfo, hitCaptcha) = fetchAndParseReleasePage(directUrl, artist, targetTitle, cookie)
                if (hitCaptcha) {
                    val fallbackWeb = buildPreferredWebUrl(
                        Track(id = "", title = title, artists = artist, albumTitle = album),
                    )
                    return RztLookupState.CaptchaRequired(fallbackWeb)
                }
                if (directInfo != null) {
                    return RztLookupState.Found(directInfo, matchType)
                }
            }

            // 2. Fallback to RZT site search (?q= and ?s=)
            for (searchQueryUrl in buildSearchUrls(artist, targetTitle)) {
                val resp = runCatching { executeRequest(buildRztRequest(searchQueryUrl, cookie)) }.getOrNull()
                    ?: return if (captchaUrl != null) RztLookupState.CaptchaRequired(captchaUrl) else RztLookupState.Unavailable(baseSearchUrl)
                if (detectSmartCaptcha(resp.statusCode, resp.finalUrl, resp.captchaHeader, resp.body)) {
                    return RztLookupState.CaptchaRequired(captchaUrl ?: searchQueryUrl)
                }
                if (resp.statusCode != 200) continue

                val nextJson = extractNextDataJson(resp.body)
                val matchedUrl = nextJson?.let { findCandidateUrlFromSearchJson(it, artist, targetTitle) }
                    ?: findCandidateUrlFromHtml(resp.body, artist, targetTitle)
                if (matchedUrl != null) {
                    val (info, hitCaptcha) = fetchAndParseReleasePage(matchedUrl, artist, targetTitle, cookie)
                    if (hitCaptcha) return RztLookupState.CaptchaRequired(matchedUrl)
                    if (info != null) return RztLookupState.Found(info, matchType)
                }
                val directInfo = nextJson?.let { parseReleaseFromJson(it, searchQueryUrl) }
                if (directInfo != null) return RztLookupState.Found(directInfo, matchType)
            }
        }
        return if (captchaUrl != null) RztLookupState.CaptchaRequired(captchaUrl) else RztLookupState.NotFound(baseSearchUrl)
    }

    private data class HttpFetchResult(
        val statusCode: Int,
        val finalUrl: String,
        val captchaHeader: String?,
        val body: String,
    )

    private suspend fun executeRequest(request: Request): HttpFetchResult =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            val body = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                            val result = HttpFetchResult(
                                statusCode = res.code,
                                finalUrl = res.request.url.toString(),
                                captchaHeader = res.header("x-yandex-captcha"),
                                body = body,
                            )
                            if (cont.isActive) cont.resume(result)
                        }
                    }
                },
            )
        }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val FEAT_REGEX = Regex("\\((?:feat\\.?|ft\\.?|при уч\\.?)[^)]*\\)|\\[[^\\]]*\\]", RegexOption.IGNORE_CASE)
        private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
        private val SPACE_REGEX = Regex("\\s+")
        private val NEXT_DATA_REGEX = Regex(
            "<script[^>]*\\bid=[\"']__NEXT_DATA__[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val LD_JSON_REGEX = Regex(
            "<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val RELEASE_LINK_REGEX = Regex(
            "<a[^>]+href=[\"']([^\"']*?/release/[a-z0-9-]+[^\"']*)[\"'][^>]*>(.*?)</a>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val OG_TITLE_REGEX = Regex(
            "<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']|<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']og:title[\"']",
            RegexOption.IGNORE_CASE,
        )
        private val OG_IMAGE_REGEX = Regex(
            "<meta[^>]+(?:property|name)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']|<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']og:image[\"']",
            RegexOption.IGNORE_CASE,
        )
        private val TITLE_TAG_REGEX = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val CYRILLIC_TRANSLIT = mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
            'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
            'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
            'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
            'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch",
            'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
            'э' to "e", 'ю' to "yu", 'я' to "ya",
        )

        fun normalizeQuery(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val noFeat = FEAT_REGEX.replace(raw, " ")
            val noPunct = NON_WORD_REGEX.replace(noFeat, " ")
            return SPACE_REGEX.replace(noPunct, " ").trim().lowercase()
        }

        fun slugifyForRzt(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val cleaned = FEAT_REGEX.replace(raw, " ").trim().lowercase()
            val sb = StringBuilder(cleaned.length + 8)
            for (ch in cleaned) {
                val mapped = CYRILLIC_TRANSLIT[ch]
                when {
                    mapped != null -> sb.append(mapped)
                    ch in 'a'..'z' || ch in '0'..'9' -> sb.append(ch)
                    else -> sb.append('-')
                }
            }
            return sb.toString().replace(Regex("-{2,}"), "-").trim('-')
        }

        fun buildDirectReleaseUrls(artist: String, targetTitle: String): List<String> {
            val titleSlug = slugifyForRzt(targetTitle)
            if (titleSlug.isBlank()) return emptyList()
            val artistParts = artist.split(',', '&', ';').map { it.trim() }.filter { it.isNotBlank() }
            val primaryArtistSlug = slugifyForRzt(artistParts.firstOrNull() ?: artist)
            val fullArtistSlug = slugifyForRzt(artist)
            return buildList {
                if (primaryArtistSlug.isNotBlank()) add("$RZT_BASE_URL/release/$titleSlug-$primaryArtistSlug")
                if (fullArtistSlug.isNotBlank() && fullArtistSlug != primaryArtistSlug) {
                    add("$RZT_BASE_URL/release/$titleSlug-$fullArtistSlug")
                }
            }.distinct()
        }

        fun buildPreferredWebUrl(track: Track): String {
            val directAlbum = track.albumTitle?.takeIf { it.isNotBlank() }
                ?.let { buildDirectReleaseUrls(track.artists, it).firstOrNull() }
            if (directAlbum != null) return directAlbum
            return buildSearchUrl(track.artists, track.title, track.albumTitle)
        }

        fun buildSearchUrls(artist: String, title: String): List<String> {
            val query = "${normalizeQuery(artist)} ${normalizeQuery(title)}".trim()
            if (query.isBlank()) return listOf(RZT_BASE_URL)
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            return listOf("$RZT_BASE_URL/search?q=$encoded", "$RZT_BASE_URL/?s=$encoded")
        }

        fun buildSearchUrl(artist: String, title: String, album: String? = null): String {
            val primary = title.ifBlank { album.orEmpty() }
            val query = "${normalizeQuery(artist)} ${normalizeQuery(primary)}".trim()
            if (query.isBlank()) return RZT_BASE_URL
            return "$RZT_BASE_URL/search?q=${URLEncoder.encode(query, Charsets.UTF_8.name())}"
        }

        fun detectSmartCaptcha(
            statusCode: Int,
            finalUrl: String,
            captchaHeader: String?,
            bodySnippet: String,
        ): Boolean {
            if (statusCode == 307 || statusCode == 403 || statusCode == 429) return true
            if (finalUrl.contains("showcaptcha", ignoreCase = true)) return true
            if (finalUrl.contains("_ycch=", ignoreCase = true)) return true
            if (captchaHeader.equals("captcha", ignoreCase = true)) return true
            val head = bodySnippet.take(4096).lowercase()
            return head.contains("/tmgrdfrend/showcaptcha") || head.contains("smartcaptcha")
        }

        fun findCandidateUrlFromHtml(html: String, artist: String, targetTitle: String): String? {
            val titleSlug = slugifyForRzt(targetTitle)
            val artistSlug = slugifyForRzt(artist)
            val titleTokens = normalizeQuery(targetTitle).split(' ').filter { it.length >= 2 }
            val artistTokens = normalizeQuery(artist).split(' ').filter { it.length >= 2 }
            var bestScore = -1
            var bestUrl: String? = null
            for (match in RELEASE_LINK_REGEX.findAll(html)) {
                val rawHref = match.groupValues[1].substringBefore('#').substringBefore('?')
                val abs = absUrl(rawHref) ?: continue
                val slugLower = rawHref.lowercase()
                val anchorText = normalizeQuery(HTML_TAG_REGEX.replace(match.groupValues[2], " "))
                var score = 0
                if (titleSlug.isNotBlank() && slugLower.contains(titleSlug)) score += 10
                if (artistSlug.isNotBlank() && slugLower.contains(artistSlug)) score += 6
                val normTarget = normalizeQuery(targetTitle)
                if (normTarget.isNotBlank() && anchorText.contains(normTarget)) score += 8
                else score += titleTokens.count { anchorText.contains(it) || slugLower.contains(slugifyForRzt(it)) } * 3
                val normArtist = normalizeQuery(artist)
                if (normArtist.isNotBlank() && anchorText.contains(normArtist)) score += 5
                else score += artistTokens.count { anchorText.contains(it) || slugLower.contains(slugifyForRzt(it)) } * 2
                if (score > bestScore && score >= 6) {
                    bestScore = score
                    bestUrl = abs
                }
            }
            return bestUrl
        }

        fun parseReleaseFromNextOrHtml(
            html: String,
            pageUrl: String,
            fallbackArtist: String = "",
            fallbackTitle: String = "",
        ): RztReleaseInfo? {
            extractNextDataJson(html)?.let { nextJson ->
                parseReleaseFromJson(nextJson, pageUrl)?.let { return it }
            }
            return parseReleaseFromHtml(html, pageUrl, fallbackArtist, fallbackTitle)
        }

        fun parseReleaseFromHtml(
            html: String,
            pageUrl: String,
            fallbackArtist: String = "",
            fallbackTitle: String = "",
        ): RztReleaseInfo? {
            if (html.isBlank()) return null
            val unescaped = html.replace("\\\"", "\"")
            var totalScore = Regex("\"(?:totalScore|total_score)\"\\s*:\\s*(\\d{1,3})")
                .find(unescaped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..90 }
            val flomasterScore = Regex("\"(?:flomasterScore|flomaster_score|authorScore)\"\\s*:\\s*(\\d{1,3})")
                .find(unescaped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..90 }
            val communityScore = Regex("\"(?:communityScore|community_score|usersScore)\"\\s*:\\s*(\\d{1,3})")
                .find(unescaped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..90 }

            var title = ""
            var artist = ""
            var coverUrl: String? = OG_IMAGE_REGEX.find(html)?.let { m ->
                absUrl(m.groupValues[1].ifBlank { m.groupValues[2] })
            }

            for (ldMatch in LD_JSON_REGEX.findAll(html)) {
                val ldObj = runCatching { json.parseToJsonElement(ldMatch.groupValues[1].trim()).jsonObject }.getOrNull()
                    ?: continue
                val ldType = strField(ldObj, "@type")
                if (ldType.contains("Album", ignoreCase = true) || ldType.contains("CreativeWork", ignoreCase = true) || ldType.contains("Music", ignoreCase = true)) {
                    if (title.isBlank()) title = strField(ldObj, "name", "headline")
                    if (artist.isBlank()) artist = extractArtistString(ldObj["byArtist"] ?: ldObj["author"])
                    if (coverUrl == null) coverUrl = absUrl(strField(ldObj, "image"))
                    if (totalScore == null) {
                        val agg = ldObj["aggregateRating"] as? JsonObject
                        if (agg != null) totalScore = intField(agg, "ratingValue")
                    }
                }
            }

            val ogTitle = OG_TITLE_REGEX.find(html)?.let { m ->
                m.groupValues[1].ifBlank { m.groupValues[2] }.trim()
            }?.takeIf { it.isNotBlank() }
            val pageTitleTag = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if ((pageTitleTag.contains("404") || pageTitleTag.contains("не найден", ignoreCase = true)) && totalScore == null) {
                return null
            }

            val rawHeading = ogTitle ?: pageTitleTag
            if (title.isBlank() && rawHeading.isNotBlank()) {
                val cleanHeading = rawHeading.substringBefore('|').substringBefore("— Риса").trim()
                val dashParts = cleanHeading.split(" — ", " - ", " – ", limit = 2)
                if (dashParts.size == 2) {
                    if (artist.isBlank()) artist = dashParts[0].trim()
                    title = dashParts[1].trim()
                } else {
                    title = cleanHeading
                }
            }

            val finalTitle = title.ifBlank { fallbackTitle }.trim()
            val finalArtist = artist.ifBlank { fallbackArtist }.trim()
            if (finalTitle.isBlank()) return null

            val criteriaDefs = listOf(
                "Рифмы / образы" to listOf("rhymes", "rhymesImages"),
                "Структура / ритмика" to listOf("structure", "rhythm"),
                "Реализация стиля" to listOf("realization", "style"),
                "Индивидуальность / харизма" to listOf("charisma", "individuality"),
                "Атмосфера / вайб" to listOf("atmosphere", "vibe"),
            )
            val criteria = criteriaDefs.mapNotNull { (label, keys) ->
                val pat = keys.joinToString("|")
                val sc = Regex("\"(?:$pat)\"\\s*:\\s*(\\d{1,2})").find(unescaped)?.groupValues?.getOrNull(1)?.toIntOrNull()
                sc?.takeIf { it in 1..10 }?.let { RztCriterion(label, it, 10) }
            }

            val isExplicitReleasePage = pageUrl.contains("/release/", ignoreCase = true) && !html.contains("Страница не найдена", ignoreCase = true)
            if (totalScore == null && flomasterScore == null && communityScore == null && criteria.isEmpty() && !isExplicitReleasePage) {
                return null
            }

            return RztReleaseInfo(
                title = finalTitle,
                artist = finalArtist,
                coverUrl = coverUrl,
                url = pageUrl,
                totalScore = totalScore,
                flomasterScore = flomasterScore,
                communityScore = communityScore,
                criteria = criteria,
                reviews = emptyList(),
            )
        }

        fun extractNextDataJson(html: String): JsonObject? {
            val match = NEXT_DATA_REGEX.find(html) ?: return null
            val raw = match.groupValues.getOrNull(1)?.trim() ?: return null
            return runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        }

        fun parseBackendResponse(body: String, fallbackSearchUrl: String): RztLookupState {
            val dto = runCatching { json.decodeFromString<RztBackendLookupResponseDto>(body) }.getOrNull()
                ?: return RztLookupState.Unavailable(fallbackSearchUrl)
            val resolvedUrl = dto.searchUrl.ifBlank { fallbackSearchUrl }
            return when (dto.status.lowercase()) {
                "found" -> {
                    val rel = dto.release ?: return RztLookupState.NotFound(resolvedUrl)
                    val matchType = if (dto.matchType.equals("album", ignoreCase = true)) RztMatchType.ALBUM else RztMatchType.TRACK
                    RztLookupState.Found(
                        release = RztReleaseInfo(
                            id = rel.id,
                            title = rel.title,
                            artist = rel.artist,
                            coverUrl = rel.coverUrl,
                            url = rel.url,
                            totalScore = rel.totalScore,
                            flomasterScore = rel.flomasterScore,
                            communityScore = rel.communityScore,
                            criteria = rel.criteria.map { RztCriterion(it.name, it.score, it.maxScore) },
                            reviews = rel.reviews.map { RztReview(it.author, it.score, it.date, it.text) },
                        ),
                        matchType = matchType,
                    )
                }
                "captcha_required" -> RztLookupState.CaptchaRequired(resolvedUrl)
                "error" -> RztLookupState.Unavailable(resolvedUrl)
                else -> RztLookupState.NotFound(resolvedUrl)
            }
        }

        private fun findCandidateUrlFromSearchJson(root: JsonObject, artist: String, targetTitle: String): String? {
            val props = (root["props"] as? JsonObject)?.get("pageProps") as? JsonObject ?: return null
            val list = (props["results"] ?: props["releases"] ?: props["items"]) as? JsonArray ?: return null
            val normArtist = normalizeQuery(artist)
            val normTitle = normalizeQuery(targetTitle)
            var bestScore = -1
            var bestUrl: String? = null
            for (el in list) {
                val obj = el as? JsonObject ?: continue
                val itTitle = normalizeQuery(strField(obj, "title", "name"))
                if (itTitle.isBlank()) continue
                var score = 0
                if (itTitle == normTitle) score += 10
                else if (normTitle.isNotBlank() && (itTitle.contains(normTitle) || normTitle.contains(itTitle))) score += 5
                val itArtist = normalizeQuery(strField(obj, "artist", "artists"))
                if (normArtist.isNotBlank() && (itArtist.contains(normArtist) || normArtist.contains(itArtist))) score += 4
                if (score > bestScore && score >= 5) {
                    val url = absUrl(strField(obj, "url")) ?: strField(obj, "slug").takeIf { it.isNotBlank() }?.let { "$RZT_BASE_URL/release/$it" }
                    if (url != null) {
                        bestScore = score
                        bestUrl = url
                    }
                }
            }
            return bestUrl
        }

        fun parseReleaseFromJson(root: JsonObject, fallbackUrl: String): RztReleaseInfo? {
            val props = (root["props"] as? JsonObject)?.get("pageProps") as? JsonObject ?: return null
            val node = (props["release"] ?: props["post"] ?: props["item"] ?: props) as? JsonObject ?: return null
            val title = strField(node, "title", "name")
            if (title.isBlank()) return null
            val artist = extractArtistString(node["artist"] ?: node["artists"] ?: node["author"])
            val url = absUrl(strField(node, "url"))
                ?: strField(node, "slug").takeIf { it.isNotBlank() }?.let { "$RZT_BASE_URL/release/$it" }
                ?: fallbackUrl
            val criteria = extractCriteria(node)
            val reviews = extractReviews(props).ifEmpty { extractReviews(node) }
            return RztReleaseInfo(
                id = strField(node, "id").takeIf { it.isNotBlank() },
                title = title,
                artist = artist,
                coverUrl = absUrl(strField(node, "cover", "coverUrl", "image")),
                url = url,
                totalScore = intField(node, "totalScore", "score", "rating"),
                flomasterScore = intField(node, "flomasterScore", "authorScore"),
                communityScore = intField(node, "communityScore", "usersScore"),
                criteria = criteria,
                reviews = reviews,
            )
        }

        private fun extractCriteria(node: JsonObject): List<RztCriterion> {
            val arr = (node["criteria"] ?: node["grades"]) as? JsonArray
            if (arr != null) {
                val parsed = arr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val name = strField(o, "name", "title")
                    val sc = intField(o, "score", "value") ?: return@mapNotNull null
                    val maxSc = intField(o, "max_score", "maxScore", "max") ?: 10
                    if (name.isBlank()) null else RztCriterion(name, sc, maxSc)
                }
                if (parsed.isNotEmpty()) return parsed
            }
            val src = (node["scores"] as? JsonObject) ?: node
            val defs = listOf(
                "Рифмы / образы" to listOf("rhymes", "rhymesImages", "рифмы"),
                "Структура / ритмика" to listOf("structure", "rhythm", "структура"),
                "Реализация стиля" to listOf("realization", "style", "реализация"),
                "Индивидуальность / харизма" to listOf("charisma", "individuality", "индивидуальность"),
                "Атмосфера / вайб" to listOf("atmosphere", "vibe", "атмосфера"),
            )
            return defs.mapNotNull { (label, keys) ->
                val sc = intField(src, *keys.toTypedArray()) ?: return@mapNotNull null
                RztCriterion(label, sc, 10)
            }
        }

        private fun extractReviews(node: JsonObject): List<RztReview> {
            val arr = (node["reviews"] ?: node["comments"]) as? JsonArray ?: return emptyList()
            return arr.take(25).mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val text = strField(o, "text", "body", "content")
                if (text.isBlank()) return@mapNotNull null
                val authorObj = o["author"]
                val author = when (authorObj) {
                    is JsonObject -> strField(authorObj, "name", "username").ifBlank { "Слушатель" }
                    is JsonPrimitive -> authorObj.contentOrNull.orEmpty().ifBlank { "Слушатель" }
                    else -> strField(o, "authorName").ifBlank { "Слушатель" }
                }
                RztReview(
                    author = author,
                    score = intField(o, "score", "totalScore", "rating"),
                    date = strField(o, "createdAt", "date").takeIf { it.isNotBlank() },
                    text = text.take(1500),
                )
            }
        }

        private fun extractArtistString(el: JsonElement?): String = when (el) {
            is JsonPrimitive -> el.contentOrNull.orEmpty().trim()
            is JsonObject -> strField(el, "name")
            is JsonArray -> el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.trim()
                    is JsonObject -> strField(item, "name").takeIf { it.isNotBlank() }
                    else -> null
                }
            }.joinToString(", ")
            else -> ""
        }

        private fun absUrl(raw: String): String? {
            val s = raw.trim()
            if (s.isBlank()) return null
            return if (s.startsWith("http://") || s.startsWith("https://")) s else "$RZT_BASE_URL/${s.trimStart('/')}"
        }

        private fun strField(obj: JsonObject, vararg keys: String): String {
            for (k in keys) {
                val p = obj[k] as? JsonPrimitive ?: continue
                val c = p.contentOrNull?.trim()
                if (!c.isNullOrBlank()) return c
            }
            return ""
        }

        private fun intField(obj: JsonObject, vararg keys: String): Int? {
            for (k in keys) {
                val p = obj[k] as? JsonPrimitive ?: continue
                p.intOrNull?.let { return it }
                p.doubleOrNull?.let { return it.roundToInt() }
            }
            return null
        }
    }
}
