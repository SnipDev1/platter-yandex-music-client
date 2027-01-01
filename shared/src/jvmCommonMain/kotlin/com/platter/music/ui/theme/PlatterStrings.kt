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
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

fun resolveEffectiveLanguage(
    appLanguage: AppLanguage,
    locale: Locale = Locale.getDefault(),
): AppLanguage = when (appLanguage) {
    AppLanguage.ENGLISH -> AppLanguage.ENGLISH
    AppLanguage.RUSSIAN -> AppLanguage.RUSSIAN
    AppLanguage.UKRAINIAN -> AppLanguage.UKRAINIAN
    AppLanguage.SYSTEM -> when {
        locale.language.equals("uk", ignoreCase = true) -> AppLanguage.UKRAINIAN
        locale.language.equals("ru", ignoreCase = true) -> AppLanguage.RUSSIAN
        else -> AppLanguage.ENGLISH
    }
}

fun resolveStrings(
    appLanguage: AppLanguage,
    locale: Locale = Locale.getDefault(),
): PlatterStrings = when (resolveEffectiveLanguage(appLanguage, locale)) {
    AppLanguage.UKRAINIAN -> UkrainianStrings
    AppLanguage.RUSSIAN -> RussianStrings
    AppLanguage.ENGLISH, AppLanguage.SYSTEM -> EnglishStrings
}

@Immutable
interface PlatterStrings {
    val effectiveLanguage: AppLanguage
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
    val myWaveTunerSubtitle: String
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
    val coverAccentTitle: String
    val coverAccentSubtitle: String
    val languageSection: String
    val langSystem: String
    val langEnglish: String
    val langRussian: String
    val langUkrainian: String
    val glassStyleSection: String
    val glassFull: String
    val glassModerate: String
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
    val tiltLightingTitle: String
    val tiltLightingSubtitle: String
    val bpmDiscSpeedTitle: String
    val bpmDiscSpeedSubtitle: String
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
    val removeDislikeDesc: String
    val shuffleOnDesc: String
    val repeatOnDesc: String
    val coverDesc: String
    val downloadedBadgeDesc: String
    val notDownloadedDesc: String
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
    fun selectedCountLabel(count: Int): String
    val dropToQueueHint: String
    fun addedTracksToQueueMsg(count: Int): String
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
    // Repeat hold menu & queue controls
    val repeatTrackLabel: String
    val repeatListLabel: String
    val shuffleListLabel: String
    val reverseOrderLabel: String
    // Wave Presets
    val wavePresetsTitle: String
    val wavePresetSaveAction: String
    val wavePresetNamePlaceholder: String
    val wavePresetEmptyHint: String
    val wavePresetSavedMsg: String
    // Artist actions
    val artistLikeDesc: String
    val artistDislikeDesc: String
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
    val statsWeekFull: String
    val statsMonthFull: String
    val statsYearFull: String
    val statsAllTimeFull: String
    val statsWeekShort: String
    val statsMonthShort: String
    val statsYearShort: String
    val statsAllTimeShort: String
    val recapSlideTitles: List<String>
    val weekdayNamesShort: List<String>
    val recapStreakLabel: String
    val recapBestStreakLabel: String
    val recapAvgPerDayLabel: String
    val recapHoursHeaderCaps: String
    val recapWeekdaysHeaderCaps: String
    val recapPeakHourLabel: String
    val recapPeakDayLabel: String
    val recapDepthHeaderCaps: String
    val recapCompletionLabel: String
    val recapSkipsLabel: String
    val recapSessionsLabel: String
    val recapMarathonLabel: String
    val recapAvgDurationLabel: String
    val recapTopAlbumsCaps: String
    val recapDiscoveryCaps: String
    val recapNewTracksLabel: String
    val recapNewArtistsLabel: String
    val recapDiversityLabel: String
    val recapRepeatCaps: String
    val recapForgottenCaps: String
    val trackTotalTimeLabel: String
    val trackCompletionLabel: String
    val trackSkipsLabel: String
    val trackRankLabel: String
    val trackShareLabel: String
    val trackFirstPlayLabel: String
    val trackLastPlayLabel: String
    val trackPeakDayLabel: String
    val rztAvailableBadge: String
    val rztVerifyBadge: String
    val rztMenuAction: String
    val rztMenuVerifySub: String
    val rztTitle: String
    val rztScoreOutOf90: String
    val rztFlomasterScore: String
    val rztCommunityScore: String
    val rztCriteriaTitle: String
    val rztReviewsTitle: String
    val rztNoReviews: String
    val rztOpenOnSite: String
    val rztNativeTab: String
    val rztWebTab: String
    val rztAlbumMatchBadge: String
    val rztCaptchaHint: String
    val rztVerifyAction: String
    val rztNotFoundHint: String
    val rztLoadingHint: String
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
    val copyLinkAction: String
    val copiedShortLabel: String
    val playbackErrorPrefix: String
    val waveFindFailedMsg: String
    val waveStartFailedMsg: String
    val streamLoadFailedMsg: String
    fun formatTrackCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> {
                val word = when {
                    mod100 in 11..14 -> "треков"
                    mod10 == 1 -> "трек"
                    mod10 in 2..4 -> "трека"
                    else -> "треков"
                }
                "$count $word"
            }
            AppLanguage.UKRAINIAN -> {
                val word = when {
                    mod100 in 11..14 -> "треків"
                    mod10 == 1 -> "трек"
                    mod10 in 2..4 -> "треки"
                    else -> "треків"
                }
                "$count $word"
            }
            else -> if (absCount == 1) "$count track" else "$count tracks"
        }
    }

    fun formatPlaysWord(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> when {
                mod100 in 11..14 -> "прослушиваний"
                mod10 == 1 -> "прослушивание"
                mod10 in 2..4 -> "прослушивания"
                else -> "прослушиваний"
            }
            AppLanguage.UKRAINIAN -> when {
                mod100 in 11..14 -> "прослуховувань"
                mod10 == 1 -> "прослуховування"
                mod10 in 2..4 -> "прослуховування"
                else -> "прослуховувань"
            }
            else -> if (absCount == 1) "play" else "plays"
        }
    }

    fun formatListeningTime(totalMinutes: Int): String {
        if (totalMinutes <= 0) {
            return when (effectiveLanguage) {
                AppLanguage.RUSSIAN -> "0 мин"
                AppLanguage.UKRAINIAN -> "0 хв"
                else -> "0 min"
            }
        }
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> when {
                hours > 0 && mins > 0 -> "$hours ч $mins мин"
                hours > 0 -> "$hours ч"
                else -> "$mins мин"
            }
            AppLanguage.UKRAINIAN -> when {
                hours > 0 && mins > 0 -> "$hours год $mins хв"
                hours > 0 -> "$hours год"
                else -> "$mins хв"
            }
            else -> when {
                hours > 0 && mins > 0 -> "$hours h $mins min"
                hours > 0 -> "$hours h"
                else -> "$mins min"
            }
        }
    }

    fun statsPeriodShort(period: PlayStatsPeriod): String = when (period) {
        PlayStatsPeriod.WEEK -> statsWeekShort
        PlayStatsPeriod.MONTH -> statsMonthShort
        PlayStatsPeriod.YEAR -> statsYearShort
        PlayStatsPeriod.ALL_TIME -> statsAllTimeShort
    }

    fun statsPeriodFull(period: PlayStatsPeriod): String = when (period) {
        PlayStatsPeriod.WEEK -> statsWeekFull
        PlayStatsPeriod.MONTH -> statsMonthFull
        PlayStatsPeriod.YEAR -> statsYearFull
        PlayStatsPeriod.ALL_TIME -> statsAllTimeFull
    }

    fun formatDurationSecLabel(totalSec: Int): String {
        val m = totalSec / 60
        val s = totalSec % 60
        return "$m:${s.toString().padStart(2, '0')}"
    }

    fun languageLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.SYSTEM -> langSystem
        AppLanguage.ENGLISH -> langEnglish
        AppLanguage.RUSSIAN -> langRussian
        AppLanguage.UKRAINIAN -> langUkrainian
    }

    fun qualityLabel(quality: AudioQuality): String = when (quality) {
        AudioQuality.LOSSLESS -> qualityLossless
        AudioQuality.HIGH -> qualityHigh
        AudioQuality.NORMAL -> qualityNormal
    }

    fun crateTypeLabel(type: CrateType): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> when (type) {
            CrateType.MY_WAVE -> "МОЯ ВОЛНА"
            CrateType.CUSTOM_WAVE -> "ВОЛНА"
            CrateType.LIKES -> "МНЕ НРАВИТСЯ"
            CrateType.HISTORY -> "ИСТОРИЯ"
            CrateType.LOCAL_DEVICE -> "НА УСТРОЙСТВЕ"
            CrateType.LOCAL_PLAYLIST -> "ПЛЕЙЛИСТ"
            CrateType.SMART_PLAYLIST -> "ПОДБОРКА ЯНДЕКСА"
            CrateType.USER_PLAYLIST -> "ПЛЕЙЛИСТ"
            CrateType.ALBUM -> "АЛЬБОМ"
            CrateType.ARTIST -> "ИСПОЛНИТЕЛЬ"
            CrateType.OFFLINE -> "СКАЧАННЫЕ"
            CrateType.SEARCH -> "ПОИСК"
        }
        AppLanguage.UKRAINIAN -> when (type) {
            CrateType.MY_WAVE -> "МОЯ ХВИЛЯ"
            CrateType.CUSTOM_WAVE -> "ХВИЛЯ"
            CrateType.LIKES -> "МЕНІ ПОДОБАЄТЬСЯ"
            CrateType.HISTORY -> "ІСТОРІЯ"
            CrateType.LOCAL_DEVICE -> "НА ПРИСТРОЇ"
            CrateType.LOCAL_PLAYLIST -> "ПЛЕЙЛІСТ"
            CrateType.SMART_PLAYLIST -> "ПІДБІРКА ЯНДЕКСА"
            CrateType.USER_PLAYLIST -> "ПЛЕЙЛІСТ"
            CrateType.ALBUM -> "АЛЬБОМ"
            CrateType.ARTIST -> "ВИКОНАВЕЦЬ"
            CrateType.OFFLINE -> "ЗАВАНТАЖЕНІ"
            CrateType.SEARCH -> "ПОШУК"
        }
        else -> when (type) {
            CrateType.MY_WAVE -> "MY VIBE"
            CrateType.CUSTOM_WAVE -> "VIBE"
            CrateType.LIKES -> "LIKES"
            CrateType.HISTORY -> "HISTORY"
            CrateType.LOCAL_DEVICE -> "ON DEVICE"
            CrateType.LOCAL_PLAYLIST -> "PLAYLIST"
            CrateType.SMART_PLAYLIST -> "YANDEX MIX"
            CrateType.USER_PLAYLIST -> "PLAYLIST"
            CrateType.ALBUM -> "ALBUM"
            CrateType.ARTIST -> "ARTIST"
            CrateType.OFFLINE -> "DOWNLOADED"
            CrateType.SEARCH -> "SEARCH"
        }
    }

    fun playlistScopeYandex(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Яндекс"
        AppLanguage.UKRAINIAN -> "Яндекс"
        else -> "Yandex"
    }

    fun playlistScopeLocal(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "На устройстве"
        AppLanguage.UKRAINIAN -> "На пристрої"
        else -> "Local"
    }

    fun newLocalPlaylistCta(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Новый плейлист"
        AppLanguage.UKRAINIAN -> "Новий плейліст"
        else -> "New playlist"
    }

    fun recognizeLyricsBtn(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Распознать текст (AI)"
        AppLanguage.UKRAINIAN -> "Розпізнати текст (AI)"
        else -> "Recognize lyrics (AI)"
    }

    fun moodEffectsTitle(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Эффекты настроения трека"
        AppLanguage.UKRAINIAN -> "Ефекти настрою треку"
        else -> "Track mood atmosphere"
    }

    fun moodEffectsSubtitle(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Эффекты на экране плеера без смены цвета обложки. При активной новогодней теме она в приоритете, а серверный анализ продолжается"
        AppLanguage.UKRAINIAN -> "Ефекти на екрані плеєра без зміни кольору обкладинки. За активної новорічної теми вона в пріоритеті, а серверний аналіз триває"
        else -> "Player-screen atmosphere keeping cover accent colors. Holiday theme takes visual priority while server mood analysis continues"
    }

    fun recognizingLyricsStatus(progressPct: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Распознавание… $progressPct%"
        AppLanguage.UKRAINIAN -> "Розпізнавання… $progressPct%"
        else -> "Recognizing… $progressPct%"
    }

    fun whisperSectionTitle(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Автораспознавание текста (Whisper)"
        AppLanguage.UKRAINIAN -> "Авторозпізнавання тексту (Whisper)"
        else -> "Auto Lyrics Recognition (Whisper)"
    }

    fun whisperAutoToggleTitle(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Автораспознавание при открытии текста"
        AppLanguage.UKRAINIAN -> "Авторозпізнавання при відкритті тексту"
        else -> "Auto-recognize when opening lyrics"
    }

    fun whisperModelDownloadCta(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Скачать модель"
        AppLanguage.UKRAINIAN -> "Завантажити модель"
        else -> "Download model"
    }

    fun whisperModelDeleteCta(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Удалить"
        AppLanguage.UKRAINIAN -> "Видалити"
        else -> "Delete"
    }

    fun whisperModelInstalledLabel(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Установлена"
        AppLanguage.UKRAINIAN -> "Встановлена"
        else -> "Installed"
    }

    fun customLyricsTitle(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Custom Lyrics"
        AppLanguage.UKRAINIAN -> "Custom Lyrics"
        else -> "Custom Lyrics"
    }

    fun editLyricsAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Редактировать текст"
        AppLanguage.UKRAINIAN -> "Редагувати текст"
        else -> "Edit lyrics"
    }

    fun addLyricsManuallyAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Добавить текст вручную"
        AppLanguage.UKRAINIAN -> "Додати текст вручну"
        else -> "Add lyrics manually"
    }

    fun lyricsTabPlain(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Обычный текст"
        AppLanguage.UKRAINIAN -> "Звичайний текст"
        else -> "Plain text"
    }

    fun lyricsTabSynced(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Таймкоды"
        AppLanguage.UKRAINIAN -> "Таймкоди"
        else -> "Timecodes"
    }

    fun lyricsStampTimeAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Зафиксировать"
        AppLanguage.UKRAINIAN -> "Зафіксувати"
        else -> "Stamp time"
    }

    fun lyricsSaveMineAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранить себе"
        AppLanguage.UKRAINIAN -> "Зберегти собі"
        else -> "Save for me"
    }

    fun lyricsSaveAndPublishAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранить и опубликовать"
        AppLanguage.UKRAINIAN -> "Зберегти й опублікувати"
        else -> "Save & publish"
    }

    fun lyricsResetToOriginalAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сбросить к оригиналу"
        AppLanguage.UKRAINIAN -> "Скинути до оригіналу"
        else -> "Reset to original"
    }

    fun lyricsApplyAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Применить"
        AppLanguage.UKRAINIAN -> "Застосувати"
        else -> "Apply"
    }

    fun lyricsUseAsBaseAction(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Взять за основу"
        AppLanguage.UKRAINIAN -> "Взяти за основу"
        else -> "Use as base"
    }

    fun lyricsWriteOwnCta(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Написать свой вариант"
        AppLanguage.UKRAINIAN -> "Написати свій варіант"
        else -> "Write your own"
    }

    fun lyricsSourceMine(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Мой текст"
        AppLanguage.UKRAINIAN -> "Мій текст"
        else -> "My lyrics"
    }

    fun lyricsNoteLabel(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Комментарий (необязательно)"
        AppLanguage.UKRAINIAN -> "Коментар (необов'язково)"
        else -> "Note (optional)"
    }

    fun lyricsSyncedBadge(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Синхр."
        AppLanguage.UKRAINIAN -> "Синхр."
        else -> "Synced"
    }

    fun lyricsPlainBadge(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Текст"
        AppLanguage.UKRAINIAN -> "Текст"
        else -> "Plain"
    }

    fun lyricsEmptyCommunityHint(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Пока никто не опубликовал свой вариант для этого трека."
        AppLanguage.UKRAINIAN -> "Поки що ніхто не опублікував свій варіант для цього треку."
        else -> "No community lyrics published for this track yet."
    }

    fun lyricsPreparingServerMsg(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Подготовка аудио…"
        AppLanguage.UKRAINIAN -> "Підготовка аудіо…"
        else -> "Preparing audio…"
    }

    fun lyricsUploadingServerMsg(pct: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Загрузка на сервер… $pct%"
        AppLanguage.UKRAINIAN -> "Завантаження на сервер… $pct%"
        else -> "Uploading to server… $pct%"
    }

    fun formatEtaShort(seconds: Int): String {
        val s = seconds.coerceAtLeast(1)
        val m = s / 60
        val rem = s % 60
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> if (m > 0) "${m} мин ${rem} с" else "${rem} с"
            AppLanguage.UKRAINIAN -> if (m > 0) "${m} хв ${rem} с" else "${rem} с"
            else -> if (m > 0) "${m}m ${rem}s" else "${rem}s"
        }
    }

    fun lyricsQueueStatusMsg(position: Int, total: Int, etaSec: Int): String {
        val eta = formatEtaShort(etaSec)
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "В очереди: #$position из $total · ~$eta"
            AppLanguage.UKRAINIAN -> "У черзі: #$position з $total · ~$eta"
            else -> "Queued: #$position of $total · ~$eta"
        }
    }

    fun lyricsProcessingStatusMsg(pct: Int, etaSec: Int): String {
        val eta = formatEtaShort(etaSec)
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Распознавание… $pct% · ~$eta"
            AppLanguage.UKRAINIAN -> "Розпізнавання… $pct% · ~$eta"
            else -> "Recognizing… $pct% · ~$eta"
        }
    }

    fun lyricsSavedMsg(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Текст сохранен и синхронизирован"
        AppLanguage.UKRAINIAN -> "Текст збережено і синхронізовано"
        else -> "Lyrics saved & synced"
    }

    fun lyricsPublishedMsg(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Опубликовано в Custom Lyrics"
        AppLanguage.UKRAINIAN -> "Опубліковано в Custom Lyrics"
        else -> "Published to Custom Lyrics"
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
        badge.equals("Локальный", ignoreCase = true) ||
            badge.equals("Локальний", ignoreCase = true) ||
            badge.equals("Local", ignoreCase = true) -> localBadge
        badge.startsWith("Офлайн · ") -> offlineBadgePrefix + badge.removePrefix("Офлайн · ")
        badge.startsWith("Offline · ") -> offlineBadgePrefix + badge.removePrefix("Offline · ")
        else -> badge
    }

    fun monthShort(monthIndex: Int): String =
        monthNamesShort[(monthIndex - 1).coerceIn(0, monthNamesShort.lastIndex)]

    fun monthFull(monthIndex: Int): String =
        monthNamesFull[(monthIndex - 1).coerceIn(0, monthNamesFull.lastIndex)]

    fun vibeTitle(vibe: TimeOfDayVibe): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Утренний ритм"
            TimeOfDayVibe.DAY -> "Дневной поток"
            TimeOfDayVibe.EVENING -> "Вечерний винил"
            TimeOfDayVibe.NIGHT -> "Полуночный слушатель"
        }
        AppLanguage.UKRAINIAN -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Ранковий ритм"
            TimeOfDayVibe.DAY -> "Денний потік"
            TimeOfDayVibe.EVENING -> "Вечірній вініл"
            TimeOfDayVibe.NIGHT -> "Опівнічний слухач"
        }
        else -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Morning Rhythm"
            TimeOfDayVibe.DAY -> "Daytime Flow"
            TimeOfDayVibe.EVENING -> "Evening Vinyl"
            TimeOfDayVibe.NIGHT -> "Midnight Listener"
        }
    }

    fun vibeSubtitle(vibe: TimeOfDayVibe): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Чаще всего вы слушали музыку по утрам"
            TimeOfDayVibe.DAY -> "Основная активность приходилась на дневные часы"
            TimeOfDayVibe.EVENING -> "Больше всего треков звучало по вечерам"
            TimeOfDayVibe.NIGHT -> "Музыка сопровождала вас поздней ночью"
        }
        AppLanguage.UKRAINIAN -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Найчастіше ви слухали музику зранку"
            TimeOfDayVibe.DAY -> "Основна активність припадала на денні години"
            TimeOfDayVibe.EVENING -> "Найбільше треків звучало вечорами"
            TimeOfDayVibe.NIGHT -> "Музика супроводжувала вас пізньої ночі"
        }
        else -> when (vibe) {
            TimeOfDayVibe.MORNING -> "Most of your listening happened in the morning"
            TimeOfDayVibe.DAY -> "Your peak listening hours were during the day"
            TimeOfDayVibe.EVENING -> "Evening hours brought your heaviest rotation"
            TimeOfDayVibe.NIGHT -> "Late nights were your favorite time for music"
        }
    }

    fun formatPlaysCount(count: Int): String = "$count ${formatPlaysWord(count)}"

    fun formatDaysCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val word = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> when {
                mod100 in 11..14 -> "дней"
                mod10 == 1 -> "день"
                mod10 in 2..4 -> "дня"
                else -> "дней"
            }
            AppLanguage.UKRAINIAN -> when {
                mod100 in 11..14 -> "днів"
                mod10 == 1 -> "день"
                mod10 in 2..4 -> "дні"
                else -> "днів"
            }
            else -> if (absCount == 1) "day" else "days"
        }
        return "$count $word"
    }

    fun formatSessionsCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val word = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> when {
                mod100 in 11..14 -> "сессий"
                mod10 == 1 -> "сессия"
                mod10 in 2..4 -> "сессии"
                else -> "сессий"
            }
            AppLanguage.UKRAINIAN -> when {
                mod100 in 11..14 -> "сесій"
                mod10 == 1 -> "сесія"
                mod10 in 2..4 -> "сесії"
                else -> "сесій"
            }
            else -> if (absCount == 1) "session" else "sessions"
        }
        return "$count $word"
    }

    fun formatDayMonth(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val mIdx = (date.monthValue - 1).coerceIn(0, 11)
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> {
                val gen = listOf(
                    "января", "февраля", "марта", "апреля", "мая", "июня",
                    "июля", "августа", "сентября", "октября", "ноября", "декабря",
                )
                "${date.dayOfMonth} ${gen[mIdx]}"
            }
            AppLanguage.UKRAINIAN -> {
                val gen = listOf(
                    "січня", "лютого", "березня", "квітня", "травня", "червня",
                    "липня", "серпня", "вересня", "жовтня", "листопада", "грудня",
                )
                "${date.dayOfMonth} ${gen[mIdx]}"
            }
            else -> "${monthNamesShort.getOrElse(mIdx) { "" }} ${date.dayOfMonth}"
        }
    }

    fun formatSeasonName(seasonIndex: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> when (seasonIndex) {
            0 -> "Зима"
            1 -> "Весна"
            2 -> "Лето"
            else -> "Осень"
        }
        AppLanguage.UKRAINIAN -> when (seasonIndex) {
            0 -> "Зима"
            1 -> "Весна"
            2 -> "Літо"
            else -> "Осінь"
        }
        else -> when (seasonIndex) {
            0 -> "Winter"
            1 -> "Spring"
            2 -> "Summer"
            else -> "Autumn"
        }
    }

    fun formatRecapTimePhrase(minutes: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "≈ ${formatListeningTime(minutes)} с музыкой"
        AppLanguage.UKRAINIAN -> "≈ ${formatListeningTime(minutes)} з музикою"
        else -> "≈ ${formatListeningTime(minutes)} listening"
    }

    fun formatArtistCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        return when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> {
                val word = when {
                    mod100 in 11..14 -> "артистов"
                    mod10 == 1 -> "артист"
                    mod10 in 2..4 -> "артиста"
                    else -> "артистов"
                }
                "$count $word"
            }
            AppLanguage.UKRAINIAN -> {
                val word = when {
                    mod100 in 11..14 -> "артистів"
                    mod10 == 1 -> "артист"
                    mod10 in 2..4 -> "артисти"
                    else -> "артистів"
                }
                "$count $word"
            }
            else -> if (absCount == 1) "$count artist" else "$count artists"
        }
    }

    fun formatRecapPosterHeroSub(minutes: Int, uniqueTracks: Int, uniqueArtists: Int): String =
        "≈ ${formatListeningTime(minutes)} · ${formatTrackCount(uniqueTracks)} · ${formatArtistCount(uniqueArtists)}"

    val desktopSettingsSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Десктоп"
            AppLanguage.UKRAINIAN -> "Десктоп"
            else -> "Desktop"
        }

    val minimizeToTrayTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сворачивать в системный трей"
            AppLanguage.UKRAINIAN -> "Згортати в системний трей"
            else -> "Minimize to system tray"
        }

    val minimizeToTraySubtitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "При закрытии окна продолжать воспроизведение в фоне"
            AppLanguage.UKRAINIAN -> "При закритті вікна продовжувати відтворення у фоні"
            else -> "Keep playing in background when closing the window"
        }

    val autoSyncDevicesTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Синхронизация между устройствами"
            AppLanguage.UKRAINIAN -> "Синхронізація між пристроями"
            else -> "Cross-device sync"
        }

    val autoSyncDevicesSubtitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показывать в реальном времени, что играет на другом устройстве"
            AppLanguage.UKRAINIAN -> "Показувати в реальному часі, що грає на іншому пристрої"
            else -> "Mirror playback from your other device in real time without audio"
        }

    fun playingOnDeviceLabel(deviceName: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Воспроизводится на $deviceName"
        AppLanguage.UKRAINIAN -> "Відтворюється на $deviceName"
        else -> "Playing on $deviceName"
    }

    fun pausedOnDeviceLabel(deviceName: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "На паузе · $deviceName"
        AppLanguage.UKRAINIAN -> "На паузі · $deviceName"
        else -> "Paused · $deviceName"
    }

    val playHereAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Слушать здесь"
            AppLanguage.UKRAINIAN -> "Слухати тут"
            else -> "Listen here"
        }

    val otherDeviceFallback: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "другом устройстве"
            AppLanguage.UKRAINIAN -> "іншому пристрої"
            else -> "another device"
        }

    val volumeLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Громкость"
            AppLanguage.UKRAINIAN -> "Гучність"
            else -> "Volume"
        }

    val muteLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Выключить звук"
            AppLanguage.UKRAINIAN -> "Вимкнути звук"
            else -> "Mute"
        }

    val unmuteLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Включить звук"
            AppLanguage.UKRAINIAN -> "Увімкнути звук"
            else -> "Unmute"
        }

    val localMusicFoldersTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Папки с локальной музыкой"
            AppLanguage.UKRAINIAN -> "Папки з локальною музикою"
            else -> "Local music folders"
        }

    val addFolderAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить папку"
            AppLanguage.UKRAINIAN -> "Додати папку"
            else -> "Add folder"
        }

    val openInBrowserFallback: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Открыть в браузере"
            AppLanguage.UKRAINIAN -> "Відкрити у браузері"
            else -> "Open in browser"
        }

    val jcefPreparingMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Подготовка встроенного браузера Яндекс ID…"
            AppLanguage.UKRAINIAN -> "Підготовка вбудованого браузера Яндекс ID…"
            else -> "Preparing built-in Yandex ID browser…"
        }

    val jcefUnavailableMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Не удалось запустить встроенный браузер. Войдите через системный браузер и вставьте ссылку/токен ниже."
            AppLanguage.UKRAINIAN -> "Не вдалося запустити вбудований браузер. Увійдіть через системний браузер і вставте посилання/токен нижче."
            else -> "Could not start embedded browser. Sign in via system browser and paste redirect URL/token below."
        }

    val desktopUpdateOpenedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Открыта страница релиза для обновления"
            AppLanguage.UKRAINIAN -> "Відкрито сторінку релізу для оновлення"
            else -> "Opened release download page"
        }

    val trayShowLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показать окно"
            AppLanguage.UKRAINIAN -> "Показати вікно"
            else -> "Show Platter"
        }

    val trayHideLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "скрыть в трей"
            AppLanguage.UKRAINIAN -> "згорнути в трей"
            else -> "hide to tray"
        }

    val trayExitLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Выход"
            AppLanguage.UKRAINIAN -> "Вихід"
            else -> "Exit"
        }

    fun recapSavedDesktopMsg(path: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Постер сохранён: $path"
        AppLanguage.UKRAINIAN -> "Постер збережено: $path"
        else -> "Poster saved: $path"
    }

    fun formatArtistStreamsLine(formattedCount: String, sharePercent: Int): String =
        "$formattedCount $recapWeightedStreamsLabel · $sharePercent%"

    fun localizedPeriodRange(period: PlayStatsPeriod, rawLabel: String): String {
        if (period == PlayStatsPeriod.ALL_TIME) return recapAllTimeRangeLabel
        if (effectiveLanguage == AppLanguage.RUSSIAN) return rawLabel
        var out = rawLabel
        val replacements = if (effectiveLanguage == AppLanguage.UKRAINIAN) {
            listOf(
                "января" to "січня",
                "февраля" to "лютого",
                "марта" to "березня",
                "апреля" to "квітня",
                "мая" to "травня",
                "июня" to "червня",
                "июля" to "липня",
                "августа" to "серпня",
                "сентября" to "вересня",
                "октября" to "жовтня",
                "ноября" to "листопада",
                "декабря" to "грудня",
            )
        } else {
            listOf(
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
        }
        replacements.forEach { (ru, target) -> out = out.replace(ru, target, ignoreCase = true) }
        return out
    }

    fun shuffleModeLabel(enabled: Boolean): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> if (enabled) "Перемешать: Вкл" else "Перемешать"
        AppLanguage.UKRAINIAN -> if (enabled) "Перемішати: Увімк" else "Перемішати"
        else -> if (enabled) "Shuffle: On" else "Shuffle"
    }

    fun repeatModeLabel(mode: RepeatMode): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> when (mode) {
            RepeatMode.OFF -> "Повтор: Выкл"
            RepeatMode.ALL -> "Повтор: Всё"
            RepeatMode.ONE -> "Повтор: Трек"
        }
        AppLanguage.UKRAINIAN -> when (mode) {
            RepeatMode.OFF -> "Повтор: Вимк"
            RepeatMode.ALL -> "Повтор: Усе"
            RepeatMode.ONE -> "Повтор: Трек"
        }
        else -> when (mode) {
            RepeatMode.OFF -> "Repeat: Off"
            RepeatMode.ALL -> "Repeat: All"
            RepeatMode.ONE -> "Repeat: Track"
        }
    }

    fun addedToPlaylistMsg(playlistTitle: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Трек добавлен в «$playlistTitle»"
        AppLanguage.UKRAINIAN -> "Трек додано до «$playlistTitle»"
        else -> "Added to \"$playlistTitle\""
    }

    fun downloadingNamedMsg(title: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Скачивание «$title»…"
        AppLanguage.UKRAINIAN -> "Завантаження «$title»…"
        else -> "Downloading \"$title\"…"
    }

    fun downloadingCountMsg(count: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Скачивание ($count)…"
        AppLanguage.UKRAINIAN -> "Завантаження ($count)…"
        else -> "Downloading ($count)…"
    }

    fun playlistCreatedNamedMsg(title: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Плейлист «$title» создан"
        AppLanguage.UKRAINIAN -> "Плейліст «$title» створено"
        else -> "Playlist \"$title\" created"
    }

    fun playlistCreateFailedMsg(): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ошибка создания"
        AppLanguage.UKRAINIAN -> "Помилка створення"
        else -> "Failed to create playlist"
    }

    fun updateAvailableMsg(tagName: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Доступно обновление $tagName"
        AppLanguage.UKRAINIAN -> "Доступне оновлення $tagName"
        else -> "Update $tagName available"
    }

    fun updateDownloadingPctMsg(percent: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Скачивание: $percent%"
        AppLanguage.UKRAINIAN -> "Завантаження: $percent%"
        else -> "Downloading: $percent%"
    }

    fun queuePositionSubline(currentIndex: Int, totalCount: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Трек ${(currentIndex + 1).coerceAtLeast(1)} из $totalCount"
        AppLanguage.UKRAINIAN -> "Трек ${(currentIndex + 1).coerceAtLeast(1)} з $totalCount"
        else -> "Track ${(currentIndex + 1).coerceAtLeast(1)} of $totalCount"
    }

    val roomTitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Совместная комната"
        AppLanguage.UKRAINIAN -> "Спільна кімната"
        else -> "Listening Room"
    }

    val roomSubtitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Слушайте одну пластинку с друзьями синхронно"
        AppLanguage.UKRAINIAN -> "Слухайте одну платівку з друзями синхронно"
        else -> "Listen to the exact same beat together in real time"
    }

    val roomNicknameLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ваше имя в комнате"
        AppLanguage.UKRAINIAN -> "Ваше ім'я в кімнаті"
        else -> "Display name"
    }

    val roomSaveNameAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранить"
        AppLanguage.UKRAINIAN -> "Зберегти"
        else -> "Save"
    }

    val roomCreateSection: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Создать комнату"
        AppLanguage.UKRAINIAN -> "Створити кімнату"
        else -> "Create a room"
    }

    val roomCreateAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Открыть комнату"
        AppLanguage.UKRAINIAN -> "Відкрити кімнату"
        else -> "Start listening room"
    }

    val roomJoinSection: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Присоединиться"
        AppLanguage.UKRAINIAN -> "Приєднатися"
        else -> "Join a room"
    }

    val roomCodeHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Код комнаты или ссылка"
        AppLanguage.UKRAINIAN -> "Код кімнати або посилання"
        else -> "Room code or invite link"
    }

    val roomJoinAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Войти в комнату"
        AppLanguage.UKRAINIAN -> "Увійти в кімнату"
        else -> "Join room"
    }

    val roomAllowGuestsQueueLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Разрешить гостям добавлять треки в очередь"
        AppLanguage.UKRAINIAN -> "Дозволити гостям додавати треки в чергу"
        else -> "Allow guests to add tracks to queue"
    }

    val roomGuestsQueueAllowedHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Гости могут добавлять треки в очередь"
        AppLanguage.UKRAINIAN -> "Гості можуть додавати треки в чергу"
        else -> "Guests can add tracks to queue"
    }

    val roomGuestsQueueLockedHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Только хост управляет очередью"
        AppLanguage.UKRAINIAN -> "Лише хост керує чергою"
        else -> "Only the host can edit the queue"
    }

    val roomPermissionsSectionLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Права гостей по умолчанию"
        AppLanguage.UKRAINIAN -> "Права гостей за замовчуванням"
        else -> "Default guest permissions"
    }

    val roomExtraPermissionsExpandLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Расширенные права гостей"
        AppLanguage.UKRAINIAN -> "Розширені права гостей"
        else -> "More guest permissions"
    }

    val roomMyRightsHeader: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ваши права"
        AppLanguage.UKRAINIAN -> "Ваші права"
        else -> "Your permissions"
    }

    val roomNoExtraRightsHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Только прослушивание"
        AppLanguage.UKRAINIAN -> "Лише прослуховування"
        else -> "Listen only"
    }

    val roomCustomRightsBadge: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Особые"
        AppLanguage.UKRAINIAN -> "Особливі"
        else -> "Custom"
    }

    val roomManagePermissionsAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Права"
        AppLanguage.UKRAINIAN -> "Права"
        else -> "Rights"
    }

    val roomOverrideAutoLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Авто"
        AppLanguage.UKRAINIAN -> "Авто"
        else -> "Auto"
    }

    val roomOverrideAllowLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Разрешить"
        AppLanguage.UKRAINIAN -> "Дозволити"
        else -> "Allow"
    }

    val roomOverrideDenyLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Запретить"
        AppLanguage.UKRAINIAN -> "Заборонити"
        else -> "Deny"
    }

    val roomGrantAllAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Выдать все"
        AppLanguage.UKRAINIAN -> "Видати всі"
        else -> "Allow all"
    }

    val roomResetOverridesAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сбросить в Авто"
        AppLanguage.UKRAINIAN -> "Скинути в Авто"
        else -> "Reset to Auto"
    }

    val roomDoneAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Готово"
        AppLanguage.UKRAINIAN -> "Готово"
        else -> "Done"
    }

    fun roomParticipantPermissionsTitle(name: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Права: $name"
        AppLanguage.UKRAINIAN -> "Права: $name"
        else -> "Permissions: $name"
    }

    fun roomPermissionLabel(permission: com.platter.music.playback.RoomPermission): String = when (permission) {
        com.platter.music.playback.RoomPermission.ENQUEUE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавлять треки в очередь"
            AppLanguage.UKRAINIAN -> "Додавати треки в чергу"
            else -> "Add tracks to queue"
        }
        com.platter.music.playback.RoomPermission.PLAYBACK -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Пауза, пуск и перемотка"
            AppLanguage.UKRAINIAN -> "Пауза, пуск і перемотування"
            else -> "Play, pause and seek"
        }
        com.platter.music.playback.RoomPermission.SKIP -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Переключать треки"
            AppLanguage.UKRAINIAN -> "Перемикати треки"
            else -> "Skip and select tracks"
        }
        com.platter.music.playback.RoomPermission.EDIT_QUEUE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Редактировать очередь, повтор и перемешивание"
            AppLanguage.UKRAINIAN -> "Редагувати чергу, повтор і перемішування"
            else -> "Edit queue, repeat and shuffle"
        }
        com.platter.music.playback.RoomPermission.CHANGE_SOURCE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Менять альбом, плейлист или Волну"
            AppLanguage.UKRAINIAN -> "Змінювати альбом, плейлист або Хвилю"
            else -> "Change album, playlist or Wave"
        }
    }

    fun roomPermissionShortBadge(permission: com.platter.music.playback.RoomPermission): String = when (permission) {
        com.platter.music.playback.RoomPermission.ENQUEUE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Очередь"
            AppLanguage.UKRAINIAN -> "Черга"
            else -> "Queue"
        }
        com.platter.music.playback.RoomPermission.PLAYBACK -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Плеер"
            AppLanguage.UKRAINIAN -> "Плеєр"
            else -> "Playback"
        }
        com.platter.music.playback.RoomPermission.SKIP -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Перекл."
            AppLanguage.UKRAINIAN -> "Перем."
            else -> "Skip"
        }
        com.platter.music.playback.RoomPermission.EDIT_QUEUE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Редакт."
            AppLanguage.UKRAINIAN -> "Редаг."
            else -> "Edit"
        }
        com.platter.music.playback.RoomPermission.CHANGE_SOURCE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Волна/альбом"
            AppLanguage.UKRAINIAN -> "Хвиля/альбом"
            else -> "Source"
        }
    }

    fun formatRoomPermissionsBadges(perms: com.platter.music.playback.RoomPermissions): List<String> =
        com.platter.music.playback.RoomPermission.entries
            .filter { perms.isAllowed(it) }
            .map { roomPermissionShortBadge(it) }

    val roomShareInviteAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Поделиться ссылкой"
        AppLanguage.UKRAINIAN -> "Поділитися посиланням"
        else -> "Share link"
    }

    val roomCopyCodeAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Код скопирован"
        AppLanguage.UKRAINIAN -> "Код скопійовано"
        else -> "Code copied"
    }

    val copyLyricsAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Копировать"
        AppLanguage.UKRAINIAN -> "Копіювати"
        else -> "Copy"
    }

    val lyricsCopiedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Скопировано"
        AppLanguage.UKRAINIAN -> "Скопійовано"
        else -> "Copied"
    }

    val lyricsSelectHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Удерживайте текст, чтобы выделить фрагмент"
        AppLanguage.UKRAINIAN -> "Утримуйте текст, щоб виділити фрагмент"
        else -> "Long-press text to select a fragment"
    }

    val lyricsShareAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Поделиться текстом"
        AppLanguage.UKRAINIAN -> "Поділитися текстом"
        else -> "Share lyrics"
    }

    val lyricsShareSelectTitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Выберите строки"
        AppLanguage.UKRAINIAN -> "Виберіть рядки"
        else -> "Select Lyrics"
    }

    fun lyricsLinesSelectedCount(count: Int, max: Int = 5): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> if (count >= max) "Выбрано $count (максимум)" else "Выбрано строк: $count из $max"
        AppLanguage.UKRAINIAN -> if (count >= max) "Вибрано $count (максимум)" else "Вибрано рядків: $count з $max"
        else -> if (count >= max) "$count lines selected (max)" else "$count / $max lines selected"
    }

    val lyricsShareContinue: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Продолжить"
        AppLanguage.UKRAINIAN -> "Продовжити"
        else -> "Continue"
    }

    val lyricsShareEditAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Изменить строки"
        AppLanguage.UKRAINIAN -> "Змінити рядки"
        else -> "Edit lyrics"
    }

    val lyricsShareModeSong: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Трек"
        AppLanguage.UKRAINIAN -> "Трек"
        else -> "Song"
    }

    val lyricsShareModeLyrics: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Текст"
        AppLanguage.UKRAINIAN -> "Текст"
        else -> "Lyrics"
    }

    val lyricsShareTabBackground: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Фон"
        AppLanguage.UKRAINIAN -> "Фон"
        else -> "Background"
    }

    val lyricsShareTabStickers: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Стикеры"
        AppLanguage.UKRAINIAN -> "Стікери"
        else -> "Stickers"
    }

    val lyricsShareTabStyle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Стиль"
        AppLanguage.UKRAINIAN -> "Стиль"
        else -> "Style"
    }

    val lyricsShareCustomPhoto: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Своё фото"
        AppLanguage.UKRAINIAN -> "Своє фото"
        else -> "Photo"
    }

    val lyricsShareClearStickers: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Очистить"
        AppLanguage.UKRAINIAN -> "Очистити"
        else -> "Clear"
    }

    val lyricsShareAlignLeft: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Слева"
        AppLanguage.UKRAINIAN -> "Ліворуч"
        else -> "Left"
    }

    val lyricsShareAlignCenter: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "По центру"
        AppLanguage.UKRAINIAN -> "По центру"
        else -> "Center"
    }

    val lyricsShareSizeLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Размер текста"
        AppLanguage.UKRAINIAN -> "Розмір тексту"
        else -> "Text size"
    }

    val lyricsShareDimLabel: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Затемнение фона"
        AppLanguage.UKRAINIAN -> "Затемнення фону"
        else -> "Photo dim"
    }

    val lyricsShareCopyLink: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ссылка"
        AppLanguage.UKRAINIAN -> "Посилання"
        else -> "Copy link"
    }

    val lyricsShareLinkCopied: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ссылка скопирована"
        AppLanguage.UKRAINIAN -> "Посилання скопійовано"
        else -> "Link copied"
    }

    val lyricsShareSaveAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранить"
        AppLanguage.UKRAINIAN -> "Зберегти"
        else -> "Save"
    }

    val lyricsShareSendAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Поделиться"
        AppLanguage.UKRAINIAN -> "Поділитися"
        else -> "Share"
    }

    fun lyricsCardSavedMsg(path: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранено: $path"
        AppLanguage.UKRAINIAN -> "Збережено: $path"
        else -> "Saved: $path"
    }

    fun lyricsCardSavedDesktopMsg(path: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сохранено и скопировано: $path"
        AppLanguage.UKRAINIAN -> "Збережено та скопійовано: $path"
        else -> "Saved & copied: $path"
    }

    val lyricsCardExportFailedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Не удалось создать карточку"
        AppLanguage.UKRAINIAN -> "Не вдалося створити картку"
        else -> "Failed to export card"
    }

    val lyricsShareSongSubtitlePrefix: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Трек"
        AppLanguage.UKRAINIAN -> "Трек"
        else -> "Song"
    }

    val lyricsShareStickersHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Перетаскивайте стикеры прямо по карточке"
        AppLanguage.UKRAINIAN -> "Перетягуйте стікери прямо по картці"
        else -> "Drag stickers across the card"
    }

    val likedHeartsBackgroundTitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Сердечки от лайков на фоне"
        AppLanguage.UKRAINIAN -> "Сердечка від лайків на фоні"
        else -> "Liked hearts on background"
    }

    val likedHeartsBackgroundSubtitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Показывать летающие сердечки для лайкнутых треков"
        AppLanguage.UKRAINIAN -> "Показувати літаючі сердечка для вподобаних треків"
        else -> "Show floating hearts for liked tracks"
    }

    val topMoodTitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Основное настроение"
        AppLanguage.UKRAINIAN -> "Основний настрій"
        else -> "Top Mood"
    }

    val topMoodSubtitle: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "По прослушанным трекам"
        AppLanguage.UKRAINIAN -> "За прослуханими треками"
        else -> "Based on your listens"
    }

    val topMoodDetailsAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Подробнее"
        AppLanguage.UKRAINIAN -> "Детальніше"
        else -> "Details"
    }

    fun topMoodMethodSummary(plays: Int, tracks: Int, aiCount: Int, autoCount: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Посчитано по $plays просл. ($tracks трек.): $aiCount через AI, $autoCount по названию и ритму"
        AppLanguage.UKRAINIAN -> "Пораховано за $plays просл. ($tracks трек.): $aiCount через AI, $autoCount за назвою і ритмом"
        else -> "Based on $plays plays ($tracks tracks): $aiCount via AI, $autoCount by title & rhythm"
    }

    fun moodSourceBadge(source: String): String = when (source) {
        "groq", "groq_meta" -> "AI"
        else -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Авто"
            AppLanguage.UKRAINIAN -> "Авто"
            else -> "Auto"
        }
    }

    fun trackMoodLabel(mood: com.platter.music.domain.model.TrackMood): String = when (mood) {
        com.platter.music.domain.model.TrackMood.MELANCHOLIC_RAIN -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Грустный"
            AppLanguage.UKRAINIAN -> "Сумний"
            else -> "Sad"
        }
        com.platter.music.domain.model.TrackMood.GOLDEN_HOUR -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Ностальгический"
            AppLanguage.UKRAINIAN -> "Ностальгічний"
            else -> "Nostalgic"
        }
        com.platter.music.domain.model.TrackMood.EUPHORIC_ELECTRIC -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Весёлый"
            AppLanguage.UKRAINIAN -> "Веселий"
            else -> "Happy"
        }
        com.platter.music.domain.model.TrackMood.DARK_RAGE -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Агрессивный"
            AppLanguage.UKRAINIAN -> "Агресивний"
            else -> "Intense"
        }
        com.platter.music.domain.model.TrackMood.COSMIC_AMBIENT -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Мечтательный"
            AppLanguage.UKRAINIAN -> "Мрійливий"
            else -> "Dreamy"
        }
        com.platter.music.domain.model.TrackMood.CITY_BOKEH -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Спокойный"
            AppLanguage.UKRAINIAN -> "Спокійний"
            else -> "Chill"
        }
        com.platter.music.domain.model.TrackMood.TENDER_BLOSSOM -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Романтичный"
            AppLanguage.UKRAINIAN -> "Романтичний"
            else -> "Romantic"
        }
        com.platter.music.domain.model.TrackMood.STORMY_DRAMA -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Драматичный"
            AppLanguage.UKRAINIAN -> "Драматичний"
            else -> "Dramatic"
        }
        com.platter.music.domain.model.TrackMood.COZY_HEARTH -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Уютный"
            AppLanguage.UKRAINIAN -> "Затишний"
            else -> "Cozy"
        }
        com.platter.music.domain.model.TrackMood.MYSTIC_AURORA -> when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Загадочный"
            AppLanguage.UKRAINIAN -> "Загадковий"
            else -> "Mysterious"
        }
    }

    val roomHostBadge: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Хост"
        AppLanguage.UKRAINIAN -> "Хост"
        else -> "Host"
    }

    val roomYouBadge: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Вы"
        AppLanguage.UKRAINIAN -> "Ви"
        else -> "You"
    }

    val roomOfflineBadge: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Офлайн"
        AppLanguage.UKRAINIAN -> "Офлайн"
        else -> "Offline"
    }

    val roomMakeHostAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Передать хоста"
        AppLanguage.UKRAINIAN -> "Передати хоста"
        else -> "Make host"
    }

    val roomCloseAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Закрыть комнату"
        AppLanguage.UKRAINIAN -> "Закрити кімнату"
        else -> "Close room"
    }

    val roomLeaveAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Выйти из комнаты"
        AppLanguage.UKRAINIAN -> "Вийти з кімнати"
        else -> "Leave room"
    }

    val roomParticipantsHeader: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Участники"
        AppLanguage.UKRAINIAN -> "Учасники"
        else -> "Listeners"
    }

    val roomStatusConnected: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Синхронизировано"
        AppLanguage.UKRAINIAN -> "Синхронізовано"
        else -> "Synced"
    }

    val roomStatusPreparing: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Ожидание буфера…"
        AppLanguage.UKRAINIAN -> "Очікування буфера…"
        else -> "Syncing start…"
    }

    val roomStatusConnecting: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Подключение…"
        AppLanguage.UKRAINIAN -> "Підключення…"
        else -> "Connecting…"
    }

    val roomStatusReconnecting: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Переподключение…"
        AppLanguage.UKRAINIAN -> "Перепідключення…"
        else -> "Reconnecting…"
    }

    val roomGuestControlledBadge: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Управляет хост"
        AppLanguage.UKRAINIAN -> "Керує хост"
        else -> "Host controls playback"
    }

    val roomLocalTrackBlockedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Локальные файлы недоступны в совместной комнате"
        AppLanguage.UKRAINIAN -> "Локальні файли недоступні у спільній кімнаті"
        else -> "Local files are unavailable in listening rooms"
    }

    val roomGuestControlsLockedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Воспроизведением управляет хост комнаты"
        AppLanguage.UKRAINIAN -> "Відтворенням керує хост кімнати"
        else -> "Only the room host controls playback"
    }

    val roomGuestQueueDisabledMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Хост отключил добавление треков гостями"
        AppLanguage.UKRAINIAN -> "Хост вимкнув додавання треків гостями"
        else -> "Host disabled guest track queueing"
    }

    val roomNotFoundMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Комната не найдена или уже закрыта"
        AppLanguage.UKRAINIAN -> "Кімнату не знайдено або вже закрито"
        else -> "Room not found or already closed"
    }

    val roomInvalidCodeMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Введите 6-значный код или ссылку комнаты"
        AppLanguage.UKRAINIAN -> "Введіть 6-значний код або посилання кімнати"
        else -> "Enter a 6-character code or invite link"
    }

    val roomScanQrAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Войти по QR-коду"
        AppLanguage.UKRAINIAN -> "Увійти за QR-кодом"
        else -> "Scan QR code"
    }

    val roomShowQrAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "QR-код комнаты"
        AppLanguage.UKRAINIAN -> "QR-код кімнати"
        else -> "Room QR code"
    }

    val roomQrNotRecognizedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "QR-код комнаты не распознан"
        AppLanguage.UKRAINIAN -> "QR-код кімнати не розпізнано"
        else -> "Could not recognize a room QR code"
    }

    val roomQrPickImageAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Выбрать фото"
        AppLanguage.UKRAINIAN -> "Обрати фото"
        else -> "Choose image"
    }

    val roomQrPasteClipboardAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Вставить из буфера"
        AppLanguage.UKRAINIAN -> "Вставити з буфера"
        else -> "Paste from clipboard"
    }

    val roomQrCameraPermissionMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Разрешите доступ к камере для сканирования QR-кода комнаты"
        AppLanguage.UKRAINIAN -> "Дозвольте доступ до камери для сканування QR-коду кімнати"
        else -> "Allow camera access to scan a room QR code"
    }

    val roomQrAllowCameraAction: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Разрешить камеру"
        AppLanguage.UKRAINIAN -> "Дозволити камеру"
        else -> "Allow camera"
    }

    val roomQrScannerHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Наведите камеру на QR-код комнаты"
        AppLanguage.UKRAINIAN -> "Наведіть камеру на QR-код кімнати"
        else -> "Point the camera at a room QR code"
    }

    val roomQrDesktopHint: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Выберите файл с QR-кодом или вставьте скриншот из буфера обмена"
        AppLanguage.UKRAINIAN -> "Оберіть файл із QR-кодом або вставте скріншот з буфера обміну"
        else -> "Choose a QR image file or paste a screenshot from clipboard"
    }

    val roomClosedHostLeftMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Комната закрыта хостом"
        AppLanguage.UKRAINIAN -> "Кімнату закрито хостом"
        else -> "Room was closed by the host"
    }

    val roomClosedHostTimeoutMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Комната закрыта: хост не вернулся в течение 30 сек"
        AppLanguage.UKRAINIAN -> "Кімнату закрито: хост не повернувся протягом 30 сек"
        else -> "Room closed: host did not reconnect within 30s"
    }

    fun roomHostOfflineBannerMsg(secondsRemaining: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Хост отключился — комната закроется через ${secondsRemaining}с"
        AppLanguage.UKRAINIAN -> "Хост відключився — кімната закриється через ${secondsRemaining}с"
        else -> "Host disconnected — room closes in ${secondsRemaining}s"
    }

    fun roomHostTransferredMsg(newHostName: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Права хоста переданы: $newHostName"
        AppLanguage.UKRAINIAN -> "Права хоста передано: $newHostName"
        else -> "Host rights transferred to $newHostName"
    }

    fun roomGuestEnqueuedMsg(actor: String, trackTitle: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "$actor добавил(а) «$trackTitle»"
        AppLanguage.UKRAINIAN -> "$actor додав(ла) «$trackTitle»"
        else -> "$actor queued \"$trackTitle\""
    }

    val roomPermissionDeniedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Недостаточно прав для этого действия в комнате"
        AppLanguage.UKRAINIAN -> "Недостатньо прав для цієї дії в кімнаті"
        else -> "You don't have permission for this room action"
    }

    fun roomRemoteSourceChangedMsg(actor: String, sourceTitle: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> if (sourceTitle.isNotBlank()) "$actor включил(а): $sourceTitle" else "$actor сменил(а) музыку"
        AppLanguage.UKRAINIAN -> if (sourceTitle.isNotBlank()) "$actor увімкнув(ла): $sourceTitle" else "$actor змінив(ла) музику"
        else -> if (sourceTitle.isNotBlank()) "$actor started: $sourceTitle" else "$actor changed the music"
    }

    fun roomPermissionsUpdatedMsg(rawKeys: String): String {
        val grantedNames = rawKeys.split(',')
            .mapNotNull { key ->
                com.platter.music.playback.RoomPermission.entries.firstOrNull { it.name == key.trim() }
            }
            .map { roomPermissionShortBadge(it) }
        return if (grantedNames.isEmpty()) {
            when (effectiveLanguage) {
                AppLanguage.RUSSIAN -> "Ваши права в комнате обновлены: только прослушивание"
                AppLanguage.UKRAINIAN -> "Ваші права в кімнаті оновлено: лише прослуховування"
                else -> "Your room permissions updated: listen only"
            }
        } else {
            val joined = grantedNames.joinToString(", ")
            when (effectiveLanguage) {
                AppLanguage.RUSSIAN -> "Ваши права обновлены: $joined"
                AppLanguage.UKRAINIAN -> "Ваші права оновлено: $joined"
                else -> "Your permissions updated: $joined"
            }
        }
    }

    fun roomShareText(code: String, url: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Заходи слушать музыку вместе в Platter! Код: $code\n$url"
        AppLanguage.UKRAINIAN -> "Приєднуйся слухати музику разом у Platter! Код: $code\n$url"
        else -> "Listen together with me on Platter! Code: $code\n$url"
    }

    fun roomTransferConfirmTitle(targetName: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Передать права хоста $targetName?"
        AppLanguage.UKRAINIAN -> "Передати права хоста $targetName?"
        else -> "Make $targetName the host?"
    }

    val linkOpenFailedMsg: String get() = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Не удалось открыть ссылку Яндекс Музыки"
        AppLanguage.UKRAINIAN -> "Не вдалося відкрити посилання Яндекс Музики"
        else -> "Could not open Yandex Music link"
    }

    val retryAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Повторить"
            AppLanguage.UKRAINIAN -> "Повторити"
            else -> "Retry"
        }

    val vibeShortLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Волна"
            AppLanguage.UKRAINIAN -> "Хвиля"
            else -> "Vibe"
        }

    val roomCopyCodeDesc: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Копировать код комнаты"
            AppLanguage.UKRAINIAN -> "Скопіювати код кімнати"
            else -> "Copy room code"
        }

    val cloudStatsSyncTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Облачная статистика и винил-пресеты"
            AppLanguage.UKRAINIAN -> "Хмарна статистика та пресети Хвилі"
            else -> "Cloud listening stats & Wave presets"
        }

    val cloudStatsSyncSubtitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Отправлять прослушивания, аватарки артистов и итоги в облако Platter"
            AppLanguage.UKRAINIAN -> "Надсилати прослуховування, аватарки артистів та підсумки в хмару Platter"
            else -> "Sync play counts, artist portraits, and year-in-review with Platter cloud"
        }

    val fckCensorTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Обход цензуры (F_ckCensor)"
            AppLanguage.UKRAINIAN -> "Обхід цензури (F_ckCensor)"
            else -> "Censorship bypass (F_ckCensor)"
        }

    val fckCensorSubtitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Подмена аудио, оригинальных обложек, названий и текстов треков из базы F_ckCensor"
            AppLanguage.UKRAINIAN -> "Заміна аудіо, оригінальних обкладинок, назв і текстів треків із бази F_ckCensor"
            else -> "Replace censored audio, covers, metadata, and lyrics using the F_ckCensor database"
        }

    val fckCensorRefreshAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Обновить базу"
            AppLanguage.UKRAINIAN -> "Оновити базу"
            else -> "Refresh catalog"
        }

    val fckCensorMirrorLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Свой URL / зеркало list_v2.json"
            AppLanguage.UKRAINIAN -> "Власний URL / дзеркало list_v2.json"
            else -> "Custom list_v2.json URL / mirror"
        }

    val fckCensorMirrorSave: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сохранить"
            AppLanguage.UKRAINIAN -> "Зберегти"
            else -> "Save"
        }

    fun fckCensorStatusSummary(audioCount: Int, tracksCount: Int, albumsCount: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Аудио: $audioCount · треков: $tracksCount · альбомов: $albumsCount"
        AppLanguage.UKRAINIAN -> "Аудіо: $audioCount · треків: $tracksCount · альбомів: $albumsCount"
        else -> "Audio: $audioCount · tracks: $tracksCount · albums: $albumsCount"
    }

    val guestFallback: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Гость"
            AppLanguage.UKRAINIAN -> "Гість"
            else -> "Guest"
        }

    val participantFallback: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Участник"
            AppLanguage.UKRAINIAN -> "Учасник"
            else -> "Participant"
        }

    val reverseOrderBadge: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Обратный порядок"
            AppLanguage.UKRAINIAN -> "Зворотний порядок"
            else -> "Reversed"
        }

    val shuffleOrderBadge: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Перемешано"
            AppLanguage.UKRAINIAN -> "Перемішано"
            else -> "Shuffled"
        }

    val sessionExpiredMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сессия Яндекс Музыки истекла. Войдите снова в Настройках."
            AppLanguage.UKRAINIAN -> "Сесія Яндекс Музики завершилася. Увійдіть знову в Налаштуваннях."
            else -> "Yandex Music session expired. Please sign in again in Settings."
        }

    val sleepTimerTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Таймер сна"
            AppLanguage.UKRAINIAN -> "Таймер сну"
            else -> "Sleep timer"
        }

    val sleepTimerEndOfTrack: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "До конца трека"
            AppLanguage.UKRAINIAN -> "До кінця треку"
            else -> "End of track"
        }

    val sleepTimerOff: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сбросить"
            AppLanguage.UKRAINIAN -> "Вимкнути"
            else -> "Turn off"
        }

    val sleepTimerCustomLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Своё (мин)"
            AppLanguage.UKRAINIAN -> "Своє (хв)"
            else -> "Custom (min)"
        }

    val sleepTimerApply: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Поставить"
            AppLanguage.UKRAINIAN -> "Встановити"
            else -> "Set"
        }

    fun formatSleepTimerMinutes(minutes: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "$minutes мин"
        AppLanguage.UKRAINIAN -> "$minutes хв"
        else -> "$minutes min"
    }

    fun formatSleepTimerRemaining(remainingMs: Long): String {
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            "$hours:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        } else {
            "$mins:${secs.toString().padStart(2, '0')}"
        }
    }

    fun sleepTimerArmedMinutesMsg(minutes: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Таймер сна поставлен на $minutes мин"
        AppLanguage.UKRAINIAN -> "Таймер сну встановлено на $minutes хв"
        else -> "Sleep timer set for $minutes min"
    }

    val sleepTimerArmedTrackEndMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Пауза после окончания трека"
            AppLanguage.UKRAINIAN -> "Пауза після завершення треку"
            else -> "Playback will pause after this track"
        }

    val sleepTimerCancelledMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Таймер сна отключён"
            AppLanguage.UKRAINIAN -> "Таймер сну вимкнено"
            else -> "Sleep timer off"
        }

    val pullAllAlbumsHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Все"
            AppLanguage.UKRAINIAN -> "Усі"
            else -> "All"
        }

    val rouletteBackHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Нажмите по центру, чтобы свернуть"
            AppLanguage.UKRAINIAN -> "Натисніть по центру, щоб згорнути"
            else -> "Tap center avatar to close"
        }

    // Friends & Social Hub
    val socialHubFriendsTab: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Друзья"
            AppLanguage.UKRAINIAN -> "Друзі"
            else -> "Friends"
        }

    val socialHubRoomTab: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комната"
            AppLanguage.UKRAINIAN -> "Кімната"
            else -> "Room"
        }

    val friendsOnlineTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Друзья рядом"
            AppLanguage.UKRAINIAN -> "Друзі поруч"
            else -> "Friends"
        }

    val friendsEmptyHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавляй друзей по @нику, коду или QR — увидишь, что они слушают, и сможешь включать их волну."
            AppLanguage.UKRAINIAN -> "Додавай друзів за @ніком, кодом або QR — побачиш, що вони слухають, і зможеш вмикати їхню хвилю."
            else -> "Add friends via @handle, code, or QR to see what they're playing and tune into their vibe."
        }

    val friendsAddPlaceholder: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "@ник или код дружбы"
            AppLanguage.UKRAINIAN -> "@нік або код дружби"
            else -> "@handle or friend code"
        }

    val friendsAddAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить"
            AppLanguage.UKRAINIAN -> "Додати"
            else -> "Add"
        }

    val friendsRequestedStatus: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Заявка отправлена"
            AppLanguage.UKRAINIAN -> "Запит надіслано"
            else -> "Requested"
        }

    val friendsAcceptedStatus: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "В друзьях"
            AppLanguage.UKRAINIAN -> "У друзях"
            else -> "Friends"
        }

    val friendsRequestsIncomingTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Входящие заявки"
            AppLanguage.UKRAINIAN -> "Вхідні запити"
            else -> "Incoming requests"
        }

    val friendsRequestsOutgoingTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Исходящие"
            AppLanguage.UKRAINIAN -> "Вихідні"
            else -> "Outgoing"
        }

    val friendsAcceptAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Принять"
            AppLanguage.UKRAINIAN -> "Прийняти"
            else -> "Accept"
        }

    val friendsInboxTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Входящие от друзей"
            AppLanguage.UKRAINIAN -> "Повідомлення від друзів"
            else -> "Friend inbox"
        }

    val friendsEditProfileTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Профиль и @ник"
            AppLanguage.UKRAINIAN -> "Профіль і @нік"
            else -> "Profile & @handle"
        }

    val friendsHandleLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Никнейм (@handle)"
            AppLanguage.UKRAINIAN -> "Нікнейм (@handle)"
            else -> "Handle (@username)"
        }

    val friendsHandleHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "3–24 латинских символа, цифры или _"
            AppLanguage.UKRAINIAN -> "3–24 латинські символи, цифри або _"
            else -> "3–24 letters, digits, or _"
        }

    val friendsHandleTakenMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Этот @никнейм уже занят"
            AppLanguage.UKRAINIAN -> "Цей @нікнейм вже зайнятий"
            else -> "That @handle is already taken"
        }

    val friendsDisplayNameLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Имя в профиле"
            AppLanguage.UKRAINIAN -> "Ім'я в профілі"
            else -> "Display name"
        }

    val friendsInviteLinkCopiedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Ссылка приглашения скопирована"
            AppLanguage.UKRAINIAN -> "Посилання запрошення скопійовано"
            else -> "Invite link copied"
        }

    val friendsLiveNowPrefix: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Слушает: "
            AppLanguage.UKRAINIAN -> "Слухає: "
            else -> "Listening: "
        }

    val friendsLastTrackPrefix: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Недавно: "
            AppLanguage.UKRAINIAN -> "Нещодавно: "
            else -> "Recent: "
        }

    val friendsOnlineLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Онлайн"
            AppLanguage.UKRAINIAN -> "Онлайн"
            else -> "Online"
        }

    val friendsOfflineLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Не в сети"
            AppLanguage.UKRAINIAN -> "Офлайн"
            else -> "Offline"
        }

    val friendsWaveCta: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Волна друга"
            AppLanguage.UKRAINIAN -> "Хвиля друга"
            else -> "Friend's Vibe"
        }

    val friendWavePrefix: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Волна · "
            AppLanguage.UKRAINIAN -> "Хвиля · "
            else -> "Vibe · "
        }

    val friendsJoinRoomCta: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "В комнату"
            AppLanguage.UKRAINIAN -> "До кімнати"
            else -> "Join Room"
        }

    val friendsInviteRoomCta: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Позвать в комнату"
            AppLanguage.UKRAINIAN -> "Запросити до кімнати"
            else -> "Invite to Room"
        }

    val friendsInviteSentMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Приглашение отправлено"
            AppLanguage.UKRAINIAN -> "Запрошення надіслано"
            else -> "Invite sent"
        }

    fun friendsTasteMatchLabel(percent: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Совпадение вкусов: $percent%"
        AppLanguage.UKRAINIAN -> "Збіг смаків: $percent%"
        else -> "Taste match: $percent%"
    }

    val friendsTopArtistsSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Любимые артисты"
            AppLanguage.UKRAINIAN -> "Улюблені артисти"
            else -> "Top Artists"
        }

    val friendsTopTracksSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Часто слушает"
            AppLanguage.UKRAINIAN -> "Часто слухає"
            else -> "Most Played"
        }

    val friendsPlaylistsSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Плейлисты друга"
            AppLanguage.UKRAINIAN -> "Плейлисти друга"
            else -> "Playlists"
        }

    val friendsRemoveCta: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Удалить из друзей"
            AppLanguage.UKRAINIAN -> "Видалити з друзів"
            else -> "Remove friend"
        }

    fun friendsRemoveConfirmTitle(name: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Удалить $name из друзей?"
        AppLanguage.UKRAINIAN -> "Видалити $name з друзів?"
        else -> "Remove $name from friends?"
    }

    val friendsPrivacyTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Приватность друзей"
            AppLanguage.UKRAINIAN -> "Приватність друзів"
            else -> "Friends Privacy"
        }

    val friendsPrivacyShowNowPlaying: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показывать, что я слушаю сейчас"
            AppLanguage.UKRAINIAN -> "Показувати, що я зараз слухаю"
            else -> "Show what I'm playing live"
        }

    val friendsPrivacyShowStats: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показывать мои топы и статистику"
            AppLanguage.UKRAINIAN -> "Показувати мої топи та статистику"
            else -> "Share my top artists and stats"
        }

    val friendsPrivacyShowPlaylists: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показывать мои плейлисты"
            AppLanguage.UKRAINIAN -> "Показувати мої плейлисти"
            else -> "Share my playlists"
        }

    val friendsPrivacyAllowWave: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Разрешить запуск моей волны"
            AppLanguage.UKRAINIAN -> "Дозволити запуск моєї хвилі"
            else -> "Allow friends to play my vibe"
        }

    val friendsPrivacyAllowRoomInvites: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показывать мою комнату и приглашения"
            AppLanguage.UKRAINIAN -> "Показувати мою кімнату та запрошення"
            else -> "Show active room & allow invites"
        }

    val friendsPrivacySearchable: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Разрешить поиск по @никнейму"
            AppLanguage.UKRAINIAN -> "Дозволити пошук за @нікнеймом"
            else -> "Allow search by @handle"
        }

    val friendsHiddenPlaylistsTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Скрыть отдельные плейлисты"
            AppLanguage.UKRAINIAN -> "Приховати окремі плейлисти"
            else -> "Hide specific playlists"
        }

    val friendsHiddenStatsNotice: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Друг скрыл статистику прослушиваний"
            AppLanguage.UKRAINIAN -> "Друг приховав статистику прослуховувань"
            else -> "Friend hid listening stats"
        }

    val shareWithFriendAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Отправить другу"
            AppLanguage.UKRAINIAN -> "Надіслати другу"
            else -> "Send to friend"
        }

    val shareTrackMessageHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Короткая заметка (необязательно)"
            AppLanguage.UKRAINIAN -> "Коротка примітка (необов'язково)"
            else -> "Short note (optional)"
        }

    fun trackSentToFriendMsg(name: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Трек отправлен: $name"
        AppLanguage.UKRAINIAN -> "Трек надіслано: $name"
        else -> "Sent track to $name"
    }

    fun reactionSentMsg(emoji: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Реакция $emoji отправлена"
        AppLanguage.UKRAINIAN -> "Реакцію $emoji надіслано"
        else -> "Reaction $emoji sent"
    }

    val friendInboxTrackShareLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Поделился треком"
            AppLanguage.UKRAINIAN -> "Поділився треком"
            else -> "Shared a track"
        }

    fun friendInboxReactionLabel(emoji: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Отреагировал $emoji"
        AppLanguage.UKRAINIAN -> "Відреагував $emoji"
        else -> "Reacted $emoji"
    }

    val friendInboxRoomInviteLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Зовёт в комнату"
            AppLanguage.UKRAINIAN -> "Кличе до кімнати"
            else -> "Invited you to a room"
        }

    val friendUserNotFoundMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Пользователь с таким @ником или кодом не найден"
            AppLanguage.UKRAINIAN -> "Користувача з таким @ніком або кодом не знайдено"
            else -> "User not found"
        }

    val chatsTabTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Чаты"
            AppLanguage.UKRAINIAN -> "Чати"
            else -> "Chats"
        }

    val friendsDrawerSwipeHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Друзья и чаты"
            AppLanguage.UKRAINIAN -> "Друзі та чати"
            else -> "Friends & chats"
        }

    val newGroupChatAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Групповой чат"
            AppLanguage.UKRAINIAN -> "Груповий чат"
            else -> "Group chat"
        }

    val groupChatTitleHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Название группы"
            AppLanguage.UKRAINIAN -> "Назва групи"
            else -> "Group name"
        }

    val selectFriendsForGroup: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Выберите друзей"
            AppLanguage.UKRAINIAN -> "Оберіть друзів"
            else -> "Select friends"
        }

    val createGroupAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Создать чат"
            AppLanguage.UKRAINIAN -> "Створити чат"
            else -> "Create chat"
        }

    val chatsEmptyHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Пока нет диалогов. Откройте профиль друга или создайте группу."
            AppLanguage.UKRAINIAN -> "Поки немає діалогів. Відкрийте профіль друга або створіть групу."
            else -> "No chats yet. Message a friend or create a group."
        }

    val chatMessageHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сообщение..."
            AppLanguage.UKRAINIAN -> "Повідомлення..."
            else -> "Message..."
        }

    val sendToChatAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Отправить в чат"
            AppLanguage.UKRAINIAN -> "Надіслати в чат"
            else -> "Send to chat"
        }

    val writeMessageAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Написать"
            AppLanguage.UKRAINIAN -> "Написати"
            else -> "Message"
        }

    val attachCurrentTrackLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Текущий трек"
            AppLanguage.UKRAINIAN -> "Поточний трек"
            else -> "Current track"
        }

    val attachFromQueueLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Треки"
            AppLanguage.UKRAINIAN -> "Треки"
            else -> "Tracks"
        }

    val chatLeaveGroupAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Выйти из группы"
            AppLanguage.UKRAINIAN -> "Вийти з групи"
            else -> "Leave group"
        }

    fun chatMembersCountLabel(count: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "$count уч."
        AppLanguage.UKRAINIAN -> "$count уч."
        else -> "$count members"
    }

    fun sentToChatMsg(title: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Отправлено в чат: $title"
        AppLanguage.UKRAINIAN -> "Надіслано в чат: $title"
        else -> "Sent to $title"
    }

    fun reactionReceivedToast(name: String, emoji: String, trackTitle: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> if (trackTitle.isNotBlank()) "$name $emoji · $trackTitle" else "$name отреагировал(а) $emoji"
        AppLanguage.UKRAINIAN -> if (trackTitle.isNotBlank()) "$name $emoji · $trackTitle" else "$name відреагував(ла) $emoji"
        else -> if (trackTitle.isNotBlank()) "$name $emoji · $trackTitle" else "$name reacted $emoji"
    }

    val changeAvatarAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Загрузить фото"
            AppLanguage.UKRAINIAN -> "Завантажити фото"
            else -> "Upload photo"
        }

    val resetAvatarAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сбросить аватар"
            AppLanguage.UKRAINIAN -> "Скинути аватар"
            else -> "Reset avatar"
        }

    val avatarUpdatedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Аватар обновлён"
            AppLanguage.UKRAINIAN -> "Аватар оновлено"
            else -> "Avatar updated"
        }

    val socialSearchFriendsHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Поиск друзей и чатов..."
            AppLanguage.UKRAINIAN -> "Пошук друзів і чатів..."
            else -> "Search friends & chats..."
        }

    val chatDraftPrefix: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Черновик: "
            AppLanguage.UKRAINIAN -> "Чернетка: "
            else -> "Draft: "
        }

    val chatReplyAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Ответить"
            AppLanguage.UKRAINIAN -> "Відповісти"
            else -> "Reply"
        }

    val chatDeleteMessageAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Удалить"
            AppLanguage.UKRAINIAN -> "Видалити"
            else -> "Delete"
        }

    val chatListenedDesc: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Прослушано"
            AppLanguage.UKRAINIAN -> "Прослухано"
            else -> "Listened"
        }

    val chatNotListenedDesc: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Не прослушано"
            AppLanguage.UKRAINIAN -> "Не прослухано"
            else -> "Not listened"
        }

    val groupSettingsTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Настройки группы"
            AppLanguage.UKRAINIAN -> "Налаштування групи"
            else -> "Group settings"
        }

    val groupRoleOwner: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Владелец"
            AppLanguage.UKRAINIAN -> "Власник"
            else -> "Owner"
        }

    val groupRoleAdmin: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Админ"
            AppLanguage.UKRAINIAN -> "Адмін"
            else -> "Admin"
        }

    val groupRoleMember: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Участник"
            AppLanguage.UKRAINIAN -> "Учасник"
            else -> "Member"
        }

    val groupPromoteAdminAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сделать админом"
            AppLanguage.UKRAINIAN -> "Зробити адміном"
            else -> "Make admin"
        }

    val groupDemoteAdminAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Снять админа"
            AppLanguage.UKRAINIAN -> "Зняти адміна"
            else -> "Remove admin"
        }

    val groupKickMemberAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Исключить"
            AppLanguage.UKRAINIAN -> "Виключити"
            else -> "Remove"
        }

    val groupAddMembersTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить участников"
            AppLanguage.UKRAINIAN -> "Додати учасників"
            else -> "Add members"
        }

    val groupStartRoomAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Запустить комнату"
            AppLanguage.UKRAINIAN -> "Запустити кімнату"
            else -> "Start room"
        }

    val groupJoinActiveRoomAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Войти в комнату"
            AppLanguage.UKRAINIAN -> "Увійти в кімнату"
            else -> "Join room"
        }

    val groupClearRoomAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Открепить комнату"
            AppLanguage.UKRAINIAN -> "Відкріпити кімнату"
            else -> "Clear room"
        }

    fun groupRoomActiveBanner(code: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Комната группы · $code"
        AppLanguage.UKRAINIAN -> "Кімната групи · $code"
        else -> "Group room · $code"
    }

    val socialMoreMenuDesc: String
        get() = "Меню"

    val socialAddFriendAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить друга"
            AppLanguage.UKRAINIAN -> "Додати друга"
            else -> "Add friend"
        }

    val socialCreateGroupAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Создать группу"
            AppLanguage.UKRAINIAN -> "Створити групу"
            else -> "New group"
        }

    val socialCopyInviteAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Скопировать ссылку"
            AppLanguage.UKRAINIAN -> "Скопіювати посилання"
            else -> "Copy invite link"
        }

    val socialMyQrAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Мой QR-код"
            AppLanguage.UKRAINIAN -> "Мій QR-код"
            else -> "My QR code"
        }

    val batteryOptimizationTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Фоновое воспроизведение"
            AppLanguage.UKRAINIAN -> "Фонове відтворення"
            else -> "Background playback"
        }

    val batteryOptimizationUnrestricted: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Ограничения батареи сняты — треки в фоне не замирают"
            AppLanguage.UKRAINIAN -> "Обмеження батареї знято — треки у фоні не завмирають"
            else -> "Unrestricted battery mode is active"
        }

    val batteryOptimizationHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Отключите экономию заряда для Platter, чтобы звук не прерывался в фоне"
            AppLanguage.UKRAINIAN -> "Вимкніть економію заряду для Platter, щоб звук не переривався у фоні"
            else -> "Disable battery optimization so playback never stalls in background"
        }

    val configureAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Настроить"
            AppLanguage.UKRAINIAN -> "Налаштувати"
            else -> "Configure"
        }

    val duplicateTrackInPlaylistTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Трек уже в плейлисте"
            AppLanguage.UKRAINIAN -> "Трек уже в плейлісті"
            else -> "Already in playlist"
        }

    fun duplicateTrackInPlaylistBody(trackTitle: String, playlistTitle: String): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "«$trackTitle» уже добавлен в «$playlistTitle». Добавить ещё раз?"
        AppLanguage.UKRAINIAN -> "«$trackTitle» уже додано до «$playlistTitle». Додати ще раз?"
        else -> "\"$trackTitle\" is already in \"$playlistTitle\". Add it again?"
    }

    val addAgainAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить ещё раз"
            AppLanguage.UKRAINIAN -> "Додати ще раз"
            else -> "Add again"
        }

    val friendsCommonTracksSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Схожие треки"
            AppLanguage.UKRAINIAN -> "Спільні треки"
            else -> "Common tracks"
        }

    val commonTrackLikedBadge: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Обоим нравится"
            AppLanguage.UKRAINIAN -> "Обом подобається"
            else -> "Both liked"
        }

    val friendsSectionTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Друзья"
            AppLanguage.UKRAINIAN -> "Друзі"
            else -> "Friends"
        }

    fun friendsOnlineCountLabel(count: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "$count в сети"
        AppLanguage.UKRAINIAN -> "$count у мережі"
        else -> "$count online"
    }

    val friendsAddBannerHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавьте друзей, чтобы делиться треками и слушать вместе"
            AppLanguage.UKRAINIAN -> "Додайте друзів, щоб ділитися треками та слухати разом"
            else -> "Add friends to share tracks and listen together"
        }

    val chatPhotoLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Фото"
            AppLanguage.UKRAINIAN -> "Фото"
            else -> "Photo"
        }

    val chatSendPhotoDesc: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Прикрепить фото"
            AppLanguage.UKRAINIAN -> "Прикріпити фото"
            else -> "Attach photo"
        }

    val chatCopyAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Копировать"
            AppLanguage.UKRAINIAN -> "Копіювати"
            else -> "Copy"
        }

    val chatForwardAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Переслать"
            AppLanguage.UKRAINIAN -> "Переслати"
            else -> "Forward"
        }

    val chatForwardToTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Переслать в чат"
            AppLanguage.UKRAINIAN -> "Переслати в чат"
            else -> "Forward to"
        }

    val chatForwardedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сообщение переслано"
            AppLanguage.UKRAINIAN -> "Повідомлення переслано"
            else -> "Message forwarded"
        }

    val chatCopiedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Скопировано"
            AppLanguage.UKRAINIAN -> "Скопійовано"
            else -> "Copied"
        }

    val chatTodayLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Сегодня"
            AppLanguage.UKRAINIAN -> "Сьогодні"
            else -> "Today"
        }

    val chatYesterdayLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Вчера"
            AppLanguage.UKRAINIAN -> "Учора"
            else -> "Yesterday"
        }

    val chatScrollDownDesc: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Вниз"
            AppLanguage.UKRAINIAN -> "Вниз"
            else -> "Scroll to bottom"
        }

    val notificationsTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Уведомления"
            AppLanguage.UKRAINIAN -> "Сповіщення"
            else -> "Notifications"
        }

    val notificationsEmptyHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Пока нет уведомлений"
            AppLanguage.UKRAINIAN -> "Поки немає сповіщень"
            else -> "No notifications yet"
        }

    val socialGlobalSearchTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Глобальный поиск"
            AppLanguage.UKRAINIAN -> "Глобальний пошук"
            else -> "Global search"
        }

    val trackCommentsTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комментарии"
            AppLanguage.UKRAINIAN -> "Коментарі"
            else -> "Comments"
        }

    val trackCommentLeaveTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комментарий к треку"
            AppLanguage.UKRAINIAN -> "Коментар до треку"
            else -> "Track comment"
        }

    val trackCommentPlaceholder: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Напишите комментарий для друзей..."
            AppLanguage.UKRAINIAN -> "Напишіть коментар для друзів..."
            else -> "Write a comment for friends..."
        }

    val trackCommentsEmptyHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комментариев от друзей пока нет"
            AppLanguage.UKRAINIAN -> "Коментарів від друзів поки немає"
            else -> "No comments from friends yet"
        }

    val trackCommentPostedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комментарий добавлен"
            AppLanguage.UKRAINIAN -> "Коментар додано"
            else -> "Comment added"
        }

    val trackCommentDeletedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Комментарий удалён"
            AppLanguage.UKRAINIAN -> "Коментар видалено"
            else -> "Comment deleted"
        }

    val friendInboxTrackCommentLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "оставил(а) комментарий к треку"
            AppLanguage.UKRAINIAN -> "залишив(ла) коментар до треку"
            else -> "commented on a track"
        }

    val notifReplyAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Ответить"
            AppLanguage.UKRAINIAN -> "Відповісти"
            else -> "Reply"
        }

    val notifMarkReadAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Прочитано"
            AppLanguage.UKRAINIAN -> "Прочитано"
            else -> "Mark as read"
        }

    val notifAcceptAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Принять"
            AppLanguage.UKRAINIAN -> "Прийняти"
            else -> "Accept"
        }

    val notifJoinRoomAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Войти"
            AppLanguage.UKRAINIAN -> "Увійти"
            else -> "Join"
        }

    val showMoreLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Показать больше"
            AppLanguage.UKRAINIAN -> "Показати більше"
            else -> "Show more"
        }

    val showLessLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Свернуть"
            AppLanguage.UKRAINIAN -> "Згорнути"
            else -> "Show less"
        }

    val friendsTopAlbumsSection: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Топ альбомов"
            AppLanguage.UKRAINIAN -> "Топ альбомів"
            else -> "Top Albums"
        }

    val topTracksTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Топ треков"
            AppLanguage.UKRAINIAN -> "Топ треків"
            else -> "Top Tracks"
        }

    val topAlbumsTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Топ альбомов"
            AppLanguage.UKRAINIAN -> "Топ альбомів"
            else -> "Top Albums"
        }

    val autoPreloadTitle: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Предзагрузка очереди (для метро)"
            AppLanguage.UKRAINIAN -> "Попереднє завантаження черги"
            else -> "Preload upcoming queue"
        }

    fun autoPreloadSubtitle(count: Int): String = when (effectiveLanguage) {
        AppLanguage.RUSSIAN -> "Заранее кэширует до $count следующих треков и обложек пока есть сеть"
        AppLanguage.UKRAINIAN -> "Заздалегідь кешує до $count наступних треків і обкладинок, поки є мережа"
        else -> "Pre-caches up to $count upcoming tracks and covers while online"
    }

    val autoPreloadCountLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Треков вперёд"
            AppLanguage.UKRAINIAN -> "Треків уперед"
            else -> "Tracks ahead"
        }

    val autoPreloadWifiOnlyLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Только по Wi-Fi"
            AppLanguage.UKRAINIAN -> "Лише через Wi-Fi"
            else -> "Wi-Fi only"
        }

    val addFriendAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Добавить в друзья"
            AppLanguage.UKRAINIAN -> "Додати в друзі"
            else -> "Add friend"
        }

    val requestPendingLabel: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Заявка отправлена"
            AppLanguage.UKRAINIAN -> "Запит надіслано"
            else -> "Request sent"
        }

    val acceptRequestAction: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Принять заявку"
            AppLanguage.UKRAINIAN -> "Прийняти запит"
            else -> "Accept request"
        }

    val publicProfileHint: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Вы не в друзьях — можно отправить заявку прямо отсюда"
            AppLanguage.UKRAINIAN -> "Ви не в друзях — можна надіслати запит просто звідси"
            else -> "Not friends yet — send a request right from here"
        }

    val reactionFailedMsg: String
        get() = when (effectiveLanguage) {
            AppLanguage.RUSSIAN -> "Не удалось отправить реакцию"
            AppLanguage.UKRAINIAN -> "Не вдалося надіслати реакцію"
            else -> "Could not send reaction"
        }
}

object EnglishStrings : PlatterStrings {
    override val effectiveLanguage = AppLanguage.ENGLISH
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
    override val myWaveTunerSubtitle = "Mood, language, etc."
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
    override val coverAccentTitle = "Accent color from cover"
    override val coverAccentSubtitle = "Extract primary colors from current track artwork instead of system monochrome"
    override val languageSection = "Language"
    override val langSystem = "System"
    override val langEnglish = "English"
    override val langRussian = "Русский"
    override val langUkrainian = "Українська"
    override val glassStyleSection = "Glass transparency"
    override val glassFull = "Full"
    override val glassModerate = "Moderate"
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
    override val tiltLightingTitle = "Disc tilt reflections"
    override val tiltLightingSubtitle = "Shift vinyl and metal reflections when tilting phone"
    override val bpmDiscSpeedTitle = "Tempo-synced disc speed"
    override val bpmDiscSpeedSubtitle = "Match turntable rotation speed to the track's detected BPM"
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
    override val removeDislikeDesc = "Remove dislike"
    override val shuffleOnDesc = "Shuffle enabled"
    override val repeatOnDesc = "Repeat enabled"
    override val coverDesc = "Track cover"
    override val downloadedBadgeDesc = "Downloaded"
    override val notDownloadedDesc = "Not downloaded"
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
    override fun selectedCountLabel(count: Int) = "Selected: $count"
    override val dropToQueueHint = "Drop to add to queue"
    override fun addedTracksToQueueMsg(count: Int) = "Added to queue: $count"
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
    override val repeatTrackLabel = "Repeat Track"
    override val repeatListLabel = "Repeat List"
    override val shuffleListLabel = "Shuffle List"
    override val reverseOrderLabel = "Reverse Order"
    override val wavePresetsTitle = "Saved Presets"
    override val wavePresetSaveAction = "Save preset"
    override val wavePresetNamePlaceholder = "Preset name"
    override val wavePresetEmptyHint = "Save your favorite mood combinations to cloud"
    override val wavePresetSavedMsg = "Preset saved"
    override val artistLikeDesc = "Like artist"
    override val artistDislikeDesc = "Dislike artist"
    override val recapTitle = "Recap"
    override val statsCaps = "STATS"
    override val topArtistsTitle = "Top Artists"
    override val allCountPrefix = "All"
    override val weightedStreamsHint = "Weighted plays: solo tracks count 1.0, features split 0.7 / 0.3."
    override val artistColumn = "Artist"
    override val streamsColumn = "Plays"
    override val monthlyPlaysCaps = "MONTHLY PLAYS"
    override val noMonthlyStatsHint = "Play this track in Platter or Yandex Music to see monthly history"
    override val statsWeekFull = "This Week"
    override val statsMonthFull = "This Month"
    override val statsYearFull = "This Year"
    override val statsAllTimeFull = "All Time"
    override val statsWeekShort = "wk"
    override val statsMonthShort = "mo"
    override val statsYearShort = "yr"
    override val statsAllTimeShort = "all"
    override val recapSlideTitles = listOf("Rhythm", "Habits", "Artists", "Tracks", "Taste", "Poster")
    override val weekdayNamesShort = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    override val recapStreakLabel = "Current streak"
    override val recapBestStreakLabel = "Best streak"
    override val recapAvgPerDayLabel = "Avg / active day"
    override val recapHoursHeaderCaps = "HOURLY RHYTHM (24H)"
    override val recapWeekdaysHeaderCaps = "BY WEEKDAY"
    override val recapPeakHourLabel = "Peak hour"
    override val recapPeakDayLabel = "Favorite day"
    override val recapDepthHeaderCaps = "LISTENING DEPTH"
    override val recapCompletionLabel = "Avg completion"
    override val recapSkipsLabel = "Quick skips"
    override val recapSessionsLabel = "Sessions"
    override val recapMarathonLabel = "Longest marathon"
    override val recapAvgDurationLabel = "Avg track length"
    override val recapTopAlbumsCaps = "TOP ALBUMS"
    override val recapDiscoveryCaps = "DISCOVERY & TASTE"
    override val recapNewTracksLabel = "New tracks"
    override val recapNewArtistsLabel = "New artists"
    override val recapDiversityLabel = "Diversity"
    override val recapRepeatCaps = "ON REPEAT"
    override val recapForgottenCaps = "FORGOTTEN FAVORITES"
    override val trackTotalTimeLabel = "Listened time"
    override val trackCompletionLabel = "Completion"
    override val trackSkipsLabel = "Quick skips"
    override val trackRankLabel = "Library rank"
    override val trackShareLabel = "Share of plays"
    override val trackFirstPlayLabel = "First heard"
    override val trackLastPlayLabel = "Last heard"
    override val trackPeakDayLabel = "Peak day"
    override val rztAvailableBadge = "Available on RZT"
    override val rztVerifyBadge = "RZT · Verify"
    override val rztMenuAction = "RZT Rating"
    override val rztMenuVerifySub = "Open to verify"
    override val rztTitle = "RZT"
    override val rztScoreOutOf90 = "RZT Score / 90"
    override val rztFlomasterScore = "Flomaster"
    override val rztCommunityScore = "Community"
    override val rztCriteriaTitle = "CRITERIA BREAKDOWN"
    override val rztReviewsTitle = "REVIEWS"
    override val rztNoReviews = "No reviews loaded yet — open on site to read full threads."
    override val rztOpenOnSite = "Open site"
    override val rztNativeTab = "Review"
    override val rztWebTab = "Web"
    override val rztAlbumMatchBadge = "Matched by album release"
    override val rztCaptchaHint = "RZT requested SmartCaptcha verification. Pass the check below and Platter will refresh the rating automatically."
    override val rztVerifyAction = "Verify on RZT"
    override val rztNotFoundHint = "Release not found on risazatvorchestvo.com"
    override val rztLoadingHint = "Checking RZT…"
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
    override val copyLinkAction = "Copy link"
    override val copiedShortLabel = "Copied"
    override val playbackErrorPrefix = "Playback error"
    override val waveFindFailedMsg = "Could not find tracks for My Vibe"
    override val waveStartFailedMsg = "Failed to start My Vibe"
    override val streamLoadFailedMsg = "Failed to load audio stream"
}

object RussianStrings : PlatterStrings {
    override val effectiveLanguage = AppLanguage.RUSSIAN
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
    override val myWaveTunerSubtitle = "Настроение, язык и др."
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
    override val coverAccentTitle = "Акцентный цвет из обложки"
    override val coverAccentSubtitle = "Брать акценты из обложки трека вместо нейтральной палитры"
    override val languageSection = "Язык"
    override val langSystem = "Система"
    override val langEnglish = "English"
    override val langRussian = "Русский"
    override val langUkrainian = "Українська"
    override val glassStyleSection = "Прозрачность стекла"
    override val glassFull = "Полная"
    override val glassModerate = "Умеренная"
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
    override val tiltLightingTitle = "Блики от наклона телефона"
    override val tiltLightingSubtitle = "Сдвигать свет на пластинке и металлической кайме при наклоне"
    override val bpmDiscSpeedTitle = "Скорость диска под темп"
    override val bpmDiscSpeedSubtitle = "Подстраивать скорость вращения пластинки под ритм трека"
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
    override val removeDislikeDesc = "Убрать дизлайк"
    override val shuffleOnDesc = "Перемешивание включено"
    override val repeatOnDesc = "Повтор включён"
    override val coverDesc = "Обложка трека"
    override val downloadedBadgeDesc = "Скачан"
    override val notDownloadedDesc = "Не скачан"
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
    override fun selectedCountLabel(count: Int) = "Выбрано: $count"
    override val dropToQueueHint = "Отпустите, чтобы добавить в очередь"
    override fun addedTracksToQueueMsg(count: Int) = "Добавлено в очередь: $count"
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
    override val repeatTrackLabel = "Повтор трека"
    override val repeatListLabel = "Повтор списка"
    override val shuffleListLabel = "Перемешать список"
    override val reverseOrderLabel = "Обратный порядок"
    override val wavePresetsTitle = "Сохранённые пресеты"
    override val wavePresetSaveAction = "Сохранить пресет"
    override val wavePresetNamePlaceholder = "Название пресета"
    override val wavePresetEmptyHint = "Сохраняйте настройки волны в облако"
    override val wavePresetSavedMsg = "Пресет сохранён"
    override val artistLikeDesc = "Лайкнуть исполнителя"
    override val artistDislikeDesc = "Дизлайкнуть исполнителя"
    override val recapTitle = "Итоги"
    override val statsCaps = "СТАТИСТИКА"
    override val topArtistsTitle = "Топ исполнителей"
    override val allCountPrefix = "Все"
    override val weightedStreamsHint = "Взвешенные прослушивания: сольный трек даёт 1.0, фит распределяется 0.7 / 0.3."
    override val artistColumn = "Исполнитель"
    override val streamsColumn = "Прослушивания"
    override val monthlyPlaysCaps = "ПРОСЛУШИВАНИЯ ПО МЕСЯЦАМ"
    override val noMonthlyStatsHint = "Послушайте трек в Platter или ЯМ, чтобы появилась помесячная статистика"
    override val statsWeekFull = "За неделю"
    override val statsMonthFull = "За месяц"
    override val statsYearFull = "За год"
    override val statsAllTimeFull = "За всё время"
    override val statsWeekShort = "нед"
    override val statsMonthShort = "мес"
    override val statsYearShort = "год"
    override val statsAllTimeShort = "всё"
    override val recapSlideTitles = listOf("Ритм", "Привычки", "Артисты", "Треки", "Вкус", "Постер")
    override val weekdayNamesShort = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    override val recapStreakLabel = "Текущая серия"
    override val recapBestStreakLabel = "Рекорд серии"
    override val recapAvgPerDayLabel = "В среднем в день"
    override val recapHoursHeaderCaps = "АКТИВНОСТЬ ПО ЧАСАМ"
    override val recapWeekdaysHeaderCaps = "ПО ДНЯМ НЕДЕЛИ"
    override val recapPeakHourLabel = "Пиковый час"
    override val recapPeakDayLabel = "Любимый день"
    override val recapDepthHeaderCaps = "ГЛУБИНА ПРОСЛУШИВАНИЯ"
    override val recapCompletionLabel = "Дослушивание"
    override val recapSkipsLabel = "Быстрые пропуски"
    override val recapSessionsLabel = "Сессий"
    override val recapMarathonLabel = "Макс. марафон"
    override val recapAvgDurationLabel = "Ср. длина трека"
    override val recapTopAlbumsCaps = "ТОП АЛЬБОМОВ"
    override val recapDiscoveryCaps = "ОТКРЫТИЯ И ВКУС"
    override val recapNewTracksLabel = "Новых треков"
    override val recapNewArtistsLabel = "Новых артистов"
    override val recapDiversityLabel = "Разнообразие"
    override val recapRepeatCaps = "НА РЕПИТЕ"
    override val recapForgottenCaps = "ЗАБЫТЫЕ ФАВОРИТЫ"
    override val trackTotalTimeLabel = "Всего времени"
    override val trackCompletionLabel = "Дослушивание"
    override val trackSkipsLabel = "Пропусков"
    override val trackRankLabel = "Место в медиатеке"
    override val trackShareLabel = "Доля прослушиваний"
    override val trackFirstPlayLabel = "Первое прослуш."
    override val trackLastPlayLabel = "Последнее"
    override val trackPeakDayLabel = "Рекорд за день"
    override val rztAvailableBadge = "Доступен на РЗТ"
    override val rztVerifyBadge = "РЗТ · Проверка"
    override val rztMenuAction = "Оценка на РЗТ"
    override val rztMenuVerifySub = "Открыть для проверки"
    override val rztTitle = "РЗТ"
    override val rztScoreOutOf90 = "Оценка РЗТ / 90"
    override val rztFlomasterScore = "Фломастер"
    override val rztCommunityScore = "Комьюнити"
    override val rztCriteriaTitle = "РАЗБОР КРИТЕРИЕВ"
    override val rztReviewsTitle = "РЕЦЕНЗИИ"
    override val rztNoReviews = "Тексты рецензий не загружены — переключитесь на вкладку «Сайт»."
    override val rztOpenOnSite = "На сайт"
    override val rztNativeTab = "Обзор"
    override val rztWebTab = "Сайт"
    override val rztAlbumMatchBadge = "Совпадение по альбому"
    override val rztCaptchaHint = "РЗТ запросил проверку SmartCaptcha. Пройдите проверку ниже — Platter автоматически обновит оценку."
    override val rztVerifyAction = "Пройти проверку"
    override val rztNotFoundHint = "Релиз не найден на risazatvorchestvo.com"
    override val rztLoadingHint = "Проверяем на РЗТ…"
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
    override val copyLinkAction = "Скопировать ссылку"
    override val copiedShortLabel = "Скопировано"
    override val playbackErrorPrefix = "Ошибка воспроизведения"
    override val waveFindFailedMsg = "Не удалось подобрать треки для волны"
    override val waveStartFailedMsg = "Ошибка запуска Моей волны"
    override val streamLoadFailedMsg = "Не удалось загрузить аудиопоток"
}

object UkrainianStrings : PlatterStrings {
    override val effectiveLanguage = AppLanguage.UKRAINIAN
    override val tabPlayer = "Плеєр"
    override val tabCollection = "Колекція"
    override val close = "Закрити"
    override val back = "Назад"
    override val cancel = "Скасувати"
    override val delete = "Видалити"
    override val open = "Відкрити"
    override val clear = "Очистити"
    override val create = "Створити"
    override val apply = "Застосувати"
    override val later = "Пізніше"
    override val update = "Оновити"
    override val downloadingProgress = "Завантаження"
    override val nothingFound = "Нічого не знайдено"
    override val artistFallback = "Виконавець"
    override val unknownArtist = "Невідомий виконавець"
    override val yandexMusic = "Яндекс Музика"
    override val synced = "Синхронізовано"
    override val authTagline = "Музичний плеєр із синхронізацією\nЯндекс Музики"
    override val signInYandexId = "Увійти через Яндекс ID"
    override val hideManualToken = "Сховати ручне введення токена"
    override val enterManualToken = "Ввести OAuth-токен вручну"
    override val oauthTokenLabel = "OAuth-токен Яндекс Музики"
    override val connectAccount = "Підключити акаунт"
    override val yandexIdLoginTitle = "Вхід у Яндекс ID"
    override val authFailed = "Не вдалося увійти в Яндекс Музику"
    override val libraryHeader = "МЕДІАТЕКА"
    override val collectionTitle = "Колекція"
    override val forYouSection = "Для вас"
    override val playlistsSection = "Плейлісти"
    override val albumsSection = "Альбоми"
    override val artistsSection = "Виконавці"
    override val listLabel = "Список"
    override val myWaveTitle = "Моя хвиля"
    override val myWavePersonalSubtitle = "Персональні рекомендації"
    override val myWaveTunerSubtitle = "Настрій, мова та ін."
    override val wavePlayingNowLabel = "Зараз грає"
    override val wavePausedLabel = "На паузі"
    override val likesTitle = "Мені подобається"
    override val historyTitle = "Історія"
    override val historySubtitle = "Нещодавно прослухані"
    override val downloadedTitle = "Завантажені"
    override val onDeviceTitle = "На пристрої"
    override val onDeviceSubtitle = "Локальні аудіофайли"
    override val openFilesSubtitle = "Відкрити файли"
    override val startMyWaveDesc = "Запустити Мою хвилю"
    override val syncDesc = "Синхронізувати"
    override val settingsTitle = "Налаштування"
    override val settingsCaps = "НАЛАШТУВАННЯ"
    override val searchDesc = "Пошук"
    override val newPlaylistTitle = "Новий плейліст"
    override val playlistNameLabel = "Назва плейліста"
    override val renamePlaylistTitle = "Перейменувати плейліст"
    override val deletePlaylistTitle = "Видалити плейліст?"
    override val deletePlaylistBody = "Плейліст буде безповоротно видалено з Яндекс Музики."
    override val playPlaylistAction = "Відтворити"
    override val renameAction = "Перейменувати"
    override val deletePlaylistAction = "Видалити плейліст"
    override val filterByTitleOrAuthor = "Фільтр за назвою або автором"
    override val savedOfflineSuffix = "на пристрої"
    override val plusActiveLossless = "Яндекс Плюс активний · Lossless доступний"
    override val basicAccount = "Базовий акаунт"
    override val logOut = "Вийти"
    override val coverAccentTitle = "Акцентний колір з обкладинки"
    override val coverAccentSubtitle = "Брати акценти з обкладинки треку замість нейтральної палітри"
    override val languageSection = "Мова"
    override val langSystem = "Система"
    override val langEnglish = "English"
    override val langRussian = "Русский"
    override val langUkrainian = "Українська"
    override val glassStyleSection = "Прозорість скла"
    override val glassFull = "Повна"
    override val glassModerate = "Помірна"
    override val audioQualitySection = "Якість звуку"
    override val qualityLossless = "Lossless (FLAC)"
    override val qualityHigh = "Висока (HQ)"
    override val qualityNormal = "Звичайна (NQ)"
    override val hapticsTitle = "Вібровідгук"
    override val hapticsSubtitle = "Тактильна віддача під час перемотування та керування"
    override val deckSoundsTitle = "Звуки програвача"
    override val deckSoundsSubtitle = "Звук голки та ефект перемотування"
    override val vinylCrackleTitle = "Фоновий шум вінілу"
    override val vinylCrackleSubtitle = "Легкий тріск під час відтворення"
    override val tiltLightingTitle = "Відблиски від нахилу телефону"
    override val tiltLightingSubtitle = "Зміщувати світло на платівці та металевій каймі при нахилі"
    override val bpmDiscSpeedTitle = "Швидкість диска під темп"
    override val bpmDiscSpeedSubtitle = "Підлаштовувати швидкість обертання платівки під ритм треку"
    override val downloadedTracksTitle = "Завантажені треки"
    override val mbOnDevice = "%.1f МБ на пристрої"
    override val listeningRecapTitle = "Підсумки прослуховувань"
    override val listeningRecapSubtitle = "Картка з топом треків та артистів за місяць, рік і весь час"
    override val cloudStatsTitle = "Хмарна статистика"
    override val cloudStatsSubtitle = "Лічильники прослуховувань і топ артистів на сервері"
    override val reset = "Скинути"
    override val updatesTitle = "Оновлення"
    override val versionPrefix = "Версія"
    override val checkUpdates = "Перевірити"
    override val resetStatsDialogTitle = "Скинути статистику?"
    override val resetStatsDialogBody = "Усі збережені лічильники прослуховувань, графіки за місяцями та топ артистів буде видалено із сервера та пристрою."
    override val playerFallback = "Плеєр"
    override val chooseTrack = "Оберіть трек"
    override val openCollectionOrWave = "Відкрийте колекцію або запустіть Мою хвилю"
    override val queueLabel = "Черга"
    override val queueHeaderCaps = "ЧЕРГА"
    override val startMyWaveCta = "Запустити Мою хвилю"
    override val tapToEnableRecs = "Натисніть, щоб увімкнути рекомендації"
    override val openQueueDesc = "Відкрити чергу"
    override val waveSettingsDesc = "Налаштування Моєї хвилі"
    override val trackActionsDesc = "Дії з треком і чергою"
    override val prevTrackDesc = "Попередній трек"
    override val nextTrackDesc = "Наступний трек"
    override val playDesc = "Відтворити"
    override val pauseDesc = "Пауза"
    override val lyricsDesc = "Текст пісні"
    override val likeDesc = "Подобається"
    override val unlikeDesc = "Прибрати вподобання"
    override val dislikeDesc = "Не подобається"
    override val removeDislikeDesc = "Прибрати дизлайк"
    override val shuffleOnDesc = "Перемішування увімкнено"
    override val repeatOnDesc = "Повтор увімкнено"
    override val coverDesc = "Обкладинка треку"
    override val downloadedBadgeDesc = "Завантажено"
    override val notDownloadedDesc = "Не завантажено"
    override val localBadge = "Локальний"
    override val offlineBadgePrefix = "Офлайн · "
    override val lyricsUnavailable = "Текст пісні недоступний"
    override val lyricsUnavailableSub = "Для цього треку Яндекс Музика не надала текст"
    override val openPlayer = "Відкрити плеєр"
    override val openAlbum = "Відкрити альбом"
    override val toArtist = "До виконавця"
    override val artistsLabel = "Виконавці"
    override val myVibeByTrack = "Моя хвиля за треком"
    override val vibeWavePrefix = "Хвиля: "
    override val likeAction = "Подобається"
    override val likedAction = "Подобається"
    override val downloadAction = "Завантажити"
    override val downloadedAction = "Завантажено"
    override val shareAction = "Поділитися"
    override val addToPlaylistAction = "Додати в плейліст"
    override val playNextAction = "Увімкнути наступним"
    override val addToQueueAction = "Додати в чергу"
    override fun selectedCountLabel(count: Int) = "Вибрано: $count"
    override val dropToQueueHint = "Відпустіть, щоб додати в чергу"
    override fun addedTracksToQueueMsg(count: Int) = "Додано в чергу: $count"
    override val showLyricsAction = "Показати текст"
    override val trackDetailsAction = "Про трек і статистика"
    override val dislikeAction = "Не подобається"
    override val dislikedAction = "У чорному списку"
    override val createPlaylistFirstHint = "Спочатку створіть плейліст на вкладці «Колекція»."
    override val addTrackToPlaylistTitle = "Додати в плейліст"
    override val waveFromPlaylistDesc = "Хвиля за плейлістом"
    override val downloadAllDesc = "Завантажити всі треки"
    override val searchTracksPlaceholder = "Пошук треків…"
    override val noTracksHereYet = "Тут поки немає треків"
    override val removeTrackDesc = "Видалити трек"
    override val removeFromQueueAction = "Прибрати з черги"
    override val removeFromPlaylistAction = "Видалити з плейліста"
    override val removeFromHistoryAction = "Видалити з історії"
    override val changeCoverAction = "Змінити обкладинку"
    override val playlistCoverUpdatedMsg = "Обкладинку плейліста оновлено"
    override val playlistCoverFailedMsg = "Не вдалося оновити обкладинку"
    override val reorderTrackDesc = "Перетягніть для зміни порядку"
    override val moveTrackFailedMsg = "Не вдалося змінити порядок треків"
    override val waveTunerReset = "Скинути"
    override val searchMusicPlaceholder = "Пошук музики, артистів, альбомів…"
    override val typeMinCharsSearch = "Введіть щонайменше 2 символи для пошуку"
    override val filterAll = "Усе"
    override val filterTracks = "Треки"
    override val filterArtists = "Виконавці"
    override val filterAlbums = "Альбоми"
    override val filterPlaylists = "Плейлісти"
    override val artistsCaps = "ВИКОНАВЦІ"
    override val tracksCaps = "ТРЕКИ"
    override val albumsCaps = "АЛЬБОМИ"
    override val playlistsCaps = "ПЛЕЙЛІСТИ"
    override val waveByTrackDesc = "Хвиля за треком"
    override val artistCaps = "ВИКОНАВЕЦЬ"
    override val waveByArtistCta = "Хвиля за артистом"
    override val albumsAndSinglesTitle = "Альбоми й сингли"
    override val tracksTitle = "Треки"
    override val loadMoreTracks = "Завантажити ще треки"
    override val similarArtistsTitle = "Схожі виконавці"
    override val waveTunerMood = "Настрій"
    override val waveTunerRecSettings = "Налаштування рекомендацій"
    override val moodAny = "Будь-який"
    override val moodActive = "Бадьорий"
    override val moodFun = "Веселий"
    override val moodCalm = "Спокійний"
    override val moodSad = "Сумний"
    override val waveTunerDiversity = "Характер"
    override val divAuto = "Авто"
    override val divFavorite = "Улюблене"
    override val divPopular = "Популярне"
    override val divDiscover = "Незнайоме"
    override val waveTunerVocalLang = "Мова вокалу"
    override val vocalAny = "Будь-яка"
    override val vocalRussian = "Російська"
    override val vocalForeign = "Іноземна"
    override val vocalInstrumental = "Без слів"
    override val repeatTrackLabel = "Повтор треку"
    override val repeatListLabel = "Повтор списку"
    override val shuffleListLabel = "Перемішати список"
    override val reverseOrderLabel = "Зворотний порядок"
    override val wavePresetsTitle = "Збережені пресети"
    override val wavePresetSaveAction = "Зберегти пресет"
    override val wavePresetNamePlaceholder = "Назва пресету"
    override val wavePresetEmptyHint = "Зберігайте налаштування хвилі в хмару"
    override val wavePresetSavedMsg = "Пресет збережено"
    override val artistLikeDesc = "Вподобати виконавця"
    override val artistDislikeDesc = "Не рекомендувати виконавця"
    override val recapTitle = "Підсумки"
    override val statsCaps = "СТАТИСТИКА"
    override val topArtistsTitle = "Топ виконавців"
    override val allCountPrefix = "Усі"
    override val weightedStreamsHint = "Зважені прослуховування: сольний трек дає 1.0, фіт розподіляється 0.7 / 0.3."
    override val artistColumn = "Виконавець"
    override val streamsColumn = "Прослуховування"
    override val monthlyPlaysCaps = "ПРОСЛУХОВУВАННЯ ЗА МІСЯЦЯМИ"
    override val noMonthlyStatsHint = "Послухайте трек у Platter або ЯМ, щоб з'явилася щомісячна статистика"
    override val statsWeekFull = "За тиждень"
    override val statsMonthFull = "За місяць"
    override val statsYearFull = "За рік"
    override val statsAllTimeFull = "За весь час"
    override val statsWeekShort = "тиж"
    override val statsMonthShort = "міс"
    override val statsYearShort = "рік"
    override val statsAllTimeShort = "усе"
    override val recapSlideTitles = listOf("Ритм", "Звички", "Артисти", "Треки", "Смак", "Постер")
    override val weekdayNamesShort = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")
    override val recapStreakLabel = "Поточна серія"
    override val recapBestStreakLabel = "Рекорд серії"
    override val recapAvgPerDayLabel = "У середньому за день"
    override val recapHoursHeaderCaps = "АКТИВНІСТЬ ЗА ГОДИНАМИ"
    override val recapWeekdaysHeaderCaps = "ЗА ДНЯМИ ТИЖНЯ"
    override val recapPeakHourLabel = "Пікова година"
    override val recapPeakDayLabel = "Улюблений день"
    override val recapDepthHeaderCaps = "ГЛИБИНА ПРОСЛУХОВУВАННЯ"
    override val recapCompletionLabel = "Дослуховування"
    override val recapSkipsLabel = "Швидкі пропуски"
    override val recapSessionsLabel = "Сесій"
    override val recapMarathonLabel = "Макс. марафон"
    override val recapAvgDurationLabel = "Сер. тривалість"
    override val recapTopAlbumsCaps = "ТОП АЛЬБОМІВ"
    override val recapDiscoveryCaps = "ВІДКРИТТЯ ТА СМАК"
    override val recapNewTracksLabel = "Нових треків"
    override val recapNewArtistsLabel = "Нових артистів"
    override val recapDiversityLabel = "Різноманіття"
    override val recapRepeatCaps = "НА РЕПІТІ"
    override val recapForgottenCaps = "ЗАБУТІ ФАВОРИТИ"
    override val trackTotalTimeLabel = "Загальний час"
    override val trackCompletionLabel = "Дослуховування"
    override val trackSkipsLabel = "Пропусків"
    override val trackRankLabel = "Місце в медіатеці"
    override val trackShareLabel = "Частка прослуховувань"
    override val trackFirstPlayLabel = "Перше прослух."
    override val trackLastPlayLabel = "Останнє"
    override val trackPeakDayLabel = "Рекорд за день"
    override val rztAvailableBadge = "Доступний на РЗТ"
    override val rztVerifyBadge = "РЗТ · Перевірка"
    override val rztMenuAction = "Оцінка на РЗТ"
    override val rztMenuVerifySub = "Відкрити для перевірки"
    override val rztTitle = "РЗТ"
    override val rztScoreOutOf90 = "Оцінка РЗТ / 90"
    override val rztFlomasterScore = "Фломастер"
    override val rztCommunityScore = "Комʼюніті"
    override val rztCriteriaTitle = "РОЗБІР КРИТЕРІЇВ"
    override val rztReviewsTitle = "РЕЦЕНЗІЇ"
    override val rztNoReviews = "Тексти рецензій не завантажені — перейдіть на вкладку «Сайт»."
    override val rztOpenOnSite = "На сайт"
    override val rztNativeTab = "Огляд"
    override val rztWebTab = "Сайт"
    override val rztAlbumMatchBadge = "Збіг за альбомом"
    override val rztCaptchaHint = "РЗТ запросив перевірку SmartCaptcha. Пройдіть перевірку нижче — Platter автоматично оновить оцінку."
    override val rztVerifyAction = "Пройти перевірку"
    override val rztNotFoundHint = "Реліз не знайдено на risazatvorchestvo.com"
    override val rztLoadingHint = "Перевіряємо на РЗТ…"
    override val recapHeaderCaps = "ПІДСУМКИ PLATTER"
    override val recapYourStats = "Ваша статистика"
    override val recapEmptyTitle = "Поки недостатньо прослуховувань"
    override val recapEmptyBody = "Послухайте треки у Platter або Яндекс Музиці, і тут з'являться ваші підсумки."
    override val recapTimePrefix = "≈"
    override val recapMetricsTracks = "Треків"
    override val recapMetricsArtists = "Виконавців"
    override val recapMetricsPeak = "Пік"
    override val recapMetricsDays = "Днів"
    override val recapMetricsVibe = "Вайб"
    override val recapMonthlyActivityCaps = "АКТИВНІСТЬ ЗА МІСЯЦЯМИ"
    override val recapNoArtistData = "Поки недостатньо даних про виконавців"
    override val recapTopArtistCaps = "АРТИСТ №1"
    override val recapToArtist = "До артиста"
    override val recapWaveShort = "Хвиля"
    override val recapTopArtistsCaps = "ТОП ВИКОНАВЦІВ"
    override val recapNoTracksPeriod = "Поки немає прослуханих треків за період"
    override val recapTopTrackCaps = "ТРЕК №1"
    override val recapPlayCta = "Увімкнути"
    override val recapTopTracksCaps = "ТОП ТРЕКІВ"
    override val recapCardReady = "Картка готова!"
    override val recapCardShareHint = "Надішліть постер із підсумками в будь-який месенджер."
    override val recapCreatingPoster = "Створюємо картинку…"
    override val recapShareCardCta = "Поділитися карткою"
    override val recapNextCta = "Далі"
    override val recapShareCta = "Поділитися"
    override val recapPreparing = "Готуємо…"
    override val recapShareChooserTitle = "Поділитися підсумками Platter"
    override val recapWeightedStreamsLabel = "зваж. прослуховувань"
    override val recapAllTimeRangeLabel = "За весь час у Platter та ЯМ"
    override val recapKeyTracksCaps = "ГОЛОВНІ ТРЕКИ"
    override val recapTopArtistLabel = "Топ артист"
    override val recapTopTrackLabel = "Топ трек"
    override val monthNamesShort = listOf("Січ", "Лют", "Бер", "Кві", "Тра", "Чер", "Лип", "Сер", "Вер", "Жов", "Лис", "Гру")
    override val monthNamesFull = listOf("Січень", "Лютий", "Березень", "Квітень", "Травень", "Червень", "Липень", "Серпень", "Вересень", "Жовтень", "Листопад", "Грудень")
    override val addedToQueueMsg = "Додано в чергу"
    override val playingNextMsg = "Увімкнемо наступним"
    override val noArtistsForTrackMsg = "Виконавці треку не вказані"
    override val audioPermissionNeededMsg = "Потрібен доступ до аудіофайлів для локальних треків"
    override val latestVersionInstalledMsg = "Встановлено останню версію"
    override val updateCheckFailedMsg = "Не вдалося перевірити оновлення"
    override val statsClearedMsg = "Статистику прослуховувань очищено"
    override val statsClearFailedMsg = "Не вдалося очистити статистику"
    override val playlistCreatedMsg = "Плейліст створено"
    override val playlistRenamedMsg = "Плейліст перейменовано"
    override val playlistDeletedMsg = "Плейліст видалено"
    override val syncFailedMsg = "Помилка синхронізації"
    override val searchFailedMsg = "Помилка пошуку"
    override val artistLoadFailedMsg = "Не вдалося завантажити виконавця"
    override val playlistOpenFailedMsg = "Не вдалося відкрити плейліст"
    override val albumLikeFailedMsg = "Не вдалося оновити вподобання альбому"
    override val addTrackFailedMsg = "Помилка додавання"
    override val removeTrackFailedMsg = "Не вдалося видалити трек"
    override val updateDownloadFailedMsg = "Помилка завантаження оновлення"
    override val downloadFailedMsg = "Помилка завантаження"
    override val shareTrackChooserTitle = "Поділитися треком"
    override val copyLinkAction = "Скопіювати посилання"
    override val copiedShortLabel = "Скопійовано"
    override val playbackErrorPrefix = "Помилка відтворення"
    override val waveFindFailedMsg = "Не вдалося підібрати треки для хвилі"
    override val waveStartFailedMsg = "Помилка запуску Моєї хвилі"
    override val streamLoadFailedMsg = "Не вдалося завантажити аудіопотік"
}

val LocalPlatterStrings = staticCompositionLocalOf<PlatterStrings> { EnglishStrings }
