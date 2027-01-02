package com.dropfast.android.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dropfast.android.model.BackdropMode
import dev.chrisbanes.haze.HazeState
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

// Luxurious low-friction momentum scroll matching iOS fluid deceleration (zero GPU overhead).
@Composable
fun rememberDropfastFling(): FlingBehavior {
    val decay = remember { exponentialDecay<Float>(frictionMultiplier = 0.62f) }
    return remember(decay) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                if (kotlin.math.abs(initialVelocity) <= 1f) return initialVelocity
                var velocityLeft = initialVelocity
                var lastValue = 0f
                androidx.compose.animation.core.AnimationState(
                    initialValue = 0f,
                    initialVelocity = initialVelocity
                ).animateDecay(decay) {
                    val delta = value - lastValue
                    val consumed = scrollBy(delta)
                    lastValue = value
                    velocityLeft = this.velocity
                    if (kotlin.math.abs(delta - consumed) > 0.5f) cancelAnimation()
                }
                return velocityLeft
            }
        }
    }
}

// Luminous frosted brushed-silver action pill (bright, refined Liquid Glass — neither stark flat white nor too dark).
fun Modifier.glassButtonPill(
    active: Boolean,
    shape: Shape = androidx.compose.foundation.shape.CircleShape
): Modifier = if (active) {
    this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(Color(0xFF7B8090), Color(0xFF565B6A), Color(0xFF474B58))
            )
        )
        .border(
            width = 0.9.dp,
            brush = Brush.verticalGradient(
                listOf(Color(0xD4FFFFFF), Color(0x40FFFFFF), Color(0x64FFFFFF))
            ),
            shape = shape
        )
} else {
    this
        .clip(shape)
        .background(Color(0x28FFFFFF))
        .border(
            width = 0.65.dp,
            brush = Brush.verticalGradient(
                listOf(Color(0x44FFFFFF), Color(0x16FFFFFF), Color(0x24FFFFFF))
            ),
            shape = shape
        )
}

// Smooth GPU diagonal shimmer sweep for loading skeletons (zero spinner slop).
fun Modifier.dropfastShimmer(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1280, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer-x"
    )
    this.drawWithCache {
        val baseColor = Color(0x16FFFFFF)
        val highlight = Color(0x32FFFFFF)
        val width = size.width.coerceAtLeast(1f)
        val height = size.height.coerceAtLeast(1f)
        onDrawWithContent {
            val startX = width * progress
            val brush = Brush.linearGradient(
                colors = listOf(baseColor, highlight, baseColor),
                start = Offset(startX - width * 0.45f, 0f),
                end = Offset(startX + width * 0.45f, height * 0.65f)
            )
            drawRect(brush = brush)
        }
    }
}

// Zero-heat translucent frosted Liquid Glass (eliminates heavy live RenderEffect blur passes on every scroll frame).
fun Modifier.liquidGlass(
    hazeState: HazeState,
    shape: Shape,
    tintColor: Color = DropfastColors.GlassBar,
    blurRadius: Dp = 12.dp,
    rimAlpha: Float = 1f,
    sheenAlpha: Float = 0.14f,
    opaque: Boolean = false
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                if (opaque) Color(0xFF24242E) else Color(0x8824242E),
                tintColor.copy(alpha = if (opaque) 1f else 0.56f),
                if (opaque) Color(0xFF121218) else Color(0x98121218)
            )
        )
    )
    .drawWithCache {
        val sheenBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.White.copy(alpha = sheenAlpha * 0.14f),
                Color.Transparent,
                Color.White.copy(alpha = sheenAlpha * 0.22f)
            )
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush = sheenBrush)
        }
    }
    .border(
        width = 0.65.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.48f * rimAlpha).coerceIn(0f, 1f)),
                Color.White.copy(alpha = (0.10f * rimAlpha).coerceIn(0f, 1f)),
                Color.White.copy(alpha = (0.22f * rimAlpha).coerceIn(0f, 1f))
            )
        ),
        shape = shape
    )

// Zero-blur translucent frosted glass for in-screen cards/buttons over already-blurred backdrops (huge FPS boost).
fun Modifier.softGlass(
    shape: Shape,
    tintColor: Color = Color(0x52141419),
    rimAlpha: Float = 1f,
    sheenAlpha: Float = 0.10f
): Modifier = this
    .clip(shape)
    .background(tintColor)
    .drawWithCache {
        val sheenBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.White.copy(alpha = sheenAlpha * 0.12f),
                Color.Transparent,
                Color.White.copy(alpha = sheenAlpha * 0.18f)
            )
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush = sheenBrush)
        }
    }
    .border(
        width = 0.65.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.34f * rimAlpha).coerceIn(0f, 1f)),
                Color.White.copy(alpha = (0.08f * rimAlpha).coerceIn(0f, 1f)),
                Color.White.copy(alpha = (0.16f * rimAlpha).coerceIn(0f, 1f))
            )
        ),
        shape = shape
    )

fun Modifier.pressScale(pressedScale: Float = 0.97f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "press-scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

fun backdropMotionLabel(mode: BackdropMode): String = when (mode) {
    BackdropMode.ARTWORK -> "Breath glow"
    BackdropMode.AURORA -> "Aurora ribbon"
    BackdropMode.OCEAN -> "Wave swell"
    BackdropMode.ROSE -> "Rose bloom"
    BackdropMode.GRAPHITE -> "Metallic sheen"
    BackdropMode.IMAGE -> "Smart parallax"
}

@Composable
fun LiquidBackdrop(
    mode: BackdropMode,
    artworkUrl: String,
    customImagePath: String,
    dim: Float,
    blurWallpaper: Boolean,
    animate: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val safeDim = dim.coerceIn(0.08f, 0.80f)
    // Only spin Choreographer when music is actually playing, and read State<Float> in draw/layer phase (0 recompositions/sec).
    val motionAmpState = animateFloatAsState(
        targetValue = if (animate && isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "bg-amp"
    )
    val cycleMs = when (mode) {
        BackdropMode.ARTWORK -> 26000
        BackdropMode.AURORA -> 24000
        BackdropMode.OCEAN -> 22000
        BackdropMode.ROSE -> 26000
        BackdropMode.GRAPHITE -> 20000
        BackdropMode.IMAGE -> 24000
    }
    val runTransition = animate && isPlaying
    val zeroPhase = remember { mutableFloatStateOf(0f) }
    val phaseState: State<Float> = if (runTransition) {
        val infinite = rememberInfiniteTransition(label = "backdrop")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
    } else zeroPhase

    Box(modifier = modifier.fillMaxSize().background(DropfastColors.Panel)) {
        when (mode) {
            BackdropMode.ARTWORK -> {
                if (artworkUrl.isNotBlank()) {
                    Crossfade(targetState = artworkUrl, animationSpec = tween(500), label = "art-bg") { url ->
                        val artCtx = LocalContext.current
                        // 48x48 bilinear upscale produces a smooth ambient wash with 0ms RenderEffect blur GPU cost.
                        val washReq = remember(url) {
                            ImageRequest.Builder(artCtx).data(thumbForSize(url, 128)).size(48, 48).crossfade(false).build()
                        }
                        AsyncImage(
                            model = washReq,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val ph = phaseState.value
                                    val amp = motionAmpState.value
                                    val s = 1.12f + 0.03f * sin(ph) * amp
                                    scaleX = s
                                    scaleY = s
                                    translationX = 14f * cos(ph) * amp
                                }
                        )
                    }
                } else {
                    AmbientOrbsBackdrop(
                        bgColors = listOf(Color(0xFF172C34), Color(0xFF141822), Color(0xFF0B0B0D)),
                        orbA = Color(0xFF28D4B8),
                        orbB = Color(0xFFE89B54),
                        phaseState = phaseState,
                        motionKind = 0
                    )
                }
            }
            BackdropMode.AURORA -> AmbientOrbsBackdrop(
                bgColors = listOf(Color(0xFF124E56), Color(0xFF163A4C), Color(0xFF0E1E2E), Color(0xFF3E2D22)),
                orbA = Color(0xFF28D4B8),
                orbB = Color(0xFFE89B54),
                phaseState = phaseState,
                motionKind = 0
            )
            BackdropMode.OCEAN -> AmbientOrbsBackdrop(
                bgColors = listOf(Color(0xFF103868), Color(0xFF1A5A84), Color(0xFF0A1A30), Color(0xFF12425C)),
                orbA = Color(0xFF3CA4F0),
                orbB = Color(0xFF28D8E0),
                phaseState = phaseState,
                motionKind = 1
            )
            BackdropMode.ROSE -> AmbientOrbsBackdrop(
                bgColors = listOf(Color(0xFF68243E), Color(0xFF4C2C54), Color(0xFF161224), Color(0xFF623A26)),
                orbA = Color(0xFFD85A88),
                orbB = Color(0xFFE8925C),
                phaseState = phaseState,
                motionKind = 2
            )
            BackdropMode.GRAPHITE -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF26262B), Color(0xFF1A1A1E), Color(0xFF101012), Color(0xFF16161A))
                        )
                    )
            ) {
                if (runTransition) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ph = phaseState.value
                        val sheenX = size.width * (0.5f + 0.45f * sin(ph))
                        val r = maxOf(size.width, size.height) * 0.65f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.08f * motionAmpState.value), Color.Transparent),
                                center = Offset(sheenX, size.height * 0.25f),
                                radius = r
                            ),
                            center = Offset(sheenX, size.height * 0.25f),
                            radius = r
                        )
                    }
                }
            }
            BackdropMode.IMAGE -> {
                val file = File(customImagePath)
                if (customImagePath.isNotBlank() && file.exists()) {
                    val ctx = LocalContext.current
                    val fileStamp = remember(customImagePath) { file.lastModified() }
                    val fileReq = remember(customImagePath, fileStamp) {
                        ImageRequest.Builder(ctx)
                            .data(file)
                            .memoryCacheKey("${file.absolutePath}:$fileStamp")
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = fileReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val ph = phaseState.value
                                val amp = motionAmpState.value
                                val s = if (!blurWallpaper) 1.05f + 0.018f * sin(ph) * amp else 1.0f
                                scaleX = s
                                scaleY = s
                                translationX = if (!blurWallpaper) 12f * sin(ph * 0.7f) * amp else 0f
                                translationY = if (!blurWallpaper) 18f * cos(ph) * amp else 0f
                            }
                            .then(if (blurWallpaper) Modifier.blur(18.dp) else Modifier)
                    )
                } else {
                    AmbientOrbsBackdrop(
                        bgColors = listOf(Color(0xFF172C34), Color(0xFF141822), Color(0xFF0B0B0D)),
                        orbA = Color(0xFF28D4B8),
                        orbB = Color(0xFFE89B54),
                        phaseState = phaseState,
                        motionKind = 0
                    )
                }
            }
        }

        // Protective top/bottom edge scrims keep middle wallpaper crisp while giving header & floating glass clean contrast.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xB807070A),
                        0.15f to Color(0x0E0E10).copy(alpha = (safeDim * 0.45f).coerceIn(0.06f, 0.58f)),
                        0.55f to Color(0x0E0E10).copy(alpha = (safeDim * 0.58f).coerceIn(0.08f, 0.66f)),
                        0.84f to Color(0x0A0A0C).copy(alpha = (safeDim + 0.18f).coerceIn(0.28f, 0.86f)),
                        1.0f to Color(0xEA060609)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.055f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.02f))
                    )
                )
        )
    }
}

@Composable
private fun AmbientOrbsBackdrop(
    bgColors: List<Color>,
    orbA: Color,
    orbB: Color,
    phaseState: State<Float>,
    motionKind: Int = 0
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(bgColors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val phase = phaseState.value
            val r = maxOf(size.width, size.height) * 0.56f
            val (c1, c2) = when (motionKind) {
                // Ocean wave swell: wider horizontal tide drift
                1 -> Offset(
                    x = size.width * (0.28f + 0.24f * sin(phase)),
                    y = size.height * (0.34f + 0.06f * cos(phase * 2f))
                ) to Offset(
                    x = size.width * (0.72f - 0.22f * sin(phase)),
                    y = size.height * (0.68f + 0.07f * sin(phase * 2f))
                )
                // Rose bloom: slow vertical breathing lift
                2 -> Offset(
                    x = size.width * (0.30f + 0.08f * cos(phase)),
                    y = size.height * (0.26f + 0.20f * sin(phase))
                ) to Offset(
                    x = size.width * (0.74f + 0.08f * sin(phase)),
                    y = size.height * (0.74f - 0.18f * sin(phase))
                )
                // Aurora ribbon: smooth diagonal lissajous drift
                else -> Offset(
                    x = size.width * (0.26f + 0.18f * sin(phase)),
                    y = size.height * (0.28f + 0.14f * cos(phase))
                ) to Offset(
                    x = size.width * (0.76f + 0.16f * cos(phase * 0.8f)),
                    y = size.height * (0.68f + 0.14f * sin(phase))
                )
            }
            drawCircle(
                brush = Brush.radialGradient(listOf(orbA.copy(alpha = 0.36f), Color.Transparent), center = c1, radius = r),
                center = c1,
                radius = r
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(orbB.copy(alpha = 0.28f), Color.Transparent), center = c2, radius = r * 0.9f),
                center = c2,
                radius = r * 0.9f
            )
        }
    }
}
