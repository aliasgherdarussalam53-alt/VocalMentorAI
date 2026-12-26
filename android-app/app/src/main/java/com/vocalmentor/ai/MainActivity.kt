package com.vocalmentor.ai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale

private val AppColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    background = Color(0xFF101827),
    surface = Color(0xFF1E293B),
    onBackground = Color.White,
    onSurface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    RecordingScreen(Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun RecordingScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember { File(context.cacheDir, "recording.wav") }
    val recorder = remember { WavRecorder() }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var hasRecording by remember { mutableStateOf(file.exists()) }
    var seconds by remember { mutableFloatStateOf(0f) }
    var level by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf("Tap Start and sing one note.") }

    fun releasePlayer() {
        player?.release()
        player = null
    }

    fun startRecording() {
        releasePlayer()
        seconds = 0f
        val started = recorder.start(
            file = file,
            onProgress = { time, loudness ->
                seconds = time
                level = loudness
            },
            onFinished = { success ->
                isRecording = false
                hasRecording = success
                level = 0f
                message = if (success) "Recording saved." else "Recording failed. Try again."
            }
        )
        if (started) {
            isRecording = true
            hasRecording = false
            message = "Recording (15 seconds maximum)"
        } else {
            message = "Could not open the microphone."
        }
    }

    fun play() {
        releasePlayer()
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { releasePlayer() }
                start()
            }
        } catch (e: Exception) {
            message = "Could not play the recording."
        }
    }

    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording() else message = "Microphone permission is needed to record."
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder.stop()
            releasePlayer()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("VocalMentor AI", style = MaterialTheme.typography.headlineMedium)
        Text(message)
        Text(String.format(Locale.US, "%.1f s", seconds))
        LinearProgressIndicator(progress = { level }, modifier = Modifier.fillMaxWidth())
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val permission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                )
                when {
                    isRecording -> recorder.stop()
                    permission == PackageManager.PERMISSION_GRANTED -> startRecording()
                    else -> askPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        ) {
            Text(if (isRecording) "Stop" else "Start recording")
        }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = hasRecording && !isRecording,
            onClick = { play() }
        ) {
            Text("Play recording")
        }
        AnalysisSection(file = file, ready = hasRecording && !isRecording)
    }
}
