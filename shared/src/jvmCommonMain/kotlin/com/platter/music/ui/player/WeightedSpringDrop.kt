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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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

/** Variant #04: Weighted Spring Drop (470 ms) — underdamped 96°->90° flick + tactile spindle settle. */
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
        newDiscSpinDeg = 110f * ejectClamped,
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
    val oldMedalStyle: DiscMedalStyle?,
    val oldAngleDeg: Float,
    val oldAnchorLocal: Offset,
    val newCoverUrl: String?,
    val newAccent: Color,
    val newSecondary: Color,
    val newMedalStyle: DiscMedalStyle?,
    val newAnchorLocal: Offset,
    val sleeveSizePx: Float,
    val deckCenterLocal: Offset,
    val deckDiameterPx: Float,
    val progress: Animatable<Float, AnimationVector1D> = Animatable(0f),
)

@Composable
internal fun WeightedSpringDropOverlay(
    run: SleeveDropRun,
    deckColors: PlatterDeckColors,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val platformContext = LocalPlatformContext.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val deckSizeDp = with(density) { run.deckDiameterPx.toDp() }
    val sleeveSizeDp = with(density) { run.sleeveSizePx.toDp() }
    val platterRadius = run.deckDiameterPx * 0.475f
    val deckCenter = Offset(run.deckDiameterPx * 0.5f, run.deckDiameterPx * 0.5f)
    val pose = computeWeightedSpringDropPose(run.progress.value)

    val oldMouth = computeSleeveMouthWorld(run.oldAnchorLocal, run.sleeveSizePx, pose.oldSleeveAngleDeg, 0f)
    val newMouth = computeSleeveMouthWorld(run.newAnchorLocal, run.sleeveSizePx, pose.newSleeveAngleDeg, pose.newSleeveLift)

    val oldCover600 = remember(run.oldCoverUrl, platformContext) {
        run.oldCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(600).build() }
    }
    val newCover600 = remember(run.newCoverUrl, platformContext) {
        run.newCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(600).build() }
    }
    val oldCover200 = remember(run.oldCoverUrl, platformContext) {
        run.oldCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(200).build() }
    }
    val newCover200 = remember(run.newCoverUrl, platformContext) {
        run.newCoverUrl?.let { ImageRequest.Builder(platformContext).data(it).size(200).build() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Retracting old vinyl disc (clips behind old sleeve mouth once halfway inside)
        if (pose.oldDiscAlpha > 0.02f) {
            val ox = run.deckCenterLocal.x + (oldMouth.x - run.deckCenterLocal.x) * pose.oldRetract
            val oy = run.deckCenterLocal.y + ((oldMouth.y - run.sleeveSizePx * 0.14f) - run.deckCenterLocal.y) * pose.oldRetract
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = pose.oldDiscAlpha
                    },
            ) {
                VinylDropDiscBox(
                    coverModel = oldCover600,
                    platterCenter = deckCenter,
                    platterRadius = platterRadius,
                    angleDeg = run.oldAngleDeg - 70f * pose.oldRetract,
                    medalStyle = run.oldMedalStyle,
                    accentColor = run.oldAccent,
                    secondaryColor = run.oldSecondary,
                    deckColors = deckColors,
                    surfaceVariant = surfaceVariant,
                    deckSizePx = run.deckDiameterPx,
                    deckSizeDp = deckSizeDp,
                    worldCenter = Offset(ox, oy),
                    scale = pose.oldDiscScale,
                    clipAboveY = if (pose.oldRetract > 0.45f) oldMouth.y - 4f else null,
                    shaderSlot = 1,
                )
            }
        }

        // 2. Old sleeve jacket rotating 90° CW while swallowing the old disc
        if (pose.oldSleeveAngleDeg > 0.4f || pose.oldDiscAlpha > 0.05f) {
            RotatingSleeveBox(
                coverModel = oldCover200,
                centerLocal = run.oldAnchorLocal,
                sizePx = run.sleeveSizePx,
                sizeDp = sleeveSizeDp,
                angleCwDeg = pose.oldSleeveAngleDeg,
                lift = 0f,
                accent = run.oldAccent,
                alpha = (1f - seg01(run.progress.value, 0.34f, 0.56f)).coerceIn(0f, 1f),
            )
        }

        // 3. Ejecting new vinyl disc (slides out from new sleeve's bottom mouth onto platter center)
        if (pose.newDiscAlpha > 0.02f) {
            val ejectClamped = pose.newEject.coerceIn(0f, 1f)
            val nx = newMouth.x + (run.deckCenterLocal.x - newMouth.x) * ejectClamped
            val ny = (newMouth.y - run.sleeveSizePx * 0.08f) +
                (run.deckCenterLocal.y - (newMouth.y - run.sleeveSizePx * 0.08f)) * pose.newEject
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = pose.newDiscAlpha },
            ) {
                VinylDropDiscBox(
                    coverModel = newCover600,
                    platterCenter = deckCenter,
                    platterRadius = platterRadius,
                    angleDeg = pose.newDiscSpinDeg,
                    medalStyle = run.newMedalStyle,
                    accentColor = run.newAccent,
                    secondaryColor = run.newSecondary,
                    deckColors = deckColors,
                    surfaceVariant = surfaceVariant,
                    deckSizePx = run.deckDiameterPx,
                    deckSizeDp = deckSizeDp,
                    worldCenter = Offset(nx, ny),
                    scale = pose.newDiscScale,
                    clipAboveY = if (pose.newEject < 0.42f) newMouth.y - 3f else null,
                    shaderSlot = 2,
                )
            }
        }

        // 4. New sleeve jacket lifting, flicking 96°->90° CW, and closing smoothly back to 0°
        if (pose.newSleeveAngleDeg > 0.4f || pose.newSleeveLift > 0.01f) {
            RotatingSleeveBox(
                coverModel = newCover200,
                centerLocal = run.newAnchorLocal,
                sizePx = run.sleeveSizePx,
                sizeDp = sleeveSizeDp,
                angleCwDeg = pose.newSleeveAngleDeg,
                lift = pose.newSleeveLift,
                accent = run.newAccent,
                alpha = 1f,
            )
        }
    }
}

@Composable
private fun VinylDropDiscBox(
    coverModel: ImageRequest?,
    platterCenter: Offset,
    platterRadius: Float,
    angleDeg: Float,
    medalStyle: DiscMedalStyle?,
    accentColor: Color,
    secondaryColor: Color,
    deckColors: PlatterDeckColors,
    surfaceVariant: Color,
    deckSizePx: Float,
    deckSizeDp: androidx.compose.ui.unit.Dp,
    worldCenter: Offset,
    scale: Float,
    clipAboveY: Float?,
    shaderSlot: Int,
) {
    val density = LocalDensity.current
    val activeLabelFrac = if (medalStyle != null) DISC_LABEL_RADIUS_FRAC else DISC_RING_OUTER_FRAC
    val labelDiameterDp = with(density) { (platterRadius * activeLabelFrac * 2f).toDp() }
    val labelOffsetX = with(density) { (platterCenter.x - platterRadius * activeLabelFrac).toDp() }
    val labelOffsetY = with(density) { (platterCenter.y - platterRadius * activeLabelFrac).toDp() }
    val discModifier = Modifier
        .size(deckSizeDp)
        .graphicsLayer {
            translationX = worldCenter.x - deckSizePx * 0.5f
            translationY = worldCenter.y - deckSizePx * 0.5f
            scaleX = scale
            scaleY = scale
        }

    Box(modifier = Modifier.fillMaxSize()) {
        val drawContentBlock: @Composable () -> Unit = {
            Box(modifier = discModifier) {
                PlatformVinylDiscSurface(
                    platterCenter = platterCenter,
                    platterRadius = platterRadius,
                    platterAngleProvider = { angleDeg },
                    medalStyle = medalStyle,
                    lightTiltProvider = { Offset.Zero },
                    isDark = deckColors.isDark,
                    envColor = accentColor,
                    envSecondaryColor = secondaryColor,
                    coverWhiteness = 0f,
                    translationXProvider = { worldCenter.x - deckSizePx * 0.5f },
                    freezeBackdropProvider = { true },
                    shaderSlot = shaderSlot,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .padding(start = labelOffsetX, top = labelOffsetY)
                        .size(labelDiameterDp)
                        .graphicsLayer {
                            rotationZ = angleDeg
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
                    if (coverModel != null) {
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
        if (clipAboveY != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        shape = androidx.compose.foundation.shape.GenericShape { size, _ ->
                            addRect(Rect(0f, clipAboveY.coerceIn(0f, size.height), size.width, size.height))
                        }
                        clip = true
                    },
            ) {
                drawContentBlock()
            }
        } else {
            drawContentBlock()
        }
    }
}

@Composable
private fun RotatingSleeveBox(
    coverModel: ImageRequest?,
    centerLocal: Offset,
    sizePx: Float,
    sizeDp: androidx.compose.ui.unit.Dp,
    angleCwDeg: Float,
    lift: Float,
    accent: Color,
    alpha: Float,
) {
    val cornerDp = (sizeDp * 0.14f).coerceIn(6.dp, 14.dp)
    val shape = RoundedCornerShape(cornerDp)
    val s = 1f + 0.20f * lift
    Box(
        modifier = Modifier
            .size(sizeDp)
            .graphicsLayer {
                translationX = centerLocal.x - sizePx * 0.5f
                translationY = centerLocal.y - sizePx * 0.5f - lift * 7f
                rotationZ = angleCwDeg
                scaleX = s
                scaleY = s
                this.alpha = alpha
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
            if (coverModel != null) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 2.6.dp.toPx()
            val inset = cornerDp.toPx() * 0.65f
            val mouthAlpha = (0.45f + 0.52f * (angleCwDeg / 90f).coerceIn(0f, 1f)) * alpha
            drawLine(
                color = accent.copy(alpha = mouthAlpha),
                start = Offset(size.width - strokePx * 0.4f, inset),
                end = Offset(size.width - strokePx * 0.4f, size.height - inset),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}
