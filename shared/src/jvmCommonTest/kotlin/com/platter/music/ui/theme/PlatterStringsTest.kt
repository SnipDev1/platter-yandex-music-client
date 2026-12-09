package com.platter.music.ui.theme

import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TimeOfDayVibe
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.WaveTuning
import com.platter.music.ui.collection.formatWaveTuningSummary
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatterStringsTest {
    @Test
    fun systemLanguageFollowsLocaleAndManualOverridesWork() {
        assertEquals(AppLanguage.RUSSIAN, resolveEffectiveLanguage(AppLanguage.SYSTEM, Locale("ru", "RU")))
        assertEquals(AppLanguage.UKRAINIAN, resolveEffectiveLanguage(AppLanguage.SYSTEM, Locale("uk", "UA")))
        assertEquals(AppLanguage.ENGLISH, resolveEffectiveLanguage(AppLanguage.SYSTEM, Locale.US))
        assertEquals(AppLanguage.ENGLISH, resolveEffectiveLanguage(AppLanguage.ENGLISH, Locale("ru", "RU")))
        assertEquals(AppLanguage.RUSSIAN, resolveEffectiveLanguage(AppLanguage.RUSSIAN, Locale.US))
        assertEquals(AppLanguage.UKRAINIAN, resolveEffectiveLanguage(AppLanguage.UKRAINIAN, Locale.US))
        assertEquals(UkrainianStrings, resolveStrings(AppLanguage.SYSTEM, Locale("uk", "UA")))
    }

    @Test
    fun localizedTrackPluralsAndPeriodLabelsWorkInAllLanguages() {
        assertEquals("1 track", EnglishStrings.formatTrackCount(1))
        assertEquals("5 tracks", EnglishStrings.formatTrackCount(5))
        assertEquals("mo", EnglishStrings.statsPeriodShort(PlayStatsPeriod.MONTH))
        assertEquals("wk", EnglishStrings.statsPeriodShort(PlayStatsPeriod.WEEK))

        assertEquals("1 трек", RussianStrings.formatTrackCount(1))
        assertEquals("2 трека", RussianStrings.formatTrackCount(2))
        assertEquals("5 треков", RussianStrings.formatTrackCount(5))
        assertEquals("мес", RussianStrings.statsPeriodShort(PlayStatsPeriod.MONTH))
        assertEquals("нед", RussianStrings.statsPeriodShort(PlayStatsPeriod.WEEK))

        assertEquals("1 трек", UkrainianStrings.formatTrackCount(1))
        assertEquals("2 треки", UkrainianStrings.formatTrackCount(2))
        assertEquals("5 треків", UkrainianStrings.formatTrackCount(5))
        assertEquals("міс", UkrainianStrings.statsPeriodShort(PlayStatsPeriod.MONTH))
        assertEquals("тиж", UkrainianStrings.statsPeriodShort(PlayStatsPeriod.WEEK))

        assertEquals(6, EnglishStrings.recapSlideTitles.size)
        assertEquals(6, RussianStrings.recapSlideTitles.size)
        assertEquals(6, UkrainianStrings.recapSlideTitles.size)
        assertEquals(7, RussianStrings.weekdayNamesShort.size)

        assertEquals("Morning Rhythm", EnglishStrings.vibeTitle(TimeOfDayVibe.MORNING))
        assertEquals("Вечерний винил", RussianStrings.vibeTitle(TimeOfDayVibe.EVENING))
        assertEquals("Вечірній вініл", UkrainianStrings.vibeTitle(TimeOfDayVibe.EVENING))
        assertEquals("1 Jan — 3 Dec", EnglishStrings.localizedPeriodRange(PlayStatsPeriod.YEAR, "1 января — 3 декабря"))
        assertEquals("1 січня — 3 грудня", UkrainianStrings.localizedPeriodRange(PlayStatsPeriod.YEAR, "1 января — 3 декабря"))
        assertEquals("All time in Platter & Yandex Music", EnglishStrings.localizedPeriodRange(PlayStatsPeriod.ALL_TIME, "За всё время"))
        assertEquals("Shuffle: On", EnglishStrings.shuffleModeLabel(true))
        assertEquals("Повтор: Трек", RussianStrings.repeatModeLabel(RepeatMode.ONE))
        assertEquals("Повтор: Усе", UkrainianStrings.repeatModeLabel(RepeatMode.ALL))
    }

    @Test
    fun queuePositionSublineOmitsSwipeDownHint() {
        for (strings in listOf(EnglishStrings, RussianStrings, UkrainianStrings)) {
            val line = strings.queuePositionSubline(3, 80)
            assertTrue("Expected track counts in $line", line.contains("4") && line.contains("80"))
            assertFalse("Unexpected swipe hint in $line", line.lowercase().contains("swipe down"))
            assertFalse("Unexpected swipe hint in $line", line.lowercase().contains("потяните вниз"))
            assertFalse("Unexpected swipe hint in $line", line.lowercase().contains("потягніть вниз"))
        }
    }

    @Test
    fun formatWaveTuningSummaryShowsCategoriesAndSelectedFilters() {
        assertEquals(
            "${EnglishStrings.waveTunerMood} · ${EnglishStrings.waveTunerDiversity} · ${EnglishStrings.waveTunerVocalLang}",
            formatWaveTuningSummary(WaveTuning(), EnglishStrings),
        )
        assertEquals(
            "${EnglishStrings.moodActive} · ${EnglishStrings.divDiscover} · ${EnglishStrings.vocalRussian}",
            formatWaveTuningSummary(
                WaveTuning(moodEnergy = "active", diversity = "discover", language = "russian"),
                EnglishStrings,
            ),
        )
    }
}
