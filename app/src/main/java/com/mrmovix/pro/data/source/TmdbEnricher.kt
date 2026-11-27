package com.mrmovix.pro.data.source

import android.net.Uri
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.MediaType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Optional TMDB metadata enrichment (posters, overview, score, US certification, adult flag).
 * TMDB is used for metadata only, never as a stream source.
 * Accepts a v3 API key or a v4 read access token.
 */
class TmdbEnricher(
    private val http: OkHttpClient,
    private val json: Json,
    private val key: String,
) {
    private val isBearer = key.length > 40
    private val auth = if (isBearer) mapOf("Authorization" to "Bearer $key") else emptyMap()
    private fun url(path: String, query: String = ""): String {
        val k = if (isBearer) "" else "api_key=$key&"
        return "https://api.themoviedb.org/3$path?$k$query"
    }

    suspend fun enrich(items: List<CatalogItem>): List<CatalogItem> = coroutineScope {
        val gate = Semaphore(4)
        items.map { item ->
            async {
                val needs = (item.type == MediaType.MOVIE) &&
                    (item.posterUrl == null || item.rating.isNullOrBlank() || item.overview.isBlank())
                if (!needs) item else gate.withPermit { runCatching { enrichOne(item) }.getOrDefault(item) }
            }
        }.awaitAll()
    }

    private suspend fun enrichOne(item: CatalogItem): CatalogItem {
        val cacheKey = "${item.title}|${item.year}"
        cache[cacheKey]?.let { return merge(item, it) }
        val yearQ = item.year?.let { "&year=$it" } ?: ""
        val search = json.parseToJsonElement(http.fetch(url("/search/movie", "query=${Uri.encode(item.title)}$yearQ&include_adult=true"), auth)).obj()
        val hit = search?.get("results").arr()?.firstOrNull().obj() ?: return item
        val id = hit.int("id") ?: return item
        var cert: String? = null
        runCatching {
            val rd = json.parseToJsonElement(http.fetch(url("/movie/$id/release_dates"), auth)).obj()
            cert = rd?.get("results").arr().orEmpty().mapNotNull { it.obj() }
                .firstOrNull { it.str("iso_3166_1") == "US" }
                ?.get("release_dates").arr().orEmpty().mapNotNull { it.obj()?.str("certification") }
                .firstOrNull { it.isNotBlank() }
        }
        val meta = Meta(
            tmdbId = id,
            poster = hit.str("poster_path")?.let { "https://image.tmdb.org/t/p/w342$it" },
            backdrop = hit.str("backdrop_path")?.let { "https://image.tmdb.org/t/p/w1280$it" },
            overview = hit.str("overview"),
            score = hit.double("vote_average"),
            adult = (hit["adult"] as? JsonPrimitive)?.booleanOrNull ?: false,
            certification = cert,
        )
        cache[cacheKey] = meta
        return merge(item, meta)
    }

    private fun merge(item: CatalogItem, m: Meta) = item.copy(
        tmdbId = m.tmdbId,
        posterUrl = item.posterUrl ?: m.poster,
        backdropUrl = item.backdropUrl ?: m.backdrop,
        overview = item.overview.ifBlank { m.overview ?: "" },
        score = item.score ?: m.score,
        // Never loosen a rating the source supplied; only fill gaps / tighten via the adult flag.
        rating = item.rating?.takeIf { it.isNotBlank() } ?: m.certification,
        adult = item.adult || m.adult,
    )

    private data class Meta(
        val tmdbId: Int, val poster: String?, val backdrop: String?, val overview: String?,
        val score: Double?, val adult: Boolean, val certification: String?,
    )

    companion object {
        private val cache = ConcurrentHashMap<String, Meta>()
    }
}
