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

internal const val DISC_LABEL_RADIUS_FRAC = 0.348f
internal const val DISC_RING_INNER_FRAC = 0.348f
internal const val DISC_RING_OUTER_FRAC = 0.408f
internal const val DISC_RING_MID_FRAC = (DISC_RING_INNER_FRAC + DISC_RING_OUTER_FRAC) * 0.5f
internal const val DISC_RING_WIDTH_FRAC = DISC_RING_OUTER_FRAC - DISC_RING_INNER_FRAC

enum class DiscMedalStyle {
    GOLD,
    SILVER,
    DIAMOND,
}

fun resolveDiscMedalStyle(
    isPopular: Boolean,
    isPersonalTop: Boolean,
): DiscMedalStyle? = when {
    isPopular && isPersonalTop -> DiscMedalStyle.DIAMOND
    isPersonalTop -> DiscMedalStyle.SILVER
    isPopular -> DiscMedalStyle.GOLD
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
    if (upper.length <= maxChars) return upper
    var endIdx = (maxChars - 1).coerceAtLeast(1)
    if (endIdx < upper.length && Character.isLowSurrogate(upper[endIdx]) && endIdx > 1) {
        endIdx -= 1
    } else if (endIdx > 0 && Character.isHighSurrogate(upper[endIdx - 1])) {
        endIdx -= 1
    }
    return upper.substring(0, endIdx).trimEnd() + "…"
}

internal fun medalRingBaseColor(style: DiscMedalStyle): Color = when (style) {
    DiscMedalStyle.GOLD -> Color(0xFFE3B84F)
    DiscMedalStyle.SILVER -> Color(0xFFA8B0B8)
    DiscMedalStyle.DIAMOND -> Color(0xFFDCEBFF)
}

internal fun medalEngravingInkColor(style: DiscMedalStyle): Color = when (style) {
    DiscMedalStyle.GOLD -> Color(0xFF3E2605)
    DiscMedalStyle.SILVER -> Color(0xFF232830)
    DiscMedalStyle.DIAMOND -> Color(0xFFF2F8FF)
}

/**
 * Resolves `(inkColor, reliefColor)` for vinyl rim engraving: Diamond uses crisp white ink on dark
 * backgrounds and black ink on light backgrounds; Gold/Silver use engraved metallic contrast ink.
 */
internal fun resolveEngravingPalette(
    medalStyle: DiscMedalStyle,
    isDark: Boolean,
    @Suppress("UNUSED_PARAMETER") envColor: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") envSecondaryColor: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") coverWhiteness: Float = 0f,
): Pair<Color, Color> {
    if (medalStyle == DiscMedalStyle.DIAMOND) {
        return if (isDark) {
            Color(0xFFF8FAFF).copy(alpha = 0.96f) to Color.Black.copy(alpha = 0.56f)
        } else {
            Color(0xFF0E1014).copy(alpha = 0.94f) to Color.White.copy(alpha = 0.48f)
        }
    }
    val ink = when {
        medalStyle == DiscMedalStyle.SILVER && isDark -> Color(0xFF1A2029).copy(alpha = 0.90f)
        else -> medalEngravingInkColor(medalStyle).copy(alpha = 0.88f)
    }
    val relief = if (medalStyle == DiscMedalStyle.SILVER && isDark) {
        Color.White.copy(alpha = 0.44f)
    } else {
        Color.White.copy(alpha = 0.36f)
    }
    return ink to relief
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
    DiscMedalStyle.DIAMOND -> Brush.linearGradient(
        0.00f to Color(0xFFA6C4E0),
        0.26f to Color(0xFFFFFFFF),
        0.52f to Color(0xFFDDEAF7),
        0.78f to Color(0xFFF6FAFF),
        1.00f to Color(0xFF95B6D6),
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
    envSecondaryColor: Color = envColor,
    isDark: Boolean = true,
    whiteRainbow: Float = 0f,
) {
    if (platterRadius <= 1f) return
    val left = (platterCenter.x - platterRadius).roundToInt()
    val top = (platterCenter.y - platterRadius).roundToInt()
    val diameter = (platterRadius * 2f).roundToInt().coerceAtLeast(1)
    val dstOffset = IntOffset(left, top)
    val dstSize = IntSize(diameter, diameter)

    // Subtle body depth tint picking up current environment accent (smoked obsidian in light theme)
    drawCircle(
        brush = if (isDark) {
            Brush.radialGradient(
                0.00f to Color.Transparent,
                0.35f to Color.Transparent,
                0.36f to envColor.copy(alpha = 0.14f),
                0.88f to envSecondaryColor.copy(alpha = 0.08f),
                0.97f to Color.Black.copy(alpha = 0.16f),
                1.00f to Color.Transparent,
                center = platterCenter,
                radius = platterRadius,
            )
        } else {
            Brush.radialGradient(
                0.00f to Color.Transparent,
                0.35f to Color.Transparent,
                0.36f to Color(0xFF040507).copy(alpha = 0.80f),
                0.86f to Color(0xFF040507).copy(alpha = 0.84f),
                0.97f to Color.Black.copy(alpha = 0.88f),
                1.00f to Color.Transparent,
                center = platterCenter,
                radius = platterRadius,
            )
        },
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
                alpha = if (isDark) 0.72f else 0.12f,
            )
        } else {
            drawCircle(
                color = if (isDark) envColor.copy(alpha = 0.16f) else Color(0xFF040507).copy(alpha = 0.80f),
                radius = platterRadius,
                center = platterCenter,
            )
        }
    }

    // Screen-space multi-light anisotropic groove sheen picking up environment primary/secondary colors
    val shift = ((lightTilt.x - lightTilt.y) * 0.08f).coerceIn(-0.08f, 0.08f)
    val keyHighlight = Color.White.copy(alpha = if (isDark) 0.14f else 0.14f)
    val primHighlight = envColor.copy(alpha = if (isDark) 0.18f else 0.28f)
    val secHighlight = envSecondaryColor.copy(alpha = if (isDark) 0.15f else 0.22f)
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            (0.08f + shift).coerceIn(0.01f, 0.99f) to keyHighlight,
            (0.14f + shift).coerceIn(0.015f, 0.99f) to primHighlight,
            (0.22f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            0.50f to Color.Transparent,
            (0.58f + shift).coerceIn(0.01f, 0.99f) to primHighlight,
            (0.64f + shift).coerceIn(0.015f, 0.99f) to secHighlight,
            (0.72f + shift).coerceIn(0.02f, 0.99f) to Color.Transparent,
            1.00f to Color.Transparent,
            center = platterCenter,
        ),
        radius = platterRadius * 0.985f,
        center = platterCenter,
    )
    if (whiteRainbow > 0.01f && isDark) {
        val wr = whiteRainbow.coerceIn(0f, 1f)
        val prismPhase = ((lightTilt.x - lightTilt.y) * 0.14f).coerceIn(-0.18f, 0.18f)
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to Color(0xFF67E8F9).copy(alpha = 0.24f * wr),
                (0.18f + prismPhase).coerceIn(0.02f, 0.96f) to Color(0xFFA78BFA).copy(alpha = 0.28f * wr),
                (0.36f + prismPhase).coerceIn(0.04f, 0.96f) to Color(0xFFF472B6).copy(alpha = 0.26f * wr),
                (0.54f + prismPhase).coerceIn(0.06f, 0.96f) to Color(0xFFFDE047).copy(alpha = 0.22f * wr),
                (0.76f + prismPhase).coerceIn(0.08f, 0.96f) to Color(0xFF6EE7B7).copy(alpha = 0.25f * wr),
                1.00f to Color(0xFF67E8F9).copy(alpha = 0.24f * wr),
                center = platterCenter,
            ),
            radius = platterRadius * 0.985f,
            center = platterCenter,
        )
    }
    drawCircle(
        color = Color.Black.copy(alpha = if (isDark) 0.18f else 0.28f),
        radius = platterRadius * 0.992f,
        center = platterCenter,
        style = Stroke(width = (platterRadius * 0.010f).coerceAtLeast(1.0f)),
    )

    if (medalStyle != null) {
        val ringWidth = platterRadius * DISC_RING_WIDTH_FRAC
        val ringMidR = platterRadius * DISC_RING_MID_FRAC
        drawCircle(
            color = Color.Black.copy(alpha = 0.40f),
            radius = platterRadius * DISC_RING_OUTER_FRAC,
            center = platterCenter,
            style = Stroke(width = platterRadius * 0.010f),
        )
        drawCircle(
            brush = medalMetallicBrush(
                style = medalStyle,
                start = platterCenter - Offset(ringMidR, ringMidR),
                end = platterCenter + Offset(ringMidR, ringMidR),
            ),
            radius = ringMidR,
            center = platterCenter,
            alpha = if (medalStyle == DiscMedalStyle.DIAMOND) 0.46f else 1.0f,
            style = Stroke(width = ringWidth),
        )
        val specColor = when (medalStyle) {
            DiscMedalStyle.GOLD -> Color(0xFFFFF2B8).copy(alpha = 0.32f)
            DiscMedalStyle.SILVER -> Color(0xFFFFFFFF).copy(alpha = 0.22f)
            DiscMedalStyle.DIAMOND -> Color(0xFFF2F8FF).copy(alpha = if (isDark) 0.22f else 0.38f)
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
            radius = ringMidR,
            center = platterCenter,
            style = Stroke(width = ringWidth),
        )
        if (medalStyle == DiscMedalStyle.DIAMOND) {
            val firePhase = ((lightTilt.x - lightTilt.y) * 0.14f).coerceIn(-0.18f, 0.18f)
            val fireGain = if (isDark) 0.65f else 1.0f
            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    (0.10f + firePhase).coerceIn(0.02f, 0.96f) to envColor.copy(alpha = 0.22f * fireGain),
                    (0.20f + firePhase).coerceIn(0.03f, 0.96f) to Color(0xFF93C5FD).copy(alpha = 0.14f * fireGain),
                    (0.30f + firePhase).coerceIn(0.05f, 0.96f) to Color(0xFFC4B5FD).copy(alpha = 0.14f * fireGain),
                    (0.42f + firePhase).coerceIn(0.06f, 0.96f) to Color.Transparent,
                    (0.58f + firePhase).coerceIn(0.08f, 0.96f) to envSecondaryColor.copy(alpha = 0.20f * fireGain),
                    (0.68f + firePhase).coerceIn(0.09f, 0.96f) to Color(0xFFFDE68A).copy(alpha = 0.12f * fireGain),
                    (0.78f + firePhase).coerceIn(0.11f, 0.96f) to Color(0xFF99F6E4).copy(alpha = 0.14f * fireGain),
                    1.00f to Color.Transparent,
                    center = platterCenter,
                ),
                radius = ringMidR,
                center = platterCenter,
                style = Stroke(width = ringWidth),
            )
        }
    }
}

/**
 * Single-pass AGSL / SkSL fragment shader rendering a translucent frosted glass vinyl LP
 * (used when Moderate Glass is active or without a captured background), computing 3 light sources
 * reacting to live cover primary/secondary colors and tilt, plus optional Gold / Silver / Liquid Sapphire Lens rings.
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
uniform float3 uEnvSecondary;
uniform float uWhiteRainbow;

half4 main(float2 fragCoord) {
    float rSafe = max(uRadius, 1.0);
    float2 p = (fragCoord - uCenter) / rSafe;
    float r2 = dot(p, p);
    if (r2 > 1.010025 || r2 < 0.110224) {
        return half4(0.0);
    }
    float r = sqrt(r2);

    float hasRing = step(0.5, uRingMode);
    float grooveStart = mix(0.348, 0.408, hasRing);

    float c = cos(uAngleRad);
    float s = sin(uAngleRad);
    float2 pRot = float2(p.x * c + p.y * s, -p.x * s + p.y * c);
    float2 safePRot = (r > 0.001) ? (pRot / r) : float2(1.0, 0.0);
    float grooveU = (r >= grooveStart && r <= 1.0)
        ? mix(0.352, 0.96, clamp((r - grooveStart) / (1.0 - grooveStart), 0.0, 1.0))
        : r;
    float2 uv = (mix(pRot, safePRot * grooveU, hasRing) * 0.5 + 0.5) * uTexSize;

    half4 vAlb = uVinylAlbedo.eval(uv);
    float vAlpha = float(vAlb.a);
    float3 vRgb = (vAlpha > 0.004) ? (float3(vAlb.rgb) / vAlpha) : float3(0.90, 0.94, 0.99);
    float3 vnTex = float3(uVinylNormal.eval(uv).rgb) * 2.0 - 1.0;
    vnTex.y = -vnTex.y;
    float2 vnRot = float2(vnTex.x * c - vnTex.y * s, vnTex.x * s + vnTex.y * c);
    float3 N = normalize(float3(vnRot.x * 1.45, vnRot.y * 1.45, max(vnTex.z, 0.25)));

    float3 L1 = normalize(float3(-0.48 + uLightTilt.x * 1.15, -0.66 + uLightTilt.y * 1.15, 1.05));
    float3 L2 = normalize(float3(0.66 - uLightTilt.x * 0.85, 0.52 - uLightTilt.y * 0.85, 0.78));
    float3 L3 = normalize(float3(0.54 + uLightTilt.x * 0.70, -0.68 + uLightTilt.y * 0.70, 0.82));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);
    float3 H3 = normalize(L3 + V);

    float3 colKey = mix(float3(0.96, 0.98, 1.0), uEnvColor, 0.14);
    float3 colEnv1 = uEnvColor;
    float3 colEnv2 = uEnvSecondary;

    float diff = 0.68 + 0.22 * max(dot(N, L1), 0.0) + 0.10 * max(dot(N, L2), 0.0);
    float nh1 = max(dot(N, H1), 0.0);
    float nh1_2 = nh1 * nh1;
    float nh1_4 = nh1_2 * nh1_2;
    float nh1_8 = nh1_4 * nh1_4;
    float nh1_16 = nh1_8 * nh1_8;
    float spec1 = nh1_16 * nh1_16 * nh1_16 * nh1_8 * 0.38;
    float nh2 = max(dot(N, H2), 0.0);
    float nh2_2 = nh2 * nh2;
    float nh2_4 = nh2_2 * nh2_2;
    float nh2_8 = nh2_4 * nh2_4;
    float spec2 = nh2_8 * nh2_8 * nh2_8 * nh2_4 * 0.26;
    float nh3 = max(dot(N, H3), 0.0);
    float nh3_2 = nh3 * nh3;
    float nh3_4 = nh3_2 * nh3_2;
    float nh3_8 = nh3_4 * nh3_4;
    float nh3_16 = nh3_8 * nh3_8;
    float spec3 = nh3_16 * nh3_16 * 0.22;

    float2 safeP = (r > 0.001) ? (p / r) : float2(1.0, 0.0);
    float grooveZone = smoothstep(grooveStart - 0.005, grooveStart + 0.045, r) * (1.0 - smoothstep(0.955, 0.985, r));
    float2 axis1 = normalize(float2(0.74 - uLightTilt.x * 0.55, -0.67 - uLightTilt.y * 0.55));
    float2 axis2 = normalize(float2(-0.62 + uLightTilt.x * 0.45, 0.78 + uLightTilt.y * 0.45));
    float2 axis3 = normalize(float2(-0.78 - uLightTilt.x * 0.40, -0.62 + uLightTilt.y * 0.40));
    float ak1 = abs(dot(safeP, axis1));
    float ak1_2 = ak1 * ak1;
    float anisoKey = (ak1_2 * ak1_2 * ak1) * grooveZone;
    float ak2 = abs(dot(safeP, axis2));
    float ak2_2 = ak2 * ak2;
    float anisoEnv1 = (ak2_2 * ak2_2) * grooveZone;
    float ak3 = abs(dot(safeP, axis3));
    float ak3_2 = ak3 * ak3;
    float anisoEnv2 = (ak3_2 * ak3_2) * grooveZone;

    float outerBand = smoothstep(0.84, 0.992, r);
    float ob2 = outerBand * outerBand;
    float rimFresnel = outerBand > 0.0 ? clamp(0.05 + 0.95 * (ob2 * sqrt(max(outerBand, 0.0001))), 0.0, 1.0) : 0.05;
    float darkEdge = smoothstep(0.90, 0.972, r) * (1.0 - smoothstep(0.972, 0.996, r));
    float rimMask = smoothstep(0.952, 0.990, r) * (1.0 - smoothstep(0.990, 1.000, r));
    float2 L1dir = normalize(L1.xy);
    float2 L2dir = normalize(L2.xy);
    float2 L3dir = normalize(L3.xy);
    float rp1 = max(0.0, dot(safeP, L1dir));
    float rp2 = max(0.0, dot(safeP, L2dir));
    float rp3 = max(0.0, dot(safeP, L3dir));
    float rimKey = rimMask > 0.0 ? rimMask * (rp1 * rp1 * sqrt(max(rp1, 0.0001))) : 0.0;
    float rimEnv1 = rimMask > 0.0 ? rimMask * (rp2 * rp2) : 0.0;
    float rimEnv2 = rimMask > 0.0 ? rimMask * (rp3 * rp3) : 0.0;
    float labelEdge = smoothstep(grooveStart - 0.010, grooveStart + 0.006, r) * (1.0 - smoothstep(grooveStart + 0.006, grooveStart + 0.032, r))
        * (0.45 + 0.55 * max(0.0, dot(safeP, L1dir)));

    float3 envWash = colEnv1 * (0.28 + 0.42 * max(0.0, dot(safeP, L2dir)))
        + colEnv2 * (0.24 + 0.38 * max(0.0, dot(safeP, L3dir)));
    float3 darkClearTint = mix(envWash * 0.58, vRgb * diff, clamp(vAlpha * 1.4, 0.15, 0.72));
    float3 obsidianTint = float3(0.005, 0.006, 0.008) + envWash * 0.10;
    float3 lightClearTint = mix(obsidianTint, vRgb * diff * 0.09, clamp(vAlpha * 0.50, 0.02, 0.10));
    float3 clearTint = mix(lightClearTint, darkClearTint, uIsDark);
    float3 lightSum = colKey * ((spec1 + anisoKey * 0.20 + rimKey * 0.18 + labelEdge * 0.18) * mix(0.46, 1.0, uIsDark))
        + colEnv1 * ((spec2 + anisoEnv1 * 0.24 + rimEnv1 * 0.22) * mix(0.88, 1.0, uIsDark))
        + colEnv2 * ((spec3 + anisoEnv2 * 0.20 + rimEnv2 * 0.18) * mix(0.88, 1.0, uIsDark));

    float3 darkVinylCol = mix(clearTint, envWash, clamp(rimFresnel * 0.48 + 0.14, 0.0, 0.68));
    float3 lightVinylCol = mix(clearTint, obsidianTint + envWash * 0.10, clamp(rimFresnel * 0.36 + 0.08, 0.0, 0.46));
    float3 vinylCol = mix(lightVinylCol, darkVinylCol, uIsDark)
        + lightSum * mix(0.84, 0.92, uIsDark);
    vinylCol *= (1.0 - darkEdge * mix(0.64, 0.32, uIsDark));

    float bodyMask = smoothstep(0.335, 0.350, r);
    float darkVinylAlpha = clamp(
        (0.14 + vAlpha * 0.42 + rimFresnel * 0.30 + (rimKey + rimEnv1 + rimEnv2) * 0.16 + labelEdge * 0.20 + (spec1 + spec2 + spec3 + anisoKey * 0.32) * 0.45) * bodyMask,
        0.0,
        0.88
    );
    float lightVinylAlpha = clamp(
        0.72 + vAlpha * 0.10 + rimFresnel * 0.10 + (rimKey + rimEnv1 + rimEnv2) * 0.08 + labelEdge * 0.10 + (spec1 + spec2 + spec3 + anisoKey * 0.22) * 0.18,
        0.72,
        0.90
    ) * bodyMask;
    float vinylAlpha = mix(lightVinylAlpha, darkVinylAlpha, uIsDark);
    if (uWhiteRainbow > 0.001 && uIsDark > 0.5) {
        float ang = atan(p.y, p.x);
        float phase = ang * 2.0 + r * 5.2 + uLightTilt.x * 2.4 - uLightTilt.y * 1.8;
        float3 prism = 0.56 + 0.44 * cos(phase + float3(0.0, 2.094, 4.188));
        float groovePrism = (0.36 + 0.64 * (anisoKey + anisoEnv1 * 0.8 + anisoEnv2 * 0.7)) * grooveZone;
        float rimPrism = (rimFresnel * 0.55 + rimMask * 0.45);
        float prismStrength = uWhiteRainbow * (groovePrism * 0.42 + rimPrism * 0.34);
        vinylCol = mix(vinylCol, clamp(vinylCol * 0.76 + prism * 0.48, 0.0, 1.0), clamp(prismStrength * 1.35, 0.0, 0.72));
        vinylAlpha = max(vinylAlpha, clamp((groovePrism * 0.24 + rimPrism * 0.28) * uWhiteRainbow * bodyMask, 0.0, 0.82));
    }

    float innerShadow = smoothstep(0.404, 0.412, r) * (1.0 - smoothstep(0.412, 0.424, r));
    vinylCol *= mix(1.0, 1.0 - 0.50 * innerShadow, hasRing);

    float3 outCol = clamp(vinylCol, 0.0, 1.0);
    float rAlpha = 0.0;
    if (hasRing > 0.5 && r >= 0.344 && r <= 0.412) {
        float uRing = clamp((r - 0.348) / 0.060, 0.0, 1.0);
        float rTex = mix(0.8965, 0.9987, uRing);
        float2 uvRing = (safePRot * rTex * 0.5 + 0.5) * uTexSize;
        half4 rAlb = uRingAlbedo.eval(uvRing);
        float aaIn = smoothstep(0.345, 0.351, r);
        float aaOut = 1.0 - smoothstep(0.405, 0.411, r);
        rAlpha = float(rAlb.a) * aaIn * aaOut;
        if (rAlpha > 0.004) {
            float3 rnTex = float3(uRingNormal.eval(uvRing).rgb) * 2.0 - 1.0;
            rnTex.y = -rnTex.y;
            float2 rnRot = float2(rnTex.x * c - rnTex.y * s, rnTex.x * s + rnTex.y * c);
            float3 Nr = normalize(float3(rnRot.x * 1.20, rnRot.y * 1.20, max(rnTex.z, 0.30)));

            float rDiff = 0.56 + 0.28 * max(dot(Nr, L1), 0.0) + 0.16 * max(dot(Nr, L2), 0.0);
            float rimCatch1 = 0.25 + 0.75 * max(0.0, dot(safeP, L1dir));
            float rimCatch2 = 0.20 + 0.80 * max(0.0, dot(safeP, L2dir));
            float rimCatch3 = 0.20 + 0.80 * max(0.0, dot(safeP, L3dir));

            if (uRingMode > 2.5) {
                // Tier 3 = Liquid Sapphire Lens translucent optical glass (preserves backdrop depth in single-pass AGSL)
                float3 Nd = normalize(float3(rnRot.x * 1.32, rnRot.y * 1.32, max(rnTex.z, 0.26)));
                float ndotl1 = max(dot(Nd, L1), 0.0);
                float dDiff = 0.54 + 0.30 * ndotl1 + 0.16 * max(dot(Nd, L2), 0.0);
                float frB = 1.0 - clamp(Nd.z, 0.0, 1.0);
                float fresnel = frB * frB;
                float rn1 = max(dot(Nd, H1), 0.0);
                float rn1_2 = rn1 * rn1; float rn1_4 = rn1_2 * rn1_2; float rn1_8 = rn1_4 * rn1_4; float rn1_16 = rn1_8 * rn1_8;
                float rSpec1 = rn1_16 * rn1_16 * rn1_8 * rn1_2;
                float rn2 = max(dot(Nd, H2), 0.0);
                float rn2_2 = rn2 * rn2; float rn2_4 = rn2_2 * rn2_2; float rn2_8 = rn2_4 * rn2_4; float rn2_16 = rn2_8 * rn2_8;
                float rSpec2 = rn2_16 * rn2_8 * rn2_4;
                float rn3 = max(dot(Nd, H3), 0.0);
                float rn3_2 = rn3 * rn3; float rn3_4 = rn3_2 * rn3_2; float rn3_8 = rn3_4 * rn3_4; float rn3_16 = rn3_8 * rn3_8;
                float rSpec3 = rn3_16 * rn3_8 * rn3_2;
                float ra1 = abs(dot(safeP, axis1));
                float rAniso1 = ra1 * ra1 * ra1;
                float ra2 = abs(dot(safeP, axis2));
                float rAniso2 = ra2 * ra2 * sqrt(max(ra2, 0.0001));
                float ra3 = abs(dot(safeP, axis3));
                float rAniso3 = ra3 * ra3 * sqrt(max(ra3, 0.0001));

                float lensLip = smoothstep(0.14, 0.20, uRing) * (1.0 - smoothstep(0.20, 0.28, uRing))
                    + smoothstep(0.72, 0.80, uRing) * (1.0 - smoothstep(0.80, 0.86, uRing));
                float ringCrevice = smoothstep(0.0, 0.12, uRing) * (1.0 - smoothstep(0.88, 1.0, uRing));
                float glassShade = (1.0 - ringCrevice) * 0.24 + darkEdge * 0.12;

                float3 baseCrystal = float3(rAlb.rgb) / max(float(rAlb.a), 0.004);
                float3 envGlass = mix(
                    float3(0.18, 0.24, 0.34),
                    colEnv1 * (0.42 + 0.52 * rimCatch2) + colEnv2 * (0.38 + 0.46 * rimCatch3),
                    0.58
                );
                float3 glassTint = mix(envGlass, baseCrystal * dDiff, (uIsDark > 0.5) ? 0.30 : 0.56)
                    * (0.76 + 0.24 * ringCrevice);

                float ringAngle = atan(p.y, p.x);
                float auraPhase = ringAngle * 2.0 + r * 6.0 + uAngleRad * 0.7 + (uLightTilt.x - uLightTilt.y) * 3.8 + dot(rnRot, L1.xy) * 2.2;
                float3 auraCol = mix(colEnv1, colEnv2, 0.5 + 0.5 * cos(auraPhase));
                float auraAmp = 0.24 + 0.40 * rAniso1 + 0.32 * fresnel + 0.32 * rSpec1;

                // Tame dark-theme edge & bevel highlights so Liquid Sapphire reads glassy without blowing out
                float gainFactor = mix(0.58, 0.54, uIsDark);
                float rimSoft = mix(1.0, 0.40, uIsDark);
                float3 liquidAura = auraCol * ((auraAmp * 0.36 + lensLip * 0.14 * rimSoft) * gainFactor);
                float3 diamondPrism = 0.58 + 0.42 * cos(auraPhase * 1.15 + Nd.x * 2.6 + float3(0.0, 2.094, 4.188));
                float prismMask = clamp(0.18 * fresnel * rimSoft + 0.30 * rSpec1 + 0.18 * lensLip * rimSoft + 0.12 * rAniso1, 0.0, 0.78);
                float3 prismWash = diamondPrism * (prismMask * mix(0.17, 0.17, uIsDark));
                float3 envWash = (colEnv1 * (0.24 * rAniso2 + 0.30 * rSpec2 + 0.12 * rimCatch2)
                    + colEnv2 * (0.20 * rAniso3 + 0.24 * rSpec3 + 0.10 * rimCatch3)) * (0.46 * gainFactor);
                float3 keyHighlight = colKey * ((0.20 * rAniso1 + 0.38 * rSpec1 + 0.14 * fresnel * rimCatch1 * rimSoft) * gainFactor);
                float nhKnife = max(dot(Nd, H1), 0.0);
                float knifeSpec = 0.0;
                if (nhKnife > 0.89) {
                    float nk2 = nhKnife * nhKnife; float nk4 = nk2 * nk2; float nk8 = nk4 * nk4; float nk16 = nk8 * nk8; float nk32 = nk16 * nk16;
                    knifeSpec = nk32 * nk32 * nk32 * 0.40 * rimSoft;
                }
                float3 knifeEdge = colKey * ((lensLip * 0.12 * rimCatch1 * rimSoft + knifeSpec) * mix(0.72, 0.48, uIsDark));

                float3 lightTotal = liquidAura + prismWash + envWash + keyHighlight + knifeEdge;
                float lightMag = max(lightTotal.r, max(lightTotal.g, lightTotal.b));
                float glassAlpha = clamp(0.16 + glassShade * 0.45 + lensLip * 0.08 * rimSoft + (uIsDark > 0.5 ? 0.0 : 0.10), 0.14, 0.54);
                float crystalAlpha = clamp(rAlpha * clamp(glassAlpha + lightMag * 0.60, 0.18, 0.88), 0.0, 0.90);
                float3 diamondCol = clamp((glassTint * glassAlpha + lightTotal) / max(crystalAlpha, 0.18), 0.0, 1.0);
                float crystalMask = aaIn * aaOut * float(rAlb.a);
                rAlpha = mix(rAlpha, crystalAlpha, step(0.01, crystalMask));
                outCol = mix(outCol, diamondCol, crystalMask);
            } else {
                // Tier 1 = Gold (uRingMode <= 1.5), Tier 2 = Silver (1.5 < uRingMode <= 2.5)
                float isSilver = step(1.5, uRingMode);
                float specExp = mix(46.0, 38.0, isSilver);
                float specAmp = mix(0.34, 0.26, isSilver);
                float rSpec1 = pow(max(dot(Nr, H1), 0.0), specExp) * specAmp;
                float rSpec2 = pow(max(dot(Nr, H2), 0.0), 28.0) * 0.20;
                float rSpec3 = pow(max(dot(Nr, H3), 0.0), 26.0) * 0.16;

                float ringAngle = atan(p.y, p.x);
                float anisoPhase = ringAngle - (0.62 - uLightTilt.x * 0.85 + uLightTilt.y * 0.45);
                float anisoTight = pow(0.5 + 0.5 * cos(2.0 * anisoPhase), 2.4);

                float3 baseMetal = float3(rAlb.rgb) / max(float(rAlb.a), 0.004);
                float3 specTint = mix(float3(1.00, 0.90, 0.56), float3(0.95, 0.97, 1.00), isSilver);
                float3 anisoBoost = specTint * anisoTight * mix(0.18, 0.14, isSilver);
                float3 envRefl = (colEnv1 * (0.18 * rimCatch2 + 0.28 * rSpec2)
                    + colEnv2 * (0.15 * rimCatch3 + 0.24 * rSpec3)) * mix(0.65, 0.90, isSilver);
                float3 ringCol = clamp(baseMetal * rDiff + anisoBoost + specTint * (rSpec1 + rSpec2 * 0.6) + colKey * (rSpec1 * 0.25) + envRefl, 0.0, 1.0);
                outCol = mix(outCol, ringCol, rAlpha);
            }
        }
    }

    float edgeAa = 1.0 - smoothstep(0.992, 1.000, r);
    float discAlpha = clamp(mix(vinylAlpha, 1.0, rAlpha) * edgeAa, 0.0, 1.0);
    return half4(outCol * discAlpha, discAlpha);
}
"""

/**
 * Pure frosted glass vinyl shader over hardware-blurred [u_bg] with 3 physically-motivated
 * light sources (neutral studio key + two environment/cover color lights sampled from the
 * surrounding blurred canvas and reactive to device tilt), groove normal speculars, and medal rings.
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
uniform float3 uEnvPrimary;
uniform float3 uEnvSecondary;
uniform float uWhiteRainbow;
uniform shader u_bg;

half4 main(float2 fragCoord) {
    float rSafe = max(uRadius, 1.0);
    float2 p = (fragCoord - uCenter) / rSafe;
    float r = length(p);
    if (r > 1.005) {
        return half4(0.0);
    }

    float hasRing = step(0.5, uRingMode);
    float grooveStart = mix(0.348, 0.408, hasRing);

    float c = cos(uAngleRad);
    float s = sin(uAngleRad);
    float2 pRot = float2(p.x * c + p.y * s, -p.x * s + p.y * c);
    float2 safePRot = (r > 0.001) ? (pRot / r) : float2(1.0, 0.0);
    float grooveU = (r >= grooveStart && r <= 1.0)
        ? mix(0.352, 0.96, clamp((r - grooveStart) / (1.0 - grooveStart), 0.0, 1.0))
        : r;
    float2 uv = (mix(pRot, safePRot * grooveU, hasRing) * 0.5 + 0.5) * uTexSize;

    half4 vAlb = uVinylAlbedo.eval(uv);
    float vAlpha = float(vAlb.a);
    float3 vRgb = (vAlpha > 0.004) ? (float3(vAlb.rgb) / vAlpha) : float3(0.92, 0.96, 1.00);
    float3 vnTex = float3(uVinylNormal.eval(uv).rgb) * 2.0 - 1.0;
    vnTex.y = -vnTex.y;
    float2 vnRot = float2(vnTex.x * c - vnTex.y * s, vnTex.x * s + vnTex.y * c);
    float3 N = normalize(float3(vnRot.x * 1.45, vnRot.y * 1.45, max(vnTex.z, 0.25)));

    float2 maxCoord = max(u_resolution - float2(1.0), float2(1.0));
    float3 blurredBg = float3(u_bg.eval(clamp(fragCoord, float2(1.0), maxCoord)).rgb);

    // Sample live blurred background around disc perimeter so lighting reacts directly to surrounding colors
    float2 probeA = clamp(uCenter + float2(-0.78, -0.62) * rSafe, float2(1.0), maxCoord);
    float2 probeB = clamp(uCenter + float2(0.78, 0.56) * rSafe, float2(1.0), maxCoord);
    float2 probeC = clamp(uCenter + float2(0.55, -0.82) * rSafe, float2(1.0), maxCoord);
    float3 envA = float3(u_bg.eval(probeA).rgb);
    float3 envB = float3(u_bg.eval(probeB).rgb);
    float3 envC = float3(u_bg.eval(probeC).rgb);

    float3 L1 = normalize(float3(-0.48 + uLightTilt.x * 1.15, -0.66 + uLightTilt.y * 1.15, 1.05));
    float3 L2 = normalize(float3(0.66 - uLightTilt.x * 0.85, 0.52 - uLightTilt.y * 0.85, 0.78));
    float3 L3 = normalize(float3(0.54 + uLightTilt.x * 0.70, -0.68 + uLightTilt.y * 0.70, 0.82));
    float3 V = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);
    float3 H3 = normalize(L3 + V);

    float3 colKey = mix(float3(0.96, 0.98, 1.0), mix(envA, uEnvPrimary, 0.35), 0.16);
    float3 colEnv1 = mix(uEnvPrimary, clamp(envB * 1.35 + uEnvPrimary * 0.25, 0.0, 1.0), 0.55);
    float3 colEnv2 = mix(uEnvSecondary, clamp(envC * 1.35 + uEnvSecondary * 0.25, 0.0, 1.0), 0.55);

    float diff = 0.68 + 0.22 * max(dot(N, L1), 0.0) + 0.10 * max(dot(N, L2), 0.0);
    float nh1 = max(dot(N, H1), 0.0);
    float nh1_2 = nh1 * nh1;
    float nh1_4 = nh1_2 * nh1_2;
    float nh1_8 = nh1_4 * nh1_4;
    float nh1_16 = nh1_8 * nh1_8;
    float spec1 = nh1_16 * nh1_16 * nh1_16 * nh1_8 * 0.36;
    float nh2 = max(dot(N, H2), 0.0);
    float nh2_2 = nh2 * nh2;
    float nh2_4 = nh2_2 * nh2_2;
    float nh2_8 = nh2_4 * nh2_4;
    float spec2 = nh2_8 * nh2_8 * nh2_8 * nh2_4 * 0.24;
    float nh3 = max(dot(N, H3), 0.0);
    float nh3_2 = nh3 * nh3;
    float nh3_4 = nh3_2 * nh3_2;
    float nh3_8 = nh3_4 * nh3_4;
    float nh3_16 = nh3_8 * nh3_8;
    float spec3 = nh3_16 * nh3_16 * 0.20;

    float2 safeP = (r > 0.001) ? (p / r) : float2(1.0, 0.0);
    float grooveZone = smoothstep(grooveStart - 0.005, grooveStart + 0.045, r) * (1.0 - smoothstep(0.955, 0.985, r));
    float2 axis1 = normalize(float2(0.74 - uLightTilt.x * 0.55, -0.67 - uLightTilt.y * 0.55));
    float2 axis2 = normalize(float2(-0.62 + uLightTilt.x * 0.45, 0.78 + uLightTilt.y * 0.45));
    float2 axis3 = normalize(float2(-0.78 - uLightTilt.x * 0.40, -0.62 + uLightTilt.y * 0.40));
    float ak1 = abs(dot(safeP, axis1));
    float ak1_2 = ak1 * ak1;
    float anisoKey = (ak1_2 * ak1_2 * ak1) * grooveZone;
    float ak2 = abs(dot(safeP, axis2));
    float ak2_2 = ak2 * ak2;
    float anisoEnv1 = (ak2_2 * ak2_2) * grooveZone;
    float ak3 = abs(dot(safeP, axis3));
    float ak3_2 = ak3 * ak3;
    float anisoEnv2 = (ak3_2 * ak3_2) * grooveZone;

    float outerBand = smoothstep(0.84, 0.992, r);
    float darkEdge = smoothstep(0.90, 0.972, r) * (1.0 - smoothstep(0.972, 0.996, r));
    float rimMask = smoothstep(0.952, 0.990, r) * (1.0 - smoothstep(0.990, 1.000, r));
    float2 L1dir = normalize(L1.xy);
    float2 L2dir = normalize(L2.xy);
    float2 L3dir = normalize(L3.xy);
    float rimKey = rimMask * pow(max(0.0, dot(safeP, L1dir)), 2.6);
    float rimEnv1 = rimMask * pow(max(0.0, dot(safeP, L2dir)), 2.2);
    float rimEnv2 = rimMask * pow(max(0.0, dot(safeP, L3dir)), 2.2);
    float labelEdge = smoothstep(grooveStart - 0.010, grooveStart + 0.006, r) * (1.0 - smoothstep(grooveStart + 0.006, grooveStart + 0.032, r))
        * (0.45 + 0.55 * max(0.0, dot(safeP, L1dir)));

    // Frosted optical glass body over hardware-blurred [u_bg] (smoked translucent obsidian in light theme)
    float3 glassTint = mix(float3(0.97, 0.985, 1.0), mix(colEnv1, colEnv2, 0.5), 0.08 * (0.4 + 0.6 * outerBand));
    float3 darkCrystalBase = blurredBg * glassTint;
    float3 darkGlassSurface = mix(darkCrystalBase, vRgb * diff, clamp(vAlpha * 0.16, 0.06, 0.24));
    darkGlassSurface *= (1.0 - darkEdge * 0.30);

    float3 obsidianBase = float3(0.005, 0.006, 0.008) + mix(colEnv1, colEnv2, 0.5) * 0.012 * (0.35 + 0.65 * outerBand);
    float3 lightCrystalBase = mix(obsidianBase, blurredBg * float3(0.09, 0.095, 0.11), 0.16);
    float3 lightGlassSurface = mix(lightCrystalBase, vRgb * diff * 0.09, clamp(vAlpha * 0.14, 0.02, 0.09));
    lightGlassSurface *= (1.0 - darkEdge * 0.64);

    float3 glassSurface = mix(lightGlassSurface, darkGlassSurface, uIsDark);

    float keyGain = mix(0.46, 0.82, uIsDark);
    float envGain = mix(0.84, 0.88, uIsDark);
    float3 glassCol = glassSurface
        + colKey * ((spec1 + anisoKey * mix(0.12, 0.18, uIsDark) + rimKey * mix(0.14, 0.18, uIsDark) + labelEdge * mix(0.14, 0.18, uIsDark)) * keyGain)
        + colEnv1 * ((spec2 * mix(1.10, 1.0, uIsDark) + anisoEnv1 * mix(0.28, 0.22, uIsDark) + rimEnv1 * mix(0.28, 0.22, uIsDark)) * envGain)
        + colEnv2 * ((spec3 * mix(1.10, 1.0, uIsDark) + anisoEnv2 * mix(0.24, 0.18, uIsDark) + rimEnv2 * mix(0.24, 0.18, uIsDark)) * envGain);
    if (uWhiteRainbow > 0.001 && uIsDark > 0.5) {
        float ang = atan(p.y, p.x);
        float phase = ang * 2.0 + r * 5.2 + uLightTilt.x * 2.4 - uLightTilt.y * 1.8;
        float3 prism = 0.58 + 0.42 * cos(phase + float3(0.0, 2.094, 4.188));
        float groovePrism = (0.38 + 0.62 * (anisoKey + anisoEnv1 * 0.8 + anisoEnv2 * 0.7)) * grooveZone;
        float rimPrism = (outerBand * 0.50 + rimMask * 0.45);
        float prismStrength = clamp(uWhiteRainbow * (groovePrism * 0.48 + rimPrism * 0.38), 0.0, 0.72);
        glassCol = mix(glassCol, clamp(glassCol * 0.78 + prism * 0.46, 0.0, 1.0), prismStrength);
    }

    float innerShadow = smoothstep(0.404, 0.412, r) * (1.0 - smoothstep(0.412, 0.424, r));
    glassCol *= mix(1.0, 1.0 - 0.50 * innerShadow, hasRing);

    float3 outCol = clamp(glassCol, 0.0, 1.0);
    float rAlpha = 0.0;
    if (hasRing > 0.5 && r >= 0.344 && r <= 0.412) {
        float uRing = clamp((r - 0.348) / 0.060, 0.0, 1.0);
        float rTex = mix(0.8965, 0.9987, uRing);
        float2 uvRing = (safePRot * rTex * 0.5 + 0.5) * uTexSize;
        half4 rAlb = uRingAlbedo.eval(uvRing);
        float aaIn = smoothstep(0.345, 0.351, r);
        float aaOut = 1.0 - smoothstep(0.405, 0.411, r);
        rAlpha = float(rAlb.a) * aaIn * aaOut;
        if (rAlpha > 0.004) {
            float3 rnTex = float3(uRingNormal.eval(uvRing).rgb) * 2.0 - 1.0;
            rnTex.y = -rnTex.y;
            float2 rnRot = float2(rnTex.x * c - rnTex.y * s, rnTex.x * s + rnTex.y * c);
            float3 Nr = normalize(float3(rnRot.x * 1.20, rnRot.y * 1.20, max(rnTex.z, 0.30)));

            float rDiff = 0.56 + 0.28 * max(dot(Nr, L1), 0.0) + 0.16 * max(dot(Nr, L2), 0.0);
            float rimCatch1 = 0.25 + 0.75 * max(0.0, dot(safeP, L1dir));
            float rimCatch2 = 0.20 + 0.80 * max(0.0, dot(safeP, L2dir));
            float rimCatch3 = 0.20 + 0.80 * max(0.0, dot(safeP, L3dir));

            if (uRingMode > 2.5) {
                // Tier 3 = Liquid Sapphire Lens optical glass bezel (smooth double-meniscus, zero glitter specks)
                float3 Nd = normalize(float3(rnRot.x * 1.32, rnRot.y * 1.32, max(rnTex.z, 0.26)));
                float ndotl1 = max(dot(Nd, L1), 0.0);
                float dDiff = 0.54 + 0.30 * ndotl1 + 0.16 * max(dot(Nd, L2), 0.0);
                float frB = 1.0 - clamp(Nd.z, 0.0, 1.0);
                float fresnel = frB * frB;
                float rn1 = max(dot(Nd, H1), 0.0);
                float rn1_2 = rn1 * rn1; float rn1_4 = rn1_2 * rn1_2; float rn1_8 = rn1_4 * rn1_4; float rn1_16 = rn1_8 * rn1_8;
                float rSpec1 = rn1_16 * rn1_16 * rn1_8 * rn1_2;
                float rn2 = max(dot(Nd, H2), 0.0);
                float rn2_2 = rn2 * rn2; float rn2_4 = rn2_2 * rn2_2; float rn2_8 = rn2_4 * rn2_4; float rn2_16 = rn2_8 * rn2_8;
                float rSpec2 = rn2_16 * rn2_8 * rn2_4;
                float rn3 = max(dot(Nd, H3), 0.0);
                float rn3_2 = rn3 * rn3; float rn3_4 = rn3_2 * rn3_2; float rn3_8 = rn3_4 * rn3_4; float rn3_16 = rn3_8 * rn3_8;
                float rSpec3 = rn3_16 * rn3_8 * rn3_2;
                float ra1 = abs(dot(safeP, axis1));
                float rAniso1 = ra1 * ra1 * ra1;
                float ra2 = abs(dot(safeP, axis2));
                float rAniso2 = ra2 * ra2 * sqrt(max(ra2, 0.0001));
                float ra3 = abs(dot(safeP, axis3));
                float rAniso3 = ra3 * ra3 * sqrt(max(ra3, 0.0001));

                // Deep camera-lens optical RGB dispersion sampled cleanly against blurred u_bg
                float2 refrOff = Nd.xy * (rSafe * 0.044);
                float2 refrDisp = Nd.xy * (rSafe * 0.012);
                float3 refrBg = float3(
                    float(u_bg.eval(clamp(fragCoord + refrOff + refrDisp, float2(1.0), maxCoord)).r),
                    float(u_bg.eval(clamp(fragCoord + refrOff, float2(1.0), maxCoord)).g),
                    float(u_bg.eval(clamp(fragCoord + refrOff - refrDisp, float2(1.0), maxCoord)).b)
                );

                float lensLip = smoothstep(0.14, 0.20, uRing) * (1.0 - smoothstep(0.20, 0.28, uRing))
                    + smoothstep(0.72, 0.80, uRing) * (1.0 - smoothstep(0.80, 0.86, uRing));
                float ringCrevice = smoothstep(0.0, 0.12, uRing) * (1.0 - smoothstep(0.88, 1.0, uRing));

                float3 baseCrystal = float3(rAlb.rgb) / max(float(rAlb.a), 0.004);
                float3 lensBody = mix(
                    refrBg * mix(float3(0.87, 0.91, 0.98), float3(0.82, 0.87, 0.95), uIsDark),
                    baseCrystal * dDiff,
                    mix(0.18, 0.22, uIsDark)
                ) * (0.76 + 0.24 * ringCrevice);

                float ringAngle = atan(p.y, p.x);
                float auraPhase = ringAngle * 2.0 + r * 6.0 + uAngleRad * 0.7 + (uLightTilt.x - uLightTilt.y) * 3.8 + dot(rnRot, L1.xy) * 2.2;
                float3 auraCol = mix(colEnv1, colEnv2, 0.5 + 0.5 * cos(auraPhase));
                float auraAmp = 0.24 + 0.40 * rAniso1 + 0.32 * fresnel + 0.32 * rSpec1;

                // Tame dark-theme edge & bevel highlights so Liquid Sapphire reads glassy without blowing out
                float gainFactor = mix(0.64, 0.56, uIsDark);
                float rimSoft = mix(1.0, 0.38, uIsDark);
                float3 liquidAura = auraCol * ((auraAmp * 0.38 + lensLip * 0.14 * rimSoft) * gainFactor);
                float3 diamondPrism = 0.58 + 0.42 * cos(auraPhase * 1.15 + Nd.x * 2.6 + float3(0.0, 2.094, 4.188));
                float prismMask = clamp(0.18 * fresnel * rimSoft + 0.30 * rSpec1 + 0.18 * lensLip * rimSoft + 0.12 * rAniso1, 0.0, 0.78);
                float3 prismWash = diamondPrism * (prismMask * mix(0.18, 0.17, uIsDark));
                float3 envWash = (colEnv1 * (0.26 * rAniso2 + 0.32 * rSpec2 + 0.14 * rimCatch2)
                    + colEnv2 * (0.22 * rAniso3 + 0.26 * rSpec3 + 0.12 * rimCatch3)) * (0.45 * gainFactor);
                float3 keyHighlight = colKey * ((0.22 * rAniso1 + 0.42 * rSpec1 + 0.14 * fresnel * rimCatch1 * rimSoft) * gainFactor);
                float nhKnife = max(dot(Nd, H1), 0.0);
                float knifeSpec = 0.0;
                if (nhKnife > 0.89) {
                    float nk2 = nhKnife * nhKnife; float nk4 = nk2 * nk2; float nk8 = nk4 * nk4; float nk16 = nk8 * nk8; float nk32 = nk16 * nk16;
                    knifeSpec = nk32 * nk32 * nk32 * 0.40 * rimSoft;
                }
                float3 knifeEdge = colKey * ((lensLip * 0.12 * rimCatch1 * rimSoft + knifeSpec) * mix(0.74, 0.48, uIsDark));

                float3 diamondCol = clamp(lensBody + liquidAura + prismWash + envWash + keyHighlight + knifeEdge, 0.0, 1.0);
                float crystalCover = clamp(max(rAlpha, min(rAlpha * 1.08, 0.98)), 0.0, 1.0);
                outCol = mix(outCol, diamondCol, crystalCover);
            } else {
                // Tier 1 = Gold (uRingMode <= 1.5), Tier 2 = Silver (1.5 < uRingMode <= 2.5)
                float isSilver = step(1.5, uRingMode);
                float specExp = mix(46.0, 38.0, isSilver);
                float specAmp = mix(0.34, 0.26, isSilver);
                float rSpec1 = pow(max(dot(Nr, H1), 0.0), specExp) * specAmp;
                float rSpec2 = pow(max(dot(Nr, H2), 0.0), 28.0) * 0.20;
                float rSpec3 = pow(max(dot(Nr, H3), 0.0), 26.0) * 0.16;

                float ringAngle = atan(p.y, p.x);
                float anisoPhase = ringAngle - (0.62 - uLightTilt.x * 0.85 + uLightTilt.y * 0.45);
                float anisoTight = pow(0.5 + 0.5 * cos(2.0 * anisoPhase), 2.4);

                float3 baseMetal = float3(rAlb.rgb) / max(float(rAlb.a), 0.004);
                float3 specTint = mix(float3(1.00, 0.90, 0.56), float3(0.95, 0.97, 1.00), isSilver);
                float3 anisoBoost = specTint * anisoTight * mix(0.18, 0.14, isSilver);
                float3 envRefl = (colEnv1 * (0.18 * rimCatch2 + 0.28 * rSpec2)
                    + colEnv2 * (0.15 * rimCatch3 + 0.24 * rSpec3)) * mix(0.65, 0.90, isSilver);
                float3 ringCol = clamp(baseMetal * rDiff + anisoBoost + specTint * (rSpec1 + rSpec2 * 0.6) + colKey * (rSpec1 * 0.25) + envRefl, 0.0, 1.0);
                outCol = mix(outCol, ringCol, rAlpha);
            }
        }
    }

    float edgeAa = 1.0 - smoothstep(0.992, 1.000, r);
    float bodyMask = smoothstep(0.335, 0.350, r);
    float discAlpha = clamp(max(bodyMask, rAlpha) * edgeAa, 0.0, 1.0);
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
