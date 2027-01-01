package com.platter.music.ui.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Port of SardineFish/raindrop-fx physics & multi-pass refraction pipeline
 * (https://github.com/SardineFish/raindrop-fx).
 * Coordinates run in a Y-down reference viewport (default 1080x1920), scaled proportionally
 * to the actual screen dimensions during rendering.
 */
data class RaindropFxOptions(
    val spawnIntervalMin: Float,
    val spawnIntervalMax: Float,
    val spawnSizeMin: Float,
    val spawnSizeMax: Float,
    val spawnLimit: Int,
    val gravity: Float,
    val slipRate: Float,
    val xShiftingMin: Float,
    val xShiftingMax: Float,
    val motionIntervalMin: Float,
    val motionIntervalMax: Float,
    val evaporate: Float,
    val trailDropDensity: Float,
    val trailDistanceMin: Float,
    val trailDistanceMax: Float,
    val trailDropSizeMin: Float,
    val trailDropSizeMax: Float,
    val trailSpread: Float,
    val velocitySpread: Float,
    val shrinkRate: Float,
    val colliderSize: Float,
    val dropletsPerSecond: Float,
    val dropletSizeMin: Float,
    val dropletSizeMax: Float,
    val mistTime: Float,
    val mistAlpha: Float,
    val refractBase: Float,
    val refractScale: Float,
) {
    companion object {
        val Rain = RaindropFxOptions(
            spawnIntervalMin = 0.08f,
            spawnIntervalMax = 0.22f,
            spawnSizeMin = 42f,
            spawnSizeMax = 88f,
            spawnLimit = 380,
            gravity = 2300f,
            slipRate = 0.045f,
            xShiftingMin = 0.0f,
            xShiftingMax = 0.14f,
            motionIntervalMin = 0.10f,
            motionIntervalMax = 0.40f,
            evaporate = 10f,
            trailDropDensity = 0.20f,
            trailDistanceMin = 20f,
            trailDistanceMax = 32f,
            trailDropSizeMin = 0.30f,
            trailDropSizeMax = 0.52f,
            trailSpread = 0.55f,
            velocitySpread = 0.30f,
            shrinkRate = 0.012f,
            colliderSize = 1.0f,
            dropletsPerSecond = 52f,
            dropletSizeMin = 10f,
            dropletSizeMax = 28f,
            mistTime = 11f,
            mistAlpha = 0.28f,
            refractBase = 0.09f,
            refractScale = 0.15f,
        )

        val Storm = RaindropFxOptions(
            spawnIntervalMin = 0.045f,
            spawnIntervalMax = 0.13f,
            spawnSizeMin = 48f,
            spawnSizeMax = 96f,
            spawnLimit = 440,
            gravity = 3200f,
            slipRate = 0.065f,
            xShiftingMin = 0.02f,
            xShiftingMax = 0.22f,
            motionIntervalMin = 0.08f,
            motionIntervalMax = 0.30f,
            evaporate = 11f,
            trailDropDensity = 0.22f,
            trailDistanceMin = 18f,
            trailDistanceMax = 28f,
            trailDropSizeMin = 0.32f,
            trailDropSizeMax = 0.54f,
            trailSpread = 0.62f,
            velocitySpread = 0.34f,
            shrinkRate = 0.014f,
            colliderSize = 1.0f,
            dropletsPerSecond = 88f,
            dropletSizeMin = 10f,
            dropletSizeMax = 30f,
            mistTime = 9f,
            mistAlpha = 0.24f,
            refractBase = 0.10f,
            refractScale = 0.16f,
        )
    }
}

class RaindropFxDrop(
    val id: Int,
    val parentId: Int,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var mass: Float,
    var density: Float,
    var spreadX: Float,
    var spreadY: Float,
    var resistance: Float,
    var shifting: Float,
    var nextMotionTime: Float,
    var nextTrailDistance: Float,
    var lastTrailX: Float,
    var lastTrailY: Float,
    var destroyed: Boolean = false,
) {
    val sizeX: Float
        get() = (spreadX + 1f) * sqrt(max(0f, mass)) / density

    val sizeY: Float
        get() = (spreadY + 1f) * sqrt(max(0f, mass)) / density

    fun mergeDistance(colliderSize: Float): Float =
        sizeX * (1f + spreadX) * 0.16f * colliderSize

    fun setSize(sx: Float, sy: Float = sx) {
        mass = (sx * density) * (sx * density)
        if (sx > 0.001f) {
            spreadY = max(0f, sy / sx - 1f)
        }
    }
}

private class RaindropFxCollisionGrid(
    private val refW: Float,
    private val refH: Float,
    private val gridSize: Float,
) {
    private val cols = max(1, (refW / gridSize).toInt() + 2)
    private val rows = max(1, (refH / gridSize).toInt() + 2)
    private val cells: Array<MutableList<RaindropFxDrop>> = Array(cols * rows) { mutableListOf() }

    fun clear() {
        for (i in cells.indices) {
            if (cells[i].isNotEmpty()) cells[i].clear()
        }
    }

    private fun cellX(x: Float): Int = floor(x / gridSize).toInt().coerceIn(0, cols - 1)
    private fun cellY(y: Float): Int = floor(y / gridSize).toInt().coerceIn(0, rows - 1)

    fun insert(drop: RaindropFxDrop) {
        val idx = cellY(drop.y) * cols + cellX(drop.x)
        cells[idx].add(drop)
    }

    fun checkAndMerge(drop: RaindropFxDrop, colliderSize: Float) {
        if (drop.destroyed) return
        val cx = cellX(drop.x)
        val cy = cellY(drop.y)
        val minY = max(0, cy - 1)
        val maxY = min(rows - 1, cy + 1)
        val minX = max(0, cx - 1)
        val maxX = min(cols - 1, cx + 1)

        for (ny in minY..maxY) {
            val rowOff = ny * cols
            for (nx in minX..maxX) {
                val bucket = cells[rowOff + nx]
                for (i in 0 until bucket.size) {
                    val other = bucket[i]
                    if (other === drop || other.destroyed) continue
                    if (drop.parentId == other.id || other.parentId == drop.id) continue
                    if (drop.parentId != -1 && drop.parentId == other.parentId) continue
                    val dist = hypot(drop.x - other.x, drop.y - other.y)
                    val threshold = drop.mergeDistance(colliderSize) + other.mergeDistance(colliderSize)
                    if (dist < threshold) {
                        val totalMass = drop.mass + other.mass
                        if (totalMass <= 0f) continue
                        val survivor = if (drop.mass >= other.mass) drop else other
                        val absorbed = if (drop.mass >= other.mass) other else drop
                        survivor.vx = (survivor.vx * survivor.mass + absorbed.vx * absorbed.mass) / totalMass
                        survivor.vy = (survivor.vy * survivor.mass + absorbed.vy * absorbed.mass) / totalMass
                        survivor.mass = totalMass
                        survivor.x = (survivor.x * survivor.mass + absorbed.x * absorbed.mass) / (survivor.mass + absorbed.mass)
                        survivor.y = (survivor.y * survivor.mass + absorbed.y * absorbed.mass) / (survivor.mass + absorbed.mass)
                        survivor.spreadX = max(survivor.spreadX, absorbed.spreadX) * 0.65f
                        survivor.spreadY = max(survivor.spreadY, absorbed.spreadY) * 0.72f
                        survivor.resistance = min(survivor.resistance, absorbed.resistance) * 0.85f
                        absorbed.destroyed = true
                        if (drop.destroyed) return
                    }
                }
            }
        }
    }
}

/**
 * Simulates falling glass raindrops with gravity, variable resistance, x-shifting, evaporation,
 * velocity elongation, trail splitting, momentum-conserving collision merges, micro-droplets,
 * and mist condensation accumulation.
 */
class RaindropFxSimulator(
    seed: Int = 1337,
    private val maxNewDropletsPerStep: Int = 64,
) {
    var refWidth: Float = 1080f
        private set
    var refHeight: Float = 1920f
        private set

    val drops: MutableList<RaindropFxDrop> = mutableListOf()
    val newDropletX = FloatArray(maxNewDropletsPerStep)
    val newDropletY = FloatArray(maxNewDropletsPerStep)
    val newDropletSize = FloatArray(maxNewDropletsPerStep)
    var newDropletsCount: Int = 0
        private set

    var mistDelta: Float = 0f
        private set
    var resetGeneration: Int = 1
        private set
    var needsInitialSeed: Boolean = true
        private set

    private var rngState: Int = seed
    private var nextDropId: Int = 1
    private var spawnTimer: Float = 0f
    private var dropletAccum: Float = 0f
    private var lastViewportAspect: Float = 0f
    private var grid = RaindropFxCollisionGrid(refWidth, refHeight, 32f)

    private fun rand01(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return ((x and 0x7fffffff) % 100_000) / 100_000f
    }

    private fun randRange(lo: Float, hi: Float): Float = lo + (hi - lo) * rand01()

    fun reset(viewportWidth: Float = 0f, viewportHeight: Float = 0f) {
        if (viewportWidth > 1f && viewportHeight > 1f) {
            val aspect = (viewportWidth / viewportHeight).coerceIn(0.35f, 3.0f)
            if (aspect >= 1f) {
                refHeight = 1080f
                refWidth = 1080f * aspect
            } else {
                refWidth = 1080f
                refHeight = 1080f / aspect
            }
            lastViewportAspect = aspect
        }
        drops.clear()
        newDropletsCount = 0
        spawnTimer = 0f
        dropletAccum = 0f
        mistDelta = 0f
        grid = RaindropFxCollisionGrid(refWidth, refHeight, 32f)
        resetGeneration++
        needsInitialSeed = true
    }

    fun consumeInitialSeedFlag(): Boolean {
        if (!needsInitialSeed) return false
        needsInitialSeed = false
        return true
    }

    fun seedInitialScene(isStorm: Boolean) {
        val opts = if (isStorm) RaindropFxOptions.Storm else RaindropFxOptions.Rain
        val count = if (isStorm) 24 else 16
        repeat(count) {
            if (drops.size < opts.spawnLimit) {
                spawnDrop(opts, yNorm = rand01())
            }
        }
    }

    fun spawnDrop(opts: RaindropFxOptions, yNorm: Float? = null): RaindropFxDrop? {
        if (drops.size >= opts.spawnLimit) return null
        val size = randRange(opts.spawnSizeMin, opts.spawnSizeMax)
        val density = 1.0f
        val x = randRange(0f, refWidth)
        val y = if (yNorm != null) yNorm * refHeight else randRange(-size * 0.5f, refHeight * 0.92f)
        val resistBase = opts.spawnSizeMin + (opts.spawnSizeMax - opts.spawnSizeMin) * (1f - opts.slipRate)
        val drop = RaindropFxDrop(
            id = nextDropId++,
            parentId = -1,
            x = x,
            y = y,
            vx = 0f,
            vy = randRange(12f, 54f),
            mass = (size * density) * (size * density),
            density = density,
            spreadX = 0f,
            spreadY = randRange(0.05f, 0.25f),
            resistance = rand01() * opts.gravity * resistBase * resistBase * 0.0022f,
            shifting = (if (rand01() < 0.5f) -1f else 1f) * randRange(opts.xShiftingMin, opts.xShiftingMax),
            nextMotionTime = randRange(opts.motionIntervalMin, opts.motionIntervalMax),
            nextTrailDistance = randRange(opts.trailDistanceMin, opts.trailDistanceMax),
            lastTrailX = x,
            lastTrailY = y,
        )
        drops.add(drop)
        return drop
    }

    fun step(
        dtSec: Float,
        isStorm: Boolean,
        viewportWidth: Float = 0f,
        viewportHeight: Float = 0f,
    ) {
        if (viewportWidth > 1f && viewportHeight > 1f) {
            val aspect = (viewportWidth / viewportHeight).coerceIn(0.35f, 3.0f)
            if (lastViewportAspect == 0f || abs(aspect - lastViewportAspect) > 0.14f) {
                reset(viewportWidth, viewportHeight)
            }
        }
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val opts = if (isStorm) RaindropFxOptions.Storm else RaindropFxOptions.Rain

        if (drops.isEmpty() && needsInitialSeed) {
            seedInitialScene(isStorm)
        }

        // 1. Spawn new primary falling drops
        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            spawnDrop(opts)
            spawnTimer = randRange(opts.spawnIntervalMin, opts.spawnIntervalMax)
        }

        // 2. Queue new background condensation micro-droplets for Pass 1
        dropletAccum += opts.dropletsPerSecond * dt
        val emitCount = dropletAccum.toInt().coerceAtMost(maxNewDropletsPerStep)
        dropletAccum -= emitCount.toFloat()
        newDropletsCount = emitCount
        for (i in 0 until emitCount) {
            newDropletX[i] = rand01() * refWidth
            newDropletY[i] = rand01() * refHeight
            newDropletSize[i] = randRange(opts.dropletSizeMin, opts.dropletSizeMax)
        }

        mistDelta = dt / max(1f, opts.mistTime)

        // 3. Populate spatial hash grid & resolve collisions
        grid.clear()
        val initialCount = drops.size
        for (i in 0 until initialCount) {
            val d = drops[i]
            if (!d.destroyed) grid.insert(d)
        }

        val resistSize = opts.spawnSizeMin + (opts.spawnSizeMax - opts.spawnSizeMin) * (1f - opts.slipRate)
        val shrinkFactor = opts.shrinkRate.coerceIn(0.0001f, 0.99f).pow(dt)
        val spawnedTrails = ArrayList<RaindropFxDrop>()

        for (i in 0 until initialCount) {
            val d = drops[i]
            if (d.destroyed) continue

            // Random stick-slip resistance & lateral x-shifting updates
            d.nextMotionTime -= dt
            if (d.nextMotionTime <= 0f) {
                d.nextMotionTime = randRange(opts.motionIntervalMin, opts.motionIntervalMax)
                // Scaled from raindrop-fx `rand * gravity * lerp(min,max,1-slip)^2` to match Y-down px/s^2 smoothly.
                d.resistance = rand01() * opts.gravity * resistSize * resistSize * 1.15f
                d.shifting = (if (rand01() < 0.5f) -1f else 1f) * randRange(opts.xShiftingMin, opts.xShiftingMax)
            }

            // Evaporation
            d.mass -= opts.evaporate * dt
            if (d.mass <= 20f || d.y > refHeight + d.sizeY * 1.5f) {
                d.destroyed = true
                continue
            }

            // Gravity vs resistance -> downward velocity (Compose Y-down: vy >= 0)
            val force = opts.gravity * d.mass - d.resistance
            d.vy = (d.vy + (force / max(1f, d.mass)) * dt).coerceIn(0f, if (isStorm) 1350f else 980f)
            d.vx = abs(d.vy) * d.shifting
            d.x += d.vx * dt
            d.y += d.vy * dt

            // Keep drops gently inside horizontal viewport margins
            if (d.x < -d.sizeX || d.x > refWidth + d.sizeX) {
                d.destroyed = true
                continue
            }

            // Velocity-dependent vertical elongation & elastic shrink
            val velSpread = opts.velocitySpread * (2f / PI.toFloat()) * atan(abs(d.vy * 0.005f))
            d.spreadY = max(d.spreadY * shrinkFactor, velSpread)
            d.spreadX *= shrinkFactor

            // Trail drop splitting
            val trailDistSq = (d.x - d.lastTrailX) * (d.x - d.lastTrailX) + (d.y - d.lastTrailY) * (d.y - d.lastTrailY)
            if (d.mass >= 1000f &&
                trailDistSq > d.nextTrailDistance * d.nextTrailDistance &&
                drops.size + spawnedTrails.size < opts.spawnLimit
            ) {
                val trailSize = d.sizeX * randRange(opts.trailDropSizeMin, opts.trailDropSizeMax)
                val trailMass = (trailSize * opts.trailDropDensity) * (trailSize * opts.trailDropDensity)
                if (trailMass > 24f && d.mass - trailMass > 80f) {
                    val tx = d.x + randRange(-5f, 5f)
                    val ty = d.y - d.sizeY * 0.25f
                    val trail = RaindropFxDrop(
                        id = nextDropId++,
                        parentId = d.id,
                        x = tx,
                        y = ty,
                        vx = 0f,
                        vy = 0f,
                        mass = trailMass,
                        density = opts.trailDropDensity,
                        spreadX = 0.08f,
                        spreadY = (abs(d.vy) * 0.0018f * opts.trailSpread).coerceIn(0f, 0.55f),
                        resistance = opts.gravity * trailMass * 1.4f,
                        shifting = 0f,
                        nextMotionTime = randRange(opts.motionIntervalMin, opts.motionIntervalMax),
                        nextTrailDistance = 999f,
                        lastTrailX = tx,
                        lastTrailY = ty,
                    )
                    d.mass -= trailMass
                    d.lastTrailX = d.x
                    d.lastTrailY = d.y
                    d.nextTrailDistance = randRange(opts.trailDistanceMin, opts.trailDistanceMax)
                    spawnedTrails.add(trail)
                }
            }

            grid.checkAndMerge(d, opts.colliderSize)
        }

        // Compact destroyed drops in-place (zero list reallocations)
        var writeIdx = 0
        for (readIdx in 0 until drops.size) {
            val d = drops[readIdx]
            if (!d.destroyed) {
                drops[writeIdx++] = d
            }
        }
        while (drops.size > writeIdx) {
            drops.removeAt(drops.size - 1)
        }
        if (spawnedTrails.isNotEmpty()) {
            drops.addAll(spawnedTrails)
        }
    }
}

/**
 * Generates the SardineFish/raindrop-fx dome normal map sprite (unpremultiplied ARGB_8888 so
 * Android `Bitmap.createBitmap(pixels, ...)` and Skia `ColorAlphaType.UNPREMUL` premultiply once):
 * - R = horizontal normal (u * 0.5 + 0.5)
 * - G = vertical normal (v * 0.5 + 0.5)
 * - B = 1.0 (scaled per drop size via cached ColorMatrixColorFilter)
 * - A = smooth radial dome mask (0 near rim for soft anti-aliased meniscus)
 */
fun bakeRaindropFxNormalPixels(size: Int = 128): IntArray {
    val px = IntArray(size * size)
    val inv = 2f / (size - 1).coerceAtLeast(1)
    for (y in 0 until size) {
        val v = y * inv - 1f
        for (x in 0 until size) {
            val u = x * inv - 1f
            val r2 = u * u + v * v
            if (r2 >= 1f) {
                px[y * size + x] = 0
                continue
            }
            val t = ((1f - r2) / 0.44f).coerceIn(0f, 1f)
            val a = t * t * (3f - 2f * t)
            val r = ((u * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            val g = ((v * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            val ai = (a * 255f).roundToInt().coerceIn(0, 255)
            px[y * size + x] = (ai shl 24) or (r shl 16) or (g shl 8) or 255
        }
    }
    return px
}

/**
 * Port of SardineFish/raindrop-fx compose.glsl + bg-mist.glsl for AGSL (Android API 33+) & SkSL (Desktop).
 * Samples the live background shader (`u_bg`), dynamic raindrop normals (`u_raindropTex`),
 * persistent micro-droplets (`u_dropletTex`), and wiped condensation mist (`u_mistTex`).
 */
const val RAINDROP_FX_COMPOSE_AGSL_SHADER: String = """
    uniform shader u_bg;
    uniform shader u_raindropTex;
    uniform shader u_dropletTex;
    uniform shader u_mistTex;
    uniform float2 u_res;
    uniform float2 u_simScale;
    uniform float2 u_mistScale;
    uniform float u_alpha;
    uniform float u_refractBase;
    uniform float u_refractScale;
    uniform float u_mistAlpha;
    uniform float u_flash;
    uniform float3 u_pri;
    uniform float3 u_hi;

    half4 main(float2 fc) {
        float2 uv = fc / max(u_res, float2(1.0));
        float2 simFc = fc * u_simScale;
        float2 mistFc = fc * u_mistScale;

        half4 rd = u_raindropTex.eval(simFc);
        half4 dr = u_dropletTex.eval(simFc);
        float mist = float(u_mistTex.eval(mistFc).a);

        float rdA = float(rd.a);
        float drA = float(dr.a);
        float compA = clamp(rdA + drA * (1.0 - rdA), 0.0, 1.0);
        float mask = smoothstep(0.56, 0.88, compA);

        // Unpremultiply normal channels (R=nx, G=ny, B=sizeScale)
        float3 rdN = rdA > 0.008 ? float3(rd.rgb) / rdA : float3(0.5, 0.5, 0.0);
        float3 drN = drA > 0.008 ? float3(dr.rgb) / drA : float3(0.5, 0.5, 0.14);
        float rdMix = rdA > 0.01 ? clamp(rdA / max(compA, 0.001), 0.0, 1.0) : 0.0;
        float3 compN = mix(drN, rdN, rdMix);

        // Background mist veil (wiped clean along falling raindrop trails via DstOut pass!)
        float mistStrength = clamp(mist * u_mistAlpha, 0.0, 0.42);
        float3 mistBase = float3(u_bg.eval(fc).rgb);
        float3 mistTint = mix(mistBase, mix(u_pri, float3(0.84, 0.90, 0.98), 0.65), 0.34);
        mistTint += u_hi * (0.20 * u_flash * mistStrength);

        if (mask < 0.004) {
            float mOutA = mistStrength * u_alpha;
            return half4(half3(mistTint * mOutA), half(mOutA));
        }

        // Authentic raindrop-fx normal refraction with slight chromatic lens dispersion
        float2 n2 = (compN.xy - 0.5) * 2.0;
        float refractAmt = u_refractBase + compN.b * u_refractScale;
        float2 offset = n2 * refractAmt * 0.42;
        float2 refrUvR = clamp(uv - offset * 1.06, float2(0.002), float2(0.998));
        float2 refrUvG = clamp(uv - offset, float2(0.002), float2(0.998));
        float2 refrUvB = clamp(uv - offset * 0.94, float2(0.002), float2(0.998));
        float3 refracted = float3(
            float(u_bg.eval(refrUvR * u_res).r),
            float(u_bg.eval(refrUvG * u_res).g),
            float(u_bg.eval(refrUvB * u_res).b)
        );

        // 3D dome normal for Lambertian diffuse, rim Fresnel, caustic crescent & Blinn-Phong glint
        float nz = sqrt(max(0.04, 1.0 - min(0.96, dot(n2, n2))));
        float3 N = normalize(float3(n2.x, n2.y, nz));
        float3 L = normalize(float3(-0.36, -0.58, 0.74));
        float3 V = float3(0.0, 0.0, 1.0);
        float3 H = normalize(L + V);

        float diff = clamp(dot(N, L) * 0.62 + 0.38, 0.0, 1.0);
        float spec = pow(max(dot(N, H), 0.0), 34.0);
        float rim = pow(clamp(1.0 - nz, 0.0, 1.0), 2.3);
        float caustic = clamp(n2.y * 0.75 + 0.25, 0.0, 1.0) * smoothstep(0.18, 0.78, length(n2));
        float shadow = smoothstep(-0.15, 0.85, n2.y) * (1.0 - rim * 0.45);

        float3 lit = refracted * (0.86 + 0.30 * diff + 0.20 * caustic);
        lit *= (1.0 - 0.16 * (1.0 - shadow));
        float3 highlightCol = mix(u_hi, float3(1.0), 0.72);
        lit += highlightCol * (0.58 * spec + 0.28 * rim + 0.34 * caustic * (0.35 + 0.65 * u_flash));
        lit += mix(u_pri, float3(0.86, 0.94, 1.0), 0.68) * (0.28 * u_flash * (0.35 + 0.65 * rim));

        // Subtle meniscus outline contrast so droplets read crisply on dark album covers
        float meniscus = smoothstep(0.56, 0.74, compA) * (1.0 - smoothstep(0.74, 0.90, compA));
        lit = mix(lit, lit * 0.62 + highlightCol * 0.08, meniscus * 0.48);

        float dropA = mask * (0.78 + 0.22 * compN.b);
        float outA = clamp(dropA + mistStrength * (1.0 - mask), 0.0, 1.0) * u_alpha;
        float3 outRgb = mix(mistTint * mistStrength, lit, mask) * u_alpha;
        return half4(half3(outRgb), half(outA));
    }
"""
