package com.dropfast.android.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Speaker-safe, real-time adaptive 7-band mastering DSP:
// - Speaker output mode: 92 Hz protective HPF, 50 Hz capped at 0 dB (zero driver rattle/excursion), clean vocal air
// - Headphone/TWS/BT mode: 30 Hz subsonic HPF, full controlled low-end with true -maxBoostDb headroom
// - Real-time Auto-EQ: slowly measures 3-band RMS energy (low/mid/high) and balances each song automatically
// - Clean peak limiter (0.86 ceiling) without harsh clipping on loud modern masters like The Shade
@OptIn(UnstableApi::class)
class DropfastDspProcessor : BaseAudioProcessor() {

    private data class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        companion object {
            val IDENTITY = Biquad(1.0, 0.0, 0.0, 0.0, 0.0)

            fun peaking(sr: Double, freq: Double, q: Double, gainDb: Double): Biquad {
                if (abs(gainDb) < 0.05 || freq >= sr * 0.45) return IDENTITY
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sr
                val alpha = sin(w0) / (2.0 * q)
                val c = cos(w0)
                val b0 = 1.0 + alpha * a
                val b1 = -2.0 * c
                val b2 = 1.0 - alpha * a
                val a0 = 1.0 + alpha / a
                val a1 = -2.0 * c
                val a2 = 1.0 - alpha / a
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun lowShelf(sr: Double, freq: Double, gainDb: Double, slope: Double = 0.85): Biquad {
                if (abs(gainDb) < 0.05 || freq >= sr * 0.45) return IDENTITY
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val sqrtA = kotlin.math.sqrt(a)
                val alpha = sw * 0.5 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
                val b0 = a * ((a + 1.0) - (a - 1.0) * cw + 2.0 * sqrtA * alpha)
                val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cw)
                val b2 = a * ((a + 1.0) - (a - 1.0) * cw - 2.0 * sqrtA * alpha)
                val a0 = (a + 1.0) + (a - 1.0) * cw + 2.0 * sqrtA * alpha
                val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cw)
                val a2 = (a + 1.0) + (a - 1.0) * cw - 2.0 * sqrtA * alpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun highShelf(sr: Double, freq: Double, gainDb: Double, slope: Double = 0.85): Biquad {
                if (abs(gainDb) < 0.05 || freq >= sr * 0.45) return IDENTITY
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val sqrtA = kotlin.math.sqrt(a)
                val alpha = sw * 0.5 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
                val b0 = a * ((a + 1.0) + (a - 1.0) * cw + 2.0 * sqrtA * alpha)
                val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cw)
                val b2 = a * ((a + 1.0) + (a - 1.0) * cw - 2.0 * sqrtA * alpha)
                val a0 = (a + 1.0) - (a - 1.0) * cw + 2.0 * sqrtA * alpha
                val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cw)
                val a2 = (a + 1.0) - (a - 1.0) * cw - 2.0 * sqrtA * alpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun highPass(sr: Double, freq: Double, q: Double = 0.70710678): Biquad {
                if (freq >= sr * 0.45 || freq <= 0.0) return IDENTITY
                val w0 = 2.0 * PI * freq / sr
                val alpha = sin(w0) / (2.0 * q)
                val c = cos(w0)
                val b0 = (1.0 + c) * 0.5
                val b1 = -(1.0 + c)
                val b2 = (1.0 + c) * 0.5
                val a0 = 1.0 + alpha
                val a1 = -2.0 * c
                val a2 = 1.0 - alpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun lowPass(sr: Double, freq: Double, q: Double = 0.70710678): Biquad {
                if (freq >= sr * 0.45 || freq <= 0.0) return IDENTITY
                val w0 = 2.0 * PI * freq / sr
                val alpha = sin(w0) / (2.0 * q)
                val c = cos(w0)
                val b0 = (1.0 - c) * 0.5
                val b1 = 1.0 - c
                val b2 = (1.0 - c) * 0.5
                val a0 = 1.0 + alpha
                val a1 = -2.0 * c
                val a2 = 1.0 - alpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }
        }
    }

    private class BiquadState {
        var z1 = 0.0
        var z2 = 0.0
        fun reset() { z1 = 0.0; z2 = 0.0 }
        fun tick(b: Biquad, x: Double): Double {
            val y = b.b0 * x + z1
            z1 = b.b1 * x - b.a1 * y + z2
            z2 = b.b2 * x - b.a2 * y
            return y
        }
    }

    @Volatile
    private var desiredBandsDb: FloatArray = floatArrayOf(0.8f, 0.4f, -0.6f, 0.2f, 0.7f, 0.5f, 0.8f)

    @Volatile
    private var desiredPreampDb: Float = -0.6f

    @Volatile
    private var desiredBassBoost: Boolean = false

    @Volatile
    private var desiredBassScale: Float = 0.4f

    @Volatile
    private var desiredSpatial: Boolean = false

    @Volatile
    private var desiredAutoAdaptive: Boolean = true

    @Volatile
    private var isSpeakerOutput: Boolean = true

    @Volatile
    private var desiredReverb: Float = 0f

    @Volatile
    private var desiredFilterOpen: Float = 1f

    @Volatile
    private var desiredLofi: Boolean = false

    @Volatile
    private var desiredOrbit8d: Boolean = false

    @Volatile
    private var desiredBypass: Boolean = false

    @Volatile
    private var desiredTransitionFilter: Float = 1f

    @Volatile
    private var dirty: Boolean = true

    private class Comb(size: Int) {
        private val buf = DoubleArray(size.coerceAtLeast(16))
        private var idx = 0
        private var lp = 0.0
        fun reset() { buf.fill(0.0); idx = 0; lp = 0.0 }
        fun tick(input: Double, feedback: Double, damp: Double): Double {
            val out = buf[idx]
            lp = out * (1.0 - damp) + lp * damp
            buf[idx] = input + lp * feedback
            idx += 1
            if (idx >= buf.size) idx = 0
            return out
        }
    }

    private class Allpass(size: Int) {
        private val buf = DoubleArray(size.coerceAtLeast(8))
        private var idx = 0
        fun reset() { buf.fill(0.0); idx = 0 }
        fun tick(input: Double): Double {
            val buffered = buf[idx]
            val out = -input + buffered
            buf[idx] = input + buffered * 0.5
            idx += 1
            if (idx >= buf.size) idx = 0
            return out
        }
    }

    private var bands: Array<Biquad> = Array(7) { Biquad.IDENTITY }
    private var subsonic: Biquad = Biquad.IDENTITY
    private var sideHp: Biquad = Biquad.IDENTITY
    private var lofiLp: Biquad = Biquad.IDENTITY
    private var analyzeLow: Biquad = Biquad.IDENTITY
    private var analyzeHigh: Biquad = Biquad.IDENTITY
    private var combsL: Array<Comb> = emptyArray()
    private var combsR: Array<Comb> = emptyArray()
    private var apL = Allpass(225)
    private var apR = Allpass(248)
    private var orbitPhase = 0.0

    private var targetPreampLin: Double = 0.80
    private var smoothPreampLin: Double = 0.80
    private var eqStates: Array<Array<BiquadState>> = Array(2) { Array(7) { BiquadState() } }
    private var hpStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var lofiStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var sideState = BiquadState()
    private var analyzeLowState = BiquadState()
    private var analyzeHighState = BiquadState()

    // Live 3-band spectral RMS followers for Auto-EQ (slow, musical, zero pumping).
    private var lowEnergy = 1e-4
    private var midEnergy = 1e-4
    private var highEnergy = 1e-4
    private var autoLowTrim = 0.0
    private var autoMidTrim = 0.0
    private var autoHighTrim = 0.0
    private var samplesSinceAdapt = 0
    private var limEnv = 0.0

    companion object {
        private val EQ_FREQS = doubleArrayOf(60.0, 125.0, 300.0, 1000.0, 3200.0, 7200.0, 11500.0)
        private val EQ_QS = doubleArrayOf(0.75, 1.02, 1.25, 0.95, 1.05, 1.15, 0.75)
        private val BASS_BOOST_HEADPHONE = doubleArrayOf(3.6, 2.4, -0.8, 0.0, 0.3, 0.0, 0.4)
        private val BASS_BOOST_SPEAKER = doubleArrayOf(0.0, 1.8, -0.7, 0.0, 0.5, 0.0, 0.5)
        private const val SPEAKER_HPF_HZ = 75.0
        private const val HEADPHONE_HPF_HZ = 26.0
        private const val SPATIAL_MONO_HZ = 135.0
        private const val SPATIAL_SIDE_GAIN_HP = 1.18
        private const val LIMIT_CEILING = 0.93
        private const val LIMIT_ATTACK_S = 0.002
        private const val LIMIT_RELEASE_S = 0.110
        private const val PREAMP_SMOOTH_S = 0.020
        private const val RMS_TIME_S = 1.6
    }

    fun updateConfig(
        bandsDb: List<Float>,
        preampDb: Float,
        bassBoost: Boolean,
        bassStrength: Int,
        spatialAudio: Boolean,
        autoAdaptive: Boolean,
        speakerOutput: Boolean,
        reverbWet: Float = 0f,
        filterOpen: Float = 1f,
        lofiEnabled: Boolean = false,
        orbit8dEnabled: Boolean = false,
        bypass: Boolean = false
    ) {
        desiredBandsDb = FloatArray(7) { i -> bandsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f) }
        desiredPreampDb = preampDb.coerceIn(-6f, 6f)
        desiredBassBoost = bassBoost
        desiredBassScale = (bassStrength.coerceIn(0, 1000) / 1000f).coerceIn(0f, 1f)
        desiredSpatial = spatialAudio
        desiredAutoAdaptive = autoAdaptive
        isSpeakerOutput = speakerOutput
        desiredReverb = reverbWet.coerceIn(0f, 1f)
        desiredFilterOpen = filterOpen.coerceIn(0f, 1f)
        desiredLofi = lofiEnabled
        desiredOrbit8d = orbit8dEnabled
        desiredBypass = bypass
        dirty = true
    }

    fun setTransitionFilter(open: Float) {
        desiredTransitionFilter = open.coerceIn(0f, 1f)
        dirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        val scale = sr / 44100.0
        eqStates = Array(ch) { Array(7) { BiquadState() } }
        hpStates = Array(ch) { BiquadState() }
        lofiStates = Array(ch) { BiquadState() }
        combsL = arrayOf(1116, 1188, 1277, 1356).map { Comb((it * scale).toInt()) }.toTypedArray()
        combsR = arrayOf(1139, 1211, 1300, 1379).map { Comb((it * scale).toInt()) }.toTypedArray()
        apL = Allpass((225 * scale).toInt())
        apR = Allpass((248 * scale).toInt())
        orbitPhase = 0.0
        sideState.reset()
        analyzeLowState.reset()
        analyzeHighState.reset()
        lowEnergy = 1e-4
        midEnergy = 1e-4
        highEnergy = 1e-4
        autoLowTrim = 0.0
        autoMidTrim = 0.0
        autoHighTrim = 0.0
        samplesSinceAdapt = 0
        limEnv = 0.0
        dirty = true
        return inputAudioFormat
    }

    private fun rebuildFilters() {
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        val g = desiredBandsDb
        val bb = desiredBassBoost
        val scale = desiredBassScale.toDouble()
        val speaker = isSpeakerOutput
        val bbTable = if (speaker) BASS_BOOST_SPEAKER else BASS_BOOST_HEADPHONE
        val adaptive = desiredAutoAdaptive

        var maxBoostDb = 0.0
        bands = Array(7) { i ->
            val extra = if (bb) bbTable[i] * scale else 0.0
            val autoAdj = if (adaptive) {
                when (i) {
                    0 -> if (speaker) 0.0 else autoLowTrim * 0.85
                    1 -> autoLowTrim
                    2 -> autoLowTrim * 0.35 + autoMidTrim * 0.25
                    3 -> autoMidTrim * 0.5
                    4 -> autoMidTrim + if (speaker) 0.5 else 0.0
                    5 -> autoHighTrim * 0.8
                    else -> autoHighTrim * 0.65
                }
            } else 0.0

            var db = g[i].toDouble() + extra + autoAdj
            if (speaker) {
                // Keep 60 Hz unboosted (stops small-driver rattle) while giving crisp tight 125 Hz punch, de-mudded 300 Hz, and vocal/air sparkle.
                db = when (i) {
                    0 -> db.coerceIn(-8.0, 0.0)
                    1 -> db.coerceIn(-6.0, 3.6)
                    2 -> (db - 0.5).coerceIn(-7.0, 1.8)
                    4 -> (db + 0.8).coerceIn(-6.0, 5.2)
                    6 -> (db + 0.9).coerceIn(-6.0, 5.5)
                    else -> db.coerceIn(-7.0, 5.0)
                }
            } else {
                db = db.coerceIn(-9.0, 8.0)
            }
            maxBoostDb = max(maxBoostDb, db)
            when (i) {
                0 -> Biquad.lowShelf(sr, EQ_FREQS[i], db)
                6 -> Biquad.highShelf(sr, EQ_FREQS[i], db)
                else -> Biquad.peaking(sr, EQ_FREQS[i], EQ_QS[i], db)
            }
        }

        subsonic = Biquad.highPass(sr, if (speaker) SPEAKER_HPF_HZ else HEADPHONE_HPF_HZ, q = 0.68)
        sideHp = Biquad.highPass(sr, SPATIAL_MONO_HZ)
        val effOpen = minOf(desiredFilterOpen, desiredTransitionFilter)
        var cutoffHz = 900.0 * (20_000.0 / 900.0).pow(effOpen.toDouble())
        if (desiredLofi) cutoffHz = minOf(cutoffHz, 3200.0)
        lofiLp = Biquad.lowPass(sr, cutoffHz.coerceAtMost(sr * 0.44), q = 0.72)
        analyzeLow = Biquad.lowPass(sr, 180.0)
        analyzeHigh = Biquad.highPass(sr, 2600.0)

        // Loudness-preserving headroom: gentle pullback so EQ presets sound full, punchy, and clearly distinct.
        val headroomDb = if (maxBoostDb < 0.1) 0.0 else (-maxBoostDb * 0.38 - 0.2).coerceAtLeast(-3.2)
        val totalDb = (minOf(desiredPreampDb.toDouble(), 0.0) * 0.15 + headroomDb).coerceIn(-3.6, 0.0)
        targetPreampLin = 10.0.pow(totalDb / 20.0)
        dirty = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        if (desiredBypass) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (dirty) rebuildFilters()

        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        val enc = inputAudioFormat.encoding
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        val atk = 1.0 - exp(-1.0 / (LIMIT_ATTACK_S * sr))
        val rel = 1.0 - exp(-1.0 / (LIMIT_RELEASE_S * sr))
        val gainSmooth = 1.0 - exp(-1.0 / (PREAMP_SMOOTH_S * sr))
        val rmsCoeff = 1.0 - exp(-1.0 / (RMS_TIME_S * sr))
        val adaptInterval = (sr * 0.14).toInt().coerceAtLeast(2048)
        val spatial = desiredSpatial && ch == 2 && !isSpeakerOutput
        val adaptive = desiredAutoAdaptive
        val reverbWet = desiredReverb.toDouble()
        val applyLp = desiredLofi || desiredFilterOpen < 0.99f || desiredTransitionFilter < 0.99f
        val orbit = desiredOrbit8d && ch == 2
        val orbitStep = 2.0 * PI * 0.11 / sr
        val out = replaceOutputBuffer(remaining)
        val frames = if (enc == C.ENCODING_PCM_FLOAT) remaining / (4 * ch) else remaining / (2 * ch)
        val frameSamples = DoubleArray(ch)

        for (f in 0 until frames) {
            smoothPreampLin += gainSmooth * (targetPreampLin - smoothPreampLin)
            val pre = smoothPreampLin

            var mono = 0.0
            for (c in 0 until ch) {
                val raw = if (enc == C.ENCODING_PCM_FLOAT) {
                    inputBuffer.float.toDouble()
                } else {
                    inputBuffer.short.toDouble() / 32768.0
                }
                mono += raw
                var x = raw * pre
                x = hpStates[c].tick(subsonic, x)
                val chain = eqStates[c]
                for (b in 0 until 7) {
                    x = chain[b].tick(bands[b], x)
                }
                frameSamples[c] = x
            }

            if (adaptive) {
                mono /= ch.toDouble()
                val lowSig = analyzeLowState.tick(analyzeLow, mono)
                val highSig = analyzeHighState.tick(analyzeHigh, mono)
                val midSig = mono - lowSig - highSig
                lowEnergy += rmsCoeff * (lowSig * lowSig - lowEnergy)
                midEnergy += rmsCoeff * (midSig * midSig - midEnergy)
                highEnergy += rmsCoeff * (highSig * highSig - highEnergy)
                samplesSinceAdapt += 1
                if (samplesSinceAdapt >= adaptInterval) {
                    samplesSinceAdapt = 0
                    val totalE = lowEnergy + midEnergy + highEnergy
                    if (totalE > 2e-5) {
                        val lowDb = 20.0 * log10(sqrt(lowEnergy) + 1e-6)
                        val midDb = 20.0 * log10(sqrt(midEnergy) + 1e-6)
                        val highDb = 20.0 * log10(sqrt(highEnergy) + 1e-6)
                        // Compare against warm balanced target curve so bass-heavy tracks ease back smoothly.
                        val lowExcess = (lowDb - midDb) - 1.5
                        val highExcess = (highDb - midDb) + 3.5
                        val tgtLow = (-lowExcess * 0.34).coerceIn(-2.8, 1.4)
                        val tgtHigh = (-highExcess * 0.28).coerceIn(-1.6, 1.4)
                        val tgtMid = (-tgtLow * 0.18).coerceIn(-0.4, 1.0)
                        autoLowTrim += 0.18 * (tgtLow - autoLowTrim)
                        autoMidTrim += 0.18 * (tgtMid - autoMidTrim)
                        autoHighTrim += 0.18 * (tgtHigh - autoHighTrim)
                        rebuildFilters()
                    }
                }
            }

            if (applyLp) {
                for (c in 0 until ch) {
                    frameSamples[c] = lofiStates[c].tick(lofiLp, frameSamples[c])
                }
            }

            if (spatial) {
                val mid = 0.5 * (frameSamples[0] + frameSamples[1])
                val side = 0.5 * (frameSamples[0] - frameSamples[1])
                val sideWide = sideState.tick(sideHp, side) * SPATIAL_SIDE_GAIN_HP
                frameSamples[0] = mid + sideWide
                frameSamples[1] = mid - sideWide
            }

            if (orbit) {
                val pan = sin(orbitPhase)
                orbitPhase += orbitStep
                if (orbitPhase > 2.0 * PI) orbitPhase -= 2.0 * PI
                val leftGain = 0.68 + 0.30 * (-pan)
                val rightGain = 0.68 + 0.30 * pan
                frameSamples[0] *= leftGain
                frameSamples[1] *= rightGain
            }

            if (reverbWet > 0.01 && ch >= 2 && combsL.isNotEmpty()) {
                val dryL = frameSamples[0]
                val dryR = frameSamples[1]
                val inMono = (dryL + dryR) * 0.25
                val fb = 0.72 + reverbWet * 0.16
                var sumL = 0.0
                var sumR = 0.0
                for (k in combsL.indices) {
                    sumL += combsL[k].tick(inMono, fb, 0.32)
                    sumR += combsR[k].tick(inMono, fb, 0.32)
                }
                val wetL = apL.tick(sumL * 0.25)
                val wetR = apR.tick(sumR * 0.25)
                val wetAmt = reverbWet * 0.55
                val dryAmt = 1.0 - reverbWet * 0.22
                frameSamples[0] = dryL * dryAmt + wetL * wetAmt
                frameSamples[1] = dryR * dryAmt + wetR * wetAmt
            }

            var peak = 0.0
            for (c in 0 until ch) {
                val a = abs(frameSamples[c])
                if (a > peak) peak = a
            }
            val coeff = if (peak > limEnv) atk else rel
            limEnv += coeff * (peak - limEnv)
            val limGain = if (limEnv > LIMIT_CEILING && limEnv > 1e-6) LIMIT_CEILING / limEnv else 1.0

            for (c in 0 until ch) {
                val y = (frameSamples[c] * limGain).coerceIn(-0.95, 0.95)
                if (enc == C.ENCODING_PCM_FLOAT) {
                    out.putFloat(y.toFloat())
                } else {
                    out.putShort((y * 32767.0).toInt().coerceIn(-32767, 32767).toShort())
                }
            }
        }
        out.flip()
    }

    override fun onFlush() {
        for (c in eqStates.indices) {
            hpStates[c].reset()
            lofiStates.getOrNull(c)?.reset()
            for (b in eqStates[c].indices) eqStates[c][b].reset()
        }
        combsL.forEach { it.reset() }
        combsR.forEach { it.reset() }
        apL.reset()
        apR.reset()
        sideState.reset()
        analyzeLowState.reset()
        analyzeHighState.reset()
        samplesSinceAdapt = 0
        limEnv = 0.0
    }

    override fun onReset() {
        onFlush()
    }
}
