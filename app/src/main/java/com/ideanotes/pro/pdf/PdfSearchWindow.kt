package com.ideanotes.pro.pdf

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield

internal data class PdfCursor(val page: Int = 0, val match: Int = 0)
internal data class PdfHitBox(val left: Float, val top: Float, val right: Float, val bottom: Float)
internal data class PdfLocatedHit(val page: Int, val match: Int, val boxes: List<PdfHitBox>)
internal data class PdfWindow(val hits: List<PdfLocatedHit>, val next: PdfCursor?, val failures: Int)

// Look ahead by one to resume on the first unseen match, even on a dense page.
internal suspend fun searchWindow(
    pageCount: Int, start: PdfCursor, limit: Int = 200,
    read: suspend (Int, Int, Int) -> List<PdfLocatedHit>
): PdfWindow {
    if (limit <= 0 || start.page !in 0 until pageCount || start.match < 0)
        return PdfWindow(emptyList(), null, 0)
    val hits = ArrayList<PdfLocatedHit>()
    var failures = 0
    for (page in start.page until pageCount) {
        yield()
        val offset = if (page == start.page) start.match else 0
        val remaining = limit - hits.size
        val batch = try {
            read(page, offset, if (remaining == Int.MAX_VALUE) remaining else remaining + 1)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            failures++
            continue
        }
        currentCoroutineContext().ensureActive()
        for (hit in batch) {
            if (hits.size == limit) return PdfWindow(hits, PdfCursor(hit.page, hit.match), failures)
            hits.add(hit)
        }
    }
    return PdfWindow(hits, null, failures)
}

internal fun pdfCanGoPrevious(
    hasSearched: Boolean, searching: Boolean, window: PdfWindow, cursorCount: Int, activeIndex: Int
): Boolean = hasSearched && !searching && (cursorCount > 1 ||
    (window.hits.isNotEmpty() && (activeIndex > 0 || window.next == null)))
