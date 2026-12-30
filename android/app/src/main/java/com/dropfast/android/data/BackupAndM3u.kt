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

fun parseM3u(content: String): List<String> {
    val queries = mutableListOf<String>()
    val lines = content.lineSequence().toList()
    var titleCol = -1
    var artistCol = -1
    var csvHeaderSeen = false
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith("#EXTINF:")) {
            val title = trimmed.substringAfter(',', "").trim()
            if (title.length >= 2 && queries.none { it.equals(title, ignoreCase = true) }) {
                queries.add(title)
            }
        } else if (!trimmed.startsWith('#') && !trimmed.contains("://") && trimmed.contains(',')) {
            val cols = parseCsvFields(trimmed)
            if (!csvHeaderSeen) {
                val low = cols.map { it.lowercase() }
                val tIdx = low.indexOfFirst { it == "title" || it == "track name" || it == "track" || it == "song" }
                val aIdx = low.indexOfFirst { it == "artist" || it == "artist name(s)" || it == "artist name" || it == "artists" }
                if (tIdx >= 0) {
                    titleCol = tIdx
                    artistCol = aIdx
                    csvHeaderSeen = true
                    continue
                }
            }
            val q = if (csvHeaderSeen && titleCol in cols.indices) {
                val t = cols[titleCol]
                val a = if (artistCol in cols.indices) cols[artistCol] else ""
                if (a.isNotBlank()) "$a - $t" else t
            } else {
                cols.take(2).filter { it.isNotBlank() }.joinToString(" - ")
            }.trim()
            if (q.length >= 2 && queries.none { it.equals(q, ignoreCase = true) }) {
                queries.add(q)
            }
        } else if (!trimmed.startsWith('#') && !trimmed.contains("://")) {
            val stem = trimmed
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
            if (stem.length >= 2 && queries.none { it.equals(stem, ignoreCase = true) }) {
                queries.add(stem)
            }
        }
        if (queries.size >= 60) break
    }
    return queries.take(60)
}
