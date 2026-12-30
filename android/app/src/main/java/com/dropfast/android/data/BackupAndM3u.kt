package com.dropfast.android.data

import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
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
    val automixSecs: Int = 6,
    val transitionMode: TransitionMode = TransitionMode.SMOOTH,
    val eqPreset: EqPreset = EqPreset.AUTO,
    val customBandsDb: List<Float> = listOf(0.8f, 0.4f, -0.6f, 0.2f, 0.7f, 0.5f, 0.8f),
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
        automixSecs = lib.automixSecs,
        transitionMode = lib.transitionMode,
        eqPreset = lib.eqPreset,
        customBandsDb = lib.customBandsDb,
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

fun parseM3u(content: String): List<String> {
    val queries = mutableListOf<String>()
    for (line in content.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.startsWith("#EXTINF:")) {
            val title = trimmed.substringAfter(',', "").trim()
            if (title.length >= 2 && queries.none { it.equals(title, ignoreCase = true) }) {
                queries.add(title)
            }
        } else if (trimmed.isNotEmpty() && !trimmed.startsWith('#') && !trimmed.contains("://")) {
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
    }
    return queries.take(40)
}
