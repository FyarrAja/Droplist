package com.dropfast.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dropfast.android.R
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

// Bespoke sleek rounded Play triangle & twin capsule Pause glyph (replaces chunky default Material icons)
@Composable
fun DropfastPlayPauseIcon(
    isPlaying: Boolean,
    color: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (isPlaying) {
            val barW = w * 0.22f
            val barH = h * 0.72f
            val gap = w * 0.19f
            val top = (h - barH) * 0.5f
            val leftX = (w - barW * 2f - gap) * 0.5f
            val r = CornerRadius(barW * 0.45f, barW * 0.45f)
            drawRoundRect(color = color, topLeft = Offset(leftX, top), size = Size(barW, barH), cornerRadius = r)
            drawRoundRect(color = color, topLeft = Offset(leftX + barW + gap, top), size = Size(barW, barH), cornerRadius = r)
        } else {
            val path = Path().apply {
                moveTo(w * 0.27f, h * 0.16f)
                lineTo(w * 0.84f, h * 0.50f)
                lineTo(w * 0.27f, h * 0.84f)
                close()
            }
            drawPath(path, color = color, style = Stroke(width = w * 0.14f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            drawPath(path, color = color)
        }
    }
}

// Refined precision close button with thin rounded-cap X inside soft glass circle
@Composable
fun DropfastCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0x20FFFFFF))
            .border(0.7.dp, Color(0x34FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.34f)) {
            val s = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)
            drawLine(DropfastColors.Text, Offset(0f, 0f), Offset(this.size.width, this.size.height), strokeWidth = s.width, cap = s.cap)
            drawLine(DropfastColors.Text, Offset(this.size.width, 0f), Offset(0f, this.size.height), strokeWidth = s.width, cap = s.cap)
        }
    }
}

@Composable
fun DropfastSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var dragging by remember { mutableStateOf(false) }
    val thumbRadius by animateDpAsState(if (dragging) 7.5.dp else 5.5.dp, spring(stiffness = 500f), label = "thumb")
    val trackHeight by animateDpAsState(if (dragging) 4.5.dp else 3.2.dp, spring(stiffness = 500f), label = "track")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                    onValueChangeFinished()
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; onValueChangeFinished() },
                    onDragCancel = { dragging = false; onValueChangeFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * span)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height * 0.5f
            val tr = trackHeight.toPx()
            val thR = thumbRadius.toPx()
            val usableW = (size.width - thR * 2f).coerceAtLeast(1f)
            val cx = thR + usableW * fraction

            drawRoundRect(Color(0x30FFFFFF), Offset(0f, cy - tr * 0.5f), Size(size.width, tr), CornerRadius(tr, tr))
            drawRoundRect(DropfastColors.Accent, Offset(0f, cy - tr * 0.5f), Size(cx, tr), CornerRadius(tr, tr))
            drawCircle(Color(0x38000000), radius = thR + 1.5f, center = Offset(cx, cy + 1f))
            drawCircle(Color.White, radius = thR, center = Offset(cx, cy))
        }
    }
}

@Composable
fun DropfastSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateDpAsState(if (checked) 21.dp else 3.dp, tween(190, easing = FastOutSlowInEasing), label = "sw-offset")
    val trackAlpha by animateFloatAsState(if (checked) 1f else 0f, tween(190), label = "sw-alpha")
    val rimBrush = Brush.verticalGradient(
        if (checked) listOf(Color(0x90FFFFFF), Color(0x28FFFFFF), Color(0x46FFFFFF))
        else listOf(Color(0x36FFFFFF), Color(0x14FFFFFF), Color(0x22FFFFFF))
    )

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(Color(0x20FFFFFF))
            .border(0.75.dp, rimBrush, CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        // Luminous frosted silver-glass active track for clear ON/OFF contrast without harsh flat white.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = trackAlpha }
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF8A92A6), Color(0xFF666E80), Color(0xFF565D6D))
                    )
                )
        )
        // Sculpted brushed-pearl thumb with subtle drop shadow & top catchlight.
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(4.dp, CircleShape, ambientColor = Color(0x77000000), spotColor = Color(0x99000000))
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        if (checked) listOf(Color(0xFFF6F7FA), Color(0xFFC8CCD6))
                        else listOf(Color(0xFFD6D8DE), Color(0xFF9EA2AD))
                    )
                )
                .border(0.6.dp, Color(0xAAFFFFFF), CircleShape)
        )
    }
}

// 120Hz critically-damped iOS 26 Liquid Glass capsule switcher.
// Zero vibration, zero recompositions during drag, live velocity stretch, and continuous per-slot highlight.
@Composable
fun GlassSegmentedControl(
    items: List<Pair<String, ImageVector?>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    solidActivePill: Boolean = false,
    hazeState: HazeState? = null,
    compactIconsOnly: Boolean = false,
    stacked: Boolean = false,
    opaqueBackground: Boolean = false
) {
    val outerPad = if (stacked) 5.dp else 4.dp
    val maxIdx = (items.size - 1).coerceAtLeast(0)
    val clampedSelected = selectedIndex.coerceIn(0, maxIdx)

    // Pure draw-phase states driven by a single critically-damped frame loop (zero layout recomposition per frame).
    val targetPos = remember { mutableFloatStateOf(clampedSelected.toFloat()) }
    val pos = remember { mutableFloatStateOf(clampedSelected.toFloat()) }
    val vel = remember { mutableFloatStateOf(0f) }
    val lift = remember { mutableFloatStateOf(0f) }
    val isHeld = remember { mutableStateOf(false) }

    LaunchedEffect(clampedSelected) {
        if (!isHeld.value) {
            targetPos.floatValue = clampedSelected.toFloat()
        }
    }

    // Continuous spring follower: sleeps at 0% CPU when settled, wakes instantly at 120Hz while held or gliding.
    LaunchedEffect(Unit) {
        var lastNs = 0L
        var liftVel = 0f
        while (isActive) {
            snapshotFlow {
                val lTarget = if (isHeld.value) 1f else 0f
                isHeld.value ||
                    abs(targetPos.floatValue - pos.floatValue) > 0.0008f ||
                    abs(vel.floatValue) > 0.004f ||
                    abs(lTarget - lift.floatValue) > 0.001f ||
                    abs(liftVel) > 0.004f
            }.first { it }

            lastNs = 0L
            while (isActive) {
                var settled = false
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 1f / 120f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                    lastNs = ns

                    val p = pos.floatValue
                    val t = targetPos.floatValue
                    val v = vel.floatValue
                    val stiffness = if (isHeld.value) 520f else 390f
                    val damping = if (isHeld.value) 42f else 33f
                    val acc = (t - p) * stiffness - v * damping
                    val nv = v + acc * dt
                    val np = p + nv * dt
                    val posSettled = abs(t - np) < 0.0008f && abs(nv) < 0.004f
                    if (posSettled) {
                        pos.floatValue = t
                        vel.floatValue = 0f
                    } else {
                        pos.floatValue = np.coerceIn(-0.08f, maxIdx + 0.08f)
                        vel.floatValue = nv
                    }

                    val lTarget = if (isHeld.value) 1f else 0f
                    val l = lift.floatValue
                    val lAcc = (lTarget - l) * 380f - liftVel * 32f
                    liftVel += lAcc * dt
                    val nl = l + liftVel * dt
                    val liftSettled = abs(lTarget - nl) < 0.001f && abs(liftVel) < 0.004f
                    if (liftSettled) {
                        lift.floatValue = lTarget
                        liftVel = 0f
                    } else {
                        lift.floatValue = nl.coerceIn(0f, 1.15f)
                    }

                    settled = !isHeld.value && posSettled && liftSettled
                }
                if (settled) break
            }
        }
    }

    val containerShape = CircleShape
    val containerMod = modifier
        .graphicsLayer {
            val l = lift.floatValue
            val sx = 1f + 0.016f * l
            val sy = 1f + 0.024f * l
            scaleX = sx
            scaleY = sy
        }
        .shadow(
            elevation = if (hazeState != null) 18.dp else 6.dp,
            shape = containerShape,
            ambientColor = Color(0x99000000),
            spotColor = Color(0xBB000000)
        )
        .height(height)
        .then(
            if (hazeState != null) {
                Modifier.liquidGlass(hazeState, containerShape, tintColor = Color(0x5A141418), blurRadius = 20.dp, rimAlpha = 0.88f, sheenAlpha = 0.14f, opaque = opaqueBackground)
            } else {
                Modifier.softGlass(containerShape, tintColor = if (opaqueBackground) Color(0xFF14141A) else Color(0x3014141A), rimAlpha = 0.72f, sheenAlpha = 0.11f)
            }
        )

    BoxWithConstraints(
        modifier = containerMod
            .padding(outerPad)
            .pointerInput(items.size, clampedSelected) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalW = size.width.toFloat().coerceAtLeast(1f)
                    val slotW = totalW / items.size.coerceAtLeast(1)
                    val toFrac = { x: Float -> ((x - slotW * 0.5f) / slotW).coerceIn(0f, maxIdx.toFloat()) }
                    val toIdx = { x: Float -> (x / slotW).toInt().coerceIn(0, maxIdx) }

                    var moved = false
                    var released = false
                    var lastX = down.position.x
                    isHeld.value = true

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                released = true
                                val targetIdx = if (moved) pos.floatValue.roundToInt().coerceIn(0, maxIdx) else toIdx(lastX)
                                isHeld.value = false
                                targetPos.floatValue = targetIdx.toFloat()
                                if (targetIdx != clampedSelected) onSelect(targetIdx)
                                break
                            }
                            if (abs(change.position.x - down.position.x) > 10f) {
                                moved = true
                                change.consume()
                            }
                            lastX = change.position.x
                            if (moved) {
                                targetPos.floatValue = toFrac(lastX)
                            }
                        }
                    } finally {
                        isHeld.value = false
                        if (!released) {
                            targetPos.floatValue = clampedSelected.toFloat()
                        }
                    }
                }
            }
    ) {
        val density = LocalDensity.current
        val slotWidth = maxWidth / items.size.coerceAtLeast(1)
        val slotWidthPx = with(density) { slotWidth.toPx() }

        // Floating specular Liquid Glass lens with velocity stretch & ambient drop shadow
        Box(
            modifier = Modifier
                .width(slotWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val p = pos.floatValue
                    val l = lift.floatValue
                    val stretch = (abs(vel.floatValue) * 0.018f).coerceAtMost(0.08f)
                    translationX = p * slotWidthPx
                    scaleX = 1f + 0.024f * l + stretch
                    scaleY = 1f + 0.075f * l - stretch * 0.2f
                    shadowElevation = (if (solidActivePill) 5f else 8f) * l
                    shape = CircleShape
                    clip = false
                }
                .clip(CircleShape)
                .then(
                    if (solidActivePill) {
                        Modifier.background(DropfastColors.Accent)
                    } else {
                        Modifier
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x40FFFFFF),
                                        Color(0x1EFFFFFF),
                                        Color(0x28FFFFFF)
                                    )
                                )
                            )
                            .border(
                                width = 0.75.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.68f),
                                        Color.White.copy(alpha = 0.12f),
                                        Color.White.copy(alpha = 0.30f)
                                    )
                                ),
                                shape = CircleShape
                            )
                    }
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, (label, icon) ->
                val activeBaseColor = if (solidActivePill) DropfastColors.OnAccent else Color.White
                if (stacked && icon != null) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val prox = (1f - abs(pos.floatValue - idx)).coerceIn(0f, 1f)
                                val sc = 1f + 0.075f * prox + 0.03f * lift.floatValue * prox
                                scaleX = sc
                                scaleY = sc
                                alpha = 0.56f + 0.44f * prox
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = label,
                            tint = if (solidActivePill && clampedSelected == idx) activeBaseColor else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = if (solidActivePill && clampedSelected == idx) activeBaseColor else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val prox = (1f - abs(pos.floatValue - idx)).coerceIn(0f, 1f)
                                val sc = 1f + 0.055f * prox + 0.025f * lift.floatValue * prox
                                scaleX = sc
                                scaleY = sc
                                alpha = if (solidActivePill) 1f else (0.56f + 0.44f * prox)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (icon != null) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (solidActivePill && clampedSelected == idx) activeBaseColor else Color(0xF5FFFFFF),
                                modifier = Modifier.size(if (compactIconsOnly) 19.dp else 16.dp)
                            )
                            if (!compactIconsOnly) Spacer(Modifier.width(5.dp))
                        }
                        if (!compactIconsOnly) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (solidActivePill && clampedSelected == idx) activeBaseColor else Color(0xF5FFFFFF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GlassNavBar(
    activeTab: Int,
    hazeState: HazeState,
    compact: Boolean = false,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSegmentedControl(
        items = listOf(
            "Home" to Icons.Rounded.Home,
            "Cari" to Icons.Rounded.Search,
            "Bareng" to Icons.Rounded.Groups,
            "Quiz" to Icons.Rounded.SportsEsports,
            "Library" to Icons.Rounded.LibraryMusic
        ),
        selectedIndex = activeTab,
        onSelect = onSelect,
        height = if (compact) 48.dp else 64.dp,
        solidActivePill = false,
        hazeState = hazeState,
        compactIconsOnly = compact,
        stacked = !compact,
        opaqueBackground = true,
        modifier = modifier.then(if (compact) Modifier.width(268.dp) else Modifier.fillMaxWidth())
    )
}

// Downsize Google CDN thumbnails for small slots and upgrade large hero/player slots to crisp 1200px.
fun thumbForSize(url: String, px: Int): String {
    if (url.isBlank() || !url.contains("googleusercontent.com")) return url
    val eqIdx = url.lastIndexOf('=')
    if (eqIdx <= 0) return url
    val base = url.substring(0, eqIdx)
    return when {
        px <= 260 -> "$base=w256-h256-l85-rj"
        px <= 560 -> "$base=w544-h544-l90-rj"
        else -> "$base=w1200-h1200-l95-rj"
    }
}

@Composable
fun ArtworkImage(
    url: String,
    size: Dp,
    cornerRadius: Dp = 10.dp,
    cropAlignment: Alignment = Alignment.Center,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx().coerceIn(64, 1200) }
    val sizedUrl = remember(url, px) { thumbForSize(url, px) }
    val req = remember(sizedUrl, px) {
        if (sizedUrl.isBlank()) null
        else ImageRequest.Builder(ctx)
            .data(sizedUrl)
            .size(px, px)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF1F1F24))
            .border(0.7.dp, Color(0x24FFFFFF), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DropfastColors.Faint.copy(alpha = 0.5f), modifier = Modifier.size(size * 0.4f))
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = cropAlignment,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
fun TopGlassHeader(
    title: String,
    subtitle: String?,
    signedIn: Boolean,
    accountPhoto: String = "",
    hazeState: HazeState,
    onOpenWallpaper: () -> Unit,
    onOpenProfile: () -> Unit,
    hasUpdateDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Image(
                painter = painterResource(R.drawable.dropfast_mark),
                contentDescription = "Dropfast",
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title.uppercase(), style = MaterialTheme.typography.headlineSmall, color = DropfastColors.Text, maxLines = 1)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .softGlass(CircleShape, tintColor = Color(0x36FFFFFF), sheenAlpha = 0.14f)
                    .clickable(onClick = onOpenWallpaper),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Wallpaper, contentDescription = "Backdrop & Wallpaper", tint = DropfastColors.Text, modifier = Modifier.size(19.dp))
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .softGlass(CircleShape, tintColor = Color(0x36FFFFFF), sheenAlpha = 0.14f)
                    .clickable(onClick = onOpenProfile),
                contentAlignment = Alignment.Center
            ) {
                if (signedIn && accountPhoto.isNotBlank()) {
                    val avCtx = LocalContext.current
                    val avReq = remember(accountPhoto) {
                        ImageRequest.Builder(avCtx)
                            .data(thumbForSize(accountPhoto, 140))
                            .size(140, 140)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(model = avReq, contentDescription = "Profil & Setelan", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                } else {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = "Profil & Setelan", tint = DropfastColors.Text, modifier = Modifier.size(21.dp))
                }
                if (hasUpdateDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(DropfastColors.Accent)
                            .border(1.dp, DropfastColors.Base, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
fun SpreadHeroCard(
    item: TrackItem,
    kicker: String,
    isCurrentPlaying: Boolean,
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(16.dp, shape, ambientColor = Color(0x88000000), spotColor = Color(0xAA000000))
            .clip(shape)
            .background(Color(0xCC121216))
            .clickable(onClick = onClick)
    ) {
        if (item.thumb.isNotBlank()) {
            val hCtx = LocalContext.current
            val washReq = remember(item.thumb) {
                ImageRequest.Builder(hCtx).data(thumbForSize(item.thumb, 128)).size(48, 48).crossfade(false).build()
            }
            AsyncImage(
                model = washReq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 0.52f; scaleX = 1.2f; scaleY = 1.2f }
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xD80D0D11),
                        0.62f to Color(0x880D0D11),
                        1f to Color(0x4A0D0D11)
                    )
                )
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    0.65.dp,
                    Brush.verticalGradient(listOf(Color(0x48FFFFFF), Color(0x12FFFFFF), Color(0x22FFFFFF))),
                    shape
                )
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (kicker.isNotBlank()) {
                    Text(
                        kicker.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = Color(0xCCDDDDE4),
                        maxLines = 1
                    )
                }
                Text(
                    item.title,
                    style = MaterialTheme.typography.displaySmall.copy(shadow = Shadow(Color(0x88000000), Offset(0f, 2f), 8f)),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    item.displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xD8E2E2E8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .shadow(10.dp, CircleShape, ambientColor = Color(0x88000000))
                        .glassButtonPill(active = true, shape = CircleShape)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    DropfastPlayPauseIcon(isPlaying = isCurrentPlaying, color = Color.White, size = 13.dp)
                    Text(
                        text = if (!item.isSong) "Buka" else if (isCurrentPlaying) "Jeda" else "Putar",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
            ArtworkImage(
                url = item.thumb,
                size = 114.dp,
                cornerRadius = 16.dp,
                modifier = Modifier.shadow(16.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x99000000), spotColor = Color(0xBB000000))
            )
        }
    }
}

// Global unclipped heart-burst channel so floating particles glide freely past rounded docks/buttons/rows.
val LocalLikeBurstHost = compositionLocalOf<((Offset) -> Unit)?> { null }

@Composable
fun LikeBurstOverlay(
    origin: Offset?,
    burstId: Int,
    modifier: Modifier = Modifier
) {
    if (origin == null || burstId == 0) return
    val burst = remember { Animatable(1f) }
    val density = LocalDensity.current
    val specs = remember {
        // Minimal 4 delicate floating hearts: (dxDp, dyDp, scale, rotDeg, delayStart)
        listOf(
            listOf(-26f, -66f, 0.72f, -12f, 0.04f),
            listOf(-8f, -92f, 0.88f, -6f, 0.00f),
            listOf(10f, -84f, 0.78f, 8f, 0.05f),
            listOf(28f, -60f, 0.64f, 13f, 0.09f)
        )
    }

    LaunchedEffect(burstId) {
        burst.snapTo(0f)
        burst.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1900, easing = CubicBezierEasing(0.16f, 0.85f, 0.30f, 1.0f))
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Expanding soft ring halo directly at button center
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = burst.value
            if (t < 0.72f) {
                val rt = (t / 0.72f).coerceIn(0f, 1f)
                drawCircle(
                    color = Color.White.copy(alpha = (1f - rt) * 0.42f),
                    radius = 12.dp.toPx() + 34.dp.toPx() * rt,
                    center = origin,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
        }
        // Unclipped floating hearts gliding upward with gentle horizontal sway & tilt
        specs.forEach { sp ->
            val dxDp = sp[0]
            val dyDp = sp[1]
            val baseScale = sp[2]
            val maxRot = sp[3]
            val delayStart = sp[4]
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        val t = burst.value
                        val local = ((t - delayStart) / (1f - delayStart)).coerceIn(0f, 1f)
                        if (t >= 1f || local <= 0f || local >= 1f) {
                            alpha = 0f
                        } else {
                            val halfPx = with(density) { 8.dp.toPx() }
                            val fadeIn = (local / 0.14f).coerceIn(0f, 1f)
                            val fadeOut = (1f - ((local - 0.35f) / 0.65f).coerceIn(0f, 1f))
                            val swayX = sin(local * Math.PI * 1.6).toFloat() * 7.5f
                            alpha = fadeIn * fadeOut * fadeOut
                            translationX = origin.x - halfPx + with(density) { (dxDp * local + swayX * local).dp.toPx() }
                            translationY = origin.y - halfPx + with(density) { (dyDp * local - 12f * local).dp.toPx() }
                            val sc = baseScale * (0.55f + 0.55f * (1f - local * 0.25f))
                            scaleX = sc
                            scaleY = sc
                            rotationZ = maxRot * local
                        }
                    }
            )
        }
    }
}

// Non-observable coordinate holder prevents every visible SongRow from recomposing during scroll!
private class OffsetRef(var value: Offset = Offset.Unspecified)

// Crisp heart button triggering the unclipped global burst overlay (zero edge clipping, zero scroll recomposition).
@Composable
fun AnimatedLikeButton(
    liked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 19.dp
) {
    val burstHost = LocalLikeBurstHost.current
    val pop = remember { Animatable(1f) }
    var prevLiked by remember { mutableStateOf(liked) }
    val centerRef = remember { OffsetRef() }

    LaunchedEffect(liked) {
        if (liked && !prevLiked) {
            val c = centerRef.value
            if (c != Offset.Unspecified) {
                burstHost?.invoke(c)
            }
            pop.snapTo(0.82f)
            pop.animateTo(1.24f, tween(160, easing = FastOutSlowInEasing))
            pop.animateTo(1.0f, spring(dampingRatio = 0.55f, stiffness = 420f))
        }
        prevLiked = liked
    }

    val tint by animateColorAsState(if (liked) Color.White else DropfastColors.Muted, tween(240), label = "like-tint")

    Box(
        modifier = modifier
            .size(38.dp)
            .onGloballyPositioned { coords ->
                centerRef.value = coords.boundsInRoot().center
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (liked) "Hapus suka" else "Sukai",
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val sc = pop.value
                    scaleX = sc
                    scaleY = sc
                }
        )
    }
}

@Composable
fun SongRow(
    item: TrackItem,
    isCurrent: Boolean = false,
    isLiked: Boolean = false,
    onClick: () -> Unit,
    onAddNext: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) Color(0x28FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            ArtworkImage(url = item.thumb, size = 50.dp, cornerRadius = 10.dp)
            if (isCurrent) {
                Box(
                    modifier = Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = DropfastColors.Text, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) Color.White else DropfastColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                listOf(item.displayArtist, item.duration).filter { it.isNotBlank() }.distinct().joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xC8D0D0DA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onToggleLike != null) {
            AnimatedLikeButton(liked = isLiked, onClick = onToggleLike, iconSize = 18.dp)
        }
        if (onAddToPlaylist != null && item.isSong) {
            IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Tambah ke playlist", tint = DropfastColors.Muted, modifier = Modifier.size(19.dp))
            }
        }
        if (onAddNext != null && item.isSong) {
            IconButton(onClick = onAddNext, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Putar berikutnya", tint = DropfastColors.Muted, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
fun SquareCard(
    item: TrackItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val artCorner = if (item.isArtist) 72.dp else 14.dp
    val artShape = RoundedCornerShape(artCorner)
    val ctx = LocalContext.current
    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(142.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (fillWidth) {
            val sizedUrl = remember(item.thumb) { thumbForSize(item.thumb, 544) }
            val req = remember(sizedUrl) {
                if (sizedUrl.isBlank()) null
                else ImageRequest.Builder(ctx).data(sizedUrl).size(544, 544).crossfade(false).build()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(artShape)
                    .background(Color(0xFF1F1F24))
                    .border(0.7.dp, Color(0x28FFFFFF), artShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DropfastColors.Faint.copy(alpha = 0.5f), modifier = Modifier.size(38.dp))
                if (req != null) {
                    AsyncImage(
                        model = req,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = if (item.isArtist) Alignment.TopCenter else Alignment.Center,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        } else {
            ArtworkImage(
                url = item.thumb,
                size = 142.dp,
                cornerRadius = artCorner,
                cropAlignment = if (item.isArtist) Alignment.TopCenter else Alignment.Center
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                item.displayArtist.ifBlank { if (item.isArtist) "Artis" else "Playlist" },
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                color = Color(0xC8CFCFD6),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SearchSkeletonList(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero top result shimmer card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0x18FFFFFF))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).dropfastShimmer())
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.32f).height(10.dp).clip(CircleShape).dropfastShimmer())
                Box(Modifier.fillMaxWidth(0.76f).height(18.dp).clip(CircleShape).dropfastShimmer())
                Box(Modifier.fillMaxWidth(0.48f).height(12.dp).clip(CircleShape).dropfastShimmer())
            }
        }
        // Song row skeletons
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0.68f, 0.54f, 0.78f, 0.60f, 0.48f, 0.72f).forEach { w ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).dropfastShimmer())
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.fillMaxWidth(w).height(14.dp).clip(CircleShape).dropfastShimmer())
                        Box(Modifier.fillMaxWidth((w * 0.62f).coerceAtLeast(0.28f)).height(11.dp).clip(CircleShape).dropfastShimmer())
                    }
                    Box(Modifier.size(20.dp).clip(CircleShape).dropfastShimmer())
                }
            }
        }
    }
}

@Composable
fun HomeSkeletonList(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(152.dp).clip(RoundedCornerShape(24.dp)).dropfastShimmer())
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(126.dp).height(20.dp).clip(CircleShape).dropfastShimmer())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(134.dp).clip(RoundedCornerShape(14.dp)).dropfastShimmer())
                        Box(Modifier.width(102.dp).height(12.dp).clip(CircleShape).dropfastShimmer())
                        Box(Modifier.width(68.dp).height(10.dp).clip(CircleShape).dropfastShimmer())
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPlayerDock(
    track: TrackItem,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    positionMs: Long,
    durationMs: Long,
    hazeState: HazeState,
    compact: Boolean = false,
    hidden: Boolean = false,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLike: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    val progress = if (hidden) 0f else (positionMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .shadow(18.dp, shape, ambientColor = Color(0x99000000), spotColor = Color(0xBB000000))
            .liquidGlass(hazeState, shape, tintColor = Color(0x74121216), blurRadius = 20.dp, rimAlpha = 0.88f, sheenAlpha = 0.14f, opaque = true)
            .pointerInput(track.videoId, hidden) {
                if (hidden) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = {
                        if (dragAccum < -120f) onNext()
                        else if (dragAccum > 120f) onPrev()
                        dragAccum = 0f
                    },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                )
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !hidden, onClick = onOpen)
            .padding(top = if (compact) 6.dp else 9.dp, bottom = if (compact) 6.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hidden) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 36.dp else 44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0x286CC0FF))
                        .border(0.8.dp, Color(0x666CC0FF), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF6CC0FF), modifier = Modifier.size(18.dp))
                }
            } else {
                Crossfade(targetState = track.thumb, animationSpec = tween(240), label = "dock-art") { thumb ->
                    ArtworkImage(url = thumb, size = if (compact) 36.dp else 44.dp, cornerRadius = 11.dp)
                }
            }
            Spacer(Modifier.width(10.dp))
            if (hidden) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mystery track", style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text, maxLines = 1)
                    Text("Jawab kuis untuk membuka", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, maxLines = 1)
                }
            } else {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith (fadeOut(tween(140)) + slideOutVertically { -it / 5 })
                    },
                    label = "dock-title",
                    modifier = Modifier.weight(1f)
                ) { t ->
                    Column {
                        Text(t.title, style = MaterialTheme.typography.bodyMedium, color = DropfastColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.displayArtist, style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (!compact && !hidden) {
                AnimatedLikeButton(liked = isLiked, onClick = onToggleLike, iconSize = 19.dp)
            }
            Box(
                modifier = Modifier
                    .size(if (compact) 34.dp else 38.dp)
                    .shadow(6.dp, CircleShape, ambientColor = Color(0x77000000))
                    .glassButtonPill(active = true, shape = CircleShape)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    DropfastPlayPauseIcon(isPlaying = isPlaying, color = Color.White, size = if (compact) 14.dp else 16.dp)
                }
            }
            if (!hidden) {
                IconButton(onClick = onNext, modifier = Modifier.size(if (compact) 32.dp else 36.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = DropfastColors.Text, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(if (hidden) "??:??" else formatMs(positionMs), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = DropfastColors.Faint)
            Box(modifier = Modifier.weight(1f).height(2.5.dp).clip(CircleShape).background(Color(0x28FFFFFF))) {
                Box(modifier = Modifier.fillMaxWidth(progress).height(2.5.dp).clip(CircleShape).background(DropfastColors.Accent))
            }
            Text(if (hidden) "??:??" else formatMs(durationMs), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = DropfastColors.Faint)
        }
    }
}

@Composable
fun UpdateAvailableBanner(
    version: String,
    busy: Boolean,
    progress: Float,
    hazeState: HazeState,
    onInstall: () -> Unit,
    onDetails: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .shadow(20.dp, shape, ambientColor = Color(0x99000000), spotColor = Color(0xBB000000))
            .liquidGlass(hazeState, shape, tintColor = Color(0x781A202E), blurRadius = 18.dp, rimAlpha = 1f, sheenAlpha = 0.18f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x2E5BA8F7))
                    .border(0.9.dp, Color(0x805BA8F7), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = Color(0xFF7BC6FF), modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (busy) "Mengunduh v$version..." else "Update tersedia · v$version",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (busy) "Sedang menyiapkan installer..." else "Fitur baru, glassmorphism & perbaikan bug.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DropfastColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0x1EFFFFFF))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, "Tutup", tint = DropfastColors.Muted, modifier = Modifier.size(15.dp))
            }
        }
        if (busy) {
            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x2AFFFFFF))) {
                Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Color(0xFF7BC6FF)))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(DropfastColors.Accent)
                        .clickable(onClick = onInstall),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Update sekarang", style = MaterialTheme.typography.labelMedium, color = DropfastColors.OnAccent)
                }
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .glassButtonPill(active = false, shape = CircleShape)
                        .clickable(onClick = onDetails)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Detail", style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }
        }
    }
}
