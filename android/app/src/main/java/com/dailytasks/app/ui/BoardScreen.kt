package com.dailytasks.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailytasks.app.data.ColorStyle
import com.dailytasks.app.data.Item
import com.dailytasks.app.data.ListType
import com.dailytasks.app.data.Settings
import com.dailytasks.app.data.TaskList
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.Locale

@Composable
fun BoardScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val data = vm.data
    val settings = data.settings
    var showAddList by remember { mutableStateOf(false) }
    var editItemId by rememberSaveable { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        val dark = LocalPalette.current.dark
        AppBackground(settings.backgroundPath, settings.backgroundDim + if (dark) 0.25f else 0f)
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(
                settings.title, dark = dark,
                onToggleDark = { vm.updateSettings { it.copy(darkMode = !dark) } },
                onAddList = { showAddList = true }, onSettings = onOpenSettings,
                onBin = { vm.binOpen = true }, binCount = data.bin.size,
                drive = if (settings.driveUri != null && settings.driveAuto) vm.driveSync else null,
                onDrive = { vm.backupToDrive() },
            )

            val pagerState = rememberPagerState(
                initialPage = data.currentPage.coerceIn(0, data.lists.size)
            ) { data.lists.size + 1 }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { p ->
                    if (p < vm.data.lists.size) vm.setPage(p)
                }
            }
            LaunchedEffect(data.currentPage) {
                if (data.currentPage != pagerState.currentPage && data.currentPage <= data.lists.size)
                    pagerState.animateScrollToPage(data.currentPage)
            }

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(start = 14.dp, end = 40.dp),
                pageSpacing = 10.dp,
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                Box(
                    Modifier
                        .fillMaxHeight()
                        .padding(top = 10.dp, bottom = 12.dp)
                        .navigationBarsPadding()
                ) {
                    if (page < data.lists.size) {
                        ListColumn(
                            list = data.lists[page],
                            settings = settings,
                            vm = vm,
                            onEditItem = { editItemId = it },
                        )
                    } else {
                        AddListCard { showAddList = true }
                    }
                }
            }
            PageDots(count = data.lists.size, current = pagerState.currentPage)
        }
        NoticeBar(
            vm.notice, onDone = { vm.clearNotice() }, modifier = Modifier.align(Alignment.BottomCenter),
            actionLabel = if (vm.notice != null && vm.notice == vm.undoMessage) "Undo" else null,
            onAction = { vm.undoDelete() },
        )
    }

    if (showAddList) {
        ListDialog(
            title = "New list",
            initialName = "",
            initialType = ListType.TASKS,
            initialColor = 0xFF42A5F5,
            onDismiss = { showAddList = false },
            onConfirm = { name, type, color ->
                vm.addList(name, type, color)
                vm.setPage(vm.data.lists.size - 1)
                showAddList = false
            },
        )
    }
    editItemId?.let { id ->
        if (vm.findItem(id) == null) editItemId = null
        else ItemEditSheet(vm = vm, itemId = id, onDismiss = { editItemId = null })
    }
    if (vm.scan != null) ScanReviewSheet(vm)
    if (vm.binOpen) RecycleBinSheet(vm) { vm.binOpen = false }
}

@Composable
private fun TopBar(
    title: String, dark: Boolean, onToggleDark: () -> Unit, onAddList: () -> Unit, onSettings: () -> Unit,
    onBin: () -> Unit = {}, binCount: Int = 0, drive: DriveSync? = null, onDrive: () -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xF00B1E3F), Color(0xC00E2550))))
            .statusBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (drive != null) {
                // small cloud: saved / saving / not saved (tap to try again)
                Box(
                    Modifier.padding(start = 4.dp).size(32.dp).clip(CircleShape).clickable(onClick = onDrive),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when (drive) {
                            DriveSync.SAVED -> Icons.Outlined.CloudDone
                            DriveSync.FAILED -> Icons.Outlined.CloudOff
                            else -> Icons.Outlined.CloudUpload
                        },
                        when (drive) {
                            DriveSync.SAVED -> "Saved to Google Drive"
                            DriveSync.FAILED -> "Not saved to Google Drive, tap to try again"
                            else -> "Saving to Google Drive"
                        },
                        tint = if (drive == DriveSync.FAILED) Color(0xFFFFB74D) else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
          }
            IconButton(onClick = onToggleDark) {
                Icon(
                    if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    if (dark) "Day mode" else "Night mode",
                    tint = Color.White, modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onBin) {
                Box {
                    Icon(Icons.Outlined.DeleteOutline, "Recycle bin", tint = Color.White, modifier = Modifier.size(21.dp))
                    if (binCount > 0) Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(7.dp).clip(CircleShape).background(Color(0xFFFF8A65))
                    )
                }
            }
            IconButton(onClick = onAddList) {
                Icon(Icons.Outlined.Add, "New list", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, "Settings", tint = Color.White, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    if (count < 2) return
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(count + 1) { i ->
            val active = i == current
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (active) 16.dp else 6.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (active) 0.95f else 0.4f))
            )
        }
    }
}

@Composable
private fun AddListCard(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Add, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add another list", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ListColumn(
    list: TaskList,
    settings: Settings,
    vm: MainViewModel,
    onEditItem: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val accent = list.color.toColorOr(Accent)
    val active = list.items.filter { !it.done }
    val done = list.items.filter { it.done }
    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var penOpen by remember { mutableStateOf(false) }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) vm.addItems(list.id, text, split = settings.splitVoice)
    }
    val startVoice = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-AU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-AU")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what to add to ${list.name}")
        }
        try {
            voice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Voice input is not available on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    val lazyState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(lazyState) { from, to ->
        vm.moveItem(list.id, from.key, to.key)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardSurface)
    ) {
        // ---- header ----
        Box(Modifier.fillMaxWidth().height(3.dp).background(accent))
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 2.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (list.type == ListType.SHOPPING) Icons.Outlined.ShoppingCart else Icons.Outlined.Checklist,
                null, tint = accent, modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                list.name.uppercase(Locale.ROOT),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = InkDark,
                letterSpacing = 0.5.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("${active.size}", fontSize = 14.sp, color = Muted, fontWeight = FontWeight.SemiBold)
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, "List menu", tint = InkDark.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit list…") }, onClick = { menuOpen = false; renameOpen = true })
                    DropdownMenuItem(text = { Text("Print / save as PDF") },
                        onClick = { menuOpen = false; printLists(context, listOf(list), list.name) })
                    DropdownMenuItem(
                        text = { Text(if (list.showCompleted) "Hide completed" else "Show completed") },
                        onClick = { menuOpen = false; vm.toggleShowCompleted(list.id) })
                    DropdownMenuItem(text = { Text("Clear completed") },
                        onClick = { menuOpen = false; vm.clearCompleted(list.id) })
                    DropdownMenuItem(text = { Text("Move list left") }, onClick = { menuOpen = false; vm.moveList(list.id, -1) })
                    DropdownMenuItem(text = { Text("Move list right") }, onClick = { menuOpen = false; vm.moveList(list.id, 1) })
                    DropdownMenuItem(text = { Text("Recycle bin…") }, onClick = { menuOpen = false; vm.binOpen = true })
                    DropdownMenuItem(text = { Text("Delete list", color = Color(0xFFD32F2F)) },
                        onClick = { menuOpen = false; vm.deleteList(list.id) })
                }
            }
        }

        // ---- items ----
        LazyColumn(
            state = lazyState,
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(active, key = { it.id }) { item ->
                ReorderableItem(reorderState, key = item.id) { isDragging ->
                    ItemBlock(
                        item = item, listType = list.type, accent = accent, settings = settings,
                        dragging = isDragging, vm = vm, onEdit = onEditItem,
                        modifier = Modifier.longPressDraggableHandle(
                            onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        ),
                    )
                }
            }
            if (done.isNotEmpty()) {
                item(key = "__done_header") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { vm.toggleShowCompleted(list.id) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (list.showCompleted) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                            null, tint = Muted, modifier = Modifier.size(16.dp),
                        )
                        Text("Completed · ${done.size}", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (list.showCompleted) {
                    items(done, key = { it.id }) { item ->
                        ReorderableItem(reorderState, key = item.id, enabled = false) {
                            ItemBlock(
                                item = item, listType = list.type, accent = accent, settings = settings,
                                dragging = false, vm = vm, onEdit = onEditItem,
                            )
                        }
                    }
                }
            }
        }

        // ---- add row ----
        AddRow(
            adding = adding,
            accent = accent,
            onStart = { adding = true },
            onStop = { adding = false },
            onAdd = { vm.addItems(list.id, it) },
            onVoice = startVoice,
            onPen = { penOpen = true },
            onScan = { vm.scanImage(it, list.id) },
        )
    }

    if (penOpen) {
        HandwritingSheet(
            title = "Write in ${list.name}",
            onDismiss = { penOpen = false },
            onAddInk = { ink, text -> vm.addInkItem(list.id, ink, text) },
            onAddText = { vm.addItems(list.id, it) },
        )
    }

    if (renameOpen) {
        ListDialog(
            title = "Edit list",
            initialName = list.name,
            initialType = list.type,
            initialColor = list.color,
            onDismiss = { renameOpen = false },
            onConfirm = { name, type, color ->
                vm.renameList(list.id, name.ifBlank { list.name })
                vm.setListType(list.id, type)
                vm.setListColor(list.id, color)
                renameOpen = false
            },
        )
    }
}

@Composable
private fun AddRow(
    adding: Boolean,
    accent: Color,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onAdd: (String) -> Unit,
    onVoice: () -> Unit,
    onPen: () -> Unit,
    onScan: (android.net.Uri) -> Unit,
) {
    if (!adding) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onStart)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Add, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add", color = accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            ScanButton(tint = InkDark.copy(alpha = 0.75f), onImage = onScan)
            IconButton(onClick = onPen) {
                Icon(Icons.Outlined.Draw, "Write by hand", tint = InkDark.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onVoice) {
                Icon(Icons.Outlined.Mic, "Add by voice", tint = InkDark.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
            }
        }
    } else {
        var text by remember { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(LocalPalette.current.row)
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (text.isEmpty()) Text("Add an item…", color = Muted, fontSize = 15.sp)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = InkDark),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Done,
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (text.isBlank()) onStop() else { onAdd(text); text = "" }
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            ScanButton(tint = InkDark.copy(alpha = 0.75f), onImage = onScan)
            IconButton(onClick = onPen) {
                Icon(Icons.Outlined.Draw, "Write by hand", tint = InkDark.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onVoice) {
                Icon(Icons.Outlined.Mic, "Add by voice", tint = InkDark.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { if (text.isNotBlank()) onAdd(text); onStop() }) {
                Icon(Icons.Outlined.Close, "Close", tint = InkDark.copy(alpha = 0.6f), modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun ItemBlock(
    item: Item,
    listType: ListType,
    accent: Color,
    settings: Settings,
    dragging: Boolean,
    vm: MainViewModel,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val elevation by animateDpAsState(if (dragging) 10.dp else 0.6.dp, label = "elev")
    Column {
        ItemRow(
            item = item,
            accent = accent,
            height = settings.rowHeight,
            textSize = settings.textSize.toFloat(),
            elevation = elevation,
            indent = false,
            onToggle = { vm.toggleDone(item.id) },
            onClick = { onEdit(item.id) },
            onExpand = { vm.updateItem(item.id) { it.copy(expanded = !it.expanded) } },
            modifier = modifier,
            style = settings.colorStyle,
        )
        AnimatedVisibility(visible = item.expanded && item.subItems.isNotEmpty() && !dragging) {
            Column(
                Modifier.padding(start = 22.dp, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item.subItems.forEach { sub ->
                    ItemRow(
                        item = sub,
                        accent = accent,
                        height = (settings.rowHeight * 0.82f).toInt(),
                        textSize = settings.textSize - 1.5f,
                        elevation = 0.4.dp,
                        indent = true,
                        onToggle = { vm.toggleDone(sub.id) },
                        onClick = { onEdit(item.id) },
                        onExpand = {},
                        style = settings.colorStyle,
                    )
                }
            }
        }
    }
}

/** Outline style: thick coloured edge on the left, a clearly visible border elsewhere. */
val OUTLINE_LEFT = 7.dp
val OUTLINE_WIDTH = 2.dp

@Composable
fun ItemRow(
    item: Item,
    accent: Color,
    height: Int,
    textSize: Float,
    elevation: androidx.compose.ui.unit.Dp,
    indent: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    style: ColorStyle = ColorStyle.FILL,
) {
    val userColor = item.color?.let { Color(it) }
    val pal = LocalPalette.current
    val fillColor = style == ColorStyle.FILL
    // pale colours are made stronger so a border, stripe or circle in that colour stays visible
    val strong = userColor?.strongColor()?.let { if (item.done) it.copy(alpha = 0.5f) else it }
    val baseBg = if (fillColor && userColor != null) userColor else pal.row
    val bg = if (item.done) lerp(baseBg, pal.card.copy(alpha = 1f), 0.45f) else baseBg
    val fg = baseBg.contentColor()
    val checkColor = when {
        userColor == null -> if (item.done) accent else pal.check
        fillColor -> fg
        else -> strong!!
    }
    val outline = style == ColorStyle.OUTLINE && strong != null
    val corner = if (indent) 8.dp else 10.dp
    Surface(
        shape = RoundedCornerShape(corner),
        color = bg,
        shadowElevation = if (item.done) 0.dp else elevation,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .then(
                    when {
                        outline -> Modifier.drawBehind {
                            val w = OUTLINE_WIDTH.toPx()
                            drawRoundRect(
                                strong!!,
                                topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                                size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.toPx() - w / 2),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(w),
                            )
                            drawRect(strong, size = androidx.compose.ui.geometry.Size(OUTLINE_LEFT.toPx(), size.height))
                        }
                        style == ColorStyle.STRIPE && strong != null -> Modifier.drawBehind {
                            drawRect(strong, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height))
                        }
                        else -> Modifier
                    }
                )
                .clickable(onClick = onClick)
                .heightIn(min = height.dp)
                .padding(start = if (outline) OUTLINE_LEFT + 2.dp else 4.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThinCheck(
                checked = item.done,
                color = checkColor,
                size = (height * 0.5f).coerceIn(13f, 24f).dp,
                onClick = onToggle,
            )
            Spacer(Modifier.width(4.dp))
            val ink = item.ink
            if (ink != null) {
                Box(Modifier.weight(1f).padding(vertical = 3.dp)) {
                    InkView(
                        ink = ink,
                        color = if (item.done) fg.copy(alpha = 0.5f) else fg,
                        height = (height - 10).coerceAtLeast(16).dp,
                        strike = item.done,
                    )
                }
            } else Text(
                item.text,
                fontSize = textSize.sp,
                fontWeight = FontWeight.Medium,
                color = if (item.done) fg.copy(alpha = 0.55f) else fg,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            )
            if (item.subItems.isNotEmpty()) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onExpand)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${item.subItems.count { it.done }}/${item.subItems.size}",
                        fontSize = 11.sp, color = fg.copy(alpha = 0.6f),
                    )
                    Icon(
                        if (item.expanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                        "Sub-items", tint = fg.copy(alpha = 0.6f), modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}


/** Small message at the bottom, e.g. "Already on the list: Milk". Disappears by itself. */
@Composable
fun NoticeBar(
    text: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    LaunchedEffect(text) {
        if (text != null) { kotlinx.coroutines.delay(if (actionLabel != null) 6000 else 3200); onDone() }
    }
    AnimatedVisibility(visible = text != null, modifier = modifier) {
        Row(
            Modifier
                .navigationBarsPadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xEE1E2430))
                .clickable(onClick = onDone)
                .padding(start = 16.dp, end = if (actionLabel != null) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text ?: "", color = Color.White, fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 12.dp).weight(1f, fill = false))
            if (actionLabel != null) {
                TextButton(onClick = onAction) { Text(actionLabel, color = Color(0xFF8AB4FF), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
