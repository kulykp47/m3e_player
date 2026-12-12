package com.kulykp47.m3eplayer.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import com.materialkolor.score.Score
import java.io.File

/**
 * Generates authentic Material 3 Expressive (2025 Color Spec) [ColorScheme] instances
 * from an album cover image using Google's Material Color Utilities (QuantizerCelebi + Score + HCT).
 */
object ColorSchemeGenerator {

    /** Curated Material 3 Expressive default seed (vibrant deep iris/violet). */
    const val DEFAULT_SEED_ARGB: Int = 0xFF6B4CE6.toInt()

    private val mdc = MaterialDynamicColors()

    /**
     * Downscales [imageFile] efficiently and extracts the highest-scoring Material seed color ARGB.
     * Returns null if the file cannot be decoded.
     */
    fun extractSeedColorFromFile(imageFile: File): Int? {
        if (!imageFile.exists() || imageFile.length() < 512) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val sampleSize = (maxDim / 128).coerceAtLeast(1)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, opts) ?: return@runCatching null
            try {
                extractSeedColorFromBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    /**
     * Extracts the most aesthetically pleasing Material seed color from [bitmap]
     * using Celebi quantization and Material [Score] ranking.
     */
    fun extractSeedColorFromBitmap(bitmap: Bitmap): Int {
        val scaled = if (bitmap.width > 112 || bitmap.height > 112) {
            val scale = 112f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        if (scaled !== bitmap) {
            scaled.recycle()
        }

        return extractSeedColorFromPixels(pixels)
    }

    /**
     * Pure pixel-array seed extraction (unit-testable on JVM without Android Bitmap).
     */
    fun extractSeedColorFromPixels(pixels: IntArray): Int {
        if (pixels.isEmpty()) return DEFAULT_SEED_ARGB
        val quantized = QuantizerCelebi.quantize(pixels, 128)
        val ranked = Score.score(quantized, 4, DEFAULT_SEED_ARGB, true)
        return ranked.firstOrNull() ?: DEFAULT_SEED_ARGB
    }

    /**
     * Builds a full Material 3 Expressive [ColorScheme] from [seedArgb] in Light or Dark mode.
     */
    fun buildColorScheme(
        seedArgb: Int,
        darkTheme: Boolean,
        style: AlbumPaletteStyle = AlbumPaletteStyle.EXPRESSIVE
    ): ColorScheme {
        val hct = Hct.fromInt(seedArgb)
        val scheme: DynamicScheme = when (style) {
            AlbumPaletteStyle.EXPRESSIVE -> SchemeExpressive(
                sourceColorHct = hct,
                isDark = darkTheme,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025
            )
            AlbumPaletteStyle.VIBRANT -> SchemeVibrant(
                sourceColorHct = hct,
                isDark = darkTheme,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025
            )
            AlbumPaletteStyle.TONAL_SPOT -> SchemeTonalSpot(
                sourceColorHct = hct,
                isDark = darkTheme,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025
            )
        }

        return ColorScheme(
            primary = Color(mdc.primary().getArgb(scheme)),
            onPrimary = Color(mdc.onPrimary().getArgb(scheme)),
            primaryContainer = Color(mdc.primaryContainer().getArgb(scheme)),
            onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(scheme)),
            inversePrimary = Color(mdc.inversePrimary().getArgb(scheme)),
            secondary = Color(mdc.secondary().getArgb(scheme)),
            onSecondary = Color(mdc.onSecondary().getArgb(scheme)),
            secondaryContainer = Color(mdc.secondaryContainer().getArgb(scheme)),
            onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(scheme)),
            tertiary = Color(mdc.tertiary().getArgb(scheme)),
            onTertiary = Color(mdc.onTertiary().getArgb(scheme)),
            tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(scheme)),
            onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(scheme)),
            background = Color(mdc.background().getArgb(scheme)),
            onBackground = Color(mdc.onBackground().getArgb(scheme)),
            surface = Color(mdc.surface().getArgb(scheme)),
            onSurface = Color(mdc.onSurface().getArgb(scheme)),
            surfaceVariant = Color(mdc.surfaceVariant().getArgb(scheme)),
            onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(scheme)),
            surfaceTint = Color(mdc.surfaceTint().getArgb(scheme)),
            inverseSurface = Color(mdc.inverseSurface().getArgb(scheme)),
            inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(scheme)),
            error = Color(mdc.error().getArgb(scheme)),
            onError = Color(mdc.onError().getArgb(scheme)),
            errorContainer = Color(mdc.errorContainer().getArgb(scheme)),
            onErrorContainer = Color(mdc.onErrorContainer().getArgb(scheme)),
            outline = Color(mdc.outline().getArgb(scheme)),
            outlineVariant = Color(mdc.outlineVariant().getArgb(scheme)),
            scrim = Color(mdc.scrim().getArgb(scheme)),
            surfaceBright = Color(mdc.surfaceBright().getArgb(scheme)),
            surfaceDim = Color(mdc.surfaceDim().getArgb(scheme)),
            surfaceContainer = Color(mdc.surfaceContainer().getArgb(scheme)),
            surfaceContainerHigh = Color(mdc.surfaceContainerHigh().getArgb(scheme)),
            surfaceContainerHighest = Color(mdc.surfaceContainerHighest().getArgb(scheme)),
            surfaceContainerLow = Color(mdc.surfaceContainerLow().getArgb(scheme)),
            surfaceContainerLowest = Color(mdc.surfaceContainerLowest().getArgb(scheme)),
            primaryFixed = Color(mdc.primaryFixed().getArgb(scheme)),
            primaryFixedDim = Color(mdc.primaryFixedDim().getArgb(scheme)),
            onPrimaryFixed = Color(mdc.onPrimaryFixed().getArgb(scheme)),
            onPrimaryFixedVariant = Color(mdc.onPrimaryFixedVariant().getArgb(scheme)),
            secondaryFixed = Color(mdc.secondaryFixed().getArgb(scheme)),
            secondaryFixedDim = Color(mdc.secondaryFixedDim().getArgb(scheme)),
            onSecondaryFixed = Color(mdc.onSecondaryFixed().getArgb(scheme)),
            onSecondaryFixedVariant = Color(mdc.onSecondaryFixedVariant().getArgb(scheme)),
            tertiaryFixed = Color(mdc.tertiaryFixed().getArgb(scheme)),
            tertiaryFixedDim = Color(mdc.tertiaryFixedDim().getArgb(scheme)),
            onTertiaryFixed = Color(mdc.onTertiaryFixed().getArgb(scheme)),
            onTertiaryFixedVariant = Color(mdc.onTertiaryFixedVariant().getArgb(scheme))
        )
    }

    fun defaultColorScheme(darkTheme: Boolean): ColorScheme {
        return buildColorScheme(
            seedArgb = DEFAULT_SEED_ARGB,
            darkTheme = darkTheme,
            style = AlbumPaletteStyle.EXPRESSIVE
        )
    }
}
