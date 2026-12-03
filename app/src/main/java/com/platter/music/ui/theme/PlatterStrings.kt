package com.platter.music.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TimeOfDayVibe
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.ThemeMode
import java.util.Locale
import kotlin.math.abs

fun resolveEffectiveRussian(
    appLanguage: AppLanguage,
    locale: Locale = Locale.getDefault(),
): Boolean = when (appLanguage) {
    AppLanguage.ENGLISH -> false
    AppLanguage.RUSSIAN -> true
    AppLanguage.SYSTEM -> locale.language.equals("ru", ignoreCase = true)
}

@Immutable
interface PlatterStrings {
    val isRussian: Boolean
    // Navigation & Shell
    val tabPlayer: String
    val tabCollection: String
    val close: String
    val back: String
    val cancel: String
    val delete: String
    val open: String
    val clear: String
    val create: String
    val apply: String
    val later: String
    val update: String
    val downloadingProgress: String
    val nothingFound: String
    val artistFallback: String
    val unknownArtist: String
    val yandexMusic: String
    val synced: String
    // Auth
    val authTagline: String
    val signInYandexId: String
    val hideManualToken: String
    val enterManualToken: String
    val oauthTokenLabel: String
    val connectAccount: String
    val yandexIdLoginTitle: String
    val authFailed: String
    // Collection
    val libraryHeader: String
    val collectionTitle: String
    val forYouSection: String
    val playlistsSection: String
    val albumsSection: String
    val artistsSection: String
    val listLabel: String
    val myWaveTitle: String
    val myWavePersonalSubtitle: String
    val wavePlayingNowLabel: String
    val wavePausedLabel: String
    val likesTitle: String
    val historyTitle: String
    val historySubtitle: String
    val downloadedTitle: String
    val onDeviceTitle: String
    val onDeviceSubtitle: String
    val openFilesSubtitle: String
    val startMyWaveDesc: String
    val syncDesc: String
    val settingsTitle: String
    val settingsCaps: String
    val searchDesc: String
    val newPlaylistTitle: String
    val playlistNameLabel: String
    val renamePlaylistTitle: String
    val deletePlaylistTitle: String
    val deletePlaylistBody: String
    val playPlaylistAction: String
    val renameAction: String
    val deletePlaylistAction: String
    val filterByTitleOrAuthor: String
    val savedOfflineSuffix: String
    // Settings
    val plusActiveLossless: String
    val basicAccount: String
    val logOut: String
    val themeSection: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val languageSection: String
    val langSystem: String
    val langEnglish: String
    val langRussian: String
    val audioQualitySection: String
    val qualityLossless: String
    val qualityHigh: String
    val qualityNormal: String
    val hapticsTitle: String
    val hapticsSubtitle: String
    val deckSoundsTitle: String
    val deckSoundsSubtitle: String
    val vinylCrackleTitle: String
    val vinylCrackleSubtitle: String
    val downloadedTracksTitle: String
    val mbOnDevice: String
    val listeningRecapTitle: String
    val listeningRecapSubtitle: String
    val cloudStatsTitle: String
    val cloudStatsSubtitle: String
    val reset: String
    val updatesTitle: String
    val versionPrefix: String
    val checkUpdates: String
    val resetStatsDialogTitle: String
    val resetStatsDialogBody: String
    // Player
    val playerFallback: String
    val chooseTrack: String
    val openCollectionOrWave: String
    val queueLabel: String
    val queueHeaderCaps: String
    val startMyWaveCta: String
    val tapToEnableRecs: String
    val openQueueDesc: String
    val waveSettingsDesc: String
    val trackActionsDesc: String
    val prevTrackDesc: String
    val nextTrackDesc: String
    val playDesc: String
    val pauseDesc: String
    val lyricsDesc: String
    val likeDesc: String
    val unlikeDesc: String
    val dislikeDesc: String
    val shuffleOnDesc: String
    val repeatOnDesc: String
    val coverDesc: String
    val downloadedBadgeDesc: String
    val localBadge: String
    val offlineBadgePrefix: String
    val lyricsUnavailable: String
    val lyricsUnavailableSub: String
    // Track Menu & Queue
    val openPlayer: String
    val openAlbum: String
    val toArtist: String
    val artistsLabel: String
    val myVibeByTrack: String
    val vibeWavePrefix: String
    val likeAction: String
    val likedAction: String
    val downloadAction: String
    val downloadedAction: String
    val shareAction: String
    val addToPlaylistAction: String
    val playNextAction: String
    val addToQueueAction: String
    val showLyricsAction: String
    val trackDetailsAction: String
    val dislikeAction: String
    val dislikedAction: String
    val createPlaylistFirstHint: String
    val addTrackToPlaylistTitle: String
    // Crate Sheet & Search & Artist
    val waveFromPlaylistDesc: String
    val downloadAllDesc: String
    val searchTracksPlaceholder: String
    val noTracksHereYet: String
    val removeTrackDesc: String
    val removeFromQueueAction: String
    val removeFromPlaylistAction: String
    val removeFromHistoryAction: String
    val changeCoverAction: String
    val playlistCoverUpdatedMsg: String
    val playlistCoverFailedMsg: String
    val reorderTrackDesc: String
    val moveTrackFailedMsg: String
    val waveTunerReset: String
    val searchMusicPlaceholder: String
    val typeMinCharsSearch: String
    val filterAll: String
    val filterTracks: String
    val filterArtists: String
    val filterAlbums: String
    val filterPlaylists: String
    val artistsCaps: String
    val tracksCaps: String
    val albumsCaps: String
    val playlistsCaps: String
    val waveByTrackDesc: String
    val artistCaps: String
    val waveByArtistCta: String
    val albumsAndSinglesTitle: String
    val tracksTitle: String
    val loadMoreTracks: String
    val similarArtistsTitle: String
    // Wave Tuner
    val waveTunerMood: String
    val waveTunerRecSettings: String
    val moodAny: String
    val moodActive: String
    val moodFun: String
    val moodCalm: String
    val moodSad: String
    val waveTunerDiversity: String
    val divAuto: String
    val divFavorite: String
    val divPopular: String
    val divDiscover: String
    val waveTunerVocalLang: String
    val vocalAny: String
    val vocalRussian: String
    val vocalForeign: String
    val vocalInstrumental: String
    // Stats & Recap
    val recapTitle: String
    val statsCaps: String
    val topArtistsTitle: String
    val allCountPrefix: String
    val weightedStreamsHint: String
    val artistColumn: String
    val streamsColumn: String
    val monthlyPlaysCaps: String
    val noMonthlyStatsHint: String
    val statsMonthFull: String
    val statsYearFull: String
    val statsAllTimeFull: String
    val statsMonthShort: String
    val statsYearShort: String
    val statsAllTimeShort: String
    val recapSlideTitles: List<String>
    val recapHeaderCaps: String
    val recapYourStats: String
    val recapEmptyTitle: String
    val recapEmptyBody: String
    val recapTimePrefix: String
    val recapMetricsTracks: String
    val recapMetricsArtists: String
    val recapMetricsPeak: String
    val recapMetricsDays: String
    val recapMetricsVibe: String
    val recapMonthlyActivityCaps: String
    val recapNoArtistData: String
    val recapTopArtistCaps: String
    val recapToArtist: String
    val recapWaveShort: String
    val recapTopArtistsCaps: String
    val recapNoTracksPeriod: String
    val recapTopTrackCaps: String
    val recapPlayCta: String
    val recapTopTracksCaps: String
    val recapCardReady: String
    val recapCardShareHint: String
    val recapCreatingPoster: String
    val recapShareCardCta: String
    val recapNextCta: String
    val recapShareCta: String
    val recapPreparing: String
    val recapShareChooserTitle: String
    val recapWeightedStreamsLabel: String
    val recapAllTimeRangeLabel: String
    val recapKeyTracksCaps: String
    val recapTopArtistLabel: String
    val recapTopTrackLabel: String
    val monthNamesShort: List<String>
    val monthNamesFull: List<String>
    // Snackbars & Errors
    val addedToQueueMsg: String
    val playingNextMsg: String
    val noArtistsForTrackMsg: String
    val audioPermissionNeededMsg: String
    val latestVersionInstalledMsg: String
    val updateCheckFailedMsg: String
    val statsClearedMsg: String
    val statsClearFailedMsg: String
    val playlistCreatedMsg: String
    val playlistRenamedMsg: String
    val playlistDeletedMsg: String
    val syncFailedMsg: String
    val searchFailedMsg: String
    val artistLoadFailedMsg: String
    val playlistOpenFailedMsg: String
    val albumLikeFailedMsg: String
    val addTrackFailedMsg: String
    val removeTrackFailedMsg: String
    val updateDownloadFailedMsg: String
    val downloadFailedMsg: String
    val shareTrackChooserTitle: String
    fun formatTrackCount(count: Int): String = if (isRussian) {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val word = when {
            mod100 in 11..14 -> "треков"
            mod10 == 1 -> "трек"
            mod10 in 2..4 -> "трека"
            else -> "треков"
        }
        "$count $word"
    } else {
        if (abs(count) == 1) "$count track" else "$count tracks"
    }

    fun formatPlaysWord(count: Int): String = if (isRussian) {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        when {
            mod100 in 11..14 -> "прослушиваний"
            mod10 == 1 -> "прослушивание"
            mod10 in 2..4 -> "прослушивания"
            else -> "прослушиваний"
        }
    } else {
        if (abs(count) == 1) "play" else "plays"
    }

    fun formatListeningTime(totalMinutes: Int): String {
        if (totalMinutes <= 0) return if (isRussian) "0 мин" else "0 min"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (isRussian) {
            when {
                hours > 0 && mins > 0 -> "$hours ч $mins мин"
                hours > 0 -> "$hours ч"
                else -> "$mins мин"
            }
        } else {
            when {
                hours > 0 && mins > 0 -> "$hours h $mins min"
                hours > 0 -> "$hours h"
                else -> "$mins min"
            }
        }
    }

    fun statsPeriodShort(period: PlayStatsPeriod): String = when (period) {
        PlayStatsPeriod.MONTH -> statsMonthShort
        PlayStatsPeriod.YEAR -> statsYearShort
        PlayStatsPeriod.ALL_TIME -> statsAllTimeShort
    }

    fun statsPeriodFull(period: PlayStatsPeriod): String = when (period) {
        PlayStatsPeriod.MONTH -> statsMonthFull
        PlayStatsPeriod.YEAR -> statsYearFull
        PlayStatsPeriod.ALL_TIME -> statsAllTimeFull
    }

    fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> themeSystem
        ThemeMode.LIGHT -> themeLight
        ThemeMode.DARK -> themeDark
    }

    fun languageLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.SYSTEM -> langSystem
        AppLanguage.ENGLISH -> langEnglish
        AppLanguage.RUSSIAN -> langRussian
    }

    fun qualityLabel(quality: AudioQuality): String = when (quality) {
        AudioQuality.LOSSLESS -> qualityLossless
        AudioQuality.HIGH -> qualityHigh
        AudioQuality.NORMAL -> qualityNormal
    }

    fun crateTypeLabel(type: CrateType): String = when (type) {
        CrateType.MY_WAVE -> if (isRussian) "МОЯ ВОЛНА" else "MY VIBE"
        CrateType.CUSTOM_WAVE -> if (isRussian) "ВОЛНА" else "VIBE"
        CrateType.LIKES -> if (isRussian) "МНЕ НРАВИТСЯ" else "LIKES"
        CrateType.HISTORY -> if (isRussian) "ИСТОРИЯ" else "HISTORY"
        CrateType.LOCAL_DEVICE -> if (isRussian) "НА УСТРОЙСТВЕ" else "ON DEVICE"
        CrateType.SMART_PLAYLIST -> if (isRussian) "ПОДБОРКА ЯНДЕКСА" else "YANDEX MIX"
        CrateType.USER_PLAYLIST -> if (isRussian) "ПЛЕЙЛИСТ" else "PLAYLIST"
        CrateType.ALBUM -> if (isRussian) "АЛЬБОМ" else "ALBUM"
        CrateType.ARTIST -> if (isRussian) "ИСПОЛНИТЕЛЬ" else "ARTIST"
        CrateType.OFFLINE -> if (isRussian) "СКАЧАННЫЕ" else "DOWNLOADED"
        CrateType.SEARCH -> if (isRussian) "ПОИСК" else "SEARCH"
    }

    fun crateTitle(crate: Crate): String = when (crate.id) {
        MusicRepository.MY_WAVE_CRATE_ID -> myWaveTitle
        MusicRepository.LIKES_CRATE_ID -> likesTitle
        MusicRepository.HISTORY_CRATE_ID -> historyTitle
        MusicRepository.OFFLINE_CRATE_ID -> downloadedTitle
        MusicRepository.LOCAL_DEVICE_CRATE_ID -> onDeviceTitle
        else -> crate.title
    }

    fun playerSourceHeader(trackTitleAlbum: String?, activeCrate: Crate?): String = when {
        activeCrate?.type == CrateType.MY_WAVE || activeCrate?.type == CrateType.CUSTOM_WAVE -> {
            if (activeCrate.id == MusicRepository.MY_WAVE_CRATE_ID) myWaveTitle else activeCrate.title
        }
        !trackTitleAlbum.isNullOrBlank() -> trackTitleAlbum
        activeCrate != null -> crateTitle(activeCrate)
        else -> playerFallback
    }

    fun localizedStreamBadge(badge: String): String = when {
        badge.equals("Локальный", ignoreCase = true) || badge.equals("Local", ignoreCase = true) -> localBadge
        badge.startsWith("Офлайн · ") -> offlineBadgePrefix + badge.removePrefix("Офлайн · ")
        badge.startsWith("Offline · ") -> offlineBadgePrefix + badge.removePrefix("Offline · ")
        else -> badge
    }

    fun monthShort(monthIndex: Int): String =
        monthNamesShort[(monthIndex - 1).coerceIn(0, monthNamesShort.lastIndex)]

    fun monthFull(monthIndex: Int): String =
        monthNamesFull[(monthIndex - 1).coerceIn(0, monthNamesFull.lastIndex)]

    fun vibeTitle(vibe: TimeOfDayVibe): String = when (vibe) {
        TimeOfDayVibe.MORNING -> if (isRussian) "Утренний ритм" else "Morning Rhythm"
        TimeOfDayVibe.DAY -> if (isRussian) "Дневной поток" else "Daytime Flow"
        TimeOfDayVibe.EVENING -> if (isRussian) "Вечерний винил" else "Evening Vinyl"
        TimeOfDayVibe.NIGHT -> if (isRussian) "Полуночный слушатель" else "Midnight Listener"
    }

    fun vibeSubtitle(vibe: TimeOfDayVibe): String = when (vibe) {
        TimeOfDayVibe.MORNING -> if (isRussian) "Чаще всего вы слушали музыку по утрам" else "Most of your listening happened in the morning"
        TimeOfDayVibe.DAY -> if (isRussian) "Основная активность приходилась на дневные часы" else "Your peak listening hours were during the day"
        TimeOfDayVibe.EVENING -> if (isRussian) "Больше всего треков звучало по вечерам" else "Evening hours brought your heaviest rotation"
        TimeOfDayVibe.NIGHT -> if (isRussian) "Музыка сопровождала вас поздней ночью" else "Late nights were your favorite time for music"
    }

    fun formatPlaysCount(count: Int): String = "$count ${formatPlaysWord(count)}"

    fun formatRecapTimePhrase(minutes: Int): String = if (isRussian) {
        "≈ ${formatListeningTime(minutes)} с музыкой"
    } else {
        "≈ ${formatListeningTime(minutes)} listening"
    }

    fun formatRecapPosterHeroSub(minutes: Int, uniqueTracks: Int, uniqueArtists: Int): String = if (isRussian) {
        "≈ ${formatListeningTime(minutes)} · $uniqueTracks треков · $uniqueArtists артистов"
    } else {
        "≈ ${formatListeningTime(minutes)} · $uniqueTracks tracks · $uniqueArtists artists"
    }

    fun formatArtistStreamsLine(formattedCount: String, sharePercent: Int): String =
        "$formattedCount $recapWeightedStreamsLabel · $sharePercent%"

    fun localizedPeriodRange(period: PlayStatsPeriod, rawLabel: String): String {
        if (period == PlayStatsPeriod.ALL_TIME) return recapAllTimeRangeLabel
        if (isRussian) return rawLabel
        var out = rawLabel
        val replacements = listOf(
            "января" to "Jan",
            "февраля" to "Feb",
            "марта" to "Mar",
            "апреля" to "Apr",
            "мая" to "May",
            "июня" to "Jun",
            "июля" to "Jul",
            "августа" to "Aug",
            "сентября" to "Sep",
            "октября" to "Oct",
            "ноября" to "Nov",
            "декабря" to "Dec",
        )
        replacements.forEach { (ru, en) -> out = out.replace(ru, en, ignoreCase = true) }
        return out
    }

    fun shuffleModeLabel(enabled: Boolean): String = if (isRussian) {
        if (enabled) "Перемешать: Вкл" else "Перемешать"
    } else {
        if (enabled) "Shuffle: On" else "Shuffle"
    }

    fun repeatModeLabel(mode: RepeatMode): String = if (isRussian) {
        when (mode) {
            RepeatMode.OFF -> "Повтор: Выкл"
            RepeatMode.ALL -> "Повтор: Всё"
            RepeatMode.ONE -> "Повтор: Трек"
        }
    } else {
        when (mode) {
            RepeatMode.OFF -> "Repeat: Off"
            RepeatMode.ALL -> "Repeat: All"
            RepeatMode.ONE -> "Repeat: Track"
        }
    }

    fun addedToPlaylistMsg(playlistTitle: String): String =
        if (isRussian) "Трек добавлен в «$playlistTitle»" else "Added to \"$playlistTitle\""

    fun downloadingNamedMsg(title: String): String =
        if (isRussian) "Скачивание «$title»…" else "Downloading \"$title\"…"

    fun downloadingCountMsg(count: Int): String =
        if (isRussian) "Скачивание ($count)…" else "Downloading ($count)…"

    fun playlistCreatedNamedMsg(title: String): String =
        if (isRussian) "Плейлист «$title» создан" else "Playlist \"$title\" created"

    fun playlistCreateFailedMsg(): String =
        if (isRussian) "Ошибка создания" else "Failed to create playlist"

    fun updateAvailableMsg(tagName: String): String =
        if (isRussian) "Доступно обновление $tagName" else "Update $tagName available"

    fun updateDownloadingPctMsg(percent: Int): String =
        if (isRussian) "Скачивание: $percent%" else "Downloading: $percent%"

    fun queuePositionSubline(currentIndex: Int, totalCount: Int): String = if (isRussian) {
        "Трек ${(currentIndex + 1).coerceAtLeast(1)} из $totalCount · потяните вниз"
    } else {
        "Track ${(currentIndex + 1).coerceAtLeast(1)} of $totalCount · swipe down"
    }
}

object EnglishStrings : PlatterStrings {
    override val isRussian = false
    override val tabPlayer = "Player"
    override val tabCollection = "Collection"
    override val close = "Close"
    override val back = "Back"
    override val cancel = "Cancel"
    override val delete = "Delete"
    override val open = "Open"
    override val clear = "Clear"
    override val create = "Create"
    override val apply = "Apply"
    override val later = "Later"
    override val update = "Update"
    override val downloadingProgress = "Downloading"
    override val nothingFound = "Nothing found"
    override val artistFallback = "Artist"
    override val unknownArtist = "Unknown Artist"
    override val yandexMusic = "Yandex Music"
    override val synced = "Synced"
    override val authTagline = "Vinyl-inspired player synced with\nYandex Music"
    override val signInYandexId = "Sign in with Yandex ID"
    override val hideManualToken = "Hide manual token input"
    override val enterManualToken = "Enter OAuth token manually"
    override val oauthTokenLabel = "Yandex Music OAuth token"
    override val connectAccount = "Connect Account"
    override val yandexIdLoginTitle = "Yandex ID Sign In"
    override val authFailed = "Failed to sign in to Yandex Music"
    override val libraryHeader = "LIBRARY"
    override val collectionTitle = "Collection"
    override val forYouSection = "Made for you"
    override val playlistsSection = "Playlists"
    override val albumsSection = "Albums"
    override val artistsSection = "Artists"
    override val listLabel = "List"
    override val myWaveTitle = "My Vibe"
    override val myWavePersonalSubtitle = "Personal recommendations"
    override val wavePlayingNowLabel = "Playing now"
    override val wavePausedLabel = "Paused"
    override val likesTitle = "Likes"
    override val historyTitle = "History"
    override val historySubtitle = "Recently played"
    override val downloadedTitle = "Downloaded"
    override val onDeviceTitle = "On Device"
    override val onDeviceSubtitle = "Local audio files"
    override val openFilesSubtitle = "Open audio files"
    override val startMyWaveDesc = "Start My Vibe"
    override val syncDesc = "Sync"
    override val settingsTitle = "Settings"
    override val settingsCaps = "SETTINGS"
    override val searchDesc = "Search"
    override val newPlaylistTitle = "New Playlist"
    override val playlistNameLabel = "Playlist name"
    override val renamePlaylistTitle = "Rename Playlist"
    override val deletePlaylistTitle = "Delete Playlist?"
    override val deletePlaylistBody = "This playlist will be permanently deleted from Yandex Music."
    override val playPlaylistAction = "Play"
    override val renameAction = "Rename"
    override val deletePlaylistAction = "Delete playlist"
    override val filterByTitleOrAuthor = "Filter by title or artist"
    override val savedOfflineSuffix = "on device"
    override val plusActiveLossless = "Yandex Plus active · Lossless available"
    override val basicAccount = "Standard account"
    override val logOut = "Log out"
    override val themeSection = "Theme"
    override val themeSystem = "System"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val languageSection = "Language"
    override val langSystem = "System"
    override val langEnglish = "English"
    override val langRussian = "Русский"
    override val audioQualitySection = "Audio Quality"
    override val qualityLossless = "Lossless (FLAC)"
    override val qualityHigh = "High (HQ)"
    override val qualityNormal = "Normal (NQ)"
    override val hapticsTitle = "Haptic feedback"
    override val hapticsSubtitle = "Tactile response on scrub and controls"
    override val deckSoundsTitle = "Turntable sounds"
    override val deckSoundsSubtitle = "Needle drop and scratch feedback"
    override val vinylCrackleTitle = "Vinyl surface noise"
    override val vinylCrackleSubtitle = "Warm analog crackle during playback"
    override val downloadedTracksTitle = "Downloaded tracks"
    override val mbOnDevice = "%.1f MB on device"
    override val listeningRecapTitle = "Listening Recap"
    override val listeningRecapSubtitle = "Shareable summary for month, year & all time"
    override val cloudStatsTitle = "Cloud statistics"
    override val cloudStatsSubtitle = "Play counts and top artists stored on server"
    override val reset = "Reset"
    override val updatesTitle = "Updates"
    override val versionPrefix = "Version"
    override val checkUpdates = "Check"
    override val resetStatsDialogTitle = "Reset statistics?"
    override val resetStatsDialogBody = "All saved play counts, monthly charts, and top artists will be erased from both the server and this device."
    override val playerFallback = "Player"
    override val chooseTrack = "Choose a track"
    override val openCollectionOrWave = "Open Collection or start My Vibe"
    override val queueLabel = "Queue"
    override val queueHeaderCaps = "QUEUE"
    override val startMyWaveCta = "Start My Vibe"
    override val tapToEnableRecs = "Tap to start personalized recommendations"
    override val openQueueDesc = "Open queue"
    override val waveSettingsDesc = "My Vibe settings"
    override val trackActionsDesc = "Track and queue actions"
    override val prevTrackDesc = "Previous track"
    override val nextTrackDesc = "Next track"
    override val playDesc = "Play"
    override val pauseDesc = "Pause"
    override val lyricsDesc = "Lyrics"
    override val likeDesc = "Like"
    override val unlikeDesc = "Remove like"
    override val dislikeDesc = "Dislike"
    override val shuffleOnDesc = "Shuffle enabled"
    override val repeatOnDesc = "Repeat enabled"
    override val coverDesc = "Track cover"
    override val downloadedBadgeDesc = "Downloaded"
    override val localBadge = "Local"
    override val offlineBadgePrefix = "Offline · "
    override val lyricsUnavailable = "Lyrics unavailable"
    override val lyricsUnavailableSub = "Yandex Music did not provide lyrics for this track"
    override val openPlayer = "Open Player"
    override val openAlbum = "Open album"
    override val toArtist = "Go to artist"
    override val artistsLabel = "Artists"
    override val myVibeByTrack = "My Vibe by track"
    override val vibeWavePrefix = "Vibe: "
    override val likeAction = "Like"
    override val likedAction = "Liked"
    override val downloadAction = "Download"
    override val downloadedAction = "Downloaded"
    override val shareAction = "Share"
    override val addToPlaylistAction = "Add to playlist"
    override val playNextAction = "Play next"
    override val addToQueueAction = "Add to queue"
    override val showLyricsAction = "Show lyrics"
    override val trackDetailsAction = "Track details"
    override val dislikeAction = "Dislike"
    override val dislikedAction = "Disliked"
    override val createPlaylistFirstHint = "Create a playlist in the Collection tab first."
    override val addTrackToPlaylistTitle = "Add to playlist"
    override val waveFromPlaylistDesc = "Vibe from playlist"
    override val downloadAllDesc = "Download all tracks"
    override val searchTracksPlaceholder = "Search tracks…"
    override val noTracksHereYet = "No tracks here yet"
    override val removeTrackDesc = "Remove track"
    override val removeFromQueueAction = "Remove from queue"
    override val removeFromPlaylistAction = "Remove from playlist"
    override val removeFromHistoryAction = "Remove from history"
    override val changeCoverAction = "Change cover"
    override val playlistCoverUpdatedMsg = "Playlist cover updated"
    override val playlistCoverFailedMsg = "Failed to update cover"
    override val reorderTrackDesc = "Drag to reorder"
    override val moveTrackFailedMsg = "Failed to reorder track"
    override val waveTunerReset = "Reset"
    override val searchMusicPlaceholder = "Search music, artists, albums…"
    override val typeMinCharsSearch = "Type at least 2 characters to search"
    override val filterAll = "All"
    override val filterTracks = "Tracks"
    override val filterArtists = "Artists"
    override val filterAlbums = "Albums"
    override val filterPlaylists = "Playlists"
    override val artistsCaps = "ARTISTS"
    override val tracksCaps = "TRACKS"
    override val albumsCaps = "ALBUMS"
    override val playlistsCaps = "PLAYLISTS"
    override val waveByTrackDesc = "My Vibe by track"
    override val artistCaps = "ARTIST"
    override val waveByArtistCta = "My Vibe by artist"
    override val albumsAndSinglesTitle = "Albums & Singles"
    override val tracksTitle = "Tracks"
    override val loadMoreTracks = "Load more tracks"
    override val similarArtistsTitle = "Similar Artists"
    override val waveTunerMood = "Mood"
    override val waveTunerRecSettings = "Vibe Preferences"
    override val moodAny = "Any"
    override val moodActive = "Energetic"
    override val moodFun = "Happy"
    override val moodCalm = "Calm"
    override val moodSad = "Melancholy"
    override val waveTunerDiversity = "Character"
    override val divAuto = "Auto"
    override val divFavorite = "Favorites"
    override val divPopular = "Popular"
    override val divDiscover = "Discover"
    override val waveTunerVocalLang = "Vocal language"
    override val vocalAny = "Any"
    override val vocalRussian = "Russian"
    override val vocalForeign = "Foreign"
    override val vocalInstrumental = "Instrumental"
    override val recapTitle = "Recap"
    override val statsCaps = "STATS"
    override val topArtistsTitle = "Top Artists"
    override val allCountPrefix = "All"
    override val weightedStreamsHint = "Weighted plays: solo tracks count 1.0, features split 0.7 / 0.3."
    override val artistColumn = "Artist"
    override val streamsColumn = "Plays"
    override val monthlyPlaysCaps = "MONTHLY PLAYS"
    override val noMonthlyStatsHint = "Play this track in Platter or Yandex Music to see monthly history"
    override val statsMonthFull = "This Month"
    override val statsYearFull = "This Year"
    override val statsAllTimeFull = "All Time"
    override val statsMonthShort = "mo"
    override val statsYearShort = "yr"
    override val statsAllTimeShort = "all"
    override val recapSlideTitles = listOf("Rhythm", "Artist", "Tracks", "Poster")
    override val recapHeaderCaps = "PLATTER RECAP"
    override val recapYourStats = "Your Listening"
    override val recapEmptyTitle = "Not enough listening data yet"
    override val recapEmptyBody = "Play tracks in Platter or Yandex Music to build your personalized recap."
    override val recapTimePrefix = "≈"
    override val recapMetricsTracks = "Tracks"
    override val recapMetricsArtists = "Artists"
    override val recapMetricsPeak = "Peak"
    override val recapMetricsDays = "Days"
    override val recapMetricsVibe = "Vibe"
    override val recapMonthlyActivityCaps = "MONTHLY ACTIVITY"
    override val recapNoArtistData = "Not enough artist data yet"
    override val recapTopArtistCaps = "#1 ARTIST"
    override val recapToArtist = "View Artist"
    override val recapWaveShort = "Vibe"
    override val recapTopArtistsCaps = "TOP ARTISTS"
    override val recapNoTracksPeriod = "No tracks played in this period yet"
    override val recapTopTrackCaps = "#1 TRACK"
    override val recapPlayCta = "Play"
    override val recapTopTracksCaps = "TOP TRACKS"
    override val recapCardReady = "Poster is ready!"
    override val recapCardShareHint = "Share your recap poster to any messenger or social app."
    override val recapCreatingPoster = "Rendering poster…"
    override val recapShareCardCta = "Share Poster"
    override val recapNextCta = "Next"
    override val recapShareCta = "Share"
    override val recapPreparing = "Preparing…"
    override val recapShareChooserTitle = "Share Platter Recap"
    override val recapWeightedStreamsLabel = "weighted plays"
    override val recapAllTimeRangeLabel = "All time in Platter & Yandex Music"
    override val recapKeyTracksCaps = "KEY TRACKS OF THE PERIOD"
    override val recapTopArtistLabel = "Top artist"
    override val recapTopTrackLabel = "Top track"
    override val monthNamesShort = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    override val monthNamesFull = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    override val addedToQueueMsg = "Added to queue"
    override val playingNextMsg = "Playing next"
    override val noArtistsForTrackMsg = "No artist metadata for this track"
    override val audioPermissionNeededMsg = "Audio file permission is needed for local tracks"
    override val latestVersionInstalledMsg = "You are on the latest version"
    override val updateCheckFailedMsg = "Could not check for updates"
    override val statsClearedMsg = "Listening stats cleared"
    override val statsClearFailedMsg = "Could not clear statistics"
    override val playlistCreatedMsg = "Playlist created"
    override val playlistRenamedMsg = "Playlist renamed"
    override val playlistDeletedMsg = "Playlist deleted"
    override val syncFailedMsg = "Sync failed"
    override val searchFailedMsg = "Search failed"
    override val artistLoadFailedMsg = "Could not load artist"
    override val playlistOpenFailedMsg = "Could not open playlist"
    override val albumLikeFailedMsg = "Could not update album favorite"
    override val addTrackFailedMsg = "Failed to add track"
    override val removeTrackFailedMsg = "Failed to remove track"
    override val updateDownloadFailedMsg = "Update download failed"
    override val downloadFailedMsg = "Download failed"
    override val shareTrackChooserTitle = "Share track"
}

object RussianStrings : PlatterStrings {
    override val isRussian = true
    override val tabPlayer = "Плеер"
    override val tabCollection = "Коллекция"
    override val close = "Закрыть"
    override val back = "Назад"
    override val cancel = "Отмена"
    override val delete = "Удалить"
    override val open = "Открыть"
    override val clear = "Очистить"
    override val create = "Создать"
    override val apply = "Применить"
    override val later = "Позже"
    override val update = "Обновить"
    override val downloadingProgress = "Скачивание"
    override val nothingFound = "Ничего не найдено"
    override val artistFallback = "Исполнитель"
    override val unknownArtist = "Неизвестный исполнитель"
    override val yandexMusic = "Яндекс Музыка"
    override val synced = "Синхронизировано"
    override val authTagline = "Музыкальный плеер с синхронизацией\nЯндекс Музыки"
    override val signInYandexId = "Войти через Яндекс ID"
    override val hideManualToken = "Скрыть ручной ввод токена"
    override val enterManualToken = "Ввести OAuth-токен вручную"
    override val oauthTokenLabel = "OAuth-токен Яндекс Музыки"
    override val connectAccount = "Подключить аккаунт"
    override val yandexIdLoginTitle = "Вход в Яндекс ID"
    override val authFailed = "Не удалось войти в Яндекс Музыку"
    override val libraryHeader = "МЕДИАТЕКА"
    override val collectionTitle = "Коллекция"
    override val forYouSection = "Для вас"
    override val playlistsSection = "Плейлисты"
    override val albumsSection = "Альбомы"
    override val artistsSection = "Исполнители"
    override val listLabel = "Список"
    override val myWaveTitle = "Моя волна"
    override val myWavePersonalSubtitle = "Персональные рекомендации"
    override val wavePlayingNowLabel = "Сейчас играет"
    override val wavePausedLabel = "На паузе"
    override val likesTitle = "Мне нравится"
    override val historyTitle = "История"
    override val historySubtitle = "Недавно прослушанные"
    override val downloadedTitle = "Скачанные"
    override val onDeviceTitle = "На устройстве"
    override val onDeviceSubtitle = "Локальные аудиофайлы"
    override val openFilesSubtitle = "Открыть файлы"
    override val startMyWaveDesc = "Запустить Мою волну"
    override val syncDesc = "Синхронизировать"
    override val settingsTitle = "Настройки"
    override val settingsCaps = "НАСТРОЙКИ"
    override val searchDesc = "Поиск"
    override val newPlaylistTitle = "Новый плейлист"
    override val playlistNameLabel = "Название плейлиста"
    override val renamePlaylistTitle = "Переименовать плейлист"
    override val deletePlaylistTitle = "Удалить плейлист?"
    override val deletePlaylistBody = "Плейлист будет безвозвратно удалён из Яндекс Музыки."
    override val playPlaylistAction = "Воспроизвести"
    override val renameAction = "Переименовать"
    override val deletePlaylistAction = "Удалить плейлист"
    override val filterByTitleOrAuthor = "Фильтр по названию или автору"
    override val savedOfflineSuffix = "на устройстве"
    override val plusActiveLossless = "Яндекс Плюс активен · Lossless доступен"
    override val basicAccount = "Базовый аккаунт"
    override val logOut = "Выйти"
    override val themeSection = "Тема оформления"
    override val themeSystem = "Системная"
    override val themeLight = "Светлая"
    override val themeDark = "Тёмная"
    override val languageSection = "Язык"
    override val langSystem = "Система"
    override val langEnglish = "English"
    override val langRussian = "Русский"
    override val audioQualitySection = "Качество звука"
    override val qualityLossless = "Lossless (FLAC)"
    override val qualityHigh = "Высокое (HQ)"
    override val qualityNormal = "Обычное (NQ)"
    override val hapticsTitle = "Виброотклик"
    override val hapticsSubtitle = "Тактильная отдача при перемотке и управлении"
    override val deckSoundsTitle = "Звуки проигрывателя"
    override val deckSoundsSubtitle = "Звук иглы и эффект перемотки"
    override val vinylCrackleTitle = "Фоновый шум винила"
    override val vinylCrackleSubtitle = "Лёгкий треск во время воспроизведения"
    override val downloadedTracksTitle = "Скачанные треки"
    override val mbOnDevice = "%.1f МБ на устройстве"
    override val listeningRecapTitle = "Итоги прослушиваний"
    override val listeningRecapSubtitle = "Карточка с топом треков и артистов за месяц, год и всё время"
    override val cloudStatsTitle = "Облачная статистика"
    override val cloudStatsSubtitle = "Счётчики прослушиваний и топ артистов на сервере"
    override val reset = "Сбросить"
    override val updatesTitle = "Обновления"
    override val versionPrefix = "Версия"
    override val checkUpdates = "Проверить"
    override val resetStatsDialogTitle = "Сбросить статистику?"
    override val resetStatsDialogBody = "Все сохранённые счётчики прослушиваний, графики по месяцам и топ артистов будут удалены с сервера и устройства."
    override val playerFallback = "Плеер"
    override val chooseTrack = "Выберите трек"
    override val openCollectionOrWave = "Откройте коллекцию или запустите Мою волну"
    override val queueLabel = "Очередь"
    override val queueHeaderCaps = "ОЧЕРЕДЬ"
    override val startMyWaveCta = "Запустить Мою волну"
    override val tapToEnableRecs = "Нажмите, чтобы включить рекомендации"
    override val openQueueDesc = "Открыть очередь"
    override val waveSettingsDesc = "Настройки Моей волны"
    override val trackActionsDesc = "Действия с треком и очередью"
    override val prevTrackDesc = "Предыдущий трек"
    override val nextTrackDesc = "Следующий трек"
    override val playDesc = "Воспроизвести"
    override val pauseDesc = "Пауза"
    override val lyricsDesc = "Текст песни"
    override val likeDesc = "Мне нравится"
    override val unlikeDesc = "Убрать лайк"
    override val dislikeDesc = "Не нравится"
    override val shuffleOnDesc = "Перемешивание включено"
    override val repeatOnDesc = "Повтор включён"
    override val coverDesc = "Обложка трека"
    override val downloadedBadgeDesc = "Скачан"
    override val localBadge = "Локальный"
    override val offlineBadgePrefix = "Офлайн · "
    override val lyricsUnavailable = "Текст песни недоступен"
    override val lyricsUnavailableSub = "Для этого трека Яндекс Музыка не предоставила текст"
    override val openPlayer = "Открыть плеер"
    override val openAlbum = "Открыть альбом"
    override val toArtist = "К исполнителю"
    override val artistsLabel = "Исполнители"
    override val myVibeByTrack = "Моя волна по треку"
    override val vibeWavePrefix = "Волна: "
    override val likeAction = "Нравится"
    override val likedAction = "Нравится"
    override val downloadAction = "Скачать"
    override val downloadedAction = "Скачан"
    override val shareAction = "Поделиться"
    override val addToPlaylistAction = "Добавить в плейлист"
    override val playNextAction = "Включить следующим"
    override val addToQueueAction = "Добавить в очередь"
    override val showLyricsAction = "Показать текст"
    override val trackDetailsAction = "О треке и статистика"
    override val dislikeAction = "Не нравится"
    override val dislikedAction = "В чёрном списке"
    override val createPlaylistFirstHint = "Сначала создайте плейлист во вкладке «Коллекция»."
    override val addTrackToPlaylistTitle = "Добавить в плейлист"
    override val waveFromPlaylistDesc = "Волна по плейлисту"
    override val downloadAllDesc = "Скачать все треки"
    override val searchTracksPlaceholder = "Поиск треков…"
    override val noTracksHereYet = "Здесь пока нет треков"
    override val removeTrackDesc = "Удалить трек"
    override val removeFromQueueAction = "Убрать из очереди"
    override val removeFromPlaylistAction = "Удалить из плейлиста"
    override val removeFromHistoryAction = "Удалить из истории"
    override val changeCoverAction = "Изменить обложку"
    override val playlistCoverUpdatedMsg = "Обложка плейлиста обновлена"
    override val playlistCoverFailedMsg = "Не удалось обновить обложку"
    override val reorderTrackDesc = "Перетащите для смены порядка"
    override val moveTrackFailedMsg = "Не удалось изменить порядок треков"
    override val waveTunerReset = "Сбросить"
    override val searchMusicPlaceholder = "Поиск музыки, артистов, альбомов…"
    override val typeMinCharsSearch = "Введите минимум 2 символа для поиска"
    override val filterAll = "Всё"
    override val filterTracks = "Треки"
    override val filterArtists = "Исполнители"
    override val filterAlbums = "Альбомы"
    override val filterPlaylists = "Плейлисты"
    override val artistsCaps = "ИСПОЛНИТЕЛИ"
    override val tracksCaps = "ТРЕКИ"
    override val albumsCaps = "АЛЬБОМЫ"
    override val playlistsCaps = "ПЛЕЙЛИСТЫ"
    override val waveByTrackDesc = "Волна по треку"
    override val artistCaps = "ИСПОЛНИТЕЛЬ"
    override val waveByArtistCta = "Волна по артисту"
    override val albumsAndSinglesTitle = "Альбомы и синглы"
    override val tracksTitle = "Треки"
    override val loadMoreTracks = "Загрузить ещё треки"
    override val similarArtistsTitle = "Похожие исполнители"
    override val waveTunerMood = "Настроение"
    override val waveTunerRecSettings = "Настройки рекомендаций"
    override val moodAny = "Любое"
    override val moodActive = "Бодрое"
    override val moodFun = "Весёлое"
    override val moodCalm = "Спокойное"
    override val moodSad = "Грустное"
    override val waveTunerDiversity = "Характер"
    override val divAuto = "Авто"
    override val divFavorite = "Любимое"
    override val divPopular = "Популярное"
    override val divDiscover = "Незнакомое"
    override val waveTunerVocalLang = "Язык вокала"
    override val vocalAny = "Любой"
    override val vocalRussian = "Русский"
    override val vocalForeign = "Иностранный"
    override val vocalInstrumental = "Без слов"
    override val recapTitle = "Итоги"
    override val statsCaps = "СТАТИСТИКА"
    override val topArtistsTitle = "Топ исполнителей"
    override val allCountPrefix = "Все"
    override val weightedStreamsHint = "Взвешенные прослушивания: сольный трек даёт 1.0, фит распределяется 0.7 / 0.3."
    override val artistColumn = "Исполнитель"
    override val streamsColumn = "Прослушивания"
    override val monthlyPlaysCaps = "ПРОСЛУШИВАНИЯ ПО МЕСЯЦАМ"
    override val noMonthlyStatsHint = "Послушайте трек в Platter или ЯМ, чтобы появилась помесячная статистика"
    override val statsMonthFull = "За месяц"
    override val statsYearFull = "За год"
    override val statsAllTimeFull = "За всё время"
    override val statsMonthShort = "мес"
    override val statsYearShort = "год"
    override val statsAllTimeShort = "всё"
    override val recapSlideTitles = listOf("Ритм", "Исполнитель", "Треки", "Постер")
    override val recapHeaderCaps = "ИТОГИ PLATTER"
    override val recapYourStats = "Ваша статистика"
    override val recapEmptyTitle = "Пока недостаточно прослушиваний"
    override val recapEmptyBody = "Послушайте треки в Platter или Яндекс Музыке, и здесь появятся ваши итоги."
    override val recapTimePrefix = "≈"
    override val recapMetricsTracks = "Треков"
    override val recapMetricsArtists = "Исполнителей"
    override val recapMetricsPeak = "Пик"
    override val recapMetricsDays = "Дней"
    override val recapMetricsVibe = "Вайб"
    override val recapMonthlyActivityCaps = "АКТИВНОСТЬ ПО МЕСЯЦАМ"
    override val recapNoArtistData = "Пока недостаточно данных об исполнителях"
    override val recapTopArtistCaps = "АРТИСТ №1"
    override val recapToArtist = "К артисту"
    override val recapWaveShort = "Волна"
    override val recapTopArtistsCaps = "ТОП ИСПОЛНИТЕЛЕЙ"
    override val recapNoTracksPeriod = "Пока нет прослушанных треков за период"
    override val recapTopTrackCaps = "ТРЕК №1"
    override val recapPlayCta = "Включить"
    override val recapTopTracksCaps = "ТОП ТРЕКОВ"
    override val recapCardReady = "Карточка готова!"
    override val recapCardShareHint = "Отправьте постер с итогами в любой мессенджер."
    override val recapCreatingPoster = "Создаём картинку…"
    override val recapShareCardCta = "Поделиться карточкой"
    override val recapNextCta = "Далее"
    override val recapShareCta = "Поделиться"
    override val recapPreparing = "Готовим…"
    override val recapShareChooserTitle = "Поделиться итогами Platter"
    override val recapWeightedStreamsLabel = "взвеш. прослушиваний"
    override val recapAllTimeRangeLabel = "За всё время в Platter и ЯМ"
    override val recapKeyTracksCaps = "ГЛАВНЫЕ ТРЕКИ"
    override val recapTopArtistLabel = "Топ артист"
    override val recapTopTrackLabel = "Топ трек"
    override val monthNamesShort = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    override val monthNamesFull = listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")
    override val addedToQueueMsg = "Добавлено в очередь"
    override val playingNextMsg = "Включим следующим"
    override val noArtistsForTrackMsg = "Исполнители трека не указаны"
    override val audioPermissionNeededMsg = "Нужен доступ к аудиофайлам для локальных треков"
    override val latestVersionInstalledMsg = "Установлена последняя версия"
    override val updateCheckFailedMsg = "Не удалось проверить обновления"
    override val statsClearedMsg = "Статистика прослушиваний очищена"
    override val statsClearFailedMsg = "Не удалось очистить статистику"
    override val playlistCreatedMsg = "Плейлист создан"
    override val playlistRenamedMsg = "Плейлист переименован"
    override val playlistDeletedMsg = "Плейлист удалён"
    override val syncFailedMsg = "Ошибка синхронизации"
    override val searchFailedMsg = "Ошибка поиска"
    override val artistLoadFailedMsg = "Не удалось загрузить исполнителя"
    override val playlistOpenFailedMsg = "Не удалось открыть плейлист"
    override val albumLikeFailedMsg = "Не удалось обновить лайк альбома"
    override val addTrackFailedMsg = "Ошибка добавления"
    override val removeTrackFailedMsg = "Не удалось удалить трек"
    override val updateDownloadFailedMsg = "Ошибка загрузки обновления"
    override val downloadFailedMsg = "Ошибка загрузки"
    override val shareTrackChooserTitle = "Поделиться треком"
}

val LocalPlatterStrings = staticCompositionLocalOf<PlatterStrings> { EnglishStrings }
