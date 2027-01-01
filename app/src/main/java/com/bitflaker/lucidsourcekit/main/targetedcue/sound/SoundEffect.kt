package com.bitflaker.lucidsourcekit.main.targetedcue.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

const val SAMPLE_RATE = 44100
const val MIN_BRIGHTNESS_HZ = 180.0
const val MAX_BRIGHTNESS_HZ = 1650.0
const val SOFT_CLIP_WARMTH = 1.4
const val MASTER_VOLUME = 0.72
const val END_FADE_SECONDS = 0.01
const val END_PADDING_SECONDS = 0.035

class SoundEffect(
    var soundId: Int,
    var soundSeed: Int,
    var patternId: Int?,
    var patternSeed: Int,
    var samples: ShortArray? = null
) {
    companion object {
        fun random(): SoundEffect {
            return SoundEffect(0, 0, null, 0).randomizeSound().randomizePattern()
        }
    }

    fun randomizeSound(): SoundEffect {
        val sound = AllHarmonicSounds.values.random()
        val pattern = if (patternId in AllHarmonicSoundPatterns) AllHarmonicSoundPatterns[patternId] else null

        soundId = sound.id
        soundSeed = Random.nextInt()
        patternId = pattern?.id
        patternSeed = if (pattern == null) 0 else patternSeed
        samples = null
        return this
    }

    fun randomizePattern(): SoundEffect {
        patternId = AllHarmonicSoundPatterns.values.random().id
        patternSeed = Random.nextInt()
        samples = null
        return this
    }

    fun single(): SoundEffect {
        patternId = PatternSingle.id
        patternSeed = 0
        samples = null
        return this
    }

    fun play(): AudioTrack {
        val currentSamples = samples ?: generateSamples()
        samples = currentSamples
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(currentSamples.size * Short.SIZE_BYTES)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(currentSamples, 0, currentSamples.size)
        track.play()
        return track
    }

    private fun generateSamples(): ShortArray {
        val sound = AllHarmonicSounds[soundId] ?: return ShortArray(0)
        val pattern = AllHarmonicSoundPatterns[patternId] ?: return ShortArray(0)

        val soundData = sound.generator(Random(soundSeed))
        val patternSteps = pattern.generator(Random(patternSeed), soundData.duration)

        val totalSeconds = END_PADDING_SECONDS + (patternSteps.maxOfOrNull { it.time + soundData.duration } ?: 0.0)
        val sampleCount = ceil(totalSeconds * SAMPLE_RATE).toInt()

        val fractionSamples = DoubleArray(sampleCount)
        for (patternStep in patternSteps) {
            val stepAudio = generateStepSoundSamples(soundData, patternStep)
            val startIndex = (patternStep.time * SAMPLE_RATE).toInt()
            val copyCount = min(fractionSamples.size - startIndex, stepAudio.size)
            for (i in 0 until copyCount) {
                fractionSamples[startIndex + i] += stepAudio[i] * patternStep.volume
            }
        }

        val overlapScale = 1.0 / sqrt(patternSteps.size.toDouble())
        for (i in fractionSamples.indices) {
            fractionSamples[i] *= overlapScale
        }

        applyLowPass(fractionSamples, MAX_BRIGHTNESS_HZ, MAX_BRIGHTNESS_HZ)

        val clipNorm = tanh(SOFT_CLIP_WARMTH)
        for (i in fractionSamples.indices) {
            fractionSamples[i] = (tanh(fractionSamples[i] * SOFT_CLIP_WARMTH) / clipNorm) * MASTER_VOLUME
        }

        val endFadeSamples = min((END_FADE_SECONDS * SAMPLE_RATE).toInt(), fractionSamples.size)
        for (i in 0 until endFadeSamples) {
            fractionSamples[fractionSamples.size - 1 - i] *= i.toDouble() / endFadeSamples
        }

        return ShortArray(fractionSamples.size) { i ->
            (fractionSamples[i].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun generateStepSoundSamples(soundData: SoundData, patternStep: PatternStep): DoubleArray {
        val patternStepSeconds = soundData.tones.maxOfOrNull { it.delay + it.duration } ?: 0.0
        val sampleCountPattern = ceil(patternStepSeconds * SAMPLE_RATE).toInt()
        val buffer = DoubleArray(sampleCountPattern)

        for (tone in soundData.tones) {
            val startIndex = (tone.delay * SAMPLE_RATE).toInt()
            val slideDuration = min(tone.duration, tone.slideDuration)
            val sampleCountTone = ceil(tone.duration * SAMPLE_RATE).toInt()
            val count = min(sampleCountTone, buffer.size - startIndex)

            val startHz = tone.startHz * patternStep.pitch
            val endHz = tone.endHz * patternStep.pitch
            var phase = 0.0

            for (i in 0 until count) {
                val t = i / SAMPLE_RATE.toDouble()

                val slideProgress = if (slideDuration <= 0.0) 1.0 else (t / slideDuration).coerceIn(0.0, 1.0)
                val frequency = startHz * (endHz / startHz).pow(slideProgress)
                val tail = (tone.duration - tone.attack).coerceAtLeast(0.001)

                val fadeIn = if (tone.attack <= 0.0) 1.0 else (t / tone.attack).coerceIn(0.0, 1.0)
                val fadeOut = (1.0 - ((t - tone.attack) / tail).coerceIn(0.0, 1.0)).pow(2)
                val sample = when (tone.wave) {
                    Wave.SINE -> sin(phase)
                    Wave.TRIANGLE -> (2.0 / PI) * asin(sin(phase))
                }

                buffer[startIndex + i] += sample * fadeIn * fadeOut * tone.volume
                phase += 2.0 * PI * frequency / SAMPLE_RATE
            }
        }

        applyLowPass(
            buffer,
            soundData.startBrightnessHz * patternStep.brightness,
            soundData.endBrightnessHz * patternStep.brightness
        )

        return buffer
    }

    private fun applyLowPass(buffer: DoubleArray, startHz: Double, endHz: Double) {
        var previous = 0.0
        for (i in buffer.indices) {
            val progress = i / buffer.lastIndex.toDouble()
            val cutoff = (startHz + (endHz - startHz) * progress).coerceIn(MIN_BRIGHTNESS_HZ, MAX_BRIGHTNESS_HZ)
            val smoothing = 1.0 - exp(-2.0 * PI * cutoff / SAMPLE_RATE)
            previous += smoothing * (buffer[i] - previous)
            buffer[i] = previous
        }
    }
}

fun shiftPitch(frequencyHz: Double, semitones: Double): Double = frequencyHz * 2.0.pow(semitones / 12.0)

data class HarmonicSound(
    val id: Int,
    val name: String,
    val generator: (Random) -> SoundData
)

data class SoundData(
    val tones: List<Tone>,
    val startBrightnessHz: Double = 1000.0,
    val endBrightnessHz: Double = startBrightnessHz
) {
    val duration: Double = tones.maxOfOrNull { it.delay + it.duration } ?: 0.0
}

data class Tone(
    val wave: Wave = Wave.SINE,
    val startHz: Double,
    val endHz: Double = startHz,
    val duration: Double,
    val volume: Double = 1.0,
    val delay: Double = 0.0,
    val attack: Double = 0.004,
    val slideDuration: Double = duration,
)

data class HarmonicPattern(
    val id: Int,
    val name: String,
    val generator: (Random, Double) -> List<PatternStep>
)

data class PatternStep(
    val time: Double,
    val volume: Double = 1.0,
    val pitch: Double = 1.0,
    val brightness: Double = 1.0,
)

enum class Wave { SINE, TRIANGLE }
