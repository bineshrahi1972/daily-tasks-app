package com.dailytasks.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Repository(private val context: Context) {
    private val file = File(context.filesDir, "data.json")

    fun load(): AppData = try {
        if (file.exists()) appFromJson(JSONObject(file.readText())) else defaultData()
    } catch (e: Exception) {
        defaultData()
    }

    @Synchronized
    fun save(data: AppData) {
        val tmp = File(context.filesDir, "data.json.tmp")
        tmp.writeText(appToJson(data).toString())
        tmp.renameTo(file)
    }
}

// ---------- serialisation ----------

private fun JSONObject.optStr(key: String, def: String = ""): String =
    if (has(key) && !isNull(key)) getString(key) else def

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) getLong(key) else null

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

private fun offerToJson(o: PriceOffer) = JSONObject().apply {
    put("store", o.store); put("product", o.product)
    put("price", o.price ?: JSONObject.NULL); put("unit", o.unit); put("url", o.url)
}

fun offerFromJson(j: JSONObject) = PriceOffer(
    store = j.optStr("store"),
    product = j.optStr("product"),
    price = j.optDoubleOrNull("price"),
    unit = j.optStr("unit"),
    url = j.optStr("url"),
)

private fun priceToJson(p: PriceInfo) = JSONObject().apply {
    put("status", p.status.name)
    put("best", p.best?.let { offerToJson(it) } ?: JSONObject.NULL)
    put("offers", JSONArray().apply { p.offers.forEach { put(offerToJson(it)) } })
    put("note", p.note)
    put("updatedAt", p.updatedAt)
    put("estimated", p.estimated)
}

private fun priceFromJson(j: JSONObject): PriceInfo? {
    val status = runCatching { PriceStatus.valueOf(j.optStr("status")) }.getOrNull() ?: return null
    if (status == PriceStatus.LOADING) return null // interrupted search
    val offers = j.optJSONArray("offers")
    return PriceInfo(
        status = status,
        best = j.optJSONObject("best")?.let { offerFromJson(it) },
        offers = (0 until (offers?.length() ?: 0)).map { offerFromJson(offers!!.getJSONObject(it)) },
        note = j.optStr("note"),
        updatedAt = j.optLong("updatedAt"),
        estimated = j.optBoolean("estimated"),
    )
}

private fun itemToJson(i: Item): JSONObject = JSONObject().apply {
    put("id", i.id); put("text", i.text); put("done", i.done)
    put("color", i.color ?: JSONObject.NULL)
    put("expanded", i.expanded)
    put("sub", JSONArray().apply { i.subItems.forEach { put(itemToJson(it)) } })
    put("price", i.price?.let { priceToJson(it) } ?: JSONObject.NULL)
    put("ink", i.ink?.let { ink ->
        JSONArray().apply {
            ink.strokes.forEach { s ->
                put(JSONArray().apply { s.forEach { v -> put(Math.round(v * 10) / 10.0) } })
            }
        }
    } ?: JSONObject.NULL)
}

private fun inkFromJson(a: JSONArray): InkData = InkData(
    (0 until a.length()).map { i ->
        val s = a.getJSONArray(i)
        FloatArray(s.length()) { k -> s.getDouble(k).toFloat() }
    }
)

private fun itemFromJson(j: JSONObject): Item {
    val sub = j.optJSONArray("sub")
    return Item(
        id = j.optStr("id", newId()),
        text = j.optStr("text"),
        done = j.optBoolean("done"),
        color = j.optLongOrNull("color"),
        expanded = j.optBoolean("expanded", true),
        subItems = (0 until (sub?.length() ?: 0)).map { itemFromJson(sub!!.getJSONObject(it)) },
        price = j.optJSONObject("price")?.let { priceFromJson(it) },
        ink = j.optJSONArray("ink")?.let { inkFromJson(it) }?.takeIf { !it.isEmpty },
    )
}

private fun listToJson(l: TaskList) = JSONObject().apply {
    put("id", l.id); put("name", l.name); put("type", l.type.name)
    put("color", l.color ?: JSONObject.NULL)
    put("showCompleted", l.showCompleted)
    put("items", JSONArray().apply { l.items.forEach { put(itemToJson(it)) } })
}

private fun listFromJson(j: JSONObject): TaskList {
    val items = j.optJSONArray("items")
    return TaskList(
        id = j.optStr("id", newId()),
        name = j.optStr("name", "List"),
        type = runCatching { ListType.valueOf(j.optStr("type")) }.getOrDefault(ListType.TASKS),
        color = j.optLongOrNull("color"),
        showCompleted = j.optBoolean("showCompleted", true),
        items = (0 until (items?.length() ?: 0)).map { itemFromJson(items!!.getJSONObject(it)) },
    )
}

private fun settingsToJson(s: Settings) = JSONObject().apply {
    put("title", s.title); put("provider", s.provider.name)
    put("geminiKey", s.geminiKey); put("openAiKey", s.openAiKey)
    put("geminiModel", s.geminiModel); put("openAiModel", s.openAiModel)
    put("autoPrice", s.autoPrice); put("location", s.location)
    put("stores", JSONArray(s.stores.toList())); put("extraStores", s.extraStores)
    put("rowHeight", s.rowHeight); put("textSize", s.textSize)
    put("backgroundPath", s.backgroundPath ?: JSONObject.NULL)
    put("backgroundDim", s.backgroundDim.toDouble())
    put("splitVoice", s.splitVoice)
    put("fillColor", s.fillColor)
    put("darkMode", s.darkMode ?: JSONObject.NULL)
}

private fun settingsFromJson(j: JSONObject): Settings {
    val d = Settings()
    val stores = j.optJSONArray("stores")
    return Settings(
        title = j.optStr("title", d.title),
        provider = runCatching { AiProvider.valueOf(j.optStr("provider")) }.getOrDefault(d.provider),
        geminiKey = j.optStr("geminiKey").ifBlank { d.geminiKey },
        openAiKey = j.optStr("openAiKey"),
        // older versions saved a model Google has since retired
        geminiModel = j.optStr("geminiModel", d.geminiModel).let {
            if (it.isBlank() || it == "gemini-2.5-flash") d.geminiModel else it
        },
        openAiModel = j.optStr("openAiModel", d.openAiModel),
        autoPrice = j.optBoolean("autoPrice", d.autoPrice),
        location = j.optStr("location", d.location),
        stores = if (stores == null) d.stores else (0 until stores.length()).map { stores.getString(it) }.toSet(),
        extraStores = j.optStr("extraStores"),
        rowHeight = j.optInt("rowHeight", d.rowHeight),
        textSize = j.optInt("textSize", d.textSize),
        backgroundPath = j.optStr("backgroundPath").ifEmpty { null },
        backgroundDim = j.optDouble("backgroundDim", d.backgroundDim.toDouble()).toFloat(),
        splitVoice = j.optBoolean("splitVoice", d.splitVoice),
        fillColor = j.optBoolean("fillColor", d.fillColor),
        darkMode = if (j.has("darkMode") && !j.isNull("darkMode")) j.getBoolean("darkMode") else null,
    )
}

fun appToJson(a: AppData) = JSONObject().apply {
    put("version", 1)
    put("lists", JSONArray().apply { a.lists.forEach { put(listToJson(it)) } })
    put("settings", settingsToJson(a.settings))
    put("currentPage", a.currentPage)
}

fun appFromJson(j: JSONObject): AppData {
    val lists = j.optJSONArray("lists")
    return AppData(
        lists = (0 until (lists?.length() ?: 0)).map { listFromJson(lists!!.getJSONObject(it)) },
        settings = j.optJSONObject("settings")?.let { settingsFromJson(it) } ?: Settings(),
        currentPage = j.optInt("currentPage"),
    )
}
