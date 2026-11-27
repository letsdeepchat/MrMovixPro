package com.mrmovix.pro.data.source

import com.mrmovix.pro.data.model.CatalogFile
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.SourceConfig
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * A JSON catalog hosted anywhere you control. Accepts either
 * `{"name": "...", "items": [ ... ]}` or a bare array of items (same fields as sample_catalog.json).
 */
class JsonCatalogSource(
    private val http: OkHttpClient,
    private val json: Json,
    override val config: SourceConfig,
) : ContentSource {
    override suspend fun load(): List<CatalogItem> {
        val headers = if (config.token.isNotBlank()) mapOf("Authorization" to "Bearer ${config.token}") else emptyMap()
        val text = http.fetch(config.url, headers).trim()
        val items = if (text.startsWith("[")) {
            json.decodeFromString(ListSerializer(CatalogItem.serializer()), text)
        } else {
            json.decodeFromString(CatalogFile.serializer(), text).items
        }
        return items.tagWith(config)
    }
}
