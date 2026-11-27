package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.Poster
import com.mrmovix.pro.ui.components.PosterCard

@Composable
fun GridPage(title: String, items: List<CatalogItem>, nav: Nav, emptyMessage: String, actions: @Composable () -> Unit = {}) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { actions() },
        )
    }) { pad ->
        if (items.isEmpty()) EmptyState("Nothing here", emptyMessage, Modifier.padding(pad))
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { items(items, key = { it.id }) { PosterCard(it, onClick = { nav.details(it.id) }, width = 110) } }
    }
}

@Composable
fun CategoryScreen(vm: MainViewModel, nav: Nav, genre: String) {
    val items by vm.visible.collectAsStateWithLifecycle()
    GridPage(genre, items.filter { genre in it.genres }, nav, "No $genre titles in the current viewing mode.")
}

@Composable
fun FavoritesScreen(vm: MainViewModel, nav: Nav) {
    val favs by vm.favorites.collectAsStateWithLifecycle()
    GridPage("Favorites", favs, nav, "Tap the heart on any title to save it here.")
}

@Composable
fun HistoryScreen(vm: MainViewModel, nav: Nav) {
    val history by vm.history.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Watch history") },
            navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { IconButton(onClick = vm::clearHistory) { Icon(Icons.Default.DeleteSweep, "Clear history") } },
        )
    }) { pad ->
        if (history.isEmpty()) EmptyState("No history", "Titles you watch show up here.", Modifier.padding(pad))
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            items(history, key = { it.itemId }) { h ->
                Row(Modifier.fillMaxWidth().clickable { nav.play(h.itemId) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Poster(h.posterUrl, Modifier.width(100.dp).aspectRatio(16f / 9f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title)
                        LinearProgressIndicator(progress = { h.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    IconButton(onClick = { vm.removeHistory(h.itemId) }) { Icon(Icons.Default.Close, "Remove") }
                }
            }
        }
    }
}
