package com.kulykp47.m3eplayer.data.repository

import android.content.Context
import android.net.Uri
import com.kulykp47.m3eplayer.data.db.AppDatabase
import com.kulykp47.m3eplayer.data.db.ArtistImageCacheEntity
import com.kulykp47.m3eplayer.data.db.ArtworkCacheEntity
import com.kulykp47.m3eplayer.data.db.LyricsCacheEntity
import com.kulykp47.m3eplayer.data.local.LocalMusicScanner
import com.kulykp47.m3eplayer.data.local.MetadataNormalizer
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.LyricsStatus
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.remote.MetadataApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class ResolvedArtwork(
    val artworkKey: String,
    val localPath: String?,
    val seedColorArgb: Int?,
    val source: String
)

/**
 * Coordinates local audio library scanning, Album/Artist collections,
 * unified album artwork resolution (single cover per albumKey across all tracks in the album),
 * artist portrait fetching, and synchronized lyrics retrieval + caching.
 */
class MusicRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val scanner: LocalMusicScanner,
    private val apiClient: MetadataApiClient,
    private val extractSeedColor: (File) -> Int?
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val artworkDir: File = File(context.filesDir, "artwork_cache").apply { mkdirs() }
    private val artistImgDir: File = File(context.filesDir, "artist_cache").apply { mkdirs() }

    private val artworkMutexes = ConcurrentHashMap<String, Mutex>()
    private val artistMutexes = ConcurrentHashMap<String, Mutex>()
    private val lyricsMutexes = ConcurrentHashMap<String, Mutex>()
    private val prefetchSemaphore = Semaphore(3)
    private var prefetchJob: Job? = null

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    private val _artists = MutableStateFlow<List<Artist>>(emptyList())
    val artists: StateFlow<List<Artist>> = _artists.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /**
     * Live map of `artworkKey -> ResolvedArtwork`.
     * Because all tracks in an album share the exact same `artworkKey = albumKey`,
     * updating an album's cover updates every track in that album atomically.
     */
    val artworkMapFlow: Flow<Map<String, ResolvedArtwork>> =
        database.artworkCacheDao().observeAll().map { entities ->
            entities.associate { entity ->
                val validPath = entity.localPath?.takeIf { File(it).exists() }
                entity.artworkKey to ResolvedArtwork(
                    artworkKey = entity.artworkKey,
                    localPath = validPath,
                    seedColorArgb = if (validPath != null) entity.seedColorArgb else null,
                    source = entity.source
                )
            }
        }

    val artistImagesFlow: Flow<Map<String, String>> =
        database.artistImageCacheDao().observeAll().map { entities ->
            entities.mapNotNull { entity ->
                val path = entity.localPath?.takeIf { File(it).exists() } ?: return@mapNotNull null
                entity.artistKey to path
            }.toMap()
        }

    val resolvedArtworkCountFlow: Flow<Int> = database.artworkCacheDao().observeResolvedCount()
    val resolvedLyricsCountFlow: Flow<Int> = database.lyricsCacheDao().observeResolvedCount()

    suspend fun refreshLibrary(autoFetchMetadata: Boolean) {
        _isScanning.value = true
        try {
            val imported = database.importedTrackDao().getAll()
            val collections = scanner.scanLibrary(imported)
            _tracks.value = collections.tracks
            _albums.value = collections.albums
            _artists.value = collections.artists

            if (autoFetchMetadata) {
                startBackgroundPrefetch(collections.albums, collections.tracks, collections.artists)
            }
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importAudioUris(uris: List<Uri>, autoFetchMetadata: Boolean): Int {
        var added = 0
        for (uri in uris) {
            val metadata = scanner.readImportedAudioMetadata(uri)
            if (metadata != null) {
                database.importedTrackDao().upsert(metadata)
                added++
            }
        }
        if (added > 0) {
            refreshLibrary(autoFetchMetadata)
        }
        return added
    }

    /**
     * Ensures artwork is resolved for [track].
     * If [track] belongs to an album, this ALWAYS resolves and caches ONE unified album cover
     * under `track.albumKey` so every track in the album shares the exact same artwork.
     */
    suspend fun ensureArtworkForTrack(
        track: Track,
        allowNetwork: Boolean = true,
        forceOnline: Boolean = false
    ): ResolvedArtwork? {
        val album = track.albumKey?.let { key -> _albums.value.firstOrNull { it.albumKey == key } }
        return if (album != null) {
            ensureArtworkForAlbum(album, allowNetwork = allowNetwork, forceOnline = forceOnline)
        } else {
            resolveStandaloneTrackArtwork(track, allowNetwork = allowNetwork, forceOnline = forceOnline)
        }
    }

    /**
     * Resolves and caches a single unified cover image for all tracks in [album].
     */
    suspend fun ensureArtworkForAlbum(
        album: Album,
        allowNetwork: Boolean = true,
        forceOnline: Boolean = false
    ): ResolvedArtwork? = withContext(Dispatchers.IO) {
        val key = album.albumKey
        val mutex = artworkMutexes.computeIfAbsent(key) { Mutex() }

        mutex.withLock {
            if (!forceOnline) {
                getFreshCachedArtwork(key)?.let { return@withContext it }
            }

            val targetFile = File(artworkDir, "${sha256Hex(key)}.jpg")

            // Inspect embedded covers across tracks in the album (up to first 4 tracks)
            val embeddedSamples = if (!forceOnline) {
                album.tracks.take(4).mapNotNull { t ->
                    scanner.extractEmbeddedArtwork(t.contentUri)?.let { bytes ->
                        bytes to sha256Bytes(bytes)
                    }
                }
            } else {
                emptyList()
            }

            val distinctEmbeddedHashes = embeddedSamples.map { it.second }.distinct()

            // Case 1: Consistent embedded artwork exists for this album -> unify under albumKey
            if (!forceOnline && embeddedSamples.isNotEmpty() && distinctEmbeddedHashes.size == 1) {
                val bytes = embeddedSamples.first().first
                if (writeBytesAtomically(targetFile, bytes)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED")
                }
            }

            // Case 2: No embedded art, conflicting single covers across album tracks, or forced online refresh ->
            // fetch ONE canonical album cover online and apply it to the entire album!
            if (allowNetwork) {
                val remote = apiClient.fetchAlbumArtwork(
                    albumTitle = album.title,
                    albumArtist = album.artist,
                    fallbackTrackTitle = album.tracks.firstOrNull()?.title
                )
                if (remote != null && apiClient.downloadImageToFile(remote.imageUrl, targetFile)) {
                    return@withContext saveResolvedArtwork(key, targetFile, remote.imageUrl, remote.source)
                }
            }

            // Case 3: Online missed/offline, but at least one track had embedded art -> unify album to it
            if (embeddedSamples.isNotEmpty()) {
                val bytes = embeddedSamples.first().first
                if (writeBytesAtomically(targetFile, bytes)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED_UNIFIED")
                }
            }

            // Case 4: Cover truly not found -> persist NOT_FOUND so theme falls back to default colors
            if (forceOnline) {
                targetFile.delete()
            }
            val notFound = ArtworkCacheEntity(
                artworkKey = key,
                localPath = null,
                remoteUrl = null,
                source = "NOT_FOUND",
                seedColorArgb = null,
                updatedAtMs = System.currentTimeMillis()
            )
            database.artworkCacheDao().upsert(notFound)
            ResolvedArtwork(key, null, null, "NOT_FOUND")
        }
    }

    private suspend fun resolveStandaloneTrackArtwork(
        track: Track,
        allowNetwork: Boolean,
        forceOnline: Boolean
    ): ResolvedArtwork? = withContext(Dispatchers.IO) {
        val key = track.artworkKey
        val mutex = artworkMutexes.computeIfAbsent(key) { Mutex() }

        mutex.withLock {
            if (!forceOnline) {
                getFreshCachedArtwork(key)?.let { return@withContext it }
            }

            val targetFile = File(artworkDir, "${sha256Hex(key)}.jpg")

            // 1. Check embedded picture if not forcing online refresh
            if (!forceOnline) {
                val embedded = scanner.extractEmbeddedArtwork(track.contentUri)
                if (embedded != null && writeBytesAtomically(targetFile, embedded)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED")
                }
            }

            // 2. Fetch online by track title and artist
            if (allowNetwork) {
                val remote = apiClient.fetchTrackArtwork(track.title, track.artist)
                if (remote != null && apiClient.downloadImageToFile(remote.imageUrl, targetFile)) {
                    return@withContext saveResolvedArtwork(key, targetFile, remote.imageUrl, remote.source)
                }
            }

            // 3. Fallback to embedded if forceOnline missed
            if (forceOnline) {
                val embedded = scanner.extractEmbeddedArtwork(track.contentUri)
                if (embedded != null && writeBytesAtomically(targetFile, embedded)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED")
                }
                targetFile.delete()
            }

            val notFound = ArtworkCacheEntity(
                artworkKey = key,
                localPath = null,
                remoteUrl = null,
                source = "NOT_FOUND",
                seedColorArgb = null,
                updatedAtMs = System.currentTimeMillis()
            )
            database.artworkCacheDao().upsert(notFound)
            ResolvedArtwork(key, null, null, "NOT_FOUND")
        }
    }

    suspend fun ensureArtistImage(artist: Artist, allowNetwork: Boolean = true) = withContext(Dispatchers.IO) {
        if (!allowNetwork) return@withContext
        val key = artist.artistKey
        val mutex = artistMutexes.computeIfAbsent(key) { Mutex() }

        mutex.withLock {
            val cached = database.artistImageCacheDao().getByKey(key)
            if (cached != null) {
                val valid = cached.localPath != null && File(cached.localPath).exists()
                val recentMiss = cached.source == "NOT_FOUND" &&
                    System.currentTimeMillis() - cached.updatedAtMs < NOT_FOUND_TTL_MS
                if (valid || recentMiss) return@withContext
            }

            val targetFile = File(artistImgDir, "${sha256Hex(key)}.jpg")
            val remote = apiClient.fetchArtistImage(artist.name)
            if (remote != null && apiClient.downloadImageToFile(remote.imageUrl, targetFile)) {
                database.artistImageCacheDao().upsert(
                    ArtistImageCacheEntity(
                        artistKey = key,
                        localPath = targetFile.absolutePath,
                        remoteUrl = remote.imageUrl,
                        source = remote.source,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            } else {
                database.artistImageCacheDao().upsert(
                    ArtistImageCacheEntity(
                        artistKey = key,
                        localPath = null,
                        remoteUrl = null,
                        source = "NOT_FOUND",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Resolves synchronized LRC or plain lyrics for [track] using local `.lrc`, cache,
     * LRCLIB, and Lyrics.ovh fallback.
     */
    suspend fun getLyricsForTrack(
        track: Track,
        allowNetwork: Boolean = true,
        forceRefresh: Boolean = false
    ): LyricsData = withContext(Dispatchers.IO) {
        val lyricsKey = buildLyricsKey(track)
        val mutex = lyricsMutexes.computeIfAbsent(lyricsKey) { Mutex() }

        mutex.withLock {
            if (!forceRefresh) {
                val cached = database.lyricsCacheDao().getByKey(lyricsKey)
                if (cached != null) {
                    val hasLyrics = !cached.syncedLrc.isNullOrBlank() || !cached.plainLyrics.isNullOrBlank()
                    val recentMiss = cached.source == "NOT_FOUND" &&
                        System.currentTimeMillis() - cached.updatedAtMs < LYRICS_NOT_FOUND_TTL_MS
                    if (hasLyrics || recentMiss) {
                        return@withContext cached.toLyricsData(track.id)
                    }
                }
            }

            // 1. Check local sidecar `.lrc` file if available
            if (!forceRefresh) {
                val localLrc = scanner.readLocalSidecarLrc(track.filePath)
                if (!localLrc.isNullOrBlank()) {
                    val parsed = MetadataNormalizer.parseLrc(localLrc)
                    val entity = LyricsCacheEntity(
                        trackKey = lyricsKey,
                        syncedLrc = if (parsed.isNotEmpty()) localLrc else null,
                        plainLyrics = if (parsed.isEmpty()) localLrc else null,
                        source = "LOCAL_LRC",
                        updatedAtMs = System.currentTimeMillis()
                    )
                    database.lyricsCacheDao().upsert(entity)
                    return@withContext entity.toLyricsData(track.id)
                }
            }

            // 2. Fetch from LRCLIB / Lyrics.ovh
            if (allowNetwork) {
                val remote = apiClient.fetchLyrics(
                    title = track.title,
                    artist = track.artist,
                    album = if (track.hasRealAlbum) track.album else null,
                    durationMs = track.durationMs
                )
                if (remote != null) {
                    val entity = LyricsCacheEntity(
                        trackKey = lyricsKey,
                        syncedLrc = remote.syncedLrc,
                        plainLyrics = remote.plainLyrics,
                        source = remote.source,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    database.lyricsCacheDao().upsert(entity)
                    return@withContext entity.toLyricsData(track.id)
                }
            }

            val notFound = LyricsCacheEntity(
                trackKey = lyricsKey,
                syncedLrc = null,
                plainLyrics = null,
                source = "NOT_FOUND",
                updatedAtMs = System.currentTimeMillis()
            )
            database.lyricsCacheDao().upsert(notFound)
            LyricsData(
                trackId = track.id,
                syncedLines = emptyList(),
                plainLyrics = null,
                source = null,
                status = LyricsStatus.NOT_FOUND
            )
        }
    }

    suspend fun clearMetadataCache() = withContext(Dispatchers.IO) {
        prefetchJob?.cancel()
        database.artworkCacheDao().clearAll()
        database.lyricsCacheDao().clearAll()
        database.artistImageCacheDao().clearAll()
        artworkDir.listFiles()?.forEach { it.delete() }
        artistImgDir.listFiles()?.forEach { it.delete() }
    }

    private fun startBackgroundPrefetch(
        albums: List<Album>,
        tracks: List<Track>,
        artists: List<Artist>
    ) {
        prefetchJob?.cancel()
        prefetchJob = repoScope.launch {
            // 1. Resolve ONE unified cover per album first
            for (album in albums) {
                launch {
                    prefetchSemaphore.withPermit {
                        ensureArtworkForAlbum(album, allowNetwork = true, forceOnline = false)
                    }
                }
            }
            // 2. Resolve covers for standalone tracks (not in any album)
            for (track in tracks.filter { !it.hasRealAlbum }) {
                launch {
                    prefetchSemaphore.withPermit {
                        resolveStandaloneTrackArtwork(track, allowNetwork = true, forceOnline = false)
                    }
                }
            }
            // 3. Resolve artist portraits
            for (artist in artists) {
                launch {
                    prefetchSemaphore.withPermit {
                        ensureArtistImage(artist, allowNetwork = true)
                    }
                }
            }
        }
    }

    private suspend fun getFreshCachedArtwork(key: String): ResolvedArtwork? {
        val cached = database.artworkCacheDao().getByKey(key) ?: return null
        if (cached.localPath != null) {
            val file = File(cached.localPath)
            if (file.exists() && file.length() >= 512) {
                val seed = cached.seedColorArgb ?: extractSeedColor(file)?.also { computed ->
                    database.artworkCacheDao().updateSeedColor(key, computed)
                }
                return ResolvedArtwork(key, file.absolutePath, seed, cached.source)
            }
        } else if (cached.source == "NOT_FOUND" &&
            System.currentTimeMillis() - cached.updatedAtMs < NOT_FOUND_TTL_MS
        ) {
            return ResolvedArtwork(key, null, null, "NOT_FOUND")
        }
        return null
    }

    private suspend fun saveResolvedArtwork(
        key: String,
        file: File,
        remoteUrl: String?,
        source: String
    ): ResolvedArtwork {
        val seedColor = runCatching { extractSeedColor(file) }.getOrNull()
        database.artworkCacheDao().upsert(
            ArtworkCacheEntity(
                artworkKey = key,
                localPath = file.absolutePath,
                remoteUrl = remoteUrl,
                source = source,
                seedColorArgb = seedColor,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        return ResolvedArtwork(
            artworkKey = key,
            localPath = file.absolutePath,
            seedColorArgb = seedColor,
            source = source
        )
    }

    private fun buildLyricsKey(track: Track): String {
        val artist = MetadataNormalizer.normalizeKey(MetadataNormalizer.extractPrimaryArtist(track.artist))
        val title = MetadataNormalizer.normalizeKey(MetadataNormalizer.cleanForSearch(track.title))
        return "lyrics:$artist::$title"
    }

    private fun LyricsCacheEntity.toLyricsData(trackId: Long): LyricsData {
        val synced = MetadataNormalizer.parseLrc(syncedLrc)
        val hasAny = synced.isNotEmpty() || !plainLyrics.isNullOrBlank()
        return LyricsData(
            trackId = trackId,
            syncedLines = synced,
            plainLyrics = plainLyrics,
            source = source.takeIf { it != "NOT_FOUND" },
            status = if (hasAny) LyricsStatus.FOUND else LyricsStatus.NOT_FOUND
        )
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray): Boolean {
        return runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.getOrDefault(false)
    }

    private fun sha256Hex(input: String): String = sha256Bytes(input.toByteArray(Charsets.UTF_8))

    private fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val NOT_FOUND_TTL_MS = 12L * 60L * 60L * 1000L // 12 hours
        private const val LYRICS_NOT_FOUND_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
    }
}
