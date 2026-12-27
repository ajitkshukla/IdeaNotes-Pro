package com.ideanotes.pro.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.content.PdfPageTextContent
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal fun pdfCacheWidthSufficient(width: Int, height: Int, requestedWidth: Int): Boolean =
    maxOf(width, height) >= PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX ||
        width >= (requestedWidth * 0.9f).toInt().coerceAtLeast(1)

internal fun <T> MutableMap<Int, T>.trimPdfCache(center: Int, limit: Int, newest: Int) {
    // A distant new page can itself be the first eviction candidate. Reserve its slot.
    PdfViewportCachePolicy.computeEvictionCandidates(keys - newest, center, limit - 1)
        .forEach { remove(it) }
}

// Page counts alone allow seven square 2048px pages to retain 112 MiB.
// Drop only cache references. Visible Compose pages still own their bitmaps.
internal fun <T> MutableMap<Int, T>.trimPdfBytes(
    center: Int, newest: Int, budget: Long, bytes: (T) -> Long
) {
    var retained = values.sumOf(bytes)
    while (retained > budget) {
        val farthest = keys.filter { it != newest }.maxByOrNull { kotlin.math.abs(it - center) } ?: break
        retained -= bytes(getValue(farthest))
        remove(farthest)
    }
}

// Outlive the composable, even if a native render still holds the lock on exit.
internal fun closePdfAfterRender(mutex: Mutex, cleanup: () -> Unit) =
    CoroutineScope(Dispatchers.IO).launch { mutex.withLock { cleanup() } }

/**
 * Thread-safe, memory-bounded native Android [PdfRenderer] engine for 500+ page PDF documents.
 *
 * - Serializes all [PdfRenderer] operations through a coroutine [Mutex].
 * - Maintains bounded LRU/distance-evicted bitmap caches for full pages and thumbnails.
 * - Never calls [Bitmap.recycle] on evicted UI cache bitmaps so Compose cannot crash on recycled bitmaps.
 * - Supports native on-device PDF text search and text extraction on Android 15+ (API 35 / VANILLA_ICE_CREAM).
 */
class PdfPageRendererEngine(val pdfFile: File) : Closeable {

    private data class CachedPageBitmap(
        val bitmap: Bitmap,
        val widthPx: Int
    )

    private val parcelFileDescriptor: ParcelFileDescriptor
    private val pdfRenderer: PdfRenderer
    private val mutex = Mutex()
    private val cacheLock = Any()
    private val closed = AtomicBoolean(false)

    private val aspectRatioCache = ConcurrentHashMap<Int, Float>()
    private val renderCache = LinkedHashMap<Int, CachedPageBitmap>()
    private val pageBudget = (Runtime.getRuntime().maxMemory() / 5)
        .coerceIn(16L * 1024 * 1024, 64L * 1024 * 1024)
    private val thumbnailCache = LinkedHashMap<Int, Bitmap>()

    val pageCount: Int
    val isClosed: Boolean
        get() = closed.get()

    init {
        require(pdfFile.exists() && pdfFile.isFile) {
            "PDF file does not exist: ${pdfFile.absolutePath}"
        }
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val renderer = PdfRenderer(pfd)
            parcelFileDescriptor = pfd
            pdfRenderer = renderer
            pageCount = renderer.pageCount
        } catch (t: Throwable) {
            runCatching { pfd.close() }
            throw t
        }
    }

    fun isNativeSearchSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    suspend fun getPageAspectRatio(pageIndex: Int): Float {
        if (isClosed || pageIndex !in 0 until pageCount) {
            return DEFAULT_ASPECT_RATIO
        }
        aspectRatioCache[pageIndex]?.let { return it }

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (isClosed || pageIndex !in 0 until pageCount) {
                    return@withLock DEFAULT_ASPECT_RATIO
                }
                aspectRatioCache[pageIndex]?.let { return@withLock it }
                runCatching {
                    pdfRenderer.openPage(pageIndex).use { page ->
                        val ratio = computeSafeAspectRatio(page.width, page.height)
                        aspectRatioCache[pageIndex] = ratio
                        ratio
                    }
                }.getOrDefault(DEFAULT_ASPECT_RATIO)
            }
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        requestedWidthPx: Int,
        currentCenterPage: Int
    ): Bitmap? {
        if (isClosed || pageIndex !in 0 until pageCount) return null
        val safeRequestedWidth = requestedWidthPx.coerceAtLeast(1)

        synchronized(cacheLock) {
            val cached = renderCache[pageIndex]
            if (cached != null && !cached.bitmap.isRecycled && pdfCacheWidthSufficient(cached.widthPx, cached.bitmap.height, safeRequestedWidth)) {
                return cached.bitmap
            }
        }

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (isClosed || pageIndex !in 0 until pageCount) return@withLock null

                synchronized(cacheLock) {
                    val cached = renderCache[pageIndex]
                    if (cached != null && !cached.bitmap.isRecycled && pdfCacheWidthSufficient(cached.widthPx, cached.bitmap.height, safeRequestedWidth)) {
                        return@withLock cached.bitmap
                    }
                }

                runCatching {
                    pdfRenderer.openPage(pageIndex).use { page ->
                        aspectRatioCache.putIfAbsent(
                            pageIndex,
                            computeSafeAspectRatio(page.width, page.height)
                        )
                        val (targetW, targetH) = PdfViewportCachePolicy.computeTargetBitmapSize(
                            pageWidthPt = page.width,
                            pageHeightPt = page.height,
                            requestedWidthPx = safeRequestedWidth
                        )
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        synchronized(cacheLock) {
                            if (!isClosed) {
                                renderCache[pageIndex] = CachedPageBitmap(bitmap = bitmap, widthPx = targetW)
                                renderCache.trimPdfCache(
                                    currentCenterPage, PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES, pageIndex
                                )
                                renderCache.trimPdfBytes(currentCenterPage, pageIndex, pageBudget) {
                                    it.bitmap.allocationByteCount.toLong()
                                }
                            }
                        }
                        bitmap
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun renderThumbnail(
        pageIndex: Int,
        currentCenterPage: Int
    ): Bitmap? {
        if (isClosed || pageIndex !in 0 until pageCount) return null

        synchronized(cacheLock) {
            val cached = thumbnailCache[pageIndex]
            if (cached != null && !cached.isRecycled) {
                return cached
            }
        }

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (isClosed || pageIndex !in 0 until pageCount) return@withLock null

                synchronized(cacheLock) {
                    val cached = thumbnailCache[pageIndex]
                    if (cached != null && !cached.isRecycled) {
                        return@withLock cached
                    }
                }

                runCatching {
                    pdfRenderer.openPage(pageIndex).use { page ->
                        aspectRatioCache.putIfAbsent(
                            pageIndex,
                            computeSafeAspectRatio(page.width, page.height)
                        )
                        val (targetW, targetH) = PdfViewportCachePolicy.computeTargetBitmapSize(
                            pageWidthPt = page.width,
                            pageHeightPt = page.height,
                            requestedWidthPx = PdfViewportCachePolicy.MAX_THUMBNAIL_LONG_EDGE_PX,
                            maxLongEdgePx = PdfViewportCachePolicy.MAX_THUMBNAIL_LONG_EDGE_PX
                        )
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        synchronized(cacheLock) {
                            if (!isClosed) {
                                thumbnailCache[pageIndex] = bitmap
                                thumbnailCache.trimPdfCache(
                                    currentCenterPage, PdfViewportCachePolicy.MAX_THUMBNAIL_CACHE_PAGES, pageIndex
                                )
                            }
                        }
                        bitmap
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun extractPageText(pageIndex: Int): String {
        if (isClosed || pageIndex !in 0 until pageCount) return ""
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return ""

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (isClosed || pageIndex !in 0 until pageCount) return@withLock ""
                runCatching {
                    pdfRenderer.openPage(pageIndex).use { page ->
                        val contents: List<PdfPageTextContent> = page.textContents
                        contents
                            .map { it.text.trim() }
                            .filter { it.isNotBlank() }
                            .joinToString("\n\n")
                    }
                }.getOrDefault("")
            }
        }
    }

    internal suspend fun selectTextInRegion(
        pageIndex: Int,
        startNx: Float,
        startNy: Float,
        endNx: Float,
        endNy: Float
    ): PdfTextSelectionResult? {
        if (isClosed || pageIndex !in 0 until pageCount) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (isClosed || pageIndex !in 0 until pageCount) return@withLock null
                runCatching {
                    pdfRenderer.openPage(pageIndex).use { page ->
                        val width = page.width.toFloat()
                        val height = page.height.toFloat()
                        if (width <= 0f || height <= 0f) return@use null
                        val startPt = Point(
                            (minOf(startNx, endNx).coerceIn(0f, 1f) * width).toInt(),
                            (minOf(startNy, endNy).coerceIn(0f, 1f) * height).toInt()
                        )
                        val stopPt = Point(
                            (maxOf(startNx, endNx).coerceIn(0f, 1f) * width).toInt(),
                            (maxOf(startNy, endNy).coerceIn(0f, 1f) * height).toInt()
                        )
                        val selection = page.selectContent(
                            SelectionBoundary(startPt),
                            SelectionBoundary(stopPt)
                        ) ?: return@use null
                        val contents = selection.selectedTextContents
                        val joined = contents
                            .map { it.text.trim() }
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        if (joined.isBlank()) return@use null
                        val boxes = contents.flatMap { content ->
                            content.bounds.take(48).mapNotNull { rect ->
                                val left = (rect.left / width).coerceIn(0f, 1f)
                                val top = (rect.top / height).coerceIn(0f, 1f)
                                val right = (rect.right / width).coerceIn(0f, 1f)
                                val bottom = (rect.bottom / height).coerceIn(0f, 1f)
                                if (right > left && bottom > top) PdfHitBox(left, top, right, bottom) else null
                            }
                        }
                        PdfTextSelectionResult(text = joined, boxes = boxes)
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun captureRegionScreenshot(
        context: Context,
        pageIndex: Int,
        startNx: Float,
        startNy: Float,
        endNx: Float,
        endNy: Float
    ): Result<String> = runCatching {
        check(!isClosed && pageIndex in 0 until pageCount) {
            "PDF renderer is closed or page index $pageIndex is out of bounds."
        }

        withContext(Dispatchers.IO) {
            mutex.withLock {
                check(!isClosed && pageIndex in 0 until pageCount) {
                    "PDF renderer is closed or page index $pageIndex is out of bounds."
                }

                pdfRenderer.openPage(pageIndex).use { page ->
                    val (targetW, targetH) = PdfViewportCachePolicy.computeTargetBitmapSize(
                        pageWidthPt = page.width,
                        pageHeightPt = page.height,
                        requestedWidthPx = PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX,
                        maxLongEdgePx = PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX
                    )
                    val fullBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    var croppedBitmap: Bitmap? = null
                    try {
                        fullBitmap.eraseColor(Color.WHITE)
                        page.render(fullBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val cropRect = PdfViewportCachePolicy.computeNormalizedCropRect(
                            startNx = startNx,
                            startNy = startNy,
                            endNx = endNx,
                            endNy = endNy,
                            bitmapWidth = fullBitmap.width,
                            bitmapHeight = fullBitmap.height
                        ) ?: throw IllegalArgumentException("Selection too small to snip.")

                        croppedBitmap = Bitmap.createBitmap(
                            fullBitmap,
                            cropRect[0],
                            cropRect[1],
                            cropRect[2],
                            cropRect[3]
                        )

                        val capturesDir = File(context.filesDir, "captures").apply {
                            if (!exists()) mkdirs()
                        }
                        val outFile = File(
                            capturesDir,
                            "pdf_snip_p${pageIndex + 1}_${System.currentTimeMillis()}.png"
                        )
                        FileOutputStream(outFile).use { fos ->
                            val compressed = croppedBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                            check(compressed) { "Failed to encode PDF region snip as PNG." }
                            fos.flush()
                        }
                        Uri.fromFile(outFile).toString()
                    } finally {
                        if (croppedBitmap != null && !croppedBitmap.isRecycled) {
                            croppedBitmap.recycle()
                        }
                        if (!fullBitmap.isRecycled) {
                            fullBitmap.recycle()
                        }
                    }
                }
            }
        }
    }

    suspend fun searchDocumentText(
        query: String,
        maxHits: Int = 200
    ): List<PdfSearchHit> {
        if (maxHits <= 0) return emptyList()
        return findWindow(query, PdfCursor(), maxHits).hits.map {
            PdfSearchHit(pageIndex = it.page, matchIndex = it.match,
                snippet = "Page ${it.page + 1} (match ${it.match + 1})")
        }
    }

    internal suspend fun findWindow(query: String, start: PdfCursor, limit: Int = 200): PdfWindow {
        val trimmedQuery = query.trim()
        if (isClosed || trimmedQuery.isEmpty() || !isNativeSearchSupported() ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM
        ) return PdfWindow(emptyList(), null, 0)
        return withContext(Dispatchers.IO) {
            searchWindow(pageCount, start, limit) { idx, offset, count ->
                mutex.withLock {
                    if (isClosed) throw kotlinx.coroutines.CancellationException("PDF closed")
                    pdfRenderer.openPage(idx).use { page ->
                        val width = page.width.toFloat()
                        val height = page.height.toFloat()
                        require(width > 0f && height > 0f)
                        val matches = page.searchText(trimmedQuery)
                        val end = offset + minOf(count, (matches.size - offset).coerceAtLeast(0))
                        (offset until end).map { index ->
                            val boxes = matches[index].bounds.take(32).mapNotNull { rect ->
                                val left = (rect.left / width).coerceIn(0f, 1f)
                                val top = (rect.top / height).coerceIn(0f, 1f)
                                val right = (rect.right / width).coerceIn(0f, 1f)
                                val bottom = (rect.bottom / height).coerceIn(0f, 1f)
                                if (right > left && bottom > top) PdfHitBox(left, top, right, bottom) else null
                            }
                            PdfLocatedHit(idx, index, boxes)
                        }
                    }
                }
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(cacheLock) {
            renderCache.clear()
            thumbnailCache.clear()
        }
        closePdfAfterRender(mutex) {
            aspectRatioCache.clear()
            runCatching { pdfRenderer.close() }
            runCatching { parcelFileDescriptor.close() }
        }
    }

    private fun computeSafeAspectRatio(width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return DEFAULT_ASPECT_RATIO
        val ratio = width.toFloat() / height.toFloat()
        return if (ratio.isFinite() && ratio > 0f) ratio else DEFAULT_ASPECT_RATIO
    }

    companion object {
        private const val DEFAULT_ASPECT_RATIO = 0.7727f
    }
}

internal data class PdfTextSelectionResult(
    val text: String,
    val boxes: List<PdfHitBox>
)
