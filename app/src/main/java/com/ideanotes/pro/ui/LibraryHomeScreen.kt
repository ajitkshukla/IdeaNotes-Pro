package com.ideanotes.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.countWordsAndChars
import java.util.Calendar

@Composable
internal fun LibraryHomeScreen(
    allNotes: List<NoteEntity>,
    notes: List<NoteEntity>,
    searching: Boolean,
    search: NoteSearch,
    activeNoteId: Long?,
    searchQuery: String,
    availableFolders: List<String>,
    selectedFolder: String,
    availableTags: List<String>,
    selectedTag: String?,
    openTasksTotal: Int,
    isSyncingDrive: Boolean,
    eInkMode: Boolean,
    darkMode: Boolean,
    dailyNotesEnabled: Boolean,
    templatesEnabled: Boolean,
    flashcardsEnabled: Boolean,
    dataviewEnabled: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (String) -> Unit,
    onSelectTag: (String) -> Unit,
    onResetFilters: () -> Unit,
    onResumeLastNote: () -> Unit,
    onNewNote: () -> Unit,
    onImportPdf: () -> Unit,
    onOpenDailyNote: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenDataview: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenGemini: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackupDrive: () -> Unit,
    onRestoreDrive: () -> Unit,
    onToggleEInkMode: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onSelectNote: (NoteEntity) -> Unit,
    onTogglePinNote: (Long) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit
) {
    var searchHelp by remember { mutableStateOf(false) }
    var sortModeName by rememberSaveable { mutableStateOf(LibrarySortMode.RECENT.name) }
    val sortMode = runCatching { LibrarySortMode.valueOf(sortModeName) }.getOrDefault(LibrarySortMode.RECENT)

    val nowMillis = remember(allNotes.size) { System.currentTimeMillis() }
    val greeting = remember(nowMillis) {
        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        LibraryHomePolicy.greetingForHour(hour)
    }
    val headerDate = remember(nowMillis) { LibraryHomePolicy.formatHeaderDate(nowMillis) }
    val lastActiveNote = remember(allNotes, activeNoteId) {
        activeNoteId?.let { id -> allNotes.firstOrNull { it.id == id } }
    }
    val filtering = searchQuery.isNotBlank() || selectedFolder != "All" || selectedTag != null
    val (pinnedNotes, otherNotes) = remember(notes, sortMode) {
        LibraryHomePolicy.sortAndPartition(notes, sortMode)
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(search, sortMode) { gridState.scrollToItem(0) }

    if (searchHelp) {
        AlertDialog(
            onDismissRequest = { searchHelp = false },
            title = { Text("Search notes") },
            text = {
                Text(
                    """Combine filters with spaces. Use quotes for phrases and a minus to exclude a word or filter.

title:"Field notes" -draft -"old copy"
folder:Trips tag:travel
body:"train ticket"
link:"Project plan"
is:pinned has:ink
has:task
has:link -has:tag
is:untitled
folder:Work/*

The /* suffix includes subfolders. Tasks match open Markdown checkboxes. Links match the target title, including links with aliases.""",
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { searchHelp = false }) { Text("Close") }
            }
        )
    }

    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colorScheme.background
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1200.dp)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                // 1. Clean Brand & Utility Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (eInkMode) colorScheme.surfaceVariant else colorScheme.primaryContainer,
                        border = if (eInkMode) BorderStroke(1.dp, colorScheme.outline) else null,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                tint = if (eInkMode) colorScheme.onSurface else colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "IdeaNotes Pro",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isSyncingDrive) {
                                "Transferring backup…"
                            } else {
                                DisplayLabelPolicy.formatLibrarySummary(allNotes.size, availableFolders.size - 1)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = onOpenGraph, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.Hub, contentDescription = "Knowledge Graph", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onOpenExtensions, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.Extension, contentDescription = "Extensions", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onBackupDrive,
                            enabled = !isSyncingDrive,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = "Back up notes to storage or Drive", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onRestoreDrive,
                            enabled = !isSyncingDrive,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = "Restore Backup", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onToggleEInkMode, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = if (eInkMode) "Disable E-Ink mode" else "Enable E-Ink mode",
                                tint = if (eInkMode) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onToggleDarkMode, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (darkMode) "Switch to light mode" else "Switch to dark mode",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.Settings, contentDescription = "AI Settings", modifier = Modifier.size(20.dp))
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 2. Hero Welcome & Primary Actions
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (eInkMode) colorScheme.surface else colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (eInkMode) colorScheme.outline else colorScheme.outlineVariant.copy(alpha = 0.7f)
                    ),
                    tonalElevation = if (eInkMode) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = headerDate,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Button(
                                    onClick = onNewNote,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("New Note", fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalButton(
                                    onClick = onImportPdf,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import PDF")
                                }
                                if (dailyNotesEnabled) {
                                    OutlinedButton(
                                        onClick = onOpenDailyNote,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Default.Today, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Today")
                                    }
                                }
                            }
                        }

                        // Quick Studio Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (templatesEnabled) {
                                HomeStudioPill(
                                    icon = Icons.Default.Description,
                                    label = "Templates",
                                    eInkMode = eInkMode,
                                    onClick = onOpenTemplates
                                )
                            }
                            if (flashcardsEnabled) {
                                HomeStudioPill(
                                    icon = Icons.Default.Style,
                                    label = "Flashcards",
                                    eInkMode = eInkMode,
                                    onClick = onOpenFlashcards
                                )
                            }
                            if (dataviewEnabled) {
                                HomeStudioPill(
                                    icon = Icons.Default.Dashboard,
                                    label = if (openTasksTotal > 0) "Tasks · $openTasksTotal" else "Tasks",
                                    eInkMode = eInkMode,
                                    onClick = onOpenDataview
                                )
                            }
                            HomeStudioPill(
                                icon = Icons.Default.Hub,
                                label = "Knowledge Graph",
                                eInkMode = eInkMode,
                                onClick = onOpenGraph
                            )
                            HomeStudioPill(
                                icon = Icons.Default.AutoAwesome,
                                label = "Ask Gemini",
                                eInkMode = eInkMode,
                                accent = true,
                                onClick = onOpenGemini
                            )
                            if (lastActiveNote != null) {
                                val resumeLabel = lastActiveNote.title.ifBlank { "Untitled Note" }
                                TextButton(
                                    onClick = onResumeLastNote,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Resume: $resumeLabel",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 220.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 3. Search + Sort + Filter Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (eInkMode) colorScheme.surface else colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (eInkMode) colorScheme.outline else colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search filters and examples",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { searchHelp = true }
                                    .padding(4.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search titles, body, #tags, folder:Work, has:task…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentDescription = "Search notes" }
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = sortMode == LibrarySortMode.TITLE,
                        onClick = {
                            sortModeName = if (sortMode == LibrarySortMode.RECENT) {
                                LibrarySortMode.TITLE.name
                            } else {
                                LibrarySortMode.RECENT.name
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (sortMode == LibrarySortMode.RECENT) {
                                    Icons.Default.Schedule
                                } else {
                                    Icons.Default.SortByAlpha
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(sortMode.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Folder & Tag Filter Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableFolders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolder.equals(folder, ignoreCase = true),
                            onClick = { onSelectFolder(folder) },
                            leadingIcon = if (folder != "All") {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            label = { Text(folder, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    if (availableTags.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        availableTags.forEach { tag ->
                            FilterChip(
                                selected = selectedTag?.equals(tag, ignoreCase = true) == true,
                                onClick = { onSelectTag(tag) },
                                leadingIcon = {
                                    Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = { Text(tag.removePrefix("#"), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // 4. Adaptive Notes Card Grid
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 268.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filtering || searching) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        searching -> "Searching…"
                                        notes.isEmpty() -> "No matching notes"
                                        notes.size == 1 -> "1 match"
                                        else -> "${notes.size} matches"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (filtering) {
                                    TextButton(onClick = onResetFilters) { Text("Reset filters") }
                                }
                            }
                        }
                    }

                    if (notes.isEmpty() && !searching) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (eInkMode) colorScheme.surface else colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (filtering) Icons.Default.Search else Icons.Default.EditNote,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = if (filtering) "No notes match these filters" else "Your library is ready",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (filtering) {
                                            "Try clearing search terms or switching folders."
                                        } else {
                                            "Create a note, import a PDF to annotate, or start from a template."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    if (filtering) {
                                        FilledTonalButton(onClick = onResetFilters) { Text("Reset filters") }
                                    } else {
                                        Button(onClick = onNewNote) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Create your first note")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (pinnedNotes.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            HomeSectionHeader(
                                icon = Icons.Default.PushPin,
                                title = "Pinned",
                                count = pinnedNotes.size
                            )
                        }
                        items(pinnedNotes, key = { "pin_${it.id}" }) { note ->
                            LibraryNoteCard(
                                note = note,
                                snippet = remember(note.body, note.inkStrokesJson, search) {
                                    LibraryHomePolicy.buildCardSnippet(note, search)
                                },
                                relativeTime = remember(note.updatedAt, nowMillis) {
                                    LibraryHomePolicy.formatRelativeTimestamp(note.updatedAt, nowMillis)
                                },
                                hasInk = remember(note.inkStrokesJson) {
                                    LibraryHomePolicy.hasHandwriting(note.inkStrokesJson)
                                },
                                openTaskCount = remember(note.body) {
                                    LibraryHomePolicy.countOpenTasks(note.body)
                                },
                                wordCount = remember(note.body) {
                                    countWordsAndChars(note.body).first
                                },
                                isActive = note.id == activeNoteId,
                                eInkMode = eInkMode,
                                isSyncingDrive = isSyncingDrive,
                                onClick = { onSelectNote(note) },
                                onTogglePin = { onTogglePinNote(note.id) },
                                onDelete = { onDeleteNote(note) }
                            )
                        }
                    }

                    if (otherNotes.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            HomeSectionHeader(
                                icon = null,
                                title = when {
                                    filtering -> "Results"
                                    pinnedNotes.isNotEmpty() -> "More Notes"
                                    sortMode == LibrarySortMode.TITLE -> "All Notes"
                                    else -> "Recent Notes"
                                },
                                count = otherNotes.size
                            )
                        }
                        items(otherNotes, key = { "note_${it.id}" }) { note ->
                            LibraryNoteCard(
                                note = note,
                                snippet = remember(note.body, note.inkStrokesJson, search) {
                                    LibraryHomePolicy.buildCardSnippet(note, search)
                                },
                                relativeTime = remember(note.updatedAt, nowMillis) {
                                    LibraryHomePolicy.formatRelativeTimestamp(note.updatedAt, nowMillis)
                                },
                                hasInk = remember(note.inkStrokesJson) {
                                    LibraryHomePolicy.hasHandwriting(note.inkStrokesJson)
                                },
                                openTaskCount = remember(note.body) {
                                    LibraryHomePolicy.countOpenTasks(note.body)
                                },
                                wordCount = remember(note.body) {
                                    countWordsAndChars(note.body).first
                                },
                                isActive = note.id == activeNoteId,
                                eInkMode = eInkMode,
                                isSyncingDrive = isSyncingDrive,
                                onClick = { onSelectNote(note) },
                                onTogglePin = { onTogglePinNote(note.id) },
                                onDelete = { onDeleteNote(note) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStudioPill(
    icon: ImageVector,
    label: String,
    eInkMode: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = when {
            eInkMode -> colorScheme.surface
            accent -> colorScheme.primaryContainer.copy(alpha = 0.72f)
            else -> colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            when {
                eInkMode -> colorScheme.outline
                accent -> colorScheme.primary.copy(alpha = 0.35f)
                else -> colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent && !eInkMode) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (accent && !eInkMode) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomeSectionHeader(
    icon: ImageVector?,
    title: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LibraryNoteCard(
    note: NoteEntity,
    snippet: String,
    relativeTime: String,
    hasInk: Boolean,
    openTaskCount: Int,
    wordCount: Int,
    isActive: Boolean,
    eInkMode: Boolean,
    isSyncingDrive: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val displayTitle = note.title.ifBlank { "Untitled Note" }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = when {
            eInkMode -> colorScheme.surface
            isActive -> colorScheme.primaryContainer.copy(alpha = 0.28f)
            else -> colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = when {
                eInkMode && isActive -> colorScheme.onSurface
                eInkMode -> colorScheme.outline
                isActive -> colorScheme.primary.copy(alpha = 0.65f)
                else -> colorScheme.outlineVariant.copy(alpha = 0.8f)
            }
        ),
        tonalElevation = if (eInkMode) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { selected = isActive }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card top row: Folder badge + active indicator + pin/delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (eInkMode) colorScheme.surfaceVariant else colorScheme.secondaryContainer.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = note.folder.ifBlank { "General" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (note.isPaged) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Transparent,
                            border = BorderStroke(0.8.dp, colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Paged",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isActive) {
                        Surface(
                            shape = CircleShape,
                            color = if (eInkMode) colorScheme.onSurface else colorScheme.primary,
                            modifier = Modifier.size(6.dp)
                        ) {}
                    }
                }

                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                        tint = if (note.isPinned) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    enabled = !isSyncingDrive,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete ${note.title.ifBlank { "untitled note" }}",
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Title & snippet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 42.dp)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(end = 6.dp),
                color = colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // Footer metadata row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasInk) {
                        Icon(
                            imageVector = Icons.Default.Draw,
                            contentDescription = "Contains handwriting",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (openTaskCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckBox,
                                contentDescription = "Open tasks",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = openTaskCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary
                            )
                        }
                    }
                    if (wordCount > 0) {
                        Text(
                            text = "${wordCount}w",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
