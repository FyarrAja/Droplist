package com.dropfast.android.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dropfast.android.data.DropfastStore
import com.dropfast.android.data.InnerTubeClient
import com.dropfast.android.data.MixPlan
import com.dropfast.android.data.planSmartMix
import com.dropfast.android.data.smartShuffleUpcoming
import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricsData
import com.dropfast.android.model.MashupBlendMode
import com.dropfast.android.model.RepeatMode
import com.dropfast.android.model.SavedMashup
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.StreamInfo
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MixUiState(
    val active: Boolean = false,
    val preparing: Boolean = false,
    val target: TrackItem? = null,
    val stagedTarget: TrackItem? = null,
    val blend: Float = 0f,
    val plan: MixPlan? = null,
    val isAuto: Boolean = false,
    val mashupActive: Boolean = false,
    val activeMashup: SavedMashup? = null,
    val error: String? = null
)

data class PlaybackUiState(
    val queue: List<TrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val lyrics: LyricsData? = null,
    val lyricsLoading: Boolean = false,
    val sleepMinutesLeft: Int? = null,
    val error: String? = null
) {
    val currentTrack: TrackItem? get() = queue.getOrNull(currentIndex)
}

class PlaybackController(
    private val context: Context,
    private val api: InnerTubeClient,
    private val store: DropfastStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaController: MediaController? = null
    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var radioJob: Job? = null
    private var sleepJob: Job? = null
    private var mixJob: Job? = null
    private var mixTargetStream: StreamInfo? = null
    private var autoMixedFromId: String = ""
    private var lastStream: StreamInfo? = null
    private var triedFallbackForId: String = ""
    private var retriedCurrentId: String = ""
    private var pendingPlay: Pair<TrackItem, Long>? = null
    private var unshuffledQueue: List<TrackItem> = emptyList()
    private var lastSavedPosMs: Long = -1L

    private val _state = MutableStateFlow(
        PlaybackUiState(
            queue = store.state.value.lastQueue,
            currentIndex = store.state.value.lastIndex.takeIf { it in store.state.value.lastQueue.indices } ?: -1,
            positionMs = store.state.value.lastPositionMs,
            durationMs = store.state.value.lastQueue.getOrNull(store.state.value.lastIndex)?.parsedDurationMs() ?: 0L,
            shuffle = store.state.value.shuffle,
            repeat = store.state.value.repeat
        )
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _mixState = MutableStateFlow(MixUiState())
    val mixState: StateFlow<MixUiState> = _mixState.asStateFlow()

    init {
        connectService()
        startPositionTicker()
    }

    private fun connectService() {
        val token = SessionToken(context, ComponentName(context, DropfastPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { mc ->
                mediaController = mc
                mc.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.value = _state.value.copy(isPlaying = isPlaying)
                        if (_mixState.value.mashupActive) {
                            DropfastPlaybackService.instance?.setMashupPaused(!isPlaying)
                        }
                        if (!isPlaying && _state.value.currentTrack != null) {
                            store.saveQueue(_state.value.queue, _state.value.currentIndex, mc.currentPosition.coerceAtLeast(0L))
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val loading = playbackState == Player.STATE_BUFFERING
                        val dur = mc.duration.takeIf { it > 0L } ?: _state.value.durationMs
                        _state.value = _state.value.copy(isLoading = loading, durationMs = dur)
                        if (playbackState == Player.STATE_ENDED) {
                            onTrackEnded()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val cur = _state.value.currentTrack ?: return
                        val fallback = lastStream?.fallbackUrl
                        if (!fallback.isNullOrBlank() && triedFallbackForId != cur.videoId) {
                            triedFallbackForId = cur.videoId
                            playDirectUrl(cur, fallback, lastStream?.loudnessGain ?: 1f, _state.value.positionMs)
                        } else if (retriedCurrentId != cur.videoId) {
                            retriedCurrentId = cur.videoId
                            api.invalidateStream(cur.videoId)
                            loadAndPlay(cur, _state.value.positionMs, forceRefresh = true, useFallbackClient = true)
                        } else {
                            _state.value = _state.value.copy(
                                isLoading = false,
                                isPlaying = false,
                                error = "Gagal memutar ${cur.title} (${error.errorCodeName})"
                            )
                        }
                    }
                })
                DropfastPlaybackService.instance?.applyAudioEffects()
                pendingPlay?.let { (track, pos) ->
                    pendingPlay = null
                    loadAndPlay(track, pos)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun startPositionTicker() {
        scope.launch {
            var tick = 0
            while (isActive) {
                val mc = mediaController
                val playing = mc != null && _state.value.currentTrack != null && mc.isPlaying
                if (playing) {
                    val pos = mc!!.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.value = _state.value.copy(positionMs = pos, durationMs = dur, isPlaying = true)
                    maybeTriggerAutoMix(pos, dur)
                    tick += 1
                    if (tick % 12 == 0 && kotlin.math.abs(pos - lastSavedPosMs) > 2000L) {
                        lastSavedPosMs = pos
                        store.saveQueue(_state.value.queue, _state.value.currentIndex, pos)
                    }
                    delay(400)
                } else {
                    // Slow down idle polling when paused to conserve battery & wakeups.
                    delay(1200)
                }
            }
        }
    }

    fun playSingleWithRadio(track: TrackItem, startPosMs: Long = 0L) {
        if (!track.isSong) return
        val mc = mediaController
        if (startPosMs == 0L && track.videoId == _state.value.currentTrack?.videoId && mc != null && mc.mediaItemCount > 0) {
            if (!mc.isPlaying) mc.play()
            return
        }
        radioJob?.cancel()
        unshuffledQueue = listOf(track)
        _state.value = _state.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            durationMs = track.parsedDurationMs(),
            positionMs = startPosMs,
            error = null
        )
        triedFallbackForId = ""
        retriedCurrentId = ""
        loadAndPlay(track, startPosMs)

        // Immediately build a genre/vibe-matched shuffled radio queue like Spotify Autoplay.
        val allowRegional = api.isRegionalTrack(track)
        radioJob = scope.launch {
            api.radio(track, allowRegional = allowRegional).onSuccess { more ->
                val latest = _state.value
                if (latest.currentTrack?.videoId != track.videoId) return@onSuccess
                val existingIds = latest.queue.map { it.videoId }.toSet()
                val unique = more.filter { it.videoId !in existingIds }.take(22)
                if (unique.isNotEmpty()) {
                    val nextQ = latest.queue + unique
                    unshuffledQueue = nextQ
                    _state.value = latest.copy(queue = nextQ)
                    store.saveQueue(nextQ, latest.currentIndex, latest.positionMs)
                    prefetchUpcoming()
                }
            }
        }
    }

    fun playFromList(items: List<TrackItem>, startIndex: Int, startPosMs: Long = 0L) {
        val songs = items.filter { it.isSong }
        if (songs.isEmpty()) return
        val target = items.getOrNull(startIndex)?.takeIf { it.isSong } ?: songs.first()
        val idx = songs.indexOfFirst { it.videoId == target.videoId }.coerceAtLeast(0)
        val mc = mediaController
        // Tapping the already-playing song from Home/Search/Collection must not wipe playback progress back to 0:00.
        if (startPosMs == 0L && target.videoId == _state.value.currentTrack?.videoId && mc != null && mc.mediaItemCount > 0) {
            if (!mc.isPlaying) mc.play()
            return
        }
        unshuffledQueue = songs
        val activeQueue = if (_state.value.shuffle) {
            listOf(target) + smartShuffleUpcoming(target, songs.filterNot { it.videoId == target.videoId })
        } else songs
        val activeIdx = if (_state.value.shuffle) 0 else idx

        _state.value = _state.value.copy(
            queue = activeQueue,
            currentIndex = activeIdx,
            durationMs = target.parsedDurationMs(),
            positionMs = startPosMs,
            error = null
        )
        triedFallbackForId = ""
        retriedCurrentId = ""
        loadAndPlay(activeQueue[activeIdx], startPosMs)
        ensureRadioTail()
    }

    fun playQueueIndex(index: Int) {
        val q = _state.value.queue
        if (index !in q.indices) return
        val target = q[index]
        _state.value = _state.value.copy(
            currentIndex = index,
            durationMs = target.parsedDurationMs(),
            positionMs = 0L,
            error = null
        )
        triedFallbackForId = ""
        retriedCurrentId = ""
        loadAndPlay(target, 0L)
        ensureRadioTail()
    }

    fun addToQueueNext(track: TrackItem) {
        if (!track.isSong) return
        val cur = _state.value
        if (cur.queue.isEmpty()) {
            playFromList(listOf(track), 0)
            return
        }
        val list = cur.queue.toMutableList()
        val insertAt = (cur.currentIndex + 1).coerceIn(0, list.size)
        list.add(insertAt, track)
        _state.value = cur.copy(queue = list)
        store.saveQueue(list, cur.currentIndex, cur.positionMs)
    }

    fun removeFromQueue(index: Int) {
        val cur = _state.value
        if (index !in cur.queue.indices) return
        val list = cur.queue.toMutableList()
        list.removeAt(index)
        val newIdx = when {
            list.isEmpty() -> -1
            index < cur.currentIndex -> cur.currentIndex - 1
            index == cur.currentIndex -> cur.currentIndex.coerceAtMost(list.lastIndex)
            else -> cur.currentIndex
        }
        _state.value = cur.copy(queue = list, currentIndex = newIdx)
        store.saveQueue(list, newIdx, cur.positionMs)
        if (index == cur.currentIndex && newIdx in list.indices) {
            loadAndPlay(list[newIdx], 0L)
        } else if (list.isEmpty()) {
            mediaController?.stop()
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val cur = _state.value
        if (from !in cur.queue.indices || to !in cur.queue.indices || from == to) return
        val list = cur.queue.toMutableList()
        val moved = list.removeAt(from)
        list.add(to, moved)
        val newIdx = when (cur.currentIndex) {
            from -> to
            in (from + 1)..to -> cur.currentIndex - 1
            in to until from -> cur.currentIndex + 1
            else -> cur.currentIndex
        }
        _state.value = cur.copy(queue = list, currentIndex = newIdx)
        store.saveQueue(list, newIdx, cur.positionMs)
    }

    private fun playDirectUrl(track: TrackItem, url: String, gain: Float, seekMs: Long) {
        val mc = mediaController ?: return
        val meta = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.displayArtist)
            .setArtworkUri(track.thumb.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build()
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri(url)
            .setMediaMetadata(meta)
            .build()
        mc.setMediaItem(mediaItem, seekMs)
        mc.volume = if (store.state.value.normalizeVolume) gain.coerceIn(0.78f, 1.0f) else 1.0f
        mc.prepare()
        mc.play()
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    private fun loadAndPlay(
        track: TrackItem,
        seekMs: Long,
        forceRefresh: Boolean = false,
        useFallbackClient: Boolean = false
    ) {
        playJob?.cancel()
        _state.value = _state.value.copy(isLoading = true, error = null, positionMs = seekMs)
        store.pushHistory(track)
        store.saveQueue(_state.value.queue, _state.value.currentIndex, seekMs)

        if (mediaController == null) {
            pendingPlay = track to seekMs
            return
        }

        playJob = scope.launch {
            val res = api.resolveStream(track.videoId, forceRefresh = forceRefresh, useFallbackClient = useFallbackClient)
            res.onSuccess { stream ->
                lastStream = stream
                if (mediaController == null) {
                    pendingPlay = track to seekMs
                    return@onSuccess
                }
                playDirectUrl(track, stream.url, stream.loudnessGain, seekMs)
                _state.value = _state.value.copy(
                    isLoading = false,
                    durationMs = stream.durationMs.takeIf { it > 0L } ?: _state.value.durationMs
                )
                // Fetch lyrics and prefetch upcoming tracks only after playback begins so start latency stays low.
                fetchLyrics(track)
                prefetchUpcoming()
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    error = err.message ?: "Gagal memuat lagu"
                )
            }
        }
    }

    private fun prefetchUpcoming() {
        val cur = _state.value
        val nextIds = listOf(cur.currentIndex + 1, cur.currentIndex + 2)
            .mapNotNull { cur.queue.getOrNull(it)?.videoId }
            .filter { it.isNotBlank() }
        if (nextIds.isEmpty()) return
        scope.launch {
            for (id in nextIds) {
                runCatching { api.resolveStream(id, forceRefresh = false) }
            }
        }
    }

    private fun fetchLyrics(track: TrackItem) {
        lyricsJob?.cancel()
        _state.value = _state.value.copy(lyrics = null, lyricsLoading = true)
        lyricsJob = scope.launch {
            val durSec = (track.parsedDurationMs() / 1000L).takeIf { it > 0L }
                ?: (_state.value.durationMs / 1000L).coerceAtLeast(0L)
            val res = api.lyrics(track, durSec)
            if (_state.value.currentTrack?.videoId == track.videoId) {
                _state.value = _state.value.copy(lyrics = res.getOrNull(), lyricsLoading = false)
            }
        }
    }

    private fun ensureRadioTail() {
        if (!store.state.value.autoRadio) return
        val cur = _state.value
        val track = cur.currentTrack ?: return
        if (cur.queue.size - cur.currentIndex > 2) return
        if (radioJob?.isActive == true) return
        val allowRegional = api.isRegionalTrack(track)
        radioJob = scope.launch {
            api.radio(track, allowRegional = allowRegional).onSuccess { more ->
                val latest = _state.value
                val existingIds = latest.queue.map { it.videoId }.toSet()
                val unique = more.filter { it.videoId !in existingIds }.take(20)
                if (unique.isNotEmpty()) {
                    val nextQ = latest.queue + unique
                    _state.value = latest.copy(queue = nextQ)
                    store.saveQueue(nextQ, latest.currentIndex, latest.positionMs)
                }
            }
        }
    }

    private fun onTrackEnded() {
        val cur = _state.value
        when (cur.repeat) {
            RepeatMode.ONE -> {
                mediaController?.seekTo(0L)
                mediaController?.play()
            }
            RepeatMode.ALL -> {
                if (cur.queue.isNotEmpty()) {
                    playQueueIndex((cur.currentIndex + 1) % cur.queue.size)
                }
            }
            RepeatMode.OFF -> {
                if (cur.currentIndex + 1 < cur.queue.size) {
                    playQueueIndex(cur.currentIndex + 1)
                } else {
                    _state.value = cur.copy(isPlaying = false)
                }
            }
        }
    }

    fun toggleLikeWithSync(track: TrackItem) {
        val nowLiked = store.toggleLike(track)
        if (track.isSong && store.state.value.cookieHeader.isNotBlank()) {
            scope.launch {
                api.rate(track.videoId, nowLiked)
            }
        }
    }

    fun togglePlayPause() {
        val mc = mediaController
        val cur = _state.value.currentTrack ?: return
        if (mc == null || mc.mediaItemCount == 0 || _state.value.error != null) {
            api.invalidateStream(cur.videoId)
            loadAndPlay(cur, _state.value.positionMs, forceRefresh = true, useFallbackClient = _state.value.error != null)
        } else if (mc.isPlaying) {
            mc.pause()
        } else {
            mc.play()
        }
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(ms))
        mediaController?.seekTo(target)
        _state.value = _state.value.copy(positionMs = target)
    }

    fun next() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        playQueueIndex((cur.currentIndex + 1) % cur.queue.size)
    }

    fun previous() {
        val cur = _state.value
        if (cur.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        if (cur.queue.isEmpty()) return
        playQueueIndex(if (cur.currentIndex > 0) cur.currentIndex - 1 else cur.queue.lastIndex)
    }

    fun toggleShuffle() {
        val cur = _state.value
        val nextShuffle = !cur.shuffle
        store.setShuffle(nextShuffle)
        val active = cur.currentTrack
        val newQueue = if (nextShuffle && active != null) {
            if (unshuffledQueue.isEmpty()) unshuffledQueue = cur.queue
            listOf(active) + smartShuffleUpcoming(active, cur.queue.filterNot { it.videoId == active.videoId })
        } else if (unshuffledQueue.isNotEmpty()) {
            unshuffledQueue
        } else cur.queue
        val newIdx = active?.let { a -> newQueue.indexOfFirst { it.videoId == a.videoId }.takeIf { it >= 0 } } ?: 0
        _state.value = cur.copy(shuffle = nextShuffle, queue = newQueue, currentIndex = newIdx)
        store.saveQueue(newQueue, newIdx, cur.positionMs)
    }

    fun cycleRepeat() {
        val next = when (_state.value.repeat) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        store.setRepeat(next)
        _state.value = _state.value.copy(repeat = next)
    }

    fun setEqPreset(preset: EqPreset) {
        store.setEqPreset(preset)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setCustomBand(idx: Int, db: Float) {
        store.setCustomBand(idx, db)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setBassBoost(enabled: Boolean, strength: Int = store.state.value.bassStrength) {
        store.setBassBoost(enabled, strength)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSpatialAudio(enabled: Boolean) {
        store.setSpatialAudio(enabled)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSoundStyle(style: SoundStyle) {
        store.setSoundStyle(style)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSoundSpeed(speed: Float) {
        store.setSoundSpeed(speed)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSoundReverb(reverb: Float) {
        store.setSoundReverb(reverb)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSoundFilter(filterOpen: Float) {
        store.setSoundFilter(filterOpen)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSoundBypass(bypass: Boolean) {
        store.setSoundBypass(bypass)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setTransitionMode(mode: TransitionMode) {
        store.setTransitionMode(mode)
    }

    fun setAutomixSecs(secs: Int) {
        store.setAutomixSecs(secs)
    }

    fun setAutoMixEnabled(enabled: Boolean) {
        store.setAutoMixEnabled(enabled)
        if (!enabled) autoMixedFromId = ""
    }

    fun setAutoMixSmart(enabled: Boolean) {
        store.setAutoMixSmart(enabled)
    }

    fun setDefaultMixTiming(cueInSecs: Int, outroOffsetSecs: Int) {
        store.setDefaultMixTiming(cueInSecs, outroOffsetSecs)
    }

    fun stageMixTarget(target: TrackItem?) {
        val cur = _mixState.value
        _mixState.value = cur.copy(stagedTarget = target?.takeIf { it.isSong && it.videoId != _state.value.currentTrack?.videoId })
    }

    fun saveCustomMixRule(videoId: String, rule: CustomMixRule) {
        store.saveCustomMixRule(videoId, rule)
        if (_state.value.currentTrack?.videoId == videoId) {
            autoMixedFromId = ""
        }
    }

    fun removeCustomMixRule(videoId: String) {
        store.removeCustomMixRule(videoId)
        if (_state.value.currentTrack?.videoId == videoId) {
            autoMixedFromId = ""
        }
    }

    private fun resolveAutoMixTarget(curState: PlaybackUiState, curTrack: TrackItem): TrackItem? {
        val pinned = store.state.value.customMixRules[curTrack.videoId]?.targetTrack
        if (pinned != null && pinned.isSong && pinned.videoId != curTrack.videoId) return pinned
        val staged = _mixState.value.stagedTarget
        if (staged != null && staged.isSong && staged.videoId != curTrack.videoId) return staged
        val nextIdx = curState.currentIndex + 1
        val next = curState.queue.getOrNull(nextIdx)
            ?: if (curState.repeat == RepeatMode.ALL && curState.queue.size > 1) curState.queue.firstOrNull() else null
        return next?.takeIf { it.isSong && it.videoId != curTrack.videoId }
    }

    private fun maybeTriggerAutoMix(posMs: Long, durMs: Long) {
        val lib = store.state.value
        if (!lib.autoMixEnabled) return
        val curState = _state.value
        if (curState.repeat == RepeatMode.ONE) return
        val curTrack = curState.currentTrack ?: return
        if (durMs < 20_000L || posMs < 5_000L) {
            if (autoMixedFromId == curTrack.videoId && posMs < 5_000L) autoMixedFromId = ""
            return
        }
        val curMix = _mixState.value
        if (curMix.active || curMix.preparing || curMix.mashupActive) return
        val target = resolveAutoMixTarget(curState, curTrack) ?: return
        val plan = planSmartMix(curTrack, target, lib)
        val leadMs = ((plan.durationSecs + plan.outroOffsetSecs).coerceIn(2, 28) * 1000L)
            .coerceAtMost(durMs / 4L)
        if (durMs - posMs > leadMs + 2500L && autoMixedFromId == curTrack.videoId) {
            autoMixedFromId = ""
            return
        }
        if (autoMixedFromId == curTrack.videoId) return
        if (durMs - posMs <= leadMs) {
            autoMixedFromId = curTrack.videoId
            startMix(target, explicitPlan = plan, isAuto = true)
        }
    }

    private fun applyEqualPowerBlend(blend: Float, mode: TransitionMode) {
        val b = blend.coerceIn(0f, 1f)
        val normGain = if (store.state.value.normalizeVolume) (lastStream?.loudnessGain ?: 1f).coerceIn(0.78f, 1f) else 1f
        val volA = cos(b * PI * 0.5).toFloat() * normGain
        val volB = sin(b * PI * 0.5).toFloat()
        val filterOpen = when (mode) {
            TransitionMode.LOFI -> 1f - 0.72f * sin(b * PI).toFloat()
            TransitionMode.CLUB -> 1f - 0.35f * sin(b * PI).toFloat()
            else -> 1f
        }
        DropfastPlaybackService.instance?.setMixVolumes(volA, volB, filterOpen)
    }

    private fun completeMixToTarget(target: TrackItem, stream: StreamInfo) {
        val svc = DropfastPlaybackService.instance
        val resumePos = svc?.getDeckBPositionMs() ?: 0L
        val cur = _state.value
        val existingIdx = cur.queue.indexOfFirst { it.videoId == target.videoId }
        val (nextQ, nextIdx) = if (existingIdx >= 0) {
            cur.queue to existingIdx
        } else {
            val list = cur.queue.toMutableList()
            val insertAt = (cur.currentIndex + 1).coerceIn(0, list.size)
            list.add(insertAt, target)
            list to insertAt
        }
        lastStream = stream
        autoMixedFromId = ""
        _state.value = cur.copy(
            queue = nextQ,
            currentIndex = nextIdx,
            durationMs = stream.durationMs.takeIf { it > 0L } ?: target.parsedDurationMs(),
            positionMs = resumePos,
            error = null
        )
        playDirectUrl(target, stream.url, stream.loudnessGain, resumePos)
        svc?.stopDeckB()
        fetchLyrics(target)
        store.pushHistory(target)
        store.saveQueue(nextQ, nextIdx, resumePos)
        prefetchUpcoming()
        mixTargetStream = null
        _mixState.value = MixUiState()
    }

    fun startMix(target: TrackItem, explicitPlan: MixPlan? = null, isAuto: Boolean = false) {
        if (!target.isSong) return
        val curTrack = _state.value.currentTrack
        if (curTrack == null || curTrack.videoId == target.videoId) {
            playSingleWithRadio(target)
            return
        }
        mixJob?.cancel()
        val plan = explicitPlan ?: planSmartMix(curTrack, target, store.state.value)
        val durSecs = plan.durationSecs.coerceIn(2, 12)
        val startPosMs = (plan.cueInSecs.coerceIn(0, 45) * 1000L)
        val prevStaged = if (isAuto) null else _mixState.value.stagedTarget
        _mixState.value = MixUiState(
            active = false,
            preparing = true,
            target = target,
            stagedTarget = prevStaged,
            blend = 0f,
            plan = plan,
            isAuto = isAuto
        )
        mixJob = scope.launch {
            api.resolveStream(target.videoId).onSuccess { stream ->
                mixTargetStream = stream
                val svc = DropfastPlaybackService.instance
                if (svc == null) {
                    _mixState.value = MixUiState(stagedTarget = prevStaged, error = "Service audio belum siap")
                    return@onSuccess
                }
                val safeCue = if (stream.durationMs > 0L) startPosMs.coerceAtMost(stream.durationMs / 3L) else startPosMs
                svc.startDeckB(stream.url, initialVol = 0f, startPosMs = safeCue)
                _mixState.value = MixUiState(
                    active = true,
                    preparing = false,
                    target = target,
                    stagedTarget = prevStaged,
                    blend = 0f,
                    plan = plan,
                    isAuto = isAuto
                )
                val totalMs = durSecs * 1000L
                val stepMs = 60L
                var elapsed = 0L
                while (elapsed < totalMs) {
                    delay(stepMs)
                    elapsed += stepMs
                    val b = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    applyEqualPowerBlend(b, plan.mode)
                    _mixState.value = _mixState.value.copy(blend = b)
                }
                completeMixToTarget(target, stream)
            }.onFailure { err ->
                _mixState.value = MixUiState(stagedTarget = prevStaged, error = err.message ?: "Gagal memuat lagu B")
            }
        }
    }

    fun setMixBlend(blend: Float) {
        val b = blend.coerceIn(0f, 1f)
        val curMix = _mixState.value
        val target = curMix.target ?: return
        val stream = mixTargetStream
        if (!curMix.active || stream == null) return
        mixJob?.cancel()
        val mode = curMix.plan?.mode ?: store.state.value.transitionMode
        applyEqualPowerBlend(b, mode)
        _mixState.value = curMix.copy(blend = b)
        if (b >= 0.98f) {
            completeMixToTarget(target, stream)
        }
    }

    fun cancelMix() {
        mixJob?.cancel()
        mixTargetStream = null
        val staged = _mixState.value.stagedTarget
        val normGain = if (store.state.value.normalizeVolume) (lastStream?.loudnessGain ?: 1f).coerceIn(0.78f, 1f) else 1f
        val svc = DropfastPlaybackService.instance
        svc?.stopDeckB()
        svc?.setMixVolumes(normGain, 0f, 1f)
        _mixState.value = MixUiState(stagedTarget = staged)
    }

    fun startMashup(mashup: SavedMashup) {
        if (!mashup.trackA.isSong || !mashup.trackB.isSong) return
        mixJob?.cancel()
        val staged = mashup.trackB
        _mixState.value = MixUiState(preparing = true, target = mashup.trackB, stagedTarget = staged, activeMashup = mashup)
        val bal = mashup.balance.coerceIn(0f, 1f)
        val volA = cos(bal * PI * 0.5).toFloat()
        val volB = sin(bal * PI * 0.5).toFloat()
        val offAMs = mashup.offsetASecs.coerceIn(0, 180) * 1000L
        val offBMs = mashup.offsetBSecs.coerceIn(0, 180) * 1000L
        val curTrackId = _state.value.currentTrack?.videoId
        if (curTrackId != mashup.trackA.videoId) {
            playSingleWithRadio(mashup.trackA, offAMs)
        } else if (offAMs > 0L) {
            seekTo(offAMs)
        } else {
            mediaController?.play()
        }
        mixJob = scope.launch {
            api.resolveStream(mashup.trackB.videoId).onSuccess { stream ->
                val svc = DropfastPlaybackService.instance
                if (svc == null) {
                    _mixState.value = MixUiState(stagedTarget = staged, error = "Service audio belum siap")
                    return@onSuccess
                }
                val safeB = if (stream.durationMs > 0L) offBMs.coerceAtMost((stream.durationMs - 5000L).coerceAtLeast(0L)) else offBMs
                svc.startDeckB(
                    url = stream.url,
                    initialVol = volB,
                    startPosMs = safeB,
                    speed = mashup.speedB,
                    mashupMode = mashup.blendMode,
                    speedA = mashup.speedA
                )
                svc.updateMashup(volA, volB, mashup.speedA, mashup.speedB, mashup.blendMode)
                _mixState.value = MixUiState(
                    active = false,
                    preparing = false,
                    target = mashup.trackB,
                    stagedTarget = staged,
                    blend = bal,
                    mashupActive = true,
                    activeMashup = mashup
                )
            }.onFailure { err ->
                _mixState.value = MixUiState(stagedTarget = staged, error = err.message ?: "Gagal memuat lagu B untuk gabungan")
            }
        }
    }

    fun updateActiveMashup(balance: Float, speedA: Float, speedB: Float, mode: MashupBlendMode) {
        val curMix = _mixState.value
        val active = curMix.activeMashup ?: return
        val bal = balance.coerceIn(0f, 1f)
        val sA = speedA.coerceIn(0.80f, 1.25f)
        val sB = speedB.coerceIn(0.80f, 1.25f)
        val updated = active.copy(balance = bal, speedA = sA, speedB = sB, blendMode = mode)
        val volA = cos(bal * PI * 0.5).toFloat()
        val volB = sin(bal * PI * 0.5).toFloat()
        DropfastPlaybackService.instance?.updateMashup(volA, volB, sA, sB, mode)
        _mixState.value = curMix.copy(blend = bal, activeMashup = updated)
    }

    fun stopMashup() {
        cancelMix()
    }

    fun saveMashup(mashup: SavedMashup) {
        store.saveMashup(mashup)
    }

    fun removeMashup(id: String) {
        store.removeMashup(id)
    }

    fun setPlaying(shouldPlay: Boolean) {
        val mc = mediaController ?: return
        if (shouldPlay && !mc.isPlaying) {
            mc.play()
        } else if (!shouldPlay && mc.isPlaying) {
            mc.pause()
        }
    }

    fun playSyncedTrack(track: TrackItem, startPosMs: Long = 0L, playWhenReady: Boolean = true) {
        if (!track.isSong) return
        radioJob?.cancel()
        playJob?.cancel()
        unshuffledQueue = listOf(track)
        _state.value = _state.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            durationMs = track.parsedDurationMs(),
            positionMs = startPosMs,
            isLoading = true,
            error = null
        )
        triedFallbackForId = ""
        retriedCurrentId = ""
        if (mediaController == null) {
            pendingPlay = track to startPosMs
            return
        }
        playJob = scope.launch {
            api.resolveStream(track.videoId).onSuccess { stream ->
                lastStream = stream
                val mc = mediaController ?: return@onSuccess
                val meta = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.displayArtist)
                    .setArtworkUri(track.thumb.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.videoId)
                    .setUri(stream.url)
                    .setMediaMetadata(meta)
                    .build()
                mc.setMediaItem(mediaItem, startPosMs.coerceAtLeast(0L))
                mc.volume = if (store.state.value.normalizeVolume) stream.loudnessGain.coerceIn(0.78f, 1.0f) else 1.0f
                mc.prepare()
                if (playWhenReady) mc.play() else mc.pause()
                DropfastPlaybackService.instance?.applyAudioEffects()
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = playWhenReady,
                    durationMs = stream.durationMs.takeIf { it > 0L } ?: _state.value.durationMs
                )
                fetchLyrics(track)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    error = err.message ?: "Gagal memuat lagu room"
                )
            }
        }
    }

    fun setSoundLofi(enabled: Boolean) {
        store.setSoundLofi(enabled)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun setSound8d(enabled: Boolean) {
        store.setSound8d(enabled)
        DropfastPlaybackService.instance?.applyAudioEffects()
    }

    fun playQuizTrack(track: TrackItem) {
        if (!track.isSong) return
        radioJob?.cancel()
        unshuffledQueue = listOf(track)
        _state.value = _state.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            durationMs = track.parsedDurationMs(),
            positionMs = 0L,
            error = null
        )
        triedFallbackForId = ""
        retriedCurrentId = ""
        loadAndPlay(track, 0L)
    }

    fun setNormalizeVolume(enabled: Boolean) {
        store.setNormalizeVolume(enabled)
        val gain = lastStream?.loudnessGain ?: 1.0f
        mediaController?.volume = if (enabled) gain.coerceIn(0.78f, 1.0f) else 1.0f
    }

    fun setPreferHighQuality(enabled: Boolean) {
        store.setPreferHighQuality(enabled)
        api.clearStreamCache()
    }

    fun setAutoRadio(enabled: Boolean) {
        store.setAutoRadio(enabled)
        if (enabled) ensureRadioTail()
    }

    fun clearStreamCache() {
        api.clearStreamCache()
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.value = _state.value.copy(sleepMinutesLeft = null)
            return
        }
        _state.value = _state.value.copy(sleepMinutesLeft = minutes)
        sleepJob = scope.launch {
            for (left in minutes downTo 1) {
                _state.value = _state.value.copy(sleepMinutesLeft = left)
                delay(60_000L)
            }
            mediaController?.pause()
            _state.value = _state.value.copy(sleepMinutesLeft = null)
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun release() {
        playJob?.cancel()
        lyricsJob?.cancel()
        radioJob?.cancel()
        sleepJob?.cancel()
        mixJob?.cancel()
        DropfastPlaybackService.instance?.stopDeckB()
        mediaController?.release()
        mediaController = null
    }
}
