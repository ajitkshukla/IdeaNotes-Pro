package com.ideanotes.pro.audit.integration

import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.AudioPlaybackState
import com.ideanotes.pro.media.AudioRecorderStatus
import com.ideanotes.pro.pdf.PdfNoteEngine
import com.ideanotes.pro.voice.VoiceDictationHelper
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-08 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies cross-module integration between `:core:model`, `:feature:canvas-objects`, and `:app`
 * for PDF export/import (`PdfNoteEngine`), `CanvasTableData`, voice dictation
 * (`VoiceDictationHelper`, `ContinuousDictationController`), and audio recording/playback
 * (`AudioNoteRecorder`, `AudioPlaybackState`, `AudioRecorderStatus`).
 */
class Story08PdfVoiceAudioIntegrationTest {

    private fun resolveAppSourceFile(relativeFromAppModule: String): File {
        val candidates = listOf(
            File(relativeFromAppModule),
            File("app/$relativeFromAppModule")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate $relativeFromAppModule from user.dir=${System.getProperty("user.dir")}"
            )
    }

    @Test
    fun pdfNoteEngine_decodes3x3CanvasTableRoundTrip_andComputesValidInkFitTransformForMultiStrokeCoreModel() {
        // 1. Round-trip 3x3 CanvasTableData encode -> decode (same codec path PdfNoteEngine uses)
        val originalTable = CanvasTableData.create(
            rows = 3,
            cols = 3,
            cellTexts = mapOf(
                (0 to 0) to "Item",
                (0 to 1) to "Owner",
                (0 to 2) to "Status",
                (1 to 0) to "PDF Export",
                (1 to 1) to "Core",
                (1 to 2) to "Done",
                (2 to 0) to "Voice & Audio",
                (2 to 1) to "Canvas Objects",
                (2 to 2) to "Verified"
            )
        )
        val encoded = CanvasTableData.encode(originalTable)
        val decoded = CanvasTableData.decode(encoded)

        assertEquals(3, decoded.rows)
        assertEquals(3, decoded.cols)
        assertEquals(originalTable.cells, decoded.cells)
        assertTrue(decoded.toMarkdown().contains("| Voice & Audio | Canvas Objects | Verified |"))

        // 2. Multi-stroke InkStroke list from :core:model -> combined bounds -> PdfNoteEngine.computeInkFitTransform
        val strokes = listOf(
            InkStroke(
                colorArgb = 0xFF1A1C1EL,
                strokeWidth = 5f,
                points = listOf(
                    InkPoint(x = 80f, y = 120f, timestamp = 1000L, pressure = 0.5f),
                    InkPoint(x = 420f, y = 260f, timestamp = 1016L, pressure = 0.8f)
                )
            ),
            InkStroke(
                colorArgb = 0xFF1565C0L,
                strokeWidth = 4f,
                points = listOf(
                    InkPoint(x = 300f, y = 200f, timestamp = 2000L, pressure = 0.6f),
                    InkPoint(x = 880f, y = 520f, timestamp = 2020L, pressure = 0.9f)
                )
            )
        )

        val boxes = strokes.mapNotNull { it.boundingBox() }
        val minX = boxes.minOf { it.minX }
        val minY = boxes.minOf { it.minY }
        val maxX = boxes.maxOf { it.maxX }
        val maxY = boxes.maxOf { it.maxY }

        val targetLeft = 40f
        val targetTop = 100f
        val targetWidth = 515f
        val targetHeight = 300f
        val maxScale = 1.5f

        val (scale, offsetX, offsetY) = PdfNoteEngine.computeInkFitTransform(
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
            targetLeft = targetLeft,
            targetTop = targetTop,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            maxScale = maxScale
        )

        // Bounds span 800x400 -> min(515/800, 300/400) = 0.64375f
        assertEquals(515f / 800f, scale, 0.0001f)
        assertTrue("Scale must be positive and <= maxScale", scale > 0f && scale <= maxScale)

        // Every transformed stroke point must fit cleanly inside the target PDF rect
        for (stroke in strokes) {
            for (pt in stroke.points) {
                val tx = pt.x * scale + offsetX
                val ty = pt.y * scale + offsetY
                assertTrue("Transformed x=$tx outside [$targetLeft..${targetLeft + targetWidth}]", tx in (targetLeft - 0.01f)..(targetLeft + targetWidth + 0.01f))
                assertTrue("Transformed y=$ty outside [$targetTop..${targetTop + targetHeight}]", ty in (targetTop - 0.01f)..(targetTop + targetHeight + 0.01f))
            }
        }
        assertEquals(targetLeft, minX * scale + offsetX, 0.01f)
        assertEquals(targetTop, minY * scale + offsetY, 0.01f)

        // Verify PDF import bitmap sizing helper preserves A4 aspect ratio within bounds
        val (importW, importH) = PdfNoteEngine.computeImportBitmapSize(pageWidth = 595, pageHeight = 842)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, importW)
        assertTrue(importH in 1..PdfNoteEngine.IMPORT_MAX_HEIGHT_PX)
    }

    @Test
    fun appModule_accessesFeatureCanvasObjectsVoiceDictationAndAudioRecorderSymbols() {
        // VoiceDictationHelper constants & exponential restart backoff from :feature:canvas-objects
        assertEquals(5_000, VoiceDictationHelper.COMPLETE_SILENCE_MS)
        assertEquals(3_500, VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS)
        assertEquals(3_000, VoiceDictationHelper.MINIMUM_SPEECH_MS)
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(0))
        assertEquals(VoiceDictationHelper.BASE_RESTART_DELAY_MS, VoiceDictationHelper.computeRestartBackoffMs(1))
        assertEquals(VoiceDictationHelper.BASE_RESTART_DELAY_MS * 2L, VoiceDictationHelper.computeRestartBackoffMs(2))
        assertEquals(VoiceDictationHelper.BASE_RESTART_DELAY_MS * 4L, VoiceDictationHelper.computeRestartBackoffMs(3))
        assertEquals(VoiceDictationHelper.MAX_RESTART_DELAY_MS, VoiceDictationHelper.computeRestartBackoffMs(5))
        assertEquals(VoiceDictationHelper.MAX_RESTART_DELAY_MS, VoiceDictationHelper.computeRestartBackoffMs(20))

        // AudioNoteRecorder.clampSeekPositionMs from :feature:canvas-objects
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = -250, durationMs = 30_000))
        assertEquals(12_500, AudioNoteRecorder.clampSeekPositionMs(positionMs = 12_500, durationMs = 30_000))
        assertEquals(30_000, AudioNoteRecorder.clampSeekPositionMs(positionMs = 45_000, durationMs = 30_000))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 5_000, durationMs = 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 5_000, durationMs = -100))

        // AudioPlaybackState & AudioRecorderStatus from :feature:canvas-objects
        val idle = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, idle.status)
        assertFalse(idle.isPlaying)
        assertFalse(idle.isPaused)
        assertEquals(0, idle.positionMs)
        assertEquals(0, idle.durationMs)

        val playing = idle.copy(
            status = AudioRecorderStatus.PLAYING,
            activeUri = "/data/audio_notes/voice_1.m4a",
            isPlaying = true,
            positionMs = 4_000,
            durationMs = 20_000
        )
        assertEquals(AudioRecorderStatus.PLAYING, playing.status)
        assertTrue(playing.isPlaying)

        val paused = playing.copy(
            status = AudioRecorderStatus.PAUSED,
            isPlaying = false,
            isPaused = true
        )
        assertEquals(AudioRecorderStatus.PAUSED, paused.status)
        assertTrue(paused.isPaused)
        assertEquals(
            setOf(
                AudioRecorderStatus.IDLE,
                AudioRecorderStatus.RECORDING,
                AudioRecorderStatus.PLAYING,
                AudioRecorderStatus.PAUSED
            ),
            AudioRecorderStatus.values().toSet()
        )
    }

    @Test
    fun backwardCompatibility_appCallersOfPdfImportDictationAndAudioRecorderRemainWiredCleanly() {
        val mainActivitySrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val viewModelSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        val screenSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val pdfEngineSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()

        // PdfNoteEngine.importPdfPagesAsImages & CanvasTableData decoding
        assertTrue(
            "PdfNoteEngine must expose importPdfPagesAsImages",
            pdfEngineSrc.contains("fun importPdfPagesAsImages(")
        )
        assertTrue(
            "PdfNoteEngine must decode CanvasTableData for table attachments",
            pdfEngineSrc.contains("CanvasTableData.decode(")
        )

        // MainActivity wires PdfNoteEngine.importPdfDocumentFile (v3.2.0 native PDF import) & ContinuousDictationController
        assertTrue(
            "MainActivity must invoke PdfNoteEngine.importPdfDocumentFile( or PdfNoteEngine.importPdfPagesAsImages(",
            mainActivitySrc.contains("PdfNoteEngine.importPdfDocumentFile(") ||
                mainActivitySrc.contains("PdfNoteEngine.importPdfPagesAsImages(")
        )
        assertTrue(
            "MainActivity must import and instantiate ContinuousDictationController from :feature:canvas-objects",
            mainActivitySrc.contains("import com.ideanotes.pro.voice.ContinuousDictationController") &&
                mainActivitySrc.contains("ContinuousDictationController(")
        )
        assertTrue(
            "MainActivity must forward onImportPdf, onStartDictation, and onToggleRecordAudio into IdeaNotesScreen",
            mainActivitySrc.contains("onImportPdf =") &&
                mainActivitySrc.contains("onStartDictation =") &&
                mainActivitySrc.contains("onToggleRecordAudio =")
        )

        // NotesViewModel wires AudioNoteRecorder from :feature:canvas-objects
        assertTrue(
            "NotesViewModel must import and instantiate AudioNoteRecorder",
            viewModelSrc.contains("import com.ideanotes.pro.media.AudioNoteRecorder") &&
                viewModelSrc.contains("AudioNoteRecorder(application)")
        )

        // IdeaNotesScreen wires PDF import, dictation, and audio recording/playback callbacks cleanly
        assertTrue(
            "IdeaNotesScreen must wire onImportPdf, onStartDictation, onToggleRecordAudio, and viewModel.toggleAudioPlayback",
            screenSrc.contains("onImportPdf()") &&
                screenSrc.contains("onStartDictation()") &&
                screenSrc.contains("onToggleRecordAudio") &&
                screenSrc.contains("viewModel.toggleAudioPlayback(")
        )
    }
}
