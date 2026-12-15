package com.ideanotes.pro.data

import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasTableModelTest {

    @Test
    fun create_clampsDimensionsAndPopulatesCells() {
        val clampedLow = CanvasTableData.create(rows = 0, cols = -3)
        assertEquals(1, clampedLow.rows)
        assertEquals(1, clampedLow.cols)
        assertEquals(listOf(listOf("")), clampedLow.cells)

        val clampedHigh = CanvasTableData.create(rows = 25, cols = 18)
        assertEquals(12, clampedHigh.rows)
        assertEquals(10, clampedHigh.cols)
        assertEquals(12, clampedHigh.cells.size)
        assertEquals(10, clampedHigh.cells[0].size)

        val populated = CanvasTableData.create(
            rows = 2,
            cols = 3,
            cellTexts = mapOf(
                (0 to 0) to "Item",
                (0 to 1) to "Qty",
                (1 to 2) to "$10"
            )
        )
        assertEquals("Item", populated.cells[0][0])
        assertEquals("Qty", populated.cells[0][1])
        assertEquals("", populated.cells[0][2])
        assertEquals("$10", populated.cells[1][2])
    }

    @Test
    fun encodeAndDecode_roundTripsAndHandlesMalformedJson() {
        val original = CanvasTableData.create(
            rows = 3,
            cols = 2,
            cellTexts = mapOf(
                (0 to 0) to "Name",
                (0 to 1) to "Notes \"quoted\"",
                (1 to 0) to "Alpha",
                (2 to 1) to "Line1\nLine2"
            )
        )
        val encoded = CanvasTableData.encode(original)
        val decoded = CanvasTableData.decode(encoded)
        assertEquals(original, decoded)

        val fallbackEmpty = CanvasTableData.decode("")
        assertEquals(CanvasTableData.create(2, 2), fallbackEmpty)

        val fallbackBadJson = CanvasTableData.decode("{not-valid-json")
        assertEquals(CanvasTableData.create(2, 2), fallbackBadJson)

        val fallbackEmptyObject = CanvasTableData.decode("{}")
        assertEquals(CanvasTableData.create(2, 2), fallbackEmptyObject)
    }

    @Test
    fun withCellText_and_appendCellText_behaveImmutably() {
        val base = CanvasTableData.create(2, 2)
        val updated = base.withCellText(0, 1, "Status")
        assertEquals("", base.cells[0][1])
        assertEquals("Status", updated.cells[0][1])

        // Out-of-bounds is a no-op
        assertEquals(updated, updated.withCellText(5, 0, "Ignored"))
        assertEquals(updated, updated.appendCellText(-1, 0, "Ignored"))

        // Append to blank sets trimmed text; append to non-blank joins with single space
        val firstAppend = updated.appendCellText(1, 0, "  Hello  ")
        assertEquals("Hello", firstAppend.cells[1][0])

        val secondAppend = firstAppend.appendCellText(1, 0, "  World ")
        assertEquals("Hello World", secondAppend.cells[1][0])

        // Blank append is a no-op
        assertEquals(secondAppend, secondAppend.appendCellText(1, 0, "   "))
    }

    @Test
    fun addRemoveRowsAndCols_respectMinAndMaxBounds() {
        var table = CanvasTableData.create(1, 1, mapOf((0 to 0) to "A"))

        // Cannot go below 1x1
        assertEquals(table, table.removeRow())
        assertEquals(table, table.removeCol())

        // Grow to max 12x10
        repeat(20) { table = table.addRow() }
        repeat(20) { table = table.addCol() }
        assertEquals(12, table.rows)
        assertEquals(10, table.cols)
        assertEquals(12, table.cells.size)
        assertEquals(10, table.cells.last().size)
        assertEquals("A", table.cells[0][0])

        // Shrink back down by 1 each
        val shrunk = table.removeRow().removeCol()
        assertEquals(11, shrunk.rows)
        assertEquals(9, shrunk.cols)
        assertEquals(11, shrunk.cells.size)
        assertEquals(9, shrunk.cells.last().size)
    }

    @Test
    fun toMarkdown_formatsHeaderSeparatorAndEscapesPipesAndNewlines() {
        val table = CanvasTableData.create(
            rows = 2,
            cols = 2,
            cellTexts = mapOf(
                (0 to 0) to "Task",
                (0 to 1) to "Owner | Team",
                (1 to 0) to "Ship v2.8",
                (1 to 1) to "Alice\nBob"
            )
        )
        val expected = """
            | Task | Owner \| Team |
            | --- | --- |
            | Ship v2.8 | Alice Bob |
        """.trimIndent()
        assertEquals(expected, table.toMarkdown())
    }

    @Test
    fun hitTest_findsCenterOfEveryCellIn3x3Table_andRespectsMarginAndOutside() {
        val left = 100f
        val top = 200f
        val width = 300f
        val height = 150f
        val rows = 3
        val cols = 3
        val cellW = width / cols
        val cellH = height / rows

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cx = left + (c + 0.5f) * cellW
                val cy = top + (r + 0.5f) * cellH
                assertEquals(
                    r to c,
                    CanvasTableHitTest.findTargetCell(cx, cy, left, top, width, height, rows, cols)
                )
            }
        }

        // Slight margin tolerance (default 12f) clamps to nearest edge cell
        assertEquals(
            0 to 0,
            CanvasTableHitTest.findTargetCell(left - 10f, top - 10f, left, top, width, height, rows, cols)
        )
        assertEquals(
            2 to 2,
            CanvasTableHitTest.findTargetCell(left + width + 10f, top + height + 10f, left, top, width, height, rows, cols)
        )

        // Outside margin returns null
        assertNull(
            CanvasTableHitTest.findTargetCell(left - 13f, top + 20f, left, top, width, height, rows, cols)
        )
        assertNull(
            CanvasTableHitTest.findTargetCell(left + width + 25f, top + 20f, left, top, width, height, rows, cols)
        )
        assertNull(
            CanvasTableHitTest.findTargetCell(left + 20f, top + height + 15f, left, top, width, height, rows, cols)
        )
    }

    @Test
    fun bucketStrokesIntoTableCells_separatesMultiCellWordsIntoOwnCells() {
        fun strokeAt(cx: Float, cy: Float): InkStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(cx - 10f, cy - 5f, 1000L),
                InkPoint(cx, cy + 5f, 1010L),
                InkPoint(cx + 10f, cy - 5f, 1020L)
            )
        )

        // 2x3 table at (100, 200), 300x120 -> col widths 100px each, row heights 60px each
        val indexedStrokes = listOf(
            0 to strokeAt(140f, 230f), // "He" stroke 1 -> r1c1 (0, 0)
            1 to strokeAt(160f, 230f), // "He" stroke 2 -> r1c1 (0, 0)
            2 to strokeAt(250f, 230f), // "she" -> r1c2 (0, 1)
            3 to strokeAt(350f, 230f), // "it" -> r1c3 (0, 2)
            4 to strokeAt(20f, 50f)    // outside table -> ignored
        )

        val buckets = CanvasTableHitTest.bucketStrokesIntoTableCells(
            indexedStrokes = indexedStrokes,
            tableLeftPx = 100f,
            tableTopPx = 200f,
            tableWidthPx = 300f,
            tableHeightPx = 120f,
            rows = 2,
            cols = 3
        )

        assertEquals(3, buckets.size)
        assertEquals(listOf(0, 1), buckets[0 to 0])
        assertEquals(listOf(2), buckets[0 to 1])
        assertEquals(listOf(3), buckets[0 to 2])
    }

    @Test
    fun pageTransferHelper_movesItemsAcrossPagesAndClampsInsidePageHeight() {
        val stride = 1000f

        // Item on Page 7 (index 6) at y = 6250 (local offset 250) -> Page 1 (index 0)
        val page7ToPage1 = PageTransferHelper.computeTargetPageY(
            currentY = 6250f,
            targetPageIndex = 0,
            pageStridePx = stride
        )
        assertEquals(250f, page7ToPage1, 0.01f)

        // Item on Page 7 (index 6) at y = 6250 -> Page 2 (index 1)
        val page7ToPage2 = PageTransferHelper.computeTargetPageY(
            currentY = 6250f,
            targetPageIndex = 1,
            pageStridePx = stride
        )
        assertEquals(1250f, page7ToPage2, 0.01f)

        // Local offset too close to top (10f < topMargin 56f) gets clamped to topMarginPx
        val clampedTop = PageTransferHelper.computeTargetPageY(
            currentY = 6010f,
            targetPageIndex = 0,
            pageStridePx = stride,
            topMarginPx = 56f,
            itemHeightPx = 120f
        )
        assertEquals(56f, clampedTop, 0.01f)

        // Local offset too close to bottom (950f > 1000 - 120 - 88 = 792f) gets clamped to 792f
        val clampedBottom = PageTransferHelper.computeTargetPageY(
            currentY = 6950f,
            targetPageIndex = 2,
            pageStridePx = stride,
            topMarginPx = 56f,
            itemHeightPx = 120f
        )
        assertEquals(2792f, clampedBottom, 0.01f)

        // Non-positive stride safely returns currentY.coerceAtLeast(0f)
        assertEquals(420f, PageTransferHelper.computeTargetPageY(420f, 3, 0f), 0.01f)
        assertEquals(0f, PageTransferHelper.computeTargetPageY(-50f, 3, -100f), 0.01f)

        // computePageIndex checks
        assertEquals(0, PageTransferHelper.computePageIndex(250f, stride, 8))
        assertEquals(6, PageTransferHelper.computePageIndex(6250f, stride, 8))
        assertEquals(7, PageTransferHelper.computePageIndex(9999f, stride, 8))
        assertEquals(0, PageTransferHelper.computePageIndex(-20f, stride, 8))
        assertEquals(0, PageTransferHelper.computePageIndex(500f, 0f, 8))
    }

    @Test
    fun resolveBoundsPx_clampsNegativePositionsUndersizedOversizedAndNonPositiveDensity() {
        val density = 3f

        // Negative posX / posY clamps to 0f
        val negativePos = CanvasTableGeometry.resolveBoundsPx(
            posX = -125.5f,
            posY = -42f,
            widthDp = 320f,
            heightDp = 240f,
            density = density
        )
        assertEquals(0f, negativePos.left, 0.01f)
        assertEquals(0f, negativePos.top, 0.01f)
        assertEquals(320f * density, negativePos.width, 0.01f)
        assertEquals(240f * density, negativePos.height, 0.01f)
        assertEquals(320f * density, negativePos.right, 0.01f)
        assertEquals(240f * density, negativePos.bottom, 0.01f)

        // Undersized widthDp = 50f, heightDp = 30f clamps to 180f * density and 96f * density
        val undersized = CanvasTableGeometry.resolveBoundsPx(
            posX = 40f,
            posY = 80f,
            widthDp = 50f,
            heightDp = 30f,
            density = density
        )
        assertEquals(40f, undersized.left, 0.01f)
        assertEquals(80f, undersized.top, 0.01f)
        assertEquals(180f * density, undersized.width, 0.01f)
        assertEquals(96f * density, undersized.height, 0.01f)

        // Oversized widthDp = 5000f, heightDp = 3000f clamps to 1200f * density
        val oversized = CanvasTableGeometry.resolveBoundsPx(
            posX = 10f,
            posY = 20f,
            widthDp = 5000f,
            heightDp = 3000f,
            density = density
        )
        assertEquals(1200f * density, oversized.width, 0.01f)
        assertEquals(1200f * density, oversized.height, 0.01f)

        // density <= 0f safely clamps to 0.5f
        val zeroDensity = CanvasTableGeometry.resolveBoundsPx(
            posX = 12f,
            posY = 16f,
            widthDp = 200f,
            heightDp = 120f,
            density = 0f
        )
        assertEquals(200f * 0.5f, zeroDensity.width, 0.01f)
        assertEquals(120f * 0.5f, zeroDensity.height, 0.01f)

        val negativeDensity = CanvasTableGeometry.resolveBoundsPx(
            posX = 12f,
            posY = 16f,
            widthDp = 50f,
            heightDp = 30f,
            density = -4f
        )
        assertEquals(180f * 0.5f, negativeDensity.width, 0.01f)
        assertEquals(96f * 0.5f, negativeDensity.height, 0.01f)

        // Non-finite inputs safely fall back without producing NaN/Infinity
        val nonFinite = CanvasTableGeometry.resolveBoundsPx(
            posX = Float.NaN,
            posY = Float.NEGATIVE_INFINITY,
            widthDp = Float.POSITIVE_INFINITY,
            heightDp = Float.NaN,
            density = Float.NaN
        )
        assertEquals(0f, nonFinite.left, 0.01f)
        assertEquals(0f, nonFinite.top, 0.01f)
        assertEquals(180f, nonFinite.width, 0.01f)
        assertEquals(96f, nonFinite.height, 0.01f)
    }

    @Test
    fun computeTargetPageY_3xTabletDeskGapProtection_clampsBottomTableFromPage7ToPage1() {
        val density = 3f
        val pageStridePx = 884f * density      // 2652f (860dp page + 24dp desk gap)
        val pageHeightPx = 860f * density      // 2580f
        val bottomMarginPx = 40f * density     // 120f (24dp desk gap + 16dp bottom padding)
        val tableHeightPx = 400f
        val currentY = 6f * pageStridePx + 2400f // Very bottom of Page 7 (index 6)

        val newY = PageTransferHelper.computeTargetPageY(
            currentY = currentY,
            targetPageIndex = 0,
            pageStridePx = pageStridePx,
            itemHeightPx = tableHeightPx,
            bottomMarginPx = bottomMarginPx
        )

        assertTrue(
            "Expected newY ($newY) + tableHeightPx ($tableHeightPx) <= ${pageStridePx - bottomMarginPx}",
            newY + tableHeightPx <= pageStridePx - bottomMarginPx + 0.001f
        )
        assertTrue(
            "Table bottom (${newY + tableHeightPx}) must never protrude into the 24dp desk gap above pageHeightPx ($pageHeightPx)",
            newY + tableHeightPx <= pageHeightPx
        )
        assertEquals(pageStridePx - tableHeightPx - bottomMarginPx, newY, 0.01f)
    }
}
