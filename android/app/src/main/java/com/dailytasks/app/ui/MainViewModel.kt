package com.dailytasks.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dailytasks.app.ai.ListReader
import com.dailytasks.app.data.AppData
import com.dailytasks.app.data.BinEntry
import com.dailytasks.app.data.newId
import com.dailytasks.app.data.pruneBin
import com.dailytasks.app.data.Item
import com.dailytasks.app.data.ListType
import com.dailytasks.app.data.Repository
import com.dailytasks.app.data.Settings
import com.dailytasks.app.data.TaskList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ScanLine(
    val text: String,
    val isShopping: Boolean,
    val selected: Boolean = true,
    val duplicate: Boolean = false,
)

/** "  Eggs. " and "egg" count as the same thing. */
fun normalizeName(text: String): String {
    var s = text.lowercase().trim().replace(Regex("[\\s]+"), " ").trim(' ', '.', ',', '!', ';', ':', '-')
    s = s.removePrefix("a ").removePrefix("an ").removePrefix("some ")
    s = s.split(' ').joinToString(" ") { w ->
        when {
            w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
            w.length > 3 && w.endsWith("es") && (w.endsWith("oes") || w.endsWith("shes") || w.endsWith("ches") || w.endsWith("xes")) -> w.dropLast(2)
            w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
            else -> w
        }
    }
    return s
}

enum class DriveSync { SAVED, PENDING, SAVING, FAILED }

const val DRIVE_DELAY_MS = 3_000L
const val DRIVE_RETRY_MS = 60_000L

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

    private var driveJob: Job? = null

    private fun update(autoBackup: Boolean = true, f: (AppData) -> AppData) {
        data = f(data)
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            val snapshot = data
            withContext(Dispatchers.IO) { repo.save(snapshot) }
        }
        if (autoBackup && data.settings.driveAuto && data.settings.driveUri != null) {
            driveSync = DriveSync.PENDING
            scheduleDriveBackup(DRIVE_DELAY_MS)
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
        if (page != data.currentPage) update(autoBackup = false) { it.copy(currentPage = page) }
    }

    fun addList(name: String, type: ListType, color: Long?) = update { d ->
        d.copy(lists = d.lists + TaskList(name = name.trim().ifEmpty { "List" }, type = type, color = color))
    }

    fun renameList(listId: String, name: String) = updateList(listId) { it.copy(name = name) }
    fun setListColor(listId: String, color: Long?) = updateList(listId) { it.copy(color = color) }
    fun setListType(listId: String, type: ListType) = updateList(listId) { it.copy(type = type) }
    fun toggleShowCompleted(listId: String) = updateList(listId) { it.copy(showCompleted = !it.showCompleted) }
    fun clearCompleted(listId: String) {
        val l = data.lists.firstOrNull { it.id == listId } ?: return
        val entries = mutableListOf<BinEntry>()
        l.items.forEachIndexed { i, it ->
            if (it.done) entries += BinEntry(listId = l.id, listName = l.name, listType = l.type, index = i, item = it)
            else it.subItems.forEachIndexed { k, sub ->
                if (sub.done) entries += BinEntry(listId = l.id, listName = l.name, listType = l.type, parentId = it.id, index = k, item = sub)
            }
        }
        if (entries.isEmpty()) return
        update { d ->
            d.copy(
                lists = d.lists.map { x ->
                    if (x.id != listId) x
                    else x.copy(items = x.items.filter { !it.done }.map { it.copy(subItems = it.subItems.filter { s -> !s.done }) })
                },
                bin = pruneBin(entries.reversed() + d.bin),
            )
        }
        movedToBin(entries, "${entries.size} completed item${if (entries.size == 1) "" else "s"} moved to the Recycle bin")
    }

    fun deleteList(listId: String) {
        val i = data.lists.indexOfFirst { it.id == listId }
        if (i < 0) return
        val l = data.lists[i]
        val entry = BinEntry(listId = l.id, listName = l.name, listType = l.type, index = i, list = l)
        update { d ->
            val lists = d.lists.filter { it.id != listId }
            d.copy(lists = lists, currentPage = d.currentPage.coerceAtMost((lists.size - 1).coerceAtLeast(0)),
                bin = pruneBin(listOf(entry) + d.bin))
        }
        movedToBin(listOf(entry), "\"${l.name}\" moved to the Recycle bin")
    }

    // ---------------- recycle bin ----------------

    var binOpen by mutableStateOf(false)

    /** Bin entries the last delete created, for the Undo button. */
    var undoIds by mutableStateOf<List<String>>(emptyList())
        private set

    /** The notice the Undo button belongs to (other notices show no Undo). */
    var undoMessage by mutableStateOf<String?>(null)
        private set

    private fun movedToBin(entries: List<BinEntry>, message: String) {
        undoIds = entries.map { it.id }
        undoMessage = message
        notice = message
    }

    fun undoDelete() {
        val ids = undoIds
        undoIds = emptyList(); notice = null
        ids.forEach { restoreFromBin(it, quiet = true) }
    }

    fun restoreFromBin(entryId: String, quiet: Boolean = false) {
        val e = data.bin.firstOrNull { it.id == entryId } ?: return
        update { d -> restoreEntry(d, e).copy(bin = d.bin.filter { it.id != entryId }) }
        if (!quiet) notice = "Restored \"${e.title.ifBlank { "handwritten item" }}\" to ${e.list?.name ?: data.lists.firstOrNull { l -> l.id == e.listId }?.name ?: e.listName}"
    }

    private fun restoreEntry(d: AppData, e: BinEntry): AppData {
        val lists = d.lists.toMutableList()
        e.list?.let { l ->
            val restored = if (lists.any { it.id == l.id }) l.copy(id = newId()) else l
            lists.add(e.index.coerceIn(0, lists.size), restored)
            return d.copy(lists = lists, currentPage = lists.indexOf(restored))
        }
        val item = e.item ?: return d
        var li = lists.indexOfFirst { it.id == e.listId }
        if (li < 0) li = lists.indexOfFirst { it.name == e.listName && it.type == e.listType }
        if (li < 0) { lists += TaskList(id = e.listId, name = e.listName, type = e.listType); li = lists.size - 1 }
        val target = lists[li]
        val parentIdx = e.parentId?.let { pid -> target.items.indexOfFirst { it.id == pid } } ?: -1
        val newItems = if (parentIdx >= 0) {
            target.items.toMutableList().apply {
                val p = this[parentIdx]
                val subs = p.subItems.toMutableList().apply { add(e.index.coerceIn(0, size), item) }
                this[parentIdx] = p.copy(subItems = subs.filter { !it.done } + subs.filter { it.done }, expanded = true)
            }
        } else {
            val all = target.items.toMutableList().apply { add(e.index.coerceIn(0, size), item) }
            all.filter { !it.done } + all.filter { it.done }
        }
        lists[li] = target.copy(items = newItems)
        return d.copy(lists = lists)
    }

    fun deleteForever(entryId: String) = update { d -> d.copy(bin = d.bin.filter { it.id != entryId }) }
    fun emptyBin() = update { d -> d.copy(bin = emptyList()) }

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

    /** Short message shown at the bottom of the screen (e.g. "Already on the list"). */
    var notice by mutableStateOf<String?>(null)
        private set
    fun clearNotice() { notice = null; undoIds = emptyList(); undoMessage = null }

    /** The items a new entry would sit next to: a list's items, or a parent's sub-items. */
    private fun siblings(listId: String, parentId: String?): List<Item> {
        val list = data.lists.firstOrNull { it.id == listId } ?: return emptyList()
        return if (parentId == null) list.items else findItem(parentId)?.second?.subItems ?: emptyList()
    }

    fun isDuplicate(listId: String, text: String, parentId: String? = null): Boolean {
        val key = normalizeName(text)
        return key.isNotEmpty() && siblings(listId, parentId).any { !it.done && normalizeName(it.text) == key }
    }

    /**
     * Drops entries that are already on the list (or repeated in the same batch).
     * A matching item that was ticked off is brought back instead of being added twice.
     */
    private fun dropDuplicates(listId: String, parentId: String?, texts: List<String>): List<String> {
        val existing = siblings(listId, parentId)
        val seen = HashSet<String>()
        val skipped = ArrayList<String>()
        val revived = ArrayList<String>()
        val fresh = texts.filter { t ->
            val key = normalizeName(t)
            if (key.isEmpty()) return@filter true
            if (!seen.add(key)) { skipped += t; return@filter false }
            val match = existing.firstOrNull { normalizeName(it.text) == key }
            when {
                match == null -> true
                match.done -> { toggleDone(match.id); revived += match.text; false }
                else -> { skipped += match.text; false }
            }
        }
        val parts = buildList {
            if (skipped.isNotEmpty()) add("Already on the list: " + skipped.distinct().joinToString(", "))
            if (revived.isNotEmpty()) add("Moved back up: " + revived.joinToString(", "))
        }
        if (parts.isNotEmpty()) notice = parts.joinToString(" • ")
        return fresh
    }

    fun addItems(listId: String, rawText: String, parentId: String? = null, split: Boolean = false) {
        val texts = if (split) splitSpoken(rawText) else listOf(rawText.trim())
        val newItems = dropDuplicates(listId, parentId, texts.filter { it.isNotBlank() })
            .map { Item(text = it.replaceFirstChar { c -> c.uppercase() }) }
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
    }

    fun addInkItem(listId: String, ink: com.dailytasks.app.data.InkData, text: String, parentId: String? = null) {
        if (text.isNotBlank() && dropDuplicates(listId, parentId, listOf(text)).isEmpty()) return
        val item = Item(text = text.trim().replaceFirstChar { it.uppercase() }, ink = ink)
        updateList(listId) { l ->
            if (parentId == null) l.copy(items = insertActive(l.items, item))
            else l.copy(items = mapItem(l.items, parentId) { p ->
                p.copy(subItems = insertActive(p.subItems, item), expanded = true)
            })
        }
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

    fun deleteItem(itemId: String) {
        var entry: BinEntry? = null
        for (l in data.lists) {
            l.items.forEachIndexed { i, it ->
                if (it.id == itemId) entry = BinEntry(listId = l.id, listName = l.name, listType = l.type, index = i, item = it)
                it.subItems.forEachIndexed { k, sub ->
                    if (sub.id == itemId) entry = BinEntry(listId = l.id, listName = l.name, listType = l.type, parentId = it.id, index = k, item = sub)
                }
            }
        }
        val e = entry
        update { d ->
            d.copy(
                lists = d.lists.map { l -> l.copy(items = removeItem(l.items, itemId)) },
                bin = if (e != null) pruneBin(listOf(e) + d.bin) else d.bin,
            )
        }
        if (e != null) movedToBin(listOf(e), "\"${e.title.ifBlank { "Handwritten item" }}\" moved to the Recycle bin")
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
                        ListReader.readListFromImage(jpeg, s).map { ScanLine(it.text, it.isShopping) }
                    } catch (e: Exception) {
                        source = "Read on the phone (Gemini unavailable: ${e.message})"
                        readWithMlKit(bmp).map { ScanLine(it, defaultShop) }
                    }
                } else {
                    source = "Read on the phone. Add a Gemini key in Settings for much better handwriting reading."
                    readWithMlKit(bmp).map { ScanLine(it, defaultShop) }
                }
                // repeated lines in the photo, or things already on the target list, start unticked
                val seen = HashSet<String>()
                val checked = lines.map { line ->
                    val key = normalizeName(line.text)
                    val target = targetFor(line.isShopping)
                    val dup = !seen.add(key) || (target != null && isDuplicate(target.id, line.text))
                    line.copy(selected = !dup, duplicate = dup)
                }
                if (checked.isEmpty()) ScanState.Failed("No list found in the photo. Try a closer, brighter photo.")
                else ScanState.Ready(checked, source)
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

    // ---------------- backup ----------------

    fun saveBackupTo(uri: Uri) {
        val json = Backup.toJson(data)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
                }.isSuccess
            }
            notice = if (ok) "Backup saved" else "Couldn't save the backup"
        }
    }

    // ---------------- Google Drive (through Android's file picker) ----------------

    /** Called with the file the user created in the picker (they choose Google Drive there). */
    fun connectDrive(uri: Uri) {
        val ctx = getApplication<Application>()
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "Backup file"
        val provider = if (uri.authority?.contains("google.android.apps.docs") == true) " in Google Drive" else ""
        update(autoBackup = false) { it.copy(settings = it.settings.copy(driveUri = uri.toString(), driveName = name + provider)) }
        backupToDrive(quiet = false)
    }

    fun disconnectDrive() {
        val uri = data.settings.driveUri
        if (uri != null) runCatching {
            getApplication<Application>().contentResolver.releasePersistableUriPermission(
                Uri.parse(uri),
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        driveJob?.cancel(); driveSync = DriveSync.SAVED
        update(autoBackup = false) { it.copy(settings = it.settings.copy(driveUri = null, driveName = "", driveLast = 0L)) }
    }

    /** State of the automatic Google Drive copy, shown as a small cloud in the top bar. */
    var driveSync by mutableStateOf(DriveSync.SAVED)
        private set
    private val driveMutex = kotlinx.coroutines.sync.Mutex()

    private fun scheduleDriveBackup(delayMs: Long) {
        driveJob?.cancel()
        driveJob = viewModelScope.launch {
            delay(delayMs) // a few seconds, so quick changes are saved together
            backupToDriveNow(quiet = true)
        }
    }

    /** Called when the app goes to the background: save anything not yet in Drive straight away. */
    fun flushDrive() {
        if (data.settings.driveUri != null && driveSync != DriveSync.SAVED) {
            driveJob?.cancel()
            viewModelScope.launch { backupToDriveNow(quiet = true) }
        }
    }

    fun backupToDrive(quiet: Boolean = false) {
        driveJob?.cancel()
        viewModelScope.launch { backupToDriveNow(quiet) }
    }

    private suspend fun backupToDriveNow(quiet: Boolean) = driveMutex.withLock {
        val uri = data.settings.driveUri?.let { Uri.parse(it) } ?: return@withLock
        val json = Backup.toJson(data) // what the lists look like right now
        driveSync = DriveSync.SAVING
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
            }.isSuccess
        }
        if (ok) {
            // if something changed while writing, it is still PENDING and will be saved next
            if (driveSync == DriveSync.SAVING) driveSync = DriveSync.SAVED
            update(autoBackup = false) { it.copy(settings = it.settings.copy(driveLast = System.currentTimeMillis())) }
            if (!quiet) notice = "Saved to ${data.settings.driveName}"
        } else {
            driveSync = DriveSync.FAILED
            if (!quiet) notice = "Couldn't save to Google Drive. Check your internet, or connect Google Drive again."
            if (data.settings.driveAuto) scheduleDriveBackup(DRIVE_RETRY_MS) // try again by itself
        }
    }

    fun restoreFromDrive() {
        data.settings.driveUri?.let { openBackup(Uri.parse(it)) }
    }

    /** Writes a backup file into the app's share folder and returns a link other apps can open. */
    fun backupFileForSharing(): Uri {
        val ctx = getApplication<Application>()
        val dir = File(ctx.cacheDir, "backup").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, Backup.fileName())
        f.writeText(Backup.toJson(data))
        return androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    /** A backup that was opened and is waiting for the user to confirm the restore. */
    var pendingRestore by mutableStateOf<Pair<AppData, String>?>(null)
        private set

    fun openBackup(uri: Uri) {
        viewModelScope.launch {
            pendingRestore = try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val (backup, created) = Backup.parse(text)
                backup to Backup.summary(backup, created)
            } catch (e: Exception) {
                notice = "This file isn't a Daily Lists backup"
                null
            }
        }
    }

    fun cancelRestore() { pendingRestore = null }

    fun confirmRestore() {
        val backup = pendingRestore?.first ?: return
        pendingRestore = null
        // keep a copy of what we had, just in case
        val ctx = getApplication<Application>()
        val safety = Backup.toJson(data)
        viewModelScope.launch(Dispatchers.IO) { File(ctx.filesDir, "before-restore.json").writeText(safety) }
        update { d ->
            d.copy(
                lists = backup.lists,
                currentPage = 0,
                bin = pruneBin((d.bin + backup.bin).distinctBy { it.id }),
                settings = d.settings.copy(
                    title = backup.settings.title,
                    rowHeight = backup.settings.rowHeight,
                    textSize = backup.settings.textSize,
                    colorStyle = backup.settings.colorStyle,
                    darkMode = backup.settings.darkMode,
                ),
            )
        }
        notice = "Backup restored"
    }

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
