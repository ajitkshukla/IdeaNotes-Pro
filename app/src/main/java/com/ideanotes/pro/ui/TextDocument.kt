package com.ideanotes.pro.ui

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

internal const val TEXT_IMPORT_BYTES = 512 * 1024

internal class TextImportError(val feedback: String) : IOException(feedback)

internal data class TextDocument(val title: String, val body: String) {
    fun writeCopy(output: OutputStream, markdown: Boolean) {
        output.bufferedWriter(Charsets.UTF_8).use { writer ->
            if (markdown) writer.write("# ${title.trim().ifEmpty { "Untitled Note" }}\n\n")
            writer.write(body)
        }
    }

    companion object {
        fun read(displayName: String?, open: () -> InputStream): TextDocument {
            val name = displayName.orEmpty().substringAfterLast('/').substringAfterLast('\\').trim()
            if (name.contains('.') && name.substringAfterLast('.').lowercase() !in setOf("txt", "md", "markdown")) {
                throw TextImportError("Choose a Markdown (.md) or plain text (.txt) file.")
            }
            val bytes = ByteArrayOutputStream()
            open().use { source ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = source.read(buffer, 0, minOf(buffer.size, TEXT_IMPORT_BYTES - bytes.size() + 1))
                    if (count == -1) break
                    if (count == 0) throw IOException("Empty read")
                    if (bytes.size() + count > TEXT_IMPORT_BYTES) {
                        throw TextImportError("Choose a text file of 512 KiB or less.")
                    }
                    bytes.write(buffer, 0, count)
                }
            }
            val body = try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray()))
                    .toString().removePrefix("\uFEFF")
            } catch (_: CharacterCodingException) {
                throw TextImportError("Save the file as UTF-8 text and try again.")
            }
            if ('\u0000' in body) throw TextImportError("Choose a UTF-8 text file.")
            if (body.isBlank()) throw TextImportError("The selected file has no text.")
            return TextDocument(name.substringBeforeLast('.').trim().ifBlank { "Imported text" }, body)
        }
    }
}

// Retain one immutable copy across rotation, never in a saved-state Bundle.
internal class PendingTextCopy {
    private var document: TextDocument? = null

    fun capture(state: EditorUiState): Boolean {
        if (document != null || state.activeNoteId == null) return false
        document = TextDocument(state.title, state.body)
        return true
    }

    fun take(): TextDocument? = document.also { document = null }
}
