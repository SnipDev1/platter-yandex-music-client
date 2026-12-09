package com.platter.music.data.api

import com.platter.music.domain.model.Track
import com.platter.music.platform.AppConfig
import com.platter.music.platform.readPlatformRztCookies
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

class RztClient(
    httpClient: OkHttpClient? = null,
    private val jwtProvider: suspend (Boolean) -> String? = { null },
    private val statsBaseUrl: String = AppConfig.STATS_SERVER_URL,
    private val cookieReader: () -> String? = { readPlatformRztCookies() },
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

    suspend fun lookupTrack(
        track: Track,
        forceRefresh: Boolean = false,
    ): RztLookupState = withContext(Dispatchers.IO) {
        val searchUrl = buildSearchUrl(track.artists, track.title, track.albumTitle)
        if (track.id.startsWith("local_") || track.title.isBlank()) {
            return@withContext RztLookupState.NotFound(searchUrl)
        }
        val key = "${normalizeQuery(track.artists)}|${normalizeQuery(track.title)}|${normalizeQuery(track.albumTitle)}"
        if (forceRefresh) {
            cache.remove(key)
        } else {
            cache[key]?.let { return@withContext it }
        }

        val userCookie = cookieReader()?.takeIf { it.isNotBlank() }
        if (userCookie != null) {
            val direct = fetchDirectPublic(track.artists, track.title, track.albumTitle, cookie = userCookie)
            if (direct is RztLookupState.Found || direct is RztLookupState.NotFound || direct is RztLookupState.CaptchaRequired) {
                cache[key] = direct
                return@withContext direct
            }
        }

        val backendResult = fetchFromBackend(track, searchUrl)
        if (backendResult != null) {
            if (backendResult !is RztLookupState.Unavailable) {
                cache[key] = backendResult
            }
            return@withContext backendResult
        }

        val fallback = fetchDirectPublic(track.artists, track.title, track.albumTitle, cookie = null)
        if (fallback !is RztLookupState.Unavailable) {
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
        for ((matchType, targetTitle) in candidates) {
            val url = buildSearchUrl(artist, targetTitle, null)
            val req = Request.Builder()
                .url(url)
                .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                .apply { if (!cookie.isNullOrBlank()) header("Cookie", cookie) }
                .get()
                .build()
            val resp = runCatching { executeRequest(req) }.getOrNull() ?: return RztLookupState.Unavailable(baseSearchUrl)
            if (detectSmartCaptcha(resp.statusCode, resp.finalUrl, resp.captchaHeader, resp.body)) {
                return RztLookupState.CaptchaRequired(url)
            }
            if (resp.statusCode != 200) continue
            val nextJson = extractNextDataJson(resp.body) ?: continue
            val matchedUrl = findCandidateUrlFromSearchJson(nextJson, artist, targetTitle)
            if (matchedUrl != null) {
                val relReq = Request.Builder()
                    .url(matchedUrl)
                    .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                    .apply { if (!cookie.isNullOrBlank()) header("Cookie", cookie) }
                    .get()
                    .build()
                val relResp = runCatching { executeRequest(relReq) }.getOrNull()
                if (relResp != null) {
                    if (detectSmartCaptcha(relResp.statusCode, relResp.finalUrl, relResp.captchaHeader, relResp.body)) {
                        return RztLookupState.CaptchaRequired(matchedUrl)
                    }
                    if (relResp.statusCode == 200) {
                        val relJson = extractNextDataJson(relResp.body)
                        val info = relJson?.let { parseReleaseFromJson(it, matchedUrl) }
                        if (info != null) return RztLookupState.Found(info, matchType)
                    }
                }
            }
            val directInfo = parseReleaseFromJson(nextJson, url)
            if (directInfo != null) return RztLookupState.Found(directInfo, matchType)
        }
        return RztLookupState.NotFound(baseSearchUrl)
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

        fun normalizeQuery(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val noFeat = FEAT_REGEX.replace(raw, " ")
            val noPunct = NON_WORD_REGEX.replace(noFeat, " ")
            return SPACE_REGEX.replace(noPunct, " ").trim().lowercase()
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
            if (statusCode == 403 || statusCode == 429) return true
            if (finalUrl.contains("showcaptcha", ignoreCase = true)) return true
            if (captchaHeader.equals("captcha", ignoreCase = true)) return true
            val head = bodySnippet.take(4096).lowercase()
            return head.contains("/tmgrdfrend/showcaptcha") || head.contains("smartcaptcha")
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
