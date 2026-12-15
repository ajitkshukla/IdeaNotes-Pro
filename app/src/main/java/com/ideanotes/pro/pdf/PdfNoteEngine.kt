package com.ideanotes.pro.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.ink.AdaptiveInkColorPolicy
import com.ideanotes.pro.ink.InkStroke
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Native Android PDF export and import engine for IdeaNotes Pro.
 * - Exports notes (title, body text, floating text boxes, tables, embedded image attachments, and vector ink strokes) to A4 PDFs.
 * - Imports external PDF pages as high-resolution PNG images so they can be annotated in-note.
 */
data class PdfImportedDocument(
    val localFile: File,
    val fileUri: String,
    val displayName: String,
    val pageCount: Int
)

object PdfNoteEngine {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val PAGE_MARGIN_PT = 40f
    private const val CONTENT_WIDTH_PT = A4_WIDTH_PT - (PAGE_MARGIN_PT * 2f)
    private const val CONTENT_BOTTOM_PT = A4_HEIGHT_PT - PAGE_MARGIN_PT

    const val IMPORT_TARGET_WIDTH_PX = 1860
    const val IMPORT_MAX_HEIGHT_PX = 4096
    private const val PDF_PAGES_DIR = "pdf_pages"
    const val PDF_DOCS_DIR = "pdf_docs"
    private const val MAX_IMAGE_BLOCK_HEIGHT_PT = 340f
    private const val MIN_INK_SECTION_HEIGHT_PT = 160f

    /**
     * Pure-JVM helper computing aspect-preserving target bitmap dimensions for PDF page import.
     */
    fun computeImportBitmapSize(
        pageWidth: Int,
        pageHeight: Int,
        targetWidthPx: Int = IMPORT_TARGET_WIDTH_PX,
        maxHeightPx: Int = IMPORT_MAX_HEIGHT_PX
    ): Pair<Int, Int> {
        val safePageWidth = pageWidth.coerceAtLeast(1)
        val safePageHeight = pageHeight.coerceAtLeast(1)
        val safeTargetWidth = targetWidthPx.coerceAtLeast(1)
        val safeMaxHeight = maxHeightPx.coerceAtLeast(1)
        val targetHeight = ((safeTargetWidth.toDouble() * safePageHeight.toDouble()) / safePageWidth.toDouble())
            .coerceIn(1.0, safeMaxHeight.toDouble())
            .roundToInt()
        return safeTargetWidth to targetHeight
    }

    /**
     * Pure-JVM helper computing `(scale, offsetX, offsetY)` to fit ink bounds `[minX..maxX, minY..maxY]`
     * into `(targetLeft, targetTop, targetWidth, targetHeight)` while preserving aspect ratio and capping `scale <= maxScale`.
     */
    fun computeInkFitTransform(
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        targetLeft: Float,
        targetTop: Float,
        targetWidth: Float,
        targetHeight: Float,
        maxScale: Float = 1.5f
    ): Triple<Float, Float, Float> {
        val safeTargetWidth = targetWidth.coerceAtLeast(1f)
        val safeTargetHeight = targetHeight.coerceAtLeast(1f)
        val safeMaxScale = maxScale.coerceAtLeast(0.01f)
        val inkWidth = max(maxX - minX, 1f)
        val inkHeight = max(maxY - minY, 1f)
        val scale = min(
            safeTargetWidth / inkWidth,
            safeTargetHeight / inkHeight
        ).coerceAtMost(safeMaxScale)
        val offsetX = targetLeft - (minX * scale)
        val offsetY = targetTop - (minY * scale)
        return Triple(scale, offsetX, offsetY)
    }

    /**
     * Exports a note with its title, wrapped body text, floating text boxes, tables, image attachments,
     * and vector ink strokes to a multi-page A4 PDF written to [destinationUri].
     */
    fun exportNoteToPdf(
        context: Context,
        destinationUri: Uri,
        title: String,
        body: String,
        strokes: List<InkStroke>,
        attachments: List<AttachmentEntity>
    ): Result<Unit> = runCatching {
        val pdfDocument = PdfDocument()
        var currentPage: PdfDocument.Page? = null
        var pageNumber = 0
        var cursorY = PAGE_MARGIN_PT

        fun startNewPage(): Canvas {
            currentPage?.let { pdfDocument.finishPage(it) }
            pageNumber += 1
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNumber).create()
            val page = pdfDocument.startPage(pageInfo)
            currentPage = page
            cursorY = PAGE_MARGIN_PT
            page.canvas.drawColor(Color.WHITE)
            return page.canvas
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 28, 30)
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(44, 48, 54)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 106, 115)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 222, 228)
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val textBoxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 248, 253)
            style = Paint.Style.FILL
        }
        val textBoxBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(176, 196, 222)
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        val textBoxHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(66, 92, 128)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tableHeaderBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(232, 238, 248)
            style = Paint.Style.FILL
        }
        val tableZebraBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 250, 253)
            style = Paint.Style.FILL
        }
        val tableWhiteBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val tableBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(186, 196, 210)
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }
        val tableHeaderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 42, 58)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tableCellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(44, 48, 54)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        try {
            var canvas = startNewPage()

            // 1. Render Title
            val displayTitle = title.trim().ifEmpty { "Untitled Note" }
            val titleLines = wrapText(displayTitle, titlePaint, CONTENT_WIDTH_PT)
            val titleLineHeight = titlePaint.fontSpacing + 2f
            for (line in titleLines) {
                if (cursorY + titleLineHeight > CONTENT_BOTTOM_PT) {
                    canvas = startNewPage()
                }
                canvas.drawText(line, PAGE_MARGIN_PT, cursorY - titlePaint.ascent(), titlePaint)
                cursorY += titleLineHeight
            }

            cursorY += 6f
            canvas.drawLine(PAGE_MARGIN_PT, cursorY, A4_WIDTH_PT - PAGE_MARGIN_PT, cursorY, dividerPaint)
            cursorY += 14f

            // 2. Render Body Text
            val bodyLineHeight = bodyPaint.fontSpacing + 2.5f
            if (body.isNotBlank()) {
                val paragraphs = body.split("\n")
                for (paragraph in paragraphs) {
                    if (paragraph.isEmpty()) {
                        cursorY += bodyLineHeight * 0.7f
                        if (cursorY > CONTENT_BOTTOM_PT) {
                            canvas = startNewPage()
                        }
                        continue
                    }
                    val wrappedLines = wrapText(paragraph, bodyPaint, CONTENT_WIDTH_PT)
                    for (line in wrappedLines) {
                        if (cursorY + bodyLineHeight > CONTENT_BOTTOM_PT) {
                            canvas = startNewPage()
                        }
                        canvas.drawText(line, PAGE_MARGIN_PT, cursorY - bodyPaint.ascent(), bodyPaint)
                        cursorY += bodyLineHeight
                    }
                }
                cursorY += 12f
            }

            // 3. Render Floating Text Box Attachments as Bordered Callout Boxes
            val textBoxAttachments = attachments.filter {
                it.type.equals(AttachmentType.TEXT_BOX.name, ignoreCase = true) && it.uriOrUrl.isNotBlank()
            }
            if (textBoxAttachments.isNotEmpty()) {
                val boxPaddingH = 12f
                val boxPaddingV = 10f
                val cornerRadius = 6f
                val innerWidth = CONTENT_WIDTH_PT - (boxPaddingH * 2f)
                val headerLineHeight = textBoxHeaderPaint.fontSpacing + 4f

                for (textBox in textBoxAttachments) {
                    val headerText = textBox.label.trim()
                    val wrappedLines = ArrayList<String>()
                    for (paragraph in textBox.uriOrUrl.trim().split("\n")) {
                        if (paragraph.isEmpty()) {
                            wrappedLines.add("")
                        } else {
                            wrappedLines.addAll(wrapText(paragraph, bodyPaint, innerWidth))
                        }
                    }

                    var lineIndex = 0
                    var isFirstChunk = true
                    while (lineIndex < wrappedLines.size) {
                        val headerSpace = if (isFirstChunk && headerText.isNotEmpty()) headerLineHeight else 0f
                        val minChunkHeight = (boxPaddingV * 2f) + headerSpace + bodyLineHeight
                        if (cursorY + minChunkHeight > CONTENT_BOTTOM_PT && cursorY > PAGE_MARGIN_PT + 1f) {
                            canvas = startNewPage()
                        }

                        val availableForLines = (CONTENT_BOTTOM_PT - cursorY - (boxPaddingV * 2f) - headerSpace)
                            .coerceAtLeast(bodyLineHeight)
                        val maxLinesThisPage = (availableForLines / bodyLineHeight).toInt().coerceAtLeast(1)
                        val chunkEnd = min(lineIndex + maxLinesThisPage, wrappedLines.size)
                        val chunkLines = wrappedLines.subList(lineIndex, chunkEnd)

                        val boxHeight = (boxPaddingV * 2f) + headerSpace + (chunkLines.size * bodyLineHeight)
                        val boxRect = RectF(
                            PAGE_MARGIN_PT,
                            cursorY,
                            PAGE_MARGIN_PT + CONTENT_WIDTH_PT,
                            cursorY + boxHeight
                        )
                        canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, textBoxFillPaint)
                        canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, textBoxBorderPaint)

                        var textY = cursorY + boxPaddingV
                        val textX = PAGE_MARGIN_PT + boxPaddingH
                        if (isFirstChunk && headerText.isNotEmpty()) {
                            canvas.drawText(
                                headerText,
                                textX,
                                textY - textBoxHeaderPaint.ascent(),
                                textBoxHeaderPaint
                            )
                            textY += headerLineHeight
                        }
                        for (line in chunkLines) {
                            if (line.isNotEmpty()) {
                                canvas.drawText(line, textX, textY - bodyPaint.ascent(), bodyPaint)
                            }
                            textY += bodyLineHeight
                        }

                        cursorY = boxRect.bottom + 10f
                        lineIndex = chunkEnd
                        isFirstChunk = false
                        if (lineIndex < wrappedLines.size) {
                            canvas = startNewPage()
                        }
                    }
                }
                cursorY += 4f
            }

            // 3b. Render Table Attachments as Vector Tables with Multi-Page Header Repeat
            val tableAttachments = attachments.filter {
                it.type.equals(AttachmentType.TABLE.name, ignoreCase = true) && it.uriOrUrl.isNotBlank()
            }
            if (tableAttachments.isNotEmpty()) {
                val cellPaddingH = 6f
                val cellPaddingV = 5f
                val headerCellLineHeight = tableHeaderTextPaint.fontSpacing + 1.5f
                val bodyCellLineHeight = tableCellTextPaint.fontSpacing + 1.5f

                for (tableAttachment in tableAttachments) {
                    val tableData = CanvasTableData.decode(tableAttachment.uriOrUrl)
                    if (tableData.rows <= 0 || tableData.cols <= 0 || tableData.cells.isEmpty()) continue

                    val colCount = tableData.cols
                    val colWidth = CONTENT_WIDTH_PT / colCount.toFloat()
                    val cellTextMaxWidth = (colWidth - (cellPaddingH * 2f)).coerceAtLeast(16f)

                    fun wrapCell(rawText: String, paint: Paint): List<String> {
                        val trimmed = rawText.trim()
                        if (trimmed.isEmpty()) return listOf("")
                        val result = ArrayList<String>()
                        for (paragraph in trimmed.split("\n")) {
                            if (paragraph.isEmpty()) {
                                result.add("")
                            } else {
                                result.addAll(wrapText(paragraph, paint, cellTextMaxWidth))
                            }
                        }
                        return if (result.isEmpty()) listOf("") else result
                    }

                    val preparedRows = (0 until tableData.rows).map { rowIndex ->
                        val paint = if (rowIndex == 0) tableHeaderTextPaint else tableCellTextPaint
                        val lineHeight = if (rowIndex == 0) headerCellLineHeight else bodyCellLineHeight
                        val rowValues = tableData.cells.getOrNull(rowIndex).orEmpty()
                        val colLines = (0 until colCount).map { colIndex ->
                            wrapCell(rowValues.getOrNull(colIndex).orEmpty(), paint)
                        }
                        val maxLines = colLines.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                        val rowHeight = (cellPaddingV * 2f) + (maxLines * lineHeight)
                        Triple(colLines, rowHeight, lineHeight)
                    }

                    fun drawTableRow(
                        targetCanvas: Canvas,
                        rowIndex: Int,
                        yTop: Float,
                        colLines: List<List<String>>,
                        rowHeight: Float,
                        lineHeight: Float
                    ) {
                        val bgPaint = when {
                            rowIndex == 0 -> tableHeaderBgPaint
                            rowIndex % 2 == 0 -> tableZebraBgPaint
                            else -> tableWhiteBgPaint
                        }
                        val textPaint = if (rowIndex == 0) tableHeaderTextPaint else tableCellTextPaint
                        val rowRect = RectF(
                            PAGE_MARGIN_PT,
                            yTop,
                            PAGE_MARGIN_PT + CONTENT_WIDTH_PT,
                            yTop + rowHeight
                        )
                        targetCanvas.drawRect(rowRect, bgPaint)

                        for (colIndex in 0 until colCount) {
                            val cellLeft = PAGE_MARGIN_PT + (colIndex * colWidth)
                            val cellRight = cellLeft + colWidth
                            targetCanvas.drawRect(cellLeft, yTop, cellRight, yTop + rowHeight, tableBorderPaint)

                            val lines = colLines[colIndex]
                            var textY = yTop + cellPaddingV
                            for (line in lines) {
                                if (line.isNotEmpty()) {
                                    targetCanvas.drawText(
                                        line,
                                        cellLeft + cellPaddingH,
                                        textY - textPaint.ascent(),
                                        textPaint
                                    )
                                }
                                textY += lineHeight
                            }
                        }
                    }

                    val captionText = tableAttachment.label.trim()
                    val captionLines = if (captionText.isNotEmpty()) {
                        wrapText(captionText, captionPaint, CONTENT_WIDTH_PT)
                    } else {
                        emptyList()
                    }
                    val captionTotalHeight = if (captionLines.isNotEmpty()) {
                        (captionLines.size * captionPaint.fontSpacing) + 4f
                    } else {
                        0f
                    }
                    val headerRowPrepared = preparedRows.first()
                    if (cursorY + captionTotalHeight + headerRowPrepared.second > CONTENT_BOTTOM_PT &&
                        cursorY > PAGE_MARGIN_PT + 1f
                    ) {
                        canvas = startNewPage()
                    }

                    if (captionLines.isNotEmpty()) {
                        for (cLine in captionLines) {
                            if (cursorY + captionPaint.fontSpacing > CONTENT_BOTTOM_PT) {
                                canvas = startNewPage()
                            }
                            canvas.drawText(cLine, PAGE_MARGIN_PT, cursorY - captionPaint.ascent(), captionPaint)
                            cursorY += captionPaint.fontSpacing
                        }
                        cursorY += 4f
                    }

                    for ((rowIndex, preparedRow) in preparedRows.withIndex()) {
                        val (colLines, rowHeight, lineHeight) = preparedRow
                        if (cursorY + rowHeight > CONTENT_BOTTOM_PT && cursorY > PAGE_MARGIN_PT + 1f) {
                            canvas = startNewPage()
                            if (rowIndex > 0) {
                                drawTableRow(
                                    targetCanvas = canvas,
                                    rowIndex = 0,
                                    yTop = cursorY,
                                    colLines = headerRowPrepared.first,
                                    rowHeight = headerRowPrepared.second,
                                    lineHeight = headerRowPrepared.third
                                )
                                cursorY += headerRowPrepared.second
                            }
                        }
                        drawTableRow(
                            targetCanvas = canvas,
                            rowIndex = rowIndex,
                            yTop = cursorY,
                            colLines = colLines,
                            rowHeight = rowHeight,
                            lineHeight = lineHeight
                        )
                        cursorY += rowHeight
                    }
                    cursorY += 12f
                }
            }

            // 4. Render Embedded Image Attachments
            val imageAttachments = attachments.filter {
                it.type.equals(AttachmentType.IMAGE.name, ignoreCase = true)
            }
            for (attachment in imageAttachments) {
                val bitmap = decodeAttachmentBitmap(context, attachment) ?: continue
                try {
                    val srcRect = computeCropSrcRect(bitmap, attachment)
                    val bmpW = srcRect.width().toFloat().coerceAtLeast(1f)
                    val bmpH = srcRect.height().toFloat().coerceAtLeast(1f)
                    val scale = min(CONTENT_WIDTH_PT / bmpW, MAX_IMAGE_BLOCK_HEIGHT_PT / bmpH)
                    val drawW = bmpW * scale
                    val drawH = bmpH * scale
                    val captionHeight = if (attachment.label.isNotBlank()) captionPaint.fontSpacing + 4f else 0f
                    val totalBlockHeight = drawH + captionHeight + 12f

                    if (cursorY + totalBlockHeight > CONTENT_BOTTOM_PT && cursorY > PAGE_MARGIN_PT + 1f) {
                        canvas = startNewPage()
                    }

                    val left = PAGE_MARGIN_PT + ((CONTENT_WIDTH_PT - drawW) / 2f).coerceAtLeast(0f)
                    val destRect = RectF(left, cursorY, left + drawW, cursorY + drawH)
                    canvas.drawBitmap(bitmap, srcRect, destRect, null)
                    cursorY += drawH + 4f

                    if (attachment.label.isNotBlank()) {
                        val captionLines = wrapText(attachment.label, captionPaint, CONTENT_WIDTH_PT)
                        for (cLine in captionLines) {
                            if (cursorY + captionPaint.fontSpacing > CONTENT_BOTTOM_PT) {
                                canvas = startNewPage()
                            }
                            canvas.drawText(cLine, PAGE_MARGIN_PT, cursorY - captionPaint.ascent(), captionPaint)
                            cursorY += captionPaint.fontSpacing
                        }
                    }
                    cursorY += 10f
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }

            // 5. Render Vector Ink Strokes / Drawings / Shapes
            val validStrokes = strokes.filter { stroke ->
                stroke.points.any { it.x.isFinite() && it.y.isFinite() }
            }
            if (validStrokes.isNotEmpty()) {
                var minX = Float.POSITIVE_INFINITY
                var minY = Float.POSITIVE_INFINITY
                var maxX = Float.NEGATIVE_INFINITY
                var maxY = Float.NEGATIVE_INFINITY

                for (stroke in validStrokes) {
                    for (pt in stroke.points) {
                        if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                        if (pt.x < minX) minX = pt.x
                        if (pt.y < minY) minY = pt.y
                        if (pt.x > maxX) maxX = pt.x
                        if (pt.y > maxY) maxY = pt.y
                    }
                }

                if (minX.isFinite() && minY.isFinite() && maxX.isFinite() && maxY.isFinite()) {
                    val remainingHeight = CONTENT_BOTTOM_PT - cursorY
                    if (remainingHeight < MIN_INK_SECTION_HEIGHT_PT && cursorY > PAGE_MARGIN_PT + 1f) {
                        canvas = startNewPage()
                    }

                    val availableHeight = (CONTENT_BOTTOM_PT - cursorY).coerceAtLeast(100f)
                    val (scale, offsetX, offsetY) = computeInkFitTransform(
                        minX = minX,
                        minY = minY,
                        maxX = maxX,
                        maxY = maxY,
                        targetLeft = PAGE_MARGIN_PT + 8f,
                        targetTop = cursorY + 8f,
                        targetWidth = CONTENT_WIDTH_PT - 16f,
                        targetHeight = availableHeight - 16f,
                        maxScale = 1.5f
                    )

                    // Draw highlighters underneath regular pen, drawing, and shape strokes
                    val orderedStrokes = validStrokes.sortedBy { if (it.isHighlighter) 0 else 1 }
                    drawStrokesOnCanvas(canvas, orderedStrokes, scale, offsetX, offsetY)
                }
            }

            currentPage?.let {
                pdfDocument.finishPage(it)
                currentPage = null
            }

            val outputStream = runCatching {
                context.contentResolver.openOutputStream(destinationUri, "wt")
            }.getOrNull()
                ?: context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Unable to open output stream for $destinationUri")
            outputStream.use { out ->
                pdfDocument.writeTo(out)
                out.flush()
            }
        } finally {
            currentPage?.let {
                runCatching { pdfDocument.finishPage(it) }
            }
            pdfDocument.close()
        }
    }

    /**
     * Imports up to [maxPages] pages from [pdfUri] as high-DPI white-backed PNG images saved
     * under `context.filesDir/pdf_pages/`, returning their `file://` URIs.
     */
    fun importPdfPagesAsImages(
        context: Context,
        pdfUri: Uri,
        maxPages: Int = 8,
        onProgress: ((renderedPages: Int, totalPages: Int) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): Result<List<String>> = runCatching {
        require(maxPages > 0) { "maxPages must be positive." }

        val pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
            ?: throw IllegalStateException("Unable to open PDF file descriptor for $pdfUri")

        val outputDir = File(context.filesDir, PDF_PAGES_DIR).apply {
            if (!exists()) mkdirs()
        }
        val batchPrefix = "pdf_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val savedFiles = ArrayList<File>()
        val savedUris = ArrayList<String>()

        try {
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pagesToRender = min(renderer.pageCount, maxPages)
                    for (pageIndex in 0 until pagesToRender) {
                        if (isCancelled() || Thread.currentThread().isInterrupted) {
                            throw CancellationException("PDF import cancelled.")
                        }
                        renderer.openPage(pageIndex).use { page ->
                            val (targetWidth, targetHeight) = computeImportBitmapSize(page.width, page.height)

                            val bitmap = Bitmap.createBitmap(
                                targetWidth,
                                targetHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val outFile = File(outputDir, "${batchPrefix}_p${pageIndex + 1}.png")
                                savedFiles.add(outFile)
                                FileOutputStream(outFile).use { fos ->
                                    val compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                    check(compressed) { "Failed to encode PDF page ${pageIndex + 1} as PNG." }
                                    fos.flush()
                                }
                                savedUris.add(Uri.fromFile(outFile).toString())
                                onProgress?.invoke(pageIndex + 1, pagesToRender)
                            } finally {
                                if (!bitmap.isRecycled) {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            savedFiles.forEach { runCatching { it.delete() } }
            throw t
        }

        savedUris
    }

    /**
     * Streams a PDF from [pdfUri] into private app storage (`filesDir/pdf_docs/`) and validates
     * its page count using [PdfRenderer] with zero upfront PNG rasterization.
     */
    fun importPdfDocumentFile(context: Context, pdfUri: Uri): Result<PdfImportedDocument> = runCatching {
        val displayName = resolveDisplayName(context, pdfUri)
        val docsDir = File(context.filesDir, PDF_DOCS_DIR).apply {
            if (!exists()) mkdirs()
        }
        val destFile = File(
            docsDir,
            "doc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.pdf"
        )

        try {
            val inputStream = context.contentResolver.openInputStream(pdfUri)
                ?: throw IllegalStateException("Unable to open PDF input stream for $pdfUri")
            inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }

            val pageCount = ParcelFileDescriptor.open(destFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
            if (pageCount <= 0) {
                throw IllegalArgumentException("Imported PDF contains no pages.")
            }

            PdfImportedDocument(
                localFile = destFile,
                fileUri = Uri.fromFile(destFile).toString(),
                displayName = displayName,
                pageCount = pageCount
            )
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            throw t
        }
    }

    /**
     * Streams [sourcePdfFile] page-by-page into a new [PdfDocument], compositing normalized
     * ink strokes and sticky notes from [annotations] onto each page and writing the result
     * to [destinationUri]. Recycles each local page bitmap immediately after drawing to avoid
     * OOM on 500+ page exports.
     */
    fun exportAnnotatedPdf(
        context: Context,
        sourcePdfFile: File,
        annotations: PdfDocumentAnnotations,
        destinationUri: Uri,
        onProgress: ((exportedPages: Int, totalPages: Int) -> Unit)? = null
    ): Result<Int> = runCatching {
        require(sourcePdfFile.exists() && sourcePdfFile.isFile) {
            "Source PDF file does not exist: ${sourcePdfFile.absolutePath}"
        }

        val pdfDocument = PdfDocument()
        var currentPage: PdfDocument.Page? = null
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            val totalPages = ParcelFileDescriptor.open(sourcePdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    require(count > 0) { "Source PDF has no pages to export." }

                    for (pageIndex in 0 until count) {
                        renderer.openPage(pageIndex).use { srcPage ->
                            val pageWidth = srcPage.width.coerceAtLeast(1)
                            val pageHeight = srcPage.height.coerceAtLeast(1)
                            val (bmpW, bmpH) = PdfViewportCachePolicy.computeTargetBitmapSize(
                                pageWidthPt = pageWidth,
                                pageHeightPt = pageHeight,
                                requestedWidthPx = pageWidth * 2,
                                maxLongEdgePx = PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX
                            )

                            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                            val pdfPage = pdfDocument.startPage(pageInfo)
                            currentPage = pdfPage
                            val canvas = pdfPage.canvas
                            canvas.drawColor(Color.WHITE)

                            val localBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                localBitmap.eraseColor(Color.WHITE)
                                srcPage.render(
                                    localBitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                canvas.drawBitmap(
                                    localBitmap,
                                    Rect(0, 0, bmpW, bmpH),
                                    RectF(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat()),
                                    bitmapPaint
                                )
                            } finally {
                                if (!localBitmap.isRecycled) {
                                    localBitmap.recycle()
                                }
                            }

                            val pageStrokes = annotations.strokesByPage[pageIndex].orEmpty()
                            if (pageStrokes.isNotEmpty()) {
                                val orderedStrokes = pageStrokes.sortedBy { if (it.isHighlighter) 0 else 1 }
                                drawNormalizedPdfStrokes(canvas, orderedStrokes, pageWidth.toFloat(), pageHeight.toFloat())
                            }

                            val pageNotes = annotations.stickyNotesByPage[pageIndex].orEmpty()
                            if (pageNotes.isNotEmpty()) {
                                drawStickyNotesOnPdfPage(canvas, pageNotes, pageWidth.toFloat(), pageHeight.toFloat())
                            }

                            pdfDocument.finishPage(pdfPage)
                            currentPage = null
                            onProgress?.invoke(pageIndex + 1, count)
                        }
                    }
                    count
                }
            }

            val outputStream = runCatching {
                context.contentResolver.openOutputStream(destinationUri, "wt")
            }.getOrNull()
                ?: context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Unable to open output stream for $destinationUri")
            outputStream.use { out ->
                pdfDocument.writeTo(out)
                out.flush()
            }

            totalPages
        } finally {
            currentPage?.let {
                runCatching { pdfDocument.finishPage(it) }
            }
            pdfDocument.close()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameCol >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameCol)
                } else {
                    null
                }
            }
        }.getOrNull()?.trim()
        return if (!queried.isNullOrEmpty()) queried else "Document.pdf"
    }

    private fun drawNormalizedPdfStrokes(
        canvas: Canvas,
        strokes: List<PdfPageStroke>,
        pageWidth: Float,
        pageHeight: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        for (stroke in strokes) {
            val pts = stroke.points.filter { it.nx.isFinite() && it.ny.isFinite() }
            if (pts.isEmpty()) continue

            val colorInt = stroke.colorArgb.toInt()
            val alpha = if (stroke.isHighlighter) 89 else 255
            val rawWidth = (stroke.widthNorm.takeIf { it.isFinite() } ?: 0.004f) * pageWidth
            val safeStrokeWidth = rawWidth.coerceIn(0.75f, 48f)

            if (pts.size == 1) {
                dotPaint.color = colorInt
                dotPaint.alpha = alpha
                val cx = pts[0].nx * pageWidth
                val cy = pts[0].ny * pageHeight
                canvas.drawCircle(cx, cy, max(safeStrokeWidth * 0.5f, 0.75f), dotPaint)
                continue
            }

            paint.color = colorInt
            paint.alpha = alpha
            paint.strokeWidth = safeStrokeWidth

            if (stroke.isShape && stroke.shapeType.equals("RECT", ignoreCase = true) && pts.size == 2) {
                val x0 = pts[0].nx * pageWidth
                val y0 = pts[0].ny * pageHeight
                val x1 = pts[1].nx * pageWidth
                val y1 = pts[1].ny * pageHeight
                canvas.drawRect(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1), paint)
                continue
            }

            val path = Path()
            val firstX = pts[0].nx * pageWidth
            val firstY = pts[0].ny * pageHeight
            path.moveTo(firstX, firstY)

            if (stroke.isShape) {
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].nx * pageWidth, pts[i].ny * pageHeight)
                }
            } else if (pts.size == 2) {
                path.lineTo(pts[1].nx * pageWidth, pts[1].ny * pageHeight)
            } else {
                var prevX = firstX
                var prevY = firstY
                for (i in 1 until pts.size) {
                    val curX = pts[i].nx * pageWidth
                    val curY = pts[i].ny * pageHeight
                    val midX = (prevX + curX) * 0.5f
                    val midY = (prevY + curY) * 0.5f
                    path.quadTo(prevX, prevY, midX, midY)
                    prevX = curX
                    prevY = curY
                }
                path.lineTo(prevX, prevY)
            }

            canvas.drawPath(path, paint)
        }
    }

    private fun drawStickyNotesOnPdfPage(
        canvas: Canvas,
        notes: List<PdfStickyNote>,
        pageWidth: Float,
        pageHeight: Float
    ) {
        val margin = 6f
        val paddingH = 7f
        val paddingV = 6f
        val cornerRadius = 6f
        val maxBoxWidth = (pageWidth * 0.30f).coerceIn(100f, 190f).coerceAtMost((pageWidth - margin * 2f).coerceAtLeast(40f))
        val innerWidth = (maxBoxWidth - paddingH * 2f).coerceAtLeast(24f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 38, 44)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val lineHeight = textPaint.fontSpacing + 1.5f

        val inlineTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 34, 40)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val inlineBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        for (note in notes) {
            if (!note.nx.isFinite() || !note.ny.isFinite()) continue
            val rawText = note.text.trim().ifEmpty { "Note" }
            val baseColor = note.colorArgb.toInt()

            if (note.isInlineBox) {
                val safeFontSp = note.fontSizeSp.takeIf { it.isFinite() }?.coerceIn(8f, 32f) ?: 13f
                inlineTextPaint.textSize = (safeFontSp * 0.82f).coerceIn(7f, 28f)
                val inlineLineHeight = inlineTextPaint.fontSpacing + 1.5f
                val inlinePaddingH = 6f
                val inlinePaddingV = 5f
                val inlineCornerRadius = 4f

                val safeWidthNorm = note.widthNorm.takeIf { it.isFinite() }?.coerceIn(0.12f, 0.90f) ?: 0.28f
                val maxAvailableWidth = (pageWidth - margin * 2f).coerceAtLeast(40f)
                val boxWidth = (safeWidthNorm * pageWidth).coerceIn(48f, maxAvailableWidth)
                val inlineInnerWidth = (boxWidth - inlinePaddingH * 2f).coerceAtLeast(24f)

                val wrappedLines = ArrayList<String>()
                for (paragraph in rawText.split("\n")) {
                    if (paragraph.isEmpty()) {
                        wrappedLines.add("")
                    } else {
                        wrappedLines.addAll(wrapText(paragraph, inlineTextPaint, inlineInnerWidth))
                    }
                }
                if (wrappedLines.isEmpty()) wrappedLines.add("Note")

                val boxHeight = (inlinePaddingV * 2f) + (wrappedLines.size * inlineLineHeight)
                val rawLeft = note.nx * pageWidth
                val rawTop = note.ny * pageHeight
                val left = rawLeft.coerceIn(margin, max(margin, pageWidth - boxWidth - margin))
                val top = rawTop.coerceIn(margin, max(margin, pageHeight - boxHeight - margin))

                fillPaint.color = baseColor
                fillPaint.alpha = 185
                inlineBorderPaint.color = Color.argb(
                    140,
                    (Color.red(baseColor) * 0.68f).roundToInt().coerceIn(0, 255),
                    (Color.green(baseColor) * 0.68f).roundToInt().coerceIn(0, 255),
                    (Color.blue(baseColor) * 0.68f).roundToInt().coerceIn(0, 255)
                )

                val boxRect = RectF(left, top, left + boxWidth, top + boxHeight)
                canvas.drawRoundRect(boxRect, inlineCornerRadius, inlineCornerRadius, fillPaint)
                canvas.drawRoundRect(boxRect, inlineCornerRadius, inlineCornerRadius, inlineBorderPaint)

                var textY = top + inlinePaddingV
                val textX = left + inlinePaddingH
                for (line in wrappedLines) {
                    if (line.isNotEmpty()) {
                        canvas.drawText(line, textX, textY - inlineTextPaint.ascent(), inlineTextPaint)
                    }
                    textY += inlineLineHeight
                }
            } else {
                val wrappedLines = ArrayList<String>()
                for (paragraph in rawText.split("\n")) {
                    if (paragraph.isEmpty()) {
                        wrappedLines.add("")
                    } else {
                        wrappedLines.addAll(wrapText(paragraph, textPaint, innerWidth))
                    }
                }
                if (wrappedLines.isEmpty()) wrappedLines.add("Note")

                val widestLine = wrappedLines.maxOfOrNull { textPaint.measureText(it) } ?: innerWidth
                val boxWidth = (widestLine + paddingH * 2f).coerceIn(48f, maxBoxWidth)
                val boxHeight = (paddingV * 2f) + (wrappedLines.size * lineHeight)

                val rawLeft = note.nx * pageWidth
                val rawTop = note.ny * pageHeight
                val left = rawLeft.coerceIn(margin, max(margin, pageWidth - boxWidth - margin))
                val top = rawTop.coerceIn(margin, max(margin, pageHeight - boxHeight - margin))

                fillPaint.color = baseColor
                fillPaint.alpha = 235
                borderPaint.color = Color.argb(
                    220,
                    (Color.red(baseColor) * 0.72f).roundToInt().coerceIn(0, 255),
                    (Color.green(baseColor) * 0.72f).roundToInt().coerceIn(0, 255),
                    (Color.blue(baseColor) * 0.72f).roundToInt().coerceIn(0, 255)
                )

                val boxRect = RectF(left, top, left + boxWidth, top + boxHeight)
                canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, fillPaint)
                canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, borderPaint)

                var textY = top + paddingV
                val textX = left + paddingH
                for (line in wrappedLines) {
                    if (line.isNotEmpty()) {
                        canvas.drawText(line, textX, textY - textPaint.ascent(), textPaint)
                    }
                    textY += lineHeight
                }
            }
        }
    }

    private fun drawStrokesOnCanvas(
        canvas: Canvas,
        strokes: List<InkStroke>,
        scale: Float,
        offsetX: Float,
        offsetY: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        for (stroke in strokes) {
            val pts = stroke.points.filter { it.x.isFinite() && it.y.isFinite() }
            if (pts.isEmpty()) continue

            val colorInt = AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                stroke.colorArgb,
                isDarkCanvas = false,
                isHighlighter = stroke.isHighlighter
            ).toInt()
            val scaledWidth = (stroke.strokeWidth.takeIf { it.isFinite() } ?: 4f) * scale
            val safeStrokeWidth = scaledWidth.coerceIn(0.75f, 28f)

            if (pts.size == 1) {
                dotPaint.color = colorInt
                dotPaint.alpha = if (stroke.isHighlighter) 89 else 255
                val cx = pts[0].x * scale + offsetX
                val cy = pts[0].y * scale + offsetY
                canvas.drawCircle(cx, cy, max(safeStrokeWidth * 0.5f, 0.75f), dotPaint)
                continue
            }

            paint.color = colorInt
            paint.alpha = if (stroke.isHighlighter) 89 else 255
            paint.strokeWidth = safeStrokeWidth

            val path = Path()
            val firstX = pts[0].x * scale + offsetX
            val firstY = pts[0].y * scale + offsetY
            path.moveTo(firstX, firstY)

            if (stroke.isShape) {
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * scale + offsetX, pts[i].y * scale + offsetY)
                }
            } else if (pts.size == 2) {
                path.lineTo(pts[1].x * scale + offsetX, pts[1].y * scale + offsetY)
            } else {
                var prevX = firstX
                var prevY = firstY
                for (i in 1 until pts.size) {
                    val curX = pts[i].x * scale + offsetX
                    val curY = pts[i].y * scale + offsetY
                    val midX = (prevX + curX) * 0.5f
                    val midY = (prevY + curY) * 0.5f
                    path.quadTo(prevX, prevY, midX, midY)
                    prevX = curX
                    prevY = curY
                }
                path.lineTo(prevX, prevY)
            }

            canvas.drawPath(path, paint)
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = ArrayList<String>()
        var start = 0
        val length = text.length

        while (start < length) {
            val count = paint.breakText(text, start, length, true, maxWidth, null)
            if (count <= 0) break

            var end = start + count
            if (end < length) {
                val lastSpace = text.lastIndexOf(' ', end - 1)
                if (lastSpace > start) {
                    end = lastSpace + 1
                }
            }
            lines.add(text.substring(start, end).trimEnd())
            start = end
        }
        return lines
    }

    private fun decodeAttachmentBitmap(context: Context, attachment: AttachmentEntity): Bitmap? {
        val raw = attachment.uriOrUrl.trim()
        if (raw.isEmpty()) return null

        return runCatching {
            if (raw.startsWith("/")) {
                val file = File(raw)
                if (file.exists() && file.isFile) {
                    return@runCatching decodeSampledFile(file)
                }
            }

            val uri = Uri.parse(raw)
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path
                if (!path.isNullOrBlank()) {
                    val file = File(path)
                    if (file.exists() && file.isFile) {
                        return@runCatching decodeSampledFile(file)
                    }
                }
            }

            decodeSampledUri(context, uri)
        }.getOrNull()
    }

    private fun decodeSampledFile(file: File, maxDimension: Int = 1600): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun decodeSampledUri(context: Context, uri: Uri, maxDimension: Int = 1600): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while ((width / sample) > maxDimension || (height / sample) > maxDimension) {
            sample *= 2
        }
        return sample
    }

    private fun computeCropSrcRect(bitmap: Bitmap, attachment: AttachmentEntity): Rect {
        val w = bitmap.width
        val h = bitmap.height
        val l = (attachment.cropLeft.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 1f)
        val t = (attachment.cropTop.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 1f)
        val r = (attachment.cropRight.takeIf { it.isFinite() } ?: 1f).coerceIn(0f, 1f)
        val b = (attachment.cropBottom.takeIf { it.isFinite() } ?: 1f).coerceIn(0f, 1f)

        val leftPx = (min(l, r) * w).roundToInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val topPx = (min(t, b) * h).roundToInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val rightPx = (max(l, r) * w).roundToInt().coerceIn(leftPx + 1, w)
        val bottomPx = (max(t, b) * h).roundToInt().coerceIn(topPx + 1, h)
        return Rect(leftPx, topPx, rightPx, bottomPx)
    }
}
