package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.PosterCard
import com.mrmovix.pro.ui.components.SectionHeader

@Composable
fun SearchScreen(vm: MainViewModel, nav: Nav) {
    val items by vm.visible.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    val q = query.trim().lowercase()
    val results = items.filter { i ->
        (type == null || i.type.name == type) &&
            (q.isEmpty() || i.title.lowercase().contains(q) || i.overview.lowercase().contains(q) ||
                i.genres.any { it.lowercase().contains(q) } || i.cast.any { it.lowercase().contains(q) })
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search titles, genres, cast") },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val types = listOf(null to "All", MediaType.MOVIE.name to "Movies", MediaType.EPISODE.name to "Episodes", MediaType.SERIES.name to "Series", MediaType.SHORT.name to "Shorts", MediaType.LIVE.name to "Live")
            items(types) { (t, label) -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(label) }) }
        }
        if (q.isEmpty() && type == null) {
            SectionHeader("Browse categories")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.flatMap { it.genres }.distinct().sorted().forEach { g ->
                    SuggestionChip(onClick = { nav.category(g) }, label = { Text(g) })
                }
            }
        }
        if (results.isEmpty()) {
            EmptyState("No matches", "Nothing matches in the current viewing mode.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(results, key = { it.id }) { PosterCard(it, onClick = { nav.details(it.id) }, width = 110) }
            }
        }
    }
}
