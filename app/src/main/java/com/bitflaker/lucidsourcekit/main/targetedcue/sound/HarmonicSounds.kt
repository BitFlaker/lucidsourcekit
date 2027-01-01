package com.bitflaker.lucidsourcekit.main.targetedcue.sound

import com.bitflaker.lucidsourcekit.utils.between

val Sound1 = HarmonicSound(0, "Sound 1") { rng ->
    val root = rng.between(165.0..340.0)
    val overtone = root * rng.between(1.44..1.62)
    val drop = rng.between(2.5..5.5)
    val attack = rng.between(0.002..0.004)
    val duration = rng.between(0.06..0.13)

    SoundData(
        startBrightnessHz = minOf(920.0, root * 2.8),
        tones = listOf(
            Tone(Wave.TRIANGLE, shiftPitch(root, drop), root, duration, 0.88, attack = attack, slideDuration = 0.018),
            Tone(Wave.SINE, shiftPitch(overtone, drop), overtone, duration * 0.42, 0.32, attack = attack, slideDuration = 0.018)
        )
    )
}

val Sound2 = HarmonicSound(1, "Sound 2") { rng ->
    val rise = rng.between(8.0..15.0)
    val startHz = rng.between(160.0..310.0)
    val endHz = shiftPitch(startHz, rise)
    val duration = rng.between(0.068..0.13)

    SoundData(
        startBrightnessHz = minOf(1200.0, endHz * 1.4),
        tones = listOf(
            Tone(Wave.SINE, startHz, endHz, duration, 0.84, attack = 0.003, slideDuration = rng.between(0.032..0.072))
        )
    )
}

val Sound3 = HarmonicSound(2, "Sound 3") { rng ->
    val endHz = rng.between(68.0..130.0)
    val startHz = shiftPitch(endHz, rng.between(6.0..12.0))
    val dropTime = rng.between(0.024..0.058)
    val attack = rng.between(0.003..0.006)
    val duration = rng.between(0.12..0.24)

    SoundData(
        startBrightnessHz = rng.between(240.0..420.0),
        tones = listOf(
            Tone(Wave.SINE, startHz, endHz, duration, 0.92, attack = attack, slideDuration = dropTime),
            Tone(Wave.TRIANGLE, startHz * 2.0, endHz * 2.0, duration, rng.between(0.14..0.26), attack = attack, slideDuration = dropTime)
        )
    )
}

val Sound4 = HarmonicSound(3, "Sound 4") { rng ->
    val startHz = rng.between(125.0..275.0)
    val damp = rng.between(2.4..3.8)
    val attack = rng.between(0.003..0.005)
    val duration = rng.between(0.22..0.42)

    SoundData(
        startBrightnessHz = rng.between(1050.0..1550.0),
        endBrightnessHz = rng.between(300.0..480.0),
        tones = listOf(
            Tone(Wave.SINE, startHz, duration = duration, volume = 0.72, attack = attack),
            Tone(Wave.SINE, startHz * 2.0, duration = duration / damp, volume = rng.between(0.22..0.39), attack = attack),
            Tone(Wave.SINE, startHz * 3.0, duration = duration / (damp * 1.4), volume = rng.between(0.09..0.19), attack = attack)
        )
    )
}

val Sound5 = HarmonicSound(4, "Sound 5") { rng ->
    val direction = if (rng.nextBoolean()) 1 else -1
    val startHz = rng.between(160.0..320.0)
    val flick = direction * rng.between(2.5..5.2)
    val duration = rng.between(0.055..0.09)

    SoundData(
        startBrightnessHz = rng.between(720.0..1150.0),
        tones = listOf(
            Tone(Wave.SINE, startHz, shiftPitch(startHz, flick), duration, 0.80, slideDuration = duration * 0.65),
        )
    )
}

val Sound6 = HarmonicSound(5, "Sound 6") { rng ->
    val direction = if (rng.nextBoolean()) 1 else -1
    val startHz = rng.between(195.0..390.0)
    val endHz = shiftPitch(startHz, direction * rng.between(1.2..3.0))
    val attack = rng.between(0.004..0.006)
    val duration = rng.between(0.065..0.14)

    SoundData(
        startBrightnessHz = rng.between(680.0..1180.0),
        tones = listOf(
            Tone(Wave.SINE, startHz, endHz, duration, 0.76, attack = attack, slideDuration = duration * 0.7),
            Tone(Wave.TRIANGLE, startHz, endHz, duration, 0.32, attack = attack, slideDuration = duration * 0.7)
        )
    )
}

val Sound7 = HarmonicSound(6, "Sound 7") { rng ->
    val frequency1 = rng.between(155.0..270.0)
    val frequency2 = rng.between(480.0..820.0)
    val duration = rng.between(0.016..0.036)

    SoundData(
        startBrightnessHz = minOf(1250.0, frequency2 * 1.5),
        tones = listOf(
            Tone(Wave.SINE, frequency1 * 1.35, frequency1, duration, 0.84, attack = rng.between(0.001..0.002)),
            Tone(Wave.SINE, frequency2, duration = minOf(duration, 0.006), volume = 0.42, attack = 0.001)
        )
    )
}

val Sound8 = HarmonicSound(7, "Sound 8") { rng ->
    val startHz1 = rng.between(130.0..250.0)
    val startHz2 = startHz1 * listOf(1.5, 4.0 / 3.0, 1.25).random(rng)
    val stagger = if (rng.nextBoolean()) rng.between(0.025..0.06) else 0.0
    val overtone = rng.between(0.12..0.22)
    val attack = rng.between(0.005..0.008)
    val duration = rng.between(0.24..0.42)

    SoundData(
        startBrightnessHz = rng.between(580.0..960.0),
        tones = listOf(
            Tone(Wave.SINE, startHz1, duration = duration, volume = 0.42, attack = attack),
            Tone(Wave.SINE, startHz1 * 2.0, duration = duration, volume = 0.42 * overtone, attack = attack),
            Tone(Wave.SINE, startHz2, duration = duration - stagger, volume = 0.42, delay = stagger, attack = attack),
            Tone(Wave.SINE, startHz2 * 2.0, duration = duration - stagger, volume = 0.42 * overtone, delay = stagger, attack = attack)
        )
    )
}

val AllHarmonicSounds = listOf(
    Sound1,
    Sound2,
    Sound3,
    Sound4,
    Sound5,
    Sound6,
    Sound7,
    Sound8
).associateBy { it.id }
