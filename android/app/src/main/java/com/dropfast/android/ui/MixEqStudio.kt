package com.dropfast.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.audio.DropfastDspProcessor
import com.dropfast.android.audio.DropfastPlaybackService
import com.dropfast.android.model.DEFAULT_HIGH_SHELF_HZ
import com.dropfast.android.model.DEFAULT_LOW_SHELF_HZ
import com.dropfast.android.model.EQ_BAND_FREQS
import com.dropfast.android.model.EQ_BAND_LABELS
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

fun filterHzReadout(open: Float): String {
    val hz = 900.0 * (20_000.0 / 900.0).pow(open.coerceIn(0f, 1f).toDouble())
    return if (hz >= 1000.0) "${"%.1f".format(hz / 1000.0)}k" else "${hz.toInt()}Hz"
}

private fun fmtDb(v: Float): String = if (v > 0.05f) "+${"%.1f".format(v)}" else if (v < -0.05f) "${"%.1f".format(v)}" else "0.0"

private fun fmtHz(v: Float): String = if (v >= 1000f) "${"%.1f".format(v / 1000f)} kHz" else "${v.toInt()} Hz"

@Composable
private fun StudioPad(
    label: String,
    subtitle: String? = null,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = DropfastColors.Accent
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) Brush.verticalGradient(listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.12f)))
                else Brush.verticalGradient(listOf(Color(0x1CFFFFFF), Color(0x0EFFFFFF)))
            )
            .border(0.85.dp, if (active) accent.copy(alpha = 0.85f) else Color(0x26FFFFFF), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) accent else Color(0x3AFFFFFF))
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else DropfastColors.Text,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                fontSize = 10.sp,
                color = if (active) Color(0xDDECEEF2) else DropfastColors.Faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp)
            )
        }
    }
}

@Composable
private fun ZoneChip(label: String, db: Float, modifier: Modifier = Modifier) {
    val accent = DropfastColors.Accent
    val lit = abs(db) > 0.25f
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit) accent.copy(alpha = 0.14f) else Color(0x12FFFFFF))
            .border(0.6.dp, if (lit) accent.copy(alpha = 0.42f) else Color(0x1EFFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 10.sp, color = DropfastColors.Muted, maxLines = 1)
        Text(
            fmtDb(db),
            fontSize = 10.sp,
            color = if (lit) accent else DropfastColors.Faint,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun InteractiveEqCanvas(
    gains: List<Float>,
    lowShelfDb: Float,
    lowShelfHz: Float,
    highShelfDb: Float,
    highShelfHz: Float,
    activeBand: Int?,
    onBandChange: (Int, Float) -> Unit,
    onActiveBandChange: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = DropfastColors.Accent
    val latestCb by rememberUpdatedState(onBandChange)
    val latestActiveCb by rememberUpdatedState(onActiveBandChange)
    val bandCount = gains.size.coerceAtLeast(2)
    val minLn = remember { ln(22.0) }
    val maxLn = remember { ln(19_000.0) }

    fun mapTouchToBand(pos: Offset, w: Float, h: Float) {
        val padX = 20f
        val padY = 24f
        val plotW = (w - padX * 2f).coerceAtLeast(1f)
        val plotH = (h - padY * 2f).coerceAtLeast(1f)
        val fracX = ((pos.x - padX) / plotW).coerceIn(0f, 1f)
        val touchFreq = exp(minLn + (maxLn - minLn) * fracX)
        var idx = 0
        var bestDist = Double.MAX_VALUE
        for (i in 0 until EQ_BAND_FREQS.size) {
            val d = abs(ln(EQ_BAND_FREQS[i]) - ln(touchFreq))
            if (d < bestDist) {
                bestDist = d
                idx = i
            }
        }
        val normY = 1f - ((pos.y - padY) / plotH).coerceIn(0f, 1f)
        val db = (normY * 24f - 12f).coerceIn(-12f, 12f)
        latestActiveCb(idx)
        latestCb(idx, db)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0x52090B12), Color(0x360C0E16))))
                .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(16.dp))
                .pointerInput(bandCount) {
                    detectTapGestures(
                        onTap = { offset -> mapTouchToBand(offset, size.width.toFloat(), size.height.toFloat()) },
                        onDoubleTap = { offset ->
                            val padX = 20f
                            val plotW = (size.width.toFloat() - padX * 2f).coerceAtLeast(1f)
                            val fracX = ((offset.x - padX) / plotW).coerceIn(0f, 1f)
                            val touchFreq = exp(minLn + (maxLn - minLn) * fracX)
                            val idx = EQ_BAND_FREQS.indices.minByOrNull { abs(ln(EQ_BAND_FREQS[it]) - ln(touchFreq)) } ?: 0
                            latestActiveCb(idx)
                            latestCb(idx, 0f)
                        }
                    )
                }
                .pointerInput(bandCount) {
                    detectDragGestures(
                        onDragStart = { offset -> mapTouchToBand(offset, size.width.toFloat(), size.height.toFloat()) },
                        onDragEnd = { latestActiveCb(null) },
                        onDragCancel = { latestActiveCb(null) }
                    ) { change, _ ->
                        change.consume()
                        mapTouchToBand(change.position, size.width.toFloat(), size.height.toFloat())
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(188.dp)) {
                val padX = 20f
                val padY = 24f
                val plotW = size.width - padX * 2f
                val plotH = size.height - padY * 2f
                val midY = padY + plotH * 0.5f
                val maxDb = 12f
                listOf(-6f, 0f, 6f).forEach { db ->
                    val y = midY - (db / maxDb) * (plotH * 0.5f)
                    val col = if (db == 0f) Color(0x46FFFFFF) else Color(0x16FFFFFF)
                    val sw = if (db == 0f) 1.5f else 1f
                    drawLine(col, Offset(padX, y), Offset(size.width - padX, y), strokeWidth = sw)
                }

                fun xForFreq(freq: Double): Float {
                    val t = ((ln(freq.coerceIn(22.0, 19_000.0)) - minLn) / (maxLn - minLn)).toFloat().coerceIn(0f, 1f)
                    return padX + plotW * t
                }

                EQ_BAND_FREQS.forEachIndexed { idx, hz ->
                    val x = xForFreq(hz)
                    val isSel = activeBand == idx
                    drawLine(
                        if (isSel) accent.copy(alpha = 0.52f) else Color(0x12FFFFFF),
                        Offset(x, padY),
                        Offset(x, size.height - padY),
                        strokeWidth = if (isSel) 2f else 1f
                    )
                }

                val samples = 72
                val linePath = Path()
                var lastX = padX
                for (s in 0..samples) {
                    val frac = s.toDouble() / samples.toDouble()
                    val freq = exp(minLn + (maxLn - minLn) * frac).toFloat()
                    val db = DropfastDspProcessor.computeCurveDb(gains, lowShelfDb, lowShelfHz, highShelfDb, highShelfHz, freq)
                    val x = padX + plotW * frac.toFloat()
                    val y = (midY - (db / maxDb) * (plotH * 0.5f)).coerceIn(padY, size.height - padY)
                    lastX = x
                    if (s == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(lastX, size.height - padY)
                    lineTo(padX, size.height - padY)
                    close()
                }
                drawPath(
                    fillPath,
                    brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.05f), Color.Transparent))
                )
                drawPath(linePath, color = accent.copy(alpha = 0.34f), style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round))
                drawPath(linePath, color = accent, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))

                EQ_BAND_FREQS.forEachIndexed { idx, hz ->
                    val x = xForFreq(hz)
                    val curveDb = DropfastDspProcessor.computeCurveDb(gains, lowShelfDb, lowShelfHz, highShelfDb, highShelfHz, hz.toFloat())
                    val y = (midY - (curveDb / maxDb) * (plotH * 0.5f)).coerceIn(padY, size.height - padY)
                    val p = Offset(x, y)
                    val isSel = activeBand == idx
                    val dbMag = abs(gains.getOrElse(idx) { 0f })
                    if (isSel || dbMag > 0.25f) {
                        drawCircle(
                            color = accent.copy(alpha = if (isSel) 0.36f else 0.16f),
                            radius = (if (isSel) 11f else 6f + dbMag * 0.4f).dp.toPx(),
                            center = p
                        )
                    }
                    drawCircle(color = Color.White, radius = (if (isSel) 5.8f else 4.2f).dp.toPx(), center = p)
                    drawCircle(color = accent, radius = (if (isSel) 2.8f else 2.0f).dp.toPx(), center = p)
                }
            }

            if (activeBand != null) {
                val freq = EQ_BAND_LABELS.getOrNull(activeBand).orEmpty()
                val valDb = gains.getOrElse(activeBand) { 0f }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC12141E))
                        .border(0.7.dp, accent.copy(alpha = 0.6f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$freq Hz", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("${fmtDb(valDb)} dB", fontSize = 10.sp, color = accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EQ_BAND_LABELS.forEachIndexed { idx, lbl ->
                val db = gains.getOrElse(idx) { 0f }
                val active = activeBand == idx || abs(db) > 0.25f
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        fmtDb(db),
                        fontSize = 8.5.sp,
                        color = if (active) accent else DropfastColors.Faint,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(lbl, fontSize = 8.sp, color = DropfastColors.Faint, textAlign = TextAlign.Center, maxLines = 1)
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
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Text, fontWeight = FontWeight.Medium)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(readout, fontSize = 10.5.sp, color = DropfastColors.Accent, fontWeight = FontWeight.SemiBold)
            }
        }
        DropfastSlider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun ShelfCard(
    title: String,
    gainDb: Float,
    cutoffHz: Float,
    cutoffRange: ClosedFloatingPointRange<Float>,
    defaultHz: Float,
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = DropfastColors.Accent
    val active = abs(gainDb) >= 0.05f
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x2808090F))
            .border(0.7.dp, if (active) accent.copy(alpha = 0.45f) else Color(0x1EFFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x18FFFFFF))
                    .clickable { onChange(0f, defaultHz) }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("0 dB", fontSize = 9.5.sp, color = if (active) Color.White else DropfastColors.Faint)
            }
        }
        LabeledSliderRow("Gain", "${fmtDb(gainDb)} dB", gainDb, -12f..12f) { onChange(it, cutoffHz) }
        LabeledSliderRow("Cutoff", fmtHz(cutoffHz), cutoffHz, cutoffRange) { onChange(gainDb, it) }
    }
}

@Composable
fun MixEqStudio(
    library: PersistedLibrary,
    onSetEqPreset: (EqPreset) -> Unit,
    onSetCustomBand: (Int, Float) -> Unit,
    onSetLowShelf: (Float, Float) -> Unit = { _, _ -> },
    onSetHighShelf: (Float, Float) -> Unit = { _, _ -> },
    onResetEqFlat: () -> Unit = { onSetEqPreset(EqPreset.FLAT) },
    onSetPreampTrim: (Float) -> Unit = {},
    onSetStereoBalance: (Float) -> Unit = {},
    onSaveEqPreset: (String) -> Unit = {},
    onApplyEqPreset: (Int) -> Unit = {},
    onDeleteEqPreset: (Int) -> Unit = {},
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
    var studioTab by rememberSaveable { mutableIntStateOf(0) }
    var activeBand by remember { mutableStateOf<Int?>(null) }
    var slidersExpanded by rememberSaveable { mutableStateOf(false) }
    var presetDraft by rememberSaveable { mutableStateOf("") }
    var meterL by remember { mutableFloatStateOf(0f) }
    var meterR by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            val (pl, pr) = DropfastPlaybackService.instance?.peakLR() ?: (0f to 0f)
            meterL = if (pl > meterL) pl else meterL * 0.78f
            meterR = if (pr > meterR) pr else meterR * 0.78f
            delay(85)
        }
    }

    val activeBands = library.resolvedBands10()
    val bassOverlay = floatArrayOf(3.0f, 2.2f, 1.0f, -0.5f, 0f, 0f, 0f, 0f, 0f, 0f)
    val bassScale = if (library.bassBoost) (library.bassStrength / 1000f).coerceIn(0f, 1f) else 0f
    val effectiveBands = List(10) { i -> (activeBands.getOrElse(i) { 0f } + bassOverlay[i] * bassScale).coerceIn(-12f, 12f) }
    val macroBass = (activeBands.getOrElse(0) { 0f } + activeBands.getOrElse(1) { 0f } + activeBands.getOrElse(2) { 0f }) / 3f
    val macroVocal = (activeBands.getOrElse(5) { 0f } + activeBands.getOrElse(6) { 0f } + activeBands.getOrElse(7) { 0f }) / 3f
    val macroAir = (activeBands.getOrElse(8) { 0f } + activeBands.getOrElse(9) { 0f }) * 0.5f

    val eqActive = effectiveBands.any { abs(it) >= 0.05f } ||
        abs(library.eqLowShelfDb) >= 0.05f ||
        abs(library.eqHighShelfDb) >= 0.05f ||
        abs(library.eqPreampTrimDb) >= 0.05f ||
        library.eqPreset == EqPreset.AUTO
    val fxActive = library.spatialAudio ||
        abs(library.stereoBalance) >= 0.01f ||
        library.soundReverb >= 0.01f ||
        library.soundFilter < 0.99f ||
        library.soundLofi ||
        library.sound8d ||
        abs(library.soundSpeed - 1f) > 0.005f
    val isPure = library.soundBypass || (!eqActive && !fxActive)
    val headroomDb = if (eqActive && !library.soundBypass) {
        DropfastDspProcessor.computeHeadroomDb(effectiveBands, library.eqLowShelfDb, library.eqLowShelfHz, library.eqHighShelfDb, library.eqHighShelfHz)
    } else 0f
    val statusBadge = when {
        isPure -> "Pure"
        headroomDb < -0.05f -> "${"%.1f".format(headroomDb)} dB"
        else -> "DSP"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5E13151E), sheenAlpha = 0.16f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color(0x18FFFFFF))
                    .border(0.7.dp, Color(0x22FFFFFF), CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("Equalizer" to Icons.Rounded.GraphicEq, "Effects" to Icons.Rounded.Tune).forEachIndexed { idx, (lbl, ic) ->
                    val active = studioTab == idx
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(if (active) DropfastColors.Accent else Color.Transparent)
                            .clickable { studioTab = idx },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(ic, null, tint = if (active) DropfastColors.OnAccent else DropfastColors.Muted, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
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
                    .padding(start = 6.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (isPure) DropfastColors.Accent.copy(alpha = 0.16f) else Color(0x16FFFFFF))
                    .border(0.7.dp, if (isPure) DropfastColors.Accent.copy(alpha = 0.48f) else Color(0x24FFFFFF), CircleShape)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    statusBadge,
                    fontSize = 10.sp,
                    color = if (isPure) DropfastColors.Accent else DropfastColors.Muted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .padding(start = 6.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (library.soundBypass) DropfastColors.Accent else Color(0x1EFFFFFF))
                    .border(0.7.dp, if (library.soundBypass) DropfastColors.Accent else Color(0x32FFFFFF), CircleShape)
                    .clickable { onSetSoundBypass(!library.soundBypass) }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (library.soundBypass) "Dry" else "A/B",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (library.soundBypass) DropfastColors.OnAccent else Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        AnimatedContent(
            targetState = studioTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "eq-fx-tab"
        ) { tab ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (tab == 0) {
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
                                    .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                                    .clickable { onSetEqPreset(p) }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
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

                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("L" to meterL, "R" to meterR).forEach { (ch, pk) ->
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(ch, fontSize = 8.5.sp, color = DropfastColors.Faint, fontWeight = FontWeight.SemiBold)
                                Box(modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color(0x1CFFFFFF))) {
                                    val frac = pk.coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(if (frac > 0.94f) Color(0xFFF06E6E) else DropfastColors.Accent)
                                    )
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassInput(
                            value = presetDraft,
                            onValueChange = { presetDraft = it },
                            placeholder = "Simpan preset (cth: TWS Bass)",
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(DropfastColors.Accent.copy(alpha = 0.22f))
                                .border(0.7.dp, DropfastColors.Accent.copy(alpha = 0.6f), CircleShape)
                                .clickable {
                                    onSaveEqPreset(presetDraft)
                                    presetDraft = ""
                                }
                                .padding(horizontal = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+ Save", fontSize = 10.5.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (library.savedEqPresets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            library.savedEqPresets.forEachIndexed { idx, p ->
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x1AFFFFFF))
                                        .border(0.7.dp, Color(0x2AFFFFFF), CircleShape)
                                        .clickable { onApplyEqPreset(idx) }
                                        .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(p.name, fontSize = 10.5.sp, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Icon(
                                        Icons.Rounded.Close,
                                        null,
                                        tint = DropfastColors.Faint,
                                        modifier = Modifier.size(14.dp).clickable { onDeleteEqPreset(idx) }
                                    )
                                }
                            }
                        }
                    }

                    InteractiveEqCanvas(
                        gains = effectiveBands,
                        lowShelfDb = library.eqLowShelfDb,
                        lowShelfHz = library.eqLowShelfHz,
                        highShelfDb = library.eqHighShelfDb,
                        highShelfHz = library.eqHighShelfHz,
                        activeBand = activeBand,
                        onBandChange = { idx, db -> onSetCustomBand(idx, db) },
                        onActiveBandChange = { activeBand = it },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShelfCard(
                            title = "Low Shelf",
                            gainDb = library.eqLowShelfDb,
                            cutoffHz = library.eqLowShelfHz,
                            cutoffRange = 40f..250f,
                            defaultHz = DEFAULT_LOW_SHELF_HZ,
                            onChange = onSetLowShelf,
                            modifier = Modifier.weight(1f)
                        )
                        ShelfCard(
                            title = "High Shelf",
                            gainDb = library.eqHighShelfDb,
                            cutoffHz = library.eqHighShelfHz,
                            cutoffRange = 3500f..16000f,
                            defaultHz = DEFAULT_HIGH_SHELF_HZ,
                            onChange = onSetHighShelf,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x2808090F))
                            .border(0.7.dp, Color(0x1EFFFFFF), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val balTxt = when {
                            abs(library.stereoBalance) < 0.02f -> "Center"
                            library.stereoBalance < 0f -> "L ${(-library.stereoBalance * 100).toInt()}%"
                            else -> "R ${(library.stereoBalance * 100).toInt()}%"
                        }
                        LabeledSliderRow("Preamp Trim", "${fmtDb(library.eqPreampTrimDb)} dB", library.eqPreampTrimDb, -6f..6f, onSetPreampTrim)
                        LabeledSliderRow("Stereo Balance", balTxt, library.stereoBalance, -1f..1f, onSetStereoBalance)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x16FFFFFF))
                            .border(0.6.dp, Color(0x20FFFFFF), RoundedCornerShape(12.dp))
                            .clickable { slidersExpanded = !slidersExpanded }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Slider Presisi 10-Band (0.1 dB)", fontSize = 11.sp, color = if (slidersExpanded) DropfastColors.Accent else DropfastColors.Muted, fontWeight = FontWeight.SemiBold)
                        Icon(if (slidersExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = DropfastColors.Muted, modifier = Modifier.size(18.dp))
                    }
                    if (slidersExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x2408090F))
                                .border(0.6.dp, Color(0x1CFFFFFF), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            EQ_BAND_LABELS.forEachIndexed { idx, lbl ->
                                val v = activeBands.getOrElse(idx) { 0f }
                                LabeledSliderRow("$lbl Hz", "${fmtDb(v)} dB", v, -12f..12f) { onSetCustomBand(idx, it) }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ZoneChip("Sub / Bass", macroBass, Modifier.weight(1f))
                        ZoneChip("Vokal", macroVocal, Modifier.weight(1f))
                        ZoneChip("Air", macroAir, Modifier.weight(1f))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x2808090F))
                            .border(0.6.dp, Color(0x1EFFFFFF), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    library.soundBypass -> "A/B original aktif (bit-clean bypass)"
                                    isPure -> "Jalur audio murni (Flat bypass)"
                                    else -> "Quick Tone Shaper"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPure) DropfastColors.Accent else DropfastColors.Muted,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x18FFFFFF))
                                    .clickable { onResetEqFlat() }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, null, tint = DropfastColors.Muted, modifier = Modifier.size(13.dp))
                                Text("Flat", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Medium)
                            }
                        }
                        LabeledSliderRow(
                            label = "Bass",
                            readout = "${fmtDb(macroBass)} dB",
                            value = macroBass,
                            range = -12f..12f,
                            onChange = { v ->
                                onSetCustomBand(0, v)
                                onSetCustomBand(1, (v * 0.95f).coerceIn(-12f, 12f))
                                onSetCustomBand(2, (v * 0.7f).coerceIn(-12f, 12f))
                                onSetCustomBand(3, (v * 0.25f).coerceIn(-12f, 12f))
                            }
                        )
                        LabeledSliderRow(
                            label = "Vokal",
                            readout = "${fmtDb(macroVocal)} dB",
                            value = macroVocal,
                            range = -12f..12f,
                            onChange = { v ->
                                onSetCustomBand(5, (v * 0.75f).coerceIn(-12f, 12f))
                                onSetCustomBand(6, v)
                                onSetCustomBand(7, (v * 0.85f).coerceIn(-12f, 12f))
                            }
                        )
                        LabeledSliderRow(
                            label = "Air / Treble",
                            readout = "${fmtDb(macroAir)} dB",
                            value = macroAir,
                            range = -12f..12f,
                            onChange = { v ->
                                onSetCustomBand(8, (v * 0.85f).coerceIn(-12f, 12f))
                                onSetCustomBand(9, v)
                            }
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioPad(
                            label = "Bass Boost",
                            subtitle = if (library.bassBoost) "${library.bassStrength / 10}% aktif" else "Ketuk aktifkan",
                            active = library.bassBoost,
                            onClick = { onSetBassBoost(!library.bassBoost, library.bassStrength) },
                            modifier = Modifier.weight(1f)
                        )
                        StudioPad(
                            label = "Spatial Wide",
                            subtitle = if (library.spatialAudio) "Panggung lebar" else "Stereo murni",
                            active = library.spatialAudio,
                            onClick = { onSetSpatialAudio(!library.spatialAudio) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = DropfastColors.Accent, modifier = Modifier.size(16.dp))
                            Text("Gaya Suara Instan", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x1CFFFFFF))
                                .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                                .clickable { onSetSoundStyle(SoundStyle.ORIGINAL) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, null, tint = DropfastColors.Muted, modifier = Modifier.size(13.dp))
                            Text("Reset FX", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }

                    val styles = SoundStyle.entries.toList()
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        styles.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                pair.forEach { st ->
                                    val active = library.soundStyle == st && !library.soundBypass
                                    StudioPad(
                                        label = st.label,
                                        subtitle = st.subtitle,
                                        active = active,
                                        onClick = { onSetSoundStyle(st) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x2808090F))
                            .border(0.6.dp, Color(0x1EFFFFFF), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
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
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioPad(
                            label = "Lo-Fi Tape",
                            subtitle = "Hangat analog",
                            active = library.soundLofi,
                            onClick = { onSetSoundLofi(!library.soundLofi) },
                            modifier = Modifier.weight(1f)
                        )
                        StudioPad(
                            label = "8D Orbit",
                            subtitle = "Audio berputar",
                            active = library.sound8d,
                            onClick = { onSetSound8d(!library.sound8d) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioPad(
                            label = "Bass Boost",
                            subtitle = "Punch ekstra",
                            active = library.bassBoost,
                            onClick = { onSetBassBoost(!library.bassBoost, library.bassStrength) },
                            modifier = Modifier.weight(1f)
                        )
                        StudioPad(
                            label = "Spatial Wide",
                            subtitle = "Stereo luas",
                            active = library.spatialAudio,
                            onClick = { onSetSpatialAudio(!library.spatialAudio) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
