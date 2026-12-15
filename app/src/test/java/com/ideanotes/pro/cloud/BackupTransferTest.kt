package com.ideanotes.pro.cloud

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class BackupTransferTest {
    @Test
    fun acceptsExactLimitAndCountsUtf8Bytes() = runTest {
        val text = "é".repeat(MAX_BACKUP_BYTES / 2)
        val output = ByteArrayOutputStream()
        assertEquals(MAX_BACKUP_BYTES, writeBackupText(text) { output })
        assertEquals(text, readBackupText { output.toByteArray().inputStream() })
    }

    @Test
    fun rejectsOneExtraByteBeforeOpeningDestination() = runTest {
        var opened = false
        val result = backupTransfer("write failed") {
            writeBackupText("é".repeat(MAX_BACKUP_BYTES / 2) + "!") {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertFalse(opened)
        assertTrue(result.exceptionOrNull() is BackupTooLarge)
    }

    @Test
    fun unknownLengthStreamStopsAfterOneExcessByteAndCloses() = runTest {
        val source = object : InputStream() {
            var consumed = 0
            var closed = false
            override fun read(): Int = error("Expected buffered reads")
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                check(consumed <= MAX_BACKUP_BYTES)
                bytes.fill(32, offset, offset + length)
                consumed += length
                return length
            }
            override fun close() { closed = true }
        }
        val result = backupTransfer("read failed") { readBackupText { source } }
        assertTrue(result.exceptionOrNull() is BackupTooLarge)
        assertEquals(MAX_BACKUP_BYTES + 1, source.consumed)
        assertTrue(source.closed)
    }

    @Test
    fun cancellationMidReadClosesSourceAndSkipsDecode() = runTest {
        var closed = false
        var returned = false
        val child = launch {
            val source = object : ByteArrayInputStream(ByteArray(16384)) {
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    this@launch.cancel()
                    return super.read(bytes, offset, length)
                }
                override fun close() { closed = true }
            }
            backupTransfer("read failed") { readBackupText { source } }
            returned = true
        }
        child.join()
        assertTrue(child.isCancelled)
        assertTrue(closed)
        assertFalse(returned)
    }

    @Test
    fun propagatesProviderCancellationButHidesInputDetails() = runTest {
        val cancelled = runCatching {
            backupTransfer("failed") { readBackupText { throw CancellationException() } }
        }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        val result = backupTransfer("failed") { readBackupText { throw IOException("private") } }
        assertEquals("failed", result.exceptionOrNull()?.message)
        val invalid = backupTransfer("failed") { readBackupText { byteArrayOf(0xc3.toByte()).inputStream() } }
        assertTrue(invalid.isFailure)
    }
}
