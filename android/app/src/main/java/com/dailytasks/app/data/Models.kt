package com.dailytasks.app.data

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class ListType { SHOPPING, TASKS }

enum class AiProvider(val label: String) { GEMINI("Gemini"), OPENAI("ChatGPT") }

enum class PriceStatus { LOADING, OK, NOT_FOUND, ERROR }

data class PriceOffer(
    val store: String,
    val product: String,
    val price: Double?,
    val unit: String = "",
    val url: String = "",
)

data class PriceInfo(
    val status: PriceStatus,
    val best: PriceOffer? = null,
    val offers: List<PriceOffer> = emptyList(),
    val note: String = "",
    val updatedAt: Long = 0L,
    /** true when live web search was unavailable and the AI answered from its own knowledge */
    val estimated: Boolean = false,
)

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
    val price: PriceInfo? = null,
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

val ALL_STORES = listOf(
    "Woolworths", "Coles", "Aldi", "Big W", "Bunnings",
    "Kmart", "Target", "IGA", "Chemist Warehouse", "JB Hi-Fi",
)
val DEFAULT_STORES = setOf("Woolworths", "Coles", "Aldi", "Big W", "Bunnings")

data class Settings(
    val title: String = "My Lists",
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiKey: String = com.dailytasks.app.BuildConfig.DEFAULT_GEMINI_KEY,
    val openAiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val openAiModel: String = "gpt-5-mini",
    val autoPrice: Boolean = true,
    val location: String = "Sydney NSW, Australia",
    val stores: Set<String> = DEFAULT_STORES,
    val extraStores: String = "",
    val rowHeight: Int = 36,
    val textSize: Int = 15,
    val backgroundPath: String? = null,
    val backgroundDim: Float = 0.15f,
    val splitVoice: Boolean = true,
    /** true = colour fills the whole row, false = coloured circle + side stripe */
    val fillColor: Boolean = true,
    /** null = follow the phone, true = night, false = day */
    val darkMode: Boolean? = null,
) {
    val activeKey: String get() = if (provider == AiProvider.GEMINI) geminiKey else openAiKey
    val storeList: List<String>
        get() = (ALL_STORES.filter { it in stores } +
            extraStores.split(',').map { it.trim() }.filter { it.isNotEmpty() }).distinct()
}

data class AppData(
    val lists: List<TaskList>,
    val settings: Settings = Settings(),
    val currentPage: Int = 0,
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

/** Store brand colours used for the little store badges. */
fun storeColor(store: String): Long {
    val s = store.lowercase()
    return when {
        "woolworth" in s || s == "woolies" -> 0xFF178841
        "coles" in s -> 0xFFE01A22
        "aldi" in s -> 0xFF00267F
        "big w" in s || "bigw" in s -> 0xFF0046BE
        "bunnings" in s -> 0xFF0D5257
        "kmart" in s -> 0xFFD6001C
        "target" in s -> 0xFFCC0000
        "iga" in s -> 0xFFE31837
        "chemist" in s -> 0xFF0067B1
        "jb" in s -> 0xFFE8B500
        else -> 0xFF546E7A
    }
}
