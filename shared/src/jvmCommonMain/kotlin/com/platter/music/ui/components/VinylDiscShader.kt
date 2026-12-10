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
import java.util.Locale
import kotlin.math.roundToInt
import org.intellij.lang.annotations.Language

enum class DiscMedalStyle {
    BRONZE,
    SILVER,
    GOLD,
}

fun resolveDiscMedalStyle(
    isPopular: Boolean,
    isPersonalTop: Boolean,
): DiscMedalStyle? = when {
    isPopular && isPersonalTop -> DiscMedalStyle.GOLD
    isPersonalTop -> DiscMedalStyle.SILVER
    isPopular -> DiscMedalStyle.BRONZE
    else -> null
}

internal fun formatCompactPlayCount(count: Int): String = when {
    count >= 10_000 -> "${count / 1000}K"
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1000f)
    else -> count.toString()
}

/**
 * Formats a single engraving unit for decorated tracks using only uppercase artist name,
 * track title, and optional compact play count separated by ★.
 */
fun buildEngravingRingUnit(
    artist: String,
    title: String,
    playCount: Int = 0,
): String {
    val cleanArtist = clipEngravingPart(artist.trim(), 22)
    val cleanTitle = clipEngravingPart(title.trim(), 26)
    val countPart = if (playCount > 0) "♪ ${formatCompactPlayCount(playCount)}" else ""
    return listOf(cleanArtist, cleanTitle, countPart)
        .filter { it.isNotEmpty() }
        .joinToString(" ★ ")
}

/**
 * Formats the repeated circular outer-ring engraving for decorated tracks using only uppercase
 * artist name, track title, optional play count, and ★ star separators.
 */
fun buildEngravingRingText(
    artist: String,
    title: String,
    playCount: Int = 0,
): String {
    val unit = buildEngravingRingUnit(artist, title, playCount)
    if (unit.isEmpty()) return ""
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
    DiscMedalStyle.BRONZE -> Color(0xFFB87444)
    DiscMedalStyle.SILVER -> Color(0xFFA8B0B8)
    DiscMedalStyle.GOLD -> Color(0xFFE3B84F)
}

internal fun medalEngravingInkColor(style: DiscMedalStyle): Color = when (style) {
    DiscMedalStyle.BRONZE -> Color(0xFF2D1607)
    DiscMedalStyle.SILVER -> Color(0xFF232830)
    DiscMedalStyle.GOLD -> Color(0xFF3E2605)
}

internal fun medalMetallicBrush(
    style: DiscMedalStyle,
    start: Offset = Offset.Zero,
    end: Offset = Offset.Infinite,
): Brush = when (style) {
    DiscMedalStyle.BRONZE -> Brush.linearGradient(
        0.00f to Color(0xFF6B3E1E),
        0.24f to Color(0xFFE29E6B),
        0.50f to Color(0xFFB37041),
        0.76f to Color(0xFFF0B483),
        1.00f to Color(0xFF5D3418),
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
    DiscMedalStyle.GOLD -> Brush.linearGradient(
        0.00f to Color(0xFF8A5E14),
        0.24f to Color(0xFFFFE58A),
        0.48f to Color(0xFFD29E38),
        0.74f to Color(0xFFFFF3BA),
        1.00f to Color(0xFF7B5210),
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
    envColor: Color = Color(0xFF8AB4F8),
    isDark: Boolean = true,
) {
    if (platterRadius <= 1f) return
    val left = (platterCenter.x - platterRadius).roundToInt()
    val top = (platterCenter.y - platterRadius).roundToInt()
    val diameter = (platterRadius * 2f).roundToInt().coerceAtLeast(1)
    val dstOffset = IntOffset(left, top)
    val dstSize = IntSize(diameter, diameter)

    // Subtle crystal body depth tint picking up current environment accent
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color.Transparent,
            0.35f to Color.Transparent,
            0.36f to envColor.copy(alpha = 0.14f),
            0.88f to envColor.copy(alpha = 0.08f),
            0.97f to Color.Black.copy(alpha = 0.16f),
            1.00f to Color.Transparent,
            center = platterCenter,
            radius = platterRadius,
        ),
        radius = platterRadius,
        center = platterCenter,
    )

    rotate(degrees = angleDeg, pivot = platterCenter) {
        if (vinylBitmap != null) {
            drawImage(
                image = vinylBitmap,
                dstOffset = dstOffset,
                dstSize = dstSize,
                filterQuality = FilterQuality.High,
                alpha = 0.72f,
            )
        } else {
            drawCircle(color = envColor.copy(alpha = 0.16f), radius = platterRadius, center = platterCenter)
        }
    }

    // Screen-space anisotropic crystal glass groove sheen shifted gently by tilt
    val shift = ((lightTilt.x - lightTilt.y) * 0.08f).coerceIn(-0.08f, 0.08f)
    val specCyan = if (isDark) Color(0x18A8E4FF) else Color(0x32A8E4FF)
    val specPink = if (isDark) Color(0x16FFD2EE) else Color(0x2EFFD2EE)
    val specWarm = if (isDark) Color(0x16FFE2A8) else Color(0x2CFFE2A8)
    drawCircle(
        brush = Brush.sweepGradient(
            (0.00f).coerceIn(0f, 1f) to Color.Transparent,
            (0.08f + shift).coerceIn(0.01f, 0.99f) to specCyan,
            (0.14f + shift).coerceIn(0.015f, 0.99f) to specPink,
            (0.22f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            0.50f to Color.Transparent,
            (0.58f + shift).coerceIn(0.01f, 0.99f) to envColor.copy(alpha = if (isDark) 0.14f else 0.24f),
            (0.64f + shift).coerceIn(0.015f, 0.99f) to specWarm,
            (0.72f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            1.00f to Color.Transparent,
            center = platterCenter,
        ),
        radius = platterRadius * 0.985f,
        center = platterCenter,
    )
    if (medalStyle == null) {
        drawCircle(
            color = Color.White.copy(alpha = 0.44f),
            radius = platterRadius * 0.992f,
            center = platterCenter,
            style = Stroke(width = (platterRadius * 0.012f).coerceAtLeast(1.2f)),
        )
    }

    if (medalStyle != null) {
        val ringWidth = platterRadius * 0.099f
        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = platterRadius * 0.896f,
            center = platterCenter,
            style = Stroke(width = platterRadius * 0.010f),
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
                radius = platterRadius * 0.948f,
                center = platterCenter,
                style = Stroke(width = ringWidth),
            )
        }
        val specColor = when (medalStyle) {
            DiscMedalStyle.BRONZE -> Color(0xFFEBB486).copy(alpha = 0.25f)
            DiscMedalStyle.SILVER -> Color(0xFFFFFFFF).copy(alpha = 0.24f)
            DiscMedalStyle.GOLD -> Color(0xFFFFF2B8).copy(alpha = 0.34f)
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
            radius = platterRadius * 0.948f,
            center = platterCenter,
            style = Stroke(width = ringWidth),
        )
    }
}

/**
 * Single-pass AGSL / SkSL fragment shader rendering a genuinely translucent Liquid Glass vinyl LP
 * (used when Moderate Glass is active or without a captured background), picking up live
 * [uEnvColor] reflections and studio rim lights plus optional Bronze / Silver / Gold medal rings.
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
uniform float3 uEnvColor;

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
    float3 vRgb = (vAlpha > 0.004) ? (float3(vAlb.rgb) / vAlpha) : float3(0.90, 0.94, 0.99);
    float3 vnTex = float3(uVinylNormal.eval(uv).rgb) * 2.0 - 1.0;
    vnTex.y = -vnTex.y;
    float2 vnRot = float2(vnTex.x * c - vnTex.y * s, vnTex.x * s + vnTex.y * c);
    float3 N = normalize(float3(vnRot.x * 1.45, vnRot.y * 1.45, max(vnTex.z, 0.25)));

    float3 L1 = normalize(float3(-0.52 + uLightTilt.x, -0.62 + uLightTilt.y, 1.0));
    float3 L2 = normalize(float3(0.58 + uLightTilt.x * 0.6, 0.48 + uLightTilt.y * 0.6, 0.95));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);

    float diff = 0.72 + 0.28 * max(dot(N, L1), 0.0);
    float spec1 = pow(max(dot(N, H1), 0.0), 54.0) * 0.42;
    float spec2 = pow(max(dot(N, H2), 0.0), 34.0) * 0.22;

    float2 lightAxis = normalize(float2(0.76 - uLightTilt.x * 0.55, -0.65 - uLightTilt.y * 0.55));
    float2 safeP = (r > 0.001) ? (p / r) : float2(1.0, 0.0);
    float radialCos = dot(safeP, lightAxis);
    float grooveZone = smoothstep(0.35, 0.43, r) * (1.0 - smoothstep(0.88, 0.92, r));
    float bowtie = pow(abs(radialCos), 5.0) * grooveZone;

    // Subtle desaturated spectral diffraction along anisotropic highlight wings
    float prismPhase = atan(p.y, p.x) * 2.0 + radialCos * 4.5 + r * 6.0;
    float3 prismCol = mix(
        float3(0.86, 0.90, 0.96),
        float3(
            0.55 + 0.45 * cos(prismPhase),
            0.55 + 0.45 * cos(prismPhase - 2.094),
            0.55 + 0.45 * cos(prismPhase - 4.188)
        ),
        0.52
    );
    float prismAmp = (uIsDark > 0.5) ? 0.060 : 0.140;

    // Optical crystal Fresnel + environment reflection + beveled depth band + bright rim hairline
    float outerBand = smoothstep(0.84, 0.992, r);
    float rimFresnel = clamp(0.05 + 0.95 * pow(outerBand, 2.6), 0.0, 1.0);
    float darkEdge = smoothstep(0.89, 0.968, r) * (1.0 - smoothstep(0.968, 0.986, r));
    float rimHairline = smoothstep(0.972, 0.992, r) * (1.0 - smoothstep(0.992, 1.000, r));
    float labelEdge = smoothstep(0.340, 0.356, r) * (1.0 - smoothstep(0.356, 0.384, r));

    float envSweep = 0.5 + 0.5 * dot(safeP, normalize(float2(-0.45 + uLightTilt.x, -0.75 + uLightTilt.y)));
    float3 envRefl = mix(uEnvColor * (uIsDark > 0.5 ? 1.15 : 0.85), float3(0.92, 0.96, 1.0), envSweep * 0.55);
    float3 clearTint = mix(uEnvColor * (uIsDark > 0.5 ? 0.55 : 0.35), vRgb * diff, clamp(vAlpha * 1.4, 0.15, 0.72));

    float3 vinylCol = mix(clearTint, envRefl, clamp(rimFresnel * 0.62 + 0.16, 0.0, 0.78))
        + prismCol * (bowtie * prismAmp)
        + float3(0.97, 0.99, 1.0) * (spec1 + spec2 + bowtie * 0.24 + rimHairline * 0.62 + labelEdge * 0.32);
    vinylCol *= (1.0 - darkEdge * (uIsDark > 0.5 ? 0.36 : 0.24));

    float bodyMask = smoothstep(0.335, 0.350, r);
    float vinylAlpha = clamp(
        (0.14 + vAlpha * 0.42 + rimFresnel * 0.42 + rimHairline * 0.45 + labelEdge * 0.30 + (spec1 + spec2 + bowtie * 0.35) * 0.52) * bodyMask,
        0.0,
        0.88
    );

    float hasRing = step(0.5, uRingMode);
    float innerShadow = smoothstep(0.884, 0.896, r) * (1.0 - smoothstep(0.896, 0.902, r));
    vinylCol *= mix(1.0, 1.0 - 0.55 * innerShadow, hasRing);

    float3 outCol = clamp(vinylCol, 0.0, 1.0);
    float rAlpha = 0.0;
    if (hasRing > 0.5 && r > 0.892) {
        half4 rAlb = uRingAlbedo.eval(uv);
        rAlpha = float(rAlb.a);
        if (rAlpha > 0.004) {
            float3 rnTex = float3(uRingNormal.eval(uv).rgb) * 2.0 - 1.0;
            rnTex.y = -rnTex.y;
            float2 rnRot = float2(rnTex.x * c - rnTex.y * s, rnTex.x * s + rnTex.y * c);
            float3 Nr = normalize(float3(rnRot.x * 1.15, rnRot.y * 1.15, max(rnTex.z, 0.35)));

            float rDiff = 0.66 + 0.24 * max(dot(Nr, L1), 0.0) + 0.10 * max(dot(Nr, L2), 0.0);
            float specExp = (uRingMode > 2.5) ? 56.0 : ((uRingMode > 1.5) ? 38.0 : 32.0);
            float specAmp = (uRingMode > 2.5) ? 0.42 : ((uRingMode > 1.5) ? 0.24 : 0.22);
            float rSpec1 = pow(max(dot(Nr, H1), 0.0), specExp) * specAmp;
            float rSpec2 = pow(max(dot(Nr, H2), 0.0), 30.0) * ((uRingMode > 2.5) ? 0.22 : 0.12);

            float ringAngle = atan(p.y, p.x);
            float anisoPhase = ringAngle - (0.62 - uLightTilt.x * 0.85 + uLightTilt.y * 0.45);
            float anisoBand = 0.5 + 0.5 * cos(2.0 * anisoPhase);
            float anisoTight = pow(anisoBand, (uRingMode > 2.5) ? 3.5 : 2.4);

            float3 baseMetal = float3(rAlb.rgb) / max(rAlpha, 0.004);
            float3 specTint = (uRingMode > 2.5)
                ? float3(1.00, 0.92, 0.62)
                : ((uRingMode > 1.5) ? float3(0.95, 0.97, 1.00) : float3(0.95, 0.72, 0.52));
            float3 anisoBoost = specTint * anisoTight * ((uRingMode > 2.5) ? 0.22 : ((uRingMode > 1.5) ? 0.13 : 0.12));

            if (uRingMode > 2.5) {
                float goldGlint = pow(max(0.0, 1.0 - abs(dot(safeP, normalize(float2(-0.65, 0.75))) - uLightTilt.x * 0.4)), 5.0);
                baseMetal = mix(baseMetal, float3(0.98, 0.82, 0.36), 0.18) + float3(0.10, 0.08, 0.02) * goldGlint;
            }
            float3 ringCol = clamp(baseMetal * rDiff + anisoBoost + specTint * (rSpec1 + rSpec2), 0.0, 1.0);
            outCol = mix(outCol, ringCol, rAlpha);
        }
    }

    float edgeAa = 1.0 - smoothstep(0.992, 1.000, r);
    float discAlpha = clamp(mix(vinylAlpha, 1.0, rAlpha) * edgeAa, 0.0, 1.0);
    return half4(outCol * discAlpha, discAlpha);
}
"""

/**
 * Refracting Liquid Glass vinyl shader that warps [u_bg] with Snell's Law curved bevel
 * refraction, RGB chromatic dispersion, live environment reflections shifted by device tilt,
 * translucent groove etch (letting live water waves show through), and medal rings.
 */
@Language("AGSL")
const val VINYL_DISC_REFRACT_AGSL_SHADER = """
uniform shader uVinylAlbedo;
uniform shader uVinylNormal;
uniform shader uRingAlbedo;
uniform shader uRingNormal;
uniform float2 u_resolution;
uniform float2 uCenter;
uniform float uRadius;
uniform float uTexSize;
uniform float uAngleRad;
uniform float2 uLightTilt;
uniform float uRingMode;
uniform float uIsDark;
uniform shader u_bg;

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
    float3 vRgb = (vAlpha > 0.004) ? (float3(vAlb.rgb) / vAlpha) : float3(0.92, 0.96, 1.00);
    float3 vnTex = float3(uVinylNormal.eval(uv).rgb) * 2.0 - 1.0;
    vnTex.y = -vnTex.y;
    float2 vnRot = float2(vnTex.x * c - vnTex.y * s, vnTex.x * s + vnTex.y * c);
    float3 N = normalize(float3(vnRot.x * 1.45, vnRot.y * 1.45, max(vnTex.z, 0.25)));

    float3 L1 = normalize(float3(-0.52 + uLightTilt.x, -0.62 + uLightTilt.y, 1.0));
    float3 L2 = normalize(float3(0.58 + uLightTilt.x * 0.6, 0.48 + uLightTilt.y * 0.6, 0.95));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);

    float diff = 0.72 + 0.28 * max(dot(N, L1), 0.0);
    float spec1 = pow(max(dot(N, H1), 0.0), 54.0) * 0.42;
    float spec2 = pow(max(dot(N, H2), 0.0), 34.0) * 0.22;

    float2 lightAxis = normalize(float2(0.76 - uLightTilt.x * 0.55, -0.65 - uLightTilt.y * 0.55));
    float2 safeP = (r > 0.001) ? (p / r) : float2(1.0, 0.0);
    float radialCos = dot(safeP, lightAxis);
    float grooveZone = smoothstep(0.35, 0.43, r) * (1.0 - smoothstep(0.88, 0.92, r));
    float bowtie = pow(abs(radialCos), 5.0) * grooveZone;

    // Snell's Law curved edge refraction at outer bezel (r = 0.84..1.00) and inner label collar (r = 0.34..0.42)
    float outerBand = clamp((r - 0.84) / 0.16, 0.0, 1.0);
    float outerSinI = outerBand * outerBand;
    float outerRefr = -tan(asin(clamp(outerSinI / 1.48, -1.0, 1.0)) - asin(clamp(outerSinI, -1.0, 1.0)));

    float innerBand = clamp((0.42 - r) / 0.08, 0.0, 1.0) * step(0.34, r);
    float innerSinI = innerBand * innerBand;
    float innerRefr = -tan(asin(clamp(innerSinI / 1.45, -1.0, 1.0)) - asin(clamp(innerSinI, -1.0, 1.0)));

    float2 snellDisp = safeP * ((-outerRefr * rSafe * 0.16) + (innerRefr * rSafe * 0.10));
    float2 grooveBend = float2(N.x, N.y) * (16.0 * grooveZone + 3.5);
    float2 lensBend = safeP * (0.36 - 0.72 * r) * 9.0;
    float2 disp = snellDisp + grooveBend + lensBend;

    float2 maxCoord = max(u_resolution - float2(1.0), float2(1.0));
    float2 bgR = clamp(fragCoord + disp * 1.030, float2(1.0), maxCoord);
    float2 bgG = clamp(fragCoord + disp, float2(1.0), maxCoord);
    float2 bgB = clamp(fragCoord + disp * 0.970, float2(1.0), maxCoord);
    float3 refracted = float3(
        float(u_bg.eval(bgR).r),
        float(u_bg.eval(bgG).g),
        float(u_bg.eval(bgB).b)
    );

    // Live environment reflection mirrored across the curved crystal surface and shifted by tilt
    float2 reflCoord = clamp(
        uCenter - p * rSafe * 0.85 + uLightTilt * (rSafe * 0.45),
        float2(1.0),
        maxCoord
    );
    float3 envSample = float3(u_bg.eval(reflCoord).rgb);
    float fresnel = clamp(0.10 + 0.34 * pow(outerBand, 2.2) + 0.18 * pow(innerBand, 2.0), 0.10, 0.44);

    float prismPhase = atan(p.y, p.x) * 2.0 + radialCos * 4.5 + r * 6.0;
    float3 prismCol = mix(
        float3(0.86, 0.90, 0.96),
        float3(
            0.55 + 0.45 * cos(prismPhase),
            0.55 + 0.45 * cos(prismPhase - 2.094),
            0.55 + 0.45 * cos(prismPhase - 4.188)
        ),
        0.52
    );
    float prismAmp = (uIsDark > 0.5) ? 0.060 : 0.140;

    float darkEdge = smoothstep(0.90, 0.972, r) * (1.0 - smoothstep(0.972, 0.986, r));
    float rimHairline = smoothstep(0.975, 0.992, r) * (1.0 - smoothstep(0.992, 1.000, r));
    float labelEdge = smoothstep(0.340, 0.356, r) * (1.0 - smoothstep(0.356, 0.384, r));

    // Optical crystal attenuation + subtle groove etch without milky white blowout
    float3 crystalBase = refracted * mix(float3(0.97, 0.985, 1.0), float3(0.94, 0.96, 1.0), outerBand);
    crystalBase = mix(crystalBase, envSample, fresnel * 0.65);
    float etchWeight = clamp(vAlpha * mix(0.22, 0.16, uIsDark), 0.04, 0.18);
    float3 glassSurface = mix(crystalBase, vRgb * diff, etchWeight);
    glassSurface *= (1.0 - darkEdge * (uIsDark > 0.5 ? 0.34 : 0.22));

    float3 glassCol = glassSurface
        + prismCol * (bowtie * prismAmp)
        + float3(0.97, 0.99, 1.0) * (spec1 + spec2 + bowtie * 0.22 + rimHairline * 0.56 + labelEdge * 0.28);

    float hasRing = step(0.5, uRingMode);
    float innerShadow = smoothstep(0.884, 0.896, r) * (1.0 - smoothstep(0.896, 0.902, r));
    glassCol *= mix(1.0, 1.0 - 0.55 * innerShadow, hasRing);

    float3 outCol = clamp(glassCol, 0.0, 1.0);
    float rAlpha = 0.0;
    if (hasRing > 0.5 && r > 0.892) {
        half4 rAlb = uRingAlbedo.eval(uv);
        rAlpha = float(rAlb.a);
        if (rAlpha > 0.004) {
            float3 rnTex = float3(uRingNormal.eval(uv).rgb) * 2.0 - 1.0;
            rnTex.y = -rnTex.y;
            float2 rnRot = float2(rnTex.x * c - rnTex.y * s, rnTex.x * s + rnTex.y * c);
            float3 Nr = normalize(float3(rnRot.x * 1.15, rnRot.y * 1.15, max(rnTex.z, 0.35)));

            float rDiff = 0.66 + 0.24 * max(dot(Nr, L1), 0.0) + 0.10 * max(dot(Nr, L2), 0.0);
            float specExp = (uRingMode > 2.5) ? 56.0 : ((uRingMode > 1.5) ? 38.0 : 32.0);
            float specAmp = (uRingMode > 2.5) ? 0.42 : ((uRingMode > 1.5) ? 0.24 : 0.22);
            float rSpec1 = pow(max(dot(Nr, H1), 0.0), specExp) * specAmp;
            float rSpec2 = pow(max(dot(Nr, H2), 0.0), 30.0) * ((uRingMode > 2.5) ? 0.22 : 0.12);

            float ringAngle = atan(p.y, p.x);
            float anisoPhase = ringAngle - (0.62 - uLightTilt.x * 0.85 + uLightTilt.y * 0.45);
            float anisoBand = 0.5 + 0.5 * cos(2.0 * anisoPhase);
            float anisoTight = pow(anisoBand, (uRingMode > 2.5) ? 3.5 : 2.4);

            float3 baseMetal = float3(rAlb.rgb) / max(rAlpha, 0.004);
            float3 specTint = (uRingMode > 2.5)
                ? float3(1.00, 0.92, 0.62)
                : ((uRingMode > 1.5) ? float3(0.95, 0.97, 1.00) : float3(0.95, 0.72, 0.52));
            float3 anisoBoost = specTint * anisoTight * ((uRingMode > 2.5) ? 0.22 : ((uRingMode > 1.5) ? 0.13 : 0.12));

            if (uRingMode > 2.5) {
                float goldGlint = pow(max(0.0, 1.0 - abs(dot(safeP, normalize(float2(-0.65, 0.75))) - uLightTilt.x * 0.4)), 5.0);
                baseMetal = mix(baseMetal, float3(0.98, 0.82, 0.36), 0.18) + float3(0.10, 0.08, 0.02) * goldGlint;
            }
            float3 ringCol = clamp(baseMetal * rDiff + anisoBoost + specTint * (rSpec1 + rSpec2), 0.0, 1.0);
            outCol = mix(outCol, ringCol, rAlpha);
        }
    }

    float edgeAa = 1.0 - smoothstep(0.992, 1.000, r);
    float bodyMask = smoothstep(0.335, 0.350, r);
    // Semi-transparent interior lets live water ripples shine straight through the refracting glass disc
    float rimBevel = max(outerBand, innerBand);
    float interiorAlpha = clamp(
        0.32 + vAlpha * 0.24 + rimBevel * 0.44 + fresnel * 0.34 + (spec1 + spec2 + rimHairline) * 0.48,
        0.28,
        0.92
    );
    float discAlpha = clamp(mix(interiorAlpha * bodyMask, 1.0, rAlpha) * edgeAa, 0.0, 1.0);
    return half4(outCol * discAlpha, discAlpha);
}
"""

internal fun DrawScope.drawFallbackVinylSpindle(
    spindleBitmap: ImageBitmap?,
    platterCenter: Offset,
    spindleOuterRadius: Float,
    lightTilt: Offset,
) {
    if (spindleOuterRadius <= 1f) return
    // Cast bottom-right drop shadow away from the top-left key light L1
    val shOffset = Offset(
        x = spindleOuterRadius * (0.065f - lightTilt.x * 0.035f),
        y = spindleOuterRadius * (0.075f - lightTilt.y * 0.035f),
    )
    drawCircle(
        color = Color.Black.copy(alpha = 0.42f),
        radius = spindleOuterRadius * 0.39f,
        center = platterCenter + shOffset,
    )
    if (spindleBitmap != null) {
        val left = (platterCenter.x - spindleOuterRadius).roundToInt()
        val top = (platterCenter.y - spindleOuterRadius).roundToInt()
        val diam = (spindleOuterRadius * 2f).roundToInt().coerceAtLeast(1)
        drawImage(
            image = spindleBitmap,
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(diam, diam),
            filterQuality = FilterQuality.High,
        )
    } else {
        drawCircle(
            color = Color(0xFF14161A),
            radius = spindleOuterRadius * 0.44f,
            center = platterCenter,
        )
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFFECEFF4),
                0.65f to Color(0xFFAFB7C2),
                1.0f to Color(0xFF565D68),
                center = platterCenter + Offset(-spindleOuterRadius * 0.08f, -spindleOuterRadius * 0.08f),
                radius = spindleOuterRadius * 0.34f,
            ),
            radius = spindleOuterRadius * 0.34f,
            center = platterCenter,
        )
    }
}

/**
 * Normal-mapped brushed stainless steel spindle pin + embossed center hole collar.
 */
@Language("AGSL")
const val VINYL_SPINDLE_AGSL_SHADER = """
uniform shader uSpindleAlbedo;
uniform shader uSpindleNormal;
uniform float2 uCenter;
uniform float uRadius;
uniform float uTexSize;
uniform float2 uLightTilt;

half4 main(float2 fragCoord) {
    float rSafe = max(uRadius, 1.0);
    float2 p = (fragCoord - uCenter) / rSafe;
    float r = length(p);
    if (r > 1.02) {
        return half4(0.0);
    }

    float2 uv = (clamp(p, -1.0, 1.0) * 0.5 + 0.5) * uTexSize;
    half4 alb = uSpindleAlbedo.eval(uv);
    float alpha = float(alb.a);

    float2 shOff = float2(0.065 - uLightTilt.x * 0.035, 0.075 - uLightTilt.y * 0.035);
    float shDist = length(p - shOff);
    float pinShadow = smoothstep(0.54, 0.24, shDist) * smoothstep(0.26, 0.40, r) * 0.44;

    if (alpha <= 0.004 && pinShadow <= 0.004) {
        return half4(0.0);
    }

    float3 baseCol = (alpha > 0.004) ? (float3(alb.rgb) / alpha) : float3(0.0);
    float3 nTex = float3(uSpindleNormal.eval(uv).rgb) * 2.0 - 1.0;
    nTex.y = -nTex.y;
    float3 N = normalize(float3(nTex.x * 1.15, nTex.y * 1.15, max(nTex.z, 0.25)));

    float3 L1 = normalize(float3(-0.52 + uLightTilt.x, -0.62 + uLightTilt.y, 1.0));
    float3 L2 = normalize(float3(0.58 + uLightTilt.x * 0.6, 0.48 + uLightTilt.y * 0.6, 0.95));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);

    float isMetal = 1.0 - smoothstep(0.32, 0.37, r);
    float diff = 0.68 + 0.24 * max(dot(N, L1), 0.0) + 0.08 * max(dot(N, L2), 0.0);
    float spec1 = pow(max(dot(N, H1), 0.0), mix(18.0, 56.0, isMetal)) * mix(0.14, 0.58, isMetal);
    float spec2 = pow(max(dot(N, H2), 0.0), mix(12.0, 32.0, isMetal)) * mix(0.08, 0.24, isMetal);

    float ang = atan(p.y, p.x);
    float brush = pow(0.5 + 0.5 * cos(2.0 * (ang - (0.62 - uLightTilt.x * 0.8 + uLightTilt.y * 0.4))), 3.0) * 0.16 * isMetal;

    float3 lit = clamp(baseCol * diff + float3(0.95, 0.97, 1.0) * (spec1 + spec2 + brush), 0.0, 1.0);
    float collarFade = mix(1.0, 0.28, smoothstep(0.42, 0.50, r));
    float effAlpha = alpha * collarFade;
    float outAlpha = clamp(effAlpha + (1.0 - effAlpha) * pinShadow, 0.0, 1.0);
    return half4(lit * effAlpha, outAlpha);
}
"""
