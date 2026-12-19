package com.dailytasks.app.ai

import com.dailytasks.app.data.AiProvider
import com.dailytasks.app.data.PriceInfo
import com.dailytasks.app.data.PriceStatus
import com.dailytasks.app.data.Settings
import com.dailytasks.app.data.offerFromJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Asks Gemini (with Google Search grounding) or ChatGPT (with web search) to look up the
 * current price of an item at Australian retailers and return the cheapest option.
 */
object PriceFinder {

    suspend fun find(item: String, settings: Settings): PriceInfo = withContext(Dispatchers.IO) {
        val prompt = buildPrompt(item, settings)
        when (settings.provider) {
            AiProvider.GEMINI -> {
                // If the chosen model is overloaded, try Google's lighter model.
                val models = listOf(settings.geminiModel.trim(), "gemini-flash-lite-latest", "gemini-flash-latest").filter { it.isNotEmpty() }.distinct()
                var last: Exception? = null
                for (m in models) {
                    try {
                        return@withContext geminiLookup(prompt, settings.copy(geminiModel = m))
                    } catch (e: BusyException) {
                        last = e
                    } catch (e: java.net.SocketTimeoutException) {
                        last = IOException("AI took too long to answer, try again.")
                    }
                }
                throw last ?: IOException("AI service is busy, try again soon.")
            }
            AiProvider.OPENAI -> parse(callOpenAi(prompt, settings))
        }
    }

    private fun geminiLookup(prompt: String, settings: Settings): PriceInfo {
                return try {
                    parse(callGemini(prompt, settings, search = true))
                } catch (e: QuotaException) {
                    // Live Google Search isn't in this key's quota: fall back to the model's own knowledge.
                    val p = parse(callGemini(prompt, settings, search = false))
                    p.copy(
                        estimated = true,
                        note = listOf("Estimate: live web search isn't included in your Gemini plan, so this price may be out of date.", p.note)
                            .filter { it.isNotBlank() }.joinToString(" "),
                    )
                }
    }

    /** One line read from a photo of a paper list. */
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

    private fun buildPrompt(item: String, s: Settings): String {
        val stores = s.storeList.ifEmpty { listOf("Woolworths", "Coles", "Aldi", "Big W", "Bunnings") }
        return """
            You are a price comparison assistant for Australian shoppers.
            Search the web right now for the current price of this shopping-list item: "$item".
            Only consider these Australian retailers: ${stores.joinToString(", ")}.
            Shopper location: ${s.location}.
            Look at each retailer's own website (for example woolworths.com.au, coles.com.au, aldi.com.au,
            bigw.com.au, bunnings.com.au) and pick the most typical everyday product that matches the item.
            Compare fairly (similar size and quantity) and choose the best value, cheapest option.
            Skip retailers that clearly do not sell this kind of item.

            Reply with ONLY one JSON object, no markdown, no extra text, exactly in this shape:
            {"best":{"store":"Coles","product":"Full product name and size","price":3.5,"unit":"$0.54 per 100g","url":"https://..."},
             "offers":[{"store":"...","product":"...","price":0.0,"unit":"...","url":"..."}],
             "note":"one short sentence, e.g. on special until Tuesday"}
            "offers" must list every retailer where you found it, cheapest first. Prices are AUD numbers.
            If you cannot find it, reply {"best":null,"offers":[],"note":"short reason"}.
        """.trimIndent()
    }

    class QuotaException(msg: String) : IOException(msg)

    private fun callGemini(prompt: String, s: Settings, search: Boolean): String {
        val model = s.geminiModel.trim().ifEmpty { com.dailytasks.app.data.DEFAULT_GEMINI_MODEL }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            URLEncoder.encode(model, "UTF-8") + ":generateContent"
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            if (search) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }
        val res = post(url, body, mapOf("x-goog-api-key" to s.geminiKey.trim()))
        val parts = res.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Gemini returned no answer")
        return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
    }

    private fun callOpenAi(prompt: String, s: Settings): String {
        val model = s.openAiModel.trim().ifEmpty { "gpt-5-mini" }
        val body = JSONObject().apply {
            put("model", model)
            put("input", prompt)
            put("tools", JSONArray().put(JSONObject().put("type", "web_search")))
        }
        val res = post(
            "https://api.openai.com/v1/responses", body,
            mapOf("Authorization" to "Bearer ${s.openAiKey.trim()}"),
        )
        val out = res.optJSONArray("output") ?: throw IOException("ChatGPT returned no answer")
        val sb = StringBuilder()
        for (i in 0 until out.length()) {
            val o = out.getJSONObject(i)
            if (o.optString("type") != "message") continue
            val content = o.optJSONArray("content") ?: continue
            for (k in 0 until content.length()) {
                val c = content.getJSONObject(k)
                if (c.optString("type") == "output_text") sb.append(c.optString("text"))
            }
        }
        return sb.toString()
    }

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

    fun parse(raw: String): PriceInfo {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) {
            return PriceInfo(PriceStatus.ERROR, note = "Could not read the AI answer", updatedAt = now())
        }
        val j = JSONObject(raw.substring(start, end + 1))
        val offersArr = j.optJSONArray("offers")
        val offers = (0 until (offersArr?.length() ?: 0))
            .map { offerFromJson(offersArr!!.getJSONObject(it)) }
            .filter { it.store.isNotBlank() }
            .sortedBy { it.price ?: Double.MAX_VALUE }
        val best = j.optJSONObject("best")?.let { offerFromJson(it) }?.takeIf { it.price != null }
            ?: offers.firstOrNull { it.price != null }
        val note = if (j.has("note") && !j.isNull("note")) j.getString("note") else ""
        return PriceInfo(
            status = if (best != null) PriceStatus.OK else PriceStatus.NOT_FOUND,
            best = best,
            offers = offers,
            note = note,
            updatedAt = now(),
        )
    }

    private fun now() = System.currentTimeMillis()
}
