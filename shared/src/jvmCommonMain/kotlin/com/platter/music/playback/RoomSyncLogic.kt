package com.platter.music.playback

import androidx.compose.runtime.Immutable
import com.platter.music.domain.model.Track
import kotlin.math.abs

enum class RoomPlaybackStatus { IDLE, PREPARING, PLAYING, PAUSED }

enum class RoomConnectionState { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING }

enum class RoomPermission {
    ENQUEUE,
    PLAYBACK,
    SKIP,
    EDIT_QUEUE,
    CHANGE_SOURCE,
}

@Immutable
data class RoomPermissions(
    val enqueue: Boolean = false,
    val playback: Boolean = false,
    val skip: Boolean = false,
    val editQueue: Boolean = false,
    val changeSource: Boolean = false,
) {
    fun isAllowed(permission: RoomPermission): Boolean = when (permission) {
        RoomPermission.ENQUEUE -> enqueue
        RoomPermission.PLAYBACK -> playback
        RoomPermission.SKIP -> skip
        RoomPermission.EDIT_QUEUE -> editQueue
        RoomPermission.CHANGE_SOURCE -> changeSource
    }

    fun withPermission(permission: RoomPermission, allowed: Boolean): RoomPermissions = when (permission) {
        RoomPermission.ENQUEUE -> copy(enqueue = allowed)
        RoomPermission.PLAYBACK -> copy(playback = allowed)
        RoomPermission.SKIP -> copy(skip = allowed)
        RoomPermission.EDIT_QUEUE -> copy(editQueue = allowed)
        RoomPermission.CHANGE_SOURCE -> copy(changeSource = allowed)
    }

    companion object {
        val ALL = RoomPermissions(
            enqueue = true,
            playback = true,
            skip = true,
            editQueue = true,
            changeSource = true,
        )
    }
}

data class ParticipantPermissionOverrides(
    val enqueue: Boolean? = null,
    val playback: Boolean? = null,
    val skip: Boolean? = null,
    val editQueue: Boolean? = null,
    val changeSource: Boolean? = null,
) {
    fun overrideFor(permission: RoomPermission): Boolean? = when (permission) {
        RoomPermission.ENQUEUE -> enqueue
        RoomPermission.PLAYBACK -> playback
        RoomPermission.SKIP -> skip
        RoomPermission.EDIT_QUEUE -> editQueue
        RoomPermission.CHANGE_SOURCE -> changeSource
    }

    fun withOverride(permission: RoomPermission, value: Boolean?): ParticipantPermissionOverrides = when (permission) {
        RoomPermission.ENQUEUE -> copy(enqueue = value)
        RoomPermission.PLAYBACK -> copy(playback = value)
        RoomPermission.SKIP -> copy(skip = value)
        RoomPermission.EDIT_QUEUE -> copy(editQueue = value)
        RoomPermission.CHANGE_SOURCE -> copy(changeSource = value)
    }

    fun hasAnyOverride(): Boolean =
        enqueue != null || playback != null || skip != null || editQueue != null || changeSource != null
}

enum class RoomNoticeType {
    LOCAL_TRACK_BLOCKED,
    GUEST_CONTROLS_LOCKED,
    GUEST_QUEUE_DISABLED,
    PERMISSION_DENIED,
    GUEST_ENQUEUED,
    REMOTE_SOURCE_CHANGED,
    PERMISSIONS_UPDATED,
    HOST_TRANSFERRED,
    ROOM_CLOSED_HOST_LEFT,
    ROOM_CLOSED_HOST_TIMEOUT,
    ROOM_NOT_FOUND,
    ROOM_UNAVAILABLE,
    ERROR,
}

data class RoomNoticeEvent(
    val type: RoomNoticeType,
    val actor: String? = null,
    val detail: String? = null,
)

@Immutable
data class RoomParticipantUi(
    val deviceId: String,
    val uid: Long,
    val nickname: String,
    val isHost: Boolean,
    val isOnline: Boolean,
    val overrides: ParticipantPermissionOverrides = ParticipantPermissionOverrides(),
    val permissions: RoomPermissions = RoomPermissions(),
)

@Immutable
data class ListeningRoomState(
    val isActive: Boolean = false,
    val code: String = "",
    val shareUrl: String = "",
    val deepLink: String = "",
    val myDeviceId: String = "",
    val myNickname: String = "",
    val hostDeviceId: String = "",
    val allowGuestsQueue: Boolean = false,
    val guestPermissions: RoomPermissions = RoomPermissions(),
    val hostOffline: Boolean = false,
    val hostCloseDeadlineMs: Long? = null,
    val connectionState: RoomConnectionState = RoomConnectionState.DISCONNECTED,
    val status: RoomPlaybackStatus = RoomPlaybackStatus.IDLE,
    val participants: List<RoomParticipantUi> = emptyList(),
    val clockOffsetMs: Long = 0L,
    val syncSeq: Long = 0L,
    val seq: Long = 0L,
    val lastSyncDriftMs: Long = 0L,
) {
    val isHost: Boolean get() = isActive && myDeviceId.isNotBlank() && myDeviceId == hostDeviceId
    val resolvedGuestPermissions: RoomPermissions
        get() = guestPermissions.copy(enqueue = guestPermissions.enqueue || allowGuestsQueue)
    val myParticipant: RoomParticipantUi?
        get() = participants.firstOrNull { it.deviceId == myDeviceId }
    val myEffectivePermissions: RoomPermissions
        get() = when {
            !isActive || isHost -> RoomPermissions.ALL
            myParticipant != null -> myParticipant!!.permissions
            else -> resolvedGuestPermissions
        }
    val canEnqueueTracks: Boolean get() = !isActive || myEffectivePermissions.enqueue
    val canControlPlayback: Boolean get() = !isActive || myEffectivePermissions.playback
    val canSkipTracks: Boolean get() = !isActive || myEffectivePermissions.skip
    val canEditQueue: Boolean get() = !isActive || myEffectivePermissions.editQueue
    val canChangeSource: Boolean get() = !isActive || myEffectivePermissions.changeSource
    val onlineCount: Int get() = participants.count { it.isOnline }
}

sealed class DriftAction {
    data object Normal : DriftAction()
    data class AdjustSpeed(val speed: Float) : DriftAction()
    data class HardSeek(val targetPosMs: Long) : DriftAction()
}

/**
 * Estimates (serverNowMs - localNowMs) from ping/pong RTT samples, preferring low-RTT frames.
 */
class ClockSyncTracker {
    private val samples = ArrayDeque<Pair<Long, Long>>() // (rttMs, offsetMs)
    private var bestRttMs: Long = Long.MAX_VALUE

    @Volatile
    var offsetMs: Long = 0L
        private set

    @Synchronized
    fun recordSample(clientSendMs: Long, clientRecvMs: Long, serverNowMs: Long): Long {
        val rtt = (clientRecvMs - clientSendMs).coerceAtLeast(0L)
        val midpoint = clientSendMs + rtt / 2L
        val sampleOffset = serverNowMs - midpoint
        if (samples.isEmpty()) {
            bestRttMs = rtt
            samples.addLast(rtt to sampleOffset)
            offsetMs = sampleOffset
            return offsetMs
        }
        if (rtt < bestRttMs) {
            bestRttMs = rtt
        }
        // Reject inflated outlier pings once we have baseline RTT measurements.
        val maxAcceptedRtt = maxOf(bestRttMs * 2L + 60L, 450L)
        if (samples.size < 2 || rtt <= maxAcceptedRtt) {
            samples.addLast(rtt to sampleOffset)
            while (samples.size > 6) {
                samples.removeFirst()
            }
            val sortedOffsets = samples.map { it.second }.sorted()
            offsetMs = sortedOffsets[sortedOffsets.size / 2]
        }
        return offsetMs
    }

    @Synchronized
    fun reset() {
        samples.clear()
        bestRttMs = Long.MAX_VALUE
        offsetMs = 0L
    }

    fun serverToLocalTimeMs(serverTimestampMs: Long): Long = serverTimestampMs - offsetMs

    fun localToServerTimeMs(localNowMs: Long): Long = localNowMs + offsetMs
}

object RoomSyncRules {
    private val CODE_URL_REGEX = Regex("""(?i)(?:platter://room/|/r/)([A-Za-z0-9]{6})(?:[/?#\s]|$)""")
    private val RAW_CODE_REGEX = Regex("""(?i)(?<![A-Za-z0-9])([A-Za-z0-9]{6})(?![A-Za-z0-9])""")

    const val DRIFT_SOFT_ENTER_MS = 250L
    const val DRIFT_SOFT_EXIT_MS = 90L
    const val DRIFT_HARD_SEEK_MS = 1500L
    const val SPEED_CATCH_UP = 1.03f
    const val SPEED_SLOW_DOWN = 0.97f
    const val MAX_ROOM_QUEUE_SIZE = 100

    fun windowRoomQueue(
        queue: List<Track>,
        currentIndex: Int,
        maxSize: Int = MAX_ROOM_QUEUE_SIZE,
    ): Pair<List<Track>, Int> {
        val supportedWithOrigIdx = queue.withIndex().filter { isSupportedTrack(it.value) }
        if (supportedWithOrigIdx.isEmpty()) return emptyList<Track>() to 0
        val mappedIdx = supportedWithOrigIdx.indexOfFirst { it.index == currentIndex }.takeIf { it >= 0 }
            ?: supportedWithOrigIdx.indexOfFirst { it.index > currentIndex }.takeIf { it >= 0 }
            ?: 0
        val tracks = supportedWithOrigIdx.map { it.value }
        if (tracks.size <= maxSize) return tracks to mappedIdx
        val beforeWindow = minOf(20, maxSize / 4)
        val start = (mappedIdx - beforeWindow).coerceIn(0, tracks.size - maxSize)
        val end = (start + maxSize).coerceAtMost(tracks.size)
        return tracks.subList(start, end) to (mappedIdx - start)
    }

    fun parseRoomCodeInput(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        CODE_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
            return it.uppercase()
        }
        if (trimmed.length == 6 && trimmed.all { it.isLetterOrDigit() }) {
            return trimmed.uppercase()
        }
        // Fallback: extract standalone 6-char code inside shared invite text if unambiguous.
        val matches = RAW_CODE_REGEX.findAll(trimmed).map { it.groupValues[1] }.toList()
        return if (matches.size == 1) matches.first().uppercase() else null
    }

    fun isSupportedTrack(track: Track): Boolean =
        !track.id.trim().startsWith("local_", ignoreCase = true)

    fun expectedPositionMs(
        anchorPosMs: Long,
        anchorServerMs: Long,
        status: RoomPlaybackStatus,
        isPlaying: Boolean,
        durationMs: Long,
        localNowMs: Long,
        clockOffsetMs: Long,
    ): Long {
        if (status != RoomPlaybackStatus.PLAYING || !isPlaying) {
            return anchorPosMs.coerceAtLeast(0L)
        }
        val serverNowMs = localNowMs + clockOffsetMs
        val elapsedMs = (serverNowMs - anchorServerMs).coerceAtLeast(0L)
        val raw = (anchorPosMs + elapsedMs).coerceAtLeast(0L)
        return if (durationMs > 0L) raw.coerceAtMost(durationMs) else raw
    }

    fun evaluateDriftAction(
        expectedPosMs: Long,
        actualPosMs: Long,
        currentSpeed: Float,
    ): DriftAction {
        val diffMs = expectedPosMs - actualPosMs
        val absDiff = abs(diffMs)
        return when {
            absDiff > DRIFT_HARD_SEEK_MS -> DriftAction.HardSeek(expectedPosMs.coerceAtLeast(0L))
            absDiff >= DRIFT_SOFT_ENTER_MS -> DriftAction.AdjustSpeed(
                if (diffMs > 0L) SPEED_CATCH_UP else SPEED_SLOW_DOWN,
            )
            currentSpeed != 1.0f && absDiff > DRIFT_SOFT_EXIT_MS -> DriftAction.AdjustSpeed(
                if (diffMs > 0L) SPEED_CATCH_UP else SPEED_SLOW_DOWN,
            )
            else -> DriftAction.Normal
        }
    }
}
