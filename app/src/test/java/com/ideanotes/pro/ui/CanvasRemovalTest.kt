package com.ideanotes.pro.ui

import com.ideanotes.pro.data.CanvasTableData
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasRemovalTest {
    @Test
    fun emptyEdgesDoNotPromptForUnrelatedText() {
        val table = CanvasTableData.create(2, 2).withCellText(0, 0, "keep")
        assertEquals(0, TableEdge.LAST_ROW.populatedCells(table))
        assertEquals(0, TableEdge.LAST_COLUMN.populatedCells(table))
        val reduced = TableEdge.LAST_ROW.removeFrom(TableEdge.LAST_COLUMN.removeFrom(table))
        assertEquals(listOf(listOf("keep")), reduced.cells)
    }

    @Test
    fun promptsCountOnlyAffectedCellsIncludingWhitespace() {
        val table = CanvasTableData.create(3, 2)
            .withCellText(0, 1, "keep")
            .withCellText(1, 1, " ")
            .withCellText(2, 0, "remove")
        assertEquals(1, TableEdge.LAST_ROW.populatedCells(table))
        assertEquals(2, TableEdge.LAST_COLUMN.populatedCells(table))
        assertEquals("keep", TableEdge.LAST_ROW.removeFrom(table).cells[0][1])
        assertEquals("remove", TableEdge.LAST_COLUMN.removeFrom(table).cells[2][0])
    }
}
