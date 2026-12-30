package com.dropfast.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.audio.MixUiState
import com.dropfast.android.data.detectTrackVibe
import com.dropfast.android.data.planSmartMix
import com.dropfast.android.data.recommendMixTargets
import com.dropfast.android.data.suggestMashupSettings
import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.EQ_BAND_LABELS
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.MashupBlendMode
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SavedMashup
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import kotlinx.coroutines.delay
import kotlin.math.pow

fun filterHzReadout(open: Float): String {
    val hz = 900.0 * (20_000.0 / 900.0).pow(open.coerceIn(0f, 1f).toDouble())
    return if (hz >= 1000.0) "${"%.1f".format(hz / 1000.0)}k" else "${hz.toInt()}Hz"
}

@Composable
private fun StudioPad(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) DropfastColors.Accent.copy(alpha = 0.22f) else Color(0x16FFFFFF))
            .border(0.8.dp, if (active) DropfastColors.Accent else Color(0x2AFFFFFF), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (active) DropfastColors.Accent else Color(0x36FFFFFF))
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) Color.White else DropfastColors.Muted,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioEqCurve(gains: List<Float>, modifier: Modifier = Modifier) {
    val accent = DropfastColors.Accent
    Canvas(modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f
        drawLine(Color(0x24FFFFFF), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
        if (gains.size < 2) return@Canvas
        val pts = gains.mapIndexed { idx, db ->
            val x = w * idx / (gains.size - 1).toFloat()
            val y = midY - (db / 9f).coerceIn(-1f, 1f) * (h * 0.44f)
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
            brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.24f), Color.Transparent))
        )
        drawPath(linePath, color = accent, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
        pts.forEach { p ->
            drawCircle(color = accent, radius = 3.6.dp.toPx(), center = p)
            drawCircle(color = Color(0xFF101118), radius = 1.5.dp.toPx(), center = p)
        }
    }
}

@Composable
private fun StudioEqFader(
    label: String,
    valueDb: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latest by rememberUpdatedState(valueDb)
    val latestCb by rememberUpdatedState(onChange)
    val norm = ((valueDb + 9f) / 18f).coerceIn(0f, 1f)
    val accent = DropfastColors.Accent

    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            if (valueDb > 0.1f) "+${valueDb.toInt()}" else "${valueDb.toInt()}",
            fontSize = 9.5.sp,
            color = if (kotlin.math.abs(valueDb) > 0.2f) accent else DropfastColors.Faint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(104.dp)
                .pointerInput(label) {
                    detectVerticalDragGestures { change, drag ->
                        change.consume()
                        val next = (latest + (-drag / size.height.toFloat()) * 18f).coerceIn(-9f, 9f)
                        latestCb(next)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.width(24.dp).height(96.dp)) {
                val cx = size.width * 0.5f
                val top = 8f
                val bottom = size.height - 8f
                val mid = (top + bottom) * 0.5f
                val y = bottom - (bottom - top) * norm
                drawLine(Color(0x28FFFFFF), Offset(cx, top), Offset(cx, bottom), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accent, Offset(cx, mid), Offset(cx, y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(cx, y))
                drawCircle(accent, radius = 3.dp.toPx(), center = Offset(cx, y))
            }
        }
        Text(label, fontSize = 9.5.sp, color = DropfastColors.Faint, maxLines = 1)
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Text)
            Text(readout, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Accent, fontWeight = FontWeight.SemiBold)
        }
        DropfastSlider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun MixEqStudio(
    library: PersistedLibrary,
    currentTrack: TrackItem?,
    mixState: MixUiState,
    mixCandidates: List<TrackItem>,
    onSearchTracks: suspend (String) -> List<TrackItem> = { emptyList() },
    onStartMix: (TrackItem) -> Unit,
    onCancelMix: () -> Unit,
    onMixBlendChange: (Float) -> Unit,
    onStageMixTarget: (TrackItem?) -> Unit = {},
    onSetAutoMixEnabled: (Boolean) -> Unit = {},
    onSetAutoMixSmart: (Boolean) -> Unit = {},
    onSetDefaultMixTiming: (Int, Int) -> Unit = { _, _ -> },
    onSaveCustomMixRule: (String, CustomMixRule) -> Unit = { _, _ -> },
    onRemoveCustomMixRule: (String) -> Unit = {},
    onStartMashup: (SavedMashup) -> Unit = {},
    onUpdateMashup: (Float, Float, Float, MashupBlendMode) -> Unit = { _, _, _, _ -> },
    onStopMashup: () -> Unit = {},
    onSaveMashup: (SavedMashup) -> Unit = {},
    onRemoveMashup: (String) -> Unit = {},
    onSetTransitionMode: (TransitionMode) -> Unit,
    onSetAutomixSecs: (Int) -> Unit,
    onSetEqPreset: (EqPreset) -> Unit,
    onSetCustomBand: (Int, Float) -> Unit,
    onSetBassBoost: (Boolean, Int) -> Unit,
    onSetSpatialAudio: (Boolean) -> Unit,
    onSetSoundBypass: (Boolean) -> Unit,
    onSetSoundStyle: (SoundStyle) -> Unit,
    onSetSoundSpeed: (Float) -> Unit,
    onSetSoundFilter: (Float) -> Unit,
    onSetSoundReverb: (Float) -> Unit,
    onSetSoundLofi: (Boolean) -> Unit,
    onSetSound8d: (Boolean) -> Unit
) {
    val recommended = remember(currentTrack?.videoId, mixCandidates) {
        recommendMixTargets(currentTrack, mixCandidates, maxCount = 16)
    }
    val curRule = currentTrack?.videoId?.let { library.customMixRules[it] }
    val selectedB = mixState.target
        ?: mixState.stagedTarget
        ?: curRule?.targetTrack
        ?: recommended.firstOrNull()?.first

    var showPicker by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchLoading by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
    var draftSavedMsg by remember(currentTrack?.videoId) { mutableStateOf<String?>(null) }
    var mixTab by remember { mutableStateOf(0) } // 0 = Gabung 2 Lagu (Mashup), 1 = Transisi Auto
    var mashBalance by remember(mixState.mashupActive, mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.balance ?: 0.5f) }
    var mashOffsetA by remember(currentTrack?.videoId, mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.offsetASecs ?: 0) }
    var mashOffsetB by remember(selectedB?.videoId, mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.offsetBSecs ?: 0) }
    var mashSpeedA by remember(mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.speedA ?: 1.0f) }
    var mashSpeedB by remember(mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.speedB ?: 1.0f) }
    var mashMode by remember(mixState.activeMashup?.id) { mutableStateOf(mixState.activeMashup?.blendMode ?: MashupBlendMode.A_VOCAL_B_BASS) }

    LaunchedEffect(searchQuery, showPicker) {
        val q = searchQuery.trim()
        if (!showPicker || q.length < 2) {
            searchResults = emptyList()
            searchLoading = false
            return@LaunchedEffect
        }
        searchLoading = true
        delay(320)
        val hits = runCatching { onSearchTracks(q) }.getOrDefault(emptyList())
        searchResults = hits.filter { it.isSong && it.videoId != currentTrack?.videoId }.distinctBy { it.videoId }.take(18)
        searchLoading = false
    }

    LaunchedEffect(draftSavedMsg) {
        if (draftSavedMsg != null) {
            delay(2000)
            draftSavedMsg = null
        }
    }

    val activePlan = remember(currentTrack, selectedB, library, mixState.plan) {
        when {
            mixState.active && mixState.plan != null -> mixState.plan
            currentTrack != null && selectedB != null -> planSmartMix(currentTrack, selectedB, library)
            else -> null
        }
    }

    val displayedCueIn = curRule?.cueInSecs ?: library.mixCueInSecs
    val displayedOutro = curRule?.outroOffsetSecs ?: library.mixOutroOffsetSecs
    val displayedDuration = activePlan?.durationSecs ?: library.automixSecs

    val activeBands = library.resolvedBands7()
    val bassOverlay = floatArrayOf(2.6f, 1.4f, -0.8f, 0f, 0f, 0f, 0f)
    val bassScale = if (library.bassBoost) (library.bassStrength / 650f).coerceIn(0f, 1.4f) else 0f
    val effectiveBands = List(7) { i -> (activeBands.getOrElse(i) { 0f } + bassOverlay[i] * bassScale).coerceIn(-9f, 9f) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softGlass(RoundedCornerShape(20.dp), tintColor = Color(0x5A161720), sheenAlpha = 0.14f)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        if (mixTab == 0) "Gabung 2 Lagu (Mashup)" else "Auto-Mix Pintar",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (mixTab == 0) {
                            if (mixState.mashupActive) "A & B berbunyi barengan (${mashMode.label})" else "Putar Lagu A + Lagu B tumpang tindih jadi 1"
                        } else {
                            activePlan?.reason ?: if (library.autoMixEnabled) "Pilih lagu untuk transisi otomatis" else "Auto-Mix nonaktif"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mixState.mashupActive || activePlan?.isCustom == true) Color(0xFF7BC4FF) else DropfastColors.Faint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (mixTab == 1) {
                    DropfastSwitch(checked = library.autoMixEnabled, onCheckedChange = onSetAutoMixEnabled)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Gabung 2 Lagu", "Transisi Auto").forEachIndexed { idx, lbl ->
                    val active = mixTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                            .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                            .clickable { mixTab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x18FFFFFF))
                        .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val vA = currentTrack?.let { detectTrackVibe(it).label } ?: "-"
                    Text("LAGU A · $vA", fontSize = 9.sp, color = DropfastColors.Accent, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(currentTrack?.title ?: "Belum ada", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(currentTrack?.displayArtist ?: "-", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selectedB != null) Color(0x205BA8F7) else Color(0x14FFFFFF))
                        .border(0.7.dp, if (selectedB != null) Color(0x555BA8F7) else Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .clickable(enabled = !mixState.active) { showPicker = !showPicker }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val tagB = when {
                        mixState.stagedTarget != null -> "TERPILIH"
                        curRule?.targetTrack != null -> "KUSTOM"
                        else -> "KETUK CARI"
                    }
                    Text("LAGU B · $tagB", fontSize = 9.sp, color = Color(0xFF7BC4FF), fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(selectedB?.title ?: "Cari lagu apa saja...", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(selectedB?.displayArtist ?: "Dari YouTube / antrean", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (showPicker) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x92101118))
                        .border(0.7.dp, Color(0x2AFFFFFF), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Pilih lagu B apa saja", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (mixState.stagedTarget != null) {
                                Text(
                                    "Ikuti antrean",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DropfastColors.Accent,
                                    modifier = Modifier.clickable {
                                        onStageMixTarget(null)
                                        showPicker = false
                                    }
                                )
                            }
                            Icon(Icons.Rounded.Close, "Tutup", tint = DropfastColors.Muted, modifier = Modifier.size(18.dp).clickable { showPicker = false })
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1CFFFFFF))
                            .border(0.7.dp, Color(0x30FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = DropfastColors.Muted, modifier = Modifier.size(16.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text("Cari lagu YouTube / remix / artis...", fontSize = 12.sp, color = DropfastColors.Faint)
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                                cursorBrush = SolidColor(DropfastColors.Accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.6.dp, color = DropfastColors.Accent)
                        } else if (searchQuery.isNotEmpty()) {
                            Icon(Icons.Rounded.Close, "Hapus", tint = DropfastColors.Faint, modifier = Modifier.size(15.dp).clickable { searchQuery = "" })
                        }
                    }

                    val showingSearch = searchQuery.trim().length >= 2
                    val rows = if (showingSearch) {
                        searchResults.map { it to detectTrackVibe(it).label }
                    } else {
                        recommended
                    }
                    if (rows.isEmpty()) {
                        Text(
                            if (showingSearch && !searchLoading) "Tidak ada lagu ditemukan." else "Ketik judul lagu untuk memilih bebas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DropfastColors.Faint,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            rows.take(10).forEach { (cand, tag) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selectedB?.videoId == cand.videoId) Color(0x28FFFFFF) else Color.Transparent)
                                        .clickable {
                                            onStageMixTarget(cand)
                                            showPicker = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ArtworkImage(url = cand.thumb, size = 30.dp, cornerRadius = 6.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cand.title, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(cand.displayArtist, fontSize = 10.sp, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0x1EFFFFFF))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(tag, fontSize = 9.sp, color = DropfastColors.Muted, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (mixTab == 0) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MashupBlendMode.entries.forEach { m ->
                        val active = mashMode == m
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                                .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                                .clickable {
                                    mashMode = m
                                    if (mixState.mashupActive) onUpdateMashup(mashBalance, mashSpeedA, mashSpeedB, m)
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(m.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        }
                    }
                }

                LabeledSliderRow(
                    label = "Balance Lagu A ↔ B",
                    readout = "${((1f - mashBalance) * 100).toInt()}% A · ${(mashBalance * 100).toInt()}% B",
                    value = mashBalance,
                    range = 0f..1f,
                    onChange = { v ->
                        mashBalance = v
                        if (mixState.mashupActive) onUpdateMashup(v, mashSpeedA, mashSpeedB, mashMode)
                    }
                )
                LabeledSliderRow(
                    label = "Mulai Lagu A (Best Part)",
                    readout = if (mashOffsetA == 0) "Awal (0s)" else "${mashOffsetA / 60}:${"%02d".format(mashOffsetA % 60)}",
                    value = mashOffsetA.toFloat(),
                    range = 0f..180f,
                    onChange = { mashOffsetA = it.toInt().coerceIn(0, 180) }
                )
                LabeledSliderRow(
                    label = "Mulai Lagu B (Best Part)",
                    readout = if (mashOffsetB == 0) "Awal (0s)" else "${mashOffsetB / 60}:${"%02d".format(mashOffsetB % 60)}",
                    value = mashOffsetB.toFloat(),
                    range = 0f..180f,
                    onChange = { mashOffsetB = it.toInt().coerceIn(0, 180) }
                )
                LabeledSliderRow(
                    label = "Tempo Lagu A",
                    readout = "${"%.2f".format(mashSpeedA)}x",
                    value = mashSpeedA,
                    range = 0.80f..1.25f,
                    onChange = { v ->
                        mashSpeedA = v
                        if (mixState.mashupActive) onUpdateMashup(mashBalance, v, mashSpeedB, mashMode)
                    }
                )
                LabeledSliderRow(
                    label = "Tempo Lagu B",
                    readout = "${"%.2f".format(mashSpeedB)}x",
                    value = mashSpeedB,
                    range = 0.80f..1.25f,
                    onChange = { v ->
                        mashSpeedB = v
                        if (mixState.mashupActive) onUpdateMashup(mashBalance, mashSpeedA, v, mashMode)
                    }
                )

                mixState.error?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = DropfastColors.WarnAmber)
                }
                draftSavedMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = Color(0xFF7BC4FF))
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(if (mixState.mashupActive) Color(0xCCF07B7B) else DropfastColors.Accent)
                            .clickable(enabled = mixState.mashupActive || (!mixState.preparing && currentTrack != null && selectedB != null)) {
                                if (mixState.mashupActive) {
                                    onStopMashup()
                                } else if (currentTrack != null && selectedB != null) {
                                    val tA = currentTrack.title.substringBefore(" (").take(18).trim()
                                    val tB = selectedB.title.substringBefore(" (").take(18).trim()
                                    onStartMashup(
                                        SavedMashup(
                                            id = "${currentTrack.videoId}__${selectedB.videoId}",
                                            title = "$tA × $tB",
                                            trackA = currentTrack,
                                            trackB = selectedB,
                                            offsetASecs = mashOffsetA,
                                            offsetBSecs = mashOffsetB,
                                            speedA = mashSpeedA,
                                            speedB = mashSpeedB,
                                            balance = mashBalance,
                                            blendMode = mashMode
                                        )
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val lbl = when {
                            mixState.preparing -> "Menyiapkan A × B..."
                            mixState.mashupActive -> "Hentikan Gabungan"
                            selectedB == null -> "Pilih lagu B dulu"
                            else -> "Putar Gabungan A × B"
                        }
                        Text(lbl, style = MaterialTheme.typography.labelMedium, color = if (mixState.mashupActive) Color.White else DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    if (currentTrack != null && selectedB != null) {
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color(0x1CFFFFFF))
                                .border(0.8.dp, Color(0x30FFFFFF), CircleShape)
                                .clickable {
                                    val s = suggestMashupSettings(currentTrack, selectedB)
                                    mashMode = s.blendMode
                                    mashOffsetA = s.offsetASecs
                                    mashOffsetB = s.offsetBSecs
                                    mashSpeedA = s.speedA
                                    mashSpeedB = s.speedB
                                    mashBalance = s.balance
                                    if (mixState.mashupActive) onUpdateMashup(s.balance, s.speedA, s.speedB, s.blendMode)
                                    draftSavedMsg = "Diselaraskan: ${s.blendMode.label}"
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Auto", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color(0x225BA8F7))
                                .border(0.8.dp, Color(0x555BA8F7), CircleShape)
                                .clickable {
                                    val tA = currentTrack.title.substringBefore(" (").take(18).trim()
                                    val tB = selectedB.title.substringBefore(" (").take(18).trim()
                                    val mash = SavedMashup(
                                        id = "${currentTrack.videoId}__${selectedB.videoId}",
                                        title = "$tA × $tB",
                                        trackA = currentTrack,
                                        trackB = selectedB,
                                        offsetASecs = mashOffsetA,
                                        offsetBSecs = mashOffsetB,
                                        speedA = mashSpeedA,
                                        speedB = mashSpeedB,
                                        balance = mashBalance,
                                        blendMode = mashMode
                                    )
                                    onSaveMashup(mash)
                                    draftSavedMsg = "Disimpan: ${mash.title}"
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Simpan", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (library.savedMashups.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Gabungan tersimpan (${library.savedMashups.size})", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            library.savedMashups.forEach { m ->
                                val isActive = mixState.mashupActive && mixState.activeMashup?.id == m.id
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isActive) Color(0x365BA8F7) else Color(0x18FFFFFF))
                                        .border(0.7.dp, if (isActive) Color(0x885BA8F7) else Color(0x28FFFFFF), CircleShape)
                                        .clickable { onStartMashup(m) }
                                        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(m.title, fontSize = 10.sp, color = Color.White, maxLines = 1)
                                    Icon(
                                        Icons.Rounded.Close,
                                        "Hapus gabungan",
                                        tint = DropfastColors.Muted,
                                        modifier = Modifier.size(14.dp).clickable { onRemoveMashup(m.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val smartActive = library.autoMixSmart && curRule == null
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (smartActive) DropfastColors.Accent else Color(0x18FFFFFF))
                        .border(0.7.dp, if (smartActive) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                        .clickable {
                            onSetAutoMixSmart(true)
                            if (currentTrack != null && curRule != null && !curRule.autoMode) {
                                onSaveCustomMixRule(currentTrack.videoId, curRule.copy(autoMode = true))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Otomatis", style = MaterialTheme.typography.labelSmall, color = if (smartActive) DropfastColors.OnAccent else Color.White, fontWeight = if (smartActive) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
                TransitionMode.entries.forEach { m ->
                    val active = (!library.autoMixSmart || (curRule != null && !curRule.autoMode)) &&
                        ((curRule?.takeIf { !it.autoMode }?.mode) ?: library.transitionMode) == m
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                            .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                            .clickable {
                                onSetTransitionMode(m)
                                if (currentTrack != null && curRule != null) {
                                    onSaveCustomMixRule(currentTrack.videoId, curRule.copy(autoMode = false, mode = m, durationSecs = m.defaultSecs))
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            if (mixState.active) {
                LabeledSliderRow(
                    label = "Crossfader A ↔ B (Live)",
                    readout = "${(mixState.blend * 100).toInt()}% B",
                    value = mixState.blend,
                    range = 0f..1f,
                    onChange = onMixBlendChange
                )
            } else {
                LabeledSliderRow(
                    label = "Durasi transisi",
                    readout = "${displayedDuration}s",
                    value = displayedDuration.toFloat(),
                    range = 2f..12f,
                    onChange = { v ->
                        val sec = v.toInt().coerceIn(2, 12)
                        onSetAutoMixSmart(false)
                        onSetAutomixSecs(sec)
                        if (currentTrack != null && curRule != null) {
                            onSaveCustomMixRule(currentTrack.videoId, curRule.copy(autoMode = false, durationSecs = sec))
                        }
                    }
                )
                LabeledSliderRow(
                    label = "Mulai Lagu B (Cue-In)",
                    readout = if (displayedCueIn == 0) "Awal (0s)" else "Mulai ${displayedCueIn}s",
                    value = displayedCueIn.toFloat(),
                    range = 0f..45f,
                    onChange = { v ->
                        val sec = v.toInt().coerceIn(0, 45)
                        if (currentTrack != null && curRule != null) {
                            onSaveCustomMixRule(currentTrack.videoId, curRule.copy(cueInSecs = sec))
                        } else {
                            onSetDefaultMixTiming(sec, displayedOutro)
                        }
                    }
                )
                LabeledSliderRow(
                    label = "Potong outro Lagu A",
                    readout = if (displayedOutro == 0) "Auto" else "-${displayedOutro}s lebih awal",
                    value = displayedOutro.toFloat(),
                    range = 0f..20f,
                    onChange = { v ->
                        val sec = v.toInt().coerceIn(0, 20)
                        if (currentTrack != null && curRule != null) {
                            onSaveCustomMixRule(currentTrack.videoId, curRule.copy(outroOffsetSecs = sec))
                        } else {
                            onSetDefaultMixTiming(displayedCueIn, sec)
                        }
                    }
                )
            }

            mixState.error?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = DropfastColors.WarnAmber)
            }
            draftSavedMsg?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = Color(0xFF7BC4FF))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val target = selectedB
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(if (mixState.active) Color(0xCCF07B7B) else DropfastColors.Accent)
                        .clickable(enabled = mixState.active || (!mixState.preparing && target != null && currentTrack != null)) {
                            if (mixState.active) onCancelMix() else if (target != null) onStartMix(target)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val label = when {
                        mixState.preparing -> "Menyiapkan lagu B..."
                        mixState.active -> "Batalkan (${(mixState.blend * 100).toInt()}%)"
                        target == null -> "Pilih lagu B dulu"
                        else -> "Mix sekarang (${displayedDuration}s)"
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium, color = if (mixState.active) Color.White else DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (currentTrack != null && selectedB != null && !mixState.active) {
                    Row(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(if (curRule != null) Color(0x285BA8F7) else Color(0x1CFFFFFF))
                            .border(0.8.dp, if (curRule != null) Color(0x665BA8F7) else Color(0x30FFFFFF), CircleShape)
                            .clickable {
                                onSaveCustomMixRule(
                                    currentTrack.videoId,
                                    CustomMixRule(
                                        autoMode = library.autoMixSmart,
                                        mode = activePlan?.mode ?: library.transitionMode,
                                        durationSecs = displayedDuration,
                                        cueInSecs = displayedCueIn,
                                        outroOffsetSecs = displayedOutro,
                                        targetTrack = selectedB
                                    )
                                )
                                draftSavedMsg = "Aturan kustom disimpan untuk ${currentTrack.title}"
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(if (curRule != null) "Perbarui" else "Simpan", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            if (library.customMixRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Aturan lagu kustom (${library.customMixRules.size})", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        library.customMixRules.entries.toList().take(12).forEach { (fromId, r) ->
                            val isCurrent = currentTrack?.videoId == fromId
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isCurrent) Color(0x285BA8F7) else Color(0x18FFFFFF))
                                    .border(0.7.dp, if (isCurrent) Color(0x665BA8F7) else Color(0x28FFFFFF), CircleShape)
                                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val tgtName = r.targetTrack?.title?.take(14) ?: "Antrean"
                                val modeTag = if (r.autoMode) "Auto" else "${r.mode.label} ${r.durationSecs}s"
                                Text("→ $tgtName · $modeTag", fontSize = 10.sp, color = Color.White, maxLines = 1)
                                Icon(
                                    Icons.Rounded.Close,
                                    "Hapus aturan",
                                    tint = DropfastColors.Muted,
                                    modifier = Modifier.size(14.dp).clickable { onRemoveCustomMixRule(fromId) }
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softGlass(RoundedCornerShape(20.dp), tintColor = Color(0x5A161720), sheenAlpha = 0.14f)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Equalizer 7-Band", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Geser vertikal per frekuensi (-9 s/d +9 dB)", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x20FFFFFF))
                        .border(0.7.dp, Color(0x32FFFFFF), CircleShape)
                        .clickable { onSetEqPreset(EqPreset.FLAT) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("Reset", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }

            StudioEqCurve(
                gains = effectiveBands,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x3408090D))
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                EQ_BAND_LABELS.forEachIndexed { idx, lbl ->
                    StudioEqFader(
                        label = lbl,
                        valueDb = activeBands.getOrElse(idx) { 0f },
                        onChange = { onSetCustomBand(idx, it) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val presets = EqPreset.entries.toList()
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { p ->
                    val active = library.eqPreset == p
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                            .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x2AFFFFFF), CircleShape)
                            .clickable { onSetEqPreset(p) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(p.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softGlass(RoundedCornerShape(20.dp), tintColor = Color(0x5A161720), sheenAlpha = 0.14f)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = DropfastColors.Accent, modifier = Modifier.size(16.dp))
                    Text("Efek & Gaya Suara", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (library.soundBypass) DropfastColors.Accent else Color(0x20FFFFFF))
                        .border(0.7.dp, if (library.soundBypass) DropfastColors.Accent else Color(0x32FFFFFF), CircleShape)
                        .clickable { onSetSoundBypass(!library.soundBypass) }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (library.soundBypass) "Asli aktif" else "A/B asli",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (library.soundBypass) DropfastColors.OnAccent else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            LabeledSliderRow(
                label = "Kecepatan & Nada",
                readout = "${"%.2f".format(library.soundSpeed)}x",
                value = library.soundSpeed,
                range = 0.75f..1.25f,
                onChange = onSetSoundSpeed
            )
            LabeledSliderRow(
                label = "Filter Low-Pass",
                readout = filterHzReadout(library.soundFilter),
                value = library.soundFilter,
                range = 0f..1f,
                onChange = onSetSoundFilter
            )
            LabeledSliderRow(
                label = "Reverb Hall",
                readout = "${(library.soundReverb * 100).toInt()}%",
                value = library.soundReverb,
                range = 0f..1f,
                onChange = onSetSoundReverb
            )
            LabeledSliderRow(
                label = "Bass Boost",
                readout = "${library.bassStrength / 10}%",
                value = library.bassStrength.toFloat(),
                range = 0f..1000f,
                onChange = { onSetBassBoost(true, it.toInt()) }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioPad("Bass Boost", library.bassBoost, { onSetBassBoost(!library.bassBoost, library.bassStrength) }, Modifier.weight(1f))
                StudioPad("Lo-Fi Tape", library.soundLofi, { onSetSoundLofi(!library.soundLofi) }, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioPad("Spatial Wide", library.spatialAudio, { onSetSpatialAudio(!library.spatialAudio) }, Modifier.weight(1f))
                StudioPad("8D Orbit", library.sound8d, { onSetSound8d(!library.sound8d) }, Modifier.weight(1f))
            }

            Spacer(Modifier.height(1.dp))
            Text("Gaya cepat (ubah semua slider sekaligus)", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SoundStyle.entries.forEach { st ->
                    val active = library.soundStyle == st && !library.soundBypass
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                            .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                            .clickable { onSetSoundStyle(st) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(st.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
