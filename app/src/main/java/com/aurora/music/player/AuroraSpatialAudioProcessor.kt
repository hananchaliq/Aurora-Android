package com.aurora.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aurora.music.model.AudioToneFilterMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time ExoPlayer 16-bit PCM DSP processor powering Auralys-style audio effects on Android:
 * - 360° 8D Spatial Audio panning LFO (constant-power stereo orbit + proximity contour)
 * - 4-comb Schroeder stereo hall reverb (warm damped tails)
 * - Lo-Fi (bandpass) and Underwater (lowpass) biquad tone filters
 * Atomic snapshot reads & zero-cost passthrough when all effects are off.
 */
@UnstableApi
class AuroraSpatialAudioProcessor : BaseAudioProcessor() {

    private data class DspConfig(
        val spatial8D: Boolean = false,
        val reverbWet: Float = 0f,
        val toneFilter: AudioToneFilterMode = AudioToneFilterMode.OFF,
    )

    @Volatile
    private var config = DspConfig()

    private var sampleRate = 44100
    private var channelCount = 2
    private var wasReverbActive = false

    // 8D circular panning LFO phase
    private var lfoPhase = 0.0

    // 4-comb Schroeder reverb delay lines (stereo)
    private var combL = Array(4) { FloatArray(1) }
    private var combR = Array(4) { FloatArray(1) }
    private var combIdxL = IntArray(4)
    private var combIdxR = IntArray(4)
    private var dampL = FloatArray(4)
    private var dampR = FloatArray(4)

    // Real-time beat-reactive RMS bass energy (~24fps emission, zero heap allocations per frame)
    private val _audioEnergy = MutableStateFlow(0f)
    val audioEnergy: StateFlow<Float> = _audioEnergy.asStateFlow()

    private var bassLpState = 0f
    private var bassAlpha = 0.10f
    private var energyAccumSq = 0.0
    private var energySamples = 0
    private var energyWindowSamples = 460
    private var smoothedEnergy = 0f

    // Biquad filter state (stereo)
    private var lastFilterMode = AudioToneFilterMode.OFF
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var z1L = 0f
    private var z2L = 0f
    private var z1R = 0f
    private var z2R = 0f

    fun updateDSP(spatial8D: Boolean, reverb: Float, toneFilter: AudioToneFilterMode) {
        config = DspConfig(
            spatial8D = spatial8D,
            reverbWet = reverb.coerceIn(0f, 0.85f),
            toneFilter = toneFilter,
        )
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount
        // Strided by 4 frames -> ~24 emissions/sec on audio thread without SystemClock dependency
        energyWindowSamples = (sampleRate / (24 * 4)).coerceAtLeast(64)
        // 1-pole bass low-pass (~180 Hz at effective strided rate sampleRate / 4)
        val effSr = (sampleRate / 4.0).coerceAtLeast(2000.0)
        val dt = 1.0 / effSr
        val rc = 1.0 / (2.0 * PI * 180.0)
        bassAlpha = (dt / (rc + dt)).toFloat().coerceIn(0.02f, 0.50f)
        allocateReverbLines(sampleRate)
        recomputeBiquad(config.toneFilter)
        return inputAudioFormat
    }

    private fun allocateReverbLines(sr: Int) {
        val baseL = intArrayOf(1116, 1188, 1277, 1356)
        val baseR = intArrayOf(1139, 1211, 1300, 1379)
        val scale = sr / 44100.0
        for (i in 0 until 4) {
            combL[i] = FloatArray((baseL[i] * scale).toInt().coerceAtLeast(64))
            combR[i] = FloatArray((baseR[i] * scale).toInt().coerceAtLeast(64))
            combIdxL[i] = 0
            combIdxR[i] = 0
            dampL[i] = 0f
            dampR[i] = 0f
        }
    }

    private fun clearReverbBuffers() {
        for (i in 0 until 4) {
            combL[i].fill(0f)
            combR[i].fill(0f)
            combIdxL[i] = 0
            combIdxR[i] = 0
            dampL[i] = 0f
            dampR[i] = 0f
        }
    }

    private fun recomputeBiquad(mode: AudioToneFilterMode) {
        lastFilterMode = mode
        if (mode == AudioToneFilterMode.OFF) {
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
            return
        }
        val fc = if (mode == AudioToneFilterMode.UNDERWATER) 540.0 else 1350.0
        val q = if (mode == AudioToneFilterMode.UNDERWATER) 0.9 else 0.75
        val w0 = 2.0 * PI * (fc / sampleRate.toDouble())
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q)
        val a0 = 1.0 + alpha

        if (mode == AudioToneFilterMode.UNDERWATER) {
            b0 = (((1.0 - cosW0) * 0.5) / a0).toFloat()
            b1 = ((1.0 - cosW0) / a0).toFloat()
            b2 = (((1.0 - cosW0) * 0.5) / a0).toFloat()
        } else {
            b0 = (alpha / a0).toFloat()
            b1 = 0f
            b2 = (-alpha / a0).toFloat()
        }
        a1 = ((-2.0 * cosW0) / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    fun resetEnergy() {
        bassLpState = 0f
        energyAccumSq = 0.0
        energySamples = 0
        smoothedEnergy = 0f
        _audioEnergy.value = 0f
    }

    private fun pushEnergySample(monoSample: Float) {
        bassLpState += bassAlpha * (monoSample - bassLpState)
        // Weight sub-bass/kick heavily (75%) + overall presence (25%) for punchy beat response
        val weighted = bassLpState * 0.78f + monoSample * 0.22f
        energyAccumSq += (weighted * weighted).toDouble()
        energySamples++
        if (energySamples >= energyWindowSamples) {
            val rms = sqrt(energyAccumSq / energySamples.toDouble()).toFloat()
            val normalized = (rms * 3.6f).coerceIn(0f, 1f)
            val coeff = if (normalized > smoothedEnergy) 0.55f else 0.22f
            smoothedEnergy += (normalized - smoothedEnergy) * coeff
            if (smoothedEnergy < 0.008f) smoothedEnergy = 0f
            _audioEnergy.value = smoothedEnergy.coerceIn(0f, 1f)
            energyAccumSq = 0.0
            energySamples = 0
        }
    }

    override fun onFlush() {
        clearReverbBuffers()
        z1L = 0f; z2L = 0f; z1R = 0f; z2R = 0f
        wasReverbActive = false
        resetEnergy()
    }

    override fun onReset() {
        onFlush()
        lfoPhase = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)

        val snap = config
        val use8D = snap.spatial8D
        val wet = snap.reverbWet
        val mode = snap.toneFilter

        if (!use8D && wet <= 0.005f && mode == AudioToneFilterMode.OFF) {
            wasReverbActive = false
            // Lightweight strided RMS bass energy sampling (every 4th frame) even when DSP effects are off
            val startPos = inputBuffer.position()
            val limitPos = inputBuffer.limit()
            val origOrder = inputBuffer.order()
            inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
            if (channelCount == 2) {
                var pos = startPos
                while (pos + 4 <= limitPos) {
                    val l = inputBuffer.getShort(pos).toFloat() / 32768f
                    val r = inputBuffer.getShort(pos + 2).toFloat() / 32768f
                    pushEnergySample((l + r) * 0.5f)
                    pos += 16 // stride 4 stereo frames
                }
            } else {
                var pos = startPos
                while (pos + 2 <= limitPos) {
                    pushEnergySample(inputBuffer.getShort(pos).toFloat() / 32768f)
                    pos += 8 // stride 4 mono samples
                }
            }
            inputBuffer.order(origOrder)
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (wet > 0.005f && !wasReverbActive) {
            clearReverbBuffers()
            wasReverbActive = true
        } else if (wet <= 0.005f) {
            wasReverbActive = false
        }

        if (mode != lastFilterMode) {
            recomputeBiquad(mode)
            z1L = 0f; z2L = 0f; z1R = 0f; z2R = 0f
        }

        val inOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val lfoStep = (2.0 * PI * 0.145) / sampleRate.toDouble()
        val dry = 1.0f - (wet * 0.35f)
        val fb = 0.72f
        val dampCoeff = 0.28f

        if (channelCount == 2) {
            val frames = remaining / 4
            for (f in 0 until frames) {
                var l = inputBuffer.short.toFloat() / 32768f
                var r = inputBuffer.short.toFloat() / 32768f

                if (mode != AudioToneFilterMode.OFF) {
                    val fl = b0 * l + z1L
                    z1L = b1 * l - a1 * fl + z2L
                    z2L = b2 * l - a2 * fl
                    val fr = b0 * r + z1R
                    z1R = b1 * r - a1 * fr + z2R
                    z2R = b2 * r - a2 * fr
                    if (mode == AudioToneFilterMode.LOFI) {
                        l = l * 0.25f + fl * 1.18f
                        r = r * 0.25f + fr * 1.18f
                    } else {
                        l = fl
                        r = fr
                    }
                }

                if (wet > 0.005f) {
                    var revL = 0f
                    var revR = 0f
                    for (c in 0 until 4) {
                        val bufL = combL[c]
                        val iL = combIdxL[c]
                        val yL = bufL[iL]
                        dampL[c] = yL * (1f - dampCoeff) + dampL[c] * dampCoeff
                        bufL[iL] = l * 0.42f + dampL[c] * fb
                        combIdxL[c] = if (iL + 1 >= bufL.size) 0 else iL + 1
                        revL += yL

                        val bufR = combR[c]
                        val iR = combIdxR[c]
                        val yR = bufR[iR]
                        dampR[c] = yR * (1f - dampCoeff) + dampR[c] * dampCoeff
                        bufR[iR] = r * 0.42f + dampR[c] * fb
                        combIdxR[c] = if (iR + 1 >= bufR.size) 0 else iR + 1
                        revR += yR
                    }
                    l = l * dry + revL * 0.26f * wet
                    r = r * dry + revR * 0.26f * wet
                }

                if (use8D) {
                    val pan = sin(lfoPhase).toFloat()
                    val depth = (0.86f + 0.14f * cos(lfoPhase).toFloat())
                    val angle = ((pan + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
                    val gainL = cos(angle) * depth
                    val gainR = sin(angle) * depth
                    val monoMix = (l + r) * 0.55f
                    l = (l * 0.48f + monoMix * 0.52f) * gainL * 1.16f
                    r = (r * 0.48f + monoMix * 0.52f) * gainR * 1.16f
                    lfoPhase += lfoStep
                    if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI
                }

                if ((f and 3) == 0) {
                    pushEnergySample((l + r) * 0.5f)
                }
                out.putShort(floatToPcm16(l))
                out.putShort(floatToPcm16(r))
            }
            while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        } else {
            val samples = remaining / 2
            for (s in 0 until samples) {
                var x = inputBuffer.short.toFloat() / 32768f
                if (mode != AudioToneFilterMode.OFF) {
                    val fx = b0 * x + z1L
                    z1L = b1 * x - a1 * fx + z2L
                    z2L = b2 * x - a2 * fx
                    x = if (mode == AudioToneFilterMode.LOFI) x * 0.25f + fx * 1.18f else fx
                }
                if (wet > 0.005f) {
                    var rev = 0f
                    for (c in 0 until 4) {
                        val buf = combL[c]
                        val idx = combIdxL[c]
                        val y = buf[idx]
                        dampL[c] = y * (1f - dampCoeff) + dampL[c] * dampCoeff
                        buf[idx] = x * 0.42f + dampL[c] * fb
                        combIdxL[c] = if (idx + 1 >= buf.size) 0 else idx + 1
                        rev += y
                    }
                    x = x * dry + rev * 0.26f * wet
                }
                if ((s and 3) == 0) {
                    pushEnergySample(x)
                }
                out.putShort(floatToPcm16(x))
            }
            while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        }

        inputBuffer.order(inOrder)
        out.flip()
    }

    companion object {
        private const val LIMITER_KNEE = 0.85f
        private const val LIMITER_HEADROOM = 0.145f
        private const val LIMITER_CEILING = LIMITER_KNEE + LIMITER_HEADROOM

        /**
         * C1-continuous knee tanh soft-clipping safety limiter.
         * Transparent for |sample| <= 0.85, smoothly saturates via tanh up to the 0.995 ceiling above the knee
         * so stacked Bass/Lo-Fi/Reverb/8D effects never hard-clip when quantized to 16-bit PCM.
         */
        internal fun softLimitSample(sample: Float): Float {
            if (!sample.isFinite()) return 0f
            val absSample = abs(sample)
            if (absSample <= LIMITER_KNEE) return sample
            val excess = (absSample - LIMITER_KNEE) / LIMITER_HEADROOM
            val limited = (LIMITER_KNEE + LIMITER_HEADROOM * tanh(excess.toDouble()).toFloat())
                .coerceAtMost(LIMITER_CEILING)
            return if (sample < 0f) -limited else limited
        }

        internal fun floatToPcm16(sample: Float): Short {
            val limited = softLimitSample(sample)
            return (limited * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
