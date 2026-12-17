package com.kulykp47.m3eplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.ui.components.AlbumArtImage
import com.kulykp47.m3eplayer.ui.components.TrackRow
import com.kulykp47.m3eplayer.ui.components.formatDurationMs
import com.kulykp47.m3eplayer.ui.i18n.displayArtistName
import com.kulykp47.m3eplayer.ui.i18n.pluralStr
import com.kulykp47.m3eplayer.ui.i18n.str

@Composable
fun AlbumsScreen(
    albums: List<Album>,
    artworkMap: Map<String, ResolvedArtwork>,
    bottomPadding: Dp,
    onAlbumClick: (Album) -> Unit,
    onEditAlbum: (Album) -> Unit,
    onRequestAlbumArtwork: (Album) -> Unit
) {
    val cs = MaterialTheme.colorScheme

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(2) }, key = "albums_header") {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    text = str(R.string.albums_title),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface
                )
                Text(
                    text = pluralStr(R.plurals.album_count, albums.size, albums.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        if (albums.isEmpty()) {
            item(span = { GridItemSpan(2) }, key = "albums_empty") {
                val shape = MaterialShapes.Cookie12Sided.toShape()
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = cs.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = shape,
                            color = cs.secondaryContainer,
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = str(R.string.albums_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = str(R.string.albums_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(albums, key = { it.albumKey }) { album ->
                LaunchedEffect(album.albumKey) {
                    onRequestAlbumArtwork(album)
                }
                AlbumGridCard(
                    album = album,
                    artworkPath = artworkMap[album.albumKey]?.localPath,
                    onClick = { onAlbumClick(album) },
                    onEditClick = { onEditAlbum(album) }
                )
            }
        }
    }
}

@Composable
fun AlbumGridCard(
    album: Album,
    artworkPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onEditClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cs.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                AlbumArtImage(
                    localPath = artworkPath,
                    contentDescription = album.title,
                    shape = RoundedCornerShape(20.dp),
                    iconSize = 36.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                if (onEditClick != null) {
                    Surface(
                        onClick = onEditClick,
                        shape = CircleShape,
                        color = cs.surface.copy(alpha = 0.84f),
                        contentColor = cs.onSurface,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = str(R.string.cd_edit_album),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = cs.surface.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = pluralStr(R.plurals.track_count, album.trackCount, album.trackCount),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = displayArtistName(album.artist),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun AlbumDetailScreen(
    album: Album,
    artworkPath: String?,
    playbackState: PlaybackState,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayAlbum: (Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditAlbum: () -> Unit,
    onEditTrack: (Track) -> Unit,
    onRefreshAlbumArtwork: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)
    ) {
        item(key = "top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    shape = CircleShape
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.cd_back))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = onRefreshAlbumArtwork,
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ImageSearch,
                            contentDescription = str(R.string.cd_find_cover_online)
                        )
                    }
                    FilledTonalButton(
                        onClick = onEditAlbum,
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str(R.string.action_edit))
                    }
                }
            }
        }

        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AlbumArtImage(
                    localPath = artworkPath,
                    contentDescription = album.title,
                    shape = RoundedCornerShape(32.dp),
                    iconSize = 64.dp,
                    modifier = Modifier
                        .size(230.dp)
                        .shadow(14.dp, RoundedCornerShape(32.dp))
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = album.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = cs.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    onClick = { onOpenArtist(album.artistKey) },
                    shape = CircleShape,
                    color = cs.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = displayArtistName(album.artist),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSecondaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val tracksLabel = pluralStr(R.plurals.track_count, album.trackCount, album.trackCount)
                val metaParts = buildList {
                    if (album.year > 0) add(album.year.toString())
                    add(tracksLabel)
                    add(formatDurationMs(album.totalDurationMs))
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayAlbum(0, false) },
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str(R.string.action_play), fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = {
                            if (album.tracks.isNotEmpty()) {
                                onPlayAlbum(album.tracks.indices.random(), true)
                            }
                        },
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str(R.string.action_shuffle), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Every track in the album uses the exact same unified album artworkPath
        itemsIndexed(album.tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                artworkPath = artworkPath,
                isCurrent = playbackState.currentTrack?.id == track.id,
                isPlaying = playbackState.isPlaying,
                trackNumberPrefix = if (track.trackNumber > 0) track.trackNumber else index + 1,
                onClick = { onPlayAlbum(index, false) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onOpenArtist = { onOpenArtist(track.artistKey) },
                onEditTrack = { onEditTrack(track) }
            )
        }
    }
}
