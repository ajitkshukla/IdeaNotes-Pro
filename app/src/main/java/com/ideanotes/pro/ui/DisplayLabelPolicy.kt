package com.ideanotes.pro.ui

/**
 * Formats singular/plural display counts and labels consistently across IdeaNotes Pro UI.
 */
object DisplayLabelPolicy {

    fun formatCount(count: Int, singular: String, plural: String = "${singular}s"): String {
        val unit = if (count == 1) singular else plural
        return "$count $unit"
    }

    fun formatLibrarySummary(noteCount: Int, folderCount: Int): String {
        val safeFolders = folderCount.coerceAtLeast(1)
        return "${formatCount(noteCount, "note")} · ${formatCount(safeFolders, "folder")}"
    }

    fun formatPdfLabel(displayName: String, pageCount: Int): String =
        "$displayName (${formatCount(pageCount, "page")})"

    fun formatGraphSummary(nodeCount: Int, edgeCount: Int): String =
        "${formatCount(nodeCount, "note")} · ${formatCount(edgeCount, "link")}"
}
