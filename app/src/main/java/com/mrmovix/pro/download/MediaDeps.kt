package com.mrmovix.pro.download

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.DownloadManager
import com.mrmovix.pro.data.model.StreamSource
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.Executors

/** Shared Media3 plumbing: one download cache + manager for the whole app. */
class MediaDeps(context: Context, http: OkHttpClient) {
    private val app = context.applicationContext
    val databaseProvider = StandaloneDatabaseProvider(app)
    val downloadCache = SimpleCache(
        File(app.getExternalFilesDir(null) ?: app.filesDir, "downloads"),
        NoOpCacheEvictor(),
        databaseProvider,
    )
    val httpFactory: DataSource.Factory = OkHttpDataSource.Factory(http).setUserAgent("MrMovixPro/1.0 (Android)")

    /** Reads downloaded data from the cache first, streams the rest. Never writes while streaming. */
    val playbackFactory: DataSource.Factory = CacheDataSource.Factory()
        .setCache(downloadCache)
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(app, httpFactory))
        .setCacheWriteDataSinkFactory(null)

    val downloadManager = DownloadManager(app, databaseProvider, downloadCache, httpFactory, Executors.newFixedThreadPool(4)).apply {
        maxParallelDownloads = 2
    }
}

fun StreamSource.toMediaItem(id: String, title: String): MediaItem = MediaItem.Builder()
    .setUri(url)
    .setMediaId(id)
    .apply { resolvedMimeType?.let { setMimeType(it) } }
    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(title).build())
    .build()
