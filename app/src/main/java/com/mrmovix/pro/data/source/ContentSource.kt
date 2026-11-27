package com.mrmovix.pro.data.source

import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.SourceConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.io.IOException

/** Anything that can produce catalog items: a media server, a playlist, a JSON file, ... */
interface ContentSource {
    val config: SourceConfig
    suspend fun load(): List<CatalogItem>
}

/** Namespaces ids per source and applies the source's default rating to unrated items. */
internal fun List<CatalogItem>.tagWith(cfg: SourceConfig): List<CatalogItem> = map {
    it.copy(
        id = "${cfg.id}:${it.id}",
        sourceId = cfg.id,
        sourceName = cfg.name,
        rating = it.rating?.takeIf { r -> r.isNotBlank() } ?: cfg.defaultRating?.takeIf { r -> r.isNotBlank() },
    )
}

internal suspend fun OkHttpClient.fetch(
    url: String,
    headers: Map<String, String> = emptyMap(),
    post: RequestBody? = null,
): String = withContext(Dispatchers.IO) {
    val builder = Request.Builder().url(url)
    headers.forEach { (k, v) -> builder.header(k, v) }
    if (post != null) builder.post(post)
    newCall(builder.build()).execute().use { resp ->
        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} from ${resp.request.url.host}")
        resp.body?.string() ?: ""
    }
}

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray
internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.int(key: String): Int? = str(key)?.toDoubleOrNull()?.toInt()
internal fun JsonObject.long(key: String): Long? = str(key)?.toDoubleOrNull()?.toLong()
internal fun JsonObject.double(key: String): Double? = str(key)?.toDoubleOrNull()
