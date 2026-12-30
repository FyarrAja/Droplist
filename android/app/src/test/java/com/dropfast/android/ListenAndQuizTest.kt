package com.dropfast.android

import com.dropfast.android.data.DEFAULT_RELAY_URL
import com.dropfast.android.data.LanguageBucket
import com.dropfast.android.data.ListenRelayClient
import com.dropfast.android.data.RoomTrack
import com.dropfast.android.data.detectLanguageBucket
import com.dropfast.android.data.detectTrackVibe
import com.dropfast.android.data.exportBackupJson
import com.dropfast.android.data.importBackupJson
import com.dropfast.android.data.mashupCarveBands
import com.dropfast.android.data.parseM3u
import com.dropfast.android.data.planSmartMix
import com.dropfast.android.data.recommendMixTargets
import com.dropfast.android.data.smartOrderRadio
import com.dropfast.android.data.smartShuffleUpcoming
import com.dropfast.android.data.suggestMashupSettings
import com.dropfast.android.data.TrackVibe
import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.MashupBlendMode
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import com.dropfast.android.ui.buildQuizRound
import com.dropfast.android.ui.filterHzReadout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenAndQuizTest {
    @Test
    fun cleanRelayUrlMigratesLocalhostAndRejectsBadScheme() {
        assertEquals(DEFAULT_RELAY_URL, ListenRelayClient.cleanRelayUrl("").getOrNull())
        assertEquals(DEFAULT_RELAY_URL, ListenRelayClient.cleanRelayUrl("http://127.0.0.1:8787").getOrNull())
        assertTrue(ListenRelayClient.cleanRelayUrl("ftp://bad").isFailure)
    }

    @Test
    fun buildQuizRoundIncludesAnswerAndUniqueChoices() {
        val pool = (1..6).map { TrackItem(title = "Song $it", artist = "Artist $it", videoId = "v$it") }
        val round = buildQuizRound(pool, 0)
        assertNotNull(round)
        assertEquals(4, round!!.choices.size)
        assertEquals(4, round.choices.map { it.videoId }.distinct().size)
        assertTrue(round.choices.any { it.videoId == round.answer.videoId })
    }

    @Test
    fun soundStylesHaveTenModesWithValidRanges() {
        assertEquals(10, SoundStyle.entries.size)
        SoundStyle.entries.forEach { st ->
            assertTrue(st.speed in 0.75f..1.25f)
            assertTrue(st.reverb in 0f..1f)
        }
    }

    @Test
    fun roomTrackConvertsAndFilterReadoutScales() {
        val item = RoomTrack(videoId = "abc", title = "Always", artist = "Daniel Caesar", durationMs = 225_000L).toTrackItem()
        assertEquals("abc", item.videoId)
        assertEquals("3:45", item.duration)
        assertEquals("900Hz", filterHzReadout(0f))
        assertEquals("20.0k", filterHzReadout(1f))
    }

    @Test
    fun smartMixFiltersUnrelatedGenreAndLanguageDrift() {
        val seed = TrackItem(title = "Best Friend", artist = "Rex Orange County", videoId = "bf")
        assertEquals(LanguageBucket.ENGLISH_GLOBAL, detectLanguageBucket(seed.title, seed.artist))
        assertEquals(LanguageBucket.INDONESIAN, detectLanguageBucket("Malam Ini Rindu Kamu", "Penyanyi"))
        assertEquals(LanguageBucket.HANGUL, detectLanguageBucket("사랑해", "Artist"))

        val raw = listOf(
            TrackItem(title = "Loving Is Easy", artist = "Rex Orange County", videoId = "lie"),
            TrackItem(title = "Always", artist = "Daniel Caesar", videoId = "alw"),
            TrackItem(title = "Best Friend (DJ Remix)", artist = "DJ Viral", videoId = "rmx"),
            TrackItem(title = "Jatuh Suka Untukmu", artist = "Tulus", videoId = "indo1"),
            TrackItem(title = "Show Me How", artist = "Men I Trust", videoId = "smh"),
            TrackItem(title = "Rungkad Koplo", artist = "Denny Caknan", videoId = "kop"),
            TrackItem(title = "Corduroy Dreams", artist = "Rex Orange County", videoId = "cd")
        )
        val ordered = smartOrderRadio(seed, raw)
        assertTrue(ordered.none { it.videoId == "rmx" })
        assertTrue(ordered.none { it.videoId == "indo1" })
        assertTrue(ordered.none { it.videoId == "kop" })
        assertTrue(ordered.any { it.videoId == "alw" })
        assertTrue(ordered.first().artist != "Rex Orange County")

        val shuffled = smartShuffleUpcoming(seed, raw)
        val idxIndo = shuffled.indexOfFirst { it.videoId == "indo1" }
        val idxEng = shuffled.indexOfLast { it.videoId in setOf("lie", "alw", "smh", "cd") }
        assertTrue(idxEng < idxIndo)
    }

    @Test
    fun backupM3uAndParityEnumsWork() {
        assertEquals(9, AccentTheme.entries.size)
        assertEquals(3, LyricStyle.entries.size)
        val lib = PersistedLibrary(
            liked = listOf(TrackItem(title = "Always", artist = "Daniel Caesar", videoId = "alw")),
            accentTheme = AccentTheme.OCEAN,
            lyricStyle = LyricStyle.SPLIT,
            soundFilter = 0.65f,
            blockAiMusic = false
        )
        val json = exportBackupJson(lib)
        val restored = importBackupJson(json).getOrThrow()
        assertEquals(AccentTheme.OCEAN, restored.accentTheme)
        assertEquals(LyricStyle.SPLIT, restored.lyricStyle)
        assertEquals(false, restored.blockAiMusic)
        assertEquals(1, restored.liked.size)
        val m3u = "#EXTM3U\n#EXTINF:200,Daniel Caesar - Always\nhttps://example.com/1\nC:/music/Rex_Best_Friend.mp3\n"
        val parsed = parseM3u(m3u)
        assertEquals(listOf("Daniel Caesar - Always", "Rex Best Friend"), parsed)
    }

    @Test
    fun smartMixPlannerAdaptsToVibeAndHonorsCustomRules() {
        val clubA = TrackItem(title = "Midnight Remix", artist = "DJ A", duration = "3:20", videoId = "c1")
        val clubB = TrackItem(title = "Neon EDM House", artist = "DJ B", duration = "3:10", videoId = "c2")
        val lofi = TrackItem(title = "Rainy Lofi Beats", artist = "Chill", duration = "2:40", videoId = "l1")
        val rap = TrackItem(title = "City Freestyle (Trap)", artist = "MC X", duration = "2:30", videoId = "r1")
        val shortPop = TrackItem(title = "Intro", artist = "Pop", duration = "0:40", videoId = "s1")

        assertEquals(TrackVibe.CLUB, detectTrackVibe(clubA))
        assertEquals(TrackVibe.CHILL, detectTrackVibe(lofi))
        assertEquals(TrackVibe.HIPHOP, detectTrackVibe(rap))

        val lib = PersistedLibrary(autoMixSmart = true)
        val clubPlan = planSmartMix(clubA, clubB, lib)
        assertEquals(TransitionMode.CLUB, clubPlan.mode)
        assertEquals(7, clubPlan.durationSecs)

        val lofiPlan = planSmartMix(clubA, lofi, lib)
        assertEquals(TransitionMode.LOFI, lofiPlan.mode)

        val quickPlan = planSmartMix(clubA, rap, lib)
        assertEquals(TransitionMode.QUICK, quickPlan.mode)
        assertEquals(3, quickPlan.durationSecs)

        val shortPlan = planSmartMix(shortPop, clubB, lib)
        assertTrue(shortPlan.durationSecs <= 4)

        val customLib = lib.copy(
            customMixRules = mapOf(
                clubA.videoId to CustomMixRule(
                    autoMode = false,
                    mode = TransitionMode.LOFI,
                    durationSecs = 9,
                    cueInSecs = 15,
                    outroOffsetSecs = 4,
                    targetTrack = lofi
                )
            )
        )
        val customPlan = planSmartMix(clubA, lofi, customLib)
        assertTrue(customPlan.isCustom)
        assertEquals(TransitionMode.LOFI, customPlan.mode)
        assertEquals(9, customPlan.durationSecs)
        assertEquals(15, customPlan.cueInSecs)
        assertEquals(4, customPlan.outroOffsetSecs)

        val recs = recommendMixTargets(clubA, listOf(lofi, clubB, rap))
        assertEquals(clubB.videoId, recs.first().first.videoId)
    }

    @Test
    fun mashupPresetAndCarvingSeparateVocalAndBass() {
        val vocal = TrackItem(title = "All Night", artist = "Beyonce", duration = "5:22", videoId = "a1")
        val club = TrackItem(title = "Tyrant Remix", artist = "DJ X", duration = "3:40", videoId = "b1")
        val preset = suggestMashupSettings(vocal, club)
        assertEquals(MashupBlendMode.A_VOCAL_B_BASS, preset.blendMode)
        assertEquals(10, preset.offsetASecs)
        assertEquals(10, preset.offsetBSecs)
        assertTrue(preset.title.contains("×"))
        val (bandsA, _) = mashupCarveBands(MashupBlendMode.A_VOCAL_B_BASS, isDeckA = true)
        val (bandsB, filterB) = mashupCarveBands(MashupBlendMode.A_VOCAL_B_BASS, isDeckA = false)
        assertTrue(bandsA[0] < -5f)
        assertTrue(bandsB[0] > 0f)
        assertTrue(bandsB[4] < -3f)
        assertTrue(filterB < 0.8f)
    }
}
