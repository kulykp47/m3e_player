package com.kulykp47.m3eplayer.data.model

/**
 * Source for dynamic Material 3 interface colors.
 */
enum class ColorThemeSource {
    /** Extract dynamic palette from the current track's album cover (falls back to default if no cover). */
    ALBUM_ART,

    /** Use Android system dynamic colors (Material You / wallpaper palette). */
    SYSTEM,

    /** Always use the curated default Material 3 Expressive palette. */
    DEFAULT
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AlbumPaletteStyle {
    EXPRESSIVE,
    VIBRANT,
    TONAL_SPOT
}

enum class AppLanguage {
    SYSTEM,
    RUSSIAN,
    ENGLISH
}

enum class RepeatMode {
    OFF,
    ONE
}

/**
 * Represents a device folder or SAF folder tree containing audio files.
 */
data class AudioFolder(
    val folderPath: String,
    val displayName: String,
    val parentPath: String,
    val trackCount: Int,
    val isSafTree: Boolean = false,
    val treeUri: String? = null,
    val isEnabled: Boolean = true
)

/**
 * Represents a single audio track on the device.
 *
 * All tracks belonging to the same album share an identical [albumKey] and therefore
 * an identical [artworkKey], guaranteeing unified album cover art across the entire album.
 */
data class Track(
    val id: Long,
    val contentUri: String,
    val filePath: String?,
    val folderPath: String = "",
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val albumKey: String?,
    val artworkKey: String,
    val artistKey: String,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val dateAddedSec: Long,
    val isImported: Boolean = false,
    val hasCustomMetadata: Boolean = false
) {
    val hasRealAlbum: Boolean get() = albumKey != null
}

/**
 * Album collection assembled from tracks sharing the same [albumKey].
 * Every track in [tracks] uses the exact same cover associated with [albumKey].
 */
data class Album(
    val albumKey: String,
    val title: String,
    val artist: String,
    val artistKey: String,
    val year: Int,
    val tracks: List<Track>
) {
    val trackCount: Int get() = tracks.size
    val totalDurationMs: Long get() = tracks.sumOf { it.durationMs }
}

/**
 * Artist collection assembled from tracks & albums sharing the same [artistKey].
 */
data class Artist(
    val artistKey: String,
    val name: String,
    val albums: List<Album>,
    val tracks: List<Track>
) {
    val albumCount: Int get() = albums.size
    val trackCount: Int get() = tracks.size
    val representativeArtworkKey: String?
        get() = albums.firstOrNull()?.albumKey ?: tracks.firstOrNull()?.artworkKey
}

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

enum class LyricsStatus {
    IDLE,
    LOADING,
    FOUND,
    NOT_FOUND
}

data class LyricsData(
    val trackId: Long,
    val syncedLines: List<SyncedLyricLine>,
    val plainLyrics: String?,
    val source: String?,
    val status: LyricsStatus = LyricsStatus.IDLE
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val hasAnyLyrics: Boolean get() = syncedLines.isNotEmpty() || !plainLyrics.isNullOrBlank()
}

data class UserSettings(
    val colorThemeSource: ColorThemeSource = ColorThemeSource.ALBUM_ART,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val albumPaletteStyle: AlbumPaletteStyle = AlbumPaletteStyle.EXPRESSIVE,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val autoFetchMetadata: Boolean = true,
    val folderFilterEnabled: Boolean = false,
    val selectedFolders: Set<String> = emptySet()
)

data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isBuffering: Boolean = false
)
