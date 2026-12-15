package com.ideanotes.pro.cloud

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.PaperTemplate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class BackupPayload(
    val notes: List<NoteEntity>,
    val attachments: List<AttachmentEntity>,
    val schemaVersion: Int = BackupCodec.CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis()
)

data class BackupMetadata(
    val schemaVersion: Int,
    val exportedAt: Long,
    val noteCount: Int,
    val attachmentCount: Int,
    val checksumVerified: Boolean
)

class BackupCodecException(
    message: String,
    cause: Throwable? = null
) : IllegalArgumentException(message, cause)

object BackupCodec {

    const val CURRENT_SCHEMA_VERSION = 1
    const val APP_IDENTIFIER = "IdeaNotesPro"

    private val SUPPORTED_SCHEMA_VERSIONS: Set<Int> = setOf(1)

    fun encode(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>,
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val notesArray = JSONArray()
        for (note in notes) {
            notesArray.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("title", note.title)
                    put("body", note.body)
                    put("inkStrokesJson", note.inkStrokesJson)
                    put("updatedAt", note.updatedAt)
                    put("folder", note.folder)
                    put("isPinned", note.isPinned)
                    put("paperTemplate", note.paperTemplate)
                    put("isPaged", note.isPaged)
                }
            )
        }

        val attachmentsArray = JSONArray()
        for (attachment in attachments) {
            attachmentsArray.put(
                JSONObject().apply {
                    put("id", attachment.id)
                    put("noteId", attachment.noteId)
                    put("type", attachment.type)
                    put("uriOrUrl", attachment.uriOrUrl)
                    put("label", attachment.label)
                    put("createdAt", attachment.createdAt)
                    put("posX", attachment.posX.toFiniteDouble(-1f))
                    put("posY", attachment.posY.toFiniteDouble(-1f))
                    put("widthDp", attachment.widthDp.toFiniteDouble(320f))
                    put("heightDp", attachment.heightDp.toFiniteDouble(240f))
                    put("cropLeft", attachment.cropLeft.toFiniteDouble(0f))
                    put("cropTop", attachment.cropTop.toFiniteDouble(0f))
                    put("cropRight", attachment.cropRight.toFiniteDouble(1f))
                    put("cropBottom", attachment.cropBottom.toFiniteDouble(1f))
                }
            )
        }

        val checksum = computeChecksum(notes, attachments)

        return JSONObject().apply {
            put("app", APP_IDENTIFIER)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAt", exportedAt)
            put("noteCount", notes.size)
            put("attachmentCount", attachments.size)
            put("checksum", checksum)
            put("notes", notesArray)
            put("attachments", attachmentsArray)
        }.toString(2)
    }

    fun decode(rawJson: String): BackupPayload {
        if (rawJson.isBlank()) {
            throw BackupCodecException("Backup file is empty.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            throw BackupCodecException("Invalid backup JSON: ${e.message}", e)
        }

        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion !in SUPPORTED_SCHEMA_VERSIONS) {
            throw BackupCodecException(
                "Unsupported backup schema version ($schemaVersion). Supported versions: $SUPPORTED_SCHEMA_VERSIONS."
            )
        }

        val notesArray = root.optJSONArray("notes")
            ?: throw BackupCodecException("Invalid backup format: missing 'notes' array.")
        val attachmentsArray = root.optJSONArray("attachments") ?: JSONArray()

        val notes = try {
            List(notesArray.length()) { index ->
                val obj = notesArray.getJSONObject(index)
                val folder = obj.optStringSafe("folder", "").trim().ifEmpty { "General" }
                val paperTemplate = PaperTemplate.fromName(obj.optStringSafe("paperTemplate", "")).name
                NoteEntity(
                    id = obj.optLong("id", 0L),
                    title = obj.optStringSafe("title", ""),
                    body = obj.optStringSafe("body", ""),
                    inkStrokesJson = obj.optStringSafe("inkStrokesJson", "[]"),
                    updatedAt = obj.optLong("updatedAt", 0L),
                    folder = folder,
                    isPinned = obj.optBoolean("isPinned", false),
                    paperTemplate = paperTemplate,
                    isPaged = obj.optBoolean("isPaged", false)
                )
            }
        } catch (e: JSONException) {
            throw BackupCodecException("Corrupted note entry in backup: ${e.message}", e)
        }

        val attachments = try {
            List(attachmentsArray.length()) { index ->
                val obj = attachmentsArray.getJSONObject(index)
                AttachmentEntity(
                    id = obj.optLong("id", 0L),
                    noteId = obj.optLong("noteId", 0L),
                    type = obj.optStringSafe("type", "LINK"),
                    uriOrUrl = obj.optStringSafe("uriOrUrl", ""),
                    label = obj.optStringSafe("label", ""),
                    createdAt = obj.optLong("createdAt", 0L),
                    posX = obj.optFiniteFloat("posX", -1f),
                    posY = obj.optFiniteFloat("posY", -1f),
                    widthDp = obj.optFiniteFloat("widthDp", 320f),
                    heightDp = obj.optFiniteFloat("heightDp", 240f),
                    cropLeft = obj.optFiniteFloat("cropLeft", 0f),
                    cropTop = obj.optFiniteFloat("cropTop", 0f),
                    cropRight = obj.optFiniteFloat("cropRight", 1f),
                    cropBottom = obj.optFiniteFloat("cropBottom", 1f)
                )
            }
        } catch (e: JSONException) {
            throw BackupCodecException("Corrupted attachment entry in backup: ${e.message}", e)
        }

        val declaredChecksum = root.optStringSafe("checksum", "").trim()
        if (declaredChecksum.isNotEmpty()) {
            val actualChecksum = computeChecksum(notes, attachments)
            if (!declaredChecksum.equals(actualChecksum, ignoreCase = true)) {
                throw BackupCodecException(
                    "Backup integrity check failed: checksum mismatch. The file may be corrupted or truncated."
                )
            }
        }

        val exportedAt = root.optLong("exportedAt", 0L)
        return BackupPayload(
            notes = notes,
            attachments = attachments,
            schemaVersion = schemaVersion,
            exportedAt = exportedAt
        )
    }

    fun inspect(rawJson: String): Result<BackupMetadata> = runCatching {
        val root = JSONObject(rawJson)
        val hasChecksum = root.optStringSafe("checksum", "").isNotBlank()
        val payload = decode(rawJson)
        BackupMetadata(
            schemaVersion = payload.schemaVersion,
            exportedAt = payload.exportedAt,
            noteCount = payload.notes.size,
            attachmentCount = payload.attachments.size,
            checksumVerified = hasChecksum
        )
    }

    private fun Float.finiteOrDefault(defaultValue: Float): Float =
        if (this.isFinite()) this else defaultValue

    private fun Float.toFiniteDouble(defaultValue: Float): Double =
        this.finiteOrDefault(defaultValue).toDouble()

    private fun JSONObject.optStringSafe(key: String, defaultValue: String): String =
        if (isNull(key)) defaultValue else optString(key, defaultValue)

    private fun JSONObject.optFiniteFloat(key: String, defaultValue: Float): Float {
        val raw = optDouble(key, defaultValue.toDouble())
        return if (raw.isFinite()) raw.toFloat() else defaultValue
    }

    internal fun computeChecksum(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(value: String) {
            val bytes = value.toByteArray(StandardCharsets.UTF_8)
            digest.update("${bytes.size}:".toByteArray(StandardCharsets.UTF_8))
            digest.update(bytes)
            digest.update('|'.code.toByte())
        }

        feed("notes=${notes.size}")
        for (n in notes) {
            feed(n.id.toString())
            feed(n.title)
            feed(n.body)
            feed(n.inkStrokesJson)
            feed(n.updatedAt.toString())
            feed(n.folder.trim().ifEmpty { "General" })
            feed(n.isPinned.toString())
            feed(PaperTemplate.fromName(n.paperTemplate).name)
            feed(n.isPaged.toString())
        }

        feed("attachments=${attachments.size}")
        for (a in attachments) {
            feed(a.id.toString())
            feed(a.noteId.toString())
            feed(a.type)
            feed(a.uriOrUrl)
            feed(a.label)
            feed(a.createdAt.toString())
            feed(a.posX.finiteOrDefault(-1f).toString())
            feed(a.posY.finiteOrDefault(-1f).toString())
            feed(a.widthDp.finiteOrDefault(320f).toString())
            feed(a.heightDp.finiteOrDefault(240f).toString())
            feed(a.cropLeft.finiteOrDefault(0f).toString())
            feed(a.cropTop.finiteOrDefault(0f).toString())
            feed(a.cropRight.finiteOrDefault(1f).toString())
            feed(a.cropBottom.finiteOrDefault(1f).toString())
        }

        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
