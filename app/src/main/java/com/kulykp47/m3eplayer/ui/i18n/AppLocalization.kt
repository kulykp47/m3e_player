package com.kulykp47.m3eplayer.ui.i18n

import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.AppLanguage
import java.util.Locale

sealed interface UiMessage {
    data class StringResource(
        @get:StringRes val resId: Int,
        val args: List<Any> = emptyList()
    ) : UiMessage

    data class PluralResource(
        @get:PluralsRes val resId: Int,
        val quantity: Int,
        val args: List<Any> = listOf(quantity)
    ) : UiMessage
}

fun UiMessage.resolve(resources: Resources): String = when (this) {
    is UiMessage.StringResource -> {
        if (args.isEmpty()) resources.getString(resId)
        else resources.getString(resId, *args.toTypedArray())
    }
    is UiMessage.PluralResource -> {
        resources.getQuantityString(resId, quantity, *args.toTypedArray())
    }
}

/**
 * Resolves the effective [Locale] for the selected [AppLanguage] against the device's [systemLocale].
 * System mode uses Russian when the system language is Russian, otherwise English (default resources).
 */
fun resolveAppLocale(appLanguage: AppLanguage, systemLocale: Locale): Locale {
    return when (appLanguage) {
        AppLanguage.SYSTEM -> {
            if (systemLocale.language.equals("ru", ignoreCase = true)) {
                Locale.forLanguageTag("ru")
            } else {
                Locale.ENGLISH
            }
        }
        AppLanguage.RUSSIAN -> Locale.forLanguageTag("ru")
        AppLanguage.ENGLISH -> Locale.ENGLISH
    }
}

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources is not provided")
}

val LocalAppLocale = staticCompositionLocalOf<Locale> {
    Locale.getDefault()
}

/**
 * Provides instant runtime localization across the Compose hierarchy without restarting Activity
 * or disturbing active playback / scroll state.
 */
@Composable
fun ProvideAppLocale(
    appLanguage: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val systemLocale = remember(baseConfig) {
        when {
            !baseConfig.locales.isEmpty -> baseConfig.locales[0]
            !Resources.getSystem().configuration.locales.isEmpty -> Resources.getSystem().configuration.locales[0]
            else -> Locale.getDefault()
        }
    }
    val targetLocale = remember(appLanguage, systemLocale) {
        resolveAppLocale(appLanguage, systemLocale)
    }
    val localizedConfig = remember(baseConfig, targetLocale) {
        Configuration(baseConfig).apply {
            setLocale(targetLocale)
            setLocales(LocaleList(targetLocale))
        }
    }
    val localizedResources = remember(baseContext, localizedConfig) {
        baseContext.createConfigurationContext(localizedConfig).resources
    }

    CompositionLocalProvider(
        LocalAppResources provides localizedResources,
        LocalAppLocale provides targetLocale,
        LocalConfiguration provides localizedConfig,
        content = content
    )
}

@Composable
@ReadOnlyComposable
fun str(@StringRes resId: Int): String = LocalAppResources.current.getString(resId)

@Composable
@ReadOnlyComposable
fun str(@StringRes resId: Int, vararg args: Any): String =
    LocalAppResources.current.getString(resId, *args)

@Composable
@ReadOnlyComposable
fun pluralStr(@PluralsRes resId: Int, quantity: Int, vararg args: Any): String =
    LocalAppResources.current.getQuantityString(resId, quantity, *args)

@Composable
@ReadOnlyComposable
fun displayTrackTitle(rawTitle: String): String {
    return if (rawTitle == "Без названия") str(R.string.untitled_track) else rawTitle
}

@Composable
@ReadOnlyComposable
fun displayArtistName(rawArtist: String): String {
    return when {
        rawArtist.equals("Неизвестный исполнитель", ignoreCase = true) -> str(R.string.unknown_artist)
        rawArtist.equals("Разные исполнители", ignoreCase = true) -> str(R.string.various_artists)
        else -> rawArtist
    }
}

@Composable
@ReadOnlyComposable
fun displayFolderName(rawName: String): String {
    return when (rawName) {
        "Внутренняя память" -> str(R.string.folder_internal_storage)
        "Выбранная папка" -> str(R.string.folder_selected_default)
        else -> rawName
    }
}

@Composable
@ReadOnlyComposable
fun displayFolderParentPath(rawParentPath: String, isSafTree: Boolean): String {
    return when {
        isSafTree && rawParentPath == "Добавленная папка" -> str(R.string.folder_added_parent)
        rawParentPath == "Внутренняя память" -> str(R.string.folder_internal_storage)
        else -> rawParentPath
    }
}
