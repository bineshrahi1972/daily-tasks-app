package com.dailytasks.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

val Navy = Color(0xFF0B1E3F)
val Accent = Color(0xFF2F6BFF)
private val InkConst = Color(0xFF1E2430)

/** Colours that change between day and night mode. */
data class Palette(
    val dark: Boolean,
    val card: Color,
    val row: Color,
    val text: Color,
    val muted: Color,
    val sheet: Color,
    val subtle: Color,
    val divider: Color,
    val check: Color,
    val best: Color,
)

val DayPalette = Palette(
    dark = false, card = Color(0xF2F3F5FA), row = Color.White, text = InkConst, muted = Color(0xFF8A93A6),
    sheet = Color(0xFFF7F8FC), subtle = Color(0xFFF3F5FA), divider = Color(0x14000000),
    check = Color(0xFF7A8396), best = Color(0xFFE8F5E9),
)
val NightPalette = Palette(
    dark = true, card = Color(0xF0141925), row = Color(0xFF222938), text = Color(0xFFE6EAF2), muted = Color(0xFF8E98AC),
    sheet = Color(0xFF181D29), subtle = Color(0xFF262D3C), divider = Color(0x22FFFFFF),
    check = Color(0xFF8E98AC), best = Color(0xFF1E3A2A),
)

val LocalPalette = staticCompositionLocalOf { DayPalette }

val InkDark: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
val CardSurface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card

@Composable
fun AppTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF7FA2FF),
        onPrimary = Color(0xFF0B1E3F),
        secondary = Color(0xFF9FA8DA),
        secondaryContainer = Color(0xFF2A3656),
        onSecondaryContainer = Color(0xFFDCE6FF),
        primaryContainer = Color(0xFF2A3656),
        surface = NightPalette.sheet,
        background = NightPalette.sheet,
        surfaceContainerHigh = Color(0xFF222938),
        surfaceContainerHighest = Color(0xFF2A3242),
        onSurface = NightPalette.text,
    ) else lightColorScheme(
            primary = Accent,
            secondary = Color(0xFF5C6BC0),
            secondaryContainer = Color(0xFFDCE6FF),
            onSecondaryContainer = Color(0xFF14306E),
            primaryContainer = Color(0xFFDCE6FF),
            surfaceContainerHighest = Color(0xFFE6EAF4),
            surface = Color(0xFFF7F8FC),
            background = Color(0xFFF7F8FC),
            onSurface = InkConst,
        )
    CompositionLocalProvider(LocalPalette provides if (dark) NightPalette else DayPalette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

fun Long?.toColorOr(default: Color) = if (this == null) default else Color(this)
fun Color.contentColor(): Color = if (luminance() > 0.55f) InkConst else Color(0xFFF2F4F8)

val PALETTE: List<Long> = listOf(
    // vivid
    0xFFEF5350, 0xFFFF7043, 0xFFFFA726, 0xFFFFCA28, 0xFFD4E157, 0xFF66BB6A,
    0xFF26A69A, 0xFF26C6DA, 0xFF42A5F5, 0xFF5C6BC0, 0xFF7E57C2, 0xFFAB47BC,
    0xFFEC407A, 0xFF8D6E63, 0xFF78909C, 0xFF263238,
    // pastel
    0xFFFFCDD2, 0xFFFFE0B2, 0xFFFFF9C4, 0xFFC8E6C9, 0xFFB2EBF2, 0xFFBBDEFB,
    0xFFD1C4E9, 0xFFF8BBD0,
)

/** Thin round check box (1.4dp stroke) like the reference screenshot. */
@Composable
fun ThinCheck(
    checked: Boolean,
    color: Color,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size + 10.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = 1.4.dp.toPx()
            val r = this.size.minDimension / 2f
            if (checked) {
                drawCircle(color, radius = r)
                val p = Path().apply {
                    moveTo(r * 0.55f, r * 1.02f)
                    lineTo(r * 0.88f, r * 1.35f)
                    lineTo(r * 1.45f, r * 0.68f)
                }
                val checkColor = color.contentColor()
                drawPath(p, checkColor, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                drawCircle(color, radius = r - stroke / 2, style = Stroke(stroke))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPalette(selected: Long?, onSelect: (Long?) -> Unit, allowNone: Boolean = true) {
    var showPicker by remember { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (allowNone) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(if (selected == null) 2.dp else 1.dp, if (selected == null) Accent else Color(0xFFCFD5E2), CircleShape)
                    .clickable { onSelect(null) },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(16.dp)) {
                    drawLine(Color(0xFFE53935), Offset(0f, size.height), Offset(size.width, 0f), 1.5.dp.toPx())
                }
            }
        }
        PALETTE.forEach { c ->
            val col = Color(c)
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(if (selected == c) 2.dp else 0.5.dp, if (selected == c) Accent else Color(0x22000000), CircleShape)
                    .clickable { onSelect(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (selected == c) Icon(Icons.Outlined.Check, null, tint = col.contentColor(), modifier = Modifier.size(16.dp))
            }
        }
        val custom = selected != null && selected !in PALETTE
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (custom) Brush.linearGradient(listOf(Color(selected!!), Color(selected)))
                    else Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
                )
                .border(if (custom) 2.dp else 0.dp, Accent, CircleShape)
                .clickable { showPicker = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Add, "Custom colour", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
    if (showPicker) {
        ColorPickerDialog(
            initial = selected ?: 0xFF42A5F5,
            onDismiss = { showPicker = false },
            onPick = { onSelect(it); showPicker = false },
        )
    }
}

@Composable
fun ColorPickerDialog(initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toInt(), it) }
    }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    val current = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom colour") },
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(current),
                    contentAlignment = Alignment.Center,
                ) { Text("Preview", color = current.contentColor(), fontSize = 14.sp) }
                Spacer(Modifier.height(16.dp))
                Text("Hue", fontSize = 12.sp, color = Muted)
                GradientSlider(h, 0f..360f, { h = it },
                    Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }))
                Text("Saturation", fontSize = 12.sp, color = Muted)
                GradientSlider(s, 0f..1f, { s = it },
                    Brush.horizontalGradient(listOf(
                        Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 0f, v))),
                        Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, v))))))
                Text("Brightness", fontSize = 12.sp, color = Muted)
                GradientSlider(v, 0f..1f, { v = it },
                    Brush.horizontalGradient(listOf(Color.Black,
                        Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, 1f))))))
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(current.toArgb().toLong() and 0xFFFFFFFFL) }) { Text("Use colour") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GradientSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, brush: Brush) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(brush)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
            ),
        )
    }
}

/** User picked photo, or a default night-sky gradient. */
@Composable
fun AppBackground(path: String?, dim: Float) {
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) { decodeSampled(path, 1800) }
    }
    Box(Modifier.fillMaxSize()) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            DefaultBackground()
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f))))
    }
}

@Composable
private fun DefaultBackground() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF0B1E3F), Color(0xFF16337A), Color(0xFF2B2A85), Color(0xFF4A1F7A))
            )
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0x662EC5FF), Color.Transparent),
                center = Offset(size.width * 0.15f, size.height * 0.25f), radius = size.width * 0.8f),
            radius = size.width * 0.8f, center = Offset(size.width * 0.15f, size.height * 0.25f),
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0x55FF5ACD), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.75f), radius = size.width * 0.9f),
            radius = size.width * 0.9f, center = Offset(size.width * 0.95f, size.height * 0.75f),
        )
        // tiny stars
        val rnd = java.util.Random(7)
        repeat(70) {
            drawCircle(
                Color.White.copy(alpha = 0.15f + rnd.nextFloat() * 0.5f),
                radius = (0.6f + rnd.nextFloat() * 1.4f).dp.toPx(),
                center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height * 0.7f),
            )
        }
        // soft city skyline silhouette
        val base = size.height
        val skyline = Path().apply {
            moveTo(0f, base)
            var x = 0f
            val r2 = java.util.Random(3)
            while (x < size.width) {
                val w = size.width * (0.04f + r2.nextFloat() * 0.07f)
                val h = size.height * (0.06f + r2.nextFloat() * 0.18f)
                lineTo(x, base - h); lineTo(x + w, base - h)
                x += w
            }
            lineTo(size.width, base); close()
        }
        drawPath(skyline, Color(0x400A0F2A))
    }
}

private fun decodeSampled(path: String, maxSide: Int): ImageBitmap? = runCatching {
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder respects the photo's EXIF rotation.
        val src = android.graphics.ImageDecoder.createSource(java.io.File(path))
        return@runCatching android.graphics.ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            var sample = 1
            while (maxOf(info.size.width, info.size.height) / sample > maxSide) sample *= 2
            dec.setTargetSampleSize(sample)
        }.asImageBitmap()
    }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, opts)
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / sample > maxSide) sample *= 2
    val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    bmp?.asImageBitmap()
}.getOrNull()

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        letterSpacing = 1.sp,
        fontWeight = FontWeight.SemiBold,
        color = Muted,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun RowSpaced(content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}


/**
 * A stronger version of a (possibly pale) colour, used where the colour is only a line or a dot:
 * pastel yellow becomes gold, light blue becomes a clear blue. Strong colours stay as they are.
 */
fun Color.strongColor(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), hsv)
    if (hsv[1] < 0.08f) {
        hsv[2] = hsv[2].coerceAtMost(0.62f) // white / grey -> mid grey
    } else {
        hsv[1] = hsv[1].coerceAtLeast(0.65f)
        hsv[2] = hsv[2].coerceAtMost(0.86f)
    }
    return Color(android.graphics.Color.HSVToColor(hsv))
}
