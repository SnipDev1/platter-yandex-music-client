package com.platter.music.playback

import com.platter.music.platform.VinylAudioOutput
import com.platter.music.ui.player.TonearmGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Synthesizes analog needle drop/lift clicks, optional background vinyl crackle,
 * holiday blizzard transition audio, and
 * hybrid real-song vinyl scrubbing using [ScrubAudioBuffer] and a platform [VinylAudioOutput].
 */
class VinylSoundEngine(
    private val audioOutput: VinylAudioOutput,
    private val volumeProvider: () -> Float = { 1.0f },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 44_100
    private val dropSamples: ShortArray by lazy { buildNeedleDropPcm() }
    private val liftSamples: ShortArray by lazy { buildNeedleLiftPcm() }
    private val crackleLoopSamples: ShortArray by lazy { buildCrackleLoopPcm() }
    private val blizzardSamples: ShortArray by lazy { buildBlizzardTransitionPcm(sampleRate) }
    private val crackleLock = Any()

    @Volatile
    private var desiredCrackleActive = false

    @Volatile
    private var crackleActive = false

    @Volatile
    private var activeScrubToken: AtomicBoolean? = null

    @Volatile
    private var targetScrubVelDegPerSec = 0f

    @Volatile
    private var targetScrubPosMs = 0L

    @Volatile
    private var activeBuffer: ScrubAudioBuffer? = null

    private var scrubJob: Job? = null

    fun playNeedleDrop() {
        val gain = (0.78f * volumeProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (gain <= 0.005f) return
        scope.launch { audioOutput.playOneShot(dropSamples, sampleRate, gain = gain) }
    }

    fun playNeedleLift() {
        val gain = (0.70f * volumeProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (gain <= 0.005f) return
        scope.launch { audioOutput.playOneShot(liftSamples, sampleRate, gain = gain) }
    }

    fun playBlizzardTransition() {
        val gain = (0.85f * volumeProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (gain <= 0.005f) return
        scope.launch { audioOutput.playOneShot(blizzardSamples, sampleRate, gain = gain) }
    }

    @Synchronized
    fun startScrubAudio(buffer: ScrubAudioBuffer, initialPosMs: Long) {
        activeBuffer = buffer
        targetScrubPosMs = initialPosMs
        targetScrubVelDegPerSec = 0f
        if (activeScrubToken?.get() == true && scrubJob?.isActive == true) return
        val prevJob = scrubJob
        val token = AtomicBoolean(true)
        activeScrubToken = token
        scrubJob = scope.launch {
            prevJob?.cancelAndJoin()
            if (!token.get()) return@launch
            runScrubSynthLoop(initialPosMs.toDouble(), token)
        }
    }

    fun updateScrubState(positionMs: Long, degPerSec: Float) {
        targetScrubPosMs = positionMs
        targetScrubVelDegPerSec = degPerSec
    }

    @Synchronized
    fun stopScrubAudio() {
        activeScrubToken?.set(false)
        activeScrubToken = null
        targetScrubVelDegPerSec = 0f
    }

    private fun runScrubSynthLoop(initialPosMs: Double, runToken: AtomicBoolean) {
        val stream = audioOutput.openScrubStream(sampleRate) ?: return
        val chunkSize = 256
        val buf = ShortArray(chunkSize)
        val positionsMs = DoubleArray(chunkSize)
        val absVels = FloatArray(chunkSize)
        val sampledPcm = ShortArray(chunkSize)
        val hasSample = BooleanArray(chunkSize)
        val rng = Random(404)
        var smoothedVel = 0f
        var cursorMs = initialPosMs
        var filteredNoise = 0.0
        val msPerOutputSample = 1000.0 / sampleRate.toDouble()
        val scrubRateScale = TonearmGeometry.MS_PER_FULL_ROTATION.toFloat() / 360_000f

        runCatching {
            while (runToken.get()) {
                val targetVel = targetScrubVelDegPerSec
                val targetPos = targetScrubPosMs.toDouble()
                val buffer = activeBuffer
                val vol = volumeProvider().coerceIn(0f, 1f)

                if (abs(targetPos - cursorMs) > 220.0) {
                    cursorMs = targetPos
                }

                for (i in 0 until chunkSize) {
                    smoothedVel += (targetVel - smoothedVel) * 0.015f
                    val absVel = abs(smoothedVel)
                    absVels[i] = absVel
                    if (absVel >= 16f) {
                        val rate = (smoothedVel * scrubRateScale).coerceIn(-12f, 12f)
                        cursorMs += msPerOutputSample * rate
                    }
                    positionsMs[i] = cursorMs
                }

                if (buffer != null) {
                    buffer.sampleBatchAtTimelineMs(positionsMs, sampledPcm, hasSample, chunkSize)
                } else {
                    hasSample.fill(false)
                }

                for (i in 0 until chunkSize) {
                    val absVel = absVels[i]
                    if (absVel < 16f) {
                        buf[i] = 0
                        continue
                    }

                    val white = rng.nextDouble() * 2.0 - 1.0
                    filteredNoise = 0.80 * filteredNoise + 0.20 * white
                    val speedNorm = (absVel / 420f).coerceIn(0f, 1.2f)

                    val mixedSample = if (hasSample[i]) {
                        val songGain = (0.35 + speedNorm * 0.65).coerceAtMost(0.95)
                        val grooveTexture = filteredNoise * 0.06 * Short.MAX_VALUE * speedNorm
                        (sampledPcm[i] * songGain + grooveTexture) * vol
                    } else {
                        (filteredNoise * 0.12 * speedNorm * Short.MAX_VALUE) * vol
                    }

                    buf[i] = mixedSample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                stream.writePcm16(buf, chunkSize)
            }

            // Smooth short ramp-down from last sample toward 0 without repeating the prior chunk
            val lastSample = buf[chunkSize - 1].toFloat()
            val fadeSamples = 64
            for (i in 0 until fadeSamples) {
                val fade = 1f - (i + 1).toFloat() / fadeSamples.toFloat()
                buf[i] = (lastSample * fade).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            stream.writePcm16(buf, fadeSamples)
        }
        runCatching { stream.close() }
    }

    fun setCrackleActive(active: Boolean) {
        desiredCrackleActive = active
        scope.launch {
            synchronized(crackleLock) {
                val target = desiredCrackleActive
                if (target == crackleActive) return@synchronized
                runCatching {
                    if (target) {
                        val vol = (0.18f * volumeProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                        audioOutput.startCrackleLoop(crackleLoopSamples, sampleRate, volume = vol)
                    } else {
                        audioOutput.stopCrackleLoop()
                    }
                    crackleActive = target
                }
            }
        }
    }

    fun updateVolume(volume: Float) {
        val crackleVol = (0.18f * volume.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        runCatching { audioOutput.updateCrackleVolume(crackleVol) }
    }

    private fun buildNeedleDropPcm(): ShortArray {
        val count = (sampleRate * 0.12f).toInt()
        val out = ShortArray(count)
        val rng = Random(42)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val thump = sin(2.0 * kotlin.math.PI * 68.0 * t) * exp(-t * 36.0)
            val touch = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 140.0) * 0.45
            val sample = ((thump + touch) * 0.55 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }

    private fun buildNeedleLiftPcm(): ShortArray {
        val count = (sampleRate * 0.08f).toInt()
        val out = ShortArray(count)
        val rng = Random(99)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val click = sin(2.0 * kotlin.math.PI * 115.0 * t) * exp(-t * 65.0) * 0.5
            val brush = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 95.0) * 0.25
            val sample = ((click + brush) * 0.5 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }

    private fun buildCrackleLoopPcm(): ShortArray {
        val count = sampleRate * 4
        val out = ShortArray(count)
        val rng = Random(777)
        var pink = 0.0
        var dustEnv = 0.0
        for (i in 0 until count) {
            val white = rng.nextDouble() * 2.0 - 1.0
            pink = 0.96 * pink + 0.04 * white
            if (rng.nextDouble() < 0.00075) {
                dustEnv = 0.45 + rng.nextDouble() * 0.45
            }
            dustEnv *= 0.92
            val pop = if (dustEnv > 0.01) dustEnv * (rng.nextDouble() * 2.0 - 1.0) else 0.0
            val mixed = (pink * 0.14 + pop * 0.35) * Short.MAX_VALUE * 0.28
            out[i] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

/**
 * Synthesizes a ~2.45 s winter blizzard soundscape: initial icy burst, howling resonant wind gust,
 * and ascending crystal celesta chimes as the storm opens into the Year-in-Review.
 */
internal fun buildBlizzardTransitionPcm(sr: Int = 44_100): ShortArray {
    val totalSec = 4.20
    val count = (sr * totalSec).toInt()
    val out = ShortArray(count)
    val rng = Random(2026)

    // State-variable filter state for howling wind
    var low = 0.0
    var band = 0.0
    var airHp = 0.0
    var prevWhite = 0.0
    var subPhase = 0.0

    val chimeFreqs = doubleArrayOf(1046.50, 1567.98, 1975.53, 2349.32, 2637.02)
    val chimeStarts = doubleArrayOf(2.22, 2.40, 2.58, 2.76, 2.94)

    for (i in 0 until count) {
        val t = i.toDouble() / sr
        val white = rng.nextDouble() * 2.0 - 1.0

        // 0.00-0.55s: Crisp icy crystal burst + deep sub-swell
        val iceEnv = exp(-t * 8.5)
        val iceBurst = (sin(2.0 * kotlin.math.PI * 2093.0 * t) * 0.42 +
            sin(2.0 * kotlin.math.PI * 2637.0 * t) * 0.34 +
            sin(2.0 * kotlin.math.PI * 3136.0 * t) * 0.24) * iceEnv * 0.26

        val subFreq = 72.0 + 58.0 * (t / 0.65).coerceIn(0.0, 1.0)
        subPhase += 2.0 * kotlin.math.PI * subFreq / sr
        val subEnv = (t / 0.10).coerceIn(0.0, 1.0) * exp(-((t - 0.18).coerceAtLeast(0.0)) * 2.4)
        val subSwell = sin(subPhase) * subEnv * 0.30

        // 0.06-3.55s: Long sweeping howling blizzard wind
        val windNorm = ((t - 0.06) / 3.45).coerceIn(0.0, 1.0)
        val windEnv = when {
            t < 0.06 -> 0.0
            t < 1.65 -> ((t - 0.06) / 1.59)
            t < 3.55 -> exp(-(t - 1.65) * 1.35)
            else -> 0.0
        }
        val sweep = sin(windNorm * kotlin.math.PI)
        val lfo = 1.0 + 0.18 * sin(2.0 * kotlin.math.PI * 1.6 * t) + 0.08 * sin(2.0 * kotlin.math.PI * 4.3 * t)
        val cutoffHz = (240.0 + sweep * 1240.0) * lfo
        val f = (2.0 * sin(kotlin.math.PI * cutoffHz.coerceIn(120.0, 3200.0) / sr)).coerceIn(0.01, 0.45)
        val q = 0.22 // resonant wind howl
        val high = white - low - q * band
        band += f * high
        low += f * band

        val hpRaw = white - prevWhite
        prevWhite = white
        airHp = 0.86 * airHp + 0.14 * hpRaw
        val windSample = (band * 0.55 + low * 0.28 + airHp * 0.30) * windEnv

        // 2.22-4.20s: Shimmering ascending crystal celesta / bell chimes
        var chimes = 0.0
        for (c in chimeFreqs.indices) {
            val dt = t - chimeStarts[c]
            if (dt >= 0.0) {
                val freq = chimeFreqs[c]
                val attack = (dt / 0.008).coerceIn(0.0, 1.0)
                val decay = exp(-dt * (2.1 + c * 0.20))
                val tone = sin(2.0 * kotlin.math.PI * freq * dt) * 0.78 +
                    sin(2.0 * kotlin.math.PI * (freq * 2.0) * dt) * 0.22
                chimes += tone * attack * decay * 0.20
            }
        }

        val fadeIn = (t / 0.015).coerceIn(0.0, 1.0)
        val fadeOut = ((totalSec - t) / 0.120).coerceIn(0.0, 1.0)
        val mixed = tanh((iceBurst + subSwell + windSample + chimes) * 1.15) * 0.88 * fadeIn * fadeOut
        out[i] = (mixed * Short.MAX_VALUE).toInt()
            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            .toShort()
    }
    return out
}
