package com.platter.music.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.platter.music.platform.rememberPlatformLiquidGlassModifier
import kotlin.math.asin
import kotlin.math.sin
import kotlin.math.tan

/**
 * Shared live backdrop capture handle used by Liquid Glass surfaces to sample and refract
 * the real pixels rendered behind them without causing cyclic GraphicsLayer recording.
 */
@Stable
class LiquidGlassBackdrop(
    val layer: GraphicsLayer,
    val blurredLayer: GraphicsLayer,
) {
    var rootPosition by mutableStateOf(Offset.Zero)
    var isReady by mutableStateOf(false)
    var frameVersion by mutableIntStateOf(0)
        internal set

    // Shared downscaled pre-blur cache (re-recorded ONLY when frameVersion / size / radius changes)
    var blurredVersion: Int = -1
    var blurredWidth: Int = -1
    var blurredHeight: Int = -1
    var blurredSourceWidth: Int = -1
    var blurredSourceHeight: Int = -1
    var blurredRadiusPx: Float = -1f
    var blurredScale: Float = 0.36f
    var lastBlurRecordNanos: Long = 0L
    var cachedBlurRadiusPx: Float = -1f
    var cachedBlurComposeEffect: androidx.compose.ui.graphics.RenderEffect? = null

    // Pre-rendered downscaled snapshot for static bgBackdrop (triple-buffered to avoid GPU/CPU races)
    internal var staticBitmap: Any? = null
    internal val staticBitmapPool: Array<Any?> = arrayOfNulls(3)
    internal var staticBitmapPoolIndex: Int = 0
    internal var staticBitmapWidth: Int = 0
    internal var staticBitmapHeight: Int = 0
    internal var staticSourceWidth: Float = 0f
    internal var staticSourceHeight: Float = 0f
    var staticBitmapVersion by mutableIntStateOf(0)
        internal set

    // Plain counter avoids reading snapshot state inside drawWithContent, which would self-invalidate at 60/120fps.
    private var recordedVersion = 0
    internal var lastRecordNanos: Long = 0L
    internal var lastRecordWidth: Float = -1f
    internal var lastRecordHeight: Float = -1f

    internal fun markFrameRecorded() {
        val next = ++recordedVersion
        Snapshot.withoutReadObservation {
            if (!isReady) {
                isReady = true
            }
            frameVersion = next
        }
    }

    internal fun markDisabled() {
        lastRecordNanos = 0L
        lastRecordWidth = -1f
        lastRecordHeight = -1f
        blurredVersion = -1
        blurredWidth = -1
        blurredHeight = -1
        blurredLayer.renderEffect = null
        cachedBlurComposeEffect = null
        Snapshot.withoutReadObservation {
            if (isReady) {
                isReady = false
            }
        }
    }
}

/** Captures the ambient full-screen cover backdrop (safe for cards inside Player & Collection). */
val LocalGlassBgBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/** Captures background artwork + live ripples/fireworks for genuine blurred disc refraction. */
val LocalGlassDiscBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/** Captures the live scrolling screen content (safe for floating chrome, nav bars, and sheets). */
val LocalGlassContentBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/** When true, switches Liquid Glass panels/sheets to higher opacity and stronger blur for readability. */
val LocalModerateGlass = compositionLocalOf { false }

/** Optional seasonal surface decorator invoked per Liquid Glass element (null = disabled in production). */
val LocalLiquidGlassDecorator = staticCompositionLocalOf<((Shape, Dp, Boolean, Boolean, (() -> Size)?) -> Modifier)?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val layer = rememberGraphicsLayer()
    val blurredLayer = rememberGraphicsLayer()
    val backdrop = remember(layer, blurredLayer) { LiquidGlassBackdrop(layer, blurredLayer) }
    DisposableEffect(backdrop) {
        onDispose {
            layer.renderEffect = null
            blurredLayer.renderEffect = null
            backdrop.cachedBlurComposeEffect = null
            backdrop.staticBitmap = null
            for (i in backdrop.staticBitmapPool.indices) {
                val pooled = backdrop.staticBitmapPool[i]
                if (pooled is AutoCloseable) runCatching { pooled.close() }
                backdrop.staticBitmapPool[i] = null
            }
        }
    }
    return backdrop
}

/**
 * Records this composable subtree into [backdrop] so downstream Liquid Glass surfaces
 * can sample, blur, refract, and apply RGB dispersion over the live rendered pixels.
 */
internal fun shouldRecordBackdrop(
    isReady: Boolean,
    sizeChanged: Boolean,
    minRecordIntervalMs: Long,
    lastRecordNanos: Long,
    nowNs: Long,
): Boolean = !isReady ||
    sizeChanged ||
    minRecordIntervalMs <= 0L ||
    lastRecordNanos == 0L ||
    (nowNs - lastRecordNanos) >= minRecordIntervalMs * 1_000_000L

fun Modifier.liquidGlassBackdropSource(
    backdrop: LiquidGlassBackdrop,
    enabled: Boolean = true,
    minRecordIntervalMs: Long = 0L,
    minRecordIntervalMsProvider: (() -> Long)? = null,
    serveCachedWhenThrottledProvider: (() -> Boolean)? = null,
): Modifier = this
    .onGloballyPositioned { coords ->
        if (!enabled) return@onGloballyPositioned
        val pos = coords.positionInRoot()
        if (backdrop.rootPosition != pos) {
            backdrop.rootPosition = pos
        }
    }
    .drawWithContent {
        if (!enabled) {
            backdrop.markDisabled()
            drawContent()
        } else if (size.width >= 1f && size.height >= 1f) {
            val intervalMs = minRecordIntervalMsProvider?.invoke() ?: minRecordIntervalMs
            val nowNs = if (intervalMs > 0L) System.nanoTime() else 0L
            val sizeChanged = backdrop.lastRecordWidth != size.width || backdrop.lastRecordHeight != size.height
            if (shouldRecordBackdrop(backdrop.isReady, sizeChanged, intervalMs, backdrop.lastRecordNanos, nowNs)) {
                backdrop.layer.record {
                    this@drawWithContent.drawContent()
                }
                backdrop.lastRecordNanos = nowNs
                backdrop.lastRecordWidth = size.width
                backdrop.lastRecordHeight = size.height
                backdrop.markFrameRecorded()
                drawLayer(backdrop.layer)
            } else if (serveCachedWhenThrottledProvider?.invoke() == true && backdrop.isReady) {
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        } else {
            drawContent()
        }
    }

/**
 * Pure Snell's Law rim refraction curve ported from iyinchao/liquid-glass-studio
 * (`thetaI = asin((1 - d/thickness)^2)`, `thetaT = asin(sin(thetaI) / ior)`, `edge = -tan(thetaT - thetaI)`).
 */
internal fun computeSnellRefractionFactor(
    insetPx: Float,
    thicknessPx: Float,
    ior: Float,
): Float {
    if (thicknessPx <= 0f || insetPx < 0f || insetPx >= thicknessPx) return 0f
    val xRatio = (1f - insetPx / thicknessPx).coerceIn(0f, 1f)
    val thetaI = asin((xRatio * xRatio).coerceIn(-1f, 1f))
    val thetaT = asin((sin(thetaI) / ior.coerceAtLeast(1.01f)).coerceIn(-1f, 1f))
    return -tan(thetaT - thetaI)
}

fun Modifier.liquidGlass(
    cornerRadius: Dp = 18.dp,
    isDark: Boolean = true,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    useContentBackdrop: Boolean = false,
    blurRadius: Dp = if (useContentBackdrop) 12.dp else 0.dp,
    refractionThickness: Dp = 18.dp,
    refractionFactor: Float = 1.42f,
    dispersion: Float = 4.4f,
    glareFactor: Float = 0.24f,
    fresnelFactor: Float = 0.08f,
    glareAngleRad: Float = -0.55f,
    darkEdgeFactor: Float = 0.28f,
    shapeOverride: Shape? = null,
    explicitBackdrop: LiquidGlassBackdrop? = null,
    translationOffsetProvider: (() -> Offset)? = null,
    backdropMinIntervalMs: Long = if (useContentBackdrop || explicitBackdrop != null) 48L else 0L,
    freezeBackdropProvider: (() -> Boolean)? = null,
    restingRootPositionProvider: (() -> Offset)? = null,
    tintAlphaScale: Float = 1f,
    frostReferenceSizeProvider: (() -> Size)? = null,
): Modifier = composed {
    val shape = shapeOverride ?: RoundedCornerShape(cornerRadius)
    val backdrop = explicitBackdrop ?: if (useContentBackdrop) {
        LocalGlassContentBackdrop.current ?: LocalGlassBgBackdrop.current
    } else {
        LocalGlassBgBackdrop.current
    }
    val moderateGlass = LocalModerateGlass.current
    val resolvedTintScale = tintAlphaScale.coerceIn(0.25f, 1.25f)

    val tintFollowsPrimary = tint.alpha > 0.01f &&
        kotlin.math.abs(tint.red - MaterialTheme.colorScheme.primary.red) < 0.004f &&
        kotlin.math.abs(tint.green - MaterialTheme.colorScheme.primary.green) < 0.004f &&
        kotlin.math.abs(tint.blue - MaterialTheme.colorScheme.primary.blue) < 0.004f
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val effectiveTint = remember(isDark, tint, strong, moderateGlass, resolvedTintScale) {
        computeLiquidGlassEffectiveTint(
            darkMix = if (isDark) 1f else 0f,
            tint = tint,
            strong = strong,
            moderateGlass = moderateGlass,
            tintAlphaScale = resolvedTintScale,
        )
    }

    val bgBackdropRef = LocalGlassBgBackdrop.current
    val isAlreadyBlurredBgBackdrop = backdrop === bgBackdropRef && explicitBackdrop == null
    val baseBlurDp = if (explicitBackdrop != null && blurRadius == 0.dp) 12.dp else blurRadius
    val effectiveBlurDp = when {
        isAlreadyBlurredBgBackdrop -> 0.dp
        moderateGlass && baseBlurDp > 0.dp -> (baseBlurDp + 6.dp).coerceAtLeast(18.dp)
        moderateGlass -> 14.dp
        baseBlurDp == 0.dp && (explicitBackdrop != null || useContentBackdrop) -> 8.dp
        else -> baseBlurDp
    }

    val liveGlassStyleProvider: (() -> Pair<Color, Float>)? = if (liveAccentProvider != null && explicitBackdrop == null) {
        {
            val live = liveAccentProvider()
            val resolvedTint = if (tintFollowsPrimary) live.primary.copy(alpha = tint.alpha) else tint
            computeLiquidGlassEffectiveTint(live.darkMix, resolvedTint, strong, moderateGlass, resolvedTintScale) to live.darkMix
        }
    } else {
        null
    }

    val platformModifier = rememberPlatformLiquidGlassModifier(
        backdrop = backdrop,
        fallbackBackdrop = bgBackdropRef,
        cornerRadius = cornerRadius,
        isDark = isDark,
        effectiveTint = effectiveTint,
        blurRadius = effectiveBlurDp,
        refractionThickness = refractionThickness,
        refractionFactor = refractionFactor,
        dispersion = dispersion,
        glareFactor = glareFactor,
        fresnelFactor = fresnelFactor,
        glareAngleRad = glareAngleRad,
        darkEdgeFactor = darkEdgeFactor,
        shape = shape,
        translationOffsetProvider = translationOffsetProvider,
        backdropMinIntervalMs = backdropMinIntervalMs,
        freezeBackdropProvider = freezeBackdropProvider,
        restingRootPositionProvider = restingRootPositionProvider,
        liveGlassStyleProvider = liveGlassStyleProvider,
    )

    val decorator = LocalLiquidGlassDecorator.current
    val baseTarget = if (decorator != null) {
        this.then(decorator(shape, cornerRadius, isDark, strong, frostReferenceSizeProvider))
    } else {
        this
    }
    if (platformModifier != null) {
        baseTarget.then(platformModifier)
    } else {
        baseTarget.liquidGlassSurface(
            shape = shape,
            isDark = isDark,
            tint = effectiveTint,
            strong = strong,
            applyDecorator = false,
        )
    }
}

/**
 * Exact-diameter circular Liquid Glass icon button avoiding Material3's 48dp minimum touch
 * wrapper expansion so compact circular chrome never overlaps adjacent circles.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    useContentBackdrop: Boolean = false,
    blurRadius: Dp = if (useContentBackdrop) 12.dp else 0.dp,
    explicitBackdrop: LiquidGlassBackdrop? = null,
    backdropMinIntervalMs: Long = if (useContentBackdrop || explicitBackdrop != null) 48L else 0L,
    useSurfaceFallback: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val deckColors = LocalPlatterDeckColors.current
    val effectiveBlur = if (explicitBackdrop != null && blurRadius == 0.dp) 12.dp else blurRadius
    val glassMod = if (useSurfaceFallback) {
        Modifier.liquidGlassSurface(
            shape = CircleShape,
            isDark = deckColors.isDark,
            tint = tint,
            strong = strong,
        )
    } else {
        Modifier.liquidGlass(
            cornerRadius = size / 2,
            isDark = deckColors.isDark,
            tint = tint,
            strong = strong,
            useContentBackdrop = useContentBackdrop,
            blurRadius = effectiveBlur,
            refractionThickness = (size * 0.34f).coerceIn(10.dp, 18.dp),
            shapeOverride = CircleShape,
            explicitBackdrop = explicitBackdrop,
            backdropMinIntervalMs = backdropMinIntervalMs,
        )
    }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .then(glassMod)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

fun glassSheetScrimColor(isDark: Boolean): Color =
    Color.Black.copy(alpha = if (isDark) 0.46f else 0.30f)

fun modalGlassContainerColor(
    isDark: Boolean,
    moderateGlass: Boolean,
    tint: Color = Color.Transparent,
): Color {
    val base = if (isDark) {
        Color(0xFF10131C).copy(alpha = if (moderateGlass) 0.88f else 0.78f)
    } else {
        Color.White.copy(alpha = if (moderateGlass) 0.92f else 0.84f)
    }
    return if (tint.alpha > 0.01f) {
        tint.copy(alpha = (tint.alpha * if (isDark) 0.22f else 0.14f).coerceIn(0f, 0.24f))
            .compositeOver(base)
    } else {
        base
    }
}

/**
 * Fallback/standalone frosted specular surface safe for Dialog windows (ModalBottomSheet)
 * where Activity GraphicsLayers cannot be sampled across windows, and for API 26–32 devices.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    isDark: Boolean,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    applyDecorator: Boolean = true,
): Modifier = composed {
    val decorator = if (applyDecorator) LocalLiquidGlassDecorator.current else null
    val moderateGlass = LocalModerateGlass.current
    val base = if (isDark) {
        Color(0xFF0E1118).copy(
            alpha = when {
                moderateGlass && strong -> 0.74f
                moderateGlass -> 0.58f
                strong -> 0.58f
                else -> 0.38f
            },
        )
    } else {
        Color.White.copy(
            alpha = when {
                moderateGlass && strong -> 0.82f
                moderateGlass -> 0.66f
                strong -> 0.66f
                else -> 0.46f
            },
        )
    }
    val topSheen = Color.White.copy(alpha = if (isDark) 0.06f else 0.20f)
    val bottomGlint = if (tint.alpha > 0.01f) {
        tint.copy(alpha = if (isDark) 0.26f else 0.20f)
    } else {
        Color.White.copy(alpha = if (isDark) 0.04f else 0.14f)
    }
    val (bgBrush, borderBrush) = remember(isDark, tint, strong, moderateGlass) {
        val bg = Brush.verticalGradient(
            0.00f to topSheen.compositeOver(base),
            0.42f to base,
            1.00f to bottomGlint.compositeOver(base),
        )
        val border = Brush.linearGradient(
            0.00f to Color.White.copy(alpha = if (isDark) 0.18f else 0.50f),
            0.48f to Color.White.copy(alpha = if (isDark) 0.06f else 0.18f),
            1.00f to Color.White.copy(alpha = if (isDark) 0.12f else 0.34f),
        )
        bg to border
    }
    val baseMod = if (decorator != null) {
        this.then(decorator(shape, 18.dp, isDark, strong, null))
    } else {
        this
    }
    baseMod
        .clip(shape)
        .background(
            brush = bgBrush,
            shape = shape,
        )
        .border(width = 0.8.dp, brush = borderBrush, shape = shape)
}

internal fun resolveLiquidGlassCornerRadii(
    shape: Shape,
    fallbackPx: Float,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
    out: FloatArray,
) {
    if (shape is CornerBasedShape) {
        val ts = shape.topStart.toPx(size, density)
        val te = shape.topEnd.toPx(size, density)
        val be = shape.bottomEnd.toPx(size, density)
        val bs = shape.bottomStart.toPx(size, density)
        if (layoutDirection == LayoutDirection.Ltr) {
            out[0] = ts
            out[1] = te
            out[2] = be
            out[3] = bs
        } else {
            out[0] = te
            out[1] = ts
            out[2] = bs
            out[3] = be
        }
    } else {
        out[0] = fallbackPx
        out[1] = fallbackPx
        out[2] = fallbackPx
        out[3] = fallbackPx
    }
}

/**
 * AGSL optical Liquid Glass fragment shader ported from iyinchao/liquid-glass-studio (MIT).
 * Performs rounded-box SDF evaluation, Snell's Law rim refraction, chromatic RGB dispersion,
 * Fresnel reflection, dual-lobe directional specular glare, and dark-edge rim definition.
 */
internal const val LIQUID_GLASS_AGSL_SHADER = """
uniform shader u_bg;
uniform float2 u_resolution;
uniform float4 u_cornerRadii;
uniform float u_density;
uniform float4 u_tint;
uniform float u_refThickness;
uniform float u_refFactor;
uniform float u_refDispersion;
uniform float u_fresnelFactor;
uniform float u_glareFactor;
uniform float u_glareAngle;
uniform float u_darkEdgeFactor;
uniform float u_isDark;

const float PI = 3.14159265359;
const float N_R = 0.98;
const float N_G = 1.00;
const float N_B = 1.02;

float selectCornerRadius(float2 p, float4 radii) {
    return p.x < 0.0
        ? (p.y < 0.0 ? radii.x : radii.w)
        : (p.y < 0.0 ? radii.y : radii.z);
}

float sdRoundedBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float safeAsin(float x) {
    return asin(clamp(x, -1.0, 1.0));
}

float2 calcNormal(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    float2 mq = max(q, float2(0.0));
    float mqLen = length(mq);
    float2 g = mqLen > 1e-4
        ? (mq / mqLen)
        : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    return g * s;
}

float vec2ToAngle(float2 v) {
    if (dot(v, v) < 0.000001) return 0.0;
    float a = atan(v.y, v.x);
    if (a < 0.0) a += 2.0 * PI;
    return a;
}

float3 sampleDispersed(float2 pos, float2 offsetPx, float disp) {
    float2 maxC = max(u_resolution - float2(0.5), float2(0.5));
    float2 minC = float2(0.5);
    if (disp <= 0.001) {
        return u_bg.eval(clamp(pos + offsetPx, minC, maxC)).rgb;
    }
    float2 pR = clamp(pos + offsetPx * (1.0 - (N_R - 1.0) * disp), minC, maxC);
    float2 pG = clamp(pos + offsetPx, minC, maxC);
    float2 pB = clamp(pos + offsetPx * (1.0 - (N_B - 1.0) * disp), minC, maxC);
    return float3(u_bg.eval(pR).r, u_bg.eval(pG).g, u_bg.eval(pB).b);
}

half4 main(float2 fragCoord) {
    float2 halfSize = u_resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float4 clampedRadii = min(u_cornerRadii, float4(min(halfSize.x, halfSize.y)));
    float r = selectCornerRadius(p, clampedRadii);
    float dist = sdRoundedBox(p, halfSize, r);

    float cov = 1.0 - smoothstep(-0.75, 0.75, dist);
    if (cov <= 0.001) {
        return half4(0.0);
    }

    float dens = max(u_density, 0.5);
    float glareBandPx = 4.0 * dens;
    float rimLinePx = 1.3 * dens;
    float nmerged = max(-dist, 0.0);
    float thickness = max(u_refThickness, 1.0);

    float2 safeMaxPos = max(u_resolution - float2(0.5), float2(0.5));
    // Interior fast-path: skip Snell, SDF normals, Fresnel & bezel glare when deep inside panel
    if (nmerged >= thickness && nmerged >= glareBandPx) {
        float2 safePos = clamp(fragCoord, float2(0.5), safeMaxPos);
        float3 interiorRgb = mix(u_bg.eval(safePos).rgb, u_tint.rgb, clamp(u_tint.a, 0.0, 0.90));
        return half4(clamp(interiorRgb, float3(0.0), float3(1.0)) * cov, cov);
    }

    // Snell's Law curved edge refraction
    float xRatio = clamp(1.0 - nmerged / thickness, 0.0, 1.0);
    float sinI = xRatio * xRatio;
    float thetaI = safeAsin(sinI);
    float thetaT = safeAsin(sinI / max(u_refFactor, 1.01));
    float edgeFactor = nmerged >= thickness ? 0.0 : -tan(thetaT - thetaI);

    float2 normal = calcNormal(p, halfSize, r);
    float3 glassRgb;
    if (edgeFactor <= 0.0001) {
        float2 safePos = clamp(fragCoord, float2(0.5), safeMaxPos);
        glassRgb = u_bg.eval(safePos).rgb;
    } else {
        float2 refrOffset = -normal * edgeFactor * thickness * 0.85;
        glassRgb = sampleDispersed(fragCoord, refrOffset, u_refDispersion);
    }

    // Subtle frosted tint
    glassRgb = mix(glassRgb, u_tint.rgb, clamp(u_tint.a, 0.0, 0.90));

    // Whisper-subtle Fresnel edge sheen (no blinding white blowout)
    float edgeProx = clamp(1.0 - nmerged / max(thickness * 0.65, 1.0), 0.0, 1.0);
    float e2 = edgeProx * edgeProx;
    float fresnel = e2 * e2 * edgeProx * u_fresnelFactor;
    glassRgb = mix(glassRgb, float3(1.0), clamp(fresnel * mix(1.0, 0.55, u_isDark), 0.0, mix(0.18, 0.08, u_isDark)));

    // Tight directional rim glare restricted to outer bezel
    float glareLobe = 0.0;
    if (nmerged < glareBandPx) {
        float glareGeo = smoothstep(glareBandPx, 0.0, nmerged);
        float glareAngle = (vec2ToAngle(normal) - PI * 0.25 + u_glareAngle) * 2.0;
        float farside = ((glareAngle > PI * 1.5 && glareAngle < PI * 3.5) || glareAngle < -PI * 0.5) ? 0.65 : 1.0;
        glareLobe = clamp((0.5 + sin(glareAngle) * 0.5) * 0.95 * farside * u_glareFactor, 0.0, 1.0);
        glareLobe = pow(max(glareLobe, 0.0), 1.3);
        float glareWeight = clamp(glareLobe * glareGeo * mix(0.32, 0.18, u_isDark), 0.0, 0.32);
        float3 glareBright = clamp(glassRgb + float3(0.32), float3(0.0), float3(1.0));
        glassRgb = mix(glassRgb, mix(glareBright, float3(1.0), 0.52), glareWeight);
    }

    // Delicate specular hairline + subtle dark-edge depth rim
    float rimLine = smoothstep(rimLinePx, 0.0, nmerged);
    float darkBand = smoothstep(thickness * 0.45, 0.0, nmerged) * (1.0 - rimLine * 0.65) * u_darkEdgeFactor;
    glassRgb *= (1.0 - darkBand * mix(0.12, 0.18, u_isDark));
    glassRgb = mix(glassRgb, float3(1.0), rimLine * mix(0.20 + 0.22 * glareLobe, 0.08 + 0.10 * glareLobe, u_isDark));

    return half4(clamp(glassRgb, float3(0.0), float3(1.0)) * cov, cov);
}
"""

internal fun computeLiquidGlassEffectiveTint(
    darkMix: Float,
    tint: Color,
    strong: Boolean,
    moderateGlass: Boolean,
    tintAlphaScale: Float = 1f,
): Color {
    val mix = darkMix.coerceIn(0f, 1f)
    val scale = tintAlphaScale.coerceIn(0.25f, 1.25f)
    val alphaDark = (when {
        moderateGlass && strong -> 0.72f
        moderateGlass -> 0.56f
        strong -> 0.56f
        else -> 0.36f
    } * scale).coerceIn(0.08f, 0.90f)
    val alphaLight = (when {
        moderateGlass && strong -> 0.80f
        moderateGlass -> 0.64f
        strong -> 0.64f
        else -> 0.44f
    } * scale).coerceIn(0.10f, 0.92f)
    val baseTint = androidx.compose.ui.graphics.lerp(
        Color.White.copy(alpha = alphaLight),
        Color(0xFF0E1118).copy(alpha = alphaDark),
        mix,
    )
    return if (tint.alpha > 0.01f) {
        val tintWeight = (0.24f + (0.34f - 0.24f) * mix) * scale
        tint.copy(alpha = (tint.alpha * tintWeight).coerceIn(0f, 0.38f)).compositeOver(baseTint)
    } else {
        baseTint
    }
}
