package com.dropfast.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.dropfast.android.audio.DropfastPlaybackService
import com.dropfast.android.model.BackdropMode
import com.dropfast.android.BuildConfig
import com.dropfast.android.data.ReleaseUpdate
import com.dropfast.android.model.AccentTheme
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.LyricStyle
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import dev.chrisbanes.haze.HazeState
import java.io.File

private val SLEEP_CHOICES = listOf(null to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m")
private val PROFILE_TABS = listOf("Audio", "Tema", "Sistem", "Akun", "Update")
private val INSTALLED_NOTES = listOf(
    "Rewarded Support Ad opsional di tab Akun: tonton 1 iklan singkat secara sukarela untuk mendukung Dropfast (memakai Google Test ID sampai Ad Unit ID asli dimasukkan)",
    "Fix stack reaksi di Dengar Bareng tetap aktif (1 reaksi aktif per member per ikon)",
    "Tanpa limit playlist sync/impor/ekspor tetap aktif"
)

@Composable
fun ProfileSettingsSheet(
    library: PersistedLibrary,
    sleepMinutesLeft: Int?,
    hazeState: HazeState,
    initialTab: Int = 0,
    backupStatus: String = "Ekspor atau pulihkan lagu favorit, riwayat, dan setelan suara dalam JSON.",
    onDismiss: () -> Unit,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenSleepClock: () -> Unit = {},
    onSetAccentTheme: (AccentTheme) -> Unit = {},
    onSetLyricStyle: (LyricStyle) -> Unit = {},
    onSetBlockAiMusic: (Boolean) -> Unit = {},
    onSetStopOnClose: (Boolean) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onExportM3u8: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onImportM3u: () -> Unit = {},
    onSyncPlaylistLink: (String) -> Unit = {},
    onSetEqPreset: (EqPreset) -> Unit,
    onSetCustomBand: (Int, Float) -> Unit = { _, _ -> },
    onSetLowShelf: (Float, Float) -> Unit = { _, _ -> },
    onSetHighShelf: (Float, Float) -> Unit = { _, _ -> },
    onResetEqFlat: () -> Unit = {},
    onSetPreampTrim: (Float) -> Unit = {},
    onSetStereoBalance: (Float) -> Unit = {},
    onSaveEqPreset: (String) -> Unit = {},
    onApplyEqPreset: (Int) -> Unit = {},
    onDeleteEqPreset: (Int) -> Unit = {},
    onSetBassBoost: (Boolean, Int) -> Unit,
    onSetSpatialAudio: (Boolean) -> Unit,
    onSetSoundBypass: (Boolean) -> Unit = {},
    onSetSoundStyle: (SoundStyle) -> Unit = {},
    onSetSoundSpeed: (Float) -> Unit = {},
    onSetSoundFilter: (Float) -> Unit = {},
    onSetSoundReverb: (Float) -> Unit = {},
    onSetSoundLofi: (Boolean) -> Unit = {},
    onSetSound8d: (Boolean) -> Unit = {},
    onSetNormalize: (Boolean) -> Unit,
    onSetPreferHighQuality: (Boolean) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onSetAutoRadio: (Boolean) -> Unit,
    onSetBackdropBlur: (Boolean) -> Unit,
    onSetBackdropAnimate: (Boolean) -> Unit,
    onSetRegion: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onClearSearchPlayed: () -> Unit = {},
    onClearStreamCache: () -> Unit,
    availableUpdate: ReleaseUpdate? = null,
    updateBusy: Boolean = false,
    updateChecking: Boolean = false,
    updateProgress: Float = 0f,
    updateSubtitle: String = "Versi terpasang v${BuildConfig.VERSION_NAME}",
    onCheckUpdates: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenReleases: () -> Unit = {},
    supportAdReady: Boolean = false,
    supportAdLoading: Boolean = false,
    supportAdStatus: String = "Tonton 1 iklan singkat secara sukarela untuk mendukung Dropfast",
    onWatchSupportAd: () -> Unit = {}
) {
    val signedIn = library.cookieHeader.isNotBlank()
    val displayName = library.accountName.ifBlank { if (signedIn) "Akun YouTube Music" else "Mode Guest" }
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    var category by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 4)) } // 0=Audio, 1=Tema, 2=Sistem, 3=Akun, 4=Update
    LaunchedEffect(initialTab) {
        if (initialTab in 0..4) category = initialTab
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
                .softGlass(shape = RoundedCornerShape(28.dp), tintColor = Color(0xBC15151C), sheenAlpha = 0.16f)
                .clickable(enabled = false) { }
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("PROFIL & SETELAN", style = MaterialTheme.typography.headlineSmall, color = DropfastColors.Text)
                DropfastCloseButton(onClick = onDismiss)
            }

            // Compact Profile Hero Banner
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0x20FFFFFF), Color(0x0EFFFFFF))))
                    .border(0.75.dp, Brush.verticalGradient(listOf(Color(0x42FFFFFF), Color(0x12FFFFFF))), RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF3E3E48), Color(0xFF23232A))))
                            .border(1.2.dp, Color(0x55FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (signedIn && library.accountPhoto.isNotBlank()) {
                            AsyncImage(
                                model = library.accountPhoto,
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Text(initial, style = MaterialTheme.typography.headlineSmall, color = DropfastColors.Text)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName.uppercase(), style = MaterialTheme.typography.headlineSmall, color = DropfastColors.Text)
                        Text(
                            text = if (signedIn) "Akun YouTube Music" else "Mode lokal tanpa login",
                            style = MaterialTheme.typography.bodySmall,
                            color = DropfastColors.Muted
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x28000000))
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatPill(library.allLiked.size.toString(), "Disukai")
                    Box(Modifier.width(1.dp).height(24.dp).background(Color(0x1EFFFFFF)))
                    StatPill(library.allSaved.size.toString(), "Koleksi")
                    Box(Modifier.width(1.dp).height(24.dp).background(Color(0x1EFFFFFF)))
                    StatPill(library.history.size.toString(), "Riwayat")
                }
            }

            Spacer(Modifier.height(12.dp))

            // Draggable zero-vibration Liquid Glass Category Switcher (Audio / Tema / Sistem / Akun)
            GlassSegmentedControl(
                items = PROFILE_TABS.map { it to null },
                selectedIndex = category,
                onSelect = { category = it },
                height = 44.dp,
                solidActivePill = false,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(8.dp))

            // Categorized content
            AnimatedContent(
                targetState = category,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(180)) + slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { dir * it / 8 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(170)) { -dir * it / 8 })
                },
                label = "prof-body",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { cat ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    flingBehavior = rememberDropfastFling(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (cat) {
                        0 -> {
                            item {
                                GlassGroup {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            IconBadge(Icons.Rounded.HighQuality)
                                            Column {
                                                Text("Kualitas Streaming", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                                Text(if (library.preferHighQuality) "Opus Tinggi (774 / 251)" else "AAC Hemat (141 / 140)", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                                            }
                                        }
                                        Row(modifier = Modifier.clip(CircleShape).background(Color(0x26FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            SegPill("Opus", library.preferHighQuality) { onSetPreferHighQuality(true) }
                                            SegPill("AAC", !library.preferHighQuality) { onSetPreferHighQuality(false) }
                                        }
                                    }
                                }
                            }
                            item {
                                MixEqStudio(
                                    library = library,
                                    onSetEqPreset = onSetEqPreset,
                                    onSetCustomBand = onSetCustomBand,
                                    onSetLowShelf = onSetLowShelf,
                                    onSetHighShelf = onSetHighShelf,
                                    onResetEqFlat = onResetEqFlat,
                                    onSetPreampTrim = onSetPreampTrim,
                                    onSetStereoBalance = onSetStereoBalance,
                                    onSaveEqPreset = onSaveEqPreset,
                                    onApplyEqPreset = onApplyEqPreset,
                                    onDeleteEqPreset = onDeleteEqPreset,
                                    onSetBassBoost = onSetBassBoost,
                                    onSetSpatialAudio = onSetSpatialAudio,
                                    onSetSoundBypass = onSetSoundBypass,
                                    onSetSoundStyle = onSetSoundStyle,
                                    onSetSoundSpeed = onSetSoundSpeed,
                                    onSetSoundFilter = onSetSoundFilter,
                                    onSetSoundReverb = onSetSoundReverb,
                                    onSetSoundLofi = onSetSoundLofi,
                                    onSetSound8d = onSetSound8d
                                )
                            }
                            item {
                                GlassGroup {
                                    SettingsSwitchRow(Icons.AutoMirrored.Rounded.VolumeUp, "Normalisasi Volume", "Menjaga level lagu tanpa memangkas punch", library.normalizeVolume, onSetNormalize)
                                    GroupDivider()
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            IconBadge(Icons.Rounded.Bedtime)
                                            Column {
                                                Text("Sleep Timer", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                                Text(if (sleepMinutesLeft != null) "Berhenti dalam $sleepMinutesLeft menit" else "Nonaktif", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SLEEP_CHOICES.forEach { (mins, label) ->
                                                val active = (mins == null && sleepMinutesLeft == null) || (mins != null && sleepMinutesLeft == mins)
                                                ChipChoice(label, active, Modifier.weight(1f)) { onSetSleepTimer(mins) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            item {
                                GlassGroup {
                                    SettingsActionRow(
                                        icon = Icons.Rounded.Wallpaper,
                                        title = "Backdrop & Wallpaper",
                                        subtitle = "${library.backdropMode.label} · ${backdropMotionLabel(library.backdropMode)}",
                                        trailing = {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                val img = File(library.backdropImagePath)
                                                if (library.backdropMode == BackdropMode.IMAGE && img.exists()) {
                                                    val pCtx = LocalContext.current
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(pCtx).data(img).memoryCacheKey("${img.absolutePath}:${img.lastModified()}").build(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(width = 30.dp, height = 42.dp).clip(RoundedCornerShape(6.dp)).border(0.7.dp, Color(0x40FFFFFF), RoundedCornerShape(6.dp))
                                                    )
                                                }
                                                Icon(Icons.Rounded.ChevronRight, null, tint = DropfastColors.Faint)
                                            }
                                        },
                                        onClick = onOpenWallpaper
                                    )
                                    GroupDivider()
                                    SettingsSwitchRow(Icons.Rounded.BlurOn, "Blur Backdrop", "Lembutkan wallpaper di belakang UI kaca", library.backdropBlur, onSetBackdropBlur)
                                    GroupDivider()
                                    SettingsSwitchRow(Icons.Rounded.MotionPhotosAuto, "Animasi Adaptif", "Gerakan otomatis sesuai jenis backdrop", library.backdropAnimate, onSetBackdropAnimate)
                                    GroupDivider()
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            IconBadge(Icons.Rounded.Public)
                                            Column {
                                                Text("Region Beranda", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                                Text("Katalog rekomendasi ID atau US", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                                            }
                                        }
                                        Row(modifier = Modifier.clip(CircleShape).background(Color(0x26FFFFFF)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            listOf("ID", "US").forEach { code -> SegPill(code, library.homeRegion == code) { onSetRegion(code) } }
                                        }
                                    }
                                    GroupDivider()
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Warna Aksen (${library.accentTheme.label})", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            AccentTheme.entries.forEach { t ->
                                                val active = library.accentTheme == t
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(t.colorHex))
                                                        .border(if (active) 2.5.dp else 0.8.dp, if (active) Color.White else Color(0x40FFFFFF), CircleShape)
                                                        .clickable { onSetAccentTheme(t) }
                                                )
                                            }
                                        }
                                    }
                                    GroupDivider()
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Gaya Lirik", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            LyricStyle.entries.forEach { st ->
                                                ChipChoice(st.label, library.lyricStyle == st, Modifier.weight(1f)) { onSetLyricStyle(st) }
                                            }
                                        }
                                    }
                                    GroupDivider()
                                    SettingsActionRow(
                                        icon = Icons.Rounded.Bedtime,
                                        title = "Jam Tidur (Sleep Clock)",
                                        subtitle = "Tampilkan jam kaca fullscreen saat mendengarkan lagu",
                                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = DropfastColors.Faint) },
                                        onClick = onOpenSleepClock
                                    )
                                }
                            }
                        }
                        2 -> {
                            item {
                                GlassGroup {
                                    SettingsSwitchRow(Icons.AutoMirrored.Rounded.QueueMusic, "Auto Radio Antrean", "Tambah lagu serupa otomatis saat antrean hampir habis", library.autoRadio, onSetAutoRadio)
                                    GroupDivider()
                                    SettingsSwitchRow(Icons.Rounded.DeleteOutline, "Blokir Lagu AI", "Saring lagu buatan AI dari Beranda & Radio otomatis", library.blockAiMusic, onSetBlockAiMusic)
                                    GroupDivider()
                                    SettingsSwitchRow(Icons.Rounded.Close, "Hentikan Saat Ditutup", "Berhenti otomatis saat aplikasi di-close dari Recent Apps", library.stopOnClose, onSetStopOnClose)
                                    GroupDivider()
                                    SettingsActionRow(
                                        icon = Icons.Rounded.History,
                                        title = "Hapus Riwayat Putar",
                                        subtitle = "${library.history.size} lagu tersimpan di perangkat",
                                        enabled = library.history.isNotEmpty(),
                                        trailing = { Text(if (library.history.isNotEmpty()) "Hapus" else "Kosong", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint) },
                                        onClick = onClearHistory
                                    )
                                    GroupDivider()
                                    SettingsActionRow(
                                        icon = Icons.Rounded.DeleteOutline,
                                        title = "Hapus Riwayat Pencarian",
                                        subtitle = "${library.searchHistory.size} kata kunci tersimpan",
                                        enabled = library.searchHistory.isNotEmpty(),
                                        trailing = { Text(if (library.searchHistory.isNotEmpty()) "Hapus" else "Kosong", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint) },
                                        onClick = onClearSearchHistory
                                    )
                                    GroupDivider()
                                    SettingsActionRow(
                                        icon = Icons.Rounded.History,
                                        title = "Hapus Lagu dari Cari",
                                        subtitle = "${library.searchPlayedHistory.size} lagu baru diputar dari pencarian",
                                        enabled = library.searchPlayedHistory.isNotEmpty(),
                                        trailing = { Text(if (library.searchPlayedHistory.isNotEmpty()) "Hapus" else "Kosong", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint) },
                                        onClick = onClearSearchPlayed
                                    )
                                    GroupDivider()
                                    SettingsActionRow(
                                        icon = Icons.Rounded.Cached,
                                        title = "Bersihkan Cache Stream",
                                        subtitle = "Paksa muat ulang URL audio terbaru",
                                        trailing = { Text("Bersihkan", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted) },
                                        onClick = onClearStreamCache
                                    )
                                    GroupDivider()
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        var linkDraft by rememberSaveable { mutableStateOf("") }
                                        Text("Backup, Ekspor & Sinkron Link", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            GlassInput(
                                                value = linkDraft,
                                                onValueChange = { linkDraft = it },
                                                placeholder = "Tempel link Spotify / YT / Deezer / Apple / .m3u8",
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .height(40.dp)
                                                    .clip(CircleShape)
                                                    .background(DropfastColors.Accent)
                                                    .clickable(enabled = linkDraft.trim().isNotEmpty()) { onSyncPlaylistLink(linkDraft.trim()) }
                                                    .padding(horizontal = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("Sinkron", style = MaterialTheme.typography.labelSmall, color = DropfastColors.OnAccent, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ChipChoice("Ekspor M3U8", true, Modifier.weight(1f), onExportM3u8)
                                            ChipChoice("Ekspor CSV", false, Modifier.weight(1f), onExportCsv)
                                            ChipChoice("Impor M3U/CSV", false, Modifier.weight(1f), onImportM3u)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ChipChoice("Backup JSON", false, Modifier.weight(1f), onExportBackup)
                                            ChipChoice("Restore JSON", false, Modifier.weight(1f), onImportBackup)
                                        }
                                        Text(backupStatus, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Dropfast Android v${BuildConfig.VERSION_NAME} · Media3 + 7-Band Biquad DSP",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DropfastColors.Faint,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                            }
                        }
                        3 -> {
                            item {
                                GlassGroup {
                                    if (signedIn) {
                                        SettingsActionRow(
                                            icon = Icons.Rounded.SwapHoriz,
                                            title = "Ganti Akun Google",
                                            subtitle = "Masuk dengan akun YouTube Music lain",
                                            onClick = onOpenLogin
                                        )
                                        GroupDivider()
                                        // Monochrome text — clean obsidian aesthetic (no loud yellow!)
                                        SettingsActionRow(
                                            icon = Icons.AutoMirrored.Rounded.Logout,
                                            title = "Keluar dari Akun",
                                            titleColor = DropfastColors.Text,
                                            subtitle = "Kembali ke Mode Guest lokal",
                                            trailing = { Text("Keluar", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted) },
                                            onClick = onLogout
                                        )
                                    } else {
                                        SettingsActionRow(
                                            icon = Icons.Rounded.SwapHoriz,
                                            title = "Login YouTube Music",
                                            subtitle = "Hubungkan playlist, koleksi, dan lagu disukai",
                                            trailing = { Text("Masuk", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Text) },
                                            onClick = onOpenLogin
                                        )
                                    }
                                }
                            }
                            item {
                                GlassGroup {
                                    SettingsActionRow(
                                        icon = Icons.Rounded.VolunteerActivism,
                                        title = if (library.supportAdsWatched > 0) "Dukung Dropfast (${library.supportAdsWatched}×)" else "Dukung Dropfast",
                                        subtitle = supportAdStatus,
                                        trailing = {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (supportAdReady) DropfastColors.Accent else Color(0x1EFFFFFF))
                                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = when {
                                                        supportAdLoading -> "Memuat"
                                                        supportAdReady -> "Tonton"
                                                        else -> "Muat"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (supportAdReady) DropfastColors.OnAccent else DropfastColors.Text,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        },
                                        onClick = onWatchSupportAd
                                    )
                                }
                            }
                        }
                        else -> {
                            item {
                                val remote = availableUpdate
                                val badgeLabel = when {
                                    updateBusy -> "Mengunduh ${(updateProgress * 100).toInt()}%"
                                    remote != null -> "Tersedia v${remote.version}"
                                    updateChecking -> "Memeriksa"
                                    else -> "v${BuildConfig.VERSION_NAME}"
                                }
                                GlassGroup {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconBadge(Icons.Rounded.SystemUpdate)
                                                Column {
                                                    Text(
                                                        text = if (remote != null) "Update v${remote.version} siap" else "Dropfast Android",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = DropfastColors.Text
                                                    )
                                                    Text(
                                                        text = "Versi terpasang v${BuildConfig.VERSION_NAME}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = DropfastColors.Faint
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (remote != null) DropfastColors.Accent else Color(0x1EFFFFFF))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (remote != null) DropfastColors.OnAccent else DropfastColors.Text
                                                )
                                            }
                                        }
                                        Text(
                                            text = updateSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DropfastColors.Muted
                                        )
                                        if (updateBusy) {
                                            LinearProgressIndicator(
                                                progress = { updateProgress.coerceIn(0.02f, 1f) },
                                                color = DropfastColors.Accent,
                                                trackColor = Color(0x28FFFFFF),
                                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .glassButtonPill(active = true, shape = CircleShape)
                                                    .clickable(enabled = !updateBusy && !updateChecking) {
                                                        if (remote != null) onInstallUpdate() else onCheckUpdates()
                                                    }
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = when {
                                                        updateBusy -> "Mengunduh..."
                                                        remote != null -> "Pasang v${remote.version}"
                                                        updateChecking -> "Memeriksa..."
                                                        else -> "Cek Update"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .glassButtonPill(active = false, shape = CircleShape)
                                                    .clickable(onClick = onOpenReleases)
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "GitHub Releases", tint = DropfastColors.Text, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        Text(
                                            text = "APK diverifikasi SHA-256 sebelum dipasang.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DropfastColors.Faint
                                        )
                                    }
                                }
                            }
                            item {
                                val remote = availableUpdate
                                val lines = if (remote != null && remote.notes.isNotBlank()) {
                                    remote.notes.lineSequence()
                                        .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("#").trim() }
                                        .filter { it.isNotBlank() && !it.startsWith("**") }
                                        .take(12)
                                        .toList()
                                        .ifEmpty { listOf(remote.notes.take(400)) }
                                } else {
                                    INSTALLED_NOTES
                                }
                                GlassGroup {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (remote != null) "CATATAN RILIS v${remote.version}" else "RINGKASAN v${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DropfastColors.Faint
                                        )
                                        lines.forEach { line ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = DropfastColors.Muted,
                                                    modifier = Modifier.padding(top = 2.dp).size(15.dp)
                                                )
                                                Text(
                                                    text = line,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = DropfastColors.Text
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .glassButtonPill(active = active, shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) Color.White else DropfastColors.Muted)
    }
}

@Composable
private fun ChipChoice(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fg by animateColorAsState(if (active) Color.White else Color(0xC8CFCFD6), tween(150), label = "chip-fg")
    Box(
        modifier = modifier
            .glassButtonPill(active = active, shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
    }
}

@Composable
private fun StatPill(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = DropfastColors.Text)
        Text(label, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
    }
}

@Composable
private fun GlassGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x16FFFFFF))
            .border(0.7.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
    ) { content() }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 58.dp, end = 14.dp), thickness = 0.6.dp, color = Color(0x18FFFFFF))
}

@Composable
private fun IconBadge(icon: ImageVector) {
    Box(
        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x1EFFFFFF)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = DropfastColors.Text, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    titleColor: Color = DropfastColors.Text,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null, tint = DropfastColors.Faint) },
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = if (enabled) titleColor else DropfastColors.Faint)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
        }
        trailing()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
        }
        DropfastSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
