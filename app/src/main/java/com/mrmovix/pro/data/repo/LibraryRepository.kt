package com.mrmovix.pro.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mrmovix.pro.data.model.HistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.libraryStore by preferencesDataStore("library")

/** Favorites and watch history (which also drives Continue Watching). */
class LibraryRepository(context: Context, private val json: Json) {
    private val store = context.libraryStore
    private val favKey = stringSetPreferencesKey("favorites")
    private val historyKey = stringPreferencesKey("history")
    private val listSer = ListSerializer(HistoryEntry.serializer())

    val favorites: Flow<Set<String>> = store.data.map { it[favKey] ?: emptySet() }

    val history: Flow<List<HistoryEntry>> = store.data.map { p ->
        p[historyKey]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()
    }

    suspend fun toggleFavorite(id: String) {
        store.edit {
            val cur = it[favKey] ?: emptySet()
            it[favKey] = if (id in cur) cur - id else cur + id
        }
    }

    suspend fun saveProgress(entry: HistoryEntry) {
        store.edit { p ->
            val cur = p[historyKey]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()
            val next = (listOf(entry) + cur.filter { it.itemId != entry.itemId }).take(200)
            p[historyKey] = json.encodeToString(listSer, next)
        }
    }

    suspend fun removeHistory(id: String) {
        store.edit { p ->
            val cur = p[historyKey]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()
            p[historyKey] = json.encodeToString(listSer, cur.filter { it.itemId != id })
        }
    }

    suspend fun clearHistory() { store.edit { it.remove(historyKey) } }
}
