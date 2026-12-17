package com.ideanotes.pro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun FolderImportDialog(state: FolderImportState, importer: FolderImport, canConfirm: () -> Boolean) {
    val review = state as? FolderImportState.Review
    var copies by remember(state) { mutableStateOf(false) }
    val count = if (review == null) 0 else review.plan.additions.size + if (copies) review.plan.copies.size else 0
    AlertDialog(
        onDismissRequest = importer::dismiss,
        title = {
            Text(when (state) {
                is FolderImportState.Reading -> "Reading folder"
                is FolderImportState.Review -> "Review folder import"
                is FolderImportState.Saving -> "Saving notes"
                is FolderImportState.Message -> state.title
            })
        },
        text = {
            when (state) {
                is FolderImportState.Message -> Text(state.text)
                is FolderImportState.Review -> FolderReview(state, copies) { copies = it }
                else -> LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        dismissButton = {
            if (state !is FolderImportState.Saving && state !is FolderImportState.Message) {
                TextButton(onClick = importer::dismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            if (review != null) {
                Button(enabled = count > 0, onClick = { if (canConfirm()) importer.confirm(review, copies) else importer.dismiss() }) {
                    Text(if (count == 0) "Nothing selected" else "Import $count")
                }
            } else if (state is FolderImportState.Message) {
                TextButton(onClick = importer::dismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun FolderReview(review: FolderImportState.Review, copies: Boolean, change: (Boolean) -> Unit) {
    val plan = review.plan
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("New ${plan.additions.size}   ·   Conflicts ${plan.copies.size}   ·   Duplicates ${plan.duplicates}")
        if (review.scan.skipped > 0) Text("Skipped ${review.scan.skipped} unsupported or unreadable entries.")
        Text("Creates local notes from this preview, including subfolders. Duplicates are skipped. Source files and existing notes stay unchanged. No ongoing sync.")
        if (plan.copies.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().toggleable(copies, role = Role.Checkbox, onValueChange = change),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = copies, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text("Include renamed copies")
            }
            Text("Wiki links keep their original targets and may open existing notes.", style = MaterialTheme.typography.bodySmall)
            FolderRows(if (copies) "Renamed copies" else "Conflicts to skip", plan.copies)
        }
        FolderRows("New notes", plan.additions)
    }
}

@Composable
private fun FolderRows(label: String, files: List<FolderFile>) {
    if (files.isEmpty()) return
    HorizontalDivider()
    Text(label, style = MaterialTheme.typography.titleSmall)
    for (item in files) {
        Column {
            Text(item.title, style = MaterialTheme.typography.bodyMedium)
            Text(item.folder, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
