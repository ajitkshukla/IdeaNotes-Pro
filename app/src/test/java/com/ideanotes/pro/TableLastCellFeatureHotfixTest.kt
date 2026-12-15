package com.ideanotes.pro

import com.ideanotes.pro.ui.isPointInTableExteriorResizeHandle
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TableLastCellFeatureHotfixTest {

    private fun resolveAppUiFile(fileName: String): File {
        val relativePath = "java/com/ideanotes/pro/ui/$fileName"
        val candidates = listOf(
            File("src/main/$relativePath"),
            File("app/src/main/$relativePath"),
            File("../app/src/main/$relativePath")
        )
        candidates.firstOrNull { it.isFile }?.let { return it }

        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            val fromModule = File(dir, "src/main/$relativePath")
            if (fromModule.isFile) return fromModule
            val fromRoot = File(dir, "app/src/main/$relativePath")
            if (fromRoot.isFile) return fromRoot
            dir = dir.parentFile
        }

        throw AssertionError(
            "Could not locate app/src/main/$relativePath from working dir ${System.getProperty("user.dir")}"
        )
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(Regex("\\s+"), " ")

    @Test
    fun draggableResizableTableCard_cellBasicTextFieldUsesFillMaxSize() {
        val source = resolveAppUiFile("AttachmentComponents.kt").readText()
        val tableCardStart = source.indexOf("fun DraggableResizableTableCard(")
        assertTrue("Expected DraggableResizableTableCard in AttachmentComponents.kt", tableCardStart >= 0)

        val tableCardBody = source.substring(tableCardStart)
        val normalizedBody = normalizeWhitespace(tableCardBody)

        val cellTextFieldRegex = Regex(
            """BasicTextField\(\s*value\s*=\s*cellValue,[\s\S]{0,600}?modifier\s*=\s*Modifier\.fillMaxSize\(\)\s*\)"""
        )
        assertTrue(
            "DraggableResizableTableCard cell BasicTextField must use Modifier.fillMaxSize()",
            cellTextFieldRegex.containsMatchIn(normalizedBody)
        )
    }

    @Test
    fun draggableResizableTableCard_placesResizeHandleOutsideTableBodyWithZeroOverlap() {
        val source = resolveAppUiFile("AttachmentComponents.kt").readText()
        val tableCardStart = source.indexOf("fun DraggableResizableTableCard(")
        assertTrue("Expected DraggableResizableTableCard in AttachmentComponents.kt", tableCardStart >= 0)

        val tableCardBody = source.substring(tableCardStart)
        val cellFieldIdx = tableCardBody.indexOf("BasicTextField(")
        val offsetIdx = tableCardBody.indexOf(".offset(x = currentWidthDp.dp, y = currentHeightDp.dp)")
        val resizeDescIdx = tableCardBody.indexOf("contentDescription = \"Resize table\"")

        assertTrue("Expected cell BasicTextField inside table body", cellFieldIdx >= 0)
        assertTrue(
            "Expected exterior resize handle offset .offset(x = currentWidthDp.dp, y = currentHeightDp.dp)",
            offsetIdx > cellFieldIdx
        )
        assertTrue(
            "Expected \"Resize table\" icon inside the exterior resize handle block",
            resizeDescIdx > offsetIdx
        )

        // Verify the table body Column/Box closes before the exterior resize handle's if (isSelected) block
        val betweenCellAndHandle = tableCardBody.substring(cellFieldIdx, offsetIdx)
        assertTrue(
            "Resize handle must sit in an outer if (isSelected) block outside the table body Box",
            betweenCellAndHandle.contains("if (isSelected)")
        )
    }

    @Test
    fun unifiedNoteCanvas_isOverTableControlHandleDelegatesToExteriorResizeHelperWithoutInteriorSubtract() {
        val source = resolveAppUiFile("UnifiedNoteCanvas.kt").readText()
        val fnStart = source.indexOf("fun isOverTableControlHandle(")
        val fnEnd = source.indexOf("fun isOverTableCard(", fnStart)
        assertTrue("Expected isOverTableControlHandle before isOverTableCard", fnStart >= 0 && fnEnd > fnStart)

        val fnBody = source.substring(fnStart, fnEnd)
        val normalizedBody = normalizeWhitespace(fnBody)

        assertTrue(
            "isOverTableControlHandle must delegate inResize to isPointInTableExteriorResizeHandle(...)",
            normalizedBody.contains("val inResize = isPointInTableExteriorResizeHandle(")
        )
        assertFalse(
            "isOverTableControlHandle must no longer subtract resizeZonePx from bounds.right",
            fnBody.contains("bounds.right - resizeZonePx")
        )
        assertFalse(
            "isOverTableControlHandle must no longer subtract resizeZonePx from bounds.bottom",
            fnBody.contains("bounds.bottom - resizeZonePx")
        )
    }

    @Test
    fun isPointInTableExteriorResizeHandle_neverOverlapsLastCellInteriorAndHitsExteriorCorner() {
        val right = 600f
        val bottom = 400f
        val handleSize = 32f

        // Points strictly inside the bottom-right cell must NEVER be captured by the resize handle
        assertFalse(isPointInTableExteriorResizeHandle(right - 1f, bottom - 1f, right, bottom, handleSize))
        assertFalse(isPointInTableExteriorResizeHandle(right - 16f, bottom - 16f, right, bottom, handleSize))
        assertFalse(isPointInTableExteriorResizeHandle(right - 1f, bottom + 8f, right, bottom, handleSize))
        assertFalse(isPointInTableExteriorResizeHandle(right + 8f, bottom - 1f, right, bottom, handleSize))

        // Exterior bottom-right handle zone [right..right+handleSize, bottom..bottom+handleSize]
        assertTrue(isPointInTableExteriorResizeHandle(right, bottom, right, bottom, handleSize))
        assertTrue(isPointInTableExteriorResizeHandle(right + 16f, bottom + 16f, right, bottom, handleSize))
        assertTrue(isPointInTableExteriorResizeHandle(right + handleSize, bottom + handleSize, right, bottom, handleSize))

        // Outside handle bounds or invalid arguments
        assertFalse(isPointInTableExteriorResizeHandle(right + handleSize + 1f, bottom + 16f, right, bottom, handleSize))
        assertFalse(isPointInTableExteriorResizeHandle(Float.NaN, bottom + 16f, right, bottom, handleSize))
        assertFalse(isPointInTableExteriorResizeHandle(right + 8f, bottom + 8f, right, bottom, 0f))
    }

    @Test
    fun unifiedNoteCanvas_shouldInterceptMotionAllowsStylusAndEraserWritingInsideTableWhenNotMoveMode() {
        val source = resolveAppUiFile("UnifiedNoteCanvas.kt").readText()
        val fnStart = source.indexOf("fun shouldInterceptMotion(")
        val fnEnd = source.indexOf("fun handleMotionEvent(", fnStart)
        assertTrue("Expected shouldInterceptMotion before handleMotionEvent", fnStart >= 0 && fnEnd > fnStart)

        val fnBody = source.substring(fnStart, fnEnd)
        val tableBranchStart = fnBody.indexOf("if (isOverTableCard(docX, docY))")
        assertTrue("Expected isOverTableCard(docX, docY) branch in shouldInterceptMotion", tableBranchStart >= 0)

        val tableBranch = normalizeWhitespace(
            fnBody.substring(tableBranchStart, minOf(fnBody.length, tableBranchStart + 500))
        )
        val stylusEraserRegex = Regex(
            """if\s*\(toolType\s*==\s*MotionEvent\.TOOL_TYPE_STYLUS\s*\|\|\s*toolType\s*==\s*MotionEvent\.TOOL_TYPE_ERASER\)\s*\{\s*return\s+latestToolMode\s*!=\s*InkToolMode\.MOVE\s*\}"""
        )
        assertTrue(
            "shouldInterceptMotion must allow stylus/eraser strokes inside table cards when latestToolMode != InkToolMode.MOVE",
            stylusEraserRegex.containsMatchIn(tableBranch)
        )
    }

    @Test
    fun unifiedNoteCanvas_shouldInterceptMotionLetsFingerTouchesPassThroughToTableCellsOutsideLasso() {
        val source = resolveAppUiFile("UnifiedNoteCanvas.kt").readText()
        val fnStart = source.indexOf("fun shouldInterceptMotion(")
        val fnEnd = source.indexOf("fun handleMotionEvent(", fnStart)
        assertTrue("Expected shouldInterceptMotion before handleMotionEvent", fnStart >= 0 && fnEnd > fnStart)

        val fnBody = source.substring(fnStart, fnEnd)
        val tableBranchStart = fnBody.indexOf("if (isOverTableCard(docX, docY))")
        assertTrue("Expected isOverTableCard(docX, docY) branch in shouldInterceptMotion", tableBranchStart >= 0)

        val tableBranch = normalizeWhitespace(
            fnBody.substring(tableBranchStart, minOf(fnBody.length, tableBranchStart + 500))
        )
        val fingerRegex = Regex(
            """if\s*\(toolType\s*==\s*MotionEvent\.TOOL_TYPE_FINGER\)\s*\{\s*return\s+latestToolMode\s*==\s*InkToolMode\.LASSO\s*\}"""
        )
        assertTrue(
            "shouldInterceptMotion must pass finger taps through to table cells unless tool mode is LASSO",
            fingerRegex.containsMatchIn(tableBranch)
        )
    }
}
