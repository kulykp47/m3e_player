package com.kulykp47.m3eplayer.ui.state

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.AppLanguage
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.AudioFolder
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
import com.kulykp47.m3eplayer.ui.i18n.UiMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
    val folders: StateFlow<List<AudioFolder>> = repository.folders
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

    private val _snackbarMessage = MutableStateFlow<UiMessage?>(null)
    val snackbarMessage: StateFlow<UiMessage?> = _snackbarMessage.asStateFlow()

    private var lyricsJob: Job? = null

    init {
        playerController.connect()

        // Forward resolved artwork map into PlayerController for notification lockscreen art
        viewModelScope.launch {
            artworkMap.collect { map ->
                playerController.updateArtworkSnapshot(map)
            }
        }

        // Propagate manual track/album metadata edits into active playback queue immediately
        viewModelScope.launch {
            tracks.collect { updated ->
                playerController.syncTracksFromLibrary(updated)
            }
        }

        // Re-scan automatically whenever persisted folder filter loads or changes
        viewModelScope.launch {
            settingsRepository.settingsFlow
                .map { it.folderFilterEnabled to it.selectedFolders }
                .distinctUntilChanged()
                .collect {
                    val latest = settingsRepository.settingsFlow.first()
                    repository.refreshLibrary(latest)
                }
        }

        // Automatically fetch cover art and synced lyrics whenever the active track changes
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { old, new ->
                    old?.id == new?.id && old?.title == new?.title && old?.artist == new?.artist
                }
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
            val latest = settingsRepository.settingsFlow.first()
            repository.refreshLibrary(latest)
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            val count = repository.importAudioUris(uris, latest)
            _snackbarMessage.value = if (count > 0) {
                UiMessage.StringResource(R.string.msg_tracks_added, listOf(count))
            } else {
                UiMessage.StringResource(R.string.msg_import_failed)
            }
        }
    }

    fun playFromExternalUri(uri: Uri) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            repository.importAudioUris(listOf(uri), latest)
            val match = tracks.value.firstOrNull { it.contentUri == uri.toString() }
            if (match != null) {
                playTrackInList(listOf(match), 0)
                _isNowPlayingExpanded.value = true
            }
        }
    }

    // ---- Folder selection & SAF tree import ----

    fun toggleMediaStoreFolder(folderPath: String) {
        viewModelScope.launch {
            val allMediaFolders = folders.value
                .filter { !it.isSafTree }
                .mapTo(HashSet()) { it.folderPath }
            settingsRepository.toggleMediaStoreFolder(folderPath, allMediaFolders)
        }
    }

    fun selectAllMediaStoreFolders() {
        viewModelScope.launch {
            settingsRepository.selectAllMediaStoreFolders()
        }
    }

    fun clearAllMediaStoreFolders() {
        viewModelScope.launch {
            settingsRepository.clearAllMediaStoreFolders()
        }
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            val name = repository.addSafFolder(treeUri, latest)
            _snackbarMessage.value = UiMessage.StringResource(R.string.msg_folder_added, listOf(name))
        }
    }

    fun toggleSafFolder(treeUri: String, enabled: Boolean) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            repository.setSafFolderEnabled(treeUri, enabled, latest)
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            repository.removeSafFolder(treeUri, latest)
            _snackbarMessage.value = UiMessage.StringResource(R.string.msg_folder_removed)
        }
    }

    // ---- Manual Track & Album Editing ----

    fun editTrack(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean
    ) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            val updated = repository.updateTrackMetadata(
                track = track,
                newTitle = newTitle,
                newArtist = newArtist,
                newAlbum = newAlbum,
                newCoverUri = newCoverUri,
                resetCoverToAuto = resetCoverToAuto,
                settings = latest
            )
            _snackbarMessage.value = when {
                updated == null -> UiMessage.StringResource(R.string.msg_changes_saved)
                newCoverUri != null && updated.hasRealAlbum ->
                    UiMessage.StringResource(R.string.msg_track_and_album_cover_updated, listOf(updated.album))
                newCoverUri != null ->
                    UiMessage.StringResource(R.string.msg_track_and_cover_updated)
                else ->
                    UiMessage.StringResource(R.string.msg_track_saved, listOf(updated.title))
            }
        }
    }

    fun resetTrackEdits(track: Track) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            repository.resetTrackMetadata(track, latest)
            _snackbarMessage.value = UiMessage.StringResource(R.string.msg_track_tags_restored)
        }
    }

    fun editAlbum(
        album: Album,
        newTitle: String,
        newArtist: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean,
        onAlbumKeyChanged: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val latest = settingsRepository.settingsFlow.first()
            val newKey = repository.updateAlbumMetadata(
                album = album,
                newTitle = newTitle,
                newArtist = newArtist,
                newCoverUri = newCoverUri,
                resetCoverToAuto = resetCoverToAuto,
                settings = latest
            )
            if (newKey != null && newKey != album.albumKey) {
                onAlbumKeyChanged(newKey)
            }
            _snackbarMessage.value = if (newCoverUri != null) {
                UiMessage.PluralResource(R.plurals.msg_album_and_cover_applied, album.trackCount)
            } else {
                UiMessage.StringResource(
                    R.string.msg_album_updated,
                    listOf(newTitle.trim().ifBlank { album.title })
                )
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
        _snackbarMessage.value = UiMessage.StringResource(R.string.msg_play_next_queued, listOf(track.title))
    }

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        _snackbarMessage.value = UiMessage.StringResource(R.string.msg_added_to_queue, listOf(track.title))
    }

    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)
    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun toggleShuffle() = playerController.toggleShuffle()
    fun toggleRepeatOne() = playerController.toggleRepeatOne()

    fun dismissPlayback() {
        lyricsJob?.cancel()
        _currentLyrics.value = null
        _isNowPlayingExpanded.value = false
        playerController.dismissPlayback()
    }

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
            _snackbarMessage.value = UiMessage.StringResource(
                R.string.msg_searching_album_cover,
                listOf(album.title)
            )
            val result = repository.ensureArtworkForAlbum(album, allowNetwork = true, forceOnline = true)
            _snackbarMessage.value = if (result?.localPath != null) {
                UiMessage.PluralResource(R.plurals.msg_album_cover_updated_tracks, album.trackCount)
            } else {
                UiMessage.StringResource(R.string.msg_album_cover_not_found, listOf(album.title))
            }
        }
    }

    fun refreshCurrentTrackArtwork() {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            _snackbarMessage.value = UiMessage.StringResource(R.string.msg_searching_cover)
            val result = repository.ensureArtworkForTrack(track, allowNetwork = true, forceOnline = true)
            _snackbarMessage.value = if (result?.localPath != null) {
                if (track.hasRealAlbum) {
                    UiMessage.StringResource(R.string.msg_cover_applied_to_album, listOf(track.album))
                } else {
                    UiMessage.StringResource(R.string.msg_cover_updated)
                }
            } else {
                UiMessage.StringResource(R.string.msg_cover_not_found_default_palette)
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

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setAppLanguage(language) }
    }

    fun setAutoFetchMetadata(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoFetchMetadata(enabled)
            if (enabled) {
                val latest = settingsRepository.settingsFlow.first()
                repository.refreshLibrary(latest)
            }
        }
    }

    fun clearMetadataCache() {
        viewModelScope.launch {
            repository.clearMetadataCache()
            _currentLyrics.value = null
            _snackbarMessage.value = UiMessage.StringResource(R.string.msg_cache_cleared)
            val latest = settingsRepository.settingsFlow.first()
            if (latest.autoFetchMetadata) {
                repository.refreshLibrary(latest)
            }
        }
    }

    private fun loadMetadataForActiveTrack(track: Track, forceRefresh: Boolean) {
        val allowNetwork = settings.value.autoFetchMetadata || forceRefresh

        viewModelScope.launch {
            repository.ensureArtworkForTrack(track, allowNetwork = allowNetwork, forceOnline = false)
        }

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
