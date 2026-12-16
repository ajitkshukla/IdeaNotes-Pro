package com.ideanotes.pro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.data.NoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal fun MentionsDialog(notes: List<NoteEntity>, current: Long, title: String, open: (Long) -> Unit, close: () -> Unit) {
    val hits by produceState<List<Pair<NoteEntity, String>>?>(null, notes, current, title) {
        value = null
        value = withContext(Dispatchers.Default) {
            val search = NoteSearch("", "All", null)
            notes.mapNotNull { note ->
                ensureActive()
                if (note.id == current) return@mapNotNull null
                val pos = unlinkedMention(note.body, title)
                if (pos < 0) null else note to search.excerptAt(note.body, pos)
            }
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Unlinked mentions") },
        text = {
            Column {
                Text("“$title” outside wiki links", maxLines = 2)
                val results = hits
                when {
                    results == null -> LinearProgressIndicator()
                    results.isEmpty() -> Text("No other notes mention this title.")
                    else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(results, key = { it.first.id }) { (note, excerpt) ->
                            Column(Modifier.fillMaxWidth().clickable { open(note.id) }.padding(vertical = 12.dp)) {
                                Text(note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall)
                                Text(excerpt, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}
