package com.platter.music.ui.holiday

import java.util.concurrent.atomic.AtomicInteger

private val holidayFrostSeedCounter = AtomicInteger(1)

internal fun nextHolidayFrostSeed(): Float =
    ((holidayFrostSeedCounter.getAndIncrement() * 3.71f) % 17.0f) + 0.5f

private const val HOLIDAY_SIMPLEX_NOISE_AGSL = """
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
"""

internal const val HOLIDAY_FROST_VIGNETTE_AGSL = """
uniform float2 u_resolution;
uniform float u_time;
uniform float3 u_frostColor;
uniform float3 u_warmTint;
uniform float u_strength;
uniform float u_warmMix;
$HOLIDAY_SIMPLEX_NOISE_AGSL

half4 main(float2 fragCoord) {
    float2 res = max(u_resolution, float2(1.0));
    float minDim = max(min(res.x, res.y), 1.0);
    float2 p = (fragCoord - res * 0.5) / minDim;
    float2 uv = fragCoord / res;
    float2 centered = abs(uv - 0.5) * 2.0;
    float edgeDist = max(centered.x, centered.y);
    float cornerDist = length(max(centered - 0.44, 0.0));

    if (edgeDist < 0.48 && cornerDist <= 0.001) {
        return half4(0.0);
    }

    float t = u_time * 0.03;
    float n1 = snoise(p * 3.8 + float2(1.4 + t * 0.35, -0.7 - t * 0.22)) * 0.5 + 0.5;
    float n2 = snoise(p * 9.2 + float2(n1 * 1.4 - t * 0.2, -n1 * 1.1)) * 0.5 + 0.5;
    float n3 = snoise(p * 22.0 + float2(-2.3, 4.1 + t * 0.15)) * 0.5 + 0.5;
    float mist = clamp(n1 * 0.56 + n2 * 0.30 + n3 * 0.14, 0.0, 1.0);

    float env = smoothstep(0.66, 1.04, edgeDist + (mist - 0.45) * 0.16) * 0.42
              + smoothstep(0.16, 0.88, cornerDist + (mist - 0.45) * 0.18) * 0.58;

    float topWarm = smoothstep(0.44, 0.0, uv.y) * u_warmMix;
    float3 crispWhite = mix(u_frostColor, float3(0.92, 0.96, 1.00), 0.62);
    float3 rgb = mix(u_frostColor, crispWhite, smoothstep(0.60, 0.95, mist) * 0.24);
    rgb = mix(rgb, u_warmTint, topWarm * 0.48 + (1.0 - n1) * 0.22);

    float rawAlpha = env * (0.12 + 0.14 * mist) * u_strength;
    float alpha = (rawAlpha / (rawAlpha + 0.36)) * 0.22;
    return half4(rgb * alpha, alpha);
}
"""

internal const val HOLIDAY_BUTTON_ICE_AGSL = """
uniform float2 u_resolution;
uniform float4 u_cornerRadii;
uniform float u_isDark;
uniform float u_density;
uniform float u_iceBandPx;
uniform float u_frostStrength;
uniform float u_warmGlow;
uniform float u_glacierMix;
uniform float u_seed;
uniform float3 u_envPrimary;
uniform float3 u_envSecondary;
$HOLIDAY_SIMPLEX_NOISE_AGSL

float sdRoundedBox4(float2 p, float2 halfSize, float4 r) {
    // r: x = topRight, y = bottomRight, z = topLeft, w = bottomLeft
    float2 rx = (p.x > 0.0) ? r.xy : r.zw;
    float cornerR = (p.y > 0.0) ? rx.y : rx.x;
    float2 q = abs(p) - halfSize + float2(cornerR);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - cornerR;
}

half4 main(float2 fragCoord) {
    float2 res = max(u_resolution, float2(2.0));
    float2 halfSize = res * 0.5;
    float maxCorner = max(min(halfSize.x, halfSize.y), 0.5);
    float4 radii = clamp(u_cornerRadii, float4(0.5), float4(maxCorner));
    float2 p = fragCoord - halfSize;
    float dist = sdRoundedBox4(p, halfSize, radii);
    if (dist > 0.5) return half4(0.0);

    float dens = max(u_density, 1.0);
    float2 resDp = res / dens;
    float2 coordDp = fragCoord / dens;
    float minDimDp = min(resDp.x, resDp.y);
    float panelFactor = smoothstep(52.0, 168.0, minDimDp);

    float insetDp = max(-dist, 0.0) / dens;
    float2 edgeDp = min(coordDp, resDp - coordDp);
    float cornerDistDp = length(max(edgeDp, float2(0.0)));
    float cornerReachDp = mix(7.5, 32.0, panelFactor);
    float maxEdgeDp = mix(6.5, 11.0, panelFactor);
    if (insetDp > maxEdgeDp && cornerDistDp > cornerReachDp * 1.15) {
        return half4(0.0);
    }

    // Anchor noise & top-shelf frost to top-left dp space so stretching menus never strobe or slide.
    float2 nCoord = coordDp * 0.14 + float2(u_seed * 1.37, u_seed * 0.89);
    float nMacro = snoise(nCoord * 0.50) * 0.5 + 0.5;
    float nDetail = snoise(nCoord * 1.45 + float2(nMacro * 1.1, -nMacro * 0.9));
    float nFine = snoise(nCoord * 3.15 + float2(-1.3, 2.2));
    float vein = exp(-abs(nDetail + nFine * 0.42) * 5.8);
    float facet = clamp(abs(nMacro - 0.5) * 1.8 + vein * 0.65, 0.0, 1.0);

    float topBias = 1.0 - smoothstep(0.0, min(resDp.y * 0.72, 24.0), coordDp.y);

    // Compact buttons: subtle translucent glacial rim + crisp ice veins, zero white halo
    float cBand = clamp(u_iceBandPx / dens, 3.8, 6.2);
    float cReach = cBand * (0.76 + 0.38 * topBias);
    float cBody = (1.0 - smoothstep(0.0, cReach, insetDp + (1.0 - facet) * 1.6)) * (0.64 + 0.36 * vein);
    float cVeins = vein * (1.0 - smoothstep(0.0, cReach * 1.24, insetDp)) * 0.36;
    float cMask = clamp(cBody + cVeins, 0.0, 1.0);

    // Translucent panels: subtle frosted corner & edge rim without intruding into content
    float cCorner = 1.0 - smoothstep(0.0, 32.0, cornerDistDp + (nMacro - 0.5) * 8.0);
    float topShelf = (1.0 - smoothstep(0.0, 16.0, coordDp.y)) * (1.0 - smoothstep(0.0, 11.0, insetDp + (nMacro - 0.5) * 4.0));
    float pRim = (1.0 - smoothstep(0.0, 11.0, insetDp + (1.0 - facet) * 2.5)) * (0.52 + 0.48 * vein);
    float pIce = clamp(max(max(cCorner * 0.90, topShelf * 0.80) * (0.56 + 0.44 * facet), pRim * 0.74) + vein * cCorner * 0.30, 0.0, 1.0);

    float cov = mix(cMask, pIce, panelFactor);
    float alpha = (cov * mix(0.22, 0.20, panelFactor)) * u_frostStrength;
    alpha = clamp(alpha, 0.0, 0.26);
    if (alpha <= 0.004) return half4(0.0);

    float3 envPri = mix(u_envPrimary * 0.78, mix(u_envPrimary, float3(0.76, 0.90, 1.00), 0.22), u_isDark);
    float3 envSec = mix(u_envSecondary * 0.78, mix(u_envSecondary, float3(0.80, 0.92, 1.00), 0.22), u_isDark);
    float3 turquoise = mix(mix(float3(0.14, 0.48, 0.74), float3(0.24, 0.68, 0.92), u_isDark), envPri, 0.66);
    float3 glacierDeep = mix(mix(float3(0.22, 0.58, 0.84), float3(0.36, 0.78, 0.98), u_isDark), envSec, 0.64);
    float3 iceHighlight = mix(float3(0.58, 0.84, 0.98), float3(0.88, 0.97, 1.00), u_isDark);
    float3 brightVein = mix(iceHighlight, mix(envPri, envSec, 0.4), 0.36);

    float3 rgb = mix(turquoise, glacierDeep, clamp(u_glacierMix * 0.45 + topBias * 0.35 + nMacro * 0.16, 0.0, 1.0));
    rgb = mix(rgb, brightVein, clamp(vein * 0.72 + topBias * 0.16, 0.0, 0.90));

    float warmMask = smoothstep(0.0, max(resDp.x, 24.0), coordDp.x) * topBias * u_warmGlow * (1.0 - panelFactor * 0.45);
    rgb = mix(rgb, mix(envSec, float3(0.95, 0.96, 1.00), 0.25), warmMask * 0.24);

    return half4(rgb * alpha, alpha);
}
"""

internal const val HOLIDAY_DISC_FROST_AGSL = """
uniform float2 u_center;
uniform float u_radius;
uniform float u_angleRad;
uniform float u_isDark;
uniform float2 u_lightTilt;
uniform float3 u_envPrimary;
uniform float3 u_envSecondary;
$HOLIDAY_SIMPLEX_NOISE_AGSL

half4 main(float2 fragCoord) {
    float rSafe = max(u_radius, 1.0);
    float2 p = (fragCoord - u_center) / rSafe;
    float r = length(p);
    if (r < 0.76 || r > 0.998) {
        return half4(0.0);
    }

    float ca = cos(u_angleRad);
    float sa = sin(u_angleRad);
    float2 pRot = float2(p.x * ca + p.y * sa, -p.x * sa + p.y * ca);

    float nMacro = snoise(pRot * 3.8 + float2(0.8, -1.2)) * 0.5 + 0.5;
    float nDetail = snoise(pRot * 9.5 + float2(nMacro * 1.2, 0.5)) * 0.5 + 0.5;
    float nEdge = nMacro * 0.55 + nDetail * 0.45;
    float grooveCatch = 0.72 + 0.28 * sin(r * 175.0);

    // 1. Subtle satin outer-groove frost patches rotating with the vinyl grooves
    float outerSoft = smoothstep(0.76, 0.94, r) * (1.0 - smoothstep(0.968, 0.994, r));
    float groovePatch = smoothstep(0.32, 0.78, nMacro * 0.65 + nDetail * 0.35);
    float grooveAlpha = outerSoft * groovePatch * grooveCatch * mix(0.14, 0.12, u_isDark);

    // 2. Neat satin frost along the vinyl disc's outer rim
    float edgeRimBand = smoothstep(0.93, 0.976, r) * (1.0 - smoothstep(0.985, 0.997, r));
    float edgeCrispCatch = smoothstep(0.966, 0.986, r) * (1.0 - smoothstep(0.991, 0.998, r));
    float2 safeP = p / max(r, 0.001);
    float2 tiltLight = normalize(float2(-0.55 + u_lightTilt.x, -0.65 + u_lightTilt.y));
    float tiltCatch = 0.70 + 0.30 * max(0.0, dot(safeP, tiltLight));
    float edgeMod = 0.45 + 0.55 * nEdge;
    float edgeAlpha = (edgeRimBand * edgeMod * mix(0.18, 0.16, u_isDark) + edgeCrispCatch * tiltCatch * mix(0.14, 0.12, u_isDark));

    float3 envBlend = mix(u_envPrimary, u_envSecondary, nEdge);
    float3 envAdapted = mix(envBlend * 0.82, mix(envBlend, float3(0.86, 0.95, 1.00), 0.24), u_isDark);
    float3 baseIce = mix(float3(0.28, 0.54, 0.80), float3(0.88, 0.96, 1.00), u_isDark);
    float3 iceCol = mix(baseIce, envAdapted, 0.58);
    float3 crispIce = mix(float3(0.84, 0.93, 1.00), float3(0.98, 0.995, 1.00), u_isDark);
    float3 brightIce = mix(crispIce, mix(u_envPrimary, u_envSecondary, 0.35), 0.30);
    float highlightMix = clamp(0.35 * nDetail + edgeCrispCatch * 0.65, 0.0, 1.0);
    float3 rgb = mix(iceCol, brightIce, highlightMix);

    float maxEdgeA = mix(0.22, 0.20, u_isDark);
    float alpha = clamp(max(grooveAlpha, 0.0) + edgeAlpha, 0.0, maxEdgeA);
    return half4(rgb * alpha, alpha);
}
"""

internal const val HOLIDAY_BLIZZARD_STORM_AGSL = """
uniform float2 u_resolution;
uniform float2 u_origin;
uniform float u_progress;
uniform float u_time;
uniform float u_isDark;
$HOLIDAY_SIMPLEX_NOISE_AGSL

float blizzardFbm(float2 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 3; i++) {
        v += a * (snoise(p) * 0.5 + 0.5);
        p = float2(p.x * 1.92 - p.y * 0.85, p.x * 0.85 + p.y * 1.92) + float2(7.3, 4.1);
        a *= 0.48;
    }
    return clamp(v, 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 res = max(u_resolution, float2(2.0));
    float2 uv = fragCoord / res;
    float p = clamp(u_progress, 0.0, 1.0);
    if (p <= 0.001 || p >= 0.999) return half4(0.0);

    float aspect = res.x / res.y;
    float2 aUv = float2((uv.x - 0.5) * aspect, uv.y - 0.5);
    float2 delta = float2((uv.x - u_origin.x) * aspect, uv.y - u_origin.y);
    float tapDist = length(delta);

    float gustRadius = p * 2.55;
    float ringBand = exp(-pow((tapDist - gustRadius) / 0.24, 2.0));
    float insideGust = 1.0 - smoothstep(gustRadius - 0.22, gustRadius + 0.14, tapDist);

    // Multi-octave simplex wind advection across the screen
    float2 flow = aUv * 2.4 - float2(p * 3.1 + u_time * 0.55, p * 1.15);
    float nCoarse = blizzardFbm(flow);
    float nFine = snoise(flow * 2.6 + float2(nCoarse * 1.8, -u_time * 0.7)) * 0.5 + 0.5;
    float windCloud = clamp(nCoarse * 0.68 + nFine * 0.32, 0.0, 1.0);

    float2 edgeVec = abs(uv - 0.5) * 2.0;
    float edgeDist = max(edgeVec.x, edgeVec.y);
    float frostReach = smoothstep(0.06, 0.46, p) * (1.0 - smoothstep(0.66, 0.98, p));
    float frostMask = smoothstep(0.55 - frostReach * 0.52, 0.99, edgeDist + windCloud * 0.22) * frostReach;

    float whiteoutIn = smoothstep(0.10, 0.50, p);
    float whiteoutOut = 1.0 - smoothstep(0.58, 0.96, p);
    float whiteout = whiteoutIn * whiteoutOut;

    float centerDist = length(aUv + float2((nCoarse - 0.5) * 0.16, (nFine - 0.5) * 0.16));
    float eyeRadius = smoothstep(0.58, 0.99, p) * 1.48;
    float eyeClear = 1.0 - smoothstep(max(eyeRadius - 0.34, 0.0), eyeRadius + 0.05, centerDist);

    float stormDensity = clamp(
        ringBand * 0.48 * (1.0 - smoothstep(0.28, 0.62, p)) +
        insideGust * whiteout * (0.50 + 0.62 * windCloud) +
        frostMask * (0.68 + 0.24 * nFine),
        0.0,
        1.0
    );
    stormDensity *= (1.0 - eyeClear * 0.94);

    float3 iceCool = mix(float3(0.46, 0.72, 0.94), float3(0.64, 0.85, 0.98), u_isDark);
    float3 snowWhite = mix(float3(0.92, 0.96, 1.00), float3(0.97, 0.99, 1.00), u_isDark);
    float3 rgb = mix(iceCool, snowWhite, clamp(windCloud * 0.72 + whiteout * 0.55 + ringBand * 0.28, 0.0, 1.0));

    float alpha = clamp(stormDensity * 0.95, 0.0, 0.95);
    return half4(rgb * alpha, alpha);
}
"""

internal const val HOLIDAY_RECAP_AURORA_AGSL = """
uniform float2 u_resolution;
uniform float u_time;
uniform float3 u_primary;
uniform float3 u_secondary;
uniform float u_isDark;

float curtainMask(float y, float ridgeY, float px, float time, float seedShift) {
    float dy = y - ridgeY;
    float upFade = exp(-max(-dy, 0.0) * 5.0);
    float downFade = exp(-max(dy, 0.0) * 16.5);
    float pillar = 0.72
        + 0.16 * sin(px * 11.5 + sin(px * 3.7 + time * 0.22 + seedShift) * 1.8)
        + 0.12 * cos(px * 19.3 - time * 0.30 + y * 2.1 + seedShift * 2.0);
    return upFade * downFade * clamp(pillar, 0.35, 1.15);
}

half4 main(float2 fragCoord) {
    float2 res = max(u_resolution, float2(1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float px = (uv.x - 0.5) * aspect;

    float waveA = 0.07 * sin(px * 3.8 + u_time * 0.28) + 0.04 * cos(px * 7.1 - u_time * 0.18);
    float waveB = 0.08 * cos(px * 3.1 - u_time * 0.24 + 0.9) + 0.045 * sin(px * 6.3 + u_time * 0.16);
    float waveC = 0.06 * sin(px * 2.7 + u_time * 0.19 + 2.1) + 0.03 * cos(px * 5.2 - u_time * 0.14);

    float ridgeA = 0.26 + waveA;
    float ridgeB = 0.42 + waveB;
    float ridgeC = 0.59 + waveC;

    float edgeX = smoothstep(0.0, 0.24, uv.x) * (1.0 - smoothstep(0.76, 1.0, uv.x));
    float edgeY = smoothstep(0.0, 0.14, uv.y) * (1.0 - smoothstep(0.82, 1.0, uv.y));
    float edgeFade = edgeX * edgeY;

    float cA = curtainMask(uv.y, ridgeA, px, u_time, 0.0) * smoothstep(0.02, 0.32, uv.x) * (1.0 - smoothstep(0.70, 0.99, uv.x));
    float cB = curtainMask(uv.y, ridgeB, px, u_time * 0.9, 1.7) * smoothstep(0.0, 0.26, uv.x) * (1.0 - smoothstep(0.74, 1.0, uv.x));
    float cC = curtainMask(uv.y, ridgeC, px, u_time * 0.7, 3.4) * smoothstep(0.18, 0.60, uv.x) * (1.0 - smoothstep(0.76, 1.0, uv.x));

    float cornerQuiet = smoothstep(0.0, 0.22, uv.y) * smoothstep(0.0, 0.18, uv.x * (1.0 - uv.x) * 4.0 + 0.08);

    float3 goldWarm = float3(0.98, 0.88, 0.58);
    float3 priCool = mix(u_primary, float3(0.18, 0.96, 0.76), 0.52);
    float3 secWarm = mix(u_secondary, float3(0.72, 0.42, 1.00), 0.46);

    float3 colA = mix(priCool, float3(0.32, 1.00, 0.84), 0.34);
    float3 colB = mix(secWarm, priCool, smoothstep(0.26, 0.82, uv.x));
    float3 colC = mix(secWarm, goldWarm, 0.24);

    float wA = cA * 1.12;
    float wB = cB * 1.04;
    float wC = cC * 0.62;
    float weightSum = max(wA + wB + wC, 0.001);
    float3 rgb = (colA * wA + colB * wB + colC * wC) / weightSum;

    float intensity = (wA + wB + wC) * mix(0.92, 1.06, cornerQuiet) * edgeFade;
    float rawAlpha = intensity * mix(0.26, 0.38, u_isDark);
    float maxAlpha = mix(0.30, 0.44, u_isDark);
    // Soft-knee compression prevents hard contour bands where curtains overlap
    float alpha = (rawAlpha / (rawAlpha + maxAlpha * 1.05)) * maxAlpha;
    return half4(rgb * alpha, alpha);
}
"""

internal const val HOLIDAY_CRYSTAL_VINYL_AGSL = """
uniform float2 u_resolution;
uniform float u_time;
uniform float3 u_accent;
uniform float3 u_secondary;
uniform float u_isDark;
$HOLIDAY_SIMPLEX_NOISE_AGSL

half4 main(float2 fragCoord) {
    float2 res = max(u_resolution, float2(2.0));
    float2 center = res * 0.5;
    float maxR = min(res.x, res.y) * 0.468;
    float2 d = (fragCoord - center) / max(maxR, 1.0);
    float r = length(d);

    float aa = 1.5 / max(maxR, 1.0);
    float discMask = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);
    if (discMask <= 0.001) return half4(0.0);

    float rot = u_time * 0.24;
    float ca = cos(rot);
    float sa = sin(rot);
    float2 dRot = float2(d.x * ca + d.y * sa, -d.x * sa + d.y * ca);
    float angle = atan(d.y, d.x);

    float grooveZone = smoothstep(0.455, 0.475, r) * (1.0 - smoothstep(0.935, 0.955, r));
    float gap1 = 1.0 - smoothstep(0.0, 0.012, abs(r - 0.63));
    float gap2 = 1.0 - smoothstep(0.0, 0.012, abs(r - 0.79));
    float trackGap = clamp(gap1 + gap2, 0.0, 1.0);

    float gFine = 0.5 + 0.5 * sin(r * 195.0);
    float gMid = 0.5 + 0.5 * sin(r * 96.0 + 1.3);
    float grooveLines = (gFine * 0.65 + gMid * 0.35) * grooveZone * (1.0 - trackGap * 0.85);

    float fanMain = pow(max(0.0001, cos(2.0 * (angle - 0.65 - rot * 0.35))), 5.0);
    float fanSec = pow(max(0.0001, cos(2.0 * (angle + 0.90 - rot * 0.35))), 7.0) * 0.62;
    float specularFan = (fanMain + fanSec) * smoothstep(0.43, 0.52, r) * (1.0 - smoothstep(0.95, 1.0, r));

    float phase = r * 14.0 + angle * 2.0 - rot;
    float3 rainbow = 0.5 + 0.5 * cos(phase + float3(0.0, 2.094, 4.188));
    float prismMask = specularFan * (0.45 + 0.55 * grooveLines) * (1.0 - trackGap * 0.6);

    // Smooth satin Simplex rime along outer grooves (skip snoise on inner 44% where outerFrost == 0)
    float outerFrost = 0.0;
    if (r > 0.66 && r < 1.0) {
        float nCV1 = snoise(dRot * 3.8 + float2(0.8, -1.2)) * 0.5 + 0.5;
        float nCV2 = snoise(dRot * 10.5 + float2(nCV1 * 1.2, 0.6)) * 0.5 + 0.5;
        outerFrost = smoothstep(0.30, 0.80, nCV1 * 0.65 + nCV2 * 0.35)
            * smoothstep(0.66, 0.95, r) * (1.0 - smoothstep(0.975, 1.0, r));
    }

    float fr = clamp(smoothstep(0.45, 1.0, r), 0.0001, 1.0);
    float fresnel = fr * fr * sqrt(fr);
    float tRunout = (r - 0.45) / 0.016;
    float innerRunout = exp(-(tRunout * tRunout));
    float tOuter = (r - 0.985) / 0.014;
    float outerBevel = exp(-(tOuter * tOuter));
    float tInner = (r - 0.945) / 0.012;
    float innerBevel = exp(-(tInner * tInner));
    float keyLight = clamp((-d.x * 0.72 - d.y * 0.69) * 0.5 + 0.5, 0.0, 1.0);
    float tContour = (r - 0.992) / 0.010;
    float lightContour = exp(-(tContour * tContour)) * (1.0 - u_isDark);

    float3 harmonized = mix(u_accent, u_secondary, 0.35);
    float3 darkGlass = mix(harmonized, float3(0.80, 0.90, 0.98), 0.34);
    float3 lightGlass = mix(harmonized, float3(0.24, 0.42, 0.62), 0.38);
    float3 baseTint = mix(lightGlass, darkGlass, u_isDark);

    float3 highlightIce = mix(float3(0.92, 0.96, 1.00), float3(0.96, 0.985, 1.00), u_isDark);
    float3 prismCol = mix(rainbow, harmonized, 0.52);

    float3 rgb = baseTint;
    rgb = mix(rgb, highlightIce, clamp(fresnel * 0.44 + outerFrost * 0.78 + grooveLines * 0.28, 0.0, 1.0));
    rgb = mix(rgb, prismCol, clamp(prismMask * 0.65, 0.0, 0.65));
    rgb = mix(rgb, highlightIce, clamp(outerBevel * (0.45 + 0.55 * keyLight) + innerBevel * 0.55 + innerRunout * 0.5, 0.0, 1.0));
    rgb = mix(rgb, mix(u_accent, float3(0.18, 0.34, 0.52), 0.5), lightContour * 0.78);

    float baseAlpha = mix(0.09, 0.07, u_isDark);
    float alpha = baseAlpha
        + grooveLines * mix(0.12, 0.10, u_isDark)
        + fresnel * mix(0.24, 0.22, u_isDark)
        + specularFan * mix(0.34, 0.36, u_isDark)
        + outerFrost * mix(0.22, 0.26, u_isDark)
        + innerRunout * mix(0.36, 0.32, u_isDark)
        + innerBevel * 0.30
        + outerBevel * (0.42 + 0.44 * keyLight)
        + lightContour * 0.48;
    alpha = clamp(alpha, 0.0, 0.92) * discMask;

    return half4(rgb * alpha, alpha);
}
"""
