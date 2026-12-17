package com.ideanotes.pro.data

import com.ideanotes.pro.knowledge.repairWikiTargets
import java.util.Locale

/** Validate both sides against the same snapshot used for the body edits. */
internal class WikiRename(
    notes: List<NoteSummary>, id: Long, expectedTitle: String, newTitle: String
) {
    private val old = expectedTitle.trim()
    val title = newTitle.trim()

    init {
        require(notes.singleOrNull { it.id == id }?.title == expectedTitle) {
            "The note changed. Reopen it and try again."
        }
        for (raw in listOf(expectedTitle, newTitle)) {
            require(raw.isNotBlank() && raw.none { it in "[]|`\r\n" }) {
                "Use a nonempty single-line title without brackets, backticks or a vertical bar."
            }
        }
        val keys = setOf(old.lowercase(Locale.ROOT), title.lowercase(Locale.ROOT))
        require(notes.none { it.id != id && it.title.trim().lowercase(Locale.ROOT) in keys }) {
            "Both the original and new title must be unique."
        }
    }

    fun repair(body: String): String = repairWikiTargets(body, old, title)
}
