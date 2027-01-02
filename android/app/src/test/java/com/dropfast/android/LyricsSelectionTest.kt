package com.dropfast.android

import com.dropfast.android.data.selectLyrics
import com.dropfast.android.model.LyricsData
import com.dropfast.android.model.LyricsProvider
import com.dropfast.android.model.PersistedLibrary
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsSelectionTest {
    private val youtube = LyricsData(emptyList(), false, "youtube")
    private val lrclib = LyricsData(emptyList(), true, "lrclib")

    @Test fun manualChoiceOnlyCallsSelectedProvider() {
        assertEquals(youtube, selectLyrics(LyricsProvider.YOUTUBE, { youtube }, { error("wrong provider") }))
        assertEquals(lrclib, selectLyrics(LyricsProvider.LRCLIB, { error("wrong provider") }, { lrclib }))
        assertNull(selectLyrics(LyricsProvider.YOUTUBE, { null }, { error("wrong provider") }))
    }

    @Test fun autoPrefersSyncedLyricsAndKeepsFallback() {
        val syncedYoutube = youtube.copy(synced = true)
        assertEquals(syncedYoutube, selectLyrics(LyricsProvider.AUTO, { syncedYoutube }, { error("unneeded fallback") }))
        assertEquals(lrclib, selectLyrics(LyricsProvider.AUTO, { youtube }, { lrclib }))
        assertEquals(youtube, selectLyrics(LyricsProvider.AUTO, { youtube }, { null }))
        assertEquals(lrclib, selectLyrics(LyricsProvider.AUTO, { error("unavailable") }, { lrclib }))
    }

    @Test fun providerDefaultsToAutoAndSurvivesSerialization() {
        assertEquals(LyricsProvider.AUTO, Json.decodeFromString<PersistedLibrary>("{}").lyricsProvider)
        val saved = PersistedLibrary(lyricsProvider = LyricsProvider.LRCLIB)
        assertEquals(LyricsProvider.LRCLIB, Json.decodeFromString<PersistedLibrary>(Json.encodeToString(saved)).lyricsProvider)
    }
}
