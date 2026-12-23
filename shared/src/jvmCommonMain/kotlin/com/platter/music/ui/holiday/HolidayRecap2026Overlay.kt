package com.platter.music.ui.holiday

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TimeOfDayVibe
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatformCrystalVinylCanvas
import com.platter.music.platform.PlatformHolidayFrostVignette
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterLiveAccent
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.deckColorsFor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.platterSlowMarquee
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class FestiveRecapSlide(val index: Int) {
    OPENING(0),
    TIME_MILESTONES(1),
    SEASONS_TIMELINE(2),
    SOUND_CLOCK(3),
    TOP_ARTIST(4),
    TOP_SONG(5),
    TOP_FIVE_SONGS(6),
    ALBUM_DISCOVERY(7),
    MUSICAL_AURA(8),
    WRAPPED_POSTER(9),
}

internal data class RecapSoundtrackPlan(
    val queue: List<Track>,
    val trackBySlide: Map<FestiveRecapSlide, Track>,
)

internal fun computeRecapPreviewStartMs(durationMs: Long): Long =
    if (durationMs >= 90_000L) {
        (durationMs * 0.22).toLong().coerceIn(20_000L, 42_000L)
    } else {
        0L
    }

internal fun resolveRecapSoundtrackPlan(recap: ListeningRecap?): RecapSoundtrackPlan {
    if (recap == null) return RecapSoundtrackPlan(emptyList(), emptyMap())
    val seenIds = HashSet<String>()
    val queue = ArrayList<Track>(15)
    fun push(track: Track?) {
        if (track == null || !seenIds.add(track.id)) return
        if (queue.size < 15) queue += track
    }
    recap.topTracks.forEach { push(it.track) }
    recap.topArtists.forEach { push(it.topTrack) }
    recap.topAlbums.forEach { push(it.firstTrack) }
    push(recap.repeatChampion?.track)
    recap.forgottenFavorites.forEach { push(it.track) }
    if (queue.isEmpty()) return RecapSoundtrackPlan(emptyList(), emptyMap())

    val topSongsPlayable = recap.topTracks.mapNotNull { it.track }
    fun songAt(rankZeroBased: Int): Track =
        topSongsPlayable.getOrNull(rankZeroBased) ?: queue.getOrNull(rankZeroBased) ?: queue.first()

    val topArtist = recap.topArtists.firstOrNull()
    val artistHeroTrack = topArtist?.topTrack
        ?: queue.firstOrNull { tr ->
            topArtist != null && (
                tr.artistRefs.any { it.id == topArtist.artistId } ||
                    (topArtist.name.isNotBlank() && tr.artists.contains(topArtist.name, ignoreCase = true))
                )
        }
        ?: songAt(1)

    val topAlbum = recap.topAlbums.firstOrNull()
    val albumHeroTrack = (topAlbum?.albumId?.takeIf { it.isNotBlank() }?.let { albId ->
        queue.firstOrNull { it.albumId == albId }
    }) ?: topAlbum?.firstTrack ?: songAt(3)

    val trackBySlide = mapOf(
        FestiveRecapSlide.OPENING to songAt(0),
        FestiveRecapSlide.TIME_MILESTONES to songAt(1),
        FestiveRecapSlide.SEASONS_TIMELINE to songAt(2),
        FestiveRecapSlide.SOUND_CLOCK to songAt(2),
        FestiveRecapSlide.TOP_ARTIST to artistHeroTrack,
        FestiveRecapSlide.TOP_SONG to songAt(0),
        FestiveRecapSlide.TOP_FIVE_SONGS to songAt(0),
        FestiveRecapSlide.ALBUM_DISCOVERY to albumHeroTrack,
        FestiveRecapSlide.MUSICAL_AURA to (topSongsPlayable.getOrNull(4) ?: songAt(3)),
        FestiveRecapSlide.WRAPPED_POSTER to songAt(0),
    )
    return RecapSoundtrackPlan(queue = queue, trackBySlide = trackBySlide)
}

@Immutable
private data class FestiveRecapPalette(
    val isDark: Boolean,
    val background: Color,
    val primary: Color,
    val secondary: Color,
    val onPrimary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val error: Color,
    val festiveGold: Color,
    val pineGreen: Color,
    val iceCyan: Color,
    val tonalTileBg: Color,
)

private val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")

private const val STORY_SLIDE_DURATION_MS = 10_000f

private val PLATTER_LAUNCH_DATE_2026: LocalDate = LocalDate.of(2026, 11, 1)
private val YEAR_END_DATE_2026: LocalDate = LocalDate.of(2026, 12, 31)

/**
 * Accounts for Platter's November 2026 launch so active-day ratios never divide a partial
 * Nov-Dec launch window by 365 unless earlier pre-November history was explicitly imported.
 */
internal fun computeRecapSinceLaunchDaySpan(
    recap: ListeningRecap,
    today: LocalDate = LocalDate.now(),
): Pair<Int, Boolean> {
    val hasPreNovData = recap.monthlyActivity.any { it.monthIndex in 1..10 && it.count > 0.0 }
    val effectiveEnd = minOf(today, YEAR_END_DATE_2026)
    return if (!hasPreNovData) {
        val safeEnd = if (effectiveEnd.isBefore(PLATTER_LAUNCH_DATE_2026)) YEAR_END_DATE_2026 else effectiveEnd
        val days = ChronoUnit.DAYS.between(PLATTER_LAUNCH_DATE_2026, safeEnd).toInt() + 1
        maxOf(days, recap.activeDays, 1) to true
    } else {
        val firstMonth = recap.monthlyActivity.firstOrNull { it.count > 0.0 }?.monthIndex ?: 1
        val startDate = LocalDate.of(2026, firstMonth.coerceIn(1, 12), 1)
        val safeEnd = if (effectiveEnd.isBefore(startDate)) YEAR_END_DATE_2026 else effectiveEnd
        val days = ChronoUnit.DAYS.between(startDate, safeEnd).toInt() + 1
        maxOf(days, recap.activeDays, 1).coerceAtMost(365) to false
    }
}

private fun resolveFestiveWinterPalette(isDark: Boolean): FestiveRecapPalette =
    if (isDark) {
        FestiveRecapPalette(
            isDark = true,
            background = Color(0xFF0A121C),
            primary = Color(0xFF8BB8D8),
            secondary = Color(0xFF6B8FA8),
            onPrimary = Color(0xFF071019),
            onSurface = Color(0xFFF3F7FC),
            onSurfaceVariant = Color(0xFFADC1D8),
            outline = Color(0xFF5B7A9E),
            error = Color(0xFFE07A80),
            festiveGold = Color(0xFFDCC79A),
            pineGreen = Color(0xFF6FA38A),
            iceCyan = Color(0xFF9AC5DD),
            tonalTileBg = Color(0xFFF3F7FC).copy(alpha = 0.06f),
        )
    } else {
        FestiveRecapPalette(
            isDark = false,
            background = Color(0xFFEAF3FB),
            primary = Color(0xFF1A6FA8),
            secondary = Color(0xFF237A68),
            onPrimary = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0E1D2F),
            onSurfaceVariant = Color(0xFF3E5570),
            outline = Color(0xFF7B98B8),
            error = Color(0xFFD9383A),
            festiveGold = Color(0xFF9C6D1A),
            pineGreen = Color(0xFF1F6E4A),
            iceCyan = Color(0xFF157699),
            tonalTileBg = Color(0xFF0E1D2F).copy(alpha = 0.045f),
        )
    }

internal data class HolidayRecapCopy(
    val title2026Badge: String,
    val sinceNovLaunchRange: String,
    val loadingText: String,
    val backCta: String,
    val closeCta: String,
    val nextCta: String,
    val creatingShort: String,
    val posterShortCta: String,
    val shareCharacterLine: (String) -> String,
    val shareHeaderLine: (String, String) -> String,
    val openingSubtitleLaunch: String,
    val openingSubtitleYear: String,
    val metricPlays: String,
    val metricTracks: String,
    val metricArtists: String,
    val timeSlideTitle: String,
    val timeTotalLabel: String,
    val deltaLabel: (Int) -> String,
    val minUnit: String,
    val continuousDaysSuffix: (String) -> String,
    val vinylLpSuffix: (Int) -> String,
    val recordsHeading: String,
    val peakDayPrefix: String,
    val peakDayMostPlayed: String,
    val activeDaysLabel: String,
    val outOfSinceNov: (Int, String) -> String,
    val outOfDays: (Int) -> String,
    val longestStreakLabel: String,
    val currentStreakPrefix: String,
    val avgPerDayLabel: String,
    val marathonLabel: String,
    val evolutionTitle: String,
    val peakPrefix: String,
    val monthlyDynamicsTitle: String,
    val tapBarHint: String,
    val launchSinceNovNote: String,
    val seasonsTitle: String,
    val clockSuptitle: String,
    val peakCap: String,
    val weekdayRhythmTitle: String,
    val completionRateLabel: String,
    val avgTrackLabel: String,
    val skipsLabel: String,
    val topArtistSuptitle: String,
    val artistShareSuffix: (Int) -> String,
    val artistHitPrefix: String,
    val sparklineSinceNov: String,
    val sparklineYear: String,
    val openArtistCta: String,
    val artistWaveCta: String,
    val topArtistsListTitle: String,
    val topSongSuptitle: String,
    val withYouSince: (String) -> String,
    val repeatChampionPrefix: String,
    val repeatChampionBurst: (String, String) -> String,
    val topFiveTitle: String,
    val topFiveSubtitle: (Int) -> String,
    val listenTopPlaylistCta: String,
    val albumOfYearTitle: String,
    val discoveriesTitle: String,
    val newArtistsBadge: (Int) -> String,
    val newTracksLabel: String,
    val diversityIndexLabel: String,
    val forgottenTitle: String,
    val forgottenEmpty: String,
    val auraSuptitle: String,
    val diversityAndDiscoveryLabel: String,
    val activeDaysSinceNovLabel: String,
    val activeDaysInYearLabel: String,
    val completionLabel: String,
    val posterBrandHeader: String,
    val posterSinceNovHeader: String,
    val posterYearTotalHeader: String,
    val posterTopArtistsCaps: String,
    val posterTopTracksCaps: String,
    val posterShareHeading: String,
    val posterShareSub: String,
    val sharePosterBusyCta: String,
    val sharePoster2026Cta: String,
    val playTopPlaylistPosterCta: String,
    val allPeriodsCta: String,
    val toPlayerCta: String,
    val emptyTitle: String,
    val emptyBody: String,
    val startWaveCta: String,
    val archetypeMidnightAudiophile: String,
    val archetypeMidnightVinyl: String,
    val archetypeMorningPioneer: String,
    val archetypeDayExplorer: String,
    val archetypeDayConductor: String,
    val archetypeUnbreakable: String,
    val archetypeWorldCollector: String,
    val archetypeEveningVinyl: String,
    val archetypeSubDiversity: (Int) -> String,
    val archetypeSubCompletion: (Int) -> String,
    val archetypeSubNight: String,
    val archetypeSubWarm: (String) -> String,
)

internal fun holidayRecapCopy(language: AppLanguage): HolidayRecapCopy = when (language) {
    AppLanguage.RUSSIAN -> HolidayRecapCopy(
        title2026Badge = "Итоги 2026",
        sinceNovLaunchRange = "Ноябрь — Декабрь 2026",
        loadingText = "Собираем твой 2026 год…",
        backCta = "Назад",
        closeCta = "Закрыть",
        nextCta = "Далее",
        creatingShort = "Создаём…",
        posterShortCta = "Открытка",
        shareCharacterLine = { "Характер: $it" },
        shareHeaderLine = { period, range -> "Platter · Итоги 2026 ($period · $range)" },
        openingSubtitleLaunch = "Твой первый зимний сезон в Platter с запуска в ноябре — в любимых треках и живых цифрах.",
        openingSubtitleYear = "Твой музыкальный год в Platter — в любимых треках, живых цифрах и зимнем хрустале.",
        metricPlays = "Прослушиваний",
        metricTracks = "Треков",
        metricArtists = "Артистов",
        timeSlideTitle = "Сколько музыки вместил 2026?",
        timeTotalLabel = "Всего с музыкой",
        deltaLabel = { if (it >= 0) "+$it% к прошлому" else "$it% к прошлому" },
        minUnit = "мин",
        continuousDaysSuffix = { " · ≈ $it суток без пауз" },
        vinylLpSuffix = { " · как $it виниловых LP" },
        recordsHeading = "Главные рекорды",
        peakDayPrefix = "Самый громкий день — ",
        peakDayMostPlayed = "Чаще всего звучал: ",
        activeDaysLabel = "Дней с музыкой",
        outOfSinceNov = { pct, span -> "$pct% с ноября ($span)" },
        outOfDays = { "из $it" },
        longestStreakLabel = "Рекордная серия",
        currentStreakPrefix = "сейчас ",
        avgPerDayLabel = "В среднем / день",
        marathonLabel = "Марафон",
        evolutionTitle = "Зимняя хроника",
        peakPrefix = "Пик — ",
        monthlyDynamicsTitle = "Динамика по месяцам",
        tapBarHint = "Нажми на столбец для деталей",
        launchSinceNovNote = "Platter появился в ноябре 2026 — показываем реальный старт",
        seasonsTitle = "Сезоны с музыкой",
        clockSuptitle = "Твоя звуковая волна суток",
        peakCap = "ПИК",
        weekdayRhythmTitle = "Ритм недели",
        completionRateLabel = "Дослушиваемость треков",
        avgTrackLabel = "Средний трек",
        skipsLabel = "Пропуски",
        topArtistSuptitle = "Артист #1 в 2026",
        artistShareSuffix = { "$it% прослушиваний" },
        artistHitPrefix = "Хит артиста: ",
        sparklineSinceNov = "Динамика с ноября",
        sparklineYear = "Динамика по месяцам",
        openArtistCta = "Открыть",
        artistWaveCta = "Волна артиста",
        topArtistsListTitle = "Топ-5 артистов 2026",
        topSongSuptitle = "Гимн твоего 2026",
        withYouSince = { "С тобой с $it" },
        repeatChampionPrefix = "Чемпион повторов",
        repeatChampionBurst = { title, plays -> "«$title» — $plays за день" },
        topFiveTitle = "Твой Топ-5 песен 2026",
        topFiveSubtitle = { "Эти пять треков заняли $it% всех твоих прослушиваний. Нажми на любой, чтобы послушать." },
        listenTopPlaylistCta = "Слушать плейлист Топ-2026",
        albumOfYearTitle = "Альбом года",
        discoveriesTitle = "Открытия и вкус",
        newArtistsBadge = { "Новых артистов: $it" },
        newTracksLabel = "Новые треки в коллекции",
        diversityIndexLabel = "Индекс разнообразия",
        forgottenTitle = "Забытые фавориты — верни в 2027",
        forgottenEmpty = "Ты не терял любимые треки в этом году.",
        auraSuptitle = "Твоя музыкальная аура",
        diversityAndDiscoveryLabel = "Разнообразие и открытия",
        activeDaysSinceNovLabel = "Музыкальных дней с ноября",
        activeDaysInYearLabel = "Музыкальных дней",
        completionLabel = "Дослушиваемость",
        posterBrandHeader = "PLATTER · ИТОГИ 2026",
        posterSinceNovHeader = "ВСЕГО С НОЯБРЯ",
        posterYearTotalHeader = "ВСЕГО В 2026",
        posterTopArtistsCaps = "ТОП-5 АРТИСТОВ",
        posterTopTracksCaps = "ТОП-5 ТРЕКОВ",
        posterShareHeading = "Новогодняя открытка\nтвоих итогов 2026",
        posterShareSub = "Сохрани PNG-карточку для сторис или включи свой Топ-2026.",
        sharePosterBusyCta = "Создаём открытку…",
        sharePoster2026Cta = "Поделиться открыткой 2026",
        playTopPlaylistPosterCta = "Включить плейлист Топ-2026",
        allPeriodsCta = "Все периоды",
        toPlayerCta = "В плеер",
        emptyTitle = "С Новым 2027 годом",
        emptyBody = "Твоя первая зимняя пластинка ждёт старта. Включи Мою волну — и здесь соберутся твои главные треки и артисты.",
        startWaveCta = "Включить Мою волну",
        archetypeMidnightAudiophile = "Полуночный аудиофил",
        archetypeMidnightVinyl = "Полуночный хранитель винила",
        archetypeMorningPioneer = "Утренний первооткрыватель",
        archetypeDayExplorer = "Дневной исследователь",
        archetypeDayConductor = "Дневной проводник ритма",
        archetypeUnbreakable = "Несгибаемый меломан",
        archetypeWorldCollector = "Коллекционер новых миров",
        archetypeEveningVinyl = "Вечерний хранитель винила",
        archetypeSubDiversity = { "Ты открыл $it новых артистов с момента старта и удержал высокий индекс разнообразия." },
        archetypeSubCompletion = { "Пластинки крутились от первой до последней секунды — $it% дослушиваний." },
        archetypeSubNight = "Самые важные треки звучали в ночной тишине и задавали настроение всей зиме.",
        archetypeSubWarm = { "Тёплый винил сопровождал твои лучшие дни — особенно в $it." },
    )
    AppLanguage.UKRAINIAN -> HolidayRecapCopy(
        title2026Badge = "Підсумки 2026",
        sinceNovLaunchRange = "Листопад — Грудень 2026",
        loadingText = "Збираємо твій 2026 рік…",
        backCta = "Назад",
        closeCta = "Закрити",
        nextCta = "Далі",
        creatingShort = "Створюємо…",
        posterShortCta = "Листівка",
        shareCharacterLine = { "Характер: $it" },
        shareHeaderLine = { period, range -> "Platter · Підсумки 2026 ($period · $range)" },
        openingSubtitleLaunch = "Твій перший зимовий сезон у Platter з запуску в листопаді — в улюблених треках і живих цифрах.",
        openingSubtitleYear = "Твій музичний рік у Platter — в улюблених треках, живих цифрах і зимовому кришталі.",
        metricPlays = "Прослуховувань",
        metricTracks = "Треків",
        metricArtists = "Виконавців",
        timeSlideTitle = "Скільки музики вмістив 2026?",
        timeTotalLabel = "Разом із музикою",
        deltaLabel = { if (it >= 0) "+$it% до минулого" else "$it% до минулого" },
        minUnit = "хв",
        continuousDaysSuffix = { " · ≈ $it діб без пауз" },
        vinylLpSuffix = { " · як $it вінілових LP" },
        recordsHeading = "Головні рекорди",
        peakDayPrefix = "Найгучніший день — ",
        peakDayMostPlayed = "Найчастіше лунав: ",
        activeDaysLabel = "Днів з музикою",
        outOfSinceNov = { pct, span -> "$pct% з листопада ($span)" },
        outOfDays = { "з $it" },
        longestStreakLabel = "Рекордна серія",
        currentStreakPrefix = "зараз ",
        avgPerDayLabel = "У середньому / день",
        marathonLabel = "Марафон",
        evolutionTitle = "Зимова хроніка",
        peakPrefix = "Пік — ",
        monthlyDynamicsTitle = "Динаміка по місяцях",
        tapBarHint = "Натисни на стовпчик для деталей",
        launchSinceNovNote = "Platter з’явився у листопаді 2026 — показуємо реальний старт",
        seasonsTitle = "Сезони з музикою",
        clockSuptitle = "Твоя звукова хвиля доби",
        peakCap = "ПІК",
        weekdayRhythmTitle = "Ритм тижня",
        completionRateLabel = "Дослуховуваність треків",
        avgTrackLabel = "Середній трек",
        skipsLabel = "Пропуски",
        topArtistSuptitle = "Артист #1 у 2026",
        artistShareSuffix = { "$it% прослуховувань" },
        artistHitPrefix = "Хіт артиста: ",
        sparklineSinceNov = "Динаміка з листопада",
        sparklineYear = "Динаміка по місяцях",
        openArtistCta = "Відкрити",
        artistWaveCta = "Хвиля артиста",
        topArtistsListTitle = "Топ-5 артистів 2026",
        topSongSuptitle = "Гімн твого 2026",
        withYouSince = { "З тобою з $it" },
        repeatChampionPrefix = "Чемпіон повторів",
        repeatChampionBurst = { title, plays -> "«$title» — $plays за день" },
        topFiveTitle = "Твій Топ-5 пісень 2026",
        topFiveSubtitle = { "Ці п’ять треків зайняли $it% усіх твоїх прослуховувань. Натисни на будь-який, щоб послухати." },
        listenTopPlaylistCta = "Слухати плейліст Топ-2026",
        albumOfYearTitle = "Альбом року",
        discoveriesTitle = "Відкриття та смак",
        newArtistsBadge = { "Нових артистів: $it" },
        newTracksLabel = "Нові треки в колекції",
        diversityIndexLabel = "Індекс різноманіття",
        forgottenTitle = "Забуті фаворити — поверни в 2027",
        forgottenEmpty = "Ти не втрачав улюблені треки цього року.",
        auraSuptitle = "Твоя музична аура",
        diversityAndDiscoveryLabel = "Різноманіття та відкриття",
        activeDaysSinceNovLabel = "Музичних днів з листопада",
        activeDaysInYearLabel = "Музичних днів",
        completionLabel = "Дослуховуваність",
        posterBrandHeader = "PLATTER · ПІДСУМКИ 2026",
        posterSinceNovHeader = "РАЗОМ З ЛИСТОПАДА",
        posterYearTotalHeader = "РАЗОМ У 2026",
        posterTopArtistsCaps = "ТОП-5 АРТИСТІВ",
        posterTopTracksCaps = "ТОП-5 ТРЕКІВ",
        posterShareHeading = "Новорічна листівка\nтвоїх підсумків 2026",
        posterShareSub = "Збережи PNG-картку для сторіс або увімкни свій Топ-2026.",
        sharePosterBusyCta = "Створюємо листівку…",
        sharePoster2026Cta = "Поділитися листівкою 2026",
        playTopPlaylistPosterCta = "Увімкнути плейліст Топ-2026",
        allPeriodsCta = "Усі періоди",
        toPlayerCta = "У плеєр",
        emptyTitle = "З Новим 2027 роком",
        emptyBody = "Твоя перша зимова платівка чекає на старт. Увімкни Мою хвилю — і тут зберуться твої головні треки та виконавці.",
        startWaveCta = "Увімкнути Мою хвилю",
        archetypeMidnightAudiophile = "Опівнічний аудіофіл",
        archetypeMidnightVinyl = "Опівнічний охоронець вінілу",
        archetypeMorningPioneer = "Ранковий першовідкривач",
        archetypeDayExplorer = "Денний дослідник",
        archetypeDayConductor = "Денний провідник ритму",
        archetypeUnbreakable = "Незламний меломан",
        archetypeWorldCollector = "Колекціонер нових світів",
        archetypeEveningVinyl = "Вечірній охоронець вінілу",
        archetypeSubDiversity = { "Ти відкрив $it нових артистів від запуску та втримав високий індекс різноманіття." },
        archetypeSubCompletion = { "Платівки крутилися від першої до останньої секунди — $it% дослуховувань." },
        archetypeSubNight = "Найважливіші треки звучали в нічній тиші й задавали настрій усій зимі.",
        archetypeSubWarm = { "Теплий вініл супроводжував твої найкращі дні — особливо в $it." },
    )
    else -> HolidayRecapCopy(
        title2026Badge = "2026 Recap",
        sinceNovLaunchRange = "Nov — Dec 2026",
        loadingText = "Wrapping your 2026…",
        backCta = "Back",
        closeCta = "Close",
        nextCta = "Next",
        creatingShort = "Creating…",
        posterShortCta = "Poster",
        shareCharacterLine = { "Vibe: $it" },
        shareHeaderLine = { period, range -> "Platter · 2026 Recap ($period · $range)" },
        openingSubtitleLaunch = "Your first winter season in Platter since our November launch — favorite tracks, live numbers, and frosted crystal.",
        openingSubtitleYear = "Your year in Platter — told through favorite tracks, live stats, and winter crystal.",
        metricPlays = "Plays",
        metricTracks = "Tracks",
        metricArtists = "Artists",
        timeSlideTitle = "How much music filled 2026?",
        timeTotalLabel = "Total listening time",
        deltaLabel = { if (it >= 0) "+$it% vs previous" else "$it% vs previous" },
        minUnit = "min",
        continuousDaysSuffix = { " · ≈ $it days nonstop" },
        vinylLpSuffix = { " · like $it vinyl LPs" },
        recordsHeading = "Top milestones",
        peakDayPrefix = "Loudest day — ",
        peakDayMostPlayed = "Most replayed: ",
        activeDaysLabel = "Listening days",
        outOfSinceNov = { pct, span -> "$pct% since Nov ($span)" },
        outOfDays = { "of $it" },
        longestStreakLabel = "Best streak",
        currentStreakPrefix = "now ",
        avgPerDayLabel = "Avg / active day",
        marathonLabel = "Marathon",
        evolutionTitle = "Winter Chronicle",
        peakPrefix = "Peak — ",
        monthlyDynamicsTitle = "Monthly activity",
        tapBarHint = "Tap a bar for details",
        launchSinceNovNote = "Platter launched in Nov 2026 — showing your live journey since launch",
        seasonsTitle = "Musical seasons",
        clockSuptitle = "Your 24-hour sound wave",
        peakCap = "PEAK",
        weekdayRhythmTitle = "Weekly rhythm",
        completionRateLabel = "Track completion",
        avgTrackLabel = "Average track",
        skipsLabel = "Skips",
        topArtistSuptitle = "#1 Artist of 2026",
        artistShareSuffix = { "$it% of plays" },
        artistHitPrefix = "Top hit: ",
        sparklineSinceNov = "Trend since November",
        sparklineYear = "Monthly trend",
        openArtistCta = "Open",
        artistWaveCta = "Artist vibe",
        topArtistsListTitle = "Top 5 Artists of 2026",
        topSongSuptitle = "Your 2026 Anthem",
        withYouSince = { "With you since $it" },
        repeatChampionPrefix = "Repeat champion",
        repeatChampionBurst = { title, plays -> "\"$title\" — $plays in one day" },
        topFiveTitle = "Your Top 5 Songs of 2026",
        topFiveSubtitle = { "These five tracks powered $it% of all your plays. Tap any track to listen." },
        listenTopPlaylistCta = "Play Top-2026 Playlist",
        albumOfYearTitle = "Album of the year",
        discoveriesTitle = "Discoveries & taste",
        newArtistsBadge = { "New artists: $it" },
        newTracksLabel = "New tracks discovered",
        diversityIndexLabel = "Diversity index",
        forgottenTitle = "Forgotten favorites — bring into 2027",
        forgottenEmpty = "You kept all your favorite tracks close.",
        auraSuptitle = "Your musical aura",
        diversityAndDiscoveryLabel = "Variety & discovery",
        activeDaysSinceNovLabel = "Active days since Nov",
        activeDaysInYearLabel = "Active days",
        completionLabel = "Completion rate",
        posterBrandHeader = "PLATTER · 2026 RECAP",
        posterSinceNovHeader = "TOTAL SINCE NOV",
        posterYearTotalHeader = "TOTAL IN 2026",
        posterTopArtistsCaps = "TOP 5 ARTISTS",
        posterTopTracksCaps = "TOP 5 TRACKS",
        posterShareHeading = "New Year poster\nof your 2026",
        posterShareSub = "Save a PNG card for stories or play your Top-2026 mix.",
        sharePosterBusyCta = "Creating poster…",
        sharePoster2026Cta = "Share 2026 Poster",
        playTopPlaylistPosterCta = "Play Top-2026 Mix",
        allPeriodsCta = "All periods",
        toPlayerCta = "Back to player",
        emptyTitle = "Happy New Year 2027",
        emptyBody = "Your first winter vinyl is waiting to spin. Start My Vibe to collect your favorite songs and artists.",
        startWaveCta = "Start My Vibe",
        archetypeMidnightAudiophile = "Midnight Audiophile",
        archetypeMidnightVinyl = "Midnight Vinyl Keeper",
        archetypeMorningPioneer = "Morning Pioneer",
        archetypeDayExplorer = "Daytime Explorer",
        archetypeDayConductor = "Daytime Rhythm Conductor",
        archetypeUnbreakable = "Unstoppable Music Lover",
        archetypeWorldCollector = "New Worlds Collector",
        archetypeEveningVinyl = "Evening Vinyl Keeper",
        archetypeSubDiversity = { "You discovered $it new artists since launch and kept your diversity high." },
        archetypeSubCompletion = { "Records spun from first note to fade-out — $it% completion." },
        archetypeSubNight = "Your defining tracks played into the quiet winter nights.",
        archetypeSubWarm = { "Warm vinyl carried your best days — especially in $it." },
    )
}

private data class FestiveArchetypeProfile(
    val title: String,
    val subtitle: String,
    val tags: List<String>,
    val auraColors: List<Color>,
)

private fun resolveArchetypeProfile(
    recap: ListeningRecap,
    palette: FestiveRecapPalette,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
): FestiveArchetypeProfile {
    val localizedPeakMonth = recap.peakMonth?.monthIndex?.let { strings.monthFull(it) } ?: strings.monthFull(12)
    val completion = recap.avgCompletionPercent ?: 85
    val title = when {
        recap.timeOfDayVibe == TimeOfDayVibe.NIGHT && completion >= 82 -> copy.archetypeMidnightAudiophile
        recap.timeOfDayVibe == TimeOfDayVibe.NIGHT -> copy.archetypeMidnightVinyl
        recap.timeOfDayVibe == TimeOfDayVibe.MORNING -> copy.archetypeMorningPioneer
        recap.timeOfDayVibe == TimeOfDayVibe.DAY && recap.diversityPercent >= 65 -> copy.archetypeDayExplorer
        recap.timeOfDayVibe == TimeOfDayVibe.DAY -> copy.archetypeDayConductor
        recap.longestStreakDays >= 21 -> copy.archetypeUnbreakable
        recap.diversityPercent >= 65 -> copy.archetypeWorldCollector
        else -> copy.archetypeEveningVinyl
    }
    val sub = when {
        recap.diversityPercent >= 65 -> copy.archetypeSubDiversity(recap.newArtistsDiscovered)
        completion >= 88 -> copy.archetypeSubCompletion(completion)
        recap.timeOfDayVibe == TimeOfDayVibe.NIGHT -> copy.archetypeSubNight
        else -> copy.archetypeSubWarm(localizedPeakMonth)
    }
    val aura = when (recap.timeOfDayVibe) {
        TimeOfDayVibe.NIGHT -> listOf(Color(0xFF5C6BC0), Color(0xFF9C4DFF), palette.festiveGold)
        TimeOfDayVibe.MORNING -> listOf(Color(0xFF29B6F6), Color(0xFF4DD0E1), palette.festiveGold)
        TimeOfDayVibe.DAY -> listOf(palette.primary, Color(0xFF66BB6A), palette.festiveGold)
        TimeOfDayVibe.EVENING, null -> listOf(palette.primary, Color(0xFFEC407A), palette.festiveGold)
    }
    return FestiveArchetypeProfile(
        title = title,
        subtitle = sub,
        tags = listOf(
            strings.formatTrackCount(recap.uniqueTracks),
            strings.formatArtistCount(recap.uniqueArtists),
            "${copy.peakPrefix}$localizedPeakMonth",
            strings.vibeTitle(recap.timeOfDayVibe ?: TimeOfDayVibe.EVENING),
        ),
        auraColors = aura,
    )
}

@Composable
private fun rememberSlideRevealProgress(
    isCurrentPage: Boolean,
    animationsActive: Boolean,
): State<Float> {
    val anim = remember { Animatable(if (isCurrentPage && !animationsActive) 1f else 0f) }
    LaunchedEffect(isCurrentPage, animationsActive) {
        if (!animationsActive) {
            anim.snapTo(if (isCurrentPage) 1f else 0f)
            return@LaunchedEffect
        }
        if (isCurrentPage) {
            if (anim.value < 0.99f) {
                anim.snapTo(0f)
                anim.animateTo(1f, tween(durationMillis = 760, easing = FastOutSlowInEasing))
            }
        } else {
            anim.snapTo(0f)
        }
    }
    return anim.asState()
}

private fun Modifier.wrappedReveal(
    progress: Float,
    startFrac: Float,
    endFrac: Float,
    slideDp: Dp = 18.dp,
): Modifier = graphicsLayer {
    val span = (endFrac - startFrac).coerceAtLeast(0.01f)
    val t = ((progress - startFrac) / span).coerceIn(0f, 1f)
    val eased = 1f - (1f - t) * (1f - t) * (1f - t)
    alpha = eased
    translationY = (1f - eased) * slideDp.toPx()
    val scale = 0.96f + 0.04f * eased
    scaleX = scale
    scaleY = scale
}

private fun easeOutCubic(t: Float): Float {
    val u = 1f - t.coerceIn(0f, 1f)
    return 1f - u * u * u
}

@Composable
fun HolidayRecap2026Overlay(
    recap: ListeningRecap?,
    isLoading: Boolean,
    fallbackCoverUrl: String?,
    fallbackPrimaryColor: Color?,
    fallbackSecondaryColor: Color?,
    isDarkCover: Boolean,
    currentPlayingTrack: Track?,
    isAudioPlaying: Boolean,
    isAudioBuffering: Boolean,
    isAudioMuted: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    onBeginSoundtrack: (List<Track>, Track, Long) -> Boolean,
    onSwitchSoundtrackTrack: (Track, Long, Boolean) -> Unit,
    onToggleSoundtrackPlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onEndSoundtrack: (restorePrevious: Boolean) -> Unit,
    onPlayTopPlaylistInPlayer: (Track, List<Track>) -> Unit,
    onStartMyWave: () -> Unit,
    onOpenArtist: (Long, String) -> Unit = { _, _ -> },
    onStartWaveByArtist: (Long, String) -> Unit = { _, _ -> },
    onOpenAlbum: (String) -> Unit = {},
    onOpenDetailedStats: () -> Unit,
    onDismiss: () -> Unit,
    statusTopDp: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val uiActions = LocalPlatformUiActions.current
    val strings = LocalPlatterStrings.current
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val scope = rememberCoroutineScope()
    val viewConfig = LocalViewConfiguration.current

    val soundtrackPlan = remember(recap) { resolveRecapSoundtrackPlan(recap) }
    var handedOffToPlayer by remember { mutableStateOf(false) }
    var soundtrackStarted by remember { mutableStateOf(false) }
    var soundtrackUserPaused by remember { mutableStateOf(false) }
    var manualAuditionTrackId by remember { mutableStateOf<String?>(null) }

    val latestOnEndSoundtrack by rememberUpdatedState(onEndSoundtrack)
    DisposableEffect(Unit) {
        onDispose {
            latestOnEndSoundtrack(!handedOffToPlayer)
        }
    }

    fun dismissCleanly() {
        onDismiss()
    }

    PlatformBackHandler(onBack = ::dismissCleanly)

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { FestiveRecapSlide.entries.size })
    val isEmpty = recap != null && recap.totalPlays <= 0

    // Auto-start user's top favorite soundtrack as soon as Recap data arrives
    LaunchedEffect(soundtrackPlan, isEmpty) {
        if (!soundtrackStarted && !isEmpty && soundtrackPlan.queue.isNotEmpty()) {
            val initialSlide = FestiveRecapSlide.entries[pagerState.currentPage]
            val initialTrack = soundtrackPlan.trackBySlide[initialSlide] ?: soundtrackPlan.queue.first()
            val started = onBeginSoundtrack(
                soundtrackPlan.queue,
                initialTrack,
                computeRecapPreviewStartMs(initialTrack.durationMs),
            )
            if (started) {
                soundtrackStarted = true
            }
        }
    }

    // Seamlessly switch favorite track on slide transitions (never restarts same playing track)
    LaunchedEffect(pagerState.currentPage, soundtrackStarted, soundtrackPlan) {
        if (!soundtrackStarted || isEmpty) return@LaunchedEffect
        manualAuditionTrackId = null
        val slide = FestiveRecapSlide.entries[pagerState.currentPage]
        val target = soundtrackPlan.trackBySlide[slide] ?: return@LaunchedEffect
        if (!soundtrackUserPaused && currentPlayingTrack?.id != target.id) {
            onSwitchSoundtrackTrack(
                target,
                computeRecapPreviewStartMs(target.durationMs),
                true,
            )
        }
    }

    val topTrack = recap?.topTracks?.firstOrNull()
    val heroCoverRaw = topTrack?.coverUrl ?: recap?.topArtists?.firstOrNull()?.coverUrl ?: fallbackCoverUrl
    val heroCoverUrl = remember(heroCoverRaw) { heroCoverRaw?.let { formatYandexCoverUrl(it, 600) } }
    val allRecapTracks = remember(recap, soundtrackPlan) {
        val fromTop = recap?.topTracks?.mapNotNull { it.track }.orEmpty()
        if (fromTop.isNotEmpty()) fromTop else soundtrackPlan.queue
    }

    // Unified always-dark winter New Year palette (never flips or redraws on light covers)
    val isDark = true
    val copy = remember(strings.effectiveLanguage) { holidayRecapCopy(strings.effectiveLanguage) }
    val palette = remember { resolveFestiveWinterPalette(isDark = true) }
    val fixedDarkDeckColors = remember { deckColorsFor(true) }
    val fixedLiveAccent = remember(palette) {
        PlatterLiveAccent(
            primary = palette.primary,
            secondary = palette.secondary,
            onPrimary = palette.onPrimary,
            onSurface = palette.onSurface,
            onSurfaceVariant = palette.onSurfaceVariant,
            effectiveBackdrop = palette.background,
            background = palette.background,
            darkMix = if (palette.isDark) 1f else 0f,
            coverWhiteness = if (palette.isDark) 0f else 0.72f,
        )
    }
    val fixedLiveAccentProvider = remember(fixedLiveAccent) { { fixedLiveAccent } }

    val launchSpanInfo = remember(recap) {
        recap?.let { computeRecapSinceLaunchDaySpan(it) } ?: (61 to true)
    }

    val liveTimeSecState = remember { mutableFloatStateOf(3.2f) }
    val timeSecProvider = remember(liveTimeSecState) { { liveTimeSecState.floatValue } }
    val dampedBeatState = remember { mutableFloatStateOf(0f) }
    val dampedEnergyState = remember { mutableFloatStateOf(0f) }
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val calmRhythmCache = remember { arrayOf<com.platter.music.playback.AudioRhythmSnapshot?>(null) }
    val calmRhythmProvider = remember {
        {
            val cur = latestRhythmProvider()
            val e = dampedEnergyState.floatValue
            val b = dampedBeatState.floatValue
            val prev = calmRhythmCache[0]
            if (prev != null && prev.energy == e && prev.bassPulse == b && prev.spectrum === cur.spectrum) {
                prev
            } else {
                cur.copy(energy = e, bassPulse = b).also { calmRhythmCache[0] = it }
            }
        }
    }
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L && (ns - lastNs) < 16_000_000L) return@withFrameNanos
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    liveTimeSecState.floatValue += dt
                    val raw = latestRhythmProvider()
                    dampedBeatState.floatValue = smoothExp(dampedBeatState.floatValue, raw.bassPulse.coerceIn(0f, 1f), ratePerSec = 3.2f, dtSec = dt)
                    dampedEnergyState.floatValue = smoothExp(dampedEnergyState.floatValue, raw.energy.coerceIn(0f, 1f), ratePerSec = 3.2f, dtSec = dt)
                }
                lastNs = ns
            }
        }
    }

    var isSharing by remember { mutableStateOf(false) }
    var isHoldingStory by remember { mutableStateOf(false) }
    val storyProgressState = remember { mutableFloatStateOf(0f) }

    // Story auto-advance timer (slides 0..8; final poster slide stays until user acts)
    val shouldAutoAdvance = !isEmpty &&
        recap != null &&
        animationsActive &&
        !pagerState.isScrollInProgress &&
        !isHoldingStory &&
        !isSharing &&
        pagerState.currentPage < FestiveRecapSlide.entries.lastIndex
    val latestShouldAdvance by rememberUpdatedState(shouldAutoAdvance)
    LaunchedEffect(pagerState.currentPage, isEmpty, recap != null) {
        storyProgressState.floatValue = 0f
        if (isEmpty || recap == null || pagerState.currentPage >= FestiveRecapSlide.entries.lastIndex) {
            return@LaunchedEffect
        }
        val startPage = pagerState.currentPage
        var lastNs = 0L
        while (storyProgressState.floatValue < 1f) {
            withFrameNanos { ns ->
                if (!latestShouldAdvance) {
                    lastNs = 0L
                } else {
                    if (lastNs != 0L) {
                        val deltaMs = ((ns - lastNs) / 1_000_000f).coerceIn(0f, 64f)
                        storyProgressState.floatValue = (storyProgressState.floatValue + deltaMs / STORY_SLIDE_DURATION_MS).coerceAtMost(1f)
                    }
                    lastNs = ns
                }
            }
        }
        if (pagerState.currentPage == startPage && startPage < FestiveRecapSlide.entries.lastIndex) {
            scope.launch {
                pagerState.animateScrollToPage(
                    startPage + 1,
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 240f),
                )
            }
        }
    }

    val onAuditionTrackCb = remember(onSwitchSoundtrackTrack) {
        { track: Track ->
            soundtrackUserPaused = false
            manualAuditionTrackId = track.id
            onSwitchSoundtrackTrack(track, computeRecapPreviewStartMs(track.durationMs), true)
        }
    }
    val onOpenArtistCb = remember(onDismiss, onOpenArtist) {
        { aid: Long, name: String ->
            onDismiss()
            onOpenArtist(aid, name)
        }
    }
    val onStartWaveByArtistCb = remember(onEndSoundtrack, onDismiss, onStartWaveByArtist) {
        { aid: Long, name: String ->
            handedOffToPlayer = true
            onEndSoundtrack(false)
            onDismiss()
            onStartWaveByArtist(aid, name)
        }
    }
    val onPlayAllTopCb = remember(onPlayTopPlaylistInPlayer) {
        { startTr: Track, list: List<Track> ->
            handedOffToPlayer = true
            onPlayTopPlaylistInPlayer(startTr, list)
        }
    }
    val onOpenAlbumCb = remember(onDismiss, onOpenAlbum) {
        { albId: String ->
            onDismiss()
            onOpenAlbum(albId)
        }
    }

    fun triggerShare() {
        val current = recap ?: return
        if (isSharing || current.totalPlays <= 0) return
        scope.launch {
            isSharing = true
            val localizedPeriod = strings.statsPeriodFull(current.period)
            val localizedRange = if (launchSpanInfo.second && current.period == PlayStatsPeriod.YEAR) {
                copy.sinceNovLaunchRange
            } else {
                strings.localizedPeriodRange(current.period, current.periodRangeLabel)
            }
            val archetype = resolveArchetypeProfile(current, palette, strings, copy).title
            val summaryText = buildString {
                appendLine(copy.shareHeaderLine(localizedPeriod, localizedRange))
                appendLine("${strings.formatPlaysCount(current.totalPlays)} · ≈ ${strings.formatListeningTime(current.estimatedMinutes)}")
                appendLine(copy.shareCharacterLine(archetype))
                current.topArtists.firstOrNull()?.let { appendLine("${strings.recapTopArtistLabel}: ${it.name} (${it.sharePercent}%)") }
                current.topTracks.firstOrNull()?.let {
                    appendLine("${strings.recapTopTrackLabel}: ${it.title} — ${it.artists} (${strings.formatPlaysCount(it.plays)})")
                }
            }.trim()
            uiActions.shareRecapPoster(
                recap = current,
                strings = strings,
                coverUrl = heroCoverRaw,
                bgColor = palette.background.toArgb(),
                surfaceColor = palette.background.toArgb(),
                surfaceVariantColor = palette.tonalTileBg.toArgb(),
                primaryColor = palette.primary.toArgb(),
                onPrimaryColor = palette.onPrimary.toArgb(),
                onSurfaceColor = palette.onSurface.toArgb(),
                mutedColor = palette.onSurfaceVariant.toArgb(),
                outlineColor = palette.outline.toArgb(),
                vinylBodyColor = deckColors.vinylBody.toArgb(),
                summaryText = summaryText,
            )
            isSharing = false
        }
    }

    val recapBgBackdrop = rememberLiquidGlassBackdrop()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp

        // 1. Calm winter backdrop captured once into recapBgBackdrop; subtle beat glow + snowfall render right above without forcing 60-120 Hz re-record
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(recapBgBackdrop)
                .background(
                    Brush.verticalGradient(
                        0.00f to palette.background,
                        0.45f to lerp(palette.background, palette.primary, if (palette.isDark) 0.14f else 0.10f),
                        0.78f to lerp(palette.background, palette.secondary, if (palette.isDark) 0.12f else 0.08f),
                        1.00f to palette.background,
                    ),
                ),
        )
        val recapSnowSprites = rememberHolidaySnowSpriteAtlas(isDark = palette.isDark)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            val rhythm = calmRhythmProvider()
            val beatGlow = (rhythm.bassPulse * 0.55f + rhythm.energy * 0.45f).coerceIn(0f, 1f)
            if (beatGlow > 0.01f) {
                val radius = maxOf(w, h) * (0.48f + 0.08f * beatGlow)
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to palette.primary.copy(alpha = (if (palette.isDark) 0.045f else 0.03f) * beatGlow),
                        0.65f to palette.secondary.copy(alpha = (if (palette.isDark) 0.025f else 0.015f) * beatGlow),
                        1f to Color.Transparent,
                        center = Offset(w * 0.5f, h * 0.38f),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(w * 0.5f, h * 0.38f),
                )
            }
            drawHolidaySnowfall(
                isDark = palette.isDark,
                timeSec = timeSecProvider(),
                isLandscape = isLandscape,
                sprites = recapSnowSprites,
            )
        }

        val staticFrostTimeProvider = remember { { 3.2f } }
        PlatformHolidayFrostVignette(
            isDark = palette.isDark,
            timeSecProvider = staticFrostTimeProvider,
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Foreground Story Chrome + Pager
        CompositionLocalProvider(
            LocalPlatterDeckColors provides fixedDarkDeckColors,
            LocalGlassBgBackdrop provides recapBgBackdrop,
            LocalPlatterLiveAccentProvider provides fixedLiveAccentProvider,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 10.dp, bottom = 10.dp, start = if (isLandscape) 24.dp else 16.dp, end = if (isLandscape) 24.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Segmented Spotify-Wrapped Story Progress Bars (drawn strictly in Canvas to prevent frame recompositions)
                if (!isEmpty && recap != null) {
                    val curIdx = pagerState.currentPage
                    val trackBgColor = palette.onSurface.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
                    val activeFillBrush = remember(palette) {
                        Brush.horizontalGradient(listOf(palette.primary.copy(alpha = 0.85f), palette.primary))
                    }
                    val pastFillBrush = remember(palette) {
                        Brush.horizontalGradient(listOf(palette.onSurface.copy(alpha = 0.68f), palette.onSurface.copy(alpha = 0.58f)))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FestiveRecapSlide.entries.forEach { slide ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable { scope.launch { pagerState.animateScrollToPage(slide.index) } }
                                    .padding(vertical = 4.dp),
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (slide.index == curIdx) 3.5.dp else 2.5.dp)
                                        .clip(CircleShape),
                                ) {
                                    drawRect(color = trackBgColor)
                                    val fillFrac = when {
                                        slide.index < curIdx -> 1f
                                        slide.index > curIdx -> 0f
                                        slide.index == FestiveRecapSlide.entries.lastIndex -> 1f
                                        else -> storyProgressState.floatValue.coerceIn(0f, 1f)
                                    }
                                    if (fillFrac > 0f) {
                                        drawRect(
                                            brush = if (slide.index == curIdx) activeFillBrush else pastFillBrush,
                                            size = Size(size.width * fillFrac, size.height),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                // Header: Live Soundtrack Capsule (no visualizer) + Close / Prev-Next controls
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val displayedTrack = currentPlayingTrack ?: topTrack?.track
                    val soundtrackActiveVisual = !soundtrackUserPaused && (isAudioPlaying || isAudioBuffering || soundtrackStarted)
                    if (!isEmpty && displayedTrack != null) {
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .liquidGlass(
                                        cornerRadius = 999.dp,
                                        isDark = palette.isDark,
                                        tint = if (soundtrackActiveVisual) palette.primary else Color.Transparent,
                                        strong = false,
                                        useContentBackdrop = false,
                                        blurRadius = 0.dp,
                                        shapeOverride = CircleShape,
                                        tintAlphaScale = 0.54f,
                                    )
                                    .clickable(role = Role.Button) {
                                        soundtrackUserPaused = soundtrackActiveVisual
                                        onToggleSoundtrackPlayPause()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(palette.tonalTileBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        displayedTrack.coverUrl(200)?.let { url ->
                                            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } ?: Icon(Icons.Rounded.Album, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(15.dp))
                                    }
                                    Column(
                                        modifier = Modifier.widthIn(max = if (isLandscape) 260.dp else 176.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                    ) {
                                        Text(
                                            text = displayedTrack.title,
                                            fontSize = 11.5.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            modifier = Modifier.platterSlowMarquee(animationsActive),
                                        )
                                        Text(
                                            text = displayedTrack.artists,
                                            fontSize = 9.5.sp,
                                            lineHeight = 11.sp,
                                            color = palette.onSurfaceVariant,
                                            maxLines = 1,
                                            modifier = Modifier.platterSlowMarquee(animationsActive),
                                        )
                                    }
                                    Icon(
                                        imageVector = if (soundtrackActiveVisual) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = palette.onSurface,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }

                            RecapGlassIconButton(
                                palette = palette,
                                onClick = onToggleMute,
                                size = 34.dp,
                            ) {
                                Icon(
                                    imageVector = if (isAudioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = if (isAudioMuted) palette.error else palette.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.liquidGlass(
                                cornerRadius = 999.dp,
                                isDark = palette.isDark,
                                tint = palette.festiveGold,
                                strong = false,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                shapeOverride = CircleShape,
                                tintAlphaScale = 0.54f,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(14.dp))
                                Text(copy.title2026Badge, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isLandscape && !isEmpty && recap != null) {
                            RecapGlassIconButton(
                                palette = palette,
                                onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                                size = 34.dp,
                                enabled = pagerState.currentPage > 0,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back, tint = palette.onSurface, modifier = Modifier.size(17.dp))
                            }
                            RecapGlassIconButton(
                                palette = palette,
                                onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(FestiveRecapSlide.entries.lastIndex)) } },
                                size = 34.dp,
                                enabled = pagerState.currentPage < FestiveRecapSlide.entries.lastIndex,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = strings.recapNextCta, tint = palette.onSurface, modifier = Modifier.size(17.dp))
                            }
                        }
                        RecapGlassIconButton(
                            palette = palette,
                            onClick = ::dismissCleanly,
                            size = 34.dp,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = palette.onSurface, modifier = Modifier.size(17.dp))
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Main Story Pager Body with hold-to-pause + edge-tap navigation
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .pointerInput(isEmpty, recap != null) {
                            if (isEmpty || recap == null) return@pointerInput
                            val touchSlop = viewConfig.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                                isHoldingStory = true
                                val downPos = down.position
                                val downTime = down.uptimeMillis
                                var movedPastSlop = false
                                var upPos = downPos
                                var upTime = downTime
                                var upConsumed = false
                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if ((ch.position - downPos).getDistance() > touchSlop) {
                                            movedPastSlop = true
                                        }
                                        if (ch.changedToUpIgnoreConsumed()) {
                                            upPos = ch.position
                                            upTime = ch.uptimeMillis
                                            upConsumed = ch.isConsumed
                                            break
                                        }
                                        if (!ch.pressed) break
                                    }
                                } finally {
                                    isHoldingStory = false
                                }
                                if (!movedPastSlop && !upConsumed && upTime - downTime < 260L) {
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val xFrac = upPos.x / w
                                    if (xFrac <= 0.24f && pagerState.currentPage > 0) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                    } else if (xFrac >= 0.76f && pagerState.currentPage < FestiveRecapSlide.entries.lastIndex) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        recap == null && isLoading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = palette.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(34.dp))
                                Text(copy.loadingText, fontSize = 14.sp, color = palette.onSurface, fontWeight = FontWeight.Medium)
                            }
                        }
                        recap == null || recap.totalPlays <= 0 -> {
                            EmptyFestive2027Card(
                                palette = palette,
                                copy = copy,
                                isLandscape = isLandscape,
                                timeSecProvider = timeSecProvider,
                                onStartWave = {
                                    handedOffToPlayer = true
                                    onEndSoundtrack(false)
                                    onDismiss()
                                    onStartMyWave()
                                },
                            )
                        }
                        else -> {
                            HorizontalPager(
                                state = pagerState,
                                flingBehavior = PagerDefaults.flingBehavior(
                                    state = pagerState,
                                    snapAnimationSpec = spring(dampingRatio = 0.92f, stiffness = 240f),
                                ),
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                val slide = FestiveRecapSlide.entries[page]
                                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                val scaleVal = 1f - abs(pageOffset) * 0.045f
                                val alphaVal = 1f - abs(pageOffset) * 0.34f
                                val reveal by rememberSlideRevealProgress(
                                    isCurrentPage = pagerState.currentPage == page,
                                    animationsActive = animationsActive,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = scaleVal
                                            scaleY = scaleVal
                                            alpha = alphaVal
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when (slide) {
                                        FestiveRecapSlide.OPENING -> Slide1Opening(palette, recap, strings, copy, launchSpanInfo.second, heroCoverUrl, isLandscape, timeSecProvider, reveal, calmRhythmProvider)
                                        FestiveRecapSlide.TIME_MILESTONES -> Slide2TimeMilestones(palette, recap, strings, copy, launchSpanInfo, isLandscape, reveal)
                                        FestiveRecapSlide.SEASONS_TIMELINE -> Slide3SeasonsTimeline(palette, recap, strings, copy, launchSpanInfo.second, isLandscape, reveal)
                                        FestiveRecapSlide.SOUND_CLOCK -> Slide4SoundClock(palette, recap, strings, copy, isLandscape, reveal, calmRhythmProvider)
                                        FestiveRecapSlide.TOP_ARTIST -> Slide5TopArtist(
                                            palette = palette,
                                            recap = recap,
                                            strings = strings,
                                            copy = copy,
                                            isLaunchedSinceNov = launchSpanInfo.second,
                                            isLandscape = isLandscape,
                                            animationsActive = animationsActive,
                                            reveal = reveal,
                                            currentPlayingTrackId = currentPlayingTrack?.id,
                                            isAudioPlaying = isAudioPlaying,
                                            rhythmProvider = calmRhythmProvider,
                                            onAuditionTrack = onAuditionTrackCb,
                                            onOpenArtist = onOpenArtistCb,
                                            onStartWaveByArtist = onStartWaveByArtistCb,
                                        )
                                        FestiveRecapSlide.TOP_SONG -> Slide6TopSong(
                                            palette = palette,
                                            recap = recap,
                                            strings = strings,
                                            copy = copy,
                                            isLandscape = isLandscape,
                                            animationsActive = animationsActive,
                                            reveal = reveal,
                                            currentPlayingTrackId = currentPlayingTrack?.id,
                                            isAudioPlaying = isAudioPlaying,
                                            rhythmProvider = calmRhythmProvider,
                                            timeSecProvider = timeSecProvider,
                                            onAuditionTrack = onAuditionTrackCb,
                                        )
                                        FestiveRecapSlide.TOP_FIVE_SONGS -> Slide7TopFiveSongs(
                                            palette = palette,
                                            recap = recap,
                                            strings = strings,
                                            copy = copy,
                                            allTracks = allRecapTracks,
                                            isLandscape = isLandscape,
                                            animationsActive = animationsActive,
                                            reveal = reveal,
                                            currentPlayingTrackId = currentPlayingTrack?.id,
                                            isAudioPlaying = isAudioPlaying && !isAudioMuted,
                                            rhythmProvider = calmRhythmProvider,
                                            timeSecProvider = timeSecProvider,
                                            onAuditionTrack = onAuditionTrackCb,
                                            onPlayAllTop = onPlayAllTopCb,
                                        )
                                        FestiveRecapSlide.ALBUM_DISCOVERY -> Slide8AlbumDiscovery(
                                            palette = palette,
                                            recap = recap,
                                            strings = strings,
                                            copy = copy,
                                            isLandscape = isLandscape,
                                            animationsActive = animationsActive,
                                            reveal = reveal,
                                            onOpenAlbum = onOpenAlbumCb,
                                            onAuditionTrack = onAuditionTrackCb,
                                        )
                                        FestiveRecapSlide.MUSICAL_AURA -> Slide9MusicalAura(palette, recap, strings, copy, launchSpanInfo, isLandscape, timeSecProvider, reveal, calmRhythmProvider)
                                        FestiveRecapSlide.WRAPPED_POSTER -> Slide10WrappedPoster(
                                            palette = palette,
                                            recap = recap,
                                            strings = strings,
                                            copy = copy,
                                            isLaunchedSinceNov = launchSpanInfo.second,
                                            heroCoverUrl = heroCoverUrl,
                                            allTracks = allRecapTracks,
                                            isLandscape = isLandscape,
                                            animationsActive = animationsActive,
                                            timeSecProvider = timeSecProvider,
                                            reveal = reveal,
                                            isSharing = isSharing,
                                            onShare = ::triggerShare,
                                            onPlayTopMix = onPlayAllTopCb,
                                            onOpenDetailedStats = {
                                                onDismiss()
                                                onOpenDetailedStats()
                                            },
                                            onDismiss = ::dismissCleanly,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Mobile Navigation Controls (icons-only translucent glass)
                if (!isLandscape && !isEmpty && recap != null) {
                    val cur = pagerState.currentPage
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (cur > 0) {
                            RecapGlassIconButton(
                                palette = palette,
                                size = 42.dp,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            (cur - 1).coerceAtLeast(0),
                                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 240f),
                                        )
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = copy.backCta,
                                    tint = palette.onSurface,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(42.dp))
                        }

                        Text(
                            text = "${cur + 1} / ${FestiveRecapSlide.entries.size}",
                            style = TabularNumStyle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onSurfaceVariant,
                        )

                        RecapGlassIconButton(
                            palette = palette,
                            size = 42.dp,
                            tint = palette.primary,
                            enabled = !(cur == FestiveRecapSlide.entries.lastIndex && isSharing),
                            onClick = {
                                if (cur < FestiveRecapSlide.entries.lastIndex) {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            cur + 1,
                                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 240f),
                                        )
                                    }
                                } else {
                                    triggerShare()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = if (cur < FestiveRecapSlide.entries.lastIndex) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Share,
                                contentDescription = if (cur < FestiveRecapSlide.entries.lastIndex) copy.nextCta else copy.posterShortCta,
                                tint = palette.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3. Frosted pine-bough garland crowning top bezel
        val garlandCache = remember { HolidayGarlandCache() }
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTopDp + 52.dp),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            val baseY = (statusTopDp - 8.dp).coerceAtLeast(2.dp).toPx()
            drawPineBoughGarland(
                isDark = palette.isDark,
                timeSec = timeSecProvider(),
                width = w,
                baseY = baseY,
                isLandscape = isLandscape,
                cache = garlandCache,
            )
        }
    }
}

@Composable
private fun MiniEqualizerBars(
    isPlaying: Boolean,
    isBuffering: Boolean,
    color: Color,
    rhythmProvider: () -> AudioRhythmSnapshot,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 16.dp, height = 14.dp)) {
        val barCount = 4
        val gap = 1.6.dp.toPx()
        val barW = (size.width - gap * (barCount - 1)) / barCount
        val maxH = size.height
        val rhythm = rhythmProvider()
        val timeSec = timeSecProvider()
        for (i in 0 until barCount) {
            val targetH = when {
                isBuffering -> 0.28f + 0.22f * abs(sin(timeSec * 4.5f + i * 1.1f))
                isPlaying -> {
                    val specIdx = (i * 5 + 2).coerceIn(0, rhythm.spectrum.lastIndex)
                    val specVal = rhythm.spectrum[specIdx].coerceIn(0f, 1f)
                    val waveFallback = (0.32f + 0.56f * abs(sin(timeSec * 5.2f + i * 1.35f))) * (0.55f + 0.45f * rhythm.energy.coerceAtLeast(0.45f))
                    maxOf(0.20f, specVal * 0.92f + waveFallback * 0.55f).coerceIn(0.20f, 1f)
                }
                else -> 0.22f
            }
            val barH = maxH * targetH
            val x = i * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, maxH - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
            )
        }
    }
}

@Composable
private fun RecapGlassIconButton(
    palette: FestiveRecapPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    tint: Color = Color.Transparent,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { alpha = if (enabled) 1f else 0.40f }
            .liquidGlass(
                cornerRadius = 999.dp,
                isDark = palette.isDark,
                tint = tint,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                shapeOverride = CircleShape,
                tintAlphaScale = 0.56f,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun RecapGlassPillButton(
    palette: FestiveRecapPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = palette.primary,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .liquidGlass(
                cornerRadius = 999.dp,
                isDark = palette.isDark,
                tint = tint,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                shapeOverride = CircleShape,
                tintAlphaScale = 0.58f,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

@Composable
private fun RecapGlassCard(
    palette: FestiveRecapPalette,
    modifier: Modifier = Modifier,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.liquidGlass(
            cornerRadius = 22.dp,
            isDark = palette.isDark,
            tint = if (tint != Color.Transparent) tint.copy(alpha = 0.24f) else Color.Transparent,
            strong = strong,
            useContentBackdrop = false,
            blurRadius = 0.dp,
            refractionThickness = 15.dp,
            backdropMinIntervalMs = 50L,
            tintAlphaScale = 0.60f,
        ),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        content()
    }
}

@Composable
private fun RecapTonalTile(
    label: String,
    value: String,
    palette: FestiveRecapPalette,
    modifier: Modifier = Modifier,
    sub: String? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.tonalTileBg)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, fontSize = 10.5.sp, color = palette.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = value,
            style = TabularNumStyle,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!sub.isNullOrBlank()) {
            Text(sub, style = TabularNumStyle, fontSize = 10.sp, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RecapProgressBar(
    label: String,
    valueText: String,
    fraction: Float,
    palette: FestiveRecapPalette,
    modifier: Modifier = Modifier,
    fillColor: Color = palette.primary,
) {
    val frac = fraction.coerceIn(0.02f, 1f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = palette.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(valueText, style = TabularNumStyle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fillColor, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.onSurface.copy(alpha = if (palette.isDark) 0.12f else 0.10f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fillColor.copy(alpha = 0.78f)),
            )
        }
    }
}

@Composable
private fun FestiveVinylDisc(
    coverUrl: String?,
    palette: FestiveRecapPalette,
    sizeDp: Dp,
    timeSecProvider: () -> Float,
    rhythmProvider: () -> AudioRhythmSnapshot = { AudioRhythmSnapshot.ZERO },
) {
    Box(
        modifier = Modifier
            .size(sizeDp)
            .graphicsLayer {
                val pulse = rhythmProvider().bassPulse.coerceIn(0f, 1f)
                val sc = 1f + pulse * 0.010f
                scaleX = sc
                scaleY = sc
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            val r = minOf(w, h) * 0.468f
            val c = Offset(w * 0.5f, h * 0.5f)
            val glowAlpha = 0.035f + rhythmProvider().energy.coerceIn(0f, 1f) * 0.030f
            drawCircle(
                brush = Brush.radialGradient(
                    0.58f to palette.primary.copy(alpha = if (palette.isDark) glowAlpha else glowAlpha * 0.6f),
                    1.08f to Color.Transparent,
                    center = c,
                    radius = r * 1.10f,
                ),
                radius = r * 1.10f,
                center = c,
            )
        }

        PlatformCrystalVinylCanvas(
            accent = palette.primary,
            secondary = palette.secondary,
            isDark = palette.isDark,
            timeSecProvider = timeSecProvider,
            modifier = Modifier.fillMaxSize(),
        )

        val labelSize = sizeDp * 0.39f
        Box(
            modifier = Modifier
                .size(labelSize)
                .graphicsLayer {
                    rotationZ = (timeSecProvider() * 14f) % 360f
                }
                .clip(CircleShape)
                .border(1.4.dp, Color.White.copy(alpha = if (palette.isDark) 0.65f else 0.85f), CircleShape)
                .background(palette.tonalTileBg),
            contentAlignment = Alignment.Center,
        ) {
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(model = coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = palette.festiveGold,
                    modifier = Modifier.size(labelSize * 0.48f),
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rPin = 4.5.dp.toPx()
                drawCircle(color = palette.background.copy(alpha = 0.88f), radius = rPin)
                drawCircle(color = Color.White.copy(alpha = 0.78f), radius = rPin, style = Stroke(width = 1.dp.toPx()))
            }
        }
    }
}

// ---------------- SLIDE 1: OPENING ----------------
@Composable
private fun Slide1Opening(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLaunchedSinceNov: Boolean,
    heroCoverUrl: String?,
    isLandscape: Boolean,
    timeSecProvider: () -> Float,
    reveal: Float,
    rhythmProvider: () -> AudioRhythmSnapshot,
) {
    val countP = easeOutCubic(reveal)
    val vinyl: @Composable () -> Unit = {
        Box(modifier = Modifier.wrappedReveal(reveal, 0f, 0.45f, 22.dp)) {
            FestiveVinylDisc(
                coverUrl = heroCoverUrl,
                palette = palette,
                sizeDp = if (isLandscape) 294.dp else 258.dp,
                timeSecProvider = timeSecProvider,
                rhythmProvider = rhythmProvider,
            )
        }
    }
    val rangeChipText = if (isLaunchedSinceNov && recap.period == PlayStatsPeriod.YEAR) {
        copy.sinceNovLaunchRange
    } else {
        strings.localizedPeriodRange(recap.period, recap.periodRangeLabel)
    }
    val editorial: @Composable () -> Unit = {
        Column(
            horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = palette.festiveGold.copy(alpha = 0.16f),
                border = BorderStroke(0.9.dp, palette.festiveGold.copy(alpha = 0.42f)),
                modifier = Modifier.wrappedReveal(reveal, 0.08f, 0.48f),
            ) {
                Text(
                    text = rangeChipText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.festiveGold,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                )
            }
            Text(
                text = "2026",
                style = TabularNumStyle,
                fontSize = if (isLandscape) 64.sp else 58.sp,
                lineHeight = if (isLandscape) 66.sp else 60.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-2).sp,
                color = palette.onSurface,
                modifier = Modifier.wrappedReveal(reveal, 0.16f, 0.58f),
            )
            Text(
                text = if (isLaunchedSinceNov) copy.openingSubtitleLaunch else copy.openingSubtitleYear,
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                color = palette.onSurfaceVariant,
                textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                modifier = Modifier.wrappedReveal(reveal, 0.28f, 0.72f),
            )
            Spacer(Modifier.height(2.dp))
            RecapGlassCard(
                palette = palette,
                modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.42f, 0.94f),
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapTonalTile(copy.metricPlays, "${(recap.totalPlays * countP).roundToInt()}", palette, Modifier.weight(1f))
                    RecapTonalTile(copy.metricTracks, "${(recap.uniqueTracks * countP).roundToInt()}", palette, Modifier.weight(1f))
                    RecapTonalTile(copy.metricArtists, "${(recap.uniqueArtists * countP).roundToInt()}", palette, Modifier.weight(1f))
                }
            }
        }
    }
    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Box(Modifier.weight(0.42f), contentAlignment = Alignment.Center) { vinyl() }
            Box(Modifier.weight(0.58f).verticalScroll(rememberScrollState())) { editorial() }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            vinyl()
            editorial()
        }
    }
}

// ---------------- SLIDE 2: TIME & MILESTONES ----------------
@Composable
private fun Slide2TimeMilestones(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    launchSpanInfo: Pair<Int, Boolean>,
    isLandscape: Boolean,
    reveal: Float,
) {
    val countP = easeOutCubic(reveal)
    val animMins = (recap.estimatedMinutes * countP).roundToInt().coerceAtLeast(if (recap.estimatedMinutes > 0) 1 else 0)
    val continuousDays = recap.estimatedMinutes / 1440.0
    val vinylAlbumsEq = (recap.estimatedMinutes / 42.0).roundToInt().coerceAtLeast(1)
    val (daySpan, isSinceNovLaunch) = launchSpanInfo
    val activeSharePct = ((recap.activeDays * 100) / daySpan.coerceAtLeast(1)).coerceIn(1, 100)

    val heroBlock: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, tint = palette.primary, modifier = m.wrappedReveal(reveal, 0.05f, 0.55f)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(18.dp))
                        Text(copy.timeTotalLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold)
                    }
                    recap.periodDeltaPercent?.let { delta ->
                        val isPos = delta >= 0
                        val dCol = if (isPos) palette.pineGreen else palette.error
                        Surface(shape = CircleShape, color = dCol.copy(alpha = 0.16f), border = BorderStroke(0.8.dp, dCol.copy(alpha = 0.45f))) {
                            Text(
                                text = copy.deltaLabel(delta),
                                style = TabularNumStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = dCol,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "$animMins ${copy.minUnit}",
                    style = TabularNumStyle,
                    fontSize = if (isLandscape) 46.sp else 42.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Black,
                    color = palette.onSurface,
                )
                Text(
                    text = buildString {
                        append(strings.formatListeningTime(recap.estimatedMinutes))
                        if (continuousDays >= 1.0) {
                            append(copy.continuousDaysSuffix("%.1f".format(continuousDays)))
                        } else {
                            append(copy.vinylLpSuffix(vinylAlbumsEq))
                        }
                    },
                    style = TabularNumStyle,
                    fontSize = 13.sp,
                    color = palette.onSurfaceVariant,
                )
            }
        }
    }

    val milestonesBlock: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.25f, 0.88f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(copy.recordsHeading, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                recap.peakDay?.let { peak ->
                    val dateLabel = strings.formatDayMonth(peak.epochDay)
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = palette.festiveGold.copy(alpha = if (palette.isDark) 0.14f else 0.11f),
                        border = BorderStroke(0.9.dp, palette.festiveGold.copy(alpha = 0.35f)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${copy.peakDayPrefix}$dateLabel", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.festiveGold)
                            Text(
                                text = "${strings.formatPlaysCount(peak.plays)} · ≈ ${strings.formatListeningTime(peak.estimatedMinutes)}",
                                style = TabularNumStyle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onSurface,
                            )
                            if (!peak.topTrackTitle.isNullOrBlank()) {
                                Text("${copy.peakDayMostPlayed}«${peak.topTrackTitle}»", fontSize = 11.5.sp, color = palette.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeSub = if (isSinceNovLaunch) {
                        copy.outOfSinceNov(activeSharePct, "${recap.activeDays} ${copy.outOfDays(daySpan)}")
                    } else {
                        "${copy.outOfDays(daySpan)} ($activeSharePct%)"
                    }
                    RecapTonalTile(
                        label = copy.activeDaysLabel,
                        value = strings.formatDaysCount((recap.activeDays * countP).roundToInt()),
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        sub = activeSub,
                    )
                    RecapTonalTile(
                        label = copy.longestStreakLabel,
                        value = strings.formatDaysCount(recap.longestStreakDays),
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        sub = if (recap.currentStreakDays > 0) "${copy.currentStreakPrefix}${strings.formatDaysCount(recap.currentStreakDays)}" else null,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapTonalTile(
                        label = copy.avgPerDayLabel,
                        value = strings.formatListeningTime(recap.avgMinutesPerActiveDay),
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        sub = strings.formatTrackCount(recap.avgPlaysPerActiveDay.roundToInt().coerceAtLeast(if (recap.totalPlays > 0) 1 else 0)),
                    )
                    RecapTonalTile(
                        label = copy.marathonLabel,
                        value = if (recap.longestSessionMinutes > 0) strings.formatListeningTime(recap.longestSessionMinutes) else strings.formatSessionsCount(recap.sessionCount),
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        sub = if (recap.longestSessionMinutes > 0 && recap.sessionCount > 0) strings.formatSessionsCount(recap.sessionCount) else null,
                    )
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.weight(0.46f)) { heroBlock(Modifier.fillMaxWidth()) }
            Box(Modifier.weight(0.54f).verticalScroll(rememberScrollState())) { milestonesBlock(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text(copy.timeSlideTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = palette.onSurface, modifier = Modifier.wrappedReveal(reveal, 0f, 0.35f))
            heroBlock(Modifier.fillMaxWidth())
            milestonesBlock(Modifier.fillMaxWidth())
        }
    }
}

// ---------------- SLIDE 3: SEASONS & MONTHLY TIMELINE ----------------
@Composable
private fun Slide3SeasonsTimeline(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLaunchedSinceNov: Boolean,
    isLandscape: Boolean,
    reveal: Float,
) {
    val visibleMonthly = remember(recap.monthlyActivity, isLaunchedSinceNov) {
        val raw = recap.monthlyActivity
        val firstActive = raw.indexOfFirst { it.count > 0.0 }
        when {
            raw.isEmpty() -> emptyList()
            isLaunchedSinceNov || firstActive >= 9 -> raw.drop(minOf(firstActive.takeIf { it >= 0 } ?: 10, 10))
            else -> raw
        }
    }
    val peakMonth = recap.peakMonth
    val maxMonthVal = visibleMonthly.maxOfOrNull { it.count }?.coerceAtLeast(1.0) ?: 1.0
    var selectedMonthIdx by remember(visibleMonthly, peakMonth) {
        val peakInVisible = peakMonth?.let { pk -> visibleMonthly.indexOfFirst { it.monthIndex == pk.monthIndex } }?.takeIf { it >= 0 }
        mutableIntStateOf((peakInVisible ?: visibleMonthly.lastIndex).coerceIn(0, (visibleMonthly.size - 1).coerceAtLeast(0)))
    }
    val selectedMonthBucket = visibleMonthly.getOrNull(selectedMonthIdx)
    val barGrow = easeOutCubic(((reveal - 0.12f) / 0.72f).coerceIn(0f, 1f)).coerceAtLeast(0.05f)
    val activeSeasons = remember(recap.seasons) { recap.seasons.filter { it.plays > 0.0 } }

    val monthCard: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.08f, 0.62f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = peakMonth?.let { "${copy.peakPrefix}${strings.monthFull(it.monthIndex)}" } ?: copy.monthlyDynamicsTitle,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onSurface,
                        )
                        Text(copy.tapBarHint, fontSize = 11.sp, color = palette.onSurfaceVariant)
                    }
                    selectedMonthBucket?.let { b ->
                        Surface(shape = CircleShape, color = palette.primary.copy(alpha = 0.16f)) {
                            Text(
                                text = "${strings.monthShort(b.monthIndex)} · ${strings.formatPlaysCount(b.count.roundToInt())}",
                                style = TabularNumStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (visibleMonthly.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(104.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (visibleMonthly.size <= 4) 14.dp else 5.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        visibleMonthly.forEachIndexed { idx, bucket ->
                            val frac = (bucket.count / maxMonthVal).toFloat().coerceIn(0.08f, 1f) * barGrow
                            val isSelected = idx == selectedMonthIdx
                            val isPeak = peakMonth != null && bucket.monthIndex == peakMonth.monthIndex
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedMonthIdx = idx },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (visibleMonthly.size <= 4) 0.62f else 0.84f)
                                        .fillMaxHeight(frac * 0.80f)
                                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                                        .background(
                                            when {
                                                isPeak -> Brush.verticalGradient(listOf(palette.festiveGold, palette.primary))
                                                isSelected -> Brush.verticalGradient(listOf(palette.primary, palette.primary.copy(alpha = 0.72f)))
                                                else -> Brush.verticalGradient(listOf(palette.onSurface.copy(alpha = 0.28f), palette.primary.copy(alpha = 0.18f)))
                                            },
                                        ),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (visibleMonthly.size <= 4) strings.monthFull(bucket.monthIndex) else strings.monthShort(bucket.monthIndex),
                                    fontSize = if (visibleMonthly.size <= 4) 11.5.sp else 10.sp,
                                    fontWeight = if (isSelected || isPeak) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isPeak) palette.festiveGold else if (isSelected) palette.primary else palette.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (isLaunchedSinceNov) {
                    Text(
                        text = copy.launchSinceNovNote,
                        fontSize = 11.sp,
                        color = palette.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val seasonsCard: @Composable (Modifier) -> Unit = { m ->
        if (activeSeasons.isNotEmpty()) {
            RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.30f, 0.90f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(copy.seasonsTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                    val chunks = activeSeasons.chunked(2)
                    chunks.forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { season ->
                                val seasonTint = when (season.seasonIndex) {
                                    0 -> palette.iceCyan
                                    1 -> palette.pineGreen
                                    2 -> palette.festiveGold
                                    else -> palette.primary
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(seasonTint.copy(alpha = if (palette.isDark) 0.12f else 0.09f))
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(strings.formatSeasonName(season.seasonIndex), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = seasonTint)
                                        Text("${season.sharePercent}%", style = TabularNumStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.onSurface)
                                    }
                                    if (!season.topHighlight.isNullOrBlank()) {
                                        Text(season.topHighlight, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    } else {
                                        Text(strings.formatPlaysCount(season.plays.roundToInt()), style = TabularNumStyle, fontSize = 11.sp, color = palette.onSurfaceVariant)
                                    }
                                }
                            }
                            if (pair.size == 1 && activeSeasons.size > 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(0.54f).verticalScroll(rememberScrollState())) { monthCard(Modifier.fillMaxWidth()) }
            Box(Modifier.weight(0.46f).verticalScroll(rememberScrollState())) { seasonsCard(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Text(copy.evolutionTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = palette.onSurface, modifier = Modifier.wrappedReveal(reveal, 0f, 0.35f))
            monthCard(Modifier.fillMaxWidth())
            seasonsCard(Modifier.fillMaxWidth())
        }
    }
}

// ---------------- SLIDE 4: RADIAL SOUND CLOCK & DEPTH ----------------
@Composable
private fun Slide4SoundClock(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLandscape: Boolean,
    reveal: Float,
    rhythmProvider: () -> AudioRhythmSnapshot,
) {
    val peakHrText = recap.peakHour?.let { "${it.toString().padStart(2, '0')}:00" } ?: "—"
    val radialGrow = easeOutCubic(((reveal - 0.1f) / 0.72f).coerceIn(0f, 1f))
    val maxHr = (recap.hourlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)

    val clockHero: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(copy.clockSuptitle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold, modifier = Modifier.wrappedReveal(reveal, 0f, 0.35f))
            Text(strings.vibeTitle(recap.timeOfDayVibe ?: TimeOfDayVibe.EVENING), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = palette.onSurface, textAlign = TextAlign.Center, modifier = Modifier.wrappedReveal(reveal, 0.08f, 0.45f))

            Box(
                modifier = Modifier
                    .size(if (isLandscape) 216.dp else 196.dp)
                    .wrappedReveal(reveal, 0.12f, 0.72f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val outerR = minOf(size.width, size.height) * 0.46f
                    val innerR = outerR * 0.44f
                    val pulse = rhythmProvider().bassPulse.coerceIn(0f, 1f) * 1.dp.toPx()

                    drawCircle(
                        color = palette.onSurface.copy(alpha = if (palette.isDark) 0.12f else 0.09f),
                        radius = innerR + pulse,
                        center = c,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    drawCircle(
                        color = palette.onSurface.copy(alpha = if (palette.isDark) 0.08f else 0.06f),
                        radius = outerR,
                        center = c,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    for (h in 0 until 24) {
                        val ang = (-PI / 2.0 + h * (2.0 * PI / 24.0)).toFloat()
                        val count = recap.hourlyCounts.getOrElse(h) { 0 }
                        val norm = (count.toFloat() / maxHr.toFloat()).coerceIn(0f, 1f)
                        val barLen = (innerR * 0.18f + (outerR - innerR) * norm * radialGrow).coerceAtLeast(3.dp.toPx())
                        val startPt = Offset(c.x + (innerR + 2.dp.toPx()) * cos(ang), c.y + (innerR + 2.dp.toPx()) * sin(ang))
                        val endPt = Offset(c.x + (innerR + 2.dp.toPx() + barLen) * cos(ang), c.y + (innerR + 2.dp.toPx() + barLen) * sin(ang))
                        val isPeak = recap.peakHour == h
                        val barColor = when {
                            isPeak -> palette.festiveGold
                            count > 0 -> lerp(palette.primary, palette.iceCyan, (h % 6) / 6f).copy(alpha = 0.45f + 0.50f * norm)
                            else -> palette.onSurfaceVariant.copy(alpha = 0.16f)
                        }
                        drawLine(
                            color = barColor,
                            start = startPt,
                            end = endPt,
                            strokeWidth = if (isPeak) 5.5.dp.toPx() else 3.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(copy.peakCap, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = palette.festiveGold, fontWeight = FontWeight.Bold)
                    Text(peakHrText, style = TabularNumStyle, fontSize = 20.sp, fontWeight = FontWeight.Black, color = palette.onSurface)
                }
            }
        }
    }

    val habitsCard: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.28f, 0.92f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (recap.weekdayCounts.any { it > 0 }) {
                    val maxWd = (recap.weekdayCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(copy.weekdayRhythmTitle, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                        recap.peakWeekdayIndex?.let { pk ->
                            Text("${copy.peakCap} · ${strings.weekdayNamesShort.getOrElse(pk) { "" }}", fontSize = 11.5.sp, color = palette.festiveGold, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        for (d in 0 until 7) {
                            val c = recap.weekdayCounts.getOrElse(d) { 0 }
                            val frac = ((c.toFloat() / maxWd.toFloat()).coerceIn(0f, 1f) * radialGrow)
                            val isPeakD = recap.peakWeekdayIndex == d
                            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.66f)
                                            .fillMaxHeight(if (c > 0) (0.14f + 0.86f * frac) else 0.08f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isPeakD) palette.festiveGold.copy(alpha = 0.86f) else palette.primary.copy(alpha = 0.44f)),
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = strings.weekdayNamesShort.getOrElse(d) { "" },
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (isPeakD) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isPeakD) palette.festiveGold else palette.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                recap.avgCompletionPercent?.let { comp ->
                    RecapProgressBar(
                        label = copy.completionRateLabel,
                        valueText = "$comp%",
                        fraction = (comp / 100f) * radialGrow,
                        palette = palette,
                        fillColor = palette.pineGreen,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapTonalTile(
                        label = copy.avgTrackLabel,
                        value = if (recap.avgTrackDurationSec > 0) strings.formatDurationSecLabel(recap.avgTrackDurationSec) else "—",
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                    RecapTonalTile(
                        label = copy.skipsLabel,
                        value = recap.skipRatePercent?.let { "${recap.skipCount} ($it%)" } ?: "${recap.skipCount}",
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.45f), contentAlignment = Alignment.Center) { clockHero() }
            Box(Modifier.weight(0.55f).verticalScroll(rememberScrollState())) { habitsCard(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            clockHero()
            habitsCard(Modifier.fillMaxWidth())
        }
    }
}

// ---------------- SLIDE 5: TOP ARTIST REVEAL ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slide5TopArtist(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLaunchedSinceNov: Boolean,
    isLandscape: Boolean,
    animationsActive: Boolean,
    reveal: Float,
    currentPlayingTrackId: String?,
    isAudioPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    onAuditionTrack: (Track) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWaveByArtist: (Long, String) -> Unit,
) {
    val top = recap.topArtists.firstOrNull()
    val countP = easeOutCubic(reveal)
    val hero: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(copy.topArtistSuptitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold, modifier = Modifier.wrappedReveal(reveal, 0f, 0.35f))
            val avatarSize = if (isLandscape) 146.dp else 136.dp
            Box(
                modifier = Modifier
                    .size(avatarSize + 10.dp)
                    .wrappedReveal(reveal, 0.06f, 0.55f)
                    .graphicsLayer {
                        val pulse = rhythmProvider().bassPulse.coerceIn(0f, 1f)
                        val sc = 1f + pulse * 0.010f
                        scaleX = sc
                        scaleY = sc
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                        .background(palette.tonalTileBg)
                        .clickable(enabled = top != null) { top?.let { onOpenArtist(it.artistId, it.name) } },
                    contentAlignment = Alignment.Center,
                ) {
                    val cover = top?.coverUrl?.let { formatYandexCoverUrl(it, 400) }
                    if (cover != null) {
                        AsyncImage(model = cover, contentDescription = top.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Text(
                text = top?.name ?: "—",
                fontSize = 23.sp,
                fontWeight = FontWeight.Black,
                color = palette.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .wrappedReveal(reveal, 0.16f, 0.62f)
                    .platterSlowMarquee(animationsActive),
            )
            if (top != null) {
                val animShare = (top.sharePercent * countP).roundToInt().coerceAtLeast(1)
                val peakMonthLocalized = remember(top.monthlyBuckets, top.peakMonthName, strings) {
                    top.monthlyBuckets.filter { it.count > 0.0 }.maxByOrNull { it.count }?.let { strings.monthFull(it.monthIndex) }
                        ?: top.peakMonthName
                }
                val infoParts = buildList {
                    add(copy.artistShareSuffix(animShare))
                    if (top.estimatedMinutes > 0) add("≈ ${strings.formatListeningTime(top.estimatedMinutes)}")
                    if (top.tracksCount > 0) add(strings.formatTrackCount(top.tracksCount))
                    peakMonthLocalized?.let { add("${copy.peakPrefix.lowercase()}$it") }
                }
                Text(
                    text = infoParts.joinToString(" · "),
                    style = TabularNumStyle,
                    fontSize = 12.5.sp,
                    color = palette.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.wrappedReveal(reveal, 0.24f, 0.68f),
                )
                top.topTrack?.let { artistTrack ->
                    val playingThis = currentPlayingTrackId == artistTrack.id && isAudioPlaying
                    Surface(
                        shape = CircleShape,
                        color = palette.tonalTileBg,
                        border = BorderStroke(0.8.dp, if (playingThis) palette.festiveGold else palette.outline.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .wrappedReveal(reveal, 0.30f, 0.76f)
                            .clip(CircleShape)
                            .clickable { onAuditionTrack(artistTrack) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(if (playingThis) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(15.dp))
                            Text(
                                text = "${copy.artistHitPrefix}${artistTrack.title}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.onSurface,
                                maxLines = 1,
                                modifier = Modifier
                                    .widthIn(max = 230.dp)
                                    .platterSlowMarquee(animationsActive),
                            )
                        }
                    }
                }
                val visibleBuckets = remember(top.monthlyBuckets, isLaunchedSinceNov) {
                    val b = top.monthlyBuckets
                    val firstActive = b.indexOfFirst { it.count > 0.0 }
                    if (isLaunchedSinceNov || firstActive >= 9) b.drop(minOf(firstActive.takeIf { it >= 0 } ?: 10, 10)) else b
                }
                if (visibleBuckets.any { it.count > 0.0 }) {
                    ArtistMomentumSparkline(
                        buckets = visibleBuckets,
                        title = if (isLaunchedSinceNov) copy.sparklineSinceNov else copy.sparklineYear,
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp).wrappedReveal(reveal, 0.36f, 0.84f),
                    )
                }
                Row(
                    modifier = Modifier.wrappedReveal(reveal, 0.42f, 0.90f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecapGlassPillButton(
                        palette = palette,
                        tint = Color.Transparent,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        onClick = { onOpenArtist(top.artistId, top.name) },
                    ) {
                        Text(copy.openArtistCta, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.onSurface)
                    }
                    RecapGlassPillButton(
                        palette = palette,
                        tint = palette.primary,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        onClick = { onStartWaveByArtist(top.artistId, top.name) },
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.onSurface, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(copy.artistWaveCta, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                    }
                }
            }
        }
    }

    val listCard: @Composable (Modifier) -> Unit = { m ->
        val maxShare = recap.topArtists.maxOfOrNull { it.sharePercent }?.coerceAtLeast(1) ?: 1
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.28f, 0.94f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(copy.topArtistsListTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                recap.topArtists.take(5).forEach { artist ->
                    val barFrac = ((artist.sharePercent.toFloat() / maxShare.toFloat()).coerceIn(0.08f, 1f) * countP).coerceAtLeast(0.06f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenArtist(artist.artistId, artist.name) }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "${artist.rank}",
                                style = TabularNumStyle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (artist.rank == 1) palette.festiveGold else palette.onSurfaceVariant,
                                modifier = Modifier.width(16.dp),
                            )
                            Box(Modifier.size(34.dp).clip(CircleShape).background(palette.tonalTileBg)) {
                                artist.coverUrl?.let { url ->
                                    AsyncImage(model = formatYandexCoverUrl(url, 200), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                            Text(
                                text = artist.name,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.onSurface,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .platterSlowMarquee(animationsActive),
                            )
                            Text("${artist.sharePercent}%", style = TabularNumStyle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (artist.rank == 1) palette.festiveGold else palette.primary)
                        }
                        Box(Modifier.fillMaxWidth().padding(start = 26.dp).height(4.dp).clip(CircleShape).background(palette.onSurface.copy(alpha = 0.10f))) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barFrac)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        if (artist.rank == 1) palette.festiveGold.copy(alpha = 0.72f)
                                        else palette.primary.copy(alpha = 0.56f),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.46f).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) { hero() }
            Box(Modifier.weight(0.54f).verticalScroll(rememberScrollState())) { listCard(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            hero()
            listCard(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ArtistMomentumSparkline(
    buckets: List<MonthlyBucket>,
    title: String,
    palette: FestiveRecapPalette,
    modifier: Modifier = Modifier,
) {
    val maxVal = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1.0) ?: 1.0
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.tonalTileBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, fontSize = 10.5.sp, color = palette.onSurfaceVariant)
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            val w = size.width
            val h = size.height
            if (buckets.size < 2 || w <= 4f) return@Canvas
            val stepX = w / (buckets.size - 1).toFloat()
            val pts = buckets.mapIndexed { idx, b ->
                val frac = (b.count / maxVal).toFloat().coerceIn(0f, 1f)
                Offset(idx * stepX, h - frac * (h - 6.dp.toPx()) - 3.dp.toPx())
            }
            val linePath = Path().apply {
                pts.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, h)
                lineTo(pts.first().x, h)
                close()
            }
            drawPath(path = fillPath, brush = Brush.verticalGradient(listOf(palette.primary.copy(alpha = 0.28f), Color.Transparent)))
            drawPath(path = linePath, brush = Brush.horizontalGradient(listOf(palette.primary, palette.festiveGold)), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ---------------- SLIDE 6: TOP SONG SPOTLIGHT ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slide6TopSong(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLandscape: Boolean,
    animationsActive: Boolean,
    reveal: Float,
    currentPlayingTrackId: String?,
    isAudioPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    timeSecProvider: () -> Float,
    onAuditionTrack: (Track) -> Unit,
) {
    val top = recap.topTracks.firstOrNull()
    val champion = recap.repeatChampion
    val countP = easeOutCubic(reveal)
    val trackMins = if (top != null && top.durationMs > 0L) ((top.plays.toLong() * top.durationMs) / 60_000L).toInt() else 0

    val coverStage: @Composable () -> Unit = {
        val discSize = if (isLandscape) 256.dp else 238.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(copy.topSongSuptitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold, modifier = Modifier.wrappedReveal(reveal, 0f, 0.35f))
            Box(
                modifier = Modifier
                    .wrappedReveal(reveal, 0.08f, 0.58f)
                    .clip(CircleShape)
                    .clickable(enabled = top?.track != null) { top?.track?.let(onAuditionTrack) },
                contentAlignment = Alignment.Center,
            ) {
                FestiveVinylDisc(
                    coverUrl = top?.coverUrl?.let { formatYandexCoverUrl(it, 600) },
                    palette = palette,
                    sizeDp = discSize,
                    timeSecProvider = timeSecProvider,
                    rhythmProvider = rhythmProvider,
                )
            }
        }
    }

    val detailCol: @Composable () -> Unit = {
        Column(
            horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.18f, 0.68f),
            ) {
                Text(
                    text = top?.title ?: "—",
                    fontSize = if (isLandscape) 25.sp else 23.sp,
                    lineHeight = if (isLandscape) 28.sp else 26.sp,
                    fontWeight = FontWeight.Black,
                    color = palette.onSurface,
                    textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.platterSlowMarquee(animationsActive),
                )
                Text(
                    text = top?.artists ?: "",
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.onSurfaceVariant,
                    textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.platterSlowMarquee(animationsActive),
                )
            }
            RecapGlassCard(palette = palette, tint = palette.primary, modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.30f, 0.85f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        val animPlays = ((top?.plays ?: 0) * countP).roundToInt()
                        Text(
                            text = strings.formatPlaysCount(animPlays),
                            style = TabularNumStyle,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.onSurface,
                        )
                        if (trackMins > 0) {
                            Text("≈ ${strings.formatListeningTime(trackMins)}", style = TabularNumStyle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold)
                        }
                    }
                    top?.firstPlayedEpochDay?.let { epoch ->
                        Text(
                            text = copy.withYouSince(strings.formatDayMonth(epoch)),
                            fontSize = 12.sp,
                            color = palette.onSurfaceVariant,
                        )
                    }
                }
            }
            if (champion != null) {
                val champPlaying = currentPlayingTrackId == champion.trackId && isAudioPlaying
                RecapGlassCard(
                    palette = palette,
                    tint = palette.festiveGold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrappedReveal(reveal, 0.42f, 0.96f)
                        .clickable(enabled = champion.track != null) { champion.track?.let(onAuditionTrack) },
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        champion.coverUrl?.let { url ->
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))) {
                                AsyncImage(model = formatYandexCoverUrl(url, 200), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        } ?: Icon(Icons.Rounded.Star, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            val dayTag = champion.peakDayEpochDay?.let { " · ${strings.formatDayMonth(it)}" } ?: ""
                            Text("${copy.repeatChampionPrefix}$dayTag", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold)
                            Text(
                                text = copy.repeatChampionBurst(champion.title, strings.formatPlaysCount(champion.maxDayPlays)),
                                style = TabularNumStyle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onSurface,
                                maxLines = 1,
                                modifier = Modifier.platterSlowMarquee(animationsActive),
                            )
                        }
                        Icon(if (champPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Box(Modifier.weight(0.42f), contentAlignment = Alignment.Center) { coverStage() }
            Box(Modifier.weight(0.58f).verticalScroll(rememberScrollState())) { detailCol() }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            coverStage()
            detailCol()
        }
    }
}

// ---------------- SLIDE 7: TOP-5 SONGS LEADERBOARD ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slide7TopFiveSongs(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    allTracks: List<Track>,
    isLandscape: Boolean,
    animationsActive: Boolean,
    reveal: Float,
    currentPlayingTrackId: String?,
    isAudioPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    timeSecProvider: () -> Float,
    onAuditionTrack: (Track) -> Unit,
    onPlayAllTop: (Track, List<Track>) -> Unit,
) {
    val tracks = recap.topTracks.take(5)
    val maxPlays = tracks.maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
    val barScale = easeOutCubic(((reveal - 0.14f) / 0.72f).coerceIn(0f, 1f)).coerceAtLeast(0.06f)

    val headerCol: @Composable () -> Unit = {
        Column(
            horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(copy.topFiveTitle, fontSize = if (isLandscape) 25.sp else 22.sp, fontWeight = FontWeight.Black, color = palette.onSurface, modifier = Modifier.wrappedReveal(reveal, 0f, 0.38f))
            if (recap.top5TracksSharePercent > 0) {
                Text(
                    text = copy.topFiveSubtitle(recap.top5TracksSharePercent),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = palette.onSurfaceVariant,
                    textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                    modifier = Modifier.wrappedReveal(reveal, 0.08f, 0.48f),
                )
            }
            val firstPlayable = allTracks.firstOrNull()
            if (firstPlayable != null) {
                RecapGlassPillButton(
                    palette = palette,
                    tint = palette.primary,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                    modifier = Modifier.wrappedReveal(reveal, 0.22f, 0.66f),
                    onClick = { onPlayAllTop(firstPlayable, allTracks) },
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.onSurface, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(copy.listenTopPlaylistCta, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                }
            }
        }
    }

    val listCard: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.16f, 0.90f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                tracks.forEach { entry ->
                    val frac = ((entry.plays.toFloat() / maxPlays.toFloat()).coerceIn(0.08f, 1f) * barScale).coerceAtLeast(0.06f)
                    val isCurrent = currentPlayingTrackId != null && currentPlayingTrackId == entry.trackId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) palette.primary.copy(alpha = if (palette.isDark) 0.16f else 0.11f) else Color.Transparent)
                            .clickable(enabled = entry.track != null) { entry.track?.let(onAuditionTrack) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(
                                text = "0${entry.rank}",
                                style = TabularNumStyle,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = if (entry.rank == 1) palette.festiveGold else palette.onSurfaceVariant,
                                modifier = Modifier.width(22.dp),
                            )
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(palette.tonalTileBg), contentAlignment = Alignment.Center) {
                                entry.coverUrl?.let { url ->
                                    AsyncImage(model = formatYandexCoverUrl(url, 200), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } ?: Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 13.5.sp,
                                    lineHeight = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(animationsActive),
                                )
                                Text(
                                    text = entry.artists,
                                    fontSize = 11.5.sp,
                                    lineHeight = 13.5.sp,
                                    color = palette.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(animationsActive),
                                )
                            }
                            if (isCurrent && isAudioPlaying) {
                                MiniEqualizerBars(isPlaying = true, isBuffering = false, color = palette.festiveGold, rhythmProvider = rhythmProvider, timeSecProvider = timeSecProvider)
                            }
                            Text(
                                text = strings.formatPlaysCount(entry.plays),
                                style = TabularNumStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (entry.rank == 1 || isCurrent) palette.festiveGold else palette.primary,
                                maxLines = 1,
                            )
                        }
                        Box(Modifier.fillMaxWidth().padding(start = 31.dp).height(4.dp).clip(CircleShape).background(palette.onSurface.copy(alpha = 0.10f))) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        if (entry.rank == 1 || isCurrent) palette.festiveGold.copy(alpha = 0.72f)
                                        else palette.primary.copy(alpha = 0.56f),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(Modifier.weight(0.38f)) { headerCol() }
            Box(Modifier.weight(0.62f).verticalScroll(rememberScrollState())) { listCard(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            headerCol()
            listCard(Modifier.fillMaxWidth())
        }
    }
}

// ---------------- SLIDE 8: ALBUM & DISCOVERY ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slide8AlbumDiscovery(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLandscape: Boolean,
    animationsActive: Boolean,
    reveal: Float,
    onOpenAlbum: (String) -> Unit,
    onAuditionTrack: (Track) -> Unit,
) {
    val topAlbum = recap.topAlbums.firstOrNull()
    val runnerUps = recap.topAlbums.drop(1).take(2)
    val barScale = easeOutCubic(((reveal - 0.15f) / 0.75f).coerceIn(0f, 1f))

    val albumCard: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, modifier = m.wrappedReveal(reveal, 0.05f, 0.58f)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(copy.albumOfYearTitle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold)
                Box(
                    modifier = Modifier
                        .size(if (isLandscape) 136.dp else 148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.tonalTileBg)
                        .clickable(enabled = topAlbum != null) { topAlbum?.let { onOpenAlbum(it.albumId) } },
                    contentAlignment = Alignment.Center,
                ) {
                    topAlbum?.coverUrl?.let { AsyncImage(model = formatYandexCoverUrl(it, 400), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        ?: Icon(Icons.Rounded.Album, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(44.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = topAlbum?.title ?: "—",
                        fontSize = 16.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.platterSlowMarquee(animationsActive),
                    )
                    Text(
                        text = "${topAlbum?.artists ?: ""} · ${strings.formatPlaysCount(topAlbum?.plays ?: 0)}",
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        color = palette.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.platterSlowMarquee(animationsActive),
                    )
                }
                if (runnerUps.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        runnerUps.forEach { alb ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.tonalTileBg)
                                    .clickable { onOpenAlbum(alb.albumId) }
                                    .padding(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp))) {
                                    alb.coverUrl?.let { AsyncImage(model = formatYandexCoverUrl(it, 200), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "#${alb.rank} · ${alb.title}",
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.platterSlowMarquee(animationsActive),
                                    )
                                    Text(strings.formatPlaysCount(alb.plays), style = TabularNumStyle, fontSize = 10.sp, lineHeight = 12.sp, color = palette.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val discoveryCol: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RecapGlassCard(palette = palette, modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.22f, 0.78f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(copy.discoveriesTitle, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                        Text(copy.newArtistsBadge(recap.newArtistsDiscovered), style = TabularNumStyle, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.pineGreen)
                    }
                    RecapProgressBar(
                        label = copy.newTracksLabel,
                        valueText = "${recap.newTracksDiscovered} (${recap.newTracksPercent}%)",
                        fraction = (recap.newTracksPercent / 100f) * barScale,
                        palette = palette,
                    )
                    RecapProgressBar(
                        label = copy.diversityIndexLabel,
                        valueText = "${recap.diversityPercent}%",
                        fraction = (recap.diversityPercent / 100f) * barScale,
                        palette = palette,
                        fillColor = palette.festiveGold,
                    )
                }
            }
            RecapGlassCard(palette = palette, modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.36f, 0.94f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(copy.forgottenTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                    val favs = recap.forgottenFavorites.take(3)
                    if (favs.isEmpty()) {
                        Text(copy.forgottenEmpty, fontSize = 12.sp, color = palette.onSurfaceVariant)
                    } else {
                        favs.forEach { fav ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable(enabled = fav.track != null) { fav.track?.let(onAuditionTrack) }
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(palette.tonalTileBg)) {
                                    fav.coverUrl?.let { AsyncImage(model = formatYandexCoverUrl(it, 200), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = fav.title,
                                        fontSize = 13.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.platterSlowMarquee(animationsActive),
                                    )
                                    Text(
                                        text = "${fav.artists} · ${strings.formatPlaysCount(fav.plays)}",
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        color = palette.onSurfaceVariant,
                                        maxLines = 1,
                                        modifier = Modifier.platterSlowMarquee(animationsActive),
                                    )
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(0.45f).verticalScroll(rememberScrollState())) { albumCard(Modifier.fillMaxWidth()) }
            Box(Modifier.weight(0.55f).verticalScroll(rememberScrollState())) { discoveryCol(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            albumCard(Modifier.fillMaxWidth())
            discoveryCol(Modifier.fillMaxWidth())
        }
    }
}

// ---------------- SLIDE 9: MUSICAL AURA & ARCHETYPE ----------------
@Composable
private fun Slide9MusicalAura(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    launchSpanInfo: Pair<Int, Boolean>,
    isLandscape: Boolean,
    timeSecProvider: () -> Float,
    reveal: Float,
    rhythmProvider: () -> AudioRhythmSnapshot,
) {
    val profile = remember(recap, palette, strings, copy) { resolveArchetypeProfile(recap, palette, strings, copy) }
    val completion = recap.avgCompletionPercent ?: 85
    val (daySpan, isSinceNovLaunch) = launchSpanInfo
    val activeSpanPct = ((recap.activeDays * 100) / daySpan.coerceAtLeast(1)).coerceIn(1, 100)
    val barScale = easeOutCubic(((reveal - 0.2f) / 0.7f).coerceIn(0f, 1f))

    val auraSeal: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(if (isLandscape) 190.dp else 172.dp)
                .wrappedReveal(reveal, 0.05f, 0.58f),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val baseR = minOf(size.width, size.height) * 0.44f
                val rhythm = rhythmProvider()
                val timeSec = timeSecProvider()
                val energies = listOf(
                    rhythm.bassEnergy.coerceIn(0f, 1f),
                    rhythm.midEnergy.coerceIn(0f, 1f),
                    rhythm.highEnergy.coerceIn(0f, 1f),
                )
                profile.auraColors.forEachIndexed { idx, auraCol ->
                    val ang = timeSec * (0.30f + idx * 0.12f) + idx * (2f * PI.toFloat() / 3f)
                    val orbit = baseR * (0.14f + 0.04f * energies[idx])
                    val orbC = Offset(c.x + orbit * cos(ang), c.y + orbit * sin(ang))
                    val orbR = baseR * (0.72f + 0.06f * energies[idx])
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to auraCol.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                            0.65f to auraCol.copy(alpha = if (palette.isDark) 0.06f else 0.04f),
                            1f to Color.Transparent,
                            center = orbC,
                            radius = orbR,
                        ),
                        radius = orbR,
                        center = orbC,
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = 0.26f),
                    radius = baseR * 0.94f,
                    center = c,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                drawDendriticSnowflake(
                    center = c,
                    radius = baseR * 0.58f,
                    rotationRad = (PI / 12.0).toFloat() + timeSec * 0.05f,
                    color = palette.festiveGold.copy(alpha = 0.22f),
                    haloColor = Color.Transparent,
                    strokePx = 1.0.dp.toPx(),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Album, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(2.dp))
                Text("2026", style = TabularNumStyle, fontSize = 18.sp, fontWeight = FontWeight.Black, color = palette.onSurface)
            }
        }
    }

    val details: @Composable () -> Unit = {
        Column(horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(copy.auraSuptitle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold, modifier = Modifier.wrappedReveal(reveal, 0.08f, 0.42f))
            Text(profile.title, fontSize = if (isLandscape) 25.sp else 23.sp, fontWeight = FontWeight.Black, color = palette.onSurface, textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center, modifier = Modifier.wrappedReveal(reveal, 0.14f, 0.52f))
            Text(profile.subtitle, fontSize = 13.sp, color = palette.onSurfaceVariant, textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center, modifier = Modifier.wrappedReveal(reveal, 0.22f, 0.62f))
            RecapGlassCard(palette = palette, modifier = Modifier.fillMaxWidth().wrappedReveal(reveal, 0.28f, 0.90f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RecapProgressBar(
                        label = copy.diversityAndDiscoveryLabel,
                        valueText = "${recap.diversityPercent}%",
                        fraction = (recap.diversityPercent / 100f) * barScale,
                        palette = palette,
                    )
                    RecapProgressBar(
                        label = copy.completionLabel,
                        valueText = "$completion%",
                        fraction = (completion / 100f) * barScale,
                        palette = palette,
                        fillColor = palette.pineGreen,
                    )
                    RecapProgressBar(
                        label = if (isSinceNovLaunch) copy.activeDaysSinceNovLabel else copy.activeDaysInYearLabel,
                        valueText = "${recap.activeDays} ${copy.outOfDays(daySpan)} ($activeSpanPct%)",
                        fraction = (activeSpanPct / 100f) * barScale,
                        palette = palette,
                        fillColor = palette.festiveGold,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextBadge(profile.tags[0], palette, Modifier.weight(1f))
                        TextBadge(profile.tags[1], palette, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextBadge(profile.tags[2], palette, Modifier.weight(1f))
                        TextBadge(profile.tags[3], palette, Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.38f), contentAlignment = Alignment.Center) { auraSeal() }
            Box(Modifier.weight(0.62f).verticalScroll(rememberScrollState())) { details() }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            auraSeal()
            details()
        }
    }
}

@Composable
private fun TextBadge(text: String, palette: FestiveRecapPalette, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.tonalTileBg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TabularNumStyle,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------- SLIDE 10: WRAPPED COLLECTOR POSTER ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slide10WrappedPoster(
    palette: FestiveRecapPalette,
    recap: ListeningRecap,
    strings: PlatterStrings,
    copy: HolidayRecapCopy,
    isLaunchedSinceNov: Boolean,
    heroCoverUrl: String?,
    allTracks: List<Track>,
    isLandscape: Boolean,
    animationsActive: Boolean,
    timeSecProvider: () -> Float,
    reveal: Float,
    isSharing: Boolean,
    onShare: () -> Unit,
    onPlayTopMix: (Track, List<Track>) -> Unit,
    onOpenDetailedStats: () -> Unit,
    onDismiss: () -> Unit,
) {
    val archetype = remember(recap, palette, strings, copy) { resolveArchetypeProfile(recap, palette, strings, copy).title }

    val posterCard: @Composable (Modifier) -> Unit = { m ->
        RecapGlassCard(palette = palette, tint = palette.primary, modifier = m.widthIn(max = 384.dp).wrappedReveal(reveal, 0.04f, 0.72f)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val needleCol = palette.pineGreen.copy(alpha = 0.42f)
                    val tipCol = palette.festiveGold.copy(alpha = 0.55f)
                    for (side in listOf(-1f, 1f)) {
                        val originX = if (side < 0f) 0f else size.width
                        for (k in 0 until 7) {
                            val t = k / 6f
                            val ang = (if (side < 0f) 0.25f else (PI.toFloat() - 0.25f)) + side * t * 0.85f
                            val len = (14f + (k % 3) * 5f).dp.toPx()
                            val end = Offset(originX + len * cos(ang), len * sin(ang))
                            drawLine(color = needleCol, start = Offset(originX, 0f), end = end, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                            if (k % 2 == 0) drawCircle(color = tipCol, radius = 1.6.dp.toPx(), center = end)
                        }
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(copy.posterBrandHeader, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = palette.festiveGold)
                        Text("33⅓ RPM", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = palette.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FestiveVinylDisc(coverUrl = heroCoverUrl, palette = palette, sizeDp = 96.dp, timeSecProvider = timeSecProvider)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (isLaunchedSinceNov) copy.posterSinceNovHeader else copy.posterYearTotalHeader, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = palette.onSurfaceVariant)
                            Text(strings.formatListeningTime(recap.estimatedMinutes), style = TabularNumStyle, fontSize = 22.sp, fontWeight = FontWeight.Black, color = palette.onSurface)
                            Text("${strings.formatPlaysCount(recap.totalPlays)} · ${strings.formatDaysCount(recap.activeDays)}", style = TabularNumStyle, fontSize = 11.5.sp, color = palette.primary)
                        }
                    }
                    // Dual Wrapped columns: Top Artists & Top Tracks
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(palette.tonalTileBg).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(copy.posterTopArtistsCaps, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = palette.festiveGold)
                            recap.topArtists.take(5).forEach { art ->
                                Text(
                                    text = "${art.rank}. ${art.name}",
                                    fontSize = 11.5.sp,
                                    fontWeight = if (art.rank == 1) FontWeight.Bold else FontWeight.Medium,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(animationsActive),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(palette.tonalTileBg).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(copy.posterTopTracksCaps, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = palette.primary)
                            recap.topTracks.take(5).forEach { tr ->
                                Text(
                                    text = "${tr.rank}. ${tr.title}",
                                    fontSize = 11.5.sp,
                                    fontWeight = if (tr.rank == 1) FontWeight.Bold else FontWeight.Medium,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(animationsActive),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape).background(palette.tonalTileBg).padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(archetype, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.festiveGold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${strings.formatTrackCount(recap.uniqueTracks)} · ${strings.formatArtistCount(recap.uniqueArtists)}", style = TabularNumStyle, fontSize = 10.5.sp, color = palette.onSurfaceVariant)
                    }
                }
            }
        }
    }

    val actionsCol: @Composable () -> Unit = {
        Column(
            horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.wrappedReveal(reveal, 0.25f, 0.94f),
        ) {
            if (isLandscape) {
                Text(copy.posterShareHeading, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = palette.onSurface)
                Text(copy.posterShareSub, fontSize = 13.sp, color = palette.onSurfaceVariant)
            }
            RecapGlassPillButton(
                palette = palette,
                tint = palette.primary,
                enabled = !isSharing,
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp),
                onClick = onShare,
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = palette.onSurface, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isSharing) copy.sharePosterBusyCta else copy.sharePoster2026Cta, color = palette.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            }
            val firstTop = allTracks.firstOrNull()
            if (firstTop != null) {
                RecapGlassPillButton(
                    palette = palette,
                    tint = palette.festiveGold,
                    contentPadding = PaddingValues(vertical = 10.dp, horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp),
                    onClick = { onPlayTopMix(firstTop, allTracks) },
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.festiveGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(copy.playTopPlaylistPosterCta, color = palette.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(Modifier.fillMaxWidth().widthIn(max = 320.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapGlassPillButton(
                    palette = palette,
                    tint = Color.Transparent,
                    contentPadding = PaddingValues(vertical = 10.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDetailedStats,
                ) {
                    Text(copy.allPeriodsCta, color = palette.onSurface, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                RecapGlassPillButton(
                    palette = palette,
                    tint = Color.Transparent,
                    contentPadding = PaddingValues(vertical = 10.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                ) {
                    Text(copy.toPlayerCta, color = palette.onSurface, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }

    if (isLandscape) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Box(Modifier.weight(0.50f).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) { posterCard(Modifier.fillMaxWidth()) }
            Box(Modifier.weight(0.50f)) { actionsCol() }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            posterCard(Modifier.fillMaxWidth())
            actionsCol()
        }
    }
}

@Composable
private fun EmptyFestive2027Card(
    palette: FestiveRecapPalette,
    copy: HolidayRecapCopy,
    isLandscape: Boolean,
    timeSecProvider: () -> Float,
    onStartWave: () -> Unit,
) {
    RecapGlassCard(palette = palette, modifier = Modifier.fillMaxWidth().widthIn(max = if (isLandscape) 560.dp else 360.dp)) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FestiveVinylDisc(coverUrl = null, palette = palette, sizeDp = 180.dp, timeSecProvider = timeSecProvider)
            Text(copy.emptyTitle, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = palette.onSurface, textAlign = TextAlign.Center)
            Text(
                text = copy.emptyBody,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = palette.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            RecapGlassPillButton(
                palette = palette,
                tint = palette.primary,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                onClick = onStartWave,
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.onSurface, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(copy.startWaveCta, color = palette.onSurface, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
