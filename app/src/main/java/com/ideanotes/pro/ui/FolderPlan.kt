package com.ideanotes.pro.ui

import com.ideanotes.pro.data.NoteSummary
import java.text.Normalizer
import java.util.Locale

internal data class FolderFile(val folder: String, val title: String, val body: String)

internal data class FolderPlan(
    val additions: List<FolderFile>,
    val copies: List<FolderFile>,
    val duplicates: Int
)

private fun folderKey(value: String): String =
    Normalizer.normalize(value.trim().lowercase(Locale.ROOT).uppercase(Locale.ROOT), Normalizer.Form.NFC)

private data class SourceText(val folder: String, val title: String, val body: String)
private val copySuffix = Regex(""" \(IMPORT ([2-9]|[1-9][0-9]+)\)$""")

/**
 * The wiki title namespace spans folders. Compare text only within its source folder,
 * and never normalize bodies (including whitespace, line endings and Markdown headers).
 * No source metadata is written. A previously numbered copy counts as the same source
 * only when folder and text still match and that name isn't itself an incoming title.
 */
internal fun planFolder(files: List<FolderFile>, existing: List<NoteSummary>): FolderPlan {
    val incoming = files.mapTo(hashSetOf()) { folderKey(it.title) }
    val occupied = hashSetOf<String>()
    val seen = hashSetOf<SourceText>()
    for (note in existing) {
        val key = folderKey(note.title)
        occupied.add(key)
        val source = if (key in incoming) key else key.removeRangeIfCopy()
        if (source in incoming) seen.add(SourceText(folderKey(note.folder), source, note.body))
    }

    val additions = mutableListOf<FolderFile>()
    val copies = mutableListOf<FolderFile>()
    val nextNumber = mutableMapOf<String, Int>()
    var duplicates = 0
    // Document providers can return siblings in any order. Keep preview and commit stable.
    for (file in files.sortedWith(compareBy({ it.folder }, { it.title }, { it.body }))) {
        val key = folderKey(file.title)
        if (!seen.add(SourceText(folderKey(file.folder), key, file.body))) {
            duplicates++
        } else if (occupied.add(key)) {
            additions.add(file)
        } else {
            var number = nextNumber[key] ?: 2
            while (true) {
                val candidate = "${file.title.trim()} (import ${number++})"
                val candidateKey = folderKey(candidate)
                if (candidateKey !in incoming && occupied.add(candidateKey)) {
                    copies.add(file.copy(title = candidate))
                    nextNumber[key] = number
                    break
                }
            }
        }
    }
    return FolderPlan(additions.toList(), copies.toList(), duplicates)
}

private fun String.removeRangeIfCopy(): String =
    copySuffix.find(this)?.let { substring(0, it.range.first) } ?: this
