package com.ideanotes.pro.ui

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.extractTags

private val whitespace = Regex("\\s+")

internal class NoteSearch(query: String, private val folder: String, private val tag: String?) {
    private val parsed = LibraryQuery(query)

    fun matches(note: NoteEntity): Boolean =
        (folder == "All" || note.folder.equals(folder, true)) &&
            parsed.matches(note) &&
            (tag == null || extractTags(note.body).any { it.equals(tag, true) })

    // Only build excerpts for visible rows. Avoid copying a long note to flatten line breaks.
    fun preview(body: String): String {
        val match = parsed.excerptTerms.firstNotNullOfOrNull { term ->
            body.indexOf(term, ignoreCase = true).takeIf { it >= 0 }
        } ?: 0
        return excerptAt(body, match)
    }

    fun excerptAt(body: String, match: Int): String {
        var start = (match - 12).coerceAtLeast(0)
        if (start > 0 && body[start].isLowSurrogate()) start--
        var end = (start + 144).coerceAtMost(body.length)
        if (end < body.length && body[end].isLowSurrogate()) end--
        val excerpt = body.substring(start, end).trim().replace(whitespace, " ")
        return when {
            body.isBlank() -> "Handwriting or media"
            start > 0 -> "…$excerpt"
            else -> excerpt
        }
    }
}
