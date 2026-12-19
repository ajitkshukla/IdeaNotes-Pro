package com.ideanotes.pro.ui

data class TextEditResult(
    val text: String,
    val cursor: Int
)

/**
 * Pure-Kotlin text formatting and pen-shortcut editing helpers so indentation,
 * bullets, numbering, checklists, scribble-to-erase, and in-between word insertion
 * are 100% deterministic and unit-tested.
 */
object TextFormattingHelper {

    fun indentLines(text: String, selStart: Int, selEnd: Int, spaces: Int = 4): TextEditResult {
        val safeSpaces = spaces.coerceAtLeast(0)
        val indent = " ".repeat(safeSpaces)
        return transformSelectedLines(text, selStart, selEnd) { _, line -> indent + line }
    }

    fun outdentLines(text: String, selStart: Int, selEnd: Int, spaces: Int = 4): TextEditResult {
        return transformSelectedLines(text, selStart, selEnd) { _, line ->
            when {
                line.startsWith("\t") -> line.drop(1)
                else -> {
                    var remove = 0
                    while (remove < spaces && remove < line.length && line[remove] == ' ') {
                        remove++
                    }
                    line.drop(remove)
                }
            }
        }
    }

    fun toggleBulletList(text: String, selStart: Int, selEnd: Int): TextEditResult {
        val bulletPrefix = "• "
        return transformSelectedLines(text, selStart, selEnd) { _, line ->
            val leadingSpaces = line.takeWhile { it == ' ' }
            val trimmed = line.drop(leadingSpaces.length)
            if (trimmed.startsWith(bulletPrefix)) {
                leadingSpaces + trimmed.removePrefix(bulletPrefix)
            } else {
                leadingSpaces + bulletPrefix + stripListPrefix(trimmed)
            }
        }
    }

    fun toggleNumberedList(text: String, selStart: Int, selEnd: Int): TextEditResult {
        val numberedRegex = Regex("^\\d+\\.\\s+")
        return transformSelectedLines(text, selStart, selEnd) { index, line ->
            val leadingSpaces = line.takeWhile { it == ' ' }
            val trimmed = line.drop(leadingSpaces.length)
            if (numberedRegex.containsMatchIn(trimmed)) {
                leadingSpaces + trimmed.replaceFirst(numberedRegex, "")
            } else {
                leadingSpaces + "${index + 1}. " + stripListPrefix(trimmed)
            }
        }
    }

    fun toggleChecklist(text: String, selStart: Int, selEnd: Int): TextEditResult {
        return transformSelectedLines(text, selStart, selEnd) { _, line ->
            val leadingSpaces = line.takeWhile { it == ' ' }
            val trimmed = line.drop(leadingSpaces.length)
            when {
                trimmed.startsWith("☐ ") -> leadingSpaces + "☑ " + trimmed.removePrefix("☐ ")
                trimmed.startsWith("☑ ") -> leadingSpaces + trimmed.removePrefix("☑ ")
                else -> leadingSpaces + "☐ " + stripListPrefix(trimmed)
            }
        }
    }

    fun insertSpaceAt(text: String, offset: Int): TextEditResult {
        val safe = offset.coerceIn(0, text.length)
        val updated = text.substring(0, safe) + " " + text.substring(safe)
        return TextEditResult(updated, safe + 1)
    }

    fun insertNewLineAt(text: String, offset: Int): TextEditResult {
        val safe = offset.coerceIn(0, text.length)
        val updated = text.substring(0, safe) + "\n" + text.substring(safe)
        return TextEditResult(updated, safe + 1)
    }

    /**
     * Inserts words at [offset] (e.g., between two existing words using the `^` caret pen shortcut),
     * automatically ensuring single-space separation on both sides when needed.
     */
    fun insertWordsAt(text: String, offset: Int, words: String): TextEditResult {
        val clean = words.trim()
        if (clean.isEmpty()) return TextEditResult(text, offset.coerceIn(0, text.length))

        val safe = offset.coerceIn(0, text.length)
        val before = text.substring(0, safe)
        val after = text.substring(safe)

        val needLeadingSpace = before.isNotEmpty() && !before.last().isWhitespace()
        val needTrailingSpace = after.isNotEmpty() && !after.first().isWhitespace()

        val prefix = if (needLeadingSpace) " " else ""
        val suffix = if (needTrailingSpace) " " else ""
        val updated = before + prefix + clean + suffix + after
        val newCursor = before.length + prefix.length + clean.length
        return TextEditResult(updated, newCursor)
    }

    /**
     * Expands [startOffset]..[endOffset] to whole word boundaries and removes those words
     * cleanly (used by scribble-to-erase over typed text).
     */
    fun eraseWordRange(text: String, startOffset: Int, endOffset: Int): TextEditResult {
        if (text.isEmpty()) return TextEditResult(text, 0)
        var s = minOf(startOffset, endOffset).coerceIn(0, text.length)
        var e = maxOf(startOffset, endOffset).coerceIn(0, text.length)

        if (s == e && s < text.length && text[s] == '\n' && s > 0) {
            s = (s - 1).coerceAtLeast(0)
        } else if (s == e && s < text.length) {
            e = (s + 1).coerceAtMost(text.length)
        } else if (s == e && s > 0) {
            s = (s - 1).coerceAtLeast(0)
        }

        // Expand left to start of word
        while (s > 0 && !text[s - 1].isWhitespace()) {
            s--
        }
        // Expand right to end of word
        while (e < text.length && !text[e].isWhitespace()) {
            e++
        }
        // Consume one trailing or leading space so we don't leave double spaces
        if (e < text.length && text[e] == ' ') {
            e++
        } else if (s > 0 && text[s - 1] == ' ') {
            s--
        }

        val updated = text.removeRange(s, e)
        return TextEditResult(updated, s.coerceIn(0, updated.length))
    }

    // Cursor offsets in whitespace can expand to both neighbouring words.
    // Score visible glyphs instead, in visual X coordinates (also valid for RTL).
    // If two or more words are heavily scribbled across, delete the full span of those words.
    fun eraseScribbledWord(
        text: String, lineStart: Int, lineEnd: Int, left: Float, right: Float,
        glyph: (Int) -> Pair<Float, Float>
    ): TextEditResult? {
        if (lineStart !in 0..text.length || lineEnd !in lineStart..text.length ||
            !left.isFinite() || !right.isFinite() || right < left
        ) return null

        val heavyWords = ArrayList<IntRange>()
        var best = 0f
        var target = -1
        var cursor = lineStart
        while (cursor < lineEnd) {
            while (cursor < lineEnd && text[cursor].isWhitespace()) cursor++
            if (cursor >= lineEnd) break
            val tokenStart = cursor
            var tokenOverlap = 0f
            var tokenWidth = 0f
            var tokenFirstHit = -1
            while (cursor < lineEnd && !text[cursor].isWhitespace()) {
                val (x0, x1) = glyph(cursor)
                if (x1 > x0) {
                    tokenWidth += (x1 - x0)
                    val charOverlap = if (left == right && left >= x0 && left < x1) 1f
                        else (minOf(x1, right) - maxOf(x0, left)).coerceAtLeast(0f)
                    if (charOverlap > 0f && tokenFirstHit == -1) {
                        tokenFirstHit = cursor
                    }
                    tokenOverlap += charOverlap
                }
                cursor++
            }
            if (tokenOverlap > best) {
                best = tokenOverlap
                target = if (tokenFirstHit != -1) tokenFirstHit else tokenStart
            }
            if (left != right && tokenWidth > 0f) {
                val coverage = tokenOverlap / tokenWidth
                if (coverage >= 0.55f || (tokenOverlap >= 18f && coverage >= 0.5f)) {
                    val wordRange = TextDragReorderHelper.wordAt(
                        text,
                        if (tokenFirstHit != -1) tokenFirstHit else tokenStart,
                        lineStart,
                        lineEnd
                    )
                    if (wordRange != null) heavyWords.add(wordRange)
                }
            }
        }

        if (heavyWords.size >= 2) {
            val first = heavyWords.minOf { it.first }
            val last = heavyWords.maxOf { it.last }
            return eraseWordRange(text, first, last + 1)
        }
        val word = TextDragReorderHelper.wordAt(text, target, lineStart, lineEnd) ?: return null
        return eraseWordRange(text, word.first, word.last + 1)
    }

    /**
     * Erases scribbled word(s) inside a floating text box using normalized [0..1] card coordinates.
     * Returns updated box text, or null if no word overlapped the scribble.
     */
    fun eraseScribbledTextInBox(
        boxText: String,
        normMinX: Float,
        normMaxX: Float,
        normCenterY: Float
    ): String? {
        if (boxText.isBlank() || !normMinX.isFinite() || !normMaxX.isFinite() || !normCenterY.isFinite()) {
            return null
        }
        val left = minOf(normMinX, normMaxX).coerceIn(0f, 1f)
        val right = maxOf(normMinX, normMaxX).coerceIn(0f, 1f)
        val centerY = normCenterY.coerceIn(0f, 1f)

        val lines = boxText.split('\n')
        if (lines.isEmpty()) return null
        val lineIdx = (centerY * lines.size).toInt().coerceIn(0, lines.lastIndex)

        var lineStart = 0
        for (i in 0 until lineIdx) {
            lineStart += lines[i].length + 1
        }
        val line = lines[lineIdx]
        if (line.isBlank()) return null
        val lineEnd = lineStart + line.length
        val charStep = 1f / maxOf(line.length, 1).toFloat()

        val edited = eraseScribbledWord(boxText, lineStart, lineEnd, left, right) { idx ->
            val rel = (idx - lineStart).coerceAtLeast(0)
            (rel * charStep) to ((rel + 1) * charStep)
        } ?: return null
        return edited.text.takeIf { it != boxText }
    }

    private fun stripListPrefix(trimmed: String): String {
        return when {
            trimmed.startsWith("• ") -> trimmed.removePrefix("• ")
            trimmed.startsWith("☐ ") -> trimmed.removePrefix("☐ ")
            trimmed.startsWith("☑ ") -> trimmed.removePrefix("☑ ")
            else -> trimmed.replaceFirst(Regex("^\\d+\\.\\s+"), "")
        }
    }

    private fun transformSelectedLines(
        text: String,
        selStart: Int,
        selEnd: Int,
        transform: (lineIndex: Int, line: String) -> String
    ): TextEditResult {
        val rawStart = minOf(selStart, selEnd).coerceIn(0, text.length)
        var rawEnd = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (rawEnd > rawStart && text[rawEnd - 1] == '\n') {
            rawEnd -= 1
        }

        val blockStart = text.lastIndexOf('\n', (rawStart - 1).coerceAtLeast(0))
            .let { if (it == -1 || rawStart == 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', rawEnd)
            .let { if (it == -1) text.length else it }

        val block = text.substring(blockStart, blockEnd)
        val lines = block.split('\n')
        val transformed = lines.mapIndexed(transform).joinToString("\n")

        val updated = text.substring(0, blockStart) + transformed + text.substring(blockEnd)
        val newCursor = (blockStart + transformed.length).coerceIn(0, updated.length)
        return TextEditResult(updated, newCursor)
    }
}
