package com.kulykp47.m3eplayer.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.kulykp47.m3eplayer.data.db.AppDatabase
import com.kulykp47.m3eplayer.data.db.ArtistImageCacheEntity
import com.kulykp47.m3eplayer.data.db.ArtworkCacheEntity
import com.kulykp47.m3eplayer.data.db.ImportedFolderEntity
import com.kulykp47.m3eplayer.data.db.LyricsCacheEntity
import com.kulykp47.m3eplayer.data.db.TrackOverrideEntity
import com.kulykp47.m3eplayer.data.local.LocalMusicScanner
import com.kulykp47.m3eplayer.data.local.MetadataNormalizer
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.AudioFolder
import com.kulykp47.m3eplayer.data.model.LyricsData
import com.kulykp47.m3eplayer.data.model.LyricsStatus
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.data.model.UserSettings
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class ResolvedArtwork(
    val artworkKey: String,
    val localPath: String?,
    val seedColorArgb: Int?,
    val source: String
) {
    val isUserCustom: Boolean get() = source == MusicRepository.SOURCE_USER_CUSTOM
}

/**
 * Coordinates local audio library scanning, folder selection, manual track/album/cover editing,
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

    private val _folders = MutableStateFlow<List<AudioFolder>>(emptyList())
    val folders: StateFlow<List<AudioFolder>> = _folders.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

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

    suspend fun refreshLibrary(settings: UserSettings) {
        _isScanning.value = true
        try {
            val importedTracks = database.importedTrackDao().getAll()
            val importedFolders = database.importedFolderDao().getAll()
            val overrides = database.trackOverrideDao().getAll()
            val collections = scanner.scanLibrary(
                importedTracks = importedTracks,
                importedFolders = importedFolders,
                overrides = overrides,
                folderFilterEnabled = settings.folderFilterEnabled,
                selectedFolders = settings.selectedFolders
            )
            _tracks.value = collections.tracks
            _albums.value = collections.albums
            _artists.value = collections.artists
            _folders.value = collections.folders

            if (settings.autoFetchMetadata) {
                startBackgroundPrefetch(collections.albums, collections.tracks, collections.artists)
            }
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importAudioUris(uris: List<Uri>, settings: UserSettings): Int {
        var added = 0
        for (uri in uris) {
            val metadata = scanner.readImportedAudioMetadata(uri)
            if (metadata != null) {
                database.importedTrackDao().upsert(metadata)
                added++
            }
        }
        if (added > 0) {
            refreshLibrary(settings)
        }
        return added
    }

    // ---- Folder Import Management ----

    suspend fun addSafFolder(treeUri: Uri, settings: UserSettings): String {
        val displayName = scanner.resolveFolderDisplayName(treeUri)
        database.importedFolderDao().upsert(
            ImportedFolderEntity(
                treeUri = treeUri.toString(),
                displayName = displayName,
                enabled = true,
                addedAtMs = System.currentTimeMillis()
            )
        )
        refreshLibrary(settings)
        return displayName
    }

    suspend fun setSafFolderEnabled(treeUri: String, enabled: Boolean, settings: UserSettings) {
        database.importedFolderDao().setEnabled(treeUri, enabled)
        refreshLibrary(settings)
    }

    suspend fun removeSafFolder(treeUri: String, settings: UserSettings) {
        database.importedFolderDao().deleteByUri(treeUri)
        refreshLibrary(settings)
    }

    // ---- Manual Track, Album & Cover Editing ----

    /**
     * Saves user-edited title, artist, album, and optional custom cover image for [track].
     * If the track belongs to an album, any chosen custom cover applies to the ENTIRE album.
     */
    suspend fun updateTrackMetadata(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean,
        settings: UserSettings
    ): Track? = withContext(Dispatchers.IO) {
        val trimmedTitle = newTitle.trim().ifBlank { track.title }
        val trimmedArtist = newArtist.trim().ifBlank { track.artist }
        val trimmedAlbum = newAlbum.trim()
        val albumValue = if (trimmedAlbum.equals("Сингл", ignoreCase = true) ||
            trimmedAlbum.equals("Single", ignoreCase = true)
        ) "" else trimmedAlbum

        val effectiveAlbumArtist = if (MetadataNormalizer.isRealAlbumName(albumValue)) {
            MetadataNormalizer.extractPrimaryArtist(trimmedArtist)
        } else {
            null
        }

        database.trackOverrideDao().upsert(
            TrackOverrideEntity(
                contentUri = track.contentUri,
                customTitle = trimmedTitle,
                customArtist = trimmedArtist,
                customAlbum = albumValue,
                customAlbumArtist = effectiveAlbumArtist,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        val newAlbumKey = MetadataNormalizer.buildAlbumKey(albumValue, effectiveAlbumArtist, trimmedArtist)
        val newArtworkKey = MetadataNormalizer.buildArtworkKey(newAlbumKey, track.id)

        if (resetCoverToAuto) {
            deleteArtworkEntry(newArtworkKey)
            if (newArtworkKey != track.artworkKey) {
                deleteArtworkEntry(track.artworkKey)
            }
        } else if (newCoverUri != null) {
            saveCustomArtworkFromUri(newArtworkKey, newCoverUri)
        } else if (newArtworkKey != track.artworkKey && database.artworkCacheDao().getByKey(newArtworkKey) == null) {
            // Preserve previous cover if track moved to a brand new albumKey without an existing cover
            copyArtworkIfPresent(fromKey = track.artworkKey, toKey = newArtworkKey)
        }

        refreshLibrary(settings)
        val updated = _tracks.value.firstOrNull { it.contentUri == track.contentUri }
        if (updated != null && resetCoverToAuto) {
            ensureArtworkForTrack(updated, allowNetwork = true, forceOnline = true)
        }
        updated
    }

    /**
     * Resets manual metadata overrides for [track] back to original file tags.
     */
    suspend fun resetTrackMetadata(track: Track, settings: UserSettings): Track? = withContext(Dispatchers.IO) {
        database.trackOverrideDao().deleteByUri(track.contentUri)
        refreshLibrary(settings)
        _tracks.value.firstOrNull { it.contentUri == track.contentUri }
    }

    /**
     * Saves user-edited album title, album artist, and optional custom unified album cover
     * for EVERY track in [album]. Returns the resulting [Album.albumKey].
     */
    suspend fun updateAlbumMetadata(
        album: Album,
        newTitle: String,
        newArtist: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean,
        settings: UserSettings
    ): String? = withContext(Dispatchers.IO) {
        val trimmedTitle = newTitle.trim().ifBlank { album.title }
        val trimmedArtist = newArtist.trim().ifBlank { album.artist }
        val now = System.currentTimeMillis()

        val oldArtistNorm = MetadataNormalizer.normalizeKey(album.artist)

        val overrides = album.tracks.map { track ->
            val existing = database.trackOverrideDao().getByUri(track.contentUri)
            val trackArtistNorm = MetadataNormalizer.normalizeKey(MetadataNormalizer.extractPrimaryArtist(track.artist))
            val shouldUpdateTrackArtist = trackArtistNorm == oldArtistNorm ||
                track.artist.equals("Неизвестный исполнитель", ignoreCase = true) ||
                track.artist.equals("Unknown Artist", ignoreCase = true)

            TrackOverrideEntity(
                contentUri = track.contentUri,
                customTitle = existing?.customTitle ?: track.title,
                customArtist = if (shouldUpdateTrackArtist) trimmedArtist else (existing?.customArtist ?: track.artist),
                customAlbum = trimmedTitle,
                customAlbumArtist = trimmedArtist,
                updatedAtMs = now
            )
        }
        database.trackOverrideDao().upsertAll(overrides)

        val newAlbumKey = MetadataNormalizer.buildAlbumKey(trimmedTitle, trimmedArtist, trimmedArtist)
        if (newAlbumKey != null) {
            if (resetCoverToAuto) {
                deleteArtworkEntry(newAlbumKey)
                if (newAlbumKey != album.albumKey) {
                    deleteArtworkEntry(album.albumKey)
                }
            } else if (newCoverUri != null) {
                saveCustomArtworkFromUri(newAlbumKey, newCoverUri)
            } else if (newAlbumKey != album.albumKey) {
                // Migrate the unified cover to the renamed albumKey so cover isn't lost on rename
                copyArtworkIfPresent(fromKey = album.albumKey, toKey = newAlbumKey)
            }
        }

        refreshLibrary(settings)
        if (newAlbumKey != null && resetCoverToAuto) {
            _albums.value.firstOrNull { it.albumKey == newAlbumKey }?.let { refreshedAlbum ->
                ensureArtworkForAlbum(refreshedAlbum, allowNetwork = true, forceOnline = true)
            }
        }
        newAlbumKey
    }

    /**
     * Decodes a user-selected image URI, scales safely to max 1024px JPEG, extracts its
     * Material 3 dynamic seed color, and saves it under [artworkKey] as [SOURCE_USER_CUSTOM].
     */
    suspend fun saveCustomArtworkFromUri(artworkKey: String, imageUri: Uri): ResolvedArtwork? =
        withContext(Dispatchers.IO) {
            val mutex = artworkMutexes.computeIfAbsent(artworkKey) { Mutex() }
            mutex.withLock {
                val jpegBytes = decodeAndCompressImageUri(imageUri, maxDimension = 1024)
                    ?: return@withContext null
                val previousPath = database.artworkCacheDao().getByKey(artworkKey)?.localPath
                val targetFile = File(artworkDir, "${sha256Hex(artworkKey)}_${System.currentTimeMillis()}.jpg")
                if (!writeBytesAtomically(targetFile, jpegBytes)) return@withContext null
                val resolved = saveResolvedArtwork(
                    artworkKey,
                    targetFile,
                    remoteUrl = null,
                    source = SOURCE_USER_CUSTOM
                )
                if (previousPath != null && previousPath != targetFile.absolutePath) {
                    runCatching { File(previousPath).delete() }
                }
                resolved
            }
        }

    // ---- Artwork & Lyrics Auto-Resolution ----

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

            if (!forceOnline && embeddedSamples.isNotEmpty() && distinctEmbeddedHashes.size == 1) {
                val bytes = embeddedSamples.first().first
                if (writeBytesAtomically(targetFile, bytes)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED")
                }
            }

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

            if (embeddedSamples.isNotEmpty()) {
                val bytes = embeddedSamples.first().first
                if (writeBytesAtomically(targetFile, bytes)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED_UNIFIED")
                }
            }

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

            if (!forceOnline) {
                val embedded = scanner.extractEmbeddedArtwork(track.contentUri)
                if (embedded != null && writeBytesAtomically(targetFile, embedded)) {
                    return@withContext saveResolvedArtwork(key, targetFile, null, "EMBEDDED")
                }
            }

            if (allowNetwork) {
                val remote = apiClient.fetchTrackArtwork(track.title, track.artist)
                if (remote != null && apiClient.downloadImageToFile(remote.imageUrl, targetFile)) {
                    return@withContext saveResolvedArtwork(key, targetFile, remote.imageUrl, remote.source)
                }
            }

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

    /**
     * Clears auto-fetched covers and lyrics cache while preserving manually chosen user covers.
     */
    suspend fun clearMetadataCache() = withContext(Dispatchers.IO) {
        prefetchJob?.cancel()
        val autoPaths = database.artworkCacheDao().getAutoCachedLocalPaths()
        database.artworkCacheDao().deleteNonCustom()
        database.lyricsCacheDao().clearAll()
        database.artistImageCacheDao().clearAll()
        autoPaths.forEach { runCatching { File(it).delete() } }
        artistImgDir.listFiles()?.forEach { it.delete() }
    }

    private fun startBackgroundPrefetch(
        albums: List<Album>,
        tracks: List<Track>,
        artists: List<Artist>
    ) {
        prefetchJob?.cancel()
        prefetchJob = repoScope.launch {
            for (album in albums) {
                launch {
                    prefetchSemaphore.withPermit {
                        ensureArtworkForAlbum(album, allowNetwork = true, forceOnline = false)
                    }
                }
            }
            for (track in tracks.filter { !it.hasRealAlbum }) {
                launch {
                    prefetchSemaphore.withPermit {
                        resolveStandaloneTrackArtwork(track, allowNetwork = true, forceOnline = false)
                    }
                }
            }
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

    private suspend fun copyArtworkIfPresent(fromKey: String, toKey: String) {
        val existing = database.artworkCacheDao().getByKey(fromKey) ?: return
        val srcPath = existing.localPath ?: return
        val srcFile = File(srcPath)
        if (!srcFile.exists()) return
        val dstFile = File(artworkDir, "${sha256Hex(toKey)}.jpg")
        if (writeBytesAtomically(dstFile, srcFile.readBytes())) {
            database.artworkCacheDao().upsert(
                existing.copy(
                    artworkKey = toKey,
                    localPath = dstFile.absolutePath,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun deleteArtworkEntry(key: String) {
        val existing = database.artworkCacheDao().getByKey(key)
        existing?.localPath?.let { runCatching { File(it).delete() } }
        database.artworkCacheDao().deleteByKey(key)
    }

    private fun decodeAndCompressImageUri(uri: Uri, maxDimension: Int): ByteArray? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val finalBitmap = if (maxOf(decoded.width, decoded.height) > maxDimension) {
                val scale = maxDimension.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }

            try {
                val out = ByteArrayOutputStream()
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.toByteArray()
            } finally {
                finalBitmap.recycle()
            }
        }.getOrNull()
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
        const val SOURCE_USER_CUSTOM = "USER_CUSTOM"
        private const val NOT_FOUND_TTL_MS = 12L * 60L * 60L * 1000L
        private const val LYRICS_NOT_FOUND_TTL_MS = 6L * 60L * 60L * 1000L
    }
}
