package com.ideanotes.pro

import com.ideanotes.pro.ui.EditorUiState
import com.ideanotes.pro.ui.PendingTextCopy
import com.ideanotes.pro.ui.TEXT_IMPORT_BYTES
import com.ideanotes.pro.ui.TextDocument
import com.ideanotes.pro.ui.TextImportError
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDocumentTest {
    @Test
    fun markdownRetainsWhitespaceAndUnicodeWithoutBom() {
        val body = "# Café\r\n\r\n- [ ] 文字  \r\n"
        val doc = TextDocument.read("Markor/notes.day.MD") { ("\uFEFF" + body).byteInputStream() }
        assertEquals("notes.day", doc.title)
        assertEquals(body, doc.body)
        val output = ByteArrayOutputStream()
        doc.writeCopy(output, markdown = false)
        assertEquals(body, output.toString("UTF-8"))
    }

    @Test
    fun rejectsOversizedMalformedBinaryAndEmptyFiles() {
        val exact = "é".repeat(TEXT_IMPORT_BYTES / 2)
        assertEquals(exact, TextDocument.read(null) { exact.byteInputStream() }.body)
        listOf((exact + "a").toByteArray(), byteArrayOf(-61), byteArrayOf(65, 0), byteArrayOf()).forEach { bytes ->
            assertThrows(TextImportError::class.java) {
                TextDocument.read("file.txt") { bytes.inputStream() }
            }
        }
        assertThrows(TextImportError::class.java) {
            TextDocument.read("file.pdf") { error("Should not open") }
        }
    }

    @Test
    fun pickerKeepsOriginalCopyOnceAndCancellationDropsIt() {
        val pending = PendingTextCopy()
        val original = EditorUiState(activeNoteId = 1, title = "Original", body = "body")
        assertTrue(pending.capture(original))
        assertFalse(pending.capture(original.copy(activeNoteId = 2, body = "other")))
        val output = ByteArrayOutputStream()
        requireNotNull(pending.take()).writeCopy(output, markdown = true)
        assertEquals("# Original\n\nbody", output.toString("UTF-8"))
        assertNull(pending.take())
        assertTrue(pending.capture(original))
        pending.take()
        assertNull(pending.take())
    }
}
