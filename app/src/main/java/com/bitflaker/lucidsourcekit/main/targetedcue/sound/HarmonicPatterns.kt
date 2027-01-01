package com.bitflaker.lucidsourcekit.main.targetedcue.sound

import com.bitflaker.lucidsourcekit.utils.between

val PatternSingle = HarmonicPattern(0, "Single") { _, _ ->
    listOf(PatternStep(time = 0.0))
}

val Pattern1 = HarmonicPattern(1, "Pattern 1") { rng, _ ->
    val gap = rng.between(0.09..0.18)
    val direction = if (rng.nextBoolean()) 1 else -1
    val pitchShift = direction * rng.between(0.6..1.8)

    listOf(
        PatternStep(time = 0.0),
        PatternStep(time = gap, volume = rng.between(0.72..0.92), pitch = shiftPitch(1.0, pitchShift))
    )
}

val Pattern2 = HarmonicPattern(2, "Pattern 2") { rng, _ ->
    val even = rng.nextBoolean()
    val firstGapValue = if (even) rng.between(0.09..0.15) else rng.between(0.075..0.115)
    val secondGapFactor = if (even) rng.between(0.94..1.06) else rng.between(1.55..1.95)

    listOf(
        PatternStep(time = 0.0, volume = 0.95),
        PatternStep(time = firstGapValue, volume = rng.between(0.72..0.88), pitch = shiftPitch(1.0, rng.between(-0.8..0.8)), brightness = 0.92),
        PatternStep(time = firstGapValue + firstGapValue * secondGapFactor, volume = rng.between(0.85..1.0), pitch = shiftPitch(1.0, rng.between(-1.2..1.2)))
    )
}

val Pattern3 = HarmonicPattern(3, "Pattern 3") { rng, soundDuration ->
    val count = rng.nextInt(3, 7)
    val step = (soundDuration * rng.between(0.30..0.62)).coerceIn(0.022, 0.12)
    var time = 0.0

    List(count) { i ->
        val progress = i / (count - 1).toDouble()
        val currentTime = time
        time += step * rng.between(0.92..1.08)

        PatternStep(
            time = currentTime,
            volume = 1.0 - progress * 0.4,
            pitch = shiftPitch(1.0, progress * rng.between(-1.5..1.5)),
            brightness = 1.0 - progress * 0.32
        )
    }
}

val Pattern4 = HarmonicPattern(4, "Pattern 4") { rng, _ ->
    val count = rng.nextInt(4, 7)
    var step = rng.between(0.18..0.26)
    val shrink = rng.between(0.62..0.74)
    var time = 0.0

    List(count) { i ->
        val progress = i / (count - 1).toDouble()
        val currentTime = time
        time += step
        step *= shrink

        PatternStep(
            time = currentTime,
            volume = 1.0 - progress * 0.58,
            pitch = shiftPitch(1.0, progress * 1.4),
            brightness = 1.0 - progress * 0.25,
        )
    }
}

val Pattern5 = HarmonicPattern(5, "Pattern 5") { rng, _ ->
    val gaps = if (rng.nextBoolean()) listOf(0.18, 0.085, 0.095) else listOf(0.16, 0.08, 0.08, 0.17)
    var time = 0.0

    List(gaps.size + 1) { i ->
        val isEdge = i == 0 || i == gaps.size
        val currentTime = time
        if (i < gaps.size) time += gaps[i] * rng.between(0.9..1.15)

        PatternStep(
            time = currentTime,
            volume = if (isEdge) 0.95 else rng.between(0.58..0.82),
            pitch = if (i == 0) 1.0 else shiftPitch(1.0, rng.between(-2.0..2.0)),
            brightness = if (isEdge) 1.0 else 0.85
        )
    }
}

val Pattern6 = HarmonicPattern(6, "Pattern 6") { rng, _ ->
    val count = rng.nextInt(3, 5)
    val step = rng.between(0.10..0.16)
    val direction = if (rng.nextBoolean()) 1 else -1
    val scaleSteps = listOf(0.0, 2.0, 4.0, 7.0)

    List(count) { i ->
        PatternStep(
            time = i * step,
            volume = 0.96 - i * 0.12,
            pitch = shiftPitch(1.0, scaleSteps[i] * direction),
            brightness = if (direction > 0) 1.0 - i * 0.08 else 1.0
        )
    }
}

val Pattern7 = HarmonicPattern(7, "Pattern 7") { rng, _ ->
    val pause = rng.between(0.22..0.34)
    val pairGap = rng.between(0.075..0.115)
    val replyStart = pairGap + pause

    listOf(
        PatternStep(time = 0.0, volume = 1.0),
        PatternStep(time = pairGap, volume = 0.82, pitch = shiftPitch(1.0, 0.8), brightness = 0.95),
        PatternStep(time = replyStart, volume = 0.66, pitch = shiftPitch(1.0, -1.5), brightness = 0.76),
        PatternStep(time = replyStart + pairGap, volume = 0.52, pitch = shiftPitch(1.0, -2.0), brightness = 0.68)
    )
}

val Pattern8 = HarmonicPattern(8, "Pattern 8") { rng, _ ->
    val gap = rng.between(0.022..0.044)

    listOf(
        PatternStep(time = 0.0, volume = rng.between(0.42..0.58), pitch = shiftPitch(1.0, -1.2), brightness = 0.78),
        PatternStep(time = gap, volume = 1.0)
    )
}

val AllHarmonicSoundPatterns = listOf(
    PatternSingle,
    Pattern1,
    Pattern2,
    Pattern3,
    Pattern4,
    Pattern5,
    Pattern6,
    Pattern7,
    Pattern8
).associateBy { it.id }