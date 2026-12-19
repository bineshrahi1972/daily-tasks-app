package com.dailytasks.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailytasks.app.data.Item
import com.dailytasks.app.data.ListType
import com.dailytasks.app.data.PriceStatus
import sh.calvin.reorderable.ReorderableColumn
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemEditSheet(vm: MainViewModel, itemId: String, onDismiss: () -> Unit, onShowPrice: () -> Unit) {
    val found = vm.findItem(itemId) ?: return
    val (list, item) = found
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val isTopLevel = list.items.any { it.id == itemId }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = LocalPalette.current.sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
        ) {
            item.ink?.let { ink ->
                SectionLabel("Your handwriting")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LocalPalette.current.row)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { InkView(ink, InkDark, 48.dp) }
                    TextButton(onClick = { vm.updateItem(itemId) { it.copy(ink = null) } }, enabled = item.text.isNotBlank()) {
                        Text("Show as text")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = item.text,
                onValueChange = { t -> vm.updateItem(itemId) { it.copy(text = t) } },
                label = { Text(if (item.ink != null) "Recognised text (used for price search)" else "Item") },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Colour")
            ColorPalette(selected = item.color, onSelect = { c -> vm.updateItem(itemId) { it.copy(color = c) } })

            if (isTopLevel) {
                SectionLabel("Sub-items")
                if (item.subItems.isNotEmpty()) {
                    ReorderableColumn(
                        list = item.subItems,
                        onSettle = { from, to -> vm.moveSubItem(itemId, from, to) },
                        onMove = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) { _, sub, isDragging ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isDragging) LocalPalette.current.subtle else LocalPalette.current.row)
                                        .heightIn(min = 36.dp)
                                        .padding(end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.DragIndicator, "Drag",
                                        tint = Muted,
                                        modifier = Modifier.draggableHandle().padding(start = 6.dp).size(18.dp),
                                    )
                                    ThinCheck(sub.done, if (sub.done) Accent else LocalPalette.current.check, 16.dp,
                                        onClick = { vm.toggleDone(sub.id) })
                                    if (sub.ink != null) Box(Modifier.weight(1f)) {
                                        InkView(sub.ink, if (sub.done) Muted else InkDark, 26.dp, strike = sub.done)
                                    } else Text(
                                        sub.text,
                                        fontSize = 14.sp,
                                        textDecoration = if (sub.done) TextDecoration.LineThrough else null,
                                        color = if (sub.done) Muted else InkDark,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { vm.deleteItem(sub.id) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Outlined.Close, "Remove", tint = Muted, modifier = Modifier.size(16.dp))
                                    }
                                }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                var subText by remember { mutableStateOf("") }
                var subPen by remember { mutableStateOf(false) }
                if (subPen) {
                    HandwritingSheet(
                        title = "Sub-item for ${item.text.ifBlank { "this item" }}",
                        onDismiss = { subPen = false },
                        onAddInk = { ink, text -> vm.addInkItem(list.id, ink, text, parentId = itemId) },
                        onAddText = { vm.addItems(list.id, it, parentId = itemId) },
                    )
                }
                OutlinedTextField(
                    value = subText,
                    onValueChange = { subText = it },
                    placeholder = { Text("Add a sub-item") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                    keyboardActions = KeyboardActions(onDone = {
                        if (subText.isNotBlank()) { vm.addItems(list.id, subText, parentId = itemId); subText = "" }
                    }),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { subPen = true }) { Icon(Icons.Outlined.Draw, "Write sub-item by hand") }
                            IconButton(onClick = {
                                if (subText.isNotBlank()) { vm.addItems(list.id, subText, parentId = itemId); subText = "" }
                            }) { Icon(Icons.Outlined.Add, "Add sub-item") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (isTopLevel && list.type == ListType.SHOPPING) {
                SectionLabel("Best price")
                PriceSummary(item, onRefresh = { vm.fetchPrice(itemId) }, onDetails = onShowPrice)
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = LocalPalette.current.divider)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isTopLevel && vm.data.lists.size > 1) {
                    var moveOpen by remember { mutableStateOf(false) }
                    Column {
                        OutlinedButton(onClick = { moveOpen = true }) {
                            Icon(Icons.Outlined.SwapHoriz, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Move to…")
                        }
                        DropdownMenu(expanded = moveOpen, onDismissRequest = { moveOpen = false }) {
                            vm.data.lists.filter { it.id != list.id }.forEach { target ->
                                DropdownMenuItem(
                                    text = { Text(target.name) },
                                    onClick = { moveOpen = false; vm.moveItemToList(itemId, target.id); onDismiss() },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onDismiss(); vm.deleteItem(itemId) }) {
                    Icon(Icons.Outlined.Delete, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete", color = Color(0xFFD32F2F))
                }
            }
        }
    }
}

@Composable
private fun PriceSummary(item: Item, onRefresh: () -> Unit, onDetails: () -> Unit) {
    val p = item.price
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LocalPalette.current.row)
            .border(1.dp, LocalPalette.current.divider, RoundedCornerShape(12.dp))
            .clickable(enabled = p?.status == PriceStatus.OK || p?.status == PriceStatus.NOT_FOUND, onClick = onDetails)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            when (p?.status) {
                null -> Text("Not searched yet", color = Muted, fontSize = 14.sp)
                PriceStatus.LOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(strokeWidth = 1.5.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Searching stores…", fontSize = 14.sp, color = Muted)
                }
                PriceStatus.OK -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((if (p.estimated) "≈" else "") + formatPrice(p.best?.price), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16803C))
                        Spacer(Modifier.width(8.dp))
                        StorePill(p.best?.store ?: "", small = false)
                    }
                    Text(p.best?.product ?: "", fontSize = 13.sp, color = InkDark)
                    if (p.offers.size > 1) Text("Tap to compare ${p.offers.size} stores", fontSize = 12.sp, color = Accent)
                }
                PriceStatus.NOT_FOUND -> Text(p.note.ifBlank { "Not found at the selected stores" }, fontSize = 14.sp, color = Muted)
                PriceStatus.ERROR -> Text(p.note, fontSize = 13.sp, color = Color(0xFFD32F2F))
            }
        }
        FilledTonalButton(onClick = onRefresh, enabled = p?.status != PriceStatus.LOADING) {
            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (p == null) "Search" else "Refresh")
        }
    }
}

@Composable
fun PriceDialog(item: Item, onRefresh: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val p = item.price
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (p?.status) {
                    null -> Text("No price yet.")
                    PriceStatus.LOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(strokeWidth = 1.5.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp)); Text("Searching stores…")
                    }
                    PriceStatus.ERROR -> Text(p.note, color = Color(0xFFD32F2F))
                    else -> {
                        val offers = p.offers.ifEmpty { listOfNotNull(p.best) }
                        if (offers.isEmpty()) Text(p.note.ifBlank { "Not found at the selected stores." })
                        offers.forEachIndexed { i, o ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (i == 0) LocalPalette.current.best else LocalPalette.current.subtle)
                                    .clickable(enabled = o.url.startsWith("http")) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(o.url))) }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StorePill(o.store, small = false)
                                        if (i == 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Text("CHEAPEST", fontSize = 10.sp, color = Color(0xFF16803C), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Text(o.product, fontSize = 13.sp, color = InkDark)
                                    if (o.unit.isNotBlank()) Text(o.unit, fontSize = 11.sp, color = Muted)
                                }
                                Text(formatPrice(o.price), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkDark)
                                if (o.url.startsWith("http")) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open", tint = Muted, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        if (p.note.isNotBlank() && offers.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp)); Text(p.note, fontSize = 12.sp, color = Muted)
                        }
                        if (p.updatedAt > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Checked " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(p.updatedAt)) +
                                    " · prices found by AI, please double-check in store",
                                fontSize = 11.sp, color = Muted,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = onRefresh, enabled = p?.status != PriceStatus.LOADING) { Text("Search again") }
        },
    )
}

@Composable
fun ListDialog(
    title: String,
    initialName: String,
    initialType: ListType,
    initialColor: Long?,
    onDismiss: () -> Unit,
    onConfirm: (String, ListType, Long?) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var type by remember { mutableStateOf(initialType) }
    var color by remember { mutableStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                SectionLabel("Type")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypeChip("Tasks", Icons.Outlined.Checklist, type == ListType.TASKS, Modifier.weight(1f)) { type = ListType.TASKS }
                    TypeChip("Shopping", Icons.Outlined.ShoppingCart, type == ListType.SHOPPING, Modifier.weight(1f)) { type = ListType.SHOPPING }
                }
                if (type == ListType.SHOPPING) {
                    Text("Shopping lists look up the cheapest price with AI.", fontSize = 12.sp, color = Muted,
                        modifier = Modifier.padding(top = 6.dp))
                }
                SectionLabel("Colour")
                ColorPalette(selected = color, onSelect = { color = it }, allowNone = false)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, type, color) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TypeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent.copy(alpha = 0.12f) else Color.Transparent)
            .border(1.dp, if (selected) Accent else Color(0x22000000), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) Accent else Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (selected) Accent else InkDark, fontWeight = FontWeight.Medium)
    }
}
