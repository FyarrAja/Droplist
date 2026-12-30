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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.dp
import com.dropfast.android.model.SectionBlock
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState

@Composable
fun HomeScreen(
    sections: List<SectionBlock>,
    loading: Boolean,
    error: String?,
    history: List<TrackItem>,
    likedIds: Set<String>,
    currentVideoId: String?,
    isPlaying: Boolean,
    accountName: String,
    accountPhoto: String,
    hazeState: HazeState,
    bottomPadding: PaddingValues,
    listState: LazyListState = rememberLazyListState(),
    onRetry: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenAccount: () -> Unit,
    hasUpdateDot: Boolean = false,
    onPlayTrack: (List<TrackItem>, Int) -> Unit,
    onOpenCollection: (TrackItem) -> Unit,
    onAddNext: (TrackItem) -> Unit,
    onAddToPlaylist: (TrackItem) -> Unit,
    onToggleLike: (TrackItem) -> Unit
) {
    val heroItem = history.firstOrNull() ?: sections.firstOrNull()?.items?.firstOrNull()
    val heroList = if (history.isNotEmpty()) history else sections.firstOrNull()?.items.orEmpty()
    val heroKicker = if (history.isNotEmpty()) "Lanjutkan mendengarkan" else "Pilihan teratas"

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        flingBehavior = rememberDropfastFling(),
        contentPadding = PaddingValues(
            top = 6.dp,
            bottom = bottomPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            TopGlassHeader(
                title = "Dropfast",
                subtitle = if (accountName.isNotBlank()) accountName else "Mode Guest",
                signedIn = accountName.isNotBlank(),
                accountPhoto = accountPhoto,
                hazeState = hazeState,
                onOpenWallpaper = onOpenWallpaper,
                onOpenProfile = onOpenAccount,
                hasUpdateDot = hasUpdateDot
            )
        }

        if (heroItem != null) {
            item {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    SpreadHeroCard(
                        item = heroItem,
                        kicker = heroKicker,
                        isCurrentPlaying = heroItem.isSong && heroItem.videoId == currentVideoId && isPlaying,
                        hazeState = hazeState,
                        onClick = {
                            if (heroItem.isSong) onPlayTrack(heroList, 0) else onOpenCollection(heroItem)
                        }
                    )
                }
            }
        }

        if (loading && sections.isEmpty()) {
            item {
                HomeSkeletonList()
            }
        } else if (error != null && sections.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x22FFFFFF))
                        .border(0.8.dp, Color(0x30FFFFFF), RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = error, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Muted)
                    Spacer(Modifier.height(12.dp))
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
        }

        items(sections, key = { it.title + "_" + (it.items.firstOrNull()?.key ?: "") }, contentType = { "section" }) { section ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = section.title.ifBlank { "Rekomendasi" },
                    style = MaterialTheme.typography.titleLarge.copy(shadow = Shadow(Color(0xB8000000), Offset(0f, 2f), 6f)),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                if (section.isCards) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(section.items, key = { idx, it -> "${it.key}_$idx" }) { idx, it ->
                            SquareCard(
                                item = it,
                                onClick = {
                                    if (it.isSong) onPlayTrack(section.items, idx) else onOpenCollection(it)
                                }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        section.items.take(8).forEachIndexed { idx, it ->
                            SongRow(
                                item = it,
                                isCurrent = it.isSong && it.videoId == currentVideoId,
                                isLiked = it.key in likedIds,
                                onClick = {
                                    if (it.isSong) onPlayTrack(section.items, idx) else onOpenCollection(it)
                                },
                                onAddNext = if (it.isSong) ({ onAddNext(it) }) else null,
                                onAddToPlaylist = if (it.isSong) ({ onAddToPlaylist(it) }) else null,
                                onToggleLike = if (it.isSong) ({ onToggleLike(it) }) else null
                            )
                        }
                    }
                }
            }
        }
    }
}
