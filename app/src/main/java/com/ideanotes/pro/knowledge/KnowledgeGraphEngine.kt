package com.ideanotes.pro.knowledge

import com.ideanotes.pro.data.NoteEntity
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class GraphNode(
    val noteId: Long,
    val title: String,
    val linkCount: Int
)

data class GraphEdge(
    val fromNoteId: Long,
    val toNoteId: Long
)

data class KnowledgeGraph(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val backlinks: Map<Long, List<NoteEntity>>
)

data class GraphNodePosition(
    val noteId: Long,
    val x: Float,
    val y: Float
)

internal val WIKI_LINK_REGEX = Regex("\\[\\[([^\\[\\]\\r\\n]+)\\]\\]")
private val TAG_REGEX = Regex("(?<![A-Za-z0-9_])#([A-Za-z][A-Za-z0-9_-]{0,31})")
private val WHITESPACE_REGEX = Regex("\\s+")

internal data class WikiLink(val target: String, val label: String)

internal fun parseWikiLinkContent(content: String): WikiLink? {
    val target = content.substringBefore('|').trim()
    if (target.isEmpty()) return null
    val label = content.substringAfter('|', "").trim().ifEmpty { target }
    return WikiLink(target, label)
}

private fun escapedAt(text: String, position: Int): Boolean {
    var start = position
    while (start > 0 && text[start - 1] == '\\') start--
    return (position - start) % 2 != 0
}

// Keep indices valid for previews and repairs, including CRLF and surrogate pairs.
internal fun proseOnly(text: String): String {
    if ('`' !in text && "~~~" !in text) return text
    val out = text.toCharArray()
    var fence = ' '
    var length = 0
    var line = 0
    while (line < text.length) {
        var end = line
        while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
        var first = line
        while (first < end && text[first].isWhitespace()) first++
        val marker = text.getOrNull(first)
        var after = first
        if (marker == '`' || marker == '~') {
            while (after < end && text[after] == marker) after++
        }
        val run = after - first
        if (length > 0) {
            out.fill(' ', line, end)
            if (marker == fence && run >= length && (after until end).all { text[it].isWhitespace() }) {
                length = 0
            }
        } else if (run >= 3) {
            fence = text[first]
            length = run
            out.fill(' ', line, end)
        } else {
            var i = line
            var start = -1
            var ticks = 0
            while (i < end) {
                if (text[i] != '`' || (start < 0 && escapedAt(text, i))) {
                    i++
                    continue
                }
                val at = i
                while (i < end && text[i] == '`') i++
                if (start < 0) {
                    start = at
                    ticks = i - at
                } else if (ticks == i - at) {
                    out.fill(' ', start, i)
                    start = -1
                }
            }
        }
        line = end + 1
    }
    return out.concatToString()
}

internal fun wikiMatches(text: String): Sequence<MatchResult> {
    val prose = proseOnly(text)
    return WIKI_LINK_REGEX.findAll(text).filter { match ->
        val at = match.range.first
        !escapedAt(text, at) && prose.regionMatches(at, text, at, match.value.length)
    }
}

internal fun wikiLinksIn(text: String): Sequence<WikiLink> =
    wikiMatches(text).mapNotNull { parseWikiLinkContent(it.groupValues[1]) }

internal fun repairWikiTargets(body: String, oldTitle: String, newTitle: String): String {
    val from = oldTitle.trim().lowercase(Locale.ROOT)
    val to = newTitle.trim()
    if (from.isEmpty() || to.isEmpty() || to.any { it in "[]|\r\n" }) return body
    val output = StringBuilder()
    var cursor = 0
    for (match in wikiMatches(body)) {
        val raw = match.groupValues[1].substringBefore('|')
        val target = raw.trim()
        if (target.lowercase(Locale.ROOT) != from) continue
        val start = match.range.first + 2 + raw.indexOf(target)
        output.append(body, cursor, start).append(to)
        cursor = start + target.length
    }
    return if (cursor == 0) body else output.append(body, cursor, body.length).toString()
}

/**
 * Extracts distinct trimmed targets from `[[Note Title]]` and aliased `[[Note Title|Display]]`
 * wiki links, ignoring empty `[[ ]]` and blank targets like `[[|Display]]`.
 */
fun extractWikiLinks(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    return wikiLinksIn(text).map { it.target }.distinct().toList()
}

/**
 * Extracts distinct lowercase `#tag` tokens (including the leading `#`), ignoring
 * Markdown headings like `# Heading` that have whitespace after `#`.
 */
fun extractTags(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    return TAG_REGEX
        .findAll(text)
        .map { "#${it.groupValues[1].lowercase(Locale.ROOT)}" }
        .distinct()
        .toList()
}

/**
 * Builds a directed Obsidian-style Knowledge Graph from notes by matching `[[Title]]`
 * references case-insensitively to note titles, excluding self-loops, computing incoming
 * backlinks, and tallying total node degree (incoming + outgoing edges).
 */
fun buildGraph(notes: List<NoteEntity>): KnowledgeGraph {
    val titleToNote = linkedMapOf<String, NoteEntity?>()
    for (note in notes) {
        val normalizedTitle = note.title.trim().lowercase(Locale.ROOT)
        if (normalizedTitle.isNotEmpty()) {
            titleToNote[normalizedTitle] = if (normalizedTitle in titleToNote) null else note
        }
    }

    val edgeSet = linkedSetOf<GraphEdge>()
    val backlinksMutable = linkedMapOf<Long, MutableList<NoteEntity>>()
    val degreeMap = mutableMapOf<Long, Int>()

    for (note in notes) {
        backlinksMutable[note.id] = mutableListOf()
        degreeMap[note.id] = 0
    }

    for (sourceNote in notes) {
        val targets = extractWikiLinks(sourceNote.body)
        for (targetTitle in targets) {
            val targetNote = titleToNote[targetTitle.lowercase(Locale.ROOT)] ?: continue
            if (targetNote.id == sourceNote.id) continue

            val edge = GraphEdge(fromNoteId = sourceNote.id, toNoteId = targetNote.id)
            if (edgeSet.add(edge)) {
                backlinksMutable.getOrPut(targetNote.id) { mutableListOf() }.add(sourceNote)
                degreeMap[sourceNote.id] = (degreeMap[sourceNote.id] ?: 0) + 1
                degreeMap[targetNote.id] = (degreeMap[targetNote.id] ?: 0) + 1
            }
        }
    }

    val nodes = notes.map { note ->
        GraphNode(
            noteId = note.id,
            title = note.title.ifBlank { "Untitled" },
            linkCount = degreeMap[note.id] ?: 0
        )
    }

    val backlinks = backlinksMutable.mapValues { (_, list) -> list.toList() }

    return KnowledgeGraph(
        nodes = nodes,
        edges = edgeSet.toList(),
        backlinks = backlinks
    )
}

/**
 * Filters a [KnowledgeGraph] to nodes whose titles match [query] case-insensitively,
 * retaining only edges and backlinks between matched nodes.
 */
fun filterGraph(graph: KnowledgeGraph, query: String): KnowledgeGraph {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return graph

    val matchedNodes = graph.nodes.filter { it.title.contains(trimmed, ignoreCase = true) }
    val matchedIds = matchedNodes.mapTo(HashSet(matchedNodes.size)) { it.noteId }
    val matchedEdges = graph.edges.filter { it.fromNoteId in matchedIds && it.toNoteId in matchedIds }
    val degrees = mutableMapOf<Long, Int>()
    for (edge in matchedEdges) {
        degrees[edge.fromNoteId] = (degrees[edge.fromNoteId] ?: 0) + 1
        degrees[edge.toNoteId] = (degrees[edge.toNoteId] ?: 0) + 1
    }
    val matchedBacklinks = graph.backlinks
        .filterKeys { it in matchedIds }
        .mapValues { (_, sources) -> sources.filter { it.id in matchedIds } }

    return KnowledgeGraph(
        nodes = matchedNodes.map { it.copy(linkCount = degrees[it.noteId] ?: 0) },
        edges = matchedEdges,
        backlinks = matchedBacklinks
    )
}

/**
 * Deterministic Fruchterman-Reingold force-directed graph layout engine (pure JVM).
 */
object ForceGraphLayoutEngine {

    fun computeLayout(
        graph: KnowledgeGraph,
        width: Float,
        height: Float,
        iterations: Int = 60,
        padding: Float = 48f
    ): Map<Long, GraphNodePosition> {
        if (graph.nodes.isEmpty()) return emptyMap()
        if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) {
            return emptyMap()
        }

        val sortedNodes = graph.nodes.sortedBy { it.noteId }
        if (sortedNodes.size == 1) {
            val single = sortedNodes[0]
            return mapOf(
                single.noteId to GraphNodePosition(
                    noteId = single.noteId,
                    x = width / 2f,
                    y = height / 2f
                )
            )
        }

        val rawPad = if (padding.isFinite()) padding.coerceAtLeast(0f) else 0f
        val safePadX = rawPad.coerceAtMost(width / 2f)
        val safePadY = rawPad.coerceAtMost(height / 2f)
        val minX = safePadX
        val maxX = (width - safePadX).coerceAtLeast(minX)
        val minY = safePadY
        val maxY = (height - safePadY).coerceAtLeast(minY)
        val usableWidth = (maxX - minX).coerceAtLeast(1f)
        val usableHeight = (maxY - minY).coerceAtLeast(1f)

        val n = sortedNodes.size
        val centerX = width / 2f
        val centerY = height / 2f
        val radiusX = (usableWidth * 0.35f).coerceAtLeast(1f)
        val radiusY = (usableHeight * 0.35f).coerceAtLeast(1f)

        val posX = FloatArray(n)
        val posY = FloatArray(n)
        val indexById = HashMap<Long, Int>(n)

        for (i in 0 until n) {
            indexById[sortedNodes[i].noteId] = i
            val angle = (2.0 * PI * i) / n.toDouble()
            posX[i] = (centerX + radiusX * cos(angle).toFloat()).coerceIn(minX, maxX)
            posY[i] = (centerY + radiusY * sin(angle).toFloat()).coerceIn(minY, maxY)
        }

        val resolvedEdges = graph.edges.mapNotNull { edge ->
            val u = indexById[edge.fromNoteId]
            val v = indexById[edge.toNoteId]
            if (u != null && v != null && u != v) u to v else null
        }

        val area = usableWidth * usableHeight
        val k = sqrt(area / n.toFloat()).coerceAtLeast(1f)
        val safeIterations = iterations.coerceIn(1, 200)
        val initialTemp = (min(usableWidth, usableHeight) * 0.25f).coerceAtLeast(1f)

        for (iter in 0 until safeIterations) {
            val dispX = FloatArray(n)
            val dispY = FloatArray(n)

            // Pairwise repulsive forces
            for (i in 0 until n) {
                for (j in i + 1 until n) {
                    var dx = posX[i] - posX[j]
                    var dy = posY[i] - posY[j]
                    var dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (!dist.isFinite() || dist < 0.01f) {
                        dx = 0.01f
                        dy = 0.01f
                        dist = 0.014142136f
                    }
                    val force = (k * k) / dist
                    val fx = (dx / dist) * force
                    val fy = (dy / dist) * force
                    dispX[i] += fx
                    dispY[i] += fy
                    dispX[j] -= fx
                    dispY[j] -= fy
                }
            }

            // Attractive forces along graph edges
            for ((u, v) in resolvedEdges) {
                val dx = posX[u] - posX[v]
                val dy = posY[u] - posY[v]
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(0.01f)
                val force = (dist * dist) / k
                val fx = (dx / dist) * force
                val fy = (dy / dist) * force
                dispX[u] -= fx
                dispY[u] -= fy
                dispX[v] += fx
                dispY[v] += fy
            }

            // Linear cooling temperature schedule
            val temp = initialTemp * (1f - (iter.toFloat() / safeIterations.toFloat())).coerceAtLeast(0.05f)

            for (i in 0 until n) {
                val d = hypot(dispX[i].toDouble(), dispY[i].toDouble()).toFloat()
                if (d.isFinite() && d > 0.0001f) {
                    val step = min(d, temp)
                    val nextX = posX[i] + (dispX[i] / d) * step
                    val nextY = posY[i] + (dispY[i] / d) * step
                    posX[i] = if (nextX.isFinite()) nextX.coerceIn(minX, maxX) else centerX.coerceIn(minX, maxX)
                    posY[i] = if (nextY.isFinite()) nextY.coerceIn(minY, maxY) else centerY.coerceIn(minY, maxY)
                } else {
                    posX[i] = posX[i].coerceIn(minX, maxX)
                    posY[i] = posY[i].coerceIn(minY, maxY)
                }
            }
        }

        val result = LinkedHashMap<Long, GraphNodePosition>(n)
        for (i in 0 until n) {
            val noteId = sortedNodes[i].noteId
            result[noteId] = GraphNodePosition(
                noteId = noteId,
                x = posX[i],
                y = posY[i]
            )
        }
        return result
    }
}

/**
 * Returns `(wordCount, charCount)` for Notepad-style live note statistics.
 */
fun countWordsAndChars(text: String): Pair<Int, Int> {
    val charCount = text.length
    val trimmed = text.trim()
    val wordCount = if (trimmed.isEmpty()) 0 else trimmed.split(WHITESPACE_REGEX).size
    return wordCount to charCount
}

/**
 * Convenience object facade delegating to the top-level knowledge graph functions.
 */
object KnowledgeGraphEngine {
    fun extractWikiLinks(text: String): List<String> =
        com.ideanotes.pro.knowledge.extractWikiLinks(text)

    fun extractTags(text: String): List<String> =
        com.ideanotes.pro.knowledge.extractTags(text)

    fun buildGraph(notes: List<NoteEntity>): KnowledgeGraph =
        com.ideanotes.pro.knowledge.buildGraph(notes)

    fun filterGraph(graph: KnowledgeGraph, query: String): KnowledgeGraph =
        com.ideanotes.pro.knowledge.filterGraph(graph, query)

    fun countWordsAndChars(text: String): Pair<Int, Int> =
        com.ideanotes.pro.knowledge.countWordsAndChars(text)
}
