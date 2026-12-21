package com.ideanotes.pro.ink

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

data class InkPoint(
    val x: Float,
    val y: Float,
    val timestamp: Long,
    val pressure: Float = 0.5f
)

data class InkBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f

    fun intersectsPoint(x: Float, y: Float, padding: Float): Boolean {
        return x >= minX - padding &&
            x <= maxX + padding &&
            y >= minY - padding &&
            y <= maxY + padding
    }

    fun intersectsBounds(other: InkBounds, padding: Float = 0f): Boolean {
        return maxX + padding >= other.minX &&
            minX - padding <= other.maxX &&
            maxY + padding >= other.minY &&
            minY - padding <= other.maxY
    }
}

data class InkStroke(
    val colorArgb: Long,
    val strokeWidth: Float,
    val isHighlighter: Boolean = false,
    val points: List<InkPoint>,
    val isShape: Boolean = false,
    val isDrawing: Boolean = false
) {
    fun boundingBox(): InkBounds? {
        if (points.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (pt in points) {
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
        }
        if (!minX.isFinite()) return null
        return InkBounds(minX, minY, maxX, maxY)
    }

    fun translated(dx: Float, dy: Float): InkStroke {
        return copy(
            points = points.map { it.copy(x = it.x + dx, y = it.y + dy) }
        )
    }

    fun scaledToBounds(oldBounds: InkBounds, newBounds: InkBounds): InkStroke {
        val oldW = oldBounds.width
        val oldH = oldBounds.height
        val newW = newBounds.width
        val newH = newBounds.height
        val mapped = points.map { pt ->
            val nx = if (oldW >= 1e-3f) {
                newBounds.minX + ((pt.x - oldBounds.minX) / oldW) * newW
            } else {
                newBounds.centerX
            }
            val ny = if (oldH >= 1e-3f) {
                newBounds.minY + ((pt.y - oldBounds.minY) / oldH) * newH
            } else {
                newBounds.centerY
            }
            pt.copy(x = nx, y = ny)
        }
        return copy(points = mapped)
    }
}

object StrokeJsonCodec {
    private const val SCHEMA_VERSION = 1
    private const val DEFAULT_COLOR_ARGB = 0xFF1A1C1EL
    private const val MIN_WIDTH = 1f
    private const val MAX_WIDTH = 120f
    private const val MIN_PRESSURE = 0.05f
    private const val MAX_PRESSURE = 2.0f

    fun encode(strokes: List<InkStroke>): String {
        val strokesArray = JSONArray()
        for (stroke in strokes) {
            val validPoints = stroke.points.filter { it.x.isFinite() && it.y.isFinite() }
            if (validPoints.isEmpty()) continue

            val safeWidth = stroke.strokeWidth
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_WIDTH, MAX_WIDTH)
                ?: 5f

            val ptsArray = JSONArray()
            for (pt in validPoints) {
                val safePressure = pt.pressure
                    .takeIf { it.isFinite() }
                    ?.coerceIn(MIN_PRESSURE, MAX_PRESSURE)
                    ?: 0.5f
                ptsArray.put(
                    JSONObject().apply {
                        put("x", pt.x.toDouble())
                        put("y", pt.y.toDouble())
                        put("t", pt.timestamp)
                        put("p", safePressure.toDouble())
                    }
                )
            }

            strokesArray.put(
                JSONObject().apply {
                    put("c", stroke.colorArgb)
                    put("w", safeWidth.toDouble())
                    put("h", stroke.isHighlighter)
                    if (stroke.isShape) put("sh", true)
                    if (stroke.isDrawing) put("d", true)
                    put("pts", ptsArray)
                }
            )
        }

        return JSONObject().apply {
            put("v", SCHEMA_VERSION)
            put("strokes", strokesArray)
        }.toString()
    }

    fun decode(json: String): List<InkStroke> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()

        return runCatching {
            val strokesArray = when {
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("strokes") ?: return@runCatching emptyList()
                }
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> return@runCatching emptyList()
            }

            buildList(strokesArray.length()) {
                for (i in 0 until strokesArray.length()) {
                    val sObj = strokesArray.optJSONObject(i) ?: continue
                    val ptsArr = sObj.optJSONArray("pts") ?: continue
                    val points = decodePoints(ptsArr)
                    if (points.isEmpty()) continue

                    val color = if (sObj.has("c")) sObj.optLong("c", DEFAULT_COLOR_ARGB) else DEFAULT_COLOR_ARGB
                    val rawWidth = sObj.optDouble("w", 5.0).toFloat()
                    val safeWidth = rawWidth
                        .takeIf { it.isFinite() }
                        ?.coerceIn(MIN_WIDTH, MAX_WIDTH)
                        ?: 5f

                    add(
                        InkStroke(
                            colorArgb = color,
                            strokeWidth = safeWidth,
                            isHighlighter = sObj.optBoolean("h", false),
                            points = points,
                            isShape = sObj.optBoolean("sh", false),
                            isDrawing = sObj.optBoolean("d", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodePoints(ptsArr: JSONArray): List<InkPoint> {
        return buildList(ptsArr.length()) {
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.optJSONObject(j) ?: continue
                if (!p.has("x") || !p.has("y")) continue
                val x = p.optDouble("x", Double.NaN).toFloat()
                val y = p.optDouble("y", Double.NaN).toFloat()
                if (!x.isFinite() || !y.isFinite()) continue

                val timestamp = p.optLong("t", 0L)
                val rawPressure = p.optDouble("p", 0.5).toFloat()
                val safePressure = rawPressure
                    .takeIf { it.isFinite() }
                    ?.coerceIn(MIN_PRESSURE, MAX_PRESSURE)
                    ?: 0.5f

                add(InkPoint(x = x, y = y, timestamp = timestamp, pressure = safePressure))
            }
        }
    }
}

/** Body mutation associated with a single ink-history transition. */
data class InkBodyEdit(val before: String, val after: String) {
    // Preserve text appended since conversion. Other edits may have changed the
    // converted span itself; refuse rather than silently overwrite the note.
    fun applyTo(current: String, undo: Boolean): String? {
        val expected = if (undo) after else before
        val replacement = if (undo) before else after
        if (current == expected) return replacement
        if (expected.isNotEmpty() && current.startsWith(expected)) {
            return replacement + current.substring(expected.length)
        }
        return null
    }
}

class InkEngine(
    private val maxHistorySize: Int = 50
) {
    private val _strokes = mutableListOf<InkStroke>()
    private data class HistorySnapshot(val strokes: List<InkStroke>, val bodyEdit: InkBodyEdit? = null)
    private val undoStack = ArrayDeque<HistorySnapshot>()
    private val redoStack = ArrayDeque<HistorySnapshot>()
    val nextUndoBodyEdit: InkBodyEdit? get() = undoStack.lastOrNull()?.bodyEdit
    val nextRedoBodyEdit: InkBodyEdit? get() = redoStack.lastOrNull()?.bodyEdit
    private var eraseTransactionSnapshot: List<InkStroke>? = null
    private var eraseTransactionDirty: Boolean = false

    val strokes: List<InkStroke>
        get() = _strokes.toList()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun load(initialStrokes: List<InkStroke>) {
        clearEraseTransaction()
        _strokes.clear()
        _strokes.addAll(initialStrokes.filter { it.points.isNotEmpty() })
        undoStack.clear()
        redoStack.clear()
    }

    fun addStroke(stroke: InkStroke): Boolean {
        clearEraseTransaction()
        if (stroke.points.isEmpty()) return false
        pushUndoSnapshot()
        _strokes.add(stroke)
        redoStack.clear()
        return true
    }

    fun undo(): Boolean {
        clearEraseTransaction()
        if (undoStack.isEmpty()) return false
        val previous = undoStack.removeLast()
        redoStack.addLast(HistorySnapshot(_strokes.toList(), previous.bodyEdit))
        _strokes.clear()
        _strokes.addAll(previous.strokes)
        return true
    }

    fun redo(): Boolean {
        clearEraseTransaction()
        if (redoStack.isEmpty()) return false
        val next = redoStack.removeLast()
        pushUndoSnapshot(next.bodyEdit)
        _strokes.clear()
        _strokes.addAll(next.strokes)
        return true
    }

    fun clear(): Boolean {
        clearEraseTransaction()
        if (_strokes.isEmpty()) return false
        pushUndoSnapshot()
        _strokes.clear()
        redoStack.clear()
        return true
    }

    /** Clears only handwriting-to-text strokes, preserving Drawings, Shapes, and Highlights. */
    fun clearOcrStrokes(): Boolean {
        clearEraseTransaction()
        val remaining = _strokes.filter { it.isDrawing || it.isShape || it.isHighlighter }
        if (remaining.size == _strokes.size) return false
        pushUndoSnapshot()
        _strokes.clear()
        _strokes.addAll(remaining)
        redoStack.clear()
        return true
    }

    /** Locks all pending OCR handwriting strokes as permanent ink drawings (undoable). */
    fun lockPendingOcrStrokesAsInk(): Int {
        clearEraseTransaction()
        val count = _strokes.count { !it.isHighlighter && !it.isShape && !it.isDrawing }
        if (count == 0) return 0
        pushUndoSnapshot()
        for (i in _strokes.indices) {
            val s = _strokes[i]
            if (!s.isHighlighter && !s.isShape && !s.isDrawing) {
                _strokes[i] = s.copy(isDrawing = true)
            }
        }
        redoStack.clear()
        return count
    }

    /**
     * Finds the pending OCR stroke at (x, y) and BFS-expands across nearby pending OCR strokes
     * (ignoring highlighters, shapes, and locked drawing strokes) to isolate a single handwritten phrase.
     */
    fun findOcrStrokeClusterAt(
        x: Float,
        y: Float,
        hitRadius: Float = 56f,
        clusterGap: Float = 96f
    ): Set<Int> {
        if (!x.isFinite() || !y.isFinite() || !hitRadius.isFinite() || hitRadius < 0f) return emptySet()
        if (_strokes.isEmpty()) return emptySet()

        var seedIndex = -1
        for (i in _strokes.indices.reversed()) {
            val s = _strokes[i]
            if (!s.isHighlighter && !s.isShape && !s.isDrawing && hitsStroke(s, x, y, hitRadius)) {
                seedIndex = i
                break
            }
        }
        if (seedIndex == -1) return emptySet()

        val selected = linkedSetOf(seedIndex)
        val boxes = _strokes.map { it.boundingBox() }
        val queue = ArrayDeque<Int>()
        queue.addLast(seedIndex)

        while (queue.isNotEmpty()) {
            val currentIdx = queue.removeFirst()
            val currentBox = boxes[currentIdx] ?: continue
            for (i in _strokes.indices) {
                if (i in selected) continue
                val candidate = _strokes[i]
                if (candidate.isHighlighter || candidate.isShape || candidate.isDrawing) continue
                val otherBox = boxes[i] ?: continue
                if (currentBox.intersectsBounds(otherBox, padding = clusterGap)) {
                    selected.add(i)
                    queue.addLast(i)
                }
            }
        }
        return selected
    }

    fun eraseNear(x: Float, y: Float, radius: Float = 24f): Int {
        clearEraseTransaction()
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0f) return 0
        if (_strokes.isEmpty()) return 0

        val remaining = ArrayList<InkStroke>(_strokes.size)
        var removedCount = 0

        for (stroke in _strokes) {
            if (hitsStroke(stroke, x, y, radius)) {
                removedCount++
            } else {
                remaining.add(stroke)
            }
        }

        if (removedCount > 0) {
            pushUndoSnapshot()
            _strokes.clear()
            _strokes.addAll(remaining)
            redoStack.clear()
        }
        return removedCount
    }

    fun beginEraseTransaction() {
        if (eraseTransactionSnapshot == null) {
            eraseTransactionSnapshot = _strokes.toList()
            eraseTransactionDirty = false
        }
    }

    fun eraseNearInTransaction(x: Float, y: Float, radius: Float = 24f, partial: Boolean = false): Int {
        if (eraseTransactionSnapshot == null) {
            beginEraseTransaction()
        }
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0f) return 0
        if (_strokes.isEmpty()) return 0

        val remaining = ArrayList<InkStroke>(_strokes.size)
        var removedCount = 0

        for (stroke in _strokes) {
            if (!hitsStroke(stroke, x, y, radius)) {
                remaining.add(stroke)
            } else if (partial && !stroke.isShape) {
                val fragments = PartialInkEraser.clip(stroke, x, y, radius)
                if (fragments.size != 1 || fragments.single() !== stroke) removedCount++
                remaining.addAll(fragments)
            } else {
                removedCount++
            }
        }

        if (removedCount > 0) {
            _strokes.clear()
            _strokes.addAll(remaining)
            eraseTransactionDirty = true
        }
        return removedCount
    }

    fun endEraseTransaction(): Boolean {
        val snap = eraseTransactionSnapshot
        val dirty = eraseTransactionDirty
        eraseTransactionSnapshot = null
        eraseTransactionDirty = false
        if (snap != null && dirty) {
            undoStack.addLast(HistorySnapshot(snap))
            while (undoStack.size > maxHistorySize) {
                undoStack.removeFirst()
            }
            redoStack.clear()
            return true
        }
        return false
    }

    private fun clearEraseTransaction() {
        eraseTransactionSnapshot = null
        eraseTransactionDirty = false
    }

    fun eraseInBounds(bounds: InkBounds, padding: Float = 10f): Int {
        clearEraseTransaction()
        if (!bounds.minX.isFinite() || !bounds.minY.isFinite() ||
            !bounds.maxX.isFinite() || !bounds.maxY.isFinite() ||
            !padding.isFinite() || padding < 0f
        ) return 0
        if (_strokes.isEmpty()) return 0

        val rectMinX = minOf(bounds.minX, bounds.maxX) - padding
        val rectMinY = minOf(bounds.minY, bounds.maxY) - padding
        val rectMaxX = maxOf(bounds.minX, bounds.maxX) + padding
        val rectMaxY = maxOf(bounds.minY, bounds.maxY) + padding
        if (!rectMinX.isFinite() || !rectMinY.isFinite() || !rectMaxX.isFinite() || !rectMaxY.isFinite()) {
            return 0
        }

        val remaining = ArrayList<InkStroke>(_strokes.size)
        var removedCount = 0

        for (stroke in _strokes) {
            if (strokeIntersectsRect(stroke, rectMinX, rectMinY, rectMaxX, rectMaxY)) {
                removedCount++
            } else {
                remaining.add(stroke)
            }
        }

        if (removedCount > 0) {
            pushUndoSnapshot()
            _strokes.clear()
            _strokes.addAll(remaining)
            redoStack.clear()
        }
        return removedCount
    }

    /**
     * Finds the stroke at (x, y) and expands to connected nearby strokes (e.g., an entire
     * handwritten word or phrase) so the user can drag handwritten text smoothly as a unit.
     */
    fun findStrokeGroupAt(
        x: Float,
        y: Float,
        hitRadius: Float = 32f,
        clusterGap: Float = 52f
    ): Set<Int> {
        if (!x.isFinite() || !y.isFinite() || !hitRadius.isFinite() || hitRadius < 0f) return emptySet()
        if (_strokes.isEmpty()) return emptySet()

        var seedIndex = -1
        for (i in _strokes.indices.reversed()) {
            if (hitsStroke(_strokes[i], x, y, hitRadius)) {
                seedIndex = i
                break
            }
        }
        if (seedIndex == -1) return emptySet()

        val selected = linkedSetOf(seedIndex)
        // If it's a geometric shape, drag just that shape; if handwriting, cluster nearby strokes
        if (_strokes[seedIndex].isShape) return selected

        val boxes = _strokes.map { it.boundingBox() }
        val queue = ArrayDeque<Int>()
        queue.addLast(seedIndex)

        while (queue.isNotEmpty()) {
            val currentIdx = queue.removeFirst()
            val currentBox = boxes[currentIdx] ?: continue
            for (i in _strokes.indices) {
                if (i in selected || _strokes[i].isShape) continue
                val otherBox = boxes[i] ?: continue
                if (currentBox.intersectsBounds(otherBox, padding = clusterGap)) {
                    selected.add(i)
                    queue.addLast(i)
                }
            }
        }
        return selected
    }

    fun translateStrokes(indices: Set<Int>, dx: Float, dy: Float): Boolean {
        clearEraseTransaction()
        if (indices.isEmpty() || !dx.isFinite() || !dy.isFinite()) return false
        if (hypot(dx, dy) < 0.5f) return false
        val validIndices = indices.filter { it in _strokes.indices }
        if (validIndices.isEmpty()) return false

        val wouldOverflow = validIndices.any { idx ->
            _strokes[idx].points.any { pt ->
                !(pt.x + dx).isFinite() || !(pt.y + dy).isFinite()
            }
        }
        if (wouldOverflow) return false

        pushUndoSnapshot()
        for (idx in validIndices) {
            _strokes[idx] = _strokes[idx].translated(dx, dy)
        }
        redoStack.clear()
        return true
    }

    /** Rotate selected shapes as one undoable edit around their combined center. */
    fun rotateShapes(indices: Set<Int>, degrees: Float): Boolean {
        if (!degrees.isFinite() || indices.isEmpty() ||
            indices.any { it !in _strokes.indices || !_strokes[it].isShape }) return false
        val angle = degrees % 360f
        if (kotlin.math.abs(angle) < 0.001f) return false
        val bounds = indices.mapNotNull { _strokes[it].boundingBox() }
        if (bounds.size != indices.size) return false
        val cx = (bounds.minOf { it.minX }.toDouble() + bounds.maxOf { it.maxX }) / 2.0
        val cy = (bounds.minOf { it.minY }.toDouble() + bounds.maxOf { it.maxY }) / 2.0
        val radians = Math.toRadians(angle.toDouble())
        val cos = kotlin.math.cos(radians)
        val sin = kotlin.math.sin(radians)
        val rotated = indices.map { index ->
            val stroke = _strokes[index]
            index to stroke.copy(points = stroke.points.map { p ->
                val dx = p.x - cx
                val dy = p.y - cy
                p.copy(x = (cx + dx * cos - dy * sin).toFloat(),
                    y = (cy + dx * sin + dy * cos).toFloat())
            })
        }
        if (rotated.any { (_, stroke) -> stroke.points.any { !it.x.isFinite() || !it.y.isFinite() } }) return false
        clearEraseTransaction()
        pushUndoSnapshot()
        rotated.forEach { (index, stroke) -> _strokes[index] = stroke }
        redoStack.clear()
        return true
    }

    fun resizeStrokes(indices: Set<Int>, targetBounds: InkBounds, minSpanPx: Float = 12f): Boolean {
        clearEraseTransaction()
        if (indices.isEmpty()) return false
        if (!targetBounds.minX.isFinite() || !targetBounds.minY.isFinite() ||
            !targetBounds.maxX.isFinite() || !targetBounds.maxY.isFinite() ||
            !minSpanPx.isFinite() || minSpanPx <= 0f
        ) return false
        val validIndices = indices.filter { it in _strokes.indices }
        if (validIndices.isEmpty()) return false

        var oldMinX = Float.POSITIVE_INFINITY
        var oldMinY = Float.POSITIVE_INFINITY
        var oldMaxX = Float.NEGATIVE_INFINITY
        var oldMaxY = Float.NEGATIVE_INFINITY
        for (idx in validIndices) {
            val b = _strokes[idx].boundingBox() ?: continue
            if (b.minX < oldMinX) oldMinX = b.minX
            if (b.minY < oldMinY) oldMinY = b.minY
            if (b.maxX > oldMaxX) oldMaxX = b.maxX
            if (b.maxY > oldMaxY) oldMaxY = b.maxY
        }
        if (!oldMinX.isFinite()) return false
        val oldBounds = InkBounds(oldMinX, oldMinY, oldMaxX, oldMaxY)
        val normTarget = InkBounds(
            minX = minOf(targetBounds.minX, targetBounds.maxX),
            minY = minOf(targetBounds.minY, targetBounds.maxY),
            maxX = maxOf(targetBounds.minX, targetBounds.maxX),
            maxY = maxOf(targetBounds.minY, targetBounds.maxY)
        )
        if (maxOf(normTarget.width, normTarget.height) < minSpanPx) return false
        if (oldBounds.width >= 1f && normTarget.width < minSpanPx) return false
        if (oldBounds.height >= 1f && normTarget.height < minSpanPx) return false

        val noOp = kotlin.math.abs(normTarget.minX - oldBounds.minX) < 0.5f &&
            kotlin.math.abs(normTarget.minY - oldBounds.minY) < 0.5f &&
            kotlin.math.abs(normTarget.maxX - oldBounds.maxX) < 0.5f &&
            kotlin.math.abs(normTarget.maxY - oldBounds.maxY) < 0.5f
        if (noOp) return false

        val replacements = validIndices.map { idx ->
            idx to _strokes[idx].scaledToBounds(oldBounds, normTarget)
        }
        val hasInvalid = replacements.any { (_, stroke) ->
            stroke.points.any { !it.x.isFinite() || !it.y.isFinite() }
        }
        if (hasInvalid) return false

        pushUndoSnapshot()
        for ((idx, stroke) in replacements) {
            _strokes[idx] = stroke
        }
        redoStack.clear()
        return true
    }

    fun deleteStrokes(indices: Set<Int>): Int {
        clearEraseTransaction()
        if (indices.isEmpty() || _strokes.isEmpty()) return 0
        val validIndices = indices.filter { it in _strokes.indices }.toSet()
        if (validIndices.isEmpty()) return 0

        pushUndoSnapshot()
        val remaining = _strokes.filterIndexed { index, _ -> index !in validIndices }
        _strokes.clear()
        _strokes.addAll(remaining)
        redoStack.clear()
        return validIndices.size
    }

    fun deleteStrokeReferences(targets: List<InkStroke>): Int =
        deleteStrokeReferences(targets, null)

    fun deleteStrokeReferences(targets: List<InkStroke>, bodyEdit: InkBodyEdit?): Int {
        if (targets.isEmpty() || _strokes.isEmpty()) return 0
        clearEraseTransaction()
        val identitySet = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<InkStroke, Boolean>())
        targets.forEach { identitySet.add(it) }
        val toKeep = _strokes.filterNot { it in identitySet }
        val removed = _strokes.size - toKeep.size
        if (removed == 0) return 0
        pushUndoSnapshot(bodyEdit)
        _strokes.clear()
        _strokes.addAll(toKeep)
        redoStack.clear()
        return removed
    }

    fun recolorStrokes(indices: Set<Int>, newColorArgb: Long): Boolean {
        clearEraseTransaction()
        if (indices.isEmpty() || _strokes.isEmpty()) return false
        val indicesToChange = indices.filter { it in _strokes.indices && _strokes[it].colorArgb != newColorArgb }
        if (indicesToChange.isEmpty()) return false

        pushUndoSnapshot()
        for (idx in indicesToChange) {
            _strokes[idx] = _strokes[idx].copy(colorArgb = newColorArgb)
        }
        redoStack.clear()
        return true
    }

    fun duplicateStrokes(indices: Set<Int>, dx: Float = 28f, dy: Float = 28f): Set<Int> {
        clearEraseTransaction()
        if (indices.isEmpty() || _strokes.isEmpty() || !dx.isFinite() || !dy.isFinite()) return emptySet()
        val validSorted = indices.filter { it in _strokes.indices }.sorted()
        if (validSorted.isEmpty()) return emptySet()

        pushUndoSnapshot()
        val startIndex = _strokes.size
        val newIndices = linkedSetOf<Int>()
        for ((offset, idx) in validSorted.withIndex()) {
            _strokes.add(_strokes[idx].translated(dx, dy))
            newIndices.add(startIndex + offset)
        }
        redoStack.clear()
        return newIndices
    }

    /**
     * Atomically deletes [indicesToDelete], locks [indicesToLockAsDrawing] as permanent ink
     * drawings (so they are preserved and excluded from future OCR), and appends [replacementStrokes]
     * in a single undoable transaction.
     */
    fun replaceStrokesAndLock(
        indicesToDelete: Set<Int>,
        indicesToLockAsDrawing: Set<Int>,
        replacementStrokes: List<InkStroke>
    ): Boolean {
        clearEraseTransaction()
        val validDelete = indicesToDelete.filter { it in _strokes.indices }.toSet()
        val validLock = indicesToLockAsDrawing
            .filter { it in _strokes.indices && it !in validDelete }
            .toSet()
        val validReplacements = replacementStrokes.filter { it.points.isNotEmpty() }
        if (validDelete.isEmpty() && validLock.isEmpty() && validReplacements.isEmpty()) return false

        pushUndoSnapshot()
        val updated = ArrayList<InkStroke>(_strokes.size - validDelete.size + validReplacements.size)
        for (i in _strokes.indices) {
            if (i in validDelete) continue
            val stroke = _strokes[i]
            if (i in validLock) {
                updated.add(stroke.copy(isDrawing = true))
            } else {
                updated.add(stroke)
            }
        }
        updated.addAll(validReplacements)
        _strokes.clear()
        _strokes.addAll(updated)
        redoStack.clear()
        return true
    }

    fun ocrStrokes(): List<InkStroke> = filterForOcr(_strokes)

    fun ocrStrokesWithIndices(allowedIndices: Set<Int>? = null): List<Pair<Int, InkStroke>> =
        filterForOcrWithIndices(_strokes, allowedIndices)

    private fun pushUndoSnapshot(bodyEdit: InkBodyEdit? = null) {
        undoStack.addLast(HistorySnapshot(_strokes.toList(), bodyEdit))
        while (undoStack.size > maxHistorySize) {
            undoStack.removeFirst()
        }
    }

    companion object {
        private const val MICRO_DOT_MAX_SPAN = 4f
        private const val ORPHAN_DOT_MAX_DISTANCE = 90f

        fun filterForOcr(strokes: List<InkStroke>): List<InkStroke> =
            filterForOcrWithIndices(strokes).map { it.second }

        fun filterForOcrWithIndices(
            strokes: List<InkStroke>,
            allowedIndices: Set<Int>? = null
        ): List<Pair<Int, InkStroke>> {
            val sanitized = strokes.asSequence()
                .mapIndexedNotNull { index, stroke ->
                    if (allowedIndices != null && index !in allowedIndices) return@mapIndexedNotNull null
                    if (stroke.isHighlighter || stroke.isShape || stroke.isDrawing) return@mapIndexedNotNull null
                    val clean = stroke.points
                        .filter { it.x.isFinite() && it.y.isFinite() }
                        .sortedBy { it.timestamp }
                    if (clean.isEmpty()) {
                        null
                    } else {
                        val preserved = if (clean.size == stroke.points.size && clean == stroke.points) {
                            stroke
                        } else {
                            stroke.copy(points = clean)
                        }
                        index to preserved
                    }
                }
                .sortedBy { it.second.points.first().timestamp }
                .toList()

            if (sanitized.size <= 1) return sanitized

            val boxes = sanitized.map { it.second.boundingBox() }
            val hasLargerStroke = boxes.any { box ->
                box != null && (box.width >= MICRO_DOT_MAX_SPAN || box.height >= MICRO_DOT_MAX_SPAN)
            }
            if (!hasLargerStroke) return sanitized

            return sanitized.filterIndexed { index, _ ->
                val box = boxes[index] ?: return@filterIndexed false
                val isMicroDot = box.width < MICRO_DOT_MAX_SPAN && box.height < MICRO_DOT_MAX_SPAN
                if (!isMicroDot) return@filterIndexed true

                // Preserve legitimate dots (e.g., on 'i'/'j' or punctuation) near another stroke,
                // while dropping isolated orphan micro-dots left by stray taps.
                boxes.indices.any { otherIndex ->
                    if (otherIndex == index) return@any false
                    val otherBox = boxes[otherIndex] ?: return@any false
                    boundsDistance(box, otherBox) <= ORPHAN_DOT_MAX_DISTANCE
                }
            }
        }

        private fun boundsDistance(a: InkBounds, b: InkBounds): Float {
            val dx = when {
                a.maxX < b.minX -> b.minX - a.maxX
                b.maxX < a.minX -> a.minX - b.maxX
                else -> 0f
            }
            val dy = when {
                a.maxY < b.minY -> b.minY - a.maxY
                b.maxY < a.minY -> a.minY - b.maxY
                else -> 0f
            }
            return hypot(dx, dy)
        }

        /** Use the same segment clipping for gesture previews and rectangular erasure. */
        fun strokeHitsBounds(stroke: InkStroke, bounds: InkBounds, padding: Float): Boolean =
            strokeIntersectsRect(stroke, bounds.minX - padding, bounds.minY - padding,
                bounds.maxX + padding, bounds.maxY + padding)

        private fun strokeIntersectsRect(
            stroke: InkStroke,
            minX: Float,
            minY: Float,
            maxX: Float,
            maxY: Float
        ): Boolean {
            val pts = stroke.points
            if (pts.isEmpty()) return false
            val bounds = stroke.boundingBox() ?: return false
            if (bounds.maxX < minX || bounds.minX > maxX || bounds.maxY < minY || bounds.minY > maxY) {
                return false
            }
            if (pts.size == 1) {
                val pt = pts[0]
                return pt.x.isFinite() && pt.y.isFinite() &&
                    pt.x in minX..maxX && pt.y in minY..maxY
            }
            for (i in pts.indices) {
                val pt = pts[i]
                if (pt.x.isFinite() && pt.y.isFinite() && pt.x in minX..maxX && pt.y in minY..maxY) {
                    return true
                }
            }
            for (i in 0 until pts.size - 1) {
                val a = pts[i]
                val b = pts[i + 1]
                if (segmentIntersectsRect(a.x, a.y, b.x, b.y, minX, minY, maxX, maxY)) {
                    return true
                }
            }
            return false
        }

        private fun segmentIntersectsRect(
            ax: Float,
            ay: Float,
            bx: Float,
            by: Float,
            minX: Float,
            minY: Float,
            maxX: Float,
            maxY: Float
        ): Boolean {
            if (!ax.isFinite() || !ay.isFinite() || !bx.isFinite() || !by.isFinite()) return false
            var t0 = 0f
            var t1 = 1f
            val dx = bx - ax
            val dy = by - ay

            if (dx == 0f) {
                if (ax < minX || ax > maxX) return false
            } else {
                val invDx = 1f / dx
                var tNear = (minX - ax) * invDx
                var tFar = (maxX - ax) * invDx
                if (tNear > tFar) {
                    val tmp = tNear
                    tNear = tFar
                    tFar = tmp
                }
                if (tNear > t0) t0 = tNear
                if (tFar < t1) t1 = tFar
                if (t0 > t1) return false
            }

            if (dy == 0f) {
                if (ay < minY || ay > maxY) return false
            } else {
                val invDy = 1f / dy
                var tNear = (minY - ay) * invDy
                var tFar = (maxY - ay) * invDy
                if (tNear > tFar) {
                    val tmp = tNear
                    tNear = tFar
                    tFar = tmp
                }
                if (tNear > t0) t0 = tNear
                if (tFar < t1) t1 = tFar
                if (t0 > t1) return false
            }

            return t0 <= t1
        }

        fun hitsStroke(stroke: InkStroke, x: Float, y: Float, radius: Float): Boolean {
            val pts = stroke.points
            if (pts.isEmpty()) return false

            val effectiveRadius = radius + (stroke.strokeWidth * 0.5f)
            val bounds = stroke.boundingBox() ?: return false
            if (!bounds.intersectsPoint(x, y, effectiveRadius)) return false

            val radiusSq = effectiveRadius * effectiveRadius
            if (pts.size == 1) {
                return distSq(pts[0].x, pts[0].y, x, y) <= radiusSq
            }

            for (i in 0 until pts.size - 1) {
                val a = pts[i]
                val b = pts[i + 1]
                if (pointToSegmentDistSq(x, y, a.x, a.y, b.x, b.y) <= radiusSq) {
                    return true
                }
            }
            return false
        }

        private fun distSq(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx
            val dy = ay - by
            return dx * dx + dy * dy
        }

        private fun pointToSegmentDistSq(
            px: Float,
            py: Float,
            ax: Float,
            ay: Float,
            bx: Float,
            by: Float
        ): Float {
            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            if (abLenSq <= 1e-6f) {
                return distSq(px, py, ax, ay)
            }
            val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
            val projX = ax + t * abx
            val projY = ay + t * aby
            return distSq(px, py, projX, projY)
        }
    }
}

object AdaptiveInkColorPolicy {
    const val DARK_CANVAS_INK_ARGB: Long = 0xFFF2EDE4L
    const val LIGHT_CANVAS_INK_ARGB: Long = 0xFF1A1C1EL

    fun resolveIsDarkPaper(
        isDarkPaperTemplate: Boolean,
        darkMode: Boolean,
        eInkMode: Boolean
    ): Boolean = !eInkMode && (isDarkPaperTemplate || darkMode)

    fun resolveStrokeDisplayColor(
        storedColorArgb: Long,
        isDarkCanvas: Boolean,
        isHighlighter: Boolean = false
    ): Long {
        if (isHighlighter) return storedColorArgb
        val alpha = (storedColorArgb ushr 24) and 0xFFL
        val r = ((storedColorArgb ushr 16) and 0xFFL).toInt()
        val g = ((storedColorArgb ushr 8) and 0xFFL).toInt()
        val b = (storedColorArgb and 0xFFL).toInt()
        val maxChannel = maxOf(r, g, b)
        val minChannel = minOf(r, g, b)
        val chroma = maxChannel - minChannel
        if (chroma > 42) return storedColorArgb
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        val targetRgb = when {
            isDarkCanvas && luma < 95.0 -> DARK_CANVAS_INK_ARGB and 0x00FFFFFFL
            !isDarkCanvas && luma > 185.0 -> LIGHT_CANVAS_INK_ARGB and 0x00FFFFFFL
            else -> return storedColorArgb
        }
        return (alpha shl 24) or targetRgb
    }
}
