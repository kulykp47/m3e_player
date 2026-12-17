package com.kulykp47.m3eplayer.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.kulykp47.m3eplayer.data.model.PlaybackState
import com.kulykp47.m3eplayer.data.model.RepeatMode
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.repository.ResolvedArtwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * App-wide playback controller bridging UI actions with [PlaybackService] via Media3 [MediaController].
 * Maintains live queue, repeat/shuffle modes, notification artwork metadata, and a 100ms position ticker
 * for razor-sharp synchronized lyrics highlighting.
 */
class PlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var connectJob: Job? = null
    private var dismissJob: Job? = null
    private var positionTickerJob: Job? = null

    private val trackQueue = mutableListOf<Track>()
    private val trackMapById = HashMap<Long, Track>()
    private var latestArtworkMap: Map<String, ResolvedArtwork> = emptyMap()

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromPlayer()
            if (isPlaying) startPositionTicker() else stopPositionTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncStateFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncStateFromPlayer()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            syncStateFromPlayer()
        }
    }

    fun connect() {
        if (controller != null || connectJob?.isActive == true) return
        connectJob = scope.launch {
            dismissJob?.join()
            if (controller != null) return@launch
            runCatching {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val mediaController = MediaController.Builder(context, token).buildAsync().await()
                controller = mediaController
                mediaController.addListener(playerListener)
                syncStateFromPlayer()
                if (mediaController.isPlaying) {
                    startPositionTicker()
                }
            }
        }
    }

    private var lastAppliedNotificationArtPath: String? = null

    fun syncTracksFromLibrary(updatedTracks: List<Track>) {
        if (trackQueue.isEmpty() || updatedTracks.isEmpty()) return
        val byUri = updatedTracks.associateBy { it.contentUri }
        var changed = false
        for (i in trackQueue.indices) {
            val replacement = byUri[trackQueue[i].contentUri]
            if (replacement != null && replacement != trackQueue[i]) {
                trackQueue[i] = replacement
                trackMapById[replacement.id] = replacement
                changed = true
            }
        }
        if (changed) {
            lastAppliedNotificationArtPath = null
            syncStateFromPlayer()
            refreshCurrentNotificationMetadata()
        }
    }

    fun updateArtworkSnapshot(artworkMap: Map<String, ResolvedArtwork>) {
        latestArtworkMap = artworkMap
        refreshCurrentNotificationMetadata()
    }

    private fun refreshCurrentNotificationMetadata() {
        val current = _playbackState.value.currentTrack ?: return
        val artPath = latestArtworkMap[current.artworkKey]?.localPath
        val c = controller ?: return
        val currentIndex = c.currentMediaItemIndex
        if (currentIndex in 0 until c.mediaItemCount) {
            val currentItem = c.getMediaItemAt(currentIndex)
            val meta = currentItem.mediaMetadata
            val titleChanged = meta.title?.toString() != current.title ||
                meta.artist?.toString() != current.artist ||
                meta.albumTitle?.toString() != current.album
            val artChanged = artPath != null && artPath != lastAppliedNotificationArtPath

            if (currentItem.mediaId == current.id.toString() && (titleChanged || artChanged)) {
                scope.launch {
                    val bytes = artPath?.let { loadNotificationArtworkBytes(it) }
                    val idx = c.currentMediaItemIndex
                    if (idx in 0 until c.mediaItemCount && c.getMediaItemAt(idx).mediaId == current.id.toString()) {
                        val updated = buildMediaItem(current, bytes)
                        c.replaceMediaItem(idx, updated)
                        lastAppliedNotificationArtPath = artPath
                    }
                }
            }
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, tracks.lastIndex)

        scope.launch {
            val c = ensureConnected() ?: return@launch
            trackQueue.clear()
            trackQueue.addAll(tracks)
            trackMapById.clear()
            tracks.forEach { trackMapById[it.id] = it }

            val activeTrack = tracks[safeStart]
            val activeArtBytes = latestArtworkMap[activeTrack.artworkKey]?.localPath
                ?.let { loadNotificationArtworkBytes(it) }

            val mediaItems = tracks.mapIndexed { idx, track ->
                buildMediaItem(track, if (idx == safeStart) activeArtBytes else null)
            }

            c.shuffleModeEnabled = shuffle
            c.setMediaItems(mediaItems, safeStart, 0L)
            c.prepare()
            c.play()
            syncStateFromPlayer()
            startPositionTicker()
        }
    }

    fun playNext(track: Track) {
        scope.launch {
            val c = ensureConnected() ?: return@launch
            if (trackQueue.isEmpty() || c.mediaItemCount == 0) {
                playTracks(listOf(track), 0)
                return@launch
            }
            val insertIndex = (c.currentMediaItemIndex + 1).coerceIn(0, trackQueue.size)
            trackQueue.add(insertIndex, track)
            trackMapById[track.id] = track
            val artBytes = latestArtworkMap[track.artworkKey]?.localPath
                ?.let { loadNotificationArtworkBytes(it) }
            c.addMediaItem(insertIndex, buildMediaItem(track, artBytes))
            syncStateFromPlayer()
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val c = ensureConnected() ?: return@launch
            if (trackQueue.isEmpty() || c.mediaItemCount == 0) {
                playTracks(listOf(track), 0)
                return@launch
            }
            trackQueue.add(track)
            trackMapById[track.id] = track
            c.addMediaItem(buildMediaItem(track, null))
            syncStateFromPlayer()
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index !in trackQueue.indices || index !in 0 until c.mediaItemCount) return
        trackQueue.removeAt(index)
        c.removeMediaItem(index)
        if (trackQueue.isEmpty()) {
            dismissPlayback()
        } else {
            syncStateFromPlayer()
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekToDefaultPosition(index)
        c.play()
        syncStateFromPlayer()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED && c.mediaItemCount > 0) {
                c.seekTo(0, 0L)
            }
            c.play()
        }
        syncStateFromPlayer()
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        c.seekTo(clamped)
        _playbackState.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
            c.play()
        } else if (c.mediaItemCount > 0) {
            c.seekTo(0, 0L)
            c.play()
        }
        syncStateFromPlayer()
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > 3_000L) {
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
            c.play()
        } else {
            c.seekTo(0L)
        }
        syncStateFromPlayer()
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        syncStateFromPlayer()
    }

    fun toggleRepeatOne() {
        val c = controller ?: return
        c.repeatMode = if (c.repeatMode == Player.REPEAT_MODE_ONE) {
            Player.REPEAT_MODE_OFF
        } else {
            Player.REPEAT_MODE_ONE
        }
        syncStateFromPlayer()
    }

    /**
     * Stops playback completely, clears the active track/album/queue, removes the system
     * status bar / notification media player, and stops [PlaybackService].
     */
    fun dismissPlayback() {
        connectJob?.cancel()
        connectJob = null
        stopPositionTicker()
        trackQueue.clear()
        trackMapById.clear()
        lastAppliedNotificationArtPath = null
        _playbackState.value = PlaybackState()

        val activeController = controller
        controller = null

        dismissJob?.cancel()
        dismissJob = scope.launch {
            if (activeController != null) {
                runCatching {
                    activeController.removeListener(playerListener)
                    activeController.playWhenReady = false
                    activeController.stop()
                    activeController.clearMediaItems()
                    activeController.sendCustomCommand(
                        PlaybackService.DISMISS_COMMAND,
                        Bundle.EMPTY
                    ).await()
                }
                runCatching { activeController.release() }
            }
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
        }
    }

    fun release() {
        stopPositionTicker()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
    }

    private suspend fun ensureConnected(): MediaController? {
        dismissJob?.join()
        controller?.let { return it }
        connect()
        connectJob?.join()
        return controller
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null && c.isPlaying) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration.takeIf { it > 0L }
                        ?: _playbackState.value.currentTrack?.durationMs
                        ?: 0L
                    _playbackState.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur
                        )
                    }
                }
                delay(100L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun syncStateFromPlayer() {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        val activeMediaId = c.currentMediaItem?.mediaId?.toLongOrNull()
        val currentTrack = when {
            index in trackQueue.indices && (activeMediaId == null || trackQueue[index].id == activeMediaId) ->
                trackQueue[index]
            activeMediaId != null -> trackMapById[activeMediaId]
            else -> null
        }

        val duration = c.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        val repeat = if (c.repeatMode == Player.REPEAT_MODE_ONE) {
            RepeatMode.ONE
        } else {
            RepeatMode.OFF
        }

        _playbackState.value = PlaybackState(
            currentTrack = currentTrack,
            queue = trackQueue.toList(),
            currentIndex = index,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = repeat,
            isBuffering = c.playbackState == Player.STATE_BUFFERING
        )

        // Ensure notification artwork is populated for newly transitioned track
        if (currentTrack != null) {
            val artPath = latestArtworkMap[currentTrack.artworkKey]?.localPath
            if (artPath != null && c.currentMediaItem?.mediaMetadata?.artworkData == null) {
                updateArtworkSnapshot(latestArtworkMap)
            }
        }
    }

    private fun buildMediaItem(track: Track, artworkBytes: ByteArray?): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumArtist(track.albumArtist)

        if (track.hasRealAlbum) {
            metaBuilder.setAlbumTitle(track.album)
        }

        if (artworkBytes != null) {
            metaBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    private suspend fun loadNotificationArtworkBytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            if (!file.exists()) return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxDim = maxOf(opts.outWidth, opts.outHeight)
            val sample = if (maxDim > 512) (maxDim / 512).coerceAtLeast(1) else 1
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(path, decodeOpts) ?: return@runCatching null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            bmp.recycle()
            out.toByteArray()
        }.getOrNull()
    }
}
