package com.platter.music.ui.holiday

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeGraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformHolidayBlizzardShader
import com.platter.music.platform.PlatformHolidayFrostVignette
import com.platter.music.platform.platformHolidayButtonFrost
import com.platter.music.platform.supportsAmbientImageBlur
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

val LocalHolidayDiscFrostEnabled = staticCompositionLocalOf { false }

private val CORNER_ORB_ANCHORS: Array<FloatArray> = arrayOf(
    floatArrayOf(0.11f, 0.11f, 0.16f),
    floatArrayOf(0.89f, 0.14f, 0.18f),
    floatArrayOf(0.16f, 0.86f, 0.15f),
    floatArrayOf(0.85f, 0.84f, 0.17f),
)

@Composable
private fun rememberHolidayClockSec(
    animationsActive: Boolean,
    minStepNs: Long = 0L,
): State<Float> {
    val timeSec = remember { mutableFloatStateOf(2.4f) }
    LaunchedEffect(animationsActive, minStepNs) {
        if (!animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L && (ns - lastNs) < minStepNs) return@withFrameNanos
                if (lastNs != 0L) {
                    timeSec.floatValue += ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                }
                lastNs = ns
            }
        }
    }
    return timeSec
}

@Composable
fun rememberProductionHolidayGlassDecorator(
    enabled: Boolean,
): ((Shape, Dp, Boolean, Boolean, (() -> Size)?) -> Modifier)? {
    if (!enabled) return null
    return remember {
        { shape: Shape, cornerRadius: Dp, elementIsDark: Boolean, isStrong: Boolean, frostReferenceSizeProvider: (() -> Size)? ->
            Modifier.composed {
                val liveAccentProvider = LocalPlatterLiveAccentProvider.current
                val fallbackScheme = MaterialTheme.colorScheme
                val bevelPath = remember { Path() }
                val bevelCache = remember { PineIceBevelCache() }
                Modifier
                    .platformHolidayButtonFrost(
                        shape = shape,
                        cornerRadius = cornerRadius,
                        elementIsDark = elementIsDark,
                        isStrong = isStrong,
                        referenceSizeProvider = frostReferenceSizeProvider,
                    )
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val h = size.height
                        if (w < 10.dp.toPx() || h < 10.dp.toPx()) return@drawWithContent
                        val live = liveAccentProvider?.invoke()
                        val effectiveDark = live?.let { it.darkMix >= 0.5f } ?: elementIsDark
                        val envPrimary = live?.primary ?: fallbackScheme.primary
                        val envSecondary = live?.secondary ?: fallbackScheme.secondary
                        drawPineIceBevelOutline(
                            shape = shape,
                            cache = bevelCache,
                            cachedPath = bevelPath,
                            elementIsDark = effectiveDark,
                            envPrimary = envPrimary,
                            envSecondary = envSecondary,
                        )
                    }
            }
        }
    }
}

@Composable
fun HolidayProductionBackdropLayer(
    isDark: Boolean,
    animationsActive: Boolean,
    showCornerOrbs: Boolean = true,
    modifier: Modifier = Modifier,
) {
    PlatformHolidayFrostVignette(
        isDark = isDark,
        timeSecProvider = { 1.2f },
        modifier = modifier,
    )
    if (!showCornerOrbs) return
    val timeSec = rememberHolidayClockSec(animationsActive, minStepNs = 40_000_000L)
    val orbSprites = remember(isDark) { buildHolidayCornerOrbSprites(isDark) }
    Canvas(modifier = modifier) {
        drawHolidayCornerOrbs(orbSprites = orbSprites, timeSec = timeSec.value)
    }
}

internal fun buildHolidayCornerOrbSprites(isDark: Boolean): Array<ImageBitmap> {
    val alpha = if (isDark) 0.07f else 0.045f
    return Array(CORNER_ORB_ANCHORS.size) { idx ->
        val col = PINE_BOUGH_BULBS[idx % PINE_BOUGH_BULBS.size]
        bakeSnowSprite(64) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to col.copy(alpha = alpha),
                    1f to Color.Transparent,
                    center = Offset(32f, 32f),
                    radius = 31f,
                ),
                radius = 31f,
                center = Offset(32f, 32f),
            )
        }
    }
}

private fun DrawScope.drawHolidayCornerOrbs(
    orbSprites: Array<ImageBitmap>,
    timeSec: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return
    val minDim = minOf(w, h)
    for (idx in CORNER_ORB_ANCHORS.indices) {
        val anchor = CORNER_ORB_ANCHORS[idx]
        val cx = w * (anchor[0] + 0.015f * sin(timeSec * 0.45f + idx))
        val cy = h * (anchor[1] + 0.012f * cos(timeSec * 0.35f + idx))
        val rad = minDim * anchor[2]
        drawSpriteCentered(
            sprite = orbSprites[idx],
            cx = cx,
            cy = cy,
            radiusPx = rad * (32f / 31f),
            alpha = 1f,
        )
    }
}

internal fun computeBeatStormTarget(
    isPlaying: Boolean,
    rhythm: AudioRhythmSnapshot,
): Float {
    if (!isPlaying) return 0f
    val drive = (rhythm.bassPulse * 0.48f + rhythm.energy * 0.34f + rhythm.dynamism * 0.18f).coerceIn(0f, 1f)
    return ((drive - 0.34f) / 0.42f).coerceIn(0f, 1f)
}

/**
 * Depth-weighted 3D parallax offset for snowflakes across pager transitions.
 * Wraps seamlessly inside [-0.08f, 1.08f) matching simulation wrap bounds.
 */
internal fun computeSnowParallaxCoord(
    baseCoord: Float,
    pageOffset: Float,
    plane: Int,
): Float {
    val factor = when (plane) {
        0 -> 0.24f
        1 -> 0.56f
        2 -> 0.88f
        else -> 1.18f
    }
    val span = 1.16f
    var shifted = (baseCoord - pageOffset * factor + 0.08f) % span
    if (shifted < 0f) shifted += span
    return shifted - 0.08f
}

internal class HolidaySnowSpriteAtlas(
    val bokehSprite: ImageBitmap,
    val featheredSprite: ImageBitmap,
    val crystalSprite: ImageBitmap,
    val mistSprite: ImageBitmap,
)

internal class HolidayVignetteBrushCache {
    private var lastW: Float = -1f
    private var lastH: Float = -1f
    private var lastIsDark: Boolean? = null
    private var cachedBrush: Brush? = null

    fun getOrCreate(w: Float, h: Float, isDark: Boolean): Brush {
        val current = cachedBrush
        if (current != null && lastW == w && lastH == h && lastIsDark == isDark) {
            return current
        }
        val mistColor = if (isDark) Color(0xFFA9D8FA) else Color(0xFF7CB2DE)
        val built = Brush.radialGradient(
            0.40f to Color.Transparent,
            1.00f to mistColor,
            center = Offset(w * 0.5f, h * 0.48f),
            radius = maxOf(w, h) * 0.74f,
        )
        lastW = w
        lastH = h
        lastIsDark = isDark
        cachedBrush = built
        return built
    }
}

private fun bakeSnowSprite(sizePx: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx, ImageBitmapConfig.Argb8888, hasAlpha = true)
    val canvas = ComposeGraphicsCanvas(bitmap)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = Size(sizePx.toFloat(), sizePx.toFloat()),
        block = draw,
    )
    bitmap.prepareToDraw()
    return bitmap
}

internal fun buildHolidaySnowSpriteAtlas(isDark: Boolean): HolidaySnowSpriteAtlas {
    val nearPrimary = if (isDark) Color(0xFFF3F9FF) else Color(0xFF426B96)
    val softGlow = if (isDark) Color(0xFFBCE2FF) else Color(0xFFFFFFFF)
    val mistColor = if (isDark) Color(0xFFA9D8FA) else Color(0xFF7CB2DE)

    val bokehSprite = bakeSnowSprite(32) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to nearPrimary,
                0.55f to softGlow.copy(alpha = 0.42f),
                1f to Color.Transparent,
                center = Offset(16f, 16f),
                radius = 15f,
            ),
            radius = 15f,
            center = Offset(16f, 16f),
        )
    }
    val featheredSprite = bakeSnowSprite(32) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to nearPrimary,
                0.52f to softGlow.copy(alpha = 0.52f),
                1f to Color.Transparent,
                center = Offset(16f, 16f),
                radius = 15f,
            ),
            radius = 15f,
            center = Offset(16f, 16f),
        )
    }
    val crystalSprite = bakeSnowSprite(64) {
        drawDendriticSnowflake(
            center = Offset(32f, 32f),
            radius = 21f,
            rotationRad = 0f,
            color = nearPrimary,
            haloColor = softGlow.copy(alpha = 0.30f),
            strokePx = 2.6f,
        )
    }
    val mistSprite = bakeSnowSprite(64) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to mistColor,
                0.55f to softGlow.copy(alpha = 0.35f),
                1f to Color.Transparent,
                center = Offset(32f, 32f),
                radius = 31f,
            ),
            radius = 31f,
            center = Offset(32f, 32f),
        )
    }
    return HolidaySnowSpriteAtlas(
        bokehSprite = bokehSprite,
        featheredSprite = featheredSprite,
        crystalSprite = crystalSprite,
        mistSprite = mistSprite,
    )
}

@Composable
internal fun rememberHolidaySnowSpriteAtlas(isDark: Boolean): HolidaySnowSpriteAtlas =
    remember(isDark) { buildHolidaySnowSpriteAtlas(isDark) }

private fun DrawScope.drawSpriteCentered(
    sprite: ImageBitmap,
    cx: Float,
    cy: Float,
    radiusPx: Float,
    alpha: Float,
    rotationDeg: Float = 0f,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.005f || radiusPx <= 0.25f) return
    if (cx + radiusPx < 0f || cx - radiusPx > size.width || cy + radiusPx < 0f || cy - radiusPx > size.height) {
        return
    }
    val diam = (radiusPx * 2f).roundToInt().coerceAtLeast(2)
    val left = (cx - diam * 0.5f).roundToInt()
    val top = (cy - diam * 0.5f).roundToInt()
    if (rotationDeg != 0f) {
        rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
            drawImage(
                image = sprite,
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(diam, diam),
                alpha = a,
                filterQuality = FilterQuality.Low,
            )
        }
    } else {
        drawImage(
            image = sprite,
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(diam, diam),
            alpha = a,
            filterQuality = FilterQuality.Low,
        )
    }
}

/**
 * Stateful C^1-continuous particle & atmospheric snowstorm simulation.
 * Advances velocity and phase monotonically by dt each frame so fluctuating audio
 * energy never multiplies elapsed time or whips flakes backward.
 */
internal class HolidaySnowfallSimulation(val isLandscape: Boolean) {
    val count: Int = if (isLandscape) 88 else 68
    val baseCount: Int = if (isLandscape) 38 else 28

    val plane = IntArray(count)
    val sizeDp = FloatArray(count)
    val baseAlpha = FloatArray(count)
    val baseFall = FloatArray(count)
    val swayFreq = FloatArray(count)
    val swayAmp = FloatArray(count)
    val rotSpeed = FloatArray(count)
    val rotSpeedDeg = FloatArray(count)
    val speedJitter = FloatArray(count)
    val depthWind = FloatArray(count)
    val depthFall = FloatArray(count)
    val isCrystal = BooleanArray(count)
    val stormThreshold = FloatArray(count)

    val x = FloatArray(count)
    val y = FloatArray(count)
    val vx = FloatArray(count)
    val vy = FloatArray(count)
    val swayPhase = FloatArray(count)
    val rot = FloatArray(count)
    val rotDeg = FloatArray(count)
    val activeAlpha = FloatArray(count)

    var stormLevel: Float = 0f
        internal set
    var beatPeakHold: Float = 0f
        internal set
    var bassGust: Float = 0f
        internal set
    var gustClock: Float = 2.4f
        internal set
    var mistPhase: Float = 0f
        internal set

    init {
        val radToDeg = 180f / PI.toFloat()
        for (i in 0 until count) {
            val pRoll = holidayHash01(i * 11 + 3)
            val p = when {
                pRoll < 0.34f -> 0 // far background behind disc & UI
                pRoll < 0.62f -> 1 // mid-disc: over disc, behind controls
                pRoll < 0.86f -> 2 // controls: over disc & controls, behind nav/queue chrome
                else -> 3          // foreground chrome: over top/bottom buttons, garlands & queue island
            }
            plane[i] = p
            isCrystal[i] = p == 3 || (p == 2 && i % 3 == 0)
            sizeDp[i] = when (p) {
                0 -> 2.0f + holidayHash01(i * 37 + 9) * 1.6f
                1 -> 1.5f + holidayHash01(i * 37 + 9) * 1.1f
                2 -> 2.6f + holidayHash01(i * 37 + 9) * 1.5f
                else -> 3.8f + holidayHash01(i * 37 + 9) * 1.7f
            }
            baseAlpha[i] = when (p) {
                0 -> 0.12f + holidayHash01(i * 41 + 3) * 0.10f
                1 -> 0.28f + holidayHash01(i * 41 + 3) * 0.20f
                2 -> 0.32f + holidayHash01(i * 41 + 3) * 0.22f
                else -> 0.30f + holidayHash01(i * 41 + 3) * 0.22f
            }
            baseFall[i] = when (p) {
                0 -> 0.022f + holidayHash01(i * 13 + 2) * 0.014f
                1 -> 0.038f + holidayHash01(i * 13 + 2) * 0.018f
                2 -> 0.052f + holidayHash01(i * 13 + 2) * 0.022f
                else -> 0.066f + holidayHash01(i * 13 + 2) * 0.026f
            }
            swayFreq[i] = 0.55f + holidayHash01(i * 19 + 7) * 0.60f
            swayAmp[i] = when (p) {
                0 -> 0.011f
                1 -> 0.017f
                2 -> 0.023f
                else -> 0.029f
            }
            val rs = (0.28f + holidayHash01(i * 23 + 5) * 0.26f) * if (i % 2 == 0) 1f else -1f
            rotSpeed[i] = rs
            rotSpeedDeg[i] = rs * radToDeg
            speedJitter[i] = 0.78f + holidayHash01(i * 31 + 13) * 0.48f
            depthWind[i] = when (p) {
                0 -> 0.48f
                1 -> 0.85f
                2 -> 1.20f
                else -> 1.55f
            } * speedJitter[i]
            depthFall[i] = when (p) {
                0 -> 1.45f
                1 -> 2.05f
                2 -> 2.45f
                else -> 2.80f
            }
            stormThreshold[i] = if (i < baseCount) {
                0f
            } else {
                val frac = (i - baseCount).toFloat() / (count - baseCount).coerceAtLeast(1)
                0.06f + frac * 0.66f
            }

            x[i] = -0.06f + holidayHash01(i * 17 + 5) * 1.12f
            y[i] = -0.06f + holidayHash01(i * 29 + 11) * 1.12f
            swayPhase[i] = holidayHash01(i * 43 + 17) * (2f * PI.toFloat())
            rot[i] = i.toFloat()
            rotDeg[i] = (i.toFloat() * radToDeg) % 360f
            activeAlpha[i] = if (i < baseCount) 1f else 0f
            vx[i] = cos(swayPhase[i]) * swayAmp[i] + 0.014f * depthWind[i]
            vy[i] = baseFall[i]
        }
    }

    val planeIndices: Array<IntArray> = Array(4) { target ->
        (0 until count).filter { plane[it] == target }.toIntArray()
    }

    fun step(
        dtSec: Float,
        isPlaying: Boolean,
        rhythm: AudioRhythmSnapshot,
    ) {
        val dt = dtSec.coerceIn(0f, 0.04f)
        if (dt <= 0f) return
        gustClock += dt

        val rawTarget = computeBeatStormTarget(
            isPlaying = isPlaying,
            rhythm = if (isPlaying) rhythm else AudioRhythmSnapshot.ZERO,
        )
        val isCalm = stormLevel < 0.005f && beatPeakHold < 0.005f && rawTarget < 0.005f
        if (isCalm) {
            stormLevel = 0f
            beatPeakHold = 0f
            bassGust = 0f
            for (i in 0 until baseCount) {
                swayPhase[i] += dt * swayFreq[i]
                val nextVx = cos(swayPhase[i]) * swayAmp[i] + 0.014f * depthWind[i]
                val nextVy = baseFall[i]
                vx[i] = nextVx
                vy[i] = nextVy
                x[i] += nextVx * dt
                y[i] += nextVy * dt
                if (isCrystal[i]) {
                    rot[i] += dt * rotSpeed[i]
                    rotDeg[i] = (rotDeg[i] + dt * rotSpeedDeg[i]) % 360f
                }
                if (y[i] > 1.08f) y[i] -= 1.16f
                if (x[i] > 1.08f) x[i] -= 1.16f
                if (x[i] < -0.08f) x[i] += 1.16f
            }
            return
        }

        val holdRate = if (rawTarget > beatPeakHold) 5.0f else 0.65f
        beatPeakHold = smoothExp(beatPeakHold, rawTarget, ratePerSec = holdRate, dtSec = dt)
        val stormRate = if (beatPeakHold > stormLevel) 1.65f else 0.42f
        stormLevel = smoothExp(stormLevel, beatPeakHold, ratePerSec = stormRate, dtSec = dt)
        val rawBass = if (isPlaying) rhythm.bassPulse.coerceIn(0f, 1f) else 0f
        bassGust = smoothExp(
            bassGust,
            rawBass * stormLevel,
            ratePerSec = if (rawBass * stormLevel > bassGust) 4.2f else 1.8f,
            dtSec = dt,
        )

        val gustWave = (0.5f + 0.5f * sin(gustClock * 0.78f) * cos(gustClock * 0.37f + 1.1f)).coerceIn(0f, 1f)
        mistPhase += dt * (0.04f + stormLevel * 0.32f + bassGust * 0.08f)

        // Precompute per-frame exponential blend factors once instead of calling exp() 3-4x per flake.
        val velAlpha = (1f - exp(-3.2f * dt)).coerceIn(0f, 1f)
        val fadeInAlpha = (1f - exp(-2.4f * dt)).coerceIn(0f, 1f)
        val fadeOutAlpha = (1f - exp(-1.4f * dt)).coerceIn(0f, 1f)
        val baseWind = 0.014f + stormLevel * 0.24f + stormLevel * stormLevel * 0.44f +
            stormLevel * gustWave * 0.14f + bassGust * 0.11f
        val calmScale = 1f - stormLevel * 0.78f
        val rotStormMult = 1f + stormLevel * 2.4f
        val extraSpan = (count - baseCount).coerceAtLeast(1)

        for (i in 0 until count) {
            val targetActive = if (i < baseCount) {
                1f
            } else {
                ((stormLevel - stormThreshold[i]) / 0.26f).coerceIn(0f, 1f)
            }
            val dWind = depthWind[i]
            val dFall = depthFall[i]
            if (i >= baseCount && activeAlpha[i] < 0.01f && targetActive > 0.02f) {
                val seed = (i - baseCount).toFloat() / extraSpan
                if (i % 2 == 0) {
                    x[i] = -0.04f + holidayHash01(i * 61 + 3) * 0.96f
                    y[i] = -0.06f
                } else {
                    x[i] = -0.06f
                    y[i] = -0.04f + seed * 0.88f
                }
                vx[i] = baseWind * dWind
                vy[i] = baseFall[i] * (1f + stormLevel * dFall + bassGust * 0.32f)
            }
            val aCur = activeAlpha[i]
            activeAlpha[i] = aCur + (targetActive - aCur) * (if (targetActive > aCur) fadeInAlpha else fadeOutAlpha)
            if (activeAlpha[i] < 0.004f && targetActive <= 0.004f) continue

            swayPhase[i] += dt * swayFreq[i]
            val calmDrift = cos(swayPhase[i]) * swayAmp[i] * calmScale
            val windForward = baseWind * dWind
            val turb = sin(swayPhase[i] * 1.25f + y[i] * 4.5f) * (0.028f * stormLevel * dWind)
            val targetVx = calmDrift + windForward + turb
            val targetVy = baseFall[i] * (1f + stormLevel * dFall + bassGust * 0.32f)

            vx[i] += (targetVx - vx[i]) * velAlpha
            vy[i] += (targetVy - vy[i]) * velAlpha
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            if (isCrystal[i]) {
                rot[i] += dt * rotSpeed[i] * rotStormMult
                rotDeg[i] = (rotDeg[i] + dt * rotSpeedDeg[i] * rotStormMult) % 360f
            }

            if (y[i] > 1.08f) y[i] -= 1.16f
            if (x[i] > 1.08f) x[i] -= 1.16f
            if (x[i] < -0.08f) x[i] += 1.16f
        }
    }
}

@Stable
class HolidaySnowfallState internal constructor(
    internal val simulation: HolidaySnowfallSimulation,
    val enabled: Boolean,
    val isDark: Boolean,
    internal val sprites: HolidaySnowSpriteAtlas,
    internal val sizePx: FloatArray,
    internal val vignetteCache: HolidayVignetteBrushCache,
    internal val pageOffsetProvider: () -> Float,
    internal val rootWidthPxProvider: () -> Float,
    internal val rootHeightPxProvider: () -> Float,
    internal val frameTickProvider: () -> Int,
)

val LocalHolidaySnowfallState = compositionLocalOf<HolidaySnowfallState?> { null }

@Composable
fun rememberHolidaySnowfallState(
    enabled: Boolean,
    isDark: Boolean,
    isLandscape: Boolean,
    animationsActive: Boolean,
    isPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    rootWidthPxProvider: () -> Float,
    rootHeightPxProvider: () -> Float,
    pageOffsetProvider: () -> Float = { 0f },
): HolidaySnowfallState {
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val latestRootWidthPxProvider by rememberUpdatedState(rootWidthPxProvider)
    val latestRootHeightPxProvider by rememberUpdatedState(rootHeightPxProvider)
    val latestPageOffsetProvider by rememberUpdatedState(pageOffsetProvider)
    val sim = remember(isLandscape) { HolidaySnowfallSimulation(isLandscape = isLandscape) }
    val density = LocalDensity.current.density
    val sizePx = remember(sim, density) { FloatArray(sim.count) { i -> sim.sizeDp[i] * density } }
    val sprites = rememberHolidaySnowSpriteAtlas(isDark = isDark)
    val vignetteCache = remember { HolidayVignetteBrushCache() }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(enabled, animationsActive, sim) {
        if (!enabled || !animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val elapsedNs = ns - lastNs
                    val playingNow = latestIsPlaying
                    // Cap snowfall to ~83 Hz while playing/storming and ~62 Hz when calm & paused.
                    val minStepNs = if (playingNow || sim.stormLevel >= 0.02f) 12_000_000L else 16_000_000L
                    if (elapsedNs < minStepNs) return@withFrameNanos
                    val dt = (elapsedNs / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val rhythm = if (playingNow) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                    sim.step(dtSec = dt, isPlaying = playingNow, rhythm = rhythm)
                    frameTick++
                }
                lastNs = ns
            }
        }
    }

    return remember(sim, enabled, isDark, sprites, sizePx, vignetteCache) {
        HolidaySnowfallState(
            simulation = sim,
            enabled = enabled,
            isDark = isDark,
            sprites = sprites,
            sizePx = sizePx,
            vignetteCache = vignetteCache,
            pageOffsetProvider = { latestPageOffsetProvider() },
            rootWidthPxProvider = { latestRootWidthPxProvider() },
            rootHeightPxProvider = { latestRootHeightPxProvider() },
            frameTickProvider = { frameTick },
        )
    }
}

@Composable
fun HolidaySnowPlaneFullCanvas(
    plane: Int,
    includeBackdropOrbs: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val snowState = LocalHolidaySnowfallState.current ?: return
    if (!snowState.enabled) return
    val wantOrbs = includeBackdropOrbs && plane == 0
    val orbSprites = remember(wantOrbs, snowState.isDark) {
        if (wantOrbs) buildHolidayCornerOrbSprites(snowState.isDark) else null
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        snowState.frameTickProvider()
        val pageOffset = snowState.pageOffsetProvider()
        if (size.width <= 2f || size.height <= 2f) return@Canvas
        if (orbSprites != null) {
            drawHolidayCornerOrbs(orbSprites = orbSprites, timeSec = snowState.simulation.gustClock)
        }
        drawHolidaySnowfallPlane(
            sim = snowState.simulation,
            targetPlane = plane,
            isDark = snowState.isDark,
            pageOffset = pageOffset,
            sprites = snowState.sprites,
            precomputedSizePx = snowState.sizePx,
            vignetteCache = snowState.vignetteCache,
        )
    }
}

@Composable
fun HolidaySnowDepthSlot(
    plane: Int,
    zIndex: Float,
    ownerPage: Int = -1,
    modifier: Modifier = Modifier,
) {
    val snowState = LocalHolidaySnowfallState.current ?: return
    if (!snowState.enabled) return
    var slotPosInRoot by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .zIndex(zIndex)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                if (slotPosInRoot != p) {
                    slotPosInRoot = p
                }
            }
            .layout { measurable, _ ->
                val rw = snowState.rootWidthPxProvider().roundToInt().coerceAtLeast(1)
                val rh = snowState.rootHeightPxProvider().roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(rw, rh))
                layout(0, 0) {
                    val pos = slotPosInRoot
                    placeable.place(-pos.x.roundToInt(), -pos.y.roundToInt())
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pageOffset = snowState.pageOffsetProvider()
            if (ownerPage >= 0 && abs(pageOffset - ownerPage) >= 0.999f) return@Canvas
            @Suppress("UNUSED_EXPRESSION")
            snowState.frameTickProvider()
            if (size.width <= 2f || size.height <= 2f) return@Canvas
            drawHolidaySnowfallPlane(
                sim = snowState.simulation,
                targetPlane = plane,
                isDark = snowState.isDark,
                pageOffset = pageOffset,
                sprites = snowState.sprites,
                precomputedSizePx = snowState.sizePx,
                vignetteCache = snowState.vignetteCache,
            )
        }
    }
}

@Composable
fun HolidaySnowfallBackdropLayer(
    isDark: Boolean,
    isLandscape: Boolean,
    animationsActive: Boolean,
    isPlaying: Boolean = false,
    rhythmProvider: () -> AudioRhythmSnapshot = { AudioRhythmSnapshot.ZERO },
    modifier: Modifier = Modifier,
) {
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val sim = remember(isLandscape) { HolidaySnowfallSimulation(isLandscape = isLandscape) }
    val sprites = rememberHolidaySnowSpriteAtlas(isDark = isDark)
    val vignetteCache = remember { HolidayVignetteBrushCache() }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(animationsActive, sim) {
        if (!animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val elapsedNs = ns - lastNs
                    val playingNow = latestIsPlaying
                    // Cap snowfall to ~83 Hz while playing/storming and ~62 Hz when calm & paused.
                    val minStepNs = if (playingNow || sim.stormLevel >= 0.02f) 12_000_000L else 16_000_000L
                    if (elapsedNs < minStepNs) return@withFrameNanos
                    val dt = (elapsedNs / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val rhythm = if (playingNow) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                    sim.step(dtSec = dt, isPlaying = playingNow, rhythm = rhythm)
                    frameTick++
                }
                lastNs = ns
            }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        for (p in 0..3) {
            drawHolidaySnowfallPlane(
                sim = sim,
                targetPlane = p,
                isDark = isDark,
                sprites = sprites,
                vignetteCache = vignetteCache,
            )
        }
    }
}

internal fun DrawScope.drawHolidaySnowfallPlane(
    sim: HolidaySnowfallSimulation,
    targetPlane: Int,
    isDark: Boolean,
    pageOffset: Float = 0f,
    sprites: HolidaySnowSpriteAtlas? = null,
    precomputedSizePx: FloatArray? = null,
    vignetteCache: HolidayVignetteBrushCache? = null,
) {
    val w = size.width
    val h = size.height
    val storm = sim.stormLevel.coerceIn(0f, 1f)
    val nearPrimary = if (isDark) Color(0xFFF3F9FF) else Color(0xFF426B96)
    val softGlow = if (isDark) Color(0xFFBCE2FF) else Color(0xFFFFFFFF)
    val mistColor = if (isDark) Color(0xFFA9D8FA) else Color(0xFF7CB2DE)

    // Atmospheric drifting mist veil belongs strictly to the background plane (0)
    if (targetPlane == 0 && storm > 0.02f) {
        val edgeMistAlpha = (if (isDark) 0.11f else 0.065f) * storm
        if (vignetteCache != null) {
            drawRect(
                brush = vignetteCache.getOrCreate(w, h, isDark),
                alpha = edgeMistAlpha,
            )
        } else {
            drawRect(
                brush = Brush.radialGradient(
                    0.40f to Color.Transparent,
                    1.00f to mistColor.copy(alpha = edgeMistAlpha),
                    center = Offset(w * 0.5f, h * 0.48f),
                    radius = maxOf(w, h) * 0.74f,
                ),
            )
        }
        for (c in 0 until 3) {
            val driftBase = (sim.mistPhase * (0.28f + c * 0.14f) + holidayHash01(c * 47 + 9)) % 1.6f - 0.30f
            val cyBase = 0.22f + c * 0.28f + 0.04f * sin(sim.gustClock * 0.42f + c * 1.9f)
            val mxNorm = if (!sim.isLandscape && pageOffset != 0f) {
                var sx = (driftBase - pageOffset * 0.18f + 0.30f) % 1.6f
                if (sx < 0f) sx += 1.6f
                sx - 0.30f
            } else {
                driftBase
            }
            val myNorm = if (sim.isLandscape && pageOffset != 0f) {
                var sy = (cyBase - pageOffset * 0.18f + 0.30f) % 1.6f
                if (sy < 0f) sy += 1.6f
                sy - 0.30f
            } else {
                cyBase
            }
            val cloudCenter = Offset(mxNorm * w, myNorm * h)
            val cloudRad = maxOf(w, h) * (0.38f + c * 0.08f)
            val cloudAlpha = (if (isDark) 0.075f else 0.045f) * storm
            if (sprites != null) {
                drawSpriteCentered(
                    sprite = sprites.mistSprite,
                    cx = cloudCenter.x,
                    cy = cloudCenter.y,
                    radiusPx = cloudRad * (32f / 31f),
                    alpha = cloudAlpha,
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to mistColor.copy(alpha = cloudAlpha),
                        0.55f to softGlow.copy(alpha = cloudAlpha * 0.35f),
                        1f to Color.Transparent,
                        center = cloudCenter,
                        radius = cloudRad,
                    ),
                    radius = cloudRad,
                    center = cloudCenter,
                )
            }
        }
    }

    val indices = sim.planeIndices[targetPlane.coerceIn(0, 3)]
    for (idx in indices.indices) {
        val i = indices[idx]
        val active = sim.activeAlpha[i]
        if (active <= 0.008f) continue
        val nx = if (!sim.isLandscape && pageOffset != 0f) {
            computeSnowParallaxCoord(sim.x[i], pageOffset, targetPlane)
        } else {
            sim.x[i]
        }
        val ny = if (sim.isLandscape && pageOffset != 0f) {
            computeSnowParallaxCoord(sim.y[i], pageOffset, targetPlane)
        } else {
            sim.y[i]
        }
        val cx = nx * w
        val cy = ny * h

        val r = if (precomputedSizePx != null) precomputedSizePx[i] else sim.sizeDp[i].dp.toPx()
        when (targetPlane) {
            0 -> {
                val alpha = (sim.baseAlpha[i] * active * (1f + storm * 0.25f)).coerceAtMost(0.30f)
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.bokehSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (16f / 15f),
                        alpha = alpha,
                    )
                } else {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to nearPrimary.copy(alpha = alpha),
                            0.55f to softGlow.copy(alpha = alpha * 0.42f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r,
                        ),
                        radius = r,
                        center = center,
                    )
                }
            }
            1 -> {
                val alpha = (sim.baseAlpha[i] * active * (1f + storm * 0.25f)).coerceAtMost(0.62f)
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.featheredSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * 1.45f * (16f / 15f),
                        alpha = alpha,
                    )
                } else {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to nearPrimary.copy(alpha = alpha),
                            0.52f to softGlow.copy(alpha = alpha * 0.52f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r * 1.45f,
                        ),
                        radius = r * 1.45f,
                        center = center,
                    )
                }
            }
            2 -> {
                val alpha = (sim.baseAlpha[i] * active * (1f + storm * 0.25f)).coerceAtMost(0.66f)
                if (sim.isCrystal[i]) {
                    if (sprites != null) {
                        drawSpriteCentered(
                            sprite = sprites.crystalSprite,
                            cx = cx,
                            cy = cy,
                            radiusPx = r * (32f / 21f),
                            alpha = alpha,
                            rotationDeg = sim.rotDeg[i],
                        )
                    } else {
                        drawDendriticSnowflake(
                            center = Offset(cx, cy),
                            radius = r,
                            rotationRad = sim.rot[i],
                            color = nearPrimary.copy(alpha = alpha),
                            haloColor = softGlow.copy(alpha = alpha * 0.26f),
                            strokePx = 0.68.dp.toPx(),
                        )
                    }
                } else if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.featheredSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * 1.35f * (16f / 15f),
                        alpha = alpha,
                    )
                } else {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to nearPrimary.copy(alpha = alpha),
                            0.52f to softGlow.copy(alpha = alpha * 0.52f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r * 1.35f,
                        ),
                        radius = r * 1.35f,
                        center = center,
                    )
                }
            }
            else -> {
                val alpha = (sim.baseAlpha[i] * active * (1f + storm * 0.20f)).coerceAtMost(0.58f)
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.crystalSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (32f / 21f),
                        alpha = alpha,
                        rotationDeg = sim.rotDeg[i],
                    )
                } else {
                    drawDendriticSnowflake(
                        center = Offset(cx, cy),
                        radius = r,
                        rotationRad = sim.rot[i],
                        color = nearPrimary.copy(alpha = alpha),
                        haloColor = softGlow.copy(alpha = alpha * 0.30f),
                        strokePx = 0.78.dp.toPx(),
                    )
                }
            }
        }
    }
}

@Composable
fun HolidayTopGarlandOverlay(
    isDark: Boolean,
    isLandscape: Boolean,
    statusTopDp: Dp,
    animationsActive: Boolean,
    isPlaying: Boolean = false,
    rhythmProvider: () -> AudioRhythmSnapshot = { AudioRhythmSnapshot.ZERO },
    scrollOffsetPxProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
    val sharedSnow = LocalHolidaySnowfallState.current
    val syncToSnow = sharedSnow != null && sharedSnow.enabled
    val garlandState = remember { floatArrayOf(2.4f, 0f, 0f) } // timeSec, smoothEnergy, smoothBeat
    val lastGarlandNs = remember { longArrayOf(0L) }
    var fallbackTick by remember { mutableIntStateOf(0) }

    val overlayHeight = statusTopDp + 52.dp
    val density = LocalDensity.current
    val offscreenCutoffPx = with(density) { (overlayHeight + 8.dp).toPx() }
    val latestScrollOffsetProvider by rememberUpdatedState(scrollOffsetPxProvider)
    LaunchedEffect(animationsActive, offscreenCutoffPx, syncToSnow) {
        if (!animationsActive || syncToSnow) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                val dy = latestScrollOffsetProvider().coerceAtLeast(0f)
                if (dy >= offscreenCutoffPx) {
                    lastNs = ns
                    return@withFrameNanos
                }
                val playingNow = latestIsPlaying
                val minStepNs = if (playingNow) 25_000_000L else 40_000_000L
                if (lastNs != 0L && (ns - lastNs) < minStepNs) return@withFrameNanos
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                    garlandState[0] += dt
                    val targetRhythm = if (playingNow) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                    val targetEnergy = if (playingNow) targetRhythm.energy.coerceIn(0f, 1f) else 0f
                    val targetBeat = if (playingNow) maxOf(targetRhythm.bassPulse, targetRhythm.midPulse * 0.72f).coerceIn(0f, 1f) else 0f
                    garlandState[1] = smoothExp(garlandState[1], targetEnergy, ratePerSec = 9f, dtSec = dt)
                    garlandState[2] = smoothExp(garlandState[2], targetBeat, ratePerSec = 14f, dtSec = dt)
                    fallbackTick++
                }
                lastNs = ns
            }
        }
    }

    val garlandCache = remember { HolidayGarlandCache() }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(overlayHeight)
            .graphicsLayer {
                val dy = scrollOffsetPxProvider().coerceAtLeast(0f)
                translationY = -dy
                val fadeSpan = (statusTopDp + 44.dp).toPx().coerceAtLeast(1f)
                alpha = (1f - (dy / fadeSpan)).coerceIn(0f, 1f)
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val dy = scrollOffsetPxProvider().coerceAtLeast(0f)
        if (dy >= h + 8.dp.toPx()) return@Canvas

        if (syncToSnow) {
            if (animationsActive) {
                @Suppress("UNUSED_EXPRESSION")
                sharedSnow!!.frameTickProvider()
                val nowNs = System.nanoTime()
                val prevNs = lastGarlandNs[0]
                if (prevNs == 0L || (nowNs - prevNs) >= 28_000_000L) {
                    if (prevNs != 0L) {
                        val dt = ((nowNs - prevNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                        val playingNow = latestIsPlaying
                        garlandState[0] += dt
                        val targetRhythm = if (playingNow) latestRhythmProvider() else AudioRhythmSnapshot.ZERO
                        val targetEnergy = if (playingNow) targetRhythm.energy.coerceIn(0f, 1f) else 0f
                        val targetBeat = if (playingNow) maxOf(targetRhythm.bassPulse, targetRhythm.midPulse * 0.72f).coerceIn(0f, 1f) else 0f
                        garlandState[1] = smoothExp(garlandState[1], targetEnergy, ratePerSec = 9f, dtSec = dt)
                        garlandState[2] = smoothExp(garlandState[2], targetBeat, ratePerSec = 14f, dtSec = dt)
                    }
                    lastGarlandNs[0] = nowNs
                }
            }
        } else {
            @Suppress("UNUSED_EXPRESSION")
            fallbackTick
        }

        val live = liveAccentProvider?.invoke()
        val effectiveDark = live?.let { it.darkMix >= 0.5f } ?: isDark
        val pri = live?.primary ?: fallbackScheme.primary
        val sec = live?.secondary ?: fallbackScheme.secondary
        val baseY = (statusTopDp - 8.dp).coerceAtLeast(2.dp).toPx()
        drawPineBoughGarland(
            isDark = effectiveDark,
            timeSec = garlandState[0],
            width = w,
            baseY = baseY,
            isLandscape = isLandscape,
            primaryColor = pri,
            secondaryColor = sec,
            audioEnergy = garlandState[1],
            beatPulse = garlandState[2],
            cache = garlandCache,
        )
    }
}

@Composable
fun HolidayProductionForegroundLayer(
    isDark: Boolean,
    isLandscape: Boolean,
    statusTopDp: Dp,
    animationsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val timeSec = rememberHolidayClockSec(animationsActive, minStepNs = 32_000_000L)
    val garlandCache = remember { HolidayGarlandCache() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val t = timeSec.value
        val baseY = (statusTopDp - 8.dp).coerceAtLeast(2.dp).toPx()
        drawPineBoughGarland(
            isDark = isDark,
            timeSec = t,
            width = w,
            baseY = baseY,
            isLandscape = isLandscape,
            cache = garlandCache,
        )
    }
}

/**
 * Swirling icy snowstorm / mini-blizzard erupting outward from the vinyl disc on Like when Holiday mode is enabled.
 */
@Composable
fun HolidayLikeBlizzardOverlay(
    burstEpoch: Int,
    originPxProvider: (() -> Offset)? = null,
    isDark: Boolean,
    onFrameTick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    var lastHandledEpoch by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(1f) }
    var isStorming by remember { mutableStateOf(false) }

    LaunchedEffect(burstEpoch) {
        if (burstEpoch <= lastHandledEpoch) return@LaunchedEffect
        lastHandledEpoch = burstEpoch
        if (!animationsActive) {
            isStorming = false
            progress = 1f
            onFrameTick?.invoke()
            return@LaunchedEffect
        }
        progress = 0f
        isStorming = true
        onFrameTick?.invoke()
        try {
            val startNanos = withFrameNanos { it }
            val durationNs = 1_550_000_000f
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
            isStorming = false
            onFrameTick?.invoke()
        }
    }

    LaunchedEffect(animationsActive) {
        if (!animationsActive) {
            isStorming = false
            progress = 1f
        }
    }

    if (!isStorming || !animationsActive) return
    val sprites = rememberHolidaySnowSpriteAtlas(isDark = isDark)

    val canBlur = remember { supportsAmbientImageBlur() }
    val mistBlurLayer = if (canBlur) rememberGraphicsLayer() else null
    var lastMistBlurPx by remember { mutableFloatStateOf(-1f) }
    if (mistBlurLayer != null) {
        DisposableEffect(mistBlurLayer) {
            onDispose { mistBlurLayer.renderEffect = null }
        }
    }

    // Soft diffused frost-mist pulse + swirling wind ribbons under downscaled 0.35x blur behind the disc
    Canvas(modifier = modifier.fillMaxSize()) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f || p >= 0.999f) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val origin = originPxProvider?.invoke() ?: Offset(w * 0.5f, h * 0.44f)
        val maxR = maxOf(w, h) * 0.68f
        val mistEnv = kotlin.math.sin((p * PI).coerceIn(0.0, PI)).toFloat().pow(0.85f)
        val coldMist = if (isDark) Color(0xFFCFEFFF) else Color(0xFF8EC6F2)
        val frostRing = if (isDark) Color(0xFFF0F9FF) else Color(0xFFB5DCF8)
        val mistR = (maxR * (0.24f + 0.72f * (1f - (1f - p).pow(2.2f)))).coerceAtLeast(1f)

        val dpToPx = density
        val drawMist: DrawScope.() -> Unit = {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to Color.Transparent,
                    0.35f to coldMist.copy(alpha = (if (isDark) 0.24f else 0.16f) * mistEnv),
                    0.68f to frostRing.copy(alpha = (if (isDark) 0.30f else 0.20f) * mistEnv),
                    1.00f to Color.Transparent,
                    center = origin,
                    radius = mistR,
                ),
                radius = mistR,
                center = origin,
            )

            for (i in 0 until 18) {
                val baseAng = i * (2f * PI.toFloat() / 18f) + holidayHash01(i * 19 + 5) * 0.4f
                val delayFrac = holidayHash01(i * 13 + 7) * 0.18f
                val st = ((p - delayFrac) / (1f - delayFrac)).coerceIn(0f, 1f)
                if (st <= 0.01f || st >= 0.99f) continue

                val ease = 1f - (1f - st).pow(2.2f)
                val radialScale = 0.56f + holidayHash01(i * 31 + 3) * 0.52f
                val spiralTwist = st * (1.15f + holidayHash01(i * 23) * 0.6f)
                val rPos = maxR * (0.16f + 0.84f * ease) * radialScale
                val windDriftX = st * st * 42f * dpToPx * (0.5f + holidayHash01(i * 41) * 0.7f)
                val px = origin.x + cos(baseAng + spiralTwist) * rPos + windDriftX
                val py = origin.y + sin(baseAng + spiralTwist) * rPos + st * 18f * dpToPx
                val puffRad = (24f + holidayHash01(i * 47) * 32f) * dpToPx * (0.5f + 0.6f * st)
                val a = ((0.14f + holidayHash01(i * 53) * 0.14f) * (1f - st).pow(1.1f) *
                    kotlin.math.sin((st * PI).coerceIn(0.0, PI)).toFloat()).coerceIn(0f, 0.28f)
                drawSpriteCentered(
                    sprite = sprites.mistSprite,
                    cx = px,
                    cy = py,
                    radiusPx = puffRad * (32f / 31f),
                    alpha = a,
                )
            }
        }

        if (mistBlurLayer != null) {
            val blurScale = 0.35f
            val bw = (w * blurScale).roundToInt().coerceAtLeast(2)
            val bh = (h * blurScale).roundToInt().coerceAtLeast(2)
            val sx = bw.toFloat() / w
            val sy = bh.toFloat() / h
            val scaledBlurPx = (14.dp.toPx() * blurScale).coerceAtLeast(1f)
            if (mistBlurLayer.renderEffect == null || abs(lastMistBlurPx - scaledBlurPx) > 0.25f) {
                mistBlurLayer.renderEffect = BlurEffect(
                    renderEffect = null,
                    radiusX = scaledBlurPx,
                    radiusY = scaledBlurPx,
                    edgeTreatment = TileMode.Clamp,
                )
                lastMistBlurPx = scaledBlurPx
            }
            mistBlurLayer.record(size = IntSize(bw, bh)) {
                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                    drawMist()
                }
            }
            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                drawLayer(mistBlurLayer)
            }
        } else {
            drawMist()
        }
    }

    // Multi-depth swirling crystalline snowflakes over the diffused mist
    Canvas(modifier = modifier.fillMaxSize()) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f || p >= 0.999f) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val origin = originPxProvider?.invoke() ?: Offset(w * 0.5f, h * 0.44f)
        val maxR = maxOf(w, h) * 0.72f

        for (i in 0 until 56) {
            val layer = i % 3
            val delay = holidayHash01(i * 17 + 1) * 0.24f
            val st = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
            if (st <= 0.01f || st >= 0.99f) continue

            val ease = 1f - (1f - st).pow(2.1f)
            val baseAng = i * (2f * PI.toFloat() / 56f) + holidayHash01(i * 29 + 11) * 0.9f
            val swirl = st * (1.1f + holidayHash01(i * 37) * 0.9f)
            val radialTarget = maxR * (0.20f + 0.85f * holidayHash01(i * 43 + 3))
            val radius = radialTarget * (0.18f + 0.82f * ease)
            val driftX = st * st * (28f + holidayHash01(i * 53) * 34f).dp.toPx()
            val driftY = st * st * (18f + holidayHash01(i * 59) * 24f).dp.toPx()
            val cx = origin.x + cos(baseAng + swirl) * radius + driftX
            val cy = origin.y + sin(baseAng + swirl) * radius + driftY

            val env = kotlin.math.sin((st * PI).coerceIn(0.0, PI)).toFloat().pow(0.7f)
            val alpha = ((0.32f + holidayHash01(i * 61) * 0.50f) * env * (1f - st * 0.35f)).coerceIn(0f, 0.88f)
            if (alpha <= 0.01f) continue

            when (layer) {
                0 -> {
                    val r = (3.4f + holidayHash01(i * 71) * 3.0f).dp.toPx()
                    drawSpriteCentered(
                        sprite = sprites.bokehSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (16f / 15f),
                        alpha = alpha * 0.58f,
                    )
                }
                1 -> {
                    val r = (1.5f + holidayHash01(i * 73) * 1.6f).dp.toPx()
                    drawSpriteCentered(
                        sprite = sprites.featheredSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * 1.45f * (16f / 15f),
                        alpha = alpha * 0.92f,
                    )
                }
                else -> {
                    val r = (3.6f + holidayHash01(i * 79) * 2.8f).dp.toPx()
                    val rot = p * 4.5f + i * 0.8f
                    drawSpriteCentered(
                        sprite = sprites.crystalSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (32f / 21f),
                        alpha = alpha * 0.88f,
                        rotationDeg = rot * (180f / PI.toFloat()),
                    )
                }
            }
        }
    }
}

@Composable
fun HolidayBlizzardTransitionOverlay(
    progressProvider: () -> Float,
    originNorm: Offset,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val sprites = rememberHolidaySnowSpriteAtlas(isDark = isDark)
    PlatformHolidayBlizzardShader(
        progressProvider = progressProvider,
        originNorm = originNorm,
        isDark = isDark,
        timeSecProvider = timeSecProvider,
        modifier = modifier,
    )
    Canvas(modifier = modifier) {
        val p = progressProvider().coerceIn(0f, 1f)
        if (p <= 0.001f || p >= 0.999f) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val t = timeSecProvider()
        val intensity = when {
            p < 0.16f -> (p / 0.16f)
            p < 0.66f -> 1f
            else -> (1f - (p - 0.66f) / 0.34f).coerceIn(0f, 1f)
        }
        if (intensity <= 0.008f) return@Canvas

        val ox = w * originNorm.x
        val oy = h * originNorm.y
        val maxSpan = maxOf(w, h)
        val eyeClearFactor = ((p - 0.58f) / 0.42f).coerceIn(0f, 1f)

        fun eyeAttenuation(nx: Float, ny: Float, clearStrength: Float): Float {
            if (eyeClearFactor <= 0.001f) return 1f
            val dx = (nx - 0.5f) * (w / maxSpan)
            val dy = (ny - 0.5f) * (h / maxSpan)
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            val clearR = eyeClearFactor * 0.68f
            val edge = ((dist - (clearR - 0.22f)) / 0.26f).coerceIn(0f, 1f)
            return ((1f - clearStrength) + clearStrength * edge).coerceIn(0f, 1f)
        }

        // 0. Volumetric swirling cold-mist clouds from tap origin into full blizzard
        val burstEnvelope = (p / 0.35f).coerceIn(0f, 1f) * (1f - ((p - 0.52f) / 0.48f).coerceIn(0f, 1f))
        if (burstEnvelope > 0.01f) {
            val cloudReach = maxSpan * (0.12f + 0.86f * (1f - (1f - p).pow(1.85f)))
            for (c in 0 until 8) {
                val cAng = c * (2f * PI.toFloat() / 8f) + p * (0.9f + (c % 3) * 0.25f)
                val r = cloudReach * (0.30f + 0.65f * holidayHash01(c * 29 + 7))
                val windShiftX = p * p * w * (0.28f + 0.16f * holidayHash01(c * 17))
                val windShiftY = p * p * h * (0.10f + 0.08f * holidayHash01(c * 23))
                val cx = ox + cos(cAng) * r + windShiftX
                val cy = oy + sin(cAng) * r + windShiftY
                val cloudR = maxSpan * (0.26f + 0.18f * holidayHash01(c * 41))
                val eyeMod = eyeAttenuation(cx / w, cy / h, 0.78f)
                val a = (0.16f * burstEnvelope * eyeMod).coerceIn(0f, 0.22f)
                if (a > 0.005f) {
                    drawSpriteCentered(
                        sprite = sprites.mistSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = cloudR * (32f / 31f),
                        alpha = a,
                    )
                }
            }
        }

        // 1. Fine dense wind-driven ice powder (pure particles, no lines)
        for (i in 0 until 72) {
            val xSeed = holidayHash01(i * 19 + 3)
            val ySeed = holidayHash01(i * 31 + 7)
            val spd = 0.62f + holidayHash01(i * 13 + 5) * 0.74f
            val swirlX = sin(t * 1.15f + ySeed * 6.28f + i * 0.37f) * 0.025f
            val swirlY = cos(t * 0.95f + xSeed * 6.28f + i * 0.53f) * 0.028f
            val nx = ((xSeed + p * spd * 1.48f + swirlX) % 1.24f) - 0.12f
            val ny = ((ySeed + p * spd * 0.62f + swirlY) % 1.20f) - 0.10f
            val eyeMod = eyeAttenuation(nx, ny, 0.85f)
            val r = (1.0f + holidayHash01(i * 43 + 11) * 1.1f).dp.toPx() * (0.75f + 0.35f * intensity)
            val a = ((0.30f + holidayHash01(i * 59 + 1) * 0.42f) * intensity * eyeMod).coerceIn(0f, 0.82f)
            if (a <= 0.01f) continue
            drawSpriteCentered(
                sprite = sprites.bokehSprite,
                cx = nx * w,
                cy = ny * h,
                radiusPx = r * 1.6f * (16f / 15f),
                alpha = a,
            )
        }

        // 2. Mid volumetric feathered snowflakes in swirling turbulence
        for (i in 0 until 52) {
            val xSeed = holidayHash01(i * 47 + 13)
            val ySeed = holidayHash01(i * 61 + 19)
            val spd = 0.48f + holidayHash01(i * 37 + 2) * 0.56f
            val swirlX = sin(t * 0.82f + i * 0.91f) * 0.036f
            val swirlY = cos(t * 0.74f + i * 1.17f) * 0.034f
            val nx = ((xSeed + p * spd * 1.18f + swirlX) % 1.24f) - 0.12f
            val ny = ((ySeed + p * spd * 0.54f + swirlY) % 1.20f) - 0.10f
            val eyeMod = eyeAttenuation(nx, ny, 0.88f)
            val r = (2.1f + holidayHash01(i * 71 + 5) * 2.2f).dp.toPx() * (0.72f + 0.34f * intensity)
            val a = ((0.38f + holidayHash01(i * 83 + 9) * 0.44f) * intensity * eyeMod).coerceIn(0f, 0.88f)
            if (a <= 0.01f) continue
            drawSpriteCentered(
                sprite = sprites.featheredSprite,
                cx = nx * w,
                cy = ny * h,
                radiusPx = r * 1.55f * (16f / 15f),
                alpha = a,
            )
        }

        // 3. Detailed crystalline 6-branch dendritic hero snowflakes
        for (i in 0 until 26) {
            val xSeed = holidayHash01(i * 53 + 11)
            val ySeed = holidayHash01(i * 67 + 17)
            val spd = 0.56f + holidayHash01(i * 73) * 0.64f
            val nx = ((xSeed + p * spd * 1.05f + sin(t * 0.9f + i) * 0.025f) % 1.22f) - 0.11f
            val ny = ((ySeed + p * spd * 0.48f + cos(t * 0.8f + i * 1.3f) * 0.025f) % 1.20f) - 0.10f
            val eyeMod = eyeAttenuation(nx, ny, 0.90f)
            val rad = (4.0f + holidayHash01(i * 79) * 4.2f).dp.toPx() * (0.72f + 0.34f * intensity)
            val alpha = ((0.44f + holidayHash01(i * 89) * 0.42f) * intensity * eyeMod).coerceIn(0f, 0.92f)
            if (alpha <= 0.01f) continue
            val rot = t * (0.95f + holidayHash01(i * 97) * 0.9f) * (if (i % 2 == 0) 1f else -1f) + i * 0.7f
            drawSpriteCentered(
                sprite = sprites.crystalSprite,
                cx = nx * w,
                cy = ny * h,
                radiusPx = rad * (32f / 21f),
                alpha = alpha,
                rotationDeg = rot * (180f / PI.toFloat()),
            )
        }

        // 4. Foreground macro out-of-focus bokeh snowflakes rushing near lens during storm crest
        val macroEnv = ((p - 0.10f) / 0.25f).coerceIn(0f, 1f) * (1f - ((p - 0.60f) / 0.35f).coerceIn(0f, 1f))
        if (macroEnv > 0.01f) {
            for (i in 0 until 10) {
                val xSeed = holidayHash01(i * 101 + 29)
                val ySeed = holidayHash01(i * 107 + 41)
                val spd = 0.88f + holidayHash01(i * 109) * 0.65f
                val nx = ((xSeed + p * spd * 1.65f) % 1.36f) - 0.18f
                val ny = ((ySeed + p * spd * 0.72f) % 1.28f) - 0.14f
                val r = (14f + holidayHash01(i * 113) * 16f).dp.toPx()
                val eyeMod = eyeAttenuation(nx, ny, 0.72f)
                val a = ((0.12f + holidayHash01(i * 127) * 0.12f) * macroEnv * eyeMod).coerceIn(0f, 0.26f)
                if (a <= 0.005f) continue
                drawSpriteCentered(
                    sprite = sprites.mistSprite,
                    cx = nx * w,
                    cy = ny * h,
                    radiusPx = r * (32f / 31f),
                    alpha = a,
                )
            }
        }
    }
}

private val PINE_BOUGH_BULBS = listOf(
    Color(0xFFFFD478),
    Color(0xFFF25C54),
    Color(0xFFE6F6FF),
    Color(0xFFFFEAB5),
)

internal fun quantizeRgb4(color: Color): Int {
    val argb = color.toArgb()
    val r = (argb ushr 20) and 0xF
    val g = (argb ushr 12) and 0xF
    val b = (argb ushr 4) and 0xF
    return (r shl 8) or (g shl 4) or b
}

internal class HolidayGarlandCache {
    var staticBitmap: ImageBitmap? = null
    var glowSprites: Array<ImageBitmap>? = null
    var bulbSprites: Array<ImageBitmap>? = null
    var bulbX: FloatArray = FloatArray(0)
    var bulbY: FloatArray = FloatArray(0)
    var bulbCount: Int = 0
    private var lastW: Int = -1
    private var lastH: Int = -1
    private var lastBaseY: Int = -1
    private var lastDensity: Float = -1f
    private var lastIsDark: Boolean? = null
    private var lastIsLandscape: Boolean? = null
    private var lastPriQ: Int = -1
    private var lastSecQ: Int = -1
    private var lastColorBakeNs: Long = 0L

    fun ensureStaticAndSprites(
        wInt: Int,
        hInt: Int,
        baseYPx: Float,
        density: Float,
        layoutDirection: LayoutDirection,
        isDark: Boolean,
        isLandscape: Boolean,
        primaryColor: Color,
        secondaryColor: Color,
    ) {
        val baseYInt = baseYPx.roundToInt()
        val priQ = quantizeRgb4(primaryColor)
        val secQ = quantizeRgb4(secondaryColor)
        val layoutChanged = staticBitmap == null ||
            lastW != wInt ||
            lastH != hInt ||
            lastBaseY != baseYInt ||
            lastDensity != density ||
            lastIsDark != isDark ||
            lastIsLandscape != isLandscape
        val colorChanged = glowSprites == null || bulbSprites == null || lastIsDark != isDark || lastPriQ != priQ || lastSecQ != secQ
        val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
        // Throttle color-only bulb sprite rebakes during crossfades so swipes never spike frame time.
        if (!layoutChanged && (!colorChanged || (lastColorBakeNs != 0L && (nowNs - lastColorBakeNs) < 300_000_000L))) {
            return
        }

        if (layoutChanged) {
        val width = wInt.toFloat()
        val segments = if (isLandscape) 5 else 3
        val segW = width / segments
        val sag = (if (isLandscape) 15f else 13f) * density
        fun curvePos(t: Float): Offset {
            val x = width * t
            val segT = (t * segments) % 1f
            val y = baseYPx + 2.4f * (1f - segT) * segT * sag
            return Offset(x, y)
        }
        fun curveTangentDeg(t: Float): Float {
            val p0 = curvePos((t - 0.005f).coerceIn(0f, 1f))
            val p1 = curvePos((t + 0.005f).coerceIn(0f, 1f))
            return Math.toDegrees(atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())).toFloat()
        }

        val count = (width / (29f * density)).toInt().coerceIn(10, 28)
        if (bulbX.size != count) {
            bulbX = FloatArray(count)
            bulbY = FloatArray(count)
        }
        bulbCount = count
        val baseBulbR = 3.5f * density
        for (i in 1 until count) {
            val anchor = curvePos(i.toFloat() / count.toFloat())
            bulbX[i] = anchor.x
            bulbY[i] = anchor.y + baseBulbR * 1.15f
        }

        val bmp = ImageBitmap(wInt, hInt, ImageBitmapConfig.Argb8888, hasAlpha = true)
        val canvas = ComposeGraphicsCanvas(bmp)
        CanvasDrawScope().draw(
            density = Density(density),
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(wInt.toFloat(), hInt.toFloat()),
        ) {
            val secAmbient = lerp(secondaryColor, Color(0xFF0E2B1E), 0.78f)
            val frostHighlight = lerp(
                if (isDark) Color(0xFFE2F2FF) else Color(0xFF6B94BA),
                lerp(primaryColor, Color.White, if (isDark) 0.55f else 0.35f),
                0.32f,
            )
            val needleCount = (width / 6.dp.toPx()).toInt().coerceIn(48, 150)
            for (i in 0..needleCount) {
                val t = i.toFloat() / needleCount.toFloat()
                val pt = curvePos(t)
                val h = holidayHash01(i * 43 + 17)
                val angDeg = curveTangentDeg(t) + (if (i % 2 == 0) 1f else -1f) * (35f + h * 48f)
                val len = 7.dp.toPx() + h * 6.dp.toPx()
                val angRad = Math.toRadians(angDeg.toDouble())
                val end = Offset(pt.x + len * cos(angRad).toFloat(), pt.y + len * sin(angRad).toFloat())
                val pineRaw = when {
                    i % 4 == 0 -> if (isDark) Color(0xFF2E7A56) else Color(0xFF1F5E40)
                    i % 3 == 0 -> Color(0xFF17452F)
                    else -> Color(0xFF1E573B)
                }
                val pineBase = lerp(pineRaw, secAmbient, 0.18f)
                drawLine(
                    color = pineBase.copy(alpha = 0.90f),
                    start = pt,
                    end = end,
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                if (i % 2 == 0) {
                    val frostTipStart = Offset(pt.x + (end.x - pt.x) * 0.58f, pt.y + (end.y - pt.y) * 0.58f)
                    drawLine(
                        color = frostHighlight.copy(alpha = if (isDark) 0.72f else 0.65f),
                        start = frostTipStart,
                        end = end,
                        strokeWidth = 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            val mainWire = Path().apply {
                moveTo(0f, baseYPx)
                for (s in 0 until segments) {
                    val x0 = s * segW
                    val x2 = (s + 1) * segW
                    quadraticTo((x0 + x2) * 0.5f, baseYPx + sag * 1.2f, x2, baseYPx)
                }
            }
            val wireDark = if (isDark) Color(0xFF28342A) else Color(0xFF2F3B30)
            val wireHighlight = if (isDark) Color(0xFF7D6B4F) else Color(0xFF69583E)
            drawPath(path = mainWire, color = wireDark.copy(alpha = 0.92f), style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path = mainWire, color = wireHighlight.copy(alpha = 0.48f), style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round))

            val socketColor = if (isDark) Color(0xFF2B2A28) else Color(0xFF3A352E)
            for (i in 1 until count) {
                val t = i.toFloat() / count.toFloat()
                val anchor = curvePos(t)
                val rotDeg = curveTangentDeg(t)
                rotate(degrees = rotDeg * 0.4f, pivot = anchor) {
                    drawRoundRect(
                        color = socketColor,
                        topLeft = Offset(anchor.x - baseBulbR * 0.48f, anchor.y - 0.5.dp.toPx()),
                        size = Size(baseBulbR * 0.96f, baseBulbR * 0.65f),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
                if (!isDark) {
                    drawCircle(color = Color(0x4A3A2B18), radius = baseBulbR * 1.18f, center = Offset(bulbX[i], bulbY[i]))
                }
            }
        }
        bmp.prepareToDraw()
        staticBitmap = bmp
        }

        if (colorChanged) {
            val envBulbs = arrayOf(
                lerp(Color(0xFFFFD478), primaryColor, 0.28f),
                lerp(primaryColor, Color.White, if (isDark) 0.24f else 0.14f),
                lerp(Color(0xFFE6F6FF), secondaryColor, 0.34f),
                lerp(Color(0xFFF25C54), secondaryColor, 0.42f),
            )
            val prevGlows = glowSprites
            val prevBulbs = bulbSprites
            val drawScope = CanvasDrawScope()
            glowSprites = Array(envBulbs.size) { idx ->
                val col = envBulbs[idx]
                val reusable = prevGlows?.getOrNull(idx)?.takeIf { it.width == 48 && it.height == 48 }
                    ?: ImageBitmap(48, 48, ImageBitmapConfig.Argb8888, hasAlpha = true)
                drawScope.draw(Density(1f), LayoutDirection.Ltr, ComposeGraphicsCanvas(reusable), Size(48f, 48f)) {
                    drawRect(Color.Transparent, blendMode = BlendMode.Clear)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to col,
                            0.55f to col.copy(alpha = 0.36f),
                            1f to Color.Transparent,
                            center = Offset(24f, 24f),
                            radius = 23f,
                        ),
                        radius = 23f,
                        center = Offset(24f, 24f),
                    )
                }
                reusable.prepareToDraw()
                reusable
            }
            bulbSprites = Array(envBulbs.size) { idx ->
                val col = envBulbs[idx]
                val reusable = prevBulbs?.getOrNull(idx)?.takeIf { it.width == 24 && it.height == 24 }
                    ?: ImageBitmap(24, 24, ImageBitmapConfig.Argb8888, hasAlpha = true)
                drawScope.draw(Density(1f), LayoutDirection.Ltr, ComposeGraphicsCanvas(reusable), Size(24f, 24f)) {
                    drawRect(Color.Transparent, blendMode = BlendMode.Clear)
                    val c = Offset(12f, 12f)
                    val br = 11f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color.White,
                            0.42f to lerp(col, Color.White, 0.48f),
                            1f to col,
                            center = c,
                            radius = br,
                        ),
                        radius = br,
                        center = c,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.90f),
                        radius = br * 0.30f,
                        center = Offset(c.x - br * 0.32f, c.y - br * 0.32f),
                    )
                }
                reusable.prepareToDraw()
                reusable
            }
            lastColorBakeNs = if (nowNs != 0L) nowNs else System.nanoTime()
        }

        lastW = wInt
        lastH = hInt
        lastBaseY = baseYInt
        lastDensity = density
        lastIsDark = isDark
        lastIsLandscape = isLandscape
        lastPriQ = priQ
        lastSecQ = secQ
    }
}

internal fun DrawScope.drawPineBoughGarland(
    isDark: Boolean,
    timeSec: Float,
    width: Float,
    baseY: Float,
    isLandscape: Boolean,
    primaryColor: Color = Color(0xFFFFD478),
    secondaryColor: Color = Color(0xFFE6F6FF),
    audioEnergy: Float = 0f,
    beatPulse: Float = 0f,
    cache: HolidayGarlandCache? = null,
) {
    val clampedEnergy = audioEnergy.coerceIn(0f, 1f)
    val clampedBeat = beatPulse.coerceIn(0f, 1f)
    if (cache != null) {
        val wInt = width.roundToInt().coerceAtLeast(2)
        val hInt = size.height.roundToInt().coerceAtLeast(2)
        cache.ensureStaticAndSprites(
            wInt = wInt,
            hInt = hInt,
            baseYPx = baseY,
            density = density,
            layoutDirection = layoutDirection,
            isDark = isDark,
            isLandscape = isLandscape,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
        )
        val staticBmp = cache.staticBitmap
        val glows = cache.glowSprites
        val bulbs = cache.bulbSprites
        if (staticBmp != null && glows != null && bulbs != null) {
            drawImage(image = staticBmp, topLeft = Offset.Zero)
            val baseBulbR = 3.5.dp.toPx()
            val count = cache.bulbCount
            for (i in 1 until count) {
                val beatReact = if (i % 2 == 0) clampedBeat else (clampedBeat * 0.45f + clampedEnergy * 0.55f)
                val twinkle = (0.74f + 0.20f * sin(timeSec * 2.2f + i * 1.35f) + 0.26f * beatReact).coerceIn(0.55f, 1.35f)
                val r = baseBulbR * (1f + 0.12f * beatReact)
                val bx = cache.bulbX[i]
                val by = cache.bulbY[i]
                val glowR = r * (3.6f + 1.45f * beatReact)
                val glowAlpha = ((if (isDark) 0.50f else 0.32f) * twinkle + 0.20f * beatReact).coerceIn(0f, 0.92f)
                val idx = i % glows.size
                drawSpriteCentered(glows[idx], bx, by, glowR * (24f / 23f), glowAlpha)
                drawSpriteCentered(bulbs[idx], bx, by, r * (12f / 11f), 1f)
            }
            return
        }
    }

    val segments = if (isLandscape) 5 else 3
    val segW = width / segments
    val sag = if (isLandscape) 15.dp.toPx() else 13.dp.toPx()

    fun curvePos(t: Float): Offset {
        val x = width * t
        val segT = (t * segments) % 1f
        val y = baseY + 2.4f * (1f - segT) * segT * sag
        return Offset(x, y)
    }

    fun curveTangentDeg(t: Float): Float {
        val p0 = curvePos((t - 0.005f).coerceIn(0f, 1f))
        val p1 = curvePos((t + 0.005f).coerceIn(0f, 1f))
        return Math.toDegrees(atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())).toFloat()
    }

    val secAmbient = lerp(secondaryColor, Color(0xFF0E2B1E), 0.78f)
    val frostHighlight = lerp(
        if (isDark) Color(0xFFE2F2FF) else Color(0xFF6B94BA),
        lerp(primaryColor, Color.White, if (isDark) 0.55f else 0.35f),
        0.28f + 0.14f * clampedEnergy,
    )

    val needleCount = (width / 6.dp.toPx()).toInt().coerceIn(48, 150)
    for (i in 0..needleCount) {
        val t = i.toFloat() / needleCount.toFloat()
        val pt = curvePos(t)
        val h = holidayHash01(i * 43 + 17)
        val angDeg = curveTangentDeg(t) + (if (i % 2 == 0) 1f else -1f) * (35f + h * 48f)
        val len = 7.dp.toPx() + h * 6.dp.toPx()
        val angRad = Math.toRadians(angDeg.toDouble())
        val end = Offset(pt.x + len * cos(angRad).toFloat(), pt.y + len * sin(angRad).toFloat())
        val pineRaw = when {
            i % 4 == 0 -> if (isDark) Color(0xFF2E7A56) else Color(0xFF1F5E40)
            i % 3 == 0 -> Color(0xFF17452F)
            else -> Color(0xFF1E573B)
        }
        val pineBase = lerp(pineRaw, secAmbient, 0.18f)
        drawLine(
            color = pineBase.copy(alpha = 0.90f),
            start = pt,
            end = end,
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        if (i % 2 == 0) {
            val frostTipStart = Offset(pt.x + (end.x - pt.x) * 0.58f, pt.y + (end.y - pt.y) * 0.58f)
            drawLine(
                color = frostHighlight.copy(alpha = if (isDark) 0.72f else 0.65f),
                start = frostTipStart,
                end = end,
                strokeWidth = 1.1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }

    val mainWire = Path().apply {
        moveTo(0f, baseY)
        for (s in 0 until segments) {
            val x0 = s * segW
            val x2 = (s + 1) * segW
            quadraticTo((x0 + x2) * 0.5f, baseY + sag * 1.2f, x2, baseY)
        }
    }
    val wireDark = if (isDark) Color(0xFF28342A) else Color(0xFF2F3B30)
    val wireHighlight = if (isDark) Color(0xFF7D6B4F) else Color(0xFF69583E)
    drawPath(path = mainWire, color = wireDark.copy(alpha = 0.92f), style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path = mainWire, color = wireHighlight.copy(alpha = 0.48f), style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round))

    val envBulbs = arrayOf(
        lerp(Color(0xFFFFD478), primaryColor, 0.28f),
        lerp(primaryColor, Color.White, if (isDark) 0.24f else 0.14f),
        lerp(Color(0xFFE6F6FF), secondaryColor, 0.34f),
        lerp(Color(0xFFF25C54), secondaryColor, 0.42f),
    )

    val bulbCount = (width / 29.dp.toPx()).toInt().coerceIn(10, 28)
    for (i in 1 until bulbCount) {
        val t = i.toFloat() / bulbCount.toFloat()
        val anchor = curvePos(t)
        val rotDeg = curveTangentDeg(t)
        val beatReact = if (i % 2 == 0) clampedBeat else (clampedBeat * 0.45f + clampedEnergy * 0.55f)
        val twinkle = (0.74f + 0.20f * sin(timeSec * 2.2f + i * 1.35f) + 0.26f * beatReact).coerceIn(0.55f, 1.35f)
        val col = envBulbs[i % envBulbs.size]
        val r = 3.5.dp.toPx() * (1f + 0.12f * beatReact)
        val bulbCenter = Offset(anchor.x, anchor.y + r * 1.15f)
        val glowR = r * (3.6f + 1.45f * beatReact)

        drawCircle(
            brush = Brush.radialGradient(
                0f to col.copy(alpha = ((if (isDark) 0.50f else 0.32f) * twinkle + 0.20f * beatReact).coerceIn(0f, 0.92f)),
                0.55f to col.copy(alpha = ((if (isDark) 0.18f else 0.11f) * twinkle + 0.08f * beatReact).coerceIn(0f, 0.45f)),
                1f to Color.Transparent,
                center = bulbCenter,
                radius = glowR,
            ),
            radius = glowR,
            center = bulbCenter,
        )
        rotate(degrees = rotDeg * 0.4f, pivot = anchor) {
            drawRoundRect(
                color = if (isDark) Color(0xFF2B2A28) else Color(0xFF3A352E),
                topLeft = Offset(anchor.x - r * 0.48f, anchor.y - 0.5.dp.toPx()),
                size = Size(r * 0.96f, r * 0.65f),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
        }
        if (!isDark) {
            drawCircle(color = Color(0x4A3A2B18), radius = r * 1.18f, center = bulbCenter)
        }
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.White,
                0.42f to lerp(col, Color.White, (0.42f + 0.18f * beatReact).coerceIn(0f, 0.75f)),
                1f to col,
                center = bulbCenter,
                radius = r,
            ),
            radius = r,
            center = bulbCenter,
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.82f + 0.18f * beatReact).coerceIn(0f, 1f)),
            radius = r * 0.30f,
            center = Offset(bulbCenter.x - r * 0.32f, bulbCenter.y - r * 0.32f),
        )
    }
}

internal fun DrawScope.drawDendriticSnowflake(
    center: Offset,
    radius: Float,
    rotationRad: Float,
    color: Color,
    haloColor: Color,
    strokePx: Float,
) {
    if (haloColor.alpha > 0.005f) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to haloColor,
                0.65f to haloColor.copy(alpha = haloColor.alpha * 0.35f),
                1f to Color.Transparent,
                center = center,
                radius = radius * 1.35f,
            ),
            radius = radius * 1.35f,
            center = center,
        )
    }
    for (arm in 0 until 3) {
        val a = rotationRad + arm * (PI.toFloat() / 3f)
        val dx = radius * cos(a)
        val dy = radius * sin(a)
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
    val barbR = radius * 0.56f
    val barbLen = radius * 0.34f
    for (dir in 0 until 6) {
        val a = rotationRad + dir * (PI.toFloat() / 3f)
        val bx = center.x + barbR * cos(a)
        val by = center.y + barbR * sin(a)
        val aLeft = a - 0.84f
        val aRight = a + 0.84f
        drawLine(
            color = color.copy(alpha = color.alpha * 0.82f),
            start = Offset(bx, by),
            end = Offset(bx + barbLen * cos(aLeft), by + barbLen * sin(aLeft)),
            strokeWidth = strokePx * 0.82f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color.copy(alpha = color.alpha * 0.82f),
            start = Offset(bx, by),
            end = Offset(bx + barbLen * cos(aRight), by + barbLen * sin(aRight)),
            strokeWidth = strokePx * 0.82f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(color = color, radius = strokePx * 1.15f, center = center)
}

internal fun DrawScope.drawHolidaySnowfall(
    isDark: Boolean,
    timeSec: Float,
    isLandscape: Boolean,
    stormLevel: Float = 0f,
    fallPhaseSec: Float = timeSec,
    windPhaseSec: Float = 0f,
    sprites: HolidaySnowSpriteAtlas? = null,
) {
    val w = size.width
    val h = size.height
    val storm = stormLevel.coerceIn(0f, 1f)
    val baseCount = if (isLandscape) 36 else 26
    val extraStormFlakes = ((if (isLandscape) 32 else 24) * storm).toInt()
    val count = baseCount + extraStormFlakes
    val nearPrimary = if (isDark) Color(0xFFF3F9FF) else Color(0xFF426B96)
    val softGlow = if (isDark) Color(0xFFBCE2FF) else Color(0xFFFFFFFF)

    if (storm > 0.04f) {
        val edgeMistAlpha = (if (isDark) 0.11f else 0.07f) * storm
        val mistColor = if (isDark) Color(0xFFA9D8FA) else Color(0xFF7CB2DE)
        drawRect(
            brush = Brush.radialGradient(
                0.42f to Color.Transparent,
                1.00f to mistColor.copy(alpha = edgeMistAlpha),
                center = Offset(w * 0.5f, h * 0.48f),
                radius = maxOf(w, h) * 0.72f,
            ),
        )
    }

    for (i in 0 until count) {
        val isStormParticle = i >= baseCount
        val plane = when {
            i % 5 == 0 -> 2 // sparse near crystalline dendritic snowflake
            i % 2 == 0 -> 1 // mid softly feathered natural flake
            else -> 0       // distant soft bokeh depth flake
        }
        val xSeed = holidayHash01(i * 17 + 5)
        val ySeed = holidayHash01(i * 29 + 11)
        val speed = when (plane) {
            0 -> 0.024f + holidayHash01(i * 13 + 2) * 0.018f
            1 -> 0.044f + holidayHash01(i * 13 + 2) * 0.028f
            else -> 0.062f + holidayHash01(i * 13 + 2) * 0.032f
        }
        val swayAmp = when (plane) {
            0 -> 5.dp.toPx()
            1 -> 9.dp.toPx()
            else -> 13.dp.toPx()
        } * (1f + storm * 0.55f)
        val sway = sin(timeSec * 0.72f + i * 1.31f) * swayAmp +
            cos(timeSec * 1.45f + i * 0.77f) * (swayAmp * 0.32f)
        val stormWindPx = windPhaseSec * when (plane) {
            0 -> 96.dp.toPx()
            1 -> 175.dp.toPx()
            else -> 250.dp.toPx()
        }
        val windLeanX = ((ySeed + fallPhaseSec * speed) % 1f) * (if (plane == 0) 6.dp.toPx() else 14.dp.toPx())
        val cx = ((w * xSeed + sway + windLeanX + stormWindPx) % (w + 24f) + (w + 24f)) % (w + 24f) - 12f
        val cy = ((ySeed + fallPhaseSec * speed) % 1f) * (h + 24f) - 12f
        val stormAlphaScale = if (isStormParticle) storm else (1f + storm * 0.25f)

        when (plane) {
            0 -> {
                val r = (2.6f + holidayHash01(i * 37 + 9) * 1.8f).dp.toPx()
                val alpha = ((0.11f + holidayHash01(i * 41 + 3) * 0.10f) * stormAlphaScale).coerceAtMost(0.32f)
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.bokehSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (16f / 15f),
                        alpha = alpha,
                    )
                } else {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to nearPrimary.copy(alpha = alpha),
                            0.55f to softGlow.copy(alpha = alpha * 0.42f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r,
                        ),
                        radius = r,
                        center = center,
                    )
                }
            }
            1 -> {
                val r = (1.6f + holidayHash01(i * 37 + 9) * 1.15f).dp.toPx()
                val alpha = ((0.28f + holidayHash01(i * 41 + 3) * 0.22f) * stormAlphaScale).coerceAtMost(0.68f)
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.featheredSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * 1.45f * (16f / 15f),
                        alpha = alpha,
                    )
                } else {
                    val center = Offset(cx, cy)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to nearPrimary.copy(alpha = alpha),
                            0.52f to softGlow.copy(alpha = alpha * 0.52f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r * 1.45f,
                        ),
                        radius = r * 1.45f,
                        center = center,
                    )
                }
            }
            else -> {
                val r = (3.4f + holidayHash01(i * 37 + 9) * 1.6f).dp.toPx()
                val alpha = ((0.34f + holidayHash01(i * 41 + 3) * 0.26f) * stormAlphaScale).coerceAtMost(0.75f)
                val rot = fallPhaseSec * (0.28f + holidayHash01(i * 19) * 0.24f) + i
                if (sprites != null) {
                    drawSpriteCentered(
                        sprite = sprites.crystalSprite,
                        cx = cx,
                        cy = cy,
                        radiusPx = r * (32f / 21f),
                        alpha = alpha,
                        rotationDeg = rot * (180f / PI.toFloat()),
                    )
                } else {
                    drawDendriticSnowflake(
                        center = Offset(cx, cy),
                        radius = r,
                        rotationRad = rot,
                        color = nearPrimary.copy(alpha = alpha),
                        haloColor = softGlow.copy(alpha = alpha * 0.28f),
                        strokePx = 0.72.dp.toPx(),
                    )
                }
            }
        }
    }
}

private class PineIceBevelCache {
    var lastW: Float = -1f
    var lastH: Float = -1f
    var lastDensity: Float = -1f
    var lastIsDark: Boolean? = null
    var lastPriQ: Int = -1
    var lastSecQ: Int = -1
    var outline: Outline? = null
    var brush: Brush? = null
    var stroke: Stroke? = null
}

private fun DrawScope.drawPineIceBevelOutline(
    shape: Shape,
    cache: PineIceBevelCache,
    cachedPath: Path,
    elementIsDark: Boolean,
    envPrimary: Color,
    envSecondary: Color,
) {
    val isDynamicShape = shape !is CornerBasedShape && shape !== RectangleShape && shape !== CircleShape
    val sizeChanged = isDynamicShape || cache.outline == null || cache.lastW != size.width || cache.lastH != size.height || cache.lastDensity != density
    val outline = if (sizeChanged) {
        val nextOutline = shape.createOutline(size, layoutDirection, this)
        val outlineChanged = cache.outline != nextOutline || cache.lastW != size.width || cache.lastH != size.height || cache.lastDensity != density
        if (outlineChanged) {
            cache.outline = nextOutline
            cache.lastW = size.width
            cache.lastH = size.height
            cache.lastDensity = density
            cachedPath.reset()
            if (nextOutline !is Outline.Rounded ||
                nextOutline.roundRect.topLeftCornerRadius != nextOutline.roundRect.topRightCornerRadius ||
                nextOutline.roundRect.topLeftCornerRadius != nextOutline.roundRect.bottomLeftCornerRadius ||
                nextOutline.roundRect.topLeftCornerRadius != nextOutline.roundRect.bottomRightCornerRadius
            ) {
                cachedPath.addOutline(nextOutline)
            }
            cache.stroke = Stroke(width = 0.75.dp.toPx())
        }
        nextOutline
    } else {
        cache.outline!!
    }
    val priQ = quantizeRgb4(envPrimary)
    val secQ = quantizeRgb4(envSecondary)
    val brush = if (cache.brush == null || cache.lastIsDark != elementIsDark || cache.lastPriQ != priQ || cache.lastSecQ != secQ) {
        val baseTop = if (elementIsDark) Color(0xFF7AD2FF) else Color(0xFF286AA4)
        val baseBottom = if (elementIsDark) Color(0xFF3E9AD4) else Color(0xFFBCE6FF)
        val adaptedTop = lerp(envPrimary, Color.White, if (elementIsDark) 0.42f else 0.12f)
        val adaptedBottom = lerp(envSecondary, Color(0xFFB8E2FF), if (elementIsDark) 0.25f else 0.35f)
        val topColor = lerp(baseTop, adaptedTop, 0.62f).copy(alpha = if (elementIsDark) 0.20f else 0.20f)
        val bottomColor = lerp(baseBottom, adaptedBottom, 0.62f).copy(alpha = if (elementIsDark) 0.12f else 0.16f)
        Brush.verticalGradient(0f to topColor, 0.65f to bottomColor, 1f to bottomColor).also {
            cache.brush = it
            cache.lastIsDark = elementIsDark
            cache.lastPriQ = priQ
            cache.lastSecQ = secQ
        }
    } else {
        cache.brush!!
    }
    val stroke = cache.stroke ?: Stroke(width = 0.75.dp.toPx()).also { cache.stroke = it }
    when (outline) {
        is Outline.Rounded -> {
            val rr = outline.roundRect
            val uniformCorners =
                rr.topLeftCornerRadius == rr.topRightCornerRadius &&
                    rr.topLeftCornerRadius == rr.bottomLeftCornerRadius &&
                    rr.topLeftCornerRadius == rr.bottomRightCornerRadius
            if (uniformCorners) {
                val inset = 0.5.dp.toPx()
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(rr.left + inset, rr.top + inset),
                    size = Size(
                        (rr.width - inset * 2f).coerceAtLeast(1f),
                        (rr.height - inset * 2f).coerceAtLeast(1f),
                    ),
                    cornerRadius = rr.topLeftCornerRadius,
                    style = stroke,
                )
            } else {
                drawPath(path = cachedPath, brush = brush, style = stroke)
            }
        }
        else -> {
            drawPath(path = cachedPath, brush = brush, style = stroke)
        }
    }
}

internal fun holidayHash01(seed: Int): Float {
    var x = seed * 0x27d4eb2d
    x = (x xor (x ushr 15)) * -2048144789
    x = x xor (x ushr 13)
    return ((x and 0x7fffffff) % 10_000) / 10_000f
}
