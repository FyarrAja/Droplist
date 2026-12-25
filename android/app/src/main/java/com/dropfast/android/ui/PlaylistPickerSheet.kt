package com.dropfast.android.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dropfast.android.data.InnerTubeClient
import com.dropfast.android.model.TrackItem
import kotlinx.coroutines.launch

@Composable
fun PlaylistPickerSheet(
    api: InnerTubeClient,
    track: TrackItem,
    signedIn: Boolean,
    onDismiss: () -> Unit,
    onOpenLogin: () -> Unit,
    onAdded: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var loading by remember { mutableStateOf(signedIn) }
    var error by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }

    LaunchedEffect(signedIn, track.videoId) {
        if (!signedIn) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        api.editableAccountPlaylists()
            .onSuccess { playlists = it }
            .onFailure { error = "Gagal memuat playlist akun: ${it.message}" }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC2050508))
            .clickable(onClick = onDismiss)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 20.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .softGlass(shape = RoundedCornerShape(26.dp), tintColor = Color(0xF215151A), sheenAlpha = 0.12f)
                .clickable(enabled = false) { }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtworkImage(url = track.thumb, size = 40.dp, cornerRadius = 8.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TAMBAH KE PLAYLIST", style = MaterialTheme.typography.titleLarge, color = DropfastColors.Text, maxLines = 1)
                        Text(track.title, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                DropfastCloseButton(onClick = onDismiss, size = 34.dp)
            }

            if (!signedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x16FFFFFF))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Login akun YouTube Music dulu untuk menyimpan lagu ke playlist akun.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DropfastColors.Muted
                    )
                    Box(
                        modifier = Modifier
                            .glassButtonPill(active = true, shape = CircleShape)
                            .clickable {
                                onDismiss()
                                onOpenLogin()
                            }
                            .padding(horizontal = 20.dp, vertical = 9.dp)
                    ) {
                        Text("Login Sekarang", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            } else {
                // Create new playlist inline toggle
                if (!showCreate) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassButtonPill(active = true, shape = RoundedCornerShape(14.dp))
                            .clickable { showCreate = true }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buat Playlist Baru", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color(0x20FFFFFF))
                                .border(0.7.dp, Color(0x30FFFFFF), CircleShape)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (newTitle.isEmpty()) {
                                Text("Nama playlist...", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Faint)
                            }
                            BasicTextField(
                                value = newTitle,
                                onValueChange = { newTitle = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .glassButtonPill(active = newTitle.isNotBlank() && busyId == null, shape = CircleShape)
                                .clickable(enabled = newTitle.isNotBlank() && busyId == null) {
                                    scope.launch {
                                        busyId = "__create__"
                                        error = null
                                        val titleCopy = newTitle.trim()
                                        api.createPlaylist(titleCopy, track.videoId)
                                            .onSuccess {
                                                onAdded(titleCopy)
                                                onDismiss()
                                            }
                                            .onFailure { error = "Gagal membuat playlist: ${it.message}" }
                                        busyId = null
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            if (busyId == "__create__") {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            } else {
                                Text("Simpan", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                }

                if (loading) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(4) {
                            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).dropfastShimmer())
                        }
                    }
                } else if (playlists.isEmpty() && error == null) {
                    Text("Belum ada playlist di akun. Tekan \"Buat Playlist Baru\" di atas.", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.browseId }) { pl ->
                            val isBusy = busyId == pl.browseId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x16FFFFFF))
                                    .border(0.6.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                                    .clickable(enabled = busyId == null) {
                                        scope.launch {
                                            busyId = pl.browseId
                                            error = null
                                            api.addToPlaylist(pl.browseId, track.videoId)
                                                .onSuccess {
                                                    onAdded(pl.title)
                                                    onDismiss()
                                                }
                                                .onFailure { error = "Gagal menambahkan: ${it.message}" }
                                            busyId = null
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ArtworkImage(url = pl.thumb, size = 44.dp, cornerRadius = 8.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (pl.subtitle.isNotBlank()) {
                                        Text(pl.subtitle, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (isBusy) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = DropfastColors.Muted, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = DropfastColors.WarnAmber)
                }
            }
        }
    }
}
