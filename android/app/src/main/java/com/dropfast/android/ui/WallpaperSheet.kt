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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dropfast.android.data.InnerTubeClient
import com.dropfast.android.model.BackdropMode
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.WALLPAPER_GENRES
import com.dropfast.android.model.WallpaperHit
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun WallpaperSheet(
    api: InnerTubeClient,
    library: PersistedLibrary,
    activeArtworkUrl: String,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onSelectMode: (BackdropMode) -> Unit,
    onSetDim: (Float) -> Unit,
    onSetBlur: (Boolean) -> Unit,
    onSetAnimate: (Boolean) -> Unit,
    onPickGallery: () -> Unit,
    onAppliedWallpaper: (File, String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val portrait = !landscape

    var selectedGenre by remember { mutableStateOf(WALLPAPER_GENRES.first()) }
    var searchText by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<WallpaperHit>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var applyingId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun loadWallpapers(query: String, cats: String) {
        scope.launch {
            loading = true
            error = null
            api.searchWallpapers(query, cats, portrait = portrait)
                .onSuccess { hits = it }
                .onFailure { error = "Gagal memuat Wallhaven: ${it.message}" }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadWallpapers(selectedGenre.query, selectedGenre.categories)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC2050508))
            .clickable(onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .softGlass(shape = RoundedCornerShape(28.dp), tintColor = Color(0xF215151A), sheenAlpha = 0.12f)
                .clickable(enabled = false) { }
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("BACKDROP & WALLPAPER", style = MaterialTheme.typography.headlineSmall, color = DropfastColors.Text)
                DropfastCloseButton(onClick = onDismiss)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(if (landscape) 4 else 3),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                flingBehavior = rememberDropfastFling(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Live miniature backdrop preview card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(
                                    0.9.dp,
                                    Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x1EFFFFFF))),
                                    RoundedCornerShape(20.dp)
                                )
                        ) {
                            LiquidBackdrop(
                                mode = library.backdropMode,
                                artworkUrl = activeArtworkUrl,
                                customImagePath = library.backdropImagePath,
                                dim = library.backdropDim,
                                blurWallpaper = library.backdropBlur,
                                animate = false,
                                isPlaying = false
                            )
                            // Floating sample glass pill inside preview
                            Row(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(CircleShape)
                                    .background(Color(0x36FFFFFF))
                                    .border(0.8.dp, Color(0x55FFFFFF), CircleShape)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (library.backdropMode == BackdropMode.IMAGE && library.activeWallpaperLabel.isNotBlank())
                                        library.activeWallpaperLabel
                                    else library.backdropMode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = if (library.backdropAnimate) "· ${backdropMotionLabel(library.backdropMode)}" else "· Statis",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xDDFFFFFF)
                                )
                            }
                        }

                        // Visual preset swatch cards
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BackdropMode.entries.filter { it != BackdropMode.IMAGE }) { mode ->
                                val active = library.backdropMode == mode
                                SwatchCard(
                                    mode = mode,
                                    artworkUrl = activeArtworkUrl,
                                    active = active,
                                    onClick = { onSelectMode(mode) }
                                )
                            }
                        }

                        // Controls card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0x16FFFFFF))
                                .border(0.7.dp, Color(0x24FFFFFF), RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressScale(0.96f)
                                        .glassButtonPill(active = true, shape = CircleShape)
                                        .clickable(onClick = onPickGallery)
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Dari Galeri", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                }
                                if (library.backdropMode == BackdropMode.IMAGE) {
                                    Row(
                                        modifier = Modifier
                                            .pressScale(0.96f)
                                            .clip(CircleShape)
                                            .background(Color(0x22FFFFFF))
                                            .clickable { onSelectMode(BackdropMode.ARTWORK) }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = DropfastColors.Text, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = DropfastColors.Text)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Gelap", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted, modifier = Modifier.width(38.dp))
                                DropfastSlider(
                                    value = library.backdropDim,
                                    onValueChange = onSetDim,
                                    valueRange = 0.08f..0.80f,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${(library.backdropDim * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Text, modifier = Modifier.width(34.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Blur", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Muted)
                                    DropfastSwitch(checked = library.backdropBlur, onCheckedChange = onSetBlur)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Animasi", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Muted)
                                    DropfastSwitch(checked = library.backdropAnimate, onCheckedChange = onSetAnimate)
                                }
                            }
                        }

                        // Wallhaven online gallery header & search
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("GALERI HD ONLINE (WALLHAVEN)", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                            Text(
                                text = if (portrait) "Otomatis rasio layar HP (portrait)" else "Otomatis rasio layar lebar (landscape)",
                                style = MaterialTheme.typography.bodySmall,
                                color = DropfastColors.Muted
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x1EFFFFFF))
                                .border(0.8.dp, Color(0x28FFFFFF), CircleShape)
                                .padding(start = 14.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = DropfastColors.Muted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchText.isEmpty()) {
                                    Text("Cari tema wallpaper...", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Faint)
                                }
                                BasicTextField(
                                    value = searchText,
                                    onValueChange = { searchText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = DropfastColors.Text),
                                    cursorBrush = SolidColor(DropfastColors.Accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { loadWallpapers(searchText, selectedGenre.categories) }),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchText.isNotBlank()) {
                                IconButton(onClick = {
                                    searchText = ""
                                    loadWallpapers(selectedGenre.query, selectedGenre.categories)
                                }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Bersihkan", tint = DropfastColors.Muted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(WALLPAPER_GENRES) { genre ->
                                val active = selectedGenre.label == genre.label && searchText.isBlank()
                                Box(
                                    modifier = Modifier
                                        .pressScale(0.94f)
                                        .glassButtonPill(active = active, shape = CircleShape)
                                        .clickable {
                                            selectedGenre = genre
                                            searchText = ""
                                            loadWallpapers(genre.query, genre.categories)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        genre.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) Color.White else DropfastColors.Muted
                                    )
                                }
                            }
                        }
                    }
                }

                if (loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DropfastColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                        }
                    }
                } else if (error != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(error!!, style = MaterialTheme.typography.bodySmall, color = DropfastColors.WarnAmber, modifier = Modifier.padding(8.dp))
                    }
                } else if (hits.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Tidak ada wallpaper ditemukan.", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, modifier = Modifier.padding(8.dp))
                    }
                } else {
                    items(hits, key = { it.id }) { hit ->
                        val isApplying = applyingId == hit.id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(if (portrait) 10f / 16f else 16f / 10f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(0.9.dp, Color(0x32FFFFFF), RoundedCornerShape(14.dp))
                                .clickable(enabled = applyingId == null) {
                                    scope.launch {
                                        applyingId = hit.id
                                        error = null
                                        val ext = if (hit.fullUrl.lowercase().endsWith(".png")) "png" else "jpg"
                                        // Unique timestamped path guarantees Coil never serves a stale cached wallpaper bitmap.
                                        val dest = File(ctx.filesDir, "backdrop-active-${System.currentTimeMillis()}.$ext")
                                        val res = api.downloadWallpaper(hit.fullUrl, dest)
                                            .recoverCatching {
                                                // Fallback to crisp original-aspect thumb if full 6K file times out or exceeds 20 MB.
                                                api.downloadWallpaper(hit.thumbUrl, dest).getOrThrow()
                                            }
                                        res.onSuccess { applied ->
                                            ctx.filesDir.listFiles()?.forEach { old ->
                                                if (old.name.startsWith("backdrop-") && old.name != applied.name) {
                                                    runCatching { old.delete() }
                                                }
                                            }
                                            onAppliedWallpaper(applied, "Wallhaven · ${hit.resolution}")
                                        }.onFailure {
                                            error = "Gagal menerapkan wallpaper: ${it.message ?: "koneksi bermasalah"}"
                                        }
                                        applyingId = null
                                    }
                                }
                        ) {
                            val thumbRequest = remember(hit.thumbUrl, portrait) {
                                ImageRequest.Builder(ctx)
                                    .data(hit.thumbUrl)
                                    .size(if (portrait) 640 else 960, if (portrait) 1024 else 600)
                                    .crossfade(true)
                                    .build()
                            }
                            AsyncImage(
                                model = thumbRequest,
                                contentDescription = hit.id,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB8000000))))
                            )
                            if (hit.resolution.isNotBlank()) {
                                Text(
                                    text = hit.resolution,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            if (isApplying) {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = DropfastColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (error != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .glassButtonPill(active = true, shape = RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SwatchCard(
    mode: BackdropMode,
    artworkUrl: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val brush = when (mode) {
        BackdropMode.AURORA -> Brush.linearGradient(listOf(Color(0xFF1F9A8E), Color(0xFF184C66), Color(0xFFD08344)))
        BackdropMode.OCEAN -> Brush.linearGradient(listOf(Color(0xFF1C5FA8), Color(0xFF1898B8), Color(0xFF0C2240)))
        BackdropMode.ROSE -> Brush.linearGradient(listOf(Color(0xFFC24A7A), Color(0xFF5A2C60), Color(0xFFD88450)))
        BackdropMode.GRAPHITE -> Brush.linearGradient(listOf(Color(0xFF3E3E44), Color(0xFF1E1E22), Color(0xFF121214)))
        else -> Brush.linearGradient(listOf(Color(0xFF34343C), Color(0xFF18181C)))
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.width(74.dp).pressScale(0.94f).clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(brush)
                .border(
                    width = if (active) 2.dp else 0.8.dp,
                    color = if (active) Color.White else Color(0x32FFFFFF),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (mode == BackdropMode.ARTWORK && artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(Modifier.fillMaxSize().background(Color(0x44000000)))
            }
            if (active) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF111112), modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(
            text = mode.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) Color.White else DropfastColors.Muted,
            maxLines = 1
        )
    }
}
