package com.dropfast.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.audio.MixUiState
import com.dropfast.android.data.detectTrackVibe
import com.dropfast.android.data.planSmartMix
import com.dropfast.android.data.recommendMixTargets
import com.dropfast.android.model.CustomMixRule
import com.dropfast.android.model.EQ_BAND_LABELS
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
import kotlinx.coroutines.delay
import kotlin.math.abs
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
private fun InteractiveEqCanvas(
    gains: List<Float>,
    onBandChange: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = DropfastColors.Accent
    val latestCb by rememberUpdatedState(onBandChange)
    val bandCount = gains.size.coerceAtLeast(2)

    fun mapTouchToBand(pos: Offset, w: Float, h: Float) {
        val padX = 18f
        val padY = 20f
        val plotW = (w - padX * 2f).coerceAtLeast(1f)
        val plotH = (h - padY * 2f).coerceAtLeast(1f)
        val fracX = ((pos.x - padX) / plotW).coerceIn(0f, 1f)
        val idx = (fracX * (bandCount - 1) + 0.5f).toInt().coerceIn(0, bandCount - 1)
        val normY = 1f - ((pos.y - padY) / plotH).coerceIn(0f, 1f)
        val db = (normY * 18f - 9f).coerceIn(-9f, 9f)
        latestCb(idx, db)
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x3808090D))
                .border(0.7.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                .pointerInput(bandCount) {
                    detectTapGestures { offset ->
                        mapTouchToBand(offset, size.width.toFloat(), size.height.toFloat())
                    }
                }
                .pointerInput(bandCount) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        mapTouchToBand(change.position, size.width.toFloat(), size.height.toFloat())
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(148.dp)) {
                val padX = 18f
                val padY = 20f
                val plotW = size.width - padX * 2f
                val plotH = size.height - padY * 2f
                val midY = padY + plotH * 0.5f
                val yPlus6 = midY - (6f / 9f) * (plotH * 0.5f)
                val yMinus6 = midY + (6f / 9f) * (plotH * 0.5f)

                drawLine(Color(0x16FFFFFF), Offset(padX, yPlus6), Offset(size.width - padX, yPlus6), strokeWidth = 1f)
                drawLine(Color(0x32FFFFFF), Offset(padX, midY), Offset(size.width - padX, midY), strokeWidth = 1.4f)
                drawLine(Color(0x16FFFFFF), Offset(padX, yMinus6), Offset(size.width - padX, yMinus6), strokeWidth = 1f)

                val pts = gains.mapIndexed { idx, db ->
                    val x = padX + plotW * idx / (bandCount - 1).toFloat()
                    val y = midY - (db / 9f).coerceIn(-1f, 1f) * (plotH * 0.5f)
                    Offset(x, y)
                }
                pts.forEach { p ->
                    drawLine(Color(0x14FFFFFF), Offset(p.x, padY), Offset(p.x, size.height - padY), strokeWidth = 1f)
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
                    lineTo(pts.last().x, size.height - padY)
                    lineTo(pts.first().x, size.height - padY)
                    close()
                }
                drawPath(
                    fillPath,
                    brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent))
                )
                drawPath(linePath, color = accent, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
                pts.forEachIndexed { idx, p ->
                    val active = abs(gains[idx]) > 0.25f
                    drawCircle(color = if (active) accent.copy(alpha = 0.28f) else Color.Transparent, radius = 9.5.dp.toPx(), center = p)
                    drawCircle(color = Color.White, radius = 5.4.dp.toPx(), center = p)
                    drawCircle(color = accent, radius = 2.5.dp.toPx(), center = p)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EQ_BAND_LABELS.forEachIndexed { idx, lbl ->
                val db = gains.getOrElse(idx) { 0f }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        if (db > 0.1f) "+${db.toInt()}" else "${db.toInt()}",
                        fontSize = 9.5.sp,
                        color = if (abs(db) > 0.2f) accent else DropfastColors.Faint,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(lbl, fontSize = 9.sp, color = DropfastColors.Faint, textAlign = TextAlign.Center)
                }
            }
        }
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
    var studioTab by rememberSaveable { mutableIntStateOf(0) } // 0 = EQ, 1 = FX, 2 = Auto-Mix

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
    val macroBass = (activeBands.getOrElse(0) { 0f } + activeBands.getOrElse(1) { 0f }) * 0.5f
    val macroVocal = (activeBands.getOrElse(3) { 0f } + activeBands.getOrElse(4) { 0f }) * 0.5f
    val macroAir = (activeBands.getOrElse(5) { 0f } + activeBands.getOrElse(6) { 0f }) * 0.5f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .softGlass(RoundedCornerShape(20.dp), tintColor = Color(0x5A161720), sheenAlpha = 0.14f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("EQ", "FX", "Auto-Mix").forEachIndexed { idx, lbl ->
                    val active = studioTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color.Transparent)
                            .clickable { studioTab = idx },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) DropfastColors.OnAccent else DropfastColors.Muted,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (library.soundBypass) DropfastColors.Accent else Color(0x1EFFFFFF))
                    .border(0.7.dp, if (library.soundBypass) DropfastColors.Accent else Color(0x30FFFFFF), CircleShape)
                    .clickable { onSetSoundBypass(!library.soundBypass) }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (library.soundBypass) "Asli ON" else "A/B",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (library.soundBypass) DropfastColors.OnAccent else Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        when (studioTab) {
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqPreset.entries.forEach { p ->
                        val active = library.eqPreset == p
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                                .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x2AFFFFFF), CircleShape)
                                .clickable { onSetEqPreset(p) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                p.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) DropfastColors.OnAccent else Color.White,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                InteractiveEqCanvas(
                    gains = effectiveBands,
                    onBandChange = { idx, db -> onSetCustomBand(idx, db) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (library.soundBypass) "Mode asli aktif (EQ dimatikan sementara)" else "Sentuh kurva untuk atur 7 frekuensi",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (library.soundBypass) DropfastColors.Accent else DropfastColors.Faint
                    )
                    Text(
                        "Reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = DropfastColors.Muted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onSetEqPreset(EqPreset.FLAT) }.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                LabeledSliderRow(
                    label = "Bass",
                    readout = if (macroBass > 0.1f) "+${"%.1f".format(macroBass)} dB" else "${"%.1f".format(macroBass)} dB",
                    value = macroBass,
                    range = -9f..9f,
                    onChange = { v ->
                        onSetCustomBand(0, v)
                        onSetCustomBand(1, (v * 0.85f).coerceIn(-9f, 9f))
                        onSetCustomBand(2, (v * 0.35f).coerceIn(-9f, 9f))
                    }
                )
                LabeledSliderRow(
                    label = "Vokal",
                    readout = if (macroVocal > 0.1f) "+${"%.1f".format(macroVocal)} dB" else "${"%.1f".format(macroVocal)} dB",
                    value = macroVocal,
                    range = -9f..9f,
                    onChange = { v ->
                        onSetCustomBand(3, (v * 0.9f).coerceIn(-9f, 9f))
                        onSetCustomBand(4, v)
                    }
                )
                LabeledSliderRow(
                    label = "Air / Treble",
                    readout = if (macroAir > 0.1f) "+${"%.1f".format(macroAir)} dB" else "${"%.1f".format(macroAir)} dB",
                    value = macroAir,
                    range = -9f..9f,
                    onChange = { v ->
                        onSetCustomBand(5, (v * 0.85f).coerceIn(-9f, 9f))
                        onSetCustomBand(6, v)
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPad("Bass Boost", library.bassBoost, { onSetBassBoost(!library.bassBoost, library.bassStrength) }, Modifier.weight(1f))
                    StudioPad("Spatial Wide", library.spatialAudio, { onSetSpatialAudio(!library.spatialAudio) }, Modifier.weight(1f))
                }
            }

            1 -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = DropfastColors.Accent, modifier = Modifier.size(16.dp))
                    Text("Efek & Karakter Suara", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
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
                    label = "Kekuatan Bass",
                    readout = "${library.bassStrength / 10}%",
                    value = library.bassStrength.toFloat(),
                    range = 0f..1000f,
                    onChange = { onSetBassBoost(true, it.toInt()) }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPad("Lo-Fi Tape", library.soundLofi, { onSetSoundLofi(!library.soundLofi) }, Modifier.weight(1f))
                    StudioPad("8D Orbit", library.sound8d, { onSetSound8d(!library.sound8d) }, Modifier.weight(1f))
                }
                Text("Gaya cepat", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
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
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(st.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }

            else -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Transisi Otomatis", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            activePlan?.reason ?: if (library.autoMixEnabled) "Pilih lagu untuk merencanakan transisi" else "Transisi otomatis nonaktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activePlan?.isCustom == true) Color(0xFF7BC4FF) else DropfastColors.Faint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropfastSwitch(checked = library.autoMixEnabled, onCheckedChange = onSetAutoMixEnabled)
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
                        readout = if (displayedOutro == 0) "Auto" else "-${displayedOutro}s",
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
                            else -> "Transisi sekarang (${displayedDuration}s)"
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
                                    draftSavedMsg = "Aturan disimpan untuk ${currentTrack.title}"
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
    }
}
