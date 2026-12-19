package com.archivelossless.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val API = "https://archive-lossless-3.onrender.com"

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artwork: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ArchiveLosslessApp()
        }
    }
}

@Composable
fun ArchiveLosslessApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf(emptyList<Track>()) }
    var currentTrack by remember { mutableStateOf("Nothing playing") }
    var message by remember { mutableStateOf("Search for music to get started.") }
    var loading by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme()
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Text(
                    text = "ARCHIVE LOSSLESS",
                    style = MaterialTheme.typography.headlineSmall
                )

                Text(
                    text = "Your music. Original quality.",
                    color = MaterialTheme.colorScheme.secondary
                )

                Spacer(modifier = Modifier.height(24.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search music") },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        if (query.isNotBlank()) {
                            scope.launch {
                                loading = true
                                message = "Searching Internet Archive..."

                                try {
                                    tracks = searchMusic(query)
                                    message = if (tracks.isEmpty()) {
                                        "No FLAC tracks found."
                                    } else {
                                        "${tracks.size} tracks found."
                                    }
                                } catch (e: Exception) {
                                    message = "Search failed: ${e.message}"
                                }

                                loading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                ) {
                    Text(if (loading) "Searching..." else "Search Music")
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(tracks) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        try {
                                            message = "Loading ${track.title}..."
                                            val streamUrl = getStreamUrl(track.id)

                                            player.setMediaItem(
                                                MediaItem.fromUri(streamUrl)
                                            )
                                            player.prepare()
                                            player.play()

                                            currentTrack =
                                                "${track.title} — ${track.artist}"
                                            message = "Now playing"
                                        } catch (e: Exception) {
                                            message = "Playback failed: ${e.message}"
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = track.artwork,
                                contentDescription = "Album artwork",
                                modifier = Modifier.size(58.dp)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "FLAC",
                                    color = MaterialTheme.colorScheme.secondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        HorizontalDivider()
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("NOW PLAYING")
                            Text(
                                text = currentTrack,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        Button(
                            onClick = {
                                if (player.isPlaying) {
                                    player.pause()
                                } else {
                                    player.play()
                                }
                            }
                        ) {
                            Text(
                                if (player.isPlaying) "Pause" else "Play"
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun searchMusic(query: String): List<Track> =
    withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val connection = URL("$API/search?q=$encoded")
            .openConnection() as HttpURLConnection

        try {
            connection.connectTimeout = 20000
            connection.readTimeout = 30000

            val response = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            val json = JSONObject(response)
            val array = json.getJSONArray("tracks")

            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)

                    add(
                        Track(
                            id = item.getString("id"),
                            title = item.optString("title", "Unknown title"),
                            artist = item.optString("artist", "Unknown artist"),
                            album = item.optString("album", ""),
                            artwork = item.optString("artworkURL", "")
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

private suspend fun getStreamUrl(trackId: String): String =
    withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(trackId, "UTF-8")
        val connection = URL("$API/stream/$encoded")
            .openConnection() as HttpURLConnection

        try {
            connection.connectTimeout = 20000
            connection.readTimeout = 30000

            val response = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            JSONObject(response).getString("url")
        } finally {
            connection.disconnect()
        }
    }
