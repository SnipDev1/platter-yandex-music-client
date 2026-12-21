package com.platter.music.data.api

import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.playback.RoomSyncRules
import com.platter.music.platform.AppConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

data class FriendRealtimeEvent(
    val event: String,
    val uid: Long = 0L,
    val chatId: Long = 0L,
    val messageId: Long = 0L,
    val emoji: String = "",
    val fromName: String = "",
    val fromAvatarUrl: String? = null,
    val trackId: String = "",
    val trackTitle: String = "",
    val preview: String = "",
    val roomCode: String = "",
    val online: Boolean? = null,
    val eventId: String = "",
)

data class CloudRemotePlaybackState(
    val deviceId: String,
    val deviceName: String,
    val deviceType: String,
    val paused: Boolean,
    val progressMs: Long,
    val elapsedMs: Long,
    val durationMs: Long,
    val currentIndex: Int,
    val repeatMode: RepeatMode,
    val crate: Crate,
    val queue: List<Track>,
    val serverMs: Long,
)

@Serializable
private data class CloudSyncPublishWire(
    val type: String = "publish",
    @SerialName("device_name") val deviceName: String,
    @SerialName("device_type") val deviceType: String,
    val paused: Boolean,
    @SerialName("progress_ms") val progressMs: Long,
    @SerialName("duration_ms") val durationMs: Long,
    @SerialName("current_index") val currentIndex: Int,
    @SerialName("repeat_mode") val repeatMode: String,
    val crate: CloudPlaybackCrateDto,
    val queue: List<CloudPlaybackTrackDto>,
)

@Serializable
private data class CloudSyncIncomingFrameWire(
    val type: String = "",
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    @SerialName("device_type") val deviceType: String = "ANDROID",
    val paused: Boolean = true,
    @SerialName("progress_ms") val progressMs: Long = 0L,
    @SerialName("elapsed_ms") val elapsedMs: Long = 0L,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("current_index") val currentIndex: Int = 0,
    @SerialName("repeat_mode") val repeatMode: String = RepeatMode.OFF.name,
    val crate: CloudPlaybackCrateDto? = null,
    val queue: List<CloudPlaybackTrackDto> = emptyList(),
    @SerialName("server_ms") val serverMs: Long = 0L,
    val event: String = "",
    val uid: Long = 0L,
    @SerialName("chat_id") val chatId: Long = 0L,
    @SerialName("message_id") val messageId: Long = 0L,
    val emoji: String = "",
    @SerialName("from_name") val fromName: String = "",
    @SerialName("from_avatar_url") val fromAvatarUrl: String? = null,
    @SerialName("track_id") val trackId: String = "",
    @SerialName("track_title") val trackTitle: String = "",
    val preview: String = "",
    @SerialName("room_code") val roomCode: String = "",
    val online: Boolean? = null,
    @SerialName("event_id") val eventId: String = "",
)

/**
 * Low-latency WebSocket client against Platter backend `/v1/playback/ws` for continuous
 * cross-device playback mirroring across Android and Desktop clients of the same account.
 */
class CloudPlaybackSyncClient(
    httpClient: OkHttpClient,
    private val jwtProvider: suspend (forceRefresh: Boolean) -> String?,
    private val deviceIdProvider: () -> String,
    private val deviceNameProvider: () -> String,
    private val deviceTypeProvider: () -> String,
    baseUrl: String = AppConfig.STATS_SERVER_URL,
) {
    private val wsBaseUrl = baseUrl.trim().trimEnd('/')
        .replaceFirst("https://", "wss://")
        .replaceFirst("http://", "ws://")

    private val wsHttpClient = httpClient.newBuilder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val publishScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var loopJob: Job? = null

    @Volatile
    private var intentionalStop = true

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var onConnectedCallback: (() -> Unit)? = null

    @Volatile
    private var onRemoteStateCallback: ((CloudRemotePlaybackState) -> Unit)? = null

    private val _friendEvents = MutableSharedFlow<FriendRealtimeEvent>(extraBufferCapacity = 32)
    val friendEvents: SharedFlow<FriendRealtimeEvent> = _friendEvents.asSharedFlow()

    private val _lyricsUpdatedTrackIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val lyricsUpdatedTrackIds: SharedFlow<String> = _lyricsUpdatedTrackIds.asSharedFlow()

    val isConnected: Boolean
        get() = activeSocket != null

    fun currentDeviceId(): String = deviceIdProvider()

    fun start(
        onConnected: (() -> Unit)? = null,
        onRemoteState: (CloudRemotePlaybackState) -> Unit,
    ) {
        onConnectedCallback = onConnected
        onRemoteStateCallback = onRemoteState
        intentionalStop = false
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            runLoop()
        }
    }

    fun stop() {
        intentionalStop = true
        loopJob?.cancel()
        loopJob = null
        publishScope.coroutineContext.cancelChildren()
        activeSocket?.close(1000, "stop")
        activeSocket = null
        onConnectedCallback = null
        onRemoteStateCallback = null
    }

    fun publish(
        crate: Crate,
        queue: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        durationMs: Long,
        paused: Boolean,
        repeatMode: RepeatMode,
    ): Boolean {
        if (activeSocket == null || queue.isEmpty() || currentIndex !in queue.indices) return false
        val deviceName = deviceNameProvider().ifBlank { "Platter" }.take(64)
        val deviceType = deviceTypeProvider().ifBlank { "ANDROID" }.take(24)
        publishScope.launch {
            val ws = activeSocket ?: return@launch
            val (windowQueue, mappedIdx) = RoomSyncRules.windowRoomQueue(queue, currentIndex, maxSize = 80)
            if (windowQueue.isEmpty()) return@launch
            val payload = CloudSyncPublishWire(
                deviceName = deviceName,
                deviceType = deviceType,
                paused = paused,
                progressMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                currentIndex = mappedIdx.coerceIn(0, windowQueue.lastIndex),
                repeatMode = repeatMode.name,
                crate = crate.copy(trackCount = queue.size).toCloudPlaybackDto(),
                queue = windowQueue.map { it.toCloudPlaybackDto() },
            )
            runCatching { ws.send(json.encodeToString(payload)) }
        }
        return true
    }

    private suspend fun runLoop() {
        val backoffs = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
        var attempt = 0
        var forceRefresh = false
        while (scope.isActive && !intentionalStop) {
            val jwt = runCatching { jwtProvider(forceRefresh) }.getOrNull()
            forceRefresh = false
            if (jwt.isNullOrBlank()) {
                delay(2_500L)
                continue
            }
            val outcome = openSession(jwt)
            if (intentionalStop || outcome.stopLoop) break
            attempt = if (outcome.resetBackoff) 0 else (attempt + 1).coerceAtMost(backoffs.lastIndex)
            if (outcome.refreshJwt) forceRefresh = true
            val waitMs = maxOf(backoffs[attempt], outcome.minDelayMs) + Random.nextLong(0L, 450L)
            delay(waitMs)
        }
    }

    private data class Outcome(
        val refreshJwt: Boolean = false,
        val resetBackoff: Boolean = false,
        val minDelayMs: Long = 0L,
        val stopLoop: Boolean = false,
    )

    private suspend fun openSession(jwt: String): Outcome {
        val done = CompletableDeferred<Outcome>()
        val encDev = URLEncoder.encode(deviceIdProvider(), StandardCharsets.UTF_8.name())
        val encName = URLEncoder.encode(deviceNameProvider().ifBlank { "Platter" }.take(64), StandardCharsets.UTF_8.name())
        val encType = URLEncoder.encode(deviceTypeProvider().ifBlank { "ANDROID" }.take(24), StandardCharsets.UTF_8.name())
        val url = "$wsBaseUrl/v1/playback/ws?device_id=$encDev&device_name=$encName&device_type=$encType"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .build()

        var openedAtNano = 0L
        var keepaliveJob: Job? = null
        fun hasStableSession(): Boolean =
            openedAtNano > 0L && (System.nanoTime() - openedAtNano) >= 20_000_000_000L
        val ws = wsHttpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (intentionalStop) {
                        webSocket.close(1000, "cancelled")
                        done.complete(Outcome(stopLoop = true))
                        return
                    }
                    openedAtNano = System.nanoTime()
                    activeSocket = webSocket
                    keepaliveJob?.cancel()
                    keepaliveJob = scope.launch {
                        while (isActive && activeSocket === webSocket && !intentionalStop) {
                            delay(20_000L)
                            if (activeSocket === webSocket && !intentionalStop) {
                                runCatching { webSocket.send("""{"type":"ping"}""") }
                            }
                        }
                    }
                    onConnectedCallback?.invoke()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (activeSocket !== webSocket || intentionalStop) return
                    val frame = runCatching { json.decodeFromString<CloudSyncIncomingFrameWire>(text) }.getOrNull() ?: return
                    when (frame.type) {
                        "lyrics_updated" -> frame.trackId.takeIf { it.isNotBlank() }?.let { _lyricsUpdatedTrackIds.tryEmit(it) }
                        "friend_event" -> _friendEvents.tryEmit(toFriendEvent(frame))
                        "remote_state" -> toRemotePlaybackState(frame)?.let { state ->
                            if (state.deviceId != deviceIdProvider()) {
                                onRemoteStateCallback?.invoke(state)
                            }
                        }
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    done.complete(
                        Outcome(
                            refreshJwt = code == 4401,
                            resetBackoff = hasStableSession(),
                            minDelayMs = if (code == 4429) 15_000L else 0L,
                            stopLoop = code == 4403,
                        ),
                    )
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    done.complete(
                        Outcome(
                            refreshJwt = response?.code == 401,
                            resetBackoff = hasStableSession(),
                            minDelayMs = if (response?.code == 429) 15_000L else 0L,
                            stopLoop = response?.code == 403,
                        ),
                    )
                }
            },
        )
        return try {
            done.await()
        } finally {
            keepaliveJob?.cancel()
            if (activeSocket === ws) activeSocket = null
            ws.cancel()
        }
    }

    internal fun parseIncomingLyricsUpdatedTrackId(text: String): String? = runCatching {
        val frame = json.decodeFromString<CloudSyncIncomingFrameWire>(text)
        if (frame.type != "lyrics_updated") null else frame.trackId.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun toFriendEvent(frame: CloudSyncIncomingFrameWire): FriendRealtimeEvent = FriendRealtimeEvent(
        event = frame.event,
        uid = frame.uid,
        chatId = frame.chatId,
        messageId = frame.messageId,
        emoji = frame.emoji,
        fromName = frame.fromName,
        fromAvatarUrl = frame.fromAvatarUrl,
        trackId = frame.trackId,
        trackTitle = frame.trackTitle,
        preview = frame.preview,
        roomCode = frame.roomCode,
        online = frame.online,
        eventId = frame.eventId,
    )

    private fun toRemotePlaybackState(frame: CloudSyncIncomingFrameWire): CloudRemotePlaybackState? {
        val crateDto = frame.crate ?: return null
        if (frame.queue.isEmpty() || frame.deviceId.isBlank()) return null
        val tracks = frame.queue.map { it.toDomain() }
        val safeIdx = frame.currentIndex.coerceIn(0, tracks.lastIndex)
        return CloudRemotePlaybackState(
            deviceId = frame.deviceId,
            deviceName = frame.deviceName.ifBlank { "Device" },
            deviceType = frame.deviceType.ifBlank { "ANDROID" },
            paused = frame.paused,
            progressMs = frame.progressMs.coerceAtLeast(0L),
            elapsedMs = frame.elapsedMs.coerceAtLeast(0L),
            durationMs = frame.durationMs.coerceAtLeast(0L),
            currentIndex = safeIdx,
            repeatMode = RepeatMode.entries.firstOrNull { it.name == frame.repeatMode } ?: RepeatMode.OFF,
            crate = crateDto.toDomain(),
            queue = tracks,
            serverMs = frame.serverMs,
        )
    }

    internal fun parseIncomingFriendEvent(text: String): FriendRealtimeEvent? = runCatching {
        val frame = json.decodeFromString<CloudSyncIncomingFrameWire>(text)
        if (frame.type != "friend_event") null else toFriendEvent(frame)
    }.getOrNull()

    internal fun parseIncomingFrame(text: String): CloudRemotePlaybackState? = runCatching {
        val frame = json.decodeFromString<CloudSyncIncomingFrameWire>(text)
        if (frame.type != "remote_state") null else toRemotePlaybackState(frame)
    }.getOrNull()
}
