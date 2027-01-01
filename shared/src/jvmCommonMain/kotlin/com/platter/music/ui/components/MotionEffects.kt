package com.platter.music.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.PlatformOrbitalSatinRimCanvas
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatterHaptic
import com.platter.music.platform.PlatformLivingLightAuroraCanvas
import com.platter.music.platform.supportsAmbientImageBlur
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val HOLD_REACTION_DURATION_MS = 500L

/**
 * Press-and-hold (0.5 s) reaction button with escalating vibration, progress ring,
 * spring pop, and firework burst trigger on completion.
 */
@Composable
fun HoldReactionButton(
    isActive: Boolean,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    size: Dp = 44.dp,
    celebrateOnComplete: Boolean = true,
    onTriggered: () -> Unit,
    onBurst: () -> Unit = {},
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit,
) {
    val uiActions = LocalPlatformUiActions.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val ringStroke = remember(density) {
        Stroke(width = with(density) { 2.6.dp.toPx() }, cap = StrokeCap.Round)
    }

    val latestEnabled by rememberUpdatedState(enabled)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestCelebrate by rememberUpdatedState(celebrateOnComplete)
    val latestOnTriggered by rememberUpdatedState(onTriggered)
    val latestOnBurst by rememberUpdatedState(onBurst)

    val holdProgress = remember { Animatable(0f) }
    val popScale = remember { Animatable(1f) }
    var isHolding by remember { mutableStateOf(false) }

    val activeTint = if (isActive) activeColor else inactiveColor

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                toggleableState = if (isActive) ToggleableState.On else ToggleableState.Off
                semanticsOnClick {
                    if (latestEnabled) {
                        latestOnTriggered()
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(enabled, uiActions.isDesktop) {
                val maxDriftPx = viewConfig.touchSlop * 2.2f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    down.consume()
                    if (uiActions.isDesktop) {
                        var releasedInBounds = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                ch.consume()
                                releasedInBounds = hypot(ch.position.x - down.position.x, ch.position.y - down.position.y) <= maxDriftPx
                                break
                            }
                        }
                        if (releasedInBounds && latestEnabled) {
                            latestOnTriggered()
                            if (latestCelebrate) {
                                latestOnBurst()
                                scope.launch {
                                    popScale.snapTo(1.30f)
                                    popScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMedium),
                                    )
                                }
                            }
                        }
                        return@awaitEachGesture
                    }
                    isHolding = true
                    var committed = false

                    val holdJob = scope.launch {
                        holdProgress.snapTo(0f)
                        val animJob = launch {
                            holdProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = HOLD_REACTION_DURATION_MS.toInt(),
                                    easing = LinearEasing,
                                ),
                            )
                        }
                        val hapticJob = launch {
                            val stepMs = 38L
                            val steps = (HOLD_REACTION_DURATION_MS / stepMs).toInt().coerceAtLeast(1)
                            for (i in 1..steps) {
                                delay(stepMs)
                                val p = (i.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                                if (latestHaptics) {
                                    uiActions.vibrateHoldStep(p)
                                }
                            }
                        }
                        try {
                            animJob.join()
                        } finally {
                            hapticJob.cancel()
                            animJob.cancel()
                        }
                        if (!committed) {
                            committed = true
                            holdProgress.snapTo(0f)
                            isHolding = false
                            val shouldCelebrate = latestCelebrate
                            if (latestHaptics) {
                                if (shouldCelebrate) {
                                    uiActions.vibrateActionBurst()
                                } else {
                                    uiActions.triggerHaptic(PlatterHaptic.MEDIUM_CLICK)
                                }
                            }
                            latestOnTriggered()
                            if (shouldCelebrate) {
                                latestOnBurst()
                                launch {
                                    popScale.snapTo(1.36f)
                                    popScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.45f,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val dist = hypot(change.position.x - down.position.x, change.position.y - down.position.y)
                            if (dist > maxDriftPx) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        holdJob.cancel()
                        isHolding = false
                        if (!committed && holdProgress.value > 0f) {
                            scope.launch {
                                holdProgress.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = holdProgress.value.coerceIn(0f, 1f)
            if (p > 0.005f) {
                val strokePx = 2.6.dp.toPx()
                val pad = strokePx / 2f + 1.dp.toPx()
                drawCircle(
                    color = activeColor.copy(alpha = 0.14f * p),
                    radius = this.size.minDimension * 0.48f,
                )
                drawArc(
                    color = activeColor.copy(alpha = 0.35f + 0.65f * p),
                    startAngle = -90f,
                    sweepAngle = 360f * p,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = Size(this.size.width - pad * 2f, this.size.height - pad * 2f),
                    style = ringStroke,
                )
            }
        }
        Box(
            modifier = Modifier.graphicsLayer {
                val s = (if (isHolding) 1f + 0.22f * holdProgress.value else 1f) * popScale.value
                scaleX = s
                scaleY = s
            },
            contentAlignment = Alignment.Center,
        ) {
            icon(activeTint)
        }
    }
}

private class PrecomputedFireworkSpark(
    val cosA: Float,
    val sinA: Float,
    val speedFrac: Float,
    val sizeDp: Float,
    val gravityFrac: Float,
    val phaseLag: Float,
    val color: Color,
)

/**
 * Pink firework explosion rendered in the ambient backdrop layer behind blurred glass cards.
 */
@Composable
fun FireworkBurstOverlay(
    burstEpoch: Int,
    burstColor: Color = LikedPink,
    originPxProvider: (() -> Offset)? = null,
    onFrameTick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val sparks = remember(burstEpoch, burstColor) {
        if (burstEpoch <= 0) {
            emptyArray()
        } else {
            val warmPink = Color(0xFFFF66B8)
            val hotMagenta = Color(0xFFFF147A)
            val brightTint = lerp(burstColor, Color.White, 0.55f)
            Array(48) { i ->
                val angle = (i.toFloat() / 48f) * (2f * PI.toFloat()) + ((i % 5) - 2) * 0.045f
                val ringLayer = when {
                    i % 3 == 0 -> 1.0f
                    i % 3 == 1 -> 0.72f
                    else -> 0.44f
                }
                val mix = ((i * 29) % 10) / 9f
                PrecomputedFireworkSpark(
                    cosA = cos(angle),
                    sinA = sin(angle),
                    speedFrac = ringLayer * (0.82f + ((i * 37) % 10) * 0.03f),
                    sizeDp = if (i % 4 == 0) 13.0f else 8.5f,
                    gravityFrac = 0.06f + ((i * 19) % 7) * 0.015f,
                    phaseLag = ((i * 13) % 6) * 0.025f,
                    color = when {
                        mix < 0.34f -> brightTint
                        mix < 0.68f -> warmPink
                        else -> hotMagenta
                    },
                )
            }
        }
    }

    var lastHandledEpoch by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(1f) }
    var isBursting by remember { mutableStateOf(false) }

    LaunchedEffect(burstEpoch) {
        if (burstEpoch <= lastHandledEpoch) return@LaunchedEffect
        lastHandledEpoch = burstEpoch
        if (!animationsActive) {
            isBursting = false
            progress = 1f
            onFrameTick?.invoke()
            return@LaunchedEffect
        }
        progress = 0f
        isBursting = true
        onFrameTick?.invoke()
        try {
            val startNanos = withFrameNanos { it }
            val durationNs = 1_250_000_000f
            while (true) {
                var done = false
                withFrameNanos { now ->
                    val t = ((now - startNanos) / durationNs).coerceIn(0f, 1f)
                    progress = t
                    onFrameTick?.invoke()
                    if (t >= 1f) done = true
                }
                if (done) break
            }
            progress = 1f
        } finally {
            isBursting = false
            onFrameTick?.invoke()
        }
    }

    LaunchedEffect(animationsActive) {
        if (!animationsActive) {
            isBursting = false
            progress = 1f
        }
    }

    if (!isBursting || !animationsActive) return

    val canBlur = remember { supportsAmbientImageBlur() }
    val blurLayer = if (canBlur) rememberGraphicsLayer() else null
    var lastBlurRadiusPx by remember { mutableFloatStateOf(-1f) }
    if (blurLayer != null) {
        DisposableEffect(blurLayer) {
            onDispose { blurLayer.renderEffect = null }
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val t = progress
        if (t <= 0.001f || t >= 1f || size.width <= 1f || size.height <= 1f) return@Canvas
        val center = originPxProvider?.invoke() ?: Offset(size.width * 0.5f, size.height * 0.46f)
        val maxR = maxOf(size.width, size.height) * 0.62f

        val dpToPx = density
        val drawW = size.width
        val drawH = size.height
        val ringStroke = (22f * (1f - t * 0.4f) * dpToPx).coerceAtLeast(1f)
        val drawBurst: DrawScope.() -> Unit = {
            val flashAlpha = (1f - (t / 0.62f).coerceIn(0f, 1f)).pow(1.35f)
            if (flashAlpha > 0.01f) {
                val bloomR = (maxR * (0.22f + 0.82f * (1f - (1f - t).pow(2.8f)))).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.64f * flashAlpha),
                            burstColor.copy(alpha = 0.92f * flashAlpha),
                            Color(0xFFFF1E78).copy(alpha = 0.50f * flashAlpha),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = bloomR,
                    ),
                    center = center,
                    radius = bloomR,
                )
            }

            val waveT = (1f - (1f - t).pow(2.5f))
            val waveAlpha = (1f - t).pow(1.2f) * 0.78f
            if (waveAlpha > 0.02f) {
                val ringR = maxR * (0.08f + 0.78f * waveT)
                drawCircle(
                    color = lerp(burstColor, Color.White, 0.36f).copy(alpha = waveAlpha * 0.65f),
                    center = center,
                    radius = ringR,
                    style = Stroke(width = ringStroke),
                )
            }

            for (spark in sparks) {
                val st = ((t - spark.phaseLag) / (1f - spark.phaseLag)).coerceIn(0f, 1f)
                if (st <= 0f || st >= 1f) continue
                val ease = 1f - (1f - st).pow(2.7f)
                val prevSt = (st - 0.16f).coerceAtLeast(0f)
                val prevEase = 1f - (1f - prevSt).pow(2.7f)
                val dist = maxR * spark.speedFrac * ease
                val prevDist = maxR * spark.speedFrac * prevEase
                val gravY = drawH * spark.gravityFrac * st * st
                val prevGravY = drawH * spark.gravityFrac * prevSt * prevSt
                val head = Offset(center.x + spark.cosA * dist, center.y + spark.sinA * dist + gravY)
                val tail = Offset(center.x + spark.cosA * prevDist, center.y + spark.sinA * prevDist + prevGravY)
                val alpha = (1f - st).pow(1.25f)
                val sizePx = spark.sizeDp * dpToPx
                // Solid trail + double head disc inside the 0.35x Gaussian blur avoids 96 Brush allocs/frame.
                drawLine(
                    color = spark.color.copy(alpha = alpha * 0.62f),
                    start = tail,
                    end = head,
                    strokeWidth = sizePx * 1.9f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = spark.color.copy(alpha = alpha * 0.46f),
                    radius = sizePx * 2.8f,
                    center = head,
                )
                drawCircle(
                    color = lerp(spark.color, Color.White, 0.45f).copy(alpha = alpha * 0.85f),
                    radius = sizePx * 1.4f,
                    center = head,
                )
            }
        }

        if (blurLayer != null) {
            val blurScale = 0.35f
            val bw = (size.width * blurScale).roundToInt().coerceAtLeast(2)
            val bh = (size.height * blurScale).roundToInt().coerceAtLeast(2)
            val sx = bw.toFloat() / size.width
            val sy = bh.toFloat() / size.height
            val scaledBlurPx = (20.dp.toPx() * blurScale).coerceAtLeast(1f)
            if (blurLayer.renderEffect == null || abs(lastBlurRadiusPx - scaledBlurPx) > 0.25f) {
                blurLayer.renderEffect = BlurEffect(
                    renderEffect = null,
                    radiusX = scaledBlurPx,
                    radiusY = scaledBlurPx,
                    edgeTreatment = TileMode.Clamp,
                )
                lastBlurRadiusPx = scaledBlurPx
            }
            blurLayer.record(size = IntSize(bw, bh)) {
                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                    drawBurst()
                }
            }
            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                drawLayer(blurLayer)
            }
        } else {
            drawBurst()
        }
    }
}

/**
 * Pure-analytic, texture-free flowing light aurora & caustic field for full 60–120 FPS playback
 * without per-frame RenderEffect or backdrop blur thrashing. Valid AGSL (API 33+) and SkSL.
 */
internal const val LIVING_LIGHT_AURORA_AGSL_SHADER = """
uniform float2 u_resolution;
uniform float2 u_center;
uniform float3 u_primary;
uniform float3 u_secondary;
uniform float3 u_highlight;
uniform float u_time;
uniform float u_bass;
uniform float u_mid;
uniform float u_high;
uniform float u_bassPulse;
uniform float u_energy;
uniform float u_isDark;
uniform float u_coverWhiteness;
uniform float u_intensity;

half4 main(float2 fragCoord) {
    float minDim = max(min(u_resolution.x, u_resolution.y), 1.0);
    float2 p = (fragCoord - u_center) / minDim;
    float dist = length(p);
    float t = u_time;

    float2 c1 = float2(
        0.26 * cos(t * 0.42) + 0.08 * sin(t * 0.71),
        0.22 * sin(t * 0.35) - 0.06 * cos(t * 0.58)
    );
    float2 c2 = float2(
        -0.28 * sin(t * 0.33 + 1.4),
        0.27 * cos(t * 0.40 + 0.6)
    );
    float2 c3 = float2(
        0.22 * cos(t * 0.62 + 2.7),
        -0.24 * sin(t * 0.54 + 1.1)
    );

    float s1 = 0.30 + 0.18 * u_bass + 0.14 * u_bassPulse;
    float s2 = 0.32 + 0.16 * u_mid;
    float s3 = 0.26 + 0.15 * u_high + 0.10 * u_energy;

    float2 dv1 = p - c1;
    float2 dv2 = p - c2;
    float2 dv3 = p - c3;

    float g1 = exp(-dot(dv1, dv1) / max(s1 * s1, 0.03)) * (0.14 + 0.44 * u_bass + 0.40 * u_bassPulse);
    float g2 = exp(-dot(dv2, dv2) / max(s2 * s2, 0.03)) * (0.12 + 0.42 * u_mid);
    float g3 = exp(-dot(dv3, dv3) / max(s3 * s3, 0.03)) * (0.10 + 0.38 * u_high + 0.20 * u_energy);

    // Fluid audio-reactive silk undulation + beat-pulsing corona around the platter
    float wave1 = sin(p.x * 2.4 - p.y * 1.7 + t * 0.72 + sin(p.y * 1.9 + t * 0.46) * 0.65);
    float wave2 = cos(p.y * 2.1 + p.x * 1.5 - t * 0.60);
    float silk = smoothstep(-0.45, 0.95, 0.5 + 0.30 * wave1 + 0.22 * wave2);
    float caustic = silk * exp(-(dist * dist) * 1.05) * (0.08 + 0.24 * u_high + 0.16 * u_energy);

    float ringDelta = dist - (0.40 + 0.03 * u_bassPulse);
    float corona = exp(-(ringDelta * ringDelta) * 8.5) * (0.06 + 0.28 * u_bass + 0.30 * u_bassPulse);

    float lightModeBoost = clamp(max(1.0 - u_isDark, smoothstep(0.25, 0.75, u_coverWhiteness)), 0.0, 1.0);
    float3 pri = mix(u_primary, u_primary * 0.82, lightModeBoost * 0.35);
    float3 sec = mix(u_secondary, u_secondary * 0.82, lightModeBoost * 0.35);
    float3 hi = mix(u_highlight, mix(u_highlight, u_secondary, 0.52), lightModeBoost * 0.55);

    float3 rgb = pri * (g1 + corona * 0.75) + sec * (g2 + corona * 0.35) + hi * (g3 + caustic);
    float rawAlpha = (g1 * 0.48 + g2 * 0.44 + g3 * 0.40 + caustic * 0.44 + corona * 0.42);
    float baseScale = mix(0.84, 0.78, u_isDark);
    float scaled = rawAlpha * baseScale * u_intensity;
    float outAlpha = (scaled / (scaled + 0.85)) * 0.74;
    float weightSum = max(g1 + g2 + g3 + caustic + corona, 0.001);
    float3 normRgb = clamp(rgb / weightSum, 0.0, 1.0);
    return half4(clamp(normRgb * outAlpha, 0.0, 1.0), outAlpha);
}
"""

/**
 * Full-refresh-rate (60–120 FPS) flowing Living Light Aurora reacting smoothly to audio bands and beats.
 */
@Composable
fun LivingLightAuroraBackground(
    isPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    originPxProvider: () -> Offset,
    primaryColor: Color,
    secondaryColor: Color,
    primaryColorProvider: (() -> Color)? = null,
    secondaryColorProvider: (() -> Color)? = null,
    isDark: Boolean,
    coverWhiteness: Float,
    intensityMultiplier: Float = 1f,
    onFrameTick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val latestOriginPxProvider by rememberUpdatedState(originPxProvider)
    val latestPrimaryColor by rememberUpdatedState(primaryColor)
    val latestSecondaryColor by rememberUpdatedState(secondaryColor)
    val latestPrimaryColorProvider by rememberUpdatedState(primaryColorProvider)
    val latestSecondaryColorProvider by rememberUpdatedState(secondaryColorProvider)
    val latestIntensityMultiplier by rememberUpdatedState(intensityMultiplier.coerceIn(0f, 1f))
    val latestOnFrameTick by rememberUpdatedState(onFrameTick)

    val timeSecRef = remember { floatArrayOf(0f) }
    val bassRef = remember { floatArrayOf(0f) }
    val midRef = remember { floatArrayOf(0f) }
    val highRef = remember { floatArrayOf(0f) }
    val bassPulseRef = remember { floatArrayOf(0f) }
    val energyRef = remember { floatArrayOf(0f) }
    val intensityRef = remember { floatArrayOf(0f) }
    var hasActiveSurface by remember { mutableStateOf(false) }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(animationsActive, latestIsPlaying) {
        if (!animationsActive) {
            bassRef[0] = 0f
            midRef[0] = 0f
            highRef[0] = 0f
            bassPulseRef[0] = 0f
            energyRef[0] = 0f
            intensityRef[0] = 0f
            hasActiveSurface = false
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            if (!latestIsPlaying && intensityRef[0] < 0.008f && energyRef[0] < 0.008f) {
                bassRef[0] = 0f
                midRef[0] = 0f
                highRef[0] = 0f
                bassPulseRef[0] = 0f
                energyRef[0] = 0f
                intensityRef[0] = 0f
                hasActiveSurface = false
                break
            }
            withFrameNanos { now ->
                if (lastNanos != 0L && (now - lastNanos) < 15_000_000L) return@withFrameNanos
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now

                val rhythm = if (latestIsPlaying) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                bassRef[0] = smoothExp(bassRef[0], rhythm.bassEnergy, ratePerSec = 9.5f, dtSec = dt)
                midRef[0] = smoothExp(midRef[0], rhythm.midEnergy, ratePerSec = 10.5f, dtSec = dt)
                highRef[0] = smoothExp(highRef[0], rhythm.highEnergy, ratePerSec = 11.5f, dtSec = dt)
                bassPulseRef[0] = smoothExp(bassPulseRef[0], rhythm.bassPulse, ratePerSec = 13.0f, dtSec = dt)
                energyRef[0] = smoothExp(energyRef[0], rhythm.energy, ratePerSec = 7.5f, dtSec = dt)

                val targetIntensity = if (latestIsPlaying) latestIntensityMultiplier else 0f
                val intRate = if (targetIntensity > intensityRef[0]) 6.5f else 3.8f
                intensityRef[0] = smoothExp(intensityRef[0], targetIntensity, ratePerSec = intRate, dtSec = dt)

                val flowSpeed = 0.72f + 0.65f * energyRef[0] + 0.35f * bassPulseRef[0]
                timeSecRef[0] += dt * flowSpeed

                val active = intensityRef[0] > 0.008f || energyRef[0] > 0.008f
                if (hasActiveSurface != active) {
                    hasActiveSurface = active
                }
                if (active) {
                    frameTick++
                    latestOnFrameTick()
                }
            }
        }
    }

    if (!hasActiveSurface) return

    PlatformLivingLightAuroraCanvas(
        frameTickProvider = { frameTick },
        timeSecProvider = { timeSecRef[0] },
        bassProvider = { bassRef[0] },
        midProvider = { midRef[0] },
        highProvider = { highRef[0] },
        bassPulseProvider = { bassPulseRef[0] },
        energyProvider = { energyRef[0] },
        intensityProvider = { intensityRef[0] },
        originPxProvider = { latestOriginPxProvider() },
        primaryColorProvider = { latestPrimaryColorProvider?.invoke() ?: latestPrimaryColor },
        secondaryColorProvider = { latestSecondaryColorProvider?.invoke() ?: latestSecondaryColor },
        isDark = isDark,
        coverWhiteness = coverWhiteness,
        modifier = modifier.fillMaxSize(),
    )
}

internal fun computeAuroraHighlightColor(
    primaryColor: Color,
    secondaryColor: Color,
    isDark: Boolean,
    coverWhiteness: Float,
): Color {
    val mixed = lerp(primaryColor, secondaryColor, 0.48f)
    return if (!isDark || coverWhiteness > 0.55f) {
        lerp(mixed, primaryColor, 0.35f)
    } else {
        lerp(mixed, Color.White, 0.34f)
    }
}

@Composable
internal fun FallbackLivingLightAuroraCanvas(
    frameTickProvider: () -> Int,
    timeSecProvider: () -> Float,
    bassProvider: () -> Float,
    midProvider: () -> Float,
    highProvider: () -> Float,
    bassPulseProvider: () -> Float,
    energyProvider: () -> Float,
    intensityProvider: () -> Float,
    originPxProvider: () -> Offset,
    primaryColorProvider: () -> Color,
    secondaryColorProvider: () -> Color,
    isDark: Boolean,
    coverWhiteness: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val intensity = intensityProvider()
        if (intensity <= 0.008f || size.width <= 1f || size.height <= 1f) return@Canvas
        val primaryColor = primaryColorProvider()
        val secondaryColor = secondaryColorProvider()
        val highlightColor = computeAuroraHighlightColor(primaryColor, secondaryColor, isDark, coverWhiteness)
        val minDim = minOf(size.width, size.height)
        val center = originPxProvider()
        val t = timeSecProvider()
        val bass = bassProvider()
        val mid = midProvider()
        val high = highProvider()
        val bassPulse = bassPulseProvider()
        val energy = energyProvider()
        val alphaBase = (if (isDark) 0.42f else if (coverWhiteness > 0.55f) 0.46f else 0.42f) * intensity

        val c1 = Offset(
            center.x + minDim * (0.24f * cos(t * 0.42f)),
            center.y + minDim * (0.20f * sin(t * 0.35f)),
        )
        val r1 = (minDim * (0.36f + 0.16f * bass + 0.12f * bassPulse)).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to primaryColor.copy(alpha = (alphaBase * (0.45f + 0.52f * bassPulse)).coerceIn(0f, 0.68f)),
                0.55f to primaryColor.copy(alpha = (alphaBase * 0.22f).coerceIn(0f, 0.30f)),
                1.00f to Color.Transparent,
                center = c1,
                radius = r1,
            ),
            radius = r1,
            center = c1,
        )

        val c2 = Offset(
            center.x - minDim * (0.25f * sin(t * 0.33f + 1.4f)),
            center.y + minDim * (0.24f * cos(t * 0.40f + 0.6f)),
        )
        val r2 = (minDim * (0.36f + 0.15f * mid)).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to secondaryColor.copy(alpha = (alphaBase * (0.42f + 0.50f * mid)).coerceIn(0f, 0.64f)),
                0.55f to secondaryColor.copy(alpha = (alphaBase * 0.20f).coerceIn(0f, 0.28f)),
                1.00f to Color.Transparent,
                center = c2,
                radius = r2,
            ),
            radius = r2,
            center = c2,
        )

        val c3 = Offset(
            center.x + minDim * (0.20f * cos(t * 0.62f + 2.7f)),
            center.y - minDim * (0.22f * sin(t * 0.54f + 1.1f)),
        )
        val r3 = (minDim * (0.32f + 0.14f * high + 0.10f * energy)).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to highlightColor.copy(alpha = (alphaBase * (0.38f + 0.48f * high)).coerceIn(0f, 0.58f)),
                0.55f to highlightColor.copy(alpha = (alphaBase * 0.16f).coerceIn(0f, 0.24f)),
                1.00f to Color.Transparent,
                center = c3,
                radius = r3,
            ),
            radius = r3,
            center = c3,
        )
    }
}

private const val ORBITAL_SAMPLES = 48
private const val TWO_PI_F = (2.0 * PI).toFloat()

/**
 * Evaluates seamless circularly mirrored spectral displacement in 0..1 for an orbital ribbon
 * across bandStart..bandEnd. Guaranteed continuous at angleRad = 0 and angleRad = 2pi.
 */
internal fun sampleOrbitalRibbonDisplacement(
    spectrum: FloatArray,
    angleRad: Float,
    phaseRad: Float,
    bandStart: Int,
    bandEnd: Int,
    pulseBoost: Float,
): Float {
    if (spectrum.isEmpty()) return 0f
    val start = bandStart.coerceIn(0, spectrum.lastIndex)
    val end = bandEnd.coerceIn(start, spectrum.lastIndex)
    var wrapped = (angleRad + phaseRad) % TWO_PI_F
    if (wrapped < 0f) wrapped += TWO_PI_F
    if (abs(wrapped - TWO_PI_F) < 1e-4f) wrapped = 0f
    // Mirrored triangle wave in [0, 1] keeps angle 0 and 2π identical
    val u = abs(wrapped / PI.toFloat() - 1f).coerceIn(0f, 1f)
    val span = end - start
    val fIdx = start + u * span.toFloat()
    val lo = fIdx.toInt().coerceIn(start, end)
    val hi = (lo + 1).coerceIn(start, end)
    val t = fIdx - lo.toFloat()
    val blend = 0.5f - 0.5f * cos(t * PI.toFloat())
    val sample = spectrum[lo] + (spectrum[hi] - spectrum[lo]) * blend
    val prev = spectrum[(lo - 1).coerceAtLeast(start)]
    val next = spectrum[(hi + 1).coerceAtMost(end)]
    val smoothed = sample * 0.64f + (prev + next) * 0.18f
    if (smoothed <= 0.001f) return 0f
    val harmonic = 0.84f + 0.16f * cos(wrapped * 3f)
    return (smoothed * (0.82f + 0.38f * pulseBoost.coerceIn(0f, 1f)) * harmonic).coerceIn(0f, 1f)
}

internal fun computeOrbitalTransitionAlpha(
    swipeFraction: Float,
    swapProgress: Float,
): Float {
    val swipe = abs(swipeFraction).coerceIn(0f, 1f)
    val swapAway = if (swapProgress < 0.999f) (1f - swapProgress.coerceIn(0f, 1f)) else 0f
    val awayFactor = maxOf(swipe, swapAway).coerceIn(0f, 1f)
    val t = (awayFactor / 0.55f).coerceIn(0f, 1f)
    val smooth = t * t * (3f - 2f * t)
    return (1f - smooth).coerceIn(0f, 1f)
}

/**
 * Single-pass analytical AGSL/SkSL shader for Variant 09A (Satin Dual-Rim + Soft Tidal Bloom).
 * Fades strictly to zero before r = 1.52 so no rectangular box border appears in the 1.48x canvas.
 */
const val SATIN_DUAL_RIM_AGSL_SHADER: String = """
uniform float2 u_center;
uniform float u_discR;
uniform float u_theta;
uniform float u_bassP;
uniform float u_midP;
uniform float u_highP;
uniform float u_energy;
uniform float u_alpha;
uniform float3 u_pri;
uniform float3 u_sec;
uniform float3 u_hi;

float gauss(float x, float w) {
    float d = x / max(w, 0.0005);
    return exp(-(d * d));
}

half4 main(float2 fc) {
    float2 p = (fc - u_center) / max(u_discR, 1.0);
    float r = length(p);
    float edgeFade = 1.0 - smoothstep(1.06, 1.52, r);
    if (edgeFade <= 0.0005) return half4(0.0);

    float ang = atan(p.y, p.x);
    float3 gradCol = mix(u_pri, u_sec, 0.5 + 0.5 * cos(ang * 2.0 - u_theta));
    float3 warmHi = mix(gradCol, u_hi, 0.55);

    float bgR = r * 0.56;
    float radialBloom = exp(-bgR * bgR * (1.85 - 0.35 * u_bassP));
    float2 diagDir = float2(cos(u_theta - 0.7), sin(u_theta - 0.7));
    float2 off1 = diagDir * 0.55;
    float2 off2 = -diagDir * 0.62;
    float wash1 = exp(-dot(p - off1, p - off1) * 0.72);
    float wash2 = exp(-dot(p - off2, p - off2) * 0.68);
    float bgA = (radialBloom * (0.20 + 0.24 * u_bassP) + (wash1 * 0.10 + wash2 * 0.08) * (0.5 + 0.5 * u_midP)) * edgeFade;
    float3 dirCol = mix(u_pri, u_sec, 0.5 + 0.5 * dot(p / max(r, 0.001), diagDir));
    float3 rgb = dirCol * bgA;
    float alpha = bgA;

    float r1 = 1.012 + 0.008 * u_bassP;
    float r2 = 1.044 + 0.020 * u_bassP + 0.008 * u_midP;
    float l1 = gauss(r - r1, 0.0085) * (0.76 + 0.22 * u_bassP);
    float l2 = gauss(r - r2, 0.0055) * (0.36 + 0.26 * u_midP);
    float haze = gauss(r - (r1 + r2) * 0.5, 0.036) * (0.24 + 0.18 * u_energy);
    float rimMask = smoothstep(0.985, 1.002, r) * edgeFade;
    float3 rimC = mix(gradCol, warmHi, l1 * 0.78 + 0.12 * u_highP);
    rgb += rimC * (l1 * 0.96 + l2 * 0.72 + haze) * rimMask;
    alpha += (l1 * 0.92 + l2 * 0.58 + haze * 0.75) * rimMask;

    float effA = clamp(u_alpha, 0.0, 1.0);
    alpha = clamp(alpha, 0.0, 0.96) * effA;
    rgb = clamp(rgb * effA, 0.0, alpha);
    return half4(rgb, alpha);
}
"""

/**
 * Variant 09A Satin Dual-Rim + Soft Tidal Bloom hugging the vinyl disc edge.
 * Single-pass analytical shader on Android 13+/Desktop; lightweight Compose Canvas fallback elsewhere.
 */
@Composable
fun OrbitalSpectrumHalo(
    isPlaying: Boolean,
    visible: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    primaryColor: Color,
    secondaryColor: Color,
    isDark: Boolean,
    coverWhiteness: Float,
    discDiameterFraction: Float = 1f,
    menuFlipProgressProvider: () -> Float = { 0f },
    transitionAlphaProvider: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestVisible by rememberUpdatedState(visible)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val latestTransitionAlphaProvider by rememberUpdatedState(transitionAlphaProvider)

    val timeSecRef = remember { floatArrayOf(0f) }
    val bassPulseRef = remember { floatArrayOf(0f) }
    val midPulseRef = remember { floatArrayOf(0f) }
    val highPulseRef = remember { floatArrayOf(0f) }
    val energyRef = remember { floatArrayOf(0f) }
    val haloAlphaRef = remember { floatArrayOf(0f) }
    var hasActiveHalo by remember { mutableStateOf(false) }
    var frameTick by remember { mutableIntStateOf(0) }

    val liveAccentProvider = com.platter.music.ui.theme.LocalPlatterLiveAccentProvider.current
    val adaptedColors = remember(primaryColor, secondaryColor, isDark, coverWhiteness) {
        adaptOrbitalHaloColors(
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            darkMix = 1f,
            coverWhiteness = coverWhiteness,
        )
    }
    val brushCache = remember { OrbitalBrushCache() }

    LaunchedEffect(animationsActive, latestIsPlaying, latestVisible) {
        if (!animationsActive) {
            haloAlphaRef[0] = 0f
            energyRef[0] = 0f
            hasActiveHalo = false
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            val targetAlpha = if (latestIsPlaying && latestVisible) 1f else 0f
            if (targetAlpha == 0f && haloAlphaRef[0] < 0.006f && energyRef[0] < 0.005f) {
                haloAlphaRef[0] = 0f
                energyRef[0] = 0f
                bassPulseRef[0] = 0f
                midPulseRef[0] = 0f
                highPulseRef[0] = 0f
                hasActiveHalo = false
                break
            }
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now

                val rhythm = if (latestIsPlaying) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                bassPulseRef[0] = smoothExp(bassPulseRef[0], rhythm.bassPulse, ratePerSec = 14f, dtSec = dt)
                midPulseRef[0] = smoothExp(midPulseRef[0], rhythm.midPulse, ratePerSec = 14f, dtSec = dt)
                highPulseRef[0] = smoothExp(highPulseRef[0], rhythm.highPulse, ratePerSec = 16f, dtSec = dt)
                energyRef[0] = smoothExp(energyRef[0], rhythm.energy, ratePerSec = 9f, dtSec = dt)

                val nextAlphaTarget = (if (latestIsPlaying && latestVisible) 1f else 0f) *
                    latestTransitionAlphaProvider().coerceIn(0f, 1f)
                val alphaRate = if (nextAlphaTarget > haloAlphaRef[0]) 6.5f else 14f
                haloAlphaRef[0] = smoothExp(haloAlphaRef[0], nextAlphaTarget, ratePerSec = alphaRate, dtSec = dt)

                timeSecRef[0] = (timeSecRef[0] + dt * (0.90f + 0.50f * energyRef[0])) % (TWO_PI_F * 64f)
                val active = haloAlphaRef[0] > 0.006f
                if (hasActiveHalo != active) hasActiveHalo = active
                if (active) frameTick++
            }
        }
    }

    if (!hasActiveHalo) return

    PlatformOrbitalSatinRimCanvas(
        frameTickProvider = { frameTick },
        menuFlipProgressProvider = menuFlipProgressProvider,
        alphaProvider = { haloAlphaRef[0] },
        thetaProvider = { timeSecRef[0] },
        bassPulseProvider = { bassPulseRef[0] },
        midPulseProvider = { midPulseRef[0] },
        highPulseProvider = { highPulseRef[0] },
        energyProvider = { energyRef[0] },
        colorsProvider = {
            val liveAccent = liveAccentProvider?.invoke()
            if (liveAccent != null) {
                val lp = liveAccent.primary
                val ls = liveAccent.secondary
                val lw = liveAccent.coverWhiteness
                if (brushCache.lastLivePrimary != lp ||
                    brushCache.lastLiveSecondary != ls ||
                    abs(brushCache.lastLiveWhiteness - lw) > 0.01f
                ) {
                    val adapted = adaptOrbitalHaloColors(lp, ls, 1f, lw)
                    brushCache.cachedLiveC1 = adapted.first
                    brushCache.cachedLiveC2 = adapted.second
                    brushCache.cachedLiveC3 = adapted.third
                    brushCache.lastLivePrimary = lp
                    brushCache.lastLiveSecondary = ls
                    brushCache.lastLiveWhiteness = lw
                }
                Triple(brushCache.cachedLiveC1, brushCache.cachedLiveC2, brushCache.cachedLiveC3)
            } else {
                adaptedColors
            }
        },
        discDiameterFraction = discDiameterFraction,
        modifier = modifier,
    )
}

@Composable
internal fun FallbackOrbitalSatinRimCanvas(
    frameTickProvider: () -> Int,
    menuFlipProgressProvider: () -> Float,
    alphaProvider: () -> Float,
    thetaProvider: () -> Float,
    bassPulseProvider: () -> Float,
    midPulseProvider: () -> Float,
    highPulseProvider: () -> Float,
    energyProvider: () -> Float,
    colorsProvider: () -> Triple<Color, Color, Color>,
    discDiameterFraction: Float,
    modifier: Modifier,
) {
    val brushCache = remember { OrbitalBrushCache() }
    val density = LocalDensity.current
    val innerStroke = remember(density.density) { Stroke(width = with(density) { 1.6.dp.toPx() }) }
    val outerStroke = remember(density.density) { Stroke(width = with(density) { 1.0.dp.toPx() }) }
    val hazeStroke = remember(density.density) { Stroke(width = with(density) { 10.dp.toPx() }) }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        if (menuFlipProgressProvider().coerceIn(0f, 1f) >= 0.5f) return@Canvas
        val alpha = alphaProvider().coerceIn(0f, 1f)
        if (alpha <= 0.006f || size.width <= 1f || size.height <= 1f) return@Canvas

        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val discR = minOf(size.width, size.height) * discDiameterFraction * 0.475f
        val bassP = bassPulseProvider()
        val midP = midPulseProvider()
        val highP = highPulseProvider()
        val energy = energyProvider()
        val (c1, c2, c3) = colorsProvider()
        val center = Offset(cx, cy)
        val bloomR = (discR * 1.48f).coerceAtLeast(1f)

        if (brushCache.cx != cx ||
            brushCache.cy != cy ||
            brushCache.discR != discR ||
            brushCache.c1 != c1 ||
            brushCache.c2 != c2 ||
            brushCache.c3 != c3
        ) {
            brushCache.coronaBrush = Brush.radialGradient(
                0.00f to c1.copy(alpha = 0.28f),
                0.68f to c2.copy(alpha = 0.14f),
                1.00f to Color.Transparent,
                center = center,
                radius = bloomR,
            )
            brushCache.coreBrushes[0] = Brush.sweepGradient(
                0.00f to c1,
                0.35f to c3,
                0.65f to c2,
                1.00f to c1,
                center = center,
            )
            brushCache.glowBrushes[0] = Brush.sweepGradient(
                0.00f to c2,
                0.50f to c1,
                1.00f to c2,
                center = center,
            )
            brushCache.cx = cx
            brushCache.cy = cy
            brushCache.discR = discR
            brushCache.c1 = c1
            brushCache.c2 = c2
            brushCache.c3 = c3
        }
        val bloomAlpha = (alpha * (0.55f + 0.45f * bassP)).coerceIn(0f, 1f)
        brushCache.coronaBrush?.let { drawCircle(it, radius = bloomR, center = center, alpha = bloomAlpha) }
        val r1 = discR * (1.012f + 0.008f * bassP)
        val r2 = discR * (1.044f + 0.020f * bassP + 0.008f * midP)
        val rimBrush = brushCache.coreBrushes[0] ?: return@Canvas
        val outerBrush = brushCache.glowBrushes[0] ?: rimBrush
        drawCircle(rimBrush, radius = (r1 + r2) * 0.5f, center = center, alpha = (alpha * (0.22f + 0.16f * energy)).coerceIn(0f, 0.5f), style = hazeStroke)
        drawCircle(rimBrush, radius = r1, center = center, alpha = (alpha * (0.76f + 0.20f * bassP + 0.08f * highP)).coerceIn(0f, 0.96f), style = innerStroke)
        drawCircle(outerBrush, radius = r2, center = center, alpha = (alpha * (0.36f + 0.26f * midP)).coerceIn(0f, 0.72f), style = outerStroke)
    }
}

private class OrbitalBrushCache(
    var cx: Float = Float.NaN,
    var cy: Float = Float.NaN,
    var discR: Float = Float.NaN,
    var c1: Color = Color.Unspecified,
    var c2: Color = Color.Unspecified,
    var c3: Color = Color.Unspecified,
    var lastLivePrimary: Color = Color.Unspecified,
    var lastLiveSecondary: Color = Color.Unspecified,
    var lastLiveDarkMix: Float = Float.NaN,
    var lastLiveWhiteness: Float = Float.NaN,
    var cachedLiveC1: Color = Color.Unspecified,
    var cachedLiveC2: Color = Color.Unspecified,
    var cachedLiveC3: Color = Color.Unspecified,
    var coronaBrush: Brush? = null,
    val glowBrushes: Array<Brush?> = arrayOfNulls(3),
    val coreBrushes: Array<Brush?> = arrayOfNulls(3),
)

private fun adaptOrbitalHaloColors(
    primaryColor: Color,
    secondaryColor: Color,
    darkMix: Float,
    coverWhiteness: Float,
): Triple<Color, Color, Color> {
    val whiteRamp = ((coverWhiteness - 0.50f) / 0.15f).coerceIn(0f, 1f)
    val lightExposure = maxOf((1f - darkMix).coerceIn(0f, 1f), whiteRamp)
    val c1 = boostLightHaloColor(primaryColor, lightExposure)
    val c2 = boostLightHaloColor(secondaryColor, lightExposure)
    val whiteHighlight = 0.56f + (0.20f - 0.56f) * lightExposure
    val c3 = lerp(lerp(c1, c2, 0.5f), Color.White, whiteHighlight)
    return Triple(c1, c2, c3)
}

private fun boostLightHaloColor(color: Color, lightExposure: Float): Color {
    if (lightExposure <= 0.01f) return color
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = maxOf(r, g, b)
    val minC = minOf(r, g, b)
    val d = maxC - minC
    val l = (maxC + minC) * 0.5f
    val s = if (d < 1e-4f) 0f else d / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-4f)
    if (s < 0.08f) {
        val targetL = l.coerceIn(0.38f, 0.48f)
        val neutral = Color(targetL, targetL, targetL, color.alpha)
        return lerp(color, neutral, lightExposure)
    }
    var h = when (maxC) {
        r -> ((g - b) / d) % 6f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    if (h < 0f) h += 360f
    val targetS = maxOf(s, 0.80f).coerceIn(0f, 0.96f)
    val targetL = l.coerceIn(0.38f, 0.48f)
    val c = (1f - abs(2f * targetL - 1f)) * targetS
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = targetL - c * 0.5f
    val (rr, gg, bb) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return lerp(color, Color(rr + m, gg + m, bb + m, color.alpha), lightExposure)
}

/**
 * Shared liquid-glass motion language anchored on PlayerQueueIsland's feel.
 */
object PlatterMotion {
    val OpenSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 195f, visibilityThreshold = 0.0005f)
    val CloseSpring = spring<Float>(dampingRatio = 0.94f, stiffness = 225f, visibilityThreshold = 0.0005f)
    val PagerSnapSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f, visibilityThreshold = 0.0005f)
    val ReorderSpring = spring<IntSize>(dampingRatio = 0.92f, stiffness = 220f)
    val ExpandEnter: EnterTransition = expandVertically(
        animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f),
    ) + fadeIn(tween(200))
    val ExpandExit: ExitTransition = shrinkVertically(
        animationSpec = spring(dampingRatio = 0.94f, stiffness = 240f),
    ) + fadeOut(tween(150))
}

enum class PlatterOverlayStyle {
    /** Horizontal card push from right with swipe-right dismiss & rounded leading edge. */
    CARD_PUSH_RIGHT,

    /** Horizontal card push from left with swipe-left dismiss & rounded trailing edge. */
    CARD_PUSH_LEFT,

    /** Full-width side-by-side slide from left matching Player <-> Collection pager scrolling. */
    PAGER_SLIDE_LEFT,

    /** Full-height vertical slide matching desktop sidebar ordering (+1 down, -1 up). */
    VERTICAL_SLIDE,

    /** Island-like vertical scale/rise reveal modeled on PlayerQueueIsland. */
    ISLAND_RISE,
}

/**
 * Keeps overlay content mounted until the exit animation completes and reports live
 * reveal progress (0f = hidden, 1f = settled) for coordinated backdrop/card parallax.
 */
@Composable
fun <T : Any> PlatterLayeredOverlayHost(
    target: T?,
    style: PlatterOverlayStyle = PlatterOverlayStyle.CARD_PUSH_RIGHT,
    swipeToDismiss: Boolean = style == PlatterOverlayStyle.CARD_PUSH_RIGHT || style == PlatterOverlayStyle.CARD_PUSH_LEFT,
    dimBehind: Boolean = true,
    onProgressChanged: (Float) -> Unit = {},
    onDismissRequest: (() -> Unit)? = null,
    externalProgress: Animatable<Float, AnimationVector1D>? = null,
    verticalEnterSign: Int = 1,
    verticalExitSign: Int = 1,
    modifier: Modifier = Modifier,
    content: @Composable (value: T, triggerDismiss: () -> Unit) -> Unit,
) {
    var retained by remember { mutableStateOf<T?>(target) }
    val internalProgress = remember { Animatable(0f) }
    val progress = externalProgress ?: internalProgress
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestOnProgress by rememberUpdatedState(onProgressChanged)
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    var hostWidthPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    val dismissThresholdPx = remember(density) { with(density) { 82.dp.toPx() } }
    val edgeGrabPx = remember(density) { with(density) { 28.dp.toPx() } }
    val risePx = remember(density) { with(density) { 28.dp.toPx() } }
    var isDraggingBack by remember { mutableStateOf(false) }

    val isHorizontalSlide = style != PlatterOverlayStyle.ISLAND_RISE
    val openSpec = if (isHorizontalSlide) PlatterMotion.PagerSnapSpring else PlatterMotion.OpenSpring
    val closeSpec = if (isHorizontalSlide) PlatterMotion.PagerSnapSpring else PlatterMotion.CloseSpring
    LaunchedEffect(target != null) {
        if (target != null) {
            retained = target
            withFrameNanos { }
            progress.animateTo(1f, openSpec)
        } else if (retained != null) {
            progress.animateTo(0f, closeSpec)
            latestOnProgress(0f)
            retained = null
        }
    }

    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { progress.value }.collect { v ->
            latestOnProgress(v.coerceIn(0f, 1f))
        }
    }

    val activeValue = target ?: retained ?: return
    if (target != null) retained = target

    val triggerDismiss: () -> Unit = {
        latestOnDismiss?.invoke()
    }

    val swipeLeft = style == PlatterOverlayStyle.CARD_PUSH_LEFT || style == PlatterOverlayStyle.PAGER_SLIDE_LEFT
    val alwaysObserveInitial = style == PlatterOverlayStyle.PAGER_SLIDE_LEFT
    val minFriendsHorizSlopPx = remember(density) { with(density) { 20.dp.toPx() } }
    val swipeModifier = if (swipeToDismiss && onDismissRequest != null) {
        Modifier.pointerInput(dismissThresholdPx, edgeGrabPx, swipeLeft, alwaysObserveInitial, minFriendsHorizSlopPx) {
            val horizSlop = if (alwaysObserveInitial) {
                maxOf(viewConfiguration.touchSlop * 2.2f, minFriendsHorizSlopPx)
            } else {
                viewConfiguration.touchSlop * 1.1f
            }
            val vertBailSlop = if (alwaysObserveInitial) viewConfiguration.touchSlop * 0.9f else horizSlop
            val vertBailRatio = if (alwaysObserveInitial) 0.65f else 1.0f
            val horizTriggerRatio = if (alwaysObserveInitial) 2.2f else 1.2f
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val fromEdge = if (swipeLeft) {
                    down.position.x >= hostWidthPx - edgeGrabPx
                } else {
                    down.position.x <= edgeGrabPx
                }
                val watchInitial = fromEdge || alwaysObserveInitial
                var dragging = false
                val vel = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                while (true) {
                    val event = awaitPointerEvent(
                        if (watchInitial) PointerEventPass.Initial else PointerEventPass.Main,
                    )
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    vel.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        if (dragging) {
                            isDraggingBack = false
                            val vx = vel.calculateVelocity().x
                            val p = progress.value
                            if (shouldDismissHorizontalOverlay(p, vx, swipeLeft)) {
                                latestOnDismiss?.invoke()
                            } else {
                                scope.launch { progress.animateTo(1f, openSpec) }
                            }
                        }
                        break
                    }
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    if (!dragging) {
                        if (!watchInitial && change.isConsumed) break
                        if (abs(dy) > vertBailSlop && abs(dy) >= abs(dx) * vertBailRatio) break
                        val triggered = if (swipeLeft) {
                            dx < -horizSlop && -dx > abs(dy) * horizTriggerRatio
                        } else {
                            dx > horizSlop && dx > abs(dy) * horizTriggerRatio
                        }
                        if (triggered) {
                            dragging = true
                            isDraggingBack = true
                            change.consume()
                        }
                    } else {
                        change.consume()
                        val w = hostWidthPx.coerceAtLeast(1f)
                        val dragFrac = if (swipeLeft) -dx / w else dx / w
                        val next = (1f - dragFrac).coerceIn(0f, 1f)
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(next) }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { if (it.width > 0) hostWidthPx = it.width.toFloat() },
    ) {
        if (dimBehind) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (progress.value * 0.36f).coerceIn(0f, 0.36f)
                    }
                    .background(Color.Black),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(swipeModifier)
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    val inv = 1f - p
                    when (style) {
                        PlatterOverlayStyle.CARD_PUSH_RIGHT -> {
                            translationX = size.width * inv
                            alpha = 1f
                            clip = false
                            shadowElevation = 0f
                        }
                        PlatterOverlayStyle.CARD_PUSH_LEFT, PlatterOverlayStyle.PAGER_SLIDE_LEFT -> {
                            translationX = -size.width * inv
                            alpha = 1f
                            clip = false
                            shadowElevation = 0f
                        }
                        PlatterOverlayStyle.VERTICAL_SLIDE -> {
                            val dir = if (target != null) -verticalEnterSign else verticalExitSign
                            translationY = dir * size.height * inv
                            alpha = 1f
                            clip = false
                            shadowElevation = 0f
                        }
                        PlatterOverlayStyle.ISLAND_RISE -> {
                            alpha = p
                            val s = 0.94f + 0.06f * p
                            scaleX = s
                            scaleY = s
                            translationY = inv * risePx
                            clip = false
                            shadowElevation = 0f
                        }
                    }
                },
        ) {
            content(activeValue, triggerDismiss)
        }
    }
}

internal fun shouldDismissHorizontalOverlay(
    progress: Float,
    velocityX: Float,
    swipeLeft: Boolean,
): Boolean {
    val dismissVelocity = if (swipeLeft) velocityX < -550f else velocityX > 550f
    return progress < 0.72f || (dismissVelocity && progress < 0.95f)
}

/**
 * Mobile renders a pill drag handle; Desktop replaces it with a crisp close button.
 */
@Composable
fun SheetHandleOrDesktopClose(
    onDismiss: () -> Unit,
    handleColor: Color,
    handleWidth: Dp = 38.dp,
    modifier: Modifier = Modifier,
) {
    if (LocalPlatformUiActions.current.isDesktop) {
        Box(
            modifier = modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
        }
    } else {
        Box(
            modifier = modifier
                .width(handleWidth)
                .height(4.dp)
                .clip(CircleShape)
                .background(handleColor),
        )
    }
}
