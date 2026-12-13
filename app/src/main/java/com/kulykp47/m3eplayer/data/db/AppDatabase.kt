package com.kulykp47.m3eplayer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ArtworkCacheEntity::class,
        LyricsCacheEntity::class,
        ArtistImageCacheEntity::class,
        ImportedTrackEntity::class,
        TrackOverrideEntity::class,
        ImportedFolderEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun artworkCacheDao(): ArtworkCacheDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun artistImageCacheDao(): ArtistImageCacheDao
    abstract fun importedTrackDao(): ImportedTrackDao
    abstract fun trackOverrideDao(): TrackOverrideDao
    abstract fun importedFolderDao(): ImportedFolderDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_overrides` (
                        `contentUri` TEXT NOT NULL,
                        `customTitle` TEXT,
                        `customArtist` TEXT,
                        `customAlbum` TEXT,
                        `customAlbumArtist` TEXT,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imported_folders` (
                        `treeUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`treeUri`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "m3e_player.db"
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
