package com.ideanotes.pro.ui

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.knowledge.WIKI_LINK_REGEX
import com.ideanotes.pro.knowledge.extractTags
import com.ideanotes.pro.knowledge.proseOnly
import com.ideanotes.pro.knowledge.wikiLinksIn

private val openTask = Regex("""(?m)^[ \t]*[-*+][ \t]+\[ ][ \t]+\S""")

private data class Clause(val field: String, val value: String, val excluded: Boolean) {
    fun matches(note: NoteEntity): Boolean = excluded != when (field) {
        "title" -> note.title.contains(value, true)
        "body" -> note.body.contains(value, true)
        "folder" -> if (value.length > 2 && value.endsWith("/*")) {
            val root = value.dropLast(2)
            note.folder.equals(root, true) || note.folder.startsWith("$root/", true)
        } else note.folder.equals(value, true)
        "tag" -> extractTags(note.body).any { it.equals("#" + value.removePrefix("#"), true) }
        "link" -> wikiLinksIn(note.body).any { it.target.equals(value, true) }
        "is" -> if (value.equals("untitled", true)) {
            note.title.isBlank() || note.title.trim().equals("Untitled", true)
        } else note.isPinned
        "has" -> when (value.lowercase()) {
            "ink" -> StrokeJsonCodec.decode(note.inkStrokesJson).isNotEmpty()
            "link" -> wikiLinksIn(note.body).any()
            "tag" -> extractTags(note.body).isNotEmpty()
            else -> openTask.containsMatchIn(proseOnly(note.body))
        }
        else -> note.title.contains(value, true) || note.body.contains(value, true)
    }
}

internal class LibraryQuery(query: String) {
    // Scan once. Quoted phrases can follow a field prefix or be literal text.
    private val clauses = buildList {
        var i = 0
        while (i < query.length) {
            if (query[i].isWhitespace()) { i++; continue }
            val start = i
            var quoted = false
            while (i < query.length && (quoted || !query[i].isWhitespace())) {
                if (query[i] == '"') quoted = !quoted
                i++
            }
            val token = query.substring(start, i)
            val exclude = token.startsWith('-') && token.length > 1 &&
                (token[1].isLetter() || token[1] == '"')
            val raw = if (exclude) token.drop(1) else token
            val field = raw.substringBefore(':', "").lowercase()
            val arg = raw.substringAfter(':', "").removeSurrounding("\"")
            val known = when (field) {
                "title", "body", "tag", "folder", "link" -> true
                "is" -> arg.lowercase() in setOf("pinned", "untitled")
                "has" -> arg.lowercase() in setOf("ink", "task", "link", "tag")
                else -> false
            }
            val clause = if (known && arg.isNotBlank()) Clause(field, arg, exclude)
                else Clause("", raw.removeSurrounding("\""), exclude)
            if (clause.value.isNotEmpty()) add(clause)
        }
    }.distinct()

    fun matches(note: NoteEntity) = clauses.all { it.matches(note) }
    val excerptTerms = clauses.filter { !it.excluded && it.field !in setOf("folder", "title", "is", "has") }
        .map { it.value }
}

internal fun unlinkedMention(body: String, title: String): Int {
    val term = title.trim()
    if (term.isEmpty()) return -1
    val prose = proseOnly(body)
    fun word(c: Char) = c.isLetterOrDigit() || c == '_'
    fun inRange(start: Int, end: Int): Int {
        var from = start
        while (from <= end - term.length) {
            val at = prose.regionMatchBefore(term, from, end)
            if (at < 0 || at > end - term.length) return -1
            val after = at + term.length
            if (body.regionMatches(at, term, 0, term.length, true) &&
                (at == 0 || !word(term.first()) || !word(body[at - 1])) &&
                (after == body.length || !word(term.last()) || !word(body[after]))) return at
            from = at + 1
        }
        return -1
    }
    var start = 0
    for (match in WIKI_LINK_REGEX.findAll(prose)) {
        val found = inRange(start, match.range.first)
        if (found >= 0) return found
        start = match.range.last + 1
    }
    return inRange(start, body.length)
}

private fun String.regionMatchBefore(term: String, from: Int, end: Int): Int {
    for (i in from..(end - term.length)) if (regionMatches(i, term, 0, term.length, true)) return i
    return -1
}
