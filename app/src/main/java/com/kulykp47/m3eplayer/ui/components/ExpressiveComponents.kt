package com.kulykp47.m3eplayer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import com.kulykp47.m3eplayer.ui.i18n.displayArtistName
import com.kulykp47.m3eplayer.ui.i18n.displayTrackTitle
import com.kulykp47.m3eplayer.ui.i18n.str
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
fun rememberExpressiveArtistShape(seed: String): Shape {
    val index = abs(seed.hashCode()) % 6
    val polygon = when (index) {
        0 -> MaterialShapes.Cookie9Sided
        1 -> MaterialShapes.SoftBurst
        2 -> MaterialShapes.Clover4Leaf
        3 -> MaterialShapes.Sunny
        4 -> MaterialShapes.Cookie12Sided
        else -> MaterialShapes.Flower
    }
    return polygon.toShape()
}

/**
 * Displays resolved album/track artwork from [localPath] with crossfade, or a curated
 * Material 3 Expressive placeholder when no cover is found.
 */
@Composable
fun AlbumArtImage(
    localPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    iconSize: Dp = 28.dp
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val fallbackShape = MaterialShapes.Cookie9Sided.toShape()

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        cs.primaryContainer,
                        cs.tertiaryContainer.copy(alpha = 0.85f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Expressive fallback emblem underneath (visible immediately and when no cover exists)
        Box(
            modifier = Modifier
                .size(iconSize * 1.65f)
                .clip(fallbackShape)
                .background(cs.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = cs.onPrimaryContainer.copy(alpha = 0.78f),
                modifier = Modifier.size(iconSize)
            )
        }

        if (!localPath.isNullOrBlank()) {
            val file = remember(localPath) { File(localPath) }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(file)
                    .crossfade(280)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Artist avatar clipped in a Material 3 Expressive organic polygon shape.
 */
@Composable
fun ExpressiveArtistAvatar(
    artistName: String,
    imagePath: String?,
    modifier: Modifier = Modifier,
    seed: String = artistName
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val shape = rememberExpressiveArtistShape(seed)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        cs.secondaryContainer,
                        cs.primaryContainer
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val initials = remember(artistName) {
            artistName.split(' ')
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "?" }
        }
        Text(
            text = initials,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = cs.onPrimaryContainer
        )

        if (!imagePath.isNullOrBlank()) {
            val file = remember(imagePath) { File(imagePath) }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(file)
                    .crossfade(300)
                    .build(),
                contentDescription = artistName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Material 3 Expressive wavy audio scrubber:
 * - Animated sinusoidal wave along the played track while [isPlaying] is true.
 * - Smoothly flattens into a straight pill line when paused or while dragging.
 * - Supports both direct tap and smooth horizontal drag scrubbing.
 */
@Composable
fun ExpressiveWavyScrubber(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    thumbColor: Color = MaterialTheme.colorScheme.primary
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val playbackFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayedFraction = if (isDragging) dragFraction else playbackFraction

    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (isPlaying && !isDragging) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "wave_amp"
    )
    val thumbHeightScale by animateFloatAsState(
        targetValue = if (isDragging) 1.25f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "thumb_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase_val"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeek((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeek((dragFraction * safeDuration).toLong())
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 8.dp.toPx()
                val usableWidth = (size.width - padX * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val strokeWidth = 4.2.dp.toPx()
                val thumbX = padX + usableWidth * displayedFraction
                val gapAroundThumb = 8.dp.toPx()

                // 1. Inactive remaining track
                val inactiveStart = (thumbX + gapAroundThumb).coerceAtMost(size.width - padX)
                if (inactiveStart < size.width - padX) {
                    drawLine(
                        color = inactiveColor,
                        start = Offset(inactiveStart, centerY),
                        end = Offset(size.width - padX, centerY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                }

                // 2. Active wavy track
                val activeEnd = (thumbX - gapAroundThumb).coerceAtLeast(padX)
                if (activeEnd > padX) {
                    val amplitude = 3.8.dp.toPx() * waveAmplitudeFactor
                    val wavelength = 28.dp.toPx()
                    val path = Path()
                    val step = 3f
                    var x = padX
                    var first = true
                    while (x <= activeEnd) {
                        val relX = x - padX
                        // Taper wave gently near start and thumb
                        val edgeTaper = minOf(
                            1f,
                            (relX / 16.dp.toPx()).coerceIn(0f, 1f),
                            ((activeEnd - x) / 16.dp.toPx()).coerceIn(0f, 1f)
                        )
                        val y = centerY + sin((relX / wavelength) * (2.0 * PI).toFloat() - wavePhase) *
                            amplitude * edgeTaper
                        if (first) {
                            path.moveTo(x, y)
                            first = false
                        } else {
                            path.lineTo(x, y)
                        }
                        x += step
                    }
                    path.lineTo(activeEnd, centerY)
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // 3. Expressive vertical pill thumb
                val thumbW = 5.5.dp.toPx()
                val thumbH = 22.dp.toPx() * thumbHeightScale
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val previewMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
            Text(
                text = formatDurationMs(previewMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Hero Play/Pause button that morphs its silhouette between a circle (paused)
 * and an expressive rounded squircle/pill (playing) with spring physics.
 */
@Composable
fun MorphingPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 88.dp,
    height: Dp = 74.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying) 22.dp else height / 2,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "play_morph_corner"
    )
    val animatedWidth by animateDpAsState(
        targetValue = if (isPlaying) width else height,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "play_morph_width"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        modifier = modifier.size(width = animatedWidth, height = height)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) str(R.string.cd_pause) else str(R.string.cd_play),
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
fun PlayingBarsIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b3"
    )

    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.35f, 0.55f, 0.35f)
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp * frac)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    artworkPath: String?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onOpenAlbum: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onEditTrack: (() -> Unit)? = null,
    trackNumberPrefix: Int? = null,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val trackTitle = displayTrackTitle(track.title)
    val trackArtist = displayArtistName(track.artist)
    val containerColor = if (isCurrent) {
        cs.primaryContainer.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumberPrefix != null && trackNumberPrefix > 0) {
                Box(
                    modifier = Modifier.width(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent) {
                        PlayingBarsIndicator(isPlaying = isPlaying)
                    } else {
                        Text(
                            text = trackNumberPrefix.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(contentAlignment = Alignment.Center) {
                AlbumArtImage(
                    localPath = artworkPath,
                    contentDescription = track.album,
                    shape = RoundedCornerShape(14.dp),
                    iconSize = 22.dp,
                    modifier = Modifier.size(52.dp)
                )
                if (isCurrent && trackNumberPrefix == null) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.scrim.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingBarsIndicator(
                            isPlaying = isPlaying,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrent) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = if (track.hasRealAlbum) {
                    "$trackArtist • ${track.album}"
                } else {
                    trackArtist
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = str(R.string.cd_actions),
                        tint = cs.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text(str(R.string.menu_play_next)) },
                        leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(str(R.string.menu_add_to_queue)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    if (onOpenAlbum != null && track.hasRealAlbum) {
                        DropdownMenuItem(
                            text = { Text(str(R.string.menu_go_to_album)) },
                            leadingIcon = { Icon(Icons.Rounded.Album, null) },
                            onClick = {
                                menuExpanded = false
                                onOpenAlbum()
                            }
                        )
                    }
                    if (onOpenArtist != null) {
                        DropdownMenuItem(
                            text = { Text(str(R.string.menu_go_to_artist)) },
                            leadingIcon = { Icon(Icons.Rounded.Person, null) },
                            onClick = {
                                menuExpanded = false
                                onOpenArtist()
                            }
                        )
                    }
                    if (onEditTrack != null) {
                        DropdownMenuItem(
                            text = { Text(str(R.string.menu_edit_track_and_cover)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                menuExpanded = false
                                onEditTrack()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackState,
    artworkPath: String?,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val trackTitle = displayTrackTitle(track.title)
    val trackArtist = displayArtistName(track.artist)

    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val buttonCorner by animateDpAsState(
        targetValue = if (playbackState.isPlaying) 14.dp else 22.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "mini_play_corner"
    )

    val dismissThresholdPx = with(density) { 46.dp.toPx() }
    val minFlingOffsetPx = with(density) { 14.dp.toPx() }
    val flingVelocityThresholdPx = with(density) { 520.dp.toPx() }
    val dismissExitPx = with(density) { 112.dp.toPx() }

    val offsetY = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        isDismissing = false
        offsetY.snapTo(0f)
    }

    val dragFraction = (offsetY.value / dismissThresholdPx).coerceIn(0f, 1.5f)
    val dragAlpha = (1f - dragFraction * 0.65f).coerceIn(0f, 1f)
    val dragScale = (1f - dragFraction * 0.035f).coerceIn(0.94f, 1f)

    // Gesture listener sits on a non-translated outer Box so pointer positions and fling velocity
    // remain accurate without feedback from translationY.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(track.id) {
                val velocityTracker = VelocityTracker()
                var cumulativeDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        cumulativeDragY = offsetY.value
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (isDismissing) return@detectVerticalDragGestures
                        if (dragAmount > 0f || offsetY.value > 0f) {
                            change.consume()
                            cumulativeDragY = (cumulativeDragY + dragAmount).coerceAtLeast(0f)
                            velocityTracker.addPosition(change.uptimeMillis, Offset(0f, cumulativeDragY))
                            val target = cumulativeDragY
                            scope.launch { offsetY.snapTo(target) }
                        }
                    },
                    onDragCancel = {
                        if (!isDismissing) {
                            scope.launch {
                                offsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    },
                    onDragEnd = {
                        if (isDismissing) return@detectVerticalDragGestures
                        val velocityY = velocityTracker.calculateVelocity().y
                        val shouldDismiss = offsetY.value >= dismissThresholdPx ||
                            (velocityY >= flingVelocityThresholdPx && offsetY.value >= minFlingOffsetPx)
                        if (shouldDismiss) {
                            isDismissing = true
                            scope.launch {
                                offsetY.animateTo(
                                    targetValue = dismissExitPx,
                                    animationSpec = tween(durationMillis = 130)
                                )
                                onDismiss()
                            }
                        } else {
                            scope.launch {
                                offsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                )
            }
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cs.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .graphicsLayer {
                    translationY = offsetY.value
                    alpha = dragAlpha
                    scaleX = dragScale
                    scaleY = dragScale
                }
                .clip(RoundedCornerShape(26.dp))
                .clickable(onClick = onExpand)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArtImage(
                        localPath = artworkPath,
                        contentDescription = track.album,
                        shape = RoundedCornerShape(16.dp),
                        iconSize = 20.dp,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = trackArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        onClick = onTogglePlayPause,
                        shape = RoundedCornerShape(buttonCorner),
                        color = cs.primaryContainer,
                        contentColor = cs.onPrimaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) {
                                    str(R.string.cd_pause)
                                } else {
                                    str(R.string.cd_play)
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    IconButton(onClick = onSkipNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = str(R.string.cd_next_track),
                            tint = cs.onSurface
                        )
                    }
                }

                // Slim expressive progress ribbon along the bottom of the mini player
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(cs.primary)
                    )
                }
            }
        }
    }
}

@Composable
fun QueueBottomSheet(
    playbackState: PlaybackState,
    artworkMap: Map<String, ResolvedArtwork>,
    onDismiss: () -> Unit,
    onJumpTo: (Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = cs.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = str(R.string.queue_title_count, playbackState.queue.size),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(420.dp)
            ) {
                itemsIndexed(playbackState.queue, key = { index, t -> "${t.id}_$index" }) { index, track ->
                    val isCurrent = index == playbackState.currentIndex
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isCurrent) cs.primaryContainer.copy(alpha = 0.6f) else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onJumpTo(index) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtImage(
                                localPath = artworkMap[track.artworkKey]?.localPath,
                                contentDescription = track.album,
                                shape = RoundedCornerShape(12.dp),
                                iconSize = 18.dp,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTrackTitle(track.title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) cs.primary else cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = displayArtistName(track.artist),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent) {
                                PlayingBarsIndicator(isPlaying = playbackState.isPlaying)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            IconButton(onClick = { onRemove(index) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = str(R.string.cd_remove_from_queue),
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
