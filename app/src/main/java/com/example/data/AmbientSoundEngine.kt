package com.example.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.domain.AmbientSoundType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Studio-Grade 44.1 kHz Stereo Real-Time DSP Soundscape Engine.
 *
 * Features:
 * - True 44.1 kHz 16-bit Stereo decorrelated synthesis (zero flat mono harshness).
 * - Second-order Butterworth Biquad filters (warm, velvety analog roll-off).
 * - Physically modeled polyphonic water-drop resonators for Soft Rain (zero 1-sample clicks).
 * - Optional lush breathing Dadd9 Warm Ambient Pad layer for deep relaxation.
 * - Live smooth Volume, Warmth (tone filter), and Pad Mix controls with zero zipper noise.
 * - Click-free 2.2s fade-in, smooth manual fade-out, soft tanh limiter, and MANDATORY hard auto-stop
 *   with 20s fade-out before wake alarm so a shift worker never oversleeps.
 */
class AmbientSoundEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var stopTimerJob: Job? = null

    @Volatile
    private var stopRequested = false

    @Volatile
    private var targetSoundType: AmbientSoundType = AmbientSoundType.BROWN_NOISE

    @Volatile
    private var targetVolume: Float = 0.80f

    @Volatile
    private var targetWarmPadMix: Float = 0.45f

    @Volatile
    private var targetBrightness: Float = 0.45f // 0.0 = ultra deep/mellow, 1.0 = airy/crisp

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeSound = MutableStateFlow(AmbientSoundType.BROWN_NOISE)
    val activeSound: StateFlow<AmbientSoundType> = _activeSound.asStateFlow()

    private val _remainingHardStopSec = MutableStateFlow(0L)
    val remainingHardStopSec: StateFlow<Long> = _remainingHardStopSec.asStateFlow()

    private val _volume = MutableStateFlow(0.80f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _warmPadEnabled = MutableStateFlow(true)
    val warmPadEnabled: StateFlow<Boolean> = _warmPadEnabled.asStateFlow()

    private val _brightness = MutableStateFlow(0.45f)
    val brightness: StateFlow<Float> = _brightness.asStateFlow()

    private val _liveLevel = MutableStateFlow(0f)
    val liveLevel: StateFlow<Float> = _liveLevel.asStateFlow()

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0.05f, 1.0f)
        targetVolume = clamped
        _volume.value = clamped
    }

    fun setWarmPadEnabled(enabled: Boolean) {
        _warmPadEnabled.value = enabled
        targetWarmPadMix = if (enabled) 0.48f else 0.0f
    }

    fun setBrightness(value: Float) {
        val clamped = value.coerceIn(0.0f, 1.0f)
        targetBrightness = clamped
        _brightness.value = clamped
    }

    fun switchSoundLive(soundType: AmbientSoundType) {
        targetSoundType = soundType
        _activeSound.value = soundType
    }

    fun start(
        soundType: AmbientSoundType,
        hardStopMinutes: Int,
        withWarmPad: Boolean? = null
    ) {
        val safeMinutes = hardStopMinutes.coerceIn(1, 540)
        if (withWarmPad != null) {
            setWarmPadEnabled(withWarmPad)
        }
        targetSoundType = soundType
        _activeSound.value = soundType

        // If already playing, seamlessly cross-switch sound & reset timer without clicking AudioTrack!
        if (_isPlaying.value && playJob?.isActive == true && !stopRequested) {
            resetHardStopTimer(safeMinutes)
            return
        }

        // Cancel any previous jobs cleanly before creating a fresh AudioTrack
        forceCleanupSync()
        stopRequested = false
        _isPlaying.value = true
        resetHardStopTimer(safeMinutes)

        playJob = scope.launch {
            runDspLoop()
        }
    }

    private fun resetHardStopTimer(safeMinutes: Int) {
        stopTimerJob?.cancel()
        _remainingHardStopSec.value = safeMinutes * 60L
        stopTimerJob = scope.launch {
            var remaining = safeMinutes * 60L
            while (isActive && remaining > 0) {
                _remainingHardStopSec.value = remaining
                delay(1000L)
                remaining--
            }
            if (isActive) {
                stop()
            }
        }
    }

    fun stop() {
        stopTimerJob?.cancel()
        stopTimerJob = null
        stopRequested = true
        _isPlaying.value = false
        _remainingHardStopSec.value = 0L
        _liveLevel.value = 0f
    }

    private fun forceCleanupSync() {
        stopTimerJob?.cancel()
        stopTimerJob = null
        stopRequested = true
        playJob?.cancel()
        playJob = null
        _isPlaying.value = false
        _liveLevel.value = 0f
    }

    private fun runDspLoop() {
        val sampleRate = 44100
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)
        val bufferSizeBytes = (minBuf * 4).coerceAtLeast(24576)
        val framesPerChunk = 1024 // ~23ms chunks for smooth UI response & zero stutter
        val pcm = ShortArray(framesPerChunk * 2)

        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.play()

            // --- STEREO FILTER BANK (44.1 kHz calibrated) ---
            val brownLpL = BiquadFilter.lowPass(sampleRate, 260.0, 0.707)
            val brownLpR = BiquadFilter.lowPass(sampleRate, 260.0, 0.707)
            val brownHpL = BiquadFilter.highPass(sampleRate, 36.0, 0.707)
            val brownHpR = BiquadFilter.highPass(sampleRate, 36.0, 0.707)

            val pinkL = PinkNoiseFilter()
            val pinkR = PinkNoiseFilter()
            val pinkLpL = BiquadFilter.lowPass(sampleRate, 3400.0, 0.707)
            val pinkLpR = BiquadFilter.lowPass(sampleRate, 3400.0, 0.707)
            val pinkHpL = BiquadFilter.highPass(sampleRate, 42.0, 0.707)
            val pinkHpR = BiquadFilter.highPass(sampleRate, 42.0, 0.707)

            val fanLpL = BiquadFilter.lowPass(sampleRate, 2600.0, 0.707)
            val fanLpR = BiquadFilter.lowPass(sampleRate, 2600.0, 0.707)
            val fanHpL = BiquadFilter.highPass(sampleRate, 105.0, 0.707)
            val fanHpR = BiquadFilter.highPass(sampleRate, 105.0, 0.707)
            val fanBodyL = BiquadFilter.bandPass(sampleRate, 220.0, 1.8)
            val fanBodyR = BiquadFilter.bandPass(sampleRate, 220.0, 1.8)

            val rainPinkL = PinkNoiseFilter()
            val rainPinkR = PinkNoiseFilter()
            val rainBpL = BiquadFilter.bandPass(sampleRate, 1050.0, 0.58)
            val rainBpR = BiquadFilter.bandPass(sampleRate, 1140.0, 0.58)
            val rainBedLpL = BiquadFilter.lowPass(sampleRate, 210.0, 0.707)
            val rainBedLpR = BiquadFilter.lowPass(sampleRate, 210.0, 0.707)
            val rainBedHpL = BiquadFilter.highPass(sampleRate, 42.0, 0.707)
            val rainBedHpR = BiquadFilter.highPass(sampleRate, 42.0, 0.707)

            // Master user-controllable tone warmth filter (updated smoothly when brightness changes)
            val toneLpL = BiquadFilter.lowPass(sampleRate, 2400.0, 0.707)
            val toneLpR = BiquadFilter.lowPass(sampleRate, 2400.0, 0.707)
            var lastToneBrightness = -1f

            // Polyphonic Raindrop Resonator Pool (10 voices, zero GC allocation)
            val droplets = Array(10) { RaindropVoice() }
            var samplesUntilNextDrop = 1200

            // Warm Ambient Dadd9 Breathing Pad Oscillator Phases (Hz)
            // D2 (73.42), A2 (110.0), D3 (146.83), E3 (164.81), F#3 (185.00), A3 (220.0)
            val padFreqsL = doubleArrayOf(73.42, 110.00, 146.83, 164.81, 185.00, 220.00)
            val padFreqsR = doubleArrayOf(73.54, 109.84, 147.02, 164.62, 185.22, 219.78)
            val padAmps = doubleArrayOf(0.26, 0.24, 0.20, 0.12, 0.10, 0.08)
            val padPhaseL = DoubleArray(padFreqsL.size)
            val padPhaseR = DoubleArray(padFreqsR.size)
            val twoPiOverSr = (2.0 * PI) / sampleRate.toDouble()

            // Smooth crossfade weights between the 4 soundscapes (seamless switching!)
            val soundWeights = DoubleArray(4)
            soundWeights[targetSoundType.ordinal] = 1.0

            // Integrators & LFOs
            var brownIntL = 0.0
            var brownIntR = 0.0
            var lfoPhase1 = 0.0
            var lfoPhase2 = 1.7
            var padBreathPhase = 0.0

            // Click-free fade-in / fade-out envelope
            var masterEnvelope = 0.0
            val fadeInStep = 1.0 / (sampleRate * 2.2)   // Silky 2.2s fade in
            val fadeOutStep = 1.0 / (sampleRate * 0.28) // Clean 280ms fade out on stop
            var smoothVol = targetVolume.toDouble()
            var smoothPad = targetWarmPadMix.toDouble()

            var chunkCounter = 0

            while (true) {
                if (stopRequested && masterEnvelope <= 0.0005) break

                // Update tone filter cutoff smoothly if user moved Warmth slider
                val currentBright = targetBrightness
                if (kotlin.math.abs(currentBright - lastToneBrightness) > 0.01f) {
                    lastToneBrightness = currentBright
                    // Exponential map: 0.0 -> 650 Hz (ultra cozy), 0.5 -> 2400 Hz, 1.0 -> 8800 Hz (airy)
                    val cutoffHz = 650.0 * Math.pow(13.5, currentBright.toDouble())
                    toneLpL.updateLowPass(sampleRate, cutoffHz, 0.707)
                    toneLpR.updateLowPass(sampleRate, cutoffHz, 0.707)
                }

                val activeIdx = targetSoundType.ordinal
                val remainingSec = _remainingHardStopSec.value
                val autoStopGain = if (remainingSec in 1..20) remainingSec / 20.0 else 1.0

                var peakMeter = 0.0

                for (f in 0 until framesPerChunk) {
                    // Smooth envelope & control interpolation
                    if (stopRequested) {
                        masterEnvelope = (masterEnvelope - fadeOutStep).coerceAtLeast(0.0)
                    } else {
                        masterEnvelope = (masterEnvelope + fadeInStep).coerceAtMost(1.0)
                    }
                    smoothVol += (targetVolume.toDouble() - smoothVol) * 0.0004
                    smoothPad += (targetWarmPadMix.toDouble() - smoothPad) * 0.0003

                    // Smooth soundscape crossfade (~350ms blend when user taps another sound!)
                    for (k in 0..3) {
                        val goal = if (k == activeIdx) 1.0 else 0.0
                        soundWeights[k] += (goal - soundWeights[k]) * 0.00018
                    }

                    // Smooth Gaussian-like stereo noise (sum of 3 uniforms -> silky soft distribution)
                    val wL = (Random.nextDouble(-1.0, 1.0) + Random.nextDouble(-1.0, 1.0) + Random.nextDouble(-1.0, 1.0)) * 0.3333
                    val wR = (Random.nextDouble(-1.0, 1.0) + Random.nextDouble(-1.0, 1.0) + Random.nextDouble(-1.0, 1.0)) * 0.3333

                    // Advance ultra-slow natural LFOs
                    lfoPhase1 += twoPiOverSr * 0.065 // ~15s breeze cycle
                    lfoPhase2 += twoPiOverSr * 0.095 // ~10.5s stereo offset cycle
                    padBreathPhase += twoPiOverSr * 0.10 // 10s calm breathing wave (4s in / 6s out feel)
                    if (lfoPhase1 > 2.0 * PI) lfoPhase1 -= 2.0 * PI
                    if (lfoPhase2 > 2.0 * PI) lfoPhase2 -= 2.0 * PI
                    if (padBreathPhase > 2.0 * PI) padBreathPhase -= 2.0 * PI

                    val swellL = 0.86 + 0.14 * sin(lfoPhase1)
                    val swellR = 0.86 + 0.14 * sin(lfoPhase2)

                    var mixL = 0.0
                    var mixR = 0.0

                    // 1. DEEP BROWN NOISE (Warm Cabin / Deep Waterfall)
                    val wBrown = soundWeights[AmbientSoundType.BROWN_NOISE.ordinal]
                    if (wBrown > 0.0005) {
                        brownIntL = brownIntL * 0.986 + wL * 0.16
                        brownIntR = brownIntR * 0.986 + wR * 0.16
                        val bL = brownHpL.process(brownLpL.process(brownIntL)) * 2.9 * swellL
                        val bR = brownHpR.process(brownLpR.process(brownIntR)) * 2.9 * swellR
                        mixL += (bL * 0.78 + bR * 0.22) * wBrown
                        mixR += (bR * 0.78 + bL * 0.22) * wBrown
                    }

                    // 2. VELVET PINK NOISE (7-stage Paul Kellet @ 44.1 kHz)
                    val wPink = soundWeights[AmbientSoundType.PINK_NOISE.ordinal]
                    if (wPink > 0.0005) {
                        val pL = pinkHpL.process(pinkLpL.process(pinkL.next(wL))) * 0.58 * swellL
                        val pR = pinkHpR.process(pinkLpR.process(pinkR.next(wR))) * 0.58 * swellR
                        mixL += (pL * 0.76 + pR * 0.24) * wPink
                        mixR += (pR * 0.76 + pL * 0.24) * wPink
                    }

                    // 3. SILKY AIR PURIFIER / BEDSIDE FAN (Studio White)
                    val wWhite = soundWeights[AmbientSoundType.WHITE_NOISE.ordinal]
                    if (wWhite > 0.0005) {
                        val airL = fanHpL.process(fanLpL.process(wL)) * 0.42 + fanBodyL.process(wL) * 0.36
                        val airR = fanHpR.process(fanLpR.process(wR)) * 0.42 + fanBodyR.process(wR) * 0.36
                        mixL += (airL * 0.75 + airR * 0.25) * swellL * wWhite
                        mixR += (airR * 0.75 + airL * 0.25) * swellR * wWhite
                    }

                    // 4. MIDNIGHT WINDOW RAIN (3-layer Stereo Rain + Polyphonic Resonant Droplets)
                    val wRain = soundWeights[AmbientSoundType.SOFT_RAIN.ordinal]
                    if (wRain > 0.0005) {
                        val pRainL = rainPinkL.next(wL)
                        val pRainR = rainPinkR.next(wR)
                        val curtainL = rainBpL.process(pRainL) * 0.50 * (0.82 + 0.18 * sin(lfoPhase1))
                        val curtainR = rainBpR.process(pRainR) * 0.50 * (0.82 + 0.18 * sin(lfoPhase2))
                        val eavesL = rainBedHpL.process(rainBedLpL.process(pRainL)) * 0.68
                        val eavesR = rainBedHpR.process(rainBedLpR.process(pRainR)) * 0.68

                        // Spawn gentle physically modeled water droplets (no harsh single-sample pops!)
                        samplesUntilNextDrop--
                        if (samplesUntilNextDrop <= 0) {
                            samplesUntilNextDrop = Random.nextInt(1400, 6200)
                            for (v in droplets) {
                                if (!v.active) {
                                    v.trigger(sampleRate)
                                    break
                                }
                            }
                        }

                        var dropL = 0.0
                        var dropR = 0.0
                        for (v in droplets) {
                            if (v.active) {
                                val s = v.nextSample()
                                dropL += s * v.panL
                                dropR += s * v.panR
                            }
                        }

                        mixL += (curtainL + eavesL + dropL) * wRain
                        mixR += (curtainR + eavesR + dropR) * wRain
                    }

                    // Apply master user tone warmth filter to the noise/rain bed
                    var outL = toneLpL.process(mixL)
                    var outR = toneLpR.process(mixR)

                    // 5. LUSH WARM AMBIENT PAD (Breathing Dadd9 Sleep Chord Layer)
                    if (smoothPad > 0.001) {
                        val breathMod = 0.68 + 0.32 * sin(padBreathPhase)
                        var padSumL = 0.0
                        var padSumR = 0.0
                        for (n in padFreqsL.indices) {
                            padPhaseL[n] += twoPiOverSr * padFreqsL[n]
                            padPhaseR[n] += twoPiOverSr * padFreqsR[n]
                            if (padPhaseL[n] > 2.0 * PI) padPhaseL[n] -= 2.0 * PI
                            if (padPhaseR[n] > 2.0 * PI) padPhaseR[n] -= 2.0 * PI
                            val a = padAmps[n]
                            padSumL += sin(padPhaseL[n]) * a
                            padSumR += sin(padPhaseR[n]) * a
                        }
                        val padGain = smoothPad * 0.34 * breathMod
                        outL += padSumL * padGain
                        outR += padSumR * padGain
                    }

                    // Master Gain + Smooth Auto-Stop Fade + Analog tanh Soft Limiter (0% clipping!)
                    val totalGain = masterEnvelope * autoStopGain * smoothVol
                    val finalL = tanh(outL * totalGain * 1.15) * 0.90
                    val finalR = tanh(outR * totalGain * 1.15) * 0.90

                    val absLevel = maxOf(kotlin.math.abs(finalL), kotlin.math.abs(finalR))
                    if (absLevel > peakMeter) peakMeter = absLevel

                    val idx = f * 2
                    pcm[idx] = (finalL * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                    pcm[idx + 1] = (finalR * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                }

                // Update visualizer meter ~15 times per second
                chunkCounter++
                if (chunkCounter % 3 == 0) {
                    _liveLevel.value = peakMeter.toFloat().coerceIn(0f, 1f)
                }

                val written = track.write(pcm, 0, pcm.size)
                if (written < 0) break
            }
        } catch (e: Exception) {
            Log.w("AmbientSoundEngine", "Audio DSP loop finished: ${e.message}")
        } finally {
            try {
                track?.pause()
                track?.flush()
                track?.release()
            } catch (_: Exception) {
            }
            _liveLevel.value = 0f
        }
    }

    /**
     * Full 7-stage Paul Kellet precision Pink Noise (-3dB/octave) filter calibrated for 44.1 kHz.
     */
    private class PinkNoiseFilter {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        fun next(white: Double): Double {
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val out = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.18
            b6 = white * 0.115926
            return out
        }
    }

    /**
     * Physically modeled damped water droplet with subtle upward pitch chirp (real bubble/roof drop physics).
     */
    private class RaindropVoice {
        var active = false
        var panL = 0.5
        var panR = 0.5
        private var phase = 0.0
        private var phaseInc = 0.0
        private var pitchGlide = 1.00018
        private var env = 0.0
        private var decay = 0.997
        private var attack = 0.0

        fun trigger(sampleRate: Int) {
            val baseFreq = Random.nextDouble(520.0, 1420.0)
            phase = 0.0
            phaseInc = (2.0 * PI * baseFreq) / sampleRate.toDouble()
            pitchGlide = Random.nextDouble(1.00008, 1.00024)
            env = Random.nextDouble(0.022, 0.062)
            // Soft 16ms–38ms exponential decay so droplets blend organically into the rain canopy
            val decayMs = Random.nextDouble(16.0, 38.0)
            decay = Math.exp(-1.0 / (sampleRate * (decayMs / 1000.0)))
            attack = 0.0
            val pan = Random.nextDouble(0.15, 0.85)
            panL = cos(pan * PI * 0.5)
            panR = sin(pan * PI * 0.5)
            active = true
        }

        fun nextSample(): Double {
            if (!active) return 0.0
            // Ultra-soft 2ms attack ramp to prevent any initial click
            if (attack < 1.0) {
                attack = (attack + 0.014).coerceAtMost(1.0)
            }
            val sample = sin(phase) * env * attack
            phase += phaseInc
            phaseInc *= pitchGlide
            env *= decay
            if (env < 0.0004) {
                active = false
            }
            return sample
        }
    }

    /**
     * Audio EQ Cookbook 2nd-order Butterworth Biquad IIR Filter (LowPass / HighPass / BandPass).
     */
    private class BiquadFilter(
        private var b0: Double,
        private var b1: Double,
        private var b2: Double,
        private var a1: Double,
        private var a2: Double
    ) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        fun updateLowPass(sampleRate: Int, cutoffHz: Double, q: Double) {
            val clampedHz = cutoffHz.coerceIn(30.0, sampleRate * 0.45)
            val w0 = 2.0 * PI * clampedHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - cosW0) / 2.0) / a0
            b1 = (1.0 - cosW0) / a0
            b2 = ((1.0 - cosW0) / 2.0) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        companion object {
            fun lowPass(sampleRate: Int, cutoffHz: Double, q: Double): BiquadFilter {
                val f = BiquadFilter(1.0, 0.0, 0.0, 0.0, 0.0)
                f.updateLowPass(sampleRate, cutoffHz, q)
                return f
            }

            fun highPass(sampleRate: Int, cutoffHz: Double, q: Double): BiquadFilter {
                val clampedHz = cutoffHz.coerceIn(20.0, sampleRate * 0.45)
                val w0 = 2.0 * PI * clampedHz / sampleRate
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                return BiquadFilter(
                    b0 = ((1.0 + cosW0) / 2.0) / a0,
                    b1 = (-(1.0 + cosW0)) / a0,
                    b2 = ((1.0 + cosW0) / 2.0) / a0,
                    a1 = (-2.0 * cosW0) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun bandPass(sampleRate: Int, centerHz: Double, q: Double): BiquadFilter {
                val clampedHz = centerHz.coerceIn(40.0, sampleRate * 0.45)
                val w0 = 2.0 * PI * clampedHz / sampleRate
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                return BiquadFilter(
                    b0 = alpha / a0,
                    b1 = 0.0,
                    b2 = -alpha / a0,
                    a1 = (-2.0 * cosW0) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }
        }
    }
}
