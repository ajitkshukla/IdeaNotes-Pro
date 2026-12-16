package com.ideanotes.pro.pdf

internal data class PdfAnnotationEntry(
    val pageIndex: Int,
    val inkCount: Int,
    val highlightCount: Int,
    val noteCount: Int,
    val snippet: String?
)

private val whitespace = Regex("\\s+")

// Search the sidecar, independent of native PDF text extraction or the page renderer.
internal fun PdfDocumentAnnotations.annotationIndex(
    pageCount: Int,
    query: String
): List<PdfAnnotationEntry> {
    val term = query.trim().replace(whitespace, " ")
    val pageNumber = term.toIntOrNull()
    return (strokesByPage.keys + stickyNotesByPage.keys).sorted().mapNotNull { page ->
        if (page !in 0 until pageCount) return@mapNotNull null
        val marks = strokesByPage[page].orEmpty()
        val notes = stickyNotesByPage[page].orEmpty()
        if (marks.isEmpty() && notes.isEmpty()) return@mapNotNull null

        var preview: String? = null
        var matched = term.isEmpty() || pageNumber == page + 1
        for (note in notes) {
            val text = note.text.trim().replace(whitespace, " ")
            if (text.isBlank()) continue
            val offset = text.indexOf(term, ignoreCase = true)
            if (offset >= 0) {
                matched = true
                val start = (offset - 22).coerceAtLeast(0)
                preview = if (start == 0) text else "…" + text.substring(start)
                break
            }
            if (preview == null) preview = text
        }
        if (!matched) return@mapNotNull null
        val highlights = marks.count { it.isHighlighter }
        PdfAnnotationEntry(page, marks.size - highlights, highlights, notes.size, preview?.let {
            if (it.length > 120) it.take(119) + "…" else it
        })
    }
}
