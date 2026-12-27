package com.ideanotes.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.markdown.MarkdownPreviewView

@Composable
fun SplitReferenceNotePane(
    allNotes: List<NoteEntity>,
    referenceNote: NoteEntity?,
    referenceAttachments: List<AttachmentEntity>,
    onSelectReferenceNote: (Long) -> Unit,
    onSwapPanes: () -> Unit,
    onCloseSplit: () -> Unit,
    onWikiLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onMakeEditable: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var noteMenuExpanded by remember { mutableStateOf(false) }

    // Attachment and selection flows can arrive in separate frames.
    val textBoxAttachments = remember(referenceNote?.id, referenceAttachments) {
        referenceAttachments.forPreview(referenceNote?.id, AttachmentType.TEXT_BOX)
    }
    val imageAttachments = remember(referenceNote?.id, referenceAttachments) {
        referenceAttachments.forPreview(referenceNote?.id, AttachmentType.IMAGE)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact top bar with note selector dropdown, swap, and close actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { noteMenuExpanded = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = referenceNote?.title?.ifBlank { "Untitled" }
                                        ?: "Select reference note",
                                    style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (referenceNote != null) {
                                    Text(
                                        text = referenceNote.folder.ifBlank { "General" },
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Choose reference note",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = noteMenuExpanded,
                        onDismissRequest = { noteMenuExpanded = false }
                    ) {
                        if (allNotes.isEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "No notes available",
                                        style = typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = { noteMenuExpanded = false },
                                enabled = false
                            )
                        } else {
                            allNotes.forEach { note ->
                                val isSelected = referenceNote?.id == note.id
                                DropdownMenuItem(
                                    modifier = Modifier.semantics { selected = isSelected },
                                    text = {
                                        Column {
                                            Text(
                                                text = note.title.ifBlank { "Untitled" },
                                                style = typography.bodyMedium.copy(
                                                    fontWeight = if (isSelected) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Normal
                                                    }
                                                ),
                                                color = if (isSelected) {
                                                    colorScheme.primary
                                                } else {
                                                    colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = note.folder.ifBlank { "General" },
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    onClick = {
                                        noteMenuExpanded = false
                                        onSelectReferenceNote(note.id)
                                    }
                                )
                            }
                        }
                    }
                }

                if (onMakeEditable != null) {
                    IconButton(
                        onClick = onMakeEditable,
                        enabled = referenceNote != null,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = "Edit this reference note",
                            tint = androidx.compose.material3.LocalContentColor.current,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onSwapPanes,
                    enabled = referenceNote != null,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Switch left and right panes",
                        tint = androidx.compose.material3.LocalContentColor.current,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onCloseSplit,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close split view",
                        tint = androidx.compose.material3.LocalContentColor.current,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            // Scrollable reference note content
            if (referenceNote == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Select a reference note or PDF note from the dropdown above.",
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val referenceScroll = key(referenceNote.id) { rememberScrollState() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(referenceScroll)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Note title + folder pill badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = referenceNote.title.ifBlank { "Untitled" },
                            style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            modifier = Modifier.widthIn(max = 112.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = referenceNote.folder.ifBlank { "General" },
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (referenceNote.body.isNotBlank()) {
                        MarkdownPreviewView(
                            markdown = referenceNote.body,
                            onWikiLinkClick = onWikiLinkClick,
                            onTagClick = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Text-box attachments rendered as tinted callout cards
                    textBoxAttachments.forEach { attachment ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (attachment.label.isNotBlank()) {
                                    Text(
                                        text = attachment.label,
                                        style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colorScheme.primary
                                    )
                                }
                                Text(
                                    text = attachment.uriOrUrl,
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Image / imported PDF page attachments rendered full-width with page captions
                    imageAttachments.forEachIndexed { index, attachment ->
                        val caption = attachment.label.ifBlank { "Page ${index + 1}" }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = attachment.uriOrUrl,
                                    contentDescription = caption,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                                )
                                HorizontalDivider(color = colorScheme.outlineVariant)
                                Text(
                                    text = caption,
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (
                        referenceNote.body.isBlank() &&
                        textBoxAttachments.isEmpty() &&
                        imageAttachments.isEmpty()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No preview available. Swap panes to view the full note.",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PageThumbnailStrip(
    pageCount: Int,
    currentPageIndex: Int,
    onSelectPage: (Int) -> Unit,
    onAddPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val safePageCount = pageCount.coerceAtLeast(1)
    val selectedPage = currentPageIndex.coerceIn(0, safePageCount - 1)
    val strip = rememberLazyListState()
    LaunchedEffect(selectedPage, safePageCount) {
        val layout = strip.layoutInfo
        val visible = layout.visibleItemsInfo.any {
            it.index == selectedPage && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }
        if (!visible) strip.scrollToItem(selectedPage)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        LazyRow(
            state = strip,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(safePageCount) { index ->
                val isSelected = index == selectedPage
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPage(index) },
                    label = {
                        Text(
                            text = "Page ${index + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.primaryContainer,
                        selectedLabelColor = colorScheme.onPrimaryContainer
                    )
                )
            }

            item(key = "add-page") {
                AssistChip(
                    onClick = onAddPage,
                    label = {
                        Text(
                            text = "+ Page",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add page",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        labelColor = colorScheme.onSecondaryContainer,
                        leadingIconContentColor = colorScheme.onSecondaryContainer
                    )
                )
            }
        }
    }
}
