package com.vocalmentor.ai

import android.os.Handler
import android.os.Looper
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Analysis(
    val targetNote: String,
    val targetFrequency: Double,
    val detectedNote: String?,
    val detectedFrequency: Double?,
    val errorCents: Double?,
    val status: String,
    val stability: String?,
    val feedback: String,
    val trace: List<Float>
)

object ApiClient {
    private val client = OkHttpClient.Builder()
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
    private val mainThread = Handler(Looper.getMainLooper())

    fun analyze(
        server: String,
        file: File,
        note: String,
        onResult: (Analysis?, String?) -> Unit
    ) {
        fun reply(result: Analysis?, error: String?) {
            mainThread.post { onResult(result, error) }
        }

        val request = try {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("target_note", note)
                .addFormDataPart("audio", file.name, file.asRequestBody("audio/wav".toMediaType()))
                .build()
            Request.Builder().url(server.trim().trimEnd('/') + "/analyze").post(body).build()
        } catch (e: IllegalArgumentException) {
            reply(null, "The server address is not valid.")
            return
        }

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                reply(null, "Cannot reach the server: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        val text = it.body?.string().orEmpty()
                        if (it.isSuccessful) {
                            reply(parse(JSONObject(text)), null)
                        } else {
                            reply(null, "Server error ${it.code}: $text")
                        }
                    } catch (e: Exception) {
                        reply(null, "Could not read the server reply.")
                    }
                }
            }
        })
    }

    private fun parse(json: JSONObject): Analysis {
        fun text(key: String) = if (json.isNull(key)) null else json.getString(key)
        fun number(key: String) = if (json.isNull(key)) null else json.getDouble(key)
        val points = json.optJSONArray("pitch_trace")
        val trace = List(points?.length() ?: 0) { points!!.getDouble(it).toFloat() }
        return Analysis(
            targetNote = json.getString("target_note"),
            targetFrequency = json.getDouble("target_frequency"),
            detectedNote = text("detected_note"),
            detectedFrequency = number("detected_frequency"),
            errorCents = number("pitch_error_cents"),
            status = json.getString("pitch_status"),
            stability = text("stability"),
            feedback = json.getString("feedback"),
            trace = trace
        )
    }
}
