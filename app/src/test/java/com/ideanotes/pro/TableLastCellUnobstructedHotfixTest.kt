package com.ideanotes.pro

import com.ideanotes.pro.ui.isPointInTableExteriorResizeHandle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 regression tests for Hotfix v3.0.1 verifying that
 * [isPointInTableExteriorResizeHandle] keeps the bottom-right table cell
 * completely unobstructed while matching hits strictly in the exterior handle.
 */
class TableLastCellUnobstructedHotfixTest {

    private val tableRightPx = 600f
    private val tableBottomPx = 400f
    private val handleSizePx = 32f

    @Test
    fun pointsInsideBottomRightCell_returnFalse() {
        val interiorPoints = listOf(
            (tableRightPx - 1f) to (tableBottomPx - 1f),
            (tableRightPx - 16f) to (tableBottomPx - 16f),
            (tableRightPx - 31f) to (tableBottomPx - 31f)
        )

        for ((x, y) in interiorPoints) {
            assertFalse(
                "Interior bottom-right cell point ($x, $y) must not hit exterior resize handle",
                isPointInTableExteriorResizeHandle(x, y, tableRightPx, tableBottomPx, handleSizePx)
            )
        }
    }

    @Test
    fun pointsOnRightOrBottomInteriorEdge_returnFalse() {
        assertFalse(
            isPointInTableExteriorResizeHandle(
                docX = tableRightPx,
                docY = tableBottomPx - 1f,
                tableRightPx = tableRightPx,
                tableBottomPx = tableBottomPx,
                handleSizePx = handleSizePx
            )
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(
                docX = tableRightPx - 1f,
                docY = tableBottomPx,
                tableRightPx = tableRightPx,
                tableBottomPx = tableBottomPx,
                handleSizePx = handleSizePx
            )
        )
    }

    @Test
    fun pointsInsideExteriorResizeHandle_returnTrue() {
        val handlePoints = listOf(
            (tableRightPx + 1f) to (tableBottomPx + 1f),
            (tableRightPx + 16f) to (tableBottomPx + 16f),
            (tableRightPx + handleSizePx) to (tableBottomPx + handleSizePx)
        )

        for ((x, y) in handlePoints) {
            assertTrue(
                "Exterior resize handle point ($x, $y) must return true",
                isPointInTableExteriorResizeHandle(x, y, tableRightPx, tableBottomPx, handleSizePx)
            )
        }
    }

    @Test
    fun pointsBeyondHandleSizeOrInvalidInputs_returnFalse() {
        // Beyond handleSizePx bounds
        assertFalse(
            isPointInTableExteriorResizeHandle(
                docX = tableRightPx + handleSizePx + 0.1f,
                docY = tableBottomPx + 16f,
                tableRightPx = tableRightPx,
                tableBottomPx = tableBottomPx,
                handleSizePx = handleSizePx
            )
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(
                docX = tableRightPx + 16f,
                docY = tableBottomPx + handleSizePx + 0.1f,
                tableRightPx = tableRightPx,
                tableBottomPx = tableBottomPx,
                handleSizePx = handleSizePx
            )
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(
                docX = tableRightPx + handleSizePx + 10f,
                docY = tableBottomPx + handleSizePx + 10f,
                tableRightPx = tableRightPx,
                tableBottomPx = tableBottomPx,
                handleSizePx = handleSizePx
            )
        )

        // Non-positive handleSizePx
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, tableRightPx, tableBottomPx, 0f)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, tableRightPx, tableBottomPx, -16f)
        )

        // Non-finite inputs
        assertFalse(
            isPointInTableExteriorResizeHandle(Float.NaN, tableBottomPx + 1f, tableRightPx, tableBottomPx, handleSizePx)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, Float.POSITIVE_INFINITY, tableRightPx, tableBottomPx, handleSizePx)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, tableRightPx, tableBottomPx, Float.NaN)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, tableRightPx, tableBottomPx, Float.POSITIVE_INFINITY)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, Float.NaN, tableBottomPx, handleSizePx)
        )
        assertFalse(
            isPointInTableExteriorResizeHandle(tableRightPx + 1f, tableBottomPx + 1f, tableRightPx, Float.NaN, handleSizePx)
        )
    }
}
