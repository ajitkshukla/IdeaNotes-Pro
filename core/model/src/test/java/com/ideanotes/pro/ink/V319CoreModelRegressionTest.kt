package com.ideanotes.pro.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 regression tests for IdeaNotes Pro v3.1.9 `:core:model` fixes:
 * - [AdaptiveInkColorPolicy.resolveIsDarkPaper] exhaustive 8-combination truth table
 * - [InkEngine.deleteStrokeReferences] identity-based deletion & undo/redo fidelity
 * - `clearEraseTransaction()` across all non-transactional [InkEngine] mutators
 */
class V319CoreModelRegressionTest {

    private fun makeStroke(
        x0: Float = 10f,
        y0: Float = 10f,
        x1: Float = 100f,
        y1: Float = 10f,
        colorArgb: Long = 0xFF1A1C1EL,
        width: Float = 4f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false,
        t0: Long = 100L
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = width,
        isHighlighter = isHighlighter,
        isShape = isShape,
        isDrawing = isDrawing,
        points = listOf(
            InkPoint(x = x0, y = y0, timestamp = t0, pressure = 0.5f),
            InkPoint(x = x1, y = y1, timestamp = t0 + 16L, pressure = 0.5f)
        )
    )

    // -------------------------------------------------------------------------
    // 1. AdaptiveInkColorPolicy.resolveIsDarkPaper (all 8 boolean combinations)
    // -------------------------------------------------------------------------

    @Test
    fun resolveIsDarkPaper_exhaustiveTruthTableAcrossAll8BooleanCombinations() {
        // Formula: !eInkMode && (isDarkPaperTemplate || darkMode)
        val cases = listOf(
            // (isDarkPaperTemplate, darkMode, eInkMode) -> expected
            Triple(false, false, false) to false,
            Triple(false, false, true) to false,
            Triple(false, true, false) to true,
            Triple(false, true, true) to false,
            Triple(true, false, false) to true,
            Triple(true, false, true) to false,
            Triple(true, true, false) to true,
            Triple(true, true, true) to false
        )

        assertEquals(8, cases.size)
        for ((inputs, expected) in cases) {
            val (isDarkTemplate, darkMode, eInkMode) = inputs
            assertEquals(
                "resolveIsDarkPaper(isDarkPaperTemplate=$isDarkTemplate, darkMode=$darkMode, eInkMode=$eInkMode)",
                expected,
                AdaptiveInkColorPolicy.resolveIsDarkPaper(
                    isDarkPaperTemplate = isDarkTemplate,
                    darkMode = darkMode,
                    eInkMode = eInkMode
                )
            )
        }
    }

    @Test
    fun resolveIsDarkPaper_eInkModeAlwaysForcesLightPaperAndKeepsBlackInkDark() {
        val blackInk = 0xFF000000L
        val charcoalInk = 0xFF1A1C1EL

        for (isDarkTemplate in listOf(false, true)) {
            for (darkMode in listOf(false, true)) {
                val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper(
                    isDarkPaperTemplate = isDarkTemplate,
                    darkMode = darkMode,
                    eInkMode = true
                )
                assertFalse(
                    "E-Ink mode must always resolve to light paper (template=$isDarkTemplate, darkMode=$darkMode)",
                    isDarkPaper
                )
                assertEquals(
                    blackInk,
                    AdaptiveInkColorPolicy.resolveStrokeDisplayColor(blackInk, isDarkCanvas = isDarkPaper)
                )
                assertEquals(
                    charcoalInk,
                    AdaptiveInkColorPolicy.resolveStrokeDisplayColor(charcoalInk, isDarkCanvas = isDarkPaper)
                )
            }
        }
    }

    @Test
    fun resolveIsDarkPaper_darkTemplateInLightMode_adaptsBlackInkToWarmLightInk() {
        val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper(
            isDarkPaperTemplate = true,
            darkMode = false,
            eInkMode = false
        )
        assertTrue("DARK paper template in light mode must resolve to dark paper", isDarkPaper)
        assertEquals(
            AdaptiveInkColorPolicy.DARK_CANVAS_INK_ARGB,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF1A1C1EL, isDarkCanvas = isDarkPaper)
        )
    }

    // -------------------------------------------------------------------------
    // 2. InkEngine.deleteStrokeReferences (identity-based deletion + undo/redo)
    // -------------------------------------------------------------------------

    @Test
    fun deleteStrokeReferences_deletesByObjectIdentityAndPreservesStructurallyIdenticalNewStrokes() {
        val engine = InkEngine()
        val snapStroke = makeStroke(x0 = 20f, y0 = 30f, x1 = 120f, y1 = 30f, t0 = 500L)
        val newIdenticalStroke = makeStroke(x0 = 20f, y0 = 30f, x1 = 120f, y1 = 30f, t0 = 500L)
        val otherStroke = makeStroke(x0 = 20f, y0 = 90f, x1 = 120f, y1 = 90f, t0 = 600L)

        // Confirm structural equality but distinct JVM identity
        assertEquals(snapStroke, newIdenticalStroke)
        assertFalse(snapStroke === newIdenticalStroke)

        engine.addStroke(snapStroke)
        engine.addStroke(otherStroke)
        // User writes a new stroke with identical geometry after OCR snapshot was taken
        engine.addStroke(newIdenticalStroke)
        assertEquals(3, engine.strokes.size)

        val removed = engine.deleteStrokeReferences(listOf(snapStroke))
        assertEquals(1, removed)
        assertEquals(2, engine.strokes.size)
        assertSame(otherStroke, engine.strokes[0])
        assertSame(newIdenticalStroke, engine.strokes[1])
        assertTrue(engine.canUndo)
        assertFalse(engine.canRedo)

        // Undo restores the deleted snapshot stroke cleanly
        assertTrue(engine.undo())
        assertEquals(3, engine.strokes.size)
        assertSame(snapStroke, engine.strokes[0])
        assertSame(otherStroke, engine.strokes[1])
        assertSame(newIdenticalStroke, engine.strokes[2])
        assertTrue(engine.canRedo)

        // Redo re-applies the identity deletion
        assertTrue(engine.redo())
        assertEquals(2, engine.strokes.size)
        assertSame(otherStroke, engine.strokes[0])
        assertSame(newIdenticalStroke, engine.strokes[1])
    }

    @Test
    fun deleteStrokeReferences_handlesEmptyTargetsNonMatchingCopiesAndDuplicates() {
        val engine = InkEngine()
        assertEquals(0, engine.deleteStrokeReferences(emptyList()))

        val s1 = makeStroke(x0 = 10f, y0 = 10f, x1 = 50f, y1 = 10f)
        val s2 = makeStroke(x0 = 10f, y0 = 60f, x1 = 50f, y1 = 60f)
        engine.load(listOf(s1, s2))

        // Empty target list is a no-op
        assertEquals(0, engine.deleteStrokeReferences(emptyList()))
        assertFalse(engine.canUndo)

        // Structurally equal copy that is not the same reference deletes 0 strokes and pushes no undo
        val copyOfS1 = s1.copy()
        assertEquals(s1, copyOfS1)
        assertEquals(0, engine.deleteStrokeReferences(listOf(copyOfS1)))
        assertEquals(2, engine.strokes.size)
        assertFalse(engine.canUndo)

        // Duplicate references in targets still count each removed stroke once
        assertEquals(1, engine.deleteStrokeReferences(listOf(s1, s1)))
        assertEquals(1, engine.strokes.size)
        assertSame(s2, engine.strokes[0])
        assertTrue(engine.canUndo)
    }

    // -------------------------------------------------------------------------
    // 3. clearEraseTransaction() across ALL non-transactional InkEngine mutators
    // -------------------------------------------------------------------------

    private fun seedEngineWithOpenDirtyEraseTransaction(): Pair<InkEngine, List<InkStroke>> {
        val engine = InkEngine()
        val s0 = makeStroke(x0 = 0f, y0 = 0f, x1 = 50f, y1 = 0f, t0 = 100L)       // erased in tx
        val s1 = makeStroke(x0 = 200f, y0 = 200f, x1 = 260f, y1 = 200f, t0 = 200L) // surviving OCR stroke
        val s2 = makeStroke(x0 = 400f, y0 = 400f, x1 = 460f, y1 = 400f, t0 = 300L, isDrawing = true)
        engine.load(listOf(s0, s1, s2))

        engine.beginEraseTransaction()
        val erased = engine.eraseNearInTransaction(25f, 0f, radius = 15f)
        assertEquals("Expected s0 to be erased inside open transaction", 1, erased)
        assertEquals(2, engine.strokes.size)
        return engine to listOf(s0, s1, s2)
    }

    @Test
    fun clearEraseTransaction_isInvokedByAllNonTransactionalMutatorsSoStaleEndCannotCorruptHistory() {
        // 1. load()
        run {
            val (engine, strokes) = seedEngineWithOpenDirtyEraseTransaction()
            engine.load(listOf(strokes[1]))
            assertFalse("load() must clear open erase transaction", engine.endEraseTransaction())
            assertFalse(engine.canUndo)
        }

        // 2. addStroke()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(engine.addStroke(makeStroke(x0 = 600f, y0 = 600f, x1 = 650f, y1 = 600f)))
            assertFalse("addStroke() must clear open erase transaction", engine.endEraseTransaction())
            assertTrue(engine.undo())
            assertEquals(2, engine.strokes.size)
        }

        // 3. undo()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            // Even when undoStack is empty, undo() calls clearEraseTransaction() first
            assertFalse(engine.undo())
            assertFalse("undo() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 4. redo()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertFalse(engine.redo())
            assertFalse("redo() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 5. clear()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(engine.clear())
            assertFalse("clear() must clear open erase transaction", engine.endEraseTransaction())
            assertEquals(0, engine.strokes.size)
            assertTrue(engine.undo())
            assertEquals(2, engine.strokes.size)
        }

        // 6. clearOcrStrokes()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(engine.clearOcrStrokes())
            assertFalse("clearOcrStrokes() must clear open erase transaction", engine.endEraseTransaction())
            assertEquals(1, engine.strokes.size)
        }

        // 7. lockPendingOcrStrokesAsInk()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(1, engine.lockPendingOcrStrokesAsInk())
            assertFalse("lockPendingOcrStrokesAsInk() must clear open erase transaction", engine.endEraseTransaction())
            assertTrue(engine.strokes.all { it.isDrawing })
        }

        // 8. eraseNear()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(1, engine.eraseNear(230f, 200f, radius = 15f))
            assertFalse("eraseNear() must clear open erase transaction", engine.endEraseTransaction())
            assertEquals(1, engine.strokes.size)
        }

        // 9. eraseInBounds()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(1, engine.eraseInBounds(InkBounds(190f, 190f, 270f, 210f)))
            assertFalse("eraseInBounds() must clear open erase transaction", engine.endEraseTransaction())
            assertEquals(1, engine.strokes.size)
        }

        // 10. translateStrokes()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(engine.translateStrokes(setOf(0), dx = 15f, dy = 20f))
            assertFalse("translateStrokes() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 11. deleteStrokes()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(1, engine.deleteStrokes(setOf(0)))
            assertFalse("deleteStrokes() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 12. deleteStrokeReferences()
        run {
            val (engine, strokes) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(1, engine.deleteStrokeReferences(listOf(strokes[1])))
            assertFalse("deleteStrokeReferences() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 13. recolorStrokes()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(engine.recolorStrokes(setOf(0), newColorArgb = 0xFF1565C0L))
            assertFalse("recolorStrokes() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 14. duplicateStrokes()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertEquals(setOf(2), engine.duplicateStrokes(setOf(0)))
            assertFalse("duplicateStrokes() must clear open erase transaction", engine.endEraseTransaction())
        }

        // 15. replaceStrokesAndLock()
        run {
            val (engine, _) = seedEngineWithOpenDirtyEraseTransaction()
            assertTrue(
                engine.replaceStrokesAndLock(
                    indicesToDelete = emptySet(),
                    indicesToLockAsDrawing = setOf(0),
                    replacementStrokes = listOf(makeStroke(x0 = 700f, y0 = 700f, x1 = 740f, y1 = 700f))
                )
            )
            assertFalse("replaceStrokesAndLock() must clear open erase transaction", engine.endEraseTransaction())
        }
    }
}
