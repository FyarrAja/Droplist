package com.dropfast.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.SoundStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

fun filterHzReadout(open: Float): String {
    val hz = 900.0 * (20_000.0 / 900.0).pow(open.coerceIn(0f, 1f).toDouble())
    return if (hz >= 1000.0) "${"%.1f".format(hz / 1000.0)}k" else "${hz.toInt()}Hz"
}

@Composable
fun DjKnob(
    label: String,
    readout: String,
    value: Float,
    min: Float,
    max: Float,
    defaultValue: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onChange)
    val norm = ((value - min) / (max - min).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
    val accent = DropfastColors.Accent

    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .pointerInput(label) {
                    detectTapGestures(onDoubleTap = { latestOnChange(defaultValue) })
                }
                .pointerInput(label, min, max) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (latestValue + (-dragAmount / 180f) * (max - min)).coerceIn(min, max)
                        latestOnChange(next)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(62.dp)) {
                val strokeW = 3.6.dp.toPx()
                val arcInset = 4.dp.toPx()
                val arcSize = Size(size.width - arcInset * 2, size.height - arcInset * 2)
                val topLeft = Offset(arcInset, arcInset)
                val startDeg = 135f
                val sweepDeg = 270f

                drawArc(
                    color = Color(0x30FFFFFF),
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                if (norm > 0.005f) {
                    drawArc(
                        color = accent,
                        startAngle = startDeg,
                        sweepAngle = sweepDeg * norm,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension * 0.36f
                drawCircle(color = Color(0x28FFFFFF), radius = outerR, center = center)
                drawCircle(
                    color = Color(0x38FFFFFF),
                    radius = outerR,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(color = Color(0xD8111319), radius = outerR * 0.78f, center = center)

                val angleRad = ((startDeg + sweepDeg * norm) * PI / 180.0).toFloat()
                val inner = Offset(
                    center.x + cos(angleRad) * outerR * 0.24f,
                    center.y + sin(angleRad) * outerR * 0.24f
                )
                val tip = Offset(
                    center.x + cos(angleRad) * outerR * 0.66f,
                    center.y + sin(angleRad) * outerR * 0.66f
                )
                drawLine(color = Color.White, start = inner, end = tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color = accent, radius = 2.2.dp.toPx(), center = tip)
            }
        }
        Text(readout, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, fontSize = 9.5.sp, color = DropfastColors.Faint, maxLines = 1)
    }
}

@Composable
fun DjFxPad(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (active) DropfastColors.Accent.copy(alpha = 0.22f) else Color(0x14FFFFFF))
            .border(
                0.8.dp,
                if (active) DropfastColors.Accent else Color(0x26FFFFFF),
                RoundedCornerShape(11.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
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
fun DjMixerPanel(
    library: PersistedLibrary,
    onSetSoundStyle: (SoundStyle) -> Unit,
    onSetSoundSpeed: (Float) -> Unit,
    onSetSoundFilter: (Float) -> Unit,
    onSetSoundReverb: (Float) -> Unit,
    onSetBassBoost: (Boolean, Int) -> Unit,
    onSetSpatialAudio: (Boolean) -> Unit,
    onSetSoundLofi: (Boolean) -> Unit,
    onSetSound8d: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("DJ Sound Mixer", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = DropfastColors.Text)
            Text("Geser atas/bawah · ketuk 2x reset", fontSize = 10.sp, color = DropfastColors.Faint)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0x16FFFFFF))
                .border(0.8.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DjKnob(
                label = "SPEED",
                readout = "${"%.2f".format(library.soundSpeed)}x",
                value = library.soundSpeed,
                min = 0.75f,
                max = 1.25f,
                defaultValue = 1.0f,
                onChange = onSetSoundSpeed,
                modifier = Modifier.weight(1f)
            )
            DjKnob(
                label = "FILTER",
                readout = filterHzReadout(library.soundFilter),
                value = library.soundFilter,
                min = 0f,
                max = 1f,
                defaultValue = 1f,
                onChange = onSetSoundFilter,
                modifier = Modifier.weight(1f)
            )
            DjKnob(
                label = "REVERB",
                readout = "${(library.soundReverb * 100).toInt()}%",
                value = library.soundReverb,
                min = 0f,
                max = 1f,
                defaultValue = 0f,
                onChange = onSetSoundReverb,
                modifier = Modifier.weight(1f)
            )
            DjKnob(
                label = "BASS",
                readout = "${library.bassStrength / 10}%",
                value = library.bassStrength.toFloat(),
                min = 0f,
                max = 1000f,
                defaultValue = 400f,
                onChange = { onSetBassBoost(true, it.toInt()) },
                modifier = Modifier.weight(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DjFxPad("Bass Boost", library.bassBoost, { onSetBassBoost(!library.bassBoost, library.bassStrength) }, Modifier.weight(1f))
            DjFxPad("Lo-Fi Tape", library.soundLofi, { onSetSoundLofi(!library.soundLofi) }, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DjFxPad("Spatial Wide", library.spatialAudio, { onSetSpatialAudio(!library.spatialAudio) }, Modifier.weight(1f))
            DjFxPad("8D Orbit", library.sound8d, { onSetSound8d(!library.sound8d) }, Modifier.weight(1f))
        }

        Spacer(Modifier.height(1.dp))
        Text("Macro awal (ubah knob bebas setelah dipilih)", fontSize = 10.sp, color = DropfastColors.Faint)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SoundStyle.entries.forEach { st ->
                val active = library.soundStyle == st
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) DropfastColors.Accent else Color(0x18FFFFFF))
                        .border(0.7.dp, if (active) DropfastColors.Accent else Color(0x28FFFFFF), CircleShape)
                        .clickable { onSetSoundStyle(st) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        st.label,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) DropfastColors.OnAccent else Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
