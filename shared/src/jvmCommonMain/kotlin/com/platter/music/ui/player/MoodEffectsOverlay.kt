package com.platter.music.ui.player

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.platter.music.domain.model.TrackMood
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformMoodBackdropCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single-pass premultiplied-alpha atmospheric overlay shader for the 10 track moods.
 * Leaves the underlying cover-derived accent backdrop intact (never overrides priority color).
 * Zero loops, zero recursion, AGSL + SkSL compatible.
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
    float hash21(float2 p) {
        p = fract(p * float2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
    }
    float3 mod289_3(float3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    float2 mod289_2(float2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    float3 permute_3(float3 x) { return mod289_3(((x * 34.0) + 10.0) * x); }
    float snoise(float2 v) {
        const float C_x = 0.211324865405187;
        const float C_y = 0.366025403784439;
        const float C_z = -0.577350269189626;
        const float C_w = 0.024390243902439;
        float2 i = floor(v + dot(v, float2(C_y, C_y)));
        float2 x0 = v - i + dot(i, float2(C_x, C_x));
        float2 i1 = (x0.x > x0.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);
        float4 x12 = float4(x0.x, x0.y, x0.x, x0.y) + float4(C_x, C_x, C_z, C_z);
        x12.xy -= i1;
        i = mod289_2(i);
        float3 p = permute_3(permute_3(i.y + float3(0.0, i1.y, 1.0)) + i.x + float3(0.0, i1.x, 1.0));
        float3 m = max(0.5 - float3(dot(x0, x0), dot(x12.xy, x12.xy), dot(x12.zw, x12.zw)), 0.0);
        m = m * m;
        m = m * m;
        float3 x = 2.0 * fract(p * C_w) - 1.0;
        float3 h = abs(x) - 0.5;
        float3 ox = floor(x + 0.5);
        float3 a0 = x - ox;
        m *= 1.79284291400159 - 0.85373472095314 * (a0 * a0 + h * h);
        float3 g;
        g.x = a0.x * x0.x + h.x * x0.y;
        g.yz = a0.yz * x12.xz + h.yz * x12.yw;
        return 130.0 * dot(m, g);
    }
    float fbm3(float2 p) {
        float v = 0.0;
        v += 0.54 * (snoise(p) * 0.5 + 0.5);
        v += 0.30 * (snoise(p * 2.03 + float2(4.1, -2.3)) * 0.5 + 0.5);
        v += 0.16 * (snoise(p * 4.11 + float2(-1.7, 5.2)) * 0.5 + 0.5);
        return clamp(v, 0.0, 1.0);
    }
    float2 rainDrop(float2 uv, float scale, float seed, float t) {
        float2 shift = float2(seed, seed * 0.7 - t * (0.14 + 0.04 * hash21(float2(seed, 3.7))));
        float2 gv = fract(uv * scale + shift) - 0.5;
        float2 id = floor(uv * scale + shift);
        float h = hash21(id + seed);
        float h2 = hash21(id * 2.31 + seed);
        if (h < 0.42) return float2(0.0);
        float xOff = (h2 - 0.5) * 0.52 + sin(t * 0.9 + h * 12.0) * 0.03;
        float yOff = (h - 0.5) * 0.46;
        float2 d = gv - float2(xOff, yOff);
        d.y *= 0.82;
        float rad = 0.08 + 0.095 * h2;
        float dist = length(d);
        if (dist < rad) {
            float nz = sqrt(max(0.0, 1.0 - sq(dist / max(rad, 0.001))));
            return (d / max(rad, 0.001)) * nz;
        }
        if (h > 0.76 && gv.y < yOff && gv.y > -0.5) {
            float dx = abs(gv.x - xOff - sin(gv.y * 14.0 + h * 6.0) * 0.018);
            float tw = rad * 0.24 * (1.0 - (yOff - gv.y) * 0.88);
            if (dx < tw) return float2((gv.x - xOff) / max(tw, 0.001) * 0.36, 0.12);
        }
        return float2(0.0);
    }

    half4 main(float2 fc) {
        float2 uv = fc / max(u_res, float2(1.0));
        float aspect = u_res.x / max(u_res.y, 1.0);
        float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.45);
        float dC = length(p);
        float t = u_time;

        float n1 = fbm3(uv * float2(2.8, 2.3) + float2(t * 0.025, -t * 0.015));
        float n2 = fbm3(uv * float2(4.6, 3.8) + float2(n1 * 1.2 - t * 0.02, -n1 * 0.9 + t * 0.018));

        float3 col = float3(0.0);
        float a = 0.0;

        if (u_mode < 0.5) {
            // 01 Melancholic Rain: condensation mist + distant soft lights + falling glass droplets on edges
            float mist = smoothstep(0.22, 1.0, uv.y) * (0.35 + 0.65 * n2);
            float b1 = exp(-dot(uv - float2(0.18, 0.64), uv - float2(0.18, 0.64)) * 9.0);
            float b2 = exp(-dot(uv - float2(0.84, 0.58), uv - float2(0.84, 0.58)) * 10.0);
            float b3 = exp(-dot(uv - float2(0.32, 0.78), uv - float2(0.32, 0.78)) * 14.0);
            col += u_pri * (0.28 * mist + 0.28 * b1);
            col += mix(u_sec, float3(1.0, 0.74, 0.42), 0.35) * (0.22 * b2 + 0.16 * b3);
            col += u_hi * 0.10 * exp(-sq(uv.y - 0.08) * 12.0) * (0.5 + 0.5 * n1);
            a = clamp(0.16 * mist + 0.24 * (b1 + b2) + 0.08 * n2, 0.0, 0.52);

            // Wet glass droplets & rivulets concentrated gently along window flanks
            float sideMask = smoothstep(0.08, 0.38, abs(uv.x - 0.5) * 2.0) * 0.90 + 0.14;
            float2 aUv = float2(uv.x * aspect, uv.y);
            float2 dn = (rainDrop(aUv, 6.8, 1.3, t * 0.75) + rainDrop(aUv, 12.5, 7.9, t * 0.55) * 0.72) * sideMask;
            float mag = length(dn);
            if (mag > 0.02) {
                float2 nn = dn / mag;
                float spec = pow(max(0.0, dot(nn, normalize(float2(-0.55, -0.75)))), 7.0) * smoothstep(0.28, 1.0, mag);
                float botC = pow(max(0.0, dot(nn, normalize(float2(0.25, 0.92)))), 4.0) * smoothstep(0.35, 1.0, mag);
                float rim = smoothstep(0.70, 1.05, mag) * 0.28;
                col += u_hi * (spec * 0.85 + botC * 0.30) + u_pri * rim * 0.45;
                a = max(a, clamp(mag * 0.36 + spec * 0.65, 0.0, 0.72));
            }
        } else if (u_mode < 1.5) {
            // 02 Nostalgic Golden Hour: cloud-broken crepuscular sun shafts + warm horizon + anamorphic glint
            float horiz = exp(-sq((uv.y - 0.64) * 3.4));
            float2 sunOff = float2(-0.62 * aspect, -0.34);
            float2 ds = p - sunOff;
            float dSun = length(ds);
            float ang = atan(ds.y, ds.x);
            float occ = fbm3(float2(ang * 3.2 + 1.4 + t * 0.03, 1.8));
            float shaft = pow(max(0.0, occ * 1.35 - 0.36), 1.9) * exp(-dSun * 0.95) * smoothstep(0.0, 0.55, uv.x + 0.25);
            float anam = exp(-sq((uv.y - 0.20) * 18.0)) * exp(-sq((uv.x - 0.22) * 1.8));
            float warm = 0.48 + 0.52 * u_energy;
            float3 warmPri = mix(u_pri, float3(0.96, 0.62, 0.14), 0.38);
            float3 warmSec = mix(u_sec, float3(0.98, 0.48, 0.52), 0.30);
            col += warmPri * (0.46 * exp(-dSun * 1.35) + 0.42 * shaft * warm + 0.20 * horiz);
            col += warmSec * (0.24 * horiz * (0.4 + 0.6 * n1));
            col += u_hi * (0.22 * exp(-dSun * 2.5) + 0.26 * anam * (0.7 + 0.3 * u_highP));
            a = clamp(0.28 * exp(-dSun * 1.3) + 0.40 * shaft + 0.22 * horiz + 0.20 * anam, 0.0, 0.62);
        } else if (u_mode < 2.5) {
            // 03 Euphoric Electric: crossing volumetric concert stage beams through haze
            float sway = sin(t * (0.55 + 0.35 * u_energy)) * 0.09;
            float b1 = exp(-sq((uv.x - (0.14 + sway + uv.y * 0.52)) * 6.0)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b2 = exp(-sq((uv.x - (0.86 - sway - uv.y * 0.48)) * 5.8)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b3 = exp(-sq((uv.x - (0.50 + sway * 0.6 + (uv.y - 0.1) * 0.20)) * 7.8)) * (1.0 - uv.y * 0.65);
            float haze = 0.38 + 0.62 * n2;
            float pulse = 0.72 + 0.52 * u_bassP;
            col += u_pri * (0.48 * b1 * haze + 0.22 * b3 * haze) * pulse;
            col += u_sec * (0.48 * b2 * haze + 0.20 * exp(-sq((uv.y - 0.92) * 4.2)) * n1) * pulse;
            col += u_hi * (0.20 * (b1 + b2) * exp(-sq(uv.y - 0.42) * 4.2) * (0.5 + 0.5 * u_highP));
            a = clamp((b1 + b2) * haze * 0.44 * pulse + b3 * 0.22, 0.0, 0.68);
        } else if (u_mode < 3.5) {
            // 04 Heavy Bass & Rage: rising pyroclastic smoke rim-lit from molten fire floor
            float smoke = fbm3(uv * float2(3.2, 2.7) + float2(n1 * 0.85, t * 0.24 - uv.y * 2.1));
            float billow = smoothstep(0.28, 0.86, smoke);
            float fireBed = pow(smoothstep(0.38, 1.04, uv.y), 1.65);
            float coreHot = exp(-dot((uv - float2(0.50, 1.02)) * float2(0.85, 1.5), (uv - float2(0.50, 1.02)) * float2(0.85, 1.5)) * 4.0);
            float beat = 0.75 + 0.55 * u_bassP;
            float3 fiPri = mix(u_pri, float3(0.94, 0.26, 0.16), 0.36);
            float3 fiSec = mix(u_sec, float3(0.98, 0.45, 0.10), 0.35);
            float rimSmoke = smoothstep(0.56, 0.84, smoke) * (1.0 - smoothstep(0.05, 0.88, 1.0 - uv.y));
            col += fiPri * (0.58 * fireBed * (0.45 + 0.55 * (1.0 - billow * 0.58)) + 0.18 * rimSmoke) * beat;
            col += fiSec * (0.42 * coreHot * (0.65 + 0.35 * n2)) * beat;
            col += u_hi * 0.22 * pow(max(0.0, coreHot), 1.8) * beat;
            a = clamp((0.46 * fireBed + 0.26 * rimSmoke + 0.18 * coreHot) * (0.8 + 0.25 * u_bassP), 0.0, 0.70);
        } else if (u_mode < 4.5) {
            // 05 Cosmic Ambient: JWST emission nebula carved by dark molecular dust lanes
            float neb1 = fbm3(uv * float2(2.3, 2.0) + float2(n2 * 0.95 + t * 0.015, -n2 * 0.7));
            float neb2 = fbm3(uv * float2(3.6, 3.1) + float2(-2.1 - t * 0.012, n1 * 1.1));
            float ridge = pow(smoothstep(0.30, 0.85, neb1), 1.45);
            float dust = smoothstep(0.46, 0.80, fbm3(uv * float2(3.0, 4.0) + float2(0.8 + n2 * 0.4, -1.2)));
            float band = exp(-sq((uv.y - (0.68 - uv.x * 0.38)) * 3.0));
            float3 gas = u_pri * (0.42 * ridge * (0.35 + 0.65 * band))
                       + u_sec * (0.36 * smoothstep(0.44, 0.92, neb2) * band)
                       + u_hi * (0.12 * exp(-dot(uv - float2(0.44, 0.48), uv - float2(0.44, 0.48)) * 6.0));
            gas *= (1.0 - 0.58 * dust * band);
            col += gas * (0.82 + 0.28 * u_energy);
            a = clamp((0.36 * ridge + 0.28 * band * (1.0 - dust * 0.45)) * 0.95, 0.0, 0.56);
        } else if (u_mode < 5.5) {
            // 06 Late-Night City Bokeh: horizon glow + wet-asphalt shimmering neon reflections
            float horiz = exp(-sq((uv.y - 0.68) * 5.8));
            float wet = smoothstep(0.66, 1.0, uv.y);
            float s1 = exp(-sq((uv.x - 0.24) * 4.8)) * wet * (0.5 + 0.5 * sin(uv.y * 52.0 - t * 1.8 + n1 * 4.0));
            float s2 = exp(-sq((uv.x - 0.74) * 4.4)) * wet * (0.5 + 0.5 * sin(uv.y * 58.0 + t * 1.5 - n2 * 3.5));
            float s3 = exp(-sq((uv.x - 0.50) * 6.2)) * wet * (0.5 + 0.5 * cos(uv.y * 46.0 - t * 1.3 + n1 * 3.0));
            col += u_pri * (0.22 * exp(-dC * dC * 2.6) + 0.34 * s1);
            col += u_sec * (0.36 * s2 + 0.16 * horiz);
            col += u_hi * (0.16 * horiz * (0.45 + 0.55 * n1) + 0.28 * s3);
            a = clamp(0.18 * horiz + 0.44 * (s1 + s2 + s3) + 0.08 * exp(-dC * dC * 2.2), 0.0, 0.56);
        } else if (u_mode < 6.5) {
            // 07 Tender Blossom: velvety twilight blush dusk wash & mist
            float duskBand = exp(-sq((uv.y - 0.68) * 2.4));
            float topGlow = exp(-dot(uv - float2(0.72, 0.08), uv - float2(0.72, 0.08)) * 2.6);
            float mist = smoothstep(0.36, 1.0, uv.y) * (0.38 + 0.62 * n1);
            float3 softPri = mix(u_pri, float3(0.96, 0.48, 0.72), 0.30);
            col += softPri * (0.30 * duskBand * (0.65 + 0.35 * n2) + 0.14 * topGlow);
            col += mix(u_sec, float3(0.99, 0.78, 0.78), 0.35) * (0.16 * mist);
            a = clamp(0.28 * duskBand + 0.18 * mist + 0.10 * topGlow, 0.0, 0.48);
        } else if (u_mode < 7.5) {
            // 08 Stormy Drama: sculpted cumulonimbus cloud banks + internal sheet-lightning scattering
            float cLo = fbm3(uv * float2(3.0, 2.2) + float2(t * 0.09 + n1 * 0.7, 0.5));
            float cHi = fbm3(uv * float2(5.2, 3.6) + float2(-1.4 - t * 0.06, n2 * 0.6));
            float ridge = smoothstep(0.36, 0.88, cLo * 0.66 + cHi * 0.34);
            float crevice = (1.0 - smoothstep(0.24, 0.58, cLo)) * (0.4 + 0.6 * cHi);
            float flashWave = pow(max(0.0, sin(t * 1.15) * sin(t * 2.7 + 1.1)), 12.0);
            float flash = clamp(flashWave * 0.95 + u_highP * 0.45 + u_bassP * 0.30, 0.0, 1.0);
            float sCore = exp(-dot(uv - float2(0.68, 0.25), uv - float2(0.68, 0.25)) * 4.5);
            float sWide = exp(-dot(uv - float2(0.66, 0.30), uv - float2(0.66, 0.30)) * 1.4);
            col += u_pri * (0.28 * ridge * (1.0 - uv.y * 0.45) + 0.54 * sWide * crevice * flash);
            col += u_sec * (0.16 * (1.0 - ridge) * exp(-dC * dC * 1.8));
            col += u_hi * (0.58 * sCore * flash * (0.5 + 0.5 * crevice));
            a = clamp(0.28 * ridge + 0.52 * sWide * flash + 0.14 * crevice, 0.0, 0.72);
        } else if (u_mode < 8.5) {
            // 09 Cozy Hearth: chiaroscuro warm golden firepool + gentle rising wood-smoke curls
            float pool = exp(-dot((uv - float2(0.50, 0.96)) * float2(0.90, 1.38), (uv - float2(0.50, 0.96)) * float2(0.90, 1.38)) * 3.8);
            float smoke = fbm3(uv * float2(3.4, 2.7) + float2(n2 * 0.85, t * 0.14 - uv.y * 1.7));
            float wisp = smoothstep(0.42, 0.86, smoke) * (1.0 - smoothstep(0.0, 0.65, 1.0 - uv.y) * 0.28);
            float flicker = 0.88 + 0.18 * sin(t * 2.9) * cos(t * 1.7) + 0.18 * u_bassP;
            float3 wPri = mix(u_pri, float3(0.96, 0.62, 0.10), 0.40);
            float3 wSec = mix(u_sec, float3(0.92, 0.38, 0.06), 0.38);
            col += wPri * (0.48 * pool * (0.72 + 0.28 * smoke) + 0.16 * wisp * exp(-sq(uv.x - 0.50) * 3.0)) * flicker;
            col += wSec * (0.34 * pow(max(0.0, pool), 1.4)) * flicker;
            col += u_hi * (0.28 * exp(-dot((uv - float2(0.50, 1.02)) * float2(1.2, 2.1), (uv - float2(0.50, 1.02)) * float2(1.2, 2.1)) * 6.0)) * flicker;
            a = clamp((0.46 * pool + 0.18 * wisp) * flicker, 0.0, 0.64);
        } else {
            // 10 Mystic Aurora Fog: folded vertical emission curtains + bottom misty mirror reflection
            float foldX = uv.x * 3.6 + snoise(float2(uv.x * 2.1 + t * 0.08, 0.5)) * 0.92;
            float bandY = 0.36 + 0.11 * sin(foldX * 1.4 + 0.6 + t * 0.14) + 0.05 * cos(foldX * 2.7 - t * 0.10);
            float dy = uv.y - bandY;
            float lowerSharp = smoothstep(-0.36, 0.015, dy) * exp(-max(dy, 0.0) * 14.0) * (1.0 - smoothstep(0.01, 0.16, dy));
            float ray = pow(max(0.0, snoise(float2(uv.x * 24.0 + n1 * 2.1 + t * 0.22, uv.y * 1.1)) * 0.5 + 0.5), 2.0);
            float ray2 = pow(max(0.0, snoise(float2(uv.x * 40.0 - n2 * 1.6 - t * 0.16, uv.y * 1.5)) * 0.5 + 0.5), 2.3);
            float curtain = lowerSharp * (0.42 + 0.58 * ray * 0.72 + 0.36 * ray2);
            float alt = clamp(-dy / 0.32, 0.0, 1.0);
            float3 auBase = mix(u_pri, float3(0.16, 0.92, 0.68), 0.32);
            float3 auTop = mix(u_sec, float3(0.65, 0.54, 0.98), 0.28);
            float3 auCol = mix(auBase, auTop, smoothstep(0.28, 0.90, alt));
            col += auCol * (curtain * (0.80 + 0.30 * u_energy));
            col += u_hi * curtain * (1.0 - smoothstep(0.0, 0.18, abs(dy))) * 0.28;
            float lake = smoothstep(0.68, 1.0, uv.y);
            float refl = exp(-sq((uv.x - 0.50 + 0.14 * sin(uv.x * 8.0 + t * 0.35)) * 2.1)) * (0.35 + 0.65 * n1);
            col += mix(auBase, auTop, uv.x) * lake * refl * 0.24;
            a = clamp(curtain * 0.78 + lake * refl * 0.24, 0.0, 0.70);
        }

        float effA = clamp(a * u_alpha, 0.0, 0.76);
        return half4(clamp(col * effA, 0.0, 1.0), effA);
    }
"""

internal class MoodSpriteAtlas(
    val glow: ImageBitmap,
    val bokeh: ImageBitmap,
    val petal: ImageBitmap,
)

private fun buildMoodSpriteAtlas(): MoodSpriteAtlas = MoodSpriteAtlas(
    glow = bakeGlowBitmap(48),
    bokeh = bakeLensBokehBitmap(64),
    petal = bakePetalBitmap(64),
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

@Immutable
class MoodEffectsState internal constructor(
    internal val active: Boolean,
    internal val currentMood: () -> TrackMood,
    internal val previousMood: () -> TrackMood,
    internal val transitionProgress: () -> Float,
    internal val timeSec: () -> Float,
    internal val energy: () -> Float,
    internal val bassPulse: () -> Float,
    internal val highPulse: () -> Float,
    internal val visibilityAlpha: () -> Float,
    internal val frameTick: () -> Int,
    internal val sprites: MoodSpriteAtlas,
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
    onFrameTick: () -> Unit = {},
): MoodEffectsState {
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestRhythm by rememberUpdatedState(rhythmProvider)
    val latestVisibility by rememberUpdatedState(visibilityProvider)
    val latestPri by rememberUpdatedState(primaryColorProvider)
    val latestSec by rememberUpdatedState(secondaryColorProvider)
    val latestOnTick by rememberUpdatedState(onFrameTick)

    val sprites = remember { buildMoodSpriteAtlas() }
    val curMoodRef = remember { arrayOf(targetMood) }
    val prevMoodRef = remember { arrayOf(targetMood) }
    val blendRef = remember { floatArrayOf(1f) }
    val timeSecRef = remember { floatArrayOf(0f) }
    val energyRef = remember { floatArrayOf(0.25f) }
    val bassRef = remember { floatArrayOf(0f) }
    val highRef = remember { floatArrayOf(0f) }
    val visRef = remember { floatArrayOf(0f) }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(targetMood) {
        if (targetMood != curMoodRef[0]) {
            prevMoodRef[0] = curMoodRef[0]
            curMoodRef[0] = targetMood
            blendRef[0] = 0f
        }
    }

    LaunchedEffect(enabled, animationsActive, latestIsPlaying) {
        if (!enabled || !animationsActive) {
            visRef[0] = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L && (now - lastNanos) < 30_000_000L) return@withFrameNanos
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                val targetVis = latestVisibility().coerceIn(0f, 1f)
                visRef[0] += (targetVis - visRef[0]) * (1f - kotlin.math.exp(-7.5f * dt))
                if (visRef[0] <= 0.01f && targetVis <= 0.01f) return@withFrameNanos

                val r = if (latestIsPlaying) latestRhythm() else AudioRhythmSnapshot.ZERO
                val eTarget = if (latestIsPlaying) r.energy else 0.12f
                energyRef[0] += (eTarget - energyRef[0]) * (1f - kotlin.math.exp(-6.5f * dt))
                bassRef[0] += (r.bassPulse - bassRef[0]) * (1f - kotlin.math.exp(-12.0f * dt))
                highRef[0] += (r.highPulse - highRef[0]) * (1f - kotlin.math.exp(-10.5f * dt))

                val pace = if (latestIsPlaying) 0.85f + 0.55f * energyRef[0] else 0.24f
                timeSecRef[0] += dt * pace
                if (blendRef[0] < 1f) {
                    blendRef[0] = (blendRef[0] + dt / 1.4f).coerceAtMost(1f)
                }
                frameTick++
                latestOnTick()
            }
        }
    }

    return remember(enabled, sprites) {
        MoodEffectsState(
            active = enabled,
            currentMood = { curMoodRef[0] },
            previousMood = { prevMoodRef[0] },
            transitionProgress = { blendRef[0] },
            timeSec = { timeSecRef[0] },
            energy = { energyRef[0] },
            bassPulse = { bassRef[0] },
            highPulse = { highRef[0] },
            visibilityAlpha = { visRef[0] },
            frameTick = { frameTick },
            sprites = sprites,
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
        currentMoodIndexProvider = { state.currentMood().index },
        previousMoodIndexProvider = { state.previousMood().index },
        transitionProgressProvider = state.transitionProgress,
        timeSecProvider = state.timeSec,
        energyProvider = state.energy,
        bassPulseProvider = state.bassPulse,
        highPulseProvider = state.highPulse,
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
        val mix = state.transitionProgress()
        val cur = state.currentMood()
        val prev = state.previousMood()
        if (mix < 0.999f && prev != cur) {
            drawMoodParticles(prev, foreground = false, t = t, alpha = vis * (1f - mix), energy = state.energy(), highP = state.highPulse(), sprites = state.sprites, pri = pri, sec = sec, hi = hi)
        }
        drawMoodParticles(cur, foreground = false, t = t, alpha = vis * mix, energy = state.energy(), highP = state.highPulse(), sprites = state.sprites, pri = pri, sec = sec, hi = hi)
    }
}

@Composable
fun MoodForegroundSlot(
    zIndex: Float = 9.5f,
    modifier: Modifier = Modifier,
) {
    val state = LocalMoodEffectsState.current ?: return
    if (!state.active) return
    Canvas(modifier = modifier.fillMaxSize().zIndex(zIndex)) {
        @Suppress("UNUSED_VARIABLE")
        val tick = state.frameTick()
        val vis = state.visibilityAlpha()
        if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas
        val t = state.timeSec()
        val pri = state.primaryColor()
        val sec = state.secondaryColor()
        val hi = lerp(pri, Color.White, 0.72f)
        val mix = state.transitionProgress()
        val cur = state.currentMood()
        val prev = state.previousMood()
        if (mix < 0.999f && prev != cur) {
            drawMoodParticles(prev, foreground = true, t = t, alpha = vis * (1f - mix), energy = state.energy(), highP = state.highPulse(), sprites = state.sprites, pri = pri, sec = sec, hi = hi)
        }
        drawMoodParticles(cur, foreground = true, t = t, alpha = vis * mix, energy = state.energy(), highP = state.highPulse(), sprites = state.sprites, pri = pri, sec = sec, hi = hi)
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

private fun DrawScope.drawSpriteAt(
    bmp: ImageBitmap,
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color,
    alpha: Float,
) {
    if (alpha <= 0.005f || radius <= 0.4f) return
    val d = (radius * 2f).roundToInt().coerceAtLeast(1)
    drawImage(
        image = bmp,
        dstOffset = IntOffset((cx - radius).roundToInt(), (cy - radius).roundToInt()),
        dstSize = IntSize(d, d),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = ColorFilter.tint(color, BlendMode.Modulate),
        filterQuality = FilterQuality.Low,
    )
}

private fun DrawScope.drawAiryDiffractionStar(
    glow: ImageBitmap,
    cx: Float,
    cy: Float,
    r: Float,
    tint: Color,
    alpha: Float,
) {
    drawSpriteAt(glow, cx, cy, r, tint, alpha)
    val spike = r * 1.45f
    val sw = maxOf(0.8f, r * 0.06f)
    drawLine(
        brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = alpha * 0.85f), Color.Transparent), cx - spike, cx + spike),
        start = Offset(cx - spike, cy),
        end = Offset(cx + spike, cy),
        strokeWidth = sw,
        cap = StrokeCap.Round,
    )
    drawLine(
        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = alpha * 0.85f), Color.Transparent), cy - spike, cy + spike),
        start = Offset(cx, cy - spike),
        end = Offset(cx, cy + spike),
        strokeWidth = sw,
        cap = StrokeCap.Round,
    )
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
) {
    if (alpha <= 0.02f) return
    var pts = ArrayList<Offset>(2).apply { add(Offset(x0, y0)); add(Offset(x1, y1)) }
    var d = disp
    for (it in 0 until 4) {
        val next = ArrayList<Offset>(pts.size * 2)
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val mx = (a.x + b.x) * 0.5f + (moodHash(seed + it * 97 + i * 31) - 0.5f) * d
            val my = (a.y + b.y) * 0.5f + (moodHash(seed + it * 131 + i * 17) - 0.5f) * d * 0.35f
            next.add(a)
            next.add(Offset(mx, my))
        }
        next.add(pts.last())
        pts = next
        d *= 0.52f
    }
    val path = Path().apply {
        pts.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
    }
    drawPath(path, glow.copy(alpha = 0.18f * alpha), style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, glow.copy(alpha = 0.48f * alpha), style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = 0.92f * alpha), style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

internal fun DrawScope.drawMoodParticles(
    mood: TrackMood,
    foreground: Boolean,
    t: Float,
    alpha: Float,
    energy: Float,
    highP: Float,
    sprites: MoodSpriteAtlas,
    pri: Color,
    sec: Color,
    hi: Color,
) {
    if (alpha <= 0.01f) return
    val w = size.width
    val h = size.height
    val hScale = h / 820f
    val seed = mood.index * 1013 + if (foreground) 7000 else 200

    when (mood) {
        TrackMood.MELANCHOLIC_RAIN -> {
            val count = if (foreground) 14 else 62
            for (i in 0 until count) {
                val d = if (foreground) 0.72f + moodHash(seed + i * 23) * 0.28f else moodHash(seed + i * 23) * 0.65f
                val speed = 0.48f + 0.56f * d
                val x = wrap01(moodHash(seed + i * 11) - t * 0.08f * speed) * w
                val y = wrap01(moodHash(seed + i * 17 + 5) + t * 0.55f * speed) * h
                val len = (18f + 56f * d) * hScale
                val dx = -len * 0.16f
                val lineA = (0.09f + 0.22f * d) * (if (foreground) 0.42f else 0.92f) * alpha
                drawLine(
                    color = hi.copy(alpha = lineA),
                    start = Offset(x, y),
                    end = Offset(x + dx, y + len),
                    strokeWidth = 0.6f + 1.3f * d,
                    cap = StrokeCap.Round,
                )
            }
        }
        TrackMood.GOLDEN_HOUR -> {
            val warm = lerp(pri, Color(0xFFF59E0B), 0.35f)
            val count = if (foreground) 12 else 54
            for (i in 0 until count) {
                val d = if (foreground) 0.75f + moodHash(seed + i * 29) * 0.25f else moodHash(seed + i * 29) * 0.70f
                val x = wrap01(moodHash(seed + i * 13) + t * 0.012f * (0.5f + d) + sin(t * 0.4f + i) * 0.008f) * w
                val y = wrap01(moodHash(seed + i * 19) - t * 0.018f * (0.4f + d)) * h
                val r = (1.6f + (if (foreground) 14f else 7.2f) * d * d) * hScale
                val a = (if (foreground) 0.16f + 0.18f * d else 0.20f + 0.48f * d) * alpha
                drawSpriteAt(sprites.glow, x, y, r, lerp(warm, Color(0xFFFFF4D2), 0.4f), a)
            }
        }
        TrackMood.EUPHORIC_ELECTRIC -> {
            val count = if (foreground) 16 else 52
            for (i in 0 until count) {
                val d = if (foreground) 0.70f + moodHash(seed + i * 29) * 0.30f else moodHash(seed + i * 29) * 0.70f
                val x = wrap01(moodHash(seed + i * 17) + sin(t * 0.7f + i * 1.3f) * 0.03f) * w
                val y = wrap01(moodHash(seed + i * 23) - t * (0.06f + 0.14f * d * (0.5f + energy))) * h
                val r = (1.8f + (if (foreground) 8.5f else 5.0f) * d * d) * hScale
                val col = if (i % 2 == 0) pri else sec
                val twinkle = 0.72f + 0.28f * sin(t * 5.0f + i * 2.1f)
                drawSpriteAt(sprites.glow, x, y, r, col, (0.28f + 0.50f * d) * twinkle * alpha)
            }
            if (foreground) {
                val glintA = (0.32f + 0.38f * highP) * alpha
                drawAiryDiffractionStar(sprites.glow, w * 0.22f, h * 0.28f, 9f * hScale, pri, glintA)
                drawAiryDiffractionStar(sprites.glow, w * 0.78f, h * 0.66f, 9f * hScale, sec, glintA)
            }
        }
        TrackMood.DARK_RAGE -> {
            val emberPri = lerp(pri, Color(0xFFEF4444), 0.38f)
            val emberSec = lerp(sec, Color(0xFFF97316), 0.38f)
            val count = if (foreground) 16 else 48
            for (i in 0 until count) {
                val d = if (foreground) 0.72f + moodHash(seed + i * 29) * 0.28f else moodHash(seed + i * 29) * 0.72f
                val speed = 0.09f + 0.16f * d * (0.6f + energy)
                val x = wrap01(moodHash(seed + i * 13) + sin(t * 1.1f + i * 1.7f) * 0.04f) * w
                val y = wrap01(moodHash(seed + i * 19) - t * speed) * h
                val len = (10f + 30f * d) * hScale
                val curl = (moodHash(seed + i * 31) - 0.5f) * 24f * d
                val path = Path().apply {
                    moveTo(x + curl * 0.55f, y + len)
                    quadraticTo(x - curl * 0.45f, y + len * 0.48f, x, y)
                }
                drawPath(path, emberPri.copy(alpha = 0.44f * d * alpha), style = Stroke(width = 0.9f + 1.8f * d, cap = StrokeCap.Round))
                drawSpriteAt(sprites.glow, x, y, (2.2f + 6.5f * d) * hScale, lerp(emberSec, Color(0xFFFFF3CC), 0.45f), 0.72f * d * alpha)
            }
            val ashCount = if (foreground) 8 else 14
            for (i in 0 until ashCount) {
                val ax = wrap01(moodHash(seed + 900 + i * 17) + sin(t * 0.8f + i) * 0.05f) * w
                val ay = wrap01(moodHash(seed + 900 + i * 23) - t * 0.05f) * h
                val sz = (1.6f + moodHash(seed + 900 + i * 29) * 3.4f) * hScale
                rotate(degrees = t * 28f + i * 41f, pivot = Offset(ax, ay)) {
                    drawOval(
                        color = Color(0xFF0E0505).copy(alpha = 0.55f * alpha),
                        topLeft = Offset(ax - sz, ay - sz * 0.45f),
                        size = Size(sz * 2f, sz * 0.9f),
                    )
                }
            }
        }
        TrackMood.COSMIC_AMBIENT -> {
            val starCols = listOf(Color(0xFFCADBFF), Color.White, Color(0xFFFFF1DA), Color(0xFFFFD3A0), Color(0xFF9AC5FF))
            if (!foreground) {
                for (i in 0 until 150) {
                    val x = wrap01(moodHash(seed + i * 11) + t * 0.002f) * w
                    val y = moodHash(seed + i * 13) * h
                    val mag = moodHash(seed + i * 19).pow(3.4f)
                    val twinkle = 0.72f + 0.28f * sin(t * (1.2f + mag * 3f) + i)
                    drawCircle(starCols[i % starCols.size].copy(alpha = (0.22f + mag * 0.72f) * twinkle * alpha), 0.5f + mag * 2.1f, Offset(x, y))
                }
                val progress = wrap01(t * 0.055f)
                val sx = w * (1.05f - progress * 0.85f)
                val sy = h * (0.08f + progress * 0.34f)
                val ex = sx + w * 0.16f
                val ey = sy - h * 0.09f
                drawLine(
                    brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.88f * alpha), sec.copy(alpha = 0.28f * alpha), Color.Transparent), Offset(sx, sy), Offset(ex, ey)),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 2.0f * hScale,
                    cap = StrokeCap.Round,
                )
                drawAiryDiffractionStar(sprites.glow, sx, sy, 10f * hScale, sec, 0.85f * alpha)
            } else {
                for (i in 0 until 4) {
                    val sx = (0.10f + moodHash(seed + i * 37) * 0.80f) * w
                    val sy = (0.10f + moodHash(seed + i * 43) * 0.76f) * h
                    val r = (7f + moodHash(seed + i * 53) * 6f) * hScale
                    val twinkle = 0.72f + 0.28f * sin(t * 1.9f + i * 2.4f)
                    drawAiryDiffractionStar(sprites.glow, sx, sy, r, if (i % 2 == 0) pri else sec, 0.72f * twinkle * alpha)
                }
            }
        }
        TrackMood.CITY_BOKEH -> {
            val colors = arrayOf(hi, pri, sec, Color(0xFFF97316))
            if (!foreground) {
                for (i in 0 until 24) {
                    val x = wrap01(moodHash(seed + i * 17) + t * 0.008f * (if (i % 2 == 0) 1f else -1f)) * w
                    val y = (0.56f + (moodHash(seed + i * 23) - 0.5f) * 0.16f) * h
                    val r = (4f + moodHash(seed + i * 29) * 9f) * hScale
                    drawSpriteAt(sprites.bokeh, x, y, r, colors[i % 4], (0.28f + moodHash(seed + i * 31) * 0.30f) * alpha)
                }
                for (i in 0 until 16) {
                    val x = wrap01(moodHash(seed + 400 + i * 19) + sin(t * 0.18f + i) * 0.015f) * w
                    val y = (0.12f + moodHash(seed + 400 + i * 29) * 0.72f) * h
                    val r = (14f + moodHash(seed + 400 + i * 37) * 26f) * hScale
                    drawSpriteAt(sprites.bokeh, x, y, r, colors[(i + 1) % 4], (0.18f + moodHash(seed + i * 41) * 0.18f) * alpha)
                }
            } else {
                for (i in 0 until 6) {
                    val side = if (i % 2 == 0) moodHash(seed + i * 13) * 0.22f else 0.78f + moodHash(seed + i * 13) * 0.22f
                    val x = side * w
                    val y = (0.12f + moodHash(seed + i * 23) * 0.76f) * h
                    val r = (28f + moodHash(seed + i * 31) * 28f) * hScale
                    drawSpriteAt(sprites.glow, x, y, r, colors[i % 4], (0.12f + moodHash(seed + i * 43) * 0.08f) * alpha)
                }
            }
        }
        TrackMood.TENDER_BLOSSOM -> {
            val petalA = lerp(pri, Color(0xFFF472B6), 0.32f)
            val petalB = lerp(sec, Color(0xFFFBCFE8), 0.36f)
            val count = if (foreground) 9 else 30
            for (i in 0 until count) {
                val d = if (foreground) 0.80f + moodHash(seed + i * 29) * 0.20f else 0.20f + moodHash(seed + i * 29) * 0.56f
                val drift = t * (0.045f + 0.055f * d)
                val x = wrap01(moodHash(seed + i * 19) + drift * 0.65f + sin(t * 0.9f + i) * 0.025f) * w
                val y = wrap01(moodHash(seed + i * 23) + drift) * h
                val sz = (10f + (if (foreground) 34f else 22f) * d) * hScale
                val rot = moodHash(seed + i * 31) * 360f + t * (16f + 18f * d)
                val squashY = 0.38f + 0.62f * abs(sin(t * 1.1f + i * 1.47f))
                translate(left = x, top = y) {
                    rotate(degrees = rot, pivot = Offset.Zero) {
                        scale(scaleX = 1f, scaleY = squashY, pivot = Offset.Zero) {
                            drawSpriteAt(sprites.petal, 0f, 0f, sz * 0.5f, if (i % 3 == 0) petalB else petalA, (if (foreground) 0.42f else 0.38f + 0.42f * d) * alpha)
                        }
                    }
                }
            }
        }
        TrackMood.STORMY_DRAMA -> {
            if (!foreground) {
                val wave = sin(t * 1.15f) * sin(t * 2.7f + 1.1f)
                val flash = (wave.coerceAtLeast(0f).pow(12f) + highP * 0.35f).coerceIn(0f, 1f) * alpha
                if (flash > 0.05f) {
                    val slot = (t / 4.2f).toInt()
                    val bx = w * (0.28f + moodHash(slot * 71) * 0.48f)
                    drawFractalBolt(bx, 0f, bx - w * 0.12f, h * 0.60f, 58f * hScale, 911 + slot * 17, hi, flash)
                }
            }
            val count = if (foreground) 18 else 58
            for (i in 0 until count) {
                val d = if (foreground) 0.70f + moodHash(seed + i * 23) * 0.30f else moodHash(seed + i * 23) * 0.65f
                val speed = 0.62f + 0.70f * d
                val x = wrap01(moodHash(seed + i * 13) - t * 0.24f * speed) * w
                val y = wrap01(moodHash(seed + i * 19) + t * 0.68f * speed) * h
                val len = (22f + 50f * d) * hScale
                drawLine(
                    color = hi.copy(alpha = (0.12f + 0.20f * d) * alpha),
                    start = Offset(x, y),
                    end = Offset(x - len * 0.34f, y + len),
                    strokeWidth = 0.7f + 1.3f * d,
                    cap = StrokeCap.Round,
                )
            }
        }
        TrackMood.COZY_HEARTH -> {
            val warm = lerp(pri, Color(0xFFF59E0B), 0.42f)
            if (!foreground) {
                // Soft out-of-focus warm Edison fairy lights (no harsh ring edges)
                for (i in 0 until 12) {
                    val u = 0.06f + i / 11f * 0.88f
                    val x = u * w
                    val sag = sin(i / 11f * PI.toFloat()) * 42f * hScale
                    val y = h * 0.16f + sag + (moodHash(seed + i * 11) - 0.5f) * 10f
                    val r = (18f + moodHash(seed + i * 17) * 12f) * hScale
                    val sway = 0.82f + 0.18f * sin(t * 1.4f + i)
                    drawSpriteAt(sprites.glow, x, y, r, lerp(warm, Color(0xFFFEF08A), 0.32f), (0.12f + moodHash(seed + i * 19) * 0.08f) * sway * alpha)
                }
            }
            val count = if (foreground) 11 else 30
            for (i in 0 until count) {
                val d = if (foreground) 0.72f + moodHash(seed + i * 29) * 0.28f else moodHash(seed + i * 29) * 0.72f
                val x = (0.08f + wrap01(moodHash(seed + i * 17) + sin(t * 0.55f + i * 1.9f) * 0.04f) * 0.84f) * w
                val y = (0.20f + wrap01(moodHash(seed + i * 23) - t * 0.015f * (0.5f + d)) * 0.74f) * h
                val r = (3.5f + (if (foreground) 14f else 8.5f) * d * d) * hScale
                val pulse = 0.65f + 0.35f * sin(t * 2.1f + i * 1.3f)
                drawSpriteAt(sprites.glow, x, y, r, lerp(warm, Color(0xFFFFF8D6), 0.48f), (0.36f + 0.44f * d) * pulse * alpha)
            }
        }
        TrackMood.MYSTIC_AURORA -> {
            val spPri = lerp(pri, Color(0xFF2DD4BF), 0.32f)
            val spSec = lerp(sec, Color(0xFFA78BFA), 0.28f)
            val count = if (foreground) 14 else 48
            for (i in 0 until count) {
                val d = if (foreground) 0.65f + moodHash(seed + i * 29) * 0.35f else moodHash(seed + i * 29) * 0.65f
                val x = wrap01(moodHash(seed + i * 13) + sin(t * 0.42f + i * 1.1f) * 0.03f) * w
                val y = (0.08f + wrap01(moodHash(seed + i * 19) - t * 0.020f * (0.4f + d)) * 0.86f) * h
                val r = (1.6f + (if (foreground) 6.5f else 3.8f) * d) * hScale
                val twinkle = 0.62f + 0.38f * sin(t * 1.8f + i * 2.7f)
                drawSpriteAt(sprites.glow, x, y, r, if (i % 3 == 0) spSec else spPri, (0.26f + 0.48f * d) * twinkle * alpha)
            }
        }
    }
}

/**
 * Shared graceful Compose fallback when AGSL/SkSL RuntimeShader is unavailable (Android < 13 / software render).
 */
@Composable
internal fun FallbackMoodBackdropCanvas(
    frameTickProvider: () -> Int,
    currentMoodIndexProvider: () -> Int,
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
        if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas
        val pri = primaryColorProvider()
        val sec = secondaryColorProvider()
        val t = timeSecProvider()
        val mode = currentMoodIndexProvider()
        val xShift = sin(t * 0.35f) * size.width * 0.08f
        val yPos = when (mode) {
            3, 8 -> size.height * 0.92f
            9 -> size.height * 0.34f
            else -> size.height * 0.56f
        }
        drawCircle(
            brush = Brush.radialGradient(
                listOf(pri.copy(alpha = 0.24f * vis), sec.copy(alpha = 0.12f * vis), Color.Transparent),
                center = Offset(size.width * 0.5f + xShift, yPos),
                radius = size.maxDimension * 0.68f,
            ),
            radius = size.maxDimension * 0.68f,
            center = Offset(size.width * 0.5f + xShift, yPos),
        )
    }
}
