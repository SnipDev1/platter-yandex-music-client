package com.platter.music.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
) {
    var rootPosition by mutableStateOf(Offset.Zero)
    var isReady by mutableStateOf(false)
}

/** Captures the ambient full-screen cover backdrop (safe for cards inside Player & Collection). */
val LocalGlassBgBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/** Captures the live scrolling screen content (safe for floating chrome, nav bars, and sheets). */
val LocalGlassContentBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/** When true, switches Liquid Glass panels/sheets to higher opacity and stronger blur for readability. */
val LocalModerateGlass = compositionLocalOf { false }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdrop(layer) }
}

/**
 * Records this composable subtree into [backdrop] so downstream Liquid Glass surfaces
 * can sample, blur, refract, and apply RGB dispersion over the live rendered pixels.
 */
fun Modifier.liquidGlassBackdropSource(backdrop: LiquidGlassBackdrop): Modifier = this
    .onGloballyPositioned { coords ->
        backdrop.rootPosition = coords.positionInRoot()
    }
    .drawWithContent {
        if (size.width >= 1f && size.height >= 1f) {
            backdrop.layer.record {
                this@drawWithContent.drawContent()
            }
            backdrop.isReady = true
            drawLayer(backdrop.layer)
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

private class CachedGlassEffect(
    var w: Int = -1,
    var h: Int = -1,
    var cornerPx: Float = -1f,
    var tintArgb: Int = 0,
    var thicknessPx: Float = -1f,
    var blurPx: Float = -1f,
    var isDark: Boolean = true,
    var dispersion: Float = -1f,
    var effect: androidx.compose.ui.graphics.RenderEffect? = null,
)

/**
 * Optical Apple Liquid Glass modifier ported from iyinchao/liquid-glass-studio (MIT):
 * - Rounded-rect SDF + analytical edge normal
 * - Snell's law optical rim refraction
 * - Chromatic RGB dispersion (N_R = 0.98, N_G = 1.00, N_B = 1.02)
 * - Fresnel rim reflection + dual-lobe directional specular glare
 * - Subtle dark-edge contrast rim (iOS 27 style) + hardware Gaussian blur on live backdrops
 */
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
): Modifier = composed {
    val shape = shapeOverride ?: RoundedCornerShape(cornerRadius)
    val backdrop = explicitBackdrop ?: if (useContentBackdrop) {
        LocalGlassContentBackdrop.current ?: LocalGlassBgBackdrop.current
    } else {
        LocalGlassBgBackdrop.current
    }
    val moderateGlass = LocalModerateGlass.current

    val effectiveTint = remember(isDark, tint, strong, moderateGlass) {
        val alphaDark = when {
            moderateGlass && strong -> 0.72f
            moderateGlass -> 0.56f
            strong -> 0.52f
            else -> 0.30f
        }
        val alphaLight = when {
            moderateGlass && strong -> 0.80f
            moderateGlass -> 0.64f
            strong -> 0.60f
            else -> 0.38f
        }
        val baseTint = if (isDark) {
            Color(0xFF0E1118).copy(alpha = alphaDark)
        } else {
            Color.White.copy(alpha = alphaLight)
        }
        if (tint.alpha > 0.01f) {
            tint.copy(alpha = (tint.alpha * if (isDark) 0.24f else 0.16f).coerceIn(0f, 0.26f))
                .compositeOver(baseTint)
        } else {
            baseTint
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop != null) {
        val density = LocalDensity.current
        val panelLayer = rememberGraphicsLayer()
        val runtimeShader = remember { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }
        val cachedEffect = remember { CachedGlassEffect() }
        var panelPos by remember { mutableStateOf(Offset.Zero) }

        val baseBlurDp = if (explicitBackdrop != null && blurRadius == 0.dp) 14.dp else blurRadius
        val effectiveBlurDp = when {
            moderateGlass && baseBlurDp > 0.dp -> (baseBlurDp + 6.dp).coerceAtLeast(20.dp)
            moderateGlass -> 16.dp
            baseBlurDp == 0.dp -> 8.dp
            else -> baseBlurDp
        }
        val cornerPx = with(density) { cornerRadius.toPx() }
        val blurPx = with(density) { effectiveBlurDp.toPx() }
        val thicknessPx = with(density) { refractionThickness.toPx() }
        val tintArgb = effectiveTint.toArgb()

        this
            .onGloballyPositioned { coords ->
                panelPos = coords.positionInRoot()
            }
            .clip(shape)
            .drawWithContent {
                val w = size.width.toInt()
                val h = size.height.toInt()
                val sourceReady = backdrop.isReady &&
                    backdrop.layer.size.width > 0 &&
                    backdrop.layer.size.height > 0 &&
                    w > 1 && h > 1

                if (sourceReady) {
                    val dx = panelPos.x - backdrop.rootPosition.x
                    val dy = panelPos.y - backdrop.rootPosition.y

                    panelLayer.record(size = IntSize(w, h)) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdrop.layer)
                        }
                    }

                    val paramsChanged = cachedEffect.effect == null ||
                        cachedEffect.w != w ||
                        cachedEffect.h != h ||
                        cachedEffect.cornerPx != cornerPx ||
                        cachedEffect.tintArgb != tintArgb ||
                        cachedEffect.thicknessPx != thicknessPx ||
                        cachedEffect.blurPx != blurPx ||
                        cachedEffect.isDark != isDark ||
                        cachedEffect.dispersion != dispersion
                    if (paramsChanged) {
                        runtimeShader.setFloatUniform("u_resolution", size.width, size.height)
                        runtimeShader.setFloatUniform("u_cornerRadius", cornerPx)
                        runtimeShader.setFloatUniform(
                            "u_tint",
                            effectiveTint.red,
                            effectiveTint.green,
                            effectiveTint.blue,
                            effectiveTint.alpha,
                        )
                        runtimeShader.setFloatUniform("u_refThickness", thicknessPx)
                        runtimeShader.setFloatUniform("u_refFactor", refractionFactor)
                        runtimeShader.setFloatUniform("u_refDispersion", dispersion)
                        runtimeShader.setFloatUniform("u_fresnelFactor", fresnelFactor)
                        runtimeShader.setFloatUniform("u_glareFactor", glareFactor)
                        runtimeShader.setFloatUniform("u_glareAngle", glareAngleRad)
                        runtimeShader.setFloatUniform("u_darkEdgeFactor", darkEdgeFactor)
                        runtimeShader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)

                        val shaderEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "u_bg")
                        val composedEffect = if (blurPx > 0.5f) {
                            RenderEffect.createChainEffect(
                                shaderEffect,
                                RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
                            )
                        } else {
                            shaderEffect
                        }
                        val nextComposeEffect = composedEffect.asComposeRenderEffect()
                        cachedEffect.w = w
                        cachedEffect.h = h
                        cachedEffect.cornerPx = cornerPx
                        cachedEffect.tintArgb = tintArgb
                        cachedEffect.thicknessPx = thicknessPx
                        cachedEffect.blurPx = blurPx
                        cachedEffect.isDark = isDark
                        cachedEffect.dispersion = dispersion
                        cachedEffect.effect = nextComposeEffect
                        panelLayer.renderEffect = nextComposeEffect
                    }
                    drawLayer(panelLayer)
                } else {
                    drawRect(color = effectiveTint)
                }

                drawContent()
            }
    } else {
        this.liquidGlassSurface(
            shape = shape,
            isDark = isDark,
            tint = effectiveTint,
            strong = strong,
        )
    }
}

/**
 * Exact-diameter circular Liquid Glass icon button avoiding Material3's 48dp minimum touch
 * wrapper expansion so compact circular chrome never overlaps adjacent circles.
 */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    enabled: Boolean = true,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    useContentBackdrop: Boolean = false,
    blurRadius: Dp = if (useContentBackdrop) 12.dp else 0.dp,
    explicitBackdrop: LiquidGlassBackdrop? = null,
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
        )
    }
    Box(
        modifier = modifier
            .size(size)
            .then(glassMod)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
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
): Modifier = composed {
    val moderateGlass = LocalModerateGlass.current
    val base = if (isDark) {
        Color(0xFF11141C).copy(
            alpha = when {
                moderateGlass && strong -> 0.84f
                moderateGlass -> 0.66f
                strong -> 0.66f
                else -> 0.42f
            },
        )
    } else {
        Color.White.copy(
            alpha = when {
                moderateGlass && strong -> 0.90f
                moderateGlass -> 0.72f
                strong -> 0.74f
                else -> 0.52f
            },
        )
    }
    val topSheen = Color.White.copy(alpha = if (isDark) 0.06f else 0.20f)
    val bottomGlint = if (tint.alpha > 0.01f) {
        tint.copy(alpha = if (isDark) 0.18f else 0.14f)
    } else {
        Color.White.copy(alpha = if (isDark) 0.04f else 0.14f)
    }
    val borderBrush = Brush.linearGradient(
        0.00f to Color.White.copy(alpha = if (isDark) 0.18f else 0.50f),
        0.48f to Color.White.copy(alpha = if (isDark) 0.06f else 0.18f),
        1.00f to Color.White.copy(alpha = if (isDark) 0.12f else 0.34f),
    )
    clip(shape)
        .background(
            brush = Brush.verticalGradient(
                0.00f to topSheen.compositeOver(base),
                0.42f to base,
                1.00f to bottomGlint.compositeOver(base),
            ),
            shape = shape,
        )
        .border(width = 0.8.dp, brush = borderBrush, shape = shape)
}

/**
 * AGSL optical Liquid Glass fragment shader ported from iyinchao/liquid-glass-studio (MIT).
 * Performs rounded-box SDF evaluation, Snell's Law rim refraction, chromatic RGB dispersion,
 * Fresnel reflection, dual-lobe directional specular glare, and dark-edge rim definition.
 */
private const val LIQUID_GLASS_AGSL_SHADER = """
uniform shader u_bg;
uniform float2 u_resolution;
uniform float u_cornerRadius;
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

float sdRoundedBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float safeAsin(float x) {
    return asin(clamp(x, -1.0, 1.0));
}

float2 calcNormal(float2 p, float2 halfSize, float r) {
    float eps = 1.0;
    float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 0.00001 ? g / len : float2(0.0, 1.0);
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
    float2 pR = clamp(pos + offsetPx * (1.0 - (N_R - 1.0) * disp), minC, maxC);
    float2 pG = clamp(pos + offsetPx * (1.0 - (N_G - 1.0) * disp), minC, maxC);
    float2 pB = clamp(pos + offsetPx * (1.0 - (N_B - 1.0) * disp), minC, maxC);
    return float3(u_bg.eval(pR).r, u_bg.eval(pG).g, u_bg.eval(pB).b);
}

half4 main(float2 fragCoord) {
    float2 halfSize = u_resolution * 0.5;
    float r = min(u_cornerRadius, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;
    float dist = sdRoundedBox(p, halfSize, r);

    float cov = 1.0 - smoothstep(-0.75, 0.75, dist);
    if (cov <= 0.001) {
        return half4(0.0);
    }

    float nmerged = max(-dist, 0.0);
    float thickness = max(u_refThickness, 1.0);

    // Snell's Law curved edge refraction
    float xRatio = clamp(1.0 - nmerged / thickness, 0.0, 1.0);
    float thetaI = safeAsin(xRatio * xRatio);
    float thetaT = safeAsin(sin(thetaI) / max(u_refFactor, 1.01));
    float edgeFactor = nmerged >= thickness ? 0.0 : -tan(thetaT - thetaI);

    float2 normal = calcNormal(p, halfSize, r);
    float3 glassRgb;
    if (edgeFactor <= 0.0001) {
        float2 safePos = clamp(fragCoord, float2(0.5), max(u_resolution - float2(0.5), float2(0.5)));
        glassRgb = u_bg.eval(safePos).rgb;
    } else {
        float2 refrOffset = -normal * edgeFactor * thickness * 0.85;
        glassRgb = sampleDispersed(fragCoord, refrOffset, u_refDispersion);
    }

    // Subtle frosted tint
    glassRgb = mix(glassRgb, u_tint.rgb, clamp(u_tint.a, 0.0, 0.90));

    // Whisper-subtle Fresnel edge sheen (no blinding white blowout)
    float edgeProx = clamp(1.0 - nmerged / max(thickness * 0.65, 1.0), 0.0, 1.0);
    float fresnel = pow(max(edgeProx, 0.0), 5.0) * u_fresnelFactor;
    glassRgb = mix(glassRgb, float3(1.0), clamp(fresnel * (u_isDark > 0.5 ? 0.55 : 1.0), 0.0, u_isDark > 0.5 ? 0.08 : 0.18));

    // Tight directional rim glare restricted to outer 4px bezel
    float glareGeo = smoothstep(4.0, 0.0, nmerged);
    float glareAngle = (vec2ToAngle(normal) - PI * 0.25 + u_glareAngle) * 2.0;
    float farside = ((glareAngle > PI * 1.5 && glareAngle < PI * 3.5) || glareAngle < -PI * 0.5) ? 0.65 : 1.0;
    float glareLobe = clamp((0.5 + sin(glareAngle) * 0.5) * 0.95 * farside * u_glareFactor, 0.0, 1.0);
    glareLobe = pow(max(glareLobe, 0.0), 1.3);
    float glareWeight = clamp(glareLobe * glareGeo * (u_isDark > 0.5 ? 0.18 : 0.32), 0.0, 0.32);
    float3 glareBright = clamp(glassRgb + float3(0.32), float3(0.0), float3(1.0));
    glassRgb = mix(glassRgb, mix(glareBright, float3(1.0), 0.52), glareWeight);

    // Delicate 1.2px specular hairline + subtle dark-edge depth rim
    float rimLine = smoothstep(1.3, 0.0, nmerged);
    float darkBand = smoothstep(thickness * 0.45, 0.0, nmerged) * (1.0 - rimLine * 0.65) * u_darkEdgeFactor;
    glassRgb *= (1.0 - darkBand * (u_isDark > 0.5 ? 0.18 : 0.12));
    glassRgb = mix(glassRgb, float3(1.0), rimLine * (u_isDark > 0.5 ? (0.08 + 0.10 * glareLobe) : (0.20 + 0.22 * glareLobe)));

    return half4(clamp(glassRgb, float3(0.0), float3(1.0)) * cov, cov);
}
"""
