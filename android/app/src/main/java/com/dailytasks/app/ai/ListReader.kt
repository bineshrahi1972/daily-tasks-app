package com.dailytasks.app.ai

import com.dailytasks.app.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Reads a photo of a paper list with Gemini and splits it into items. */
object ListReader {
    data class ScannedLine(val text: String, val isShopping: Boolean)

    /** Reads a photo of a handwritten/printed list with Gemini and splits it into items. */
    suspend fun readListFromImage(jpeg: ByteArray, settings: Settings): List<ScannedLine> = withContext(Dispatchers.IO) {
        val prompt = """
            This photo shows a list written on paper (usually handwriting).
            Read every separate item or line. Keep the person's wording, fix obvious spelling mistakes,
            keep each item short, ignore crossed-out lines, doodles, dates and headings.
            For each item decide if it is something to BUY (kind "shop") or a task / to-do (kind "task").
            Reply with ONLY JSON, no markdown: {"items":[{"text":"Milk","kind":"shop"},{"text":"Call the bank","kind":"task"}]}
            If there is no readable list reply {"items":[]}.
        """.trimIndent()
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray()
                .put(JSONObject().put("inline_data", JSONObject()
                    .put("mime_type", "image/jpeg")
                    .put("data", android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP))))
                .put(JSONObject().put("text", prompt)))
        }))
        val models = listOf(settings.geminiModel.trim(), "gemini-flash-lite-latest", "gemini-flash-latest")
            .filter { it.isNotEmpty() }.distinct()
        var last: Exception? = null
        for (m in models) {
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
                    URLEncoder.encode(m, "UTF-8") + ":generateContent"
                val res = post(url, body, mapOf("x-goog-api-key" to settings.geminiKey.trim()))
                val parts = res.optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts") ?: throw IOException("No answer")
                val raw = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
                val start = raw.indexOf('{'); val end = raw.lastIndexOf('}')
                if (start < 0 || end <= start) throw IOException("Could not read the answer")
                val arr = JSONObject(raw.substring(start, end + 1)).optJSONArray("items") ?: JSONArray()
                return@withContext (0 until arr.length()).map { arr.getJSONObject(it) }
                    .map { ScannedLine(it.optString("text").trim(), it.optString("kind") != "task") }
                    .filter { it.text.isNotEmpty() }
            } catch (e: BusyException) {
                last = e
            } catch (e: java.net.SocketTimeoutException) {
                last = IOException("AI took too long to answer, try again.")
            }
        }
        throw last ?: IOException("AI service is busy, try again soon.")
    }

    class QuotaException(msg: String) : IOException(msg)

    class BusyException(msg: String) : IOException(msg)

    /** Retries a couple of times when the AI service is temporarily overloaded (HTTP 500/503). */
    private fun post(url: String, body: JSONObject, headers: Map<String, String>): JSONObject {
        var wait = 2_000L
        repeat(2) {
            try {
                return postOnce(url, body, headers)
            } catch (e: BusyException) {
                Thread.sleep(wait); wait *= 2
            }
        }
        return postOnce(url, body, headers)
    }

    private fun postOnce(url: String, body: JSONObject, headers: Map<String, String>): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 45_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                }.getOrNull()
                if (code == 500 || code == 503) throw BusyException(msg?.takeIf { it.isNotBlank() } ?: "AI service is busy, try again soon.")
                if (code == 429) throw QuotaException("Rate limit / quota reached. Try again later.")
                if (code == 404 && msg != null) throw IOException("$msg (change the model in Settings)")
                throw IOException(
                    when (code) {
                        401, 403 -> "API key rejected (${msg ?: code})"
                        429 -> "Rate limit / quota reached. Try again later."
                        else -> msg?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                    }
                )
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
