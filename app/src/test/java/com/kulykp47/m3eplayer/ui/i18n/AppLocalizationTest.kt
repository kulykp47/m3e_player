package com.kulykp47.m3eplayer.ui.i18n

import com.kulykp47.m3eplayer.data.model.AppLanguage
import com.kulykp47.m3eplayer.data.model.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLocalizationTest {

    @Test
    fun resolveAppLocale_systemModeFollowsSystemRussianOrFallsBackToEnglish() {
        assertEquals(
            "ru",
            resolveAppLocale(AppLanguage.SYSTEM, Locale.forLanguageTag("ru-RU")).language
        )
        assertEquals(
            "en",
            resolveAppLocale(AppLanguage.SYSTEM, Locale.US).language
        )
        assertEquals(
            "en",
            resolveAppLocale(AppLanguage.SYSTEM, Locale.GERMANY).language
        )
    }

    @Test
    fun resolveAppLocale_explicitLanguageOverridesSystemLocale() {
        assertEquals(
            "ru",
            resolveAppLocale(AppLanguage.RUSSIAN, Locale.US).language
        )
        assertEquals(
            "en",
            resolveAppLocale(AppLanguage.ENGLISH, Locale.forLanguageTag("ru-RU")).language
        )
    }

    @Test
    fun repeatMode_supportsOnlyOffAndSingleTrackRepeat() {
        assertEquals(listOf(RepeatMode.OFF, RepeatMode.ONE), RepeatMode.entries)
    }
}
