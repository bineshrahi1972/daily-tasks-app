package com.dailytasks.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailytasks.app.data.BIN_DAYS
import com.dailytasks.app.data.BinEntry
import com.dailytasks.app.data.ListType

/** "just now", "5 min ago", "3 h ago", "2 days ago" */
fun timeAgo(t: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - t) / 60_000
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        m < 60 * 24 -> "${m / 60} h ago"
        m < 60 * 48 -> "yesterday"
        else -> "${m / (60 * 24)} days ago"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val bin = vm.data.bin
    var confirmEmpty by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.sheet,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Recycle bin", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = p.text, modifier = Modifier.weight(1f))
                if (bin.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty bin", color = Color(0xFFD32F2F)) }
            }
            Text(
                "Deleted items and lists stay here for $BIN_DAYS days. Tap Restore to put one back where it was.",
                fontSize = 13.sp, color = p.muted, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            if (bin.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    Text("The bin is empty", color = p.muted, fontSize = 15.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.heightIn(max = 520.dp).padding(bottom = 12.dp),
                ) {
                    items(bin, key = { it.id }) { e -> BinRow(e, vm) }
                }
            }
        }
    }
    if (confirmEmpty) AlertDialog(
        onDismissRequest = { confirmEmpty = false },
        title = { Text("Empty the Recycle bin?") },
        text = { Text("${bin.size} deleted thing${if (bin.size == 1) "" else "s"} will be gone for good.") },
        confirmButton = { TextButton(onClick = { vm.emptyBin(); confirmEmpty = false }) { Text("Empty bin", color = Color(0xFFD32F2F)) } },
        dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
    )
}

@Composable
private fun BinRow(e: BinEntry, vm: MainViewModel) {
    val p = LocalPalette.current
    val item = e.item
    val list = e.list
    val dot = (item?.color ?: list?.color)?.let { Color(it).strongColor() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(p.row)
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (list != null) {
            Icon(
                if (list.type == ListType.SHOPPING) Icons.Outlined.ShoppingCart else Icons.Outlined.Checklist, null,
                tint = dot ?: Accent, modifier = Modifier.size(16.dp),
            )
        } else {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dot ?: p.check.copy(alpha = 0.35f)))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val ink = item?.ink
            if (ink != null && item.text.isBlank()) InkView(ink, p.text, 22.dp)
            else Text(
                if (list != null) "List: ${list.name}" else item?.text.orEmpty(),
                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val extra = when {
                list != null -> "${list.items.size} item${if (list.items.size == 1) "" else "s"}"
                item != null && item.subItems.isNotEmpty() -> "+${item.subItems.size} sub-item${if (item.subItems.size == 1) "" else "s"}"
                else -> null
            }
            val from = if (list != null) null else if (e.parentId != null) "sub-item in ${e.listName}" else "from ${e.listName}"
            Text(
                listOfNotNull(from, extra, timeAgo(e.deletedAt)).joinToString(" · "),
                fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = { vm.restoreFromBin(e.id) }) {
            Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text("Restore")
        }
        IconButton(onClick = { vm.deleteForever(e.id) }) {
            Icon(Icons.Outlined.DeleteForever, "Delete forever", tint = p.muted, modifier = Modifier.size(19.dp))
        }
    }
}
