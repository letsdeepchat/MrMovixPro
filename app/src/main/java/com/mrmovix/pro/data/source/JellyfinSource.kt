package com.mrmovix.pro.data.source

import android.net.Uri
import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.StreamSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

/** Your own Jellyfin (or Emby-compatible) server. Uses the server's OfficialRating for filtering. */
class JellyfinSource(
    private val http: OkHttpClient,
    private val json: Json,
    override val config: SourceConfig,
) : ContentSource {
    private val base get() = config.url.trimEnd('/')

    override suspend fun load(): List<CatalogItem> {
        val q = "Recursive=true&IncludeItemTypes=Movie,Episode,Video&Fields=Overview,Genres,OfficialRating,ProductionYear,People,RunTimeTicks,CommunityRating&Limit=1000&SortBy=DateCreated&SortOrder=Descending"
        val text = http.fetch("$base/Users/${config.userId}/Items?$q", mapOf("X-Emby-Token" to config.token))
        val root = json.parseToJsonElement(text).obj() ?: return emptyList()
        return root["Items"].arr().orEmpty().mapNotNull { el ->
            val o = el.obj() ?: return@mapNotNull null
            val id = o.str("Id") ?: return@mapNotNull null
            val kind = o.str("Type")
            val title = if (kind == "Episode") {
                listOfNotNull(o.str("SeriesName"), o.str("Name")).joinToString(" · ")
            } else o.str("Name") ?: "Untitled"
            CatalogItem(
                id = id,
                title = title,
                overview = o.str("Overview") ?: "",
                posterUrl = "$base/Items/$id/Images/Primary?maxHeight=480&api_key=${config.token}",
                backdropUrl = "$base/Items/$id/Images/Backdrop?maxWidth=1280&api_key=${config.token}",
                year = o.int("ProductionYear"),
                genres = o["Genres"].arr().orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content },
                rating = o.str("OfficialRating"),
                durationMinutes = o.long("RunTimeTicks")?.let { (it / 600_000_000L).toInt() },
                type = when (kind) { "Episode" -> MediaType.EPISODE; "Video" -> MediaType.SHORT; else -> MediaType.MOVIE },
                cast = o["People"].arr().orEmpty().mapNotNull { it.obj()?.str("Name") }.take(10),
                score = o.double("CommunityRating"),
                streams = listOf(
                    StreamSource(
                        url = "$base/Videos/$id/master.m3u8?api_key=${config.token}&MediaSourceId=$id&VideoCodec=h264&AudioCodec=aac&TranscodingMaxAudioChannels=2",
                        label = "Adaptive (HLS)",
                        mimeType = StreamSource.MIME_HLS,
                    ),
                    StreamSource(url = "$base/Videos/$id/stream?static=true&api_key=${config.token}", label = "Original file"),
                ),
            )
        }.tagWith(config)
    }

    companion object {
        data class Login(val token: String, val userId: String)

        /** Username/password login. Only the resulting access token is stored, never the password. */
        suspend fun login(http: OkHttpClient, json: Json, serverUrl: String, user: String, password: String): Login {
            val body = buildJsonObject { put("Username", user); put("Pw", password) }.toString()
            val auth = "MediaBrowser Client=\"MrMovixPro\", Device=\"Android\", DeviceId=\"${UUID.randomUUID()}\", Version=\"1.0.0\""
            val text = http.fetch(
                "${serverUrl.trimEnd('/')}/Users/AuthenticateByName",
                headers = mapOf("X-Emby-Authorization" to auth, "Authorization" to auth),
                post = body.toRequestBody("application/json".toMediaType()),
            )
            val o = json.parseToJsonElement(text).obj() ?: error("Unexpected server response")
            val token = o.str("AccessToken") ?: error("No access token returned")
            val userId = o["User"].obj()?.str("Id") ?: error("No user id returned")
            return Login(token, userId)
        }

        fun encode(s: String): String = Uri.encode(s)
    }
}
