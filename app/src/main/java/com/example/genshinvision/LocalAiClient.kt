package com.example.genshinvision

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Sends OCR text only to the Termux Flask service on this same phone. */
object LocalAiClient {
    private const val BASE_URL = "http://127.0.0.1:8765"
    private val executor = Executors.newSingleThreadExecutor()

    fun checkHealth(callback: (Result<String>) -> Unit) {
        executor.execute { callback(runCatching { request("/health", "GET", null) }) }
    }

    fun observe(
        context: Context,
        category: String,
        content: String,
        callback: ((Result<String>) -> Unit)? = null
    ) {
        executor.execute {
            val result = runCatching {
                val body = JSONObject()
                    .put("category", category.take(80))
                    .put("content", content.take(3000))
                    .toString()
                val response = request("/observe", "POST", body)
                val observationId = JSONObject(response).optInt("id", -1)
                if (observationId > 0) {
                    LearningStore(context).saveLastObservationId(observationId)
                }
                response
            }
            callback?.invoke(result)
        }
    }

    fun feedback(
        context: Context,
        helpful: Boolean,
        callback: (Result<String>) -> Unit
    ) {
        executor.execute {
            val result = runCatching {
                val observationId = LearningStore(context).lastObservationId()
                check(observationId > 0) {
                    "Chưa có quan sát nào từ Termux để gắn phản hồi. Hãy quan sát màn hình trước."
                }
                val body = JSONObject()
                    .put("observation_id", observationId)
                    .put("helpful", helpful)
                    .toString()
                request("/feedback", "POST", body)
            }
            callback(result)
        }
    }


    fun think(question: String, callback: (Result<String>) -> Unit) {
        executor.execute {
            val result = runCatching {
                val body = JSONObject().put("question", question.take(500)).toString()
                val response = request("/think", "POST", body)
                val json = JSONObject(response)
                json.optString("answer", response)
            }
            callback(result)
        }
    }

    fun learnOnline(query: String, callback: (Result<String>) -> Unit) {
        executor.execute {
            val result = runCatching {
                val body = JSONObject().put("query", query.take(120)).toString()
                request("/learn", "POST", body, readTimeoutMs = 20000)
            }
            callback(result)
        }
    }

    private fun request(path: String, method: String, body: String?, readTimeoutMs: Int = 5000): String {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 2500
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Termux API HTTP $code: $response")
            return response
        } finally {
            connection.disconnect()
        }
    }
}
