package com.mrmovix.pro.data.source

import android.content.Context
import com.mrmovix.pro.data.model.CatalogFile
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.SourceConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Bundled catalog of public-domain / Creative Commons titles so the app works out of the box. */
class SampleCatalogSource(
    private val context: Context,
    private val json: Json,
    override val config: SourceConfig,
) : ContentSource {
    override suspend fun load(): List<CatalogItem> = withContext(Dispatchers.IO) {
        val text = context.assets.open("sample_catalog.json").bufferedReader().use { it.readText() }
        json.decodeFromString(CatalogFile.serializer(), text).items.tagWith(config)
    }
}
