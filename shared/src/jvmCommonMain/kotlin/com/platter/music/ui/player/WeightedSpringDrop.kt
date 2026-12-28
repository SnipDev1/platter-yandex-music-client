package com.platter.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.platter.music.platform.PlatformVinylDiscSurface
import com.platter.music.ui.components.DISC_LABEL_RADIUS_FRAC
import com.platter.music.ui.components.DISC_RING_OUTER_FRAC
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.theme.PlatterDeckColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

internal const val WEIGHTED_SPRING_DROP_DURATION_MS = 470

/** Desktop uses Weighted Spring Drop as the main switch animation; phone/tablet only on queue strip tap. */
internal fun shouldUseSleeveDropTransition(
    isDesktop: Boolean,
    fromQueueStrip: Boolean,
): Boolean = isDesktop || fromQueueStrip

internal data class SleeveDropPose(
    val oldRetract: Float,
    val oldDiscAlpha: Float,
    val oldDiscScale: Float,
    val oldSleeveAngleDeg: Float,
    val newEject: Float,
    val newDiscAlpha: Float,
    val newDiscScale: Float,
    val newDiscSpinDeg: Float,
    val newSleeveAngleDeg: Float,
    val newSleeveLift: Float,
    val haloAlpha: Float,
)

private val COVER_SIZE_SUFFIX_REGEX = Regex("/\\d+x\\d+$")

private fun seg01(u: Float, a: Float, b: Float): Float =
    ((u - a) / (b - a).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)

private fun easeInQuad(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c
}

private fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeInCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * c
}

private fun easeInOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return if (c < 0.5f) {
        4f * c * c * c
    } else {
        val inv = -2f * c + 2f
        1f - (inv * inv * inv) * 0.5f
    }
}

internal fun sleeveSpringStep(
    tSec: Float,
    stiffness: Float,
    damping: Float,
): Float {
    if (tSec <= 0f) return 0f
    val wn = sqrt(stiffness.toDouble())
    val z = damping.toDouble()
    val t = tSec.toDouble()
    return when {
        z < 1.0 -> {
            val wd = wn * sqrt(1.0 - z * z)
            val env = exp(-z * wn * t)
            (1.0 - env * (cos(wd * t) + (z * wn / wd) * sin(wd * t))).toFloat()
        }
        abs(z - 1.0) < 1e-4 -> {
            (1.0 - (1.0 + wn * t) * exp(-wn * t)).toFloat()
        }
        else -> {
            val r1 = -wn * (z - sqrt(z * z - 1.0))
            val r2 = -wn * (z + sqrt(z * z - 1.0))
            val c1 = r2 / (r2 - r1)
            val c2 = -r1 / (r2 - r1)
            (1.0 - (c1 * exp(r1 * t) + c2 * exp(r2 * t))).toFloat()
        }
    }
}

/** Variant #04: Weighted Spring Drop (470 ms) — crisp 95°->90° CW flick + tactile spindle settle. */
internal fun computeWeightedSpringDropPose(uRaw: Float): SleeveDropPose {
    val u = uRaw.coerceIn(0f, 1f)
    val totalSec = WEIGHTED_SPRING_DROP_DURATION_MS / 1000f
    val oldRetract = easeInQuad(seg01(u, 0f, 0.30f))
    val oldSleeveAngle = 90f * (easeOutCubic(seg01(u, 0f, 0.16f)) - easeInCubic(seg01(u, 0.24f, 0.40f)))
    val openSpring = if (u > 0.30f) sleeveSpringStep((u - 0.30f) * totalSec, 780f, 0.68f) else 0f
    val closeFactor = 1f - easeInOutCubic(seg01(u, 0.72f, 0.98f))
    val ejectSpring = if (u > 0.40f) sleeveSpringStep((u - 0.40f) * totalSec, 380f, 0.72f) else 0f
    val ejectClamped = ejectSpring.coerceIn(0f, 1.08f)
    return SleeveDropPose(
        oldRetract = oldRetract,
        oldDiscAlpha = 1f - seg01(u, 0.25f, 0.32f),
        oldDiscScale = 1f - 0.60f * oldRetract,
        oldSleeveAngleDeg = oldSleeveAngle.coerceAtLeast(0f),
        newEject = ejectSpring,
        newDiscAlpha = seg01(u, 0.38f, 0.45f),
        newDiscScale = 0.38f + 0.62f * ejectClamped,
        // Spins -110° -> 0° during flight so landing matches the turntable seamlessly.
        newDiscSpinDeg = -110f * (1f - ejectClamped.coerceIn(0f, 1.05f)),
        newSleeveAngleDeg = (90f * openSpring * closeFactor).coerceAtLeast(0f),
        newSleeveLift = 0.10f * sin(seg01(u, 0.30f, 0.78f) * PI.toFloat()),
        haloAlpha = (1f - 1.2f * sin(u * PI.toFloat())).coerceIn(0f, 1f),
    )
}

internal fun computeSleeveMouthWorld(
    center: Offset,
    sizePx: Float,
    angleCwDeg: Float,
    lift: Float,
): Offset {
    val half = sizePx * (1f + 0.20f * lift) * 0.5f
    val rad = angleCwDeg * (PI / 180.0)
    return Offset(
        x = center.x + (cos(rad) * half).toFloat(),
        y = center.y - lift * 7f + (sin(rad) * half).toFloat(),
    )
}

@Stable
internal class SleeveDropRun(
    val epoch: Int,
    val oldCoverUrl: String?,
    val oldAccent: Color,
    val oldSecondary: Color,
    val oldWhiteness: Float,
    val oldMedalStyle: DiscMedalStyle?,
    val oldAngleDeg: Float,
    val oldAnchorLocal: Offset,
    val newTrackId: String,
    val newCoverUrl: String?,
    newAccent: Color,
    newSecondary: Color,
    newWhiteness: Float,
    val newMedalStyle: DiscMedalStyle?,
    val newAnchorLocal: Offset,
    val sleeveSizePx: Float,
    val deckCenterLocal: Offset,
    val deckTopLeftInRoot: Offset,
    val deckDiameterPx: Float,
    val progress: Animatable<Float, AnimationVector1D> = Animatable(0f),
) {
    // Updated live if PlaybackController finishes extracting the new cover palette mid-flight.
    val newAccentState: MutableState<Color> = mutableStateOf(newAccent)
    val newSecondaryState: MutableState<Color> = mutableStateOf(newSecondary)
    val newWhitenessState: MutableFloatState = mutableFloatStateOf(newWhiteness)
}

private fun thumb200Url(coverUrl: String?): String? {
    if (coverUrl.isNullOrBlank()) return null
    return if (coverUrl.startsWith("http", ignoreCase = true)) {
        COVER_SIZE_SUFFIX_REGEX.replace(coverUrl, "/200x200").takeIf { it != coverUrl } ?: coverUrl
    } else {
        coverUrl
    }
}

/**
 * Zero-recomposition GPU-layer overlay for Variant #04: `run.progress.value` is read strictly
 * inside draw / graphicsLayer lambdas so Compose never recomposes the discs per frame.
 */
@Composable
internal fun WeightedSpringDropOverlay(
    run: SleeveDropRun,
    deckColors: PlatterDeckColors,
    lightTiltProvider: () -> Offset,
    landingAngleProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val platformContext = LocalPlatformContext.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val deckSizeDp = with(density) { run.deckDiameterPx.toDp() }
    val sleeveSizeDp = with(density) { run.sleeveSizePx.toDp() }
    val platterRadius = run.deckDiameterPx * 0.475f
    val deckCenter = Offset(run.deckDiameterPx * 0.5f, run.deckDiameterPx * 0.5f)
    val oldThumbUrl = remember(run.oldCoverUrl) { thumb200Url(run.oldCoverUrl) }
    val newThumbUrl = remember(run.newCoverUrl) { thumb200Url(run.newCoverUrl) }

    val oldCover600 = remember(run.oldCoverUrl, platformContext) {
        run.oldCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(600).build() }
    }
    val newCover600 = remember(run.newCoverUrl, platformContext) {
        run.newCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(600).build() }
    }
    val oldCover200 = remember(oldThumbUrl, platformContext) {
        oldThumbUrl?.let { ImageRequest.Builder(platformContext).data(it).size(200).build() }
    }
    val newCover200 = remember(newThumbUrl, platformContext) {
        newThumbUrl?.let { ImageRequest.Builder(platformContext).data(it).size(200).build() }
    }

    key(run.epoch) {
    Box(modifier = modifier.fillMaxSize()) {
        // 1. Old vinyl disc retracting into rotated old sleeve (pure GPU clip + layer transform)
        VinylDropDiscLayer(
            coverKey = run.oldCoverUrl,
            fallbackModel = oldCover200,
            coverModel = oldCover600,
            platterCenter = deckCenter,
            platterRadius = platterRadius,
            staticDiscAngleDeg = run.oldAngleDeg,
            labelAngleProvider = {
                val p = computeWeightedSpringDropPose(run.progress.value)
                run.oldAngleDeg - 70f * p.oldRetract
            },
            medalStyle = run.oldMedalStyle,
            accentColor = run.oldAccent,
            secondaryColor = run.oldSecondary,
            coverWhiteness = run.oldWhiteness,
            lightTiltProvider = lightTiltProvider,
            deckColors = deckColors,
            surfaceVariant = surfaceVariant,
            deckSizeDp = deckSizeDp,
            fixedBackdropOriginInRoot = run.deckTopLeftInRoot,
            freezeBackdrop = true,
            shaderSlot = 1,
            clipModifier = Modifier.drawWithContent {
                val p = computeWeightedSpringDropPose(run.progress.value)
                if (p.oldDiscAlpha <= 0.01f) return@drawWithContent
                if (p.oldRetract > 0.45f) {
                    val mouth = computeSleeveMouthWorld(run.oldAnchorLocal, run.sleeveSizePx, p.oldSleeveAngleDeg, 0f)
                    clipRect(top = (mouth.y - 4f).coerceIn(0f, size.height)) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    drawContent()
                }
            },
            transformModifier = Modifier.graphicsLayer {
                val p = computeWeightedSpringDropPose(run.progress.value)
                val mouth = computeSleeveMouthWorld(run.oldAnchorLocal, run.sleeveSizePx, p.oldSleeveAngleDeg, 0f)
                val ox = run.deckCenterLocal.x + (mouth.x - run.deckCenterLocal.x) * p.oldRetract
                val oy = run.deckCenterLocal.y + ((mouth.y - run.sleeveSizePx * 0.14f) - run.deckCenterLocal.y) * p.oldRetract
                translationX = ox - run.deckDiameterPx * 0.5f
                translationY = oy - run.deckDiameterPx * 0.5f
                scaleX = p.oldDiscScale
                scaleY = p.oldDiscScale
                alpha = p.oldDiscAlpha
            },
        )

        // 2. Old sleeve jacket rotating 90° CW while swallowing the old disc
        RotatingSleeveLayer(
            fallbackModel = oldCover200,
            centerLocal = run.oldAnchorLocal,
            sizePx = run.sleeveSizePx,
            sizeDp = sleeveSizeDp,
            angleProvider = { computeWeightedSpringDropPose(run.progress.value).oldSleeveAngleDeg },
            liftProvider = { 0f },
            alphaProvider = {
                val u = run.progress.value
                val p = computeWeightedSpringDropPose(u)
                if (p.oldSleeveAngleDeg <= 0.4f && p.oldDiscAlpha <= 0.05f) 0f
                else (1f - seg01(u, 0.34f, 0.56f)).coerceIn(0f, 1f)
            },
            accentProvider = { run.oldAccent },
        )

        // 3. New vinyl disc ejecting from rotated new sleeve mouth onto turntable center
        VinylDropDiscLayer(
            coverKey = run.newCoverUrl,
            fallbackModel = newCover200,
            coverModel = newCover600,
            platterCenter = deckCenter,
            platterRadius = platterRadius,
            staticDiscAngleDeg = 0f,
            labelAngleProvider = {
                landingAngleProvider() + computeWeightedSpringDropPose(run.progress.value).newDiscSpinDeg
            },
            medalStyle = run.newMedalStyle,
            accentColor = run.newAccentState.value,
            secondaryColor = run.newSecondaryState.value,
            coverWhiteness = run.newWhitenessState.floatValue,
            lightTiltProvider = lightTiltProvider,
            deckColors = deckColors,
            surfaceVariant = surfaceVariant,
            deckSizeDp = deckSizeDp,
            fixedBackdropOriginInRoot = run.deckTopLeftInRoot,
            freezeBackdrop = false,
            shaderSlot = 2,
            clipModifier = Modifier.drawWithContent {
                val p = computeWeightedSpringDropPose(run.progress.value)
                if (p.newEject < 0.42f) {
                    val mouth = computeSleeveMouthWorld(run.newAnchorLocal, run.sleeveSizePx, p.newSleeveAngleDeg, p.newSleeveLift)
                    clipRect(top = (mouth.y - 3f).coerceIn(0f, size.height)) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    drawContent()
                }
            },
            transformModifier = Modifier.graphicsLayer {
                val p = computeWeightedSpringDropPose(run.progress.value)
                val mouth = computeSleeveMouthWorld(run.newAnchorLocal, run.sleeveSizePx, p.newSleeveAngleDeg, p.newSleeveLift)
                val ejectClamped = p.newEject.coerceIn(0f, 1f)
                val nx = mouth.x + (run.deckCenterLocal.x - mouth.x) * ejectClamped
                val startY = mouth.y - run.sleeveSizePx * 0.08f
                val ny = startY + (run.deckCenterLocal.y - startY) * p.newEject
                translationX = nx - run.deckDiameterPx * 0.5f
                translationY = ny - run.deckDiameterPx * 0.5f
                scaleX = p.newDiscScale
                scaleY = p.newDiscScale
                // Keep 0.001f (0/255 in RGBA8) before u=0.38 so Skia warms the shader & layers on frame 0.
                alpha = p.newDiscAlpha.coerceAtLeast(0.001f)
            },
        )

        // 4. New sleeve jacket lifting, flicking 95°->90° CW, and closing smoothly back to 0°
        RotatingSleeveLayer(
            fallbackModel = newCover200,
            centerLocal = run.newAnchorLocal,
            sizePx = run.sleeveSizePx,
            sizeDp = sleeveSizeDp,
            angleProvider = { computeWeightedSpringDropPose(run.progress.value).newSleeveAngleDeg },
            liftProvider = { computeWeightedSpringDropPose(run.progress.value).newSleeveLift },
            alphaProvider = {
                val p = computeWeightedSpringDropPose(run.progress.value)
                if (p.newSleeveAngleDeg > 0.4f || p.newSleeveLift > 0.01f) 1f else 0f
            },
            accentProvider = { run.newAccentState.value },
        )
    }
    }
}

@Composable
private fun VinylDropDiscLayer(
    coverKey: String?,
    fallbackModel: ImageRequest?,
    coverModel: ImageRequest?,
    platterCenter: Offset,
    platterRadius: Float,
    staticDiscAngleDeg: Float,
    labelAngleProvider: () -> Float,
    medalStyle: DiscMedalStyle?,
    accentColor: Color,
    secondaryColor: Color,
    coverWhiteness: Float,
    lightTiltProvider: () -> Offset,
    deckColors: PlatterDeckColors,
    surfaceVariant: Color,
    deckSizeDp: Dp,
    fixedBackdropOriginInRoot: Offset,
    freezeBackdrop: Boolean,
    shaderSlot: Int,
    clipModifier: Modifier,
    transformModifier: Modifier,
) {
    val density = LocalDensity.current
    val activeLabelFrac = if (medalStyle != null) DISC_LABEL_RADIUS_FRAC else DISC_RING_OUTER_FRAC
    val labelDiameterDp = with(density) { (platterRadius * activeLabelFrac * 2f).toDp() }
    val labelOffsetX = with(density) { (platterCenter.x - platterRadius * activeLabelFrac).toDp() }
    val labelOffsetY = with(density) { (platterCenter.y - platterRadius * activeLabelFrac).toDp() }

    Box(modifier = Modifier.fillMaxSize().then(clipModifier)) {
        Box(modifier = Modifier.size(deckSizeDp).then(transformModifier)) {
            // Static disc angle + fixed backdrop root origin stop per-frame RenderEffect/layer rebuilds during flight.
            PlatformVinylDiscSurface(
                platterCenter = platterCenter,
                platterRadius = platterRadius,
                platterAngleProvider = { staticDiscAngleDeg },
                medalStyle = medalStyle,
                lightTiltProvider = lightTiltProvider,
                isDark = deckColors.isDark,
                envColor = accentColor,
                envSecondaryColor = secondaryColor,
                coverWhiteness = coverWhiteness,
                translationXProvider = { 0f },
                freezeBackdropProvider = { freezeBackdrop },
                fixedBackdropOriginInRoot = fixedBackdropOriginInRoot,
                shaderSlot = shaderSlot,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .padding(start = labelOffsetX, top = labelOffsetY)
                    .size(labelDiameterDp)
                    .graphicsLayer {
                        rotationZ = labelAngleProvider()
                        shape = CircleShape
                        clip = true
                    }
                    .background(surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(labelDiameterDp * 0.46f),
                )
                if (fallbackModel != null) {
                    key("fb_$coverKey") {
                        AsyncImage(
                            model = fallbackModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (coverModel != null) {
                    key("full_$coverKey") {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RotatingSleeveLayer(
    fallbackModel: ImageRequest?,
    centerLocal: Offset,
    sizePx: Float,
    sizeDp: Dp,
    angleProvider: () -> Float,
    liftProvider: () -> Float,
    alphaProvider: () -> Float,
    accentProvider: () -> Color,
) {
    val cornerDp = (sizeDp * 0.14f).coerceIn(6.dp, 14.dp)
    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .graphicsLayer {
                val lift = liftProvider()
                val s = 1f + 0.20f * lift
                translationX = centerLocal.x - sizePx * 0.5f
                translationY = centerLocal.y - sizePx * 0.5f - lift * 7f
                rotationZ = angleProvider()
                scaleX = s
                scaleY = s
                alpha = alphaProvider()
                shadowElevation = (6.dp + (lift * 8f).dp).toPx()
                this.shape = shape
                clip = false
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color(0xFF1A2030)),
        ) {
            if (fallbackModel != null) {
                AsyncImage(
                    model = fallbackModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val angleCwDeg = angleProvider()
            val a = alphaProvider()
            if (a <= 0.01f) return@Canvas
            val strokePx = 2.6.dp.toPx()
            val inset = cornerDp.toPx() * 0.65f
            val mouthAlpha = (0.45f + 0.52f * (angleCwDeg / 90f).coerceIn(0f, 1f)) * a
            drawLine(
                color = accentProvider().copy(alpha = mouthAlpha),
                start = Offset(size.width - strokePx * 0.4f, inset),
                end = Offset(size.width - strokePx * 0.4f, size.height - inset),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}
