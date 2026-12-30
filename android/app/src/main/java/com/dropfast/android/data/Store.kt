package com.dropfast.android.data

import android.content.Context
import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.BackdropMode
import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.RepeatMode
import com.dropfast.android.model.SavedMashup
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

class DropfastStore(context: Context) {
    private val file = File(context.filesDir, "dropfast_library.json")
    private val bakFile = File(context.filesDir, "dropfast_library.json.bak")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val ioWriter = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<PersistedLibrary> = _state.asStateFlow()

    private fun loadInitial(): PersistedLibrary {
        for (c in listOf(file, bakFile)) {
            if (c.exists()) {
                runCatching {
                    val loaded = json.decodeFromString<PersistedLibrary>(c.readText())
                    return loaded.copy(
                        backdropDim = loaded.backdropDim.coerceIn(0.08f, 0.80f),
                        customBandsDb = loaded.resolvedBands7()
                    )
                }
            }
        }
        return PersistedLibrary()
    }

    private fun commit(updated: PersistedLibrary) {
        // Optimistic instant UI state update; disk serialization runs off the UI thread so taps never drop frames.
        _state.value = updated
        ioWriter.execute {
            runCatching {
                val encoded = json.encodeToString(updated)
                if (file.exists()) {
                    file.copyTo(bakFile, overwrite = true)
                }
                val tmp = File(file.parentFile, "dropfast_library.json.tmp")
                tmp.writeText(encoded)
                if (!tmp.renameTo(file)) {
                    file.writeText(encoded)
                    tmp.delete()
                }
            }
        }
    }

    fun toggleLike(item: TrackItem): Boolean {
        val cur = _state.value
        val existsLocal = cur.liked.any { it.key == item.key }
        val existsRemote = cur.accountLiked.any { it.key == item.key }
        val exists = existsLocal || existsRemote
        val nextLocal = if (exists) cur.liked.filterNot { it.key == item.key } else listOf(item) + cur.liked
        val nextRemote = if (exists) cur.accountLiked.filterNot { it.key == item.key } else cur.accountLiked
        commit(cur.copy(liked = nextLocal.take(500), accountLiked = nextRemote))
        return !exists
    }

    fun setAccountLiked(items: List<TrackItem>) {
        commit(_state.value.copy(accountLiked = items.distinctBy { it.key }.take(500)))
    }

    fun setAccountCollections(items: List<TrackItem>) {
        commit(_state.value.copy(accountCollections = items.distinctBy { it.browseId.ifBlank { it.key } }.take(300)))
    }

    fun toggleSaveCollection(item: TrackItem): Boolean {
        val cur = _state.value
        val exists = cur.savedCollections.any { it.browseId == item.browseId && item.browseId.isNotBlank() }
        val next = if (exists) {
            cur.savedCollections.filterNot { it.browseId == item.browseId }
        } else {
            listOf(item) + cur.savedCollections
        }
        commit(cur.copy(savedCollections = next.take(200)))
        return !exists
    }

    fun pushHistory(item: TrackItem) {
        if (!item.isSong) return
        val cur = _state.value
        val next = (listOf(item) + cur.history.filterNot { it.videoId == item.videoId }).take(60)
        commit(cur.copy(history = next))
    }

    fun clearHistory() {
        commit(_state.value.copy(history = emptyList()))
    }

    fun pushSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val cur = _state.value
        val next = (listOf(clean) + cur.searchHistory.filterNot { it.equals(clean, ignoreCase = true) }).take(10)
        commit(cur.copy(searchHistory = next))
    }

    fun removeSearchQuery(query: String) {
        val cur = _state.value
        commit(cur.copy(searchHistory = cur.searchHistory.filterNot { it.equals(query, ignoreCase = true) }))
    }

    fun clearSearchHistory() {
        commit(_state.value.copy(searchHistory = emptyList()))
    }

    fun pushSearchPlayed(item: TrackItem) {
        if (!item.isSong) return
        val cur = _state.value
        val next = (listOf(item) + cur.searchPlayedHistory.filterNot { it.videoId == item.videoId }).take(12)
        commit(cur.copy(searchPlayedHistory = next))
    }

    fun clearSearchPlayed() {
        commit(_state.value.copy(searchPlayedHistory = emptyList()))
    }

    fun saveQueue(queue: List<TrackItem>, index: Int, positionMs: Long) {
        val cur = _state.value
        commit(cur.copy(lastQueue = queue.take(150), lastIndex = index, lastPositionMs = positionMs))
    }

    fun setShuffle(enabled: Boolean) {
        commit(_state.value.copy(shuffle = enabled))
    }

    fun setRepeat(mode: RepeatMode) {
        commit(_state.value.copy(repeat = mode))
    }

    fun setEqPreset(preset: EqPreset) {
        val nextCustom = if (preset == EqPreset.CUSTOM) _state.value.resolvedBands7() else preset.gainsDb
        commit(_state.value.copy(eqPreset = preset, customBandsDb = nextCustom))
    }

    fun setCustomBand(index: Int, db: Float) {
        val cur = _state.value
        val next = cur.resolvedBands7().toMutableList()
        if (index in 0..6) next[index] = db.coerceIn(-12f, 12f)
        commit(cur.copy(eqPreset = EqPreset.CUSTOM, customBandsDb = next))
    }

    fun setBassBoost(enabled: Boolean, strength: Int = _state.value.bassStrength) {
        commit(_state.value.copy(bassBoost = enabled, bassStrength = strength.coerceIn(0, 1000)))
    }

    fun setSpatialAudio(enabled: Boolean) {
        commit(_state.value.copy(spatialAudio = enabled))
    }

    fun setSoundStyle(style: SoundStyle) {
        commit(
            _state.value.copy(
                soundStyle = style,
                eqPreset = style.eqPreset,
                customBandsDb = style.eqPreset.gainsDb,
                bassBoost = style.bassBoost,
                spatialAudio = style.spatial,
                soundSpeed = style.speed,
                soundReverb = style.reverb,
                soundFilter = if (style == SoundStyle.LO_FI) 0.42f else 1.0f,
                soundLofi = style.lofi,
                sound8d = style.orbit8d
            )
        )
    }

    fun setSoundSpeed(speed: Float) {
        commit(_state.value.copy(soundSpeed = speed.coerceIn(0.75f, 1.25f)))
    }

    fun setSoundReverb(reverb: Float) {
        commit(_state.value.copy(soundReverb = reverb.coerceIn(0f, 1f)))
    }

    fun setSoundFilter(filterOpen: Float) {
        commit(_state.value.copy(soundFilter = filterOpen.coerceIn(0f, 1f)))
    }

    fun setSoundLofi(enabled: Boolean) {
        commit(_state.value.copy(soundLofi = enabled))
    }

    fun setSound8d(enabled: Boolean) {
        commit(_state.value.copy(sound8d = enabled))
    }

    fun setSoundBypass(bypass: Boolean) {
        commit(_state.value.copy(soundBypass = bypass))
    }

    fun setTransitionMode(mode: TransitionMode) {
        commit(_state.value.copy(transitionMode = mode, automixSecs = mode.defaultSecs, autoMixSmart = false))
    }

    fun setAutomixSecs(secs: Int) {
        commit(_state.value.copy(automixSecs = secs.coerceIn(2, 12)))
    }

    fun setAutoMixEnabled(enabled: Boolean) {
        commit(_state.value.copy(autoMixEnabled = enabled))
    }

    fun setAutoMixSmart(enabled: Boolean) {
        commit(_state.value.copy(autoMixSmart = enabled))
    }

    fun setDefaultMixTiming(cueInSecs: Int, outroOffsetSecs: Int) {
        commit(
            _state.value.copy(
                mixCueInSecs = cueInSecs.coerceIn(0, 45),
                mixOutroOffsetSecs = outroOffsetSecs.coerceIn(0, 20)
            )
        )
    }

    fun saveCustomMixRule(videoId: String, rule: CustomMixRule) {
        if (videoId.isBlank()) return
        val next = _state.value.customMixRules.toMutableMap()
        next[videoId] = rule.copy(
            durationSecs = rule.durationSecs.coerceIn(2, 12),
            cueInSecs = rule.cueInSecs.coerceIn(0, 45),
            outroOffsetSecs = rule.outroOffsetSecs.coerceIn(0, 20)
        )
        commit(_state.value.copy(customMixRules = next))
    }

    fun removeCustomMixRule(videoId: String) {
        if (videoId !in _state.value.customMixRules) return
        val next = _state.value.customMixRules.toMutableMap()
        next.remove(videoId)
        commit(_state.value.copy(customMixRules = next))
    }

    fun saveMashup(mashup: SavedMashup) {
        val next = (_state.value.savedMashups.filterNot { it.id == mashup.id } + mashup.copy(
            offsetASecs = mashup.offsetASecs.coerceIn(0, 180),
            offsetBSecs = mashup.offsetBSecs.coerceIn(0, 180),
            speedA = mashup.speedA.coerceIn(0.80f, 1.25f),
            speedB = mashup.speedB.coerceIn(0.80f, 1.25f),
            balance = mashup.balance.coerceIn(0f, 1f)
        )).takeLast(24)
        commit(_state.value.copy(savedMashups = next))
    }

    fun removeMashup(id: String) {
        val next = _state.value.savedMashups.filterNot { it.id == id }
        if (next.size != _state.value.savedMashups.size) {
            commit(_state.value.copy(savedMashups = next))
        }
    }

    fun setAccentTheme(theme: AccentTheme) {
        commit(_state.value.copy(accentTheme = theme))
    }

    fun setLyricStyle(style: LyricStyle) {
        commit(_state.value.copy(lyricStyle = style))
    }

    fun setBlockAiMusic(enabled: Boolean) {
        commit(_state.value.copy(blockAiMusic = enabled))
    }

    fun setStopOnClose(enabled: Boolean) {
        commit(_state.value.copy(stopOnClose = enabled))
    }

    fun restoreBackup(data: BackupData) {
        val cur = _state.value
        commit(
            cur.copy(
                liked = data.liked,
                history = data.history,
                searchHistory = data.searchHistory,
                soundSpeed = data.soundSpeed.coerceIn(0.75f, 1.25f),
                soundReverb = data.soundReverb.coerceIn(0f, 1f),
                soundFilter = data.soundFilter.coerceIn(0f, 1f),
                soundLofi = data.soundLofi,
                sound8d = data.sound8d,
                automixSecs = data.automixSecs.coerceIn(2, 12),
                transitionMode = data.transitionMode,
                eqPreset = data.eqPreset,
                customBandsDb = if (data.customBandsDb.size >= 7) data.customBandsDb.take(7) else cur.customBandsDb,
                accentTheme = data.accentTheme,
                lyricStyle = data.lyricStyle,
                blockAiMusic = data.blockAiMusic,
                quizBestScore = maxOf(cur.quizBestScore, data.quizBestScore),
                quizTotalPoints = maxOf(cur.quizTotalPoints, data.quizTotalPoints)
            )
        )
    }

    fun recordQuizPoints(earned: Int, totalScore: Int) {
        val cur = _state.value
        commit(
            cur.copy(
                quizTotalPoints = (cur.quizTotalPoints + earned.coerceAtLeast(0)),
                quizBestScore = maxOf(cur.quizBestScore, totalScore.coerceAtLeast(0))
            )
        )
    }

    fun setListenPrefs(relayUrl: String, displayName: String) {
        commit(_state.value.copy(relayUrl = relayUrl.trim(), listenName = displayName.trim()))
    }

    fun setNormalizeVolume(enabled: Boolean) {
        commit(_state.value.copy(normalizeVolume = enabled))
    }

    fun setPreferHighQuality(enabled: Boolean) {
        commit(_state.value.copy(preferHighQuality = enabled))
    }

    fun setAutoRadio(enabled: Boolean) {
        commit(_state.value.copy(autoRadio = enabled))
    }

    fun setHomeRegion(region: String) {
        val r = if (region == "US") "US" else "ID"
        commit(_state.value.copy(homeRegion = r))
    }

    fun setVisitorData(visitor: String) {
        if (visitor.isNotBlank() && visitor != _state.value.visitorData) {
            commit(_state.value.copy(visitorData = visitor))
        }
    }

    fun setSession(cookieHeader: String, accountName: String = "", accountPhoto: String = _state.value.accountPhoto) {
        commit(_state.value.copy(cookieHeader = cookieHeader, accountName = accountName, accountPhoto = accountPhoto))
    }

    fun clearSession() {
        commit(
            _state.value.copy(
                cookieHeader = "",
                accountName = "",
                accountPhoto = "",
                accountLiked = emptyList(),
                accountCollections = emptyList()
            )
        )
    }

    fun setBackdrop(mode: BackdropMode, imagePath: String = _state.value.backdropImagePath, label: String = _state.value.activeWallpaperLabel) {
        commit(_state.value.copy(backdropMode = mode, backdropImagePath = imagePath, activeWallpaperLabel = label))
    }

    fun setBackdropDim(dim: Float) {
        commit(_state.value.copy(backdropDim = dim.coerceIn(0.08f, 0.80f)))
    }

    fun setBackdropBlur(blur: Boolean) {
        commit(_state.value.copy(backdropBlur = blur))
    }

    fun setBackdropAnimate(animate: Boolean) {
        commit(_state.value.copy(backdropAnimate = animate))
    }
}
