package com.kulykp47.m3eplayer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ArtworkCacheEntity::class,
        LyricsCacheEntity::class,
        ArtistImageCacheEntity::class,
        ImportedTrackEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun artworkCacheDao(): ArtworkCacheDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun artistImageCacheDao(): ArtistImageCacheDao
    abstract fun importedTrackDao(): ImportedTrackDao

    companion object {
        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "m3e_player.db"
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
