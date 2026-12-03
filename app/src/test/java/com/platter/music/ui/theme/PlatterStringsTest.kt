package com.platter.music.ui.theme

import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TimeOfDayVibe
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.RepeatMode
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatterStringsTest {
    @Test
    fun systemLanguageFollowsLocaleAndManualOverridesWork() {
        assertTrue(resolveEffectiveRussian(AppLanguage.SYSTEM, Locale("ru", "RU")))
        assertFalse(resolveEffectiveRussian(AppLanguage.SYSTEM, Locale.US))
        assertFalse(resolveEffectiveRussian(AppLanguage.ENGLISH, Locale("ru", "RU")))
        assertTrue(resolveEffectiveRussian(AppLanguage.RUSSIAN, Locale.US))
    }

    @Test
    fun localizedTrackPluralsAndPeriodLabelsWorkInBothLanguages() {
        assertEquals("1 track", EnglishStrings.formatTrackCount(1))
        assertEquals("5 tracks", EnglishStrings.formatTrackCount(5))
        assertEquals("mo", EnglishStrings.statsPeriodShort(PlayStatsPeriod.MONTH))

        assertEquals("1 трек", RussianStrings.formatTrackCount(1))
        assertEquals("2 трека", RussianStrings.formatTrackCount(2))
        assertEquals("5 треков", RussianStrings.formatTrackCount(5))
        assertEquals("мес", RussianStrings.statsPeriodShort(PlayStatsPeriod.MONTH))

        assertEquals("Morning Rhythm", EnglishStrings.vibeTitle(TimeOfDayVibe.MORNING))
        assertEquals("Вечерний винил", RussianStrings.vibeTitle(TimeOfDayVibe.EVENING))
        assertEquals("1 Jan — 3 Dec", EnglishStrings.localizedPeriodRange(PlayStatsPeriod.YEAR, "1 января — 3 декабря"))
        assertEquals("All time in Platter & Yandex Music", EnglishStrings.localizedPeriodRange(PlayStatsPeriod.ALL_TIME, "За всё время"))
        assertEquals("Shuffle: On", EnglishStrings.shuffleModeLabel(true))
        assertEquals("Повтор: Трек", RussianStrings.repeatModeLabel(RepeatMode.ONE))
    }
}
