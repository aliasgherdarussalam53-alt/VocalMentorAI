package com.vocalmentor.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private val TABS = listOf("Home" to "⌂", "Practice" to "♪", "Progress" to "≡", "Settings" to "⚙")

@Composable
fun VocalMentorApp() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var server by remember {
        mutableStateOf(preferences.getString("server", null) ?: "http://192.168.91.116:8000")
    }
    var tab by rememberSaveable { mutableStateOf("Home") }
    val saved = rememberSaveableStateHolder()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                TABS.forEach { (name, icon) ->
                    NavigationBarItem(
                        selected = tab == name,
                        onClick = { tab = name },
                        icon = { Text(icon) },
                        label = { Text(name) }
                    )
                }
            }
        }
    ) { padding ->
        val modifier = Modifier.padding(padding)
        saved.SaveableStateProvider(tab) {
            when (tab) {
                "Practice" -> RecordingScreen(server, modifier)
                "Progress" -> Page("Progress", modifier) { History(server, latestOnly = false) }
                "Settings" -> Page("Settings", modifier) {
                    Settings(server) {
                        server = it
                        preferences.edit().putString("server", it).apply()
                    }
                }
                else -> Page("VocalMentor AI", modifier) {
                    Text("Practise a note and check your pitch.")
                    Button(modifier = Modifier.fillMaxWidth(), onClick = { tab = "Practice" }) {
                        Text("Start practice")
                    }
                    History(server, latestOnly = true)
                }
            }
        }
    }
}

@Composable
private fun Page(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        content()
    }
}

@Composable
private fun History(server: String, latestOnly: Boolean) {
    var sessions by remember { mutableStateOf<List<String>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    DisposableEffect(server, attempt) {
        var active = true
        loading = true
        loadHistory(server) {
            if (active) {
                sessions = it
                loading = false
            }
        }
        onDispose { active = false }
    }

    val list = sessions
    when {
        loading -> Text("Loading...")
        list == null -> {
            Text("Cannot load history. Check the server address in Settings.")
            OutlinedButton(onClick = { attempt++ }) { Text("Try again") }
        }
        list.isEmpty() -> Text("No saved sessions yet.")
        else -> {
            Text(
                if (latestOnly) "Saved sessions: ${list.size}. Latest:" else "Newest first",
                style = MaterialTheme.typography.titleMedium
            )
            (if (latestOnly) list.take(1) else list).forEach {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(it, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

@Composable
private fun Settings(server: String, onSave: (String) -> Unit) {
    var address by remember { mutableStateOf(server) }
    var status by remember { mutableStateOf("") }

    OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Server address") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Button(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            val clean = address.trim().trimEnd('/')
            onSave(clean)
            status = "Saved. Checking..."
            val main = Handler(Looper.getMainLooper())
            thread {
                val ok = try {
                    val connection = URL("$clean/health").openConnection() as HttpURLConnection
                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000
                    try {
                        connection.responseCode == 200
                    } finally {
                        connection.disconnect()
                    }
                } catch (e: Exception) {
                    false
                }
                main.post { status = if (ok) "Connected." else "Saved, but cannot connect." }
            }
        }
    ) {
        Text("Save and test connection")
    }
    Text(status)
    Text("Privacy", style = MaterialTheme.typography.titleMedium)
    Text("Recordings are sent to your server for analysis. History keeps results, not audio.")
    Text("About", style = MaterialTheme.typography.titleMedium)
    Text("VocalMentor AI estimates pitch with CREPE. It measures pitch accuracy and stability, not voice quality.")
}
