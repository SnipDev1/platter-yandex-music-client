package com.platter.music.playback

import com.platter.music.platform.VinylAudioOutput
import com.platter.music.ui.player.TonearmGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes analog needle drop/lift clicks, optional background vinyl crackle, and
 * hybrid real-song vinyl scrubbing using [ScrubAudioBuffer] and a platform [VinylAudioOutput].
 */
class VinylSoundEngine(
    private val audioOutput: VinylAudioOutput,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 44_100
    private val dropSamples: ShortArray by lazy { buildNeedleDropPcm() }
    private val liftSamples: ShortArray by lazy { buildNeedleLiftPcm() }
    private val crackleLoopSamples: ShortArray by lazy { buildCrackleLoopPcm() }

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
        scope.launch { audioOutput.playOneShot(dropSamples, sampleRate, gain = 0.78f) }
    }

    fun playNeedleLift() {
        scope.launch { audioOutput.playOneShot(liftSamples, sampleRate, gain = 0.70f) }
    }

    @Synchronized
    fun startScrubAudio(buffer: ScrubAudioBuffer, initialPosMs: Long) {
        activeBuffer = buffer
        targetScrubPosMs = initialPosMs
        targetScrubVelDegPerSec = 0f
        if (activeScrubToken?.get() == true && scrubJob?.isActive == true) return
        val token = AtomicBoolean(true)
        activeScrubToken = token
        scrubJob = scope.launch { runScrubSynthLoop(initialPosMs.toDouble(), token) }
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

        runCatching {
            while (runToken.get()) {
                val targetVel = targetScrubVelDegPerSec
                val targetPos = targetScrubPosMs.toDouble()
                val buffer = activeBuffer

                if (abs(targetPos - cursorMs) > 220.0) {
                    cursorMs = targetPos
                }

                for (i in 0 until chunkSize) {
                    smoothedVel += (targetVel - smoothedVel) * 0.015f
                    val absVel = abs(smoothedVel)
                    absVels[i] = absVel
                    if (absVel >= 16f) {
                        val rate = (smoothedVel / TonearmGeometry.RPM_33_DEG_PER_SEC).coerceIn(-3.5f, 3.5f)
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
                        (sampledPcm[i] * songGain + grooveTexture).toInt()
                    } else {
                        (filteredNoise * 0.12 * speedNorm * Short.MAX_VALUE).toInt()
                    }

                    buf[i] = mixedSample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                stream.writePcm16(buf, chunkSize)
            }

            for (i in 0 until chunkSize) {
                val fade = 1f - (i.toFloat() / chunkSize)
                buf[i] = (buf[i] * fade).toInt().toShort()
            }
            stream.writePcm16(buf, chunkSize)
        }
        runCatching { stream.close() }
    }

    @Synchronized
    fun setCrackleActive(active: Boolean) {
        if (active == crackleActive) return
        crackleActive = active
        if (active) {
            audioOutput.startCrackleLoop(crackleLoopSamples, sampleRate, volume = 0.18f)
        } else {
            audioOutput.stopCrackleLoop()
        }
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
