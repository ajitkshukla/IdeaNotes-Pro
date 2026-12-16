package com.ideanotes.pro.pdf

/** Never turn invalid input such as "-2" into a different valid page. */
internal fun pdfPageTarget(input: String, pageCount: Int): Int? {
    val digits = input.trim()
    if (!digits.all { it.isDigit() }) return null
    return digits.toIntOrNull()?.takeIf { it in 1..pageCount }?.minus(1)
}

/** Only explicit Delete may remove an existing annotation. */
internal fun pdfNoteText(input: String): String? = input.trim().takeIf { it.isNotEmpty() }
