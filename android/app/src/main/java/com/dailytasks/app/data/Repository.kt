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

private fun itemToJson(i: Item): JSONObject = JSONObject().apply {
    put("id", i.id); put("text", i.text); put("done", i.done)
    put("color", i.color ?: JSONObject.NULL)
    put("expanded", i.expanded)
    put("sub", JSONArray().apply { i.subItems.forEach { put(itemToJson(it)) } })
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
    put("title", s.title)
    put("geminiKey", s.geminiKey)
    put("geminiModel", s.geminiModel)
    put("rowHeight", s.rowHeight); put("textSize", s.textSize)
    put("backgroundPath", s.backgroundPath ?: JSONObject.NULL)
    put("backgroundDim", s.backgroundDim.toDouble())
    put("splitVoice", s.splitVoice)
    put("colorStyle", s.colorStyle.name)
    put("fillColor", s.colorStyle == ColorStyle.FILL) // read by older versions
    put("darkMode", s.darkMode ?: JSONObject.NULL)
    put("driveUri", s.driveUri ?: JSONObject.NULL)
    put("driveName", s.driveName)
    put("driveAuto", s.driveAuto)
    put("driveLast", s.driveLast)
}

private fun settingsFromJson(j: JSONObject): Settings {
    val d = Settings()
    return Settings(
        title = j.optStr("title", d.title),
        geminiKey = j.optStr("geminiKey").ifBlank { d.geminiKey },
        // older versions saved a model Google has since retired
        geminiModel = j.optStr("geminiModel", d.geminiModel).let {
            if (it.isBlank() || it == "gemini-2.5-flash") d.geminiModel else it
        },
        rowHeight = j.optInt("rowHeight", d.rowHeight),
        textSize = j.optInt("textSize", d.textSize),
        backgroundPath = j.optStr("backgroundPath").ifEmpty { null },
        backgroundDim = j.optDouble("backgroundDim", d.backgroundDim.toDouble()).toFloat(),
        splitVoice = j.optBoolean("splitVoice", d.splitVoice),
        colorStyle = runCatching { ColorStyle.valueOf(j.optStr("colorStyle")) }.getOrElse {
            if (j.optBoolean("fillColor", true)) ColorStyle.FILL else ColorStyle.STRIPE
        },
        darkMode = if (j.has("darkMode") && !j.isNull("darkMode")) j.getBoolean("darkMode") else null,
        driveUri = j.optStr("driveUri").ifEmpty { null },
        driveName = j.optStr("driveName"),
        driveAuto = j.optBoolean("driveAuto", d.driveAuto),
        driveLast = j.optLong("driveLast"),
    )
}

fun appToJson(a: AppData) = JSONObject().apply {
    put("version", 1)
    put("lists", JSONArray().apply { a.lists.forEach { put(listToJson(it)) } })
    put("settings", settingsToJson(a.settings))
    put("currentPage", a.currentPage)
    put("bin", JSONArray().apply { a.bin.forEach { put(binToJson(it)) } })
}

private fun binToJson(b: BinEntry) = JSONObject().apply {
    put("id", b.id); put("deletedAt", b.deletedAt)
    put("listId", b.listId); put("listName", b.listName); put("listType", b.listType.name)
    put("parentId", b.parentId ?: JSONObject.NULL); put("index", b.index)
    put("item", b.item?.let { itemToJson(it) } ?: JSONObject.NULL)
    put("list", b.list?.let { listToJson(it) } ?: JSONObject.NULL)
}

private fun binFromJson(j: JSONObject): BinEntry? {
    val item = j.optJSONObject("item")?.let { itemFromJson(it) }
    val list = j.optJSONObject("list")?.let { listFromJson(it) }
    if (item == null && list == null) return null
    return BinEntry(
        id = j.optStr("id", newId()),
        deletedAt = j.optLong("deletedAt", System.currentTimeMillis()),
        listId = j.optStr("listId"),
        listName = j.optStr("listName", "List"),
        listType = runCatching { ListType.valueOf(j.optStr("listType")) }.getOrDefault(ListType.TASKS),
        parentId = j.optStr("parentId").ifEmpty { null },
        index = j.optInt("index"),
        item = item, list = list,
    )
}

/** Drops bin entries older than [BIN_DAYS] days and keeps at most [BIN_MAX]. */
fun pruneBin(bin: List<BinEntry>, now: Long = System.currentTimeMillis()): List<BinEntry> =
    bin.filter { now - it.deletedAt < BIN_DAYS * 86_400_000L }.sortedByDescending { it.deletedAt }.take(BIN_MAX)

fun appFromJson(j: JSONObject): AppData {
    val lists = j.optJSONArray("lists")
    return AppData(
        lists = (0 until (lists?.length() ?: 0)).map { listFromJson(lists!!.getJSONObject(it)) },
        settings = j.optJSONObject("settings")?.let { settingsFromJson(it) } ?: Settings(),
        currentPage = j.optInt("currentPage"),
        bin = pruneBin(j.optJSONArray("bin")?.let { a -> (0 until a.length()).mapNotNull { binFromJson(a.getJSONObject(it)) } } ?: emptyList()),
    )
}
