package com.ideanotes.pro.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ideanotes.pro.knowledge.ForceGraphLayoutEngine
import com.ideanotes.pro.knowledge.GraphNode
import com.ideanotes.pro.knowledge.GraphNodePosition
import com.ideanotes.pro.knowledge.KnowledgeGraph
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.knowledge.extractTags
import com.ideanotes.pro.knowledge.wikiMatches
import com.ideanotes.pro.knowledge.parseWikiLinkContent
import com.ideanotes.pro.knowledge.wikiLinksIn
import androidx.compose.ui.text.LinkAnnotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Bullet(val text: String) : MarkdownBlock()
    data class Numbered(val number: Int, val text: String) : MarkdownBlock()
    data class Checklist(val checked: Boolean, val text: String) : MarkdownBlock()
    data class CodeBlock(val code: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
}

private val HEADING_REGEX = Regex("^\\s*(#{1,6})\\s+(.+)$")
private val CHECKLIST_REGEX = Regex("^\\s*[-*+]\\s+\\[([ xX])]\\s*(.*)$")
private val BULLET_REGEX = Regex("^\\s*[-*+•]\\s+(.+)$")
private val NUMBERED_REGEX = Regex("^\\s*(\\d+)[.)]\\s+(.+)$")
private val INLINE_TOKEN_REGEX = Regex(
    "`([^`]+)`|\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*|\\[\\[([^\\[\\]\\r\\n]+)]]|(?<![A-Za-z0-9_])#([A-Za-z][A-Za-z0-9_-]{0,31})|~~([^~\\r\\n]+)~~|==([^=\\r\\n]+)=="
)

/**
 * Pure-Kotlin Markdown block parser supporting headings, checklists, bullets,
 * numbered lists, fenced code blocks, and paragraphs.
 */
fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    if (markdown.isBlank()) return emptyList()

    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphLines = mutableListOf<String>()
    val codeLines = mutableListOf<String>()
    var fence: String? = null

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphLines.joinToString("\n")))
            paragraphLines.clear()
        }
    }

    val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    for (rawLine in lines) {
        val trimmed = rawLine.trim()

        // A longer fence can quote examples containing shorter ones.
        val opening = fence
        if (opening != null) {
            if (trimmed.length >= opening.length && trimmed.all { it == opening.first() }) {
                blocks.add(MarkdownBlock.CodeBlock(codeLines.joinToString("\n")))
                codeLines.clear()
                fence = null
            } else {
                codeLines.add(rawLine)
            }
            continue
        }
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val marker = trimmed.takeWhile { it == trimmed.first() }
            if (marker.first() != '`' || trimmed.indexOf('`', marker.length) == -1) {
                flushParagraph()
                fence = marker
                continue
            }
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(rawLine)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
            )
            continue
        }

        val checklistMatch = CHECKLIST_REGEX.matchEntire(rawLine)
        if (checklistMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Checklist(
                    checked = checklistMatch.groupValues[1].equals("x", ignoreCase = true),
                    text = checklistMatch.groupValues[2].trim()
                )
            )
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.Bullet(text = bulletMatch.groupValues[1].trim()))
            continue
        }

        val numberedMatch = NUMBERED_REGEX.matchEntire(rawLine)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Numbered(
                    number = numberedMatch.groupValues[1].toIntOrNull() ?: 1,
                    text = numberedMatch.groupValues[2].trim()
                )
            )
            continue
        }

        paragraphLines.add(rawLine.trimEnd())
    }

    if (fence != null) {
        blocks.add(MarkdownBlock.CodeBlock(codeLines.joinToString("\n")))
    } else {
        flushParagraph()
    }

    return blocks
}

internal data class PreviewDestination(
    val index: Int,
    val title: String,
    val level: Int = 0,
    val checked: Boolean? = null
)

internal fun previewDestinations(blocks: List<MarkdownBlock>) = blocks.mapIndexedNotNull { index, block ->
    when (block) {
        is MarkdownBlock.Heading -> PreviewDestination(index, block.text, block.level)
        is MarkdownBlock.Checklist -> PreviewDestination(index, block.text.ifBlank { "Untitled task" }, checked = block.checked)
        else -> null
    }
}

internal fun filterDestinations(entries: List<PreviewDestination>, query: String, openOnly: Boolean): List<PreviewDestination> {
    val term = query.trim()
    return entries.filter { (!openOnly || it.checked == false) && it.title.contains(term, ignoreCase = true) }
}

internal fun buildInlineMarkdownAnnotatedString(
    text: String,
    codeBackground: Color,
    codeForeground: Color,
    wikiLinkColor: Color,
    tagColor: Color,
    onWikiLinkClick: (String) -> Unit
): AnnotatedString {
    return buildAnnotatedString {
        fun appendWikiLink(match: MatchResult, group: Int) {
            val link = parseWikiLinkContent(match.groupValues[group])
            if (link == null) {
                append(match.value)
                return
            }
            val start = length
            append(link.label)
            addLink(
                LinkAnnotation.Clickable(tag = link.target) { onWikiLinkClick(link.target) },
                start,
                length
            )
            addStyle(
                SpanStyle(
                    color = wikiLinkColor,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline
                ),
                start,
                length
            )
        }

        // Match against the original text so escapes and code spans retain their context.
        val liveLinks = if ("[[" in text) wikiMatches(text).map { it.range }.toSet() else emptySet()
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }

            when {
                match.groups[1] != null -> {
                    val codeText = match.groupValues[1]
                    val start = length
                    append(codeText)
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                            color = codeForeground
                        ),
                        start,
                        length
                    )
                }
                match.groups[4] != null -> {
                    if (match.range in liveLinks) appendWikiLink(match, 4) else append(match.value)
                }
                match.groups[5] != null -> {
                    val tagToken = "#${match.groupValues[5]}"
                    val start = length
                    append(tagToken)
                    addStyle(
                        SpanStyle(
                            color = tagColor,
                            fontWeight = FontWeight.Medium
                        ),
                        start,
                        length
                    )
                }
                else -> {
                    // Resolve links inside emphasis without recursively parsing arbitrary markup.
                    val (inner, style) = when {
                        match.groups[2] != null -> match.groupValues[2] to SpanStyle(fontWeight = FontWeight.Bold)
                        match.groups[3] != null -> match.groupValues[3] to SpanStyle(fontStyle = FontStyle.Italic)
                        match.groups[6] != null -> match.groupValues[6] to SpanStyle(textDecoration = TextDecoration.LineThrough)
                        else -> match.groupValues[7] to SpanStyle(background = tagColor.copy(alpha = 0.2f))
                    }
                    val start = length
                    if ("[[" in inner) {
                        var offset = 0
                        val base = match.range.first + if (match.groups[3] != null) 1 else 2
                        for (nested in wikiMatches(inner)) {
                            if ((base + nested.range.first..base + nested.range.last) !in liveLinks) continue
                            append(inner.substring(offset, nested.range.first))
                            appendWikiLink(nested, 1)
                            offset = nested.range.last + 1
                        }
                        append(inner.substring(offset))
                    } else {
                        append(inner)
                    }
                    addStyle(style, start, length)
                }
            }

            cursor = match.range.last + 1
        }

        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

@Composable
private fun PreviewNavigation(entries: List<PreviewDestination>, onJump: (Int) -> Unit) {
    val headings = remember(entries) { entries.filter { it.checked == null } }
    val tasks = remember(entries) { entries.filter { it.checked != null } }
    val completed = remember(tasks) { tasks.count { it.checked == true } }
    var taskMode by remember(entries) { mutableStateOf<Boolean?>(null) }

    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (headings.isNotEmpty()) {
            AssistChip(onClick = { taskMode = false }, label = { Text("Outline (${headings.size})") })
        }
        if (tasks.isNotEmpty()) {
            AssistChip(onClick = { taskMode = true }, label = { Text("Tasks  $completed/${tasks.size} done") })
        }
    }

    val showTasks = taskMode ?: return
    val source = if (showTasks) tasks else headings
    var query by remember { mutableStateOf("") }
    var openOnly by remember { mutableStateOf(false) }
    val matches = remember(source, query, openOnly) { filterDestinations(source, query, openOnly) }
    Dialog(onDismissRequest = { taskMode = null }) {
        Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 6.dp) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.8f).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (showTasks) "Jump to task" else "Outline", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { taskMode = null }) { Icon(Icons.Default.Close, "Close navigation") }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(if (showTasks) "Find a task" else "Find a heading") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (showTasks) {
                    FilterChip(selected = openOnly, onClick = { openOnly = !openOnly }, label = { Text("Incomplete only") })
                }
                if (matches.isEmpty()) {
                    Text("No matches", Modifier.padding(vertical = 16.dp))
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(matches, key = { it.index }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                taskMode = null
                                onJump(entry.index)
                            }.padding(start = (entry.level.coerceAtLeast(1) * 8).dp, top = 14.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (entry.checked == null) {
                                Text("H${entry.level}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(if (entry.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    if (entry.checked) "Completed" else "Incomplete", Modifier.size(20.dp))
                            }
                            Text(entry.title, Modifier.padding(start = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MarkdownPreviewView(
    markdown: String,
    onWikiLinkClick: (String) -> Unit,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    if (blocks.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Nothing to preview yet.",
                style = typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val entries = remember(blocks) { previewDestinations(blocks) }
        val targets = remember(entries) { entries.associate { it.index to BringIntoViewRequester() } }
        val scope = rememberCoroutineScope()
        if (entries.isNotEmpty()) {
            PreviewNavigation(entries) { index ->
                scope.launch { targets[index]?.bringIntoView() }
            }
        }
        blocks.forEachIndexed { index, block ->
            val rawTextForChips: String? = when (block) {
                is MarkdownBlock.Heading -> block.text
                is MarkdownBlock.Bullet -> block.text
                is MarkdownBlock.Numbered -> block.text
                is MarkdownBlock.Checklist -> block.text
                is MarkdownBlock.Paragraph -> block.text
                is MarkdownBlock.CodeBlock -> null
            }

            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> typography.headlineMedium
                        2 -> typography.headlineSmall
                        3 -> typography.titleLarge
                        4 -> typography.titleMedium
                        else -> typography.titleSmall
                    }
                    Text(
                        text = buildInlineMarkdownAnnotatedString(
                            text = block.text,
                            codeBackground = colorScheme.surfaceVariant,
                            codeForeground = colorScheme.onSurfaceVariant,
                            wikiLinkColor = colorScheme.primary,
                            tagColor = colorScheme.tertiary,
                            onWikiLinkClick = onWikiLinkClick
                        ),
                        modifier = Modifier.bringIntoViewRequester(targets.getValue(index)).semantics { heading() },
                        style = headingStyle.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = buildInlineMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceVariant,
                                codeForeground = colorScheme.onSurfaceVariant,
                                wikiLinkColor = colorScheme.primary,
                                tagColor = colorScheme.tertiary,
                                onWikiLinkClick = onWikiLinkClick
                            ),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = buildInlineMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceVariant,
                                codeForeground = colorScheme.onSurfaceVariant,
                                wikiLinkColor = colorScheme.primary,
                                tagColor = colorScheme.tertiary,
                                onWikiLinkClick = onWikiLinkClick
                            ),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Checklist -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(targets.getValue(index)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (block.checked) {
                                Icons.Default.CheckBox
                            } else {
                                Icons.Default.CheckBoxOutlineBlank
                            },
                            contentDescription = if (block.checked) "Checked" else "Unchecked",
                            tint = if (block.checked) {
                                colorScheme.primary
                            } else {
                                colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = buildInlineMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceVariant,
                                codeForeground = colorScheme.onSurfaceVariant,
                                wikiLinkColor = colorScheme.primary,
                                tagColor = colorScheme.tertiary,
                                onWikiLinkClick = onWikiLinkClick
                            ),
                            style = typography.bodyMedium.copy(
                                textDecoration = if (block.checked) {
                                    TextDecoration.LineThrough
                                } else {
                                    TextDecoration.None
                                }
                            ),
                            color = if (block.checked) {
                                colorScheme.onSurfaceVariant
                            } else {
                                colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = block.code,
                                style = typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 18.sp
                                ),
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdownAnnotatedString(
                            text = block.text,
                            codeBackground = colorScheme.surfaceVariant,
                            codeForeground = colorScheme.onSurfaceVariant,
                            wikiLinkColor = colorScheme.primary,
                            tagColor = colorScheme.tertiary,
                            onWikiLinkClick = onWikiLinkClick
                        ),
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
                }
            }

            if (rawTextForChips != null) {
                val wikiLinks = remember(rawTextForChips) { wikiLinksIn(rawTextForChips).distinct().toList() }
                val tags = remember(rawTextForChips) { extractTags(rawTextForChips) }
                if (wikiLinks.isNotEmpty() || tags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        wikiLinks.forEach { (target, label) ->
                            AssistChip(
                                onClick = { onWikiLinkClick(target) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Link,
                                        contentDescription = "Open $target",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    labelColor = colorScheme.onPrimaryContainer,
                                    leadingIconContentColor = colorScheme.primary
                                )
                            )
                        }
                        tags.forEach { tag ->
                            val displayTag = tag.removePrefix("#")
                            AssistChip(
                                onClick = { onTagClick(tag) },
                                label = {
                                    Text(
                                        text = displayTag,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Tag,
                                        contentDescription = "Tag",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                    labelColor = colorScheme.onTertiaryContainer,
                                    leadingIconContentColor = colorScheme.tertiary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun computeNodeRadiusPx(
    node: GraphNode,
    activeNoteId: Long?,
    densityScale: Float,
    zoom: Float
): Float {
    val baseDp = 14f + (node.linkCount.coerceAtMost(8) * 2.2f)
    val activeBonus = if (node.noteId == activeNoteId) 4f else 0f
    return (baseDp + activeBonus) * densityScale * zoom.coerceIn(0.75f, 1.5f)
}

@Composable
fun KnowledgeGraphDialog(
    graph: KnowledgeGraph,
    activeNoteId: Long?,
    onSelectNote: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val textMeasurer = rememberTextMeasurer()

    var searchQuery by remember { mutableStateOf("") }
    val filteredGraph = remember(graph, searchQuery) {
        KnowledgeGraphEngine.filterGraph(graph, searchQuery)
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var layoutPositions by remember { mutableStateOf<Map<Long, GraphNodePosition>>(emptyMap()) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val graphPaddingPx = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(filteredGraph, canvasSize, graphPaddingPx) {
        if (filteredGraph.nodes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) {
            layoutPositions = emptyMap()
        } else {
            layoutPositions = withContext(Dispatchers.Default) {
                ForceGraphLayoutEngine.computeLayout(
                    graph = filteredGraph,
                    width = canvasSize.width.toFloat(),
                    height = canvasSize.height.toFloat(),
                    padding = graphPaddingPx
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.82f),
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Knowledge Graph",
                            style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = com.ideanotes.pro.ui.DisplayLabelPolicy.formatGraphSummary(
                                filteredGraph.nodes.size,
                                filteredGraph.edges.size
                            ),
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close knowledge graph"
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter notes...") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Filter notes"
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear filter"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            zoom = 1f
                            panOffset = Offset.Zero
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset graph view"
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant)

                if (filteredGraph.nodes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "No notes match \"$searchQuery\"."
                            } else {
                                "Create notes and connect them with [[WikiLinks]] to view your graph."
                            },
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    val activeColor = colorScheme.primary
                    val activeHaloColor = colorScheme.primary.copy(alpha = 0.22f)
                    val linkedColor = colorScheme.secondary
                    val isolatedColor = colorScheme.surfaceVariant
                    val isolatedStroke = colorScheme.outline
                    val activeEdgeColor = colorScheme.primary.copy(alpha = 0.75f)
                    val defaultEdgeColor = colorScheme.outlineVariant
                    val labelColor = colorScheme.onSurface

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clipToBounds()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        zoom = (zoom * gestureZoom).coerceIn(0.5f, 3.0f)
                                        panOffset += pan
                                    }
                                }
                                .pointerInput(filteredGraph.nodes, layoutPositions, activeNoteId, zoom, panOffset) {
                                    detectTapGestures { tapOffset ->
                                        val minHitRadiusPx = 28.dp.toPx()
                                        val hit = filteredGraph.nodes
                                            .mapNotNull { node ->
                                                val pos = layoutPositions[node.noteId] ?: return@mapNotNull null
                                                val screenCenter = Offset(
                                                    x = pos.x * zoom + panOffset.x,
                                                    y = pos.y * zoom + panOffset.y
                                                )
                                                val radiusPx = computeNodeRadiusPx(
                                                    node = node,
                                                    activeNoteId = activeNoteId,
                                                    densityScale = density,
                                                    zoom = zoom
                                                )
                                                val dist = hypot(
                                                    (tapOffset.x - screenCenter.x).toDouble(),
                                                    (tapOffset.y - screenCenter.y).toDouble()
                                                ).toFloat()
                                                Triple(node, radiusPx, dist)
                                            }
                                            .filter { (_, radiusPx, dist) ->
                                                dist <= maxOf(radiusPx + 8.dp.toPx(), minHitRadiusPx)
                                            }
                                            .minByOrNull { it.third }
                                            ?.first

                                        if (hit != null) {
                                            onSelectNote(hit.noteId)
                                        }
                                    }
                                }
                        ) {
                            // Draw directed connecting lines
                            filteredGraph.edges.forEach { edge ->
                                val fromPos = layoutPositions[edge.fromNoteId] ?: return@forEach
                                val toPos = layoutPositions[edge.toNoteId] ?: return@forEach
                                val fromCenter = Offset(
                                    x = fromPos.x * zoom + panOffset.x,
                                    y = fromPos.y * zoom + panOffset.y
                                )
                                val toCenter = Offset(
                                    x = toPos.x * zoom + panOffset.x,
                                    y = toPos.y * zoom + panOffset.y
                                )
                                val isActiveEdge =
                                    edge.fromNoteId == activeNoteId || edge.toNoteId == activeNoteId
                                drawLine(
                                    color = if (isActiveEdge) activeEdgeColor else defaultEdgeColor,
                                    start = fromCenter,
                                    end = toCenter,
                                    strokeWidth = if (isActiveEdge) 2.5.dp.toPx() else 1.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }

                            val labelStyle = TextStyle(
                                color = labelColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val maxLabelWidthPx = (112.dp.toPx()).toInt().coerceAtLeast(48)

                            // Draw nodes and labels
                            filteredGraph.nodes.forEach { node ->
                                val pos = layoutPositions[node.noteId] ?: return@forEach
                                val screenCenter = Offset(
                                    x = pos.x * zoom + panOffset.x,
                                    y = pos.y * zoom + panOffset.y
                                )
                                val radiusPx = computeNodeRadiusPx(
                                    node = node,
                                    activeNoteId = activeNoteId,
                                    densityScale = density,
                                    zoom = zoom
                                )
                                val isActive = node.noteId == activeNoteId
                                val isLinked = node.linkCount > 0

                                if (isActive) {
                                    drawCircle(
                                        color = activeHaloColor,
                                        radius = radiusPx + 8.dp.toPx(),
                                        center = screenCenter
                                    )
                                }

                                val fillColor = when {
                                    isActive -> activeColor
                                    isLinked -> linkedColor
                                    else -> isolatedColor
                                }

                                drawCircle(
                                    color = fillColor,
                                    radius = radiusPx,
                                    center = screenCenter
                                )

                                if (!isActive && !isLinked) {
                                    drawCircle(
                                        color = isolatedStroke,
                                        radius = radiusPx,
                                        center = screenCenter,
                                        style = Stroke(width = 1.5.dp.toPx())
                                    )
                                }

                                val labelText = if (node.title.length > 18) {
                                    node.title.take(17) + "…"
                                } else {
                                    node.title
                                }
                                val measured = textMeasurer.measure(
                                    text = AnnotatedString(labelText),
                                    style = labelStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    constraints = Constraints(maxWidth = maxLabelWidthPx)
                                )
                                val labelX = screenCenter.x - measured.size.width / 2f
                                val labelY = screenCenter.y + radiusPx + 4.dp.toPx()

                                if (labelX + measured.size.width >= 0f &&
                                    labelX <= size.width &&
                                    labelY + measured.size.height >= 0f &&
                                    labelY <= size.height
                                ) {
                                    drawText(
                                        textLayoutResult = measured,
                                        topLeft = Offset(labelX, labelY)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GraphLegendItem(color = colorScheme.primary, label = "Active")
                        GraphLegendItem(color = colorScheme.secondary, label = "Linked")
                        GraphLegendItem(color = colorScheme.outline, label = "Isolated")
                    }
                    Text(
                        text = "Drag/pinch to navigate · Tap node",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
