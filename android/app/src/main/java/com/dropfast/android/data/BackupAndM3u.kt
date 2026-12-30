package com.dropfast.android.data

import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.DEFAULT_HIGH_SHELF_HZ
import com.dropfast.android.model.DEFAULT_LOW_SHELF_HZ
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SavedEqPreset
import com.dropfast.android.model.TrackItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val version: Int = 1,
    val liked: List<TrackItem> = emptyList(),
    val history: List<TrackItem> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val soundSpeed: Float = 1.0f,
    val soundReverb: Float = 0.0f,
    val soundFilter: Float = 1.0f,
    val soundLofi: Boolean = false,
    val sound8d: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val customBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val eqLowShelfDb: Float = 0f,
    val eqLowShelfHz: Float = DEFAULT_LOW_SHELF_HZ,
    val eqHighShelfDb: Float = 0f,
    val eqHighShelfHz: Float = DEFAULT_HIGH_SHELF_HZ,
    val eqPreampTrimDb: Float = 0f,
    val stereoBalance: Float = 0f,
    val savedEqPresets: List<SavedEqPreset> = emptyList(),
    val accentTheme: AccentTheme = AccentTheme.PEARL,
    val lyricStyle: LyricStyle = LyricStyle.KINETIC,
    val blockAiMusic: Boolean = true,
    val quizBestScore: Int = 0,
    val quizTotalPoints: Int = 0
)

private val backupJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
}

fun exportBackupJson(lib: PersistedLibrary): String {
    val data = BackupData(
        version = 1,
        liked = lib.liked,
        history = lib.history,
        searchHistory = lib.searchHistory,
        soundSpeed = lib.soundSpeed,
        soundReverb = lib.soundReverb,
        soundFilter = lib.soundFilter,
        soundLofi = lib.soundLofi,
        sound8d = lib.sound8d,
        eqPreset = lib.eqPreset,
        customBandsDb = lib.customBandsDb,
        eqLowShelfDb = lib.eqLowShelfDb,
        eqLowShelfHz = lib.eqLowShelfHz,
        eqHighShelfDb = lib.eqHighShelfDb,
        eqHighShelfHz = lib.eqHighShelfHz,
        eqPreampTrimDb = lib.eqPreampTrimDb,
        stereoBalance = lib.stereoBalance,
        savedEqPresets = lib.savedEqPresets,
        accentTheme = lib.accentTheme,
        lyricStyle = lib.lyricStyle,
        blockAiMusic = lib.blockAiMusic,
        quizBestScore = lib.quizBestScore,
        quizTotalPoints = lib.quizTotalPoints
    )
    return backupJson.encodeToString(data)
}

fun importBackupJson(raw: String): Result<BackupData> = runCatching {
    backupJson.decodeFromString(BackupData.serializer(), raw)
}

fun csvCell(raw: String): String {
    val clean = raw.replace("\r", " ").replace("\n", " ").trim()
    return if (clean.contains(',') || clean.contains('"')) "\"${clean.replace("\"", "\"\"")}\"" else clean
}

fun exportM3u8(tracks: List<TrackItem>): String {
    val unique = tracks.filter { it.isSong }.distinctBy { it.videoId }
    return buildString {
        appendLine("#EXTM3U")
        for (t in unique) {
            val sec = (t.parsedDurationMs() / 1000L).coerceAtLeast(0L)
            val label = if (t.displayArtist.isNotBlank()) "${t.displayArtist} - ${t.title}" else t.title
            appendLine("#EXTINF:$sec,${label.replace("\r", " ").replace("\n", " ").trim()}")
            appendLine("https://music.youtube.com/watch?v=${t.videoId}")
        }
    }
}

fun exportCsv(tracks: List<TrackItem>): String {
    val unique = tracks.filter { it.isSong }.distinctBy { it.videoId }
    return buildString {
        appendLine("Title,Artist,Duration,URL")
        for (t in unique) {
            val url = "https://music.youtube.com/watch?v=${t.videoId}"
            appendLine("${csvCell(t.title)},${csvCell(t.displayArtist)},${csvCell(t.duration)},${csvCell(url)}")
        }
    }
}

private fun parseCsvFields(line: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                cur.append('"')
                i += 1
            }
            ch == '"' -> inQuotes = !inQuotes
            ch == ',' && !inQuotes -> {
                out.add(cur.toString().trim())
                cur.clear()
            }
            else -> cur.append(ch)
        }
        i += 1
    }
    out.add(cur.toString().trim())
    return out
}

data class PlaylistEntry(
    val query: String,
    val videoId: String? = null,
    val title: String = "",
    val artist: String = "",
    val duration: String = ""
)

fun extractYoutubeVideoId(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val lower = trimmed.lowercase()
    if (!lower.contains("youtube.com/") && !lower.contains("youtu.be/")) return null
    val after = when {
        "v=" in trimmed -> trimmed.substringAfter("v=")
        "youtu.be/" in trimmed -> trimmed.substringAfter("youtu.be/")
        else -> return null
    }
    val id = after.takeWhile { it.isLetterOrDigit() || it == '_' || it == '-' }
    return if (id.length == 11) id else null
}

fun parsePlaylistEntries(content: String): List<PlaylistEntry> {
    val entries = mutableListOf<PlaylistEntry>()
    val seenQueries = HashSet<String>()
    val seenIds = HashSet<String>()
    var titleCol = -1
    var artistCol = -1
    var durationCol = -1
    var urlCol = -1
    var csvHeaderSeen = false
    var pendingMeta: Triple<String, String, String>? = null

    fun flushPending() {
        val meta = pendingMeta ?: return
        pendingMeta = null
        val q = if (meta.second.isNotBlank()) "${meta.second} - ${meta.first}" else meta.first
        if (q.length >= 2 && seenQueries.add(q.lowercase())) {
            entries.add(PlaylistEntry(query = q, title = meta.first, artist = meta.second, duration = meta.third))
        }
    }

    for (line in content.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith("#EXTINF:")) {
            flushPending()
            val body = trimmed.removePrefix("#EXTINF:")
            val secs = body.substringBefore(',').trim().toLongOrNull() ?: 0L
            val dur = if (secs > 0L) {
                if (secs >= 3600L) "%d:%02d:%02d".format(secs / 3600L, (secs % 3600L) / 60L, secs % 60L)
                else "%d:%02d".format(secs / 60L, secs % 60L)
            } else ""
            val label = body.substringAfter(',', "").trim()
            if (label.length >= 2) {
                val (artist, title) = if (" - " in label) {
                    label.substringBefore(" - ").trim() to label.substringAfter(" - ").trim()
                } else {
                    "" to label
                }
                pendingMeta = Triple(title, artist, dur)
            }
        } else if (!trimmed.contains(',') && extractYoutubeVideoId(trimmed) != null) {
            val vid = extractYoutubeVideoId(trimmed)!!
            if (seenIds.add(vid)) {
                val meta = pendingMeta ?: Triple(vid, "", "")
                pendingMeta = null
                val q = if (meta.second.isNotBlank()) "${meta.second} - ${meta.first}" else meta.first
                seenQueries.add(q.lowercase())
                entries.add(PlaylistEntry(query = q, videoId = vid, title = meta.first, artist = meta.second, duration = meta.third))
            } else {
                pendingMeta = null
            }
        } else if (!trimmed.startsWith('#') && trimmed.contains(',')) {
            val cols = parseCsvFields(trimmed)
            if (!csvHeaderSeen) {
                val low = cols.map { it.lowercase() }
                val tIdx = low.indexOfFirst { it == "title" || it == "track name" || it == "track" || it == "song" }
                val aIdx = low.indexOfFirst { it == "artist" || it == "artist name(s)" || it == "artist name" || it == "artists" }
                val dIdx = low.indexOfFirst { it == "duration" || it == "duration (ms)" || it == "length" }
                val uIdx = low.indexOfFirst { it == "url" || it == "uri" || it == "link" || it == "track uri" }
                if (tIdx >= 0) {
                    titleCol = tIdx
                    artistCol = aIdx
                    durationCol = dIdx
                    urlCol = uIdx
                    csvHeaderSeen = true
                    continue
                }
            }
            val title = if (csvHeaderSeen && titleCol in cols.indices) cols[titleCol].trim() else cols.getOrNull(0)?.trim().orEmpty()
            val artist = if (csvHeaderSeen && artistCol in cols.indices) cols[artistCol].trim() else cols.getOrNull(1)?.trim().orEmpty()
            val dur = if (csvHeaderSeen && durationCol in cols.indices) cols[durationCol].trim() else ""
            val vid = (if (csvHeaderSeen && urlCol in cols.indices) extractYoutubeVideoId(cols[urlCol]) else null)
                ?: cols.firstNotNullOfOrNull { extractYoutubeVideoId(it) }
            val q = when {
                artist.isNotBlank() && title.isNotBlank() -> if (csvHeaderSeen) "$artist - $title" else "$title - $artist"
                title.isNotBlank() -> title
                else -> artist
            }.trim()
            if (vid != null) {
                if (seenIds.add(vid)) {
                    seenQueries.add(q.lowercase())
                    entries.add(PlaylistEntry(query = q, videoId = vid, title = title.ifBlank { vid }, artist = artist, duration = dur))
                }
            } else if (q.length >= 2 && seenQueries.add(q.lowercase())) {
                entries.add(PlaylistEntry(query = q, title = title, artist = artist, duration = dur))
            }
        } else if (!trimmed.startsWith('#') && !trimmed.contains("://")) {
            flushPending()
            val stem = trimmed
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
            if (stem.length >= 2 && seenQueries.add(stem.lowercase())) {
                entries.add(PlaylistEntry(query = stem, title = stem))
            }
        } else if (!trimmed.startsWith('#')) {
            flushPending()
        }
    }
    flushPending()
    return entries
}

fun parseM3u(content: String): List<String> = parsePlaylistEntries(content).map { it.query }
