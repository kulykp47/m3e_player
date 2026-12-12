package com.kulykp47.m3eplayer.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataNormalizerTest {

    @Test
    fun resolveTitleAndArtist_parsesArtistDashTitleWhenArtistUnknown() {
        val (title, artist) = MetadataNormalizer.resolveTitleAndArtist(
            rawTitle = "01. Daft Punk - Instant Crush (Official Audio).mp3",
            rawArtist = "<unknown>",
            fileName = null
        )
        assertEquals("Instant Crush (Official Audio)", title)
        assertEquals("Daft Punk", artist)
    }

    @Test
    fun isRealAlbumName_filtersGenericFolderNames() {
        assertFalse(MetadataNormalizer.isRealAlbumName(""))
        assertFalse(MetadataNormalizer.isRealAlbumName("<unknown>"))
        assertFalse(MetadataNormalizer.isRealAlbumName("Download"))
        assertFalse(MetadataNormalizer.isRealAlbumName("Music"))
        assertFalse(MetadataNormalizer.isRealAlbumName("Telegram Audio"))
        assertTrue(MetadataNormalizer.isRealAlbumName("Random Access Memories"))
        assertTrue(MetadataNormalizer.isRealAlbumName("Группа крови"))
    }

    @Test
    fun buildAlbumKey_unifiesSongsFromSameAlbumIncludingFeatArtists() {
        val key1 = MetadataNormalizer.buildAlbumKey(
            rawAlbum = "Random Access Memories",
            rawAlbumArtist = null,
            rawArtist = "Daft Punk"
        )
        val key2 = MetadataNormalizer.buildAlbumKey(
            rawAlbum = "random access memories",
            rawAlbumArtist = null,
            rawArtist = "Daft Punk feat. Julian Casablancas"
        )
        val key3 = MetadataNormalizer.buildAlbumKey(
            rawAlbum = "Random Access Memories",
            rawAlbumArtist = "Daft Punk",
            rawArtist = "Pharrell Williams"
        )

        assertNotNull(key1)
        assertEquals("Daft Punk", MetadataNormalizer.extractPrimaryArtist("Daft Punk"))
        assertEquals("Taylor Swift", MetadataNormalizer.extractPrimaryArtist("Taylor Swift (feat. Bon Iver)"))
        assertEquals(key1, key2)
        assertEquals(key1, key3)

        // All tracks in the album get identical artworkKey
        assertEquals(
            MetadataNormalizer.buildArtworkKey(key1, 101L),
            MetadataNormalizer.buildArtworkKey(key2, 202L)
        )
    }

    @Test
    fun buildAlbumKey_returnsNullForStandaloneTracksSoArtworkKeysStayDistinct() {
        val keyA = MetadataNormalizer.buildAlbumKey("Download", null, "Artist A")
        val keyB = MetadataNormalizer.buildAlbumKey("<unknown>", null, "Artist B")
        assertNull(keyA)
        assertNull(keyB)
        assertNotEquals(
            MetadataNormalizer.buildArtworkKey(keyA, 1L),
            MetadataNormalizer.buildArtworkKey(keyB, 2L)
        )
    }

    @Test
    fun parseLrc_handlesStandardMultiTimestampAndOffset() {
        val lrc = """
            [ar:Test Artist]
            [ti:Test Song]
            [offset:500]
            [00:10.50]First line
            [00:20.00][01:05.250]Chorus line
            [00:15.00]Second line
            [00:25.00]
        """.trimIndent()

        val parsed = MetadataNormalizer.parseLrc(lrc)
        assertEquals(4, parsed.size)
        // Sorted chronologically with -500ms offset applied
        assertEquals(10_000L, parsed[0].timeMs)
        assertEquals("First line", parsed[0].text)

        assertEquals(14_500L, parsed[1].timeMs)
        assertEquals("Second line", parsed[1].text)

        assertEquals(19_500L, parsed[2].timeMs)
        assertEquals("Chorus line", parsed[2].text)

        assertEquals(64_750L, parsed[3].timeMs)
        assertEquals("Chorus line", parsed[3].text)

        assertEquals(-1, MetadataNormalizer.findActiveLyricIndex(parsed, 5_000L))
        assertEquals(0, MetadataNormalizer.findActiveLyricIndex(parsed, 10_000L))
        assertEquals(1, MetadataNormalizer.findActiveLyricIndex(parsed, 16_000L))
        assertEquals(3, MetadataNormalizer.findActiveLyricIndex(parsed, 90_000L))
    }

    @Test
    fun similarityScore_distinguishesCloseAndUnrelatedMetadata() {
        val exact = MetadataNormalizer.similarityScore("After Hours", "After Hours (Deluxe)")
        val unrelated = MetadataNormalizer.similarityScore("After Hours", "Dark Side of the Moon")
        assertTrue("Expected high score for deluxe match, got $exact", exact >= 0.70)
        assertTrue("Expected low score for unrelated album, got $unrelated", unrelated < 0.25)
    }
}
