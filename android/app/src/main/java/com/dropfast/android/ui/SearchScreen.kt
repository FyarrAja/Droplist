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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dropfast.android.model.SectionBlock
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState

private val QUICK_SEARCHES = listOf("Pop Indonesia", "Lo-fi", "R&B", "Jazz", "Rock", "Acoustic", "Phonk")
private val SEARCH_FILTERS = listOf("Semua", "Lagu", "Video & Remix", "Album & Playlist")

@Composable
fun SearchScreen(
    query: String,
    sections: List<SectionBlock>,
    suggestions: List<String> = emptyList(),
    searchHistory: List<String>,
    searchPlayedHistory: List<TrackItem>,
    loading: Boolean,
    error: String?,
    likedIds: Set<String>,
    currentVideoId: String?,
    isPlaying: Boolean,
    accountName: String,
    accountPhoto: String,
    hazeState: HazeState,
    bottomPadding: PaddingValues,
    listState: LazyListState = rememberLazyListState(),
    onQueryChange: (String) -> Unit,
    onSubmitImmediate: (String) -> Unit,
    onRemoveSearchQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onClearSearchPlayed: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenAccount: () -> Unit,
    hasUpdateDot: Boolean = false,
    onPlayFromSearch: (List<TrackItem>, Int) -> Unit,
    onPlayFromHistory: (List<TrackItem>, Int) -> Unit,
    onOpenCollection: (TrackItem) -> Unit,
    onAddNext: (TrackItem) -> Unit,
    onAddToPlaylist: (TrackItem) -> Unit,
    onToggleLike: (TrackItem) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var activeFilter by remember(query) { mutableStateOf("Semua") }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        flingBehavior = rememberDropfastFling(),
        contentPadding = PaddingValues(
            top = 6.dp,
            bottom = bottomPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TopGlassHeader(
                title = "Cari",
                subtitle = if (query.isBlank()) "Lagu, artis, album, atau mood" else null,
                signedIn = accountName.isNotBlank(),
                accountPhoto = accountPhoto,
                hazeState = hazeState,
                onOpenWallpaper = onOpenWallpaper,
                onOpenProfile = onOpenAccount,
                hasUpdateDot = hasUpdateDot
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(48.dp)
                    .softGlass(shape = CircleShape, tintColor = Color(0x461A1A20), sheenAlpha = 0.13f)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = DropfastColors.Muted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Cari lagu, artis, atau album...", style = MaterialTheme.typography.bodyLarge, color = DropfastColors.Faint)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = DropfastColors.Text),
                        cursorBrush = SolidColor(DropfastColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onSubmitImmediate(query)
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyUp && ev.key == Key.Enter) {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    onSubmitImmediate(query)
                                    true
                                } else false
                            }
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Bersihkan", tint = DropfastColors.Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (query.isNotBlank() && suggestions.isNotEmpty()) {
            item(key = "suggest-chips", contentType = "chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions) { sug ->
                        Box(
                            modifier = Modifier
                                .pressScale(0.94f)
                                .clip(CircleShape)
                                .background(Color(0x1EFFFFFF))
                                .border(0.8.dp, Color(0x2EFFFFFF), CircleShape)
                                .clickable {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    onSubmitImmediate(sug)
                                }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(sug, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Text)
                        }
                    }
                }
            }
        }

        if (query.isBlank()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(QUICK_SEARCHES) { tag ->
                        Box(
                            modifier = Modifier
                                .pressScale(0.94f)
                                .clip(CircleShape)
                                .background(Color(0x1CFFFFFF))
                                .border(0.8.dp, Color(0x28FFFFFF), CircleShape)
                                .clickable { onSubmitImmediate(tag) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(tag, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                        }
                    }
                }
            }

            if (searchHistory.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pencarian terakhir", style = MaterialTheme.typography.titleLarge, color = DropfastColors.Text)
                            Box(
                                modifier = Modifier
                                    .glassButtonPill(active = false, shape = CircleShape)
                                    .clickable(onClick = onClearSearchHistory)
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text("Bersihkan", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x14FFFFFF))
                                .border(0.7.dp, Color(0x20FFFFFF), RoundedCornerShape(16.dp))
                        ) {
                            searchHistory.forEachIndexed { idx, term ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSubmitImmediate(term) }
                                        .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = DropfastColors.Faint, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(term, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onRemoveSearchQuery(term) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Hapus $term", tint = DropfastColors.Faint, modifier = Modifier.size(15.dp))
                                    }
                                }
                                if (idx < searchHistory.lastIndex) {
                                    Box(modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 12.dp).height(0.6.dp).background(Color(0x14FFFFFF)))
                                }
                            }
                        }
                    }
                }
            }

            if (searchPlayedHistory.isNotEmpty()) {
                item(key = "search-played-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Baru diputar dari cari", style = MaterialTheme.typography.titleLarge, color = DropfastColors.Text)
                        Box(
                            modifier = Modifier
                                .glassButtonPill(active = false, shape = CircleShape)
                                .clickable(onClick = onClearSearchPlayed)
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text("Bersihkan", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted)
                        }
                    }
                }
                // Truly virtualized rows avoid eager composition/decoding when history grows.
                itemsIndexed(searchPlayedHistory, key = { idx, it -> "sp_${it.videoId}_$idx" }, contentType = { _, _ -> "song" }) { idx, it ->
                    Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                        SongRow(
                            item = it,
                            isCurrent = it.isSong && it.videoId == currentVideoId,
                            isLiked = it.key in likedIds,
                            onClick = { onPlayFromHistory(searchPlayedHistory, idx) },
                            onAddNext = if (it.isSong) ({ onAddNext(it) }) else null,
                            onAddToPlaylist = if (it.isSong) ({ onAddToPlaylist(it) }) else null,
                            onToggleLike = if (it.isSong) ({ onToggleLike(it) }) else null
                        )
                    }
                }
            }
        } else if (loading) {
            item {
                SearchSkeletonList()
            }
        } else if (error != null) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = error, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.WarnAmber)
                    Box(
                        modifier = Modifier
                            .glassButtonPill(active = true, shape = CircleShape)
                            .clickable { onSubmitImmediate(query) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("Ulangi", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }
        } else if (sections.isEmpty()) {
            item {
                Text(
                    text = "Tidak ada hasil untuk \"$query\". Coba kata kunci lain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DropfastColors.Faint,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                )
            }
        } else {
            if (sections.size > 1) {
                item(key = "search-filters", contentType = "chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SEARCH_FILTERS) { label ->
                            val selected = activeFilter == label
                            Box(
                                modifier = Modifier
                                    .pressScale(0.94f)
                                    .clip(CircleShape)
                                    .background(if (selected) DropfastColors.Text else Color(0x18FFFFFF))
                                    .border(0.8.dp, if (selected) Color.Transparent else Color(0x26FFFFFF), CircleShape)
                                    .clickable { activeFilter = label }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color(0xFF121214) else DropfastColors.Muted
                                )
                            }
                        }
                    }
                }
            }
            val visibleSections = sections.filter { sec ->
                when (activeFilter) {
                    "Lagu" -> sec.title.equals("Lagu", true) || sec.title.equals("Hasil teratas", true)
                    "Video & Remix" -> sec.title.equals("Video & Remix", true) || sec.title.equals("Hasil teratas", true)
                    "Album & Playlist" -> sec.title.equals("Album", true) || sec.title.equals("Playlist", true) || sec.title.equals("Hasil teratas", true)
                    else -> true
                }
            }
            // Truly virtualize every search song row at LazyColumn level so results never eagerly compose 50+ rows at once.
            visibleSections.forEachIndexed { secIdx, section ->
                val secTitle = section.title.ifBlank { "Hasil" }
                val isTopResult = section.title.equals("Hasil teratas", true) && section.items.isNotEmpty()
                item(key = "hdr_${secIdx}_$secTitle", contentType = "header") {
                    Text(
                        text = secTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = DropfastColors.Text,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (secIdx > 0) 6.dp else 0.dp)
                    )
                }
                if (isTopResult) {
                    val top = section.items.first()
                    item(key = "top_${secIdx}_${top.key}", contentType = "hero") {
                        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                            SpreadHeroCard(
                                item = top,
                                kicker = if (top.isArtist) "Artis" else if (top.isSong) "Lagu teratas" else "Koleksi",
                                isCurrentPlaying = top.isSong && top.videoId == currentVideoId && isPlaying,
                                hazeState = hazeState,
                                onClick = {
                                    if (top.isSong) onPlayFromSearch(section.items, 0) else onOpenCollection(top)
                                }
                            )
                        }
                    }
                    if (section.items.size > 1) {
                        val rest = section.items.drop(1)
                        itemsIndexed(
                            items = rest,
                            key = { idx, it -> "toprow_${secIdx}_${it.key}_$idx" },
                            contentType = { _, _ -> "song" }
                        ) { relIdx, it ->
                            val idx = relIdx + 1
                            Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                                SongRow(
                                    item = it,
                                    isCurrent = it.isSong && it.videoId == currentVideoId,
                                    isLiked = it.key in likedIds,
                                    onClick = {
                                        if (it.isSong) onPlayFromSearch(section.items, idx) else onOpenCollection(it)
                                    },
                                    onAddNext = if (it.isSong) ({ onAddNext(it) }) else null,
                                    onAddToPlaylist = if (it.isSong) ({ onAddToPlaylist(it) }) else null,
                                    onToggleLike = if (it.isSong) ({ onToggleLike(it) }) else null
                                )
                            }
                        }
                    }
                } else if (section.isCards) {
                    item(key = "cards_${secIdx}_$secTitle", contentType = "card_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = section.items,
                                key = { idx, it -> "card_${secIdx}_${it.key}_$idx" }
                            ) { idx, it ->
                                SquareCard(
                                    item = it,
                                    onClick = {
                                        if (it.isSong) onPlayFromSearch(section.items, idx) else onOpenCollection(it)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = section.items,
                        key = { idx, it -> "row_${secIdx}_${it.key}_$idx" },
                        contentType = { _, _ -> "song" }
                    ) { idx, it ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            SongRow(
                                item = it,
                                isCurrent = it.isSong && it.videoId == currentVideoId,
                                isLiked = it.key in likedIds,
                                onClick = {
                                    if (it.isSong) onPlayFromSearch(section.items, idx) else onOpenCollection(it)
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
