package com.mrmovix.pro.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.HistoryEntry
import com.mrmovix.pro.download.toMediaItem
import com.mrmovix.pro.graph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val id = intent.getStringExtra(EXTRA_ID) ?: return finish()
        val g = graph
        lifecycleScope.launch {
            val mode = g.settings.mode.first()
            g.catalog.loadCache()
            val download = g.downloads.completedDownload(id)
            val item = g.catalog.find(id) ?: g.downloads.find(id)?.item
            if (item == null) { toast("Title not found"); finish(); return@launch }
            // Same filter as every list: a blocked title cannot be played even via history / deep link.
            if (!mode.allows(item)) { toast("Blocked in ${mode.label} mode"); finish(); return@launch }
            val resume = g.library.history.first().firstOrNull { it.itemId == id }?.takeIf { it.inProgress }?.positionMs ?: 0L
            val mediaItem = download?.request?.toMediaItem()
                ?: item.preferredStream?.toMediaItem(item.id, item.title)
            if (mediaItem == null) { toast("No playable stream"); finish(); return@launch }
            setContent {
                MaterialTheme { PlayerScreen(item, mediaItem, isOffline = download != null, resumeMs = resume, onBack = ::finish) }
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_STREAM = "stream"
        fun intent(context: Context, id: String, streamIndex: Int = -1) =
            Intent(context, PlayerActivity::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_STREAM, streamIndex)
    }
}

private data class VideoTrack(val group: Tracks.Group, val index: Int, val height: Int, val bitrate: Int, val selected: Boolean)

@Composable
private fun PlayerScreen(item: CatalogItem, initial: MediaItem, isOffline: Boolean, resumeMs: Long, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val g = context.graph
    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(g.media.playbackFactory))
            .build()
    }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQuality by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var streamIdx by remember { mutableIntStateOf(item.streams.indexOf(item.preferredStream).coerceAtLeast(0)) }
    var mediaItem by remember { mutableStateOf(initial) }

    fun save() {
        val pos = player.currentPosition
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        if (pos <= 0) return
        g.appScope.launch {
            g.library.saveProgress(HistoryEntry(item.id, item.title, item.backdropUrl ?: item.posterUrl, item.minAge, pos, dur, System.currentTimeMillis()))
        }
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onPlayerError(e: PlaybackException) { error = e.errorCodeName + ": " + (e.cause?.message ?: e.message) }
        }
        player.addListener(l)
        onDispose { save(); player.removeListener(l); player.release() }
    }
    LaunchedEffect(mediaItem) {
        val keep = player.currentPosition.takeIf { player.mediaItemCount > 0 } ?: resumeMs
        error = null
        player.setMediaItem(mediaItem, keep)
        player.prepare()
        player.playWhenReady = true
    }
    LaunchedEffect(Unit) { while (true) { delay(10_000); save() } }

    val videoTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { grp ->
        (0 until grp.length).filter { grp.isTrackSupported(it) }.map { i ->
            val f = grp.getTrackFormat(i)
            VideoTrack(grp, i, f.height, f.bitrate, grp.isTrackSelected(i))
        }
    }.sortedByDescending { it.height }
    val isAuto = player.trackSelectionParameters.overrides.keys.none { it.type == C.TRACK_TYPE_VIDEO }
    val currentHeight = videoTracks.firstOrNull { it.selected }?.height

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = {
            PlayerView(it).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player
                keepScreenOn = true
                setShowSubtitleButton(true)
                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controlsVisible = v == View.VISIBLE })
            }
        }, modifier = Modifier.fillMaxSize())

        if (controlsVisible) Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(item.title, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    (if (isOffline) "Offline · " else "") + (if (isAuto) "Auto" else "Fixed") + (currentHeight?.let { " · ${it}p" } ?: ""),
                    color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = { showSpeed = true }) { Icon(Icons.Default.Speed, "Speed", tint = Color.White) }
            IconButton(onClick = { showQuality = true }) { Icon(Icons.Default.HighQuality, "Quality", tint = Color.White) }
        }
        error?.let {
            Text("Playback error: $it", color = Color.White, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.7f)).padding(16.dp))
        }
    }

    if (showQuality) AlertDialog(
        onDismissRequest = { showQuality = false },
        title = { Text("Quality") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                QualityRow("Auto", "Adapts to your connection", isAuto) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
                    showQuality = false
                }
                videoTracks.distinctBy { it.height to it.bitrate }.forEach { t ->
                    QualityRow(
                        if (t.height > 0) "${t.height}p" else "Track ${t.index + 1}",
                        if (t.bitrate > 0) String.format("%.1f Mbps", t.bitrate / 1_000_000f) else "",
                        !isAuto && t.selected,
                    ) {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index)).build()
                        showQuality = false
                    }
                }
                if (videoTracks.size <= 1) Text("This stream offers a single quality.", style = MaterialTheme.typography.bodySmall)
                if (!isOffline && item.streams.size > 1) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Source", style = MaterialTheme.typography.labelLarge)
                    item.streams.forEachIndexed { i, s ->
                        QualityRow(s.label, if (s.isAdaptive) "Adaptive stream" else "Single file", i == streamIdx) {
                            streamIdx = i
                            mediaItem = s.toMediaItem(item.id, item.title)
                            showQuality = false
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showQuality = false }) { Text("Close") } },
    )

    if (showSpeed) AlertDialog(
        onDismissRequest = { showSpeed = false },
        title = { Text("Playback speed") },
        text = {
            Column {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                    QualityRow("${s}x", "", player.playbackParameters.speed == s) { player.setPlaybackSpeed(s); showSpeed = false }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("Close") } },
    )
}

@Composable
private fun QualityRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        if (selected) Icon(Icons.Default.Check, null)
    }
}
