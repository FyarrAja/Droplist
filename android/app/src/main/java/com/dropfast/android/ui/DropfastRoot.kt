package com.dropfast.android.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.dropfast.android.BuildConfig
import com.dropfast.android.R
import com.dropfast.android.audio.PlaybackController
import com.dropfast.android.data.DEFAULT_RELAY_URL
import com.dropfast.android.data.DropfastStore
import com.dropfast.android.data.InnerTubeClient
import com.dropfast.android.data.ListenRelayClient
import com.dropfast.android.data.ListenSessionState
import com.dropfast.android.data.PlaylistLinkKind
import com.dropfast.android.data.PlaylistLinkSync
import com.dropfast.android.data.ReleaseUpdate
import com.dropfast.android.data.RoomState
import com.dropfast.android.data.SupportAdManager
import com.dropfast.android.data.UpdateChecker
import com.dropfast.android.data.exportBackupJson
import com.dropfast.android.data.exportCsv
import com.dropfast.android.data.exportM3u8
import com.dropfast.android.data.importBackupJson
import com.dropfast.android.data.parseM3u
import com.dropfast.android.data.parsePlaylistEntries
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import com.dropfast.android.model.BackdropMode
import com.dropfast.android.model.SectionBlock
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

@Composable
fun DropfastRoot(
    api: InnerTubeClient,
    store: DropfastStore,
    playback: PlaybackController,
    openUpdateRequest: Boolean = false,
    onConsumeOpenUpdate: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdropHaze = remember { HazeState() }
    val config = LocalConfiguration.current
    val isLandscape = config.screenWidthDp > config.screenHeightDp && config.screenHeightDp < 560

    val library by store.state.collectAsState()
    // Subscribe only to coarse playback fields here so 400ms positionMs ticks never recompose Home, Search, or Library.
    val currentTrack by remember(playback) {
        playback.state.map { it.currentTrack }.distinctUntilChanged()
    }.collectAsState(initial = playback.state.value.currentTrack)
    val isPlaying by remember(playback) {
        playback.state.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsState(initial = playback.state.value.isPlaying)
    val sleepMinutesLeft by remember(playback) {
        playback.state.map { it.sleepMinutesLeft }.distinctUntilChanged()
    }.collectAsState(initial = playback.state.value.sleepMinutesLeft)

    val likedList = remember(library.liked, library.accountLiked) { library.allLiked }
    val likedIds = remember(likedList) { likedList.map { it.key }.toSet() }

    val homeListState = remember { LazyListState() }
    val searchListState = remember { LazyListState() }
    val libListState = remember { LazyListState() }
    val lastAccountSyncMs = remember { longArrayOf(0L) }

    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var profileInitialTab by remember { mutableIntStateOf(0) }
    var showWallpaper by remember { mutableStateOf(false) }
    var showSleepClock by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf("Ekspor atau pulihkan lagu favorit, riwayat, dan setelan suara dalam JSON.") }
    DropfastColors.applyAccent(library.accentTheme)

    LaunchedEffect(openUpdateRequest) {
        if (openUpdateRequest) {
            profileInitialTab = 4
            showProfile = true
            onConsumeOpenUpdate()
        }
    }
    var playlistTarget by remember { mutableStateOf<TrackItem?>(null) }
    var playlistToast by remember { mutableStateOf<Pair<TrackItem, String>?>(null) }
    var likeBurstOrigin by remember { mutableStateOf<Offset?>(null) }
    var likeBurstId by remember { mutableIntStateOf(0) }
    var showIntro by rememberSaveable { mutableStateOf(true) }
    var introAssetsReady by rememberSaveable { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var updateBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateBusy by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var updateMsg by remember { mutableStateOf("Versi terpasang v${BuildConfig.VERSION_NAME}") }
    var quizState by remember { mutableStateOf(QuizUiState()) }
    var listenSession by remember {
        mutableStateOf(
            ListenSessionState(
                serverUrl = DEFAULT_RELAY_URL,
                displayName = library.listenName.ifBlank { library.accountName.ifBlank { "Listener" } }
            )
        )
    }

    fun applyRoomSync(nextRoom: RoomState) {
        var next = listenSession.copy(room = nextRoom, isError = false)
        if (next.hostToken != null && next.memberId != null && nextRoom.hostId != next.memberId) {
            next = next.copy(hostToken = null)
        }
        if (quizState.hidingTrack) {
            listenSession = next
            return
        }
        val pb = playback.state.value
        val localVid = pb.currentTrack?.videoId.orEmpty()
        val np = nextRoom.nowPlaying
        if (next.isHost) {
            next = next.copy(syncStatus = "Host controlling")
            if (np != null && np.videoId != next.syncedVideoId) {
                next = next.copy(syncedVideoId = np.videoId, lastPushedVideoId = np.videoId)
                if (localVid != np.videoId) {
                    playback.playSyncedTrack(np.toTrackItem(), 0L, nextRoom.playing)
                }
            } else if (np == null && next.syncedVideoId.isNotEmpty()) {
                next = next.copy(syncedVideoId = "", lastPushedVideoId = "")
                playback.setPlaying(false)
            }
            listenSession = next
            return
        }
        if (np == null) {
            if (next.syncedVideoId.isNotEmpty()) {
                playback.setPlaying(false)
                next = next.copy(syncedVideoId = "")
            }
            listenSession = next.copy(syncStatus = "Menunggu host")
            return
        }
        if (localVid != np.videoId || next.syncedVideoId != np.videoId) {
            playback.playSyncedTrack(np.toTrackItem(), nextRoom.positionMs, nextRoom.playing)
            listenSession = next.copy(
                syncedVideoId = np.videoId,
                syncStatus = if (nextRoom.playing) "Menyinkronkan..." else "Dijeda host"
            )
            return
        }
        if (pb.isPlaying != nextRoom.playing) {
            playback.setPlaying(nextRoom.playing)
        }
        if (!nextRoom.playing) {
            listenSession = next.copy(syncStatus = "Dijeda host")
            return
        }
        if (pb.durationMs <= 0L) {
            listenSession = next.copy(syncStatus = "Buffering...")
            return
        }
        val diff = pb.positionMs - nextRoom.positionMs
        val nowMs = System.currentTimeMillis()
        if (abs(diff) > 3500L && nowMs - next.lastSeekSyncMs >= 2500L) {
            playback.seekTo(nextRoom.positionMs.coerceAtMost((pb.durationMs - 1000L).coerceAtLeast(0L)))
            listenSession = next.copy(lastSeekSyncMs = nowMs, syncStatus = "Resyncing...")
        } else {
            listenSession = next.copy(syncStatus = "Synced · ±${"%.1f".format(abs(diff) / 1000f)}s")
        }
    }

    fun sendHostControl(action: String, track: TrackItem? = null, posMs: Long? = null) {
        val cur = listenSession
        val room = cur.room ?: return
        val htok = cur.hostToken ?: return
        val payload = buildJsonObject {
            put("hostToken", htok)
            put("action", action)
            if (posMs != null) put("positionMs", posMs.coerceAtLeast(0L))
            if (track != null) {
                put("track", buildJsonObject {
                    put("videoId", track.videoId)
                    put("title", track.title)
                    put("artist", track.displayArtist)
                    put("thumb", track.thumb)
                    put("durationMs", posMs ?: track.parsedDurationMs())
                    put("requestedBy", cur.displayName)
                })
            }
        }
        listenSession = cur.copy(
            lastHostPushMs = System.currentTimeMillis(),
            syncedVideoId = if (action == "set_track" && track != null) track.videoId else cur.syncedVideoId,
            lastPushedVideoId = if (action == "set_track" && track != null) track.videoId else cur.lastPushedVideoId
        )
        scope.launch {
            ListenRelayClient.postAction(cur.serverUrl, room.code, "control", payload)
                .onSuccess { applyRoomSync(it) }
        }
    }

    LaunchedEffect(listenSession.room?.code) {
        val code = listenSession.room?.code ?: return@LaunchedEffect
        while (true) {
            delay(2000)
            val cur = listenSession
            val room = cur.room ?: break
            val pb = playback.state.value
            val localVid = pb.currentTrack?.videoId.orEmpty()
            val roomVid = room.nowPlaying?.videoId.orEmpty()
            val nowMs = System.currentTimeMillis()
            if (cur.isHost && !quizState.hidingTrack && nowMs - cur.lastHostPushMs >= 1600L && localVid.isNotBlank()) {
                when {
                    localVid != cur.lastPushedVideoId && localVid != roomVid -> {
                        sendHostControl("set_track", pb.currentTrack, pb.durationMs)
                    }
                    roomVid == localVid && pb.isPlaying != room.playing -> {
                        sendHostControl(if (pb.isPlaying) "play" else "pause", null, pb.positionMs)
                    }
                    roomVid == localVid && pb.durationMs > 0L && abs(pb.positionMs - room.positionMs) > 3000L -> {
                        sendHostControl("seek", null, pb.positionMs)
                    }
                    else -> ListenRelayClient.fetchState(cur.serverUrl, code).onSuccess { applyRoomSync(it) }
                }
            } else {
                ListenRelayClient.fetchState(cur.serverUrl, code).onSuccess { applyRoomSync(it) }
            }
        }
    }

    fun triggerUpdateCheck(manual: Boolean = false) {
        if (updateBusy || updateChecking) return
        updateChecking = true
        if (manual) updateMsg = "Memeriksa GitHub Releases..."
        scope.launch {
            UpdateChecker.checkLatest()
                .onSuccess { upd ->
                    updateChecking = false
                    availableUpdate = upd
                    if (upd != null) {
                        updateMsg = "Tersedia v${upd.version} · siap dipasang langsung"
                        UpdateChecker.notifyUpdateAvailable(ctx, upd)
                    } else if (manual) {
                        updateMsg = "Sudah versi terbaru (v${BuildConfig.VERSION_NAME})"
                    }
                }
                .onFailure {
                    updateChecking = false
                    if (manual) updateMsg = "Gagal memeriksa update"
                }
        }
    }

    fun startInAppUpdate(upd: ReleaseUpdate) {
        if (updateBusy) return
        updateBusy = true
        updateProgress = 0f
        updateMsg = "Mengunduh v${upd.version}..."
        scope.launch {
            UpdateChecker.downloadAndInstall(ctx, upd) { p ->
                updateProgress = p
            }.onSuccess { status ->
                updateMsg = status
                updateBusy = false
            }.onFailure { err ->
                updateMsg = err.message ?: "Gagal mengunduh update"
                updateBusy = false
            }
        }
    }

    LaunchedEffect(playlistToast) {
        if (playlistToast != null) {
            delay(2800)
            playlistToast = null
        }
    }

    var homeSections by remember { mutableStateOf<List<SectionBlock>>(emptyList()) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeError by remember { mutableStateOf<String?>(null) }

    var libSyncing by remember { mutableStateOf(false) }
    var libSyncError by remember { mutableStateOf<String?>(null) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchSections by remember { mutableStateOf<List<SectionBlock>>(emptyList()) }
    var searchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var lastSubmittedQuery by remember { mutableStateOf("") }

    var openedCollection by remember { mutableStateOf<TrackItem?>(null) }
    var collectionTitle by remember { mutableStateOf("") }
    var collectionTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var collectionLoading by remember { mutableStateOf(false) }
    var collectionError by remember { mutableStateOf<String?>(null) }
    var pendingExportTracks by remember { mutableStateOf<List<TrackItem>?>(null) }

    val exportM3u8Launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val src = pendingExportTracks ?: (store.state.value.allLiked + store.state.value.history)
        pendingExportTracks = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val payload = exportM3u8(src)
            val count = payload.lineSequence().count { it.startsWith("https://") }
            val res = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    ?: error("Tidak bisa menulis file .m3u8")
            }
            withContext(Dispatchers.Main) {
                backupStatus = res.fold(
                    onSuccess = { "Berhasil mengekspor $count lagu ke .m3u8." },
                    onFailure = { it.message ?: "Gagal mengekspor .m3u8." }
                )
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val src = pendingExportTracks ?: (store.state.value.allLiked + store.state.value.history)
        pendingExportTracks = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val payload = exportCsv(src)
            val count = (payload.lineSequence().count { it.isNotBlank() } - 1).coerceAtLeast(0)
            val res = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    ?: error("Tidak bisa menulis file .csv")
            }
            withContext(Dispatchers.Main) {
                backupStatus = res.fold(
                    onSuccess = { "Berhasil mengekspor $count lagu ke .csv (kompatibel Spotify/Apple Music converter)." },
                    onFailure = { it.message ?: "Gagal mengekspor .csv." }
                )
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val payload = exportBackupJson(store.state.value)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    ?: error("Tidak bisa menulis file backup")
            }
            withContext(Dispatchers.Main) {
                backupStatus = res.fold(
                    onSuccess = { "Backup JSON berhasil disimpan." },
                    onFailure = { it.message ?: "Gagal menyimpan backup." }
                )
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Tidak bisa membaca file backup")
                importBackupJson(raw).getOrThrow()
            }
            withContext(Dispatchers.Main) {
                res.onSuccess { data ->
                    store.restoreBackup(data)
                    com.dropfast.android.audio.DropfastPlaybackService.instance?.applyAudioEffects()
                    backupStatus = "Dipulihkan: ${data.liked.size} favorit & ${data.history.size} riwayat."
                }.onFailure {
                    backupStatus = it.message ?: "File backup tidak valid."
                }
            }
        }
    }

    val importM3uLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Tidak bisa membaca file playlist")
                    parsePlaylistEntries(raw)
                }
            }
            res.onFailure {
                backupStatus = it.message ?: "Gagal membaca file playlist."
            }.onSuccess { entries ->
                if (entries.isEmpty()) {
                    backupStatus = "Tidak ada judul lagu ditemukan di file playlist."
                    return@onSuccess
                }
                backupStatus = "Mengimpor ${entries.size} lagu tanpa limit..."
                val matched = PlaylistLinkSync.resolveEntriesToTracks(
                    entries = entries,
                    api = api,
                    onProgress = { done, total, found ->
                        backupStatus = "Impor file: $done/$total ($found cocok)..."
                    },
                    onBatch = { batch, isFirst ->
                        if (isFirst) playback.playFromList(batch, 0) else playback.appendToQueueBatch(batch)
                    }
                )
                backupStatus = "Selesai! $matched dari ${entries.size} lagu masuk antrean tanpa limit."
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = File(ctx.filesDir, "backdrop-gallery-${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (dest.exists() && dest.length() > 0L) {
                        ctx.filesDir.listFiles()?.forEach { old ->
                            if (old.name.startsWith("backdrop-") && old.name != dest.name) {
                                runCatching { old.delete() }
                            }
                        }
                        dest
                    } else null
                }.getOrNull()
            }
            if (saved != null && saved.exists()) {
                store.setBackdrop(BackdropMode.IMAGE, saved.absolutePath, "Galeri")
                store.setBackdropBlur(false)
                showWallpaper = false
            }
        }
    }

    fun loadHome() {
        scope.launch {
            homeLoading = true
            homeError = null
            api.home().onSuccess { homeSections = it }.onFailure { homeError = it.message ?: "Gagal memuat beranda" }
            homeLoading = false
        }
    }

    fun syncAccountLibrary() {
        val cookie = store.state.value.cookieHeader
        if (cookie.isBlank()) return
        lastAccountSyncMs[0] = System.currentTimeMillis()
        scope.launch {
            libSyncing = true
            libSyncError = null
            api.syncAccountProfile()?.let { (name, photo) ->
                store.setSession(cookie, name.ifBlank { store.state.value.accountName }, photo.ifBlank { store.state.value.accountPhoto })
            }
            val likedRes = api.likedFromAccount()
            val colRes = api.accountCollections()
            likedRes.onSuccess { store.setAccountLiked(it) }
            colRes.onSuccess { store.setAccountCollections(it) }
            if (likedRes.isFailure && colRes.isFailure) {
                libSyncError = "Gagal memperbarui akun"
            }
            libSyncing = false
        }
    }

    fun runSearchImmediate(raw: String, saveHistory: Boolean = true) {
        val q = raw.trim()
        searchJob?.cancel()
        if (raw != searchQuery) searchQuery = raw
        lastSubmittedQuery = q
        if (q.isBlank()) {
            searchSections = emptyList()
            searchSuggestions = emptyList()
            searchError = null
            searchLoading = false
            return
        }
        if (saveHistory) {
            store.pushSearchQuery(q)
            searchSuggestions = emptyList()
        }
        searchJob = scope.launch {
            searchLoading = true
            searchError = null
            api.search(q).onSuccess { searchSections = it }.onFailure { searchError = it.message ?: "Pencarian gagal" }
            searchLoading = false
        }
    }

    fun openCollection(item: TrackItem) {
        if (item.browseId.isBlank()) return
        if (item.browseId == LOCAL_LIKED_BROWSE_ID) {
            openedCollection = item
            collectionTitle = "Lagu Disukai"
            collectionTracks = likedList
            collectionError = null
            collectionLoading = false
            return
        }
        openedCollection = item
        collectionTitle = item.title
        collectionTracks = emptyList()
        collectionError = null
        collectionLoading = true
        scope.launch {
            api.browse(item.browseId)
                .onSuccess { (title, tracks) ->
                    collectionTitle = title
                    collectionTracks = tracks
                }
                .onFailure { collectionError = it.message ?: "Gagal memuat koleksi" }
            collectionLoading = false
        }
    }

    // Pre-decode Home and first Library viewport artwork at exact display sizes before lifting the intro.
    val density = LocalDensity.current
    LaunchedEffect(homeLoading, homeSections) {
        if (homeLoading) return@LaunchedEffect
        val heroPx = with(density) { 114.dp.roundToPx().coerceIn(128, 600) }
        val cardPx = with(density) { 142.dp.roundToPx().coerceIn(128, 600) }
        val rowPx = with(density) { 50.dp.roundToPx().coerceIn(96, 256) }
        val loader = ctx.imageLoader
        val snapLib = store.state.value
        val curThumb = playback.state.value.currentTrack?.thumb.orEmpty()
        val reqs = buildList {
            if (curThumb.isNotBlank()) add(thumbForSize(curThumb, rowPx) to rowPx)
            snapLib.history.firstOrNull()?.thumb?.takeIf { it.isNotBlank() }?.let { add(thumbForSize(it, heroPx) to heroPx) }
            snapLib.allLiked.take(10).forEach { if (it.thumb.isNotBlank()) add(thumbForSize(it.thumb, rowPx) to rowPx) }
            snapLib.allSaved.take(4).forEach { if (it.thumb.isNotBlank()) add(thumbForSize(it.thumb, cardPx) to cardPx) }
            homeSections.firstOrNull()?.items?.firstOrNull()?.thumb?.takeIf { it.isNotBlank() }?.let {
                add(thumbForSize(it, heroPx) to heroPx)
            }
            homeSections.take(3).forEach { sec ->
                val targetPx = if (sec.isCards) cardPx else rowPx
                sec.items.take(6).forEach { if (it.thumb.isNotBlank()) add(thumbForSize(it.thumb, targetPx) to targetPx) }
            }
        }.distinct().take(24)

        if (reqs.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(3600) {
                    reqs.map { (url, px) ->
                        async {
                            runCatching {
                                loader.execute(
                                    ImageRequest.Builder(ctx)
                                        .data(url)
                                        .size(px, px)
                                        .crossfade(false)
                                        .build()
                                )
                            }
                        }
                    }.awaitAll()
                }
            }
        }
        introAssetsReady = true
    }

    LaunchedEffect(Unit) {
        loadHome()
        // Defer account sync and silent update check so cold launch hits frame 1 immediately without network contention.
        delay(1200)
        if (store.state.value.cookieHeader.isNotBlank()) {
            syncAccountLibrary()
        }
        triggerUpdateCheck(manual = false)
    }

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q == lastSubmittedQuery) return@LaunchedEffect
        if (q.isBlank()) {
            searchJob?.cancel()
            lastSubmittedQuery = ""
            searchSections = emptyList()
            searchSuggestions = emptyList()
            searchError = null
            searchLoading = false
            return@LaunchedEffect
        }
        if (q.length < 2) {
            searchSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150)
        val fetched = api.suggestions(q)
        if (searchQuery.trim() == q) searchSuggestions = fetched
        delay(450)
        runSearchImmediate(q, saveHistory = false)
    }

    LaunchedEffect(activeTab) {
        if (activeTab == 4 && store.state.value.cookieHeader.isNotBlank() && !libSyncing) {
            if (System.currentTimeMillis() - lastAccountSyncMs[0] > 5L * 60L * 1000L) {
                syncAccountLibrary()
            }
        }
    }

    BackHandler(enabled = showAuth || playlistTarget != null || showWallpaper || showProfile || showPlayer || openedCollection != null) {
        when {
            showAuth -> showAuth = false
            playlistTarget != null -> playlistTarget = null
            showWallpaper -> showWallpaper = false
            showProfile -> showProfile = false
            showPlayer -> showPlayer = false
            openedCollection != null -> openedCollection = null
        }
    }

    val activeBackdropArtwork = currentTrack?.thumb?.takeIf { it.isNotBlank() }
        ?: library.history.firstOrNull()?.thumb?.takeIf { it.isNotBlank() }
        ?: homeSections.firstOrNull()?.items?.firstOrNull()?.thumb.orEmpty()

    val hasMiniPlayer = currentTrack != null
    val bottomInset = when {
        isLandscape -> 78.dp
        hasMiniPlayer -> 170.dp
        else -> 94.dp
    }
    val bottomPadding = PaddingValues(bottom = bottomInset)

    CompositionLocalProvider(
        LocalLikeBurstHost provides { origin ->
            likeBurstOrigin = origin
            likeBurstId += 1
        }
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackdrop(
                mode = library.backdropMode,
                artworkUrl = activeBackdropArtwork,
                customImagePath = library.backdropImagePath,
                dim = library.backdropDim,
                blurWallpaper = library.backdropBlur,
                animate = library.backdropAnimate,
                isPlaying = isPlaying
            )

            // Mount only active/transitioning tabs while hoisting list states for instant tab switches and zero hidden GPU overdraw.
            Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                val homeAlpha by animateFloatAsState(if (activeTab == 0 && openedCollection == null) 1f else 0f, tween(170, easing = FastOutSlowInEasing), label = "home-a")
                val searchAlpha by animateFloatAsState(if (activeTab == 1 && openedCollection == null) 1f else 0f, tween(170, easing = FastOutSlowInEasing), label = "search-a")
                val togetherAlpha by animateFloatAsState(if (activeTab == 2 && openedCollection == null) 1f else 0f, tween(170, easing = FastOutSlowInEasing), label = "tog-a")
                val quizAlpha by animateFloatAsState(if (activeTab == 3 && openedCollection == null) 1f else 0f, tween(170, easing = FastOutSlowInEasing), label = "quiz-a")
                val libAlpha by animateFloatAsState(if (activeTab == 4 && openedCollection == null) 1f else 0f, tween(170, easing = FastOutSlowInEasing), label = "lib-a")
                val homeShift by animateFloatAsState(if (activeTab == 0) 0f else -42f, tween(190, easing = FastOutSlowInEasing), label = "home-x")
                val searchShift by animateFloatAsState(when { activeTab == 1 -> 0f; activeTab > 1 -> -42f; else -> 42f }, tween(190, easing = FastOutSlowInEasing), label = "search-x")
                val togetherShift by animateFloatAsState(when { activeTab == 2 -> 0f; activeTab > 2 -> -42f; else -> 42f }, tween(190, easing = FastOutSlowInEasing), label = "tog-x")
                val quizShift by animateFloatAsState(when { activeTab == 3 -> 0f; activeTab > 3 -> -42f; else -> 42f }, tween(190, easing = FastOutSlowInEasing), label = "quiz-x")
                val libShift by animateFloatAsState(if (activeTab == 4) 0f else 42f, tween(190, easing = FastOutSlowInEasing), label = "lib-x")

                if (homeAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == 0 && openedCollection == null) 2f else 0f)
                            .graphicsLayer {
                                alpha = homeAlpha
                                translationX = homeShift
                            }
                    ) {
                        HomeScreen(
                            sections = homeSections,
                            loading = homeLoading,
                            error = homeError,
                            history = library.history,
                            likedIds = likedIds,
                            currentVideoId = currentTrack?.videoId,
                            isPlaying = isPlaying,
                            accountName = library.accountName,
                            accountPhoto = library.accountPhoto,
                            hazeState = backdropHaze,
                            bottomPadding = bottomPadding,
                            listState = homeListState,
                            onRetry = { loadHome() },
                            onOpenWallpaper = { showWallpaper = true },
                            onOpenAccount = { showProfile = true },
                            hasUpdateDot = availableUpdate != null,
                            onPlayTrack = { list, idx ->
                                list.getOrNull(idx)?.let { playback.playSingleWithRadio(it) }
                            },
                            onOpenCollection = { openCollection(it) },
                            onAddNext = { playback.addToQueueNext(it) },
                            onAddToPlaylist = { playlistTarget = it },
                            onToggleLike = { playback.toggleLikeWithSync(it) }
                        )
                    }
                }

                if (searchAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == 1 && openedCollection == null) 2f else 0f)
                            .graphicsLayer {
                                alpha = searchAlpha
                                translationX = searchShift
                            }
                    ) {
                        SearchScreen(
                            query = searchQuery,
                            sections = searchSections,
                            suggestions = searchSuggestions,
                            searchHistory = library.searchHistory,
                            searchPlayedHistory = library.searchPlayedHistory,
                            loading = searchLoading,
                            error = searchError,
                            likedIds = likedIds,
                            currentVideoId = currentTrack?.videoId,
                            isPlaying = isPlaying,
                            accountName = library.accountName,
                            accountPhoto = library.accountPhoto,
                            hazeState = backdropHaze,
                            bottomPadding = bottomPadding,
                            listState = searchListState,
                            onQueryChange = { searchQuery = it },
                            onSubmitImmediate = { runSearchImmediate(it, saveHistory = true) },
                            onRemoveSearchQuery = { store.removeSearchQuery(it) },
                            onClearSearchHistory = { store.clearSearchHistory() },
                            onClearSearchPlayed = { store.clearSearchPlayed() },
                            onOpenWallpaper = { showWallpaper = true },
                            onOpenAccount = { showProfile = true },
                            hasUpdateDot = availableUpdate != null,
                            onPlayFromSearch = { list, idx ->
                                list.getOrNull(idx)?.let {
                                    store.pushSearchPlayed(it)
                                    playback.playSingleWithRadio(it)
                                }
                                if (searchQuery.isNotBlank()) store.pushSearchQuery(searchQuery)
                            },
                            onPlayFromHistory = { list, idx ->
                                list.getOrNull(idx)?.let { playback.playSingleWithRadio(it) }
                            },
                            onOpenCollection = { openCollection(it) },
                            onAddNext = { playback.addToQueueNext(it) },
                            onAddToPlaylist = { playlistTarget = it },
                            onToggleLike = { playback.toggleLikeWithSync(it) }
                        )
                    }
                }

                if (togetherAlpha > 0.01f) {
                    val durMs by remember(playback) {
                        playback.state.map { it.durationMs }.distinctUntilChanged()
                    }.collectAsState(initial = playback.state.value.durationMs)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == 2 && openedCollection == null) 2f else 0f)
                            .graphicsLayer {
                                alpha = togetherAlpha
                                translationX = togetherShift
                            }
                    ) {
                        TogetherScreen(
                            library = library,
                            session = listenSession,
                            currentTrack = currentTrack,
                            durationMs = durMs,
                            hazeState = backdropHaze,
                            bottomPadding = bottomPadding,
                            onSessionChange = { listenSession = it },
                            onRoomSynced = { applyRoomSync(it) },
                            onHostControl = { action, track, posMs -> sendHostControl(action, track, posMs) },
                            onHostPlayPause = {
                                val nextPlay = !playback.state.value.isPlaying
                                playback.setPlaying(nextPlay)
                                sendHostControl(if (nextPlay) "play" else "pause", null, playback.state.value.positionMs)
                            },
                            onSavePrefs = { url, name -> store.setListenPrefs(url, name) },
                            onOpenWallpaper = { showWallpaper = true },
                            onOpenAccount = { showProfile = true },
                            hasUpdateDot = availableUpdate != null
                        )
                    }
                }

                if (quizAlpha > 0.01f) {
                    val homePool = remember(homeSections) { homeSections.flatMap { it.items }.filter { it.isSong } }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == 3 && openedCollection == null) 2f else 0f)
                            .graphicsLayer {
                                alpha = quizAlpha
                                translationX = quizShift
                            }
                    ) {
                        QuizScreen(
                            library = library,
                            homePool = homePool,
                            quiz = quizState,
                            hazeState = backdropHaze,
                            bottomPadding = bottomPadding,
                            onUpdateQuiz = {
                                quizState = it
                                if (it.hidingTrack) showPlayer = false
                            },
                            onPlaySnippet = {
                                showPlayer = false
                                playback.playQuizTrack(it)
                            },
                            onRecordPoints = { earned, total -> store.recordQuizPoints(earned, total) },
                            onOpenWallpaper = { showWallpaper = true },
                            onOpenAccount = { showProfile = true },
                            hasUpdateDot = availableUpdate != null
                        )
                    }
                }

                if (libAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == 4 && openedCollection == null) 2f else 0f)
                            .graphicsLayer {
                                alpha = libAlpha
                                translationX = libShift
                            }
                    ) {
                        LibraryScreen(
                            library = library,
                            syncing = libSyncing,
                            syncError = libSyncError,
                            hazeState = backdropHaze,
                            bottomPadding = bottomPadding,
                            listState = libListState,
                            onOpenWallpaper = { showWallpaper = true },
                            onOpenProfile = { showProfile = true },
                            onOpenLogin = { showAuth = true },
                            onLogout = {
                                CookieManager.getInstance().removeAllCookies(null)
                                store.clearSession()
                            },
                            onOpenCollection = { openCollection(it) }
                        )
                    }
                }

            }

        AnimatedVisibility(
            visible = openedCollection != null,
            enter = fadeIn(tween(180)) + slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 },
            exit = fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { it / 4 },
            modifier = Modifier.fillMaxSize().zIndex(4f)
        ) {
            val col = openedCollection ?: return@AnimatedVisibility
            val isSaved = library.allSaved.any { it.browseId == col.browseId }
            CollectionScreen(
                item = col,
                title = collectionTitle,
                tracks = collectionTracks,
                loading = collectionLoading,
                error = collectionError,
                isSaved = isSaved,
                likedIds = likedIds,
                currentVideoId = currentTrack?.videoId,
                bottomPadding = bottomPadding,
                onBack = { openedCollection = null },
                onRetry = { openCollection(col) },
                onToggleSave = { store.toggleSaveCollection(col) },
                onPlayAll = { if (collectionTracks.isNotEmpty()) playback.playFromList(collectionTracks, 0) },
                onPlayTrack = { idx -> playback.playFromList(collectionTracks, idx) },
                onAddNext = { playback.addToQueueNext(it) },
                onAddToPlaylist = { playlistTarget = it },
                onToggleLike = { playback.toggleLikeWithSync(it) },
                onExportM3u8 = {
                    val safeName = collectionTitle.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "playlist" }
                    pendingExportTracks = collectionTracks
                    exportM3u8Launcher.launch("$safeName.m3u8")
                },
                onExportCsv = {
                    val safeName = collectionTitle.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "playlist" }
                    pendingExportTracks = collectionTracks
                    exportCsvLauncher.launch("$safeName.csv")
                }
            )
        }

        // Floating frosted Liquid Glass bottom chrome
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassNavBar(
                    activeTab = activeTab,
                    hazeState = backdropHaze,
                    compact = true,
                    onSelect = {
                        openedCollection = null
                        activeTab = it
                    }
                )
                currentTrack?.let { cur ->
                    val dockState by playback.state.collectAsState()
                    MiniPlayerDock(
                        track = cur,
                        isPlaying = dockState.isPlaying,
                        isLoading = dockState.isLoading,
                        isLiked = cur.key in likedIds,
                        positionMs = dockState.positionMs,
                        durationMs = dockState.durationMs,
                        hazeState = backdropHaze,
                        compact = true,
                        hidden = quizState.hidingTrack,
                        onOpen = { if (!quizState.hidingTrack) showPlayer = true },
                        onTogglePlay = { playback.togglePlayPause() },
                        onToggleLike = { playback.toggleLikeWithSync(cur) },
                        onNext = { playback.next() },
                        onPrev = { playback.previous() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = availableUpdate != null && !updateBannerDismissed && !quizState.hidingTrack,
                    enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160))
                ) {
                    availableUpdate?.let { upd ->
                        UpdateAvailableBanner(
                            version = upd.version,
                            busy = updateBusy,
                            progress = updateProgress,
                            hazeState = backdropHaze,
                            onInstall = { startInAppUpdate(upd) },
                            onDetails = {
                                updateBannerDismissed = true
                                profileInitialTab = 4
                                showProfile = true
                            },
                            onDismiss = { updateBannerDismissed = true }
                        )
                    }
                }
                AnimatedVisibility(
                    visible = currentTrack != null,
                    enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(220)),
                    exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(180))
                ) {
                    currentTrack?.let { cur ->
                        val dockState by playback.state.collectAsState()
                        MiniPlayerDock(
                            track = cur,
                            isPlaying = dockState.isPlaying,
                            isLoading = dockState.isLoading,
                            isLiked = cur.key in likedIds,
                            positionMs = dockState.positionMs,
                            durationMs = dockState.durationMs,
                            hazeState = backdropHaze,
                            hidden = quizState.hidingTrack,
                            onOpen = { if (!quizState.hidingTrack) showPlayer = true },
                            onTogglePlay = { playback.togglePlayPause() },
                            onToggleLike = { playback.toggleLikeWithSync(cur) },
                            onNext = { playback.next() },
                            onPrev = { playback.previous() },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                        )
                    }
                }
                GlassNavBar(
                    activeTab = activeTab,
                    hazeState = backdropHaze,
                    onSelect = {
                        openedCollection = null
                        activeTab = it
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                )
            }
        }

        // Full-screen Now Playing sheet with smooth slide + fade
        AnimatedVisibility(
            visible = showPlayer && currentTrack != null && !quizState.hidingTrack,
            enter = slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)),
            exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200))
        ) {
            val fullState by playback.state.collectAsState()
            val playerActions = remember(playback) {
                PlayerSheetActions(
                    onDismiss = { showPlayer = false },
                    onOpenWallpaper = { showWallpaper = true },
                    onTogglePlay = { playback.togglePlayPause() },
                    onSeek = { playback.seekTo(it) },
                    onPrev = { playback.previous() },
                    onNext = { playback.next() },
                    onToggleShuffle = { playback.toggleShuffle() },
                    onCycleRepeat = { playback.cycleRepeat() },
                    onToggleLike = { playback.toggleLikeWithSync(it) },
                    onAddToPlaylist = { playlistTarget = it },
                    onPlayQueueIndex = { playback.playQueueIndex(it) },
                    onRemoveQueueIndex = { playback.removeFromQueue(it) },
                    onMoveQueueItem = { f, t -> playback.moveQueueItem(f, t) },
                    onSetEqPreset = { playback.setEqPreset(it) },
                    onSetCustomBand = { i, db -> playback.setCustomBand(i, db) },
                    onSetLowShelf = { db, hz -> playback.setLowShelf(db, hz) },
                    onSetHighShelf = { db, hz -> playback.setHighShelf(db, hz) },
                    onResetEqFlat = { playback.resetEqFlat() },
                    onSetPreampTrim = { playback.setPreampTrim(it) },
                    onSetStereoBalance = { playback.setStereoBalance(it) },
                    onSaveEqPreset = { playback.saveEqPreset(it) },
                    onApplyEqPreset = { playback.applyEqPreset(it) },
                    onDeleteEqPreset = { playback.deleteEqPreset(it) },
                    onSetBassBoost = { e, s -> playback.setBassBoost(e, s) },
                    onSetSpatialAudio = { playback.setSpatialAudio(it) },
                    onSetSoundBypass = { playback.setSoundBypass(it) },
                    onSetSoundStyle = { playback.setSoundStyle(it) },
                    onSetSoundSpeed = { playback.setSoundSpeed(it) },
                    onSetSoundFilter = { playback.setSoundFilter(it) },
                    onSetSoundReverb = { playback.setSoundReverb(it) },
                    onSetSoundLofi = { playback.setSoundLofi(it) },
                    onSetSound8d = { playback.setSound8d(it) },
                    onSetLyricStyle = { store.setLyricStyle(it) },
                    onSetLyricsProvider = { playback.setLyricsProvider(it) },
                    onOpenSleepClock = {
                        showPlayer = false
                        showSleepClock = true
                    },
                    onSetNormalize = { playback.setNormalizeVolume(it) },
                    onSetSleepTimer = { playback.setSleepTimer(it) }
                )
            }
            PlayerSheet(
                playback = fullState,
                library = library,
                actions = playerActions
            )
        }

        AnimatedVisibility(
            visible = showSleepClock,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200))
        ) {
            SleepClockOverlay(
                currentTrack = currentTrack,
                sleepMinutesLeft = sleepMinutesLeft,
                onDismiss = { showSleepClock = false }
            )
        }

        // Profile & Audio Settings modal
        AnimatedVisibility(
            visible = showProfile,
            enter = fadeIn(tween(200)) + scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.94f),
            exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.95f)
        ) {
            val adState by SupportAdManager.state.collectAsState()
            ProfileSettingsSheet(
                library = library,
                sleepMinutesLeft = sleepMinutesLeft,
                hazeState = backdropHaze,
                initialTab = profileInitialTab,
                backupStatus = backupStatus,
                onDismiss = {
                    showProfile = false
                    profileInitialTab = 0
                },
                onOpenLogin = {
                    showProfile = false
                    showAuth = true
                },
                onLogout = {
                    CookieManager.getInstance().removeAllCookies(null)
                    store.clearSession()
                },
                onOpenWallpaper = {
                    showProfile = false
                    showWallpaper = true
                },
                onOpenSleepClock = {
                    showProfile = false
                    showSleepClock = true
                },
                onSetAccentTheme = { store.setAccentTheme(it) },
                onSetLyricStyle = { store.setLyricStyle(it) },
                onSetBlockAiMusic = {
                    store.setBlockAiMusic(it)
                    loadHome()
                },
                onSetStopOnClose = { store.setStopOnClose(it) },
                onExportBackup = { exportBackupLauncher.launch("Dropfast-backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                onExportM3u8 = {
                    pendingExportTracks = store.state.value.allLiked + playback.state.value.queue + store.state.value.history
                    exportM3u8Launcher.launch("Dropfast-playlist.m3u8")
                },
                onExportCsv = {
                    pendingExportTracks = store.state.value.allLiked + playback.state.value.queue + store.state.value.history
                    exportCsvLauncher.launch("Dropfast-playlist.csv")
                },
                onImportM3u = { importM3uLauncher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "text/csv", "text/*", "*/*")) },
                onSyncPlaylistLink = { rawUrl ->
                    scope.launch {
                        backupStatus = "Membaca link playlist..."
                        PlaylistLinkSync.fetchRemote(rawUrl).onFailure { err ->
                            backupStatus = err.message ?: "Gagal membaca link playlist."
                        }.onSuccess { (kind, remote) ->
                            when (kind) {
                                is PlaylistLinkKind.YouTube -> {
                                    val browseId = if (kind.listId.startsWith("VL")) kind.listId else "VL${kind.listId}"
                                    api.browse(browseId).onSuccess { (_, tracks) ->
                                        val songs = tracks.filter { it.isSong }
                                        if (songs.isEmpty()) {
                                            backupStatus = "Playlist YouTube kosong atau privat."
                                        } else {
                                            playback.playFromList(songs, 0)
                                            backupStatus = "Sinkron YouTube selesai: ${songs.size} lagu diputar ke antrean."
                                        }
                                    }.onFailure {
                                        backupStatus = it.message ?: "Gagal memuat playlist YouTube."
                                    }
                                }
                                else -> {
                                    val pl = remote ?: return@onSuccess
                                    backupStatus = "${pl.sourceLabel}: menyinkronkan ${pl.entries.size} lagu dari \"${pl.title}\"..."
                                    val matched = PlaylistLinkSync.resolveEntriesToTracks(
                                        entries = pl.entries,
                                        api = api,
                                        onProgress = { done, total, found ->
                                            backupStatus = "Sinkron \"${pl.title}\": $done/$total ($found cocok)..."
                                        },
                                        onBatch = { batch, isFirst ->
                                            if (isFirst) playback.playFromList(batch, 0) else playback.appendToQueueBatch(batch)
                                        }
                                    )
                                    backupStatus = when {
                                        matched == 0 -> "Tidak ada lagu yang cocok ditemukan."
                                        pl.note != null -> "Selesai! $matched lagu dari \"${pl.title}\" (${pl.sourceLabel}) masuk antrean. ${pl.note}"
                                        else -> "Selesai! $matched lagu dari \"${pl.title}\" (${pl.sourceLabel}) masuk antrean tanpa limit."
                                    }
                                }
                            }
                        }
                    }
                },
                onSetEqPreset = { playback.setEqPreset(it) },
                onSetCustomBand = { i, db -> playback.setCustomBand(i, db) },
                onSetLowShelf = { db, hz -> playback.setLowShelf(db, hz) },
                onSetHighShelf = { db, hz -> playback.setHighShelf(db, hz) },
                onResetEqFlat = { playback.resetEqFlat() },
                onSetPreampTrim = { playback.setPreampTrim(it) },
                onSetStereoBalance = { playback.setStereoBalance(it) },
                onSaveEqPreset = { playback.saveEqPreset(it) },
                onApplyEqPreset = { playback.applyEqPreset(it) },
                onDeleteEqPreset = { playback.deleteEqPreset(it) },
                onSetBassBoost = { e, s -> playback.setBassBoost(e, s) },
                onSetSpatialAudio = { playback.setSpatialAudio(it) },
                onSetSoundBypass = { playback.setSoundBypass(it) },
                onSetSoundStyle = { playback.setSoundStyle(it) },
                onSetSoundSpeed = { playback.setSoundSpeed(it) },
                onSetSoundFilter = { playback.setSoundFilter(it) },
                onSetSoundReverb = { playback.setSoundReverb(it) },
                onSetSoundLofi = { playback.setSoundLofi(it) },
                onSetSound8d = { playback.setSound8d(it) },
                onSetNormalize = { playback.setNormalizeVolume(it) },
                onSetPreferHighQuality = { playback.setPreferHighQuality(it) },
                onSetSleepTimer = { playback.setSleepTimer(it) },
                onSetAutoRadio = { playback.setAutoRadio(it) },
                onSetBackdropBlur = { store.setBackdropBlur(it) },
                onSetBackdropAnimate = { store.setBackdropAnimate(it) },
                onSetRegion = { region ->
                    store.setHomeRegion(region)
                    loadHome()
                },
                onClearHistory = { store.clearHistory() },
                onClearSearchHistory = { store.clearSearchHistory() },
                onClearSearchPlayed = { store.clearSearchPlayed() },
                onClearStreamCache = { playback.clearStreamCache() },
                availableUpdate = availableUpdate,
                updateBusy = updateBusy,
                updateChecking = updateChecking,
                updateProgress = updateProgress,
                updateSubtitle = updateMsg,
                onCheckUpdates = { triggerUpdateCheck(manual = true) },
                onInstallUpdate = { availableUpdate?.let { startInAppUpdate(it) } },
                onOpenReleases = {
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/FyarrAja/Droplist/releases")
                            )
                        )
                    }
                },
                supportAdReady = adState.ready,
                supportAdLoading = adState.loading,
                supportAdStatus = adState.status,
                onWatchSupportAd = {
                    val activity = ctx as? android.app.Activity
                    if (activity != null) {
                        SupportAdManager.show(activity) {
                            store.recordSupportAdWatched()
                        }
                    } else {
                        SupportAdManager.preload(ctx)
                    }
                }
            )
        }

        // Liquid Glass Backdrop & Wallhaven Wallpaper Picker
        AnimatedVisibility(
            visible = showWallpaper,
            enter = fadeIn(tween(200)) + scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.94f),
            exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.95f)
        ) {
            WallpaperSheet(
                api = api,
                library = library,
                activeArtworkUrl = activeBackdropArtwork,
                hazeState = backdropHaze,
                onDismiss = { showWallpaper = false },
                onSelectMode = { mode -> store.setBackdrop(mode) },
                onSetDim = { store.setBackdropDim(it) },
                onSetBlur = { store.setBackdropBlur(it) },
                onSetAnimate = { store.setBackdropAnimate(it) },
                onPickGallery = {
                    galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onAppliedWallpaper = { file, label ->
                    store.setBackdrop(BackdropMode.IMAGE, file.absolutePath, label)
                    store.setBackdropBlur(false)
                    showWallpaper = false
                }
            )
        }

        // Add to YouTube Music Account Playlist picker
        AnimatedVisibility(
            visible = playlistTarget != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 6 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 6 },
            modifier = Modifier.zIndex(8f)
        ) {
            val target = playlistTarget ?: return@AnimatedVisibility
            PlaylistPickerSheet(
                api = api,
                track = target,
                signedIn = library.cookieHeader.isNotBlank(),
                onDismiss = { playlistTarget = null },
                onOpenLogin = { showAuth = true },
                onAdded = { plName ->
                    playlistToast = target to plName
                    syncAccountLibrary()
                }
            )
        }

        // Dynamic-Island confirmation pill with song artwork & check badge
        AnimatedVisibility(
            visible = playlistToast != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it },
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp, start = 20.dp, end = 20.dp).zIndex(9f)
        ) {
            playlistToast?.let { (addedTrack, plName) ->
                Row(
                    modifier = Modifier
                        .shadow(16.dp, CircleShape, ambientColor = Color(0x99000000))
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xE8323540), Color(0xE821232B))
                            )
                        )
                        .border(
                            0.85.dp,
                            Brush.verticalGradient(listOf(Color(0xA8FFFFFF), Color(0x2EFFFFFF))),
                            CircleShape
                        )
                        .clickable { playlistToast = null }
                        .padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtworkImage(url = addedTrack.thumb, size = 32.dp, cornerRadius = 10.dp)
                    Column(modifier = Modifier.padding(end = 2.dp)) {
                        Text("Ditambahkan ke Playlist", style = MaterialTheme.typography.labelSmall, color = Color(0xCCD4D6DE), maxLines = 1)
                        Text(plName, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0x36FFFFFF))
                            .border(0.7.dp, Color(0x88FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Optional YouTube Music Sign-In WebView
        AnimatedVisibility(
            visible = showAuth,
            enter = slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(180))
        ) {
            GoogleSignInOverlay(
                onDismiss = { showAuth = false },
                onCaptured = { cookie ->
                    store.setSession(cookie, "YouTube Music")
                    api.clearStreamCache()
                    showAuth = false
                    scope.launch {
                        api.syncAccountProfile()?.let { (name, photo) ->
                            store.setSession(cookie, name.ifBlank { "YouTube Music" }, photo)
                        }
                        syncAccountLibrary()
                        loadHome()
                    }
                }
            )
        }

        // Global unclipped heart burst layer floats cleanly above docks, buttons, and rows.
        LikeBurstOverlay(
            origin = likeBurstOrigin,
            burstId = likeBurstId,
            modifier = Modifier.zIndex(20f)
        )

        // Calm minimal intro stays active until Home & Library top artwork finish decoding so frame 1 is silky.
        if (showIntro) {
            DropfastIntroOverlay(
                assetsReady = introAssetsReady,
                onFinished = { showIntro = false },
                modifier = Modifier.zIndex(30f)
            )
        }
    }
    }
}

// Crafted minimal intro: looping EQ wave -> mark settle -> kinetic mask-wipe wordmark -> wait until assets ready -> layered lift exit.
@Composable
private fun DropfastIntroOverlay(
    assetsReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val eqInf = androidx.compose.animation.core.rememberInfiniteTransition(label = "intro-eq")
    val eqWave by eqInf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "intro-eq-wave"
    )
    val markEnter = remember { Animatable(0f) }
    val wipeReveal = remember { Animatable(0f) }
    val contentExit = remember { Animatable(0f) }
    val bgExit = remember { Animatable(0f) }
    val readyState by androidx.compose.runtime.rememberUpdatedState(assetsReady)

    LaunchedEffect(Unit) {
        delay(180)
        markEnter.animateTo(
            1f,
            tween(durationMillis = 700, easing = androidx.compose.animation.core.CubicBezierEasing(0.18f, 0.90f, 0.28f, 1.0f))
        )
        wipeReveal.animateTo(
            1f,
            tween(durationMillis = 680, easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
        )
        delay(650)
        var waited = 0
        while (!readyState && waited < 3600) {
            delay(100)
            waited += 100
        }
        // Brief settle cushion after decode completes so first Home/Library frame renders with zero stutter.
        delay(500)
        contentExit.animateTo(
            1f,
            tween(durationMillis = 520, easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f))
        )
        bgExit.animateTo(
            1f,
            tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - bgExit.value
                val s = 1f + 0.03f * bgExit.value
                scaleX = s
                scaleY = s
            }
            .background(Color(0xFF0B0B0C)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.graphicsLayer {
                alpha = 1f - contentExit.value
                translationY = -36f * contentExit.value
            }
        ) {
            // 5 minimal hairline equalizer bars that ripple smoothly then settle cleanly above the mark
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(24.dp)
            ) {
                val baseH = listOf(0.45f, 0.85f, 1.0f, 0.72f, 0.50f)
                baseH.forEachIndexed { idx, bh ->
                    val phase = eqWave * Math.PI.toFloat() * 2.0f + idx * 0.72f
                    val settle = (1f - wipeReveal.value * 0.72f).coerceIn(0.24f, 1f)
                    val hDp = (6f + 18f * bh * (0.42f + 0.58f * kotlin.math.abs(kotlin.math.sin(phase))) * settle).dp
                    Box(
                        modifier = Modifier
                            .width(2.6.dp)
                            .height(hDp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.85f * (0.40f + 0.60f * (1f - wipeReveal.value * 0.5f))))
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.dropfast_mark),
                    contentDescription = null,
                    modifier = Modifier
                        .size(56.dp)
                        .graphicsLayer {
                            val e = markEnter.value
                            val sc = 0.78f + 0.22f * e
                            scaleX = sc
                            scaleY = sc
                            alpha = e
                            translationY = (1f - e) * 16f
                        }
                        .clip(RoundedCornerShape(16.dp))
                )
                Text(
                    text = "DROPFAST",
                    style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 1.6.sp),
                    color = DropfastColors.Text,
                    modifier = Modifier.drawWithContent {
                        clipRect(right = size.width * wipeReveal.value) {
                            this@drawWithContent.drawContent()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CollectionScreen(
    item: TrackItem,
    title: String,
    tracks: List<TrackItem>,
    loading: Boolean,
    error: String?,
    isSaved: Boolean,
    likedIds: Set<String>,
    currentVideoId: String?,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onAddNext: (TrackItem) -> Unit,
    onAddToPlaylist: (TrackItem) -> Unit,
    onToggleLike: (TrackItem) -> Unit,
    onExportM3u8: () -> Unit = {},
    onExportCsv: () -> Unit = {}
) {
    var showExportBar by remember { mutableStateOf(false) }
    // Edge-to-edge smoked obsidian veil removes the harsh cut below the status bar and tames busy wallpapers.
    Box(modifier = Modifier.fillMaxSize().background(Color(0xDA0A0A0E))) {
        if (item.thumb.isNotBlank()) {
            val cCtx = LocalContext.current
            val washReq = remember(item.thumb) {
                ImageRequest.Builder(cCtx).data(thumbForSize(item.thumb, 128)).size(48, 48).crossfade(false).build()
            }
            AsyncImage(
                model = washReq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = if (item.isArtist) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .graphicsLayer { alpha = 0.44f }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x660A0A0E),
                            0.65f to Color(0xB80A0A0E),
                            1f to Color(0xFF0A0A0E)
                        )
                    )
            )
        }

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // Fixed clean top navigation bar so scrolled songs never collide behind the title.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .softGlass(CircleShape, tintColor = Color(0x36FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = DropfastColors.Text, modifier = Modifier.size(20.dp))
                }
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    color = DropfastColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (tracks.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .softGlass(CircleShape, tintColor = Color(0x36FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                            .clickable { showExportBar = !showExportBar },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "Ekspor playlist", tint = DropfastColors.Text, modifier = Modifier.size(19.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .softGlass(CircleShape, tintColor = Color(0x36FFFFFF), rimAlpha = 0.78f, sheenAlpha = 0.13f)
                        .clickable(onClick = onToggleSave),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isSaved) "Hapus dari tersimpan" else "Simpan",
                        tint = if (isSaved) Color.White else DropfastColors.Muted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (showExportBar && tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(DropfastColors.Accent)
                            .clickable { showExportBar = false; onExportM3u8() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Ekspor .m3u8", style = MaterialTheme.typography.labelSmall, color = DropfastColors.OnAccent, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF))
                            .border(0.7.dp, Color(0x40FFFFFF), CircleShape)
                            .clickable { showExportBar = false; onExportCsv() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Ekspor .csv (All Platform)", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                flingBehavior = rememberDropfastFling(),
                contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val artCorner = if (item.isArtist) 50.dp else 18.dp
                        ArtworkImage(
                            url = item.thumb,
                            size = 98.dp,
                            cornerRadius = artCorner,
                            cropAlignment = if (item.isArtist) Alignment.TopCenter else Alignment.Center,
                            modifier = Modifier.shadow(16.dp, RoundedCornerShape(artCorner), ambientColor = Color(0x99000000))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (item.isArtist) "ARTIS" else "KOLEKSI",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(0.8f, androidx.compose.ui.unit.TextUnitType.Sp)),
                                color = DropfastColors.Muted
                            )
                            Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${tracks.size} lagu", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .pressScale(0.95f)
                                    .shadow(8.dp, CircleShape, ambientColor = Color(0x77000000))
                                    .glassButtonPill(active = tracks.isNotEmpty(), shape = CircleShape)
                                    .clickable(enabled = tracks.isNotEmpty(), onClick = onPlayAll)
                                    .padding(horizontal = 18.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                DropfastPlayPauseIcon(isPlaying = false, color = Color.White, size = 12.dp)
                                Text("Putar Semua", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (loading) {
                    item {
                        SearchSkeletonList()
                    }
                } else if (error != null) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(error, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.WarnAmber)
                            Box(
                                modifier = Modifier
                                    .glassButtonPill(active = true, shape = CircleShape)
                                    .clickable(onClick = onRetry)
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Coba Lagi", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                } else if (tracks.isEmpty()) {
                    item {
                        Text("Belum ada lagu di koleksi ini.", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Faint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
                    }
                } else {
                    itemsIndexed(tracks, key = { idx, it -> "${it.videoId}_$idx" }) { idx, t ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            SongRow(
                                item = t,
                                isCurrent = t.videoId == currentVideoId,
                                isLiked = t.key in likedIds,
                                onClick = { onPlayTrack(idx) },
                                onAddNext = { onAddNext(t) },
                                onAddToPlaylist = { onAddToPlaylist(t) },
                                onToggleLike = { onToggleLike(t) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleSignInOverlay(
    onDismiss: () -> Unit,
    onCaptured: (String) -> Unit
) {
    val loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(loginUrl) }
    var captured by remember { mutableStateOf(false) }
    val hostLabel = remember(currentUrl) {
        runCatching { java.net.URI(currentUrl).host.orEmpty() }.getOrDefault("").lowercase()
    }
    val isTrustedHost = currentUrl.startsWith("https://") && (
        hostLabel == "accounts.google.com" ||
            hostLabel == "music.youtube.com" ||
            hostLabel.endsWith(".google.com") ||
            hostLabel.endsWith(".youtube.com")
        )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DropfastColors.Panel)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DropfastColors.Raised)
                .border(0.6.dp, Color(0x20FFFFFF))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF101218))
                    .border(0.8.dp, if (isTrustedHost) Color(0x444EC286) else Color(0x66F59E0B), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = if (isTrustedHost) Icons.Rounded.Lock else Icons.Rounded.WarningAmber,
                    contentDescription = if (isTrustedHost) "HTTPS terverifikasi" else "Domain luar",
                    tint = if (isTrustedHost) Color(0xFF4EC286) else DropfastColors.WarnAmber,
                    modifier = Modifier.size(15.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hostLabel.ifBlank { "accounts.google.com" },
                        style = MaterialTheme.typography.labelMedium,
                        color = DropfastColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isTrustedHost) "Situs resmi Google · HTTPS" else "Halaman pihak ketiga",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isTrustedHost) Color(0xFF8CD9B0) else DropfastColors.WarnAmber,
                        maxLines = 1
                    )
                }
            }
            DropfastCloseButton(onClick = onDismiss)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF12141B))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Opsional untuk sinkron playlist & liked. Password hanya masuk ke Google; Dropfast hanya menyimpan sesi lokal di HP ini.",
                style = MaterialTheme.typography.labelSmall,
                color = DropfastColors.Muted,
                lineHeight = 15.sp
            )
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                color = DropfastColors.Accent,
                trackColor = Color(0x20FFFFFF),
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            if (!url.isNullOrBlank()) currentUrl = url
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) currentUrl = url
                            if (!captured && url != null && url.startsWith("https://music.youtube.com")) {
                                val cm = CookieManager.getInstance()
                                val cookie = cm.getCookie("https://music.youtube.com").orEmpty()
                                if (cookie.contains("SAPISID=") || cookie.contains("__Secure-3PAPISID=") || cookie.contains("__Secure-1PAPISID=")) {
                                    captured = true
                                    cm.flush()
                                    onCaptured(cookie)
                                }
                            }
                        }
                    }
                    loadUrl(loginUrl)
                }
            },
            onRelease = { webView ->
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.destroy()
            }
        )
    }
}
