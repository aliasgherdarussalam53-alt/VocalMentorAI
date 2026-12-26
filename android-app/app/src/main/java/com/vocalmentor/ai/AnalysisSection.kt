package com.vocalmentor.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import kotlin.math.log2
import kotlin.math.pow

private val NOTE_NAMES =
    listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun noteName(midi: Int) = "${NOTE_NAMES[midi % 12]}${midi / 12 - 1}"

private fun noteFrequency(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

@Composable
fun AnalysisSection(file: File, ready: Boolean) {
    var server by remember { mutableStateOf("http://192.168.100.154:8000") }
    var midi by remember { mutableIntStateOf(48) } // C3
    // A new recording clears the old result.
    var result by remember(ready) { mutableStateOf<Analysis?>(null) }
    var error by remember(ready) { mutableStateOf<String?>(null) }
    var busy by remember(ready) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Target note", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(enabled = midi > 36 && !busy, onClick = { midi--; result = null }) {
                Text("Lower")
            }
            Text(String.format(Locale.US, "%s  %.1f Hz", noteName(midi), noteFrequency(midi)))
            OutlinedButton(enabled = midi < 84 && !busy, onClick = { midi++; result = null }) {
                Text("Higher")
            }
        }
        OutlinedTextField(
            value = server,
            onValueChange = { server = it },
            label = { Text("Server address") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = ready && !busy,
            onClick = {
                busy = true
                result = null
                error = null
                ApiClient.analyze(server, file, noteName(midi)) { analysis, message ->
                    result = analysis
                    error = message
                    busy = false
                }
            }
        ) {
            Text(if (busy) "Analyzing..." else "Analyze my voice")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        result?.let { ResultCard(it) }
        HistorySection(server = server, latest = result)
    }
}

@Composable
private fun ResultCard(analysis: Analysis) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(analysis.feedback, style = MaterialTheme.typography.titleMedium)
            Text("Target: ${analysis.targetNote} (${analysis.targetFrequency} Hz)")
            if (analysis.detectedNote != null) {
                Text("Detected: ${analysis.detectedNote} (${analysis.detectedFrequency} Hz)")
                Text("Error: ${analysis.errorCents} cents, ${analysis.status}")
                Text("Stability: ${analysis.stability}")
            }
            if (analysis.trace.size > 1) PitchTrace(analysis.trace, analysis.targetFrequency.toFloat())
        }
    }
}

/** Blue line: your pitch. Green line: the target. */
@Composable
private fun PitchTrace(trace: List<Float>, target: Float) {
    val cents = trace.map { 1200f * log2(it / target) }
    val range = maxOf(100f, cents.maxOf { kotlin.math.abs(it) })
    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        val middle = size.height / 2
        drawLine(Color(0xFF4ADE80), Offset(0f, middle), Offset(size.width, middle), 3f)
        val step = size.width / (cents.size - 1)
        for (i in 1 until cents.size) {
            drawLine(
                Color(0xFF38BDF8),
                Offset((i - 1) * step, middle - cents[i - 1] / range * middle),
                Offset(i * step, middle - cents[i] / range * middle),
                4f
            )
        }
    }
}
