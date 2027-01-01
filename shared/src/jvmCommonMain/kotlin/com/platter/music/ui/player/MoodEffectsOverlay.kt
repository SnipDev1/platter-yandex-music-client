package com.platter.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.platter.music.domain.model.TrackMood
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformMoodBackdropCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Ultra-light premultiplied-alpha atmospheric overlay shader for the 10 track moods.
 * - Uses overflow-safe Dave Hoskins hash21 (Adreno/Mali fp16 safe) + bilinear vnoise.
 * - Evaluates noise strictly inside the active uniform branch.
 * - Includes anti-banding dither so 8-bit dark OLED gradients stay silky smooth at 0.34x.
 * - Designed for exact convex BlendMode.Plus crossfading across a 3-slot fade pool.
 */
const val MOOD_OVERLAY_AGSL_SHADER: String = """
    uniform float2 u_res;
    uniform float u_mode;
    uniform float u_time;
    uniform float u_energy;
    uniform float u_bassP;
    uniform float u_highP;
    uniform float u_alpha;
    uniform float3 u_pri;
    uniform float3 u_sec;
    uniform float3 u_hi;

    float sq(float x) { return x * x; }
    float softCap(float x, float cap) {
        float p = max(x, 0.0);
        return p * cap / sqrt(p * p + cap * cap);
    }
    float edgeFadeX(float u, float pad) {
        return smoothstep(0.0, pad, u) * (1.0 - smoothstep(1.0 - pad, 1.0, u));
    }
    float hash21(float2 p) {
        float3 p3 = fract(float3(p.xyx) * 0.1031);
        p3 += dot(p3, p3.yzx + 33.33);
        return fract((p3.x + p3.y) * p3.z);
    }
    float vnoise(float2 p) {
        float2 i = floor(p);
        float2 f = fract(p);
        float2 u = f * f * (3.0 - 2.0 * f);
        float a = hash21(i);
        float b = hash21(i + float2(1.0, 0.0));
        float c = hash21(i + float2(0.0, 1.0));
        float d = hash21(i + float2(1.0, 1.0));
        return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
    }
    float vfbm2(float2 p) {
        return 0.65 * vnoise(p) + 0.35 * vnoise(p * 2.03 + float2(3.7, -1.9));
    }

    half4 main(float2 fc) {
        float2 uv = fc / max(u_res, float2(1.0));
        float aspect = u_res.x / max(u_res.y, 1.0);
        float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.45);
        float dC2 = dot(p, p);
        float t = u_time;

        float3 col = float3(0.0);
        float a = 0.0;

        if (u_mode < 0.5) {
            // 01 Melancholic Rain: condensation mist + distant blurred street bokeh (crisp drops via native sprite atlas)
            float n = vfbm2(uv * float2(3.2, 2.8) + float2(t * 0.025, -t * 0.018));
            float mist = smoothstep(0.20, 1.0, uv.y) * (0.38 + 0.62 * n);
            float b1 = exp(-dot(uv - float2(0.16, 0.62), uv - float2(0.16, 0.62)) * 8.5);
            float b2 = exp(-dot(uv - float2(0.84, 0.56), uv - float2(0.84, 0.56)) * 9.5);
            float b3 = exp(-dot(uv - float2(0.30, 0.79), uv - float2(0.30, 0.79)) * 13.5);
            float b4 = exp(-dot(uv - float2(0.72, 0.74), uv - float2(0.72, 0.74)) * 11.5);
            col += u_pri * (0.26 * mist + 0.28 * b1 + 0.16 * b4);
            col += mix(u_sec, float3(1.0, 0.74, 0.42), 0.40) * (0.24 * b2 + 0.18 * b3);
            col += u_hi * 0.09 * exp(-sq(uv.y - 0.08) * 10.0) * (0.5 + 0.5 * n);
            a = clamp(0.18 * mist + 0.24 * (b1 + b2) + 0.08 * (b3 + b4), 0.0, 0.50);
        } else if (u_mode < 1.5) {
            // 02 Nostalgic Golden Hour: cloud-occluded crepuscular sun shafts + warm horizon
            float n = vnoise(uv * float2(2.6, 2.2) + float2(t * 0.02, -t * 0.01));
            float horiz = exp(-sq((uv.y - 0.64) * 3.4));
            float2 sunOff = float2(-0.62 * aspect, -0.34);
            float2 ds = p - sunOff;
            float dSun = length(ds);
            float ang = atan(ds.y, ds.x);
            float occ = vfbm2(float2(ang * 3.2 + 1.4 + t * 0.025, 1.8));
            float shaft = sq(max(0.0, occ * 1.28 - 0.34)) * exp(-dSun * 0.90) * smoothstep(0.0, 0.55, uv.x + 0.25);
            float anam = exp(-sq((uv.y - 0.20) * 17.0)) * exp(-sq((uv.x - 0.22) * 1.8));
            float warm = 0.62 + 0.38 * u_energy;
            float3 warmPri = mix(u_pri, float3(0.96, 0.62, 0.14), 0.38);
            float3 warmSec = mix(u_sec, float3(0.98, 0.48, 0.52), 0.30);
            col += warmPri * (0.48 * exp(-dSun * 1.32) + 0.44 * shaft * warm + 0.20 * horiz);
            col += warmSec * (0.24 * horiz * (0.4 + 0.6 * n));
            col += u_hi * (0.24 * exp(-dSun * 2.4) + 0.26 * anam * (0.72 + 0.28 * u_highP));
            a = clamp(0.28 * exp(-dSun * 1.25) + 0.40 * shaft + 0.20 * horiz + 0.18 * anam, 0.0, 0.60);
        } else if (u_mode < 2.5) {
            // 03 Euphoric Electric: crossing volumetric concert stage beams through haze
            float haze = 0.44 + 0.56 * vnoise(uv * float2(3.8, 3.0) + float2(-t * 0.04, t * 0.02));
            float sway = sin(t * 0.52) * 0.085;
            float b1 = exp(-sq((uv.x - (0.14 + sway + uv.y * 0.52)) * 6.0)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b2 = exp(-sq((uv.x - (0.86 - sway - uv.y * 0.48)) * 5.8)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b3 = exp(-sq((uv.x - (0.50 + sway * 0.6 + (uv.y - 0.1) * 0.20)) * 7.8)) * (1.0 - uv.y * 0.65);
            float pulse = 0.78 + 0.42 * u_bassP;
            col += u_pri * (0.46 * b1 * haze + 0.20 * b3 * haze) * pulse;
            col += u_sec * (0.46 * b2 * haze + 0.18 * exp(-sq((uv.y - 0.92) * 4.2))) * pulse;
            col += u_hi * (0.18 * (b1 + b2) * exp(-sq(uv.y - 0.42) * 4.2) * (0.55 + 0.45 * u_highP));
            a = clamp((b1 + b2) * haze * 0.42 * pulse + b3 * 0.20, 0.0, 0.64);
        } else if (u_mode < 3.5) {
            // 04 Heavy Bass & Rage: billowing pyroclastic smoke rising cleanly with soft edge feathering
            float ex = 0.28 + 0.72 * edgeFadeX(uv.x, 0.20);
            float coreEx = edgeFadeX(uv.x, 0.22);
            float2 sUv = float2(uv.x * 3.2 + sin(uv.y * 4.4 + t * 0.36) * 0.18, uv.y * 2.8 + t * 0.28);
            float smoke = vfbm2(sUv);
            float billow = smoothstep(0.28, 0.86, smoke);
            float fireBed = smoothstep(0.32, 1.02, uv.y);
            fireBed *= fireBed * ex;
            float2 fp = (uv - float2(0.50, 1.02)) * float2(0.85, 1.5);
            float coreHot = exp(-dot(fp, fp) * 3.9) * coreEx;
            float beat = 0.78 + 0.42 * u_bassP;
            float3 fiPri = mix(u_pri, float3(0.94, 0.26, 0.16), 0.36);
            float3 fiSec = mix(u_sec, float3(0.98, 0.45, 0.10), 0.35);
            float rimSmoke = smoothstep(0.50, 0.86, smoke) * smoothstep(0.18, 0.92, uv.y) * ex;
            col += fiPri * (0.52 * fireBed * (0.48 + 0.52 * (1.0 - billow * 0.48)) + 0.20 * rimSmoke) * beat;
            col += fiSec * (0.42 * coreHot * (0.68 + 0.32 * smoke)) * beat;
            col += u_hi * 0.18 * coreHot * coreHot * beat;
            a = softCap((0.42 * fireBed + 0.24 * rimSmoke + 0.18 * coreHot) * (0.84 + 0.20 * u_bassP), 0.64);
        } else if (u_mode < 4.5) {
            // 05 Cosmic Ambient: sweeping diagonal nebula with bright ion core & carved dust lane
            float2 rUv = float2(uv.x * 0.86 - uv.y * 0.50, uv.x * 0.50 + uv.y * 0.86);
            float n1 = vfbm2(rUv * float2(3.2, 2.4) + float2(t * 0.014, -t * 0.008));
            float n2 = vfbm2(rUv * float2(4.6, 3.6) + float2(0.9 - t * 0.010, n1 * 0.65));
            float band = exp(-sq((uv.y - (0.66 - uv.x * 0.36)) * 2.4));
            float ridge = smoothstep(0.20, 0.88, n1);
            float dust = smoothstep(0.42, 0.86, n2);
            float coreGlow = exp(-dot(uv - float2(0.46, 0.48), uv - float2(0.46, 0.48)) * 4.2);
            float3 gas = u_pri * (0.48 * ridge * (0.36 + 0.64 * band))
                       + u_sec * (0.34 * n2 * ridge * band)
                       + u_hi * (0.16 * coreGlow);
            gas *= (1.0 - 0.38 * dust * band);
            col += gas * (0.88 + 0.22 * u_energy);
            a = clamp((0.36 * ridge * band + 0.22 * band * (1.0 - dust * 0.35) + 0.16 * coreGlow), 0.0, 0.56);
        } else if (u_mode < 5.5) {
            // 06 Late-Night City Bokeh: horizon glow + softer wet-asphalt shimmering neon reflections
            float n = vnoise(uv * float2(4.0, 3.0) + float2(0.0, t * 0.06));
            float horiz = exp(-sq((uv.y - 0.68) * 5.2));
            float wet = smoothstep(0.64, 1.0, uv.y);
            float s1 = exp(-sq((uv.x - 0.24) * 4.6)) * wet * (0.55 + 0.45 * sin(uv.y * 36.0 - t * 1.4 + n * 2.8));
            float s2 = exp(-sq((uv.x - 0.74) * 4.2)) * wet * (0.55 + 0.45 * sin(uv.y * 40.0 + t * 1.2 - n * 2.5));
            float s3 = exp(-sq((uv.x - 0.50) * 5.8)) * wet * (0.55 + 0.45 * cos(uv.y * 32.0 - t * 1.0 + n * 2.2));
            col += u_pri * (0.20 * exp(-dC2 * 2.6) + 0.32 * s1);
            col += u_sec * (0.34 * s2 + 0.16 * horiz);
            col += u_hi * (0.16 * horiz * (0.45 + 0.55 * n) + 0.26 * s3);
            a = clamp(0.18 * horiz + 0.42 * (s1 + s2 + s3) + 0.08 * exp(-dC2 * 2.2), 0.0, 0.54);
        } else if (u_mode < 6.5) {
            // 07 Tender Blossom: velvety twilight blush dusk wash & mist
            float n = vnoise(uv * float2(3.0, 2.5) + float2(t * 0.02, 0.0));
            float duskBand = exp(-sq((uv.y - 0.68) * 2.4));
            float topGlow = exp(-dot(uv - float2(0.72, 0.08), uv - float2(0.72, 0.08)) * 2.6);
            float mist = smoothstep(0.36, 1.0, uv.y) * (0.42 + 0.58 * n);
            float3 softPri = mix(u_pri, float3(0.96, 0.48, 0.72), 0.30);
            col += softPri * (0.30 * duskBand * (0.68 + 0.32 * n) + 0.14 * topGlow);
            col += mix(u_sec, float3(0.99, 0.78, 0.78), 0.35) * (0.16 * mist);
            a = clamp(0.28 * duskBand + 0.16 * mist + 0.10 * topGlow, 0.0, 0.46);
        } else if (u_mode < 7.5) {
            // 08 Stormy Drama: sculpted cumulonimbus cloud banks + smooth sheet-lightning glow
            float ex = 0.35 + 0.65 * edgeFadeX(uv.x, 0.16);
            float cLo = vfbm2(float2(uv.x * 3.0 + sin(uv.y * 3.6 + t * 0.08) * 0.22 + t * 0.065, uv.y * 2.4 + 0.5));
            float ridge = smoothstep(0.30, 0.86, cLo) * ex;
            float crevice = (1.0 - smoothstep(0.24, 0.62, cLo)) * ex;
            float flash = clamp(u_highP, 0.0, 1.0);
            float sCore = exp(-dot(uv - float2(0.68, 0.25), uv - float2(0.68, 0.25)) * 4.5);
            float sWide = exp(-dot(uv - float2(0.66, 0.30), uv - float2(0.66, 0.30)) * 1.4);
            col += u_pri * (0.26 * ridge * (1.0 - uv.y * 0.45) + 0.44 * sWide * crevice * flash);
            col += u_sec * (0.15 * (1.0 - ridge) * exp(-dC2 * 1.8));
            col += u_hi * (0.48 * sCore * flash * (0.5 + 0.5 * crevice));
            a = softCap(0.26 * ridge + 0.42 * sWide * flash + 0.12 * crevice, 0.64);
        } else if (u_mode < 8.5) {
            // 09 Cozy Hearth: warm golden firepool + curling wood-smoke wisps with soft edge roll-off
            float ex = edgeFadeX(uv.x, 0.20);
            float2 fp = (uv - float2(0.50, 0.96)) * float2(0.90, 1.38);
            float pool = exp(-dot(fp, fp) * 3.6) * (0.30 + 0.70 * ex);
            float2 sUv = float2(uv.x * 3.0 + sin(uv.y * 3.8 + t * 0.24) * 0.15, uv.y * 2.6 + t * 0.18);
            float smoke = vfbm2(sUv);
            float wisp = smoothstep(0.42, 0.86, smoke) * smoothstep(0.18, 0.88, uv.y) * ex;
            float flicker = 0.90 + 0.10 * sin(t * 2.4) * cos(t * 1.4) + 0.12 * u_bassP;
            float3 wPri = mix(u_pri, float3(0.96, 0.62, 0.10), 0.40);
            float3 wSec = mix(u_sec, float3(0.92, 0.38, 0.06), 0.38);
            col += wPri * (0.44 * pool * (0.72 + 0.28 * smoke) + 0.16 * wisp * exp(-sq(uv.x - 0.50) * 2.8)) * flicker;
            col += wSec * (0.34 * pool * sqrt(max(pool, 0.0))) * flicker;
            col += u_hi * (0.26 * ex * exp(-dot((uv - float2(0.50, 1.02)) * float2(1.2, 2.1), (uv - float2(0.50, 1.02)) * float2(1.2, 2.1)) * 5.8)) * flicker;
            a = softCap((0.44 * pool + 0.18 * wisp) * flicker, 0.60);
        } else {
            // 10 Mystic Aurora Fog: folded vertical emission curtains + shimmering lake reflection, feathered edges
            float ex = edgeFadeX(uv.x, 0.16);
            float topF = smoothstep(0.0, 0.14, uv.y);
            float foldX = uv.x * 3.6 + vnoise(float2(uv.x * 2.4 + t * 0.07, 0.5)) * 1.15;
            float bandY = 0.36 + 0.10 * sin(foldX * 1.4 + 0.6 + t * 0.12) + 0.05 * cos(foldX * 2.7 - t * 0.09);
            float dy = uv.y - bandY;
            float lowerSharp = smoothstep(-0.36, 0.015, dy) * exp(-max(dy, 0.0) * 14.0) * (1.0 - smoothstep(0.01, 0.18, dy));
            float ray = sq(vnoise(float2(uv.x * 20.0 + t * 0.22, uv.y * 1.1)));
            float curtain = lowerSharp * (0.44 + 0.56 * ray) * ex * topF;
            float alt = clamp(-dy / 0.32, 0.0, 1.0);
            float3 auBase = mix(u_pri, float3(0.16, 0.92, 0.68), 0.32);
            float3 auTop = mix(u_sec, float3(0.65, 0.54, 0.98), 0.28);
            float3 auCol = mix(auBase, auTop, smoothstep(0.28, 0.90, alt));
            col += auCol * (curtain * (0.82 + 0.24 * u_energy));
            col += u_hi * curtain * (1.0 - smoothstep(0.0, 0.18, abs(dy))) * 0.24;
            float lake = smoothstep(0.64, 1.0, uv.y) * ex;
            float shimmer = 0.65 + 0.35 * sin(uv.y * 46.0 - t * 1.6);
            float refl = exp(-sq((uv.x - 0.50 + 0.12 * sin(uv.x * 7.0 + t * 0.30)) * 2.0)) * shimmer;
            col += mix(auBase, auTop, uv.x) * lake * refl * 0.32;
            a = softCap(curtain * 0.72 + lake * refl * 0.32, 0.66);
        }

        // Subtle anti-banding dither + soft highlight roll-off on dark 8-bit OLED surfaces
        float dither = (hash21(fc) - 0.5) * 0.012;
        float effA = softCap(a * u_alpha + dither * u_alpha, 0.74);
        float3 sc = max(col * effA, float3(0.0));
        return half4(sc / (float3(1.0) + sc * 0.22), effA);
    }
"""

internal class MoodSpriteAtlas(
    val glow: ImageBitmap,
    val bokeh: ImageBitmap,
    val petal: ImageBitmap,
    val rainDrop: ImageBitmap,
    val rainBead: ImageBitmap,
    val rainStreak: ImageBitmap,
)

private fun buildMoodSpriteAtlas(): MoodSpriteAtlas = MoodSpriteAtlas(
    glow = bakeGlowBitmap(48),
    bokeh = bakeLensBokehBitmap(64),
    petal = bakePetalBitmap(64),
    rainDrop = bakeRainDropBitmap(64, 96),
    rainBead = bakeRainBeadBitmap(32),
    rainStreak = bakeFeatheredStreakBitmap(16, 96),
)

private fun bakeGlowBitmap(sizePx: Int): ImageBitmap {
    val bmp = ImageBitmap(sizePx, sizePx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val r = sizePx * 0.5f
    val p = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(r, r),
            radius = r,
            colors = listOf(Color.White, Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.12f), Color.Transparent),
            colorStops = listOf(0f, 0.24f, 0.60f, 1f),
        )
    }
    c.drawCircle(Offset(r, r), r, p)
    return bmp
}

private fun bakeLensBokehBitmap(sizePx: Int): ImageBitmap {
    val bmp = ImageBitmap(sizePx, sizePx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val cx = sizePx * 0.5f
    val r = sizePx * 0.45f
    val p = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(cx, cx),
            radius = r,
            colors = listOf(
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.50f),
                Color.Transparent,
            ),
            colorStops = listOf(0f, 0.50f, 0.66f, 0.80f, 0.91f, 1f),
        )
    }
    c.drawCircle(Offset(cx, cx), r, p)
    return bmp
}

private fun bakePetalBitmap(sizePx: Int): ImageBitmap {
    val bmp = ImageBitmap(sizePx, sizePx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val w = sizePx.toFloat()
    val h = sizePx.toFloat()
    val path = Path().apply {
        moveTo(w * 0.50f, h * 0.92f)
        cubicTo(w * 0.12f, h * 0.70f, w * 0.08f, h * 0.24f, w * 0.37f, h * 0.10f)
        quadraticTo(w * 0.46f, h * 0.22f, w * 0.50f, h * 0.25f)
        quadraticTo(w * 0.54f, h * 0.22f, w * 0.63f, h * 0.10f)
        cubicTo(w * 0.92f, h * 0.24f, w * 0.88f, h * 0.70f, w * 0.50f, h * 0.92f)
        close()
    }
    val fill = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.LinearGradientShader(
            from = Offset(w * 0.35f, h * 0.92f),
            to = Offset(w * 0.62f, h * 0.10f),
            colors = listOf(Color(0xFFE5BACB), Color(0xFFFCE2EE), Color.White),
            colorStops = listOf(0f, 0.52f, 1f),
        )
    }
    c.drawPath(path, fill)
    val vein = Paint().apply {
        isAntiAlias = true
        style = PaintingStyle.Stroke
        strokeWidth = w * 0.018f
        color = Color.White.copy(alpha = 0.42f)
        strokeCap = StrokeCap.Round
    }
    c.drawLine(Offset(w * 0.50f, h * 0.88f), Offset(w * 0.50f, h * 0.28f), vein)
    c.drawLine(Offset(w * 0.50f, h * 0.74f), Offset(w * 0.34f, h * 0.38f), vein)
    c.drawLine(Offset(w * 0.50f, h * 0.74f), Offset(w * 0.66f, h * 0.38f), vein)
    return bmp
}

private fun bakeRainDropBitmap(wPx: Int, hPx: Int): ImageBitmap {
    val bmp = ImageBitmap(wPx, hPx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val w = wPx.toFloat()
    val h = hPx.toFloat()
    // Generous margin around the glass droplet prevents edge clipping when rotated/scaled.
    val drop = Path().apply {
        moveTo(w * 0.50f, h * 0.16f)
        cubicTo(w * 0.38f, h * 0.38f, w * 0.24f, h * 0.58f, w * 0.28f, h * 0.72f)
        cubicTo(w * 0.32f, h * 0.85f, w * 0.68f, h * 0.85f, w * 0.72f, h * 0.72f)
        cubicTo(w * 0.76f, h * 0.58f, w * 0.62f, h * 0.38f, w * 0.50f, h * 0.16f)
        close()
    }
    // Soft ambient halo outside the droplet instead of a harsh dark outline.
    val halo = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(w * 0.50f, h * 0.62f),
            radius = w * 0.44f,
            colors = listOf(Color(0x28E2F2FF), Color(0x10BBDFFF), Color.Transparent),
            colorStops = listOf(0f, 0.55f, 1f),
        )
    }
    c.drawCircle(Offset(w * 0.50f, h * 0.62f), w * 0.44f, halo)
    // Translucent water lens interior (no opaque dark border).
    val body = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.LinearGradientShader(
            from = Offset(w * 0.50f, h * 0.16f),
            to = Offset(w * 0.50f, h * 0.85f),
            colors = listOf(
                Color(0x00DCEEFF),
                Color(0x24DCEEFF),
                Color(0x36CBE6FF),
                Color(0x52EAF5FF),
            ),
            colorStops = listOf(0f, 0.35f, 0.72f, 1f),
        )
    }
    c.drawPath(drop, body)
    // Soft internal bottom refraction kept comfortably inside the contour (zero clip seam).
    val caustic = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(w * 0.51f, h * 0.73f),
            radius = w * 0.17f,
            colors = listOf(Color(0xCCFFFFFF), Color(0x58B4DCFF), Color.Transparent),
            colorStops = listOf(0f, 0.52f, 1f),
        )
    }
    c.drawCircle(Offset(w * 0.51f, h * 0.73f), w * 0.17f, caustic)
    // Delicate translucent Fresnel rim gradient (brighter on the rounded lower belly, fading up).
    val rim = Paint().apply {
        isAntiAlias = true
        style = PaintingStyle.Stroke
        strokeWidth = w * 0.022f
        shader = androidx.compose.ui.graphics.LinearGradientShader(
            from = Offset(w * 0.50f, h * 0.16f),
            to = Offset(w * 0.50f, h * 0.85f),
            colors = listOf(Color(0x00FFFFFF), Color(0x38D8EEFF), Color(0x66EAF5FF)),
            colorStops = listOf(0f, 0.45f, 1f),
        )
    }
    c.drawPath(drop, rim)
    // Soft curved specular glint via radial falloff strokes.
    val specGlow = Paint().apply {
        isAntiAlias = true
        style = PaintingStyle.Stroke
        strokeWidth = w * 0.080f
        strokeCap = StrokeCap.Round
        color = Color(0x46FFFFFF)
    }
    val specCore = Paint().apply {
        isAntiAlias = true
        style = PaintingStyle.Stroke
        strokeWidth = w * 0.036f
        strokeCap = StrokeCap.Round
        color = Color(0xDCFFFFFF)
    }
    val specPath = Path().apply {
        moveTo(w * 0.39f, h * 0.55f)
        quadraticTo(w * 0.35f, h * 0.63f, w * 0.38f, h * 0.70f)
    }
    c.drawPath(specPath, specGlow)
    c.drawPath(specPath, specCore)
    c.drawCircle(Offset(w * 0.42f, h * 0.48f), w * 0.032f, Paint().apply { isAntiAlias = true; color = Color(0xDCFFFFFF) })
    return bmp
}

private fun bakeRainBeadBitmap(sizePx: Int): ImageBitmap {
    val bmp = ImageBitmap(sizePx, sizePx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val r = sizePx * 0.5f
    val body = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(r, r),
            radius = r * 0.90f,
            colors = listOf(Color(0x38EBF5FF), Color(0x44CBE6FF), Color(0x28A8D4FF), Color.Transparent),
            colorStops = listOf(0f, 0.48f, 0.74f, 1f),
        )
    }
    c.drawCircle(Offset(r, r), r * 0.90f, body)
    val spec = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.RadialGradientShader(
            center = Offset(r * 0.76f, r * 0.72f),
            radius = r * 0.30f,
            colors = listOf(Color(0xE8FFFFFF), Color.Transparent),
            colorStops = listOf(0f, 1f),
        )
    }
    c.drawCircle(Offset(r * 0.76f, r * 0.72f), r * 0.30f, spec)
    return bmp
}

private fun bakeFeatheredStreakBitmap(wPx: Int, hPx: Int): ImageBitmap {
    val bmp = ImageBitmap(wPx, hPx, ImageBitmapConfig.Argb8888)
    val c = ComposeCanvas(bmp)
    val w = wPx.toFloat()
    val h = hPx.toFloat()
    // Vertical tapered rain/ember streak that fades smoothly to transparent at all 4 borders.
    val horiz = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.LinearGradientShader(
            from = Offset(w * 0.5f, 0f),
            to = Offset(w * 0.5f, h),
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.68f),
                Color.White.copy(alpha = 0.96f),
                Color.Transparent,
            ),
            colorStops = listOf(0f, 0.30f, 0.68f, 0.88f, 1f),
        )
    }
    c.save()
    c.translate(w * 0.5f, h * 0.5f)
    c.scale(w * 0.36f, h * 0.46f)
    c.drawCircle(Offset.Zero, 1f, horiz)
    c.restore()
    val core = Paint().apply {
        isAntiAlias = true
        shader = androidx.compose.ui.graphics.LinearGradientShader(
            from = Offset(w * 0.5f, h * 0.14f),
            to = Offset(w * 0.5f, h * 0.94f),
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.White, Color.Transparent),
            colorStops = listOf(0f, 0.56f, 0.86f, 1f),
        )
    }
    c.save()
    c.translate(w * 0.5f, h * 0.54f)
    c.scale(w * 0.14f, h * 0.40f)
    c.drawCircle(Offset.Zero, 1f, core)
    c.restore()
    return bmp
}

/**
 * 3-slot convex crossfade pool: handles rapid track skips (A -> B -> C -> D) with ZERO snaps,
 * ZERO vanished intermediate moods, and normalized weights summing strictly to 1.0 every frame.
 */
internal class MoodCrossfadePool(initialMood: TrackMood) {
    companion object {
        const val MAX_SLOTS = 3
        private const val TRANSITION_DURATION_SEC = 1.45f
    }

    val moods = arrayOfNulls<TrackMood>(MAX_SLOTS)
    val moodIndices = IntArray(MAX_SLOTS) { -1 }
    val rawWeights = FloatArray(MAX_SLOTS)
    val normWeights = FloatArray(MAX_SLOTS)
    val slotHighPulses = FloatArray(MAX_SLOTS)
    val sims = Array(MAX_SLOTS) { MoodParticleSimulation() }
    var activeSlot: Int = 0
    var activeCount: Int = 1

    init {
        moods[0] = initialMood
        moodIndices[0] = initialMood.index
        rawWeights[0] = 1f
        normWeights[0] = 1f
        sims[0].ensureMood(initialMood)
    }

    fun setTarget(target: TrackMood) {
        if (moods[activeSlot] == target && rawWeights[activeSlot] > 0.999f) return
        // Already present in a slot -> promote smoothly without resetting progress or sim!
        for (i in 0 until MAX_SLOTS) {
            if (moods[i] == target) {
                activeSlot = i
                return
            }
        }
        // Prefer an empty slot; otherwise recycle the slot with the smallest weight.
        var dst = -1
        for (i in 0 until MAX_SLOTS) {
            if (moods[i] == null || rawWeights[i] <= 0.002f) {
                dst = i
                break
            }
        }
        if (dst == -1) {
            dst = 0
            var minW = Float.MAX_VALUE
            for (i in 0 until MAX_SLOTS) {
                if (i != activeSlot && rawWeights[i] < minW) {
                    minW = rawWeights[i]
                    dst = i
                }
            }
        }
        moods[dst] = target
        moodIndices[dst] = target.index
        rawWeights[dst] = 0f
        sims[dst].ensureMood(target)
        activeSlot = dst
    }

    /** Returns true while any crossfade is in progress (useful for keeping glass backdrop fresh). */
    fun step(dtSec: Float, t: Float, audioHighPulse: Float): Boolean {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val delta = dt / TRANSITION_DURATION_SEC
        var sum = 0f
        var count = 0
        var transitioning = false
        for (i in 0 until MAX_SLOTS) {
            val m = moods[i] ?: continue
            if (i == activeSlot) {
                if (rawWeights[i] < 1f) {
                    rawWeights[i] = (rawWeights[i] + delta).coerceAtMost(1f)
                    transitioning = true
                }
            } else {
                rawWeights[i] = (rawWeights[i] - delta).coerceAtLeast(0f)
                if (rawWeights[i] <= 0.001f) {
                    moods[i] = null
                    moodIndices[i] = -1
                    normWeights[i] = 0f
                    slotHighPulses[i] = 0f
                    continue
                } else {
                    transitioning = true
                }
            }
            sims[i].step(m, dt, t, audioHighPulse)
            slotHighPulses[i] = if (m == TrackMood.STORMY_DRAMA) sims[i].lightningFlash else audioHighPulse
            val eased = smootherStep01(rawWeights[i])
            normWeights[i] = eased
            sum += eased
            count++
        }
        if (sum > 0.0001f) {
            val inv = 1f / sum
            for (i in 0 until MAX_SLOTS) {
                if (moods[i] != null) normWeights[i] *= inv
            }
        } else {
            normWeights[activeSlot] = 1f
        }
        activeCount = MAX_SLOTS
        return transitioning || count > 1
    }
}

/**
 * Fixed-allocation dt-integrated particle simulation with off-screen wrap margins [-0.14, 1.14]
 * so particles NEVER teleport, reverse direction, pop at edges, or stutter on beat spikes.
 */
internal class MoodParticleSimulation(private val maxParticles: Int = 72) {
    val x = FloatArray(maxParticles)
    val y = FloatArray(maxParticles)
    val depth = FloatArray(maxParticles)
    val phase = FloatArray(maxParticles)
    val speed = FloatArray(maxParticles)
    val curl = FloatArray(maxParticles)
    val sizeRnd = FloatArray(maxParticles)

    val dropCount = 14
    val dropX = FloatArray(dropCount)
    val dropY = FloatArray(dropCount)
    val dropScale = FloatArray(dropCount)
    val dropSpeed = FloatArray(dropCount)
    val dropPhase = FloatArray(dropCount)

    var lightningFlash: Float = 0f
    var lightningBoltX: Float = 0.64f
    var lightningSeed: Int = 911
    private var nextLightningAt: Float = 3.2f

    val starCount = 110
    val starX = FloatArray(starCount)
    val starY = FloatArray(starCount)
    val starMag = FloatArray(starCount)
    val starColorIdx = IntArray(starCount)

    val boltX = FloatArray(17)
    val boltY = FloatArray(17)

    private var seededMood: TrackMood? = null

    fun ensureMood(mood: TrackMood) {
        if (seededMood == mood) return
        seededMood = mood
        val s = mood.index * 1013 + 317
        for (i in 0 until maxParticles) {
            x[i] = moodHash(s + i * 11) * 1.24f - 0.12f
            y[i] = moodHash(s + i * 17 + 5) * 1.24f - 0.12f
            depth[i] = moodHash(s + i * 23)
            phase[i] = moodHash(s + i * 31) * (PI.toFloat() * 2f)
            curl[i] = (moodHash(s + i * 41) - 0.5f) * 20f * depth[i]
            sizeRnd[i] = moodHash(s + i * 47)
            speed[i] = when (mood) {
                TrackMood.MELANCHOLIC_RAIN -> 0.58f + 0.52f * depth[i]
                TrackMood.STORMY_DRAMA -> 0.80f + 0.68f * depth[i]
                TrackMood.GOLDEN_HOUR -> 0.022f + 0.026f * depth[i]
                TrackMood.EUPHORIC_ELECTRIC -> 0.072f + 0.105f * depth[i]
                TrackMood.DARK_RAGE -> 0.115f + 0.155f * depth[i]
                TrackMood.COSMIC_AMBIENT -> 0.004f + 0.006f * depth[i]
                TrackMood.CITY_BOKEH -> 0.008f + 0.012f * depth[i]
                TrackMood.TENDER_BLOSSOM -> 0.062f + 0.072f * depth[i]
                TrackMood.COZY_HEARTH -> 0.022f + 0.026f * depth[i]
                TrackMood.MYSTIC_AURORA -> 0.020f + 0.024f * depth[i]
            }
        }
        if (mood == TrackMood.MELANCHOLIC_RAIN) {
            for (i in 0 until dropCount) {
                val leftSide = (i % 2 == 0)
                val band = moodHash(s + 800 + i * 19) * 0.22f
                dropX[i] = if (leftSide) 0.04f + band else 0.74f + band
                dropY[i] = moodHash(s + 800 + i * 23) * 1.24f - 0.12f
                dropScale[i] = 0.62f + moodHash(s + 800 + i * 29) * 0.78f
                dropSpeed[i] = 0.024f + moodHash(s + 800 + i * 31) * 0.046f
                dropPhase[i] = moodHash(s + 800 + i * 37) * (PI.toFloat() * 2f)
            }
        }
        if (mood == TrackMood.COSMIC_AMBIENT) {
            for (i in 0 until starCount) {
                starX[i] = moodHash(s + 1400 + i * 11)
                starY[i] = moodHash(s + 1400 + i * 13)
                starMag[i] = moodHash(s + 1400 + i * 19).pow(3.4f)
                starColorIdx[i] = i % 5
            }
        }
        lightningFlash = 0f
        nextLightningAt = 2.6f
    }

    fun step(mood: TrackMood, dtSec: Float, t: Float, highPulse: Float = 0f) {
        ensureMood(mood)
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        when (mood) {
            TrackMood.MELANCHOLIC_RAIN -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrapRange(x[i] - v * 0.16f * dt, -0.14f, 1.14f)
                    y[i] = wrapRange(y[i] + v * dt, -0.14f, 1.14f)
                }
                for (i in 0 until dropCount) {
                    val s = sin(t * 0.9f + dropPhase[i])
                    val slip = 0.55f + 0.45f * s * s
                    dropY[i] = wrapRange(dropY[i] + dropSpeed[i] * slip * dt, -0.16f, 1.16f)
                }
            }
            TrackMood.STORMY_DRAMA -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrapRange(x[i] - v * 0.34f * dt, -0.14f, 1.14f)
                    y[i] = wrapRange(y[i] + v * dt, -0.14f, 1.14f)
                }
                lightningFlash *= exp(-4.8f * dt)
                if (lightningFlash < 0.03f && (t >= nextLightningAt || highPulse > 0.72f)) {
                    val slot = (t * 3.1f).toInt()
                    lightningBoltX = 0.24f + moodHash(slot * 71 + 17) * 0.52f
                    lightningSeed = 911 + slot * 17
                    lightningFlash = 0.92f
                    nextLightningAt = t + 3.4f + moodHash(slot * 37) * 3.0f
                }
            }
            TrackMood.TENDER_BLOSSOM -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrapRange(x[i] + (v * 0.55f + sin(t * 0.85f + phase[i]) * 0.016f) * dt, -0.14f, 1.14f)
                    y[i] = wrapRange(y[i] + v * dt, -0.14f, 1.14f)
                }
            }
            TrackMood.DARK_RAGE -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrapRange(x[i] + sin(t * 1.15f + phase[i]) * 0.028f * dt, -0.12f, 1.12f)
                    y[i] = wrapRange(y[i] - v * dt, -0.14f, 1.14f)
                }
            }
            TrackMood.EUPHORIC_ELECTRIC, TrackMood.GOLDEN_HOUR, TrackMood.COZY_HEARTH, TrackMood.MYSTIC_AURORA -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrapRange(x[i] + sin(t * 0.65f + phase[i]) * 0.015f * dt, -0.12f, 1.12f)
                    y[i] = wrapRange(y[i] - v * dt, -0.14f, 1.14f)
                }
            }
            TrackMood.COSMIC_AMBIENT -> {
                for (i in 0 until starCount) {
                    starX[i] = wrap01(starX[i] + 0.0018f * dt)
                }
            }
            TrackMood.CITY_BOKEH -> {
                for (i in 0 until maxParticles) {
                    val dir = if (i % 2 == 0) 1f else -1f
                    x[i] = wrapRange(x[i] + speed[i] * dir * dt, -0.14f, 1.14f)
                }
            }
        }
    }
}

internal class CachedTintFilters {
    private var lastPriArgb = -1
    private var lastSecArgb = -1
    private var lastHiArgb = -1
    var priFilter: ColorFilter = ColorFilter.tint(Color.White, BlendMode.Modulate)
    var secFilter: ColorFilter = ColorFilter.tint(Color.White, BlendMode.Modulate)
    var hiFilter: ColorFilter = ColorFilter.tint(Color.White, BlendMode.Modulate)
    var warmFilter: ColorFilter = ColorFilter.tint(Color(0xFFFFF4D2), BlendMode.Modulate)
    var warmAmberFilter: ColorFilter = ColorFilter.tint(Color(0xFFF59E0B), BlendMode.Modulate)
    var emberFilter: ColorFilter = ColorFilter.tint(Color(0xFFFFF3CC), BlendMode.Modulate)
    var petalAFilter: ColorFilter = ColorFilter.tint(Color(0xFFF472B6), BlendMode.Modulate)
    var petalBFilter: ColorFilter = ColorFilter.tint(Color(0xFFFBCFE8), BlendMode.Modulate)
    var sporeAFilter: ColorFilter = ColorFilter.tint(Color(0xFF2DD4BF), BlendMode.Modulate)
    var sporeBFilter: ColorFilter = ColorFilter.tint(Color(0xFFA78BFA), BlendMode.Modulate)
    var orangeFilter: ColorFilter = ColorFilter.tint(Color(0xFFF97316), BlendMode.Modulate)
    var rainTintFilter: ColorFilter = ColorFilter.tint(Color(0xFFDCEEFF), BlendMode.Modulate)
    val ashFilter: ColorFilter = ColorFilter.tint(Color(0xFF1F0E0E), BlendMode.Modulate)
    var bokehFilters: Array<ColorFilter> = arrayOf(hiFilter, priFilter, secFilter, orangeFilter)

    private fun quant(c: Color): Int =
        (((c.red * 31f).roundToInt() shl 10) or ((c.green * 31f).roundToInt() shl 5) or (c.blue * 31f).roundToInt())

    fun sync(pri: Color, sec: Color, hi: Color) {
        val pq = quant(pri)
        val sq = quant(sec)
        val hq = quant(hi)
        if (pq == lastPriArgb && sq == lastSecArgb && hq == lastHiArgb) return
        lastPriArgb = pq
        lastSecArgb = sq
        lastHiArgb = hq
        priFilter = ColorFilter.tint(pri, BlendMode.Modulate)
        secFilter = ColorFilter.tint(sec, BlendMode.Modulate)
        hiFilter = ColorFilter.tint(hi, BlendMode.Modulate)
        warmFilter = ColorFilter.tint(lerp(lerp(pri, Color(0xFFF59E0B), 0.35f), Color(0xFFFFF4D2), 0.42f), BlendMode.Modulate)
        warmAmberFilter = ColorFilter.tint(lerp(lerp(pri, Color(0xFFF59E0B), 0.42f), Color(0xFFFEF08A), 0.30f), BlendMode.Modulate)
        emberFilter = ColorFilter.tint(lerp(lerp(sec, Color(0xFFF97316), 0.38f), Color(0xFFFFF3CC), 0.45f), BlendMode.Modulate)
        petalAFilter = ColorFilter.tint(lerp(pri, Color(0xFFF472B6), 0.32f), BlendMode.Modulate)
        petalBFilter = ColorFilter.tint(lerp(sec, Color(0xFFFBCFE8), 0.36f), BlendMode.Modulate)
        sporeAFilter = ColorFilter.tint(lerp(pri, Color(0xFF2DD4BF), 0.32f), BlendMode.Modulate)
        sporeBFilter = ColorFilter.tint(lerp(sec, Color(0xFFA78BFA), 0.28f), BlendMode.Modulate)
        rainTintFilter = ColorFilter.tint(lerp(hi, Color.White, 0.55f), BlendMode.Modulate)
        bokehFilters = arrayOf(hiFilter, priFilter, secFilter, orangeFilter)
    }
}

private val STAR_COLORS = arrayOf(
    Color(0xFFCADBFF),
    Color.White,
    Color(0xFFFFF1DA),
    Color(0xFFFFD3A0),
    Color(0xFF9AC5FF),
)

private val BOLT_GLOW_STROKE = Stroke(width = 13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val BOLT_MID_STROKE = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val BOLT_CORE_STROKE = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun smootherStep01(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

@Immutable
class MoodEffectsState internal constructor(
    internal val active: Boolean,
    internal val pool: MoodCrossfadePool,
    internal val timeSec: () -> Float,
    internal val energy: () -> Float,
    internal val bassPulse: () -> Float,
    internal val highPulse: () -> Float,
    internal val visibilityAlpha: () -> Float,
    internal val frameTick: () -> Int,
    internal val rootWidthPxProvider: () -> Float,
    internal val rootHeightPxProvider: () -> Float,
    internal val pageOffsetProvider: () -> Float,
    internal val sprites: MoodSpriteAtlas,
    internal val tints: CachedTintFilters,
    internal val scratchPath: Path,
    internal val primaryColor: () -> Color,
    internal val secondaryColor: () -> Color,
)

val LocalMoodEffectsState = compositionLocalOf<MoodEffectsState?> { null }

@Composable
fun rememberMoodEffectsState(
    enabled: Boolean,
    targetMood: TrackMood,
    isPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    visibilityProvider: () -> Float,
    primaryColorProvider: () -> Color,
    secondaryColorProvider: () -> Color,
    rootWidthPxProvider: () -> Float = { 0f },
    rootHeightPxProvider: () -> Float = { 0f },
    pageOffsetProvider: () -> Float = { 0f },
    onFrameTick: () -> Unit = {},
): MoodEffectsState {
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythm by rememberUpdatedState(rhythmProvider)
    val latestVisibility by rememberUpdatedState(visibilityProvider)
    val latestPri by rememberUpdatedState(primaryColorProvider)
    val latestSec by rememberUpdatedState(secondaryColorProvider)
    val latestRootW by rememberUpdatedState(rootWidthPxProvider)
    val latestRootH by rememberUpdatedState(rootHeightPxProvider)
    val latestPageOffset by rememberUpdatedState(pageOffsetProvider)
    val latestOnTick by rememberUpdatedState(onFrameTick)

    val sprites = remember { buildMoodSpriteAtlas() }
    val pool = remember { MoodCrossfadePool(targetMood) }
    val tints = remember { CachedTintFilters() }
    val scratchPath = remember { Path() }

    val timeSecRef = remember { floatArrayOf(0f) }
    val energyRef = remember { floatArrayOf(0.20f) }
    val bassRef = remember { floatArrayOf(0f) }
    val highRef = remember { floatArrayOf(0f) }
    val visRef = remember { floatArrayOf(0f) }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(targetMood) {
        pool.setTarget(targetMood)
    }

    LaunchedEffect(enabled, animationsActive) {
        if (!enabled || !animationsActive) {
            visRef[0] = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var lastBackdropNotify = 0L
        var lastStepNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val minInterval = if (latestIsPlaying) 12_000_000L else 16_000_000L
                if (lastStepNanos != 0L && (now - lastStepNanos) < minInterval) return@withFrameNanos
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                lastStepNanos = now
                val targetVis = latestVisibility().coerceIn(0f, 1f)
                visRef[0] += (targetVis - visRef[0]) * (1f - exp(-7.5f * dt))
                if (visRef[0] <= 0.01f && targetVis <= 0.01f) return@withFrameNanos

                val r = if (latestIsPlaying) latestRhythm() else AudioRhythmSnapshot.ZERO
                val eTarget = if (latestIsPlaying) r.energy else 0f
                energyRef[0] += (eTarget - energyRef[0]) * (1f - exp(-6.0f * dt))
                bassRef[0] += (r.bassPulse - bassRef[0]) * (1f - exp(-11.0f * dt))
                highRef[0] += (r.highPulse - highRef[0]) * (1f - exp(-10.0f * dt))

                val t = timeSecRef[0] + dt
                timeSecRef[0] = t
                val isTransitioning = pool.step(dt, t, highRef[0])

                frameTick++
                val notifyInterval = if (isTransitioning) 16_000_000L else 32_000_000L
                if (lastBackdropNotify == 0L || (now - lastBackdropNotify) >= notifyInterval) {
                    lastBackdropNotify = now
                    latestOnTick()
                }
            }
        }
    }

    return remember(enabled, sprites) {
        MoodEffectsState(
            active = enabled,
            pool = pool,
            timeSec = { timeSecRef[0] },
            energy = { energyRef[0] },
            bassPulse = { bassRef[0] },
            highPulse = { highRef[0] },
            visibilityAlpha = { visRef[0] },
            frameTick = { frameTick },
            rootWidthPxProvider = { latestRootW() },
            rootHeightPxProvider = { latestRootH() },
            pageOffsetProvider = { latestPageOffset() },
            sprites = sprites,
            tints = tints,
            scratchPath = scratchPath,
            primaryColor = { latestPri() },
            secondaryColor = { latestSec() },
        )
    }
}

@Composable
fun MoodBackdropLayer(modifier: Modifier = Modifier) {
    val state = LocalMoodEffectsState.current ?: return
    if (!state.active) return

    PlatformMoodBackdropCanvas(
        frameTickProvider = state.frameTick,
        slotCountProvider = { state.pool.activeCount },
        slotMoodsProvider = { state.pool.moodIndices },
        slotWeightsProvider = { state.pool.normWeights },
        slotHighPulsesProvider = { state.pool.slotHighPulses },
        timeSecProvider = state.timeSec,
        energyProvider = state.energy,
        bassPulseProvider = state.bassPulse,
        alphaProvider = state.visibilityAlpha,
        primaryColorProvider = state.primaryColor,
        secondaryColorProvider = state.secondaryColor,
        modifier = modifier,
    )

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = state.frameTick()
        val vis = state.visibilityAlpha()
        if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas
        val t = state.timeSec()
        val pri = state.primaryColor()
        val sec = state.secondaryColor()
        val hi = lerp(pri, Color.White, 0.72f)
        state.tints.sync(pri, sec, hi)
        val pool = state.pool
        val highP = state.highPulse()
        for (i in 0 until MoodCrossfadePool.MAX_SLOTS) {
            val m = pool.moods[i] ?: continue
            val w = pool.normWeights[i]
            if (w <= 0.005f) continue
            drawMoodParticles(m, pool.sims[i], foreground = false, t = t, alpha = vis * w, sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, hi = hi, highP = highP)
        }
    }
}

@Composable
fun MoodForegroundSlot(
    zIndex: Float = 9.5f,
    ownerPage: Int = -1,
    modifier: Modifier = Modifier,
) {
    val state = LocalMoodEffectsState.current ?: return
    if (!state.active) return
    // Match HolidaySnowDepthSlot root-coordinate placement so over-disc particles share full-screen
    // coordinates and never clip to deckSize or scale down when drawn over the spinning vinyl.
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
            .layout { measurable, constraints ->
                val rw = state.rootWidthPxProvider().roundToInt().takeIf { it > 1 } ?: constraints.maxWidth.coerceAtLeast(1)
                val rh = state.rootHeightPxProvider().roundToInt().takeIf { it > 1 } ?: constraints.maxHeight.coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(rw, rh))
                layout(0, 0) {
                    val pos = slotPosInRoot
                    placeable.place(-pos.x.roundToInt(), -pos.y.roundToInt())
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pageOffset = state.pageOffsetProvider()
            if (ownerPage >= 0 && abs(pageOffset - ownerPage) >= 0.999f) return@Canvas
            @Suppress("UNUSED_VARIABLE")
            val tick = state.frameTick()
            val vis = state.visibilityAlpha()
            if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas
            val t = state.timeSec()
            val pri = state.primaryColor()
            val sec = state.secondaryColor()
            val hi = lerp(pri, Color.White, 0.72f)
            state.tints.sync(pri, sec, hi)
            val pool = state.pool
            val highP = state.highPulse()
            for (i in 0 until MoodCrossfadePool.MAX_SLOTS) {
                val m = pool.moods[i] ?: continue
                val w = pool.normWeights[i]
                if (w <= 0.005f) continue
                drawMoodParticles(m, pool.sims[i], foreground = true, t = t, alpha = vis * w, sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, hi = hi, highP = highP)
            }
        }
    }
}

private fun moodHash(seed: Int): Float {
    var x = seed * 0x27d4eb2d
    x = (x xor (x ushr 15)) * -2048144789
    x = x xor (x ushr 13)
    return ((x and 0x7fffffff) % 10_000) / 10_000f
}

private fun wrap01(v: Float): Float {
    val r = v % 1f
    return if (r < 0f) r + 1f else r
}

private fun wrapRange(v: Float, lo: Float, hi: Float): Float {
    val span = hi - lo
    var r = (v - lo) % span
    if (r < 0f) r += span
    return lo + r
}

private fun discEdgeAttenuation(x: Float, y: Float, w: Float, h: Float): Float {
    val r = hypot((x - w * 0.5f) / (w * 0.44f), (y - h * 0.5f) / (h * 0.44f))
    return ((r - 0.35f) / 0.65f).coerceIn(0.24f, 1f)
}

/** Sub-pixel floating-point sprite draw (eliminates 1px micro-stutter on slow rain/dust/spores!). */
private fun DrawScope.drawSpriteAt(
    bmp: ImageBitmap,
    cx: Float,
    cy: Float,
    radius: Float,
    filter: ColorFilter,
    alpha: Float,
    quality: FilterQuality = FilterQuality.Low,
) {
    if (alpha <= 0.005f || radius <= 0.4f) return
    val d = (radius * 2f).roundToInt().coerceAtLeast(1)
    translate(left = cx - radius, top = cy - radius) {
        drawImage(
            image = bmp,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(d, d),
            alpha = alpha.coerceIn(0f, 1f),
            colorFilter = filter,
            filterQuality = quality,
        )
    }
}

private fun DrawScope.drawAiryDiffractionStar(
    glow: ImageBitmap,
    cx: Float,
    cy: Float,
    r: Float,
    filter: ColorFilter,
    alpha: Float,
) {
    drawSpriteAt(glow, cx, cy, r, filter, alpha)
    val spikeLen = (r * 2.8f).roundToInt().coerceAtLeast(2)
    val spikeThick = maxOf(1, (r * 0.22f).roundToInt())
    val a = (alpha * 0.72f).coerceIn(0f, 1f)
    translate(left = cx - spikeLen * 0.5f, top = cy - spikeThick * 0.5f) {
        drawImage(glow, IntOffset.Zero, IntSize(spikeLen, spikeThick), alpha = a, filterQuality = FilterQuality.Low)
    }
    translate(left = cx - spikeThick * 0.5f, top = cy - spikeLen * 0.5f) {
        drawImage(glow, IntOffset.Zero, IntSize(spikeThick, spikeLen), alpha = a, filterQuality = FilterQuality.Low)
    }
}

private fun DrawScope.drawFractalBolt(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    disp: Float,
    seed: Int,
    glow: Color,
    alpha: Float,
    sim: MoodParticleSimulation,
    scratchPath: Path,
) {
    if (alpha <= 0.04f) return
    val bx = sim.boltX
    val by = sim.boltY
    bx[0] = x0; by[0] = y0
    bx[16] = x1; by[16] = y1
    var step = 16
    var d = disp
    var level = 0
    while (step > 1) {
        val half = step shr 1
        var i = 0
        while (i < 16) {
            val mid = i + half
            bx[mid] = (bx[i] + bx[i + step]) * 0.5f + (moodHash(seed + level * 97 + i * 31) - 0.5f) * d
            by[mid] = (by[i] + by[i + step]) * 0.5f + (moodHash(seed + level * 131 + i * 17) - 0.5f) * d * 0.35f
            i += step
        }
        step = half
        d *= 0.52f
        level++
    }
    scratchPath.reset()
    scratchPath.moveTo(bx[0], by[0])
    for (i in 1..16) scratchPath.lineTo(bx[i], by[i])
    drawPath(scratchPath, glow.copy(alpha = 0.18f * alpha), style = BOLT_GLOW_STROKE)
    drawPath(scratchPath, glow.copy(alpha = 0.48f * alpha), style = BOLT_MID_STROKE)
    drawPath(scratchPath, Color.White.copy(alpha = 0.92f * alpha), style = BOLT_CORE_STROKE)
}

private fun viewportEdgeFade(yNorm: Float): Float =
    ((yNorm + 0.08f) / 0.16f).coerceIn(0f, 1f) * ((1.08f - yNorm) / 0.16f).coerceIn(0f, 1f)

private fun DrawScope.drawFeatheredStreak(
    bmp: ImageBitmap,
    x0: Float,
    y0: Float,
    dx: Float,
    dy: Float,
    widthPx: Float,
    filter: ColorFilter,
    alpha: Float,
) {
    if (alpha <= 0.005f) return
    val len = hypot(dx, dy)
    if (len <= 1f) return
    val cx = x0 + dx * 0.5f
    val cy = y0 + dy * 0.5f
    val wInt = widthPx.roundToInt().coerceAtLeast(2)
    val hInt = len.roundToInt().coerceAtLeast(4)
    val deg = (atan2(-dx, dy) * (180.0 / PI)).toFloat()
    translate(left = cx, top = cy) {
        rotate(degrees = deg, pivot = Offset.Zero) {
            translate(left = -wInt * 0.5f, top = -hInt * 0.5f) {
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(wInt, hInt),
                    alpha = alpha.coerceIn(0f, 1f),
                    colorFilter = filter,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

internal fun DrawScope.drawMoodParticles(
    mood: TrackMood,
    sim: MoodParticleSimulation,
    foreground: Boolean,
    t: Float,
    alpha: Float,
    sprites: MoodSpriteAtlas,
    tints: CachedTintFilters,
    scratchPath: Path,
    pri: Color,
    hi: Color,
    highP: Float,
) {
    if (alpha <= 0.01f) return
    val w = size.width
    val h = size.height
    val hScale = h / 820f
    val seed = mood.index * 1013 + if (foreground) 7000 else 200

    when (mood) {
        TrackMood.MELANCHOLIC_RAIN -> {
            val count = if (foreground) 8 else 52
            val start = if (foreground) 56 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val len = (28f + 64f * d) * hScale
                val dx = -len * 0.16f
                val yFade = viewportEdgeFade(sim.y[i])
                val baseA = (0.14f + 0.28f * d) * (if (foreground) 0.52f * edge else 0.96f) * yFade * alpha
                val sw = (2.6f + 3.4f * d) * hScale
                drawFeatheredStreak(sprites.rainStreak, x, y, dx, len, sw, tints.rainTintFilter, baseA)
            }
            if (!foreground) {
                for (i in 0 until sim.dropCount) {
                    val dwF = (18f * sim.dropScale[i] * hScale).coerceAtLeast(8f)
                    val dhF = (dwF * 1.50f).coerceAtLeast(12f)
                    val dw = dwF.roundToInt()
                    val dh = dhF.roundToInt()
                    val dxF = sim.dropX[i] * w
                    val dyF = sim.dropY[i] * h
                    val edgeFade = viewportEdgeFade(sim.dropY[i])
                    val da = (0.82f * edgeFade * alpha).coerceIn(0f, 1f)
                    if (da <= 0.02f) continue

                    // Smooth feathered vertical rivulet trail tapering seamlessly into the glass droplet.
                    val trailH = 66f * sim.dropScale[i] * hScale
                    val ph = sim.dropPhase[i]
                    val sway = sin(ph) * 2.4f
                    drawFeatheredStreak(
                        sprites.rainStreak,
                        dxF + sway,
                        dyF - trailH * 0.86f,
                        -sway,
                        trailH,
                        maxOf(3.0f, dwF * 0.24f),
                        tints.rainTintFilter,
                        da * 0.34f,
                    )

                    for (b in 1..3) {
                        val bRad = maxOf(1.8f, dwF * (0.14f - b * 0.022f))
                        val by = dyF - trailH * (b * 0.26f)
                        val bx = dxF + sin(ph + b * 2.1f) * 2.0f
                        drawSpriteAt(sprites.rainBead, bx, by, bRad, tints.rainTintFilter, da * (0.64f - b * 0.14f))
                    }
                    translate(left = dxF - dwF * 0.5f, top = dyF - dhF * 0.5f) {
                        drawImage(sprites.rainDrop, IntOffset.Zero, IntSize(dw, dh), alpha = da, colorFilter = tints.rainTintFilter, filterQuality = FilterQuality.Medium)
                    }
                }
            }
        }
        TrackMood.GOLDEN_HOUR -> {
            val count = if (foreground) 6 else 40
            val start = if (foreground) 44 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val r = (1.6f + (if (foreground) 11f else 6.8f) * d * d) * hScale
                val a = (if (foreground) 0.16f + 0.16f * d else 0.20f + 0.44f * d) * edge * alpha
                drawSpriteAt(sprites.glow, x, y, r, tints.warmFilter, a)
            }
        }
        TrackMood.EUPHORIC_ELECTRIC -> {
            val count = if (foreground) 7 else 38
            val start = if (foreground) 42 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val r = (1.8f + (if (foreground) 7.5f else 4.8f) * d * d) * hScale
                val twinkle = 0.72f + 0.28f * sin(t * 4.2f + sim.phase[i])
                drawSpriteAt(sprites.glow, x, y, r, if (i % 2 == 0) tints.priFilter else tints.secFilter, (0.28f + 0.46f * d) * twinkle * edge * alpha)
            }
            if (!foreground) {
                val glintA = (0.28f + 0.36f * highP) * alpha
                drawAiryDiffractionStar(sprites.glow, w * 0.20f, h * 0.26f, 9f * hScale, tints.priFilter, glintA)
                drawAiryDiffractionStar(sprites.glow, w * 0.80f, h * 0.68f, 9f * hScale, tints.secFilter, glintA)
            }
        }
        TrackMood.DARK_RAGE -> {
            val count = if (foreground) 8 else 36
            val start = if (foreground) 40 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val yFade = viewportEdgeFade(sim.y[i])
                val len = (14f + 32f * d) * hScale
                val cOff = sim.curl[i]
                drawFeatheredStreak(
                    sprites.rainStreak,
                    x + cOff * 0.5f,
                    y + len,
                    -cOff * 0.5f,
                    -len,
                    (3.2f + 4.4f * d) * hScale,
                    tints.emberFilter,
                    0.56f * d * edge * yFade * alpha,
                )
                drawSpriteAt(sprites.glow, x, y, (2.4f + 6.0f * d) * hScale, tints.emberFilter, 0.74f * d * edge * yFade * alpha)
            }
            val ashCount = if (foreground) 4 else 10
            for (i in 0 until ashCount) {
                val idx = 52 + i
                val ax = sim.x[idx] * w
                val ay = sim.y[idx] * h
                val yFade = viewportEdgeFade(sim.y[idx])
                val sz = (2.6f + sim.sizeRnd[idx] * 4.2f) * hScale
                rotate(degrees = t * 24f + i * 41f, pivot = Offset(ax, ay)) {
                    scale(scaleX = 1.35f, scaleY = 0.65f, pivot = Offset(ax, ay)) {
                        drawSpriteAt(sprites.glow, ax, ay, sz, tints.ashFilter, 0.42f * yFade * alpha)
                    }
                }
            }
        }
        TrackMood.COSMIC_AMBIENT -> {
            if (foreground) return
            for (i in 0 until sim.starCount) {
                val mag = sim.starMag[i]
                val twinkle = 0.74f + 0.26f * sin(t * (1.2f + mag * 2.5f) + i)
                drawCircle(STAR_COLORS[sim.starColorIdx[i]].copy(alpha = (0.22f + mag * 0.70f) * twinkle * alpha), 0.5f + mag * 2.0f, Offset(sim.starX[i] * w, sim.starY[i] * h))
            }
            val progress = wrap01(t * 0.048f)
            val cometFade = (progress / 0.14f).coerceIn(0f, 1f) * ((1f - progress) / 0.18f).coerceIn(0f, 1f)
            if (cometFade > 0.01f) {
                val sx = w * (1.06f - progress * 0.88f)
                val sy = h * (0.08f + progress * 0.32f)
                val tailLen = (w * 0.16f).roundToInt().coerceAtLeast(4)
                val tailH = (9f * hScale).roundToInt().coerceAtLeast(2)
                translate(left = sx, top = sy) {
                    rotate(degrees = -28f, pivot = Offset.Zero) {
                        translate(left = 0f, top = -tailH * 0.5f) {
                            drawImage(sprites.glow, IntOffset.Zero, IntSize(tailLen, tailH), alpha = (0.58f * cometFade * alpha).coerceIn(0f, 1f), colorFilter = tints.secFilter, filterQuality = FilterQuality.Low)
                        }
                    }
                }
                drawAiryDiffractionStar(sprites.glow, sx, sy, 9.5f * hScale, tints.secFilter, 0.84f * cometFade * alpha)
            }
            for (i in 0 until 4) {
                val sx2 = (0.10f + moodHash(seed + i * 37) * 0.80f) * w
                val sy2 = (0.08f + moodHash(seed + i * 43) * 0.68f) * h
                val r = (7f + moodHash(seed + i * 53) * 5f) * hScale
                drawAiryDiffractionStar(sprites.glow, sx2, sy2, r, if (i % 2 == 0) tints.priFilter else tints.secFilter, 0.68f * (0.72f + 0.28f * sin(t * 1.8f + i * 2.4f)) * alpha)
            }
        }
        TrackMood.CITY_BOKEH -> {
            if (foreground) return
            val filters = tints.bokehFilters
            for (i in 0 until 20) {
                val x = sim.x[i] * w
                val y = (0.56f + (sim.sizeRnd[i] - 0.5f) * 0.16f) * h
                val r = (4f + sim.depth[i] * 9f) * hScale
                drawSpriteAt(sprites.bokeh, x, y, r, filters[i % 4], (0.26f + sim.depth[i] * 0.24f) * alpha)
            }
            for (i in 0 until 14) {
                val idx = 22 + i
                val x = sim.x[idx] * w
                val y = (0.12f + sim.sizeRnd[idx] * 0.72f) * h
                val r = (14f + sim.depth[idx] * 24f) * hScale
                drawSpriteAt(sprites.bokeh, x, y, r, filters[(i + 1) % 4], (0.16f + sim.depth[idx] * 0.14f) * alpha)
            }
        }
        TrackMood.TENDER_BLOSSOM -> {
            val count = if (foreground) 7 else 24
            val start = if (foreground) 28 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val sz = (10f + (if (foreground) 30f else 21f) * d) * hScale
                val rot = sim.phase[i] * 57.3f + t * (16f + 16f * d)
                val squashY = 0.38f + 0.62f * abs(sin(t * 1.05f + sim.phase[i]))
                translate(left = x, top = y) {
                    rotate(degrees = rot, pivot = Offset.Zero) {
                        scale(scaleX = 1f, scaleY = squashY, pivot = Offset.Zero) {
                            drawSpriteAt(sprites.petal, 0f, 0f, sz * 0.5f, if (i % 3 == 0) tints.petalBFilter else tints.petalAFilter, (if (foreground) 0.44f * edge else 0.38f + 0.42f * d) * alpha)
                        }
                    }
                }
            }
        }
        TrackMood.STORMY_DRAMA -> {
            if (!foreground && sim.lightningFlash > 0.04f) {
                val bx = w * sim.lightningBoltX
                drawFractalBolt(bx, 0f, bx - w * 0.12f, h * 0.60f, 54f * hScale, sim.lightningSeed, hi, sim.lightningFlash * alpha, sim, scratchPath)
            }
            val count = if (foreground) 8 else 48
            val start = if (foreground) 52 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val len = (30f + 58f * d) * hScale
                val yFade = viewportEdgeFade(sim.y[i])
                val baseA = (0.14f + 0.24f * d) * (if (foreground) 0.52f * edge else 1f) * yFade * alpha
                val sw = (2.8f + 3.4f * d) * hScale
                drawFeatheredStreak(sprites.rainStreak, x, y, -len * 0.34f, len, sw, tints.rainTintFilter, baseA)
            }
        }
        TrackMood.COZY_HEARTH -> {
            if (!foreground) {
                for (i in 0 until 12) {
                    val u = 0.06f + i / 11f * 0.88f
                    val x = u * w
                    val sag = sin(i / 11f * PI.toFloat()) * 42f * hScale
                    val y = h * 0.16f + sag + (sim.sizeRnd[i] - 0.5f) * 10f
                    val r = (18f + sim.depth[i] * 12f) * hScale
                    val sway = 0.82f + 0.18f * sin(t * 1.4f + i)
                    drawSpriteAt(sprites.glow, x, y, r, tints.warmAmberFilter, (0.12f + sim.sizeRnd[i] * 0.08f) * sway * alpha)
                }
            }
            val count = if (foreground) 5 else 24
            val start = if (foreground) 26 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = (0.06f + sim.x[i] * 0.88f) * w
                val y = (0.18f + sim.y[i] * 0.76f) * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val r = (3.5f + (if (foreground) 11f else 8f) * d * d) * hScale
                val pulse = 0.65f + 0.35f * sin(t * 2.0f + sim.phase[i])
                drawSpriteAt(sprites.glow, x, y, r, tints.warmAmberFilter, (0.36f + 0.42f * d) * pulse * edge * alpha)
            }
        }
        TrackMood.MYSTIC_AURORA -> {
            val count = if (foreground) 7 else 36
            val start = if (foreground) 40 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = (0.08f + sim.y[i] * 0.86f) * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val r = (1.6f + (if (foreground) 6f else 3.8f) * d) * hScale
                val twinkle = 0.62f + 0.38f * sin(t * 1.8f + sim.phase[i])
                drawSpriteAt(sprites.glow, x, y, r, if (i % 3 == 0) tints.sporeBFilter else tints.sporeAFilter, (0.26f + 0.46f * d) * twinkle * edge * alpha)
            }
        }
    }
}

@Composable
internal fun FallbackMoodBackdropCanvas(
    frameTickProvider: () -> Int,
    slotMoodsProvider: () -> IntArray,
    slotWeightsProvider: () -> FloatArray,
    slotCountProvider: () -> Int,
    timeSecProvider: () -> Float,
    alphaProvider: () -> Float,
    primaryColorProvider: () -> Color,
    secondaryColorProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val vis = alphaProvider().coerceIn(0f, 1f)
        val count = slotCountProvider()
        if (vis <= 0.01f || count <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
        val pri = primaryColorProvider()
        val sec = secondaryColorProvider()
        val t = timeSecProvider()
        val moods = slotMoodsProvider()
        val weights = slotWeightsProvider()
        val xShift = sin(t * 0.35f) * size.width * 0.08f
        for (i in 0 until count) {
            val w = weights[i]
            if (w <= 0.005f || moods[i] < 0) continue
            val yPos = when (moods[i]) {
                3, 8 -> size.height * 0.92f
                9 -> size.height * 0.34f
                else -> size.height * 0.56f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(pri.copy(alpha = 0.24f * vis * w), sec.copy(alpha = 0.12f * vis * w), Color.Transparent),
                    center = Offset(size.width * 0.5f + xShift, yPos),
                    radius = size.maxDimension * 0.68f,
                ),
                radius = size.maxDimension * 0.68f,
                center = Offset(size.width * 0.5f + xShift, yPos),
            )
        }
    }
}
