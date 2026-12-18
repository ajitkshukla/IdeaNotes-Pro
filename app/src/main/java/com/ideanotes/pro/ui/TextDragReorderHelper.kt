package com.ideanotes.pro.ui

data class TextMoveResult(
    val text: String,
    val newSelectionStart: Int,
    val newSelectionEnd: Int
)

/**
 * Pure-Kotlin drag-to-reorder helper for moving a selected range of text to a new
 * character offset while preserving clean spacing and keeping the moved range selected.
 */
object TextDragReorderHelper {

    private val NO_SPACE_BEFORE_CHARS = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}')
    private val NO_SPACE_AFTER_CHARS = setOf('(', '[', '{')

    // Snapping to token edges prevents a pen drop from splitting a word or emoji.
    private fun tokenAt(text: String, index: Int): IntRange? {
        if (index !in text.indices || text[index].isWhitespace()) return null
        var first = index
        var end = index + 1
        while (first > 0 && !text[first - 1].isWhitespace()) first--
        while (end < text.length && !text[end].isWhitespace()) end++
        return first until end
    }

    // A whitespace token can span several visual lines or an entire sentence.
    // Require explicit selection when a single word cannot be identified safely.
    fun wordAt(text: String, index: Int, lineStart: Int = 0, lineEnd: Int = text.length): IntRange? {
        val range = tokenAt(text, index) ?: return null
        if (range.first < lineStart || range.last >= lineEnd) return null
        var position = range.first
        while (position <= range.last) {
            val code = text.codePointAt(position)
            when (Character.UnicodeScript.of(code)) {
                Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
                Character.UnicodeScript.KATAKANA, Character.UnicodeScript.THAI,
                Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
                Character.UnicodeScript.MYANMAR -> return null
                else -> position += Character.charCount(code)
            }
        }
        return range
    }

    // Math inserts ordinary body text, often with spaces around each operator.
    // Group numeric expressions only for Move. Scratch must keep its single-word limit.
    private val mathToken = Regex(
        """(?:[0-9]+(?:\.[0-9]+)?|\.[0-9]+)(?:[eE][+-]?[0-9]+)?|\b(?:sqrt|cbrt|abs|sin|cos|tan|log|ln|pi|e)\b|π|[()!%+*/^=×÷−-]"""
    )

    private fun calculationAt(text: String, index: Int): IntRange? {
        if (index !in text.indices) return null
        // Keep pointer moves bounded even for a long note. The evaluator caps input at 2048.
        var left = index
        var right = index + 1
        while (left > 0 && index - left < 2112 && text[left - 1] != '\n') left--
        while (right < text.length && right - index < 2112 && text[right] != '\n') right++
        val line = text.substring(left, right)
        if (line.none { it.isDigit() } || line.none { it in "+*/^=×÷−-" }) return null
        val hit = index - left
        var start = 0
        var end = 0
        var hasOperator = false
        var hasValue = false
        var endsValue = false
        var solved = false
        fun match(): IntRange? {
            if (!hasOperator || !hasValue || !endsValue || hit !in start until end) return null
            if (left + start > 0 && !text[left + start - 1].isWhitespace()) return null
            if (left + end < text.length && !text[left + end].isWhitespace() &&
                text[left + end] !in ".,;:!?") return null
            return (left + start) until (left + end)
        }
        for (part in mathToken.findAll(line)) {
            val at = part.range.first
            val token = part.value
            val value = token.first().isDigit() || token.first() == '.' || token == "pi" || token == "e" || token == "π"
            val operator = token.first() in "+*/^=×÷−-"
            if ((end until at).any { !line[it].isWhitespace() } ||
                (endsValue && (value || solved))
            ) {
                match()?.let { return it }
                if (hit < at) return null
                start = at
                hasValue = false
                hasOperator = false
                solved = false
            }
            if (operator && hasValue) hasOperator = true
            if (token == "=") solved = true
            hasValue = hasValue || value
            endsValue = value || token == ")" || token == "!" || token == "%"
            end = part.range.last + 1
        }
        return match()
    }

    fun dragRangeAt(text: String, index: Int, lineStart: Int, lineEnd: Int): IntRange? =
        calculationAt(text, index) ?: wordAt(text, index, lineStart, lineEnd)

    fun wordDrop(text: String, offset: Int): Int {
        val at = offset.coerceIn(0, text.length)
        val range = calculationAt(text, at) ?: tokenAt(text, at) ?: return at
        return if (at - range.first < range.last + 1 - at) range.first else range.last + 1
    }

    fun moveSelectedRange(
        text: String,
        selStart: Int,
        selEnd: Int,
        targetOffset: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val rawTarget = targetOffset.coerceIn(0, text.length)

        if (start == end || rawTarget in start..end) {
            return TextMoveResult(text, start, end)
        }

        val selected = text.substring(start, end)
        var remaining = text.removeRange(start, end)
        var adjustedTarget = if (rawTarget > end) rawTarget - (end - start) else rawTarget

        val isInlineSelection = !selected.first().isWhitespace() &&
            !selected.last().isWhitespace() &&
            !selected.contains('\n')

        // Clean up leftover whitespace at the removal site
        if (start > 0 && start < remaining.length &&
            remaining[start - 1] == ' ' && remaining[start] == ' '
        ) {
            // Collapse double space "  " to a single space " "
            remaining = remaining.removeRange(start, start + 1)
            if (adjustedTarget > start) {
                adjustedTarget -= 1
            }
        } else if (isInlineSelection) {
            when {
                // Removed an inline word from the start of text or start of a line
                (start == 0 || remaining[start - 1] == '\n') &&
                    start < remaining.length && remaining[start] == ' ' -> {
                    remaining = remaining.removeRange(start, start + 1)
                    if (adjustedTarget > start) {
                        adjustedTarget -= 1
                    }
                }
                // Removed an inline word from the end of text or end of a line
                start > 0 && remaining[start - 1] == ' ' &&
                    (start == remaining.length || remaining[start] == '\n') -> {
                    remaining = remaining.removeRange(start - 1, start)
                    if (adjustedTarget > start - 1) {
                        adjustedTarget -= 1
                    }
                }
            }
        }

        adjustedTarget = adjustedTarget.coerceIn(0, remaining.length)
        val before = remaining.substring(0, adjustedTarget)
        val after = remaining.substring(adjustedTarget)

        val startsWithWhitespace = selected.first().isWhitespace()
        val endsWithWhitespace = selected.last().isWhitespace()

        val needLeadingSpace = !startsWithWhitespace &&
            before.isNotEmpty() &&
            !before.last().isWhitespace() &&
            before.last() !in NO_SPACE_AFTER_CHARS

        val needTrailingSpace = !endsWithWhitespace &&
            after.isNotEmpty() &&
            !after.first().isWhitespace() &&
            after.first() !in NO_SPACE_BEFORE_CHARS

        val prefix = if (needLeadingSpace) " " else ""
        val suffix = if (needTrailingSpace) " " else ""

        val newText = before + prefix + selected + suffix + after
        val insertedStart = before.length + prefix.length
        val insertedEnd = insertedStart + selected.length
        return TextMoveResult(newText, insertedStart, insertedEnd)
    }

    fun moveSelectedWordLeft(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (start == end || start == 0) {
            return TextMoveResult(text, start, end)
        }

        var i = start
        while (i > 0 && text[i - 1] != '\n' && text[i - 1].isWhitespace()) {
            i--
        }
        val prevWordEnd = i
        while (i > 0 && text[i - 1] != '\n' && !text[i - 1].isWhitespace()) {
            i--
        }
        if (i == prevWordEnd) {
            return TextMoveResult(text, start, end)
        }

        return moveSelectedRange(text, start, end, i)
    }

    fun moveSelectedWordRight(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (start == end || end >= text.length) {
            return TextMoveResult(text, start, end)
        }

        var i = end
        while (i < text.length && text[i] != '\n' && text[i].isWhitespace()) {
            i++
        }
        val nextWordStart = i
        while (i < text.length && text[i] != '\n' && !text[i].isWhitespace()) {
            i++
        }
        if (i == nextWordStart) {
            return TextMoveResult(text, start, end)
        }

        return moveSelectedRange(text, start, end, i)
    }

    fun moveSelectedTextUpOneLine(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (start == end) {
            return TextMoveResult(text, start, end)
        }

        val currLineStart = if (start == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', start - 1)
            if (prevNewline == -1) 0 else prevNewline + 1
        }
        if (currLineStart == 0) {
            return TextMoveResult(text, start, end)
        }

        val col = start - currLineStart
        val prevLineEnd = currLineStart - 1
        val prevLineStart = if (prevLineEnd == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', prevLineEnd - 1)
            if (prevNewline == -1) 0 else prevNewline + 1
        }

        val targetOffset = (prevLineStart + col).coerceAtMost(prevLineEnd)
        return moveSelectedRange(text, start, end, targetOffset)
    }

    fun moveSelectedTextDownOneLine(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (start == end) {
            return TextMoveResult(text, start, end)
        }

        val currLineEnd = text.indexOf('\n', end)
        if (currLineEnd == -1) {
            return TextMoveResult(text, start, end)
        }

        val currLineStart = if (start == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', start - 1)
            if (prevNewline == -1) 0 else prevNewline + 1
        }
        val col = start - currLineStart
        val nextLineStart = currLineEnd + 1
        val nextNewline = text.indexOf('\n', nextLineStart)
        val nextLineEnd = if (nextNewline == -1) text.length else nextNewline

        val targetOffset = (nextLineStart + col).coerceAtMost(nextLineEnd)
        return moveSelectedRange(text, start, end, targetOffset)
    }

    fun moveSelectedLinesUp(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (text.isEmpty()) {
            return TextMoveResult(text, start, end)
        }

        val (blockStart, blockEnd) = findLineBlockBounds(text, start, end)
        if (blockStart == 0) {
            return TextMoveResult(text, start, end)
        }

        val prevLineEnd = blockStart - 1
        val prevLineStart = if (prevLineEnd == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', prevLineEnd - 1)
            if (prevNewline == -1) 0 else prevNewline + 1
        }

        val before = text.substring(0, prevLineStart)
        val prevLine = text.substring(prevLineStart, prevLineEnd)
        val selectedBlock = text.substring(blockStart, blockEnd)
        val after = text.substring(blockEnd)

        val newText = before + selectedBlock + "\n" + prevLine + after
        val shift = blockStart - prevLineStart
        val newStart = (start - shift).coerceIn(0, newText.length)
        val newEnd = (end - shift).coerceIn(0, newText.length)
        return TextMoveResult(newText, newStart, newEnd)
    }

    fun moveSelectedLinesDown(
        text: String,
        selStart: Int,
        selEnd: Int
    ): TextMoveResult {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (text.isEmpty()) {
            return TextMoveResult(text, start, end)
        }

        val (blockStart, blockEnd) = findLineBlockBounds(text, start, end)
        if (blockEnd >= text.length || (blockEnd == text.length - 1 && text.last() == '\n')) {
            return TextMoveResult(text, start, end)
        }

        val nextLineStart = blockEnd + 1
        val nextNewline = text.indexOf('\n', nextLineStart)
        val nextLineEnd = if (nextNewline == -1) text.length else nextNewline

        val before = text.substring(0, blockStart)
        val selectedBlock = text.substring(blockStart, blockEnd)
        val nextLine = text.substring(nextLineStart, nextLineEnd)
        val after = text.substring(nextLineEnd)

        val newText = before + nextLine + "\n" + selectedBlock + after
        val shift = nextLine.length + 1
        val newStart = (start + shift).coerceIn(0, newText.length)
        val newEnd = (end + shift).coerceIn(0, newText.length)
        return TextMoveResult(newText, newStart, newEnd)
    }

    private fun findLineBlockBounds(text: String, start: Int, end: Int): Pair<Int, Int> {
        val blockStart = if (start == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', start - 1)
            if (prevNewline == -1) 0 else prevNewline + 1
        }
        val effectiveEnd = if (end > start && text[end - 1] == '\n') end - 1 else end
        val nextNewline = text.indexOf('\n', effectiveEnd)
        val blockEnd = if (nextNewline == -1) text.length else nextNewline
        return blockStart to blockEnd
    }
}
