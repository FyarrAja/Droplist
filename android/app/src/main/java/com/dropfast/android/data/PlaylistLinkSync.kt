package com.dropfast.android.data

import com.dropfast.android.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

sealed class PlaylistLinkKind {
    data class YouTube(val listId: String) : PlaylistLinkKind()
    data class Spotify(val playlistId: String) : PlaylistLinkKind()
    data class Deezer(val playlistId: String) : PlaylistLinkKind()
    data class AppleMusic(val url: String) : PlaylistLinkKind()
    data class DirectFile(val url: String) : PlaylistLinkKind()
}

data class RemotePlaylist(
    val title: String,
    val entries: List<PlaylistEntry>,
    val sourceLabel: String,
    val note: String? = null
) {
    val queries: List<String> get() = entries.map { it.query }
}

object PlaylistLinkSync {
    private const val MAX_BYTES = 32 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(24, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val NEXT_DATA_RE = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val LD_JSON_RE = Regex("""<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val YT_LIST_RE = Regex("""[?&]list=([A-Za-z0-9_-]{8,})""")
    private val SPOTIFY_ID_RE = Regex("""/playlist/([A-Za-z0-9]{10,})""")
    private val DEEZER_ID_RE = Regex("""/playlist/(\d{4,})""")

    fun classifyLink(raw: String): PlaylistLinkKind? {
        val url = raw.trim()
        if (url.isBlank()) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) && !uri.scheme.equals("http", true)) return null
        val host = uri.host?.lowercase().orEmpty().removePrefix("www.")
        val path = uri.path.orEmpty()
        return when {
            host == "youtube.com" || host == "music.youtube.com" -> {
                YT_LIST_RE.find(url)?.groupValues?.getOrNull(1)?.let { PlaylistLinkKind.YouTube(it) }
            }
            host == "open.spotify.com" || host == "spotify.com" -> {
                SPOTIFY_ID_RE.find(path)?.groupValues?.getOrNull(1)?.let { PlaylistLinkKind.Spotify(it) }
            }
            host == "deezer.com" || host == "api.deezer.com" -> {
                DEEZER_ID_RE.find(path)?.groupValues?.getOrNull(1)?.let { PlaylistLinkKind.Deezer(it) }
            }
            host == "music.apple.com" && path.contains("/playlist/") -> {
                if (uri.scheme.equals("https", true)) PlaylistLinkKind.AppleMusic(url) else null
            }
            uri.scheme.equals("https", true) && (
                path.endsWith(".m3u", true) || path.endsWith(".m3u8", true) ||
                    path.endsWith(".csv", true) || path.endsWith(".txt", true)
                ) -> PlaylistLinkKind.DirectFile(url)
            else -> null
        }
    }

    fun parseSpotifyEmbedHtml(html: String): RemotePlaylist? {
        val payload = NEXT_DATA_RE.find(html)?.groupValues?.getOrNull(1) ?: return null
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
        val entity = root["props"]?.jsonObject
            ?.get("pageProps")?.jsonObject
            ?.get("state")?.jsonObject
            ?.get("data")?.jsonObject
            ?.get("entity")?.jsonObject ?: return null
        val title = entity["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Spotify Playlist" }
        val seen = HashSet<String>()
        val entries = entity["trackList"]?.jsonArray.orEmpty().mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["title"]?.jsonPrimitive?.contentOrNull?.replace('\u00A0', ' ')?.trim().orEmpty()
            val artist = obj["subtitle"]?.jsonPrimitive?.contentOrNull?.replace('\u00A0', ' ')?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val q = if (artist.isBlank()) name else "$artist - $name"
            if (!seen.add(q.lowercase())) return@mapNotNull null
            PlaylistEntry(query = q, title = name, artist = artist)
        }
        val note = if (entries.size >= 95) "Embed Spotify hanya memuat ~100 lagu; ekspor ke .csv untuk 400+ lagu tanpa limit." else null
        return if (entries.isEmpty()) null else RemotePlaylist(title, entries, "Spotify", note)
    }

    fun parseDeezerTracksPage(raw: String): Pair<List<PlaylistEntry>, String?> {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyList<PlaylistEntry>() to null
        val arr = root["data"]?.jsonArray ?: root["tracks"]?.jsonObject?.get("data")?.jsonArray ?: return emptyList<PlaylistEntry>() to null
        val entries = arr.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val q = if (artist.isBlank()) name else "$artist - $name"
            PlaylistEntry(query = q, title = name, artist = artist)
        }
        val next = root["next"]?.jsonPrimitive?.contentOrNull
        return entries to next
    }

    fun parseDeezerPlaylistJson(raw: String): RemotePlaylist? {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val title = root["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Deezer Playlist" }
        val seen = HashSet<String>()
        val entries = parseDeezerTracksPage(raw).first.filter { seen.add(it.query.lowercase()) }
        return if (entries.isEmpty()) null else RemotePlaylist(title, entries, "Deezer")
    }

    fun parseAppleMusicHtml(html: String): RemotePlaylist? {
        for (match in LD_JSON_RE.findAll(html)) {
            val block = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val obj = runCatching { json.parseToJsonElement(block).jsonObject }.getOrNull() ?: continue
            val tracks = obj["track"]?.jsonArray ?: continue
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Apple Music Playlist" }
            val seen = HashSet<String>()
            val entries = tracks.mapNotNull { el ->
                val t = el.jsonObject
                val name = t["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val by = t["byArtist"]?.let { ba ->
                    runCatching { ba.jsonArray.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull }.getOrNull()
                        ?: runCatching { ba.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                }.orEmpty().trim()
                if (name.isBlank()) return@mapNotNull null
                val q = if (by.isBlank()) name else "$by - $name"
                if (!seen.add(q.lowercase())) return@mapNotNull null
                PlaylistEntry(query = q, title = name, artist = by)
            }
            if (entries.isNotEmpty()) {
                return RemotePlaylist(title, entries, "Apple Music")
            }
        }
        return null
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
            .build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "Gagal mengambil playlist (${resp.code})" }
            val body = resp.body ?: error("Respons playlist kosong")
            val bytes = body.byteStream().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    check(total <= MAX_BYTES) { "Respons playlist terlalu besar (>32 MB)" }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            return String(bytes, Charsets.UTF_8)
        }
    }

    suspend fun fetchRemote(rawUrl: String): Result<Pair<PlaylistLinkKind, RemotePlaylist?>> = withContext(Dispatchers.IO) {
        runCatching {
            val kind = classifyLink(rawUrl)
                ?: error("Link tidak didukung. Gunakan link playlist YouTube Music, Spotify, Deezer, Apple Music, atau URL .m3u8/.csv.")
            when (kind) {
                is PlaylistLinkKind.YouTube -> kind to null
                is PlaylistLinkKind.Spotify -> {
                    val html = fetchText("https://open.spotify.com/embed/playlist/${kind.playlistId}")
                    val parsed = parseSpotifyEmbedHtml(html) ?: error("Playlist Spotify tidak bisa dibaca (pastikan publik).")
                    kind to parsed
                }
                is PlaylistLinkKind.Deezer -> {
                    val metaRaw = fetchText("https://api.deezer.com/playlist/${kind.playlistId}")
                    val title = runCatching {
                        json.parseToJsonElement(metaRaw).jsonObject["title"]?.jsonPrimitive?.contentOrNull?.trim()
                    }.getOrNull().orEmpty().ifBlank { "Deezer Playlist" }
                    val seenQ = HashSet<String>()
                    val seenUrls = HashSet<String>()
                    val allEntries = mutableListOf<PlaylistEntry>()
                    var nextUrl: String? = "https://api.deezer.com/playlist/${kind.playlistId}/tracks?limit=100"
                    while (nextUrl != null && seenUrls.add(nextUrl)) {
                        val pageRaw = runCatching { fetchText(nextUrl) }.getOrNull() ?: break
                        val (pageItems, next) = parseDeezerTracksPage(pageRaw)
                        for (entry in pageItems) {
                            if (seenQ.add(entry.query.lowercase())) allEntries.add(entry)
                        }
                        nextUrl = next
                    }
                    if (allEntries.isEmpty()) {
                        val fallback = parseDeezerPlaylistJson(metaRaw) ?: error("Playlist Deezer kosong atau privat.")
                        kind to fallback
                    } else {
                        kind to RemotePlaylist(title, allEntries, "Deezer")
                    }
                }
                is PlaylistLinkKind.AppleMusic -> {
                    val html = fetchText(kind.url)
                    val parsed = parseAppleMusicHtml(html) ?: error("Playlist Apple Music tidak terbaca (pastikan publik atau gunakan ekspor .csv).")
                    kind to parsed
                }
                is PlaylistLinkKind.DirectFile -> {
                    val text = fetchText(kind.url)
                    val entries = parsePlaylistEntries(text)
                    check(entries.isNotEmpty()) { "Tidak ada judul lagu ditemukan di link file tersebut." }
                    kind to RemotePlaylist("Playlist URL", entries, "Link")
                }
            }
        }
    }

    suspend fun resolveEntriesToTracks(
        entries: List<PlaylistEntry>,
        api: InnerTubeClient,
        onProgress: (done: Int, total: Int, matched: Int) -> Unit,
        onBatch: (items: List<TrackItem>, isFirstBatch: Boolean) -> Unit
    ): Int {
        val seen = HashSet<String>()
        val batch = mutableListOf<TrackItem>()
        var matched = 0
        var firstBatch = true
        val total = entries.size
        entries.forEachIndexed { idx, entry ->
            val hit = if (!entry.videoId.isNullOrBlank()) {
                TrackItem(
                    title = entry.title.ifBlank { entry.query },
                    artist = entry.artist,
                    duration = entry.duration,
                    videoId = entry.videoId
                )
            } else {
                var found = api.search(entry.query).getOrNull()
                    ?.flatMap { it.items }
                    ?.firstOrNull { it.isSong && it.videoId.isNotBlank() }
                if (found == null) {
                    delay(350)
                    found = api.search(entry.query).getOrNull()
                        ?.flatMap { it.items }
                        ?.firstOrNull { it.isSong && it.videoId.isNotBlank() }
                }
                found
            }
            if (hit != null && seen.add(hit.videoId)) {
                matched += 1
                batch.add(hit)
                if ((firstBatch && batch.size >= 15) || batch.size >= 40) {
                    onBatch(batch.toList(), firstBatch)
                    batch.clear()
                    firstBatch = false
                }
            }
            if ((idx + 1) % 5 == 0 || idx + 1 == total) {
                onProgress(idx + 1, total, matched)
            }
        }
        if (batch.isNotEmpty()) {
            onBatch(batch.toList(), firstBatch)
        }
        return matched
    }
}
