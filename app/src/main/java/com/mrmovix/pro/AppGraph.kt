package com.mrmovix.pro

import android.app.Application
import android.content.Context
import com.mrmovix.pro.data.repo.CatalogRepository
import com.mrmovix.pro.data.repo.LibraryRepository
import com.mrmovix.pro.data.repo.SettingsRepository
import com.mrmovix.pro.download.DownloadRepository
import com.mrmovix.pro.download.MediaDeps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Minimal manual dependency graph. */
class AppGraph(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    val settings = SettingsRepository(app, json)
    val library = LibraryRepository(app, json)
    val catalog = CatalogRepository(app, settings, http, json)
    val media = MediaDeps(app, http)
    val downloads = DownloadRepository(app, media, json, appScope)
}

class MrMovixApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.appScope.launch {
            graph.catalog.loadCache()
            graph.catalog.refresh()
        }
    }
}

val Context.graph: AppGraph get() = (applicationContext as MrMovixApp).graph
