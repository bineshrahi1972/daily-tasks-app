package com.dailytasks.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailytasks.app.data.InkData
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One pen stroke while writing: points in pixels plus timestamps. */
private class LiveStroke {
    val points = mutableStateListOf<Offset>()
    val times = ArrayList<Long>()
}

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

/** On-device English handwriting recognition (Google ML Kit). The model (~20 MB) downloads once. */
object InkRecognizer {
    private val model: DigitalInkRecognitionModel by lazy {
        DigitalInkRecognitionModel.builder(
            DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")!!
        ).build()
    }
    private var recognizer: DigitalInkRecognizer? = null
    var ready by mutableStateOf(false)
        private set
    var status by mutableStateOf("")
        private set

    suspend fun prepare() {
        if (ready) return
        try {
            val manager = RemoteModelManager.getInstance()
            if (!manager.isModelDownloaded(model).awaitTask()) {
                status = "Downloading handwriting model (one time)…"
                manager.download(model, DownloadConditions.Builder().build()).awaitTask()
            }
            recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
            ready = true
            status = ""
        } catch (e: Exception) {
            status = "Handwriting-to-text needs internet once to download. Your handwriting can still be saved."
        }
    }

    suspend fun recognize(strokes: List<FloatArray>): String {
        val r = recognizer ?: return ""
        if (strokes.isEmpty()) return ""
        val ink = Ink.builder()
        var t = 0L
        strokes.forEach { s ->
            val b = Ink.Stroke.builder()
            var i = 0
            while (i + 1 < s.size) {
                b.addPoint(Ink.Point.create(s[i], s[i + 1], t)); t += 10; i += 2
            }
            ink.addStroke(b.build())
        }
        return try {
            r.recognize(ink.build()).awaitTask().candidates.firstOrNull()?.text ?: ""
        } catch (e: Exception) {
            ""
        }
    }
}

/** Draws saved handwriting scaled to fit [height]. */
@Composable
fun InkView(ink: InkData, color: Color, height: Dp, modifier: Modifier = Modifier, strike: Boolean = false) {
    val bounds = remember(ink) { inkBounds(ink.strokes) }
    val (minX, minY, w, h) = bounds
    val scale = height.value / maxOf(h, 26f)
    val width = (w * scale).coerceAtLeast(8f).dp
    Canvas(modifier.size(width, height).clipToBounds()) {
        val s = scale * density
        val offY = (size.height - h * s) / 2f
        drawInk(ink.strokes, color, 1.7.dp.toPx()) { x, y -> Offset((x - minX) * s, (y - minY) * s + offY) }
        if (strike) drawLine(color.copy(alpha = 0.7f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.2.dp.toPx())
    }
}

private fun inkBounds(strokes: List<FloatArray>): FloatArray {
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    strokes.forEach { s ->
        var i = 0
        while (i + 1 < s.size) {
            minX = minOf(minX, s[i]); maxX = maxOf(maxX, s[i])
            minY = minOf(minY, s[i + 1]); maxY = maxOf(maxY, s[i + 1]); i += 2
        }
    }
    if (minX == Float.MAX_VALUE) return floatArrayOf(0f, 0f, 1f, 1f)
    return floatArrayOf(minX, minY, maxX - minX + 1f, maxY - minY + 1f)
}

private fun DrawScope.drawInk(strokes: List<FloatArray>, color: Color, width: Float, map: (Float, Float) -> Offset) {
    strokes.forEach { s ->
        if (s.size < 2) return@forEach
        if (s.size == 2) {
            drawCircle(color, width / 2, map(s[0], s[1])); return@forEach
        }
        val p = Path()
        val first = map(s[0], s[1]); p.moveTo(first.x, first.y)
        var i = 2
        while (i + 1 < s.size) {
            val pt = map(s[i], s[i + 1]); p.lineTo(pt.x, pt.y); i += 2
        }
        drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Writing pad. "Add handwriting" keeps your own handwriting in the list (the words are also
 * recognised so duplicates can be spotted); "Add as text" turns it into typed text.
 * The pad stays open so several items can be written one after another.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HandwritingSheet(
    title: String,
    onDismiss: () -> Unit,
    onAddInk: (InkData, String) -> Unit,
    onAddText: (String) -> Unit,
) {
    val p = LocalPalette.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<LiveStroke>() }
    var stylusSeen by remember { mutableStateOf(false) }
    var recognised by remember { mutableStateOf("") }
    var recogJob by remember { mutableStateOf<Job?>(null) }
    var revision by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { InkRecognizer.prepare() }

    fun inkDp(): List<FloatArray> = strokes.filter { it.points.isNotEmpty() }.map { st ->
        FloatArray(st.points.size * 2).also { a ->
            st.points.forEachIndexed { i, o -> a[i * 2] = o.x / density; a[i * 2 + 1] = o.y / density }
        }
    }

    fun scheduleRecognition() {
        recogJob?.cancel()
        recogJob = scope.launch {
            delay(350)
            recognised = InkRecognizer.recognize(inkDp())
        }
    }

    fun clear() { strokes.clear(); recognised = ""; recogJob?.cancel(); revision++ }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.sheet,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Draw, null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = p.text, modifier = Modifier.weight(1f))
                IconButton(onClick = { if (strokes.isNotEmpty()) { strokes.removeAt(strokes.lastIndex); revision++; scheduleRecognition() } }) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, "Undo", tint = p.text)
                }
                IconButton(onClick = { clear() }) { Icon(Icons.Outlined.Delete, "Clear", tint = p.text) }
            }

            val inkColor = p.text
            val lineColor = p.muted.copy(alpha = 0.35f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.row)
                    .border(1.dp, p.divider, RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val isPen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                            if (isPen) stylusSeen = true
                            // Palm rejection: once a pen was used, ignore finger touches.
                            if (stylusSeen && !isPen) return@awaitEachGesture
                            down.consume()
                            val stroke = LiveStroke()
                            stroke.points.add(down.position); stroke.times.add(down.uptimeMillis)
                            strokes.add(stroke)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                c.historical.forEach { h -> stroke.points.add(h.position); stroke.times.add(h.uptimeMillis) }
                                if (c.positionChange() != Offset.Zero) {
                                    stroke.points.add(c.position); stroke.times.add(c.uptimeMillis)
                                }
                                c.consume()
                                if (!c.pressed) break
                            }
                            revision++
                            scheduleRecognition()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(220.dp)) {
                    // writing guide lines
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                    listOf(0.42f, 0.72f).forEach { f ->
                        drawLine(lineColor, Offset(16.dp.toPx(), size.height * f), Offset(size.width - 16.dp.toPx(), size.height * f),
                            1.dp.toPx(), pathEffect = if (f < 0.5f) dash else null)
                    }
                    strokes.forEach { st ->
                        val pts = st.points
                        if (pts.size == 1) drawCircle(inkColor, 1.6.dp.toPx(), pts[0])
                        else if (pts.size > 1) {
                            val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y) }
                            drawPath(path, inkColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                if (strokes.isEmpty()) {
                    Text("Write here with your pen or finger", color = p.muted, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.Center))
                }
            }

            Spacer(Modifier.height(8.dp))
            val statusText = when {
                InkRecognizer.status.isNotBlank() -> InkRecognizer.status
                recognised.isNotBlank() -> "Reads as: $recognised"
                else -> " "
            }
            Text(statusText, fontSize = 13.sp, color = p.muted)
            Spacer(Modifier.height(8.dp))

            val hasInk = strokes.isNotEmpty()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = hasInk,
                    onClick = {
                        scope.launch {
                            recogJob?.cancel()
                            val ink = inkDp()
                            val text = if (InkRecognizer.ready) InkRecognizer.recognize(ink) else recognised
                            onAddInk(InkData(ink), text)
                            clear()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Draw, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp)); Text("Keep handwriting", maxLines = 1)
                }
                FilledTonalButton(
                    enabled = hasInk && InkRecognizer.ready,
                    onClick = {
                        scope.launch {
                            recogJob?.cancel()
                            val text = InkRecognizer.recognize(inkDp())
                            if (text.isNotBlank()) { onAddText(text); clear() } else recognised = "Couldn't read that, try again"
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.TextFields, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp)); Text("Add as text", maxLines = 1)
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Done") }
        }
    }
}
