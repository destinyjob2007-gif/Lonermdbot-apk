package com.loner.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val code: Int, message: String) : Exception(message)

/** Minimal JSON-over-HTTPS helper (no extra libraries). */
object Http {
    suspend fun call(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: JSONObject? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 20000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code !in 200..299) throw ApiException(code, json.optString("error", "Server answered $code"))
            json
        } finally {
            c.disconnect()
        }
    }
}

fun friendlyError(e: Throwable): String = when (e) {
    is ApiException -> e.message ?: "Server error"
    is java.net.UnknownHostException -> "Cannot reach the server. Check your internet."
    is java.net.SocketTimeoutException -> "The server took too long. Try again."
    else -> e.message ?: "Something went wrong"
}
