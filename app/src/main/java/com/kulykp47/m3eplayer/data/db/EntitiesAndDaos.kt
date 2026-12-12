package com.kulykp47.m3eplayer.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Single source of truth for resolved artwork.
 *
 * Keyed by [artworkKey]:
 * - For tracks belonging to an album, [artworkKey] == albumKey, guaranteeing every song
 *   in the album points to the exact same cover file and extracted dynamic seed color.
 * - For standalone tracks without an album, [artworkKey] == "track:<trackId>".
 */
@Entity(tableName = "artwork_cache")
data class ArtworkCacheEntity(
    @PrimaryKey val artworkKey: String,
    val localPath: String?,
    val remoteUrl: String?,
    val source: String,
    val seedColorArgb: Int?,
    val updatedAtMs: Long
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val trackKey: String,
    val syncedLrc: String?,
    val plainLyrics: String?,
    val source: String,
    val updatedAtMs: Long
)

@Entity(tableName = "artist_image_cache")
data class ArtistImageCacheEntity(
    @PrimaryKey val artistKey: String,
    val localPath: String?,
    val remoteUrl: String?,
    val source: String,
    val updatedAtMs: Long
)

@Entity(tableName = "imported_tracks")
data class ImportedTrackEntity(
    @PrimaryKey val uriString: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val addedAtMs: Long
)

@Dao
interface ArtworkCacheDao {
    @Query("SELECT * FROM artwork_cache")
    fun observeAll(): Flow<List<ArtworkCacheEntity>>

    @Query("SELECT * FROM artwork_cache WHERE artworkKey = :key LIMIT 1")
    suspend fun getByKey(key: String): ArtworkCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ArtworkCacheEntity)

    @Query("UPDATE artwork_cache SET seedColorArgb = :seedColorArgb WHERE artworkKey = :key")
    suspend fun updateSeedColor(key: String, seedColorArgb: Int?)

    @Query("DELETE FROM artwork_cache WHERE artworkKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM artwork_cache")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM artwork_cache WHERE localPath IS NOT NULL")
    fun observeResolvedCount(): Flow<Int>
}

@Dao
interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache WHERE trackKey = :key LIMIT 1")
    suspend fun getByKey(key: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE trackKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM lyrics_cache")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM lyrics_cache WHERE syncedLrc IS NOT NULL OR plainLyrics IS NOT NULL")
    fun observeResolvedCount(): Flow<Int>
}

@Dao
interface ArtistImageCacheDao {
    @Query("SELECT * FROM artist_image_cache")
    fun observeAll(): Flow<List<ArtistImageCacheEntity>>

    @Query("SELECT * FROM artist_image_cache WHERE artistKey = :key LIMIT 1")
    suspend fun getByKey(key: String): ArtistImageCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ArtistImageCacheEntity)

    @Query("DELETE FROM artist_image_cache")
    suspend fun clearAll()
}

@Dao
interface ImportedTrackDao {
    @Query("SELECT * FROM imported_tracks ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<ImportedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ImportedTrackEntity)

    @Query("DELETE FROM imported_tracks WHERE uriString = :uri")
    suspend fun deleteByUri(uri: String)
}
