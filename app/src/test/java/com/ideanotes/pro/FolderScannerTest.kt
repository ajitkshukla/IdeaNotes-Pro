package com.ideanotes.pro

import com.ideanotes.pro.ui.*
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class FolderScannerTest {
    private val root = FolderEntry("root", "Journal", true)
    private fun file(id: String, name: String = "$id.txt") = FolderEntry(id, name, false)
    private class Reader(
        val listing: (String) -> List<FolderEntry>,
        val content: (String) -> InputStream = { it.byteInputStream() }
    ) : FolderReader {
        val opened = mutableListOf<String>()
        override fun children(parent: String, visit: (FolderEntry) -> Unit) = listing(parent).forEach(visit)
        override fun open(id: String): InputStream {
            opened += id
            return content(id)
        }
    }

    @Test fun scansNestedFoldersOnceWithSafePathsAndStrictText() {
        val reader = Reader({ id ->
            if (id == root.id) listOf(
                FolderEntry("sub", "旅行", true), file("b", "Day.2.MD"), file("c", "bad/child.txt"),
                file("d", "..\\note.txt"), file("e", "map.jpg"), file("f", "missing"),
                FolderEntry("bad", "..", true), file("g", "a\u202E.txt")
            ) else listOf(root, file("a", "Café.Markdown"), file("b"), file("empty"), file("binary"), file("invalid"))
        }) { id ->
            when (id) {
                "a" -> "\uFEFFhello\r\n世界 ".byteInputStream()
                "invalid" -> byteArrayOf(-61).inputStream()
                "empty" -> " ".byteInputStream()
                "binary" -> "a\u0000b".byteInputStream()
                else -> "plain".byteInputStream()
            }
        }
        val result = readFolder(root, reader)
        assertEquals(listOf(FolderFile("Journal", "Day.2", "plain"),
            FolderFile("Journal/旅行", "Café", "hello\r\n世界 ")), result.files)
        assertEquals(11, result.skipped)
        assertEquals(5, reader.opened.size)
    }

    @Test fun folderAndFileLimitsApplyBeforeOpeningStreams() {
        val files = Reader({ List(101) { file("$it") } })
        assertThrows(TextImportError::class.java) { readFolder(root, files) }
        assertTrue(files.opened.isEmpty())
        val rows = Reader({ List(2001) { file("$it", "ignored.jpg") } })
        assertThrows(TextImportError::class.java) { readFolder(root, rows) }
        val deep = Reader({ id -> listOf(FolderEntry(id + "x", "X", true)) })
        assertThrows(TextImportError::class.java) { readFolder(root, deep) }
        assertThrows(TextImportError::class.java) { readFolder(root.copy(name = ".."), files) }
    }

    @Test fun countsActualBytesAndRejectsPartialPreviewOnAggregateOverflow() {
        val exact = "é".repeat(TEXT_IMPORT_BYTES / 2).toByteArray()
        val accepted = Reader({ List(8) { file("$it") } }) { exact.inputStream() }
        assertEquals(8, readFolder(root, accepted).files.size)
        val rejected = Reader({ List(9) { file("$it") } }) { exact.inputStream() }
        assertThrows(TextImportError::class.java) { readFolder(root, rejected) }
        val invalid = Reader({ List(8) { file("$it") } }) { ByteArray(TEXT_IMPORT_BYTES + 1).inputStream() }
        assertThrows(TextImportError::class.java) { readFolder(root, invalid) }
    }

    @Test fun propagatesProviderErrorsAndCancelsDuringAReadWithCleanup() {
        val io = Reader({ listOf(file("a"), file("b")) }) { id ->
            if (id == "b") throw IOException() else id.byteInputStream()
        }
        assertThrows(IOException::class.java) { readFolder(root, io) }
        var closed = false
        var started = false
        val cancel = Reader({ listOf(file("x")) }) {
            started = true
            object : ByteArrayInputStream(byteArrayOf(1)) {
                override fun close() { closed = true }
            }
        }
        assertThrows(CancellationException::class.java) {
            readFolder(root, cancel) { if (started) throw CancellationException() }
        }
        assertTrue(closed)
    }
}
