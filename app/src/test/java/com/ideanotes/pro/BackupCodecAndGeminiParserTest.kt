package com.ideanotes.pro

import com.ideanotes.pro.ai.GeminiPromptBuilder
import com.ideanotes.pro.ai.GeminiResponseParser
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.NoteEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecAndGeminiParserTest {

    private fun sampleNotes(): List<NoteEntity> = listOf(
        NoteEntity(
            id = 1L,
            title = "Architecture Plan",
            body = "Offline-first Room database with Drive backup.",
            inkStrokesJson = """{"v":1,"strokes":[]}""",
            updatedAt = 1700000001000L
        ),
        NoteEntity(
            id = 2L,
            title = "Meeting Notes",
            body = "Review tablet stylus latency.",
            inkStrokesJson = "[]",
            updatedAt = 1700000002000L
        )
    )

    private fun sampleAttachments(): List<AttachmentEntity> = listOf(
        AttachmentEntity(
            id = 10L,
            noteId = 1L,
            type = "LINK",
            uriOrUrl = "https://developer.android.com/compose",
            label = "Compose Docs",
            createdAt = 1700000001500L
        )
    )

    // --- BackupCodec tests ---

    @Test
    fun backupCodec_encodeDecodeRoundTrip_preservesNotesAttachmentsAndMetadata() {
        val notes = sampleNotes()
        val attachments = sampleAttachments()
        val exportedAt = 1700000500000L

        val encoded = BackupCodec.encode(notes, attachments, exportedAt = exportedAt)
        val decoded = BackupCodec.decode(encoded)

        assertEquals(BackupCodec.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(exportedAt, decoded.exportedAt)
        assertEquals(notes, decoded.notes)
        assertEquals(attachments, decoded.attachments)
    }

    @Test(expected = BackupCodecException::class)
    fun backupCodec_tamperedNoteBody_throwsChecksumMismatchException() {
        val encoded = BackupCodec.encode(sampleNotes(), sampleAttachments(), exportedAt = 1700000500000L)
        val tampered = encoded.replace("Offline-first Room database", "Tampered Room database")

        BackupCodec.decode(tampered)
    }

    @Test
    fun backupCodec_tamperedChecksum_throwsBackupCodecExceptionWithIntegrityMessage() {
        val encoded = BackupCodec.encode(sampleNotes(), sampleAttachments(), exportedAt = 1700000500000L)
        val root = JSONObject(encoded)
        root.put("checksum", "0".repeat(64))

        val error = runCatching { BackupCodec.decode(root.toString()) }.exceptionOrNull()
        assertTrue(error is BackupCodecException)
        assertTrue(error?.message.orEmpty().contains("checksum mismatch", ignoreCase = true))
    }

    @Test
    fun backupCodec_unsupportedSchemaVersion_throwsBackupCodecException() {
        val encoded = BackupCodec.encode(sampleNotes(), sampleAttachments(), exportedAt = 1700000500000L)
        val root = JSONObject(encoded)
        root.put("schemaVersion", 99)

        val error = runCatching { BackupCodec.decode(root.toString()) }.exceptionOrNull()
        assertTrue(error is BackupCodecException)
        assertTrue(error?.message.orEmpty().contains("Unsupported backup schema version"))
    }

    @Test
    fun backupCodec_inspect_returnsMetadataAndVerifiesChecksumPresence() {
        val exportedAt = 1700000999000L
        val encoded = BackupCodec.encode(sampleNotes(), sampleAttachments(), exportedAt = exportedAt)

        val verified = BackupCodec.inspect(encoded).getOrThrow()
        assertEquals(BackupCodec.CURRENT_SCHEMA_VERSION, verified.schemaVersion)
        assertEquals(exportedAt, verified.exportedAt)
        assertEquals(2, verified.noteCount)
        assertEquals(1, verified.attachmentCount)
        assertTrue(verified.checksumVerified)

        // Without checksum field, inspect still succeeds with checksumVerified = false
        val rootWithoutChecksum = JSONObject(encoded).apply { remove("checksum") }
        val unverified = BackupCodec.inspect(rootWithoutChecksum.toString()).getOrThrow()
        assertFalse(unverified.checksumVerified)
        assertEquals(2, unverified.noteCount)

        // Tampered payload causes inspect to fail
        val tampered = encoded.replace("Meeting Notes", "Altered Notes")
        assertTrue(BackupCodec.inspect(tampered).isFailure)
    }

    // --- GeminiPromptBuilder tests ---

    @Test
    fun promptBuilder_buildsValidContentsPayloadWithTitleBodyAndDefaults() {
        val payloadJson = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "  Sprint Goals  ",
            noteBody = "  Finish ink eraser and backup tests.  ",
            userPrompt = "  Summarize into 2 bullets.  "
        )

        val root = JSONObject(payloadJson)
        val contents = root.getJSONArray("contents")
        assertEquals(1, contents.length())

        val message = contents.getJSONObject(0)
        assertEquals("user", message.getString("role"))

        val parts = message.getJSONArray("parts")
        assertEquals(1, parts.length())
        val promptText = parts.getJSONObject(0).getString("text")
        assertTrue(promptText.contains("Note Title: Sprint Goals"))
        assertTrue(promptText.contains("Finish ink eraser and backup tests."))
        assertTrue(promptText.contains("User Request: Summarize into 2 bullets."))

        val blankPrompt = GeminiPromptBuilder.buildPrompt("   ", "", "Explain")
        assertTrue(blankPrompt.contains("Note Title: (Untitled)"))
        assertTrue(blankPrompt.contains("(Empty note)"))
    }

    // --- GeminiResponseParser tests ---

    @Test
    fun responseParser_joinsMultiPartTextAndSkipsBlankParts() {
        val rawJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"text": "  First paragraph.  "},
                      {"text": "   "},
                      {"text": "Second paragraph."}
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()

        val result = GeminiResponseParser.parseGenerateContentResponse(rawJson)
        assertTrue(result.isSuccess)
        assertEquals("First paragraph.\nSecond paragraph.", result.getOrThrow())
    }

    @Test
    fun responseParser_handlesSafetyBlockReason() {
        val blockedJson = """
            {
              "promptFeedback": {
                "blockReason": "SAFETY"
              }
            }
        """.trimIndent()

        val result = GeminiResponseParser.parseGenerateContentResponse(blockedJson)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("SAFETY"))
    }

    @Test
    fun responseParser_handlesNonStopFinishReasonAndEmptyCandidates() {
        val safetyFinishJson = """
            {
              "candidates": [
                {
                  "content": {"parts": []},
                  "finishReason": "RECITATION"
                }
              ]
            }
        """.trimIndent()

        val finishResult = GeminiResponseParser.parseGenerateContentResponse(safetyFinishJson)
        assertTrue(finishResult.isFailure)
        assertTrue(finishResult.exceptionOrNull()?.message.orEmpty().contains("RECITATION"))

        val stopEmptyJson = """
            {
              "candidates": [
                {
                  "content": {"parts": [{"text": "   "}]},
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()

        val stopEmptyResult = GeminiResponseParser.parseGenerateContentResponse(stopEmptyJson)
        assertTrue(stopEmptyResult.isFailure)
        assertTrue(stopEmptyResult.exceptionOrNull()?.message.orEmpty().contains("No response text"))

        assertTrue(GeminiResponseParser.parseGenerateContentResponse("   ").isFailure)
    }

    @Test
    fun responseParser_mapsHttp401And429AndGenericErrors() {
        val msg401 = GeminiResponseParser.parseApiErrorMessage(
            401,
            """{"error":{"message":"API key not valid."}}"""
        )
        assertTrue(msg401.contains("401"))
        assertTrue(msg401.contains("API key", ignoreCase = true))

        val msg429 = GeminiResponseParser.parseApiErrorMessage(
            429,
            """{"error":{"message":"Resource has been exhausted"}}"""
        )
        assertTrue(msg429.contains("429"))
        assertTrue(msg429.contains("rate limit", ignoreCase = true))

        val msg500 = GeminiResponseParser.parseApiErrorMessage(
            500,
            """{"error":{"message":"Internal backend error"}}"""
        )
        assertEquals("Gemini API error (500): Internal backend error", msg500)

        val msg503 = GeminiResponseParser.parseApiErrorMessage(503, "not-json")
        assertEquals("Gemini API error (503).", msg503)
    }
}
