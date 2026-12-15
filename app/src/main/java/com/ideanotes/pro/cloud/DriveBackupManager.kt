package com.ideanotes.pro.cloud

import android.content.Context
import android.net.Uri
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.NoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSummary(
    val noteCount: Int,
    val attachmentCount: Int,
    val bytesWritten: Int,
    val exportedAt: Long,
    val message: String
)

class DriveBackupManager(
    private val context: Context
) {
    companion object {
        const val BACKUP_MIME_TYPE = "application/json"
        val RESTORE_MIME_TYPES: Array<String> = arrayOf("application/json", "text/plain", "*/*")

        fun suggestedBackupFilename(timestampMillis: Long = System.currentTimeMillis()): String {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
            return "IdeaNotesPro_Backup_$stamp.json"
        }
    }

    suspend fun exportBackupToUri(
        uri: Uri,
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val exportedAt = System.currentTimeMillis()
            val jsonPayload = BackupCodec.encode(
                notes = notes,
                attachments = attachments,
                exportedAt = exportedAt
            )
            val bytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)

            openWritableStream(uri).use { output ->
                output.write(bytes)
                output.flush()
            }

            BackupSummary(
                noteCount = notes.size,
                attachmentCount = attachments.size,
                bytesWritten = bytes.size,
                exportedAt = exportedAt,
                message = "Saved backup (${notes.size} notes, ${attachments.size} attachments) to Google Drive / storage."
            )
        }
    }

    suspend fun importBackupFromUri(uri: Uri): Result<BackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(StandardCharsets.UTF_8).readText()
            } ?: error("Could not open selected backup file for reading.")

            BackupCodec.decode(rawJson)
        }
    }

    private fun openWritableStream(uri: Uri): OutputStream {
        val resolver = context.contentResolver
        return runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
            ?: resolver.openOutputStream(uri)
            ?: error("Could not open selected backup destination for writing.")
    }
}
