package com.kulykp47.m3eplayer.data.local

import com.kulykp47.m3eplayer.data.model.SyncedLyricLine
import java.text.Normalizer
import java.util.Locale

/**
 * Pure Kotlin utilities for:
 * 1. Normalizing noisy MP3/FLAC titles, artists, and album names.
 * 2. Distinguishing real albums from generic folder names assigned by Android MediaStore.
 * 3. Computing deterministic albumKey / artistKey / artworkKey so every track in an album
 *    shares the exact same unified album cover.
 * 4. Parsing standard & multi-timestamp LRC synchronized lyrics.
 * 5. Scoring search results from online artwork/lyrics providers to prevent mismatched covers.
 */
object MetadataNormalizer {

    private val genericAlbumNames = setOf(
        "",
        "<unknown>",
        "unknown",
        "unknown album",
        "неизвестный альбом",
        "неизвестно",
        "download",
        "downloads",
        "загрузки",
        "music",
        "музыка",
        "audio",
        "аудио",
        "songs",
        "tracks",
        "telegram",
        "telegram audio",
        "whatsapp audio",
        "bluetooth",
        "recordings",
        "voice recorder",
        "dcim",
        "documents",
        "0",
        "emulated",
        "storage",
        "internal storage",
        "sd card",
        "ringtones",
        "notifications",
        "alarms",
        "podcasts",
        "audiobooks"
    )

    private val unknownArtistNames = setOf(
        "",
        "<unknown>",
        "unknown",
        "unknown artist",
        "неизвестный исполнитель",
        "неизвестен",
        "неизвестно",
        "artist",
        "various"
    )

    private val noiseBracketsRegex = Regex(
        pattern = """[\(\[\{][^)\]\}]*(?:official|video|audio|lyric|lyrics|hd|hq|4k|320\s*kbps|256\s*kbps|128\s*kbps|kbps|mp3|flac|m4a|remaster(?:ed)?|explicit|clean|radio\s*edit|original\s*mix|bonus\s*track|visualizer|music\s*video|live\s*at|prod\.|www\.|http)[^)\]\}]*[\)\]\}]""",
        option = RegexOption.IGNORE_CASE
    )

    private val featRegex = Regex(
        pattern = """(?:\s*[\(\[]\s*(?:feat\.?|ft\.?|featuring|with|при\s+уч\.?)\s+[^)\]\n]+[\)\]]|\s+(?:feat\.?|ft\.?|featuring|with|при\s+уч\.?)\s+[^)\]\n]+)""",
        option = RegexOption.IGNORE_CASE
    )

    private val leadingTrackNumberRegex = Regex("""^\s*\d{1,3}[\s.\-_]+(?=\S)""")
    private val fileExtensionRegex = Regex("""\.(mp3|flac|m4a|aac|ogg|opus|wav|wma|alac|aiff)$""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s+""")
    private val nonAlnumRegex = Regex("""[^\p{L}\p{N}\s]""")

    /**
     * Extracts clean (title, artist) pair even when MediaStore returns "<unknown>" artist
     * and the filename/title is formatted as "Artist - Song Name.mp3".
     */
    fun resolveTitleAndArtist(rawTitle: String?, rawArtist: String?, fileName: String? = null): Pair<String, String> {
        val baseTitle = rawTitle?.trim().orEmpty().ifBlank {
            fileName?.trim()?.replace(fileExtensionRegex, "").orEmpty()
        }
        val cleanRawArtist = rawArtist?.trim().orEmpty()
        val artistIsUnknown = cleanRawArtist.lowercase(Locale.ROOT) in unknownArtistNames

        if (artistIsUnknown) {
            val separators = listOf(" — ", " – ", " - ")
            for (sep in separators) {
                val idx = baseTitle.indexOf(sep)
                if (idx > 0 && idx + sep.length < baseTitle.length) {
                    val parsedArtist = baseTitle.substring(0, idx)
                        .replace(leadingTrackNumberRegex, "")
                        .trim()
                    val parsedTitle = baseTitle.substring(idx + sep.length)
                        .replace(fileExtensionRegex, "")
                        .trim()
                    if (parsedArtist.isNotBlank() && parsedTitle.isNotBlank()) {
                        return parsedTitle to parsedArtist
                    }
                }
            }
            return baseTitle.replace(fileExtensionRegex, "").ifBlank { "Без названия" } to "Неизвестный исполнитель"
        }

        return baseTitle.replace(fileExtensionRegex, "").ifBlank { "Без названия" } to cleanRawArtist
    }

    /**
     * Checks whether an album tag represents a real music album vs. a generic OS folder name.
     */
    fun isRealAlbumName(rawAlbum: String?): Boolean {
        val trimmed = rawAlbum?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        return lower !in genericAlbumNames
    }

    /**
     * Extracts the primary artist name (strips "feat. ...", "ft. ...", etc.) so that
     * songs in the same album with guest features stay grouped under one Artist and one Album!
     */
    fun extractPrimaryArtist(artist: String): String {
        val cleaned = artist
            .replace(featRegex, "")
            .trim()
            .trimEnd(',', '&', ';', '/')
            .trim()
        return cleaned.ifBlank { artist.trim().ifBlank { "Неизвестный исполнитель" } }
    }

    /**
     * Cleans a title/album string for online API lookup (strips "(Official Audio)", "[320kbps]", etc.).
     */
    fun cleanForSearch(text: String, stripFeat: Boolean = true): String {
        var result = text
            .replace(fileExtensionRegex, "")
            .replace(noiseBracketsRegex, " ")
        if (stripFeat) {
            result = result.replace(featRegex, " ")
        }
        return result
            .replace('_', ' ')
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    /**
     * Canonical normalized comparison key (lowercase, stripped diacritics/punctuation, collapsed whitespace).
     */
    fun normalizeKey(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        val withoutMarks = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutMarks
            .replace(nonAlnumRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    /**
     * Builds a deterministic artist key so minor capitalization or featuring variations unify cleanly.
     */
    fun buildArtistKey(artist: String): String {
        val primary = extractPrimaryArtist(artist)
        val norm = normalizeKey(primary)
        return if (norm.isBlank()) "artist:unknown" else "artist:$norm"
    }

    /**
     * Builds a deterministic album key when [rawAlbum] is a real album; returns null for standalone
     * tracks with unknown or generic folder album names.
     *
     * Every track with the same real album & album artist receives the exact same albumKey,
     * which becomes its artworkKey to enforce one unified album cover across all songs in the album.
     */
    fun buildAlbumKey(rawAlbum: String?, rawAlbumArtist: String?, rawArtist: String?): String? {
        if (!isRealAlbumName(rawAlbum)) return null
        val albumNorm = normalizeKey(rawAlbum!!.trim())
        if (albumNorm.isBlank()) return null

        val effectiveArtist = rawAlbumArtist?.trim()
            ?.takeIf { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in unknownArtistNames }
            ?: extractPrimaryArtist(rawArtist.orEmpty())
        val artistNorm = normalizeKey(effectiveArtist).ifBlank { "unknown" }
        return "album:$artistNorm::$albumNorm"
    }

    /**
     * Builds the unified artwork cache key.
     * - Tracks inside an album ALWAYS share the album's key.
     * - Standalone tracks (no real album) get a per-track artwork key.
     */
    fun buildArtworkKey(albumKey: String?, trackId: Long): String {
        return albumKey ?: "track:$trackId"
    }

    /**
     * Computes a [0.0, 1.0] token similarity score (Jaccard + containment boost) between expected
     * and candidate metadata strings to reject bogus remote cover matches.
     */
    fun similarityScore(expected: String, candidate: String): Double {
        val a = normalizeKey(cleanForSearch(expected))
        val b = normalizeKey(cleanForSearch(candidate))
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.contains(b) || b.contains(a)) {
            val ratio = minOf(a.length, b.length).toDouble() / maxOf(a.length, b.length).toDouble()
            return 0.72 + 0.28 * ratio
        }
        val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        return intersection / union
    }

    private val lrcTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val lrcOffsetRegex = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    /**
     * Parses LRC synchronized lyrics into a chronologically sorted list of [SyncedLyricLine].
     * Supports:
     * - `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss:xx]`, and `[mm:ss]`
     * - Multiple timestamps per line (e.g. `[00:15.20][01:20.40] Chorus`)
     * - `[offset:+/-ms]` metadata tag
     * - Instrumental gaps / empty lines trimmed cleanly
     */
    fun parseLrc(lrcContent: String?): List<SyncedLyricLine> {
        if (lrcContent.isNullOrBlank()) return emptyList()

        var offsetMs = 0L
        lrcOffsetRegex.find(lrcContent)?.let { match ->
            offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
        }

        val parsed = mutableListOf<SyncedLyricLine>()

        for (rawLine in lrcContent.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val matches = lrcTimestampRegex.findAll(line).toList()
            if (matches.isEmpty()) continue

            val lyricText = lrcTimestampRegex.replace(line, "").trim()
            if (lyricText.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = (minutes * 60_000L + seconds * 1_000L + millis - offsetMs).coerceAtLeast(0L)
                parsed += SyncedLyricLine(timeMs = totalMs, text = lyricText)
            }
        }

        return parsed.sortedBy { it.timeMs }
    }

    /**
     * Returns the index of the active lyric line at [positionMs], or -1 if before the first line.
     */
    fun findActiveLyricIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
