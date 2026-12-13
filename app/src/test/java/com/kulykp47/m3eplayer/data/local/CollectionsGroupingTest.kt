package com.kulykp47.m3eplayer.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionsGroupingTest {

    @Test
    fun multiTrackAlbum_sharesSingleAlbumKeyAndSingleArtworkKey() {
        val raw = listOf(
            RawScannedTrack(
                id = 1L,
                contentUri = "content://media/1",
                filePath = "/music/1.mp3",
                mediaStoreAlbumId = 42L,
                rawTitle = "Give Life Back to Music",
                rawArtist = "Daft Punk",
                rawAlbumArtist = "Daft Punk",
                rawAlbum = "Random Access Memories",
                displayName = "01.mp3",
                durationMs = 274_000L,
                trackNumber = 1,
                year = 2013,
                dateAddedSec = 100L,
                isImported = false
            ),
            RawScannedTrack(
                id = 2L,
                contentUri = "content://media/2",
                filePath = "/music/2.mp3",
                mediaStoreAlbumId = 42L,
                rawTitle = "Get Lucky",
                rawArtist = "Daft Punk feat. Pharrell Williams",
                rawAlbumArtist = null,
                rawAlbum = "Random Access Memories",
                displayName = "08.mp3",
                durationMs = 369_000L,
                trackNumber = 8,
                year = 2013,
                dateAddedSec = 101L,
                isImported = false
            ),
            RawScannedTrack(
                id = 3L,
                contentUri = "content://media/3",
                filePath = "/music/3.mp3",
                mediaStoreAlbumId = 99L,
                rawTitle = "Blinding Lights",
                rawArtist = "The Weeknd",
                rawAlbumArtist = null,
                rawAlbum = "Download",
                displayName = "blinding.mp3",
                durationMs = 200_000L,
                trackNumber = 0,
                year = 2020,
                dateAddedSec = 102L,
                isImported = false
            )
        )

        val collections = LocalMusicScanner.buildCollectionsFromRaw(raw)

        // Only 1 real album ("Random Access Memories"); "Download" is treated as standalone single
        assertEquals(1, collections.albums.size)
        val ramAlbum = collections.albums.first()
        assertEquals("Random Access Memories", ramAlbum.title)
        assertEquals(2, ramAlbum.trackCount)

        val track1 = ramAlbum.tracks[0]
        val track2 = ramAlbum.tracks[1]
        assertEquals(1, track1.trackNumber)
        assertEquals(8, track2.trackNumber)

        // Unified album cover guarantee: BOTH songs share identical albumKey & artworkKey
        assertNotNull(track1.albumKey)
        assertEquals(track1.albumKey, track2.albumKey)
        assertEquals(ramAlbum.albumKey, track1.artworkKey)
        assertEquals(track1.artworkKey, track2.artworkKey)

        // Standalone single gets its own distinct per-track artworkKey
        val single = collections.tracks.first { it.id == 3L }
        assertNull(single.albumKey)
        assertNotEquals(track1.artworkKey, single.artworkKey)

        // Artists collection contains Daft Punk (with both tracks + 1 album) and The Weeknd
        assertEquals(2, collections.artists.size)
        val daftPunk = collections.artists.first { it.name == "Daft Punk" }
        assertEquals(2, daftPunk.trackCount)
        assertEquals(1, daftPunk.albumCount)
    }

    @Test
    fun compilationAlbum_withDifferentTrackArtists_unifiesIntoSingleAlbum() {
        val raw = listOf(
            RawScannedTrack(
                id = 10L,
                contentUri = "content://media/10",
                filePath = null,
                mediaStoreAlbumId = 777L,
                rawTitle = "Sunflower",
                rawArtist = "Post Malone",
                rawAlbumArtist = null,
                rawAlbum = "Spider-Verse OST",
                displayName = "1.mp3",
                durationMs = 158_000L,
                trackNumber = 1,
                year = 2018,
                dateAddedSec = 100L,
                isImported = false
            ),
            RawScannedTrack(
                id = 11L,
                contentUri = "content://media/11",
                filePath = null,
                mediaStoreAlbumId = 777L,
                rawTitle = "What's Up Danger",
                rawArtist = "Blackway",
                rawAlbumArtist = null,
                rawAlbum = "Spider-Verse OST",
                displayName = "2.mp3",
                durationMs = 222_000L,
                trackNumber = 2,
                year = 2018,
                dateAddedSec = 101L,
                isImported = false
            )
        )

        val collections = LocalMusicScanner.buildCollectionsFromRaw(raw)

        assertEquals(1, collections.albums.size)
        val ost = collections.albums.first()
        assertEquals(2, ost.trackCount)
        assertTrue(ost.tracks.all { it.artworkKey == ost.albumKey })
    }

    @Test
    fun normalizeFolderPath_extractsCleanRelativePaths() {
        assertEquals(
            "Music/Imagine Dragons",
            LocalMusicScanner.normalizeFolderPath("Music/Imagine Dragons/", null)
        )
        assertEquals(
            "Recordings",
            LocalMusicScanner.normalizeFolderPath(null, "/storage/emulated/0/Recordings/11_dec.m4a")
        )
        assertEquals(
            "Download",
            LocalMusicScanner.normalizeFolderPath("", "/sdcard/Download/track.mp3")
        )
    }

    @Test
    fun trackOverrides_renameTracksAndRegroupIntoUnifiedAlbum() {
        val raw = listOf(
            RawScannedTrack(
                id = 20L,
                contentUri = "content://media/20",
                filePath = "/storage/emulated/0/Music/a.mp3",
                folderPath = "Music",
                mediaStoreAlbumId = 50L,
                rawTitle = "11 дек. в 23_49",
                rawArtist = "<unknown>",
                rawAlbumArtist = null,
                rawAlbum = "Recordings",
                displayName = "a.mp3",
                durationMs = 120_000L,
                trackNumber = 1,
                year = 2026,
                dateAddedSec = 100L,
                isImported = false
            ),
            RawScannedTrack(
                id = 21L,
                contentUri = "content://media/21",
                filePath = "/storage/emulated/0/Music/b.mp3",
                folderPath = "Music",
                mediaStoreAlbumId = 51L,
                rawTitle = "12 дек. в 00_23",
                rawArtist = "<unknown>",
                rawAlbumArtist = null,
                rawAlbum = "Recordings",
                displayName = "b.mp3",
                durationMs = 140_000L,
                trackNumber = 2,
                year = 2026,
                dateAddedSec = 101L,
                isImported = false
            )
        )

        val overrides = mapOf(
            "content://media/20" to com.kulykp47.m3eplayer.data.db.TrackOverrideEntity(
                contentUri = "content://media/20",
                customTitle = "Midnight Demo",
                customArtist = "My Band",
                customAlbum = "Studio Sessions",
                customAlbumArtist = "My Band",
                updatedAtMs = 1L
            ),
            "content://media/21" to com.kulykp47.m3eplayer.data.db.TrackOverrideEntity(
                contentUri = "content://media/21",
                customTitle = "Sunrise Demo",
                customArtist = "My Band",
                customAlbum = "Studio Sessions",
                customAlbumArtist = "My Band",
                updatedAtMs = 1L
            )
        )

        val collections = LocalMusicScanner.buildCollectionsFromRaw(raw, overrides)

        assertEquals(1, collections.albums.size)
        val album = collections.albums.first()
        assertEquals("Studio Sessions", album.title)
        assertEquals("My Band", album.artist)
        assertEquals(2, album.trackCount)
        assertTrue(album.tracks.all { it.hasCustomMetadata })
        assertEquals(album.tracks[0].artworkKey, album.tracks[1].artworkKey)
        assertEquals(album.albumKey, album.tracks[0].artworkKey)
    }
}
