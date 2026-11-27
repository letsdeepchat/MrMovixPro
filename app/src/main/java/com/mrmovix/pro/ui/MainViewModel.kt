package com.mrmovix.pro.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrmovix.pro.AppGraph
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.HistoryEntry
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.ViewingMode
import com.mrmovix.pro.data.repo.CatalogState
import com.mrmovix.pro.data.repo.PinResult
import com.mrmovix.pro.download.DownloadEntry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Single source of truth for the UI. Every list the screens show is derived here through
 * [ViewingMode.allows], so Kids/Adult filtering is applied identically everywhere.
 */
class MainViewModel(val graph: AppGraph) : ViewModel() {
    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val mode: StateFlow<ViewingMode> = graph.settings.mode.state(ViewingMode())
    val hasPin: StateFlow<Boolean> = graph.settings.hasPin.state(false)
    val catalog: StateFlow<CatalogState> = graph.catalog.state
    val sources: StateFlow<List<SourceConfig>> = graph.settings.sources.state(emptyList())
    val tmdbKey: StateFlow<String> = graph.settings.tmdbKey.state("")

    /** All titles allowed by the current mode. */
    val visible: StateFlow<List<CatalogItem>> =
        combine(graph.catalog.state, mode) { s, m -> s.items.filter(m::allows) }.state(emptyList())

    /** How many catalog titles the current mode hides (shown so the filter is transparent). */
    val hiddenCount: StateFlow<Int> =
        combine(graph.catalog.state, visible) { s, v -> s.items.size - v.size }.state(0)

    val favoriteIds: StateFlow<Set<String>> = graph.library.favorites.state(emptySet())

    val favorites: StateFlow<List<CatalogItem>> =
        combine(visible, favoriteIds) { items, ids -> items.filter { it.id in ids } }.state(emptyList())

    val history: StateFlow<List<HistoryEntry>> =
        combine(graph.library.history, mode) { h, m -> h.filter { m.allowsAge(it.minAge) } }.state(emptyList())

    val continueWatching: StateFlow<List<HistoryEntry>> =
        combine(history, visible) { h, v ->
            val ids = v.map { it.id }.toSet()
            // If the catalog hasn't loaded yet, fall back to the rating snapshot stored with the entry.
            h.filter { it.inProgress && (ids.isEmpty() || it.itemId in ids || graph.downloads.find(it.itemId) != null) }
        }.state(emptyList())

    val allDownloads: StateFlow<List<DownloadEntry>> = graph.downloads.entries

    val downloads: StateFlow<List<DownloadEntry>> =
        combine(graph.downloads.entries, mode) { list, m ->
            list.filter { e -> e.item?.let(m::allows) ?: !m.kidsMode }
        }.state(emptyList())

    val shorts: StateFlow<List<CatalogItem>> =
        combine(visible, mode) { v, _ -> v.filter { it.type == MediaType.SHORT && it.streams.isNotEmpty() } }.state(emptyList())

    fun isAllowed(item: CatalogItem): Boolean = mode.value.allows(item)

    fun refresh() { viewModelScope.launch { graph.catalog.refresh() } }

    fun toggleFavorite(id: String) { viewModelScope.launch { graph.library.toggleFavorite(id) } }

    fun clearHistory() { viewModelScope.launch { graph.library.clearHistory() } }
    fun removeHistory(id: String) { viewModelScope.launch { graph.library.removeHistory(id) } }

    // ---- Mode changes (PIN-gated in SettingsRepository) ----
    suspend fun createPin(pin: String) = graph.settings.createPin(pin)
    suspend fun changePin(old: String, new: String) = graph.settings.changePin(old, new)
    suspend fun verifyPin(pin: String) = graph.settings.verifyPin(pin)
    suspend fun enableKids() = graph.settings.enableKidsMode()
    suspend fun disableKids(pin: String) = graph.settings.disableKidsMode(pin)
    suspend fun enableAdult(pin: String) = graph.settings.enableAdult(pin)
    fun disableAdult() { viewModelScope.launch { graph.settings.disableAdult() } }
    suspend fun setKidsMaxAge(age: Int, pin: String?) = graph.settings.setKidsMaxAge(age, pin)
    fun setHideUnrated(v: Boolean) { viewModelScope.launch { graph.settings.setHideUnrated(v) } }

    // ---- Sources (locked while in Kids mode) ----
    fun saveSources(list: List<SourceConfig>) {
        viewModelScope.launch {
            if (graph.settings.mode.first().kidsMode) return@launch
            graph.settings.saveSources(list)
            graph.catalog.refresh()
        }
    }

    fun setTmdbKey(key: String) {
        viewModelScope.launch {
            if (graph.settings.mode.first().kidsMode) return@launch
            graph.settings.setTmdbKey(key)
            graph.catalog.refresh()
        }
    }

    companion object {
        fun pinMessage(r: PinResult): String? = r.message
    }
}
