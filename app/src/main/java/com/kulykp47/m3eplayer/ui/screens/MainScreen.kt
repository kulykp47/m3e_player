package com.kulykp47.m3eplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.ui.components.EditAlbumDialog
import com.kulykp47.m3eplayer.ui.components.EditTrackDialog
import com.kulykp47.m3eplayer.ui.components.MiniPlayerBar
import com.kulykp47.m3eplayer.ui.i18n.LocalAppResources
import com.kulykp47.m3eplayer.ui.i18n.resolve
import com.kulykp47.m3eplayer.ui.i18n.str
import com.kulykp47.m3eplayer.ui.state.MainViewModel

enum class MainTab(
    @get:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TRACKS(R.string.tab_tracks, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    ALBUMS(R.string.tab_albums, Icons.Rounded.Album, Icons.Outlined.Album),
    ARTISTS(R.string.tab_artists, Icons.Rounded.Person, Icons.Outlined.Person),
    SETTINGS(R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

private sealed interface DetailRoute {
    data class AlbumDetail(val albumKey: String) : DetailRoute
    data class ArtistDetail(val artistKey: String) : DetailRoute
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onPickAudioFiles: () -> Unit,
    onPickMusicFolder: () -> Unit
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val artworkMap by viewModel.artworkMap.collectAsStateWithLifecycle()
    val artistImages by viewModel.artistImages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsStateWithLifecycle()
    val activeArtworkSeed by viewModel.activeArtworkSeedColorArgb.collectAsStateWithLifecycle()
    val cacheStats by viewModel.cacheStats.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val appResources = LocalAppResources.current

    var selectedTab by remember { mutableStateOf(MainTab.TRACKS) }
    val detailStack = remember { mutableStateListOf<DetailRoute>() }
    val snackbarHostState = remember { SnackbarHostState() }

    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editingAlbum by remember { mutableStateOf<Album?>(null) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg.resolve(appResources))
            viewModel.clearSnackbar()
        }
    }

    // System back button closes NowPlaying first, then pops detail routes
    BackHandler(enabled = isNowPlayingExpanded || detailStack.isNotEmpty()) {
        when {
            isNowPlayingExpanded -> viewModel.setNowPlayingExpanded(false)
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
        }
    }

    val openAlbum: (String) -> Unit = { albumKey ->
        if (albums.any { it.albumKey == albumKey }) {
            detailStack.add(DetailRoute.AlbumDetail(albumKey))
        }
    }

    val openArtist: (String) -> Unit = { artistKey ->
        if (artists.any { it.artistKey == artistKey }) {
            detailStack.add(DetailRoute.ArtistDetail(artistKey))
        }
    }

    val hasActiveTrack = playbackState.currentTrack != null
    val cs = MaterialTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = cs.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = hasActiveTrack,
                        modifier = Modifier.clipToBounds(),
                        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                    ) {
                        val currentTrack = playbackState.currentTrack
                        MiniPlayerBar(
                            playbackState = playbackState,
                            artworkPath = currentTrack?.let { artworkMap[it.artworkKey]?.localPath },
                            onExpand = { viewModel.setNowPlayingExpanded(true) },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext,
                            onDismiss = viewModel::dismissPlayback
                        )
                    }

                    // Solid edge-to-edge surface extending flush all the way behind the gesture navigation bar
                    Surface(
                        color = cs.surfaceContainer,
                        contentColor = cs.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            ShortNavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = cs.onSurface,
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val isSelected = selectedTab == tab && detailStack.isEmpty()
                                    val tabLabel = str(tab.labelRes)
                                    ShortNavigationBarItem(
                                        selected = isSelected,
                                        onClick = {
                                            selectedTab = tab
                                            detailStack.clear()
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tabLabel
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tabLabel,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            val listBottomPadding = innerPadding.calculateBottomPadding() + 12.dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                val activeDetail = detailStack.lastOrNull()
                val showPermissionGate = !hasAudioPermission &&
                    tracks.isEmpty() &&
                    selectedTab != MainTab.SETTINGS &&
                    activeDetail == null

                if (showPermissionGate) {
                    PermissionOnboardingScreen(
                        onRequestPermission = onRequestAudioPermission,
                        onPickAudioFiles = onPickAudioFiles
                    )
                } else {
                    AnimatedContent(
                        targetState = activeDetail ?: selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "main_nav_content"
                    ) { target ->
                        when (target) {
                            is DetailRoute.AlbumDetail -> {
                                val album = albums.firstOrNull { it.albumKey == target.albumKey }
                                if (album != null) {
                                    AlbumDetailScreen(
                                        album = album,
                                        artworkPath = artworkMap[album.albumKey]?.localPath,
                                        playbackState = playbackState,
                                        bottomPadding = listBottomPadding,
                                        onBack = { detailStack.removeAt(detailStack.lastIndex) },
                                        onPlayAlbum = { startIdx, shuffle ->
                                            viewModel.playAlbum(album, startIndex = startIdx, shuffle = shuffle)
                                        },
                                        onPlayNext = viewModel::playNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onOpenArtist = openArtist,
                                        onEditAlbum = { editingAlbum = album },
                                        onEditTrack = { editingTrack = it },
                                        onRefreshAlbumArtwork = { viewModel.refreshAlbumArtwork(album) }
                                    )
                                }
                            }

                            is DetailRoute.ArtistDetail -> {
                                val artist = artists.firstOrNull { it.artistKey == target.artistKey }
                                if (artist != null) {
                                    ArtistDetailScreen(
                                        artist = artist,
                                        artistPortraitPath = artistImages[artist.artistKey],
                                        artworkMap = artworkMap,
                                        playbackState = playbackState,
                                        bottomPadding = listBottomPadding,
                                        onBack = { detailStack.removeAt(detailStack.lastIndex) },
                                        onPlayTracks = viewModel::playTrackInList,
                                        onPlayNext = viewModel::playNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onOpenAlbum = { album -> openAlbum(album.albumKey) },
                                        onEditTrack = { editingTrack = it }
                                    )
                                }
                            }

                            MainTab.TRACKS -> {
                                TracksScreen(
                                    tracks = tracks,
                                    artworkMap = artworkMap,
                                    playbackState = playbackState,
                                    searchQuery = searchQuery,
                                    isScanning = isScanning,
                                    bottomPadding = listBottomPadding,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onPlayTrack = viewModel::playTrackInList,
                                    onPlayNext = viewModel::playNext,
                                    onAddToQueue = viewModel::addToQueue,
                                    onOpenAlbum = openAlbum,
                                    onOpenArtist = openArtist,
                                    onEditTrack = { editingTrack = it },
                                    onRequestArtwork = viewModel::requestArtworkForTrack,
                                    onRescan = viewModel::scanLibrary,
                                    onPickAudioFiles = onPickAudioFiles
                                )
                            }

                            MainTab.ALBUMS -> {
                                AlbumsScreen(
                                    albums = albums,
                                    artworkMap = artworkMap,
                                    bottomPadding = listBottomPadding,
                                    onAlbumClick = { album -> openAlbum(album.albumKey) },
                                    onEditAlbum = { editingAlbum = it },
                                    onRequestAlbumArtwork = viewModel::requestArtworkForAlbum
                                )
                            }

                            MainTab.ARTISTS -> {
                                ArtistsScreen(
                                    artists = artists,
                                    artistImages = artistImages,
                                    artworkMap = artworkMap,
                                    bottomPadding = listBottomPadding,
                                    onArtistClick = { artist -> openArtist(artist.artistKey) }
                                )
                            }

                            MainTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    hasActiveArtworkColor = activeArtworkSeed != null,
                                    folders = folders,
                                    cacheStats = cacheStats,
                                    bottomPadding = listBottomPadding,
                                    onColorSourceChange = viewModel::setColorThemeSource,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onPaletteStyleChange = viewModel::setAlbumPaletteStyle,
                                    onAppLanguageChange = viewModel::setAppLanguage,
                                    onAutoFetchChange = viewModel::setAutoFetchMetadata,
                                    onToggleMediaStoreFolder = viewModel::toggleMediaStoreFolder,
                                    onSelectAllFolders = viewModel::selectAllMediaStoreFolders,
                                    onClearAllFolders = viewModel::clearAllMediaStoreFolders,
                                    onPickCustomFolder = onPickMusicFolder,
                                    onToggleSafFolder = viewModel::toggleSafFolder,
                                    onRemoveSafFolder = viewModel::removeSafFolder,
                                    onRescanLibrary = viewModel::scanLibrary,
                                    onPickAudioFiles = onPickAudioFiles,
                                    onClearCache = viewModel::clearMetadataCache
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-screen Now Playing overlay with expressive spring transition
        AnimatedVisibility(
            visible = isNowPlayingExpanded && playbackState.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) + fadeOut()
        ) {
            NowPlayingScreen(
                playbackState = playbackState,
                artworkMap = artworkMap,
                lyrics = currentLyrics,
                onCollapse = { viewModel.setNowPlayingExpanded(false) },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekTo = viewModel::seekTo,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onToggleShuffle = viewModel::toggleShuffle,
                onToggleRepeatOne = viewModel::toggleRepeatOne,
                onRefreshArtwork = viewModel::refreshCurrentTrackArtwork,
                onRefreshLyrics = viewModel::refreshCurrentLyrics,
                onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                onRemoveFromQueue = viewModel::removeFromQueue,
                onOpenAlbum = openAlbum,
                onOpenArtist = openArtist,
                onEditTrack = { playbackState.currentTrack?.let { editingTrack = it } }
            )
        }
    }

    // Manual Track & Cover Editor Dialog
    editingTrack?.let { trackToEdit ->
        EditTrackDialog(
            track = trackToEdit,
            currentArtworkPath = artworkMap[trackToEdit.artworkKey]?.localPath,
            onDismiss = { editingTrack = null },
            onSave = { newTitle, newArtist, newAlbum, newCoverUri, resetCover ->
                viewModel.editTrack(
                    track = trackToEdit,
                    newTitle = newTitle,
                    newArtist = newArtist,
                    newAlbum = newAlbum,
                    newCoverUri = newCoverUri,
                    resetCoverToAuto = resetCover
                )
            },
            onResetTags = { viewModel.resetTrackEdits(trackToEdit) }
        )
    }

    // Manual Album & Unified Cover Editor Dialog
    editingAlbum?.let { albumToEdit ->
        EditAlbumDialog(
            album = albumToEdit,
            currentArtworkPath = artworkMap[albumToEdit.albumKey]?.localPath,
            onDismiss = { editingAlbum = null },
            onSave = { newTitle, newArtist, newCoverUri, resetCover ->
                viewModel.editAlbum(
                    album = albumToEdit,
                    newTitle = newTitle,
                    newArtist = newArtist,
                    newCoverUri = newCoverUri,
                    resetCoverToAuto = resetCover,
                    onAlbumKeyChanged = { newKey ->
                        // Keep AlbumDetailScreen open seamlessly on the renamed album
                        for (i in detailStack.indices) {
                            val item = detailStack[i]
                            if (item is DetailRoute.AlbumDetail && item.albumKey == albumToEdit.albumKey) {
                                detailStack[i] = DetailRoute.AlbumDetail(newKey)
                            }
                        }
                    }
                )
            }
        )
    }
}

@Composable
private fun PermissionOnboardingScreen(
    onRequestPermission: () -> Unit,
    onPickAudioFiles: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val emblemShape = MaterialShapes.Cookie9Sided.toShape()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(36.dp),
            color = cs.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = emblemShape,
                    color = cs.primaryContainer,
                    modifier = Modifier.size(104.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = str(R.string.onboarding_welcome_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = cs.onSurface
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = str(R.string.onboarding_welcome_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(26.dp))

                Button(
                    onClick = onRequestPermission,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(str(R.string.onboarding_grant_access), fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))

                FilledTonalButton(
                    onClick = onPickAudioFiles,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(str(R.string.onboarding_pick_files), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
