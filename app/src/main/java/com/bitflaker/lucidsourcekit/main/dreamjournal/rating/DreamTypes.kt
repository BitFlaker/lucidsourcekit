package com.bitflaker.lucidsourcekit.main.dreamjournal.rating

enum class DreamTypes(val id: String) {
    Nightmare("NTM"),
    SleepParalysis("SPL"),
    FalseAwakening("FAW"),
    Lucid("LCD"),
    Recurring("REC"),
    None("");

    companion object {
        @JvmStatic
        fun getEnum(id: String) = DreamTypes.entries.find {
            it.id.equals(id, ignoreCase = true)
        }

        fun DreamTypes.resolveName(): String = when (id) {
            Nightmare.id -> "Nightmare"
            SleepParalysis.id -> "Sleep Paralysis"
            FalseAwakening.id -> "False Awakening"
            Lucid.id -> "Lucid"
            Recurring.id -> "Recurring"
            None.id -> ""
            else -> throw ArrayIndexOutOfBoundsException()
        }
    }
}
