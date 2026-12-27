package com.ideanotes.pro.pdf

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfMarkupTool {
    PEN,
    HIGHLIGHTER,
    ERASER,
    SHAPE_LINE,
    SHAPE_RECT,
    STICKY_NOTE,
    TEXT_NOTE,
    SNIP_TO_NOTE,
    TEXT_SELECT,
    PAN_ONLY
}

data class PdfNormPoint(
    val nx: Float,
    val ny: Float,
    val pressure: Float = 0.5f
)

data class PdfPageStroke(
    val id: String,
    val pageIndex: Int,
    val points: List<PdfNormPoint>,
    val colorArgb: Long,
    val widthNorm: Float,
    val isHighlighter: Boolean = false,
    val isShape: Boolean = false,
    val shapeType: String = ""
)

data class PdfStickyNote(
    val id: String,
    val pageIndex: Int,
    val nx: Float,
    val ny: Float,
    val text: String,
    val colorArgb: Long = 0xFFFFF59DL,
    val isInlineBox: Boolean = false,
    val widthNorm: Float = 0.28f,
    val fontSizeSp: Float = 13f
)

data class PdfPageBookmark(
    val pageIndex: Int,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun canRenameTo(value: String): Boolean {
        val name = value.trim()
        return name.isNotEmpty() && name != label && name.length <= PDF_BOOKMARK_NAME_LIMIT &&
            name.none { it.isISOControl() }
    }
}

const val PDF_BOOKMARK_NAME_LIMIT = 120

/** Operates on the page-sorted list returned by bookmarks(). Never requests a page bitmap. */
class PdfBookmarkMatches(bookmarks: List<PdfPageBookmark>, pageCount: Int, query: String) {
    private val needle = query.trim()
    private val pageNumber = needle.toIntOrNull()
    val entries = bookmarks.filter { bookmark ->
        bookmark.pageIndex in 0 until pageCount &&
            (needle.isEmpty() || bookmark.pageIndex + 1 == pageNumber ||
                bookmark.label == needle || (pageNumber == null && bookmark.label.contains(needle, ignoreCase = true)))
    }

    fun previous(currentPage: Int) = entries.lastOrNull { it.pageIndex < currentPage }?.pageIndex
    fun next(currentPage: Int) = entries.firstOrNull { it.pageIndex > currentPage }?.pageIndex
}

data class PdfSearchHit(
    val pageIndex: Int,
    val matchIndex: Int,
    val snippet: String = ""
)

data class PdfDocumentAnnotations(
    val version: Int = 1,
    val lastOpenedPage: Int = 0,
    val strokesByPage: Map<Int, List<PdfPageStroke>> = emptyMap(),
    val stickyNotesByPage: Map<Int, List<PdfStickyNote>> = emptyMap(),
    val bookmarks: List<PdfPageBookmark> = emptyList()
)

class PdfPageAnnotationEngine(
    initial: PdfDocumentAnnotations = PdfDocumentAnnotations(),
    private val maxHistorySize: Int = 60
) {
    private var version: Int = initial.version
    private var _lastOpenedPage: Int = initial.lastOpenedPage.coerceAtLeast(0)

    private val strokesMap: MutableMap<Int, MutableList<PdfPageStroke>> = mutableMapOf()
    private val notesMap: MutableMap<Int, MutableList<PdfStickyNote>> = mutableMapOf()
    private val bookmarkList: MutableList<PdfPageBookmark> = mutableListOf()

    private val undoStack: ArrayDeque<PdfDocumentAnnotations> = ArrayDeque()
    private val redoStack: ArrayDeque<PdfDocumentAnnotations> = ArrayDeque()

    init {
        for ((page, list) in initial.strokesByPage) {
            if (list.isNotEmpty()) {
                strokesMap[page] = list.toMutableList()
            }
        }
        for ((page, list) in initial.stickyNotesByPage) {
            if (list.isNotEmpty()) {
                notesMap[page] = list.toMutableList()
            }
        }
        bookmarkList.addAll(initial.bookmarks)
    }

    var lastOpenedPage: Int
        get() = _lastOpenedPage
        set(value) {
            _lastOpenedPage = value.coerceAtLeast(0)
        }

    fun snapshot(): PdfDocumentAnnotations {
        return PdfDocumentAnnotations(
            version = version,
            lastOpenedPage = _lastOpenedPage,
            strokesByPage = strokesMap
                .filterValues { it.isNotEmpty() }
                .mapValues { (_, list) -> list.toList() },
            stickyNotesByPage = notesMap
                .filterValues { it.isNotEmpty() }
                .mapValues { (_, list) -> list.toList() },
            bookmarks = bookmarkList.sortedBy { it.pageIndex }
        )
    }

    fun strokesForPage(pageIndex: Int): List<PdfPageStroke> {
        return strokesMap[pageIndex]?.toList() ?: emptyList()
    }

    fun stickyNotesForPage(pageIndex: Int): List<PdfStickyNote> {
        return notesMap[pageIndex]?.toList() ?: emptyList()
    }

    fun bookmarks(): List<PdfPageBookmark> {
        return bookmarkList.sortedBy { it.pageIndex }
    }

    fun isBookmarked(pageIndex: Int): Boolean {
        return bookmarkList.any { it.pageIndex == pageIndex }
    }

    fun addStroke(stroke: PdfPageStroke) {
        pushUndoSnapshot()
        strokesMap.getOrPut(stroke.pageIndex) { mutableListOf() }.add(stroke)
    }

    fun eraseNear(pageIndex: Int, nx: Float, ny: Float, radiusNorm: Float): Int {
        val list = strokesMap[pageIndex] ?: return 0
        if (list.isEmpty()) return 0
        val r = radiusNorm.coerceAtLeast(0f)
        val matchingIndices = mutableListOf<Int>()
        for (i in list.indices) {
            if (strokeIntersectsCircle(list[i], nx, ny, r)) {
                matchingIndices.add(i)
            }
        }
        if (matchingIndices.isEmpty()) return 0

        pushUndoSnapshot()
        for (i in matchingIndices.asReversed()) {
            list.removeAt(i)
        }
        if (list.isEmpty()) {
            strokesMap.remove(pageIndex)
        }
        return matchingIndices.size
    }

    fun addOrUpdateStickyNote(note: PdfStickyNote) {
        pushUndoSnapshot()
        val list = notesMap.getOrPut(note.pageIndex) { mutableListOf() }
        val existingIdx = list.indexOfFirst { it.id == note.id }
        if (existingIdx >= 0) {
            list[existingIdx] = note
        } else {
            list.add(note)
        }
    }

    fun deleteStickyNote(pageIndex: Int, noteId: String): Boolean {
        val list = notesMap[pageIndex] ?: return false
        val idx = list.indexOfFirst { it.id == noteId }
        if (idx < 0) return false
        pushUndoSnapshot()
        list.removeAt(idx)
        if (list.isEmpty()) {
            notesMap.remove(pageIndex)
        }
        return true
    }

    fun toggleBookmark(pageIndex: Int, label: String = ""): Boolean {
        val idx = bookmarkList.indexOfFirst { it.pageIndex == pageIndex }
        return if (idx >= 0) {
            bookmarkList.removeAt(idx)
            false
        } else {
            bookmarkList.add(PdfPageBookmark(pageIndex = pageIndex, label = label))
            true
        }
    }

    // An open dialog must not change a replacement bookmark, even on the same page.
    fun renameBookmark(original: PdfPageBookmark, label: String): Boolean {
        val index = bookmarkList.indexOfFirst { it === original }
        if (index < 0 || !original.canRenameTo(label)) return false
        bookmarkList[index] = original.copy(label = label.trim())
        return true
    }

    fun removeBookmark(original: PdfPageBookmark): Boolean {
        val index = bookmarkList.indexOfFirst { it === original }
        if (index < 0) return false
        bookmarkList.removeAt(index)
        return true
    }

    fun clearPageAnnotations(pageIndex: Int): Boolean {
        val hasStrokes = !strokesMap[pageIndex].isNullOrEmpty()
        val hasNotes = !notesMap[pageIndex].isNullOrEmpty()
        if (!hasStrokes && !hasNotes) return false
        pushUndoSnapshot()
        strokesMap.remove(pageIndex)
        notesMap.remove(pageIndex)
        return true
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(snapshot())
        val previous = undoStack.removeLast()
        restoreAnnotationState(previous)
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(snapshot())
        trimUndoHistory()
        val next = redoStack.removeLast()
        restoreAnnotationState(next)
        return true
    }

    fun totalAnnotatedPages(): Int {
        val pages = HashSet<Int>()
        for ((page, list) in strokesMap) {
            if (list.isNotEmpty()) pages.add(page)
        }
        for ((page, list) in notesMap) {
            if (list.isNotEmpty()) pages.add(page)
        }
        return pages.size
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(snapshot())
        trimUndoHistory()
        redoStack.clear()
    }

    private fun trimUndoHistory() {
        val limit = maxHistorySize.coerceAtLeast(1)
        while (undoStack.size > limit) {
            undoStack.removeFirst()
        }
    }

    private fun restoreAnnotationState(state: PdfDocumentAnnotations) {
        version = state.version
        strokesMap.clear()
        for ((page, list) in state.strokesByPage) {
            if (list.isNotEmpty()) {
                strokesMap[page] = list.toMutableList()
            }
        }
        notesMap.clear()
        for ((page, list) in state.stickyNotesByPage) {
            if (list.isNotEmpty()) {
                notesMap[page] = list.toMutableList()
            }
        }
    }

    private fun strokeIntersectsCircle(
        stroke: PdfPageStroke,
        cx: Float,
        cy: Float,
        radius: Float
    ): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        val rSq = radius * radius

        if (stroke.isShape && stroke.shapeType.equals("RECT", ignoreCase = true) && pts.size >= 2) {
            val a = pts.first()
            val b = pts.last()
            val minX = min(a.nx, b.nx)
            val maxX = max(a.nx, b.nx)
            val minY = min(a.ny, b.ny)
            val maxY = max(a.ny, b.ny)
            // Hit either the 4 edges or the expanded bounding box
            if (cx in (minX - radius)..(maxX + radius) && cy in (minY - radius)..(maxY + radius)) {
                return true
            }
        }

        for (p in pts) {
            val dx = p.nx - cx
            val dy = p.ny - cy
            if (dx * dx + dy * dy <= rSq) return true
        }

        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val segMinX = min(a.nx, b.nx) - radius
            val segMaxX = max(a.nx, b.nx) + radius
            val segMinY = min(a.ny, b.ny) - radius
            val segMaxY = max(a.ny, b.ny) + radius
            if (cx in segMinX..segMaxX && cy in segMinY..segMaxY) {
                if (pointToSegmentDistanceSq(cx, cy, a.nx, a.ny, b.nx, b.ny) <= rSq) {
                    return true
                }
            }
        }
        return false
    }

    private fun pointToSegmentDistanceSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 1e-12f) {
            val dx = px - ax
            val dy = py - ay
            return dx * dx + dy * dy
        }
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * abx
        val projY = ay + t * aby
        val dx = px - projX
        val dy = py - projY
        return dx * dx + dy * dy
    }
}

object PdfViewportCachePolicy {
    const val MAX_RENDER_CACHE_PAGES = 7
    const val MAX_THUMBNAIL_CACHE_PAGES = 24
    const val MAX_BITMAP_LONG_EDGE_PX = 2048
    const val MAX_THUMBNAIL_LONG_EDGE_PX = 320

    fun clampPageIndex(pageIndex: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return pageIndex.coerceIn(0, pageCount - 1)
    }

    fun pagesToPrefetch(currentPage: Int, pageCount: Int, radius: Int = 2): List<Int> {
        if (pageCount <= 0) return emptyList()
        val center = clampPageIndex(currentPage, pageCount)
        val safeRadius = radius.coerceAtLeast(0)
        val ordered = ArrayList<Int>(1 + safeRadius * 2)
        ordered.add(center)
        for (offset in 1..safeRadius) {
            val forward = center + offset
            if (forward < pageCount) ordered.add(forward)
            val backward = center - offset
            if (backward >= 0) ordered.add(backward)
        }
        return ordered
    }

    fun computeTargetBitmapSize(
        pageWidthPt: Int,
        pageHeightPt: Int,
        requestedWidthPx: Int,
        maxLongEdgePx: Int = MAX_BITMAP_LONG_EDGE_PX
    ): Pair<Int, Int> {
        val safeW = pageWidthPt.coerceAtLeast(1)
        val safeH = pageHeightPt.coerceAtLeast(1)
        val safeMax = maxLongEdgePx.coerceAtLeast(1)
        val safeReqW = requestedWidthPx.coerceAtLeast(1)

        val aspect = safeH.toDouble() / safeW.toDouble()
        var targetW = safeReqW.toDouble()
        var targetH = targetW * aspect

        val longEdge = max(targetW, targetH)
        if (longEdge > safeMax) {
            val scale = safeMax.toDouble() / longEdge
            targetW *= scale
            targetH *= scale
        }

        val outW = targetW.roundToInt().coerceIn(1, safeMax)
        val outH = targetH.roundToInt().coerceIn(1, safeMax)
        return outW to outH
    }

    fun computeEvictionCandidates(
        cachedPages: Set<Int>,
        currentPage: Int,
        maxCached: Int = MAX_RENDER_CACHE_PAGES
    ): List<Int> {
        val safeMax = maxCached.coerceAtLeast(0)
        val excess = cachedPages.size - safeMax
        if (excess <= 0) return emptyList()
        return cachedPages
            .sortedWith(
                compareByDescending<Int> { abs(it - currentPage) }
                    .thenByDescending { it }
            )
            .take(excess)
    }

    /**
     * Converts normalized [0..1] drag endpoints into a clamped pixel crop rectangle
     * `[left, top, width, height]` for [bitmapWidth] x [bitmapHeight], or null if
     * the selection is smaller than [minEdgePx] on either axis.
     */
    fun computeNormalizedCropRect(
        startNx: Float,
        startNy: Float,
        endNx: Float,
        endNy: Float,
        bitmapWidth: Int,
        bitmapHeight: Int,
        minEdgePx: Int = 12
    ): IntArray? {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
        if (!startNx.isFinite() || !startNy.isFinite() || !endNx.isFinite() || !endNy.isFinite()) return null

        val nx1 = startNx.coerceIn(0f, 1f)
        val ny1 = startNy.coerceIn(0f, 1f)
        val nx2 = endNx.coerceIn(0f, 1f)
        val ny2 = endNy.coerceIn(0f, 1f)

        val rawLeft = (min(nx1, nx2) * bitmapWidth).roundToInt()
        val rawRight = (max(nx1, nx2) * bitmapWidth).roundToInt()
        val rawTop = (min(ny1, ny2) * bitmapHeight).roundToInt()
        val rawBottom = (max(ny1, ny2) * bitmapHeight).roundToInt()

        val rawWidth = rawRight - rawLeft
        val rawHeight = rawBottom - rawTop
        if (rawWidth <= 0 || rawHeight <= 0) return null

        val left = rawLeft.coerceIn(0, bitmapWidth - 1)
        val top = rawTop.coerceIn(0, bitmapHeight - 1)
        val width = rawWidth.coerceIn(1, bitmapWidth - left)
        val height = rawHeight.coerceIn(1, bitmapHeight - top)

        if (width < minEdgePx || height < minEdgePx) return null

        return intArrayOf(left, top, width, height)
    }
}
