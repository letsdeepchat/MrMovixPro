package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.Poster
import com.mrmovix.pro.ui.components.RatingBadge

@Composable
fun DownloadsScreen(vm: MainViewModel, nav: Nav) {
    val list by vm.downloads.collectAsStateWithLifecycle()
    val all by vm.allDownloads.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val repo = vm.graph.downloads
    Scaffold(topBar = { TopAppBar(title = { Text("Downloads") }, actions = { ModeChip(vm) }) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            if (list.isEmpty()) item { EmptyState("No downloads", "Open a title and tap Download to pick a quality and save it for offline viewing.") }
            items(list, key = { it.id }) { e ->
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = e.isCompleted) { nav.play(e.id) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Poster(e.item?.posterUrl, Modifier.width(64.dp).aspectRatio(2f / 3f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.item?.title ?: e.id)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            e.item?.let { RatingBadge(it); Spacer(Modifier.width(6.dp)) }
                            Text("${e.stateLabel} · ${"%.1f".format(e.bytes / 1_048_576f)} MB", style = MaterialTheme.typography.bodySmall)
                        }
                        if (e.state == Download.STATE_DOWNLOADING || e.state == Download.STATE_QUEUED) {
                            LinearProgressIndicator(progress = { (e.percent.coerceAtLeast(0f)) / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                    }
                    when (e.state) {
                        Download.STATE_DOWNLOADING, Download.STATE_QUEUED -> IconButton(onClick = { repo.pause(e.id) }) { Icon(Icons.Default.Pause, "Pause") }
                        Download.STATE_STOPPED, Download.STATE_FAILED -> IconButton(onClick = { repo.resume(e.id) }) { Icon(Icons.Default.PlayArrow, "Resume") }
                        Download.STATE_COMPLETED -> IconButton(onClick = { nav.play(e.id) }) { Icon(Icons.Default.PlayArrow, "Play") }
                    }
                    IconButton(onClick = { repo.remove(e.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
            val hidden = all.size - list.size
            if (hidden > 0) item {
                Text("$hidden download(s) hidden by ${mode.label} mode", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}
