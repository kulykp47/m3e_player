package com.kulykp47.m3eplayer.ui.state

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.ColorThemeSource
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.LyricsStatus
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.ThemeMode
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.model.UserSettings
import com.kulykp47.m3eplayer.data.prefs.SettingsRepository
import com.kulykp47.m3eplayer.data.repository.MusicRepository
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.player.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CacheStats(
    val trackCount: Int = 0,
    val albumCount: Int = 0,
    val artistCount: Int = 0,
    val cachedCoversCount: Int = 0,
    val cachedLyricsCount: Int = 0
)

class MainViewModel(
    private val repository: MusicRepository,
    private val playerController: PlayerController,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = repository.tracks
    val albums: StateFlow<List<Album>> = repository.albums
    val artists: StateFlow<List<Artist>> = repository.artists
    val isScanning: StateFlow<Boolean> = repository.isScanning
    val playbackState: StateFlow<PlaybackState> = playerController.playbackState

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val artworkMap: StateFlow<Map<String, ResolvedArtwork>> = repository.artworkMapFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val artistImages: StateFlow<Map<String, String>> = repository.artistImagesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val cacheStats: StateFlow<CacheStats> = combine(
        tracks,
        albums,
        artists,
        repository.resolvedArtworkCountFlow,
        repository.resolvedLyricsCountFlow
    ) { tr, al, ar, cov, lyr ->
        CacheStats(
            trackCount = tr.size,
            albumCount = al.size,
            artistCount = ar.size,
            cachedCoversCount = cov,
            cachedLyricsCount = lyr
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CacheStats())

    /**
     * Active dynamic seed color ARGB derived from the currently playing track's artwork,
     * or null when no track is playing or no cover was found (causing fallback to default colors).
     */
    val activeArtworkSeedColorArgb: StateFlow<Int?> = combine(
        playbackState.map { it.currentTrack?.artworkKey }.distinctUntilChanged(),
        artworkMap
    ) { activeKey, map ->
        if (activeKey == null) null else map[activeKey]?.seedColorArgb
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _currentLyrics = MutableStateFlow<LyricsData?>(null)
    val currentLyrics: StateFlow<LyricsData?> = _currentLyrics.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isNowPlayingExpanded = MutableStateFlow(false)
    val isNowPlayingExpanded: StateFlow<Boolean> = _isNowPlayingExpanded.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var lyricsJob: Job? = null

    init {
        playerController.connect()

        // Forward resolved artwork map into PlayerController for notification lockscreen art
        viewModelScope.launch {
            artworkMap.collect { map ->
                playerController.updateArtworkSnapshot(map)
            }
        }

        // Automatically fetch cover art and synced lyrics whenever the active track changes
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { track ->
                    if (track == null) {
                        _currentLyrics.value = null
                    } else {
                        loadMetadataForActiveTrack(track, forceRefresh = false)
                    }
                }
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            repository.refreshLibrary(autoFetchMetadata = settings.value.autoFetchMetadata)
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importAudioUris(uris, autoFetchMetadata = settings.value.autoFetchMetadata)
            if (count > 0) {
                _snackbarMessage.value = "Добавлено треков: $count"
            } else {
                _snackbarMessage.value = "Не удалось прочитать выбранные аудиофайлы"
            }
        }
    }

    fun playFromExternalUri(uri: Uri) {
        viewModelScope.launch {
            repository.importAudioUris(listOf(uri), autoFetchMetadata = settings.value.autoFetchMetadata)
            val match = tracks.value.firstOrNull { it.contentUri == uri.toString() }
            if (match != null) {
                playTrackInList(listOf(match), 0)
                _isNowPlayingExpanded.value = true
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setNowPlayingExpanded(expanded: Boolean) {
        _isNowPlayingExpanded.value = expanded
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    // ---- Playback controls ----

    fun playTrackInList(list: List<Track>, index: Int, shuffle: Boolean = false) {
        playerController.playTracks(list, startIndex = index, shuffle = shuffle)
    }

    fun playAlbum(album: Album, startIndex: Int = 0, shuffle: Boolean = false) {
        playerController.playTracks(album.tracks, startIndex = startIndex, shuffle = shuffle)
    }

    fun playArtist(artist: Artist, shuffle: Boolean = false) {
        playerController.playTracks(artist.tracks, startIndex = 0, shuffle = shuffle)
    }

    fun playNext(track: Track) {
        playerController.playNext(track)
        _snackbarMessage.value = "«${track.title}» будет следующим"
    }

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        _snackbarMessage.value = "«${track.title}» добавлен в очередь"
    }

    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)
    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()

    // ---- On-demand metadata actions ----

    fun requestArtworkForTrack(track: Track) {
        if (!settings.value.autoFetchMetadata) return
        if (artworkMap.value.containsKey(track.artworkKey)) return
        viewModelScope.launch {
            repository.ensureArtworkForTrack(track, allowNetwork = true, forceOnline = false)
        }
    }

    fun requestArtworkForAlbum(album: Album) {
        if (!settings.value.autoFetchMetadata) return
        if (artworkMap.value.containsKey(album.albumKey)) return
        viewModelScope.launch {
            repository.ensureArtworkForAlbum(album, allowNetwork = true, forceOnline = false)
        }
    }

    fun refreshAlbumArtwork(album: Album) {
        viewModelScope.launch {
            _snackbarMessage.value = "Ищем обложку для альбома «${album.title}»..."
            val result = repository.ensureArtworkForAlbum(album, allowNetwork = true, forceOnline = true)
            _snackbarMessage.value = if (result?.localPath != null) {
                "Обложка альбома обновлена для всех ${album.trackCount} треков"
            } else {
                "Обложка для «${album.title}» не найдена"
            }
        }
    }

    fun refreshCurrentTrackArtwork() {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            _snackbarMessage.value = "Ищем обложку..."
            val result = repository.ensureArtworkForTrack(track, allowNetwork = true, forceOnline = true)
            _snackbarMessage.value = if (result?.localPath != null) {
                if (track.hasRealAlbum) {
                    "Обложка применена ко всему альбому «${track.album}»"
                } else {
                    "Обложка обновлена"
                }
            } else {
                "Обложка не найдена — используется стандартная палитра"
            }
        }
    }

    fun refreshCurrentLyrics() {
        val track = playbackState.value.currentTrack ?: return
        loadMetadataForActiveTrack(track, forceRefresh = true)
    }

    // ---- Settings ----

    fun setColorThemeSource(source: ColorThemeSource) {
        viewModelScope.launch { settingsRepository.setColorThemeSource(source) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAlbumPaletteStyle(style: AlbumPaletteStyle) {
        viewModelScope.launch { settingsRepository.setAlbumPaletteStyle(style) }
    }

    fun setAutoFetchMetadata(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoFetchMetadata(enabled)
            if (enabled) {
                repository.refreshLibrary(autoFetchMetadata = true)
            }
        }
    }

    fun clearMetadataCache() {
        viewModelScope.launch {
            repository.clearMetadataCache()
            _currentLyrics.value = null
            _snackbarMessage.value = "Кэш обложек и текстов очищен"
            if (settings.value.autoFetchMetadata) {
                repository.refreshLibrary(autoFetchMetadata = true)
            }
        }
    }

    private fun loadMetadataForActiveTrack(track: Track, forceRefresh: Boolean) {
        val allowNetwork = settings.value.autoFetchMetadata || forceRefresh

        // Ensure artwork (unified album cover if track belongs to an album)
        viewModelScope.launch {
            repository.ensureArtworkForTrack(track, allowNetwork = allowNetwork, forceOnline = false)
        }

        // Load synced/plain lyrics
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _currentLyrics.value = LyricsData(
                trackId = track.id,
                syncedLines = emptyList(),
                plainLyrics = null,
                source = null,
                status = LyricsStatus.LOADING
            )
            val lyrics = repository.getLyricsForTrack(
                track = track,
                allowNetwork = allowNetwork,
                forceRefresh = forceRefresh
            )
            if (playbackState.value.currentTrack?.id == track.id) {
                _currentLyrics.value = lyrics
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val playerController: PlayerController,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, playerController, settingsRepository) as T
        }
    }
}
