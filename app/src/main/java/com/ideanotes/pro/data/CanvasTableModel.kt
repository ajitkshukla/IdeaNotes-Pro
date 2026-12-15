package com.ideanotes.pro.data

import com.ideanotes.pro.ink.InkStroke
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.floor

/**
 * Immutable data model for an interactive canvas table stored as compact JSON
 * inside an [AttachmentEntity]'s `uriOrUrl` column (`AttachmentType.TABLE`).
 */
data class CanvasTableData(
    val rows: Int,
    val cols: Int,
    val cells: List<List<String>>
) {
    fun withCellText(row: Int, col: Int, text: String): CanvasTableData {
        if (row !in 0 until rows || col !in 0 until cols) return this
        val updatedCells = cells.mapIndexed { rIdx, rowCells ->
            if (rIdx != row) {
                rowCells
            } else {
                rowCells.mapIndexed { cIdx, existing ->
                    if (cIdx == col) text else existing
                }
            }
        }
        return copy(cells = updatedCells)
    }

    fun appendCellText(row: Int, col: Int, text: String): CanvasTableData {
        if (row !in 0 until rows || col !in 0 until cols) return this
        if (row !in cells.indices || col !in cells[row].indices) return this
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return this
        val current = cells[row][col]
        val merged = if (current.isBlank()) trimmed else "$current $trimmed"
        return withCellText(row, col, merged)
    }

    fun addRow(): CanvasTableData {
        if (rows >= MAX_ROWS) return this
        val newRow = List(cols) { "" }
        return copy(rows = rows + 1, cells = cells + listOf(newRow))
    }

    fun removeRow(): CanvasTableData {
        if (rows <= MIN_ROWS) return this
        return copy(rows = rows - 1, cells = cells.dropLast(1))
    }

    fun addCol(): CanvasTableData {
        if (cols >= MAX_COLS) return this
        val updatedCells = cells.map { rowCells -> rowCells + "" }
        return copy(cols = cols + 1, cells = updatedCells)
    }

    fun removeCol(): CanvasTableData {
        if (cols <= MIN_COLS) return this
        val updatedCells = cells.map { rowCells -> rowCells.dropLast(1) }
        return copy(cols = cols - 1, cells = updatedCells)
    }

    fun toMarkdown(): String {
        if (rows <= 0 || cols <= 0 || cells.isEmpty()) return ""
        val sb = StringBuilder()
        fun formatRow(rowValues: List<String>): String {
            return (0 until cols).joinToString(separator = " | ", prefix = "| ", postfix = " |") { c ->
                val raw = rowValues.getOrNull(c).orEmpty()
                raw.replace("\r\n", " ")
                    .replace("\r", " ")
                    .replace("\n", " ")
                    .replace("|", "\\|")
                    .trim()
            }
        }
        sb.append(formatRow(cells.getOrNull(0).orEmpty()))
        sb.append('\n')
        sb.append(List(cols) { "---" }.joinToString(separator = " | ", prefix = "| ", postfix = " |"))
        for (r in 1 until rows) {
            sb.append('\n')
            sb.append(formatRow(cells.getOrNull(r).orEmpty()))
        }
        return sb.toString()
    }

    companion object {
        const val MIN_ROWS: Int = 1
        const val MAX_ROWS: Int = 12
        const val MIN_COLS: Int = 1
        const val MAX_COLS: Int = 10

        fun create(
            rows: Int,
            cols: Int,
            cellTexts: Map<Pair<Int, Int>, String> = emptyMap()
        ): CanvasTableData {
            val clampedRows = rows.coerceIn(MIN_ROWS, MAX_ROWS)
            val clampedCols = cols.coerceIn(MIN_COLS, MAX_COLS)
            val grid = List(clampedRows) { r ->
                List(clampedCols) { c ->
                    cellTexts[r to c].orEmpty()
                }
            }
            return CanvasTableData(rows = clampedRows, cols = clampedCols, cells = grid)
        }

        fun encode(data: CanvasTableData): String {
            val clampedRows = data.rows.coerceIn(MIN_ROWS, MAX_ROWS)
            val clampedCols = data.cols.coerceIn(MIN_COLS, MAX_COLS)
            val root = JSONObject()
            root.put("rows", clampedRows)
            root.put("cols", clampedCols)
            val cellsJson = JSONArray()
            for (r in 0 until clampedRows) {
                val rowJson = JSONArray()
                val sourceRow = data.cells.getOrNull(r)
                for (c in 0 until clampedCols) {
                    rowJson.put(sourceRow?.getOrNull(c).orEmpty())
                }
                cellsJson.put(rowJson)
            }
            root.put("cells", cellsJson)
            return root.toString()
        }

        fun decode(rawJson: String): CanvasTableData {
            if (rawJson.isBlank()) return create(2, 2)
            return runCatching {
                val root = JSONObject(rawJson)
                val cellsArray = root.optJSONArray("cells")
                val hasExplicitDims = root.has("rows") && root.has("cols")
                if (!hasExplicitDims && cellsArray == null) {
                    return@runCatching create(2, 2)
                }
                val parsedRows = if (root.has("rows")) {
                    root.getInt("rows")
                } else {
                    cellsArray?.length()?.takeIf { it > 0 } ?: 2
                }
                val parsedCols = if (root.has("cols")) {
                    root.getInt("cols")
                } else {
                    var maxRowLen = 0
                    if (cellsArray != null) {
                        for (r in 0 until cellsArray.length()) {
                            val rowLen = cellsArray.optJSONArray(r)?.length() ?: 0
                            if (rowLen > maxRowLen) maxRowLen = rowLen
                        }
                    }
                    maxRowLen.takeIf { it > 0 } ?: 2
                }
                val clampedRows = parsedRows.coerceIn(MIN_ROWS, MAX_ROWS)
                val clampedCols = parsedCols.coerceIn(MIN_COLS, MAX_COLS)
                val grid = List(clampedRows) { r ->
                    val rowArr = cellsArray?.optJSONArray(r)
                    List(clampedCols) { c ->
                        if (rowArr != null && c < rowArr.length() && !rowArr.isNull(c)) {
                            rowArr.optString(c, "")
                        } else {
                            ""
                        }
                    }
                }
                CanvasTableData(rows = clampedRows, cols = clampedCols, cells = grid)
            }.getOrElse {
                create(2, 2)
            }
        }
    }
}

/**
 * Resolved pixel bounding box for a floating canvas table, guaranteeing identical
 * clamped geometry between UI rendering and stylus hit-testing.
 */
data class TableBoundsPx(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/**
 * Shared geometry helper that clamps table dimensions and position consistently across
 * Compose layout, handwriting cell routing, and scribble-to-clear hit-testing.
 */
object CanvasTableGeometry {
    const val MIN_WIDTH_DP = 180f
    const val MAX_WIDTH_DP = 1200f
    const val MIN_HEIGHT_DP = 96f
    const val MAX_HEIGHT_DP = 1200f

    fun resolveBoundsPx(
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float,
        density: Float
    ): TableBoundsPx {
        val safeDensity = if (density.isFinite()) density.coerceAtLeast(0.5f) else 1f
        val left = if (posX.isFinite()) posX.coerceAtLeast(0f) else 0f
        val top = if (posY.isFinite()) posY.coerceAtLeast(0f) else 0f
        val safeWidthDp = if (widthDp.isFinite()) widthDp else MIN_WIDTH_DP
        val safeHeightDp = if (heightDp.isFinite()) heightDp else MIN_HEIGHT_DP
        val width = safeWidthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP) * safeDensity
        val height = safeHeightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP) * safeDensity
        return TableBoundsPx(left = left, top = top, width = width, height = height)
    }
}

/**
 * Pure-Kotlin hit-testing for routing stylus handwriting strokes into the matching
 * cell of an interactive canvas table.
 */
object CanvasTableHitTest {
    fun findTargetCell(
        strokeCenterX: Float,
        strokeCenterY: Float,
        tableLeftPx: Float,
        tableTopPx: Float,
        tableWidthPx: Float,
        tableHeightPx: Float,
        rows: Int,
        cols: Int,
        marginPx: Float = 12f
    ): Pair<Int, Int>? {
        if (!strokeCenterX.isFinite() || !strokeCenterY.isFinite() ||
            !tableLeftPx.isFinite() || !tableTopPx.isFinite() ||
            !tableWidthPx.isFinite() || !tableHeightPx.isFinite() ||
            tableWidthPx <= 0f || tableHeightPx <= 0f ||
            rows <= 0 || cols <= 0
        ) {
            return null
        }
        val safeMargin = if (marginPx.isFinite() && marginPx >= 0f) marginPx else 0f
        val minX = tableLeftPx - safeMargin
        val maxX = tableLeftPx + tableWidthPx + safeMargin
        val minY = tableTopPx - safeMargin
        val maxY = tableTopPx + tableHeightPx + safeMargin

        if (strokeCenterX !in minX..maxX || strokeCenterY !in minY..maxY) {
            return null
        }

        val normalizedX = (strokeCenterX - tableLeftPx) / tableWidthPx
        val normalizedY = (strokeCenterY - tableTopPx) / tableHeightPx
        val col = floor(normalizedX * cols).toInt().coerceIn(0, cols - 1)
        val row = floor(normalizedY * rows).toInt().coerceIn(0, rows - 1)
        return row to col
    }

    fun bucketStrokesIntoTableCells(
        indexedStrokes: List<Pair<Int, InkStroke>>,
        tableLeftPx: Float,
        tableTopPx: Float,
        tableWidthPx: Float,
        tableHeightPx: Float,
        rows: Int,
        cols: Int,
        marginPx: Float = 12f
    ): Map<Pair<Int, Int>, List<Int>> {
        if (indexedStrokes.isEmpty() || rows <= 0 || cols <= 0) {
            return emptyMap()
        }
        val buckets = linkedMapOf<Pair<Int, Int>, MutableList<Int>>()
        for ((strokeIndex, stroke) in indexedStrokes) {
            val box = stroke.boundingBox() ?: continue
            val cell = findTargetCell(
                strokeCenterX = box.centerX,
                strokeCenterY = box.centerY,
                tableLeftPx = tableLeftPx,
                tableTopPx = tableTopPx,
                tableWidthPx = tableWidthPx,
                tableHeightPx = tableHeightPx,
                rows = rows,
                cols = cols,
                marginPx = marginPx
            ) ?: continue
            buckets.getOrPut(cell) { mutableListOf() }.add(strokeIndex)
        }
        return buckets
    }
}

/**
 * Pure-Kotlin math helper for transferring floating canvas objects (images, text boxes, tables)
 * across multi-page note layouts while preserving their relative vertical position on the page.
 */
object PageTransferHelper {
    fun computeTargetPageY(
        currentY: Float,
        targetPageIndex: Int,
        pageStridePx: Float,
        topMarginPx: Float = 56f,
        itemHeightPx: Float = 120f,
        bottomMarginPx: Float = 88f
    ): Float {
        val safeCurrentY = if (currentY.isFinite()) currentY.coerceAtLeast(0f) else 0f
        if (!pageStridePx.isFinite() || pageStridePx <= 0f) {
            return safeCurrentY
        }
        val safeTargetPage = targetPageIndex.coerceAtLeast(0)
        val safeTopMargin = if (topMarginPx.isFinite() && topMarginPx >= 0f) topMarginPx else 56f
        val safeItemHeight = if (itemHeightPx.isFinite() && itemHeightPx >= 0f) itemHeightPx else 120f
        val safeBottomMargin = if (bottomMarginPx.isFinite()) bottomMarginPx.coerceAtLeast(0f) else 88f
        val maxLocalOffset = maxOf(safeTopMargin, pageStridePx - safeItemHeight - safeBottomMargin)
        val localOffset = (safeCurrentY % pageStridePx).coerceIn(safeTopMargin, maxLocalOffset)
        return safeTargetPage * pageStridePx + localOffset
    }

    fun computePageIndex(
        y: Float,
        pageStridePx: Float,
        pageCount: Int
    ): Int {
        if (pageCount <= 1 || !pageStridePx.isFinite() || pageStridePx <= 0f || !y.isFinite()) {
            return 0
        }
        return (y.coerceAtLeast(0f) / pageStridePx).toInt().coerceIn(0, pageCount - 1)
    }
}
