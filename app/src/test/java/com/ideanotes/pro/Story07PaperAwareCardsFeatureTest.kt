package com.ideanotes.pro

import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.ui.canvasCardSelectionBorderColor
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Story07PaperAwareCardsFeatureTest {

    private fun resolveAttachmentComponents(): File {
        val relativePath = "java/com/ideanotes/pro/ui/AttachmentComponents.kt"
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

    private fun extractFunctionSignature(source: String, functionName: String): String {
        val start = source.indexOf("fun $functionName(")
        assertTrue("Expected declaration 'fun $functionName(' in AttachmentComponents.kt", start >= 0)
        val openParen = source.indexOf('(', start)
        var depth = 0
        for (i in openParen until source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(start, i + 1)
                    }
                }
            }
        }
        throw AssertionError("Unclosed parameter list for fun $functionName")
    }

    @Test
    fun allThreeDraggableCanvasCards_declareIsDarkPaperBooleanParameter() {
        val source = resolveAttachmentComponents().readText()

        val cardFunctions = listOf(
            "DraggableResizableTableCard",
            "DraggableResizableImageCard",
            "DraggableResizableTextBoxCard"
        )
        for (fn in cardFunctions) {
            val signature = extractFunctionSignature(source, fn)
            assertTrue(
                "$fn must accept isDarkPaper: Boolean parameter",
                signature.contains("isDarkPaper: Boolean")
            )
        }
    }

    @Test
    fun draggableResizableTableCard_usesPaperAwareDarkSurfaceHeaderAndTextColors() {
        val source = resolveAttachmentComponents().readText()
        val tableCardStart = source.indexOf("fun DraggableResizableTableCard(")
        assertTrue("DraggableResizableTableCard must exist", tableCardStart >= 0)

        val tableCardSection = source.substring(tableCardStart)

        val surfaceRegex = Regex(
            """val tableBackground\s*=\s*when\s*\{[\s\S]{0,160}?isEInkMode\s*->[\s\S]{0,120}?isDarkPaper\s*->\s*Color\(0xFF1E222D\)"""
        )
        val headerRegex = Regex(
            """val headerBackground\s*=\s*when\s*\{[\s\S]{0,160}?isEInkMode\s*->[\s\S]{0,120}?isDarkPaper\s*->\s*Color\(0xFF282E3D\)"""
        )
        val textRegex = Regex(
            """val cellTextColor\s*=\s*when\s*\{[\s\S]{0,160}?isEInkMode\s*->[\s\S]{0,120}?isDarkPaper\s*->\s*Color\(0xFFF1F3F5\)"""
        )

        assertTrue(
            "DraggableResizableTableCard must use Color(0xFF1E222D) for tableBackground when isDarkPaper && !isEInkMode",
            surfaceRegex.containsMatchIn(tableCardSection)
        )
        assertTrue(
            "DraggableResizableTableCard must use Color(0xFF282E3D) for headerBackground when isDarkPaper && !isEInkMode",
            headerRegex.containsMatchIn(tableCardSection)
        )
        assertTrue(
            "DraggableResizableTableCard must use Color(0xFFF1F3F5) for cellTextColor when isDarkPaper && !isEInkMode",
            textRegex.containsMatchIn(tableCardSection)
        )
    }

    @Test
    fun canvasCardSelectionBorderColor_isDefinedAndUsedAcrossAllThreeCanvasCards() {
        val source = resolveAttachmentComponents().readText()

        assertTrue(
            "AttachmentComponents.kt must define canvasCardSelectionBorderColor helper",
            source.contains("internal fun canvasCardSelectionBorderColor(")
        )

        val imageStart = source.indexOf("fun DraggableResizableImageCard(")
        val textBoxStart = source.indexOf("fun DraggableResizableTextBoxCard(")
        val tableStart = source.indexOf("fun DraggableResizableTableCard(")
        assertTrue(imageStart >= 0 && textBoxStart > imageStart && tableStart > textBoxStart)

        val imageCardBody = source.substring(imageStart, textBoxStart)
        val textBoxCardBody = source.substring(textBoxStart, tableStart)
        val tableCardBody = source.substring(tableStart)

        assertTrue(
            "DraggableResizableImageCard must use canvasCardSelectionBorderColor",
            imageCardBody.contains("canvasCardSelectionBorderColor(")
        )
        assertTrue(
            "DraggableResizableTextBoxCard must use canvasCardSelectionBorderColor",
            textBoxCardBody.contains("canvasCardSelectionBorderColor(")
        )
        assertTrue(
            "DraggableResizableTableCard must use canvasCardSelectionBorderColor",
            tableCardBody.contains("canvasCardSelectionBorderColor(")
        )
    }

    @Test
    fun canvasCardSelectionBorderColor_resolvesExpectedColorsForSelectionDarkPaperAndEInk() {
        val primary = Color(0xFF3366FF)
        val outline = Color(0xFF888888)

        assertEquals(
            primary,
            canvasCardSelectionBorderColor(
                isSelected = true,
                isDarkPaper = false,
                isEInkMode = false,
                primaryColor = primary,
                outlineColor = outline
            )
        )
        assertEquals(
            outline,
            canvasCardSelectionBorderColor(
                isSelected = true,
                isDarkPaper = true,
                isEInkMode = true,
                primaryColor = primary,
                outlineColor = outline
            )
        )
        assertEquals(
            Color(0xFF3E4556),
            canvasCardSelectionBorderColor(
                isSelected = false,
                isDarkPaper = true,
                isEInkMode = false,
                primaryColor = primary,
                outlineColor = outline
            )
        )
        assertEquals(
            outline.copy(alpha = 0.55f),
            canvasCardSelectionBorderColor(
                isSelected = false,
                isDarkPaper = false,
                isEInkMode = false,
                primaryColor = primary,
                outlineColor = outline
            )
        )
        assertEquals(
            outline,
            canvasCardSelectionBorderColor(
                isSelected = false,
                isDarkPaper = true,
                isEInkMode = true,
                primaryColor = primary,
                outlineColor = outline
            )
        )
    }

    @Test
    fun draggableResizableImageCard_buildsCoilImageRequestWithMaxDecodeSizeAndEInkCrossfade() {
        val source = resolveAttachmentComponents().readText()
        val imageStart = source.indexOf("fun DraggableResizableImageCard(")
        val textBoxStart = source.indexOf("fun DraggableResizableTextBoxCard(")
        assertTrue(imageStart >= 0 && textBoxStart > imageStart)

        val imageCardBody = source.substring(imageStart, textBoxStart)

        val coilRequestRegex = Regex(
            """ImageRequest\.Builder\(context\)[\s\S]{0,220}?\.size\(ImageTransformHelper\.MAX_DECODE_DIMENSION_PX\)[\s\S]{0,120}?\.crossfade\(!isEInkMode\)"""
        )
        assertTrue(
            "DraggableResizableImageCard must configure ImageRequest.Builder with MAX_DECODE_DIMENSION_PX and crossfade(!isEInkMode)",
            coilRequestRegex.containsMatchIn(imageCardBody)
        )
    }

    @Test
    fun imageTransformHelper_exposesBoundedMaxDecodeDimensionConstant() {
        val maxDim = ImageTransformHelper.MAX_DECODE_DIMENSION_PX
        assertEquals(2048, maxDim)
    }
}
