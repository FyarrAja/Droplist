package com.dropfast.android.data

import com.dropfast.android.model.TrackItem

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
