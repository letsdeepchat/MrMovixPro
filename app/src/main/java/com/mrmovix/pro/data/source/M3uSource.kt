package com.mrmovix.pro.data.source

import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.StreamSource
import okhttp3.OkHttpClient

/**
 * An M3U / M3U8 playlist you control. Supported #EXTINF attributes:
 * tvg-id, tvg-logo, group-title (genre), rating / tvg-rating / content-rating / age,
 * year, type (movie|series|short|live), description, backdrop.
 * Entries without a rating fall back to the source's default rating, else they stay unrated
 * (and are therefore hidden in Kids mode).
 */
class M3uSource(
    private val http: OkHttpClient,
    override val config: SourceConfig,
) : ContentSource {
    override suspend fun load(): List<CatalogItem> = parse(http.fetch(config.url)).tagWith(config)

    companion object {
        private val attr = Regex("([\\w-]+)=\"([^\"]*)\"")

        fun parse(text: String): List<CatalogItem> {
            val out = mutableListOf<CatalogItem>()
            var pending: Map<String, String>? = null
            var pendingTitle = ""
            var pendingDuration = -1
            text.lineSequence().map { it.trim() }.forEach { line ->
                when {
                    line.startsWith("#EXTINF", ignoreCase = true) -> {
                        val header = line.substringAfter(':')
                        val commaIdx = firstUnquotedComma(header)
                        val meta = if (commaIdx >= 0) header.substring(0, commaIdx) else header
                        pendingTitle = if (commaIdx >= 0) header.substring(commaIdx + 1).trim() else ""
                        pendingDuration = meta.trim().split(' ').firstOrNull()?.toIntOrNull() ?: -1
                        pending = attr.findAll(meta).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    }
                    line.isNotEmpty() && !line.startsWith("#") && pending != null -> {
                        val a = pending!!
                        val type = when (a["type"]?.lowercase()) {
                            "series", "show", "tv" -> MediaType.SERIES
                            "short", "shorts", "clip" -> MediaType.SHORT
                            "live" -> MediaType.LIVE
                            "movie", "film" -> MediaType.MOVIE
                            else -> if (pendingDuration < 0 && a["year"] == null) MediaType.LIVE else MediaType.MOVIE
                        }
                        out += CatalogItem(
                            id = a["tvg-id"]?.takeIf { it.isNotBlank() } ?: line.hashCode().toUInt().toString(16),
                            title = pendingTitle.ifBlank { a["tvg-name"] ?: line.substringAfterLast('/') },
                            overview = a["description"] ?: "",
                            posterUrl = a["tvg-logo"]?.takeIf { it.isNotBlank() },
                            backdropUrl = a["backdrop"]?.takeIf { it.isNotBlank() },
                            year = a["year"]?.toIntOrNull(),
                            genres = a["group-title"]?.split(';', '|')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
                            rating = a["rating"] ?: a["tvg-rating"] ?: a["content-rating"] ?: a["age"],
                            durationMinutes = if (pendingDuration > 0) pendingDuration / 60 else null,
                            type = type,
                            streams = listOf(StreamSource(url = line)),
                        )
                        pending = null
                    }
                }
            }
            return out
        }

        /** The title follows the first comma that is not inside a quoted attribute value. */
        private fun firstUnquotedComma(s: String): Int {
            var inQuotes = false
            var idx = -1
            s.forEachIndexed { i, c ->
                if (c == '"') inQuotes = !inQuotes
                if (c == ',' && !inQuotes) { idx = i; return idx }
            }
            return idx
        }
    }
}
