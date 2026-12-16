package com.ideanotes.pro.ui

/** Transform a copy only. Switching back to lines always uses the current editable draft. */
internal object HandwritingReflow {
    private val item = Regex("""^(?:[-+*•‣▪◦–—☐☑✓]|\d+[.)]|[a-zA-Z][.)]|\[[ xX]])(?:\s|$)""")
    private val rule = Regex("""^(?:-{3,}|_{3,}|\*{3,})\s*$""")

    fun copy(draft: String, paragraphs: Boolean): String {
        // Do not send trailing whitespace to the editor's slash-command expansion.
        val source = draft.trimEnd()
        if (!paragraphs) return source
        return buildString(source.length) {
            var canContinue = false
            var fence = ""
            for ((index, line) in source.lineSequence().withIndex()) {
                val content = line.trimStart()
                val inside = fence.isNotEmpty()
                if (inside) {
                    if (content.startsWith(fence) && content.all { it == fence.first() || it.isWhitespace() }) {
                        fence = ""
                    }
                } else if (content.startsWith("```") || content.startsWith("~~~")) {
                    fence = content.takeWhile { it == content.first() }
                }
                val separate = inside || fence.isNotEmpty() || content.isEmpty() ||
                    line.startsWith("    ") || line.startsWith('\t') ||
                    content.startsWith('#') || content.startsWith('>') || '|' in content ||
                    rule.matches(content)
                val join = canContinue && !separate && !item.containsMatchIn(content)
                if (index > 0) append(if (join) " " else "\n")
                append(if (join) content else line)
                canContinue = !separate && !line.endsWith("  ") && !line.endsWith('\\') &&
                    !line.trimEnd().endsWith(':')
            }
        }
    }
}
