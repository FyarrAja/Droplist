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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.audio.MixUiState
import com.dropfast.android.model.EQ_BAND_LABELS
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import com.dropfast.android.model.TrackItem
import com.dropfast.android.model.TransitionMode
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
    onStartMix: (TrackItem) -> Unit,
    onCancelMix: () -> Unit,
    onMixBlendChange: (Float) -> Unit,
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
    val uniqueCandidates = remember(mixCandidates, currentTrack?.videoId) {
        mixCandidates.filter { it.isSong && it.videoId != currentTrack?.videoId }.distinctBy { it.videoId }.take(18)
    }
    var selectedB by remember(currentTrack?.videoId, uniqueCandidates.firstOrNull()?.videoId) {
        mutableStateOf(mixState.target ?: uniqueCandidates.firstOrNull())
    }
    var showPicker by remember { mutableStateOf(false) }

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
                Column {
                    Text("Mix 2 Lagu (Automix)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Transisi halus lagu A ke lagu B tanpa jeda", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                }
                Icon(Icons.Rounded.SwapHoriz, null, tint = DropfastColors.Accent, modifier = Modifier.size(18.dp))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x18FFFFFF))
                        .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("LAGU A (SAAT INI)", fontSize = 9.sp, color = DropfastColors.Accent, fontWeight = FontWeight.Bold)
                    Text(currentTrack?.title ?: "Belum ada", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(currentTrack?.displayArtist ?: "-", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selectedB != null) Color(0x205BA8F7) else Color(0x14FFFFFF))
                        .border(0.7.dp, if (selectedB != null) Color(0x555BA8F7) else Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .clickable(enabled = uniqueCandidates.isNotEmpty() && !mixState.active) { showPicker = !showPicker }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("LAGU B (KETUK PILIH)", fontSize = 9.sp, color = Color(0xFF7BC4FF), fontWeight = FontWeight.Bold)
                    Text(selectedB?.title ?: "Pilih lagu...", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(selectedB?.displayArtist ?: "Dari antrean / favorit", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (showPicker && uniqueCandidates.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x88101118))
                        .border(0.7.dp, Color(0x2AFFFFFF), RoundedCornerShape(14.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Pilih lagu B", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted)
                        Icon(Icons.Rounded.Close, "Tutup", tint = DropfastColors.Muted, modifier = Modifier.size(16.dp).clickable { showPicker = false })
                    }
                    uniqueCandidates.take(6).forEach { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selectedB?.videoId == cand.videoId) Color(0x28FFFFFF) else Color.Transparent)
                                .clickable {
                                    selectedB = cand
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
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TransitionMode.entries.forEach { m ->
                    val active = library.transitionMode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                            .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                            .clickable { onSetTransitionMode(m) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.label, style = MaterialTheme.typography.labelSmall, color = if (active) DropfastColors.OnAccent else Color.White, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            LabeledSliderRow(
                label = "Crossfader A ↔ B",
                readout = if (mixState.active) "${(mixState.blend * 100).toInt()}% B" else "Transisi ${library.automixSecs}s",
                value = if (mixState.active) mixState.blend else library.automixSecs.toFloat() / 12f,
                range = 0f..1f,
                onChange = { v ->
                    if (mixState.active) onMixBlendChange(v)
                    else onSetAutomixSecs((v * 12f).toInt().coerceIn(2, 12))
                }
            )

            mixState.error?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = DropfastColors.WarnAmber)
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
                        mixState.active -> "Batalkan mix (${(mixState.blend * 100).toInt()}%)"
                        target == null -> "Tambahkan lagu ke antrean dulu"
                        else -> "Mix A ke B (${library.automixSecs}s)"
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium, color = if (mixState.active) Color.White else DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
