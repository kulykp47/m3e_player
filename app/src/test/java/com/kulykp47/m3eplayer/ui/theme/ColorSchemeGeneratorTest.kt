package com.kulykp47.m3eplayer.ui.theme

import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.ColorThemeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ColorSchemeGeneratorTest {

    @Test
    fun albumArtMode_fallsBackToDefaultWhenCoverMissing() {
        val defaultLight = ColorSchemeGenerator.defaultColorScheme(darkTheme = false)
        val resolved = resolveTargetColorScheme(
            source = ColorThemeSource.ALBUM_ART,
            paletteStyle = AlbumPaletteStyle.EXPRESSIVE,
            activeArtworkSeedArgb = null,
            darkTheme = false,
            systemDynamicSchemeProvider = { error("Should not query system dynamic colors in ALBUM_ART mode") }
        )
        assertEquals(defaultLight.primary, resolved.primary)
        assertEquals(defaultLight.surface, resolved.surface)
    }

    @Test
    fun albumArtMode_generatesDistinctPaletteFromAlbumCoverPixels() {
        val crimsonPixels = IntArray(64 * 64) { 0xFFD91E36.toInt() }
        val extractedSeed = ColorSchemeGenerator.extractSeedColorFromPixels(crimsonPixels)

        val defaultDark = ColorSchemeGenerator.defaultColorScheme(darkTheme = true)
        val albumDark = resolveTargetColorScheme(
            source = ColorThemeSource.ALBUM_ART,
            paletteStyle = AlbumPaletteStyle.EXPRESSIVE,
            activeArtworkSeedArgb = extractedSeed,
            darkTheme = true,
            systemDynamicSchemeProvider = { null }
        )

        assertNotEquals(defaultDark.primary, albumDark.primary)
    }

    @Test
    fun systemMode_usesSystemDynamicProviderWhenAvailable() {
        val fakeSystemScheme = ColorSchemeGenerator.buildColorScheme(
            seedArgb = 0xFF00A86B.toInt(),
            darkTheme = true,
            style = AlbumPaletteStyle.TONAL_SPOT
        )
        val resolved = resolveTargetColorScheme(
            source = ColorThemeSource.SYSTEM,
            paletteStyle = AlbumPaletteStyle.EXPRESSIVE,
            activeArtworkSeedArgb = 0xFFD91E36.toInt(),
            darkTheme = true,
            systemDynamicSchemeProvider = { fakeSystemScheme }
        )
        assertEquals(fakeSystemScheme.primary, resolved.primary)
    }

    @Test
    fun systemMode_fallsBackToDefaultWhenPreAndroid12() {
        val defaultDark = ColorSchemeGenerator.defaultColorScheme(darkTheme = true)
        val resolved = resolveTargetColorScheme(
            source = ColorThemeSource.SYSTEM,
            paletteStyle = AlbumPaletteStyle.EXPRESSIVE,
            activeArtworkSeedArgb = 0xFFD91E36.toInt(),
            darkTheme = true,
            systemDynamicSchemeProvider = { null }
        )
        assertEquals(defaultDark.primary, resolved.primary)
    }
}
