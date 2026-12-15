package com.ideanotes.pro

import com.ideanotes.pro.pdf.PdfNoteEngine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Story08PdfEngineFeatureTest {

    private fun resolvePdfNoteEngineSource(): File {
        val relativePath = "java/com/ideanotes/pro/pdf/PdfNoteEngine.kt"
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

    @Test
    fun pdfImportConstants_matchHighDpiTargetWidthAndMaxHeightCap() {
        assertEquals(1860, PdfNoteEngine.IMPORT_TARGET_WIDTH_PX)
        assertEquals(4096, PdfNoteEngine.IMPORT_MAX_HEIGHT_PX)
    }

    @Test
    fun computeImportBitmapSize_scalesPortraitLandscapeClampsTallAndHandlesInvalidDims() {
        // Portrait A4 (595 x 842 pt -> 1860 x 2632 px)
        assertEquals(1860 to 2632, PdfNoteEngine.computeImportBitmapSize(595, 842))

        // Landscape A4 (842 x 595 pt -> 1860 x 1314 px)
        assertEquals(1860 to 1314, PdfNoteEngine.computeImportBitmapSize(842, 595))

        // Extreme tall aspect ratio must clamp height to IMPORT_MAX_HEIGHT_PX (4096)
        assertEquals(
            1860 to PdfNoteEngine.IMPORT_MAX_HEIGHT_PX,
            PdfNoteEngine.computeImportBitmapSize(200, 2_000)
        )

        // Zero / negative page dimensions safely coerced without division by zero
        val (zeroW, zeroH) = PdfNoteEngine.computeImportBitmapSize(0, 0)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, zeroW)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, zeroH)

        val (negW, negH) = PdfNoteEngine.computeImportBitmapSize(-100, 500)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, negW)
        assertEquals(PdfNoteEngine.IMPORT_MAX_HEIGHT_PX, negH)

        val (posW, negPageH) = PdfNoteEngine.computeImportBitmapSize(595, -50)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, posW)
        assertTrue("Height must remain positive for negative input height", negPageH >= 1)

        // Zero target/max caps coerce safely to 1x1
        assertEquals(1 to 1, PdfNoteEngine.computeImportBitmapSize(595, 842, targetWidthPx = 0, maxHeightPx = 0))
    }

    @Test
    fun computeInkFitTransform_fitsAspectPreservingRespectsMaxScaleAndHandlesDegenerateBounds() {
        // 400x200 ink box into 500x500 target rect -> scale = 1.25f (width-constrained)
        val (scale, offsetX, offsetY) = PdfNoteEngine.computeInkFitTransform(
            minX = 100f,
            minY = 50f,
            maxX = 500f,
            maxY = 250f,
            targetLeft = 48f,
            targetTop = 80f,
            targetWidth = 500f,
            targetHeight = 500f,
            maxScale = 1.5f
        )
        assertEquals(1.25f, scale, 1e-4f)
        assertEquals(48f, 100f * scale + offsetX, 1e-3f)
        assertEquals(548f, 500f * scale + offsetX, 1e-3f)
        assertEquals(80f, 50f * scale + offsetY, 1e-3f)
        assertEquals(330f, 250f * scale + offsetY, 1e-3f)

        // Small ink box into huge target rect must cap at maxScale
        val (cappedScale, _, _) = PdfNoteEngine.computeInkFitTransform(
            minX = 10f,
            minY = 10f,
            maxX = 30f,
            maxY = 20f,
            targetLeft = 40f,
            targetTop = 40f,
            targetWidth = 500f,
            targetHeight = 500f,
            maxScale = 1.5f
        )
        assertEquals(1.5f, cappedScale, 1e-4f)

        val (customCappedScale, _, _) = PdfNoteEngine.computeInkFitTransform(
            minX = 10f,
            minY = 10f,
            maxX = 30f,
            maxY = 20f,
            targetLeft = 40f,
            targetTop = 40f,
            targetWidth = 500f,
            targetHeight = 500f,
            maxScale = 0.75f
        )
        assertEquals(0.75f, customCappedScale, 1e-4f)

        // Degenerate zero-width and zero-height bounds (single point) stay finite without div-by-zero
        val (degScale, degOffX, degOffY) = PdfNoteEngine.computeInkFitTransform(
            minX = 200f,
            minY = 300f,
            maxX = 200f,
            maxY = 300f,
            targetLeft = 40f,
            targetTop = 60f,
            targetWidth = 500f,
            targetHeight = 500f,
            maxScale = 1.5f
        )
        assertTrue(degScale.isFinite() && degOffX.isFinite() && degOffY.isFinite())
        assertEquals(1.5f, degScale, 1e-4f)
        assertEquals(40f, 200f * degScale + degOffX, 1e-3f)
        assertEquals(60f, 300f * degScale + degOffY, 1e-3f)
    }

    @Test
    fun pdfExportSourceContract_exportsTableAttachmentsWithHeaderShadingAndMultiPagePagination() {
        val source = resolvePdfNoteEngineSource().readText()

        assertTrue(
            "PdfNoteEngine must filter AttachmentType.TABLE attachments for export",
            source.contains("AttachmentType.TABLE.name")
        )
        assertTrue(
            "PdfNoteEngine must decode table attachments via CanvasTableData.decode(...)",
            source.contains("CanvasTableData.decode(tableAttachment.uriOrUrl)")
        )
        assertTrue(
            "PdfNoteEngine must shade header rows with tableHeaderBgPaint and zebra rows",
            source.contains("rowIndex == 0 -> tableHeaderBgPaint") &&
                source.contains("tableZebraBgPaint")
        )
        val multiPageHeaderRepeatRegex = Regex(
            """canvas\s*=\s*startNewPage\(\)[\s\S]{0,160}?if\s*\(rowIndex\s*>\s*0\)\s*\{[\s\S]{0,200}?drawTableRow\([\s\S]{0,120}?rowIndex\s*=\s*0"""
        )
        assertTrue(
            "Multi-page table export must repeat the header row (rowIndex = 0) on new pages",
            multiPageHeaderRepeatRegex.containsMatchIn(source)
        )
    }

    @Test
    fun pdfImportSourceContract_supportsProgressCancellationAndPartialFileCleanup() {
        val source = resolvePdfNoteEngineSource().readText()
        val importStart = source.indexOf("fun importPdfPagesAsImages(")
        assertTrue("importPdfPagesAsImages must be declared", importStart >= 0)
        val importBody = source.substring(importStart, minOf(source.length, importStart + 3_200))

        assertTrue(
            "importPdfPagesAsImages must accept onProgress callback",
            importBody.contains("onProgress: ((renderedPages: Int, totalPages: Int) -> Unit)? = null")
        )
        assertTrue(
            "importPdfPagesAsImages must accept isCancelled callback",
            importBody.contains("isCancelled: () -> Boolean = { false }")
        )
        assertTrue(
            "importPdfPagesAsImages must invoke onProgress after each rendered page",
            importBody.contains("onProgress?.invoke(pageIndex + 1, pagesToRender)")
        )
        val cancelCleanupRegex = Regex(
            """if\s*\(isCancelled\(\)[\s\S]{0,120}?throw\s+CancellationException\([\s\S]{0,2200}?catch\s*\(t:\s*Throwable\)[\s\S]{0,120}?savedFiles\.forEach\s*\{[\s\S]{0,80}?\.delete\(\)[\s\S]{0,60}?throw\s+t"""
        )
        assertTrue(
            "importPdfPagesAsImages must throw CancellationException when cancelled and delete partial savedFiles in catch (t: Throwable)",
            cancelCleanupRegex.containsMatchIn(importBody)
        )
    }

    @Test
    fun pdfEngineSourceContract_delegatesSizingAndFittingToPureHelpersAndRecyclesBitmaps() {
        val source = resolvePdfNoteEngineSource().readText()

        assertTrue(
            "exportNoteToPdf must delegate ink scaling to computeInkFitTransform",
            source.contains("computeInkFitTransform(")
        )
        assertTrue(
            "importPdfPagesAsImages must delegate target bitmap sizing to computeImportBitmapSize",
            source.contains("computeImportBitmapSize(page.width, page.height)")
        )
        assertTrue(
            "PdfNoteEngine must recycle bitmaps in finally blocks",
            source.contains("if (!bitmap.isRecycled)") && source.contains("bitmap.recycle()")
        )
    }
}
