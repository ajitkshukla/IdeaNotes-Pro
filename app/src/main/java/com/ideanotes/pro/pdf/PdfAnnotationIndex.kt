package com.ideanotes.pro.pdf

internal data class PdfAnnotationEntry(
    val pageIndex: Int,
    val inkCount: Int,
    val highlightCount: Int,
    val noteCount: Int,
    val snippet: String?,
    val matchedNotes: Int = 0
)

internal enum class AnnotationKind { ALL, INK, HIGHLIGHTS, NOTES }

private val exactPage = Regex("#[0-9]+")
private fun annotationSnippet(text: String, offset: Int): String {
    if (text.length <= 120) return text
    var start = (offset - 22).coerceAtLeast(0)
    if (start > 0 && text[start].isLowSurrogate()) start--
    val prefix = if (start > 0) "…" else ""
    val available = 120 - prefix.length
    if (text.length - start <= available) return prefix + text.substring(start)
    var end = start + available - 1
    if (text[end - 1].isHighSurrogate()) end--
    return prefix + text.substring(start, end) + "…"
}

private val whitespace = Regex("\\s+")

// Search the sidecar, independent of native PDF text extraction or the page renderer.
internal fun PdfDocumentAnnotations.annotationIndex(
    pageCount: Int,
    query: String,
    kind: AnnotationKind = AnnotationKind.ALL,
    checkActive: () -> Unit = {}
): List<PdfAnnotationEntry> {
    val term = query.trim().replace(whitespace, " ")
    checkActive()
    val exact = exactPage.matches(term)
    val pageNumber = if (exact) term.drop(1).toIntOrNull() else term.toIntOrNull()
    if (exact && (pageNumber == null || pageNumber !in 1..pageCount)) return emptyList()
    val searchText = !exact && term.isNotEmpty()
    val pages = if (exact) listOf(requireNotNull(pageNumber) - 1)
        else (strokesByPage.keys + stickyNotesByPage.keys).sorted()
    return pages.mapNotNull { page ->
        checkActive()
        if (page !in 0 until pageCount) return@mapNotNull null
        val marks = strokesByPage[page].orEmpty()
        val notes = stickyNotesByPage[page].orEmpty()
        if (marks.isEmpty() && notes.isEmpty()) return@mapNotNull null
        val highlights = marks.count { it.isHighlighter }
        val ink = marks.size - highlights
        val eligible = when (kind) {
            AnnotationKind.ALL -> true
            AnnotationKind.INK -> ink > 0
            AnnotationKind.HIGHLIGHTS -> highlights > 0
            AnnotationKind.NOTES -> notes.isNotEmpty()
        }
        if (!eligible) return@mapNotNull null
        var preview: String? = null
        var matchedNotes = 0
        for (note in notes) {
            checkActive()
            val text = note.text.trim().replace(whitespace, " ")
            if (text.isBlank()) continue
            if (!searchText) {
                preview = annotationSnippet(text, 0)
                break
            }
            val offset = text.indexOf(term, ignoreCase = true)
            if (offset >= 0) {
                if (matchedNotes == 0) preview = annotationSnippet(text, offset)
                matchedNotes++
            } else if (preview == null && pageNumber == page + 1) {
                preview = annotationSnippet(text, 0)
            }
        }
        if (searchText && pageNumber != page + 1 && matchedNotes == 0) return@mapNotNull null
        PdfAnnotationEntry(page, ink, highlights, notes.size, preview, matchedNotes)
    }
}
