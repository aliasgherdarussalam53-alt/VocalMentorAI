package com.vocalmentor.ai

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

fun loadHistory(server: String, onDone: (List<String>?) -> Unit) {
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
