package com.dailytasks.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.dailytasks.app.data.AppData
import com.dailytasks.app.data.InkData
import com.dailytasks.app.data.Item
import com.dailytasks.app.data.ListType
import com.dailytasks.app.data.PriceStatus
import com.dailytasks.app.data.TaskList
import com.dailytasks.app.data.appFromJson
import com.dailytasks.app.data.appToJson
import com.dailytasks.app.data.storeColor
import org.json.JSONObject
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Backup files: everything except API keys and the background photo. */
object Backup {
    fun fileName(): String =
        "daily-lists-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"

    fun toJson(data: AppData): String {
        val clean = data.copy(settings = data.settings.copy(geminiKey = "", openAiKey = "", backgroundPath = null))
        return appToJson(clean).apply {
            put("app", "Daily Lists")
            put("backupCreated", System.currentTimeMillis())
        }.toString(1)
    }

    /** Throws if the file isn't a Daily Lists backup. */
    fun parse(text: String): Pair<AppData, Long> {
        val j = JSONObject(text)
        require(j.has("lists")) { "This file isn't a Daily Lists backup." }
        return appFromJson(j) to j.optLong("backupCreated")
    }

    fun summary(data: AppData, created: Long): String {
        val items = data.lists.sumOf { it.items.size }
        val date = if (created > 0) " from " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(created)) else ""
        return "Backup$date: ${data.lists.size} lists, $items items (" + data.lists.joinToString(", ") { it.name } + ")."
    }
}

// ---------------------------------------------------------------- PDF / print

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
private fun hex(c: Long) = String.format(Locale.US, "#%06X", c and 0xFFFFFF)

private fun inkSvg(ink: InkData, heightPx: Int): String {
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    ink.strokes.forEach { s ->
        var i = 0
        while (i + 1 < s.size) {
            minX = minOf(minX, s[i]); maxX = maxOf(maxX, s[i]); minY = minOf(minY, s[i + 1]); maxY = maxOf(maxY, s[i + 1]); i += 2
        }
    }
    if (minX == Float.MAX_VALUE) return ""
    val w = maxX - minX + 4; val h = maxOf(maxY - minY + 4, 26f)
    val d = StringBuilder()
    ink.strokes.forEach { s ->
        var i = 0
        while (i + 1 < s.size) {
            d.append(if (i == 0) "M" else "L")
                .append(String.format(Locale.US, "%.1f %.1f ", s[i] - minX + 2, s[i + 1] - minY + 2)); i += 2
        }
    }
    val width = (w / h * heightPx).toInt()
    return """<svg width="$width" height="$heightPx" viewBox="0 0 $w $h"><path d="$d" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>"""
}

private fun itemHtml(item: Item, shopping: Boolean, sub: Boolean): String {
    val cls = "item" + (if (item.done) " done" else "") + (if (sub) " sub" else "")
    val stripe = item.color?.let { """<span class="stripe" style="background:${hex(it)}"></span>""" } ?: """<span class="stripe"></span>"""
    val label = item.ink?.let { """<span class="t ink">${inkSvg(it, if (sub) 16 else 20)}</span>""" }
        ?: """<span class="t">${esc(item.text)}</span>"""
    val price = item.price?.takeIf { shopping && it.status == PriceStatus.OK && it.best?.price != null }?.let { p ->
        val b = p.best!!
        """<span class="price">${if (p.estimated) "≈" else ""}${esc(formatPrice(b.price))}</span><span class="store" style="background:${hex(storeColor(b.store))}">${esc(b.store)}</span>"""
    } ?: ""
    val subs = item.subItems.joinToString("") { itemHtml(it, shopping, true) }
    return """<div class="$cls">$stripe<span class="box"></span>$label$price</div>$subs"""
}

fun listsToHtml(lists: List<TaskList>, title: String): String {
    val body = lists.joinToString("") { l ->
        val shopping = l.type == ListType.SHOPPING
        val active = l.items.filter { !it.done }
        val done = l.items.filter { it.done }
        val total = active.mapNotNull { it.price?.takeIf { p -> p.status == PriceStatus.OK }?.best?.price }
        val totalHtml = if (shopping && total.isNotEmpty())
            """<div class="total">Cheapest total for ${total.size} priced items: <b>${esc(formatPrice(total.sum()))}</b></div>""" else ""
        val doneHtml = if (done.isNotEmpty() && l.showCompleted)
            """<div class="donehead">Completed</div>""" + done.joinToString("") { itemHtml(it, shopping, false) } else ""
        val accent = hex(l.color ?: 0xFF2F6BFF)
        """<section class="list"><h2 style="border-color:$accent;color:$accent">${esc(l.name)} <small>${active.size} to do</small></h2>""" +
            active.joinToString("") { itemHtml(it, shopping, false) } + totalHtml + doneHtml + "</section>"
    }
    val date = DateFormat.getDateInstance(DateFormat.FULL, Locale.ENGLISH).format(Date())
    return """<!DOCTYPE html><html><head><meta charset="utf-8"><style>
        @page { size: A4; margin: 14mm 14mm 16mm 14mm; }
        body { font-family: sans-serif; color: #1e2430; margin: 0; }
        h1 { font-size: 22px; margin: 0; }
        .date { color: #8a93a6; font-size: 11px; margin: 2px 0 16px; }
        .list { margin-bottom: 22px; }
        h2 { font-size: 16px; margin: 0 0 4px; padding-bottom: 4px; border-bottom: 2px solid; text-transform: uppercase; letter-spacing: .5px; }
        h2 small { font-size: 10px; color: #8a93a6; font-weight: normal; text-transform: none; letter-spacing: 0; }
        .item { display: flex; align-items: center; min-height: 22px; padding: 3px 0; border-bottom: 1px solid #eceff5; font-size: 13px; page-break-inside: avoid; }
        .item.sub { padding-left: 24px; font-size: 12px; min-height: 18px; }
        .stripe { width: 4px; align-self: stretch; border-radius: 2px; margin-right: 8px; flex: none; }
        .box { width: 11px; height: 11px; border: 1.2px solid #7a8396; border-radius: 50%; margin-right: 10px; flex: none; }
        .done .box { background: #2f6bff; border-color: #2f6bff; }
        .done .t { text-decoration: line-through; color: #9aa1b0; }
        .ink { color: #1e2430; display: inline-flex; }
        .done .ink { color: #9aa1b0; }
        .price { margin-left: auto; font-weight: 600; color: #16803c; }
        .store { color: #fff; font-size: 9px; font-weight: 600; padding: 1px 4px; border-radius: 3px; margin-left: 5px; }
        .total { text-align: right; font-size: 12px; margin-top: 6px; }
        .donehead { font-size: 10px; color: #8a93a6; text-transform: uppercase; letter-spacing: 1px; margin: 10px 0 2px; }
        .foot { color: #b0b6c3; font-size: 9px; margin-top: 18px; }
        </style></head><body>
        <h1>${esc(title)}</h1><div class="date">$date</div>
        $body
        <div class="foot">Printed from Daily Lists${if (lists.any { it.type == ListType.SHOPPING }) " · prices found by AI, please double-check in store" else ""}</div>
        </body></html>"""
}

private var printingWebView: WebView? = null // kept alive until the print job has the content

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Opens Android's print screen: choose a printer, or "Save as PDF". */
@SuppressLint("SetJavaScriptEnabled")
fun printLists(context: Context, lists: List<TaskList>, title: String) {
    val activity = context.findActivity() ?: return
    val html = listsToHtml(lists, title)
    val jobName = "Daily Lists - " + (lists.singleOrNull()?.name ?: title)
    val wv = WebView(activity)
    wv.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(
                jobName,
                view.createPrintDocumentAdapter(jobName),
                PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
            )
        }
    }
    wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    printingWebView = wv
}
