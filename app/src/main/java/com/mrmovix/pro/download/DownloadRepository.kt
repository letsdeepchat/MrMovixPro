package com.mrmovix.pro.download

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.StreamSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DownloadEntry(
    val id: String,
    val item: CatalogItem?,
    val state: Int,
    val percent: Float,
    val bytes: Long,
    val download: Download,
) {
    val isCompleted get() = state == Download.STATE_COMPLETED
    val stateLabel: String
        get() = when (state) {
            Download.STATE_QUEUED -> "Queued"
            Download.STATE_DOWNLOADING -> if (percent >= 0) "Downloading ${percent.toInt()}%" else "Downloading"
            Download.STATE_COMPLETED -> "Downloaded"
            Download.STATE_FAILED -> "Failed"
            Download.STATE_STOPPED -> "Paused"
            Download.STATE_REMOVING -> "Removing"
            Download.STATE_RESTARTING -> "Restarting"
            else -> ""
        }
}

/** A quality the user can pick before downloading. */
data class QualityOption(
    val label: String,
    val detail: String,
    val stream: StreamSource,
    val height: Int = 0,
    val bitrate: Int = 0,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
)

class PreparedStream(val stream: StreamSource, val helper: DownloadHelper, val options: List<QualityOption>)

class DownloadRepository(
    private val context: Context,
    private val media: MediaDeps,
    private val json: Json,
    private val scope: CoroutineScope,
) {
    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    init {
        media.downloadManager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) = reload()
            override fun onDownloadRemoved(m: DownloadManager, d: Download) = reload()
            override fun onInitialized(m: DownloadManager) = reload()
        })
        reload()
        scope.launch {
            while (true) {
                delay(1000)
                if (_entries.value.any { it.state == Download.STATE_DOWNLOADING }) reload()
            }
        }
    }

    fun reload() {
        scope.launch(Dispatchers.Main) {
            // DownloadManager state must be read on the thread that created it (main).
            val live = media.downloadManager.currentDownloads.associateBy { it.request.id }
            val list = withContext(Dispatchers.IO) { readIndex() }
            _entries.value = list.map { e ->
                live[e.id]?.let { d -> e.copy(state = d.state, percent = d.percentDownloaded, bytes = d.bytesDownloaded, download = d) } ?: e
            }.sortedByDescending { it.download.updateTimeMs }
        }
    }

    private fun readIndex(): List<DownloadEntry> {
            val list = mutableListOf<DownloadEntry>()
            runCatching {
                media.downloadManager.downloadIndex.getDownloads().use { c ->
                    while (c.moveToNext()) {
                        val d = c.download
                        val item = runCatching {
                            json.decodeFromString(CatalogItem.serializer(), String(d.request.data, Charsets.UTF_8))
                        }.getOrNull()
                        list += DownloadEntry(d.request.id, item, d.state, d.percentDownloaded, d.bytesDownloaded, d)
                    }
                }
            }
            return list
    }

    fun find(id: String): DownloadEntry? = _entries.value.firstOrNull { it.id == id }

    fun completedDownload(id: String): Download? =
        runCatching { media.downloadManager.downloadIndex.getDownload(id) }.getOrNull()?.takeIf { it.state == Download.STATE_COMPLETED }

    /** Inspects a stream (HLS / DASH manifests list their renditions) and returns the qualities on offer. */
    suspend fun prepare(stream: StreamSource, title: String): PreparedStream = withContext(Dispatchers.Main) {
        val helper = DownloadHelper.forMediaItem(
            context,
            stream.toMediaItem(stream.url, title),
            DefaultRenderersFactory(context),
            media.httpFactory,
        )
        suspendCancellableCoroutine { cont ->
            helper.prepare(object : DownloadHelper.Callback {
                override fun onPrepared(h: DownloadHelper) { if (cont.isActive) cont.resume(Unit) }
                override fun onPrepareError(h: DownloadHelper, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
            })
            cont.invokeOnCancellation { helper.release() }
        }
        val options = mutableListOf<QualityOption>()
        if (helper.periodCount > 0) {
            helper.getTracks(0).groups.forEachIndexed { gi, g ->
                if (g.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
                for (ti in 0 until g.length) {
                    if (!g.isTrackSupported(ti)) continue
                    val f = g.getTrackFormat(ti)
                    val h = if (f.height > 0) f.height else 0
                    options += QualityOption(
                        label = if (h > 0) "${h}p" else "Track ${ti + 1}",
                        detail = buildString {
                            if (f.bitrate > 0) append(String.format("%.1f Mbps", f.bitrate / 1_000_000f))
                            append(" · ${stream.label}")
                        },
                        stream = stream, height = h, bitrate = f.bitrate, groupIndex = gi, trackIndex = ti,
                    )
                }
            }
        }
        val deduped = options.sortedWith(compareByDescending<QualityOption> { it.height }.thenByDescending { it.bitrate })
            .distinctBy { it.height to (it.bitrate / 250_000) }
        PreparedStream(
            stream, helper,
            deduped.ifEmpty { listOf(QualityOption(label = stream.label, detail = "Original quality", stream = stream)) },
        )
    }

    /** Queues a download of [item] at the chosen quality. Item metadata travels with the download for offline filtering. */
    fun start(prepared: PreparedStream, option: QualityOption, item: CatalogItem) {
        val helper = prepared.helper
        if (option.trackIndex >= 0 && helper.periodCount > 0) {
            for (p in 0 until helper.periodCount) {
                val groups = helper.getTracks(p).groups
                val group = groups.getOrNull(option.groupIndex)?.takeIf { it.type == C.TRACK_TYPE_VIDEO }
                    ?: groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                val params = DownloadHelper.getDefaultTrackSelectorParameters(context).buildUpon()
                if (group != null) {
                    val idx = (0 until group.length).firstOrNull { group.getTrackFormat(it).height == option.height && group.getTrackFormat(it).bitrate == option.bitrate }
                        ?: (0 until group.length).firstOrNull { group.getTrackFormat(it).height == option.height }
                        ?: option.trackIndex.coerceAtMost(group.length - 1)
                    params.addOverride(TrackSelectionOverride(group.mediaTrackGroup, idx))
                } else if (option.height > 0) {
                    params.setMaxVideoSize(Int.MAX_VALUE, option.height)
                }
                helper.clearTrackSelections(p)
                helper.addTrackSelection(p, params.build())
            }
        }
        val meta = item.copy(streams = listOf(prepared.stream))
        val request = helper.getDownloadRequest(item.id, json.encodeToString(CatalogItem.serializer(), meta).toByteArray(Charsets.UTF_8))
        DownloadService.sendAddDownload(context, MrDownloadService::class.java, request, false)
        helper.release()
    }

    fun remove(id: String) = DownloadService.sendRemoveDownload(context, MrDownloadService::class.java, id, false)
    fun pause(id: String) = DownloadService.sendSetStopReason(context, MrDownloadService::class.java, id, 1, false)
    fun resume(id: String) = DownloadService.sendSetStopReason(context, MrDownloadService::class.java, id, Download.STOP_REASON_NONE, false)
}
