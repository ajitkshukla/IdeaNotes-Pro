package com.ideanotes.pro.cloud

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream

// Version 1 parsing materializes the JSON tree and the resulting entities in memory.
internal const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

internal class BackupTooLarge : IOException("Backup exceeds the 16 MiB file limit.")

internal suspend fun <T> backupTransfer(failureMessage: String, block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        // Provider and JSON exceptions may contain document paths or actual note text.
        Result.failure(if (failure is BackupTooLarge) failure else IOException(failureMessage))
    }

// Read one byte beyond the limit to distinguish an exact fit from a truncated prefix.
// Content providers need not advertise a size, and their metadata can be stale.
internal suspend fun readBackupText(open: () -> InputStream): String {
    val context = currentCoroutineContext()
    return runInterruptible {
        open().use { source ->
            val bounded = object : FilterInputStream(source) {
                private var remaining = MAX_BACKUP_BYTES

                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    context.ensureActive()
                    val count = super.read(bytes, offset, minOf(length, remaining + 1))
                    if (count > remaining) throw BackupTooLarge()
                    if (count > 0) remaining -= count
                    return count
                }

                override fun read(): Int {
                    context.ensureActive()
                    val value = super.read()
                    if (value >= 0 && --remaining < 0) throw BackupTooLarge()
                    return value
                }
            }
            // Report malformed UTF-8 instead of replacing bytes in older checksum-free files.
            InputStreamReader(bounded, Charsets.UTF_8.newDecoder()).readText()
        }
    }.also { context.ensureActive() }
}

internal suspend fun writeBackupText(json: String, open: () -> OutputStream): Int {
    // Never open a destination in truncate mode before checking its restore eligibility.
    if (json.length > MAX_BACKUP_BYTES) throw BackupTooLarge()
    val bytes = json.toByteArray(Charsets.UTF_8)
    if (bytes.size > MAX_BACKUP_BYTES) throw BackupTooLarge()
    currentCoroutineContext().ensureActive()
    open().use { output ->
        output.write(bytes)
        output.flush()
    }
    return bytes.size
}
