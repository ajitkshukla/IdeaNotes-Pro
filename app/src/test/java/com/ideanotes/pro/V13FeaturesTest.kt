package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenGesture
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextFormattingHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V13FeaturesTest {

    @Test
    fun draggableHandwriting_groupsNearbyWordStrokesTranslatesAndUndoes() {
        val engine = InkEngine()
        // Two nearby strokes forming one handwritten word ("Hi")
        val s1 = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 5f,
            points = listOf(InkPoint(100f, 100f, 10L), InkPoint(100f, 140f, 20L))
        )
        val s2 = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 5f,
            points = listOf(InkPoint(125f, 100f, 30L), InkPoint(125f, 140f, 40L))
        )
        // Far away stroke (different word)
        val far = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 5f,
            points = listOf(500f, 500f, 50L).let { listOf(InkPoint(500f, 500f, 50L), InkPoint(540f, 500f, 60L)) }
        )

        engine.addStroke(s1)
        engine.addStroke(s2)
        engine.addStroke(far)

        val group = engine.findStrokeGroupAt(100f, 120f)
        assertEquals(setOf(0, 1), group)

        assertTrue(engine.translateStrokes(group, dx = 80f, dy = 50f))
        assertEquals(180f, engine.strokes[0].points.first().x, 0.01f)
        assertEquals(150f, engine.strokes[0].points.first().y, 0.01f)
        assertEquals(205f, engine.strokes[1].points.first().x, 0.01f)
        // Far stroke untouched
        assertEquals(500f, engine.strokes[2].points.first().x, 0.01f)

        // Undo restores original coordinates
        assertTrue(engine.undo())
        assertEquals(100f, engine.strokes[0].points.first().x, 0.01f)
    }

    @Test
    fun scribbleDetector_detectsDenseScratchOutAndProtectsCursiveWriting() {
        // Dense back-and-forth scratch-out over x=[100..220], y=[100..132] (5 wide sweeps, density > 4.5x)
        val scribble = listOf(
            InkPoint(100f, 108f, 0L),
            InkPoint(160f, 110f, 20L),
            InkPoint(220f, 112f, 40L),
            InkPoint(150f, 114f, 60L),
            InkPoint(102f, 116f, 80L),
            InkPoint(165f, 118f, 100L),
            InkPoint(218f, 120f, 120L),
            InkPoint(155f, 122f, 140L),
            InkPoint(104f, 124f, 160L),
            InkPoint(168f, 126f, 180L),
            InkPoint(216f, 128f, 200L),
            InkPoint(145f, 130f, 220L),
            InkPoint(105f, 132f, 240L)
        )
        val bounds = PenGestureDetector.detectScribble(scribble)
        assertNotNull(bounds)
        assertEquals(100f, bounds!!.minX, 0.1f)
        assertEquals(220f, bounds.maxX, 0.1f)

        // Continuous cursive word ("hello" / "apple") with 6 tight loops progressing left-to-right must NOT trigger!
        val cursiveWord = listOf(
            InkPoint(100f, 140f, 0L),
            InkPoint(115f, 100f, 20L), InkPoint(106f, 105f, 35L), InkPoint(122f, 140f, 50L), // loop 1
            InkPoint(142f, 110f, 70L), InkPoint(132f, 115f, 85L), InkPoint(150f, 140f, 100L), // loop 2
            InkPoint(175f, 100f, 120L), InkPoint(164f, 108f, 135L), InkPoint(182f, 140f, 150L), // loop 3
            InkPoint(205f, 100f, 170L), InkPoint(194f, 108f, 185L), InkPoint(212f, 140f, 200L), // loop 4
            InkPoint(235f, 115f, 220L), InkPoint(224f, 120f, 235L), InkPoint(244f, 140f, 250L), // loop 5
            InkPoint(268f, 115f, 270L), InkPoint(258f, 122f, 285L), InkPoint(278f, 138f, 300L)  // loop 6
        )
        assertNull("Cursive word must NOT be misclassified as scribble", PenGestureDetector.detectScribble(cursiveWord))

        // Simple monotonic rightward stroke must NOT trigger scribble
        val normalStroke = (0..10).map { i ->
            InkPoint(100f + i * 15f, 200f, i * 20L)
        }
        assertNull(PenGestureDetector.detectScribble(normalStroke))
    }

    @Test
    fun scribbleDetector_detectsCompactVerticalScribbleOverShortNumber() {
        // Compact 24px wide x 30px tall up-down-up-down scratch over a short number like "256"
        val compactVerticalScribble = listOf(
            InkPoint(200f, 300f, 0L),
            InkPoint(204f, 330f, 20L),
            InkPoint(208f, 300f, 40L),
            InkPoint(212f, 330f, 60L),
            InkPoint(216f, 300f, 80L),
            InkPoint(220f, 330f, 100L),
            InkPoint(224f, 300f, 120L),
            InkPoint(222f, 330f, 140L)
        )
        val bounds = PenGestureDetector.detectScribble(compactVerticalScribble)
        assertNotNull("Compact vertical scribble must be detected", bounds)
        assertEquals(200f, bounds!!.minX, 0.1f)
        assertEquals(224f, bounds.maxX, 0.1f)
        assertEquals(300f, bounds.minY, 0.1f)
        assertEquals(330f, bounds.maxY, 0.1f)
    }

    @Test
    fun scribbleDetector_detectsDiagonalThreeReversalScribble() {
        // Diagonal back-and-forth scratch with 3 reversals (4 diagonal sweeps)
        val diagonalScribble = listOf(
            InkPoint(100f, 100f, 0L),
            InkPoint(120f, 120f, 20L),
            InkPoint(140f, 140f, 40L),
            InkPoint(120f, 120f, 60L),
            InkPoint(102f, 102f, 80L),
            InkPoint(122f, 122f, 100L),
            InkPoint(142f, 142f, 120L),
            InkPoint(122f, 122f, 140L),
            InkPoint(104f, 104f, 160L)
        )
        val bounds = PenGestureDetector.detectScribble(diagonalScribble)
        assertNotNull("Diagonal 3-reversal scribble must be detected", bounds)
        assertEquals(100f, bounds!!.minX, 0.1f)
        assertEquals(142f, bounds.maxX, 0.1f)
        assertEquals(100f, bounds.minY, 0.1f)
        assertEquals(142f, bounds.maxY, 0.1f)
    }

    @Test
    fun scribbleDetector_doesNotFlagLongCursiveWordWithManyVerticalLoops() {
        // Simulated cursive "minimum": width 300px, height 35px, moving steadily left-to-right
        val cursiveMinimum = (0..30).map { i ->
            val x = 50f + i * 10f
            val y = if (i % 2 == 0) 135f else 100f
            InkPoint(x, y, i * 18L)
        }
        assertNull(
            "Left-to-right cursive word with vertical loops must NOT trigger scribble",
            PenGestureDetector.detectScribble(cursiveMinimum)
        )
    }

    @Test
    fun eraseWordRange_atRightEdgeNewlineErasesWordAndPreservesLineBreak() {
        val erased = TextFormattingHelper.eraseWordRange("16*16 = 256\nNext", 11, 11)
        assertEquals("16*16 =\nNext", erased.text)
        assertTrue(erased.text.endsWith("\nNext"))
    }

    @Test
    fun scribbleEraseInBounds_andWordRangeEraseWorkCleanly() {
        val engine = InkEngine()
        engine.addStroke(
            InkStroke(0xFF000000L, 5f, false, listOf(InkPoint(120f, 120f, 1L), InkPoint(180f, 120f, 2L)))
        )
        engine.addStroke(
            InkStroke(0xFF000000L, 5f, false, listOf(InkPoint(400f, 400f, 3L), InkPoint(460f, 400f, 4L)))
        )
        val removed = engine.eraseInBounds(InkBounds(100f, 100f, 200f, 140f))
        assertEquals(1, removed)
        assertEquals(1, engine.strokes.size)

        // Typed word scribble-erase
        val erased = TextFormattingHelper.eraseWordRange("Hello wonderful world", 7, 13)
        assertEquals("Hello world", erased.text)
    }

    @Test
    fun shapeGenerator_createsAllShapesPreservesJsonAndExcludesFromOcr() {
        for (kind in ShapeKind.entries) {
            val shape = ShapeStrokeGenerator.generate(
                kind = kind,
                startX = 10f,
                startY = 20f,
                endX = 110f,
                endY = 120f,
                colorArgb = 0xFF1565C0L,
                strokeWidth = 6f,
                timestamp = 1000L
            )
            assertTrue("Shape $kind must have isShape=true", shape.isShape)
            assertTrue("Shape $kind must have points", shape.points.size >= 2)

            val encoded = StrokeJsonCodec.encode(listOf(shape))
            val decoded = StrokeJsonCodec.decode(encoded)
            assertEquals(1, decoded.size)
            assertTrue(decoded.first().isShape)
            assertTrue(InkEngine.filterForOcr(decoded).isEmpty())
        }
    }

    @Test
    fun textFormattingHelper_indentOutdentBulletsNumberingAndChecklist() {
        val base = "Alpha\nBeta"
        val indented = TextFormattingHelper.indentLines(base, 0, base.length)
        assertEquals("    Alpha\n    Beta", indented.text)

        val outdented = TextFormattingHelper.outdentLines(indented.text, 0, indented.text.length)
        assertEquals("Alpha\nBeta", outdented.text)

        val bulleted = TextFormattingHelper.toggleBulletList(base, 0, base.length)
        assertEquals("• Alpha\n• Beta", bulleted.text)

        val numbered = TextFormattingHelper.toggleNumberedList(bulleted.text, 0, bulleted.text.length)
        assertEquals("1. Alpha\n2. Beta", numbered.text)

        val checklist = TextFormattingHelper.toggleChecklist(numbered.text, 0, numbered.text.length)
        assertEquals("☐ Alpha\n☐ Beta", checklist.text)

        val checked = TextFormattingHelper.toggleChecklist(checklist.text, 0, checklist.text.length)
        assertEquals("☑ Alpha\n☑ Beta", checked.text)
    }

    @Test
    fun penShortcuts_detectSpaceNewLineCaretAndInsertWordsBetweenWords() = runTest {
        // 1. Vertical line `|` -> InsertSpace
        val verticalLine = listOf(
            InkPoint(100f, 50f, 0L),
            InkPoint(102f, 80f, 20L),
            InkPoint(101f, 110f, 40L)
        )
        assertTrue(PenGestureDetector.detectPenShortcutOverText(verticalLine) is PenGesture.InsertSpace)

        // 2. Return gesture `↵` (down then left) -> InsertNewLine
        val returnGesture = listOf(
            InkPoint(200f, 50f, 0L),
            InkPoint(200f, 70f, 20L),
            InkPoint(200f, 95f, 40L),
            InkPoint(165f, 95f, 60L),
            InkPoint(130f, 94f, 80L)
        )
        assertTrue(PenGestureDetector.detectPenShortcutOverText(returnGesture) is PenGesture.InsertNewLine)

        // 3. Caret `^` -> InsertCaret
        val caretGesture = listOf(
            InkPoint(100f, 100f, 0L),
            InkPoint(125f, 60f, 20L),
            InkPoint(150f, 100f, 40L)
        )
        assertTrue(PenGestureDetector.detectPenShortcutOverText(caretGesture) is PenGesture.InsertCaret)

        // 4. Insert words cleanly between existing words via NotesCoordinator
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag = "en-US"
            override suspend fun ensureModelDownloaded() = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>) = Result.success("very")
        }
        val ai = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String) =
                Result.success("")
        }
        val coordinator = NotesCoordinator(repo, recognizer, ai)
        coordinator.createNewNote(initialTitle = "Draft", initialBody = "This is good")
        coordinator.addStroke(
            InkStroke(0xFF000000L, 5f, false, listOf(InkPoint(10f, 200f, 1L), InkPoint(50f, 200f, 2L)))
        )
        coordinator.refreshHandwritingPreview()
        // Offset 8 is right between "This is " and "good"
        coordinator.commitHandwritingPreview(insertAtOffset = 8)
        assertEquals("This is very good", coordinator.uiState.value.body)
    }

    @Test
    fun drawMode_sketchesExcludedFromOcrAndPreservedWhenConvertingHandwriting() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag = "en-US"
            override suspend fun ensureModelDownloaded() = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                assertTrue("Drawing strokes must never be sent to OCR", strokes.none { it.isDrawing })
                return Result.success("Caption")
            }
        }
        val ai = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String) =
                Result.success("")
        }
        val coordinator = NotesCoordinator(repo, recognizer, ai)
        coordinator.createNewNote(initialTitle = "Sketch", initialBody = "")

        val sketchStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(InkPoint(50f, 50f, 10L), InkPoint(90f, 90f, 20L)),
            isDrawing = true
        )
        val handwritingStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(InkPoint(200f, 200f, 30L), InkPoint(260f, 200f, 40L)),
            isDrawing = false
        )

        coordinator.addStroke(sketchStroke)
        coordinator.addStroke(handwritingStroke)

        // JSON round-trip preserves isDrawing
        val decoded = StrokeJsonCodec.decode(StrokeJsonCodec.encode(listOf(sketchStroke, handwritingStroke)))
        assertTrue(decoded[0].isDrawing)
        assertFalse(decoded[1].isDrawing)

        // Live preview & double-tap commit convert ONLY handwriting and preserve the drawing sketch!
        coordinator.refreshHandwritingPreview()
        assertEquals("Caption", coordinator.uiState.value.liveHandwritingPreview)
        coordinator.commitHandwritingPreview()

        assertEquals("Caption", coordinator.uiState.value.body)
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.strokes.single().isDrawing)
    }
}
