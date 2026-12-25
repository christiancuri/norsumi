package com.norsumi.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.norsumi.app.R
import com.norsumi.app.ui.library.ItemsState
import com.norsumi.app.ui.library.ItemsViewModel
import com.norsumi.app.ui.theme.Motion
import com.norsumi.app.ui.theme.NorsumiTheme

/** Top bar shown over a grid while items are selected: count, select all, delete. Back clears it. */
@Composable
fun SelectionBar(state: ItemsState, vm: ItemsViewModel, modifier: Modifier = Modifier) {
    val colors = NorsumiTheme.colors
    val count = state.selectedItems.size
    var confirm by remember { mutableStateOf(false) }
    BackHandler(enabled = state.selected.isNotEmpty(), onBack = vm::clearSelection)

    AnimatedVisibility(
        state.selected.isNotEmpty(), modifier,
        enter = fadeIn(tween(Motion.Short)), exit = fadeOut(tween(Motion.Short)),
    ) {
        Row(
            Modifier.fillMaxWidth().background(colors.background).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = vm::clearSelection) { Icon(Icons.Outlined.Close, "Cancel selection") }
            Text("$count selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconButton(onClick = vm::selectAll) { Icon(Icons.Outlined.SelectAll, "Select all") }
            IconButton(onClick = { confirm = true }, enabled = count > 0) {
                Icon(Icons.Outlined.DeleteOutline, "Delete selected", tint = colors.destructive)
            }
        }
    }

    if (confirm && count > 0) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${pluralStringResource(R.plurals.items_count, count, count)}?") },
            text = {
                Text(
                    "Removed from your library for good, with the encrypted files. This can't be undone. " +
                        "Originals in your phone's gallery stay; Settings › Clean up screenshots removes both.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.deleteSelected() }) { Text("Delete", color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
