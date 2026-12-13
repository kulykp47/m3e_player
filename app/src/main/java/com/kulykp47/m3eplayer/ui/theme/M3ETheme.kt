package com.kulykp47.m3eplayer.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.ColorThemeSource
import com.kulykp47.m3eplayer.data.model.ThemeMode
import com.kulykp47.m3eplayer.data.model.UserSettings

private val M3EShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val M3ETypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 44.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1.2).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

/**
 * Root Material 3 Expressive theme for M3E Player.
 *
 * Resolves colors according to [settings.colorThemeSource]:
 * - [ColorThemeSource.ALBUM_ART]: generates a dynamic M3E palette from [activeArtworkSeedArgb];
 *   if no artwork is found (null), smoothly falls back to the standard default M3E palette.
 * - [ColorThemeSource.SYSTEM]: uses Android 12+ Material You system dynamic colors
 *   (falling back to the default M3E palette on Android < 12).
 * - [ColorThemeSource.DEFAULT]: uses the standard default M3E palette.
 */
@Composable
fun M3EPlayerTheme(
    settings: UserSettings,
    activeArtworkSeedArgb: Int?,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current

    val targetColorScheme = remember(
        settings.colorThemeSource,
        settings.albumPaletteStyle,
        activeArtworkSeedArgb,
        darkTheme
    ) {
        resolveTargetColorScheme(
            source = settings.colorThemeSource,
            paletteStyle = settings.albumPaletteStyle,
            activeArtworkSeedArgb = activeArtworkSeedArgb,
            darkTheme = darkTheme,
            systemDynamicSchemeProvider = { isDark ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    null
                }
            }
        )
    }

    val animatedColorScheme = animateColorScheme(targetColorScheme)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
        }
    }

    MaterialExpressiveTheme(
        colorScheme = animatedColorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = M3EShapes,
        typography = M3ETypography,
        content = content
    )
}

internal fun resolveTargetColorScheme(
    source: ColorThemeSource,
    paletteStyle: AlbumPaletteStyle,
    activeArtworkSeedArgb: Int?,
    darkTheme: Boolean,
    systemDynamicSchemeProvider: (Boolean) -> ColorScheme?
): ColorScheme {
    return when (source) {
        ColorThemeSource.ALBUM_ART -> {
            if (activeArtworkSeedArgb != null) {
                ColorSchemeGenerator.buildColorScheme(
                    seedArgb = activeArtworkSeedArgb,
                    darkTheme = darkTheme,
                    style = paletteStyle
                )
            } else {
                // No album cover found -> standard default palette
                ColorSchemeGenerator.defaultColorScheme(darkTheme)
            }
        }
        ColorThemeSource.SYSTEM -> {
            systemDynamicSchemeProvider(darkTheme)
                ?: ColorSchemeGenerator.defaultColorScheme(darkTheme)
        }
        ColorThemeSource.DEFAULT -> {
            ColorSchemeGenerator.defaultColorScheme(darkTheme)
        }
    }
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    @Composable
    fun Color.anim(): Color {
        val animated by animateColorAsState(
            targetValue = this,
            animationSpec = spring(stiffness = Spring.StiffnessLow),
            label = "m3e_color"
        )
        return animated
    }

    return target.copy(
        primary = target.primary.anim(),
        onPrimary = target.onPrimary.anim(),
        primaryContainer = target.primaryContainer.anim(),
        onPrimaryContainer = target.onPrimaryContainer.anim(),
        inversePrimary = target.inversePrimary.anim(),
        secondary = target.secondary.anim(),
        onSecondary = target.onSecondary.anim(),
        secondaryContainer = target.secondaryContainer.anim(),
        onSecondaryContainer = target.onSecondaryContainer.anim(),
        tertiary = target.tertiary.anim(),
        onTertiary = target.onTertiary.anim(),
        tertiaryContainer = target.tertiaryContainer.anim(),
        onTertiaryContainer = target.onTertiaryContainer.anim(),
        background = target.background.anim(),
        onBackground = target.onBackground.anim(),
        surface = target.surface.anim(),
        onSurface = target.onSurface.anim(),
        surfaceVariant = target.surfaceVariant.anim(),
        onSurfaceVariant = target.onSurfaceVariant.anim(),
        surfaceTint = target.surfaceTint.anim(),
        inverseSurface = target.inverseSurface.anim(),
        inverseOnSurface = target.inverseOnSurface.anim(),
        error = target.error.anim(),
        onError = target.onError.anim(),
        errorContainer = target.errorContainer.anim(),
        onErrorContainer = target.onErrorContainer.anim(),
        outline = target.outline.anim(),
        outlineVariant = target.outlineVariant.anim(),
        surfaceBright = target.surfaceBright.anim(),
        surfaceDim = target.surfaceDim.anim(),
        surfaceContainer = target.surfaceContainer.anim(),
        surfaceContainerHigh = target.surfaceContainerHigh.anim(),
        surfaceContainerHighest = target.surfaceContainerHighest.anim(),
        surfaceContainerLow = target.surfaceContainerLow.anim(),
        surfaceContainerLowest = target.surfaceContainerLowest.anim(),
        primaryFixed = target.primaryFixed.anim(),
        primaryFixedDim = target.primaryFixedDim.anim(),
        onPrimaryFixed = target.onPrimaryFixed.anim(),
        onPrimaryFixedVariant = target.onPrimaryFixedVariant.anim(),
        secondaryFixed = target.secondaryFixed.anim(),
        secondaryFixedDim = target.secondaryFixedDim.anim(),
        onSecondaryFixed = target.onSecondaryFixed.anim(),
        onSecondaryFixedVariant = target.onSecondaryFixedVariant.anim(),
        tertiaryFixed = target.tertiaryFixed.anim(),
        tertiaryFixedDim = target.tertiaryFixedDim.anim(),
        onTertiaryFixed = target.onTertiaryFixed.anim(),
        onTertiaryFixedVariant = target.onTertiaryFixedVariant.anim()
    )
}
