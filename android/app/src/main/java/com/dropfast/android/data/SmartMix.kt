package com.dropfast.android.data

import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.MashupBlendMode
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SavedMashup
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode

enum class TrackVibe(val label: String) {
    CLUB("Club"),
    CHILL("Chill"),
    VOCAL("Vokal"),
    HIPHOP("Ritme")
}

data class MixPlan(
    val mode: TransitionMode,
    val durationSecs: Int,
    val cueInSecs: Int,
    val outroOffsetSecs: Int,
    val reason: String,
    val isCustom: Boolean = false
)

enum class LanguageBucket {
    ENGLISH_GLOBAL,
    INDONESIAN,
    CJK,
    HANGUL,
    CYRILLIC,
    ARABIC,
    THAI,
    DEVANAGARI
}

private val ID_WORDS = setOf(
    "aku", "kamu", "kau", "kita", "kami", "cinta", "hati", "rindu", "yang", "dan",
    "tak", "tidak", "bukan", "sudah", "udah", "belum", "lagi", "tapi", "sama", "dengan",
    "untuk", "ini", "itu", "pada", "masih", "hanya", "saja", "aja", "bisa", "biar",
    "jadi", "mau", "ingin", "harus", "sampai", "selalu", "sendiri", "pernah", "waktu",
    "cerita", "tanpa", "malam", "senja", "hujan", "pergi", "kembali", "salah", "jatuh",
    "suka", "sayang", "luka", "tunggu", "menunggu", "terasa", "sepi", "kenangan", "rasa",
    "kasih", "bunga", "jiwa", "dunia", "lagu", "bersama", "bersamamu", "menjadi", "tetap",
    "terlalu", "seperti", "karena", "kalau", "bila", "saat", "tiada", "mengapa", "kenapa",
    "bagaimana", "tentang", "hilang", "pulang", "tenang", "resah", "lara", "duka",
    "bahagia", "jauh", "dekat", "indah", "ruang", "langkah", "nanti", "gak", "nggak",
    "banget", "deh", "dong", "nih", "sih", "ku", "mu", "nya", "di", "ke", "dari",
    "dirimu", "diriku", "sejenak", "terindah", "peluk", "pelukan", "tangis", "airmata",
    "mentari", "rembulan", "asmara", "kekasih", "mantan", "cemburu", "merindu", "seutuhnya",
    "semesta", "melangkah", "terima", "maaf", "pamit", "berhenti", "menanti", "bertahan"
)

private val REGIONAL_KWS = listOf(
    "koplo", "campursari", "dangdut", "jawa", "sholawat", "denny caknan",
    "happy asmara", "guyon waton", "ndarboy", "ndx a.k.a", "niken salindry",
    "gilga sahid", "masdddho", "bella bonitta", "difarina indra", "lavora",
    "thailand edit", "dj thailand", "remix thailand", "jedag jedug", "funkot",
    "breakbeat", "sound horeg", "horeg", "brewog", "slow bass", "full bass",
    "bass glerr", "geboy", "jarang pulang", "olandrys", "dj viral", "dj tiktok",
    "dj remix", "dj kane", "dj slow", "mengkece", "rungkad", "satru", "cundamani", "nembe"
)

private val VARIANT_MARKERS = listOf(
    "remix", "jedag", "slowed", "sped up", "speed up", "nightcore", "8d",
    "karaoke", "instrumental", "mashup", "koplo", "dangdut", "funkot", "live", "cover", "lofi", "lo-fi"
)

private val WORD_REGEX = Regex("[a-z0-9']+")
private val ARTIST_STOP = setOf("the", "and", "feat", "ft", "x", "with", "of", "music", "official", "topic", "song", "video", "single")

fun detectLanguageBucket(title: String, artist: String): LanguageBucket {
    val combined = "$title $artist"
    for (ch in combined) {
        when (ch.code) {
            in 0xAC00..0xD7AF, in 0x1100..0x11FF, in 0x3130..0x318F -> return LanguageBucket.HANGUL
            in 0x3040..0x30FF, in 0x4E00..0x9FFF -> return LanguageBucket.CJK
            in 0x0400..0x04FF -> return LanguageBucket.CYRILLIC
            in 0x0600..0x06FF -> return LanguageBucket.ARABIC
            in 0x0E00..0x0E7F -> return LanguageBucket.THAI
            in 0x0900..0x097F -> return LanguageBucket.DEVANAGARI
        }
    }
    val lower = combined.lowercase()
    if (REGIONAL_KWS.any { lower.contains(it) }) return LanguageBucket.INDONESIAN
    val words = WORD_REGEX.findAll(lower).map { it.value }.toList()
    var idHits = 0
    for (w in words) {
        if (w in ID_WORDS) {
            idHits += 1
            if (idHits >= 2 || (w.length >= 5 && w in ID_WORDS)) return LanguageBucket.INDONESIAN
        }
    }
    return LanguageBucket.ENGLISH_GLOBAL
}

fun variantTags(title: String): Set<String> {
    val lower = title.lowercase()
    return VARIANT_MARKERS.filter { marker ->
        if (marker.contains(' ') || marker.contains('-')) lower.contains(marker)
        else Regex("\\b${Regex.escape(marker)}\\b").containsMatchIn(lower)
    }.toSet()
}

private fun artistTokens(artist: String): Set<String> =
    WORD_REGEX.findAll(artist.lowercase()).map { it.value }.filter { it.length >= 3 && it !in ARTIST_STOP }.toSet()

private fun primaryArtist(track: TrackItem): String =
    track.displayArtist.lowercase().split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()

private fun avoidConsecutiveArtists(items: List<TrackItem>, seedArtist: String = ""): List<TrackItem> {
    val remaining = items.toMutableList()
    val result = mutableListOf<TrackItem>()
    var prevArtist = seedArtist.lowercase().trim()
    while (remaining.isNotEmpty()) {
        val pickIdx = remaining.indexOfFirst { primaryArtist(it) != prevArtist }.takeIf { it >= 0 } ?: 0
        val picked = remaining.removeAt(pickIdx)
        result.add(picked)
        prevArtist = primaryArtist(picked)
    }
    return result
}

fun smartOrderRadio(seed: TrackItem, candidates: List<TrackItem>, maxCount: Int = 20): List<TrackItem> {
    val seedBucket = detectLanguageBucket(seed.title, seed.displayArtist)
    val seedVariants = variantTags(seed.title)
    val seedArtists = artistTokens(seed.displayArtist)
    val seedPrimary = primaryArtist(seed)

    val unique = candidates
        .filter { it.isSong && it.videoId != seed.videoId }
        .distinctBy { it.videoId }

    val scored = unique.mapIndexedNotNull { rank, item ->
        val candVariants = variantTags(item.title)
        val hasUnwantedVariant = candVariants.any { it !in seedVariants && it !in setOf("acoustic") }
        if (hasUnwantedVariant) return@mapIndexedNotNull null
        val bucket = detectLanguageBucket(item.title, item.displayArtist)
        val sameBucket = bucket == seedBucket
        val sharedArtist = artistTokens(item.displayArtist).any { it in seedArtists }
        // YouTube RDAMVM injects unrelated regional/history drift past index ~12, so heavily penalize tail items.
        val rankScore = (28 - rank * 2).coerceAtLeast(-16)
        val artistBonus = if (sharedArtist) 16 else 0
        val bucketScore = if (sameBucket) 22 else -28
        if (!sameBucket && !sharedArtist && rank > 6) return@mapIndexedNotNull null
        Triple(item, rankScore + artistBonus + bucketScore, sameBucket)
    }

    val strict = scored.filter { it.third }.sortedByDescending { it.second }.map { it.first }
    val pool = if (strict.isNotEmpty()) strict else scored.sortedByDescending { it.second }.map { it.first }
    // Lightly shuffle inside tight similarity tiers so rank #24 never jumps to slot #1 right after the seed.
    val tiered = pool.take(maxCount).chunked(5).flatMap { it.shuffled() }
    return avoidConsecutiveArtists(tiered, seedPrimary)
}

fun smartShuffleUpcoming(current: TrackItem?, upcoming: List<TrackItem>): List<TrackItem> {
    if (upcoming.size <= 1) return upcoming
    if (current == null) return avoidConsecutiveArtists(upcoming.shuffled())
    val seedBucket = detectLanguageBucket(current.title, current.displayArtist)
    val seedVariants = variantTags(current.title)
    val (matching, others) = upcoming.partition { item ->
        detectLanguageBucket(item.title, item.displayArtist) == seedBucket &&
            variantTags(item.title).none { it !in seedVariants && it in setOf("remix", "dj", "jedag", "koplo", "dangdut", "nightcore", "slowed", "karaoke") }
    }
    return avoidConsecutiveArtists(matching.shuffled() + others.shuffled(), primaryArtist(current))
}

private val CLUB_VIBE_WORDS = listOf(
    "remix", "dj", "edm", "house", "techno", "trance", "dubstep", "dnb", "breakbeat",
    "funkot", "jedag", "sped up", "speed up", "nightcore", "hyperpop", "club", "bass",
    "rave", "phunk", "phonk", "horeg", "party", "dance", "disco", "bounce"
)

private val CHILL_VIBE_WORDS = listOf(
    "lofi", "lo-fi", "slowed", "acoustic", "piano", "instrumental", "ambient", "sleep",
    "rain", "jazz", "bossa", "ballad", "sad", "calm", "soft", "gentle", "study", "chill",
    "unplugged", "orchestral", "stripped"
)

private val HIPHOP_VIBE_WORDS = listOf(
    "rap", "hip hop", "hip-hop", "trap", "drill", "freestyle", "cypher", "rock",
    "metal", "punk", "hardcore", "grunge", "live"
)

fun detectTrackVibe(track: TrackItem): TrackVibe {
    val hay = "${track.title} ${track.displayArtist} ${track.subtitle}".lowercase()
    val hasWord = { marker: String ->
        if (marker.contains(' ') || marker.contains('-')) hay.contains(marker)
        else Regex("\\b${Regex.escape(marker)}\\b").containsMatchIn(hay)
    }
    return when {
        CLUB_VIBE_WORDS.any(hasWord) -> TrackVibe.CLUB
        CHILL_VIBE_WORDS.any(hasWord) -> TrackVibe.CHILL
        HIPHOP_VIBE_WORDS.any(hasWord) -> TrackVibe.HIPHOP
        else -> TrackVibe.VOCAL
    }
}

private fun smartBasePlan(from: TrackItem, to: TrackItem): Triple<TransitionMode, Int, String> {
    val vFrom = detectTrackVibe(from)
    val vTo = detectTrackVibe(to)
    val lFrom = detectLanguageBucket(from.title, from.displayArtist)
    val lTo = detectLanguageBucket(to.title, to.displayArtist)
    val sameArtist = artistTokens(from.displayArtist).any { it in artistTokens(to.displayArtist) }
    return when {
        vFrom == TrackVibe.CLUB && vTo == TrackVibe.CLUB -> Triple(TransitionMode.CLUB, 7, "Club · energi tinggi cocok")
        vFrom == TrackVibe.CHILL || vTo == TrackVibe.CHILL -> Triple(TransitionMode.LOFI, 8, "Lo-Fi · transisi hangat lembut")
        (vFrom == TrackVibe.CLUB && vTo != TrackVibe.CLUB) || (vFrom != TrackVibe.CLUB && vTo == TrackVibe.CLUB) ->
            Triple(TransitionMode.QUICK, 3, "Cepat · transisi beda energi")
        vFrom == TrackVibe.HIPHOP || vTo == TrackVibe.HIPHOP -> Triple(TransitionMode.QUICK, 3, "Cepat · cegah tabrakan ritme/vokal")
        lFrom != lTo -> Triple(TransitionMode.QUICK, 3, "Cepat · beda bahasa")
        sameArtist -> Triple(TransitionMode.SMOOTH, 6, "Halus · artis sama")
        else -> Triple(TransitionMode.SMOOTH, 6, "Halus · vibe & bahasa cocok")
    }
}

fun planSmartMix(from: TrackItem, to: TrackItem, library: PersistedLibrary): MixPlan {
    val rule = library.customMixRules[from.videoId]
    val (smartMode, smartSecs, smartReason) = smartBasePlan(from, to)
    val fromSec = (from.parsedDurationMs() / 1000L).toInt()
    val toSec = (to.parsedDurationMs() / 1000L).toInt()
    val minSec = listOf(fromSec, toSec).filter { it > 0 }.minOrNull() ?: 180
    val safeMaxSecs = (minSec * 0.12f).toInt().coerceIn(2, 12)

    val mode: TransitionMode
    val rawSecs: Int
    val cueIn: Int
    val outroOff: Int
    val isCustom: Boolean
    val reason: String

    if (rule != null) {
        isCustom = true
        mode = if (rule.autoMode) smartMode else rule.mode
        rawSecs = if (rule.autoMode) smartSecs else rule.durationSecs
        cueIn = rule.cueInSecs.coerceIn(0, 45)
        outroOff = rule.outroOffsetSecs.coerceIn(0, 20)
        reason = if (rule.autoMode) "Kustom lagu · $smartReason" else "Kustom lagu · ${mode.label} ${rawSecs.coerceIn(2, 12)}s"
    } else if (!library.autoMixSmart) {
        isCustom = false
        mode = library.transitionMode
        rawSecs = library.automixSecs
        cueIn = library.mixCueInSecs.coerceIn(0, 45)
        outroOff = library.mixOutroOffsetSecs.coerceIn(0, 20)
        reason = "Manual · ${mode.label} ${rawSecs.coerceIn(2, 12)}s"
    } else {
        isCustom = false
        mode = smartMode
        rawSecs = smartSecs
        cueIn = library.mixCueInSecs.coerceIn(0, 45)
        val smartOutro = when {
            fromSec >= 200 -> 2
            fromSec >= 150 -> 1
            else -> 0
        }
        outroOff = if (library.mixOutroOffsetSecs > 0) library.mixOutroOffsetSecs.coerceIn(0, 20) else smartOutro
        reason = "Otomatis · $smartReason"
    }

    val clampedSecs = rawSecs.coerceIn(2, safeMaxSecs)
    return MixPlan(
        mode = mode,
        durationSecs = clampedSecs,
        cueInSecs = if (toSec > 0) cueIn.coerceAtMost((toSec / 3).coerceAtLeast(0)) else cueIn,
        outroOffsetSecs = if (fromSec > 0) outroOff.coerceAtMost((fromSec / 6).coerceAtLeast(0)) else outroOff,
        reason = reason,
        isCustom = isCustom
    )
}

fun recommendMixTargets(from: TrackItem?, pool: List<TrackItem>, maxCount: Int = 16): List<Pair<TrackItem, String>> {
    val curId = from?.videoId.orEmpty()
    val unique = pool.filter { it.isSong && it.videoId != curId }.distinctBy { it.videoId }
    if (from == null) return unique.take(maxCount).map { it to detectTrackVibe(it).label }
    val fromVibe = detectTrackVibe(from)
    val fromLang = detectLanguageBucket(from.title, from.displayArtist)
    val fromArtists = artistTokens(from.displayArtist)
    val fromVars = variantTags(from.title)
    return unique.map { cand ->
        val vibe = detectTrackVibe(cand)
        val lang = detectLanguageBucket(cand.title, cand.displayArtist)
        val sameArt = artistTokens(cand.displayArtist).any { it in fromArtists }
        val varMismatch = variantTags(cand.title).any { it !in fromVars && it != "acoustic" }
        var score = 0
        if (vibe == fromVibe) score += 28
        if (lang == fromLang) score += 22
        if (sameArt) score += 10
        if (varMismatch) score -= 24
        val tag = when {
            sameArt -> "Artis sama"
            vibe == fromVibe && lang == fromLang -> "Cocok · ${vibe.label}"
            vibe == fromVibe -> vibe.label
            lang == fromLang -> "Sama bahasa"
            else -> "Beda vibe"
        }
        Triple(cand, score, tag)
    }.sortedByDescending { it.second }.take(maxCount).map { it.first to it.third }
}

fun mashupCarveBands(mode: MashupBlendMode, isDeckA: Boolean): Pair<List<Float>, Float> = when (mode) {
    MashupBlendMode.BALANCED -> {
        if (isDeckA) listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f) to 1.0f
        else listOf(-3.5f, -2.0f, -0.5f, 0f, 0f, 0f, 0f) to 0.92f
    }
    MashupBlendMode.A_VOCAL_B_BASS -> {
        if (isDeckA) listOf(-9.0f, -7.0f, -2.0f, 1.0f, 1.6f, 1.2f, 0.8f) to 1.0f
        else listOf(2.2f, 1.2f, 0f, -4.5f, -5.5f, -2.5f, -2.0f) to 0.62f
    }
    MashupBlendMode.B_VOCAL_A_BASS -> {
        if (isDeckA) listOf(2.2f, 1.2f, 0f, -4.5f, -5.5f, -2.5f, -2.0f) to 0.62f
        else listOf(-9.0f, -7.0f, -2.0f, 1.0f, 1.6f, 1.2f, 0.8f) to 1.0f
    }
}

fun suggestMashupSettings(trackA: TrackItem, trackB: TrackItem): SavedMashup {
    val vA = detectTrackVibe(trackA)
    val vB = detectTrackVibe(trackB)
    val mode = when {
        vA == TrackVibe.VOCAL && vB == TrackVibe.CLUB -> MashupBlendMode.A_VOCAL_B_BASS
        vA == TrackVibe.HIPHOP && (vB == TrackVibe.CLUB || vB == TrackVibe.CHILL) -> MashupBlendMode.A_VOCAL_B_BASS
        vB == TrackVibe.VOCAL && vA == TrackVibe.CLUB -> MashupBlendMode.B_VOCAL_A_BASS
        vB == TrackVibe.HIPHOP && (vA == TrackVibe.CLUB || vA == TrackVibe.CHILL) -> MashupBlendMode.B_VOCAL_A_BASS
        else -> MashupBlendMode.BALANCED
    }
    val durA = (trackA.parsedDurationMs() / 1000L).toInt()
    val durB = (trackB.parsedDurationMs() / 1000L).toInt()
    val offA = if (durA >= 200) 10 else 0
    val offB = if (durB >= 200) 10 else 0
    val titleA = trackA.title.substringBefore(" (").substringBefore(" feat").take(22).trim()
    val titleB = trackB.title.substringBefore(" (").substringBefore(" feat").take(22).trim()
    return SavedMashup(
        id = "${trackA.videoId}__${trackB.videoId}",
        title = "$titleA × $titleB",
        trackA = trackA,
        trackB = trackB,
        offsetASecs = offA,
        offsetBSecs = offB,
        speedA = 1.0f,
        speedB = 1.0f,
        balance = 0.5f,
        blendMode = mode
    )
}
