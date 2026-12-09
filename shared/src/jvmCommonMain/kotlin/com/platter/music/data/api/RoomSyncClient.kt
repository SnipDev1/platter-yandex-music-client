package com.platter.music.data.api

import com.platter.music.platform.AppConfig
import com.platter.music.domain.model.RepeatMode
import com.platter.music.playback.ClockSyncTracker
import com.platter.music.playback.ParticipantPermissionOverrides
import com.platter.music.playback.RoomConnectionState
import com.platter.music.playback.RoomParticipantUi
import com.platter.music.playback.RoomPermissions
import com.platter.music.playback.RoomPlaybackStatus
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

@Serializable
data class RoomPlaybackSnapshotWire(
    val crate: CloudPlaybackCrateDto? = null,
    val queue: List<CloudPlaybackTrackDto> = emptyList(),
    @SerialName("current_index") val currentIndex: Int = 0,
    @SerialName("repeat_mode") val repeatMode: String = RepeatMode.OFF.name,
    @SerialName("is_shuffle") val isShuffle: Boolean = false,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("is_playing") val isPlaying: Boolean = false,
)

@Serializable
data class RoomPermissionsWire(
    val enqueue: Boolean = false,
    val playback: Boolean = false,
    val skip: Boolean = false,
    @SerialName("edit_queue") val editQueue: Boolean = false,
    @SerialName("change_source") val changeSource: Boolean = false,
) {
    fun toDomain(): RoomPermissions = RoomPermissions(
        enqueue = enqueue,
        playback = playback,
        skip = skip,
        editQueue = editQueue,
        changeSource = changeSource,
    )

    companion object {
        fun fromDomain(perms: RoomPermissions): RoomPermissionsWire = RoomPermissionsWire(
            enqueue = perms.enqueue,
            playback = perms.playback,
            skip = perms.skip,
            editQueue = perms.editQueue,
            changeSource = perms.changeSource,
        )
    }
}

@Serializable
data class ParticipantPermissionOverridesWire(
    val enqueue: Boolean? = null,
    val playback: Boolean? = null,
    val skip: Boolean? = null,
    @SerialName("edit_queue") val editQueue: Boolean? = null,
    @SerialName("change_source") val changeSource: Boolean? = null,
) {
    fun toDomain(): ParticipantPermissionOverrides = ParticipantPermissionOverrides(
        enqueue = enqueue,
        playback = playback,
        skip = skip,
        editQueue = editQueue,
        changeSource = changeSource,
    )

    companion object {
        fun fromDomain(ov: ParticipantPermissionOverrides): ParticipantPermissionOverridesWire =
            ParticipantPermissionOverridesWire(
                enqueue = ov.enqueue,
                playback = ov.playback,
                skip = ov.skip,
                editQueue = ov.editQueue,
                changeSource = ov.changeSource,
            )
    }
}

@Serializable
data class RoomCreateWireRequest(
    @SerialName("device_id") val deviceId: String,
    val nickname: String = "",
    @SerialName("allow_guests_queue") val allowGuestsQueue: Boolean = false,
    @SerialName("guest_permissions") val guestPermissions: RoomPermissionsWire? = null,
    @SerialName("initial_playback") val initialPlayback: RoomPlaybackSnapshotWire? = null,
)

@Serializable
data class RoomCreateWireResponse(
    val code: String,
    @SerialName("share_url") val shareUrl: String,
    @SerialName("deep_link") val deepLink: String,
    @SerialName("host_device_id") val hostDeviceId: String,
    @SerialName("allow_guests_queue") val allowGuestsQueue: Boolean = false,
    @SerialName("guest_permissions") val guestPermissions: RoomPermissionsWire? = null,
) {
    fun resolvedGuestPermissions(): RoomPermissions =
        guestPermissions?.toDomain() ?: RoomPermissions(enqueue = allowGuestsQueue)
}

@Serializable
data class RoomInfoWireResponse(
    val exists: Boolean,
    val code: String,
    @SerialName("participant_count") val participantCount: Int = 0,
    @SerialName("host_nickname") val hostNickname: String = "",
    @SerialName("allow_guests_queue") val allowGuestsQueue: Boolean = false,
    @SerialName("guest_permissions") val guestPermissions: RoomPermissionsWire? = null,
    @SerialName("host_offline") val hostOffline: Boolean = false,
) {
    fun resolvedGuestPermissions(): RoomPermissions =
        guestPermissions?.toDomain() ?: RoomPermissions(enqueue = allowGuestsQueue)
}

@Serializable
data class RoomParticipantWire(
    @SerialName("device_id") val deviceId: String,
    val uid: Long,
    val nickname: String,
    @SerialName("is_host") val isHost: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = true,
    val overrides: ParticipantPermissionOverridesWire? = null,
    val permissions: RoomPermissionsWire? = null,
) {
    fun toUi(roomDefaults: RoomPermissions = RoomPermissions()): RoomParticipantUi {
        val domainOverrides = overrides?.toDomain() ?: ParticipantPermissionOverrides()
        val domainPermissions = when {
            isHost -> RoomPermissions.ALL
            permissions != null -> permissions.toDomain()
            else -> RoomPermissions(
                enqueue = domainOverrides.enqueue ?: roomDefaults.enqueue,
                playback = domainOverrides.playback ?: roomDefaults.playback,
                skip = domainOverrides.skip ?: roomDefaults.skip,
                editQueue = domainOverrides.editQueue ?: roomDefaults.editQueue,
                changeSource = domainOverrides.changeSource ?: roomDefaults.changeSource,
            )
        }
        return RoomParticipantUi(
            deviceId = deviceId,
            uid = uid,
            nickname = nickname,
            isHost = isHost,
            isOnline = isOnline,
            overrides = domainOverrides,
            permissions = domainPermissions,
        )
    }
}

@Serializable
data class RoomStateWireResponse(
    val type: String = "room_state",
    @SerialName("server_now_ms") val serverNowMs: Long = 0L,
    val code: String = "",
    val seq: Long = 0L,
    @SerialName("sync_seq") val syncSeq: Long = 0L,
    @SerialName("host_device_id") val hostDeviceId: String = "",
    @SerialName("allow_guests_queue") val allowGuestsQueue: Boolean = false,
    @SerialName("guest_permissions") val guestPermissions: RoomPermissionsWire? = null,
    @SerialName("host_offline") val hostOffline: Boolean = false,
    @SerialName("host_close_deadline_ms") val hostCloseDeadlineMs: Long? = null,
    val status: String = "IDLE",
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("anchor_position_ms") val anchorPositionMs: Long = 0L,
    @SerialName("anchor_server_ms") val anchorServerMs: Long = 0L,
    @SerialName("barrier_deadline_ms") val barrierDeadlineMs: Long? = null,
    val crate: CloudPlaybackCrateDto? = null,
    val queue: List<CloudPlaybackTrackDto> = emptyList(),
    @SerialName("current_index") val currentIndex: Int = 0,
    @SerialName("repeat_mode") val repeatMode: String = RepeatMode.OFF.name,
    @SerialName("is_shuffle") val isShuffle: Boolean = false,
    val participants: List<RoomParticipantWire> = emptyList(),
    val event: String? = null,
    @SerialName("event_actor") val eventActor: String? = null,
    @SerialName("event_actor_device_id") val eventActorDeviceId: String? = null,
    @SerialName("event_target_device_id") val eventTargetDeviceId: String? = null,
    @SerialName("event_detail") val eventDetail: String? = null,
) {
    fun resolvedGuestPermissions(): RoomPermissions =
        guestPermissions?.toDomain() ?: RoomPermissions(enqueue = allowGuestsQueue)

    fun playbackStatus(): RoomPlaybackStatus = when (status.uppercase()) {
        "PREPARING" -> RoomPlaybackStatus.PREPARING
        "PLAYING" -> RoomPlaybackStatus.PLAYING
        "PAUSED" -> RoomPlaybackStatus.PAUSED
        else -> RoomPlaybackStatus.IDLE
    }
}

@Serializable
data class HostStateWireRequest(
    val type: String = "host_state",
    val crate: CloudPlaybackCrateDto? = null,
    @SerialName("include_crate") val includeCrate: Boolean = false,
    val queue: List<CloudPlaybackTrackDto>? = null,
    @SerialName("current_index") val currentIndex: Int? = null,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("is_shuffle") val isShuffle: Boolean? = null,
    @SerialName("position_ms") val positionMs: Long? = null,
    @SerialName("is_playing") val isPlaying: Boolean? = null,
    val barrier: Boolean = false,
)

@Serializable
private data class GuestEnqueueWireRequest(
    val type: String = "guest_enqueue",
    val track: CloudPlaybackTrackDto,
    val mode: String = "end",
)

@Serializable
private data class SetGuestPermissionsWireRequest(
    val type: String = "set_guest_permissions",
    @SerialName("guest_permissions") val guestPermissions: RoomPermissionsWire,
)

@Serializable
private data class SetParticipantPermissionsWireRequest(
    val type: String = "set_participant_permissions",
    @SerialName("target_device_id") val targetDeviceId: String,
    val overrides: ParticipantPermissionOverridesWire,
)

@Serializable
data class RoomActionWireRequest(
    val type: String = "room_action",
    val action: String,
    @SerialName("position_ms") val positionMs: Long? = null,
    val index: Int? = null,
    @SerialName("from_index") val fromIndex: Int? = null,
    @SerialName("to_index") val toIndex: Int? = null,
    val crate: CloudPlaybackCrateDto? = null,
    val queue: List<CloudPlaybackTrackDto>? = null,
    @SerialName("current_index") val currentIndex: Int? = null,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("is_shuffle") val isShuffle: Boolean? = null,
)

@Serializable
private data class SimpleTypeWireRequest(
    val type: String,
    @SerialName("sync_seq") val syncSeq: Long? = null,
    @SerialName("target_device_id") val targetDeviceId: String? = null,
    val enabled: Boolean? = null,
    val nickname: String? = null,
    @SerialName("client_send_ms") val clientSendMs: Long? = null,
)

sealed class RoomClientEvent {
    data class ConnectionChanged(val state: RoomConnectionState) : RoomClientEvent()
    data class StateUpdated(val wire: RoomStateWireResponse) : RoomClientEvent()
    data class RoomClosed(val code: String, val reason: String) : RoomClientEvent()
    data class ErrorNotice(val code: String, val message: String) : RoomClientEvent()
    data class ClockOffsetUpdated(val offsetMs: Long) : RoomClientEvent()
}

class RoomSyncClient(
    private val httpClient: OkHttpClient,
    private val jwtProvider: suspend (forceRefresh: Boolean) -> String?,
    private val deviceIdProvider: () -> String,
    private val nicknameProvider: () -> String,
    baseUrl: String = AppConfig.STATS_SERVER_URL,
) {
    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    private val wsBaseUrl = when {
        normalizedBaseUrl.startsWith("https://", ignoreCase = true) ->
            "wss://" + normalizedBaseUrl.removePrefix("https://")
        normalizedBaseUrl.startsWith("http://", ignoreCase = true) ->
            "ws://" + normalizedBaseUrl.removePrefix("http://")
        else -> normalizedBaseUrl
    }

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val wsHttpClient = httpClient.newBuilder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    val clockTracker = ClockSyncTracker()

    private var connectionJob: Job? = null

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var currentCode: String = ""

    @Volatile
    private var intentionalStop = false

    @Volatile
    private var eventListener: ((RoomClientEvent) -> Unit)? = null

    fun setEventListener(listener: ((RoomClientEvent) -> Unit)?) {
        eventListener = listener
    }

    suspend fun createRoom(
        guestPermissions: RoomPermissions,
        initialPlayback: RoomPlaybackSnapshotWire?,
    ): Result<RoomCreateWireResponse> = withContext(Dispatchers.IO) {
        val reqBody = RoomCreateWireRequest(
            deviceId = deviceIdProvider(),
            nickname = nicknameProvider(),
            allowGuestsQueue = guestPermissions.enqueue,
            guestPermissions = RoomPermissionsWire.fromDomain(guestPermissions),
            initialPlayback = initialPlayback,
        )
        runCatching {
            executeAuthedRequest { jwt ->
                val raw = json.encodeToString(reqBody)
                val request = Request.Builder()
                    .url("$normalizedBaseUrl/v1/rooms")
                    .header("Authorization", "Bearer $jwt")
                    .post(raw.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw StatsApiException(resp.code, text.ifBlank { "HTTP ${resp.code}" })
                    }
                    json.decodeFromString<RoomCreateWireResponse>(text)
                }
            }
        }
    }

    suspend fun fetchRoomInfo(code: String): Result<RoomInfoWireResponse> = withContext(Dispatchers.IO) {
        val norm = code.trim().uppercase()
        if (!ROOM_CODE_REGEX.matches(norm)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid room code"))
        }
        runCatching {
            executeAuthedRequest { jwt ->
                val request = Request.Builder()
                    .url("$normalizedBaseUrl/v1/rooms/$norm")
                    .header("Authorization", "Bearer $jwt")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw StatsApiException(resp.code, text.ifBlank { "HTTP ${resp.code}" })
                    }
                    json.decodeFromString<RoomInfoWireResponse>(text)
                }
            }
        }
    }

    fun connect(code: String) {
        val norm = code.trim().uppercase()
        if (!ROOM_CODE_REGEX.matches(norm)) return
        disconnect(sendLeave = false)
        intentionalStop = false
        currentCode = norm
        clockTracker.reset()
        eventListener?.invoke(RoomClientEvent.ConnectionChanged(RoomConnectionState.CONNECTING))
        connectionJob = scope.launch {
            runWsLoop(norm)
        }
    }

    fun disconnect(sendLeave: Boolean = true, closeRoom: Boolean = false) {
        intentionalStop = true
        connectionJob?.cancel()
        connectionJob = null
        sendScope.coroutineContext.cancelChildren()
        val ws = activeSocket
        activeSocket = null
        currentCode = ""
        if (ws != null) {
            if (closeRoom) {
                runCatching {
                    ws.send(json.encodeToString(SimpleTypeWireRequest(type = "close_room")))
                }
            } else if (sendLeave) {
                runCatching {
                    ws.send(json.encodeToString(SimpleTypeWireRequest(type = "leave")))
                }
            }
            runCatching {
                ws.close(1000, when {
                    closeRoom -> "close_room"
                    sendLeave -> "leave"
                    else -> "disconnect"
                })
            }
        }
        clockTracker.reset()
        eventListener?.invoke(RoomClientEvent.ConnectionChanged(RoomConnectionState.DISCONNECTED))
    }

    fun sendHostState(request: HostStateWireRequest): Boolean =
        sendJson { json.encodeToString(request) }

    fun sendClientReady(syncSeq: Long): Boolean =
        sendJson { json.encodeToString(SimpleTypeWireRequest(type = "client_ready", syncSeq = syncSeq)) }

    fun sendGuestEnqueue(track: CloudPlaybackTrackDto, insertNext: Boolean): Boolean =
        sendJson {
            json.encodeToString(
                GuestEnqueueWireRequest(
                    track = track,
                    mode = if (insertNext) "next" else "end",
                ),
            )
        }

    fun sendTransferHost(targetDeviceId: String): Boolean =
        sendJson { json.encodeToString(SimpleTypeWireRequest(type = "transfer_host", targetDeviceId = targetDeviceId)) }

    fun sendSetGuestPermissions(permissions: RoomPermissions): Boolean =
        sendJson {
            json.encodeToString(
                SetGuestPermissionsWireRequest(
                    guestPermissions = RoomPermissionsWire.fromDomain(permissions),
                ),
            )
        }

    fun sendSetParticipantPermissions(
        targetDeviceId: String,
        overrides: ParticipantPermissionOverrides,
    ): Boolean =
        sendJson {
            json.encodeToString(
                SetParticipantPermissionsWireRequest(
                    targetDeviceId = targetDeviceId,
                    overrides = ParticipantPermissionOverridesWire.fromDomain(overrides),
                ),
            )
        }

    fun sendRoomAction(request: RoomActionWireRequest): Boolean =
        sendJson { json.encodeToString(request) }

    fun sendUpdateNickname(nickname: String): Boolean =
        sendJson { json.encodeToString(SimpleTypeWireRequest(type = "update_nickname", nickname = nickname)) }

    fun sendCloseRoom(): Boolean =
        sendJson { json.encodeToString(SimpleTypeWireRequest(type = "close_room")) }

    private inline fun sendJson(crossinline buildPayload: () -> String): Boolean {
        if (activeSocket == null) return false
        sendScope.launch {
            val ws = activeSocket ?: return@launch
            runCatching { ws.send(buildPayload()) }
        }
        return true
    }

    private suspend fun <T> executeAuthedRequest(block: (jwt: String) -> T): T {
        val firstJwt = jwtProvider(false) ?: throw StatsApiException(401, "Missing stats JWT")
        return try {
            block(firstJwt)
        } catch (err: StatsApiException) {
            if (err.code == 401) {
                val refreshed = jwtProvider(true) ?: throw err
                block(refreshed)
            } else {
                throw err
            }
        }
    }

    private suspend fun runWsLoop(code: String) {
        val backoffs = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L)
        var attempt = 0
        var forceRefresh = false
        while (scope.isActive && !intentionalStop && currentCode == code) {
            val jwt = runCatching { jwtProvider(forceRefresh) }.getOrNull()
            forceRefresh = false
            if (jwt.isNullOrBlank()) {
                delay(2_000L)
                continue
            }
            val result = openSingleWsSession(code, jwt)
            if (intentionalStop || currentCode != code || !result.shouldReconnect) {
                break
            }
            if (result.resetBackoff) {
                attempt = 0
            } else {
                attempt = (attempt + 1).coerceAtMost(backoffs.lastIndex)
            }
            if (result.refreshJwt) {
                forceRefresh = true
            }
            eventListener?.invoke(RoomClientEvent.ConnectionChanged(RoomConnectionState.RECONNECTING))
            val jitterMs = kotlin.random.Random.nextLong(0L, 450L)
            val waitMs = maxOf(backoffs[attempt], result.minDelayMs) + jitterMs
            delay(waitMs)
        }
    }

    private data class WsSessionOutcome(
        val shouldReconnect: Boolean,
        val refreshJwt: Boolean = false,
        val resetBackoff: Boolean = false,
        val minDelayMs: Long = 0L,
    )

    private suspend fun openSingleWsSession(code: String, jwt: String): WsSessionOutcome {
        val done = CompletableDeferred<WsSessionOutcome>()
        val encodedDev = URLEncoder.encode(deviceIdProvider(), StandardCharsets.UTF_8.name())
        val encodedNick = URLEncoder.encode(nicknameProvider(), StandardCharsets.UTF_8.name())
        val url = "$wsBaseUrl/v1/rooms/$code/ws?device_id=$encodedDev&nickname=$encodedNick"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .build()

        val pingJob = AtomicReference<Job?>(null)
        var closedNotified = false
        var openedAtNano = 0L
        fun hasStableSession(): Boolean =
            openedAtNano > 0L && (System.nanoTime() - openedAtNano) >= 20_000_000_000L

        val socket = wsHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (intentionalStop || currentCode != code) {
                        webSocket.close(1000, "cancelled")
                        done.complete(WsSessionOutcome(shouldReconnect = false))
                        return
                    }
                    openedAtNano = System.nanoTime()
                    activeSocket = webSocket
                    eventListener?.invoke(RoomClientEvent.ConnectionChanged(RoomConnectionState.CONNECTED))
                    pingJob.getAndSet(
                        scope.launch {
                            // Burst 3 quick RTT samples for immediate sub-100ms clock alignment, then periodic.
                            repeat(3) { idx ->
                                if (!isActive || activeSocket !== webSocket) return@launch
                                sendPing(webSocket)
                                if (idx < 2) delay(220L)
                            }
                            while (isActive && activeSocket === webSocket) {
                                delay(10_000L)
                                if (activeSocket === webSocket) sendPing(webSocket)
                            }
                        },
                    )?.cancel()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (activeSocket !== webSocket || intentionalStop) return
                    val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                    when (obj["type"]?.jsonPrimitive?.content) {
                        "pong" -> {
                            val sendMs = obj["client_send_ms"]?.jsonPrimitive?.longOrNull ?: return
                            val serverNowMs = obj["server_now_ms"]?.jsonPrimitive?.longOrNull ?: return
                            val offset = clockTracker.recordSample(sendMs, System.currentTimeMillis(), serverNowMs)
                            eventListener?.invoke(RoomClientEvent.ClockOffsetUpdated(offset))
                        }

                        "room_state" -> {
                            val wire = runCatching { json.decodeFromString<RoomStateWireResponse>(text) }.getOrNull() ?: return
                            eventListener?.invoke(RoomClientEvent.StateUpdated(wire))
                        }

                        "room_closed" -> {
                            closedNotified = true
                            val reason = obj["reason"]?.jsonPrimitive?.content ?: "closed"
                            eventListener?.invoke(RoomClientEvent.RoomClosed(code, reason))
                            done.complete(WsSessionOutcome(shouldReconnect = false))
                        }

                        "error" -> {
                            val errCode = obj["code"]?.jsonPrimitive?.content ?: "error"
                            val errMsg = obj["message"]?.jsonPrimitive?.content ?: "Room error"
                            eventListener?.invoke(RoomClientEvent.ErrorNotice(errCode, errMsg))
                        }
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, closeCode: Int, reason: String) {
                    if (activeSocket === webSocket) activeSocket = null
                    pingJob.getAndSet(null)?.cancel()
                    if (intentionalStop || currentCode != code) {
                        done.complete(WsSessionOutcome(shouldReconnect = false))
                        return
                    }
                    when (closeCode) {
                        4401 -> done.complete(WsSessionOutcome(shouldReconnect = true, refreshJwt = true, resetBackoff = true))
                        4404 -> {
                            if (!closedNotified) {
                                eventListener?.invoke(RoomClientEvent.RoomClosed(code, "room_not_found"))
                            }
                            done.complete(WsSessionOutcome(shouldReconnect = false))
                        }
                        4403, 4409, 4410, 1000 -> {
                            if (!closedNotified) {
                                eventListener?.invoke(RoomClientEvent.RoomClosed(code, reason.ifBlank { "closed" }))
                            }
                            done.complete(WsSessionOutcome(shouldReconnect = false))
                        }
                        4429 -> done.complete(
                            WsSessionOutcome(
                                shouldReconnect = true,
                                resetBackoff = hasStableSession(),
                                minDelayMs = 15_000L,
                            ),
                        )
                        else -> done.complete(
                            WsSessionOutcome(
                                shouldReconnect = true,
                                resetBackoff = hasStableSession(),
                            ),
                        )
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeSocket === webSocket) activeSocket = null
                    pingJob.getAndSet(null)?.cancel()
                    if (intentionalStop || currentCode != code) {
                        done.complete(WsSessionOutcome(shouldReconnect = false))
                        return
                    }
                    val httpCode = response?.code
                    done.complete(
                        WsSessionOutcome(
                            shouldReconnect = true,
                            refreshJwt = httpCode == 401,
                            resetBackoff = hasStableSession(),
                            minDelayMs = if (httpCode == 429) 15_000L else 0L,
                        ),
                    )
                }
            },
        )
        return try {
            done.await()
        } finally {
            pingJob.getAndSet(null)?.cancel()
            if (activeSocket === socket) activeSocket = null
            if (!intentionalStop) {
                runCatching { socket.cancel() }
            }
        }
    }

    private fun sendPing(ws: WebSocket) {
        val payload = json.encodeToString(
            SimpleTypeWireRequest(type = "ping", clientSendMs = System.currentTimeMillis()),
        )
        runCatching { ws.send(payload) }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}
