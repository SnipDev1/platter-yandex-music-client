package com.platter.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformFireOverlay
import com.platter.music.platform.PlatformVinylRimFireRing
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

val LikedPink = Color(0xFFFF4D8D)

@Composable
fun LikeHeartButton(
    isLiked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.size(36.dp),
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
            tint = if (isLiked) LikedPink else colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

enum class FireStyle {
    POPULAR_RED,
    PERSONAL_BLUE,
    BOTH_MIXED,
}

fun resolveFireStyle(
    isPopular: Boolean,
    isPersonalTop: Boolean,
): FireStyle? = when {
    isPopular && isPersonalTop -> FireStyle.BOTH_MIXED
    isPersonalTop -> FireStyle.PERSONAL_BLUE
    isPopular -> FireStyle.POPULAR_RED
    else -> null
}

private val ZeroPulseAlphaState: State<Float> = mutableFloatStateOf(0f)

val LocalLikedPulseAlpha = staticCompositionLocalOf<State<Float>> { ZeroPulseAlphaState }

@Composable
fun rememberSharedLikedPulseAlphaState(): State<Float> {
    if (!LocalPlatterAnimationsActive.current) return ZeroPulseAlphaState
    val transition = rememberInfiniteTransition(label = "likedPulseShared")
    return transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "likedPulseAlpha",
    )
}

internal fun smoothExp(current: Float, target: Float, ratePerSec: Float, dtSec: Float): Float {
    val factor = 1f - exp((-ratePerSec * dtSec.coerceIn(0f, 0.05f)).toDouble()).toFloat()
    return current + (target - current) * factor
}

/**
 * Returns an animating [State]<Float> in [0.22..0.72] for liked borders/tints so callers can
 * sample [State.value] exclusively during the draw phase without per-frame recompositions.
 */
@Composable
fun rememberLikedPulseAlphaState(enabled: Boolean): State<Float> {
    if (!enabled || !LocalPlatterAnimationsActive.current) return ZeroPulseAlphaState
    return LocalLikedPulseAlpha.current
}

/**
 * Draws a pulsing liked border (and optional subtle fill tint) during the Canvas/draw phase so
 * animated list/card borders never trigger per-frame Compose recompositions.
 */
fun Modifier.likedPulseBorderAndTint(
    enabled: Boolean,
    alphaState: State<Float>,
    cornerRadius: Dp,
    borderWidth: Dp,
    tintAlphaFactor: Float = 0f,
): Modifier = if (!enabled) {
    this
} else {
    drawWithContent {
        val pulseAlpha = alphaState.value
        val radiusPx = cornerRadius.toPx()
        if (tintAlphaFactor > 0f) {
            drawRoundRect(
                color = LikedPink.copy(alpha = pulseAlpha * tintAlphaFactor),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
        }
        drawContent()
        val strokePx = borderWidth.toPx()
        val half = strokePx / 2f
        val innerRadius = (radiusPx - half).coerceAtLeast(0f)
        drawRoundRect(
            color = LikedPink.copy(alpha = pulseAlpha),
            topLeft = Offset(half, half),
            size = Size(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = (size.height - strokePx).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(innerRadius, innerRadius),
            style = Stroke(width = strokePx),
        )
    }
}

private data class HeartParticleSpec(
    val xFrac: Float,
    val speed: Float,
    val phase: Float,
    val sizeDp: Float,
    val swayDp: Float,
    val swayFreq: Float,
    val maxTiltDeg: Float,
    val peakAlpha: Float,
)

/**
 * Calm floating pink hearts rising softly and gently pulsing with the live beat.
 */
@Composable
fun FloatingHeartsOverlay(
    modifier: Modifier = Modifier,
    heartCount: Int = 8,
    intensity: Float = 0.85f,
    beatProvider: () -> Float = { 0f },
) {
    val particles = remember(heartCount) {
        List(heartCount) { i ->
            val seed = (i * 37 + 13) % 100
            HeartParticleSpec(
                xFrac = 0.08f + ((i + 0.5f) / heartCount.coerceAtLeast(1)) * 0.84f,
                speed = 0.075f + (seed % 6) * 0.009f,
                phase = (i * 0.6180339f) % 1f,
                sizeDp = 8.5f + (seed % 5) * 1.8f,
                swayDp = 3.5f + (seed % 4) * 1.2f,
                swayFreq = 1.05f + (seed % 3) * 0.22f,
                maxTiltDeg = if (i % 2 == 0) 9f else -9f,
                peakAlpha = (0.11f + (seed % 4) * 0.025f),
            )
        }
    }

    val heartPath = remember {
        Path().apply {
            moveTo(0f, -0.24f)
            cubicTo(-0.34f, -0.64f, -1.0f, -0.22f, -1.0f, 0.22f)
            cubicTo(-1.0f, 0.56f, -0.52f, 0.84f, 0f, 1.0f)
            cubicTo(0.52f, 0.84f, 1.0f, 0.56f, 1.0f, 0.22f)
            cubicTo(1.0f, -0.22f, 0.34f, -0.64f, 0f, -0.24f)
            close()
        }
    }

    val animationsActive = LocalPlatterAnimationsActive.current
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothedBeat by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        val startNanos = System.nanoTime()
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                timeSec = ((nanos - startNanos) / 1_000_000_000.0).toFloat()
                val rawBeat = beatProvider().coerceIn(0f, 1f)
                val rate = if (rawBeat > smoothedBeat) 32f else 6.5f
                smoothedBeat = smoothExp(smoothedBeat, rawBeat, ratePerSec = rate, dtSec = dt)
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = timeSec
        val beat = smoothedBeat
        val beatScale = 1f + beat * 0.18f
        val beatAlpha = 1f + beat * 0.42f
        particles.forEach { p ->
            val life = (p.phase + t * p.speed) % 1f
            val fadeIn = (life / 0.20f).coerceIn(0f, 1f)
            val fadeOut = ((1f - life) / 0.28f).coerceIn(0f, 1f)
            val alpha = (fadeIn * fadeOut * p.peakAlpha * intensity * beatAlpha).coerceIn(0f, 0.42f)
            if (alpha <= 0.008f) return@forEach

            val cx = w * p.xFrac + sin(t * p.swayFreq + p.phase * 6.28f) * p.swayDp.dp.toPx()
            val cy = h * (1.06f - life * 1.14f)
            val halfSize = (p.sizeDp.dp.toPx() * (0.85f + 0.18f * life) * beatScale) * 0.5f
            val tilt = sin(t * p.swayFreq * 0.8f + p.phase * 4f) * p.maxTiltDeg

            withTransform({
                translate(left = cx, top = cy)
                rotate(degrees = tilt, pivot = Offset.Zero)
                scale(scaleX = halfSize, scaleY = halfSize, pivot = Offset.Zero)
            }) {
                drawPath(
                    path = heartPath,
                    color = LikedPink.copy(alpha = alpha),
                )
            }
        }
    }
}

/**
 * Calm audio-reactive animated flame overlay supporting Red (popular) and Blue (personal top).
 */
@Composable
fun RealisticFireOverlay(
    modifier: Modifier = Modifier,
    style: FireStyle = FireStyle.POPULAR_RED,
    energyProvider: () -> Float = { 0f },
    subtle: Boolean = false,
    featherBottom: Boolean = true,
    edgeToEdge: Boolean = false,
    circularOverflow: Boolean = false,
    animate: Boolean = true,
) {
    when {
        !animate -> StaticFireGlowOverlay(
            modifier = modifier,
            style = style,
            subtle = subtle,
            featherBottom = featherBottom,
        )
        else -> PlatformFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
            circularOverflow = circularOverflow,
        )
    }
}

@Composable
private fun StaticFireGlowOverlay(
    modifier: Modifier,
    style: FireStyle,
    subtle: Boolean,
    featherBottom: Boolean,
) {
    val scale = if (subtle) 0.72f else 1.0f
    if (style == FireStyle.BOTH_MIXED) {
        Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.44f to Color.Transparent,
                    0.78f to Color(0x66FF4D2A).copy(alpha = 0.44f * scale),
                    0.96f to Color(0x9938B6FF).copy(alpha = 0.72f * scale),
                    1.00f to if (featherBottom) Color(0x4438B6FF).copy(alpha = 0.36f * scale) else Color(0x9938B6FF).copy(alpha = 0.72f * scale),
                ),
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    0.00f to Color.Transparent,
                    0.12f to Color(0x88FF4518).copy(alpha = 0.36f * scale),
                    0.50f to Color.Transparent,
                    0.88f to Color(0x8829A8FF).copy(alpha = 0.36f * scale),
                    1.00f to Color.Transparent,
                ),
            )
        }
        return
    }
    val midColor = if (style == FireStyle.PERSONAL_BLUE) Color(0x702979FF) else Color(0x70FF3D1A)
    val baseColor = if (style == FireStyle.PERSONAL_BLUE) Color(0xAA44CCFF) else Color(0xAAFF7A18)
    Canvas(modifier = modifier) {
        drawRect(
            brush = if (featherBottom) {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.40f to Color.Transparent,
                    0.74f to midColor.copy(alpha = 0.50f * scale),
                    0.95f to baseColor.copy(alpha = 0.78f * scale),
                    1.00f to baseColor.copy(alpha = 0.28f * scale),
                )
            } else {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.42f to Color.Transparent,
                    0.74f to midColor.copy(alpha = 0.52f * scale),
                    1.00f to baseColor.copy(alpha = 0.80f * scale),
                )
            },
        )
    }
}

@Composable
internal fun FallbackCanvasFireOverlay(
    modifier: Modifier = Modifier,
    style: FireStyle,
    energyProvider: () -> Float,
    subtle: Boolean,
    featherBottom: Boolean,
    edgeToEdge: Boolean,
    circularOverflow: Boolean,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothedEnergy by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        val startNanos = System.nanoTime()
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                timeSec = ((nanos - startNanos) / 1_000_000_000.0).toFloat()
                val raw = energyProvider().coerceIn(0f, 1f)
                smoothedEnergy = smoothExp(smoothedEnergy, raw, ratePerSec = 9.0f, dtSec = dt)
            }
        }
    }

    val midColor = if (style == FireStyle.PERSONAL_BLUE) Color(0x882979FF) else Color(0x88FF3D1A)
    val baseColor = if (style == FireStyle.PERSONAL_BLUE) Color(0xBB44CCFF) else Color(0xBBFF7A18)
    val coreColor = if (style == FireStyle.PERSONAL_BLUE) Color(0xDDE0F7FF) else Color(0xDDFFE484)
    val scale = if (subtle) 0.72f else 1.0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val energyBoost = 0.88f + 0.52f * smoothedEnergy
        val flicker = (0.90f + 0.12f * sin(timeSec * 4.2f)) * energyBoost
        if (circularOverflow) {
            val radius = w / 2.48f
            val centerPt = Offset(w * 0.5f, h * 0.5f)
            val glowCenter = Offset(centerPt.x, centerPt.y + radius * 0.88f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to baseColor.copy(alpha = (0.72f * flicker * scale).coerceAtMost(0.88f)),
                    0.55f to midColor.copy(alpha = (0.48f * flicker * scale).coerceAtMost(0.68f)),
                    1.0f to Color.Transparent,
                    center = glowCenter,
                    radius = radius * 0.72f,
                ),
                radius = radius * 0.72f,
                center = glowCenter,
            )
            val arcCount = 7
            for (i in 0 until arcCount) {
                val useBlue = when (style) {
                    FireStyle.PERSONAL_BLUE -> true
                    FireStyle.POPULAR_RED -> false
                    FireStyle.BOTH_MIXED -> i % 2 == 1
                }
                val tMid = if (useBlue) Color(0x882979FF) else Color(0x88FF3D1A)
                val tCore = if (useBlue) Color(0xDDE0F7FF) else Color(0xDDFFE484)
                val frac = i.toFloat() / (arcCount - 1)
                val angleDeg = 52f + frac * 76f
                val rad = Math.toRadians(angleDeg.toDouble())
                val phase = timeSec * (1.45f + i * 0.24f) + i * 1.15f
                val tongueR = radius * (0.24f + 0.04f * sin(phase * 1.15f)) * energyBoost.coerceIn(0.85f, 1.25f)
                val cx = centerPt.x + cos(rad).toFloat() * radius * 0.90f + w * 0.015f * sin(phase)
                val cy = centerPt.y + sin(rad).toFloat() * radius * 0.90f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to tCore.copy(alpha = (0.74f * energyBoost * scale).coerceAtMost(1.0f)),
                        0.50f to tMid.copy(alpha = 0.54f * scale),
                        1.0f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = tongueR,
                    ),
                    radius = tongueR,
                    center = Offset(cx, cy),
                )
            }
            return@Canvas
        }
        drawRect(
            brush = if (featherBottom) {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    (if (subtle) 0.42f else 0.34f) to Color.Transparent,
                    0.72f to midColor.copy(alpha = (0.54f * flicker * scale).coerceAtMost(0.76f)),
                    0.95f to baseColor.copy(alpha = (0.84f * flicker * scale).coerceAtMost(0.94f)),
                    1.00f to baseColor.copy(alpha = (0.32f * flicker * scale).coerceAtMost(0.45f)),
                )
            } else {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    (if (subtle) 0.48f else 0.36f) to Color.Transparent,
                    0.72f to midColor.copy(alpha = (0.54f * flicker * scale).coerceAtMost(0.76f)),
                    1.00f to baseColor.copy(alpha = (0.84f * flicker * scale).coerceAtMost(0.94f)),
                )
            },
        )
        val count = 6
        for (i in 0 until count) {
            val useBlue = when (style) {
                FireStyle.PERSONAL_BLUE -> true
                FireStyle.POPULAR_RED -> false
                FireStyle.BOTH_MIXED -> i % 2 == 1
            }
            val tMid = if (useBlue) Color(0x882979FF) else Color(0x88FF3D1A)
            val tCore = if (useBlue) Color(0xDDE0F7FF) else Color(0xDDFFE484)
            val phase = timeSec * (1.45f + i * 0.24f) + i * 1.15f
            val baseX = 0.14f + 0.72f * i.toFloat() / (count - 1)
            val cx = w * baseX + w * 0.025f * sin(phase)
            val tongueR = w * ((if (subtle) 0.18f else 0.22f) + 0.03f * sin(phase * 1.15f)) * energyBoost.coerceIn(0.85f, 1.25f)
            val cy = if (featherBottom) h * 0.90f else h * 0.92f
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to tCore.copy(alpha = (0.76f * energyBoost * scale).coerceAtMost(1.0f)),
                    0.50f to tMid.copy(alpha = 0.56f * scale),
                    1.0f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = tongueR,
                ),
                radius = tongueR,
                center = Offset(cx, cy),
            )
        }
    }
}

internal const val FIRE_AGSL_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float iEnergy;
uniform float iPalette;
uniform float iIntensity;
uniform float iFeatherBottom;
uniform float iEdgeFeather;
uniform float iCircularOverflow;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * noise(p);
        p = p * 2.02 + float2(1.7, 9.2);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(iResolution, float2(1.0, 1.0));
    float fromBottom = clamp(uv.y, 0.0, 1.0);
    float ef = clamp(iEdgeFeather, 0.04, 0.28);
    float hFeather = smoothstep(0.0, ef, uv.x) * smoothstep(1.0, 1.0 - ef, uv.x);
    float bFeather = mix(1.0, smoothstep(1.0, 0.965, uv.y), clamp(iFeatherBottom, 0.0, 1.0));
    float centerWeight = smoothstep(1.0, 0.60, abs(uv.x - 0.5) * 2.0);

    if (iCircularOverflow > 0.5) {
        // High-detail domain-warped flame filaments along the bottom circular arc (<= 33% area, no hard rect clip)
        float radiusPx = iResolution.x / 2.48;
        float2 p = (fragCoord - iResolution * 0.5) / max(radiusPx, 1.0);
        if (p.y < 0.19 || abs(p.x) > 0.98) {
            return half4(0.0);
        }
        float r = length(p);
        float clampedX = clamp(p.x, -0.999, 0.999);
        float bottomRimY = sqrt(max(0.0, 1.0 - clampedX * clampedX));
        float riseAboveRim = bottomRimY - p.y;
        if (r > 1.16 || riseAboveRim < -0.12) {
            return half4(0.0);
        }

        float2 q = float2(p.x * 6.4, -p.y * 4.4 - iTime * 2.15);
        float n1 = fbm(q);
        float n2 = fbm(q * 2.15 + float2(n1 * 1.4 - 0.5, -iTime * 1.65));
        float wisps = fbm(float2(p.x * 11.5 + n1 * 1.2, -p.y * 5.8 - iTime * 2.8));

        float inten = clamp(iIntensity, 0.0, 1.0);
        float energyBoost = 0.92 + 0.55 * clamp(iEnergy, 0.0, 1.0);
        float horizTaper = smoothstep(0.97, 0.68, abs(p.x));

        // Sharp flame tongues with uneven flickering heights capped within the lower ~33%
        float maxRise = (0.58 + (n1 * 0.30 + n2 * 0.18 - 0.22)) * (0.94 + 0.14 * clamp(iEnergy, 0.0, 1.0));
        float tongueProfile = 1.0 - smoothstep(0.0, max(maxRise, 0.14), max(riseAboveRim, 0.0));
        float capMask = smoothstep(0.20, 0.50, p.y);
        float outerLick = r <= 1.0 ? 1.0 : smoothstep(1.09 + n1 * 0.06, 0.985, r);
        float belowRimFade = smoothstep(-0.07 - wisps * 0.04, 0.025, riseAboveRim);

        float shapeMask = horizTaper * tongueProfile * capMask * outerLick * belowRimFade;
        float turbulence = 0.52 + 0.72 * n1 + 0.44 * n2 + 0.26 * wisps;
        float rawFlame = shapeMask * turbulence * energyBoost * mix(0.86, 1.0, inten);
        float intensity = clamp(smoothstep(0.24, 0.92, rawFlame), 0.0, 1.0);

        float dualMix = iPalette > 1.5
            ? smoothstep(0.26, 0.74, 0.5 + 0.5 * sin(p.x * 4.5 - iTime * 1.4 + n1 * 2.6))
            : clamp(iPalette, 0.0, 1.0);
        float3 lowCol = mix(float3(0.94, 0.12, 0.02), float3(0.08, 0.32, 0.98), dualMix);
        float3 midCol = mix(float3(1.00, 0.44, 0.06), float3(0.20, 0.70, 1.00), dualMix);
        float3 highCol = mix(float3(1.00, 0.92, 0.48), float3(0.84, 0.98, 1.00), dualMix);
        float coreMask = smoothstep(0.54, 0.96, intensity) * smoothstep(0.22, 0.0, abs(riseAboveRim));
        float3 col = mix(lowCol, midCol, smoothstep(0.08, 0.48, intensity));
        col = mix(col, highCol, clamp(smoothstep(0.48, 0.92, intensity) + coreMask * 0.45, 0.0, 1.0));
        float alpha = clamp(intensity * mix(0.76, 0.96, inten), 0.0, 0.96);
        return half4(col * alpha, alpha);
    }

    float inten = clamp(iIntensity, 0.0, 1.0);
    float energyBoost = 0.90 + 0.58 * clamp(iEnergy, 0.0, 1.0);
    float riseBase = pow(fromBottom, 1.50) * mix(0.62, 1.0, centerWeight) * smoothstep(0.02, 0.22, uv.y);
    float centerSoft = smoothstep(0.04, 0.62, fromBottom);
    if (riseBase * energyBoost * 2.5 <= 0.08 || centerSoft <= 0.001 || hFeather <= 0.001) {
        return half4(0.0);
    }

    float aspect = clamp(iResolution.x / max(iResolution.y, 1.0), 0.8, 3.2);
    float2 q = float2(uv.x * 2.85 * aspect, (1.0 - uv.y) * 4.5 - iTime * 1.60);
    float n1 = fbm(q);
    float n2 = fbm(q * 1.90 + float2(n1 * 1.15, -iTime * 1.15));
    float flame = riseBase * (0.64 + 1.04 * n1 * (0.72 + 0.48 * n2)) * energyBoost * mix(0.84, 1.0, inten);
    float intensity = smoothstep(0.12, 0.78, flame) * centerSoft * hFeather;

    // Palette 0 = Vivid Crimson/Orange/Gold; Palette 1 = Vivid Cobalt/Cyan/Ice; Palette 2 = Swirling Mix
    float dualMix = iPalette > 1.5
        ? smoothstep(0.26, 0.74, 0.5 + 0.5 * sin(uv.x * 4.1 * aspect - iTime * 1.4 + n1 * 2.6))
        : clamp(iPalette, 0.0, 1.0);
    float3 lowCol = mix(float3(0.96, 0.14, 0.03), float3(0.10, 0.34, 1.00), dualMix);
    float3 midCol = mix(float3(1.00, 0.46, 0.08), float3(0.22, 0.72, 1.00), dualMix);
    float3 highCol = mix(float3(1.00, 0.90, 0.40), float3(0.82, 0.98, 1.00), dualMix);

    float3 col = mix(lowCol, midCol, smoothstep(0.05, 0.44, intensity));
    col = mix(col, highCol, smoothstep(0.44, 0.92, intensity));

    float alpha = clamp(intensity * mix(0.68, 0.94, inten) * bFeather, 0.0, 0.94);
    return half4(col * alpha, alpha);
}
"""

internal const val DISC_RIM_FIRE_AGSL_SHADER = """
uniform float2 iResolution;
uniform float2 iCenter;
uniform float iRadius;
uniform float iTime;
uniform float iSpinRad;
uniform float iSpinVel;
uniform float iEnergy;
uniform float iPalette;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm3(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        v += amp * noise(p);
        p = p * 2.05 + float2(1.9, 7.3);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float rSafe = max(iRadius, 1.0);
    float2 rel = fragCoord - iCenter;
    float distFromRim = length(rel) - rSafe;

    // Early-out skips ~80% of off-ring pixels to preserve GPU headroom
    if (distFromRim < -rSafe * 0.05 || distFromRim > rSafe * 0.21) {
        return half4(0.0);
    }

    float radialFrac = clamp(distFromRim / (rSafe * 0.18), 0.0, 1.0);
    float upBias = clamp(-rel.y / rSafe, -1.0, 1.0);
    float theta = atan(rel.y, rel.x);

    // Physical buoyancy + rotational aerodynamic drag from spinning vinyl
    float sway = iSpinRad + clamp(iSpinVel, -7.0, 7.0) * 0.055 * radialFrac;
    float driftAngle = theta - sway;
    float2 domeCoord = float2(
        cos(driftAngle) * 3.1 + sin(driftAngle * 2.0) * 0.45,
        sin(driftAngle) * 3.1 - radialFrac * 2.4 - iTime * 1.95
    );
    float n1 = fbm3(domeCoord);
    float n2 = fbm3(domeCoord * 2.1 + float2(n1 * 1.15, -iTime * 1.55));

    float energyBoost = 0.86 + 0.58 * clamp(iEnergy, 0.0, 1.0);
    float heightLimit = (0.095 + 0.045 * (upBias * 0.5 + 0.5) + (n1 * 0.075 + n2 * 0.035 - 0.04)) * rSafe * energyBoost;
    float outerEnv = 1.0 - smoothstep(heightLimit * 0.25, max(heightLimit, rSafe * 0.04), max(distFromRim, 0.0));
    float innerEnv = smoothstep(-rSafe * 0.032, rSafe * 0.014, distFromRim);

    float turb = 0.48 + 0.72 * n1 + 0.42 * n2;
    float raw = outerEnv * innerEnv * turb * energyBoost;
    float intensity = clamp(smoothstep(0.20, 0.94, raw), 0.0, 1.0);

    float dualMix = iPalette > 1.5
        ? smoothstep(0.26, 0.74, 0.5 + 0.5 * sin(driftAngle * 3.0 - iTime * 1.45 + n1 * 2.8))
        : clamp(iPalette, 0.0, 1.0);
    float3 lowCol = mix(float3(0.95, 0.13, 0.02), float3(0.08, 0.34, 0.98), dualMix);
    float3 midCol = mix(float3(1.00, 0.48, 0.07), float3(0.22, 0.74, 1.00), dualMix);
    float3 highCol = mix(float3(1.00, 0.92, 0.50), float3(0.84, 0.98, 1.00), dualMix);

    float3 col = mix(lowCol, midCol, smoothstep(0.06, 0.48, intensity));
    col = mix(col, highCol, smoothstep(0.50, 0.94, intensity));
    float alpha = clamp(intensity * 0.92, 0.0, 0.92);
    return half4(col * alpha, alpha);
}
"""

/**
 * Lightweight physical flame ring licking around the outer vinyl perimeter without sparks/circles,
 * reacting to upward thermal buoyancy, disc angular spin/scrubbing velocity, and live audio energy.
 */
@Composable
fun VinylRimFireRing(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    style: FireStyle,
    energyProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    PlatformVinylRimFireRing(
        platterCenter = platterCenter,
        platterRadius = platterRadius,
        platterAngleProvider = platterAngleProvider,
        style = style,
        energyProvider = energyProvider,
        modifier = modifier,
    )
}

@Composable
internal fun FallbackVinylRimFireRing(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    style: FireStyle,
    energyProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothedEnergy by remember { mutableFloatStateOf(0f) }
    var smoothedSpinVel by remember { mutableFloatStateOf(0f) }
    var spinDriftRad by remember { mutableFloatStateOf(0f) }
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestAngleProvider by rememberUpdatedState(platterAngleProvider)
    val latestEnergyProvider by rememberUpdatedState(energyProvider)

    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        var lastNanos = 0L
        var lastAngle = latestAngleProvider()
        val twoPi = (2.0 * PI).toFloat()
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                timeSec += dt

                val curAngle = latestAngleProvider()
                val deltaDeg = ((curAngle - lastAngle + 540f) % 360f) - 180f
                lastAngle = curAngle
                val deltaRad = Math.toRadians(deltaDeg.toDouble()).toFloat()
                spinDriftRad = ((spinDriftRad + deltaRad * 0.16f) % twoPi + twoPi) % twoPi
                val instRadSec = deltaRad / dt
                smoothedSpinVel = smoothExp(smoothedSpinVel, instRadSec.coerceIn(-10f, 10f), ratePerSec = 14f, dtSec = dt)
                smoothedEnergy = smoothExp(smoothedEnergy, latestEnergyProvider().coerceIn(0f, 1f), ratePerSec = 9.0f, dtSec = dt)
            }
        }
    }

    Canvas(modifier = modifier) {
        if (platterRadius <= 1f) return@Canvas
        val tongueCount = 20
        val energyBoost = 0.86f + 0.45f * smoothedEnergy
        for (i in 0 until tongueCount) {
            val useBlue = when (style) {
                FireStyle.PERSONAL_BLUE -> true
                FireStyle.POPULAR_RED -> false
                FireStyle.BOTH_MIXED -> i % 2 == 1
            }
            val tCore = if (useBlue) Color(0xFFE0F7FF) else Color(0xFFFFEA8A)
            val tGlow = if (useBlue) Color(0xFF29A8FF) else Color(0xFFFF5A1F)
            val theta = (i.toFloat() / tongueCount) * (2f * PI.toFloat())
            val sway = smoothedSpinVel * 0.04f + 0.08f * sin(timeSec * 3.4f + i * 1.1f)
            val upBias = (-sin(theta) * 0.5f + 0.5f)
            val rOut = platterRadius * (1.03f + 0.03f * upBias)
            val cx = platterCenter.x + cos(theta + sway) * rOut
            val cy = platterCenter.y + sin(theta + sway) * rOut
            val tongueR = platterRadius * (0.095f + 0.025f * upBias) * energyBoost
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to tCore.copy(alpha = 0.72f),
                    0.5f to tGlow.copy(alpha = 0.48f),
                    1.0f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = tongueR,
                ),
                radius = tongueR,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun formatCompactPlayCount(count: Int): String = when {
    count >= 10_000 -> "${count / 1000}K"
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1000f)
    else -> count.toString()
}

/**
 * Crisp arrow-into-open-tray vector icon matching the offline downloaded track visual.
 */
val DownloadedTrayIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "DownloadedTray",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val stroke = SolidColor(Color.Black)
        path(
            stroke = stroke,
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 4f)
            lineTo(12f, 15f)
            moveTo(7.2f, 10.6f)
            lineTo(12f, 15.4f)
            lineTo(16.8f, 10.6f)
            moveTo(4f, 14.5f)
            lineTo(4f, 18.2f)
            quadTo(4f, 20f, 5.8f, 20f)
            lineTo(18.2f, 20f)
            quadTo(20f, 20f, 20f, 18.2f)
            lineTo(20f, 14.5f)
        }
    }.build()
}

/**
 * Crossed-out heart icon used for track dislike action, matching the Like heart icon proportions.
 */
@Composable
fun CrossedHeartIcon(
    isDisliked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier.size(24.dp),
) {
    val strings = LocalPlatterStrings.current
    Box(
        modifier = if (isDisliked) {
            modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        } else {
            modifier
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isDisliked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = strings.dislikeDesc,
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val start = Offset(size.width * 0.16f, size.height * 0.16f)
            val end = Offset(size.width * 0.84f, size.height * 0.84f)
            if (isDisliked) {
                drawLine(
                    color = Color.Black,
                    start = start,
                    end = end,
                    strokeWidth = 3.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Clear,
                )
            }
            drawLine(
                color = tint,
                start = start,
                end = end,
                strokeWidth = 2.1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Lightweight vinyl sleeve cover with a glossy black grooved record sliding out to the right,
 * displaying the track's cover art on the disc center label and optional vertical play count.
 */
@Composable
fun VinylTrackCover(
    coverUrl: String?,
    size: Dp,
    isActive: Boolean = false,
    isPopular: Boolean = false,
    isPersonalTop: Boolean = false,
    playCount: Int = 0,
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    showCornerRibbon: Boolean = false,
    onCyclePlayStatsPeriod: (() -> Unit)? = null,
    onLongPressPlayStats: (() -> Unit)? = null,
    audioEnergyProvider: () -> Float = { 0f },
    animateEffects: Boolean = isActive,
    modifier: Modifier = Modifier,
) {
    val resolvedFire = resolveFireStyle(isPopular = isPopular, isPersonalTop = isPersonalTop)
    val platformContext = LocalPlatformContext.current
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val totalWidth = size * 1.46f
    val discDiameter = size * 0.93f
    val discLeftOffset = size * 0.525f
    val centerLabelDiameter = discDiameter * 0.36f
    val countText = remember(playCount) {
        if (playCount > 0) formatCompactPlayCount(playCount) else null
    }
    val textMeasurer = rememberTextMeasurer(cacheSize = 8)

    val imageModel = remember(coverUrl, platformContext) {
        coverUrl?.let {
            ImageRequest.Builder(platformContext)
                .data(it)
                .size(180)
                .crossfade(false)
                .build()
        }
    }

    val sharedPainter = imageModel?.let { rememberAsyncImagePainter(model = it) }

    Box(
        modifier = modifier
            .width(totalWidth)
            .size(width = totalWidth, height = size),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Emerging vinyl record on the right (grooves + cover center label + vertical play count)
        Box(
            modifier = Modifier
                .offset(x = discLeftOffset)
                .size(discDiameter)
                .drawWithCache {
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val r = this.size.minDimension / 2f
                    val grooveStroke = Stroke(width = 0.65.dp.toPx())
                    val outerStroke = Stroke(width = 0.8.dp.toPx())
                    val sheenBrush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.06f to Color.White.copy(alpha = 0.14f),
                        0.16f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.56f to Color.White.copy(alpha = 0.11f),
                        0.66f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = c,
                    )
                    val textX = c.x + r * 0.72f
                    val textY = c.y
                    val textLayout = countText?.let { ct ->
                        val fontPx = (r * 0.30f).coerceIn(7.5.dp.toPx(), 11.dp.toPx())
                        textMeasurer.measure(
                            text = ct,
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = fontPx.toSp(),
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                shadow = Shadow(
                                    color = Color.Black,
                                    offset = Offset.Zero,
                                    blurRadius = 4f,
                                ),
                            ),
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                    onDrawBehind {
                        drawCircle(
                            color = deckColors.vinylBody,
                            radius = r,
                            center = c,
                        )
                        val grooveCount = 10
                        for (i in 0..grooveCount) {
                            val frac = 0.42f + (i.toFloat() / grooveCount) * 0.53f
                            drawCircle(
                                color = if (i % 3 == 0) deckColors.vinylGrooveLight else deckColors.vinylGrooveDark,
                                radius = r * frac,
                                center = c,
                                style = grooveStroke,
                            )
                        }
                        drawCircle(
                            brush = sheenBrush,
                            radius = r * 0.97f,
                            center = c,
                        )
                        drawCircle(
                            color = deckColors.vinylOuterRim,
                            radius = r,
                            center = c,
                            style = outerStroke,
                        )
                        if (textLayout != null) {
                            rotate(degrees = -90f, pivot = Offset(textX, textY)) {
                                drawText(
                                    textLayoutResult = textLayout,
                                    topLeft = Offset(
                                        x = textX - textLayout.size.width / 2f,
                                        y = textY - textLayout.size.height / 2f,
                                    ),
                                )
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Center label artwork on the disc
            Box(
                modifier = Modifier
                    .size(centerLabelDiameter)
                    .clip(CircleShape)
                    .background(if (isActive) colorScheme.primary.copy(alpha = 0.35f) else colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (sharedPainter != null) {
                    Image(
                        painter = sharedPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Album,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(centerLabelDiameter * 0.65f),
                    )
                }
            }
        }

        // Square jacket on the left
        Surface(
            modifier = Modifier.size(size),
            shape = RoundedCornerShape(3.dp),
            color = colorScheme.surfaceVariant,
            shadowElevation = if (isActive) 5.dp else 0.dp,
            border = BorderStroke(
                width = if (isActive) 1.dp else 0.6.dp,
                color = if (isActive) colorScheme.primary else colorScheme.outline.copy(alpha = 0.6f),
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (sharedPainter != null) {
                    Image(
                        painter = sharedPainter,
                        contentDescription = strings.coverDesc,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Album,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(size * 0.45f),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(1.5.dp)
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.10f)),
                )
            }
        }

        // Unclipped expressive flame overflowing beyond side bounds while sitting flush along bottom edge
        if (resolvedFire != null) {
            CoverBottomFireOverlay(
                coverWidth = size,
                coverHeight = size,
                style = resolvedFire,
                energyProvider = if (isActive) audioEnergyProvider else { { 0f } },
                animate = animateEffects,
            )
        }
    }
}

/**
 * Shared bottom-edge fire glow overlay used on both track covers and collection/album cards
 * so width scaling, edge overflow (-6.dp), and height stay visually consistent across surfaces.
 */
@Composable
fun BoxScope.CoverBottomFireOverlay(
    coverWidth: Dp,
    coverHeight: Dp = coverWidth,
    style: FireStyle = FireStyle.POPULAR_RED,
    energyProvider: () -> Float = { 0f },
    animate: Boolean = true,
) {
    val fireHeight = (coverWidth * 0.68f)
        .coerceAtMost(coverHeight * 0.72f)
        .coerceAtLeast(24.dp)
    Box(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(x = (-6).dp, y = 2.dp)
            .size(width = coverWidth + 12.dp, height = fireHeight)
            .graphicsLayer { clip = false },
    ) {
        RealisticFireOverlay(
            modifier = Modifier.fillMaxSize(),
            style = style,
            energyProvider = energyProvider,
            subtle = true,
            featherBottom = true,
            edgeToEdge = true,
            animate = animate,
        )
    }
}

private class CoverDragCoordsRef(var value: LayoutCoordinates? = null)

/**
 * Shared track cover gesture handler: short tap invokes [onTap] without interfering with
 * parent scrolling, while holding (~220ms) picks up this single track for drag-to-queue.
 */
@Composable
fun Modifier.trackCoverDragToQueue(
    track: Track,
    hapticsEnabled: Boolean,
    enabled: Boolean = true,
    onTap: () -> Unit,
    onDragStart: ((Offset) -> Unit)? = null,
    onDragMove: ((Offset) -> Unit)? = null,
    onDragEnd: ((Offset) -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val haptics = LocalHapticFeedback.current
    val coordsRef = remember(track.id) { CoverDragCoordsRef() }
    val latestOnTap by rememberUpdatedState(onTap)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestDragStart by rememberUpdatedState(onDragStart)
    val latestDragMove by rememberUpdatedState(onDragMove)
    val latestDragEnd by rememberUpdatedState(onDragEnd)
    val latestDragCancel by rememberUpdatedState(onDragCancel)

    return this
        .onGloballyPositioned { coordsRef.value = it }
        .then(
            if (onDragStart != null) {
                Modifier.pointerInput(track.id) {
                    val holdSlopPx = viewConfiguration.touchSlop * 1.5f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var lastRoot = coordsRef.value?.localToRoot(down.position) ?: down.position
                        var aborted = false
                        val timedOut = withTimeoutOrNull(220L) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed) {
                                    aborted = true
                                    return@withTimeoutOrNull false
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    return@withTimeoutOrNull false
                                }
                                val dist = hypot(
                                    change.position.x - down.position.x,
                                    change.position.y - down.position.y,
                                )
                                if (dist > holdSlopPx) {
                                    aborted = true
                                    return@withTimeoutOrNull false
                                }
                            }
                        } == null
                        if (timedOut && !aborted) {
                            if (latestHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            latestDragStart?.invoke(lastRoot)
                            var finishedCleanly = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) {
                                        latestDragEnd?.invoke(lastRoot)
                                        finishedCleanly = true
                                        break
                                    }
                                    lastRoot = coordsRef.value?.localToRoot(change.position) ?: lastRoot
                                    latestDragMove?.invoke(lastRoot)
                                }
                            } finally {
                                if (!finishedCleanly) {
                                    latestDragCancel?.invoke()
                                }
                            }
                        } else if (!aborted) {
                            if (latestHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnTap()
                        }
                    }
                }
            } else {
                Modifier.clickable {
                    if (latestHapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    latestOnTap()
                }
            },
        )
}
