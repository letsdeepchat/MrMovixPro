package com.mrmovix.pro.data.model

/**
 * Normalises certification strings from many rating systems (MPA, US TV, BBFC, CBFC, FSK, ACB, ...)
 * into a single "minimum age" number so filtering works the same for every source.
 */
object ContentRating {
    const val ADULT_AGE = 18

    private val unrated = setOf("", "NR", "UNRATED", "NOTRATED", "N/A", "NA", "UNKNOWN", "?", "-", "NONE", "TBA", "TBD")

    private val table = mapOf(
        "G" to 0, "TV-Y" to 0, "TV-G" to 0, "U" to 0, "ALL" to 0, "E" to 0, "L" to 0, "AL" to 0,
        "GENERAL" to 0, "FAMILY" to 0, "KIDS" to 0, "FSK0" to 0, "FSK-0" to 0, "0+" to 0,
        "TV-Y7" to 7, "TV-Y7-FV" to 7,
        "PG" to 8, "TV-PG" to 10,
        "UA" to 12, "U/A" to 12, "12A" to 12, "PG-12" to 12,
        "PG-13" to 13, "TV-14" to 14,
        "M" to 15, "MA15+" to 15,
        "R" to 17, "TV-MA" to 17, "MA" to 17,
        "NC-17" to 18, "X" to 18, "XX" to 18, "XXX" to 18, "A" to 18, "R18" to 18, "R18+" to 18,
        "ADULT" to 18, "AO" to 18, "S" to 18,
    )

    private val digits = Regex("(\\d{1,2})")

    fun minAge(raw: String?): Int? {
        if (raw == null) return null
        val r = raw.trim().uppercase().replace('_', '-').replace(" ", "")
        if (r in unrated) return null
        table[r]?.let { return it }
        digits.find(r)?.let { return it.groupValues[1].toInt().coerceIn(0, 21) }
        return null
    }

    /** Short badge label for the UI. */
    fun label(item: CatalogItem): String = when {
        item.adult && item.rating.isNullOrBlank() -> "18+"
        item.rating.isNullOrBlank() || minAge(item.rating) == null -> "Unrated"
        else -> item.rating
    }
}

/**
 * The active viewing mode. One rule set used by every screen (home, search, categories,
 * details, player, shorts, downloads, favorites, history / continue watching).
 */
data class ViewingMode(
    val kidsMode: Boolean = false,
    val kidsMaxAge: Int = 12,
    val adultEnabled: Boolean = false,
    /** Hide unrated content outside Kids mode too (Kids mode always hides it). */
    val hideUnrated: Boolean = false,
) {
    fun allowsAge(minAge: Int?): Boolean {
        if (kidsMode) return minAge != null && minAge <= kidsMaxAge
        if (minAge == null) return !hideUnrated
        if (minAge >= ContentRating.ADULT_AGE) return adultEnabled
        return true
    }

    fun allows(item: CatalogItem): Boolean = allowsAge(item.minAge)

    val label: String
        get() = when {
            kidsMode -> "Kids (up to $kidsMaxAge)"
            adultEnabled -> "Adult content on"
            else -> "Standard"
        }
}
