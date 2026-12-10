package com.reelwrapped.app.domain.model

enum class GenreCategory(val displayName: String) {
    COMEDY("Comedy"),
    MEMES("Memes"),
    FITNESS("Fitness"),
    SPORTS("Sports"),
    FOOTBALL("Football"),
    CRICKET("Cricket"),
    GAMING("Gaming"),
    TECHNOLOGY("Technology"),
    ARTIFICIAL_INTELLIGENCE("Artificial Intelligence"),
    PROGRAMMING("Programming"),
    EDUCATION("Education"),
    BUSINESS("Business"),
    FINANCE("Finance"),
    TRAVEL("Travel"),
    FOOD("Food"),
    FASHION("Fashion"),
    LIFESTYLE("Lifestyle"),
    MUSIC("Music"),
    DANCE("Dance"),
    MOVIES("Movies"),
    MOTIVATION("Motivation"),
    ANIMALS("Animals"),
    AUTOMOTIVE("Automotive"),
    PHOTOGRAPHY("Photography"),
    NEWS("News"),
    OTHER("Other"),
    UNKNOWN("Unknown");

    companion object {
        fun fromStorageKey(raw: String?): GenreCategory {
            if (raw.isNullOrBlank()) return UNKNOWN
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: UNKNOWN
        }
    }
}
