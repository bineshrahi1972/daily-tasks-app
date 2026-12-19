package com.dailytasks.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "scans").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, context.packageName + ".files", file)
}

/** Camera button: take a photo of a paper list, or choose one from the gallery. */
@Composable
fun ScanButton(tint: Color, onImage: (Uri) -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pending?.let { Uri.parse(it) }
        if (ok && uri != null) onImage(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImage(uri)
    }
    androidx.compose.foundation.layout.Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Outlined.DocumentScanner, "Scan a paper list", tint = tint, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Take photo of a list") },
                leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                onClick = {
                    menu = false
                    val uri = newPhotoUri(context)
                    pending = uri.toString()
                    try {
                        camera.launch(uri)
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text("Choose photo") },
                leadingIcon = { Icon(Icons.Outlined.Image, null) },
                onClick = {
                    menu = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReviewSheet(vm: MainViewModel) {
    val state = vm.scan ?: return
    val p = LocalPalette.current
    ModalBottomSheet(
        onDismissRequest = { vm.closeScan() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 12.dp)
                .navigationBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DocumentScanner, null, tint = Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scanned list", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = p.text)
            }
            Spacer(Modifier.height(12.dp))
            when (state) {
                ScanState.Reading -> Row(Modifier.padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Reading your handwriting…", color = p.text)
                }
                is ScanState.Failed -> {
                    Text(state.message, color = Color(0xFFE53935))
                    TextButton(onClick = { vm.closeScan() }, modifier = Modifier.align(Alignment.End)) { Text("Close") }
                }
                is ScanState.Ready -> {
                    Text("Check each line, tap Shop / Task to choose where it goes.", fontSize = 13.sp, color = p.muted)
                    Spacer(Modifier.height(8.dp))
                    state.lines.forEachIndexed { i, line ->
                        ScanLineRow(
                            line = line,
                            target = vm.targetFor(line.isShopping)?.name ?: "",
                            onChange = { new -> vm.updateScanLines(state.lines.toMutableList().apply { set(i, new) }) },
                        )
                        Spacer(Modifier.height(5.dp))
                    }
                    Text(state.source, fontSize = 11.sp, color = p.muted, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    val count = state.lines.count { it.selected && it.text.isNotBlank() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { vm.closeScan() }) { Text("Cancel") }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { vm.addScanned() }, enabled = count > 0) {
                            Text("Add $count item" + if (count == 1) "" else "s")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanLineRow(line: ScanLine, target: String, onChange: (ScanLine) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (line.selected) p.row else p.subtle)
            .heightIn(min = 40.dp)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThinCheck(line.selected, if (line.selected) Accent else p.check, 18.dp, onClick = { onChange(line.copy(selected = !line.selected)) })
        BasicTextField(
            value = line.text,
            onValueChange = { onChange(line.copy(text = it)) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 15.sp, color = if (line.selected) p.text else p.muted),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier.weight(1f),
        )
        val c = if (line.isShopping) Color(0xFF2F6BFF) else Color(0xFF7E57C2)
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, c.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .clickable { onChange(line.copy(isShopping = !line.isShopping)) }
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(if (line.isShopping) Icons.Outlined.ShoppingCart else Icons.Outlined.Checklist, null, tint = c, modifier = Modifier.size(13.dp))
            Text(target.ifBlank { if (line.isShopping) "Shop" else "Task" }, fontSize = 11.sp, color = c, maxLines = 1)
        }
        if (line.duplicate) {
            Spacer(Modifier.width(6.dp))
            Text("already listed", fontSize = 10.sp, color = p.muted)
        }
    }
}
