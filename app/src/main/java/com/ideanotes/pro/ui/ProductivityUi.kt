package com.ideanotes.pro.ui

import com.ideanotes.pro.extensions.CustomTemplateExtension

// Keep groups of four balanced at tablet, split-window and large text sizes.
internal fun gridColumns(widthDp: Float, fontScale: Float, minCellDp: Int): Int {
    val minimum = minCellDp * fontScale.coerceAtLeast(1f)
    return when {
        widthDp >= 4 * minimum + 24 -> 4
        widthDp >= 2 * minimum + 8 -> 2
        else -> 1
    }
}

internal fun matchingTemplates(
    templates: List<CustomTemplateExtension>,
    query: String
): List<CustomTemplateExtension> {
    val term = query.trim()
    if (term.isEmpty()) return templates
    return templates.filter {
        it.name.contains(term, ignoreCase = true) || it.slashCommand.contains(term, ignoreCase = true)
    }
}
