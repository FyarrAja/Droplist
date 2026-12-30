package com.dropfast.android

import com.dropfast.android.audio.DropfastDspProcessor
import com.dropfast.android.data.DEFAULT_RELAY_URL
import com.dropfast.android.data.LanguageBucket
import com.dropfast.android.data.ListenRelayClient
import com.dropfast.android.data.PlaylistLinkKind
import com.dropfast.android.data.PlaylistLinkSync
import com.dropfast.android.data.RoomTrack
import com.dropfast.android.data.detectLanguageBucket
import com.dropfast.android.data.exportBackupJson
import com.dropfast.android.data.exportCsv
import com.dropfast.android.data.exportM3u8
import com.dropfast.android.data.importBackupJson
import com.dropfast.android.data.parseM3u
import com.dropfast.android.data.parsePlaylistEntries
import com.dropfast.android.data.smartOrderRadio
import com.dropfast.android.data.smartShuffleUpcoming
import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SavedEqPreset
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.migrateEqBands10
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

        val tracks = listOf(
            TrackItem(title = "Always, Live", artist = "Daniel Caesar", duration = "3:45", videoId = "alw"),
            TrackItem(title = "Best Friend", artist = "Rex Orange County", duration = "4:22", videoId = "bf")
        )
        val exportedM3u = exportM3u8(tracks)
        assertTrue(exportedM3u.startsWith("#EXTM3U"))
        assertTrue(exportedM3u.contains("#EXTINF:225,Daniel Caesar - Always, Live"))
        assertTrue(exportedM3u.contains("https://music.youtube.com/watch?v=alw"))

        val exportedCsv = exportCsv(tracks)
        assertTrue(exportedCsv.startsWith("Title,Artist,Duration,URL"))
        assertTrue(exportedCsv.contains("\"Always, Live\",Daniel Caesar,3:45"))
        val spotifyCsv = "Track Name,Artist Name(s),Album\n\"Always, Live\",Daniel Caesar,Case Study\nBest Friend,Rex Orange County,Apricot\n"
        assertEquals(listOf("Daniel Caesar - Always, Live", "Rex Orange County - Best Friend"), parseM3u(spotifyCsv))
    }

    @Test
    fun playlistLinkSyncClassifiesAndParsesProviders() {
        assertTrue(PlaylistLinkSync.classifyLink("https://music.youtube.com/playlist?list=PL1234567890") is PlaylistLinkKind.YouTube)
        assertTrue(PlaylistLinkSync.classifyLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M") is PlaylistLinkKind.Spotify)
        assertTrue(PlaylistLinkSync.classifyLink("https://www.deezer.com/playlist/908622995") is PlaylistLinkKind.Deezer)
        assertTrue(PlaylistLinkSync.classifyLink("https://music.apple.com/us/playlist/hits/pl.f4d106fed2") is PlaylistLinkKind.AppleMusic)
        assertTrue(PlaylistLinkSync.classifyLink("https://example.com/list.m3u8") is PlaylistLinkKind.DirectFile)

        val spHtml = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Vibe","trackList":[{"title":"Always","subtitle":"Daniel\u00A0Caesar"}]}}}}}}</script>"""
        val sp = PlaylistLinkSync.parseSpotifyEmbedHtml(spHtml)
        assertNotNull(sp)
        assertEquals("Vibe", sp!!.title)
        assertEquals(listOf("Daniel Caesar - Always"), sp.queries)

        val dzJson = """{"title":"Chill","tracks":{"data":[{"title":"Snooze","artist":{"name":"SZA"}}]},"next":"https://api.deezer.com/playlist/1/tracks?index=100"}"""
        val dz = PlaylistLinkSync.parseDeezerPlaylistJson(dzJson)
        assertEquals(listOf("SZA - Snooze"), dz!!.queries)
        assertEquals("https://api.deezer.com/playlist/1/tracks?index=100", PlaylistLinkSync.parseDeezerTracksPage(dzJson).second)

        val bigM3u = buildString {
            appendLine("#EXTM3U")
            for (i in 0 until 450) {
                appendLine("#EXTINF:180,Artist $i - Song $i")
                appendLine("https://music.youtube.com/watch?v=id${i.toString().padStart(9, '0')}")
            }
        }
        val parsedBig = parsePlaylistEntries(bigM3u)
        assertEquals(450, parsedBig.size)
        assertEquals("id000000000", parsedBig.first().videoId)
        assertEquals("id000000449", parsedBig.last().videoId)
    }

    @Test
    fun tenBandEqMigrationShelvesAndTrueHeadroomWork() {
        assertEquals(EqPreset.FLAT, PersistedLibrary().eqPreset)
        assertEquals(false, PersistedLibrary().spatialAudio)
        val m7 = migrateEqBands10(listOf(2f, 1f, -1f, 0f, 1f, 2f, 3f))
        assertEquals(10, m7.size)
        assertEquals(2f, m7.first(), 0.01f)
        assertEquals(3f, m7.last(), 0.01f)
        val m5 = migrateEqBands10(listOf(-2f, 0f, 2f, 0f, 4f))
        assertEquals(10, m5.size)
        val flat = List(10) { 0f }
        assertEquals(0f, DropfastDspProcessor.computeHeadroomDb(flat, 0f, 100f, 0f, 8000f), 0.01f)
        val lsHr = DropfastDspProcessor.computeHeadroomDb(flat, 6f, 100f, 0f, 8000f)
        assertTrue("expected true headroom <= -5.5 dB, got $lsHr", lsHr <= -5.5f)
        assertTrue(DropfastDspProcessor.computeCurveDb(flat, 6f, 120f, 0f, 8000f, 45f) > 4f)
        assertTrue(DropfastDspProcessor.computeCurveDb(flat, 0f, 120f, 6f, 7000f, 14000f) > 4f)
        val withPreset = PersistedLibrary(
            eqPreampTrimDb = 1.5f,
            stereoBalance = -0.25f,
            savedEqPresets = listOf(SavedEqPreset(name = "TWS Bass", gainsDb = List(10) { 1f }, lowShelfDb = 3f))
        )
        val rt = importBackupJson(exportBackupJson(withPreset)).getOrThrow()
        assertEquals(1.5f, rt.eqPreampTrimDb, 0.01f)
        assertEquals(-0.25f, rt.stereoBalance, 0.01f)
        assertEquals("TWS Bass", rt.savedEqPresets.first().name)
    }
}
