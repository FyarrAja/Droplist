package com.dropfast.android.model

import kotlinx.serialization.Serializable

@Serializable
data class TrackItem(
    val title: String,
    val subtitle: String = "",
    val artist: String = "",
    val duration: String = "",
    val thumb: String = "",
    val videoId: String = "",
    val browseId: String = "",
    val isArtist: Boolean = false
) {
    val isSong: Boolean get() = videoId.isNotBlank()
    val key: String get() = videoId.ifBlank { browseId }
    val displayArtist: String
        get() = artist.ifBlank {
            subtitle.split(" • ")
                .firstOrNull { p ->
                    val t = p.trim()
                    t.isNotBlank() && !t.equals("Song", true) && !t.equals("Video", true) && !t.equals("Single", true) && !t.equals("null", true)
                } ?: subtitle
        }

    fun parsedDurationMs(): Long {
        val parts = duration.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }
}

@Serializable
data class SectionBlock(
    val title: String,
    val items: List<TrackItem>,
    val isCards: Boolean = false
)

@Serializable
data class LyricLine(
    val timeMs: Long,
    val text: String
)

@Serializable
data class LyricsData(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val source: String = ""
)

@Serializable
data class StreamInfo(
    val url: String,
    val itag: Int,
    val durationMs: Long,
    val isOpus: Boolean,
    val loudnessGain: Float = 1f,
    val userAgent: String = "",
    val visitorData: String = "",
    val fallbackUrl: String? = null
)

@Serializable
enum class RepeatMode {
    OFF, ALL, ONE
}

@Serializable
enum class BackdropMode(val label: String) {
    ARTWORK("Artwork"),
    AURORA("Aurora"),
    OCEAN("Ocean"),
    ROSE("Rose"),
    GRAPHITE("Graphite"),
    IMAGE("Wallpaper")
}

data class WallpaperHit(
    val id: String,
    val thumbUrl: String,
    val fullUrl: String,
    val resolution: String
)

data class WallpaperGenre(
    val label: String,
    val query: String,
    val categories: String
)

val WALLPAPER_GENRES = listOf(
    WallpaperGenre("Dark", "dark", "111"),
    WallpaperGenre("Minimal", "minimalist", "111"),
    WallpaperGenre("Cyberpunk", "cyberpunk", "111"),
    WallpaperGenre("City", "city night", "100"),
    WallpaperGenre("Space", "space", "100"),
    WallpaperGenre("Nature", "landscape", "100"),
    WallpaperGenre("Lofi", "lofi", "111"),
    WallpaperGenre("Abstract", "abstract", "100"),
    WallpaperGenre("Anime", "", "010"),
    WallpaperGenre("All", "", "111")
)

// Exact Dropfast desktop 7-band profiles from tubefast/src/player.rs
val EQ_BAND_LABELS = listOf("50", "110", "280", "1k", "3.2k", "7.5k", "12.5k")

@Serializable
enum class EqPreset(val label: String, val gainsDb: List<Float>, val preampDb: Float) {
    AUTO("Auto", listOf(2.2f, 1.9f, -1.6f, 0.2f, 1.8f, 1.6f, 2.2f), -0.4f),
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f),
    HIFI("Hi-Fi", listOf(3.8f, 3.0f, -2.0f, 0.2f, 2.4f, 2.6f, 3.6f), -0.8f),
    BASS("Bass", listOf(5.2f, 4.2f, -2.2f, -0.2f, 1.4f, 1.4f, 2.0f), -1.0f),
    VOCAL("Vocal", listOf(-1.4f, -0.2f, -2.4f, 2.8f, 3.8f, 2.2f, 1.6f), -0.6f),
    WARM("Warm", listOf(3.2f, 2.8f, 1.0f, 0.6f, -1.2f, -2.2f, -2.8f), -0.4f),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f)
}

@Serializable
enum class SoundStyle(
    val label: String,
    val subtitle: String,
    val eqPreset: EqPreset,
    val bassBoost: Boolean,
    val spatial: Boolean,
    val speed: Float,
    val reverb: Float,
    val lofi: Boolean,
    val orbit8d: Boolean
) {
    ORIGINAL("Original", "Neutral source", EqPreset.FLAT, false, false, 1.0f, 0.0f, false, false),
    HEAVY_BASS("Heavy Bass", "Deep punch", EqPreset.BASS, true, false, 1.0f, 0.0f, false, false),
    CLEAR("Clear", "Crisp vocals", EqPreset.VOCAL, false, false, 1.0f, 0.0f, false, false),
    GENTLE("Gentle", "Warm soft", EqPreset.WARM, false, false, 1.0f, 0.08f, false, false),
    CONCERT("Concert", "Wide hall", EqPreset.HIFI, false, true, 1.0f, 0.36f, false, false),
    SPATIAL_8D("8D Orbit", "Moving stage", EqPreset.HIFI, false, true, 1.0f, 0.18f, false, true),
    LO_FI("Lo-Fi", "Tape warmth", EqPreset.WARM, false, false, 0.96f, 0.24f, true, false),
    SLOWED_REVERB("Slowed+", "Dreamy reverb", EqPreset.WARM, true, true, 0.86f, 0.44f, false, false),
    SPED_UP("Sped Up", "Fast energy", EqPreset.HIFI, false, false, 1.14f, 0.0f, false, false),
    NIGHTCORE("Nightcore", "High & brisk", EqPreset.VOCAL, false, false, 1.22f, 0.05f, false, false)
}

@Serializable
enum class AccentTheme(val label: String, val colorHex: Long) {
    PEARL("Pearl", 0xFFEEEEF0L),
    COVER("Cover", 0xFFC8D4FFL),
    OCEAN("Ocean", 0xFF5BA8F7L),
    EMERALD("Emerald", 0xFF52C992L),
    AMBER("Amber", 0xFFF0BA58L),
    ROSE("Rose", 0xFFEC7BA2L),
    VIOLET("Violet", 0xFFB38BFFL),
    CORAL("Coral", 0xFFF2846EL),
    SKY("Sky", 0xFF66D2E6L)
}

@Serializable
enum class LyricStyle(val label: String) {
    STACKED("Stacked"),
    KINETIC("Kinetic"),
    SPLIT("Split")
}

@Serializable
enum class TransitionMode(val label: String, val defaultSecs: Int) {
    SMOOTH("Halus", 6),
    CLUB("Klub", 4),
    LOFI("Lo-Fi", 5),
    QUICK("Cepat", 2)
}

@Serializable
enum class MashupBlendMode(val label: String) {
    A_VOCAL_B_BASS("Vokal A · Bass B"),
    BALANCED("Imbang"),
    B_VOCAL_A_BASS("Vokal B · Bass A")
}

@Serializable
data class SavedMashup(
    val id: String,
    val title: String,
    val trackA: TrackItem,
    val trackB: TrackItem,
    val offsetASecs: Int = 0,
    val offsetBSecs: Int = 0,
    val speedA: Float = 1.0f,
    val speedB: Float = 1.0f,
    val balance: Float = 0.5f,
    val blendMode: MashupBlendMode = MashupBlendMode.A_VOCAL_B_BASS
)

@Serializable
data class CustomMixRule(
    val autoMode: Boolean = true,
    val mode: TransitionMode = TransitionMode.SMOOTH,
    val durationSecs: Int = 6,
    val cueInSecs: Int = 0,
    val outroOffsetSecs: Int = 0,
    val targetTrack: TrackItem? = null
)

@Serializable
data class PersistedLibrary(
    val liked: List<TrackItem> = emptyList(),
    val history: List<TrackItem> = emptyList(),
    val savedCollections: List<TrackItem> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val searchPlayedHistory: List<TrackItem> = emptyList(),
    val accountLiked: List<TrackItem> = emptyList(),
    val accountCollections: List<TrackItem> = emptyList(),
    val lastQueue: List<TrackItem> = emptyList(),
    val lastIndex: Int = -1,
    val lastPositionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val eqPreset: EqPreset = EqPreset.AUTO,
    val customBandsDb: List<Float> = listOf(0.8f, 0.4f, -0.6f, 0.2f, 0.7f, 0.5f, 0.8f),
    val bassBoost: Boolean = false,
    val bassStrength: Int = 400,
    val spatialAudio: Boolean = false,
    val soundStyle: SoundStyle = SoundStyle.ORIGINAL,
    val soundSpeed: Float = 1.0f,
    val soundReverb: Float = 0.0f,
    val soundFilter: Float = 1.0f,
    val soundLofi: Boolean = false,
    val sound8d: Boolean = false,
    val soundBypass: Boolean = false,
    val transitionMode: TransitionMode = TransitionMode.SMOOTH,
    val automixSecs: Int = 6,
    val autoMixEnabled: Boolean = true,
    val autoMixSmart: Boolean = true,
    val mixCueInSecs: Int = 0,
    val mixOutroOffsetSecs: Int = 0,
    val customMixRules: Map<String, CustomMixRule> = emptyMap(),
    val savedMashups: List<SavedMashup> = emptyList(),
    val accentTheme: AccentTheme = AccentTheme.PEARL,
    val lyricStyle: LyricStyle = LyricStyle.KINETIC,
    val blockAiMusic: Boolean = true,
    val stopOnClose: Boolean = false,
    val normalizeVolume: Boolean = true,
    val preferHighQuality: Boolean = true,
    val autoRadio: Boolean = true,
    val quizBestScore: Int = 0,
    val quizTotalPoints: Int = 0,
    val relayUrl: String = "https://dropfast-relay.rscripts-discord-analytics.workers.dev",
    val listenName: String = "",
    val accountName: String = "",
    val accountPhoto: String = "",
    val cookieHeader: String = "",
    val visitorData: String = "",
    val backdropMode: BackdropMode = BackdropMode.ARTWORK,
    val backdropImagePath: String = "",
    val backdropDim: Float = 0.26f,
    val backdropBlur: Boolean = true,
    val backdropAnimate: Boolean = true,
    val activeWallpaperLabel: String = "",
    val homeRegion: String = "US"
) {
    val allLiked: List<TrackItem>
        get() = (liked + accountLiked).distinctBy { it.key }

    val allSaved: List<TrackItem>
        get() = (savedCollections + accountCollections).distinctBy { it.browseId.ifBlank { it.key } }

    fun resolvedBands7(): List<Float> {
        val raw = if (eqPreset == EqPreset.CUSTOM) customBandsDb else eqPreset.gainsDb
        // Gracefully migrate legacy 5-band saves to 7-band desktop layout
        return when {
            raw.size >= 7 -> raw.take(7)
            raw.size == 5 -> listOf(raw[0], (raw[0] + raw[1]) * 0.5f, raw[1], raw[2], raw[3], (raw[3] + raw[4]) * 0.5f, raw[4])
            else -> EqPreset.AUTO.gainsDb
        }
    }
}
