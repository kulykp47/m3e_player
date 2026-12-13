package com.kulykp47.m3eplayer.data.local

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.kulykp47.m3eplayer.data.db.ImportedFolderEntity
import com.kulykp47.m3eplayer.data.db.ImportedTrackEntity
import com.kulykp47.m3eplayer.data.db.TrackOverrideEntity
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.AudioFolder
import com.kulykp47.m3eplayer.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class LibraryCollections(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val folders: List<AudioFolder> = emptyList()
)

internal data class RawScannedTrack(
    val id: Long,
    val contentUri: String,
    val filePath: String?,
    val folderPath: String = "",
    val mediaStoreAlbumId: Long?,
    val rawTitle: String?,
    val rawArtist: String?,
    val rawAlbumArtist: String?,
    val rawAlbum: String?,
    val displayName: String?,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val dateAddedSec: Long,
    val isImported: Boolean
)

/**
 * Scans device local music via Android MediaStore, SAF imported audio files, and SAF folder trees,
 * discovers selectable audio folders, applies user metadata overrides, and builds Artist/Album collections.
 */
class LocalMusicScanner(private val context: Context) {

    suspend fun scanLibrary(
        importedTracks: List<ImportedTrackEntity>,
        importedFolders: List<ImportedFolderEntity>,
        overrides: List<TrackOverrideEntity>,
        folderFilterEnabled: Boolean,
        selectedFolders: Set<String>
    ): LibraryCollections = withContext(Dispatchers.IO) {
        val mediaStoreRaw = queryMediaStore()

        // 1. Discover ALL MediaStore folders BEFORE applying the folder filter so Settings
        // always lets the user check/uncheck every audio folder on the phone.
        val mediaStoreFolders = mediaStoreRaw
            .groupBy { it.folderPath.ifBlank { "Внутренняя память" } }
            .map { (path, list) ->
                val parts = path.split('/').filter { it.isNotBlank() }
                val leaf = parts.lastOrNull() ?: path
                val parent = if (parts.size > 1) parts.dropLast(1).joinToString("/") else "Внутренняя память"
                AudioFolder(
                    folderPath = path,
                    displayName = leaf,
                    parentPath = parent,
                    trackCount = list.size,
                    isSafTree = false,
                    treeUri = null,
                    isEnabled = !folderFilterEnabled || path in selectedFolders
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.folderPath })

        // 2. Apply MediaStore folder filter
        val filteredMediaStore = if (folderFilterEnabled) {
            mediaStoreRaw.filter { raw ->
                val normalizedFolder = raw.folderPath.ifBlank { "Внутренняя память" }
                normalizedFolder in selectedFolders
            }
        } else {
            mediaStoreRaw
        }

        val combinedRaw = mutableListOf<RawScannedTrack>()
        combinedRaw += filteredMediaStore

        val seenUris = combinedRaw.mapTo(HashSet()) { it.contentUri }
        val seenFileNamesAndDurations = combinedRaw.mapTo(HashSet()) {
            "${it.displayName.orEmpty().lowercase(Locale.ROOT)}::${it.durationMs / 1000L}"
        }

        // 3. Scan SAF folder trees added by the user in Settings
        val safFoldersSummary = mutableListOf<AudioFolder>()
        for (folderEntity in importedFolders) {
            val scannedFromTree = if (folderEntity.enabled) {
                scanSafFolderTree(Uri.parse(folderEntity.treeUri), folderEntity.displayName)
            } else {
                emptyList()
            }
            var addedCount = 0
            for (item in scannedFromTree) {
                val dedupSig = "${item.displayName.orEmpty().lowercase(Locale.ROOT)}::${item.durationMs / 1000L}"
                if (item.contentUri !in seenUris && dedupSig !in seenFileNamesAndDurations) {
                    seenUris += item.contentUri
                    seenFileNamesAndDurations += dedupSig
                    combinedRaw += item
                    addedCount++
                }
            }
            safFoldersSummary += AudioFolder(
                folderPath = "saf:${folderEntity.treeUri}",
                displayName = folderEntity.displayName,
                parentPath = "Добавленная папка",
                trackCount = if (folderEntity.enabled) scannedFromTree.size else 0,
                isSafTree = true,
                treeUri = folderEntity.treeUri,
                isEnabled = folderEntity.enabled
            )
        }

        // 4. Append individually imported SAF tracks
        for (imp in importedTracks) {
            if (imp.uriString !in seenUris) {
                seenUris += imp.uriString
                val syntheticId = syntheticIdForUri(imp.uriString)
                combinedRaw += RawScannedTrack(
                    id = syntheticId,
                    contentUri = imp.uriString,
                    filePath = null,
                    folderPath = "Импортированные файлы",
                    mediaStoreAlbumId = null,
                    rawTitle = imp.title,
                    rawArtist = imp.artist,
                    rawAlbumArtist = imp.albumArtist,
                    rawAlbum = imp.album,
                    displayName = imp.title,
                    durationMs = imp.durationMs,
                    trackNumber = imp.trackNumber,
                    year = imp.year,
                    dateAddedSec = imp.addedAtMs / 1000L,
                    isImported = true
                )
            }
        }

        val overridesByUri = overrides.associateBy { it.contentUri }
        val built = buildCollectionsFromRaw(combinedRaw, overridesByUri)
        built.copy(folders = safFoldersSummary + mediaStoreFolders)
    }

    /**
     * Reads metadata from a user-selected SAF audio [uri] via [MediaMetadataRetriever].
     */
    suspend fun readImportedAudioMetadata(uri: Uri): ImportedTrackEntity? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val rawAlbumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val trackNumRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val trackNumber = trackNumRaw?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.take(4)?.toIntOrNull() ?: 0

            val (title, artist) = MetadataNormalizer.resolveTitleAndArtist(rawTitle, rawArtist, displayName)
            ImportedTrackEntity(
                uriString = uri.toString(),
                title = title,
                artist = artist,
                albumArtist = rawAlbumArtist?.trim().orEmpty(),
                album = rawAlbum?.trim().orEmpty(),
                durationMs = durationMs,
                trackNumber = trackNumber,
                year = year,
                addedAtMs = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Resolves a human-readable display name for a SAF [treeUri] returned by OpenDocumentTree.
     */
    fun resolveFolderDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val afterColon = docId.substringAfter(':', docId).trim('/')
            if (afterColon.isNotBlank()) return afterColon
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.trim('/')?.ifBlank { "Выбранная папка" }
            ?: "Выбранная папка"
    }

    /**
     * Extracts embedded ID3/Vorbis/MP4 cover art bytes from an audio file URI, if present.
     */
    suspend fun extractEmbeddedArtwork(contentUri: String): ByteArray? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(contentUri))
            retriever.embeddedPicture?.takeIf { it.size >= 512 }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Checks for a sidecar `.lrc` lyrics file next to the local audio file.
     */
    suspend fun readLocalSidecarLrc(filePath: String?): String? = withContext(Dispatchers.IO) {
        if (filePath.isNullOrBlank()) return@withContext null
        runCatching {
            val audioFile = File(filePath)
            val baseName = audioFile.nameWithoutExtension
            val lrcFile = File(audioFile.parentFile, "$baseName.lrc")
            if (lrcFile.exists() && lrcFile.canRead() && lrcFile.length() in 10..500_000) {
                lrcFile.readText(Charsets.UTF_8)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun scanSafFolderTree(treeUri: Uri, folderDisplayName: String): List<RawScannedTrack> {
        val results = mutableListOf<RawScannedTrack>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return results
        val visited = HashSet<String>()

        fun traverse(parentDocId: String, depth: Int) {
            if (depth > 6 || !visited.add(parentDocId)) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )

            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext()) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""

                        if (name.startsWith(".")) continue
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            traverse(docId, depth + 1)
                        } else if (isSupportedAudioDocument(mime, name)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            readSafDocumentTrack(docUri, name, folderDisplayName)?.let { results += it }
                        }
                    }
                }
            }
        }

        traverse(rootDocId, 0)
        return results
    }

    private fun readSafDocumentTrack(
        docUri: Uri,
        displayName: String,
        folderDisplayName: String
    ): RawScannedTrack? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, docUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs < 5_000L) return null

            val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val rawAlbumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val trackNumRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val trackNumber = trackNumRaw?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.take(4)?.toIntOrNull() ?: 0

            RawScannedTrack(
                id = syntheticIdForUri(docUri.toString()),
                contentUri = docUri.toString(),
                filePath = null,
                folderPath = folderDisplayName,
                mediaStoreAlbumId = null,
                rawTitle = rawTitle,
                rawArtist = rawArtist,
                rawAlbumArtist = rawAlbumArtist,
                rawAlbum = rawAlbum,
                displayName = displayName,
                durationMs = durationMs,
                trackNumber = trackNumber,
                year = year,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                isImported = true
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun isSupportedAudioDocument(mimeType: String, displayName: String): Boolean {
        if (mimeType.startsWith("audio/", ignoreCase = true)) return true
        val lower = displayName.lowercase(Locale.ROOT)
        return AUDIO_EXTENSIONS.any { lower.endsWith(it) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun queryMediaStore(): List<RawScannedTrack> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 15000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"
        val results = mutableListOf<RawScannedTrack>()

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else -1
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val durationMs = cursor.getLong(durationCol)
                    if (durationMs < 5_000L) continue

                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val rawTrackNum = cursor.getInt(trackCol)
                    val normalizedTrackNumber = if (rawTrackNum >= 1000) rawTrackNum % 1000 else rawTrackNum
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val folderPath = normalizeFolderPath(relativePath, filePath)

                    results += RawScannedTrack(
                        id = id,
                        contentUri = uri.toString(),
                        filePath = filePath,
                        folderPath = folderPath,
                        mediaStoreAlbumId = cursor.getLong(albumIdCol).takeIf { it > 0 },
                        rawTitle = cursor.getString(titleCol),
                        rawArtist = cursor.getString(artistCol),
                        rawAlbumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol) else null,
                        rawAlbum = cursor.getString(albumCol),
                        displayName = cursor.getString(displayNameCol),
                        durationMs = durationMs,
                        trackNumber = normalizedTrackNumber,
                        year = cursor.getInt(yearCol),
                        dateAddedSec = cursor.getLong(dateCol),
                        isImported = false
                    )
                }
            }
        }

        return results
    }

    companion object {
        private val AUDIO_EXTENSIONS = listOf(
            ".mp3", ".flac", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".wma", ".alac", ".aiff"
        )

        private fun syntheticIdForUri(uri: String): Long {
            val hash = uri.hashCode().toLong() and 0x7FFFFFFFL
            return -(hash.coerceAtLeast(1L))
        }

        /**
         * Normalizes Android MediaStore relative path or absolute filesystem path into a
         * clean, consistent relative folder path (e.g. "Music/Imagine Dragons", "Download").
         */
        internal fun normalizeFolderPath(relativePath: String?, filePath: String?): String {
            val fromRel = relativePath?.trim()?.trim('/')?.replace('\\', '/')
            if (!fromRel.isNullOrBlank()) return fromRel

            if (!filePath.isNullOrBlank()) {
                val parent = File(filePath).parent?.replace('\\', '/') ?: return "Внутренняя память"
                val cleaned = parent
                    .replace(Regex("^/storage/emulated/\\d+/?"), "")
                    .replace(Regex("^/sdcard/?"), "")
                    .replace(Regex("^/storage/[^/]+/?"), "")
                    .trim('/')
                if (cleaned.isNotBlank()) return cleaned
            }
            return "Внутренняя память"
        }

        /**
         * Pure, unit-testable builder that converts raw scanned audio entries (plus optional user
         * metadata overrides) into [Track], [Album], and [Artist] collections, ensuring all tracks
         * belonging to the same album receive the exact same [Track.albumKey] and [Track.artworkKey].
         */
        internal fun buildCollectionsFromRaw(
            rawList: List<RawScannedTrack>,
            overridesByUri: Map<String, TrackOverrideEntity> = emptyMap()
        ): LibraryCollections {
            // Apply user overrides BEFORE resolving collections so renamed tracks/albums
            // automatically regroup into the right Artist and Album collections!
            val effectiveRaw = rawList.map { raw ->
                val ov = overridesByUri[raw.contentUri]
                if (ov == null) {
                    raw to false
                } else {
                    val hasCustomAlbum = ov.customAlbum != null
                    raw.copy(
                        // Detach MediaStore album grouping when user explicitly edited album name
                        mediaStoreAlbumId = if (hasCustomAlbum) null else raw.mediaStoreAlbumId,
                        rawTitle = ov.customTitle?.takeIf { it.isNotBlank() } ?: raw.rawTitle,
                        rawArtist = ov.customArtist?.takeIf { it.isNotBlank() } ?: raw.rawArtist,
                        rawAlbumArtist = ov.customAlbumArtist ?: raw.rawAlbumArtist,
                        rawAlbum = if (hasCustomAlbum) ov.customAlbum else raw.rawAlbum
                    ) to true
                }
            }

            // Pre-pass: resolve clean title & artist per entry
            val resolvedEntries = effectiveRaw.map { (raw, hasCustom) ->
                val (title, artist) = MetadataNormalizer.resolveTitleAndArtist(
                    rawTitle = raw.rawTitle,
                    rawArtist = raw.rawArtist,
                    fileName = raw.displayName
                )
                Triple(raw, title to artist, hasCustom)
            }

            // Detect shared MediaStore albums (including multi-artist compilations)
            val albumArtistByMediaStoreAlbumId = mutableMapOf<Long, String>()
            resolvedEntries
                .filter { (raw, _, _) -> raw.mediaStoreAlbumId != null && MetadataNormalizer.isRealAlbumName(raw.rawAlbum) }
                .groupBy { (raw, _, _) -> raw.mediaStoreAlbumId!! }
                .forEach { (msAlbumId, group) ->
                    val explicitAlbumArtist = group.firstNotNullOfOrNull { (raw, _, _) ->
                        raw.rawAlbumArtist?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
                    }
                    if (explicitAlbumArtist != null) {
                        albumArtistByMediaStoreAlbumId[msAlbumId] = explicitAlbumArtist
                    } else {
                        val distinctPrimaryArtists = group.map { (_, titleArtist, _) ->
                            MetadataNormalizer.extractPrimaryArtist(titleArtist.second)
                        }.distinctBy { MetadataNormalizer.normalizeKey(it) }
                        albumArtistByMediaStoreAlbumId[msAlbumId] = when (distinctPrimaryArtists.size) {
                            1 -> distinctPrimaryArtists.first()
                            else -> "Разные исполнители"
                        }
                    }
                }

            val tracks = resolvedEntries.map { (raw, titleArtist, hasCustom) ->
                val (title, artist) = titleArtist
                val realAlbum = raw.rawAlbum?.trim()?.takeIf { MetadataNormalizer.isRealAlbumName(it) }
                val effectiveAlbumArtist = when {
                    !raw.rawAlbumArtist.isNullOrBlank() && !raw.rawAlbumArtist.equals("<unknown>", ignoreCase = true) ->
                        raw.rawAlbumArtist.trim()
                    raw.mediaStoreAlbumId != null && albumArtistByMediaStoreAlbumId.containsKey(raw.mediaStoreAlbumId) ->
                        albumArtistByMediaStoreAlbumId.getValue(raw.mediaStoreAlbumId)
                    else -> MetadataNormalizer.extractPrimaryArtist(artist)
                }

                val albumKey = MetadataNormalizer.buildAlbumKey(
                    rawAlbum = realAlbum,
                    rawAlbumArtist = effectiveAlbumArtist,
                    rawArtist = artist
                )
                val artworkKey = MetadataNormalizer.buildArtworkKey(albumKey = albumKey, trackId = raw.id)
                val artistKey = MetadataNormalizer.buildArtistKey(artist)

                Track(
                    id = raw.id,
                    contentUri = raw.contentUri,
                    filePath = raw.filePath,
                    folderPath = raw.folderPath,
                    title = title,
                    artist = artist,
                    albumArtist = effectiveAlbumArtist,
                    album = realAlbum ?: "Сингл",
                    albumKey = albumKey,
                    artworkKey = artworkKey,
                    artistKey = artistKey,
                    durationMs = raw.durationMs,
                    trackNumber = raw.trackNumber,
                    year = raw.year,
                    dateAddedSec = raw.dateAddedSec,
                    isImported = raw.isImported,
                    hasCustomMetadata = hasCustom
                )
            }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

            // Assemble Albums collection (each Album has a single albumKey shared by all its tracks)
            val albums = tracks
                .filter { it.albumKey != null }
                .groupBy { it.albumKey!! }
                .map { (albumKey, albumTracks) ->
                    val sortedTracks = albumTracks.sortedWith(
                        compareBy<Track>(
                            { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE },
                            { it.title.lowercase(Locale.ROOT) }
                        )
                    )
                    val representative = sortedTracks.first()
                    Album(
                        albumKey = albumKey,
                        title = representative.album,
                        artist = representative.albumArtist,
                        artistKey = MetadataNormalizer.buildArtistKey(representative.albumArtist),
                        year = sortedTracks.map { it.year }.firstOrNull { it > 0 } ?: 0,
                        tracks = sortedTracks
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

            val albumsByKey = albums.associateBy { it.albumKey }

            // Assemble Artists collection (grouping tracks and their albums by primary artist)
            val artists = tracks
                .groupBy { it.artistKey }
                .map { (artistKey, artistTracks) ->
                    val displayName = artistTracks
                        .map { MetadataNormalizer.extractPrimaryArtist(it.artist) }
                        .groupingBy { it }
                        .eachCount()
                        .maxByOrNull { it.value }
                        ?.key
                        ?: artistTracks.first().artist

                    val artistAlbumKeys = artistTracks.mapNotNull { it.albumKey }.toSet()
                    val artistAlbums = (albums.filter { it.artistKey == artistKey } +
                        artistAlbumKeys.mapNotNull { albumsByKey[it] })
                        .distinctBy { it.albumKey }
                        .sortedWith(compareByDescending<Album> { it.year }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })

                    val sortedTracks = artistTracks.sortedWith(
                        compareBy<Track>(
                            { it.album.lowercase(Locale.ROOT) },
                            { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE },
                            { it.title.lowercase(Locale.ROOT) }
                        )
                    )

                    Artist(
                        artistKey = artistKey,
                        name = displayName,
                        albums = artistAlbums,
                        tracks = sortedTracks
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

            return LibraryCollections(
                tracks = tracks,
                albums = albums,
                artists = artists
            )
        }
    }
}
