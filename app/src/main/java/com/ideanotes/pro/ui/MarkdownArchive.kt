package com.ideanotes.pro.ui

import com.ideanotes.pro.data.NoteSummary
import java.io.OutputStream
import java.text.Normalizer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Portable text export only. No ink payloads, attachments, or external references are read. */
internal class MarkdownArchive(snapshot: List<NoteSummary>) {
    private val notes = snapshot.toList()
    val size get() = notes.size

    init {
        require(notes.isNotEmpty())
    }

    fun writeTo(destination: OutputStream) {
        ZipOutputStream(destination.buffered()).use { zip ->
            val folders = Names()
            val paths = mutableMapOf<String, Pair<String, Names>>()
            for (note in notes.sortedBy { it.id }) {
                val (folder, files) = paths.getOrPut(note.folder) {
                    folders.allocate(note.folder, "General") to Names()
                }
                val filename = files.allocate(note.title, "Untitled")
                zip.putNextEntry(ZipEntry("$folder/$filename.md"))
                val writer = zip.bufferedWriter(Charsets.UTF_8)
                writer.write("# ")
                writer.write(note.title.trim().ifEmpty { "Untitled" })
                writer.write("\n\n")
                writer.write(note.body)
                writer.flush()
                zip.closeEntry()
            }
        }
    }

    // One namespace per directory. Preserve usable titles for wiki links. Disambiguate
    // sanitized names and Unicode or case variants even when extracted on Windows.
    private class Names {
        private val used = mutableSetOf<String>()
        private val next = mutableMapOf<String, Int>()

        fun allocate(raw: String, fallback: String): String {
            val clipped = raw.take(72).dropLastWhile { it.isHighSurrogate() }
            val clean = unsafe.replace(Normalizer.normalize(clipped, Normalizer.Form.NFC), "_")
                .trim { it.isWhitespace() || it == '.' }.ifEmpty { fallback }
            val base = if (device.matches(clean.substringBefore('.').trim())) "_$clean" else clean
            val key = base.uppercase()
            var number = next[key] ?: 1
            while (true) {
                val candidate = if (number == 1) base else "$base ($number)"
                number++
                if (used.add(candidate.uppercase())) {
                    next[key] = number
                    return candidate
                }
            }
        }

        companion object {
            private val unsafe = Regex("""[\p{Cc}\p{Cf}/\\:*?"<>|]""")
            private val device = Regex("""(?i)(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³])""")
        }
    }
}
