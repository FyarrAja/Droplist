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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState

const val LOCAL_LIKED_BROWSE_ID = "DROPFAST_LIKED"

@Composable
fun LibraryScreen(
    library: PersistedLibrary,
    syncing: Boolean,
    syncError: String?,
    hazeState: HazeState,
    bottomPadding: PaddingValues,
    listState: LazyListState = remember { LazyListState() },
    onOpenWallpaper: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenCollection: (TrackItem) -> Unit
) {
    val likedList = remember(library.liked, library.accountLiked) { library.allLiked }
    val savedList = remember(library.savedCollections, library.accountCollections) { library.allSaved }
    val playedCount = library.history.size
    val signedIn = library.cookieHeader.isNotBlank()
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val ctx = LocalContext.current

    // Avoid duplicate Liked Music card when YouTube Music already supplies VLLM / Liked Music.
    val playlistGrid = remember(savedList, likedList) {
        val hasRemoteLiked = savedList.any {
            val id = it.browseId.uppercase()
            val t = it.title.lowercase()
            id == "VLLM" || id == "LM" || t.contains("liked music") || t.contains("lagu yang disukai") || t.contains("musik yang disukai")
        }
        if (!hasRemoteLiked && likedList.isNotEmpty()) {
            listOf(
                TrackItem(
                    title = "Lagu Disukai",
                    subtitle = "${likedList.size} lagu • Auto playlist",
                    thumb = likedList.firstOrNull()?.thumb.orEmpty(),
                    browseId = LOCAL_LIKED_BROWSE_ID
                )
            ) + savedList
        } else savedList
    }

    val avatarReq = remember(library.accountPhoto) {
        if (library.accountPhoto.isBlank()) null
        else ImageRequest.Builder(ctx)
            .data(thumbForSize(library.accountPhoto, 140))
            .size(140, 140)
            .crossfade(false)
            .build()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Spacer(Modifier.height(6.dp))
        TopGlassHeader(
            title = "Library",
            subtitle = if (signedIn) "Playlist & koleksi akun" else "Tersimpan lokal di HP",
            signedIn = signedIn,
            accountPhoto = library.accountPhoto,
            hazeState = hazeState,
            onOpenWallpaper = onOpenWallpaper,
            onOpenProfile = onOpenProfile
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .softGlass(shape = RoundedCornerShape(18.dp), tintColor = Color(0x4618181D), sheenAlpha = 0.11f)
                .clickable(onClick = onOpenProfile)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .border(0.8.dp, Color(0x44FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (signedIn && avatarReq != null) {
                        AsyncImage(
                            model = avatarReq,
                            contentDescription = library.accountName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        val init = library.accountName.ifBlank { "G" }.first().uppercaseChar().toString()
                        Text(init, style = MaterialTheme.typography.titleMedium, color = DropfastColors.Text)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (library.accountName.isNotBlank()) library.accountName else "Mode Guest",
                        style = MaterialTheme.typography.titleMedium,
                        color = DropfastColors.Text
                    )
                    Text(
                        text = when {
                            syncing -> "Memperbarui playlist..."
                            syncError != null -> syncError
                            else -> "${likedList.size} suka · ${playlistGrid.size} playlist · $playedCount diputar"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncError != null) DropfastColors.WarnAmber else DropfastColors.Faint
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .pressScale(0.94f)
                    .glassButtonPill(active = !signedIn, shape = CircleShape)
                    .clickable(onClick = if (signedIn) onLogout else onOpenLogin)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (signedIn) "Keluar" else "Login",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (signedIn) DropfastColors.Text else Color.White
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        val cols = if (landscape) 4 else 2
        val rows = playlistGrid.chunked(cols)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            flingBehavior = rememberDropfastFling(),
            contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (playlistGrid.isEmpty()) {
                item(key = "empty_playlists", contentType = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x14FFFFFF))
                            .border(0.8.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = if (syncing) "Mengambil playlist & album..." else "Belum ada playlist tersimpan",
                            style = MaterialTheme.typography.titleMedium,
                            color = DropfastColors.Text
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sukai lagu atau simpan playlist untuk melihatnya di sini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DropfastColors.Faint
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = rows,
                    key = { idx, row -> "pl_${row.firstOrNull()?.browseId?.ifBlank { row.firstOrNull()?.key } ?: idx}" },
                    contentType = { _, _ -> "pl_row" }
                ) { _, rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { col ->
                            SquareCard(
                                item = col,
                                fillWidth = true,
                                onClick = { onOpenCollection(col) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(cols - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
