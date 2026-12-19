package com.platter.music.platform

import androidx.compose.runtime.Immutable
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.Track
import com.platter.music.ui.theme.PlatterStrings
import java.io.File

interface PlatformPaths {
    val filesDir: File
    val cacheDir: File
}

interface KeyValueStore {
    fun getString(key: String, defaultValue: String? = null): String?
    fun putString(key: String, value: String)
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
    fun getStringSet(key: String, defaultValue: Set<String> = emptySet()): Set<String>
    fun putStringSet(key: String, value: Set<String>)
    fun remove(key: String)
}

interface SecureTokenStore {
    fun saveToken(token: String)
    fun getToken(): String?
    fun hasStoredToken(): Boolean = !getToken().isNullOrBlank()
    fun clearToken()
    fun saveStatsSession(uid: Long, jwt: String)
    fun saveStatsSession(uid: Long, jwt: String, expiresAtMs: Long) {
        saveStatsSession(uid, jwt)
    }
    fun getStatsJwt(expectedUid: Long): String?
    fun getStatsJwtExpiresAtMs(expectedUid: Long): Long = 0L
    fun clearStatsSession()
}

interface LocalAudioProvider {
    fun hasPermission(): Boolean
    fun scanDeviceAudio(): List<Track>
}

@Immutable
data class CoverThemePalette(
    val primaryArgb: Int?,
    val secondaryArgb: Int?,
    val isLightCover: Boolean? = null,
    val coverWhiteness: Float = 0f,
)

interface CoverAccentExtractor {
    suspend fun extractColors(coverUrl: String?): Pair<Int?, Int?>

    suspend fun extractPalette(coverUrl: String?): CoverThemePalette {
        val (p, s) = extractColors(coverUrl)
        return CoverThemePalette(p, s, null)
    }
}

interface VinylAudioOutput {
    interface ScrubStream {
        fun writePcm16(samples: ShortArray, count: Int)
        fun close()
    }

    fun playOneShot(samples: ShortArray, sampleRate: Int, gain: Float)
    fun startCrackleLoop(samples: ShortArray, sampleRate: Int, volume: Float)
    fun updateCrackleVolume(volume: Float) = Unit
    fun stopCrackleLoop()
    fun openScrubStream(sampleRate: Int): ScrubStream?
}

interface PlaybackBackend {
    val isConnected: Boolean
    val isPlaying: Boolean
    val isReady: Boolean
    val isBuffering: Boolean
    val currentMediaId: String?
    val currentPositionMs: Long
    val durationMs: Long
    var volume: Float
    var playbackSpeed: Float
    var playbackPitch: Float

    fun addListener(listener: Listener)
    fun removeListener(listener: Listener)
    suspend fun awaitReady()
    fun setMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
        cacheKey: String? = null,
    )

    fun prepare()
    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setPlayWhenReady(playWhenReady: Boolean)
    fun clearMediaItems()
    fun setNextMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
        cacheKey: String? = null,
    )

    fun clearUpcomingMediaItems()
    fun syncTrackState(
        isLiked: Boolean,
        isDisliked: Boolean,
        hasNext: Boolean,
        hasPrev: Boolean,
    )

    fun resetTimeline(positionMs: Long)
    fun setPlaybackParams(speed: Float, pitch: Float)
    fun isMeteredConnection(): Boolean = false
    suspend fun preloadAudioStream(url: String, cacheKey: String?) = Unit

    interface Listener {
        fun onIsPlayingChanged(isPlaying: Boolean)
        fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean)
        fun onAutoTransition(mediaId: String)
        fun onPlayerError(message: String)
    }
}

enum class PlatterHaptic {
    LIGHT_TAP,
    MEDIUM_CLICK,
    HEAVY_THUD,
    TICK,
    SUCCESS,
    ERROR,
    REACTION_RECEIVED,
    MESSAGE_SENT,
}

sealed interface ShareOutcome {
    data object OpenedSystemShare : ShareOutcome
    data class CopiedOrSaved(val message: String) : ShareOutcome
}

interface PlatformUiActions {
    val appVersionName: String
    val isDesktop: Boolean
    val deviceDisplayName: String get() = "Platter"

    fun hasLocalAudioPermission(): Boolean
    fun requestLocalAudioPermission(onResult: (Boolean) -> Unit)
    fun pickPlaylistCoverImage(onResult: (Result<ByteArray>?) -> Unit)
    fun pickChatImage(onResult: (Result<ByteArray>?) -> Unit) = pickPlaylistCoverImage(onResult)

    fun supportsCustomMusicFolders(): Boolean = false
    fun getLocalMusicFolders(): List<String> = emptyList()
    fun addLocalMusicFolder(onResult: (List<String>) -> Unit) = onResult(getLocalMusicFolders())
    fun removeLocalMusicFolder(path: String): List<String> = getLocalMusicFolders()

    fun supportsTraySetting(): Boolean = false
    fun isMinimizeToTrayEnabled(): Boolean = true
    fun setMinimizeToTrayEnabled(enabled: Boolean) = Unit

    fun copyToClipboard(label: String, text: String)
    fun shareText(title: String, text: String): Boolean
    fun openExternalUrl(url: String)
    fun clearOAuthSession() = Unit
    fun vibrateHoldStep(intensity: Float) = Unit
    fun vibrateActionBurst() = Unit
    fun triggerHaptic(type: PlatterHaptic) = Unit
    fun showLocalNotification(
        id: Int,
        channel: String,
        title: String,
        body: String,
        deepLink: String? = null,
        eventId: String? = null,
        kind: String? = null,
        chatId: Long = 0L,
        messageId: Long = 0L,
        senderName: String? = null,
        requesterUid: Long = 0L,
        roomCode: String? = null,
    ) = Unit
    fun cancelChatNotification(chatId: Long) = Unit
    fun getPushDeviceToken(): String? = null
    fun supportsBatteryOptimizationPrompt(): Boolean = false
    fun isIgnoringBatteryOptimizations(): Boolean = true
    fun requestIgnoreBatteryOptimizations() = Unit

    suspend fun shareRecapPoster(
        recap: ListeningRecap,
        strings: PlatterStrings,
        coverUrl: String?,
        bgColor: Int,
        surfaceColor: Int,
        surfaceVariantColor: Int,
        primaryColor: Int,
        onPrimaryColor: Int,
        onSurfaceColor: Int,
        mutedColor: Int,
        outlineColor: Int,
        vinylBodyColor: Int,
        summaryText: String,
    ): ShareOutcome

    suspend fun checkLatestUpdate(): ReleaseUpdate?

    suspend fun downloadAndApplyUpdate(
        update: ReleaseUpdate,
        onProgress: (Float) -> Unit,
    ): String?
}

sealed interface WhisperAudioSource {
    data class LocalFile(val file: File) : WhisperAudioSource
    data class ContentUri(val uriString: String) : WhisperAudioSource
}

interface WhisperTranscriber {
    val isSupported: Boolean

    suspend fun transcribeToLrc(
        audioSource: WhisperAudioSource,
        modelFile: File,
        onProgress: (Int) -> Unit,
    ): List<LrcLine>
}

object NoOpWhisperTranscriber : WhisperTranscriber {
    override val isSupported: Boolean = false

    override suspend fun transcribeToLrc(
        audioSource: WhisperAudioSource,
        modelFile: File,
        onProgress: (Int) -> Unit,
    ): List<LrcLine> = emptyList()
}
