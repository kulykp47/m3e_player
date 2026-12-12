package com.kulykp47.m3eplayer.data.remote

import com.kulykp47.m3eplayer.data.local.MetadataNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class RemoteArtworkResult(
    val imageUrl: String,
    val source: String
)

data class RemoteLyricsResult(
    val syncedLrc: String?,
    val plainLyrics: String?,
    val source: String
)

/**
 * Multi-provider metadata client using free, no-API-key music databases:
 * - Artwork: iTunes Search API -> Deezer Public API -> MusicBrainz + Cover Art Archive
 * - Artist Photos: Deezer Artist Search API
 * - Synced & Plain Lyrics: LRCLIB API -> Lyrics.ovh fallback
 */
class MetadataApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val userAgent = "M3EPlayer/1.0.0 (Android; https://github.com/kulykp47/m3e_player)"

    /**
     * Searches for an album's unified cover art using [albumTitle] and [albumArtist],
     * with an optional representative track title fallback if the album name search misses.
     */
    suspend fun fetchAlbumArtwork(
        albumTitle: String,
        albumArtist: String,
        fallbackTrackTitle: String? = null
    ): RemoteArtworkResult? = withContext(Dispatchers.IO) {
        val cleanAlbum = MetadataNormalizer.cleanForSearch(albumTitle, stripFeat = false)
        val cleanArtist = MetadataNormalizer.cleanForSearch(
            MetadataNormalizer.extractPrimaryArtist(albumArtist),
            stripFeat = true
        )

        // 1. iTunes Album Search (fast, high-res 600x600)
        searchItunesAlbum(cleanAlbum, cleanArtist)?.let { return@withContext it }

        // 2. Deezer Album Search (high-res 1000x1000 / 500x500)
        searchDeezerAlbum(cleanAlbum, cleanArtist)?.let { return@withContext it }

        // 3. MusicBrainz + Cover Art Archive
        searchMusicBrainzAlbum(cleanAlbum, cleanArtist)?.let { return@withContext it }

        // 4. Fallback: search by representative track from the album to obtain its official album cover
        if (!fallbackTrackTitle.isNullOrBlank()) {
            fetchTrackArtwork(fallbackTrackTitle, cleanArtist)?.let { return@withContext it }
        }

        null
    }

    /**
     * Searches for a song's cover art using its [title] and [artist].
     */
    suspend fun fetchTrackArtwork(
        title: String,
        artist: String
    ): RemoteArtworkResult? = withContext(Dispatchers.IO) {
        val cleanTitle = MetadataNormalizer.cleanForSearch(title, stripFeat = true)
        val cleanArtist = MetadataNormalizer.cleanForSearch(
            MetadataNormalizer.extractPrimaryArtist(artist),
            stripFeat = true
        )
        val isUnknownArtist = cleanArtist.equals("неизвестный исполнитель", ignoreCase = true) ||
            cleanArtist.equals("unknown artist", ignoreCase = true) ||
            cleanArtist.isBlank()

        searchItunesTrack(cleanTitle, if (isUnknownArtist) "" else cleanArtist)?.let { return@withContext it }
        searchDeezerTrack(cleanTitle, if (isUnknownArtist) "" else cleanArtist)?.let { return@withContext it }
        null
    }

    /**
     * Fetches an artist portrait photo from Deezer's public API.
     */
    suspend fun fetchArtistImage(artistName: String): RemoteArtworkResult? = withContext(Dispatchers.IO) {
        val cleanArtist = MetadataNormalizer.cleanForSearch(
            MetadataNormalizer.extractPrimaryArtist(artistName),
            stripFeat = true
        )
        if (cleanArtist.isBlank() ||
            cleanArtist.equals("неизвестный исполнитель", ignoreCase = true) ||
            cleanArtist.equals("unknown artist", ignoreCase = true)
        ) {
            return@withContext null
        }

        val url = "https://api.deezer.com/search/artist".toHttpUrl().newBuilder()
            .addQueryParameter("q", cleanArtist)
            .addQueryParameter("limit", "5")
            .build()

        val body = executeGet(url.toString()) ?: return@withContext null
        val resp = runCatching { json.decodeFromString<DeezerArtistSearchResponse>(body) }.getOrNull()
            ?: return@withContext null

        val best = resp.data
            .map { item -> item to MetadataNormalizer.similarityScore(cleanArtist, item.name) }
            .filter { it.second >= 0.65 }
            .maxByOrNull { it.second }
            ?.first ?: return@withContext null

        val pic = listOfNotNull(best.pictureXl, best.pictureBig, best.pictureMedium)
            .firstOrNull { it.isNotBlank() && !it.contains("/images/artist//") }
            ?: return@withContext null

        RemoteArtworkResult(imageUrl = pic, source = "DEEZER_ARTIST")
    }

    /**
     * Fetches synchronized LRC lyrics (preferred) or plain lyrics via LRCLIB,
     * falling back to Lyrics.ovh if LRCLIB has no match.
     */
    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): RemoteLyricsResult? = withContext(Dispatchers.IO) {
        val cleanTitle = MetadataNormalizer.cleanForSearch(title, stripFeat = true)
        val cleanArtist = MetadataNormalizer.cleanForSearch(
            MetadataNormalizer.extractPrimaryArtist(artist),
            stripFeat = true
        )
        val hasArtist = cleanArtist.isNotBlank() &&
            !cleanArtist.equals("неизвестный исполнитель", ignoreCase = true) &&
            !cleanArtist.equals("unknown artist", ignoreCase = true)

        if (cleanTitle.isBlank()) return@withContext null

        // 1. LRCLIB exact /api/get
        if (hasArtist) {
            fetchLrcLibExact(
                title = cleanTitle,
                artist = cleanArtist,
                album = album?.takeIf { MetadataNormalizer.isRealAlbumName(it) }
                    ?.let { MetadataNormalizer.cleanForSearch(it, stripFeat = false) },
                durationSec = (durationMs / 1000L).takeIf { it > 0 }
            )?.let { return@withContext it }
        }

        // 2. LRCLIB /api/search with track_name + artist_name
        fetchLrcLibSearch(
            title = cleanTitle,
            artist = if (hasArtist) cleanArtist else null,
            durationSec = (durationMs / 1000L).takeIf { it > 0 }
        )?.let { return@withContext it }

        // 3. Fallback: Lyrics.ovh (plain lyrics)
        if (hasArtist) {
            fetchLyricsOvh(cleanTitle, cleanArtist)?.let { return@withContext it }
        }

        null
    }

    /**
     * Downloads image bytes from [url] and writes atomically to [targetFile].
     */
    suspend fun downloadImageToFile(url: String, targetFile: File): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val bytes = response.body?.bytes() ?: return@use false
                if (bytes.size < 512) return@use false
                targetFile.parentFile?.mkdirs()
                val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                tmp.writeBytes(bytes)
                if (targetFile.exists()) targetFile.delete()
                tmp.renameTo(targetFile)
            }
        }.getOrDefault(false)
    }

    // ---- Private Provider Helpers ----

    private fun searchItunesAlbum(album: String, artist: String): RemoteArtworkResult? {
        if (album.isBlank()) return null
        val term = listOf(artist, album).filter { it.isNotBlank() }.joinToString(" ")
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "album")
            .addQueryParameter("limit", "8")
            .build()

        val body = executeGet(url.toString()) ?: return null
        val parsed = runCatching { json.decodeFromString<ItunesSearchResponse>(body) }.getOrNull() ?: return null

        val best = parsed.results
            .mapNotNull { item ->
                val art = item.artworkUrl100?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val albumScore = MetadataNormalizer.similarityScore(album, item.collectionName.orEmpty())
                val artistScore = if (artist.isBlank()) 0.7 else {
                    MetadataNormalizer.similarityScore(artist, item.artistName.orEmpty())
                }
                val combined = albumScore * 0.65 + artistScore * 0.35
                Triple(art, combined, albumScore to artistScore)
            }
            .filter { (_, combined, parts) -> combined >= 0.58 && parts.first >= 0.45 && (artist.isBlank() || parts.second >= 0.35) }
            .maxByOrNull { it.second }
            ?: return null

        return RemoteArtworkResult(
            imageUrl = upgradeItunesArtworkUrl(best.first),
            source = "ITUNES_ALBUM"
        )
    }

    private fun searchItunesTrack(title: String, artist: String): RemoteArtworkResult? {
        if (title.isBlank()) return null
        val term = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "8")
            .build()

        val body = executeGet(url.toString()) ?: return null
        val parsed = runCatching { json.decodeFromString<ItunesSearchResponse>(body) }.getOrNull() ?: return null

        val best = parsed.results
            .mapNotNull { item ->
                val art = item.artworkUrl100?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val titleScore = MetadataNormalizer.similarityScore(title, item.trackName.orEmpty())
                val artistScore = if (artist.isBlank()) 0.7 else {
                    MetadataNormalizer.similarityScore(artist, item.artistName.orEmpty())
                }
                val combined = titleScore * 0.6 + artistScore * 0.4
                Triple(art, combined, titleScore to artistScore)
            }
            .filter { (_, combined, parts) -> combined >= 0.58 && parts.first >= 0.45 && (artist.isBlank() || parts.second >= 0.35) }
            .maxByOrNull { it.second }
            ?: return null

        return RemoteArtworkResult(
            imageUrl = upgradeItunesArtworkUrl(best.first),
            source = "ITUNES_TRACK"
        )
    }

    private fun upgradeItunesArtworkUrl(url: String): String {
        return url.replace(Regex("""\d+x\d+bb\.(jpg|png)$"""), "600x600bb.$1")
    }

    private fun searchDeezerAlbum(album: String, artist: String): RemoteArtworkResult? {
        if (album.isBlank()) return null
        val q = if (artist.isNotBlank()) "artist:\"$artist\" album:\"$album\"" else album
        val url = "https://api.deezer.com/search/album".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("limit", "6")
            .build()

        val body = executeGet(url.toString()) ?: return null
        val parsed = runCatching { json.decodeFromString<DeezerAlbumSearchResponse>(body) }.getOrNull() ?: return null

        val best = parsed.data
            .mapNotNull { item ->
                val cover = listOfNotNull(item.coverXl, item.coverBig, item.coverMedium)
                    .firstOrNull { it.isNotBlank() } ?: return@mapNotNull null
                val albumScore = MetadataNormalizer.similarityScore(album, item.title)
                val artistScore = if (artist.isBlank()) 0.7 else {
                    MetadataNormalizer.similarityScore(artist, item.artist?.name.orEmpty())
                }
                val combined = albumScore * 0.65 + artistScore * 0.35
                Triple(cover, combined, albumScore to artistScore)
            }
            .filter { (_, combined, parts) -> combined >= 0.58 && parts.first >= 0.45 }
            .maxByOrNull { it.second }
            ?: return null

        return RemoteArtworkResult(imageUrl = best.first, source = "DEEZER_ALBUM")
    }

    private fun searchDeezerTrack(title: String, artist: String): RemoteArtworkResult? {
        if (title.isBlank()) return null
        val q = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val url = "https://api.deezer.com/search/track".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("limit", "6")
            .build()

        val body = executeGet(url.toString()) ?: return null
        val parsed = runCatching { json.decodeFromString<DeezerTrackSearchResponse>(body) }.getOrNull() ?: return null

        val best = parsed.data
            .mapNotNull { item ->
                val cover = listOfNotNull(
                    item.album?.coverXl,
                    item.album?.coverBig,
                    item.album?.coverMedium
                ).firstOrNull { it.isNotBlank() } ?: return@mapNotNull null
                val titleScore = MetadataNormalizer.similarityScore(title, item.title)
                val artistScore = if (artist.isBlank()) 0.7 else {
                    MetadataNormalizer.similarityScore(artist, item.artist?.name.orEmpty())
                }
                val combined = titleScore * 0.6 + artistScore * 0.4
                Triple(cover, combined, titleScore to artistScore)
            }
            .filter { (_, combined, parts) -> combined >= 0.58 && parts.first >= 0.45 }
            .maxByOrNull { it.second }
            ?: return null

        return RemoteArtworkResult(imageUrl = best.first, source = "DEEZER_TRACK")
    }

    private fun searchMusicBrainzAlbum(album: String, artist: String): RemoteArtworkResult? {
        if (album.isBlank()) return null
        val query = buildString {
            append("release:\"$album\"")
            if (artist.isNotBlank()) append(" AND artist:\"$artist\"")
        }
        val url = "https://musicbrainz.org/ws/2/release/".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", "4")
            .build()

        val body = executeGet(url.toString()) ?: return null
        val parsed = runCatching { json.decodeFromString<MusicBrainzReleaseResponse>(body) }.getOrNull() ?: return null

        for (release in parsed.releases) {
            val score = MetadataNormalizer.similarityScore(album, release.title)
            if (score < 0.55) continue
            val coverUrl = "https://coverartarchive.org/release/${release.id}/front-500"
            if (checkUrlExists(coverUrl)) {
                return RemoteArtworkResult(imageUrl = coverUrl, source = "MUSICBRAINZ")
            }
        }
        return null
    }

    private fun fetchLrcLibExact(
        title: String,
        artist: String,
        album: String?,
        durationSec: Long?
    ): RemoteLyricsResult? {
        val builder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
        if (!album.isNullOrBlank()) builder.addQueryParameter("album_name", album)
        if (durationSec != null && durationSec > 0) builder.addQueryParameter("duration", durationSec.toString())

        val body = executeGet(builder.build().toString()) ?: return null
        val item = runCatching { json.decodeFromString<LrcLibRecord>(body) }.getOrNull() ?: return null
        if (item.syncedLyrics.isNullOrBlank() && item.plainLyrics.isNullOrBlank()) return null
        return RemoteLyricsResult(
            syncedLrc = item.syncedLyrics?.takeIf { it.isNotBlank() },
            plainLyrics = item.plainLyrics?.takeIf { it.isNotBlank() },
            source = "LRCLIB"
        )
    }

    private fun fetchLrcLibSearch(
        title: String,
        artist: String?,
        durationSec: Long?
    ): RemoteLyricsResult? {
        val builder = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
        if (!artist.isNullOrBlank()) builder.addQueryParameter("artist_name", artist)

        val body = executeGet(builder.build().toString()) ?: return null
        val list = runCatching { json.decodeFromString<List<LrcLibRecord>>(body) }.getOrNull() ?: return null
        if (list.isEmpty()) return null

        val best = list
            .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
            .map { item ->
                val titleScore = MetadataNormalizer.similarityScore(title, item.trackName.orEmpty())
                val artistScore = if (artist.isNullOrBlank()) 0.7 else {
                    MetadataNormalizer.similarityScore(artist, item.artistName.orEmpty())
                }
                val durationBonus = if (durationSec != null && item.duration != null) {
                    val diff = kotlin.math.abs(durationSec - item.duration.toLong())
                    when {
                        diff <= 3 -> 0.15
                        diff <= 8 -> 0.08
                        diff > 35 -> -0.20
                        else -> 0.0
                    }
                } else 0.0
                val syncedBonus = if (!item.syncedLyrics.isNullOrBlank()) 0.12 else 0.0
                val total = titleScore * 0.55 + artistScore * 0.35 + durationBonus + syncedBonus
                Triple(item, total, titleScore to artistScore)
            }
            .filter { (_, total, parts) -> total >= 0.55 && parts.first >= 0.45 && (artist.isNullOrBlank() || parts.second >= 0.35) }
            .maxByOrNull { it.second }
            ?.first ?: return null

        return RemoteLyricsResult(
            syncedLrc = best.syncedLyrics?.takeIf { it.isNotBlank() },
            plainLyrics = best.plainLyrics?.takeIf { it.isNotBlank() },
            source = "LRCLIB"
        )
    }

    private fun fetchLyricsOvh(title: String, artist: String): RemoteLyricsResult? {
        val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder()
            .addPathSegment(artist)
            .addPathSegment(title)
            .build()

        val body = executeGet(url.toString()) ?: return null
        val resp = runCatching { json.decodeFromString<LyricsOvhResponse>(body) }.getOrNull() ?: return null
        val lyrics = resp.lyrics?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return RemoteLyricsResult(
            syncedLrc = null,
            plainLyrics = lyrics,
            source = "LYRICS_OVH"
        )
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        }.getOrNull()
    }

    private fun checkUrlExists(url: String): Boolean {
        val request = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", userAgent)
            .build()
        return runCatching {
            client.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }
}

// ---- Serialization DTOs ----

@Serializable
private data class ItunesSearchResponse(
    val results: List<ItunesItem> = emptyList()
)

@Serializable
private data class ItunesItem(
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val artworkUrl100: String? = null
)

@Serializable
private data class DeezerAlbumSearchResponse(
    val data: List<DeezerAlbumItem> = emptyList()
)

@Serializable
private data class DeezerAlbumItem(
    val title: String = "",
    @SerialName("cover_medium") val coverMedium: String? = null,
    @SerialName("cover_big") val coverBig: String? = null,
    @SerialName("cover_xl") val coverXl: String? = null,
    val artist: DeezerArtistRef? = null
)

@Serializable
private data class DeezerTrackSearchResponse(
    val data: List<DeezerTrackItem> = emptyList()
)

@Serializable
private data class DeezerTrackItem(
    val title: String = "",
    val artist: DeezerArtistRef? = null,
    val album: DeezerAlbumRef? = null
)

@Serializable
private data class DeezerArtistRef(
    val name: String = ""
)

@Serializable
private data class DeezerAlbumRef(
    @SerialName("cover_medium") val coverMedium: String? = null,
    @SerialName("cover_big") val coverBig: String? = null,
    @SerialName("cover_xl") val coverXl: String? = null
)

@Serializable
private data class DeezerArtistSearchResponse(
    val data: List<DeezerArtistItem> = emptyList()
)

@Serializable
private data class DeezerArtistItem(
    val name: String = "",
    @SerialName("picture_medium") val pictureMedium: String? = null,
    @SerialName("picture_big") val pictureBig: String? = null,
    @SerialName("picture_xl") val pictureXl: String? = null
)

@Serializable
private data class MusicBrainzReleaseResponse(
    val releases: List<MusicBrainzRelease> = emptyList()
)

@Serializable
private data class MusicBrainzRelease(
    val id: String = "",
    val title: String = ""
)

@Serializable
private data class LrcLibRecord(
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

@Serializable
private data class LyricsOvhResponse(
    val lyrics: String? = null
)
