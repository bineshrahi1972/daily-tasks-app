package com.dailytasks.app.data

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class ListType { SHOPPING, TASKS }

/** How an item's colour is shown: fill the row, a coloured outline (thick on the left), or circle + thin stripe. */
enum class ColorStyle(val label: String) { FILL("Fill"), OUTLINE("Outline"), STRIPE("Stripe") }

/** Handwriting: each stroke is x0,y0,x1,y1,... in dp. */
class InkData(val strokes: List<FloatArray>) {
    val isEmpty get() = strokes.isEmpty()
}

data class Item(
    val id: String = newId(),
    val text: String,
    val done: Boolean = false,
    /** ARGB colour chosen by the user, null = default white. */
    val color: Long? = null,
    val subItems: List<Item> = emptyList(),
    val expanded: Boolean = true,
    /** When set the row shows the user's own handwriting; [text] holds the recognised words. */
    val ink: InkData? = null,
)

data class TaskList(
    val id: String = newId(),
    val name: String,
    val type: ListType,
    val color: Long? = null,
    val items: List<Item> = emptyList(),
    val showCompleted: Boolean = true,
)

const val DEFAULT_GEMINI_MODEL = "gemini-flash-lite-latest"

data class Settings(
    val title: String = "My Lists",
    val geminiKey: String = com.dailytasks.app.BuildConfig.DEFAULT_GEMINI_KEY,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val rowHeight: Int = 36,
    val textSize: Int = 15,
    val backgroundPath: String? = null,
    val backgroundDim: Float = 0.15f,
    val splitVoice: Boolean = true,
    val colorStyle: ColorStyle = ColorStyle.FILL,
    /** null = follow the phone, true = night, false = day */
    val darkMode: Boolean? = null,
    /** Backup file the user picked (normally in Google Drive) through Android's file picker. */
    val driveUri: String? = null,
    val driveName: String = "",
    val driveAuto: Boolean = true,
    val driveLast: Long = 0L,
)

/**
 * Something deleted, kept in the Recycle bin so it can be put back.
 * Either [item] (with where it came from) or a whole [list] is set.
 */
data class BinEntry(
    val id: String = newId(),
    val deletedAt: Long = System.currentTimeMillis(),
    val listId: String,
    val listName: String,
    val listType: ListType,
    val parentId: String? = null,
    val index: Int = 0,
    val item: Item? = null,
    val list: TaskList? = null,
) {
    val title: String get() = list?.name ?: item?.text.orEmpty()
}

const val BIN_DAYS = 30
const val BIN_MAX = 300

data class AppData(
    val lists: List<TaskList>,
    val settings: Settings = Settings(),
    val currentPage: Int = 0,
    val bin: List<BinEntry> = emptyList(),
)

fun defaultData(): AppData = AppData(
    lists = listOf(
        TaskList(
            name = "Shop", type = ListType.SHOPPING, color = 0xFF2F6BFF,
            items = listOf(
                Item(text = "Bread"),
                Item(text = "Olive oil", color = 0xFFFFF9C4),
                Item(text = "Washing machine powder"),
                Item(text = "Coffee grinder", color = 0xFFBBDEFB),
            ),
        ),
        TaskList(
            name = "Daily Tasks", type = ListType.TASKS, color = 0xFF7E57C2,
            items = listOf(
                Item(text = "Morning walk", color = 0xFFC8E6C9),
                Item(
                    text = "Pay bills",
                    subItems = listOf(Item(text = "Electricity"), Item(text = "Internet")),
                ),
                Item(text = "Reply to emails"),
            ),
        ),
    ),
)
