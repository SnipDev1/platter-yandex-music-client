package com.platter.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.dp
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBeatWaterRipplesCanvas
import com.platter.music.platform.platformAmbientBlur
import com.platter.music.platform.supportsAmbientImageBlur
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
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
            .pointerInput(enabled) {
                val maxDriftPx = viewConfig.touchSlop * 2.2f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    down.consume()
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
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

    var lastHandledEpoch by remember { mutableIntStateOf(burstEpoch) }
    var progress by remember { mutableFloatStateOf(1f) }
    var isBursting by remember { mutableStateOf(false) }

    LaunchedEffect(burstEpoch) {
        if (burstEpoch <= lastHandledEpoch) return@LaunchedEffect
        lastHandledEpoch = burstEpoch
        if (!animationsActive) {
            isBursting = false
            progress = 1f
            return@LaunchedEffect
        }
        progress = 0f
        isBursting = true
        try {
            val startNanos = withFrameNanos { it }
            val durationNs = 1_250_000_000f
            while (true) {
                var done = false
                withFrameNanos { now ->
                    val t = ((now - startNanos) / durationNs).coerceIn(0f, 1f)
                    progress = t
                    if (t >= 1f) done = true
                }
                if (done) break
            }
            progress = 1f
        } finally {
            isBursting = false
        }
    }

    LaunchedEffect(animationsActive) {
        if (!animationsActive) {
            isBursting = false
            progress = 1f
        }
    }

    if (!isBursting || !animationsActive) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(if (supportsAmbientImageBlur()) Modifier.platformAmbientBlur(14.dp) else Modifier),
    ) {
        val t = progress
        if (t <= 0.001f || t >= 1f) return@Canvas
        val center = originPxProvider?.invoke() ?: Offset(size.width * 0.5f, size.height * 0.46f)
        val maxR = maxOf(size.width, size.height) * 0.62f

        // Shockwave bloom behind blur
        val flashAlpha = (1f - (t / 0.62f).coerceIn(0f, 1f)).pow(1.35f)
        if (flashAlpha > 0.01f) {
            val bloomR = (maxR * (0.20f + 0.76f * (1f - (1f - t).pow(2.8f)))).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f * flashAlpha),
                        burstColor.copy(alpha = 0.96f * flashAlpha),
                        Color(0xFFFF1E78).copy(alpha = 0.48f * flashAlpha),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = bloomR,
                ),
                center = center,
                radius = bloomR,
            )
        }

        // Expanding shockwave ring
        val waveT = (1f - (1f - t).pow(2.5f))
        val waveAlpha = (1f - t).pow(1.2f) * 0.92f
        if (waveAlpha > 0.02f) {
            drawCircle(
                color = lerp(burstColor, Color.White, 0.42f).copy(alpha = waveAlpha),
                radius = maxR * (0.08f + 0.78f * waveT),
                center = center,
                style = Stroke(width = (22.dp * (1f - t * 0.5f)).toPx()),
            )
        }

        for (spark in sparks) {
            val st = ((t - spark.phaseLag) / (1f - spark.phaseLag)).coerceIn(0f, 1f)
            if (st <= 0f || st >= 1f) continue
            val ease = 1f - (1f - st).pow(2.7f)
            val prevSt = (st - 0.14f).coerceAtLeast(0f)
            val prevEase = 1f - (1f - prevSt).pow(2.7f)
            val dist = maxR * spark.speedFrac * ease
            val prevDist = maxR * spark.speedFrac * prevEase
            val gravY = size.height * spark.gravityFrac * st * st
            val prevGravY = size.height * spark.gravityFrac * prevSt * prevSt
            val head = Offset(center.x + spark.cosA * dist, center.y + spark.sinA * dist + gravY)
            val tail = Offset(center.x + spark.cosA * prevDist, center.y + spark.sinA * prevDist + prevGravY)
            val alpha = (1f - st).pow(1.3f)
            val sizePx = spark.sizeDp.dp.toPx()
            drawLine(
                color = spark.color.copy(alpha = alpha * 0.96f),
                start = tail,
                end = head,
                strokeWidth = sizePx * 0.95f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = spark.color.copy(alpha = alpha * 0.42f),
                radius = sizePx * 1.9f,
                center = head,
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = sizePx * 0.78f,
                center = head,
            )
        }
    }
}

internal const val MAX_WATER_RIPPLES = 7
internal const val WATER_RIPPLE_STRIDE = 3

internal fun computeWaterRippleParams(
    ringData: FloatArray,
    ringCount: Int,
    width: Float,
    height: Float,
    outParams: FloatArray,
) {
    val maxR = hypot(width * 1.65f, height * 1.65f)
    val startR = minOf(width, height) * 0.14f
    val active = ringCount.coerceIn(0, MAX_WATER_RIPPLES)
    for (i in 0 until MAX_WATER_RIPPLES) {
        val dst = i * 4
        if (i < active) {
            val src = i * WATER_RIPPLE_STRIDE
            val ease = ringData[src]
            outParams[dst] = startR + (maxR - startR) * ease
            outParams[dst + 1] = maxR * (0.07f + 0.055f * ease)
            outParams[dst + 2] = ringData[src + 1]
            outParams[dst + 3] = ringData[src + 2]
        } else {
            outParams[dst] = 0f
            outParams[dst + 1] = 0f
            outParams[dst + 2] = 0f
            outParams[dst + 3] = 0f
        }
    }
}

internal const val BEAT_RIPPLES_AGSL_SHADER = """
uniform float2 u_center;
uniform float3 u_rippleColor;
uniform float u_isDark;
uniform float4 u_ring0;
uniform float4 u_ring1;
uniform float4 u_ring2;
uniform float4 u_ring3;
uniform float4 u_ring4;
uniform float4 u_ring5;
uniform float4 u_ring6;

half4 evalRing(float dist, float4 ring) {
    if (ring.y <= 0.5 || ring.z <= 0.01) return half4(0.0);
    float rel = (dist - ring.x) / ring.y;
    if (abs(rel) >= 1.0) return half4(0.0);

    float fade = ring.z;
    float mixAmt = u_isDark > 0.5 ? ring.w : ring.w * 0.45;
    float3 baseCol = mix(u_rippleColor, float3(1.0), mixAmt);
    float crestA = fade * (u_isDark > 0.5 ? 0.24 : 0.18);
    float glintA = fade * (u_isDark > 0.5 ? 0.15 : 0.22);
    float troughA = fade * (u_isDark > 0.5 ? 0.12 : 0.05);

    float4 c0 = float4(0.0);
    float4 cTrough = float4(0.0, 0.0, 0.0, troughA);
    float4 cCrest = float4(baseCol * crestA, crestA);
    float4 cGlint = float4(float3(glintA), glintA);

    float4 res;
    if (rel < -0.36) {
        res = mix(c0, cTrough, smoothstep(-1.0, -0.36, rel));
    } else if (rel < 0.0) {
        res = mix(cTrough, cCrest, (rel + 0.36) / 0.36);
    } else if (rel < 0.24) {
        res = mix(cCrest, cGlint, rel / 0.24);
    } else {
        res = mix(cGlint, c0, smoothstep(0.24, 1.0, rel));
    }
    return half4(res);
}

half4 overPremul(half4 src, half4 dst) {
    return src + dst * (1.0 - src.a);
}

half4 main(float2 fragCoord) {
    float dist = length(fragCoord - u_center);
    half4 acc = half4(0.0);
    acc = overPremul(evalRing(dist, u_ring0), acc);
    acc = overPremul(evalRing(dist, u_ring1), acc);
    acc = overPremul(evalRing(dist, u_ring2), acc);
    acc = overPremul(evalRing(dist, u_ring3), acc);
    acc = overPremul(evalRing(dist, u_ring4), acc);
    acc = overPremul(evalRing(dist, u_ring5), acc);
    acc = overPremul(evalRing(dist, u_ring6), acc);
    return acc;
}
"""

private class WaterRippleRing(
    var ageSec: Float = 0f,
    val durationSec: Float,
    val strength: Float,
    val colorMix: Float,
)

/**
 * Soft blurred water-like concentric ripples radiating smoothly across the background in rhythm with the music.
 */
@Composable
fun BeatWaterRipplesBackground(
    isPlaying: Boolean,
    beatProvider: () -> Float,
    energyProvider: () -> Float,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestBeatProvider by rememberUpdatedState(beatProvider)
    val latestEnergyProvider by rememberUpdatedState(energyProvider)
    val latestOriginPxProvider by rememberUpdatedState(originPxProvider)

    val rings = remember { mutableListOf<WaterRippleRing>() }
    val ringData = remember { FloatArray(MAX_WATER_RIPPLES * WATER_RIPPLE_STRIDE) }
    val ringCountRef = remember { intArrayOf(0) }
    var hasActiveRings by remember { mutableStateOf(false) }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(animationsActive, latestIsPlaying) {
        if (!animationsActive) {
            rings.clear()
            ringCountRef[0] = 0
            hasActiveRings = false
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var prevBeat = 0f
        var sinceLastSpawnSec = 10f
        while (true) {
            if (!latestIsPlaying && rings.isEmpty()) {
                ringCountRef[0] = 0
                hasActiveRings = false
                break
            }
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now
                sinceLastSpawnSec += dt

                if (latestIsPlaying) {
                    val beat = latestBeatProvider().coerceIn(0f, 1f)
                    val energy = latestEnergyProvider().coerceIn(0f, 1f)
                    val isPeak = beat > 0.24f && (beat - prevBeat) > 0.055f && sinceLastSpawnSec >= 0.30f
                    val isPulseFallback = sinceLastSpawnSec >= 1.85f && (energy > 0.04f || beat > 0.08f)
                    if (isPeak || isPulseFallback) {
                        val strength = (0.40f + 0.58f * maxOf(beat, energy)).coerceIn(0.35f, 1f)
                        rings.add(
                            WaterRippleRing(
                                ageSec = 0f,
                                durationSec = 3.4f + (1f - strength) * 0.8f,
                                strength = strength,
                                colorMix = (rings.size % 3) * 0.14f,
                            ),
                        )
                        if (rings.size > MAX_WATER_RIPPLES) rings.removeAt(0)
                        sinceLastSpawnSec = 0f
                    }
                    prevBeat = beat
                }

                for (i in rings.lastIndex downTo 0) {
                    val r = rings[i]
                    r.ageSec += dt
                    if (r.ageSec >= r.durationSec) {
                        rings.removeAt(i)
                    }
                }
                val count = rings.size.coerceAtMost(MAX_WATER_RIPPLES)
                ringCountRef[0] = count
                for (i in 0 until count) {
                    val ring = rings[i]
                    val t = (ring.ageSec / ring.durationSec).coerceIn(0f, 1f)
                    val ease = 1f - (1f - t).pow(2.15f)
                    val fade = sin(t * PI.toFloat()).coerceIn(0f, 1f) * (1f - t * 0.30f) * ring.strength
                    val dst = i * WATER_RIPPLE_STRIDE
                    ringData[dst] = ease
                    ringData[dst + 1] = fade
                    ringData[dst + 2] = ring.colorMix
                }
                val nonEmpty = count > 0
                if (hasActiveRings != nonEmpty) {
                    hasActiveRings = nonEmpty
                }
                if (nonEmpty) {
                    frameTick++
                }
            }
        }
    }

    if (!hasActiveRings) return

    PlatformBeatWaterRipplesCanvas(
        ringDataProvider = { ringData },
        ringCountProvider = { ringCountRef[0] },
        frameTickProvider = { frameTick },
        originPxProvider = { latestOriginPxProvider() },
        rippleColor = rippleColor,
        isDark = isDark,
        modifier = modifier.fillMaxSize(),
    )
}

@Composable
internal fun FallbackBeatWaterRipplesCanvas(
    ringDataProvider: () -> FloatArray,
    ringCountProvider: () -> Int,
    frameTickProvider: () -> Int,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val ringParams = remember { FloatArray(MAX_WATER_RIPPLES * 4) }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val count = ringCountProvider().coerceIn(0, MAX_WATER_RIPPLES)
        if (count <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
        val center = originPxProvider()
        computeWaterRippleParams(ringDataProvider(), count, size.width, size.height, ringParams)

        for (i in 0 until count) {
            val p = i * 4
            val radius = ringParams[p]
            val band = ringParams[p + 1]
            val fade = ringParams[p + 2]
            val colorMix = ringParams[p + 3]
            if (fade <= 0.01f || band <= 0.5f) continue

            val innerR = (radius - band).coerceAtLeast(0f)
            val outerR = (radius + band).coerceAtLeast(1f)
            val baseCol = lerp(rippleColor, Color.White, if (isDark) colorMix else colorMix * 0.45f)

            val sInner = (innerR / outerR).coerceIn(0f, 0.90f)
            val sTrough = ((radius - band * 0.36f) / outerR).coerceIn(sInner + 0.01f, 0.94f)
            val sCrest = (radius / outerR).coerceIn(sTrough + 0.01f, 0.97f)
            val sGlint = ((radius + band * 0.24f) / outerR).coerceIn(sCrest + 0.01f, 0.99f)

            val crestAlpha = fade * (if (isDark) 0.24f else 0.18f)
            val glintAlpha = fade * (if (isDark) 0.15f else 0.22f)
            val troughAlpha = fade * (if (isDark) 0.12f else 0.05f)

            val ringWidth = (outerR - innerR).coerceAtLeast(1f)
            val ringMidR = ((innerR + outerR) * 0.5f).coerceAtLeast(ringWidth * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to Color.Transparent,
                    sInner to Color.Transparent,
                    sTrough to Color.Black.copy(alpha = troughAlpha),
                    sCrest to baseCol.copy(alpha = crestAlpha),
                    sGlint to Color.White.copy(alpha = glintAlpha),
                    1.00f to Color.Transparent,
                    center = center,
                    radius = outerR,
                ),
                radius = ringMidR,
                center = center,
                style = Stroke(width = ringWidth),
            )
        }
    }
}
