package com.mrmovix.pro.data.repo

import android.content.Context
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.SourceType
import com.mrmovix.pro.data.source.ContentSource
import com.mrmovix.pro.data.source.JellyfinSource
import com.mrmovix.pro.data.source.JsonCatalogSource
import com.mrmovix.pro.data.source.M3uSource
import com.mrmovix.pro.data.source.PlexSource
import com.mrmovix.pro.data.source.SampleCatalogSource
import com.mrmovix.pro.data.source.TmdbEnricher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File

data class CatalogState(
    val items: List<CatalogItem> = emptyList(),
    val loading: Boolean = false,
    val errors: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0,
)

/** Merges every enabled content source into one catalog (unfiltered; filtering happens per ViewingMode). */
class CatalogRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val _state = MutableStateFlow(CatalogState())
    val state: StateFlow<CatalogState> = _state.asStateFlow()
    private val mutex = Mutex()
    private val cacheFile = File(context.filesDir, "catalog_cache.json")
    private val listSer = ListSerializer(CatalogItem.serializer())

    fun find(id: String): CatalogItem? = _state.value.items.firstOrNull { it.id == id }

    fun sourceFor(cfg: SourceConfig): ContentSource = when (cfg.type) {
        SourceType.SAMPLE -> SampleCatalogSource(context, json, cfg)
        SourceType.JSON_CATALOG -> JsonCatalogSource(http, json, cfg)
        SourceType.M3U -> M3uSource(http, cfg)
        SourceType.JELLYFIN -> JellyfinSource(http, json, cfg)
        SourceType.PLEX -> PlexSource(http, json, cfg)
    }

    suspend fun loadCache() = withContext(Dispatchers.IO) {
        if (_state.value.items.isNotEmpty() || !cacheFile.exists()) return@withContext
        runCatching { json.decodeFromString(listSer, cacheFile.readText()) }.getOrNull()?.let { cached ->
            _state.update { if (it.items.isEmpty()) it.copy(items = cached) else it }
        }
    }

    suspend fun refresh() = mutex.withLock {
        _state.update { it.copy(loading = true) }
        withContext(Dispatchers.IO) {
            val configs = settings.sources.first().filter { it.enabled }
            val results = coroutineScope {
                configs.map { cfg -> async { cfg to runCatching { sourceFor(cfg).load() } } }.awaitAll()
            }
            var items = results.flatMap { it.second.getOrDefault(emptyList()) }.distinctBy { it.id }
            val errors = results.filter { it.second.isFailure }
                .associate { (cfg, r) -> cfg.name to (r.exceptionOrNull()?.message ?: "Failed to load") }
            val key = settings.tmdbKey.first()
            if (key.isNotBlank()) items = runCatching { TmdbEnricher(http, json, key).enrich(items) }.getOrDefault(items)
            // Keep showing cached items if everything failed (e.g. offline).
            val finalItems = if (items.isEmpty() && errors.isNotEmpty()) _state.value.items else items
            if (items.isNotEmpty()) runCatching { cacheFile.writeText(json.encodeToString(listSer, items)) }
            _state.value = CatalogState(finalItems, false, errors, System.currentTimeMillis())
        }
    }
}
