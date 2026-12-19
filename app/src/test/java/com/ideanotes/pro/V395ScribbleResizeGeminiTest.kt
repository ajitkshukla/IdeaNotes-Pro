package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextFormattingHelper
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V395ScribbleResizeGeminiTest {

    private fun rootDir(): File {
        val direct = File("settings.gradle.kts")
        if (direct.exists()) return File(".").canonicalFile
        return File("..").canonicalFile
    }

    @Test
    fun multiWordScribble_erasesAllHeavilyCoveredWords() {
        val text = "Market falls and rises"
        // 10px per glyph; scratch across "falls and" (indices 7..15 => 70f..160f)
        val edited = TextFormattingHelper.eraseScribbledWord(text, 0, text.length, 68f, 162f) {
            it * 10f to (it + 1) * 10f
        }
        assertNotNull(edited)
        assertEquals("Market rises", edited!!.text)
    }

    @Test
    fun textBoxScribble_erasesOverlappedWordInBox() {
        val box = "hello world\nsecond line here"
        val updated = TextFormattingHelper.eraseScribbledTextInBox(box, 0.45f, 0.95f, 0.25f)
        assertEquals("hello\nsecond line here", updated)
    }

    @Test
    fun coordinatorResizeStrokes_updatesStatePersistsAndSupportsUndo() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val stubAi = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> =
                Result.success("")
        }
        val coordinator = NotesCoordinator(repo, recognizer, stubAi)
        coordinator.createNewNote(initialTitle = "Resize Test")
        val shape = ShapeStrokeGenerator.generate(ShapeKind.RECTANGLE, 100f, 100f, 200f, 180f, 0xFF1565C0L, 4f, 10L)
        coordinator.addStroke(shape)

        assertTrue(coordinator.resizeStrokes(setOf(0), InkBounds(100f, 100f, 320f, 260f)))
        val b = requireNotNull(coordinator.uiState.value.strokes[0].boundingBox())
        assertEquals(320f, b.maxX, 0.01f)
        assertEquals(260f, b.maxY, 0.01f)

        coordinator.undoStroke()
        assertEquals(200f, requireNotNull(coordinator.uiState.value.strokes[0].boundingBox()).maxX, 0.01f)
    }

    @Test
    fun v395SourceContracts_preserveEmbeddedWebViewAndCanvasInvariants() {
        val root = rootDir()
        val account = File(root, "app/src/main/java/com/ideanotes/pro/ui/AccountAssistant.kt").readText()
        assertTrue(account.contains("WebView("))
        assertTrue(account.contains("CookieManager.getInstance().setAcceptThirdPartyCookies"))
        assertTrue(account.contains("detectHorizontalDragGestures"))

        val canvas = File(root, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertEquals(2, Regex("""\bPath\(\)""").findAll(canvas).count())
        assertTrue(canvas.contains("ShapeResizeHelper.hitTestHandle"))
        assertTrue(canvas.contains("PenInkGesture.erasedInkTargets"))

        val screen = File(root, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(screen.contains("var showSidebar by rememberSaveable { mutableStateOf(false) }"))
        assertTrue(screen.contains("onResizeStrokes = viewModel::resizeStrokes"))
    }
}
