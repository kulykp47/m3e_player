package com.kulykp47.m3eplayer.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.AppLanguage
import com.kulykp47.m3eplayer.data.model.ColorThemeSource
import com.kulykp47.m3eplayer.data.model.ThemeMode
import com.kulykp47.m3eplayer.data.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "m3e_player_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val COLOR_THEME_SOURCE = stringPreferencesKey("color_theme_source")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ALBUM_PALETTE_STYLE = stringPreferencesKey("album_palette_style")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AUTO_FETCH_METADATA = booleanPreferencesKey("auto_fetch_metadata")
        val FOLDER_FILTER_ENABLED = booleanPreferencesKey("folder_filter_enabled")
        val SELECTED_FOLDERS = stringSetPreferencesKey("selected_folders")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            colorThemeSource = prefs[Keys.COLOR_THEME_SOURCE]
                ?.let { runCatching { ColorThemeSource.valueOf(it) }.getOrNull() }
                ?: ColorThemeSource.ALBUM_ART,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            albumPaletteStyle = prefs[Keys.ALBUM_PALETTE_STYLE]
                ?.let { runCatching { AlbumPaletteStyle.valueOf(it) }.getOrNull() }
                ?: AlbumPaletteStyle.EXPRESSIVE,
            appLanguage = prefs[Keys.APP_LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.SYSTEM,
            autoFetchMetadata = prefs[Keys.AUTO_FETCH_METADATA] ?: true,
            folderFilterEnabled = prefs[Keys.FOLDER_FILTER_ENABLED] ?: false,
            selectedFolders = prefs[Keys.SELECTED_FOLDERS] ?: emptySet()
        )
    }

    suspend fun setColorThemeSource(source: ColorThemeSource) {
        context.settingsDataStore.edit { it[Keys.COLOR_THEME_SOURCE] = source.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAlbumPaletteStyle(style: AlbumPaletteStyle) {
        context.settingsDataStore.edit { it[Keys.ALBUM_PALETTE_STYLE] = style.name }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setAutoFetchMetadata(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_FETCH_METADATA] = enabled }
    }

    suspend fun toggleMediaStoreFolder(folderPath: String, allAvailableMediaFolders: Set<String>) {
        context.settingsDataStore.edit { prefs ->
            val filterEnabled = prefs[Keys.FOLDER_FILTER_ENABLED] ?: false
            val currentSet = if (filterEnabled) {
                (prefs[Keys.SELECTED_FOLDERS] ?: emptySet()).toMutableSet()
            } else {
                allAvailableMediaFolders.toMutableSet()
            }

            if (folderPath in currentSet) {
                currentSet.remove(folderPath)
            } else {
                currentSet.add(folderPath)
            }

            if (allAvailableMediaFolders.isNotEmpty() && currentSet.containsAll(allAvailableMediaFolders)) {
                prefs[Keys.FOLDER_FILTER_ENABLED] = false
                prefs[Keys.SELECTED_FOLDERS] = emptySet()
            } else {
                prefs[Keys.FOLDER_FILTER_ENABLED] = true
                prefs[Keys.SELECTED_FOLDERS] = currentSet
            }
        }
    }

    suspend fun selectAllMediaStoreFolders() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FOLDER_FILTER_ENABLED] = false
            prefs[Keys.SELECTED_FOLDERS] = emptySet()
        }
    }

    suspend fun clearAllMediaStoreFolders() {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FOLDER_FILTER_ENABLED] = true
            prefs[Keys.SELECTED_FOLDERS] = emptySet()
        }
    }
}
