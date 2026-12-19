package com.dailytasks.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dailytasks.app.ai.PriceFinder
import com.dailytasks.app.data.AppData
import com.dailytasks.app.data.Item
import com.dailytasks.app.data.ListType
import com.dailytasks.app.data.PriceInfo
import com.dailytasks.app.data.PriceStatus
import com.dailytasks.app.data.Repository
import com.dailytasks.app.data.Settings
import com.dailytasks.app.data.TaskList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

data class ScanLine(val text: String, val isShopping: Boolean, val selected: Boolean = true)

sealed class ScanState {
    data object Reading : ScanState()
    data class Ready(val lines: List<ScanLine>, val source: String) : ScanState()
    data class Failed(val message: String) : ScanState()
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    var data by mutableStateOf(repo.load())
        private set

    private var saveJob: Job? = null
    private val aiLimit = Semaphore(3)

    private fun update(f: (AppData) -> AppData) {
        data = f(data)
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            val snapshot = data
            withContext(Dispatchers.IO) { repo.save(snapshot) }
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val snapshot = data
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }

    // ---------------- lists ----------------

    private fun updateList(listId: String, f: (TaskList) -> TaskList) = update { d ->
        d.copy(lists = d.lists.map { if (it.id == listId) f(it) else it })
    }

    fun setPage(page: Int) {
        if (page != data.currentPage) update { it.copy(currentPage = page) }
    }

    fun addList(name: String, type: ListType, color: Long?) = update { d ->
        d.copy(lists = d.lists + TaskList(name = name.trim().ifEmpty { "List" }, type = type, color = color))
    }

    fun renameList(listId: String, name: String) = updateList(listId) { it.copy(name = name) }
    fun setListColor(listId: String, color: Long?) = updateList(listId) { it.copy(color = color) }
    fun setListType(listId: String, type: ListType) = updateList(listId) { it.copy(type = type) }
    fun toggleShowCompleted(listId: String) = updateList(listId) { it.copy(showCompleted = !it.showCompleted) }
    fun clearCompleted(listId: String) = updateList(listId) { l ->
        l.copy(items = l.items.filter { !it.done }.map { it.copy(subItems = it.subItems.filter { s -> !s.done }) })
    }

    fun deleteList(listId: String) = update { d ->
        val lists = d.lists.filter { it.id != listId }
        d.copy(lists = lists, currentPage = d.currentPage.coerceAtMost((lists.size - 1).coerceAtLeast(0)))
    }

    fun moveList(listId: String, delta: Int) = update { d ->
        val i = d.lists.indexOfFirst { it.id == listId }
        val j = i + delta
        if (i < 0 || j !in d.lists.indices) d else {
            val m = d.lists.toMutableList(); m.add(j, m.removeAt(i))
            d.copy(lists = m, currentPage = j)
        }
    }

    // ---------------- items ----------------

    private fun mapItem(items: List<Item>, id: String, f: (Item) -> Item): List<Item> = items.map {
        when {
            it.id == id -> f(it)
            it.subItems.isNotEmpty() -> it.copy(subItems = mapItem(it.subItems, id, f))
            else -> it
        }
    }

    private fun removeItem(items: List<Item>, id: String): List<Item> =
        items.filter { it.id != id }.map {
            if (it.subItems.isEmpty()) it else it.copy(subItems = removeItem(it.subItems, id))
        }

    fun findItem(id: String): Pair<TaskList, Item>? {
        fun search(items: List<Item>): Item? {
            for (i in items) {
                if (i.id == id) return i
                search(i.subItems)?.let { return it }
            }
            return null
        }
        for (l in data.lists) search(l.items)?.let { return l to it }
        return null
    }

    /** Insert before the first completed entry, so new things are on top of the "done" pile. */
    private fun insertActive(items: List<Item>, item: Item): List<Item> {
        val idx = items.indexOfFirst { it.done }.let { if (it < 0) items.size else it }
        return items.toMutableList().apply { add(idx, item) }
    }

    fun updateItem(itemId: String, f: (Item) -> Item) = update { d ->
        d.copy(lists = d.lists.map { l -> l.copy(items = mapItem(l.items, itemId, f)) })
    }

    fun addItems(listId: String, rawText: String, parentId: String? = null, split: Boolean = false) {
        val texts = if (split) splitSpoken(rawText) else listOf(rawText.trim())
        val newItems = texts.filter { it.isNotBlank() }.map { Item(text = it.replaceFirstChar { c -> c.uppercase() }) }
        if (newItems.isEmpty()) return
        updateList(listId) { l ->
            if (parentId == null) {
                var items = l.items
                newItems.forEach { items = insertActive(items, it) }
                l.copy(items = items)
            } else {
                l.copy(items = mapItem(l.items, parentId) { p ->
                    var subs = p.subItems
                    newItems.forEach { subs = insertActive(subs, it) }
                    p.copy(subItems = subs, expanded = true)
                })
            }
        }
        val list = data.lists.firstOrNull { it.id == listId } ?: return
        if (parentId == null && list.type == ListType.SHOPPING && data.settings.autoPrice &&
            data.settings.activeKey.isNotBlank()
        ) newItems.forEach { fetchPrice(it.id) }
    }

    fun addInkItem(listId: String, ink: com.dailytasks.app.data.InkData, text: String, parentId: String? = null) {
        val item = Item(text = text.trim().replaceFirstChar { it.uppercase() }, ink = ink)
        updateList(listId) { l ->
            if (parentId == null) l.copy(items = insertActive(l.items, item))
            else l.copy(items = mapItem(l.items, parentId) { p ->
                p.copy(subItems = insertActive(p.subItems, item), expanded = true)
            })
        }
        val list = data.lists.firstOrNull { it.id == listId } ?: return
        if (parentId == null && item.text.isNotBlank() && list.type == ListType.SHOPPING &&
            data.settings.autoPrice && data.settings.activeKey.isNotBlank()
        ) fetchPrice(item.id)
    }

    private fun splitSpoken(text: String): List<String> =
        text.split(Regex("\\s*(?:,|\\band then\\b|\\band\\b|\\bthen\\b)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotEmpty() }

    fun toggleDone(itemId: String) = update { d ->
        fun toggleIn(items: List<Item>): List<Item>? {
            val idx = items.indexOfFirst { it.id == itemId }
            if (idx >= 0) {
                val it = items[idx].let { i -> i.copy(done = !i.done) }
                val rest = items.toMutableList().apply { removeAt(idx) }
                return if (it.done) rest + it else insertActive(rest, it)
            }
            items.forEachIndexed { i, item ->
                toggleIn(item.subItems)?.let { subs ->
                    return items.toMutableList().apply { set(i, item.copy(subItems = subs)) }
                }
            }
            return null
        }
        d.copy(lists = d.lists.map { l -> toggleIn(l.items)?.let { l.copy(items = it) } ?: l })
    }

    fun deleteItem(itemId: String) = update { d ->
        d.copy(lists = d.lists.map { l -> l.copy(items = removeItem(l.items, itemId)) })
    }

    /** Drag & drop among the active (not completed) items of a list. */
    fun moveItem(listId: String, fromKey: Any, toKey: Any) = updateList(listId) { l ->
        val active = l.items.filter { !it.done }.toMutableList()
        val from = active.indexOfFirst { it.id == fromKey }
        val to = active.indexOfFirst { it.id == toKey }
        if (from < 0 || to < 0) l else {
            active.add(to, active.removeAt(from))
            l.copy(items = active + l.items.filter { it.done })
        }
    }

    fun moveSubItem(parentId: String, from: Int, to: Int) = updateItem(parentId) { p ->
        if (from !in p.subItems.indices || to !in p.subItems.indices) p
        else p.copy(subItems = p.subItems.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun moveItemToList(itemId: String, targetListId: String) {
        val (_, item) = findItem(itemId) ?: return
        update { d ->
            d.copy(lists = d.lists.map { l ->
                val cleaned = l.copy(items = removeItem(l.items, itemId))
                if (l.id == targetListId) cleaned.copy(items = insertActive(cleaned.items, item.copy(done = false)))
                else cleaned
            })
        }
    }

    // ---------------- AI prices ----------------

    fun fetchPrice(itemId: String) {
        val (_, item) = findItem(itemId) ?: return
        val settings = data.settings
        if (settings.activeKey.isBlank()) {
            updateItem(itemId) {
                it.copy(price = PriceInfo(PriceStatus.ERROR,
                    note = "Add your ${settings.provider.label} API key in Settings to search prices."))
            }
            return
        }
        updateItem(itemId) { it.copy(price = PriceInfo(PriceStatus.LOADING)) }
        viewModelScope.launch {
            val result = aiLimit.withPermit {
                try {
                    PriceFinder.find(item.text, settings)
                } catch (e: Exception) {
                    PriceInfo(PriceStatus.ERROR, note = e.message ?: "Search failed",
                        updatedAt = System.currentTimeMillis())
                }
            }
            updateItem(itemId) { it.copy(price = result) }
        }
    }

    fun refreshAllPrices(listId: String) {
        data.lists.firstOrNull { it.id == listId }?.items?.filter { !it.done }?.forEach { fetchPrice(it.id) }
    }

    fun clearPrice(itemId: String) = updateItem(itemId) { it.copy(price = null) }

    // ---------------- scan a paper list ----------------

    var scan by mutableStateOf<ScanState?>(null)
        private set
    private var scanOrigin: String? = null

    fun scanImage(uri: Uri, originListId: String) {
        scanOrigin = originListId
        scan = ScanState.Reading
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val origin = data.lists.firstOrNull { it.id == originListId }
            val defaultShop = origin?.type == ListType.SHOPPING
            scan = try {
                val bmp = withContext(Dispatchers.IO) { decodeForScan(ctx, uri) }
                    ?: throw java.io.IOException("Could not open the photo")
                val s = data.settings
                var source = "Read by Gemini"
                val lines = if (s.geminiKey.isNotBlank()) {
                    try {
                        val jpeg = withContext(Dispatchers.IO) {
                            java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                        }
                        PriceFinder.readListFromImage(jpeg, s).map { ScanLine(it.text, it.isShopping) }
                    } catch (e: Exception) {
                        source = "Read on the phone (Gemini unavailable: ${e.message})"
                        readWithMlKit(bmp).map { ScanLine(it, defaultShop) }
                    }
                } else {
                    source = "Read on the phone. Add a Gemini key in Settings for much better handwriting reading."
                    readWithMlKit(bmp).map { ScanLine(it, defaultShop) }
                }
                if (lines.isEmpty()) ScanState.Failed("No list found in the photo. Try a closer, brighter photo.")
                else ScanState.Ready(lines, source)
            } catch (e: Exception) {
                ScanState.Failed(e.message ?: "Scan failed")
            }
        }
    }

    fun updateScanLines(lines: List<ScanLine>) {
        val s = scan
        if (s is ScanState.Ready) scan = s.copy(lines = lines)
    }

    fun closeScan() { scan = null }

    /** For screenshot tests only. */
    internal fun showScanForTest(state: ScanState, originListId: String) { scanOrigin = originListId; scan = state }

    /** Where a scanned line goes: shopping lines to a shopping list, tasks to a tasks list. */
    fun targetFor(isShopping: Boolean): TaskList? {
        val origin = data.lists.firstOrNull { it.id == scanOrigin }
        val type = if (isShopping) ListType.SHOPPING else ListType.TASKS
        return if (origin?.type == type) origin else data.lists.firstOrNull { it.type == type } ?: origin
    }

    fun addScanned() {
        val s = scan as? ScanState.Ready ?: return
        s.lines.filter { it.selected && it.text.isNotBlank() }.forEach { line ->
            targetFor(line.isShopping)?.let { addItems(it.id, line.text) }
        }
        scan = null
    }

    private suspend fun readWithMlKit(bmp: android.graphics.Bitmap): List<String> {
        val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
            com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
        )
        val result = recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(bmp, 0)).awaitTask()
        return result.textBlocks.flatMap { it.lines }.map { it.text.trim().trimStart('-', '•', '*', '·', ' ') }
            .filter { it.length > 1 }
    }

    private fun decodeForScan(ctx: Application, uri: Uri): android.graphics.Bitmap? = runCatching {
        val max = 1600
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                var sample = 1
                while (maxOf(info.size.width, info.size.height) / sample > max) sample *= 2
                dec.setTargetSampleSize(sample)
                dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / sample > max) sample *= 2
            ctx.contentResolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }.getOrNull()

    // ---------------- settings ----------------

    fun updateSettings(f: (Settings) -> Settings) = update { it.copy(settings = f(it.settings)) }

    fun setBackground(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(ctx.filesDir, "background_${System.currentTimeMillis()}.img")
                    ctx.contentResolver.openInputStream(uri)!!.use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    }
                    ctx.filesDir.listFiles()?.filter { it.name.startsWith("background_") && it != out }
                        ?.forEach { it.delete() }
                    out.absolutePath
                }.getOrNull()
            } ?: return@launch
            updateSettings { it.copy(backgroundPath = path) }
        }
    }

    fun resetBackground() {
        val ctx = getApplication<Application>()
        ctx.filesDir.listFiles()?.filter { it.name.startsWith("background_") }?.forEach { it.delete() }
        updateSettings { it.copy(backgroundPath = null) }
    }
}
