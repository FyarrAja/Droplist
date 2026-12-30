package com.dropfast.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dropfast.android.data.InnerTubeClient
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import com.dropfast.android.audio.MixUiState
import com.dropfast.android.audio.PlaybackUiState
import com.dropfast.android.model.BackdropMode
import com.dropfast.android.model.EQ_BAND_LABELS
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.RepeatMode
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

private val SLEEP_OPTIONS = listOf(null to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m")

class PlayerSheetActions(
    val onDismiss: () -> Unit,
    val onOpenWallpaper: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onToggleLike: (TrackItem) -> Unit,
    val onAddToPlaylist: (TrackItem) -> Unit,
    val onPlayQueueIndex: (Int) -> Unit,
    val onRemoveQueueIndex: (Int) -> Unit,
    val onMoveQueueItem: (Int, Int) -> Unit,
    val onSetEqPreset: (EqPreset) -> Unit,
    val onSetCustomBand: (Int, Float) -> Unit,
    val onSetBassBoost: (Boolean, Int) -> Unit,
    val onSetSpatialAudio: (Boolean) -> Unit,
    val onSetSoundBypass: (Boolean) -> Unit = {},
    val onSetSoundStyle: (SoundStyle) -> Unit = {},
    val onSetSoundSpeed: (Float) -> Unit = {},
    val onSetSoundFilter: (Float) -> Unit = {},
    val onSetSoundReverb: (Float) -> Unit = {},
    val onSetSoundLofi: (Boolean) -> Unit = {},
    val onSetSound8d: (Boolean) -> Unit = {},
    val onStartMix: (TrackItem) -> Unit = {},
    val onCancelMix: () -> Unit = {},
    val onMixBlendChange: (Float) -> Unit = {},
    val onSearchMixTracks: suspend (String) -> List<TrackItem> = { emptyList() },
    val onStageMixTarget: (TrackItem?) -> Unit = {},
    val onSetAutoMixEnabled: (Boolean) -> Unit = {},
    val onSetAutoMixSmart: (Boolean) -> Unit = {},
    val onSetDefaultMixTiming: (Int, Int) -> Unit = { _, _ -> },
    val onSaveCustomMixRule: (String, com.dropfast.android.model.CustomMixRule) -> Unit = { _, _ -> },
    val onRemoveCustomMixRule: (String) -> Unit = {},
    val onStartMashup: (com.dropfast.android.model.SavedMashup) -> Unit = {},
    val onUpdateMashup: (Float, Float, Float, com.dropfast.android.model.MashupBlendMode) -> Unit = { _, _, _, _ -> },
    val onStopMashup: () -> Unit = {},
    val onSaveMashup: (com.dropfast.android.model.SavedMashup) -> Unit = {},
    val onRemoveMashup: (String) -> Unit = {},
    val onSetTransitionMode: (TransitionMode) -> Unit = {},
    val onSetAutomixSecs: (Int) -> Unit = {},
    val onSetLyricStyle: (LyricStyle) -> Unit = {},
    val onOpenSleepClock: () -> Unit = {},
    val onSetNormalize: (Boolean) -> Unit,
    val onSetSleepTimer: (Int?) -> Unit
)

@Composable
fun PlayerSheet(
    playback: PlaybackUiState,
    library: PersistedLibrary,
    mixState: MixUiState = MixUiState(),
    actions: PlayerSheetActions
) {
    val track = playback.currentTrack ?: return
    val isLiked = remember(library.liked, library.accountLiked, track.key) {
        library.allLiked.any { it.key == track.key }
    }
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val sheetHaze = remember { HazeState() }
    val ctx = LocalContext.current

    // Adaptive per-song palette extracted from real artwork + mood keywords.
    var rawVibe by remember(track.videoId) {
        mutableStateOf(SongVibe(Color(0xFFC8D2FF), Color(0xFFF2F4FA), Color(0xFF4A588A), "Balanced"))
    }
    LaunchedEffect(track.videoId, track.thumb) {
        rawVibe = SongVibeEngine.detect(ctx, track)
    }
    val vibePrimary by animateColorAsState(rawVibe.primary, tween(750, easing = FastOutSlowInEasing), label = "vibe-p")
    val vibeSecondary by animateColorAsState(rawVibe.secondary, tween(750, easing = FastOutSlowInEasing), label = "vibe-s")
    val vibeGlow by animateColorAsState(rawVibe.glow, tween(750, easing = FastOutSlowInEasing), label = "vibe-g")
    val activeVibe = SongVibe(vibePrimary, vibeSecondary, vibeGlow, rawVibe.label)

    var mode by rememberSaveable { mutableIntStateOf(if (landscape) 1 else 0) }
    val hasLyrics = playback.lyrics != null && playback.lyrics.lines.isNotEmpty()
    LaunchedEffect(track.videoId, playback.lyricsLoading, hasLyrics) {
        if (mode == 1 && !playback.lyricsLoading && !hasLyrics) {
            mode = 0
        }
    }

    val dspTag = remember(library.eqPreset, library.bassBoost, library.spatialAudio) {
        buildList {
            add(library.eqPreset.label)
            if (library.bassBoost) add("Bass")
            if (library.spatialAudio) add("Spatial")
        }.joinToString(" · ")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackdrop(
            mode = if (library.backdropMode == BackdropMode.IMAGE) BackdropMode.IMAGE else BackdropMode.ARTWORK,
            artworkUrl = track.thumb,
            customImagePath = library.backdropImagePath,
            dim = (library.backdropDim + 0.14f).coerceIn(0.24f, 0.72f),
            blurWallpaper = true,
            animate = library.backdropAnimate,
            isPlaying = playback.isPlaying
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x52090A0D), Color(0x6E090A0D), Color(0x96090A0D))
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(vibeGlow.copy(alpha = 0.14f), Color.Transparent),
                        radius = 1200f
                    )
                )
        )

        if (landscape) {
            PlayerLandscapeBody(
                track = track,
                playback = playback,
                library = library,
                mixState = mixState,
                activeVibe = activeVibe,
                isLiked = isLiked,
                dspTag = dspTag,
                mode = mode,
                onModeChange = { mode = it },
                actions = actions
            )
        } else {
            PlayerPortraitBody(
                track = track,
                playback = playback,
                library = library,
                mixState = mixState,
                activeVibe = activeVibe,
                isLiked = isLiked,
                dspTag = dspTag,
                hasLyrics = hasLyrics,
                mode = mode,
                sheetHaze = sheetHaze,
                onModeChange = { mode = it },
                actions = actions
            )
        }
    }
}

@Composable
private fun PlayerLandscapeBody(
    track: TrackItem,
    playback: PlaybackUiState,
    library: PersistedLibrary,
    mixState: MixUiState,
    activeVibe: SongVibe,
    isLiked: Boolean,
    dspTag: String,
    mode: Int,
    onModeChange: (Int) -> Unit,
    actions: PlayerSheetActions
) {
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    val dur = playback.durationMs.coerceAtLeast(1L)
    val liveProgress = (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val displayProgress = if (scrubbing) scrubValue else liveProgress

    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(
            modifier = Modifier.weight(0.46f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = actions.onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = DropfastColors.Text, modifier = Modifier.size(28.dp))
                }
                Row {
                    IconButton(onClick = actions.onOpenWallpaper) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = "Backdrop", tint = DropfastColors.Muted, modifier = Modifier.size(20.dp))
                    }
                    AnimatedLikeButton(liked = isLiked, onClick = { actions.onToggleLike(track) }, iconSize = 22.dp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Crossfade(targetState = track.thumb, animationSpec = tween(320), label = "land-art") { url ->
                    ArtworkImage(
                        url = url,
                        size = 148.dp,
                        cornerRadius = 18.dp,
                        modifier = Modifier.shadow(16.dp, RoundedCornerShape(18.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.headlineMedium, color = DropfastColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(track.displayArtist, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(dspTag, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1)
                    if (!playback.error.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(playback.error, style = MaterialTheme.typography.bodySmall, color = DropfastColors.WarnAmber, maxLines = 2)
                    }
                }
            }
            TransportControls(
                playback = playback,
                displayProgress = displayProgress,
                scrubbing = scrubbing,
                scrubValue = scrubValue,
                dur = dur,
                compact = true,
                onScrubChange = { scrubbing = true; scrubValue = it },
                onScrubEnd = { scrubbing = false; actions.onSeek((scrubValue * dur).toLong()) },
                onToggleShuffle = actions.onToggleShuffle,
                onPrev = actions.onPrev,
                onTogglePlay = actions.onTogglePlay,
                onNext = actions.onNext,
                onCycleRepeat = actions.onCycleRepeat
            )
        }

        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .softGlass(shape = RoundedCornerShape(22.dp), tintColor = Color(0x8816161B), sheenAlpha = 0.12f)
                .padding(12.dp)
        ) {
            val rightTab = if (mode in 1..3) mode else 1
            GlassSegmentedControl(
                items = listOf(
                    "Lirik" to Icons.Rounded.Lyrics,
                    "Antrean" to Icons.AutoMirrored.Rounded.QueueMusic,
                    "EQ" to Icons.Rounded.Equalizer
                ),
                selectedIndex = (rightTab - 1).coerceIn(0, 2),
                onSelect = { onModeChange(it + 1) },
                height = 44.dp,
                solidActivePill = false,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                targetState = rightTab,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                label = "land-panel",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { t ->
                when (t) {
                    1 -> LyricsPanel(
                        playback = playback,
                        vibe = activeVibe,
                        lyricStyle = library.lyricStyle,
                        onSetLyricStyle = actions.onSetLyricStyle,
                        onSeek = actions.onSeek
                    )
                    2 -> QueuePanel(playback = playback, onPlay = actions.onPlayQueueIndex, onRemove = actions.onRemoveQueueIndex, onMove = actions.onMoveQueueItem)
                    else -> EqPanel(
                        library = library,
                        playback = playback,
                        mixState = mixState,
                        sleepMinutesLeft = playback.sleepMinutesLeft,
                        actions = actions
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerPortraitBody(
    track: TrackItem,
    playback: PlaybackUiState,
    library: PersistedLibrary,
    mixState: MixUiState,
    activeVibe: SongVibe,
    isLiked: Boolean,
    dspTag: String,
    hasLyrics: Boolean,
    mode: Int,
    sheetHaze: HazeState,
    onModeChange: (Int) -> Unit,
    actions: PlayerSheetActions
) {
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    val dur = playback.durationMs.coerceAtLeast(1L)
    val liveProgress = (playback.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val displayProgress = if (scrubbing) scrubValue else liveProgress
    val portraitModeIds = if (hasLyrics) listOf(0, 1, 2, 3) else listOf(0, 2, 3)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .softGlass(CircleShape, tintColor = Color(0x30FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                    .clickable(onClick = actions.onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = DropfastColors.Text, modifier = Modifier.size(24.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (playback.sleepMinutesLeft != null) "Sleep ${playback.sleepMinutesLeft}m" else "Sedang Diputar",
                    style = MaterialTheme.typography.labelSmall,
                    color = DropfastColors.Muted
                )
                Text(dspTag, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .softGlass(CircleShape, tintColor = Color(0x30FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                        .clickable { actions.onAddToPlaylist(track) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Tambah ke playlist", tint = DropfastColors.Text, modifier = Modifier.size(19.dp))
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .softGlass(CircleShape, tintColor = Color(0x30FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                        .clickable(onClick = actions.onOpenWallpaper),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = "Backdrop", tint = DropfastColors.Text, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .softGlass(CircleShape, tintColor = Color(0x30FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedLikeButton(liked = isLiked, onClick = { actions.onToggleLike(track) }, iconSize = 20.dp)
                }
            }
        }

        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) + slideInVertically { it / 12 }) togetherWith
                    (fadeOut(tween(180)) + slideOutVertically { -it / 12 })
            },
            label = "player-mode",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { m ->
            when (m) {
                0 -> CoverPanel(track = track, error = playback.error)
                1 -> LyricsPanel(
                    playback = playback,
                    vibe = activeVibe,
                    lyricStyle = library.lyricStyle,
                    onSetLyricStyle = actions.onSetLyricStyle,
                    onSeek = actions.onSeek
                )
                2 -> QueuePanel(playback = playback, onPlay = actions.onPlayQueueIndex, onRemove = actions.onRemoveQueueIndex, onMove = actions.onMoveQueueItem)
                else -> EqPanel(
                    library = library,
                    playback = playback,
                    mixState = mixState,
                    sleepMinutesLeft = playback.sleepMinutesLeft,
                    actions = actions
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            AnimatedContent(
                targetState = track,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                label = "player-title"
            ) { t ->
                Column {
                    Text(t.title, style = MaterialTheme.typography.displaySmall, color = DropfastColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.displayArtist, style = MaterialTheme.typography.bodyMedium, color = Color(0xD8ECEEF2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!playback.error.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${playback.error} · Ketuk Play untuk coba lagi",
                            style = MaterialTheme.typography.bodySmall,
                            color = DropfastColors.WarnAmber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            TransportControls(
                playback = playback,
                displayProgress = displayProgress,
                scrubbing = scrubbing,
                scrubValue = scrubValue,
                dur = dur,
                compact = false,
                onScrubChange = { scrubbing = true; scrubValue = it },
                onScrubEnd = { scrubbing = false; actions.onSeek((scrubValue * dur).toLong()) },
                onToggleShuffle = actions.onToggleShuffle,
                onPrev = actions.onPrev,
                onTogglePlay = actions.onTogglePlay,
                onNext = actions.onNext,
                onCycleRepeat = actions.onCycleRepeat
            )
            Spacer(Modifier.height(14.dp))
            val segItems = if (hasLyrics) {
                listOf(
                    "Cover" to Icons.Rounded.Wallpaper,
                    "Lirik" to Icons.Rounded.Lyrics,
                    "Antrean" to Icons.AutoMirrored.Rounded.QueueMusic,
                    "EQ" to Icons.Rounded.Equalizer
                )
            } else {
                listOf(
                    "Cover" to Icons.Rounded.Wallpaper,
                    "Antrean" to Icons.AutoMirrored.Rounded.QueueMusic,
                    "EQ" to Icons.Rounded.Equalizer
                )
            }
            GlassSegmentedControl(
                items = segItems,
                selectedIndex = portraitModeIds.indexOf(mode).coerceAtLeast(0),
                onSelect = { idx -> onModeChange(portraitModeIds.getOrElse(idx) { 0 }) },
                height = 58.dp,
                solidActivePill = false,
                hazeState = sheetHaze,
                stacked = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TransportControls(
    playback: PlaybackUiState,
    displayProgress: Float,
    scrubbing: Boolean,
    scrubValue: Float,
    dur: Long,
    compact: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        DropfastSlider(
            value = displayProgress,
            onValueChange = onScrubChange,
            onValueChangeFinished = onScrubEnd,
            valueRange = 0f..1f
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMs(if (scrubbing) (scrubValue * dur).toLong() else playback.positionMs), style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
            Text(formatMs(playback.durationMs), style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
        }
        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ToggleIconBtn(Icons.Rounded.Shuffle, "Shuffle", playback.shuffle, onToggleShuffle)
            IconButton(onClick = onPrev, modifier = Modifier.size(if (compact) 42.dp else 48.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = DropfastColors.Text, modifier = Modifier.size(if (compact) 28.dp else 34.dp))
            }
            Box(
                modifier = Modifier
                    .size(if (compact) 54.dp else 66.dp)
                    .pressScale(0.94f)
                    .shadow(14.dp, CircleShape, ambientColor = Color(0x99000000))
                    .glassButtonPill(active = true, shape = CircleShape)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                if (playback.isLoading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                } else {
                    DropfastPlayPauseIcon(
                        isPlaying = playback.isPlaying,
                        color = Color.White,
                        size = if (compact) 21.dp else 25.dp
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(if (compact) 42.dp else 48.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = DropfastColors.Text, modifier = Modifier.size(if (compact) 28.dp else 34.dp))
            }
            ToggleIconBtn(
                icon = if (playback.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                desc = "Repeat",
                active = playback.repeat != RepeatMode.OFF,
                onClick = onCycleRepeat
            )
        }
    }
}

@Composable
private fun ToggleIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
            Icon(icon, contentDescription = desc, tint = if (active) DropfastColors.Text else DropfastColors.Faint)
        }
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (active) DropfastColors.Accent else Color.Transparent)
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .pressScale(0.95f)
            .clip(CircleShape)
            .background(if (active) DropfastColors.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = if (active) DropfastColors.OnAccent else DropfastColors.Muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) DropfastColors.OnAccent else DropfastColors.Muted)
    }
}

@Composable
private fun CoverPanel(track: TrackItem, error: String?) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Crossfade(targetState = track.thumb, animationSpec = tween(360), label = "cover-art") { url ->
            ArtworkImage(
                url = url,
                size = 296.dp,
                cornerRadius = 22.dp,
                modifier = Modifier
                    .shadow(24.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x99000000), spotColor = Color(0xCC000000))
                    .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(22.dp))
            )
        }
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(text = error, style = MaterialTheme.typography.bodySmall, color = DropfastColors.WarnAmber, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LyricsPanel(
    playback: PlaybackUiState,
    vibe: SongVibe,
    lyricStyle: LyricStyle,
    onSetLyricStyle: (LyricStyle) -> Unit,
    onSeek: (Long) -> Unit
) {
    val lyrics = playback.lyrics
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LyricStyle.entries.forEach { st ->
                val active = lyricStyle == st
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) DropfastColors.Accent else Color(0x1CFFFFFF))
                        .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x2EFFFFFF), CircleShape)
                        .clickable { onSetLyricStyle(st) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        st.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) DropfastColors.OnAccent else Color.White,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        if (playback.lyricsLoading) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                listOf(0.54f, 0.88f, 0.68f, 0.44f).forEachIndexed { i, w ->
                    Box(
                        Modifier
                            .fillMaxWidth(w)
                            .height(if (i == 1) 34.dp else 18.dp)
                            .clip(CircleShape)
                            .dropfastShimmer()
                    )
                    Spacer(Modifier.height(if (i == 1) 18.dp else 14.dp))
                }
            }
            return@Column
        }
        if (lyrics == null || lyrics.lines.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Lirik tidak tersedia untuk lagu ini.", style = MaterialTheme.typography.bodyLarge, color = DropfastColors.Faint)
            }
            return@Column
        }

        var quantizedPosMs by remember { mutableLongStateOf(playback.positionMs) }
        var anchorPosMs by remember { mutableLongStateOf(playback.positionMs) }
        var anchorWallMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

        LaunchedEffect(playback.positionMs, playback.isPlaying) {
            anchorPosMs = playback.positionMs
            anchorWallMs = System.currentTimeMillis()
            quantizedPosMs = playback.positionMs
        }

        LaunchedEffect(playback.isPlaying, lyrics.synced) {
            if (!playback.isPlaying || !lyrics.synced) return@LaunchedEffect
            var lastBucket = -1L
            while (isActive) {
                withFrameNanos {
                    val elapsed = (System.currentTimeMillis() - anchorWallMs).coerceAtLeast(0L)
                    val now = anchorPosMs + elapsed
                    val bucket = now / 45L
                    if (bucket != lastBucket) {
                        lastBucket = bucket
                        quantizedPosMs = now
                    }
                }
            }
        }

        val activeIdx = if (lyrics.synced) {
            lyrics.lines.indexOfLast { it.timeMs <= quantizedPosMs + 180L }.coerceAtLeast(0)
        } else -1

        LaunchedEffect(activeIdx) {
            if (lyrics.synced && activeIdx >= 0) {
                listState.animateScrollToItem(activeIdx, scrollOffset = 0)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.12f to Color.Black,
                            0.84f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            val topPad = (maxHeight * 0.24f).coerceAtLeast(52.dp)
            val bottomPad = (maxHeight * 0.44f).coerceAtLeast(96.dp)

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 8.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                itemsIndexed(lyrics.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                    val isActive = lyrics.synced && idx == activeIdx
                    val dist = if (lyrics.synced) kotlin.math.abs(idx - activeIdx) else 0
                    val targetAlpha = when {
                        !lyrics.synced -> 0.94f
                        isActive -> 1f
                        dist == 1 -> 0.56f
                        dist == 2 -> 0.28f
                        else -> 0.14f
                    }
                    val animAlpha by animateFloatAsState(targetAlpha, tween(300, easing = FastOutSlowInEasing), label = "lyr-a")
                    val animScale by animateFloatAsState(
                        if (isActive) 1f else if (dist == 1) 0.94f else 0.90f,
                        tween(320, easing = FastOutSlowInEasing),
                        label = "lyr-s"
                    )
                    val nextStart = lyrics.lines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 3400L)
                    val lineDurMs = (nextStart - line.timeMs).coerceIn(1100L, 6200L)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = animAlpha
                                scaleX = animScale
                                scaleY = animScale
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                            }
                            .padding(vertical = if (isActive) 4.dp else 1.dp, horizontal = 4.dp)
                    ) {
                        // Require intentional double-tap on the lyric text so random single taps or scrolls never rewind the song.
                        val seekMod = if (lyrics.synced) {
                            Modifier.pointerInput(line.timeMs) {
                                detectTapGestures(onDoubleTap = {
                                    anchorPosMs = line.timeMs
                                    anchorWallMs = System.currentTimeMillis()
                                    quantizedPosMs = line.timeMs
                                    onSeek(line.timeMs)
                                })
                            }
                        } else Modifier
                        Box(modifier = seekMod.clip(RoundedCornerShape(10.dp))) {
                            if (isActive && lyricStyle == LyricStyle.KINETIC) {
                                KineticActiveLyric(
                                    text = line.text,
                                    lineIndex = idx,
                                    vibe = vibe,
                                    lineStartMs = line.timeMs,
                                    lineDurMs = lineDurMs,
                                    posMs = quantizedPosMs
                                )
                            } else if (isActive && lyricStyle == LyricStyle.SPLIT) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = line.text,
                                        fontFamily = DisplayFont,
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DropfastColors.Accent,
                                        lineHeight = 33.sp
                                    )
                                    Box(Modifier.fillMaxWidth(0.32f).height(2.dp).clip(CircleShape).background(DropfastColors.Accent.copy(alpha = 0.65f)))
                                }
                            } else {
                                Text(
                                    text = line.text,
                                    fontFamily = OnestFont,
                                    fontSize = if (!lyrics.synced) 18.sp else if (isActive) 22.sp else 16.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isActive) DropfastColors.Accent else Color.White,
                                    lineHeight = if (isActive) 27.sp else 22.sp
                                )
                            }
                        }
                    }
                }
                if (lyrics.source.isNotBlank()) {
                    item {
                        Text("Sumber: ${lyrics.source}", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun KineticActiveLyric(
    text: String,
    lineIndex: Int,
    vibe: SongVibe,
    lineStartMs: Long,
    lineDurMs: Long,
    posMs: Long
) {
    val words = remember(text) { text.trim().split(Regex("\\s+")).filter { it.isNotBlank() } }
    if (words.isEmpty()) return

    val variant = lineIndex % 4
    val palette = vibe.palette
    val leadTone = palette.getOrElse(lineIndex % palette.size) { vibe.primary }
    val tailTone = palette.getOrElse((lineIndex + 1) % palette.size) { vibe.secondary }

    val frac = ((posMs - lineStartMs).toFloat() / lineDurMs.toFloat()).coerceIn(0f, 1.05f)
    val glowShadow = Shadow(vibe.glow.copy(alpha = 0.65f), Offset(0f, 3f), 14f)

    if (variant == 0 && words.size >= 3) {
        val leadWords = remember(words) { words.dropLast(1) }
        val tailWord = remember(words) { words.last().lowercase() }
        val leadRatio = leadWords.size.toFloat() / words.size.toFloat()
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            val leadAnnotated = buildAnnotatedString {
                leadWords.forEachIndexed { wi, w ->
                    val wStart = wi.toFloat() / words.size.toFloat()
                    val wEnd = (wi + 1).toFloat() / words.size.toFloat()
                    val lit = ((frac - wStart) / (wEnd - wStart + 0.001f)).coerceIn(0f, 1f)
                    withStyle(SpanStyle(color = leadTone.copy(alpha = 0.36f + 0.64f * lit))) { append(w.uppercase()) }
                    if (wi < leadWords.lastIndex) append(" ")
                }
            }
            Text(
                text = leadAnnotated,
                style = TextStyle(
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 37.sp,
                    lineHeight = 38.sp,
                    letterSpacing = 0.4.sp,
                    shadow = glowShadow
                )
            )
            val tailLit = ((frac - leadRatio) / (1f - leadRatio + 0.001f)).coerceIn(0f, 1f)
            Text(
                text = tailWord,
                style = TextStyle(
                    fontFamily = OnestFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 27.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-0.5).sp,
                    color = tailTone.copy(alpha = 0.40f + 0.60f * tailLit),
                    shadow = glowShadow
                )
            )
        }
        return
    }

    val (style, baseColor, upper) = when (variant) {
        1 -> Triple(
            TextStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold, fontSize = 29.sp, lineHeight = 35.sp, shadow = glowShadow),
            leadTone,
            false
        )
        2 -> Triple(
            TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.SemiBold, fontSize = 27.sp, lineHeight = 33.sp, letterSpacing = (-0.5).sp, shadow = glowShadow),
            tailTone,
            false
        )
        else -> Triple(
            TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 38.sp, letterSpacing = 0.4.sp, shadow = glowShadow),
            leadTone,
            true
        )
    }

    val annotated = buildAnnotatedString {
        words.forEachIndexed { wi, w ->
            val wStart = wi.toFloat() / words.size.toFloat()
            val wEnd = (wi + 1).toFloat() / words.size.toFloat()
            val lit = ((frac - wStart) / (wEnd - wStart + 0.001f)).coerceIn(0f, 1f)
            withStyle(SpanStyle(color = baseColor.copy(alpha = 0.36f + 0.64f * lit))) {
                append(if (upper) w.uppercase() else w)
            }
            if (wi < words.lastIndex) append(" ")
        }
    }
    Text(text = annotated, style = style)
}

@Composable
private fun QueuePanel(
    playback: PlaybackUiState,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit
) {
    if (playback.queue.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Antrean kosong.", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Faint)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(playback.queue, key = { idx, it -> "${it.videoId}_$idx" }) { idx, item ->
            val isCurrent = idx == playback.currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isCurrent) Color(0xB820222C) else Color(0x70101116))
                    .border(
                        width = if (isCurrent) 0.9.dp else 0.5.dp,
                        color = if (isCurrent) Color(0x55FFFFFF) else Color(0x1EFFFFFF),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onPlay(idx) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(url = item.thumb, size = 40.dp, cornerRadius = 8.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.displayArtist, style = MaterialTheme.typography.bodySmall, color = Color(0xCCDFE2E8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (idx > 0) {
                    IconButton(onClick = { onMove(idx, idx - 1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Naik", tint = Color(0xCCFFFFFF), modifier = Modifier.size(16.dp))
                    }
                }
                if (idx < playback.queue.lastIndex) {
                    IconButton(onClick = { onMove(idx, idx + 1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Turun", tint = Color(0xCCFFFFFF), modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(onClick = { onRemove(idx) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color(0xAAFFFFFF), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun EqPanel(
    library: PersistedLibrary,
    playback: PlaybackUiState,
    mixState: MixUiState,
    sleepMinutesLeft: Int?,
    actions: PlayerSheetActions
) {
    val mixCandidates = remember(playback.queue, library.liked, library.history) {
        playback.queue.drop((playback.currentIndex + 1).coerceAtLeast(0)) + library.allLiked + library.history
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MixEqStudio(
                library = library,
                currentTrack = playback.currentTrack,
                mixState = mixState,
                mixCandidates = mixCandidates,
                onSearchTracks = actions.onSearchMixTracks,
                onStartMix = actions.onStartMix,
                onCancelMix = actions.onCancelMix,
                onMixBlendChange = actions.onMixBlendChange,
                onStageMixTarget = actions.onStageMixTarget,
                onSetAutoMixEnabled = actions.onSetAutoMixEnabled,
                onSetAutoMixSmart = actions.onSetAutoMixSmart,
                onSetDefaultMixTiming = actions.onSetDefaultMixTiming,
                onSaveCustomMixRule = actions.onSaveCustomMixRule,
                onRemoveCustomMixRule = actions.onRemoveCustomMixRule,
                onStartMashup = actions.onStartMashup,
                onUpdateMashup = actions.onUpdateMashup,
                onStopMashup = actions.onStopMashup,
                onSaveMashup = actions.onSaveMashup,
                onRemoveMashup = actions.onRemoveMashup,
                onSetTransitionMode = actions.onSetTransitionMode,
                onSetAutomixSecs = actions.onSetAutomixSecs,
                onSetEqPreset = actions.onSetEqPreset,
                onSetCustomBand = actions.onSetCustomBand,
                onSetBassBoost = actions.onSetBassBoost,
                onSetSpatialAudio = actions.onSetSpatialAudio,
                onSetSoundBypass = actions.onSetSoundBypass,
                onSetSoundStyle = actions.onSetSoundStyle,
                onSetSoundSpeed = actions.onSetSoundSpeed,
                onSetSoundFilter = actions.onSetSoundFilter,
                onSetSoundReverb = actions.onSetSoundReverb,
                onSetSoundLofi = actions.onSetSoundLofi,
                onSetSound8d = actions.onSetSound8d
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .softGlass(RoundedCornerShape(18.dp), tintColor = Color(0x52161720), sheenAlpha = 0.12f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Normalisasi Volume", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                        Text("Level konsisten tanpa clipping", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                    }
                    DropfastSwitch(checked = library.normalizeVolume, onCheckedChange = actions.onSetNormalize)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sleepMinutesLeft != null) "Sleep Timer ($sleepMinutesLeft menit lagi)" else "Sleep Timer",
                        style = MaterialTheme.typography.labelMedium,
                        color = DropfastColors.Muted
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                            .border(0.7.dp, Color(0x36FFFFFF), CircleShape)
                            .clickable { actions.onOpenSleepClock() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Buka Jam Tidur", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SLEEP_OPTIONS.forEach { (mins, label) ->
                        val active = (mins == null && sleepMinutesLeft == null) || (mins != null && sleepMinutesLeft == mins)
                        PresetPill(label, active, Modifier.weight(1f)) { actions.onSetSleepTimer(mins) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetPill(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .pressScale(0.95f)
            .glassButtonPill(active = active, shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) Color.White else Color(0xC8CFCFD6), maxLines = 1)
    }
}

@Composable
private fun EqCurvePreview(gains: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        drawLine(Color(0x26FFFFFF), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
        if (gains.size < 2) return@Canvas

        val pts = gains.mapIndexed { idx, db ->
            val x = w * idx / (gains.size - 1).toFloat()
            val y = midY - (db / 12f).coerceIn(-1f, 1f) * (h * 0.44f)
            Offset(x, y)
        }
        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val cx = (p0.x + p1.x) * 0.5f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            fillPath,
            brush = Brush.verticalGradient(listOf(Color(0x4AFFFFFF), Color(0x04FFFFFF)))
        )
        drawPath(linePath, color = Color.White, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

@Composable
private fun VerticalEqFader(
    label: String,
    valueDb: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val norm = ((valueDb + 12f) / 24f).coerceIn(0f, 1f)
    val smoothNorm by animateFloatAsState(targetValue = norm, animationSpec = tween(120), label = "fader")

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = if (kotlin.math.abs(valueDb) < 0.05f) "0" else "%+.0f".format(valueDb),
            style = MaterialTheme.typography.labelSmall,
            color = if (kotlin.math.abs(valueDb) < 0.05f) DropfastColors.Faint else DropfastColors.Text,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(112.dp)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val f = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onChange(((f * 24f) - 12f).coerceIn(-12f, 12f))
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val f = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onChange(((f * 24f) - 12f).coerceIn(-12f, 12f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val padY = 8.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val midY = padY + usableH * 0.5f
                val thumbY = padY + usableH * (1f - smoothNorm)
                val trackW = 4.dp.toPx()

                // Track background
                drawRoundRect(
                    color = Color(0x2CFFFFFF),
                    topLeft = Offset(cx - trackW * 0.5f, padY),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW, trackW)
                )
                // Active bar from center 0dB line
                val topY = minOf(midY, thumbY)
                val segH = kotlin.math.abs(thumbY - midY).coerceAtLeast(2f)
                drawRoundRect(
                    color = DropfastColors.Accent,
                    topLeft = Offset(cx - trackW * 0.5f, topY),
                    size = Size(trackW, segH),
                    cornerRadius = CornerRadius(trackW, trackW)
                )
                // Tiny 0dB center notch
                drawLine(Color(0x55FFFFFF), Offset(cx - 8f, midY), Offset(cx + 8f, midY), strokeWidth = 1.2f)
                // Thumb dot
                drawCircle(Color(0x44000000), radius = 8.5.dp.toPx(), center = Offset(cx, thumbY + 1f))
                drawCircle(Color.White, radius = 6.5.dp.toPx(), center = Offset(cx, thumbY))
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1)
    }
}
