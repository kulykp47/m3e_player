package com.kulykp47.m3eplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.RepeatMode
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.ui.components.AlbumArtImage
import com.kulykp47.m3eplayer.ui.components.ExpressiveWavyScrubber
import com.kulykp47.m3eplayer.ui.components.MorphingPlayPauseButton
import com.kulykp47.m3eplayer.ui.components.QueueBottomSheet
import com.kulykp47.m3eplayer.ui.i18n.displayArtistName
import com.kulykp47.m3eplayer.ui.i18n.displayTrackTitle
import com.kulykp47.m3eplayer.ui.i18n.str

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackState,
    artworkMap: Map<String, ResolvedArtwork>,
    lyrics: LyricsData?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onRefreshArtwork: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val cs = MaterialTheme.colorScheme
    val artworkPath = artworkMap[track.artworkKey]?.localPath
    val trackTitle = displayTrackTitle(track.title)
    val trackArtist = displayArtistName(track.artist)

    var showLyricsMode by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }

    val backdropGradient = Brush.verticalGradient(
        colors = listOf(
            cs.primaryContainer.copy(alpha = 0.55f),
            cs.surfaceContainerLow,
            cs.surface
        )
    )

    Surface(
        color = cs.surface,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropGradient)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar with Collapse, Mode Switcher (Player / Lyrics), Queue, More
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalIconButton(
                        onClick = onCollapse,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = cs.surfaceContainerHigh.copy(alpha = 0.8f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = str(R.string.cd_collapse)
                        )
                    }

                    // Expressive mode toggle pill: Player / Lyrics with snug concentric outer outline
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModePillTab(
                                text = str(R.string.now_playing_tab_player),
                                selected = !showLyricsMode,
                                onClick = { showLyricsMode = false }
                            )
                            ModePillTab(
                                text = str(R.string.now_playing_tab_lyrics),
                                selected = showLyricsMode,
                                onClick = { showLyricsMode = true }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showQueueSheet = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = str(R.string.cd_queue)
                            )
                        }
                        Box {
                            IconButton(onClick = { overflowExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = str(R.string.cd_more)
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(str(R.string.menu_edit_track_and_cover)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onEditTrack()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(str(R.string.menu_refresh_cover_online)) },
                                    leadingIcon = { Icon(Icons.Rounded.ImageSearch, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onRefreshArtwork()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(str(R.string.menu_refresh_lyrics)) },
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onRefreshLyrics()
                                    }
                                )
                            }
                        }
                    }
                }

                // Body switches cleanly between Expressive Player and Full Synced Lyrics
                AnimatedContent(
                    targetState = showLyricsMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "player_lyrics_mode"
                ) { lyricsMode ->
                    if (lyricsMode) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact track header strip in Lyrics mode
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerHigh.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArtImage(
                                        localPath = artworkPath,
                                        contentDescription = track.album,
                                        shape = RoundedCornerShape(14.dp),
                                        iconSize = 20.dp,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = trackTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = trackArtist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalIconButton(
                                        onClick = onTogglePlayPause,
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) {
                                                str(R.string.cd_pause)
                                            } else {
                                                str(R.string.cd_play)
                                            }
                                        )
                                    }
                                }
                            }

                            SyncedLyricsView(
                                lyrics = lyrics,
                                positionMs = playbackState.positionMs,
                                onSeekTo = onSeekTo,
                                onRefreshLyrics = onRefreshLyrics,
                                modifier = Modifier.weight(1f)
                            )

                            // Compact scrubber at bottom of lyrics mode
                            ExpressiveWavyScrubber(
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                isPlaying = playbackState.isPlaying,
                                onSeek = onSeekTo,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        // Fixed non-scrollable layout: artwork dynamically adapts to remaining height
                        // so controls and bottom Shuffle / Repeat buttons always fit completely unclipped.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val artScale by animateFloatAsState(
                                targetValue = if (playbackState.isPlaying) 1.0f else 0.92f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                ),
                                label = "hero_art_scale"
                            )

                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val artSize = minOf(maxWidth * 0.90f, maxHeight - 8.dp).coerceAtLeast(112.dp)
                                Box(
                                    modifier = Modifier
                                        .size(artSize)
                                        .scale(artScale)
                                        .shadow(
                                            elevation = if (playbackState.isPlaying) 18.dp else 6.dp,
                                            shape = RoundedCornerShape(34.dp),
                                            ambientColor = cs.primary,
                                            spotColor = cs.primary
                                        )
                                ) {
                                    AlbumArtImage(
                                        localPath = artworkPath,
                                        contentDescription = track.album,
                                        shape = RoundedCornerShape(34.dp),
                                        iconSize = 72.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Track title + clickable artist + album pill
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = trackTitle,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = trackArtist,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onCollapse()
                                            onOpenArtist(track.artistKey)
                                        }
                                        .padding(vertical = 2.dp)
                                )
                                if (track.hasRealAlbum && track.albumKey != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        onClick = {
                                            onCollapse()
                                            onOpenAlbum(track.albumKey)
                                        },
                                        shape = CircleShape,
                                        color = cs.secondaryContainer.copy(alpha = 0.72f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Album,
                                                contentDescription = null,
                                                tint = cs.onSecondaryContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = track.album,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = cs.onSecondaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Expressive Wavy Scrubber
                            ExpressiveWavyScrubber(
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                isPlaying = playbackState.isPlaying,
                                onSeek = onSeekTo
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Expressive Transport Controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
                            ) {
                                FilledTonalIconButton(
                                    onClick = onSkipPrevious,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer
                                    ),
                                    modifier = Modifier.size(62.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = str(R.string.cd_previous),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }

                                MorphingPlayPauseButton(
                                    isPlaying = playbackState.isPlaying,
                                    onClick = onTogglePlayPause,
                                    width = 96.dp,
                                    height = 76.dp
                                )

                                FilledTonalIconButton(
                                    onClick = onSkipNext,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer
                                    ),
                                    modifier = Modifier.size(62.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = str(R.string.cd_next),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Equal 50/50 bottom buttons: Shuffle & Repeat One (icon + label)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PlayerBottomActionButton(
                                    icon = Icons.Rounded.Shuffle,
                                    label = str(R.string.action_shuffle),
                                    active = playbackState.shuffleEnabled,
                                    onClick = onToggleShuffle,
                                    modifier = Modifier.weight(1f)
                                )
                                PlayerBottomActionButton(
                                    icon = Icons.Rounded.RepeatOne,
                                    label = str(R.string.action_repeat_one),
                                    active = playbackState.repeatMode == RepeatMode.ONE,
                                    onClick = onToggleRepeatOne,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            playbackState = playbackState,
            artworkMap = artworkMap,
            onDismiss = { showQueueSheet = false },
            onJumpTo = onJumpToQueueIndex,
            onRemove = onRemoveFromQueue
        )
    }
}

@Composable
private fun ModePillTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bgColor by animateColorAsState(
        targetValue = if (selected) cs.primary else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mode_pill_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) cs.onPrimary else cs.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mode_pill_content"
    )
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun PlayerBottomActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (active) 18.dp else 27.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bottom_action_corner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (active) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "bottom_action_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "bottom_action_fg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        border = if (active) BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.7f)) else null,
        modifier = modifier.height(54.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
