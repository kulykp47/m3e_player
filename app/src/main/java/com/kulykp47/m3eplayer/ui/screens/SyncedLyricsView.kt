package com.kulykp47.m3eplayer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.local.MetadataNormalizer
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.LyricsStatus
import com.kulykp47.m3eplayer.ui.i18n.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-height synchronized lyrics view supporting LRC time-synced karaoke scrolling,
 * tap-to-seek on any lyric line, manual scroll pause with jump-back pill, and plain lyrics fallback.
 */
@Composable
fun SyncedLyricsView(
    lyrics: LyricsData?,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onRefreshLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    when {
        lyrics == null || lyrics.status == LyricsStatus.LOADING -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = str(R.string.lyrics_loading),
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        lyrics.isSynced -> {
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val activeIndex = remember(lyrics.syncedLines, positionMs) {
                MetadataNormalizer.findActiveLyricIndex(lyrics.syncedLines, positionMs)
            }
            var hasCompletedInitialSync by remember(lyrics.trackId) { mutableStateOf(false) }
            var autoScrollPaused by remember(lyrics.trackId) { mutableStateOf(false) }
            var isProgrammaticScroll by remember(lyrics.trackId) { mutableStateOf(false) }

            // Strictly true when any part of the currently playing lyric line is visible in the viewport.
            // Anchor button is shown ONLY when this becomes false (active line is completely off-screen).
            val isActiveLineVisible by remember(activeIndex) {
                derivedStateOf {
                    if (activeIndex < 0) return@derivedStateOf true
                    val layoutInfo = listState.layoutInfo
                    if (layoutInfo.visibleItemsInfo.isEmpty()) return@derivedStateOf true
                    val viewportStart = layoutInfo.viewportStartOffset
                    val viewportEnd = layoutInfo.viewportEndOffset
                    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIndex }
                        ?: return@derivedStateOf false
                    val itemStart = item.offset
                    val itemEnd = item.offset + item.size
                    itemEnd > viewportStart && itemStart < viewportEnd
                }
            }

            // Detect user-initiated scrolling vs programmatic auto-scroll
            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress && !isProgrammaticScroll) {
                    autoScrollPaused = true
                } else if (!listState.isScrollInProgress && autoScrollPaused) {
                    if (isActiveLineVisible) {
                        delay(1_200L)
                        autoScrollPaused = false
                    }
                }
            }

            // Initial sync on entering lyrics screen so active line starts centered without flashing anchor
            LaunchedEffect(lyrics.trackId, lyrics.syncedLines.size) {
                if (activeIndex >= 0) {
                    isProgrammaticScroll = true
                    try {
                        listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
                    } finally {
                        isProgrammaticScroll = false
                    }
                }
                hasCompletedInitialSync = true
            }

            // Follow active lyric line automatically while not manually scrolled away
            LaunchedEffect(activeIndex, autoScrollPaused) {
                if (hasCompletedInitialSync && activeIndex >= 0 && !autoScrollPaused && !listState.isScrollInProgress) {
                    isProgrammaticScroll = true
                    try {
                        listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                    } finally {
                        isProgrammaticScroll = false
                    }
                }
            }

            Box(modifier = modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Sync status header chip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = cs.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = str(R.string.lyrics_synced_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onPrimaryContainer
                                )
                            }
                        }

                        IconButton(onClick = onRefreshLyrics) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = str(R.string.cd_refresh_lyrics),
                                tint = cs.onSurfaceVariant
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 18.dp,
                            bottom = 140.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = lyrics.syncedLines,
                            key = { idx, line -> "${idx}_${line.timeMs}" }
                        ) { index, line ->
                            val isActive = index == activeIndex
                            val isPast = activeIndex >= 0 && index < activeIndex

                            val textColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> cs.primary
                                    isPast -> cs.onSurfaceVariant.copy(alpha = 0.42f)
                                    else -> cs.onSurface.copy(alpha = 0.72f)
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "lyric_color"
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.03f else 0.96f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                ),
                                label = "lyric_scale"
                            )
                            val bgColor by animateColorAsState(
                                targetValue = if (isActive) {
                                    cs.primaryContainer.copy(alpha = 0.36f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "lyric_bg"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(bgColor)
                                    .clickable {
                                        autoScrollPaused = false
                                        onSeekTo(line.timeMs)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = if (isActive) 24.sp else 20.sp,
                                        lineHeight = if (isActive) 31.sp else 27.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                    ),
                                    color = textColor,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                )
                            }
                        }
                    }
                }

                // Anchor pill appears ONLY when the currently playing line is completely off-screen
                AnimatedVisibility(
                    visible = hasCompletedInitialSync && activeIndex >= 0 && !isActiveLineVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            autoScrollPaused = false
                            scope.launch {
                                isProgrammaticScroll = true
                                try {
                                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                                } finally {
                                    isProgrammaticScroll = false
                                }
                            }
                        },
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(str(R.string.lyrics_jump_to_current))
                    }
                }
            }
        }

        !lyrics.plainLyrics.isNullOrBlank() -> {
            Column(modifier = modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = str(R.string.lyrics_plain_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSecondaryContainer
                            )
                        }
                    }

                    IconButton(onClick = onRefreshLyrics) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = str(R.string.cd_refresh_lyrics),
                            tint = cs.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = lyrics.plainLyrics,
                        style = MaterialTheme.typography.titleLarge.copy(
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = cs.onSurface.copy(alpha = 0.9f)
                    )
                    Spacer(modifier = Modifier.height(64.dp))
                }
            }
        }

        else -> {
            val badgeShape = MaterialShapes.SoftBurst.toShape()
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(badgeShape)
                            .background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = str(R.string.lyrics_not_found_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = str(R.string.lyrics_not_found_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    FilledTonalButton(
                        onClick = onRefreshLyrics,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(str(R.string.action_retry_search))
                    }
                }
            }
        }
    }
}
