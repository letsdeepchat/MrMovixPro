package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.SourceType
import com.mrmovix.pro.data.source.JellyfinSource
import com.mrmovix.pro.ui.MainViewModel
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun SourcesScreen(vm: MainViewModel, nav: Nav) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val state by vm.catalog.collectAsStateWithLifecycle()
    val tmdb by vm.tmdbKey.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var tmdbField by remember(tmdb) { mutableStateOf(tmdb) }

    // Hard lock: this screen is unreachable from the UI in Kids mode, and bails out if opened anyway.
    LaunchedEffect(mode.kidsMode) { if (mode.kidsMode) nav.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Content sources") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, "Refresh") } },
            )
        },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add source") }) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(sources, key = { it.id }) { s ->
                ListItem(
                    headlineContent = { Text(s.name) },
                    supportingContent = {
                        Column {
                            Text("${s.type.label} ${s.url.take(60)}")
                            state.errors[s.name]?.let { Text("⚠ $it", color = MaterialTheme.colorScheme.error) }
                        }
                    },
                    trailingContent = {
                        androidx.compose.foundation.layout.Row {
                            Switch(checked = s.enabled, onCheckedChange = { on -> vm.saveSources(sources.map { if (it.id == s.id) it.copy(enabled = on) else it }) })
                            IconButton(onClick = { vm.saveSources(sources.filter { it.id != s.id }) }) { Icon(Icons.Default.Delete, "Remove") }
                        }
                    },
                )
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("TMDB metadata (optional)", style = MaterialTheme.typography.titleSmall)
                    Text("Adds posters, overviews and US certifications to titles that lack them. Metadata only, never streams.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(tmdbField, { tmdbField = it }, label = { Text("TMDB API key or read token") }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
                    Button(onClick = { vm.setTmdbKey(tmdbField) }, Modifier.padding(top = 8.dp)) { Text("Save key") }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Only add sources you own or have rights to: your own Jellyfin/Plex server, your own JSON catalog or M3U playlist, or public-domain / Creative Commons collections. Titles without a rating are treated as Unrated and hidden in Kids mode; set a default rating per source if you know its content.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
    if (adding) AddSourceDialog(vm, onDismiss = { adding = false }) { cfg -> vm.saveSources(sources + cfg); adding = false }
}

val SourceType.label: String
    get() = when (this) {
        SourceType.SAMPLE -> "Built-in sample"
        SourceType.JSON_CATALOG -> "JSON catalog"
        SourceType.M3U -> "M3U playlist"
        SourceType.JELLYFIN -> "Jellyfin"
        SourceType.PLEX -> "Plex"
    }

@Composable
private fun AddSourceDialog(vm: MainViewModel, onDismiss: () -> Unit, onAdd: (SourceConfig) -> Unit) {
    var type by remember { mutableStateOf(SourceType.JSON_CATALOG) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var userId by remember { mutableStateOf("") }
    var defaultRating by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add content source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(SourceType.JSON_CATALOG, SourceType.M3U, SourceType.JELLYFIN, SourceType.PLEX, SourceType.SAMPLE)) { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                if (type != SourceType.SAMPLE) OutlinedTextField(url, { url = it.trim() }, label = {
                    Text(when (type) { SourceType.JELLYFIN, SourceType.PLEX -> "Server URL (http://192.168.1.10:8096)"; else -> "URL of the file" })
                }, singleLine = true)
                when (type) {
                    SourceType.JELLYFIN -> {
                        Text("Sign in with a username + password, or paste an API key and user id.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
                        OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                        OutlinedTextField(token, { token = it.trim() }, label = { Text("…or API key") }, singleLine = true)
                        OutlinedTextField(userId, { userId = it.trim() }, label = { Text("User id (with API key)") }, singleLine = true)
                    }
                    SourceType.PLEX -> OutlinedTextField(token, { token = it.trim() }, label = { Text("X-Plex-Token") }, singleLine = true)
                    SourceType.JSON_CATALOG -> OutlinedTextField(token, { token = it.trim() }, label = { Text("Bearer token (optional)") }, singleLine = true)
                    else -> Unit
                }
                if (type == SourceType.M3U || type == SourceType.JSON_CATALOG) {
                    OutlinedTextField(defaultRating, { defaultRating = it }, label = { Text("Default rating for unrated items (optional, e.g. PG)") }, singleLine = true)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                error = null
                if (type != SourceType.SAMPLE && !url.startsWith("http")) { error = "Enter an http(s) URL."; return@TextButton }
                busy = true
                scope.launch {
                    runCatching {
                        var tok = token
                        var uid = userId
                        if (type == SourceType.JELLYFIN && user.isNotBlank()) {
                            val login = JellyfinSource.login(vm.graph.http, vm.graph.json, url, user, password)
                            tok = login.token; uid = login.userId
                        }
                        if (type == SourceType.JELLYFIN && (tok.isBlank() || uid.isBlank())) throw IllegalStateException("Jellyfin needs a login or an API key + user id.")
                        if (type == SourceType.PLEX && tok.isBlank()) throw IllegalStateException("Plex needs an X-Plex-Token.")
                        SourceConfig(
                            id = UUID.randomUUID().toString().take(8), type = type,
                            name = name.ifBlank { type.label }, url = url, token = tok, userId = uid,
                            defaultRating = defaultRating.ifBlank { null },
                        )
                    }.onSuccess(onAdd).onFailure { error = it.message ?: "Could not add source" }
                    busy = false
                }
            }) { Text(if (busy) "Connecting…" else "Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
