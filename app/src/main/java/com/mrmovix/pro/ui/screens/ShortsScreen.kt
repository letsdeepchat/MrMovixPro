package com.mrmovix.pro.ui.screens

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mrmovix.pro.download.toMediaItem
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.EmptyState
import com.mrmovix.pro.ui.components.RatingBadge

/** Vertical swipe feed of short videos (items typed "short"), filtered like everything else. */
@Composable
fun ShortsScreen(vm: MainViewModel, nav: Nav) {
    val shorts by vm.shorts.collectAsStateWithLifecycle()
    val favIds by vm.favoriteIds.collectAsStateWithLifecycle()
    if (shorts.isEmpty()) {
        EmptyState("No shorts", "Short videos from your sources appear here (items with type \"short\").", Modifier.padding(top = 80.dp))
        return
    }
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(vm.graph.media.playbackFactory))
            .build().apply { repeatMode = Player.REPEAT_MODE_ONE }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(Unit) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); player.release() }
    }
    val pager = rememberPagerState { shorts.size }
    val current = shorts.getOrNull(pager.currentPage)
    LaunchedEffect(current?.id) {
        val c = current ?: return@LaunchedEffect
        val s = c.preferredStream ?: return@LaunchedEffect
        player.setMediaItem(s.toMediaItem(c.id, c.title))
        player.prepare()
        player.play()
    }
    VerticalPager(state = pager, modifier = Modifier.fillMaxSize().background(Color.Black)) { page ->
        val item = shorts[page]
        Box(Modifier.fillMaxSize().clickable { if (player.isPlaying) player.pause() else player.play() }) {
            if (page == pager.currentPage) {
                AndroidView(factory = {
                    PlayerView(it).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                }, modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(item.backdropUrl ?: item.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RatingBadge(item); Spacer(Modifier.width(8.dp))
                    Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                if (item.overview.isNotBlank()) Text(item.overview, color = Color.White.copy(alpha = 0.8f), maxLines = 2, style = MaterialTheme.typography.bodySmall)
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(8.dp)) {
                IconButton(onClick = { vm.toggleFavorite(item.id) }) {
                    Icon(if (item.id in favIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = Color.White)
                }
                IconButton(onClick = { nav.details(item.id) }) { Icon(Icons.Default.Info, "Details", tint = Color.White) }
            }
        }
    }
}
