package com.platter.music.data.api

import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import java.net.URLEncoder
import java.security.MessageDigest
import com.platter.music.platform.AppConfig
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

data class YnisonPlayableRef(
    val id: String,
    val albumId: String? = null,
    val title: String? = null,
    val coverUri: String? = null,
)

data class YnisonRemoteState(
    val activeDeviceId: String?,
    val statusDeviceId: String?,
    val paused: Boolean,
    val progressMs: Long,
    val durationMs: Long,
    val currentPlayableIndex: Int,
    val entityId: String?,
    val entityType: String?,
    val playableList: List<YnisonPlayableRef>,
    val statusTimestampMs: Long = 0L,
    val queueTimestampMs: Long = 0L,
    val activeDeviceTitle: String? = null,
    val activeDeviceType: String? = null,
    val statusDeviceTitle: String? = null,
    val statusDeviceType: String? = null,
)

sealed class YnisonParsedFrame {
    data class State(val state: YnisonRemoteState) : YnisonParsedFrame()
    data class ServerError(
        val message: String,
        val terminal: Boolean,
        val backoffMs: Long = 5_000L,
    ) : YnisonParsedFrame()
    data object Ignored : YnisonParsedFrame()
}

/**
 * Lightweight bidirectional Yandex Music Ynison (Connect) WebSocket client built on OkHttp.
 */
class YnisonSyncClient(
    private val httpClient: OkHttpClient,
    private val tokenProvider: () -> String?,
    private val deviceIdProvider: (() -> String)? = null,
    private val deviceTitleProvider: (() -> String)? = null,
    private val deviceTypeProvider: (() -> String)? = null,
) {
    private val wsHttpClient: OkHttpClient = httpClient.newBuilder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val publishScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var syncJob: Job? = null

    @Volatile
    private var intentionalStop = true

    @Volatile
    private var activeStateSocket: WebSocket? = null

    @Volatile
    private var onConnectedCallback: (() -> Unit)? = null

    @Volatile
    private var onRemoteStateCallback: ((YnisonRemoteState) -> Unit)? = null

    private val versionSeq = AtomicLong(1L)

    fun currentDeviceId(): String? = tokenProvider()
        ?.takeIf { it.isNotBlank() }
        ?.let { token ->
            deviceIdProvider?.invoke()?.trim()?.takeIf { it.isNotBlank() } ?: deriveDeviceId(token)
        }

    private fun currentDeviceTitle(): String =
        deviceTitleProvider?.invoke()?.trim()?.takeIf { it.isNotBlank() } ?: APP_NAME

    private fun currentDeviceType(): String =
        deviceTypeProvider?.invoke()?.trim()?.takeIf { it.isNotBlank() } ?: "ANDROID"

    fun start(
        onConnected: (() -> Unit)? = null,
        onRemoteState: (YnisonRemoteState) -> Unit,
    ) {
        onConnectedCallback = onConnected
        onRemoteStateCallback = onRemoteState
        intentionalStop = false
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            runSyncLoop()
        }
    }

    fun stop() {
        intentionalStop = true
        syncJob?.cancel()
        syncJob = null
        publishScope.coroutineContext.cancelChildren()
        activeStateSocket?.close(1000, "logout")
        activeStateSocket = null
        onConnectedCallback = null
        onRemoteStateCallback = null
    }

    fun publishFullState(
        crate: Crate?,
        queue: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        durationMs: Long,
        paused: Boolean,
        repeatMode: RepeatMode,
        isCurrentlyActive: Boolean = !paused,
    ) {
        val devId = currentDeviceId() ?: return
        if (activeStateSocket == null) return
        val versionNumber = System.currentTimeMillis() * 1000L + (versionSeq.incrementAndGet() % 1000L)
        val deviceTitle = currentDeviceTitle()
        val deviceType = currentDeviceType()
        publishScope.launch {
            val socket = activeStateSocket ?: return@launch
            val jsonPayload = buildFullStatePayloadJson(
                deviceId = devId,
                crate = crate,
                queue = queue,
                currentIndex = currentIndex,
                positionMs = positionMs,
                durationMs = durationMs,
                paused = paused,
                repeatMode = repeatMode,
                versionNumber = versionNumber,
                isCurrentlyActive = isCurrentlyActive,
                deviceTitle = deviceTitle,
                deviceType = deviceType,
            )
            runCatching { socket.send(jsonPayload) }
        }
    }

    fun publishPlayingStatus(
        positionMs: Long,
        durationMs: Long,
        paused: Boolean,
    ) {
        val devId = currentDeviceId() ?: return
        if (activeStateSocket == null) return
        val nowMs = System.currentTimeMillis()
        val versionNumber = nowMs * 1000L + (versionSeq.incrementAndGet() % 1000L)
        publishScope.launch {
            val socket = activeStateSocket ?: return@launch
            val req = YnisonPutStateRequest(
                updatePlayingStatus = YnisonUpdatePlayingStatus(
                    playingStatus = YnisonPlayingStatus(
                        progressMs = positionMs.coerceAtLeast(0L),
                        durationMs = durationMs.coerceAtLeast(0L),
                        paused = paused,
                        playbackSpeed = 1.0,
                        version = YnisonUpdateVersion(
                            deviceId = devId,
                            version = versionNumber,
                            timestampMs = nowMs,
                        ),
                    ),
                ),
                playerActionTimestampMs = nowMs,
                rid = UUID.randomUUID().toString(),
                activityInterceptionType = if (!paused) "INTERCEPT_EAGER" else "DO_NOT_INTERCEPT_BY_DEFAULT",
            )
            runCatching { socket.send(wireJson.encodeToString(req)) }
        }
    }

    private suspend fun runSyncLoop() {
        val backoffSteps = longArrayOf(1_000L, 5_000L, 15_000L, 30_000L)
        var attempt = 0
        while (scope.isActive && !intentionalStop) {
            val token = tokenProvider()?.takeIf { it.isNotBlank() }
            if (token == null) {
                delay(2_000L)
                continue
            }
            val deviceId = currentDeviceId() ?: deriveDeviceId(token)
            val outcome = runCatching { connectSession(token, deviceId) }
            val err = outcome.exceptionOrNull()
            if (err is kotlinx.coroutines.CancellationException) throw err
            val result = outcome.getOrElse { SessionOutcome.Reconnect(backoffSteps[attempt.coerceAtMost(backoffSteps.lastIndex)]) }
            when (result) {
                SessionOutcome.Stop -> break
                is SessionOutcome.Reconnect -> {
                    val baseWait = result.delayMs ?: backoffSteps[attempt.coerceAtMost(backoffSteps.lastIndex)]
                    if (result.resetBackoff) attempt = 0 else attempt = (attempt + 1).coerceAtMost(backoffSteps.lastIndex)
                    delay(baseWait + Random.nextLong(0L, 450L))
                }
            }
        }
    }

    private suspend fun connectSession(token: String, deviceId: String): SessionOutcome {
        val redirect = fetchRedirect(token, deviceId) ?: return SessionOutcome.Reconnect(delayMs = null)
        val closedChannel = Channel<SessionOutcome>(capacity = 4)

        val stateReq = Request.Builder()
            .url("wss://${redirect.host}/ynison_state.YnisonStateService/PutYnisonState")
            .header("Origin", YNISON_ORIGIN)
            .header("Authorization", "OAuth $token")
            .header(
                "Sec-WebSocket-Protocol",
                buildHandshakeProtocolHeader(
                    deviceId = deviceId,
                    redirectTicket = redirect.ticket,
                    sessionId = redirect.sessionId,
                    deviceTitle = currentDeviceTitle(),
                ),
            )
            .build()

        var openedAtNano = 0L
        fun hasStableSession(): Boolean =
            openedAtNano > 0L && (System.nanoTime() - openedAtNano) >= 20_000_000_000L
        val ws = wsHttpClient.newWebSocket(
            stateReq,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (intentionalStop) {
                        webSocket.close(1000, "cancelled")
                        closedChannel.trySend(SessionOutcome.Stop)
                        return
                    }
                    openedAtNano = System.nanoTime()
                    activeStateSocket = webSocket
                    val initJson = buildFullStatePayloadJson(
                        deviceId = deviceId,
                        crate = null,
                        queue = emptyList(),
                        currentIndex = -1,
                        positionMs = 0L,
                        durationMs = 0L,
                        paused = true,
                        repeatMode = RepeatMode.OFF,
                        versionNumber = 0L,
                        versionTimestampMs = 0L,
                        isCurrentlyActive = false,
                        deviceTitle = currentDeviceTitle(),
                        deviceType = currentDeviceType(),
                    )
                    webSocket.send(initJson)
                    onConnectedCallback?.invoke()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (activeStateSocket !== webSocket || intentionalStop) return
                    when (val parsed = parseIncomingStateFrame(text)) {
                        is YnisonParsedFrame.State -> {
                            onRemoteStateCallback?.invoke(parsed.state)
                        }
                        is YnisonParsedFrame.ServerError -> {
                            if (parsed.terminal) {
                                closedChannel.trySend(SessionOutcome.Stop)
                            } else {
                                closedChannel.trySend(SessionOutcome.Reconnect(parsed.backoffMs, resetBackoff = hasStableSession()))
                            }
                            webSocket.close(1000, null)
                        }
                        YnisonParsedFrame.Ignored -> Unit
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val code = response?.code ?: 0
                    if (code == 401 || code == 403) {
                        closedChannel.trySend(SessionOutcome.Stop)
                    } else {
                        closedChannel.trySend(SessionOutcome.Reconnect(delayMs = null, resetBackoff = hasStableSession()))
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    closedChannel.trySend(SessionOutcome.Reconnect(delayMs = null, resetBackoff = hasStableSession()))
                }
            },
        )

        return try {
            closedChannel.receive()
        } finally {
            if (activeStateSocket === ws) activeStateSocket = null
            ws.cancel()
        }
    }

    private suspend fun fetchRedirect(token: String, deviceId: String): RedirectInfo? {
        val deferred = CompletableDeferred<RedirectInfo?>()
        val req = Request.Builder()
            .url("wss://ynison.music.yandex.ru/redirector.YnisonRedirectService/GetRedirectToYnison")
            .header("Origin", YNISON_ORIGIN)
            .header("Authorization", "OAuth $token")
            .header(
                "Sec-WebSocket-Protocol",
                buildHandshakeProtocolHeader(deviceId = deviceId, deviceTitle = currentDeviceTitle()),
            )
            .build()

        val ws = wsHttpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    deferred.complete(parseRedirectFrame(text))
                    webSocket.close(1000, null)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    deferred.complete(null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    deferred.complete(null)
                }
            },
        )

        return try {
            withTimeout(12_000L) { deferred.await() }
        } catch (_: Throwable) {
            null
        } finally {
            ws.cancel()
        }
    }

    private data class RedirectInfo(
        val host: String,
        val ticket: String,
        val sessionId: String,
    )

    private sealed class SessionOutcome {
        data object Stop : SessionOutcome()
        data class Reconnect(val delayMs: Long?, val resetBackoff: Boolean = false) : SessionOutcome()
    }

    private fun parseRedirectFrame(text: String): RedirectInfo? = runCatching {
        val root = wireJson.parseToJsonElement(text).jsonObject
        if (root["error"] is JsonObject) return null
        val host = root["host"]?.jsonPrimitive?.contentOrNull?.takeIf {
            it.isNotBlank() && YNISON_HOST_REGEX.matches(it)
        } ?: return null
        val ticket = root["redirect_ticket"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val sid = root["session_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        RedirectInfo(host = host, ticket = ticket, sessionId = sid)
    }.getOrNull()

    companion object {
        private const val YNISON_ORIGIN = "https://music.yandex.ru"
        private const val APP_NAME = "Platter"
        private val YNISON_HOST_REGEX = Regex("""^[a-zA-Z0-9.-]+\.yandex\.(ru|net)(:\d+)?$""")

        private val wireJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

        fun deriveDeviceId(seed: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest("platter-ynison:$seed".toByteArray(Charsets.UTF_8))
            return digest.take(6).joinToString("") { "%02x".format(it) }
        }

        fun buildHandshakeProtocolHeader(
            deviceId: String,
            redirectTicket: String? = null,
            sessionId: String? = null,
            deviceTitle: String = APP_NAME,
        ): String {
            val innerInfo = wireJson.encodeToString(
                mapOf(
                    "app_name" to deviceTitle,
                    "type" to "2",
                ),
            )
            val meta = linkedMapOf(
                "Ynison-Device-Id" to deviceId,
                "Ynison-Device-Info" to innerInfo,
            )
            if (!redirectTicket.isNullOrBlank()) {
                meta["Ynison-Redirect-Ticket"] = redirectTicket
            }
            if (!sessionId.isNullOrBlank()) {
                meta["Ynison-Session-Id"] = sessionId
            }
            val metaJson = wireJson.encodeToString(meta)
            val quoted = URLEncoder.encode(metaJson, "UTF-8")
                .replace("+", "%20")
                .replace("%2F", "/")
            return "Bearer, v2, $quoted"
        }

        fun buildFullStatePayloadJson(
            deviceId: String,
            crate: Crate?,
            queue: List<Track>,
            currentIndex: Int,
            positionMs: Long,
            durationMs: Long,
            paused: Boolean,
            repeatMode: RepeatMode,
            versionNumber: Long = Random.nextLong(1_000_000L, 9_999_999_999_999L),
            versionTimestampMs: Long = System.currentTimeMillis(),
            isCurrentlyActive: Boolean = !paused,
            deviceTitle: String = APP_NAME,
            deviceType: String = "ANDROID",
        ): String {
            val nowMs = versionTimestampMs
            val (rawNonLocalTracks, windowedIdx) = com.platter.music.playback.RoomSyncRules.windowRoomQueue(
                queue,
                currentIndex,
                maxSize = 100,
            )
            val nonLocalTracks = rawNonLocalTracks.filterNot { it.id.startsWith("up_") }
            val resolvedIndex = if (nonLocalTracks.isEmpty()) -1 else {
                val targetId = rawNonLocalTracks.getOrNull(windowedIdx)?.id
                nonLocalTracks.indexOfFirst { it.id == targetId }.takeIf { it >= 0 } ?: 0
            }
            val (entityType, entityId) = when (crate?.type) {
                CrateType.ALBUM -> "ALBUM" to (crate.ownerUid?.toString() ?: "")
                CrateType.ARTIST -> "ARTIST" to (crate.ownerUid?.toString() ?: "")
                CrateType.MY_WAVE, CrateType.CUSTOM_WAVE -> "RADIO" to (crate.seeds.firstOrNull() ?: "user:onyourwave")
                CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST -> {
                    val eid = if (crate.ownerUid != null && crate.kind != null) "${crate.ownerUid}:${crate.kind}" else ""
                    "PLAYLIST" to eid
                }
                else -> "VARIOUS" to ""
            }
            val repeatWire = when (repeatMode) {
                RepeatMode.OFF -> "NONE"
                RepeatMode.ONE -> "ONE"
                RepeatMode.ALL -> "ALL"
            }
            val fromStr = when (crate?.type) {
                CrateType.MY_WAVE, CrateType.CUSTOM_WAVE -> "radio-mobile-user-onyourwave"
                CrateType.ALBUM -> "mobile-album"
                CrateType.SEARCH -> "mobile-search"
                CrateType.HISTORY -> "mobile-history"
                else -> "mobile-playlist"
            }
            val version = YnisonUpdateVersion(
                deviceId = deviceId,
                version = versionNumber,
                timestampMs = nowMs,
            )
            val playables = nonLocalTracks.map { t ->
                YnisonPlayableWire(
                    playableId = t.id,
                    albumIdOptional = t.albumId?.takeIf { it.isNotBlank() },
                    playableType = "TRACK",
                    from = fromStr,
                    title = t.title,
                    coverUrlOptional = t.coverUri,
                )
            }
            val request = YnisonPutStateRequest(
                updateFullState = YnisonUpdateFullState(
                    playerState = YnisonPlayerStateWire(
                        playerQueue = YnisonPlayerQueueWire(
                            entityId = entityId,
                            entityType = entityType,
                            currentPlayableIndex = resolvedIndex,
                            playableList = playables,
                            options = YnisonPlayerOptionsWire(repeatMode = repeatWire),
                            version = version,
                            fromOptional = fromStr,
                        ),
                        status = YnisonPlayingStatus(
                            progressMs = positionMs.coerceAtLeast(0L),
                            durationMs = durationMs.coerceAtLeast(0L),
                            paused = paused,
                            playbackSpeed = 1.0,
                            version = version,
                        ),
                    ),
                    isCurrentlyActive = isCurrentlyActive,
                    device = YnisonUpdateDevice(
                        capabilities = YnisonDeviceCapabilities(
                            canBePlayer = true,
                            canBeRemoteController = true,
                            volumeGranularity = 16,
                        ),
                        info = YnisonDeviceInfo(
                            deviceId = deviceId,
                            type = deviceType,
                            title = deviceTitle,
                            appName = APP_NAME,
                            appVersion = AppConfig.APP_VERSION_NAME,
                        ),
                        volume = 1.0,
                        volumeInfo = YnisonDeviceVolume(volume = 1.0),
                    ),
                ),
                playerActionTimestampMs = if (isCurrentlyActive) nowMs else 0L,
                rid = UUID.randomUUID().toString(),
                activityInterceptionType = if (isCurrentlyActive) "INTERCEPT_EAGER" else "DO_NOT_INTERCEPT_BY_DEFAULT",
            )
            return wireJson.encodeToString(request)
        }

        fun parseIncomingStateFrame(text: String): YnisonParsedFrame = runCatching {
            val root = wireJson.parseToJsonElement(text) as? JsonObject ?: return YnisonParsedFrame.Ignored
            val errObj = root["error"] as? JsonObject
            if (errObj != null) {
                val grpcCode = errObj["grpc_code"]?.jsonPrimitive?.intOrNull
                val httpCode = errObj["http_code"]?.jsonPrimitive?.intOrNull
                val details = (errObj["details"] as? JsonObject) ?: (errObj["extra_headers"] as? JsonObject)
                val errCode = details?.get("ynison-error-code")?.jsonPrimitive?.contentOrNull
                val goAway = details?.get("ynison-go-away-for-seconds")?.jsonPrimitive?.intOrNull
                val msg = errObj["message"]?.jsonPrimitive?.contentOrNull ?: "Ynison error"
                val terminal = grpcCode in listOf(7, 16) || httpCode in listOf(401, 403) || errCode == "400090001"
                val backoffMs = if (!terminal && (goAway ?: 0) > 0) {
                    (goAway!!.toLong() * 1000L).coerceIn(5_000L, 120_000L)
                } else {
                    5_000L
                }
                return YnisonParsedFrame.ServerError(
                    message = msg,
                    terminal = terminal,
                    backoffMs = backoffMs,
                )
            }

            val psObj = root["player_state"] as? JsonObject ?: return YnisonParsedFrame.Ignored
            val statusObj = psObj["status"] as? JsonObject
            val queueObj = psObj["player_queue"] as? JsonObject ?: return YnisonParsedFrame.Ignored
            val playableArray = queueObj["playable_list"] as? JsonArray ?: JsonArray(emptyList())

            val playables = playableArray.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val pid = (obj["playable_id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val alb = (obj["album_id_optional"] as? JsonPrimitive)?.contentOrNull
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull
                val cover = (obj["cover_url_optional"] as? JsonPrimitive)?.contentOrNull
                YnisonPlayableRef(id = pid, albumId = alb, title = title, coverUri = cover)
            }

            val statusVersionObj = statusObj?.get("version") as? JsonObject
            val queueVersionObj = queueObj["version"] as? JsonObject
            val statusDeviceId = (statusVersionObj?.get("device_id") as? JsonPrimitive)?.contentOrNull
            val statusTs = (statusVersionObj?.get("timestamp_ms") as? JsonPrimitive)?.longOrNull ?: 0L
            val queueTs = (queueVersionObj?.get("timestamp_ms") as? JsonPrimitive)?.longOrNull ?: 0L
            val activeDeviceId = (root["active_device_id_optional"] as? JsonPrimitive)?.contentOrNull
            val paused = (statusObj?.get("paused") as? JsonPrimitive)?.booleanOrNull ?: true
            val progressMs = (statusObj?.get("progress_ms") as? JsonPrimitive)?.longOrNull ?: 0L
            val durationMs = (statusObj?.get("duration_ms") as? JsonPrimitive)?.longOrNull ?: 0L
            val currentIdx = (queueObj["current_playable_index"] as? JsonPrimitive)?.intOrNull ?: -1
            val entityId = (queueObj["entity_id"] as? JsonPrimitive)?.contentOrNull
            val entityType = (queueObj["entity_type"] as? JsonPrimitive)?.contentOrNull
            val deviceInfoById = (root["devices"] as? JsonArray)
                ?.mapNotNull { devElem ->
                    val devObj = devElem as? JsonObject ?: return@mapNotNull null
                    val infoObj = (devObj["info"] as? JsonObject) ?: devObj
                    val id = ((infoObj["device_id"] as? JsonPrimitive) ?: (devObj["device_id"] as? JsonPrimitive))
                        ?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val title = (infoObj["title"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val type = (infoObj["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    id to (title to type)
                }
                ?.toMap()
                .orEmpty()
            val activeInfo = activeDeviceId?.let { deviceInfoById[it] }
            val statusInfo = statusDeviceId?.let { deviceInfoById[it] }

            YnisonParsedFrame.State(
                YnisonRemoteState(
                    activeDeviceId = activeDeviceId,
                    statusDeviceId = statusDeviceId,
                    paused = paused,
                    progressMs = progressMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    currentPlayableIndex = currentIdx,
                    entityId = entityId,
                    entityType = entityType,
                    playableList = playables,
                    statusTimestampMs = statusTs,
                    queueTimestampMs = queueTs,
                    activeDeviceTitle = activeInfo?.first,
                    activeDeviceType = activeInfo?.second,
                    statusDeviceTitle = statusInfo?.first,
                    statusDeviceType = statusInfo?.second,
                ),
            )
        }.getOrDefault(YnisonParsedFrame.Ignored)
    }
}

@Serializable
private data class YnisonPutStateRequest(
    @SerialName("update_full_state") val updateFullState: YnisonUpdateFullState? = null,
    @SerialName("update_playing_status") val updatePlayingStatus: YnisonUpdatePlayingStatus? = null,
    @SerialName("player_action_timestamp_ms") val playerActionTimestampMs: Long = 0L,
    val rid: String = "",
    @SerialName("activity_interception_type") val activityInterceptionType: String = "DO_NOT_INTERCEPT_BY_DEFAULT",
)

@Serializable
private data class YnisonUpdatePlayingStatus(
    @SerialName("playing_status") val playingStatus: YnisonPlayingStatus,
)

@Serializable
private data class YnisonUpdateFullState(
    @SerialName("player_state") val playerState: YnisonPlayerStateWire,
    @SerialName("is_currently_active") val isCurrentlyActive: Boolean,
    val device: YnisonUpdateDevice,
)

@Serializable
private data class YnisonPlayerStateWire(
    @SerialName("player_queue") val playerQueue: YnisonPlayerQueueWire,
    val status: YnisonPlayingStatus,
)

@Serializable
private data class YnisonPlayerQueueWire(
    @SerialName("entity_id") val entityId: String = "",
    @SerialName("entity_type") val entityType: String = "VARIOUS",
    @SerialName("current_playable_index") val currentPlayableIndex: Int = -1,
    @SerialName("playable_list") val playableList: List<YnisonPlayableWire> = emptyList(),
    val options: YnisonPlayerOptionsWire = YnisonPlayerOptionsWire(),
    val version: YnisonUpdateVersion,
    @SerialName("from_optional") val fromOptional: String = "",
)

@Serializable
private data class YnisonPlayerOptionsWire(
    @SerialName("repeat_mode") val repeatMode: String = "NONE",
)

@Serializable
private data class YnisonPlayableWire(
    @SerialName("playable_id") val playableId: String,
    @SerialName("album_id_optional") val albumIdOptional: String? = null,
    @SerialName("playable_type") val playableType: String = "TRACK",
    val from: String = "mobile-home",
    val title: String = "",
    @SerialName("cover_url_optional") val coverUrlOptional: String? = null,
)

@Serializable
private data class YnisonPlayingStatus(
    @SerialName("progress_ms") val progressMs: Long = 0L,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val paused: Boolean = true,
    @SerialName("playback_speed") val playbackSpeed: Double = 1.0,
    val version: YnisonUpdateVersion,
)

@Serializable
private data class YnisonUpdateVersion(
    @SerialName("device_id") val deviceId: String,
    val version: Long,
    @SerialName("timestamp_ms") val timestampMs: Long,
)

@Serializable
private data class YnisonUpdateDevice(
    val capabilities: YnisonDeviceCapabilities,
    val info: YnisonDeviceInfo,
    val volume: Double = 1.0,
    @SerialName("volume_info") val volumeInfo: YnisonDeviceVolume = YnisonDeviceVolume(),
)

@Serializable
private data class YnisonDeviceCapabilities(
    @SerialName("can_be_player") val canBePlayer: Boolean = true,
    @SerialName("can_be_remote_controller") val canBeRemoteController: Boolean = true,
    @SerialName("volume_granularity") val volumeGranularity: Int = 16,
)

@Serializable
private data class YnisonDeviceInfo(
    @SerialName("device_id") val deviceId: String,
    val type: String = "ANDROID",
    val title: String = "Platter",
    @SerialName("app_name") val appName: String = "Platter",
    @SerialName("app_version") val appVersion: String = AppConfig.APP_VERSION_NAME,
)

@Serializable
private data class YnisonDeviceVolume(
    val volume: Double = 1.0,
)
