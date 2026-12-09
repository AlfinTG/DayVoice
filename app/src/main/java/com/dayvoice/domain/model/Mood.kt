package com.dayvoice.domain.model

/** Optional mood tag for an entry. The user may skip it. */
enum class Mood(val label: String, val emoji: String) {
    HAPPY("Happy", "\uD83D\uDE0A"),
    EXCITED("Excited", "\uD83E\uDD29"),
    CALM("Calm", "\uD83D\uDE0C"),
    GRATEFUL("Grateful", "\uD83D\uDE4F"),
    NEUTRAL("Neutral", "\uD83D\uDE10"),
    TIRED("Tired", "\uD83D\uDE34"),
    STRESSED("Stressed", "\uD83D\uDE1F"),
    SAD("Sad", "\uD83D\uDE22"),
    ANXIOUS("Anxious", "\uD83D\uDE30");

    companion object {
        fun fromName(name: String?): Mood? = entries.firstOrNull { it.name == name }
    }
}
