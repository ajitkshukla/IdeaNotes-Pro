package com.ideanotes.pro.ai

// A failed copy leaves the previous clipboard item available for accidental pasting.
internal fun prepareWebAiPrompt(payload: String?, copy: (String) -> Boolean): Boolean =
    payload.isNullOrBlank() || copy(payload)

internal const val MAX_WEB_PROMPT = 12000

internal fun accountPrompt(question: String, title: String, body: String, includeNote: Boolean): String {
    val task = question.trim()
    if (!includeNote) return task
    val note = listOf(title.trim(), body.trim()).filter { it.isNotEmpty() }.joinToString("\n")
    return listOf(task, if (note.isEmpty()) "" else "Note text:\n$note")
        .filter { it.isNotEmpty() }.joinToString("\n\n")
}

internal fun useAccountByDefault(localSelected: Boolean, cloudConfigured: Boolean): Boolean =
    !localSelected && !cloudConfigured
