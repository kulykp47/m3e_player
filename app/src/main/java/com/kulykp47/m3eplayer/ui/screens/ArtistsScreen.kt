package com.kulykp47.m3eplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.ui.components.ExpressiveArtistAvatar
import com.kulykp47.m3eplayer.ui.components.TrackRow
import com.kulykp47.m3eplayer.ui.i18n.displayArtistName
import com.kulykp47.m3eplayer.ui.i18n.pluralStr
import com.kulykp47.m3eplayer.ui.i18n.str

@Composable
fun ArtistsScreen(
    artists: List<Artist>,
    artistImages: Map<String, String>,
    artworkMap: Map<String, ResolvedArtwork>,
    bottomPadding: Dp,
    onArtistClick: (Artist) -> Unit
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
        item(span = { GridItemSpan(2) }, key = "artists_header") {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    text = str(R.string.artists_title),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface
                )
                Text(
                    text = pluralStr(R.plurals.artist_count, artists.size, artists.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        if (artists.isEmpty()) {
            item(span = { GridItemSpan(2) }, key = "artists_empty") {
                val shape = MaterialShapes.Sunny.toShape()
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
                            color = cs.tertiaryContainer,
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = cs.onTertiaryContainer,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = str(R.string.artists_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = str(R.string.artists_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(artists, key = { it.artistKey }) { artist ->
                val resolvedPortrait = artistImages[artist.artistKey]
                    ?: artist.representativeArtworkKey?.let { artworkMap[it]?.localPath }
                val artistDisplayName = displayArtistName(artist.name)

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = cs.surfaceContainerLow,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { onArtistClick(artist) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ExpressiveArtistAvatar(
                            artistName = artistDisplayName,
                            imagePath = resolvedPortrait,
                            seed = artist.artistKey,
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = artistDisplayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        val albumsLabel = if (artist.albumCount > 0) {
                            pluralStr(R.plurals.album_count, artist.albumCount, artist.albumCount)
                        } else null
                        val tracksLabel = pluralStr(R.plurals.track_count, artist.trackCount, artist.trackCount)
                        val subtitle = if (albumsLabel != null) "$albumsLabel • $tracksLabel" else tracksLabel
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artist: Artist,
    artistPortraitPath: String?,
    artworkMap: Map<String, ResolvedArtwork>,
    playbackState: PlaybackState,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onEditTrack: (Track) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val resolvedPortrait = artistPortraitPath
        ?: artist.representativeArtworkKey?.let { artworkMap[it]?.localPath }
    val artistDisplayName = displayArtistName(artist.name)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)
    ) {
        item(key = "top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    shape = CircleShape
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.cd_back))
                }
            }
        }

        item(key = "artist_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ExpressiveArtistAvatar(
                    artistName = artistDisplayName,
                    imagePath = resolvedPortrait,
                    seed = artist.artistKey,
                    modifier = Modifier.size(168.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = artistDisplayName,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = cs.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                val albumsLabel = if (artist.albumCount > 0) {
                    pluralStr(R.plurals.album_count, artist.albumCount, artist.albumCount)
                } else null
                val tracksLabel = pluralStr(R.plurals.track_count, artist.trackCount, artist.trackCount)
                val stats = listOfNotNull(albumsLabel, tracksLabel).joinToString(" • ")
                Text(
                    text = stats,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayTracks(artist.tracks, 0, false) },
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
                            if (artist.tracks.isNotEmpty()) {
                                onPlayTracks(artist.tracks, artist.tracks.indices.random(), true)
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
        }

        if (artist.albums.isNotEmpty()) {
            item(key = "artist_albums_section") {
                Column(modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) {
                    Text(
                        text = str(R.string.albums_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(artist.albums, key = { it.albumKey }) { album ->
                            AlbumGridCard(
                                album = album,
                                artworkPath = artworkMap[album.albumKey]?.localPath,
                                onClick = { onOpenAlbum(album) },
                                modifier = Modifier.width(164.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "artist_tracks_header") {
            Text(
                text = str(R.string.artist_all_tracks),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)
            )
        }

        itemsIndexed(artist.tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                artworkPath = artworkMap[track.artworkKey]?.localPath,
                isCurrent = playbackState.currentTrack?.id == track.id,
                isPlaying = playbackState.isPlaying,
                onClick = { onPlayTracks(artist.tracks, index, false) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onOpenAlbum = track.albumKey?.let { key ->
                    artist.albums.firstOrNull { it.albumKey == key }?.let { album ->
                        { onOpenAlbum(album) }
                    }
                },
                onEditTrack = { onEditTrack(track) }
            )
        }
    }
}
