package com.dropfast.android.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.dropfast.android.model.DEFAULT_HIGH_SHELF_HZ
import com.dropfast.android.model.DEFAULT_LOW_SHELF_HZ
import com.dropfast.android.model.EQ_BAND_FREQS
import com.dropfast.android.model.EQ_BAND_QS
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Bit-clean bypass when Flat/zero shelves/no FX; true curve-sampled headroom prevents limiter pumping.
@OptIn(UnstableApi::class)
class DropfastDspProcessor : BaseAudioProcessor() {

    private data class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun magnitudeDb(sr: Double, freq: Double): Double {
            val w = 2.0 * PI * freq / sr.coerceAtLeast(1.0)
            val c1 = cos(w)
            val s1 = sin(w)
            val c2 = cos(2.0 * w)
            val s2 = sin(2.0 * w)
            val nr = b0 + b1 * c1 + b2 * c2
            val ni = -(b1 * s1 + b2 * s2)
            val dr = 1.0 + a1 * c1 + a2 * c2
            val di = -(a1 * s1 + a2 * s2)
            val num = (nr * nr + ni * ni).coerceAtLeast(1e-18)
            val den = (dr * dr + di * di).coerceAtLeast(1e-18)
            return 10.0 * log10(num / den)
        }

        companion object {
            val IDENTITY = Biquad(1.0, 0.0, 0.0, 0.0, 0.0)

            fun peaking(sr: Double, freq: Double, q: Double, gainDb: Double): Biquad {
                if (abs(gainDb) < 0.02 || freq >= sr * 0.45) return IDENTITY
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

            fun lowShelf(sr: Double, freq: Double, gainDb: Double, slope: Double = 0.70710678): Biquad {
                if (abs(gainDb) < 0.02 || freq >= sr * 0.45) return IDENTITY
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val sqrtA = sqrt(a)
                val alpha = sw * 0.5 * sqrt(((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).coerceAtLeast(0.0))
                val b0 = a * ((a + 1.0) - (a - 1.0) * cw + 2.0 * sqrtA * alpha)
                val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cw)
                val b2 = a * ((a + 1.0) - (a - 1.0) * cw - 2.0 * sqrtA * alpha)
                val a0 = (a + 1.0) + (a - 1.0) * cw + 2.0 * sqrtA * alpha
                val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cw)
                val a2 = (a + 1.0) + (a - 1.0) * cw - 2.0 * sqrtA * alpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun highShelf(sr: Double, freq: Double, gainDb: Double, slope: Double = 0.70710678): Biquad {
                if (abs(gainDb) < 0.02 || freq >= sr * 0.45) return IDENTITY
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val sqrtA = sqrt(a)
                val alpha = sw * 0.5 * sqrt(((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).coerceAtLeast(0.0))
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

    @Volatile private var desiredBandsDb: FloatArray = FloatArray(10)
    @Volatile private var desiredLowShelfDb: Float = 0f
    @Volatile private var desiredLowShelfHz: Float = DEFAULT_LOW_SHELF_HZ
    @Volatile private var desiredHighShelfDb: Float = 0f
    @Volatile private var desiredHighShelfHz: Float = DEFAULT_HIGH_SHELF_HZ
    @Volatile private var desiredPreampDb: Float = 0f
    @Volatile private var desiredPreampTrimDb: Float = 0f
    @Volatile private var desiredBalance: Float = 0f
    @Volatile private var desiredBassBoost: Boolean = false
    @Volatile private var desiredBassScale: Float = 0.4f
    @Volatile private var desiredSpatial: Boolean = false
    @Volatile private var desiredAutoAdaptive: Boolean = false
    @Volatile private var isSpeakerOutput: Boolean = false
    @Volatile private var desiredReverb: Float = 0f
    @Volatile private var desiredFilterOpen: Float = 1f
    @Volatile private var desiredLofi: Boolean = false
    @Volatile private var desiredOrbit8d: Boolean = false
    @Volatile private var desiredBypass: Boolean = false
    @Volatile private var dirty: Boolean = true
    @Volatile var peakL: Float = 0f
        private set
    @Volatile var peakR: Float = 0f
        private set
    private var rngState: Long = 0x5DEECE66DL

    private var bands: Array<Biquad> = Array(10) { Biquad.IDENTITY }
    private var lowShelf: Biquad = Biquad.IDENTITY
    private var highShelf: Biquad = Biquad.IDENTITY
    private var subsonic: Biquad = Biquad.IDENTITY
    private var sideHp: Biquad = Biquad.IDENTITY
    private var lofiLp: Biquad = Biquad.IDENTITY
    private var analyzeLow: Biquad = Biquad.IDENTITY
    private var analyzeMidLp: Biquad = Biquad.IDENTITY
    private var analyzeHigh: Biquad = Biquad.IDENTITY
    private var combsL: Array<Comb> = emptyArray()
    private var combsR: Array<Comb> = emptyArray()
    private var apL = Allpass(225)
    private var apR = Allpass(248)
    private var orbitPhase = 0.0

    private var targetPreampLin: Double = 1.0
    private var smoothPreampLin: Double = 1.0
    private var eqStates: Array<Array<BiquadState>> = Array(2) { Array(10) { BiquadState() } }
    private var lowShelfStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var highShelfStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var hpStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var lofiStates: Array<BiquadState> = Array(2) { BiquadState() }
    private var sideState = BiquadState()
    private var analyzeLowState = BiquadState()
    private var analyzeMidState = BiquadState()
    private var analyzeHighState = BiquadState()

    private var lowEnergy = 1e-4
    private var midEnergy = 1e-4
    private var highEnergy = 1e-4
    private var autoLowTrim = 0.0
    private var autoMidTrim = 0.0
    private var autoHighTrim = 0.0
    private var samplesSinceAdapt = 0
    private var limEnv = 0.0

    companion object {
        private val BASS_BOOST_ADD = doubleArrayOf(3.0, 2.2, 1.0, -0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        private const val SPEAKER_HPF_HZ = 55.0
        private const val HEADPHONE_HPF_HZ = 24.0
        private const val SPATIAL_MONO_HZ = 120.0
        private const val SPATIAL_SIDE_GAIN_HP = 1.14
        private const val LIMIT_CEILING = 0.98
        private const val LIMIT_ATTACK_S = 0.0005
        private const val LIMIT_RELEASE_S = 0.160
        private const val PREAMP_SMOOTH_S = 0.020
        private const val RMS_TIME_S = 2.0

        fun computeCurveDb(
            bandsDb: List<Float>,
            lowShelfDb: Float,
            lowShelfHz: Float,
            highShelfDb: Float,
            highShelfHz: Float,
            freqHz: Float,
            sampleRate: Double = 48_000.0
        ): Float {
            var total = 0.0
            val f = freqHz.toDouble().coerceIn(16.0, sampleRate * 0.45)
            for (i in 0 until 10) {
                val g = bandsDb.getOrElse(i) { 0f }.toDouble()
                if (abs(g) >= 0.02) {
                    total += Biquad.peaking(sampleRate, EQ_BAND_FREQS[i], EQ_BAND_QS[i], g).magnitudeDb(sampleRate, f)
                }
            }
            if (abs(lowShelfDb) >= 0.02) {
                total += Biquad.lowShelf(sampleRate, lowShelfHz.toDouble().coerceIn(40.0, 250.0), lowShelfDb.toDouble()).magnitudeDb(sampleRate, f)
            }
            if (abs(highShelfDb) >= 0.02) {
                total += Biquad.highShelf(sampleRate, highShelfHz.toDouble().coerceIn(3500.0, 16000.0), highShelfDb.toDouble()).magnitudeDb(sampleRate, f)
            }
            return total.toFloat()
        }

        fun computeHeadroomDb(
            bandsDb: List<Float>,
            lowShelfDb: Float,
            lowShelfHz: Float,
            highShelfDb: Float,
            highShelfHz: Float,
            sampleRate: Double = 48_000.0
        ): Float {
            var peak = 0.0f
            val lo = ln(25.0)
            val hi = ln(minOf(19_000.0, sampleRate * 0.44))
            val steps = 28
            for (s in 0..steps) {
                val f = exp(lo + (hi - lo) * (s.toDouble() / steps.toDouble())).toFloat()
                peak = max(peak, computeCurveDb(bandsDb, lowShelfDb, lowShelfHz, highShelfDb, highShelfHz, f, sampleRate))
            }
            return if (peak > 0.05f) (-peak).coerceIn(-18f, 0f) else 0f
        }
    }

    fun updateConfig(
        bandsDb: List<Float>,
        lowShelfDb: Float = 0f,
        lowShelfHz: Float = DEFAULT_LOW_SHELF_HZ,
        highShelfDb: Float = 0f,
        highShelfHz: Float = DEFAULT_HIGH_SHELF_HZ,
        preampDb: Float = 0f,
        preampTrimDb: Float = 0f,
        balance: Float = 0f,
        bassBoost: Boolean = false,
        bassStrength: Int = 400,
        spatialAudio: Boolean = false,
        autoAdaptive: Boolean = false,
        speakerOutput: Boolean = false,
        reverbWet: Float = 0f,
        filterOpen: Float = 1f,
        lofiEnabled: Boolean = false,
        orbit8dEnabled: Boolean = false,
        bypass: Boolean = false
    ) {
        desiredBandsDb = FloatArray(10) { i -> bandsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f) }
        desiredLowShelfDb = lowShelfDb.coerceIn(-12f, 12f)
        desiredLowShelfHz = lowShelfHz.coerceIn(40f, 250f)
        desiredHighShelfDb = highShelfDb.coerceIn(-12f, 12f)
        desiredHighShelfHz = highShelfHz.coerceIn(3500f, 16000f)
        desiredPreampDb = preampDb.coerceIn(-6f, 6f)
        desiredPreampTrimDb = preampTrimDb.coerceIn(-6f, 6f)
        desiredBalance = balance.coerceIn(-1f, 1f)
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

    private fun isEffectivelyPure(): Boolean {
        if (desiredBypass) return true
        if (desiredBassBoost || desiredSpatial || desiredAutoAdaptive || desiredLofi || desiredOrbit8d) return false
        if (desiredReverb >= 0.01f || desiredFilterOpen < 0.99f) return false
        if (abs(desiredLowShelfDb) >= 0.05f || abs(desiredHighShelfDb) >= 0.05f) return false
        if (abs(desiredPreampTrimDb) >= 0.05f || abs(desiredBalance) >= 0.01f) return false
        val g = desiredBandsDb
        for (v in g) {
            if (abs(v) >= 0.05f) return false
        }
        return true
    }

    private fun tpdfDither(): Double {
        rngState = rngState * 6364136223846793005L + 1442695040888963407L
        val r1 = ((rngState ushr 40).toInt() and 0xFFFFFF) / 16777216.0
        rngState = rngState * 6364136223846793005L + 1442695040888963407L
        val r2 = ((rngState ushr 40).toInt() and 0xFFFFFF) / 16777216.0
        return (r1 - r2) * 0.5 / 32768.0
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        val scale = sr / 44100.0
        eqStates = Array(ch) { Array(10) { BiquadState() } }
        lowShelfStates = Array(ch) { BiquadState() }
        highShelfStates = Array(ch) { BiquadState() }
        hpStates = Array(ch) { BiquadState() }
        lofiStates = Array(ch) { BiquadState() }
        combsL = arrayOf(1116, 1188, 1277, 1356).map { Comb((it * scale).toInt()) }.toTypedArray()
        combsR = arrayOf(1139, 1211, 1300, 1379).map { Comb((it * scale).toInt()) }.toTypedArray()
        apL = Allpass((225 * scale).toInt())
        apR = Allpass((248 * scale).toInt())
        orbitPhase = 0.0
        sideState.reset()
        analyzeLowState.reset()
        analyzeMidState.reset()
        analyzeHighState.reset()
        lowEnergy = 1e-4
        midEnergy = 1e-4
        highEnergy = 1e-4
        autoLowTrim = 0.0
        autoMidTrim = 0.0
        autoHighTrim = 0.0
        samplesSinceAdapt = 0
        limEnv = 0.0
        smoothPreampLin = 1.0
        dirty = true
        return inputAudioFormat
    }

    private fun rebuildFilters() {
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        val g = desiredBandsDb
        val bb = desiredBassBoost
        val scale = desiredBassScale.toDouble()
        val speaker = isSpeakerOutput
        val adaptive = desiredAutoAdaptive

        val combinedList = ArrayList<Float>(10)
        bands = Array(10) { i ->
            val extra = if (bb) BASS_BOOST_ADD[i] * scale else 0.0
            val autoAdj = if (adaptive) {
                when (i) {
                    0 -> if (speaker) 0.0 else autoLowTrim
                    1 -> autoLowTrim * 0.85
                    2 -> autoLowTrim * 0.45
                    3 -> autoMidTrim * 0.25 - autoLowTrim * 0.15
                    4 -> autoMidTrim * 0.4
                    5 -> autoMidTrim * 0.35
                    6 -> autoHighTrim * 0.25
                    7 -> autoHighTrim * 0.5
                    8 -> autoHighTrim * 0.78
                    else -> autoHighTrim
                }
            } else 0.0
            var db = (g[i].toDouble() + extra + autoAdj).coerceIn(-12.0, 12.0)
            if (speaker && i == 0 && db > 0.0) {
                db = 0.0
            }
            combinedList.add(db.toFloat())
            Biquad.peaking(sr, EQ_BAND_FREQS[i], EQ_BAND_QS[i], db)
        }

        val lsDb = if (speaker && desiredLowShelfDb > 0f && desiredLowShelfHz < 70f) desiredLowShelfDb * 0.5f else desiredLowShelfDb
        lowShelf = Biquad.lowShelf(sr, desiredLowShelfHz.toDouble(), lsDb.toDouble())
        highShelf = Biquad.highShelf(sr, desiredHighShelfHz.toDouble(), desiredHighShelfDb.toDouble())

        subsonic = Biquad.highPass(sr, if (speaker) SPEAKER_HPF_HZ else HEADPHONE_HPF_HZ, q = 0.70710678)
        sideHp = Biquad.highPass(sr, SPATIAL_MONO_HZ)
        val effOpen = desiredFilterOpen
        var cutoffHz = 900.0 * (20_000.0 / 900.0).pow(effOpen.toDouble())
        if (desiredLofi) cutoffHz = minOf(cutoffHz, 3200.0)
        lofiLp = Biquad.lowPass(sr, cutoffHz.coerceAtMost(sr * 0.44), q = 0.70710678)
        analyzeLow = Biquad.lowPass(sr, 180.0)
        analyzeMidLp = Biquad.lowPass(sr, 3200.0)
        analyzeHigh = Biquad.highPass(sr, 3200.0)

        val headroomDb = computeHeadroomDb(combinedList, lsDb, desiredLowShelfHz, desiredHighShelfDb, desiredHighShelfHz, sr)
        val totalDb = (minOf(desiredPreampDb, 0f) + headroomDb + desiredPreampTrimDb).coerceIn(-18f, 6f)
        targetPreampLin = 10.0.pow(totalDb / 20.0)
        dirty = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        if (isEffectivelyPure()) {
            val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
            val enc = inputAudioFormat.encoding
            val startPos = inputBuffer.position()
            var pL = 0f
            var pR = 0f
            val frames = if (enc == C.ENCODING_PCM_FLOAT) remaining / (4 * ch) else remaining / (2 * ch)
            val stride = (frames / 96).coerceAtLeast(1)
            var fi = 0
            while (fi < frames) {
                val byteOff = startPos + fi * ch * (if (enc == C.ENCODING_PCM_FLOAT) 4 else 2)
                val vL = if (enc == C.ENCODING_PCM_FLOAT) abs(inputBuffer.getFloat(byteOff)) else abs(inputBuffer.getShort(byteOff).toInt() / 32768f)
                if (vL > pL) pL = vL
                if (ch >= 2) {
                    val rOff = byteOff + (if (enc == C.ENCODING_PCM_FLOAT) 4 else 2)
                    val vR = if (enc == C.ENCODING_PCM_FLOAT) abs(inputBuffer.getFloat(rOff)) else abs(inputBuffer.getShort(rOff).toInt() / 32768f)
                    if (vR > pR) pR = vR
                } else pR = pL
                fi += stride
            }
            peakL = pL.coerceIn(0f, 1.2f)
            peakR = pR.coerceIn(0f, 1.2f)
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
        val adaptInterval = (sr * 0.18).toInt().coerceAtLeast(2048)
        val spatial = desiredSpatial && ch == 2 && !isSpeakerOutput
        val bal = desiredBalance.coerceIn(-1f, 1f).toDouble()
        val balActive = ch == 2 && abs(bal) >= 0.01
        val balGl = if (bal > 0.0) 1.0 - bal else 1.0
        val balGr = if (bal < 0.0) 1.0 + bal else 1.0
        val adaptive = desiredAutoAdaptive
        val reverbWet = desiredReverb.toDouble()
        val applyLp = desiredLofi || desiredFilterOpen < 0.99f
        val orbit = desiredOrbit8d && ch == 2
        val orbitStep = 2.0 * PI * 0.11 / sr
        val out = replaceOutputBuffer(remaining)
        val frames = if (enc == C.ENCODING_PCM_FLOAT) remaining / (4 * ch) else remaining / (2 * ch)
        val frameSamples = DoubleArray(ch)
        var maxL = 0.0
        var maxR = 0.0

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
                for (b in 0 until 10) {
                    x = chain[b].tick(bands[b], x)
                }
                x = lowShelfStates[c].tick(lowShelf, x)
                x = highShelfStates[c].tick(highShelf, x)
                frameSamples[c] = x
            }

            if (adaptive) {
                mono /= ch.toDouble()
                val lowSig = analyzeLowState.tick(analyzeLow, mono)
                val midLpSig = analyzeMidState.tick(analyzeMidLp, mono)
                val midSig = midLpSig - lowSig
                val highSig = analyzeHighState.tick(analyzeHigh, mono)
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
                        val lowExcess = (lowDb - midDb) - 1.5
                        val highExcess = (highDb - midDb) + 3.5
                        val tgtLow = (-lowExcess * 0.30).coerceIn(-2.4, 1.4)
                        val tgtHigh = (-highExcess * 0.25).coerceIn(-1.6, 1.4)
                        val tgtMid = (-tgtLow * 0.14).coerceIn(-0.4, 0.8)
                        val nextLow = autoLowTrim + 0.12 * (tgtLow - autoLowTrim)
                        val nextMid = autoMidTrim + 0.12 * (tgtMid - autoMidTrim)
                        val nextHigh = autoHighTrim + 0.12 * (tgtHigh - autoHighTrim)
                        val maxDelta = max(abs(nextLow - autoLowTrim), max(abs(nextMid - autoMidTrim), abs(nextHigh - autoHighTrim)))
                        autoLowTrim = nextLow
                        autoMidTrim = nextMid
                        autoHighTrim = nextHigh
                        if (maxDelta >= 0.08) rebuildFilters()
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

            if (balActive) {
                frameSamples[0] *= balGl
                frameSamples[1] *= balGr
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
                val y = (frameSamples[c] * limGain).coerceIn(-0.99, 0.99)
                val a = abs(y)
                if (c == 0 && a > maxL) maxL = a
                if (c == 1 && a > maxR) maxR = a
                if (enc == C.ENCODING_PCM_FLOAT) {
                    out.putFloat(y.toFloat())
                } else {
                    val dithered = (y + tpdfDither()).coerceIn(-0.9999, 0.9999)
                    out.putShort((dithered * 32767.0).toInt().coerceIn(-32767, 32767).toShort())
                }
            }
        }
        peakL = maxL.toFloat().coerceIn(0f, 1.2f)
        peakR = (if (ch >= 2) maxR else maxL).toFloat().coerceIn(0f, 1.2f)
        out.flip()
    }

    override fun onFlush() {
        for (c in eqStates.indices) {
            hpStates[c].reset()
            lowShelfStates.getOrNull(c)?.reset()
            highShelfStates.getOrNull(c)?.reset()
            lofiStates.getOrNull(c)?.reset()
            for (b in eqStates[c].indices) eqStates[c][b].reset()
        }
        combsL.forEach { it.reset() }
        combsR.forEach { it.reset() }
        apL.reset()
        apR.reset()
        sideState.reset()
        analyzeLowState.reset()
        analyzeMidState.reset()
        analyzeHighState.reset()
        samplesSinceAdapt = 0
        limEnv = 0.0
    }

    override fun onReset() {
        onFlush()
    }
}
