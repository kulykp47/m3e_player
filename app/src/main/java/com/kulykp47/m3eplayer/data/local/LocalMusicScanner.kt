package com.kulykp47.m3eplayer.data.local

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.kulykp47.m3eplayer.data.db.ImportedTrackEntity
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Artist
import com.kulykp47.m3eplayer.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class LibraryCollections(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>
)

internal data class RawScannedTrack(
    val id: Long,
    val contentUri: String,
    val filePath: String?,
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
 * Scans device local music via Android MediaStore plus user-imported SAF files,
 * builds Artist and Album collections, and reads embedded artwork or local .lrc files.
 */
class LocalMusicScanner(private val context: Context) {

    suspend fun scanLibrary(importedTracks: List<ImportedTrackEntity>): LibraryCollections =
        withContext(Dispatchers.IO) {
            val rawList = mutableListOf<RawScannedTrack>()

            // 1. Scan MediaStore audio library
            rawList += queryMediaStore()

            // 2. Append SAF imported tracks not already present by URI
            val seenUris = rawList.mapTo(HashSet()) { it.contentUri }
            for (imp in importedTracks) {
                if (imp.uriString !in seenUris) {
                    val syntheticId = -(imp.uriString.hashCode().toLong() and 0x7FFFFFFFL).coerceAtLeast(1L)
                    rawList += RawScannedTrack(
                        id = syntheticId,
                        contentUri = imp.uriString,
                        filePath = null,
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

            buildCollectionsFromRaw(rawList)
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
                    // MediaStore encodes disc*1000 + trackNumber (e.g., 1003 for disc 1 track 3)
                    val normalizedTrackNumber = if (rawTrackNum >= 1000) rawTrackNum % 1000 else rawTrackNum

                    results += RawScannedTrack(
                        id = id,
                        contentUri = uri.toString(),
                        filePath = if (dataCol >= 0) cursor.getString(dataCol) else null,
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
        /**
         * Pure, unit-testable builder that converts raw scanned audio entries into
         * [Track], [Album], and [Artist] collections, ensuring all tracks belonging
         * to the same album receive the exact same [Track.albumKey] and [Track.artworkKey].
         */
        internal fun buildCollectionsFromRaw(rawList: List<RawScannedTrack>): LibraryCollections {
            // Pre-pass: resolve clean title & artist per raw entry
            val resolvedEntries = rawList.map { raw ->
                val (title, artist) = MetadataNormalizer.resolveTitleAndArtist(
                    rawTitle = raw.rawTitle,
                    rawArtist = raw.rawArtist,
                    fileName = raw.displayName
                )
                Triple(raw, title, artist)
            }

            // Detect shared MediaStore albums (including multi-artist compilations) so all songs
            // from the same album unify under one canonical albumArtist and one albumKey.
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
                        val distinctPrimaryArtists = group.map { (_, _, artist) ->
                            MetadataNormalizer.extractPrimaryArtist(artist)
                        }.distinctBy { MetadataNormalizer.normalizeKey(it) }
                        albumArtistByMediaStoreAlbumId[msAlbumId] = when (distinctPrimaryArtists.size) {
                            1 -> distinctPrimaryArtists.first()
                            else -> "Разные исполнители"
                        }
                    }
                }

            val tracks = resolvedEntries.map { (raw, title, artist) ->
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
                    isImported = raw.isImported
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
                    // Pick the most frequent clean display spelling of the primary artist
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
