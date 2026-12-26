package com.vocalmentor.ai

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

private fun loadHistory(server: String, onDone: (List<String>?) -> Unit) {
    val mainThread = Handler(Looper.getMainLooper())
    thread {
        val lines = try {
            val url = URL(server.trim().trimEnd('/') + "/sessions")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            try {
                val json = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                val format = DateTimeFormatter.ofPattern("d MMM, h:mm a")
                List(json.length()) { index ->
                    val item = json.getJSONObject(index)
                    val date = OffsetDateTime.parse(item.getString("created_at"))
                        .atZoneSameInstant(ZoneId.systemDefault())
                        .format(format)
                    "$date\nTarget ${item.getString("target_note")}, " +
                        "sang ${item.getString("detected_note")}\n" +
                        "Error ${item.getDouble("pitch_error_cents")} cents, " +
                        item.getString("stability")
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            null
        }
        mainThread.post { onDone(lines) }
    }
}

@Composable
fun HistorySection(server: String, latest: Analysis?) {
    // A new analysis closes the old list so it is loaded again.
    var sessions by remember(latest) { mutableStateOf<List<String>?>(null) }
    var message by remember(latest) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                message = "Loading..."
                loadHistory(server) { lines ->
                    sessions = lines
                    message = when {
                        lines == null -> "Could not load the history."
                        lines.isEmpty() -> "No saved sessions yet."
                        else -> "Saved sessions: ${lines.size}"
                    }
                }
            }
        ) {
            Text("Show practice history")
        }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.titleMedium)
        sessions?.forEach { line ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(line, modifier = Modifier.padding(12.dp))
            }
        }
    }
}
