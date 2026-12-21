package com.platter.music.playback

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
data class AudioRhythmSnapshot(
    val energy: Float = 0f,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val highEnergy: Float = 0f,
    val bassPulse: Float = 0f,
    val midPulse: Float = 0f,
    val highPulse: Float = 0f,
    val estimatedBpm: Float = 0f,
    val bpmConfidence: Float = 0f,
    val dynamism: Float = 0f,
    val spectrum: FloatArray = EMPTY_SPECTRUM,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioRhythmSnapshot) return false
        return energy == other.energy &&
            bassEnergy == other.bassEnergy &&
            midEnergy == other.midEnergy &&
            highEnergy == other.highEnergy &&
            bassPulse == other.bassPulse &&
            midPulse == other.midPulse &&
            highPulse == other.highPulse &&
            estimatedBpm == other.estimatedBpm &&
            bpmConfidence == other.bpmConfidence &&
            dynamism == other.dynamism &&
            spectrum.contentEquals(other.spectrum)
    }

    override fun hashCode(): Int {
        var result = energy.hashCode()
        result = 31 * result + bassEnergy.hashCode()
        result = 31 * result + midEnergy.hashCode()
        result = 31 * result + highEnergy.hashCode()
        result = 31 * result + bassPulse.hashCode()
        result = 31 * result + midPulse.hashCode()
        result = 31 * result + highPulse.hashCode()
        result = 31 * result + estimatedBpm.hashCode()
        result = 31 * result + bpmConfidence.hashCode()
        result = 31 * result + dynamism.hashCode()
        result = 31 * result + spectrum.contentHashCode()
        return result
    }

    companion object {
        const val SPECTRUM_BAND_COUNT = 24
        val EMPTY_SPECTRUM = FloatArray(SPECTRUM_BAND_COUNT)
        val ZERO = AudioRhythmSnapshot()
    }
}

/**
 * Zero-allocation 3-band crossover, spectral-flux onset detector, and ~50 Hz autocorrelation
 * tempo (60..180 BPM) analyzer shared by Android and Desktop playback pipelines.
 */
class AudioRhythmAnalyzer {
    private var sampleRate: Int = 44_100
    private var alphaLow: Float = computeAlpha(165.0, 44_100)
    private var alphaLowMid: Float = computeAlpha(2400.0, 44_100)

    private var lowLp: Float = 0f
    private var lowMidLp: Float = 0f

    private var hopSamples: Int = 44_100 / ONSET_HZ
    private var stepCount: Int = 0
    private var stepBassSq: Double = 0.0
    private var stepMidSq: Double = 0.0
    private var stepHighSq: Double = 0.0

    private var bassEnergy: Float = 0f
    private var midEnergy: Float = 0f
    private var highEnergy: Float = 0f

    private var prevLogBass: Float = 0f
    private var prevLogMid: Float = 0f
    private var prevLogHigh: Float = 0f
    private var avgBassFlux: Float = 0.02f
    private var avgMidFlux: Float = 0.02f
    private var avgHighFlux: Float = 0.02f

    private var bassPulse: Float = 0f
    private var midPulse: Float = 0f
    private var highPulse: Float = 0f

    private val onsetBuf = FloatArray(ONSET_BUF_SIZE)
    private val orderedOnsets = FloatArray(ONSET_BUF_SIZE)
    private val lagScores = FloatArray(LAG_MAX + 1)
    private var onsetWriteIdx: Int = 0
    private var totalOnsetFrames: Int = 0
    private var framesSinceTempoEval: Int = 0

    private var estimatedBpm: Float = 0f
    private var bpmConfidence: Float = 0f
    private var onsetDensity: Float = 0f

    private val fftRing = FloatArray(FFT_SIZE)
    private var fftWriteIdx: Int = 0
    private val fftRe = FloatArray(FFT_SIZE)
    private val fftIm = FloatArray(FFT_SIZE)
    private val bandLevels = FloatArray(SPECTRUM_BAND_COUNT)
    private val spectrumPool = Array(8) { FloatArray(SPECTRUM_BAND_COUNT) }
    private var spectrumPoolIdx: Int = 0
    private val bandStartBins = IntArray(SPECTRUM_BAND_COUNT)
    private val bandEndBins = IntArray(SPECTRUM_BAND_COUNT)
    private var hopDirty: Boolean = true
    private var lastSnapshot: AudioRhythmSnapshot = AudioRhythmSnapshot.ZERO
    private var lastSnapshotIncludeSpectrum: Boolean? = null

    init {
        rebuildSpectrumBins(sampleRate)
    }

    fun reset(sampleRate: Int = this.sampleRate) {
        configureSampleRate(sampleRate)
        lowLp = 0f
        lowMidLp = 0f
        stepCount = 0
        stepBassSq = 0.0
        stepMidSq = 0.0
        stepHighSq = 0.0
        bassEnergy = 0f
        midEnergy = 0f
        highEnergy = 0f
        prevLogBass = 0f
        prevLogMid = 0f
        prevLogHigh = 0f
        avgBassFlux = 0.02f
        avgMidFlux = 0.02f
        avgHighFlux = 0.02f
        bassPulse = 0f
        midPulse = 0f
        highPulse = 0f
        onsetBuf.fill(0f)
        orderedOnsets.fill(0f)
        lagScores.fill(0f)
        onsetWriteIdx = 0
        totalOnsetFrames = 0
        framesSinceTempoEval = 0
        estimatedBpm = 0f
        bpmConfidence = 0f
        onsetDensity = 0f
        fftRing.fill(0f)
        fftWriteIdx = 0
        bandLevels.fill(0f)
        hopDirty = true
        lastSnapshot = AudioRhythmSnapshot.ZERO
        lastSnapshotIncludeSpectrum = null
    }

    fun analyzePcm16(
        mono: ShortArray,
        count: Int,
        sampleRate: Int,
        fullSpectrumAndTempo: Boolean = true,
    ): AudioRhythmSnapshot {
        val n = count.coerceIn(0, mono.size)
        if (n == 0) return currentSnapshot(includeSpectrum = fullSpectrumAndTempo)
        configureSampleRate(sampleRate)
        val aLow = alphaLow
        val aLowMid = alphaLowMid
        var lp = lowLp
        var lmp = lowMidLp
        for (i in 0 until n) {
            val x = mono[i].toFloat() * INV_32768
            if (fullSpectrumAndTempo) {
                fftRing[fftWriteIdx] = x
                fftWriteIdx = (fftWriteIdx + 1) and FFT_MASK
            }
            lp += aLow * (x - lp)
            lmp += aLowMid * (x - lmp)
            val mid = lmp - lp
            val high = x - lmp
            stepBassSq += (lp * lp).toDouble()
            stepMidSq += (mid * mid).toDouble()
            stepHighSq += (high * high).toDouble()
            stepCount++
            if (stepCount >= hopSamples) {
                commitHop(fullSpectrumAndTempo = fullSpectrumAndTempo)
            }
        }
        lowLp = lp
        lowMidLp = lmp
        return currentSnapshot(includeSpectrum = fullSpectrumAndTempo)
    }

    fun analyzeMono(mono: FloatArray, count: Int, sampleRate: Int): AudioRhythmSnapshot {
        val n = count.coerceIn(0, mono.size)
        if (n == 0) return currentSnapshot(includeSpectrum = true)
        configureSampleRate(sampleRate)
        val aLow = alphaLow
        val aLowMid = alphaLowMid
        var lp = lowLp
        var lmp = lowMidLp
        for (i in 0 until n) {
            val x = mono[i].coerceIn(-1f, 1f)
            fftRing[fftWriteIdx] = x
            fftWriteIdx = (fftWriteIdx + 1) and FFT_MASK
            lp += aLow * (x - lp)
            lmp += aLowMid * (x - lmp)
            val mid = lmp - lp
            val high = x - lmp
            stepBassSq += (lp * lp).toDouble()
            stepMidSq += (mid * mid).toDouble()
            stepHighSq += (high * high).toDouble()
            stepCount++
            if (stepCount >= hopSamples) {
                commitHop(fullSpectrumAndTempo = true)
            }
        }
        lowLp = lp
        lowMidLp = lmp
        return currentSnapshot(includeSpectrum = true)
    }

    fun currentSnapshot(includeSpectrum: Boolean = true): AudioRhythmSnapshot {
        if (!hopDirty && lastSnapshotIncludeSpectrum == includeSpectrum) {
            return lastSnapshot
        }
        val totalE = (bassEnergy * 0.50f + midEnergy * 0.35f + highEnergy * 0.15f).coerceIn(0f, 1f)
        val dyn = (totalE * 0.55f + onsetDensity * 0.45f).coerceIn(0f, 1f)
        val spectrumOut = if (includeSpectrum) {
            val slot = spectrumPool[spectrumPoolIdx]
            spectrumPoolIdx = (spectrumPoolIdx + 1) and 7
            bandLevels.copyInto(slot)
            slot
        } else {
            AudioRhythmSnapshot.EMPTY_SPECTRUM
        }
        val snap = AudioRhythmSnapshot(
            energy = totalE,
            bassEnergy = bassEnergy,
            midEnergy = midEnergy,
            highEnergy = highEnergy,
            bassPulse = bassPulse,
            midPulse = midPulse,
            highPulse = highPulse,
            estimatedBpm = estimatedBpm,
            bpmConfidence = bpmConfidence,
            dynamism = dyn,
            spectrum = spectrumOut,
        )
        hopDirty = false
        lastSnapshot = snap
        lastSnapshotIncludeSpectrum = includeSpectrum
        return snap
    }

    private fun configureSampleRate(srRaw: Int) {
        val sr = srRaw.coerceAtLeast(8_000)
        if (sr != sampleRate) {
            sampleRate = sr
            alphaLow = computeAlpha(165.0, sr)
            alphaLowMid = computeAlpha(2400.0, sr)
            hopSamples = (sr / ONSET_HZ).coerceAtLeast(1)
            rebuildSpectrumBins(sr)
        }
    }

    private fun rebuildSpectrumBins(sr: Int) {
        val minHz = 45.0
        val maxHz = min(14_000.0, sr * 0.48).coerceAtLeast(minHz * 2.0)
        val ratio = maxHz / minHz
        val hzPerBin = sr.toDouble() / FFT_SIZE.toDouble()
        for (b in 0 until SPECTRUM_BAND_COUNT) {
            val fLo = minHz * ratio.pow(b.toDouble() / SPECTRUM_BAND_COUNT.toDouble())
            val fHi = minHz * ratio.pow((b + 1).toDouble() / SPECTRUM_BAND_COUNT.toDouble())
            val startBin = (fLo / hzPerBin).roundToInt().coerceIn(1, HALF_FFT - 1)
            val endBin = max(startBin, (fHi / hzPerBin).roundToInt().coerceIn(1, HALF_FFT - 1))
            bandStartBins[b] = startBin
            bandEndBins[b] = endBin
        }
    }

    private fun commitHop(fullSpectrumAndTempo: Boolean = true) {
        val invN = 1.0 / stepCount.coerceAtLeast(1)
        val bRms = sqrt(stepBassSq * invN).toFloat()
        val mRms = sqrt(stepMidSq * invN).toFloat()
        val hRms = sqrt(stepHighSq * invN).toFloat()
        stepCount = 0
        stepBassSq = 0.0
        stepMidSq = 0.0
        stepHighSq = 0.0

        bassEnergy = smoothBand(bassEnergy, (bRms * 3.8f).coerceIn(0f, 1f), attackRate = 0.42f, releaseRate = 0.14f)
        midEnergy = smoothBand(midEnergy, (mRms * 4.2f).coerceIn(0f, 1f), attackRate = 0.45f, releaseRate = 0.16f)
        highEnergy = smoothBand(highEnergy, (hRms * 5.2f).coerceIn(0f, 1f), attackRate = 0.50f, releaseRate = 0.20f)

        val logB = ln(1f + 16f * bRms)
        val logM = ln(1f + 16f * mRms)
        val logH = ln(1f + 20f * hRms)
        val bFlux = max(0f, logB - prevLogBass)
        val mFlux = max(0f, logM - prevLogMid)
        val hFlux = max(0f, logH - prevLogHigh)
        prevLogBass = logB
        prevLogMid = logM
        prevLogHigh = logH

        val bassTrig = bFlux > max(0.045f, avgBassFlux * 1.55f) && bRms > 0.028f
        bassPulse = if (bassTrig) {
            ((bFlux / max(avgBassFlux * 2.1f, 0.12f))).coerceIn(0.65f, 1f)
        } else {
            bassPulse * BASS_DECAY
        }

        val midTrig = mFlux > max(0.040f, avgMidFlux * 1.50f) && mRms > 0.020f
        midPulse = if (midTrig) {
            ((mFlux / max(avgMidFlux * 2.0f, 0.10f))).coerceIn(0.55f, 1f)
        } else {
            midPulse * MID_DECAY
        }

        val highTrig = hFlux > max(0.036f, avgHighFlux * 1.48f) && hRms > 0.014f
        highPulse = if (highTrig) {
            ((hFlux / max(avgHighFlux * 1.9f, 0.09f))).coerceIn(0.50f, 1f)
        } else {
            highPulse * HIGH_DECAY
        }

        avgBassFlux += 0.06f * (bFlux - avgBassFlux)
        avgMidFlux += 0.06f * (mFlux - avgMidFlux)
        avgHighFlux += 0.07f * (hFlux - avgHighFlux)

        val rawOnset = bFlux * 0.52f + mFlux * 0.30f + hFlux * 0.18f
        onsetDensity = smoothBand(
            cur = onsetDensity,
            target = (rawOnset * 3.8f).coerceIn(0f, 1f),
            attackRate = 0.28f,
            releaseRate = 0.018f,
        )

        val onsetVal = bFlux * 0.58f + mFlux * 0.28f + hFlux * 0.14f
        onsetBuf[onsetWriteIdx] = onsetVal
        onsetWriteIdx = (onsetWriteIdx + 1) % ONSET_BUF_SIZE
        totalOnsetFrames++
        framesSinceTempoEval++

        if (fullSpectrumAndTempo) {
            if (totalOnsetFrames >= MIN_TEMPO_FRAMES && framesSinceTempoEval >= TEMPO_EVAL_HOP) {
                framesSinceTempoEval = 0
                evaluateTempo()
            }
            // Run 512-pt FFT every 2nd hop (~25 Hz); UI smooths continuously via smoothExp.
            if ((totalOnsetFrames and 1) == 0) {
                computeSpectrumBands()
            }
        } else {
            framesSinceTempoEval = 0
        }
        hopDirty = true
    }

    private fun computeSpectrumBands() {
        for (i in 0 until FFT_SIZE) {
            val sample = fftRing[(fftWriteIdx + i) and FFT_MASK] * HANN_WINDOW[i]
            fftRe[BIT_REV[i]] = sample
            fftIm[i] = 0f
        }
        var size = 2
        while (size <= FFT_SIZE) {
            val half = size ushr 1
            val step = FFT_SIZE / size
            var i = 0
            while (i < FFT_SIZE) {
                for (j in 0 until half) {
                    val twIdx = j * step
                    val cosT = TWIDDLE_COS[twIdx]
                    val sinT = TWIDDLE_SIN[twIdx]
                    val evenIdx = i + j
                    val oddIdx = evenIdx + half
                    val oRe = fftRe[oddIdx]
                    val oIm = fftIm[oddIdx]
                    val tRe = oRe * cosT - oIm * sinT
                    val tIm = oRe * sinT + oIm * cosT
                    val eRe = fftRe[evenIdx]
                    val eIm = fftIm[evenIdx]
                    fftRe[evenIdx] = eRe + tRe
                    fftIm[evenIdx] = eIm + tIm
                    fftRe[oddIdx] = eRe - tRe
                    fftIm[oddIdx] = eIm - tIm
                }
                i += size
            }
            size = size shl 1
        }

        val scale = 4f / FFT_SIZE.toFloat()
        for (b in 0 until SPECTRUM_BAND_COUNT) {
            val bStart = bandStartBins[b]
            val bEnd = bandEndBins[b]
            var sumSq = 0f
            var cnt = 0
            for (bin in bStart..bEnd) {
                val re = fftRe[bin] * scale
                val im = fftIm[bin] * scale
                sumSq += re * re + im * im
                cnt++
            }
            val rmsMag = if (cnt > 0) sqrt(sumSq / cnt.toFloat()) else 0f
            val tilt = 1f + b * 0.085f
            val target = (ln(1f + rmsMag * tilt * 14f) / 2.65f).coerceIn(0f, 1f)
            bandLevels[b] = smoothBand(
                cur = bandLevels[b],
                target = target,
                attackRate = 0.54f,
                releaseRate = 0.17f,
            )
        }
    }

    private fun evaluateTempo() {
        val len = minOf(totalOnsetFrames, ONSET_BUF_SIZE)
        val start = (onsetWriteIdx - len + ONSET_BUF_SIZE) % ONSET_BUF_SIZE
        var mean = 0f
        for (i in 0 until len) {
            val v = onsetBuf[(start + i) % ONSET_BUF_SIZE]
            orderedOnsets[i] = v
            mean += v
        }
        mean /= len.toFloat()

        var sumSq = 0f
        for (i in 0 until len) {
            val d = orderedOnsets[i] - mean
            orderedOnsets[i] = d
            sumSq += d * d
        }
        if (sumSq < 1e-4f || (bassEnergy + midEnergy) < 0.02f) {
            bpmConfidence = (bpmConfidence * 0.75f).coerceAtLeast(0f)
            return
        }

        lagScores.fill(0f)
        var bestLag = LAG_MIN
        var bestWeighted = -1f
        for (lag in LAG_MIN..LAG_MAX) {
            if (lag >= len - 8) break
            var dot = 0f
            val limit = len - lag
            for (t in 0 until limit) {
                dot += orderedOnsets[t] * orderedOnsets[t + lag]
            }
            // Scale by len/(len-lag) so longer lags aren't penalized by shorter overlap
            val normCorr = (dot / sumSq) * (len.toFloat() / limit.toFloat())
            lagScores[lag] = normCorr
            val prior = TEMPO_PRIOR[lag]
            val weighted = normCorr * (0.78f + 0.22f * prior)
            if (weighted > bestWeighted) {
                bestWeighted = weighted
                bestLag = lag
            }
        }

        // Prefer double-time octave when lag/2 (within valid range) nearly matches peak
        val halfLag = bestLag / 2
        if (halfLag >= LAG_MIN && lagScores[halfLag] >= lagScores[bestLag] * 0.85f) {
            bestLag = halfLag
        }

        val peakCorr = lagScores[bestLag]
        if (peakCorr <= 0.06f) {
            bpmConfidence = (bpmConfidence * 0.80f).coerceAtLeast(0f)
            return
        }

        // Parabolic peak interpolation for smooth sub-frame BPM resolution
        val refinedLag = if (bestLag in (LAG_MIN + 1) until LAG_MAX) {
            val yL = lagScores[bestLag - 1]
            val yC = lagScores[bestLag]
            val yR = lagScores[bestLag + 1]
            val denom = 2f * (yL - 2f * yC + yR)
            if (kotlin.math.abs(denom) > 1e-5f) {
                (bestLag + ((yL - yR) / denom).coerceIn(-0.5f, 0.5f))
            } else {
                bestLag.toFloat()
            }
        } else {
            bestLag.toFloat()
        }

        val detectedBpm = ((ONSET_HZ * 60f) / refinedLag).coerceIn(60f, 180f)
        val rawConf = ((peakCorr - 0.07f) / 0.38f).coerceIn(0f, 1f)
        bpmConfidence = bpmConfidence + 0.35f * (rawConf - bpmConfidence)
        if (bpmConfidence >= 0.16f) {
            estimatedBpm = if (estimatedBpm <= 0f) {
                detectedBpm
            } else {
                estimatedBpm + 0.32f * (detectedBpm - estimatedBpm)
            }
        }
    }

    private fun smoothBand(cur: Float, target: Float, attackRate: Float, releaseRate: Float): Float {
        val alpha = if (target > cur) attackRate else releaseRate
        return cur + alpha * (target - cur)
    }

    private companion object {
        const val INV_32768 = 1f / 32768f
        const val SPECTRUM_BAND_COUNT = AudioRhythmSnapshot.SPECTRUM_BAND_COUNT
        const val FFT_SIZE = 512
        const val HALF_FFT = FFT_SIZE / 2
        const val FFT_MASK = FFT_SIZE - 1
        const val ONSET_HZ = 50
        const val ONSET_BUF_SIZE = 300 // 6 seconds at 50 Hz
        const val MIN_TEMPO_FRAMES = 75 // ~1.5 seconds before first BPM lock
        const val TEMPO_EVAL_HOP = 25 // ~0.5 seconds
        const val LAG_MIN = 16 // ~187.5 BPM
        const val LAG_MAX = 50 // 60 BPM
        val BASS_DECAY = exp(-0.02 / 0.11).toFloat()
        val MID_DECAY = exp(-0.02 / 0.095).toFloat()
        val HIGH_DECAY = exp(-0.02 / 0.08).toFloat()

        val HANN_WINDOW = FloatArray(FFT_SIZE) { i ->
            (0.5 * (1.0 - cos((2.0 * PI * i) / (FFT_SIZE - 1)))).toFloat()
        }

        val BIT_REV = IntArray(FFT_SIZE) { idx ->
            var rev = 0
            var x = idx
            repeat(9) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            rev
        }

        val TWIDDLE_COS = FloatArray(HALF_FFT) { k ->
            cos(-2.0 * PI * k / FFT_SIZE.toDouble()).toFloat()
        }

        val TWIDDLE_SIN = FloatArray(HALF_FFT) { k ->
            sin(-2.0 * PI * k / FFT_SIZE.toDouble()).toFloat()
        }

        val TEMPO_PRIOR = FloatArray(LAG_MAX + 1) { lag ->
            if (lag < LAG_MIN) {
                0f
            } else {
                val bpm = (ONSET_HZ * 60f) / lag.toFloat()
                val z = (bpm - 118f) / 56f
                exp((-0.5f * z * z).toDouble()).toFloat()
            }
        }

        fun computeAlpha(cutoffHz: Double, sr: Int): Float {
            val w = 2.0 * PI * cutoffHz
            return (w / (w + sr.toDouble())).toFloat().coerceIn(0.002f, 0.90f)
        }
    }
}
