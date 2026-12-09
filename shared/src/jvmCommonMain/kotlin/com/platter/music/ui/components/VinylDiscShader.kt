package com.platter.music.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import org.intellij.lang.annotations.Language

enum class DiscMedalStyle {
    GOLD,
    SILVER,
    PLATINUM,
}

fun resolveDiscMedalStyle(
    isPopular: Boolean,
    isPersonalTop: Boolean,
): DiscMedalStyle? = when {
    isPopular && isPersonalTop -> DiscMedalStyle.PLATINUM
    isPersonalTop -> DiscMedalStyle.SILVER
    isPopular -> DiscMedalStyle.GOLD
    else -> null
}

/**
 * Formats the circular outer-ring engraving for decorated tracks using only uppercase
 * artist name, track title, and ★ star separators (repeated to wrap smoothly 360°).
 */
fun buildEngravingRingText(
    artist: String,
    title: String,
): String {
    val cleanArtist = clipEngravingPart(artist.trim(), 24)
    val cleanTitle = clipEngravingPart(title.trim(), 28)
    val unit = when {
        cleanArtist.isNotEmpty() && cleanTitle.isNotEmpty() -> "$cleanArtist ★ $cleanTitle"
        cleanArtist.isNotEmpty() -> cleanArtist
        cleanTitle.isNotEmpty() -> cleanTitle
        else -> return ""
    }
    val repeatCount = when {
        unit.length >= 44 -> 2
        unit.length >= 24 -> 3
        else -> 4
    }
    return buildString {
        repeat(repeatCount) { idx ->
            if (idx > 0) append(" ★ ")
            append(unit)
        }
        append(" ★ ")
    }
}

private fun clipEngravingPart(raw: String, maxChars: Int): String {
    if (raw.isEmpty()) return ""
    val upper = raw.uppercase()
    return if (upper.length <= maxChars) upper else upper.take(maxChars - 1).trimEnd() + "…"
}

internal fun medalRingBaseColor(style: DiscMedalStyle): Color = when (style) {
    DiscMedalStyle.GOLD -> Color(0xFFD8A846)
    DiscMedalStyle.SILVER -> Color(0xFFA8B0B8)
    DiscMedalStyle.PLATINUM -> Color(0xFFDDE7F3)
}

internal fun medalEngravingInkColor(style: DiscMedalStyle): Color = when (style) {
    DiscMedalStyle.GOLD -> Color(0xFF3E2605)
    DiscMedalStyle.SILVER -> Color(0xFF232830)
    DiscMedalStyle.PLATINUM -> Color(0xFF0E1726)
}

internal fun medalMetallicBrush(
    style: DiscMedalStyle,
    start: Offset = Offset.Zero,
    end: Offset = Offset.Infinite,
): Brush = when (style) {
    DiscMedalStyle.GOLD -> Brush.linearGradient(
        0.00f to Color(0xFF8A5E14),
        0.24f to Color(0xFFFFE58A),
        0.48f to Color(0xFFD29E38),
        0.74f to Color(0xFFFFF3BA),
        1.00f to Color(0xFF7B5210),
        start = start,
        end = end,
    )
    DiscMedalStyle.SILVER -> Brush.linearGradient(
        0.00f to Color(0xFF6A727D),
        0.26f to Color(0xFFEAF0F7),
        0.52f to Color(0xFF9EA7B2),
        0.78f to Color(0xFFF6F9FD),
        1.00f to Color(0xFF636B76),
        start = start,
        end = end,
    )
    DiscMedalStyle.PLATINUM -> Brush.linearGradient(
        0.00f to Color(0xFF5D789E),
        0.22f to Color(0xFFFFFFFF),
        0.46f to Color(0xFFAAD6FF),
        0.70f to Color(0xFFF3FAFF),
        0.86f to Color(0xFF7FA3CA),
        1.00f to Color(0xFFEAF6FF),
        start = start,
        end = end,
    )
}

internal fun DrawScope.drawFallbackVinylDisc(
    vinylBitmap: ImageBitmap?,
    ringBitmap: ImageBitmap?,
    platterCenter: Offset,
    platterRadius: Float,
    angleDeg: Float,
    medalStyle: DiscMedalStyle?,
    lightTilt: Offset,
) {
    if (platterRadius <= 1f) return
    val left = (platterCenter.x - platterRadius).roundToInt()
    val top = (platterCenter.y - platterRadius).roundToInt()
    val diameter = (platterRadius * 2f).roundToInt().coerceAtLeast(1)
    val dstOffset = IntOffset(left, top)
    val dstSize = IntSize(diameter, diameter)

    rotate(degrees = angleDeg, pivot = platterCenter) {
        if (vinylBitmap != null) {
            drawImage(
                image = vinylBitmap,
                dstOffset = dstOffset,
                dstSize = dstSize,
                filterQuality = FilterQuality.High,
            )
        } else {
            drawCircle(color = Color(0xFF16161A), radius = platterRadius, center = platterCenter)
        }
    }

    // Screen-space anisotropic groove sheen shifted gently by tilt
    val shift = ((lightTilt.x - lightTilt.y) * 0.08f).coerceIn(-0.08f, 0.08f)
    drawCircle(
        brush = Brush.sweepGradient(
            (0.00f).coerceIn(0f, 1f) to Color.Transparent,
            (0.09f + shift).coerceIn(0.01f, 0.99f) to Color.White.copy(alpha = 0.11f),
            (0.20f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            0.50f to Color.Transparent,
            (0.59f + shift).coerceIn(0.01f, 0.99f) to Color.White.copy(alpha = 0.09f),
            (0.70f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            1.00f to Color.Transparent,
            center = platterCenter,
        ),
        radius = platterRadius * 0.985f,
        center = platterCenter,
    )

    if (medalStyle != null) {
        val ringWidth = platterRadius * 0.10f
        drawCircle(
            color = Color.Black.copy(alpha = 0.42f),
            radius = platterRadius * 0.892f,
            center = platterCenter,
            style = Stroke(width = platterRadius * 0.014f),
        )
        if (ringBitmap != null) {
            rotate(degrees = angleDeg, pivot = platterCenter) {
                drawImage(
                    image = ringBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    filterQuality = FilterQuality.High,
                )
            }
        } else {
            drawCircle(
                color = medalRingBaseColor(medalStyle),
                radius = platterRadius * 0.946f,
                center = platterCenter,
                style = Stroke(width = ringWidth),
            )
        }
        val specColor = when (medalStyle) {
            DiscMedalStyle.GOLD -> Color(0xFFFFEA94).copy(alpha = 0.24f)
            DiscMedalStyle.SILVER -> Color(0xFFF2F6FA).copy(alpha = 0.16f)
            DiscMedalStyle.PLATINUM -> Color(0xFFD6EAFF).copy(alpha = 0.30f)
        }
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                (0.11f + shift).coerceIn(0.01f, 0.99f) to specColor,
                (0.22f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
                0.50f to Color.Transparent,
                (0.61f + shift).coerceIn(0.01f, 0.99f) to specColor,
                (0.72f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
                1.00f to Color.Transparent,
                center = platterCenter,
            ),
            radius = platterRadius * 0.946f,
            center = platterCenter,
            style = Stroke(width = ringWidth),
        )
    }
}

/**
 * Single-pass AGSL / SkSL fragment shader rendering the spinning vinyl LP texture
 * and optional beveled Gold / Silver / Platinum medal ring under fixed studio lights
 * shifted dynamically by optional device tilt.
 */
@Language("AGSL")
const val VINYL_DISC_AGSL_SHADER = """
uniform shader uVinylAlbedo;
uniform shader uVinylNormal;
uniform shader uRingAlbedo;
uniform shader uRingNormal;
uniform float2 uCenter;
uniform float uRadius;
uniform float uTexSize;
uniform float uAngleRad;
uniform float2 uLightTilt;
uniform float uRingMode;
uniform float uIsDark;

half4 main(float2 fragCoord) {
    float rSafe = max(uRadius, 1.0);
    float2 p = (fragCoord - uCenter) / rSafe;
    float r = length(p);
    if (r > 1.005) {
        return half4(0.0);
    }

    float c = cos(uAngleRad);
    float s = sin(uAngleRad);
    float2 pRot = float2(p.x * c + p.y * s, -p.x * s + p.y * c);
    float2 uv = (pRot * 0.5 + 0.5) * uTexSize;

    half4 vAlb = uVinylAlbedo.eval(uv);
    float vAlpha = float(vAlb.a);
    float3 vRgb = (vAlpha > 0.004) ? (float3(vAlb.rgb) / vAlpha) : float3(0.0);
    float3 vnTex = float3(uVinylNormal.eval(uv).rgb) * 2.0 - 1.0;
    vnTex.y = -vnTex.y;
    float2 vnRot = float2(vnTex.x * c - vnTex.y * s, vnTex.x * s + vnTex.y * c);
    float3 N = normalize(float3(vnRot.x * 1.15, vnRot.y * 1.15, max(vnTex.z, 0.25)));

    float3 L1 = normalize(float3(-0.52 + uLightTilt.x, -0.62 + uLightTilt.y, 1.0));
    float3 L2 = normalize(float3(0.58 + uLightTilt.x * 0.6, 0.48 + uLightTilt.y * 0.6, 0.95));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);

    float diff = 0.72 + 0.28 * max(dot(N, L1), 0.0);
    float spec1 = pow(max(dot(N, H1), 0.0), 42.0) * 0.28;
    float spec2 = pow(max(dot(N, H2), 0.0), 28.0) * 0.14;

    float2 lightAxis = normalize(float2(0.76 - uLightTilt.x * 0.55, -0.65 - uLightTilt.y * 0.55));
    float2 safeP = (r > 0.001) ? (p / r) : float2(1.0, 0.0);
    float radialCos = dot(safeP, lightAxis);
    float grooveZone = smoothstep(0.36, 0.44, r) * (1.0 - smoothstep(0.87, 0.91, r));
    float bowtie = pow(abs(radialCos), 5.0) * grooveZone;

    float3 vinylCol = vRgb * diff + float3(1.0, 0.98, 0.96) * (spec1 + spec2 + bowtie * 0.12);

    float hasRing = step(0.5, uRingMode);
    float innerShadow = smoothstep(0.872, 0.896, r) * (1.0 - smoothstep(0.896, 0.904, r));
    vinylCol *= mix(1.0, 1.0 - 0.55 * innerShadow, hasRing);

    float3 outCol = vinylCol;
    float rAlpha = 0.0;
    if (hasRing > 0.5 && r > 0.885) {
        half4 rAlb = uRingAlbedo.eval(uv);
        rAlpha = float(rAlb.a);
        if (rAlpha > 0.004) {
            float3 rnTex = float3(uRingNormal.eval(uv).rgb) * 2.0 - 1.0;
            rnTex.y = -rnTex.y;
            float2 rnRot = float2(rnTex.x * c - rnTex.y * s, rnTex.x * s + rnTex.y * c);
            float3 Nr = normalize(float3(rnRot.x * 1.25, rnRot.y * 1.25, max(rnTex.z, 0.25)));

            float rDiff = 0.68 + 0.42 * max(dot(Nr, L1), 0.0) + 0.16 * max(dot(Nr, L2), 0.0);
            float specExp = (uRingMode > 2.5) ? 68.0 : ((uRingMode > 1.5) ? 32.0 : 44.0);
            float specAmp = (uRingMode > 2.5) ? 0.85 : ((uRingMode > 1.5) ? 0.36 : 0.62);
            float rSpec1 = pow(max(dot(Nr, H1), 0.0), specExp) * specAmp;
            float rSpec2 = pow(max(dot(Nr, H2), 0.0), 26.0) * ((uRingMode > 2.5) ? 0.44 : 0.20);

            float3 baseMetal = float3(rAlb.rgb) / max(rAlpha, 0.004);
            float3 specTint = (uRingMode > 2.5)
                ? float3(0.84, 0.93, 1.00)
                : ((uRingMode > 1.5) ? float3(0.94, 0.96, 0.99) : float3(1.00, 0.89, 0.56));

            if (uRingMode > 2.5) {
                float iceGlint = pow(max(0.0, 1.0 - abs(dot(safeP, normalize(float2(-0.65, 0.75))) - uLightTilt.x * 0.4)), 6.0);
                baseMetal = mix(baseMetal, float3(0.86, 0.93, 1.00), 0.24) + float3(0.10, 0.16, 0.24) * iceGlint;
            }
            float3 ringCol = baseMetal * rDiff + specTint * (rSpec1 + rSpec2);
            outCol = mix(vinylCol, ringCol, rAlpha);
        }
    }

    float edgeAa = 1.0 - smoothstep(0.992, 1.000, r);
    float discAlpha = clamp(max(float(vAlb.a), rAlpha) * edgeAa, 0.0, 1.0);
    return half4(outCol * discAlpha, discAlpha);
}
"""
