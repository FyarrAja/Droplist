package com.dropfast.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dropfast.android.data.DEFAULT_RELAY_URL
import com.dropfast.android.data.ListenRelayClient
import com.dropfast.android.data.ListenSessionState
import com.dropfast.android.data.RoomState
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val AVATAR_COLORS = listOf(
    Color(0xFF5BA8F7),
    Color(0xFF52C992),
    Color(0xFFF0BA58),
    Color(0xFFEC7BA2),
    Color(0xFFB38BFF),
    Color(0xFFF2846E),
    Color(0xFF66D2E6)
)

private fun avatarTint(seed: String, isHost: Boolean): Color {
    if (isHost) return Color(0xFFF0BA58)
    var h = 2166136261L
    for (b in seed.toByteArray()) {
        h = ((h xor (b.toLong() and 0xFF)) * 16777619L) and 0xFFFFFFFFL
    }
    return AVATAR_COLORS[(h % AVATAR_COLORS.size).toInt().coerceAtLeast(0)]
}

private fun reactionIcon(kind: String): ImageVector = when (kind) {
    "heart" -> Icons.Rounded.Favorite
    "fire" -> Icons.Rounded.LocalFireDepartment
    "star", "clap" -> Icons.Rounded.Star
    "music" -> Icons.Rounded.MusicNote
    else -> Icons.Rounded.AutoAwesome
}

@Composable
private fun ProfileAvatar(
    name: String,
    avatarUrl: String,
    size: Dp,
    tint: Color
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.24f))
            .border(1.dp, tint.copy(alpha = 0.52f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.Bold)
        if (avatarUrl.startsWith("https://") || avatarUrl.startsWith("http://")) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
fun TogetherScreen(
    library: PersistedLibrary,
    session: ListenSessionState,
    currentTrack: TrackItem?,
    durationMs: Long,
    hazeState: HazeState,
    bottomPadding: PaddingValues,
    onSessionChange: (ListenSessionState) -> Unit,
    onRoomSynced: (RoomState) -> Unit,
    onHostControl: (action: String, track: TrackItem?, posMs: Long?) -> Unit,
    onHostPlayPause: () -> Unit,
    onSavePrefs: (relayUrl: String, displayName: String) -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenAccount: () -> Unit,
    hasUpdateDot: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var displayName by rememberSaveable { mutableStateOf(session.displayName) }
    val serverUrl = DEFAULT_RELAY_URL
    var roomNameDraft by rememberSaveable { mutableStateOf("Malam di Teras") }
    var joinCodeDraft by rememberSaveable { mutableStateOf("") }
    var chatDraft by remember { mutableStateOf("") }

    var copiedFlag by remember { mutableStateOf(false) }
    var lastBurstId by remember { mutableStateOf("") }
    var burstKind by remember { mutableStateOf("") }
    var burstCounter by remember { mutableIntStateOf(0) }
    val burstProgress = remember { Animatable(1f) }

    val activeRoom = session.room
    val memberId = session.memberId
    val memberToken = session.memberToken
    val busy = session.busy
    val status = session.status
    val isError = session.isError

    LaunchedEffect(activeRoom?.reactions?.lastOrNull()?.id) {
        val latest = activeRoom?.reactions?.lastOrNull() ?: return@LaunchedEffect
        if (latest.id != lastBurstId) {
            lastBurstId = latest.id
            burstKind = latest.kind
            burstCounter += 1
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(1300))
        }
    }

    LaunchedEffect(copiedFlag) {
        if (copiedFlag) {
            delay(1500)
            copiedFlag = false
        }
    }

    fun handleCreate() {
        if (busy) return
        onSessionChange(session.copy(busy = true, isError = false, status = "Membuat room online...", serverUrl = serverUrl, displayName = displayName))
        onSavePrefs(serverUrl, displayName)
        scope.launch {
            ListenRelayClient.createRoom(serverUrl, roomNameDraft, displayName, library.accountPhoto)
                .onSuccess { created ->
                    onSessionChange(
                        session.copy(
                            memberId = created.hostId,
                            hostToken = created.hostToken,
                            memberToken = created.memberToken,
                            room = created.state,
                            serverUrl = serverUrl,
                            displayName = displayName,
                            status = "Hosting ${created.state.code}",
                            syncStatus = "Host controlling",
                            syncedVideoId = created.state.nowPlaying?.videoId.orEmpty(),
                            lastPushedVideoId = currentTrack?.videoId.orEmpty(),
                            isError = false,
                            busy = false
                        )
                    )
                }
                .onFailure {
                    onSessionChange(session.copy(busy = false, isError = true, status = it.message ?: "Gagal membuat room"))
                }
        }
    }

    fun handleJoin() {
        if (busy) return
        onSessionChange(session.copy(busy = true, isError = false, status = "Bergabung ke room...", serverUrl = serverUrl, displayName = displayName))
        onSavePrefs(serverUrl, displayName)
        scope.launch {
            ListenRelayClient.joinRoom(serverUrl, joinCodeDraft, displayName, library.accountPhoto)
                .onSuccess { joined ->
                    val next = session.copy(
                        memberId = joined.memberId,
                        memberToken = joined.memberToken,
                        hostToken = null,
                        room = joined.state,
                        serverUrl = serverUrl,
                        displayName = displayName,
                        status = "Masuk ke ${joined.state.code}",
                        syncedVideoId = "",
                        isError = false,
                        busy = false
                    )
                    onSessionChange(next)
                    onRoomSynced(joined.state)
                }
                .onFailure {
                    onSessionChange(session.copy(busy = false, isError = true, status = it.message ?: "Gagal bergabung"))
                }
        }
    }

    fun sendMemberAction(action: String, extra: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null) {
        val cur = session.room ?: return
        val mid = session.memberId ?: return
        val mtok = session.memberToken ?: return
        scope.launch {
            val payload = buildJsonObject {
                put("memberId", mid)
                put("memberToken", mtok)
                extra?.invoke(this)
            }
            ListenRelayClient.postAction(serverUrl, cur.code, action, payload)
                .onSuccess { onRoomSynced(it) }
                .onFailure { onSessionChange(session.copy(isError = true, status = it.message ?: "Aksi gagal")) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        flingBehavior = rememberDropfastFling(),
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = bottomPadding.calculateBottomPadding() + 18.dp,
            start = 14.dp,
            end = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TopGlassHeader(
                title = activeRoom?.name ?: "Dengar Bareng",
                subtitle = if (activeRoom != null) "Room online · ${activeRoom.code}" else "Antrean, chat berprofil & reaksi jarak jauh",
                signedIn = library.cookieHeader.isNotBlank(),
                accountPhoto = library.accountPhoto,
                hazeState = hazeState,
                onOpenWallpaper = onOpenWallpaper,
                onOpenProfile = onOpenAccount,
                hasUpdateDot = hasUpdateDot
            )
        }

        if (activeRoom == null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5A16161E), sheenAlpha = 0.14f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProfileAvatar(displayName, library.accountPhoto, 38.dp, Color(0xFF5BA8F7))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Nama tampilan", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                            GlassInput(
                                value = displayName,
                                onValueChange = { displayName = it },
                                placeholder = "Nama kamu",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = DropfastColors.LiveGreen, modifier = Modifier.size(13.dp))
                        Text(
                            "Otomatis memakai koneksi HTTPS terenkripsi",
                            style = MaterialTheme.typography.labelSmall,
                            color = DropfastColors.Faint
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(24.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x285BA8F7)).border(0.8.dp, Color(0x665BA8F7), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CellTower, null, tint = Color(0xFF6CC0FF), modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Buat Room", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text("Otomatis online lewat HTTPS", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                        }
                    }
                    GlassInput(
                        value = roomNameDraft,
                        onValueChange = { roomNameDraft = it },
                        placeholder = "Nama room",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(DropfastColors.Accent)
                            .clickable(enabled = !busy) { handleCreate() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (busy) "Membuat..." else "Create room", style = MaterialTheme.typography.labelMedium, color = DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(24.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x22FFFFFF)).border(0.8.dp, Color(0x36FFFFFF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Groups, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Gabung Room", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text("Masukkan kode 8 karakter dari host", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                        }
                    }
                    GlassInput(
                        value = joinCodeDraft,
                        onValueChange = { joinCodeDraft = it.uppercase().take(9) },
                        placeholder = "K7P2-QX9M",
                        centered = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .glassButtonPill(active = true, shape = CircleShape)
                            .clickable(enabled = !busy) { handleJoin() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Join room", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(16.dp), tintColor = Color(0x4E16161E))
                        .border(0.7.dp, if (isError) DropfastColors.WarnAmber.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (isError) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        null,
                        tint = if (isError) DropfastColors.WarnAmber else DropfastColors.LiveGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(status, style = MaterialTheme.typography.bodySmall, color = if (isError) Color.White else DropfastColors.Muted)
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.softGlass(CircleShape, tintColor = Color(0x6616161E)).padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(DropfastColors.LiveGreen))
                                Text("${activeRoom.members.size} listening", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, softWrap = false)
                            }
                            Row(
                                modifier = Modifier
                                    .softGlass(CircleShape, tintColor = Color(0x6616161E))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(activeRoom.code))
                                        copiedFlag = true
                                    }
                                    .padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(if (copiedFlag) "Disalin!" else activeRoom.code, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Icon(Icons.Rounded.ContentCopy, null, tint = DropfastColors.Muted, modifier = Modifier.size(13.dp))
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .softGlass(CircleShape, tintColor = Color(0x701A1B24), sheenAlpha = 0.16f)
                                    .border(0.9.dp, Color(0x38FFFFFF), CircleShape)
                                    .clickable {
                                        scope.launch { ListenRelayClient.fetchState(serverUrl, activeRoom.code).onSuccess { onRoomSynced(it) } }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Refresh, "Sync", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x30F07B7B))
                                    .border(0.9.dp, Color(0x70F07B7B), CircleShape)
                                    .clickable {
                                        val mid = memberId
                                        val mtok = memberToken
                                        val code = activeRoom.code
                                        onSessionChange(ListenSessionState(serverUrl = serverUrl, displayName = displayName, status = "Keluar dari room."))
                                        if (mid != null && mtok != null) {
                                            scope.launch {
                                                ListenRelayClient.postAction(serverUrl, code, "leave", buildJsonObject {
                                                    put("memberId", mid)
                                                    put("memberToken", mtok)
                                                })
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, "Keluar", tint = Color(0xFFFF8F8F), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.softGlass(CircleShape, tintColor = Color(0x5E16161E)).padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val sColor = if (session.syncStatus.contains("Synced") || session.syncStatus.contains("Host")) DropfastColors.LiveGreen else DropfastColors.WarnAmber
                            Box(Modifier.size(7.dp).clip(CircleShape).background(sColor))
                            Text(session.syncStatus, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, softWrap = false)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = DropfastColors.LiveGreen, modifier = Modifier.size(12.dp))
                            Text("HTTPS aman", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(24.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val np = activeRoom.nowPlaying
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ArtworkImage(url = np?.thumb.orEmpty(), size = 82.dp, cornerRadius = 16.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (np != null) "NOW PLAYING" else "ROOM SIAP", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6CC0FF))
                            Text(np?.title ?: "Belum ada lagu diputar", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(np?.artist ?: "Putar lagu lalu tekan Tambah lagu ini", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (np != null) {
                                val reqMember = activeRoom.members.firstOrNull { it.name == np.requestedBy }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ProfileAvatar(np.requestedBy, reqMember?.avatar.orEmpty(), 18.dp, avatarTint(reqMember?.id ?: np.requestedBy, reqMember?.isHost == true))
                                    Text("Diminta ${np.requestedBy}", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                                }
                            }
                        }
                    }
                    if (session.isHost) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (np != null) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(CircleShape)
                                        .background(DropfastColors.Accent)
                                        .clickable { onHostPlayPause() },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(if (activeRoom.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = DropfastColors.OnAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (activeRoom.playing) "Pause all" else "Play all", style = MaterialTheme.typography.labelSmall, color = DropfastColors.OnAccent, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .softGlass(CircleShape, tintColor = Color(0x40FFFFFF))
                                        .clickable { onHostControl("next", null, null) }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.SkipNext, "Skip", tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("Skip", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                            if (currentTrack != null) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .softGlass(CircleShape, tintColor = if (np == null) Color(0xAAFFFFFF) else Color(0x40FFFFFF))
                                        .clickable { onHostControl("set_track", currentTrack, durationMs) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Rounded.CellTower, null, tint = if (np == null) DropfastColors.OnAccent else Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play now", style = MaterialTheme.typography.labelSmall, color = if (np == null) DropfastColors.OnAccent else Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(if (session.isHost) Color(0x28FFFFFF) else DropfastColors.Accent)
                                .clickable {
                                    val t = currentTrack ?: return@clickable
                                    sendMemberAction("request") {
                                        put("memberName", displayName)
                                        put("track", buildJsonObject {
                                            put("videoId", t.videoId)
                                            put("title", t.title)
                                            put("artist", t.displayArtist)
                                            put("thumb", t.thumb)
                                            put("durationMs", durationMs)
                                        })
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = if (session.isHost) Color.White else DropfastColors.OnAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Queue current", style = MaterialTheme.typography.labelMedium, color = if (session.isHost) Color.White else DropfastColors.OnAccent)
                        }
                        if (np != null && !session.isHost) {
                            val needed = activeRoom.skipNeeded.coerceAtLeast(1)
                            val frac = (activeRoom.skipVotes.toFloat() / needed.toFloat()).coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .softGlass(CircleShape, tintColor = Color(0x40FFFFFF))
                                    .clickable { sendMemberAction("vote-skip") }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(Color(0x33FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(frac).height(4.dp).clip(CircleShape).background(Color.White))
                                }
                                Text("${activeRoom.skipVotes}/$needed", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                Icon(Icons.Rounded.SkipNext, "Vote skip", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Live chat", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("${activeRoom.chat.size} msgs", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeRoom.chat.takeLast(36), key = { it.id }) { msg ->
                            if (msg.memberId == "system") {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        msg.text,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DropfastColors.Faint,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.clip(CircleShape).background(Color(0x16FFFFFF)).padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                val mine = msg.memberId == memberId
                                val sender = activeRoom.members.firstOrNull { it.id == msg.memberId }
                                val isHost = sender?.isHost == true
                                val tint = avatarTint(msg.memberId.ifBlank { msg.name }, isHost)
                                val photo = msg.avatar.ifBlank { if (mine) library.accountPhoto else sender?.avatar.orEmpty() }
                                val headerText = if (mine) "${msg.name} · You" else msg.name
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (!mine) {
                                        ProfileAvatar(msg.name, photo, 28.dp, tint)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(
                                        modifier = Modifier
                                            .widthIn(max = 230.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (mine) Color(0x385BA8F7) else Color(0x18FFFFFF))
                                            .border(0.7.dp, if (mine) Color(0x665BA8F7) else Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            if (isHost) {
                                                Icon(Icons.Rounded.WorkspacePremium, null, tint = Color(0xFFF0BA58), modifier = Modifier.size(11.dp))
                                            }
                                            Text(headerText, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(msg.text, style = MaterialTheme.typography.bodySmall, color = Color.White)
                                    }
                                    if (mine) {
                                        Spacer(Modifier.width(8.dp))
                                        ProfileAvatar(msg.name, photo, 28.dp, tint)
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("heart", "fire", "star", "music", "sparkle").forEach { kind ->
                                val count = activeRoom.reactions.count { it.kind == kind }
                                Box(modifier = Modifier.size(36.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .softGlass(CircleShape, tintColor = Color(0x32FFFFFF))
                                            .clickable { sendMemberAction("react") { put("kind", kind) } },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(reactionIcon(kind), kind, tint = if (count > 0) Color(0xFF6CC0FF) else DropfastColors.Muted, modifier = Modifier.size(16.dp))
                                    }
                                    if (count > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(15.dp)
                                                .clip(CircleShape)
                                                .background(DropfastColors.Accent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("${count.coerceAtMost(99)}", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = DropfastColors.OnAccent)
                                        }
                                    }
                                }
                            }
                            activeRoom.reactions.lastOrNull()?.let { last ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 4.dp)) {
                                    Icon(reactionIcon(last.kind), null, tint = Color(0xFF6CC0FF), modifier = Modifier.size(13.dp))
                                    Text(last.memberName, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (burstCounter > 0 && burstProgress.value < 0.99f && burstKind.isNotBlank()) {
                            Icon(
                                reactionIcon(burstKind),
                                null,
                                tint = Color(0xFF6CC0FF),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = (-12f - burstProgress.value * 70f).dp)
                                    .alpha(1f - burstProgress.value)
                                    .size(26.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassInput(
                            value = chatDraft,
                            onValueChange = { chatDraft = it },
                            placeholder = "Tulis pesan...",
                            imeAction = ImeAction.Send,
                            onImeAction = {
                                val text = chatDraft.trim()
                                if (text.isNotEmpty()) {
                                    chatDraft = ""
                                    sendMemberAction("chat") {
                                        put("memberName", displayName)
                                        put("avatar", library.accountPhoto)
                                        put("text", text)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(DropfastColors.Accent)
                                .clickable {
                                    val text = chatDraft.trim()
                                    if (text.isNotEmpty()) {
                                        chatDraft = ""
                                        sendMemberAction("chat") {
                                            put("memberName", displayName)
                                            put("avatar", library.accountPhoto)
                                            put("text", text)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, "Kirim", tint = DropfastColors.OnAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Up next (${activeRoom.queue.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    if (activeRoom.queue.isEmpty()) {
                        Text("Antrean kosong. Tambahkan lagu yang sedang kamu putar.", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                    } else {
                        activeRoom.queue.take(10).forEachIndexed { idx, t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                                ArtworkImage(url = t.thumb, size = 36.dp, cornerRadius = 8.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${t.artist} · oleh ${t.requestedBy}", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Members (${activeRoom.members.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    activeRoom.members.forEach { m ->
                        val isYou = m.id == memberId
                        val tint = avatarTint(m.id, m.isHost)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            ProfileAvatar(m.name, m.avatar, 32.dp, tint)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val role = when {
                                    m.isHost && isYou -> "Host · You"
                                    m.isHost -> "Host"
                                    isYou -> "You"
                                    else -> "Listening"
                                }
                                Text(role, style = MaterialTheme.typography.labelSmall, color = if (m.isHost) Color(0xFFF0BA58) else DropfastColors.Faint)
                            }
                            if (m.isHost) {
                                Icon(Icons.Rounded.WorkspacePremium, null, tint = Color(0xFFF0BA58), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {}
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x3808080C))
            .border(0.75.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                placeholder,
                style = MaterialTheme.typography.bodySmall,
                color = DropfastColors.Faint,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(
                color = Color.White,
                fontFamily = OnestFont,
                fontSize = 13.5.sp,
                fontWeight = if (centered) FontWeight.Bold else FontWeight.Normal,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start
            ),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onAny = { onImeAction() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
