package com.mrmovix.pro.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.download.PreparedStream
import com.mrmovix.pro.download.QualityOption
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.Poster
import com.mrmovix.pro.ui.components.PosterRow
import com.mrmovix.pro.ui.components.RatingBadge

@Composable
fun DetailsScreen(vm: MainViewModel, nav: Nav, id: String) {
    val visible by vm.visible.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val favIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val downloads by vm.allDownloads.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val item = visible.firstOrNull { it.id == id }
    var showQuality by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        when {
            item == null && (catalog.items.any { it.id == id } || downloads.any { it.id == id }) -> Column(Modifier.fillMaxSize().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Lock, null, Modifier.size(48.dp))
                EmptyState("Not available", "This title is blocked in ${mode.label} mode.")
            }
            item == null -> EmptyState("Not found", "This title is no longer in your catalog.", Modifier.padding(top = 80.dp))
            else -> {
                val dl = downloads.firstOrNull { it.id == item.id }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        AsyncImage(item.backdropUrl ?: item.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
                    }
                    Row(Modifier.padding(horizontal = 16.dp)) {
                        Poster(item.posterUrl, Modifier.width(100.dp).aspectRatio(2f / 3f))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RatingBadge(item)
                                Spacer(Modifier.width(8.dp))
                                Text(listOfNotNull(item.year?.toString(), item.durationMinutes?.let { "${it} min" }, item.score?.let { "★ %.1f".format(it) }).joinToString(" · "))
                            }
                            Text(item.sourceName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                        }
                    }
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { nav.play(item.id) }, enabled = item.streams.isNotEmpty() || dl?.isCompleted == true) {
                            Icon(Icons.Default.PlayArrow, null); Text("Play")
                        }
                        FilledTonalButton(onClick = { if (dl == null) showQuality = true }, enabled = item.streams.isNotEmpty()) {
                            Icon(if (dl?.isCompleted == true) Icons.Default.DownloadDone else Icons.Default.Download, null)
                            Text(" " + (dl?.stateLabel ?: "Download"))
                        }
                        IconButton(onClick = { vm.toggleFavorite(item.id) }) {
                            Icon(if (item.id in favIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            val s = item.preferredStream ?: return@IconButton
                            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(s.url), s.resolvedMimeType ?: "video/*")
                            runCatching { context.startActivity(Intent.createChooser(intent, "Open or cast with")) }
                                .onFailure { Toast.makeText(context, "No app can open this stream", Toast.LENGTH_SHORT).show() }
                        }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in another app / cast") }
                    }
                    if (item.genres.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.genres.forEach { g -> SuggestionChip(onClick = { nav.category(g) }, label = { Text(g) }) }
                    }
                    if (item.overview.isNotBlank()) Text(item.overview, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    if (item.cast.isNotEmpty()) Text("Cast: " + item.cast.joinToString(", "), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                    item.license?.let { Text("License: $it", Modifier.padding(16.dp), style = MaterialTheme.typography.labelSmall) }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    val similar = visible.filter { it.id != item.id && it.genres.any { g -> g in item.genres } }.take(15)
                    PosterRow("More like this", similar, { nav.details(it.id) })
                    Spacer(Modifier.height(32.dp))
                }
                if (showQuality) DownloadQualityDialog(vm, item) { showQuality = false }
            }
        }
        IconButton(onClick = { nav.back() }, modifier = Modifier.padding(8.dp).background(Color.Black.copy(alpha = 0.4f), MaterialTheme.shapes.extraLarge)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
        }
    }
}

/** Lists every quality on offer across the title's streams, then queues the chosen one. */
@Composable
fun DownloadQualityDialog(vm: MainViewModel, item: CatalogItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prepared = remember { mutableStateListOf<PreparedStream>() }
    val errors = remember { mutableStateListOf<String>() }
    var loading by remember { mutableStateOf(true) }
    var chosen by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        for (s in item.streams) {
            runCatching { vm.graph.downloads.prepare(s, item.title) }
                .onSuccess { prepared += it }
                .onFailure { errors += "${s.label}: ${it.message ?: "unavailable"}" }
        }
        loading = false
    }
    DisposableEffect(Unit) { onDispose { if (!chosen) prepared.forEach { it.helper.release() } } }

    fun pick(p: PreparedStream, o: QualityOption) {
        chosen = true
        vm.graph.downloads.start(p, o, item)
        prepared.filter { it !== p }.forEach { it.helper.release() }
        Toast.makeText(context, "Downloading ${item.title} (${o.label})", Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download quality") },
        text = {
            if (loading) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text("Checking available qualities…")
            } else LazyColumn {
                prepared.forEach { p ->
                    items(p.options) { o ->
                        Column(Modifier.fillMaxWidth().clickable { pick(p, o) }.padding(vertical = 10.dp)) {
                            Text(o.label, fontWeight = FontWeight.Bold)
                            Text(o.detail, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
                if (prepared.isEmpty()) item { Text("No downloadable stream found.") }
                items(errors) { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
