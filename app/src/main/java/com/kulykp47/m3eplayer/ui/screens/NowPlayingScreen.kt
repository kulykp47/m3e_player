package com.kulykp47.m3eplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kulykp47.m3eplayer.data.local.MetadataNormalizer
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.LyricsStatus
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.RepeatMode
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.ui.components.AlbumArtImage
import com.kulykp47.m3eplayer.ui.components.ExpressiveWavyScrubber
import com.kulykp47.m3eplayer.ui.components.MorphingPlayPauseButton
import com.kulykp47.m3eplayer.ui.components.QueueBottomSheet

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
    onCycleRepeat: () -> Unit,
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
                            contentDescription = "Свернуть"
                        )
                    }

                    // Expressive mode toggle pill: Плеер / Текст
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ModePillTab(
                                text = "Плеер",
                                selected = !showLyricsMode,
                                onClick = { showLyricsMode = false }
                            )
                            ModePillTab(
                                text = "Текст",
                                selected = showLyricsMode,
                                onClick = { showLyricsMode = true }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showQueueSheet = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Очередь"
                            )
                        }
                        Box {
                            IconButton(onClick = { overflowExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Ещё"
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Редактировать трек и обложку") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onEditTrack()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Обновить обложку из сети") },
                                    leadingIcon = { Icon(Icons.Rounded.ImageSearch, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onRefreshArtwork()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Обновить текст песни") },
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
                                            text = track.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track.artist,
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
                                            contentDescription = if (playbackState.isPlaying) "Пауза" else "Воспроизвести"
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
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.height(10.dp))

                            // Hero Artwork with spring breathing scale
                            val artScale by animateFloatAsState(
                                targetValue = if (playbackState.isPlaying) 1.0f else 0.92f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                ),
                                label = "hero_art_scale"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .aspectRatio(1f)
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

                            Spacer(modifier = Modifier.height(26.dp))

                            // Track title + clickable artist + album pill
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = track.artist,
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

                            Spacer(modifier = Modifier.height(18.dp))

                            // Expressive Wavy Scrubber
                            ExpressiveWavyScrubber(
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                isPlaying = playbackState.isPlaying,
                                onSeek = onSeekTo
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            // Expressive Transport Controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = onToggleShuffle) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Перемешать",
                                        tint = if (playbackState.shuffleEnabled) cs.primary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                FilledTonalIconButton(
                                    onClick = onSkipPrevious,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer
                                    ),
                                    modifier = Modifier.size(58.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Предыдущий",
                                        modifier = Modifier.size(30.dp)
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
                                    modifier = Modifier.size(58.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Следующий",
                                        modifier = Modifier.size(30.dp)
                                    )
                                }

                                IconButton(onClick = onCycleRepeat) {
                                    val repeatIcon = if (playbackState.repeatMode == RepeatMode.ONE) {
                                        Icons.Rounded.RepeatOne
                                    } else {
                                        Icons.Rounded.Repeat
                                    }
                                    val repeatTint = if (playbackState.repeatMode != RepeatMode.OFF) {
                                        cs.primary
                                    } else {
                                        cs.onSurfaceVariant
                                    }
                                    Icon(
                                        imageVector = repeatIcon,
                                        contentDescription = "Повтор",
                                        tint = repeatTint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            // Live Synchronized Lyrics Preview Card
                            LiveLyricsPreviewCard(
                                lyrics = lyrics,
                                positionMs = playbackState.positionMs,
                                onOpenFullLyrics = { showLyricsMode = true }
                            )

                            Spacer(modifier = Modifier.height(24.dp))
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
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) cs.primary else Color.Transparent,
        contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun LiveLyricsPreviewCard(
    lyrics: LyricsData?,
    positionMs: Long,
    onOpenFullLyrics: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val activeIdx = remember(lyrics?.syncedLines, positionMs) {
        lyrics?.syncedLines?.let { MetadataNormalizer.findActiveLyricIndex(it, positionMs) } ?: -1
    }

    Surface(
        onClick = onOpenFullLyrics,
        shape = RoundedCornerShape(28.dp),
        color = cs.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (lyrics?.isSynced == true) "Синхронизированный текст" else "Текст песни",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = cs.primary.copy(alpha = 0.75f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                lyrics == null || lyrics.status == LyricsStatus.LOADING -> {
                    Text(
                        text = "Ищем текст песни...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )
                }
                lyrics.isSynced -> {
                    val currentLine = lyrics.syncedLines.getOrNull(activeIdx.coerceAtLeast(0))?.text.orEmpty()
                    val nextLine = lyrics.syncedLines.getOrNull(activeIdx + 1)?.text
                    Text(
                        text = currentLine,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!nextLine.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = nextLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                !lyrics.plainLyrics.isNullOrBlank() -> {
                    val preview = remember(lyrics.plainLyrics) {
                        lyrics.plainLyrics.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .take(2)
                            .joinToString("\n")
                    }
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    Text(
                        text = "Текст не найден • нажмите, чтобы повторить поиск",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}
