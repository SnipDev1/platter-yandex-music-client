package com.platter.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.loadPlatformMiniVinylBitmap
import com.platter.music.ui.holiday.LocalHolidayDiscFrostEnabled
import com.platter.music.ui.theme.LiveTintedIcon
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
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

private val ZeroPulseAlphaState: State<Float> = mutableFloatStateOf(0f)

val LocalLikedPulseAlpha = staticCompositionLocalOf<State<Float>> { ZeroPulseAlphaState }

val LocalVinylTextMeasurer = staticCompositionLocalOf<TextMeasurer?> { null }

val LocalPopularTrackIds = staticCompositionLocalOf<Set<String>> { emptySet() }

val LocalIsFckCensorTrack = staticCompositionLocalOf<(String) -> Boolean> { { false } }

@Composable
internal fun FckCensorBadge(
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = colorScheme.primary.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.40f)),
        modifier = modifier,
    ) {
        Text(
            text = "FC",
            fontSize = if (compact) 8.5.sp else 9.sp,
            lineHeight = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
fun rememberSharedLikedPulseAlphaState(enabled: Boolean = true): State<Float> {
    if (!enabled || !LocalPlatterAnimationsActive.current) return ZeroPulseAlphaState
    val transition = rememberInfiniteTransition(label = "likedPulseShared")
    val rawAlpha = transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "likedPulseAlpha",
    )
    return rawAlpha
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
    drawWithCache {
        val radiusPx = cornerRadius.toPx()
        val strokePx = borderWidth.toPx()
        val half = strokePx / 2f
        val innerRadius = (radiusPx - half).coerceAtLeast(0f)
        val outerCorner = CornerRadius(radiusPx, radiusPx)
        val innerCorner = CornerRadius(innerRadius, innerRadius)
        val strokeTopLeft = Offset(half, half)
        val strokeSize = Size(
            width = (size.width - strokePx).coerceAtLeast(0f),
            height = (size.height - strokePx).coerceAtLeast(0f),
        )
        val borderStroke = Stroke(width = strokePx)
        onDrawWithContent {
            val pulseAlpha = alphaState.value
            if (tintAlphaFactor > 0f) {
                drawRoundRect(
                    color = LikedPink.copy(alpha = pulseAlpha * tintAlphaFactor),
                    cornerRadius = outerCorner,
                )
            }
            drawContent()
            drawRoundRect(
                color = LikedPink.copy(alpha = pulseAlpha),
                topLeft = strokeTopLeft,
                size = strokeSize,
                cornerRadius = innerCorner,
                style = borderStroke,
            )
        }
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

internal fun advanceFloatingHeartClockSec(
    currentSec: Float,
    deltaNanos: Long,
): Float {
    if (deltaNanos <= 0L) return currentSec
    val dt = (deltaNanos / 1_000_000_000.0f).coerceIn(0f, 0.05f)
    return currentSec + dt
}

/**
 * Volumetric 3D glossy pink hearts falling gently from the top and pulsing with the live beat.
 */
@Composable
fun FloatingHeartsOverlay(
    modifier: Modifier = Modifier,
    heartCount: Int = 8,
    intensity: Float = 0.90f,
    beatProvider: () -> Float = { 0f },
    fallFromTop: Boolean = true,
    active: Boolean = true,
) {
    val particles = remember(heartCount) {
        List(heartCount) { i ->
            val seed = (i * 37 + 13) % 100
            HeartParticleSpec(
                xFrac = 0.08f + ((i + 0.5f) / heartCount.coerceAtLeast(1)) * 0.84f,
                speed = 0.075f + (seed % 6) * 0.010f,
                phase = (i * 0.6180339f) % 1f,
                sizeDp = 15f + (seed % 5) * 3.0f,
                swayDp = 6f + (seed % 4) * 2.2f,
                swayFreq = 1.05f + (seed % 3) * 0.22f,
                maxTiltDeg = if (i % 2 == 0) 14f else -14f,
                peakAlpha = (0.48f + (seed % 5) * 0.08f),
            )
        }
    }

    val heartBitmap = remember { bakeVolumetricHeartBitmap(64) }

    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val animationsActive = LocalPlatterAnimationsActive.current && active
    val clockState = remember { floatArrayOf(0f, 0f) }
    var frameTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val sizePx = remember(particles, density) { FloatArray(particles.size) { particles[it].sizeDp * density } }
    val swayPx = remember(particles, density) { FloatArray(particles.size) { particles[it].swayDp * density } }
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val deltaNanos = if (lastNanos == 0L) 16_000_000L else (nanos - lastNanos)
                val dt = (deltaNanos / 1_000_000_000.0f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                clockState[0] = advanceFloatingHeartClockSec(clockState[0], deltaNanos)
                val rawBeat = beatProvider().coerceIn(0f, 1f)
                val rate = if (rawBeat > clockState[1]) 32f else 6.5f
                clockState[1] = smoothExp(clockState[1], rawBeat, ratePerSec = rate, dtSec = dt)
                frameTick++
            }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = clockState[0]
        val beat = clockState[1]
        val beatScale = 1f + beat * 0.22f
        val beatAlpha = 1f + beat * 0.45f
        for (i in particles.indices) {
            val p = particles[i]
            val life = (p.phase + t * p.speed) % 1f
            val fadeIn = (life / 0.18f).coerceIn(0f, 1f)
            val fadeOut = ((1f - life) / 0.26f).coerceIn(0f, 1f)
            val alpha = (fadeIn * fadeOut * p.peakAlpha * intensity * beatAlpha).coerceIn(0f, 0.78f)
            if (alpha <= 0.008f) continue

            val cx = w * p.xFrac + sin(t * p.swayFreq + p.phase * 6.28f) * swayPx[i]
            val cy = if (fallFromTop) {
                h * (-0.06f + life * 1.14f)
            } else {
                h * (1.06f - life * 1.14f)
            }
            val halfSize = (sizePx[i] * (0.88f + 0.18f * life) * beatScale) * 0.5f
            val tilt = sin(t * p.swayFreq * 0.8f + p.phase * 4f) * p.maxTiltDeg
            val drawSide = (halfSize * 2.2f).toInt().coerceAtLeast(4)

            withTransform({
                translate(left = cx, top = cy)
                rotate(degrees = tilt, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = heartBitmap,
                    dstOffset = androidx.compose.ui.unit.IntOffset(-drawSide / 2, -drawSide / 2),
                    dstSize = androidx.compose.ui.unit.IntSize(drawSide, drawSide),
                    alpha = alpha.coerceIn(0f, 0.92f),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
            }
        }
    }
}

/**
 * Heightfield-shaded 3D glossy volumetric heart sprite with soft ambient halo,
 * subsurface bottom pink bounce, top-left specular highlight, and zero-alpha padding.
 */
private fun bakeVolumetricHeartBitmap(sizePx: Int): androidx.compose.ui.graphics.ImageBitmap {
    val height = FloatArray(sizePx * sizePx)
    val inv = 1f / (sizePx - 1).coerceAtLeast(1)
    for (y in 0 until sizePx) {
        // Flip y so classic heart SDF stands upright inside padded [-1.55, 1.55] box
        val py = -(y * inv * 2f - 1f) * 1.55f + 0.12f
        for (x in 0 until sizePx) {
            val px = (x * inv * 2f - 1f) * 1.55f
            val ax = kotlin.math.abs(px)
            // Smooth implicit heart formula: (x^2 + y^2 - 1)^3 - x^2*y^3 <= 0
            val q = ax * ax + py * py - 0.82f
            val sdf = q * q * q - ax * ax * py * py * py * 1.15f
            if (sdf < 0f) {
                height[y * sizePx + x] = kotlin.math.sqrt((-sdf).coerceAtLeast(0f)).coerceAtMost(1.2f)
            }
        }
    }
    val pixels = IntArray(sizePx * sizePx)
    val lx = -0.45f; val ly = -0.58f; val lz = 0.68f
    val invL = 1f / kotlin.math.sqrt(lx * lx + ly * ly + lz * lz)
    val lxn = lx * invL; val lyn = ly * invL; val lzn = lz * invL
    for (y in 1 until sizePx - 1) {
        for (x in 1 until sizePx - 1) {
            val h = height[y * sizePx + x]
            if (h <= 0.002f) continue
            val gx = (height[y * sizePx + (x + 1)] - height[y * sizePx + (x - 1)]) * 2.8f
            val gy = (height[(y + 1) * sizePx + x] - height[(y - 1) * sizePx + x]) * 2.8f
            var nx = -gx; var ny = -gy; var nz = 1f
            val invN = 1f / kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
            nx *= invN; ny *= invN; nz *= invN

            val ndotl = (nx * lxn + ny * lyn + nz * lzn).coerceIn(0f, 1f)
            val hx = lxn; val hy = lyn; val hz = lzn + 1f
            val invH = 1f / kotlin.math.sqrt(hx * hx + hy * hy + hz * hz)
            val ndoth = (nx * hx * invH + ny * hy * invH + nz * hz * invH).coerceIn(0f, 1f)
            val spec = Math.pow(ndoth.toDouble(), 20.0).toFloat()
            val fresnel = Math.pow((1f - nz).coerceIn(0f, 1f).toDouble(), 2.2).toFloat()
            val subsurf = (ny * 0.6f + 0.4f).coerceIn(0f, 1f) * 0.25f

            val edgeA = (h / 0.14f).coerceIn(0f, 1f)
            val shade = 0.46f + 0.44f * ndotl + subsurf + 0.22f * fresnel
            val r = (1.00f * shade + 0.45f * spec).coerceIn(0f, 1f)
            val g = (0.28f * shade + 0.18f * fresnel + 0.72f * spec).coerceIn(0f, 1f)
            val b = (0.56f * shade + 0.26f * fresnel + 0.76f * spec).coerceIn(0f, 1f)
            val a = (edgeA * 255f).toInt().coerceIn(0, 255)
            pixels[y * sizePx + x] = (a shl 24) or ((r * 255f).toInt() shl 16) or ((g * 255f).toInt() shl 8) or (b * 255f).toInt()
        }
    }
    return com.platter.music.platform.createArgbImageBitmap(sizePx, sizePx, pixels)
}

private val HEART_GLOW_COLOR = Color(0xFFFF6CA8)
private val HEART_CORE_COLOR = Color(0xFFFF4D8D)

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
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 4.2f)
            lineTo(12f, 14.8f)
            moveTo(7.4f, 10.6f)
            lineTo(12f, 15.2f)
            lineTo(16.6f, 10.6f)
            moveTo(4.5f, 14.6f)
            lineTo(4.5f, 18.0f)
            quadTo(4.5f, 19.6f, 6.1f, 19.6f)
            lineTo(17.9f, 19.6f)
            quadTo(19.5f, 19.6f, 19.5f, 18.0f)
            lineTo(19.5f, 14.6f)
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
    tintProvider: (() -> Color)? = null,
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
        if (tintProvider != null) {
            LiveTintedIcon(
                imageVector = if (isDisliked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = strings.dislikeDesc,
                tintProvider = tintProvider,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (isDisliked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = strings.dislikeDesc,
                tint = tint,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val start = Offset(size.width * 0.17f, size.height * 0.17f)
            val end = Offset(size.width * 0.83f, size.height * 0.83f)
            if (isDisliked) {
                drawLine(
                    color = Color.Black,
                    start = start,
                    end = end,
                    strokeWidth = 3.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Clear,
                )
            }
            drawLine(
                color = tintProvider?.invoke() ?: tint,
                start = start,
                end = end,
                strokeWidth = 2.0.dp.toPx(),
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
    jacketOverlay: (@Composable BoxScope.() -> Unit)? = null,
) {
    val medalStyle = resolveDiscMedalStyle(isPopular = isPopular, isPersonalTop = isPersonalTop)
    val miniVinylBmp = remember { loadPlatformMiniVinylBitmap() }
    val platformContext = LocalPlatformContext.current
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val totalWidth = size * 1.46f
    val discDiameter = size * 0.93f
    val discLeftOffset = size * 0.525f
    val centerLabelDiameter = if (medalStyle != null) discDiameter * 0.36f else discDiameter * 0.448f
    val countText = remember(playCount) {
        if (playCount > 0) formatCompactPlayCount(playCount) else null
    }
    val textMeasurer = if (countText != null) (LocalVinylTextMeasurer.current ?: rememberTextMeasurer(cacheSize = 8)) else null
    val requestPx = with(density) { (size.toPx() * 1.35f).toInt().coerceIn(96, 360) }

    val sharedPainter = coverUrl?.let { url ->
        key(url) {
            val imageModel = remember(url, requestPx, platformContext) {
                ImageRequest.Builder(platformContext)
                    .data(url)
                    .size(requestPx)
                    .crossfade(false)
                    .build()
            }
            rememberAsyncImagePainter(model = imageModel)
        }
    }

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
                    val dstSize = IntSize(
                        this.size.width.roundToInt().coerceAtLeast(1),
                        this.size.height.roundToInt().coerceAtLeast(1),
                    )
                    val centerLabelR = r * 0.36f
                    val rimWidth = (r * 0.088f).coerceAtLeast(1.8.dp.toPx())
                    val rimMidR = centerLabelR + rimWidth * 0.5f
                    val rimOuterR = centerLabelR + rimWidth
                    val rimStroke = Stroke(width = rimWidth)
                    val rimBevelStroke = Stroke(width = (0.65.dp.toPx()).coerceAtLeast(1f))
                    val rimBrush = medalStyle?.let {
                        medalMetallicBrush(
                            style = it,
                            start = Offset(c.x - rimOuterR, c.y - rimOuterR),
                            end = Offset(c.x + rimOuterR, c.y + rimOuterR),
                        )
                    }
                    val diamondRimBrush = if (medalStyle == DiscMedalStyle.DIAMOND) {
                        Brush.sweepGradient(
                            0.00f to Color(0x22FFFFFF),
                            0.25f to Color(0x28C4B5FD),
                            0.50f to Color(0x2299F6E4),
                            0.75f to Color(0x28FBCFE8),
                            1.00f to Color(0x22FFFFFF),
                            center = c,
                        )
                    } else {
                        null
                    }
                    val sheenBrush = if (deckColors.isDark) {
                        Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.06f to Color(0x22D8EEFF),
                            0.12f to Color(0x18FFE0F0),
                            0.18f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.56f to Color(0x1CC8DCFF),
                            0.62f to Color(0x16FFEAB8),
                            0.68f to Color.Transparent,
                            1.00f to Color.Transparent,
                            center = c,
                        )
                    } else {
                        Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.06f to Color(0x4AAAE8FF),
                            0.12f to Color(0x42FFD6EE),
                            0.18f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.56f to Color(0x429CC8FF),
                            0.62f to Color(0x3CFFEAAD),
                            0.68f to Color.Transparent,
                            1.00f to Color.Transparent,
                            center = c,
                        )
                    }
                    val textX = c.x + r * 0.72f
                    val textY = c.y
                    val countColor = if (deckColors.isDark) Color.White.copy(alpha = 0.94f) else Color(0xFF1A2233)
                    val countShadow = if (deckColors.isDark) Color.Black else Color.White.copy(alpha = 0.85f)
                    val textLayout = if (countText != null && textMeasurer != null) {
                        val fontPx = (r * 0.30f).coerceIn(7.5.dp.toPx(), 11.dp.toPx())
                        textMeasurer.measure(
                            text = countText,
                            style = TextStyle(
                                color = countColor,
                                fontSize = fontPx.toSp(),
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                shadow = Shadow(
                                    color = countShadow,
                                    offset = Offset.Zero,
                                    blurRadius = 4.5f,
                                ),
                            ),
                            softWrap = false,
                            maxLines = 1,
                        )
                    } else {
                        null
                    }
                    onDrawBehind {
                        if (miniVinylBmp != null) {
                            drawImage(
                                image = miniVinylBmp,
                                dstOffset = IntOffset.Zero,
                                dstSize = dstSize,
                                filterQuality = FilterQuality.Medium,
                            )
                        } else {
                            drawCircle(
                                color = if (deckColors.isDark) Color(0x90DCE8F8) else Color(0x7CB8CAE4),
                                radius = r,
                                center = c,
                            )
                            val grooveCount = 10
                            for (i in 0..grooveCount) {
                                val frac = 0.42f + (i.toFloat() / grooveCount) * 0.53f
                                drawCircle(
                                    color = Color.White.copy(alpha = if (i % 3 == 0) 0.35f else 0.16f),
                                    radius = r * frac,
                                    center = c,
                                    style = grooveStroke,
                                )
                            }
                        }
                        drawCircle(
                            brush = sheenBrush,
                            radius = r * 0.97f,
                            center = c,
                        )
                        drawCircle(
                            color = if (deckColors.isDark) {
                                Color.White.copy(alpha = 0.14f)
                            } else {
                                Color(0xFF4B5D7A).copy(alpha = 0.30f)
                            },
                            radius = r,
                            center = c,
                            style = outerStroke,
                        )
                        if (rimBrush != null) {
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.42f),
                                radius = rimOuterR,
                                center = c,
                                style = rimBevelStroke,
                            )
                            drawCircle(
                                brush = rimBrush,
                                radius = rimMidR,
                                center = c,
                                style = rimStroke,
                            )
                            if (diamondRimBrush != null) {
                                drawCircle(
                                    brush = diamondRimBrush,
                                    radius = rimMidR,
                                    center = c,
                                    style = rimStroke,
                                )
                            }
                            drawCircle(
                                color = when (medalStyle) {
                                    DiscMedalStyle.GOLD -> Color(0xD8FFF2B8)
                                    DiscMedalStyle.DIAMOND -> Color(0xE8F5FAFF)
                                    DiscMedalStyle.SILVER -> Color.White.copy(alpha = 0.36f)
                                },
                                radius = centerLabelR + rimBevelStroke.width * 0.5f,
                                center = c,
                                style = rimBevelStroke,
                            )
                        }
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
        val liveAccentProvider = LocalPlatterLiveAccentProvider.current
        val activeBorderMix by animateFloatAsState(
            targetValue = if (isActive) 1f else 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "vinylCoverBorderMix",
        )
        val inactiveBorderColor = colorScheme.outline.copy(alpha = 0.6f)
        val fallbackPrimaryColor = colorScheme.primary
        Surface(
            modifier = Modifier
                .size(size)
                .drawWithContent {
                    drawContent()
                    // Read live accent only when active so inactive list rows never redraw on cover shifts.
                    val mix = activeBorderMix
                    val borderColor = if (mix > 0.005f) {
                        val activeCol = liveAccentProvider?.invoke()?.primary ?: fallbackPrimaryColor
                        lerp(inactiveBorderColor, activeCol, mix)
                    } else {
                        inactiveBorderColor
                    }
                    val strokeW = (0.6.dp + 0.4.dp * mix).toPx()
                    val inset = strokeW * 0.5f
                    val cr = (3.dp.toPx() - inset).coerceAtLeast(0f)
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(inset, inset),
                        size = Size(this.size.width - strokeW, this.size.height - strokeW),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = strokeW),
                    )
                },
            shape = RoundedCornerShape(3.dp),
            color = colorScheme.surfaceVariant,
            shadowElevation = if (isActive) 5.dp else 0.dp,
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
                jacketOverlay?.invoke(this)
            }
        }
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
        .semantics(mergeDescendants = true) {
            role = Role.Button
        }
        .onPlaced { coordsRef.value = it }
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
