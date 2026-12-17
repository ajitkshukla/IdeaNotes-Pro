package com.ideanotes.pro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.data.NoteEntity
import java.util.Locale

internal data class RenameTarget(val id: Long, val title: String)

private fun String.wikiKey() = trim().lowercase(Locale.ROOT)

@Composable
internal fun RenameLinksDialog(
    original: RenameTarget,
    notes: List<NoteEntity>,
    backlinkCount: Int,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var draft by remember(original) { mutableStateOf(original.title) }
    val otherTitles = remember(original.id, notes) {
        notes.asSequence().filter { it.id != original.id }.map { it.title.wikiKey() }.toHashSet()
    }
    val error = when {
        original.title.wikiKey() in otherTitles -> "Another note has the original title. Make those titles unique first."
        draft.isBlank() -> "Enter a title."
        listOf(original.title, draft).any { title -> title.any { it in "[]|\r\n`" } } ->
            "Use single-line titles without brackets, backticks or vertical bars."
        draft.wikiKey() in otherTitles -> "Another note already uses this title."
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename and update links") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(original.title, style = MaterialTheme.typography.titleMedium)
                Text(if (backlinkCount == 1) "1 backlink" else "$backlinkCount backlinks")
                Text("This updates matching wiki links across your notes and keeps display aliases. Editing the title directly leaves links unchanged.")
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, label = { Text("New title") },
                    singleLine = true, isError = error != null, modifier = Modifier.fillMaxWidth()
                )
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = { onRename(draft.trim()) }, enabled = error == null && draft.trim() != original.title) {
                Text("Rename and update")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun WikiChoiceDialog(
    target: String,
    notes: List<NoteEntity>,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    val candidates = remember(notes, target) {
        val key = target.wikiKey()
        notes.filter { it.title.wikiKey() == key }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a linked note") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                if (candidates.isEmpty()) item { Text("No matching notes remain.") }
                items(candidates, key = { it.id }) { note ->
                    Column(Modifier.fillMaxWidth().clickable { onSelect(note.id) }.padding(vertical = 12.dp)) {
                        Text(note.folder.ifBlank { "General" } + " · #" + note.id,
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(note.body.take(144).trim().ifBlank { "No text preview" },
                            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
