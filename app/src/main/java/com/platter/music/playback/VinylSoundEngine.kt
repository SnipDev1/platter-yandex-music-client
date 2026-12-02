package com.platter.music.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.platter.music.ui.player.TonearmGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes analog needle drop/lift clicks, optional background vinyl crackle, and
 * hybrid real-song vinyl scrubbing using [ScrubAudioBuffer] (true forward/reverse PCM scratch
 * inside the buffered window + subtle groove friction outside the window while ExoPlayer previews).
 */
class VinylSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 44_100
    private val dropSamples: ShortArray = buildNeedleDropPcm()
    private val liftSamples: ShortArray = buildNeedleLiftPcm()
    private val crackleLoopSamples: ShortArray = buildCrackleLoopPcm()

    @Volatile
    private var crackleTrack: AudioTrack? = null

    @Volatile
    private var scrubActive = false

    @Volatile
    private var targetScrubVelDegPerSec = 0f

    @Volatile
    private var targetScrubPosMs = 0L

    @Volatile
    private var activeBuffer: ScrubAudioBuffer? = null

    private var scrubJob: Job? = null

    fun playNeedleDrop() {
        scope.launch { playOneShot(dropSamples, gain = 0.78f) }
    }

    fun playNeedleLift() {
        scope.launch { playOneShot(liftSamples, gain = 0.70f) }
    }

    @Synchronized
    fun startScrubAudio(buffer: ScrubAudioBuffer, initialPosMs: Long) {
        activeBuffer = buffer
        targetScrubPosMs = initialPosMs
        targetScrubVelDegPerSec = 0f
        if (scrubActive && scrubJob?.isActive == true) return
        scrubActive = true
        scrubJob = scope.launch { runScrubSynthLoop(initialPosMs.toDouble()) }
    }

    fun updateScrubState(positionMs: Long, degPerSec: Float) {
        targetScrubPosMs = positionMs
        targetScrubVelDegPerSec = degPerSec
    }

    @Synchronized
    fun stopScrubAudio() {
        scrubActive = false
        targetScrubVelDegPerSec = 0f
    }

    private fun runScrubSynthLoop(initialPosMs: Double) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(1024)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        val chunkSize = 256
        val buf = ShortArray(chunkSize)
        val rng = Random(404)
        var smoothedVel = 0f
        var cursorMs = initialPosMs
        var filteredNoise = 0.0
        val msPerOutputSample = 1000.0 / sampleRate.toDouble()

        runCatching {
            track.play()
            while (scrubActive) {
                val targetVel = targetScrubVelDegPerSec
                val targetPos = targetScrubPosMs.toDouble()
                val buffer = activeBuffer

                // If UI timeline jumped far from cursor (e.g. fast coast or catch-up), snap softly.
                if (abs(targetPos - cursorMs) > 220.0) {
                    cursorMs = targetPos
                }

                for (i in 0 until chunkSize) {
                    smoothedVel += (targetVel - smoothedVel) * 0.015f
                    val absVel = abs(smoothedVel)
                    if (absVel < 16f) {
                        buf[i] = 0
                        continue
                    }

                    // Convert platter angular velocity to audio playback rate (real vinyl speed ratio).
                    // Because TonearmGeometry scrubs 360° = 20_000 ms (55.56 ms/deg), scale cleanly so
                    // moderate finger spins play audible recognizable song pitch (0.4x..3.2x).
                    val rate = (smoothedVel / TonearmGeometry.RPM_33_DEG_PER_SEC).coerceIn(-3.5f, 3.5f)
                    cursorMs += msPerOutputSample * rate

                    val white = rng.nextDouble() * 2.0 - 1.0
                    filteredNoise = 0.80 * filteredNoise + 0.20 * white
                    val speedNorm = (absVel / 420f).coerceIn(0f, 1.2f)

                    val songSample = buffer?.sampleAtTimelineMs(cursorMs)
                    val mixedSample = if (songSample != null) {
                        // Real track PCM forward/backward + subtle stylus groove warmth (8%)
                        val songGain = (0.35 + speedNorm * 0.65).coerceAtMost(0.95)
                        val grooveTexture = filteredNoise * 0.06 * Short.MAX_VALUE * speedNorm
                        (songSample * songGain + grooveTexture).toInt()
                    } else {
                        // Outside buffered window: very subtle groove texture while ExoPlayer jumps & previews
                        (filteredNoise * 0.12 * speedNorm * Short.MAX_VALUE).toInt()
                    }

                    buf[i] = mixedSample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                track.write(buf, 0, chunkSize)
            }

            // Fade-out tail to avoid click on stop
            for (i in 0 until chunkSize) {
                val fade = 1f - (i.toFloat() / chunkSize)
                buf[i] = (buf[i] * fade).toInt().toShort()
            }
            track.write(buf, 0, chunkSize)
            track.stop()
        }
        runCatching { track.release() }
    }

    @Synchronized
    fun setCrackleActive(active: Boolean) {
        if (active) {
            if (crackleTrack != null) return
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(crackleLoopSamples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(crackleLoopSamples, 0, crackleLoopSamples.size)
                track.setLoopPoints(0, crackleLoopSamples.size, -1)
                track.setVolume(0.18f)
                track.play()
                crackleTrack = track
            }
        } else {
            crackleTrack?.let { track ->
                runCatching {
                    track.stop()
                    track.release()
                }
            }
            crackleTrack = null
        }
    }

    private fun playOneShot(samples: ShortArray, gain: Float) {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.setVolume(gain)
            track.play()
            Thread.sleep((samples.size * 1000L / sampleRate) + 40L)
            track.stop()
            track.release()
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
