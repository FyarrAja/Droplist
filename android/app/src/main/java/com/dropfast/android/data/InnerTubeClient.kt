package com.dropfast.android.data

import com.dropfast.android.model.LyricLine
import com.dropfast.android.model.LyricsData
import com.dropfast.android.model.SectionBlock
import com.dropfast.android.model.StreamInfo
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.WallpaperHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

class InnerTubeClient(private val store: DropfastStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var visitorData: String = store.state.value.visitorData

    private val streamCache = object : LinkedHashMap<String, Pair<Long, StreamInfo>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, StreamInfo>>?): Boolean {
            return size > 24
        }
    }

    private val searchCache = object : LinkedHashMap<String, Pair<Long, List<SectionBlock>>>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<SectionBlock>>>?): Boolean {
            return size > 20
        }
    }

    private val playCountRegex = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([KMBkmb])\\s*(?:plays?|views?|putaran|ditonton)?")
    private val aiTokenRegex = Regex("\\b(suno|ai)\\b\\s*(cover|ver|remix|gen)")

    private val videoCache = object : LinkedHashMap<String, Pair<Long, String>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, String>>?): Boolean {
            return size > 24
        }
    }

    companion object {
        private const val ORIGIN = "https://music.youtube.com"
        private const val MUSIC_API = "https://music.youtube.com/youtubei/v1/"
        private const val WEB_SEARCH_API = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val SUGGEST_API = "https://suggestqueries.google.com/complete/search"
        private const val PLAYER_API = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val VISITOR_API = "https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false"
        private const val WEB_VERSION = "2.20260707.00.00"
        private const val WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        private const val REMIX_VERSION = "1.20260707.12.00"
        private const val REMIX_CLIENT_ID = "67"
        private const val LYRICS_CLIENT = "ANDROID_MUSIC"
        private const val LYRICS_VERSION = "7.21.50"
        private const val LYRICS_CLIENT_ID = "21"
        private const val LYRICS_UA = "com.google.android.apps.youtube.music/7.21.50 (Linux; U; Android 14) gzip"
        private const val PLAYER_CLIENT_ID = "101"
        private const val PLAYER_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        private const val IOS_CLIENT_ID = "5"
        private const val IOS_VERSION = "20.10.4"
        private const val IOS_PLAYER_UA =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val LRCLIB_UA = "DropfastAndroid/1.0"
        private const val URL_TTL_MS = 2 * 60 * 60 * 1000L
        private const val WALLPAPER_MAX_BYTES = 20L * 1024L * 1024L
        private val PREFERRED_ITAGS = setOf(774, 251, 141, 140)
        private val ALLOWED_WALLHAVEN_HOSTS = setOf("wallhaven.cc", "w.wallhaven.cc", "th.wallhaven.cc")
    }

    fun invalidateStream(videoId: String) {
        synchronized(streamCache) { streamCache.remove(videoId) }
    }

    fun clearStreamCache() {
        synchronized(streamCache) { streamCache.clear() }
    }

    private fun isRegionalHomeSkip(item: TrackItem): Boolean {
        val text = "${item.title} ${item.subtitle}".lowercase()
        val kws = listOf(
            "koplo", "campursari", "dangdut", "jawa", "sholawat", "denny caknan",
            "happy asmara", "guyon waton", "ndarboy", "ndx a.k.a", "niken salindry",
            "gilga sahid", "masdddho", "bella bonitta", "difarina indra", "lavora",
            "thailand edit", "dj thailand", "remix thailand", "jedag jedug", "funkot",
            "breakbeat", "sound horeg", "horeg", "brewog", "slow bass", "full bass",
            "bass glerr", "geboy", "jarang pulang", "olandrys", "dj viral", "dj tiktok",
            "dj remix", "dj kane", "dj slow", "mengkece", "wali songo", "negoro angin", "ning umi laila",
            "pengenku", "mendung tanpo", "rungkad", "satru", "cundamani", "nembe"
        )
        return kws.any { text.contains(it) } || Regex("\\bjj\\b").containsMatchIn(text)
    }

    suspend fun home(): Result<List<SectionBlock>> = withContext(Dispatchers.IO) {
        runCatching {
            val sections = mutableListOf<SectionBlock>()
            // Curated global indie/R&B shelf matching desktop Dropfast (Search remains unrestricted for any song).
            runCatching {
                val queries = listOf("Daniel Caesar" to 5, "Rex Orange County" to 5, "JVKE" to 5, "SZA" to 5)
                val groups = coroutineScope {
                    queries.map { (q, take) ->
                        async {
                            runCatching {
                                val resp = musicPost("search", buildJsonObject {
                                    put("query", q)
                                    put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==")
                                })
                                parseSections(resp).flatMap { it.items }
                                    .filter { it.isSong && (!store.state.value.blockAiMusic || !isLikelyAiSong(it)) }
                                    .distinctBy { it.videoId }
                                    .take(take)
                            }.getOrDefault(emptyList())
                        }
                    }.map { it.await() }
                }
                val mixed = mutableListOf<TrackItem>()
                val seen = mutableSetOf<String>()
                val maxLen = groups.maxOfOrNull { it.size } ?: 0
                for (row in 0 until maxLen) {
                    for (g in groups) {
                        g.getOrNull(row)?.let { item -> if (seen.add(item.videoId)) mixed.add(item) }
                    }
                }
                if (mixed.isNotEmpty()) {
                    sections.add(SectionBlock("Pilihan Indie & R&B", mixed, isCards = true))
                }
            }
            runCatching {
                val homeResp = musicPost("browse", buildJsonObject { put("browseId", "FEmusic_home") })
                val blockAi = store.state.value.blockAiMusic
                val filtered = parseSections(homeResp).mapNotNull { sec ->
                    val kept = sec.items.filterNot { (blockAi && isLikelyAiSong(it)) || isRegionalHomeSkip(it) }
                    if (kept.isEmpty()) null else sec.copy(items = kept)
                }
                sections.addAll(filtered)
            }
            if (sections.size < 2) {
                runCatching {
                    val expResp = musicPost("browse", buildJsonObject { put("browseId", "FEmusic_explore") })
                    val blockAi = store.state.value.blockAiMusic
                    val filtered = parseSections(expResp).mapNotNull { sec ->
                        val kept = sec.items.filterNot { (blockAi && isLikelyAiSong(it)) || isRegionalHomeSkip(it) }
                        if (kept.isEmpty()) null else sec.copy(items = kept)
                    }
                    sections.addAll(filtered)
                }
            }
            sections.distinctBy { it.title to (it.items.firstOrNull()?.key ?: "") }
        }
    }

    suspend fun search(query: String): Result<List<SectionBlock>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isBlank()) return@runCatching emptyList()
            val cacheKey = clean.lowercase()
            val now = System.currentTimeMillis()
            synchronized(searchCache) {
                searchCache[cacheKey]?.let { (ts, cached) ->
                    if (now - ts < 10L * 60L * 1000L) return@runCatching cached
                }
            }
            coroutineScope {
                val cleanLow = clean.lowercase()
                val wantsRemix = queryWantsRemix(cleanLow)
                val allowMix = wantsRemix || cleanLow.let { it.contains("playlist") || it.contains("full album") || it.contains("compilation") || it.contains("nonstop") }
                val allowAi = cleanLow.let { it.contains("ai") || it.contains("suno") || it.contains("udio") }

                val allDef = async {
                    runCatching { parseSections(musicPost("search", buildJsonObject { put("query", clean) })) }.getOrDefault(emptyList())
                }
                val songsDef = async {
                    runCatching {
                        val resp = musicPost("search", buildJsonObject {
                            put("query", clean)
                            put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==")
                        })
                        parseSections(resp).flatMap { it.items }
                            .filter { it.isSong }
                            .distinctBy { it.videoId }
                    }.getOrDefault(emptyList())
                }
                val videosDef = async {
                    runCatching {
                        val resp = musicPost("search", buildJsonObject {
                            put("query", clean)
                            put("params", "EgWKAQIQAWoKEAkQBRAKEAMQBA==")
                        })
                        parseSections(resp).flatMap { it.items }
                            .filter { it.isSong }
                            .distinctBy { it.videoId }
                    }.getOrDefault(emptyList())
                }
                val webVideosDef = async {
                    runCatching { webSearchVideos(clean) }.getOrDefault(emptyList())
                }
                val albumsDef = async {
                    runCatching {
                        val resp = musicPost("search", buildJsonObject {
                            put("query", clean)
                            put("params", "EgWKAQIYAWoKEAkQBRAKEAMQBA==")
                        })
                        parseSections(resp).flatMap { it.items }.filter { !it.isSong && it.browseId.isNotBlank() }.distinctBy { it.browseId }
                    }.getOrDefault(emptyList())
                }
                val playlistsDef = async {
                    runCatching {
                        val resp = musicPost("search", buildJsonObject {
                            put("query", clean)
                            put("params", "EgWKAQIoAWoKEAkQBRAKEAMQBA==")
                        })
                        parseSections(resp).flatMap { it.items }.filter { !it.isSong && it.browseId.isNotBlank() }.distinctBy { it.browseId }
                    }.getOrDefault(emptyList())
                }

                val allSections = allDef.await()
                val songs = rankSongsByRelevanceAndPlays(clean, songsDef.await(), allowAi = allowAi, allowMix = allowMix)
                val seenIds = mutableSetOf<String>()
                val mergedVideos = (videosDef.await() + webVideosDef.await())
                    .filter { it.isSong && (allowAi || !isLikelyAiSong(it, allowMix = allowMix)) && seenIds.add(it.videoId) }
                val albums = albumsDef.await()
                val playlists = playlistsDef.await()

                val out = mutableListOf<SectionBlock>()
                val topCard = allSections.firstOrNull { it.title.equals("Hasil teratas", true) }
                if (topCard != null) {
                    val keptTop = topCard.items.filterNot { it.isSong && !allowAi && isLikelyAiSong(it, allowMix = allowMix) }.take(4)
                    if (keptTop.isNotEmpty()) out.add(topCard.copy(items = keptTop))
                }

                val topIds = out.flatMap { it.items }.filter { it.isSong }.map { it.videoId }.toSet()
                val songList = songs.filterNot { it.videoId in topIds }.take(15)
                val songIds = songList.map { it.videoId }.toSet()
                val videoList = mergedVideos.filterNot { it.videoId in topIds || (!wantsRemix && it.videoId in songIds) }.take(20)

                if (wantsRemix) {
                    if (videoList.isNotEmpty()) out.add(SectionBlock("Video & Remix", videoList, isCards = false))
                    if (songList.isNotEmpty()) out.add(SectionBlock("Lagu", songList.filterNot { it.videoId in videoList.map { v -> v.videoId }.toSet() }, isCards = false))
                } else {
                    if (songList.isNotEmpty()) out.add(SectionBlock("Lagu", songList, isCards = false))
                    if (videoList.isNotEmpty()) out.add(SectionBlock("Video & Remix", videoList, isCards = false))
                }
                val blocked = mutableSetOf("hasil teratas", "lagu", "songs", "video & remix")
                var extraCount = 0
                allSections.forEach { sec ->
                    if (extraCount >= 3) return@forEach
                    val name = sec.title.ifBlank { "Hasil" }
                    val low = name.lowercase()
                    if (low !in blocked && sec.items.isNotEmpty()) {
                        val kept = sec.items
                            .filterNot { it.isSong && !allowAi && isLikelyAiSong(it, allowMix = allowMix) }
                            .take(10)
                        if (kept.isNotEmpty()) {
                            out.add(sec.copy(title = name, items = kept))
                            blocked.add(low)
                            extraCount += 1
                        }
                    }
                }
                if (albums.isNotEmpty() && "albums" !in blocked && "album" !in blocked) {
                    out.add(SectionBlock("Album", albums.take(10), isCards = true))
                }
                if (playlists.isNotEmpty() && "playlists" !in blocked && "playlist" !in blocked) {
                    out.add(SectionBlock("Playlist", playlists.take(10), isCards = true))
                }
                if (out.isNotEmpty()) {
                    synchronized(searchCache) { searchCache[cacheKey] = now to out }
                }
                out
            }
        }
    }

    private fun queryWantsRemix(q: String): Boolean {
        val markers = listOf(
            "remix", "edit", "mashup", "bootleg", "sped up", "slowed", "reverb",
            "nightcore", "breakbeat", "jedag", "funkot", "flip", "mix", "cover",
            "live", "acoustic", "instrumental", "8d", "karaoke", "bass", "extended",
            "vip", "nonstop"
        )
        return markers.any { q.contains(it) } || Regex("\\bdj\\b").containsMatchIn(q)
    }

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        runCatching {
            val url = SUGGEST_API.toHttpUrl().newBuilder()
                .addQueryParameter("client", "firefox")
                .addQueryParameter("ds", "yt")
                .addQueryParameter("q", clean)
                .build()
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", WEB_UA)
                .build()
            val client = http.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                val items = arr.getOrNull(1)?.jsonArray ?: return@use emptyList()
                val seen = mutableSetOf<String>()
                items.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    .filter { it.isNotBlank() && seen.add(it.lowercase()) }
                    .take(6)
            }
        }.getOrDefault(emptyList())
    }

    private fun webSearchVideos(query: String): List<TrackItem> {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("query", query)
            put("params", "EgIQAQ==")
        }
        val req = Request.Builder()
            .url(WEB_SEARCH_API)
            .post(body.toString().toRequestBody(mediaType))
            .header("User-Agent", WEB_UA)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val resp = executeJson(req)
        val out = mutableListOf<TrackItem>()
        val seen = mutableSetOf<String>()
        collectWebVideos(resp, seen, out)
        return out
    }

    private fun collectWebVideos(el: JsonElement, seen: MutableSet<String>, out: MutableList<TrackItem>) {
        when (el) {
            is JsonArray -> el.forEach { collectWebVideos(it, seen, out) }
            is JsonObject -> {
                val vr = el["videoRenderer"] as? JsonObject
                if (vr != null) {
                    val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val title = extractText(vr["title"])
                    if (vid.isNotBlank() && title.isNotBlank() && seen.add(vid)) {
                        val channel = extractText(vr["ownerText"])
                            .ifBlank { extractText(vr["longBylineText"]) }
                            .ifBlank { extractText(vr["shortBylineText"]) }
                        val views = extractText(vr["shortViewCountText"])
                        val dur = extractText(vr["lengthText"])
                        val sub = listOf(channel, views).filter { it.isNotBlank() }.joinToString(" • ")
                        out.add(
                            TrackItem(
                                title = title,
                                subtitle = sub,
                                artist = channel,
                                duration = dur,
                                thumb = bestThumb(vr["thumbnail"]),
                                videoId = vid
                            )
                        )
                    }
                } else {
                    el.values.forEach { collectWebVideos(it, seen, out) }
                }
            }
            else -> Unit
        }
    }

    private fun parsePlayCount(subtitle: String): Double {
        val m = playCountRegex.find(subtitle) ?: return 0.0
        val num = m.groupValues[1].toDoubleOrNull() ?: return 0.0
        return when (m.groupValues[2].uppercase()) {
            "B" -> num * 1_000_000_000.0
            "M" -> num * 1_000_000.0
            "K" -> num * 1_000.0
            else -> num
        }
    }

    private fun isLikelyAiSong(item: TrackItem, allowMix: Boolean = false): Boolean {
        val titleLow = item.title.lowercase()
        val subLow = item.subtitle.lowercase()
        val text = "$titleLow $subLow"
        val aiTokens = listOf(
            "ai cover", "ai version", "ai generated", "ai-generated", "a.i. generated", "aigenerated",
            "ai music", "ai-music", "aimusic", "ai song", "ai songs", "ai voice", "voice ai",
            "ai remix", "ai vocal", "ai vocalist", "ai singer", "ai artist", "ai band", "ai track",
            "ai beat", "ai lofi", "ai jazz", "ai pop", "ai rock", "ai ballad", "ai radio",
            "ai soul", "ai r&b", "ai chill", "ai blues", "ai funk", "ai country", "ai indie", "ai hits",
            "ai slop", "a.i. cover", "cover ai", "cover by ai", "lagu ai", "musik ai",
            "buatan ai", "ciptaan ai", "versi ai", "made with ai", "made by ai",
            "created with ai", "created by ai", "generated by ai", "powered by ai",
            "(ai)", "[ai]", "| ai", "by ai", "feat. ai", "suno ai", "suno.com", "suno.ai",
            "udio ai", "udio.com", "rvc cover", "so-vits", "riffusion", "mureka", "musicgen",
            "作業用bgm", "洋楽playlist", "エモい", "カフェbgm", "夜ドライブ", "work and study",
            "background music", "morning coffee music", "bedroom playlist", "cozy vibes",
            "female vocal r&b", "chill vibes playlist", "relaxing songs for a cozy"
        )
        if (aiTokens.any { text.contains(it) } || aiTokenRegex.containsMatchIn(text)) return true

        // Catch Suno/Udio content-farm uploads disguised as SEO-stuffed playlists or hour-long tracks.
        if (!allowMix) {
            if (item.isSong && item.parsedDurationMs() > 12L * 60L * 1000L) return true
            if (item.isSong && (titleLow.contains("playlist") || titleLow.contains("bgm") || titleLow.contains("rnb mix"))) return true
            if (titleLow.count { it == ',' } >= 3 || titleLow.count { it == '|' } >= 2) return true
            val farmTags = listOf("chill r&b", "moody r&b", "smooth r&b", "late night r&b", "cozy music", "relaxing music", "study music", "sleep music", "lounge r&b", "dark romance playlist", "r&b soul playlist", "nyc", "brooklyn night", "after hours")
            if (farmTags.count { text.contains(it) } >= 2) return true
        }
        return false
    }

    private fun rankSongsByRelevanceAndPlays(
        query: String,
        songs: List<TrackItem>,
        allowAi: Boolean = false,
        allowMix: Boolean = false
    ): List<TrackItem> {
        val q = query.lowercase().trim()
        val filtered = if (allowAi) songs else songs.filterNot { isLikelyAiSong(it, allowMix = allowMix) }
        val pool = if (filtered.isNotEmpty()) filtered else songs.filterNot { it.isSong && !allowMix && it.parsedDurationMs() > 15L * 60L * 1000L }
        val variants = listOf("sped up", "slowed", "reverb", "nightcore", "8d audio", "karaoke", "instrumental", "remix", "chinese version", "holiday remix", "cover")
        val requestedVariants = variants.filter { q.contains(it) }
        return pool.sortedByDescending { item ->
            val t = item.title.lowercase().trim()
            val sub = item.subtitle.lowercase()
            var score = 0.0
            when {
                t == q -> score += 1000.0
                t.startsWith(q) -> score += 450.0
                t.contains(q) -> score += 200.0
                sub.contains(q) -> score += 90.0
            }
            val plays = parsePlayCount(item.subtitle)
            if (plays > 0.0) {
                score += kotlin.math.log10(plays + 1.0) * 90.0
                if (plays < 1500.0) score -= 180.0
            }
            for (v in variants) {
                if (v !in requestedVariants && (t.contains("($v") || t.contains(" $v"))) {
                    score -= 220.0
                }
            }
            score
        }
    }

    suspend fun browse(browseId: String): Result<Pair<String, List<TrackItem>>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = musicPost("browse", buildJsonObject { put("browseId", browseId) })
            val title = findHeaderTitle(resp).ifBlank { "Koleksi" }
            val out = mutableListOf<TrackItem>()
            out.addAll(parseSections(resp).flatMap { it.items }.filter { it.isSong })
            val seenTokens = HashSet<String>()
            var token = findContinuation(resp)
            while (!token.isNullOrBlank() && seenTokens.add(token)) {
                val next = runCatching {
                    musicPost(
                        "browse",
                        buildJsonObject { put("continuation", token) },
                        queryParams = mapOf("ctoken" to token, "continuation" to token, "type" to "next")
                    )
                }.getOrNull() ?: break
                out.addAll(parseSections(next).flatMap { it.items }.filter { it.isSong })
                token = findContinuation(next)
            }
            title to out.distinctBy { it.videoId }
        }
    }

    suspend fun radio(seed: TrackItem, allowRegional: Boolean = false): Result<List<TrackItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = musicPost(
                "next",
                buildJsonObject {
                    put("videoId", seed.videoId)
                    put("playlistId", "RDAMVM${seed.videoId}")
                    put("isAudioOnly", true)
                }
            )
            val blockAi = store.state.value.blockAiMusic
            val raw = parseSections(resp).flatMap { it.items }
                .filter { it.isSong && (!blockAi || !isLikelyAiSong(it)) && (allowRegional || !isRegionalHomeSkip(it)) }
                .distinctBy { it.videoId }
            smartOrderRadio(seed, raw, maxCount = 22)
        }
    }

    fun isRegionalTrack(item: TrackItem): Boolean = isRegionalHomeSkip(item)

    suspend fun likedFromAccount(): Result<List<TrackItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (store.state.value.cookieHeader.isBlank()) return@runCatching emptyList()
            var resp = musicPost("browse", buildJsonObject { put("browseId", "VLLM") })
            val out = mutableListOf<TrackItem>()
            out.addAll(parseSections(resp).flatMap { it.items }.filter { it.isSong })
            val seenTokens = HashSet<String>()
            var token = findContinuation(resp)
            while (!token.isNullOrBlank() && seenTokens.add(token)) {
                val next = runCatching {
                    musicPost(
                        "browse",
                        buildJsonObject { put("continuation", token) },
                        queryParams = mapOf("ctoken" to token, "continuation" to token, "type" to "next")
                    )
                }.getOrNull() ?: break
                out.addAll(parseSections(next).flatMap { it.items }.filter { it.isSong })
                token = findContinuation(next)
            }
            out.distinctBy { it.videoId }
        }
    }

    suspend fun accountCollections(): Result<List<TrackItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (store.state.value.cookieHeader.isBlank()) return@runCatching emptyList()
            val out = mutableListOf<TrackItem>()
            for (browseId in listOf("FEmusic_liked_playlists", "FEmusic_liked_albums", "FEmusic_library_corpus_artists")) {
                runCatching {
                    val resp = musicPost("browse", buildJsonObject { put("browseId", browseId) })
                    val items = parseSections(resp).flatMap { it.items }.filter { !it.isSong && it.browseId.isNotBlank() }
                    out.addAll(items)
                }
            }
            out.distinctBy { it.browseId }
        }
    }

    suspend fun editableAccountPlaylists(): Result<List<TrackItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (store.state.value.cookieHeader.isBlank()) return@runCatching emptyList()
            val resp = musicPost("browse", buildJsonObject { put("browseId", "FEmusic_liked_playlists") })
            parseSections(resp)
                .flatMap { it.items }
                .filter { !it.isSong && it.browseId.startsWith("VL") && it.browseId != "VLLM" && it.browseId != "VLSE" }
                .distinctBy { it.browseId }
        }
    }

    suspend fun addToPlaylist(playlistBrowseId: String, videoId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(store.state.value.cookieHeader.isNotBlank()) { "Login akun YouTube Music dulu" }
            require(videoId.isNotBlank()) { "ID lagu tidak valid" }
            val playlistId = playlistBrowseId.removePrefix("VL").trim()
            require(playlistId.isNotBlank()) { "ID playlist tidak valid" }
            val payload = buildJsonObject {
                put("playlistId", playlistId)
                put("actions", JsonArray(listOf(buildJsonObject {
                    put("action", "ACTION_ADD_VIDEO")
                    put("addedVideoId", videoId)
                })))
            }
            musicPost("browse/edit_playlist", payload)
            Unit
        }
    }

    suspend fun createPlaylist(title: String, firstVideoId: String = ""): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(store.state.value.cookieHeader.isNotBlank()) { "Login akun YouTube Music dulu" }
            val clean = title.trim()
            require(clean.isNotBlank()) { "Nama playlist tidak boleh kosong" }
            val payload = buildJsonObject {
                put("title", clean)
                put("description", "")
                put("privacyStatus", "PRIVATE")
                if (firstVideoId.isNotBlank()) {
                    put("videoIds", JsonArray(listOf(JsonPrimitive(firstVideoId))))
                }
            }
            val resp = musicPost("playlist/create", payload)
            val id = resp["playlistId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (id.isBlank()) error("Playlist gagal dibuat")
            "VL$id"
        }
    }

    suspend fun rate(videoId: String, liked: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (store.state.value.cookieHeader.isBlank() || videoId.isBlank()) return@runCatching
            val endpoint = if (liked) "like/like" else "like/removelike"
            musicPost(endpoint, buildJsonObject { putJsonObject("target") { put("videoId", videoId) } })
            Unit
        }
    }

    suspend fun syncAccountProfile(): Pair<String, String>? = withContext(Dispatchers.IO) {
        val cookie = store.state.value.cookieHeader
        if (cookie.isBlank()) return@withContext null
        runCatching {
            val resp = musicPost("account/account_menu", buildJsonObject {})
            val header = findElement(resp, "activeAccountHeaderRenderer") as? JsonObject
            val name = header?.let { extractText(it["accountName"]) }.orEmpty()
                .ifBlank { findString(resp, "accountName") }
            val photo = header?.let { bestThumb(it["accountPhoto"]) }.orEmpty()
                .ifBlank { bestThumb(findElement(resp, "accountPhoto")) }
            if (name.isBlank() && photo.isBlank()) null else (name to photo)
        }.getOrNull()
    }

    suspend fun searchWallpapers(
        query: String,
        categories: String,
        page: Int = 1,
        portrait: Boolean = true
    ): Result<List<WallpaperHit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                fun fetch(ratios: String): List<WallpaperHit> {
                    val cats = if (categories.length == 3 && categories.all { it == '0' || it == '1' }) categories else "111"
                    val urlBuilder = "https://wallhaven.cc/api/v1/search".toHttpUrl().newBuilder()
                        .addQueryParameter("q", query.trim())
                        .addQueryParameter("categories", cats)
                        .addQueryParameter("purity", "100")
                        .addQueryParameter("ratios", ratios)
                        .addQueryParameter("atleast", if (portrait) "720x1280" else "1280x720")
                        .addQueryParameter("page", page.coerceAtLeast(1).toString())
                    if (query.isBlank()) {
                        urlBuilder.addQueryParameter("sorting", "toplist")
                        urlBuilder.addQueryParameter("topRange", "1M")
                    } else {
                        urlBuilder.addQueryParameter("sorting", "relevance")
                    }
                    val req = Request.Builder()
                        .url(urlBuilder.build())
                        .header("Referer", "https://wallhaven.cc/")
                        .build()
                    val root = executeJson(req)
                    val arr = root["data"] as? JsonArray ?: return emptyList()
                    return arr.mapNotNull { el ->
                        val item = el as? JsonObject ?: return@mapNotNull null
                        val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        if (!id.all { it.isLetterOrDigit() }) return@mapNotNull null
                        val thumbs = item["thumbs"]?.jsonObject
                        // Wallhaven thumbs.large is always a 300x200 landscape crop; original preserves portrait framing.
                        val thumb = (thumbs?.get("original") ?: thumbs?.get("large") ?: thumbs?.get("small"))
                            ?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val full = item["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        if (!isSafeWallhavenUrl(thumb) || !isSafeWallhavenUrl(full)) return@mapNotNull null
                        val res = item["resolution"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        WallpaperHit(id = id, thumbUrl = thumb, fullUrl = full, resolution = res)
                    }.take(18)
                }
                if (portrait) {
                    fetch("9x16,9x18,10x16,9x20").ifEmpty { fetch("portrait") }
                } else {
                    fetch("16x9,16x10")
                }
            }
        }

    suspend fun downloadWallpaper(url: String, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(isSafeWallhavenUrl(url)) { "URL wallpaper tidak diizinkan" }
            val req = Request.Builder()
                .url(url)
                .header("Referer", "https://wallhaven.cc/")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Wallpaper HTTP ${resp.code}")
                val body = resp.body ?: error("Body kosong")
                val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
                var total = 0L
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > WALLPAPER_MAX_BYTES) {
                                tmp.delete()
                                error("Ukuran wallpaper melebihi batas 20 MB")
                            }
                            output.write(buf, 0, read)
                        }
                    }
                }
                if (destFile.exists()) destFile.delete()
                if (!tmp.renameTo(destFile)) {
                    tmp.copyTo(destFile, overwrite = true)
                    tmp.delete()
                }
                destFile
            }
        }
    }

    private fun isSafeWallhavenUrl(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        uri.scheme.equals("https", true) && uri.host?.lowercase() in ALLOWED_WALLHAVEN_HOSTS
    }.getOrDefault(false)

    suspend fun resolveStream(
        videoId: String,
        forceRefresh: Boolean = false,
        useFallbackClient: Boolean = false
    ): Result<StreamInfo> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh && !useFallbackClient) {
                synchronized(streamCache) {
                    val cached = streamCache[videoId]
                    if (cached != null && System.currentTimeMillis() - cached.first < URL_TTL_MS) {
                        return@withContext Result.success(cached.second)
                    }
                }
            }
            runCatching {
                var lastReason = ""
                val candidates: List<() -> Pair<JsonObject, String>> = if (useFallbackClient) {
                    listOf(
                        { callIosPlayer(videoId) to IOS_PLAYER_UA },
                        { callPlayer(videoId) to PLAYER_UA },
                        { callAuthedRemixPlayer(videoId) to WEB_UA }
                    )
                } else {
                    listOf(
                        { callPlayer(videoId) to PLAYER_UA },
                        { callIosPlayer(videoId) to IOS_PLAYER_UA },
                        { callAuthedRemixPlayer(videoId) to WEB_UA }
                    )
                }
                var resolved: StreamInfo? = null
                for ((attemptIdx, fetch) in candidates.withIndex()) {
                    if (attemptIdx == 2 && store.state.value.cookieHeader.isBlank()) continue
                    val firstTry = runCatching { fetch() }.getOrNull() ?: continue
                    val (resp, ua) = firstTry
                    val stream = extractAudioStream(resp, ua)
                    if (stream != null) {
                        resolved = stream
                        break
                    }
                    lastReason = resp["playabilityStatus"]?.jsonObject?.get("reason")?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (attemptIdx == 0 && !useFallbackClient) {
                        visitorData = ""
                        val secondTry = runCatching { fetch() }.getOrNull() ?: continue
                        val (retried, rUa) = secondTry
                        val rStream = extractAudioStream(retried, rUa)
                        if (rStream != null) {
                            resolved = rStream
                            break
                        }
                        lastReason = retried["playabilityStatus"]?.jsonObject?.get("reason")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { lastReason }
                    }
                }
                val finalStream = resolved ?: error(lastReason.ifBlank { "Stream audio tidak tersedia" })
                synchronized(streamCache) {
                    streamCache[videoId] = System.currentTimeMillis() to finalStream
                }
                finalStream
            }
        }

    // Finds a lightweight muted video-only MP4 (360p/480p/240p) for the live Lyrics banner (checks track first, then official MV).
    suspend fun resolveMutedVideoUrl(track: TrackItem): String? = withContext(Dispatchers.IO) {
        val cacheKey = track.videoId.ifBlank { return@withContext null }
        synchronized(videoCache) {
            val cached = videoCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.first < URL_TTL_MS) {
                return@withContext cached.second.ifBlank { null }
            }
        }
        val resolved = runCatching {
            fun pickVideoUrl(vid: String): String? {
                val resp = callPlayer(vid)
                val status = resp["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
                if (status != null && status != "OK") return null
                val formats = resp["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray ?: return null
                val mp4Videos = formats.mapNotNull { it as? JsonObject }.filter { f ->
                    val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    mime.startsWith("video/mp4") && !f["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                }
                // Prefer compact hardware-decoded 360p (itag 134), then 480p (135), 240p (133), 144p (160).
                val order = listOf(134, 135, 133, 160)
                val chosen = order.firstNotNullOfOrNull { target ->
                    mp4Videos.firstOrNull { it["itag"]?.jsonPrimitive?.intOrNull == target }
                } ?: mp4Videos.firstOrNull()
                return chosen?.get("url")?.jsonPrimitive?.contentOrNull
            }

            // First try the track's own videoId if it is a music video (skip static audio-only tracks when possible).
            val direct = if (track.subtitle.lowercase().contains("video") || !track.subtitle.lowercase().contains("song")) {
                pickVideoUrl(cacheKey)
            } else null
            if (!direct.isNullOrBlank()) return@runCatching direct

            // Search for the official music video on YouTube Music (Videos filter).
            val query = "${track.title} ${track.displayArtist}".trim()
            val sResp = musicPost("search", buildJsonObject {
                put("query", query)
                put("params", "EgWKAQIQAWoKEAkQBRAKEAMQBA==")
            })
            val candidates = parseSections(sResp).flatMap { it.items }
                .filter { it.isSong && !isLikelyAiSong(it) }
                .take(4)
            val bestMv = candidates.firstOrNull { mv ->
                val t = mv.title.lowercase()
                t.contains(track.title.lowercase().take(12)) && !t.contains("lyrics") && !t.contains("karaoke")
            } ?: candidates.firstOrNull()
            if (bestMv != null) pickVideoUrl(bestMv.videoId) else pickVideoUrl(cacheKey)
        }.getOrNull().orEmpty()

        synchronized(videoCache) {
            videoCache[cacheKey] = System.currentTimeMillis() to resolved
        }
        resolved.ifBlank { null }
    }

    suspend fun lyrics(track: TrackItem, durationSec: Long): Result<LyricsData?> = withContext(Dispatchers.IO) {
        runCatching {
            val yt = runCatching { fetchYoutubeLyrics(track.videoId) }.getOrNull()
            if (yt != null && yt.synced) return@runCatching yt
            val lrc = runCatching { fetchLrclib(track, durationSec) }.getOrNull()
            if (lrc != null && (lrc.synced || yt == null)) lrc else yt
        }
    }

    private fun fetchYoutubeLyrics(videoId: String): LyricsData? {
        val watch = musicPost("next", buildJsonObject { put("videoId", videoId) })
        val tabs = findElement(watch, "tabs")?.jsonArray ?: return null
        val lyricsBrowseId = tabs.mapNotNull { t ->
            val tab = t.jsonObject["tabRenderer"]?.jsonObject ?: return@mapNotNull null
            if (tab["unselectable"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
            tab["endpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
        }.firstOrNull { it.startsWith("MPLY") } ?: return null

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", LYRICS_CLIENT)
                    put("clientVersion", LYRICS_VERSION)
                    put("hl", "en")
                }
            }
            put("browseId", lyricsBrowseId)
        }
        val req = Request.Builder()
            .url("${MUSIC_API}browse?prettyPrint=false")
            .post(body.toString().toRequestBody(mediaType))
            .header("User-Agent", LYRICS_UA)
            .header("X-YouTube-Client-Name", LYRICS_CLIENT_ID)
            .header("X-YouTube-Client-Version", LYRICS_VERSION)
            .build()
        val timedResp = executeJson(req)
        val cues = findElement(timedResp, "timedLyricsData")?.jsonArray
        if (cues != null && cues.isNotEmpty()) {
            val lines = cues.mapNotNull { c ->
                val obj = c.jsonObject
                val start = obj["cueRange"]?.jsonObject?.get("startTimeMilliseconds")?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val text = obj["lyricLine"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                LyricLine(start, text)
            }
            if (lines.isNotEmpty()) {
                val src = findString(timedResp, "sourceMessage")
                return LyricsData(lines, true, src)
            }
        }
        return null
    }

    private fun fetchLrclib(track: TrackItem, durationSec: Long): LyricsData? {
        val rawArtist = track.displayArtist.split(",", "&").firstOrNull()?.trim().orEmpty()
        if (rawArtist.isBlank()) return null
        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", track.title)
            .addQueryParameter("artist_name", rawArtist)
            .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
            .build()
        val direct = runCatching {
            val req = Request.Builder().url(getUrl).header("User-Agent", LRCLIB_UA).build()
            parseLrclib(executeJson(req))
        }.getOrNull()
        if (direct != null && direct.synced) return direct

        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "${track.title} $rawArtist")
            .build()
        val found = runCatching {
            val req = Request.Builder().url(searchUrl).header("User-Agent", LRCLIB_UA).build()
            val arr = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                json.parseToJsonElement(r.body?.string().orEmpty()).jsonArray
            }
            arr.mapNotNull { it as? JsonObject }
                .filter { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
                .filter { e ->
                    val d = e["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
                    durationSec == 0L || abs(d - durationSec) <= 20L
                }
                .minByOrNull { e ->
                    val d = e["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
                    abs(d - durationSec)
                }
                ?.let { parseLrclib(it) }
        }.getOrNull()
        return found ?: direct
    }

    private fun parseLrclib(obj: JsonObject): LyricsData? {
        val syncedRaw = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val lrcRegex = Regex("""^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$""")
        val syncedLines = syncedRaw.lines().mapNotNull { line ->
            val m = lrcRegex.matchEntire(line.trim()) ?: return@mapNotNull null
            val min = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val sec = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val txt = m.groupValues[3].trim().ifEmpty { "♪" }
            LyricLine(min * 60_000L + (sec * 1000.0).roundToLong(), txt)
        }
        if (syncedLines.isNotEmpty()) {
            return LyricsData(syncedLines, true, "lrclib.net")
        }
        val plainRaw = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val plainLines = plainRaw.lines().map { LyricLine(0L, it.trim()) }.filter { it.text.isNotBlank() }
        return if (plainLines.isNotEmpty()) LyricsData(plainLines, false, "lrclib.net") else null
    }

    private fun callPlayer(videoId: String): JsonObject {
        val visitor = ensureVisitor()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "VISIONOS")
                    put("clientVersion", "1.02")
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice17,1")
                    put("osName", "visionOS")
                    put("osVersion", "26.5.23O471")
                    put("hl", "en")
                    put("visitorData", visitor)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val req = Request.Builder()
            .url(PLAYER_API)
            .post(body.toString().toRequestBody(mediaType))
            .header("User-Agent", PLAYER_UA)
            .header("X-YouTube-Client-Name", PLAYER_CLIENT_ID)
            .header("X-YouTube-Client-Version", "1.02")
            .header("X-Goog-Visitor-Id", visitor)
            .build()
        return executeJson(req)
    }

    private fun callIosPlayer(videoId: String): JsonObject {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "IOS")
                    put("clientVersion", IOS_VERSION)
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2")
                    put("osName", "iPhone")
                    put("osVersion", "18.3.2.22D82")
                    put("hl", "en")
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val req = Request.Builder()
            .url(PLAYER_API)
            .post(body.toString().toRequestBody(mediaType))
            .header("User-Agent", IOS_PLAYER_UA)
            .header("X-YouTube-Client-Name", IOS_CLIENT_ID)
            .header("X-YouTube-Client-Version", IOS_VERSION)
            .build()
        return executeJson(req)
    }

    private fun callAuthedRemixPlayer(videoId: String): JsonObject {
        return musicPost(
            "player",
            buildJsonObject {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }
        )
    }

    private fun extractAudioStream(resp: JsonObject, ua: String = PLAYER_UA): StreamInfo? {
        val playStatus = resp["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (playStatus != null && playStatus != "OK") return null
        val formats = resp["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray ?: return null
        val candidates = formats.mapNotNull { it as? JsonObject }.filter { f ->
            val itag = f["itag"]?.jsonPrimitive?.intOrNull ?: return@filter false
            itag in PREFERRED_ITAGS && !f["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        }
        if (candidates.isEmpty()) return null

        val preferredTrackId = candidates.maxByOrNull { f ->
            val track = f["audioTrack"]?.jsonObject
            val isDefault = track?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull == true
            val isOrig = track?.get("displayName")?.jsonPrimitive?.contentOrNull?.lowercase()?.contains("original") == true
            val noDrc = f["xtags"]?.jsonPrimitive?.contentOrNull?.contains("drc=1") != true
            (if (isOrig) 4 else 0) + (if (isDefault) 2 else 0) + (if (noDrc) 1 else 0)
        }?.get("audioTrack")?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull

        val filtered = if (preferredTrackId != null) {
            candidates.filter { it["audioTrack"]?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull == preferredTrackId }
                .ifEmpty { candidates }
        } else candidates

        fun pickItag(itag: Int) = filtered
            .filter { it["itag"]?.jsonPrimitive?.intOrNull == itag }
            .maxByOrNull { f -> if (f["xtags"]?.jsonPrimitive?.contentOrNull?.contains("drc=1") != true) 1 else 0 }

        val bestOpus = pickItag(774) ?: pickItag(251)
        val bestAac = pickItag(141) ?: pickItag(140)
        val preferHq = store.state.value.preferHighQuality
        val chosen = if (preferHq) (bestOpus ?: bestAac) else (bestAac ?: bestOpus)
        if (chosen == null) return null
        val url = chosen["url"]?.jsonPrimitive?.contentOrNull ?: return null
        val itag = chosen["itag"]?.jsonPrimitive?.intOrNull ?: 251
        val durMs = chosen["approxDurationMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val loudnessDb = chosen["loudnessDb"]?.jsonPrimitive?.doubleOrNull
            ?: resp["playerConfig"]?.jsonObject?.get("audioConfig")?.jsonObject?.get("loudnessDb")?.jsonPrimitive?.doubleOrNull
        val gain = if (loudnessDb != null && loudnessDb.isFinite() && loudnessDb > 0.0) {
            10.0.pow((-loudnessDb * 0.35) / 20.0).toFloat().coerceIn(0.78f, 1.0f)
        } else 1f
        val fallback = if (chosen == bestOpus) bestAac?.get("url")?.jsonPrimitive?.contentOrNull else bestOpus?.get("url")?.jsonPrimitive?.contentOrNull
        return StreamInfo(
            url = url,
            itag = itag,
            durationMs = durMs,
            isOpus = itag == 251 || itag == 774,
            loudnessGain = gain,
            userAgent = ua,
            visitorData = visitorData,
            fallbackUrl = fallback
        )
    }

    private fun ensureVisitor(): String {
        if (visitorData.isNotBlank()) return visitorData
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", "en")
                }
            }
        }
        val req = Request.Builder().url(VISITOR_API).post(body.toString().toRequestBody(mediaType)).build()
        val resp = executeJson(req)
        val v = resp["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (v.isNotBlank()) {
            visitorData = v
            store.setVisitorData(v)
        }
        return visitorData
    }

    private fun musicPost(
        endpoint: String,
        payload: JsonObject,
        queryParams: Map<String, String> = emptyMap()
    ): JsonObject {
        val merged = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", REMIX_VERSION)
                    put("hl", "en")
                    put("gl", store.state.value.homeRegion.ifBlank { "ID" })
                }
            }
            for ((k, v) in payload) put(k, v)
        }
        val urlBuilder = "${MUSIC_API}${endpoint}".toHttpUrl().newBuilder()
            .addQueryParameter("prettyPrint", "false")
        for ((k, v) in queryParams) urlBuilder.addQueryParameter(k, v)

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .post(merged.toString().toRequestBody(mediaType))
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-YouTube-Client-Name", REMIX_CLIENT_ID)
            .header("X-YouTube-Client-Version", REMIX_VERSION)
        val cookie = store.state.value.cookieHeader
        if (cookie.isNotBlank()) {
            val authHeader = sapisidHashHeader(cookie)
            reqBuilder.header("Cookie", cookie)
            if (authHeader != null) reqBuilder.header("Authorization", authHeader)
            reqBuilder.header("X-Origin", ORIGIN)
            reqBuilder.header("X-Goog-AuthUser", "0")
        }
        return executeJson(reqBuilder.build())
    }

    private fun sapisidHashHeader(cookie: String): String? {
        val map = cookie.split(";").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
        }.toMap()
        val sapisid = map["SAPISID"] ?: map["__Secure-3PAPISID"] ?: map["__Secure-1PAPISID"] ?: return null
        val ts = System.currentTimeMillis() / 1000L
        val raw = "$ts $sapisid $ORIGIN"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$hex"
    }

    private fun executeJson(req: Request): JsonObject {
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val text = resp.body?.string().orEmpty()
            return json.parseToJsonElement(text).jsonObject
        }
    }

    private fun findContinuation(node: JsonElement): String? {
        val data = findElement(node, "nextContinuationData") as? JsonObject
        data?.get("continuation")?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        val contItem = findElement(node, "continuationCommand") as? JsonObject
        return contItem?.get("token")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun parseSections(root: JsonObject): List<SectionBlock> {
        val out = mutableListOf<SectionBlock>()
        collectSections(root, out)
        return out.filter { it.items.isNotEmpty() }
    }

    private fun collectSections(el: JsonElement, out: MutableList<SectionBlock>) {
        when (el) {
            is JsonArray -> el.forEach { collectSections(it, out) }
            is JsonObject -> {
                for ((k, v) in el) {
                    when (k) {
                        "musicCarouselShelfRenderer", "musicShelfRenderer", "musicPlaylistShelfRenderer", "musicCardShelfRenderer", "gridRenderer" -> {
                            val obj = v as? JsonObject ?: continue
                            val sec = parseShelf(k, obj)
                            if (sec.items.isNotEmpty()) out.add(sec)
                        }
                        "playlistPanelVideoRenderer" -> {
                            val obj = v as? JsonObject ?: continue
                            parseItem(obj)?.let { item ->
                                val last = out.lastOrNull()
                                if (last != null && last.title.isEmpty()) {
                                    out[out.lastIndex] = last.copy(items = last.items + item)
                                } else {
                                    out.add(SectionBlock("", listOf(item)))
                                }
                            }
                        }
                        else -> collectSections(v, out)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun parseShelf(kind: String, node: JsonObject): SectionBlock {
        val contents = (node["contents"] as? JsonArray) ?: (node["items"] as? JsonArray) ?: JsonArray(emptyList())
        val items = mutableListOf<TrackItem>()
        var isCards = false

        if (kind == "musicCardShelfRenderer") {
            parseCardTop(node)?.let { items.add(it) }
        }
        for (entry in contents) {
            val eo = entry as? JsonObject ?: continue
            val twoRow = eo["musicTwoRowItemRenderer"] as? JsonObject
            if (twoRow != null) {
                isCards = true
                parseItem(twoRow)?.let { items.add(it) }
                continue
            }
            val listRow = eo["musicResponsiveListItemRenderer"] as? JsonObject
            if (listRow != null) {
                parseItem(listRow)?.let { items.add(it) }
            }
        }
        val title = when (kind) {
            "musicCardShelfRenderer" -> "Hasil teratas"
            "musicCarouselShelfRenderer", "gridRenderer" -> {
                val h = node["header"]?.jsonObject
                extractText(h?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject?.get("title"))
                    .ifBlank { extractText(h?.get("gridHeaderRenderer")?.jsonObject?.get("title")) }
            }
            else -> extractText(node["title"])
        }
        return SectionBlock(title, items, isCards)
    }

    private fun parseCardTop(node: JsonObject): TrackItem? {
        val title = extractText(node["title"]).ifBlank { return null }
        val subtitle = extractText(node["subtitle"])
        val videoId = findNestedString(node, listOf("onTap", "watchEndpoint", "videoId"))
            .ifBlank { findNestedString(node, listOf("title", "runs", "0", "navigationEndpoint", "watchEndpoint", "videoId")) }
        val browseId = findNestedString(node, listOf("onTap", "browseEndpoint", "browseId"))
            .ifBlank { findNestedString(node, listOf("title", "runs", "0", "navigationEndpoint", "browseEndpoint", "browseId")) }
        if (videoId.isBlank() && browseId.isBlank()) return null
        return TrackItem(
            title = title,
            subtitle = subtitle,
            thumb = bestThumb(node["thumbnail"]),
            videoId = videoId,
            browseId = browseId,
            isArtist = videoId.isBlank() && browseId.startsWith("UC")
        )
    }

    private fun parseItem(node: JsonObject): TrackItem? {
        if (node.containsKey("videoId") && node.containsKey("shortBylineText")) {
            val vid = node["videoId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val title = extractText(node["title"])
            if (vid.isBlank() || title.isBlank()) return null
            val artist = extractText(node["shortBylineText"]).substringBefore(" • ")
            val dur = extractText(node["lengthText"])
            return TrackItem(title = title, subtitle = artist, artist = artist, duration = dur, thumb = bestThumb(node["thumbnail"]), videoId = vid)
        }

        if (node.containsKey("thumbnailRenderer")) {
            val title = extractText(node["title"])
            val subtitle = extractText(node["subtitle"])
            val videoId = findNestedString(node, listOf("navigationEndpoint", "watchEndpoint", "videoId"))
            val browseId = findNestedString(node, listOf("navigationEndpoint", "browseEndpoint", "browseId"))
            if (title.isBlank() || (videoId.isBlank() && browseId.isBlank())) return null
            return TrackItem(
                title = title,
                subtitle = subtitle,
                thumb = bestThumb(node["thumbnailRenderer"]),
                videoId = videoId,
                browseId = browseId,
                isArtist = videoId.isBlank() && browseId.startsWith("UC")
            )
        }

        val flex = node["flexColumns"]?.jsonArray ?: return null
        val col0 = flex.getOrNull(0)?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject?.get("text")
        val col1 = flex.getOrNull(1)?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject?.get("text")
        val title = extractText(col0)
        val subtitle = extractText(col1)
        val fixed = node["fixedColumns"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("musicResponsiveListItemFixedColumnRenderer")?.jsonObject?.get("text")
        val duration = extractText(fixed).ifBlank {
            subtitle.split(" • ").lastOrNull()?.takeIf { it.contains(':') && it.all { c -> c.isDigit() || c == ':' } }.orEmpty()
        }
        val videoId = findNestedString(node, listOf("playlistItemData", "videoId"))
            .ifBlank { findNestedString(node, listOf("overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint", "videoId")) }
            .ifBlank { findNestedString(node, listOf("flexColumns", "0", "musicResponsiveListItemFlexColumnRenderer", "text", "runs", "0", "navigationEndpoint", "watchEndpoint", "videoId")) }
        val browseId = findNestedString(node, listOf("navigationEndpoint", "browseEndpoint", "browseId"))
            .ifBlank { findNestedString(node, listOf("flexColumns", "0", "musicResponsiveListItemFlexColumnRenderer", "text", "runs", "0", "navigationEndpoint", "browseEndpoint", "browseId")) }
        if (title.isBlank() || (videoId.isBlank() && browseId.isBlank())) return null
        return TrackItem(
            title = title,
            subtitle = subtitle,
            duration = duration,
            thumb = bestThumb(node["thumbnail"]),
            videoId = videoId,
            browseId = browseId,
            isArtist = videoId.isBlank() && browseId.startsWith("UC")
        )
    }

    private fun findHeaderTitle(root: JsonObject): String {
        for (k in listOf("musicResponsiveHeaderRenderer", "musicImmersiveHeaderRenderer", "musicDetailHeaderRenderer", "musicVisualHeaderRenderer")) {
            val h = findElement(root, k) as? JsonObject ?: continue
            val t = extractText(h["title"])
            if (t.isNotBlank()) return t
        }
        return ""
    }

    private fun bestThumb(el: JsonElement?): String {
        if (el == null) return ""
        val thumbs = findElement(el, "thumbnails") as? JsonArray ?: return ""
        var raw = thumbs.mapNotNull { (it as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull }
            .lastOrNull().orEmpty().trim()
        if (raw.startsWith("//")) raw = "https:$raw"
        if (raw.contains("googleusercontent.com")) {
            val eqIdx = raw.lastIndexOf('=')
            val base = if (eqIdx > 0) raw.substring(0, eqIdx) else raw
            return "$base=w1200-h1200-l95-rj"
        }
        return raw
    }

    private fun extractText(el: JsonElement?): String {
        if (el == null) return ""
        if (el is JsonPrimitive) return el.contentOrNull.orEmpty()
        val obj = el as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.joinToString("") { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty() }
    }

    private fun findElement(node: JsonElement, key: String): JsonElement? {
        when (node) {
            is JsonArray -> for (c in node) findElement(c, key)?.let { return it }
            is JsonObject -> {
                node[key]?.let { return it }
                for (v in node.values) findElement(v, key)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    private fun findString(node: JsonElement, key: String): String {
        val el = findElement(node, key) ?: return ""
        return extractText(el)
    }

    private fun findNestedString(node: JsonElement, path: List<String>): String {
        var cur: JsonElement = node
        for (p in path) {
            cur = when (cur) {
                is JsonObject -> cur[p] ?: return ""
                is JsonArray -> cur.getOrNull(p.toIntOrNull() ?: return "") ?: return ""
                else -> return ""
            }
        }
        return (cur as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}
