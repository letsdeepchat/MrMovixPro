package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.PosterRow
import com.mrmovix.pro.ui.components.ProgressPoster
import com.mrmovix.pro.ui.components.RatingBadge
import com.mrmovix.pro.ui.components.SectionHeader

@Composable
fun ModeChip(vm: MainViewModel) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    if (mode.kidsMode || mode.adultEnabled) {
        AssistChip(
            onClick = {},
            label = { Text(if (mode.kidsMode) "Kids" else "18+ on") },
            leadingIcon = { if (mode.kidsMode) Icon(Icons.Default.ChildCare, null) },
        )
    }
}

@Composable
fun HomeScreen(vm: MainViewModel, nav: Nav) {
    val items by vm.visible.collectAsStateWithLifecycle()
    val state by vm.catalog.collectAsStateWithLifecycle()
    val cont by vm.continueWatching.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCount.collectAsStateWithLifecycle()

    Scaffold(topBar = {
        CenterAlignedTopAppBar(
            title = { Text("MrMovixPro", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary) },
            navigationIcon = { Box(Modifier.padding(start = 8.dp)) { ModeChip(vm) } },
            actions = { IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, "Refresh") } },
        )
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (items.isEmpty() && !state.loading) {
                item {
                    EmptyState(
                        if (mode.kidsMode) "Nothing for Kids mode yet" else "No titles yet",
                        if (mode.kidsMode) "Only rated titles up to age ${mode.kidsMaxAge} appear in Kids mode. A parent can add kid-friendly sources from Profile after unlocking."
                        else "Add a content source in Profile › Content sources, then pull refresh.",
                    )
                }
            }
            val hero = items.firstOrNull { it.backdropUrl != null && it.type != MediaType.SHORT } ?: items.firstOrNull()
            if (hero != null) item {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clickable { nav.details(hero.id) }) {
                    AsyncImage(hero.backdropUrl ?: hero.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(hero.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RatingBadge(hero)
                            Spacer(Modifier.width(8.dp))
                            Text(listOfNotNull(hero.year?.toString(), hero.genres.take(2).joinToString(" · ").ifBlank { null }).joinToString(" · "))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { nav.play(hero.id) }) { Icon(Icons.Default.PlayArrow, null); Text("Play") }
                            OutlinedButton(onClick = { nav.details(hero.id) }) { Icon(Icons.Default.Info, null); Text(" Details") }
                        }
                    }
                }
            }
            if (cont.isNotEmpty()) item {
                SectionHeader("Continue watching", "History") { nav.route("history") }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(cont, key = { it.itemId }) { h -> ProgressPoster(h.title, h.posterUrl, h.progress) { nav.play(h.itemId) } }
                }
            }
            val genres = items.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
            if (genres.isNotEmpty()) item {
                SectionHeader("Categories")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { g -> SuggestionChip(onClick = { nav.category(g) }, label = { Text(g) }) }
                }
            }
            item { PosterRow("My favorites", favs, { nav.details(it.id) }, "All") { nav.route("favorites") } }
            item { PosterRow("Recently added", items.filter { it.type != MediaType.SHORT }.take(20), { nav.details(it.id) }) }
            item { PosterRow("Top rated", items.filter { it.score != null }.sortedByDescending { it.score }.take(20), { nav.details(it.id) }) }
            items(genres.take(8), key = { "g-$it" }) { g ->
                PosterRow(g, items.filter { g in it.genres }, { nav.details(it.id) }, "See all") { nav.category(g) }
            }
            if (hidden > 0) item {
                Text(
                    "$hidden title(s) hidden by ${mode.label} mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.padding(16.dp),
                )
            }
            state.errors.forEach { (name, err) ->
                item { Text("⚠ $name: $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 16.dp)) }
            }
        }
    }
}
