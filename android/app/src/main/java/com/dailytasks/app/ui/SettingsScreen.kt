package com.dailytasks.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.outlined.DeleteOutline
import com.dailytasks.app.data.BIN_DAYS
import com.dailytasks.app.data.ColorStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailytasks.app.data.Item

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = vm.data.settings
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setBackground(uri)
    }

    vm.pendingRestore?.let { (_, summary) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.cancelRestore() },
            title = { Text("Restore backup?") },
            text = { Text("$summary\n\nThis replaces the lists you have now. (A copy of your current lists is kept on the phone.)") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.confirmRestore() }) { Text("Restore") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.cancelRestore() }) { Text("Cancel") } },
        )
    }
    Box(Modifier.fillMaxSize()) {
        AppBackground(s.backgroundPath, s.backgroundDim + if (LocalPalette.current.dark) 0.25f else 0f)
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xF00B1E3F))
                    .statusBarsPadding()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Text("Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card("Appearance") {
                    OutlinedTextField(
                        value = s.title, onValueChange = { t -> vm.updateSettings { it.copy(title = t) } },
                        label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    SectionLabel("Day / night")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val modes = listOf<Pair<String, Boolean?>>("Auto" to null, "Day" to false, "Night" to true)
                        modes.forEachIndexed { i, (label, value) ->
                            SegmentedButton(
                                selected = s.darkMode == value,
                                onClick = { vm.updateSettings { it.copy(darkMode = value) } },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(label) }
                        }
                    }
                    SectionLabel("Background image")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Outlined.Image, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("Choose photo")
                        }
                        if (s.backgroundPath != null) OutlinedButton(onClick = { vm.resetBackground() }) { Text("Default") }
                    }
                    LabeledSlider("Darken background", s.backgroundDim, 0f..0.8f, "${(s.backgroundDim * 100).toInt()}%") { v ->
                        vm.updateSettings { it.copy(backgroundDim = v) }
                    }
                    LabeledSlider("Row height", s.rowHeight.toFloat(), 26f..56f, "${s.rowHeight} dp") { v ->
                        vm.updateSettings { it.copy(rowHeight = v.toInt()) }
                    }
                    LabeledSlider("Text size", s.textSize.toFloat(), 11f..20f, "${s.textSize} sp") { v ->
                        vm.updateSettings { it.copy(textSize = v.toInt()) }
                    }
                    SectionLabel("Item colour style")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val styles = ColorStyle.entries
                        styles.forEachIndexed { i, st ->
                            SegmentedButton(
                                selected = s.colorStyle == st,
                                onClick = { vm.updateSettings { it.copy(colorStyle = st) } },
                                shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                            ) { Text(st.label) }
                        }
                    }
                    Text(
                        when (s.colorStyle) {
                            ColorStyle.FILL -> "The colour fills the whole row."
                            ColorStyle.OUTLINE -> "A coloured border around the row, thick on the left."
                            ColorStyle.STRIPE -> "Just a coloured circle and a thin stripe."
                        },
                        fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp),
                    )
                    SectionLabel("Preview")
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(CardSurface).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        listOf(Item(text = "Bread"), Item(text = "Olive oil", color = 0xFFFFF9C4), Item(text = "Coffee", color = 0xFF42A5F5)).forEach {
                            ItemRow(it, Accent, s.rowHeight, s.textSize.toFloat(), 0.6.dp, false, {}, {}, {},
                                style = s.colorStyle)
                        }
                    }
                }

                Card("Scanning paper lists") {
                    Text(
                        "When you scan a handwritten list with the camera, Gemini reads your handwriting " +
                            "and sorts each line into shopping or tasks. Without a key the phone's own reader is used (less accurate).",
                        fontSize = 13.sp, color = Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyField("Gemini API key", s.geminiKey) { k -> vm.updateSettings { it.copy(geminiKey = k) } }
                    Text("Get one free at aistudio.google.com → Get API key", fontSize = 12.sp, color = Muted)
                    OutlinedTextField(
                        value = s.geminiModel, onValueChange = { m -> vm.updateSettings { it.copy(geminiModel = m) } },
                        label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }

                Card("Google Drive backup") {
                    val driveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                        if (uri != null) vm.connectDrive(uri)
                    }
                    if (s.driveUri == null) {
                        Text(
                            "Keep a copy of all your lists in your own Google Drive. Tap Connect, choose \"Drive\" " +
                                "in the menu, pick a folder and tap Save. After that every change (adding, ticking, deleting…) " +
                                "is saved to that file by itself within a few seconds.",
                            fontSize = 13.sp, color = Muted,
                        )
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(onClick = { driveLauncher.launch("daily-lists-backup.json") }) {
                            Icon(Icons.Outlined.CloudUpload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("Connect Google Drive")
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudDone, null, tint = Color(0xFF16A34A), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.driveName, fontSize = 14.sp, color = InkDark, fontWeight = FontWeight.Medium)
                                Text(
                                    if (s.driveLast > 0) "Last backup: " + java.text.DateFormat.getDateTimeInstance(
                                        java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(s.driveLast))
                                    else "Not backed up yet",
                                    fontSize = 12.sp, color = Muted,
                                )
                            }
                        }
                        SwitchRow("Save every change to Drive automatically", s.driveAuto) { v ->
                            vm.updateSettings { it.copy(driveAuto = v) }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalButton(onClick = { vm.backupToDrive() }) {
                                Icon(Icons.Outlined.CloudUpload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text("Back up now")
                            }
                            OutlinedButton(onClick = { vm.restoreFromDrive() }) {
                                Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text("Restore from Drive")
                            }
                            androidx.compose.material3.TextButton(onClick = { vm.disconnectDrive() }) { Text("Disconnect") }
                        }
                    }
                }

                Card("Backup & print") {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                        if (uri != null) vm.saveBackupTo(uri)
                    }
                    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) vm.openBackup(uri)
                    }
                    Text(
                        "A backup holds all your lists, sub-items, colours and handwriting. Your API keys are never put in a backup.",
                        fontSize = 13.sp, color = Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalButton(onClick = { saveLauncher.launch(Backup.fileName()) }) {
                            Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Save backup")
                        }
                        FilledTonalButton(onClick = {
                            val uri = vm.backupFileForSharing()
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Daily Lists backup")
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(android.content.Intent.createChooser(send, "Send backup to…"))
                        }) {
                            Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Send backup")
                        }
                        OutlinedButton(onClick = { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }) {
                            Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Restore")
                        }
                        OutlinedButton(onClick = { printLists(ctx, vm.data.lists, vm.data.settings.title) }) {
                            Icon(Icons.Outlined.Print, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Print all lists")
                        }
                    }
                }

                Card("Recycle bin") {
                    Text(
                        "Deleted items and lists are kept for $BIN_DAYS days, so you can put them back.",
                        fontSize = 13.sp, color = Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { vm.binOpen = true }) {
                        Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (vm.data.bin.isEmpty()) "Open Recycle bin" else "Open Recycle bin (${vm.data.bin.size})")
                    }
                }

                Card("Voice") {
                    SwitchRow("Split voice input into several items (\"milk and eggs\" → 2 items)", s.splitVoice) { v ->
                        vm.updateSettings { it.copy(splitVoice = v) }
                    }
                }

                Text(
                    "Tips: tap the pen to write by hand (keep your handwriting or turn it into text) • long-press and drag an item to reorder it • tap an item to change its colour, add sub-items " +
                        "or move it • tap the circle to tick it off, it moves to the bottom.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
        NoticeBar(vm.notice, onDone = { vm.clearNotice() }, modifier = Modifier.align(Alignment.BottomCenter))
    }
    if (vm.binOpen) RecycleBinSheet(vm) { vm.binOpen = false }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LocalPalette.current.sheet.copy(alpha = 0.97f))
            .padding(16.dp)
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(top = 6.dp)) {
        Row {
            Text(label, fontSize = 14.sp, color = InkDark, modifier = Modifier.weight(1f))
            Text(valueText, fontSize = 13.sp, color = Muted)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = InkDark, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun KeyField(label: String, value: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.trim()) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Show key")
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
