package com.mrmovix.pro.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    @SerialName("movie") MOVIE,
    @SerialName("series") SERIES,
    @SerialName("episode") EPISODE,
    @SerialName("short") SHORT,
    @SerialName("live") LIVE,
}

@Serializable
data class StreamSource(
    val url: String,
    val label: String = "Default",
    val mimeType: String? = null,
) {
    val resolvedMimeType: String?
        get() = mimeType ?: run {
            val path = url.substringBefore('?').lowercase()
            when {
                path.endsWith(".m3u8") -> MIME_HLS
                path.endsWith(".mpd") -> MIME_DASH
                else -> null
            }
        }

    val isAdaptive: Boolean get() = resolvedMimeType == MIME_HLS || resolvedMimeType == MIME_DASH

    companion object {
        const val MIME_HLS = "application/x-mpegURL"
        const val MIME_DASH = "application/dash+xml"
    }
}

/** One title in the catalog, regardless of which content source it came from. */
@Serializable
data class CatalogItem(
    val id: String,
    val title: String,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    /** Raw certification string as supplied by the source, e.g. "PG-13", "TV-MA", "U/A 13+", "18". */
    val rating: String? = null,
    /** Explicit adult flag (e.g. TMDB's adult=true). Forces an 18+ classification. */
    val adult: Boolean = false,
    val durationMinutes: Int? = null,
    val type: MediaType = MediaType.MOVIE,
    val streams: List<StreamSource> = emptyList(),
    val cast: List<String> = emptyList(),
    val score: Double? = null,
    val license: String? = null,
    val sourceId: String = "",
    val sourceName: String = "",
    val tmdbId: Int? = null,
) {
    /** Minimum viewer age, or null when the title is unrated / unknown. */
    val minAge: Int? get() = if (adult) 18 else ContentRating.minAge(rating)

    /** Preferred stream for playback: adaptive first (enables quality switching), then whatever is listed first. */
    val preferredStream: StreamSource? get() = streams.firstOrNull { it.isAdaptive } ?: streams.firstOrNull()
}

@Serializable
data class CatalogFile(
    val name: String? = null,
    val items: List<CatalogItem> = emptyList(),
)

@Serializable
enum class SourceType { SAMPLE, JSON_CATALOG, M3U, JELLYFIN, PLEX }

/** A content source configured by the user. Secrets (tokens) stay on device in app-private storage. */
@Serializable
data class SourceConfig(
    val id: String,
    val type: SourceType,
    val name: String,
    val url: String = "",
    val token: String = "",
    val userId: String = "",
    val enabled: Boolean = true,
    /** Rating applied to items from this source that carry no rating of their own. Null keeps them unrated. */
    val defaultRating: String? = null,
)

@Serializable
data class HistoryEntry(
    val itemId: String,
    val title: String,
    val posterUrl: String? = null,
    val minAge: Int? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = 0,
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val inProgress: Boolean get() = positionMs > 15_000 && (durationMs <= 0 || progress < 0.95f)
}
