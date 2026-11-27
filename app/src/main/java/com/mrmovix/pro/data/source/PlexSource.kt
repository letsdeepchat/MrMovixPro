package com.mrmovix.pro.data.source

import android.net.Uri
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.StreamSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient

/** Your own Plex Media Server, authenticated with an X-Plex-Token. Uses Plex's contentRating. */
class PlexSource(
    private val http: OkHttpClient,
    private val json: Json,
    override val config: SourceConfig,
) : ContentSource {
    private val base get() = config.url.trimEnd('/')
    private val headers get() = mapOf("Accept" to "application/json", "X-Plex-Token" to config.token)

    override suspend fun load(): List<CatalogItem> {
        val sections = container(http.fetch("$base/library/sections", headers))?.get("Directory").arr().orEmpty()
            .mapNotNull { it.obj() }
        val out = mutableListOf<CatalogItem>()
        for (s in sections) {
            val key = s.str("key") ?: continue
            val url = when (s.str("type")) {
                "movie" -> "$base/library/sections/$key/all"
                "show" -> "$base/library/sections/$key/all?type=4"
                else -> continue
            }
            val items = container(http.fetch(url, headers))?.get("Metadata").arr().orEmpty().mapNotNull { it.obj() }
            items.mapNotNullTo(out) { toItem(it) }
        }
        return out.tagWith(config)
    }

    private fun container(text: String): JsonObject? = json.parseToJsonElement(text).obj()?.get("MediaContainer").obj()

    private fun img(path: String?): String? = path?.let { "$base$it?X-Plex-Token=${config.token}" }

    private fun toItem(m: JsonObject): CatalogItem? {
        val ratingKey = m.str("ratingKey") ?: return null
        val isEpisode = m.str("type") == "episode"
        val partKey = m["Media"].arr()?.firstOrNull().obj()?.get("Part").arr()?.firstOrNull().obj()?.str("key")
        val path = Uri.encode("/library/metadata/$ratingKey")
        val hls = "$base/video/:/transcode/universal/start.m3u8?path=$path&protocol=hls&directPlay=0&directStream=1" +
            "&X-Plex-Token=${config.token}&X-Plex-Client-Identifier=mrmovixpro-android&X-Plex-Product=MrMovixPro&X-Plex-Platform=Android"
        val streams = buildList {
            add(StreamSource(hls, "Adaptive (HLS)", StreamSource.MIME_HLS))
            partKey?.let { add(StreamSource("$base$it?X-Plex-Token=${config.token}", "Original file")) }
        }
        return CatalogItem(
            id = ratingKey,
            title = if (isEpisode) listOfNotNull(m.str("grandparentTitle"), m.str("title")).joinToString(" · ") else m.str("title") ?: "Untitled",
            overview = m.str("summary") ?: "",
            posterUrl = img(m.str("thumb") ?: m.str("grandparentThumb")),
            backdropUrl = img(m.str("art") ?: m.str("grandparentArt")),
            year = m.int("year"),
            genres = m["Genre"].arr().orEmpty().mapNotNull { it.obj()?.str("tag") },
            rating = m.str("contentRating"),
            durationMinutes = m.long("duration")?.let { (it / 60_000).toInt() },
            type = if (isEpisode) MediaType.EPISODE else MediaType.MOVIE,
            cast = m["Role"].arr().orEmpty().mapNotNull { it.obj()?.str("tag") },
            score = m.double("audienceRating") ?: m.double("rating"),
            streams = streams,
        )
    }
}
