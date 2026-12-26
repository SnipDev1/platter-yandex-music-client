package com.platter.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single-pass premultiplied-alpha atmospheric overlay shader for the 10 track moods.
 * Keeps underlying cover-derived accent colors intact. Uses 2-octave fBm + detailed
 * teardrop wet-window raindrop optics (hero sliding drops + rivulet micro-beads).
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
    float fbm2(float2 p) {
        float v = 0.64 * (snoise(p) * 0.5 + 0.5);
        v += 0.36 * (snoise(p * 2.07 + float2(4.1, -2.3)) * 0.5 + 0.5);
        return clamp(v, 0.0, 1.0);
    }
    // Returns float3(nx, ny, trailBead) for downward-sliding glass droplets & glistening rivulets.
    float3 rainGlassDrop(float2 uv, float scaleX, float scaleY, float seed, float fallRate, float t) {
        float2 st = float2(uv.x * scaleX + seed, uv.y * scaleY - t * fallRate + seed * 0.7);
        float2 id = floor(st);
        float2 gv = fract(st) - 0.5;
        float h = hash21(id + seed);
        float h2 = hash21(id * 2.31 + seed * 1.7);
        if (h < 0.36) return float3(0.0);

        float meander = sin((id.y + gv.y) * 2.6 + h * 18.0) * 0.04;
        float xOff = (h2 - 0.5) * 0.50 + meander;
        float yOff = (h - 0.5) * 0.38;
        float2 d = gv - float2(xOff, yOff);

        // Tapered teardrop profile (wider bottom belly, narrower upper neck)
        float rad = 0.075 + 0.090 * h2;
        float belly = 1.0 + clamp(d.y / max(rad, 0.001), -1.0, 1.0) * 0.24;
        float2 td = float2(d.x / max(belly, 0.45), d.y * 0.74);
        float dist = length(td);
        if (dist < rad) {
            float nz = sqrt(max(0.0, 1.0 - sq(dist / max(rad, 0.001))));
            return float3((td / max(rad, 0.001)) * nz, 0.0);
        }

        // Glistening vertical wet trail + residual micro-beads above hero drops
        if (h > 0.70 && gv.y < yOff && gv.y > -0.50) {
            float trailX = xOff + sin(gv.y * 12.0 + h * 9.0) * 0.015;
            float dx = abs(gv.x - trailX);
            float fade = clamp(1.0 - (yOff - gv.y) * 1.15, 0.0, 1.0);
            float beadCell = fract(gv.y * 6.5 + h2 * 5.0) - 0.5;
            float beadDist = length(float2((gv.x - trailX) * 1.15, beadCell * 0.16));
            float beadR = rad * (0.28 + 0.16 * hash21(id + floor(gv.y * 6.5)));
            if (beadDist < beadR && fade > 0.1) {
                float bnz = sqrt(max(0.0, 1.0 - sq(beadDist / max(beadR, 0.001))));
                return float3((gv.x - trailX) / max(beadR, 0.001) * bnz * 0.72, beadCell * 0.35, fade * 0.65);
            }
            float tw = rad * 0.18 * fade;
            if (dx < tw) {
                return float3((gv.x - trailX) / max(tw, 0.001) * 0.26, 0.08, fade * 0.28);
            }
        }
        return float3(0.0);
    }

    half4 main(float2 fc) {
        float2 uv = fc / max(u_res, float2(1.0));
        float aspect = u_res.x / max(u_res.y, 1.0);
        float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.45);
        float dC = length(p);
        float t = u_time;

        float n1 = fbm2(uv * float2(2.6, 2.2) + float2(t * 0.022, -t * 0.014));
        float n2 = fbm2(uv * float2(4.4, 3.6) + float2(n1 * 1.05 - t * 0.016, -n1 * 0.75 + t * 0.015));

        float3 col = float3(0.0);
        float a = 0.0;

        if (u_mode < 0.5) {
            // 01 Melancholic Rain: misted wet window + distant blurred lights + detailed sliding drops on flanks
            float mist = smoothstep(0.24, 1.0, uv.y) * (0.35 + 0.65 * n2);
            float b1 = exp(-dot(uv - float2(0.16, 0.62), uv - float2(0.16, 0.62)) * 8.5);
            float b2 = exp(-dot(uv - float2(0.84, 0.56), uv - float2(0.84, 0.56)) * 9.5);
            float b3 = exp(-dot(uv - float2(0.30, 0.79), uv - float2(0.30, 0.79)) * 13.5);
            col += u_pri * (0.24 * mist + 0.26 * b1);
            col += mix(u_sec, float3(1.0, 0.74, 0.42), 0.36) * (0.22 * b2 + 0.16 * b3);
            col += u_hi * 0.08 * exp(-sq(uv.y - 0.08) * 12.0) * (0.5 + 0.5 * n1);
            a = clamp(0.15 * mist + 0.22 * (b1 + b2) + 0.07 * n2, 0.0, 0.48);

            // Concentrate sliding glass drops along the left/right window edges so the disc stays crisp
            float sideMask = smoothstep(0.14, 0.46, abs(uv.x - 0.5) * 2.0) * 0.94 + 0.08;
            float2 aUv = float2(uv.x * aspect, uv.y);
            float3 g1 = rainGlassDrop(aUv, 4.6, 3.6, 1.3, 0.16, t);
            float3 g2 = rainGlassDrop(aUv, 8.8, 7.2, 7.9, 0.07, t);
            float3 g3 = rainGlassDrop(aUv, 15.0, 12.5, 19.1, 0.0, t);
            float2 dn = (g1.xy + g2.xy * 0.72 + g3.xy * 0.46) * sideMask;
            float trailGlow = max(g1.z, g2.z * 0.7) * sideMask;
            float mag = length(dn);
            if (mag > 0.015 || trailGlow > 0.01) {
                float2 nn = mag > 0.001 ? (dn / mag) : float2(0.0, -1.0);
                float spec = pow(max(0.0, dot(nn, normalize(float2(-0.52, -0.78)))), 9.0) * smoothstep(0.24, 1.0, mag);
                float botC = pow(max(0.0, dot(nn, normalize(float2(0.22, 0.94)))), 4.0) * smoothstep(0.32, 1.0, mag);
                float rim = smoothstep(0.68, 1.05, mag) * 0.30;
                col += u_hi * (spec * 0.95 + botC * 0.38 + trailGlow * 0.22) + u_pri * (rim * 0.55 + trailGlow * 0.14);
                a = max(a, clamp(mag * 0.34 + spec * 0.74 + trailGlow * 0.24, 0.0, 0.76));
            }
        } else if (u_mode < 1.5) {
            // 02 Nostalgic Golden Hour: cloud-occluded crepuscular sun shafts + warm horizon
            float horiz = exp(-sq((uv.y - 0.64) * 3.4));
            float2 sunOff = float2(-0.62 * aspect, -0.34);
            float2 ds = p - sunOff;
            float dSun = length(ds);
            float ang = atan(ds.y, ds.x);
            float occ = fbm2(float2(ang * 3.1 + 1.4 + t * 0.025, 1.8));
            float shaft = pow(max(0.0, occ * 1.32 - 0.35), 1.85) * exp(-dSun * 0.95) * smoothstep(0.0, 0.55, uv.x + 0.25);
            float anam = exp(-sq((uv.y - 0.20) * 18.0)) * exp(-sq((uv.x - 0.22) * 1.8));
            float warm = 0.52 + 0.48 * u_energy;
            float3 warmPri = mix(u_pri, float3(0.96, 0.62, 0.14), 0.38);
            float3 warmSec = mix(u_sec, float3(0.98, 0.48, 0.52), 0.30);
            col += warmPri * (0.44 * exp(-dSun * 1.35) + 0.40 * shaft * warm + 0.19 * horiz);
            col += warmSec * (0.22 * horiz * (0.4 + 0.6 * n1));
            col += u_hi * (0.20 * exp(-dSun * 2.5) + 0.24 * anam * (0.7 + 0.3 * u_highP));
            a = clamp(0.26 * exp(-dSun * 1.3) + 0.38 * shaft + 0.20 * horiz + 0.18 * anam, 0.0, 0.58);
        } else if (u_mode < 2.5) {
            // 03 Euphoric Electric: crossing volumetric concert stage beams through haze
            float sway = sin(t * 0.55) * 0.09;
            float b1 = exp(-sq((uv.x - (0.14 + sway + uv.y * 0.52)) * 6.0)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b2 = exp(-sq((uv.x - (0.86 - sway - uv.y * 0.48)) * 5.8)) * (1.0 - smoothstep(0.15, 1.0, uv.y) * 0.42);
            float b3 = exp(-sq((uv.x - (0.50 + sway * 0.6 + (uv.y - 0.1) * 0.20)) * 7.8)) * (1.0 - uv.y * 0.65);
            float haze = 0.40 + 0.60 * n2;
            float pulse = 0.74 + 0.48 * u_bassP;
            col += u_pri * (0.46 * b1 * haze + 0.20 * b3 * haze) * pulse;
            col += u_sec * (0.46 * b2 * haze + 0.18 * exp(-sq((uv.y - 0.92) * 4.2)) * n1) * pulse;
            col += u_hi * (0.18 * (b1 + b2) * exp(-sq(uv.y - 0.42) * 4.2) * (0.5 + 0.5 * u_highP));
            a = clamp((b1 + b2) * haze * 0.42 * pulse + b3 * 0.20, 0.0, 0.64);
        } else if (u_mode < 3.5) {
            // 04 Heavy Bass & Rage: rising pyroclastic smoke rim-lit from molten fire floor
            float smoke = fbm2(uv * float2(3.1, 2.6) + float2(n1 * 0.75, t * 0.20 - uv.y * 2.0));
            float billow = smoothstep(0.28, 0.86, smoke);
            float fireBed = pow(smoothstep(0.38, 1.04, uv.y), 1.65);
            float coreHot = exp(-dot((uv - float2(0.50, 1.02)) * float2(0.85, 1.5), (uv - float2(0.50, 1.02)) * float2(0.85, 1.5)) * 4.0);
            float beat = 0.76 + 0.52 * u_bassP;
            float3 fiPri = mix(u_pri, float3(0.94, 0.26, 0.16), 0.36);
            float3 fiSec = mix(u_sec, float3(0.98, 0.45, 0.10), 0.35);
            float rimSmoke = smoothstep(0.56, 0.84, smoke) * (1.0 - smoothstep(0.05, 0.88, 1.0 - uv.y));
            col += fiPri * (0.54 * fireBed * (0.45 + 0.55 * (1.0 - billow * 0.58)) + 0.16 * rimSmoke) * beat;
            col += fiSec * (0.40 * coreHot * (0.65 + 0.35 * n2)) * beat;
            col += u_hi * 0.20 * pow(max(0.0, coreHot), 1.8) * beat;
            a = clamp((0.44 * fireBed + 0.24 * rimSmoke + 0.16 * coreHot) * (0.82 + 0.22 * u_bassP), 0.0, 0.66);
        } else if (u_mode < 4.5) {
            // 05 Cosmic Ambient: JWST emission nebula carved by dark molecular dust lanes
            float neb1 = fbm2(uv * float2(2.3, 2.0) + float2(n2 * 0.85 + t * 0.012, -n2 * 0.6));
            float ridge = pow(smoothstep(0.30, 0.85, neb1), 1.45);
            float dust = smoothstep(0.46, 0.80, fbm2(uv * float2(3.0, 4.0) + float2(0.8 + n2 * 0.35, -1.2)));
            float band = exp(-sq((uv.y - (0.68 - uv.x * 0.38)) * 3.0));
            float3 gas = u_pri * (0.40 * ridge * (0.35 + 0.65 * band))
                       + u_sec * (0.34 * smoothstep(0.44, 0.92, n2) * band)
                       + u_hi * (0.11 * exp(-dot(uv - float2(0.44, 0.48), uv - float2(0.44, 0.48)) * 6.0));
            gas *= (1.0 - 0.55 * dust * band);
            col += gas * (0.84 + 0.24 * u_energy);
            a = clamp((0.34 * ridge + 0.26 * band * (1.0 - dust * 0.45)) * 0.92, 0.0, 0.54);
        } else if (u_mode < 5.5) {
            // 06 Late-Night City Bokeh: horizon glow + wet-asphalt shimmering neon reflections
            float horiz = exp(-sq((uv.y - 0.68) * 5.8));
            float wet = smoothstep(0.66, 1.0, uv.y);
            float s1 = exp(-sq((uv.x - 0.24) * 4.8)) * wet * (0.5 + 0.5 * sin(uv.y * 52.0 - t * 1.5 + n1 * 3.5));
            float s2 = exp(-sq((uv.x - 0.74) * 4.4)) * wet * (0.5 + 0.5 * sin(uv.y * 58.0 + t * 1.3 - n2 * 3.0));
            float s3 = exp(-sq((uv.x - 0.50) * 6.2)) * wet * (0.5 + 0.5 * cos(uv.y * 46.0 - t * 1.1 + n1 * 2.8));
            col += u_pri * (0.20 * exp(-dC * dC * 2.6) + 0.32 * s1);
            col += u_sec * (0.34 * s2 + 0.15 * horiz);
            col += u_hi * (0.15 * horiz * (0.45 + 0.55 * n1) + 0.26 * s3);
            a = clamp(0.16 * horiz + 0.42 * (s1 + s2 + s3) + 0.08 * exp(-dC * dC * 2.2), 0.0, 0.52);
        } else if (u_mode < 6.5) {
            // 07 Tender Blossom: velvety twilight blush dusk wash & mist
            float duskBand = exp(-sq((uv.y - 0.68) * 2.4));
            float topGlow = exp(-dot(uv - float2(0.72, 0.08), uv - float2(0.72, 0.08)) * 2.6);
            float mist = smoothstep(0.36, 1.0, uv.y) * (0.38 + 0.62 * n1);
            float3 softPri = mix(u_pri, float3(0.96, 0.48, 0.72), 0.30);
            col += softPri * (0.28 * duskBand * (0.65 + 0.35 * n2) + 0.12 * topGlow);
            col += mix(u_sec, float3(0.99, 0.78, 0.78), 0.35) * (0.15 * mist);
            a = clamp(0.26 * duskBand + 0.16 * mist + 0.09 * topGlow, 0.0, 0.44);
        } else if (u_mode < 7.5) {
            // 08 Stormy Drama: sculpted cumulonimbus cloud banks + internal sheet-lightning scattering
            float cLo = fbm2(uv * float2(3.0, 2.2) + float2(t * 0.07 + n1 * 0.65, 0.5));
            float ridge = smoothstep(0.36, 0.88, cLo * 0.68 + n2 * 0.32);
            float crevice = (1.0 - smoothstep(0.24, 0.58, cLo)) * (0.4 + 0.6 * n2);
            float flashWave = pow(max(0.0, sin(t * 1.1) * sin(t * 2.5 + 1.1)), 12.0);
            float flash = clamp(flashWave * 0.90 + u_highP * 0.40 + u_bassP * 0.25, 0.0, 1.0);
            float sCore = exp(-dot(uv - float2(0.68, 0.25), uv - float2(0.68, 0.25)) * 4.5);
            float sWide = exp(-dot(uv - float2(0.66, 0.30), uv - float2(0.66, 0.30)) * 1.4);
            col += u_pri * (0.26 * ridge * (1.0 - uv.y * 0.45) + 0.50 * sWide * crevice * flash);
            col += u_sec * (0.15 * (1.0 - ridge) * exp(-dC * dC * 1.8));
            col += u_hi * (0.54 * sCore * flash * (0.5 + 0.5 * crevice));
            a = clamp(0.26 * ridge + 0.48 * sWide * flash + 0.12 * crevice, 0.0, 0.68);
        } else if (u_mode < 8.5) {
            // 09 Cozy Hearth: chiaroscuro warm golden firepool + gentle rising wood-smoke curls
            float pool = exp(-dot((uv - float2(0.50, 0.96)) * float2(0.90, 1.38), (uv - float2(0.50, 0.96)) * float2(0.90, 1.38)) * 3.8);
            float smoke = fbm2(uv * float2(3.3, 2.6) + float2(n2 * 0.80, t * 0.12 - uv.y * 1.6));
            float wisp = smoothstep(0.42, 0.86, smoke) * (1.0 - smoothstep(0.0, 0.65, 1.0 - uv.y) * 0.28);
            float flicker = 0.89 + 0.15 * sin(t * 2.6) * cos(t * 1.5) + 0.14 * u_bassP;
            float3 wPri = mix(u_pri, float3(0.96, 0.62, 0.10), 0.40);
            float3 wSec = mix(u_sec, float3(0.92, 0.38, 0.06), 0.38);
            col += wPri * (0.44 * pool * (0.72 + 0.28 * smoke) + 0.15 * wisp * exp(-sq(uv.x - 0.50) * 3.0)) * flicker;
            col += wSec * (0.32 * pow(max(0.0, pool), 1.4)) * flicker;
            col += u_hi * (0.26 * exp(-dot((uv - float2(0.50, 1.02)) * float2(1.2, 2.1), (uv - float2(0.50, 1.02)) * float2(1.2, 2.1)) * 6.0)) * flicker;
            a = clamp((0.44 * pool + 0.16 * wisp) * flicker, 0.0, 0.60);
        } else {
            // 10 Mystic Aurora Fog: folded vertical emission curtains + bottom misty mirror reflection
            float foldX = uv.x * 3.6 + snoise(float2(uv.x * 2.1 + t * 0.07, 0.5)) * 0.90;
            float bandY = 0.36 + 0.10 * sin(foldX * 1.4 + 0.6 + t * 0.12) + 0.05 * cos(foldX * 2.7 - t * 0.09);
            float dy = uv.y - bandY;
            float lowerSharp = smoothstep(-0.36, 0.015, dy) * exp(-max(dy, 0.0) * 14.0) * (1.0 - smoothstep(0.01, 0.16, dy));
            float ray = pow(max(0.0, snoise(float2(uv.x * 22.0 + n1 * 2.0 + t * 0.18, uv.y * 1.1)) * 0.5 + 0.5), 2.0);
            float curtain = lowerSharp * (0.48 + 0.52 * ray);
            float alt = clamp(-dy / 0.32, 0.0, 1.0);
            float3 auBase = mix(u_pri, float3(0.16, 0.92, 0.68), 0.32);
            float3 auTop = mix(u_sec, float3(0.65, 0.54, 0.98), 0.28);
            float3 auCol = mix(auBase, auTop, smoothstep(0.28, 0.90, alt));
            col += auCol * (curtain * (0.80 + 0.26 * u_energy));
            col += u_hi * curtain * (1.0 - smoothstep(0.0, 0.18, abs(dy))) * 0.26;
            float lake = smoothstep(0.68, 1.0, uv.y);
            float refl = exp(-sq((uv.x - 0.50 + 0.14 * sin(uv.x * 8.0 + t * 0.30)) * 2.1)) * (0.35 + 0.65 * n1);
            col += mix(auBase, auTop, uv.x) * lake * refl * 0.22;
            a = clamp(curtain * 0.74 + lake * refl * 0.22, 0.0, 0.66);
        }

        float effA = clamp(a * u_alpha, 0.0, 0.74);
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

/**
 * Fixed-allocation dt-integrated particle simulation so weather/mood particles NEVER
 * teleport, reverse direction, or stutter when beat energy or play/pause changes.
 */
internal class MoodParticleSimulation(private val maxParticles: Int = 72) {
    val x = FloatArray(maxParticles)
    val y = FloatArray(maxParticles)
    val depth = FloatArray(maxParticles)
    val phase = FloatArray(maxParticles)
    val speed = FloatArray(maxParticles)
    private var seededMood: TrackMood? = null

    fun ensureMood(mood: TrackMood) {
        if (seededMood == mood) return
        seededMood = mood
        val s = mood.index * 1013 + 317
        for (i in 0 until maxParticles) {
            x[i] = moodHash(s + i * 11)
            y[i] = moodHash(s + i * 17 + 5)
            depth[i] = moodHash(s + i * 23)
            phase[i] = moodHash(s + i * 31) * (PI.toFloat() * 2f)
            speed[i] = when (mood) {
                TrackMood.MELANCHOLIC_RAIN -> 0.58f + 0.56f * depth[i]
                TrackMood.STORMY_DRAMA -> 0.82f + 0.72f * depth[i]
                TrackMood.GOLDEN_HOUR -> 0.022f + 0.026f * depth[i]
                TrackMood.EUPHORIC_ELECTRIC -> 0.075f + 0.11f * depth[i]
                TrackMood.DARK_RAGE -> 0.12f + 0.16f * depth[i]
                TrackMood.COSMIC_AMBIENT -> 0.004f + 0.006f * depth[i]
                TrackMood.CITY_BOKEH -> 0.008f + 0.012f * depth[i]
                TrackMood.TENDER_BLOSSOM -> 0.065f + 0.075f * depth[i]
                TrackMood.COZY_HEARTH -> 0.022f + 0.028f * depth[i]
                TrackMood.MYSTIC_AURORA -> 0.020f + 0.025f * depth[i]
            }
        }
    }

    fun step(mood: TrackMood, dtSec: Float, t: Float) {
        ensureMood(mood)
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        when (mood) {
            TrackMood.MELANCHOLIC_RAIN -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrap01(x[i] - v * 0.16f * dt)
                    y[i] = wrap01(y[i] + v * dt)
                }
            }
            TrackMood.STORMY_DRAMA -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrap01(x[i] - v * 0.34f * dt)
                    y[i] = wrap01(y[i] + v * dt)
                }
            }
            TrackMood.TENDER_BLOSSOM -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrap01(x[i] + (v * 0.58f + sin(t * 0.85f + phase[i]) * 0.018f) * dt)
                    y[i] = wrap01(y[i] + v * dt)
                }
            }
            TrackMood.DARK_RAGE -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrap01(x[i] + sin(t * 1.15f + phase[i]) * 0.032f * dt)
                    y[i] = wrap01(y[i] - v * dt)
                }
            }
            TrackMood.EUPHORIC_ELECTRIC, TrackMood.GOLDEN_HOUR, TrackMood.COZY_HEARTH, TrackMood.MYSTIC_AURORA -> {
                for (i in 0 until maxParticles) {
                    val v = speed[i]
                    x[i] = wrap01(x[i] + sin(t * 0.65f + phase[i]) * 0.016f * dt)
                    y[i] = wrap01(y[i] - v * dt)
                }
            }
            TrackMood.COSMIC_AMBIENT -> {
                for (i in 0 until maxParticles) {
                    x[i] = wrap01(x[i] + speed[i] * 0.25f * dt)
                }
            }
            TrackMood.CITY_BOKEH -> {
                for (i in 0 until maxParticles) {
                    val dir = if (i % 2 == 0) 1f else -1f
                    x[i] = wrap01(x[i] + speed[i] * dir * dt)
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
    }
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
    internal val shaderTick: () -> Int,
    internal val sprites: MoodSpriteAtlas,
    internal val curSim: MoodParticleSimulation,
    internal val prevSim: MoodParticleSimulation,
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
    val curSim = remember { MoodParticleSimulation().apply { ensureMood(targetMood) } }
    val prevSim = remember { MoodParticleSimulation().apply { ensureMood(targetMood) } }
    val tints = remember { CachedTintFilters() }
    val scratchPath = remember { Path() }

    val curMoodRef = remember { arrayOf(targetMood) }
    val prevMoodRef = remember { arrayOf(targetMood) }
    val blendRef = remember { floatArrayOf(1f) }
    val timeSecRef = remember { floatArrayOf(0f) }
    val energyRef = remember { floatArrayOf(0.20f) }
    val bassRef = remember { floatArrayOf(0f) }
    val highRef = remember { floatArrayOf(0f) }
    val visRef = remember { floatArrayOf(0f) }
    var frameTick by remember { mutableIntStateOf(0) }
    var shaderTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(targetMood) {
        if (targetMood != curMoodRef[0]) {
            prevMoodRef[0] = curMoodRef[0]
            prevSim.ensureMood(prevMoodRef[0])
            curMoodRef[0] = targetMood
            curSim.ensureMood(targetMood)
            blendRef[0] = 0f
        }
    }

    // Weather simulation runs at steady natural 1.0x speed even when paused (no crawl/stutter!).
    // Audio rhythm only modulates ambient glow/intensity — never accelerates or reverses time.
    LaunchedEffect(enabled, animationsActive) {
        if (!enabled || !animationsActive) {
            visRef[0] = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var lastShaderNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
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
                if (blendRef[0] < 1f) {
                    blendRef[0] = (blendRef[0] + dt / 1.4f).coerceAtMost(1f)
                    prevSim.step(prevMoodRef[0], dt, t)
                }
                curSim.step(curMoodRef[0], dt, t)

                frameTick++
                if (lastShaderNanos == 0L || (now - lastShaderNanos) >= 40_000_000L) {
                    lastShaderNanos = now
                    shaderTick++
                    latestOnTick()
                }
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
            shaderTick = { shaderTick },
            sprites = sprites,
            curSim = curSim,
            prevSim = prevSim,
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
        frameTickProvider = state.shaderTick,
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
        state.tints.sync(pri, sec, hi)
        val mix = state.transitionProgress()
        val cur = state.currentMood()
        val prev = state.previousMood()
        if (mix < 0.999f && prev != cur) {
            drawMoodParticles(prev, state.prevSim, foreground = false, t = t, alpha = vis * (1f - mix), highP = state.highPulse(), sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, sec = sec, hi = hi)
        }
        drawMoodParticles(cur, state.curSim, foreground = false, t = t, alpha = vis * mix, highP = state.highPulse(), sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, sec = sec, hi = hi)
    }
}

/**
 * Sparse foreground depth plane rendered gently over the player disc stage.
 * Keeps backdrop-only moods (bokeh, cosmic starfield/comet, window drops, lightning) off the disc
 * and softens alpha near the vinyl center so album art stays razor-crisp.
 */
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
        state.tints.sync(pri, sec, hi)
        val mix = state.transitionProgress()
        val cur = state.currentMood()
        val prev = state.previousMood()
        if (mix < 0.999f && prev != cur) {
            drawMoodParticles(prev, state.prevSim, foreground = true, t = t, alpha = vis * (1f - mix), highP = state.highPulse(), sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, sec = sec, hi = hi)
        }
        drawMoodParticles(cur, state.curSim, foreground = true, t = t, alpha = vis * mix, highP = state.highPulse(), sprites = state.sprites, tints = state.tints, scratchPath = state.scratchPath, pri = pri, sec = sec, hi = hi)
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

private fun discEdgeAttenuation(x: Float, y: Float, w: Float, h: Float): Float {
    val r = hypot((x - w * 0.5f) / (w * 0.44f), (y - h * 0.5f) / (h * 0.44f))
    return ((r - 0.35f) / 0.65f).coerceIn(0.24f, 1f)
}

private fun DrawScope.drawSpriteAt(
    bmp: ImageBitmap,
    cx: Float,
    cy: Float,
    radius: Float,
    filter: ColorFilter,
    alpha: Float,
) {
    if (alpha <= 0.005f || radius <= 0.4f) return
    val d = (radius * 2f).roundToInt().coerceAtLeast(1)
    drawImage(
        image = bmp,
        dstOffset = IntOffset((cx - radius).roundToInt(), (cy - radius).roundToInt()),
        dstSize = IntSize(d, d),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = filter,
        filterQuality = FilterQuality.Low,
    )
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
    drawImage(
        image = glow,
        dstOffset = IntOffset((cx - spikeLen * 0.5f).roundToInt(), (cy - spikeThick * 0.5f).roundToInt()),
        dstSize = IntSize(spikeLen, spikeThick),
        alpha = (alpha * 0.72f).coerceIn(0f, 1f),
        filterQuality = FilterQuality.Low,
    )
    drawImage(
        image = glow,
        dstOffset = IntOffset((cx - spikeThick * 0.5f).roundToInt(), (cy - spikeLen * 0.5f).roundToInt()),
        dstSize = IntSize(spikeThick, spikeLen),
        alpha = (alpha * 0.72f).coerceIn(0f, 1f),
        filterQuality = FilterQuality.Low,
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
    scratchPath: Path,
) {
    if (alpha <= 0.04f) return
    var pts = arrayOf(Offset(x0, y0), Offset(x1, y1))
    var d = disp
    for (it in 0 until 4) {
        val next = Array(pts.size * 2 - 1) { Offset.Zero }
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            next[i * 2] = a
            next[i * 2 + 1] = Offset(
                (a.x + b.x) * 0.5f + (moodHash(seed + it * 97 + i * 31) - 0.5f) * d,
                (a.y + b.y) * 0.5f + (moodHash(seed + it * 131 + i * 17) - 0.5f) * d * 0.35f,
            )
        }
        next[next.lastIndex] = pts.last()
        pts = next
        d *= 0.52f
    }
    scratchPath.reset()
    pts.forEachIndexed { idx, pt -> if (idx == 0) scratchPath.moveTo(pt.x, pt.y) else scratchPath.lineTo(pt.x, pt.y) }
    drawPath(scratchPath, glow.copy(alpha = 0.18f * alpha), style = Stroke(width = 13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(scratchPath, glow.copy(alpha = 0.48f * alpha), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(scratchPath, Color.White.copy(alpha = 0.92f * alpha), style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

internal fun DrawScope.drawMoodParticles(
    mood: TrackMood,
    sim: MoodParticleSimulation,
    foreground: Boolean,
    t: Float,
    alpha: Float,
    highP: Float,
    sprites: MoodSpriteAtlas,
    tints: CachedTintFilters,
    scratchPath: Path,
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
            val count = if (foreground) 8 else 52
            val start = if (foreground) 56 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val len = (20f + 54f * d) * hScale
                val dx = -len * 0.16f
                val baseA = (0.09f + 0.22f * d) * (if (foreground) 0.42f * edge else 0.92f) * alpha
                // Tapered rain streak: faint tail + brighter tip (zero Brush allocations)
                val sw = 0.6f + 1.2f * d
                drawLine(hi.copy(alpha = baseA * 0.42f), Offset(x, y), Offset(x + dx * 0.62f, y + len * 0.62f), strokeWidth = sw * 0.72f, cap = StrokeCap.Round)
                drawLine(hi.copy(alpha = baseA), Offset(x + dx * 0.56f, y + len * 0.56f), Offset(x + dx, y + len), strokeWidth = sw, cap = StrokeCap.Round)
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
            val emberPri = lerp(pri, Color(0xFFEF4444), 0.38f)
            val count = if (foreground) 8 else 36
            val start = if (foreground) 40 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val len = (10f + 26f * d) * hScale
                val curl = (moodHash(seed + i * 31) - 0.5f) * 20f * d
                val sw = 0.9f + 1.6f * d
                // Two-segment curved ember tail using zero Path allocations
                drawLine(emberPri.copy(alpha = 0.28f * d * edge * alpha), Offset(x + curl * 0.55f, y + len), Offset(x - curl * 0.22f, y + len * 0.46f), strokeWidth = sw * 0.7f, cap = StrokeCap.Round)
                drawLine(emberPri.copy(alpha = 0.46f * d * edge * alpha), Offset(x - curl * 0.22f, y + len * 0.46f), Offset(x, y), strokeWidth = sw, cap = StrokeCap.Round)
                drawSpriteAt(sprites.glow, x, y, (2.2f + 5.8f * d) * hScale, tints.emberFilter, 0.72f * d * edge * alpha)
            }
            val ashCount = if (foreground) 4 else 10
            for (i in 0 until ashCount) {
                val ax = sim.x[(52 + i) % 72] * w
                val ay = sim.y[(52 + i) % 72] * h
                val sz = (1.6f + moodHash(seed + 900 + i * 29) * 3.0f) * hScale
                rotate(degrees = t * 24f + i * 41f, pivot = Offset(ax, ay)) {
                    drawOval(Color(0xFF0E0505).copy(alpha = 0.50f * alpha), Offset(ax - sz, ay - sz * 0.45f), Size(sz * 2f, sz * 0.9f))
                }
            }
        }
        TrackMood.COSMIC_AMBIENT -> {
            // Cosmic starfield & comet live strictly behind the disc so album art stays clean.
            if (foreground) return
            val starCols = arrayOf(Color(0xFFCADBFF), Color.White, Color(0xFFFFF1DA), Color(0xFFFFD3A0), Color(0xFF9AC5FF))
            for (i in 0 until 130) {
                val x = wrap01(moodHash(seed + i * 11) + t * 0.0018f) * w
                val y = moodHash(seed + i * 13) * h
                val mag = moodHash(seed + i * 19).pow(3.4f)
                val twinkle = 0.74f + 0.26f * sin(t * (1.2f + mag * 2.5f) + i)
                drawCircle(starCols[i % starCols.size].copy(alpha = (0.22f + mag * 0.70f) * twinkle * alpha), 0.5f + mag * 2.0f, Offset(x, y))
            }
            val progress = wrap01(t * 0.050f)
            val sx = w * (1.06f - progress * 0.88f)
            val sy = h * (0.08f + progress * 0.32f)
            val tailLen = w * 0.16f
            rotate(degrees = -28f, pivot = Offset(sx, sy)) {
                drawImage(
                    image = sprites.glow,
                    dstOffset = IntOffset(sx.roundToInt(), (sy - 4.5f * hScale).roundToInt()),
                    dstSize = IntSize(tailLen.roundToInt().coerceAtLeast(4), (9f * hScale).roundToInt().coerceAtLeast(2)),
                    alpha = (0.58f * alpha).coerceIn(0f, 1f),
                    colorFilter = tints.secFilter,
                    filterQuality = FilterQuality.Low,
                )
            }
            drawAiryDiffractionStar(sprites.glow, sx, sy, 9.5f * hScale, tints.secFilter, 0.84f * alpha)
            for (i in 0 until 4) {
                val sx2 = (0.10f + moodHash(seed + i * 37) * 0.80f) * w
                val sy2 = (0.08f + moodHash(seed + i * 43) * 0.68f) * h
                val r = (7f + moodHash(seed + i * 53) * 5f) * hScale
                drawAiryDiffractionStar(sprites.glow, sx2, sy2, r, if (i % 2 == 0) tints.priFilter else tints.secFilter, 0.68f * (0.72f + 0.28f * sin(t * 1.8f + i * 2.4f)) * alpha)
            }
        }
        TrackMood.CITY_BOKEH -> {
            // Optical street bokeh stays strictly behind the vinyl disc.
            if (foreground) return
            val filters = arrayOf(tints.hiFilter, tints.priFilter, tints.secFilter, tints.orangeFilter)
            for (i in 0 until 20) {
                val x = sim.x[i] * w
                val y = (0.56f + (moodHash(seed + i * 23) - 0.5f) * 0.16f) * h
                val r = (4f + sim.depth[i] * 9f) * hScale
                drawSpriteAt(sprites.bokeh, x, y, r, filters[i % 4], (0.26f + moodHash(seed + i * 31) * 0.28f) * alpha)
            }
            for (i in 0 until 14) {
                val x = sim.x[22 + i] * w
                val y = (0.12f + moodHash(seed + 400 + i * 29) * 0.72f) * h
                val r = (14f + sim.depth[22 + i] * 24f) * hScale
                drawSpriteAt(sprites.bokeh, x, y, r, filters[(i + 1) % 4], (0.16f + moodHash(seed + i * 41) * 0.16f) * alpha)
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
                val rot = moodHash(seed + i * 31) * 360f + t * (16f + 16f * d)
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
            if (!foreground) {
                val wave = sin(t * 1.1f) * sin(t * 2.5f + 1.1f)
                val flash = (wave.coerceAtLeast(0f).pow(12f) + highP * 0.32f).coerceIn(0f, 1f) * alpha
                if (flash > 0.05f) {
                    val slot = (t / 4.2f).toInt()
                    val bx = w * (0.28f + moodHash(slot * 71) * 0.48f)
                    drawFractalBolt(bx, 0f, bx - w * 0.12f, h * 0.60f, 54f * hScale, 911 + slot * 17, hi, flash, scratchPath)
                }
            }
            val count = if (foreground) 8 else 48
            val start = if (foreground) 52 else 0
            for (k in 0 until count) {
                val i = start + k
                val d = sim.depth[i]
                val x = sim.x[i] * w
                val y = sim.y[i] * h
                val edge = if (foreground) discEdgeAttenuation(x, y, w, h) else 1f
                val len = (22f + 48f * d) * hScale
                val baseA = (0.11f + 0.20f * d) * (if (foreground) 0.45f * edge else 1f) * alpha
                val sw = 0.7f + 1.2f * d
                drawLine(hi.copy(alpha = baseA * 0.4f), Offset(x, y), Offset(x - len * 0.22f, y + len * 0.64f), strokeWidth = sw * 0.72f, cap = StrokeCap.Round)
                drawLine(hi.copy(alpha = baseA), Offset(x - len * 0.19f, y + len * 0.56f), Offset(x - len * 0.34f, y + len), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
        TrackMood.COZY_HEARTH -> {
            if (!foreground) {
                // Soft out-of-focus warm Edison fairy lights strictly on the backdrop
                for (i in 0 until 12) {
                    val u = 0.06f + i / 11f * 0.88f
                    val x = u * w
                    val sag = sin(i / 11f * PI.toFloat()) * 42f * hScale
                    val y = h * 0.16f + sag + (moodHash(seed + i * 11) - 0.5f) * 10f
                    val r = (18f + moodHash(seed + i * 17) * 12f) * hScale
                    val sway = 0.82f + 0.18f * sin(t * 1.4f + i)
                    drawSpriteAt(sprites.glow, x, y, r, tints.warmAmberFilter, (0.12f + moodHash(seed + i * 19) * 0.08f) * sway * alpha)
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
