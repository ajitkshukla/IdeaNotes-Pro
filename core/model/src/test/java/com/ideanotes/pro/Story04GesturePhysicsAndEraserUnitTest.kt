package com.ideanotes.pro

import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.CanvasZoomHelper
import com.ideanotes.pro.ui.FlingVelocity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Pure-JVM JUnit 4 unit tests for STORY-04 gesture physics and transactional eraser:
 * [InkEngine] transactional erase APIs and [CanvasZoomHelper] pinch-pan / damped fling math.
 */
class Story04GesturePhysicsAndEraserUnitTest {

    private fun horizontalStroke(y: Float, idOffset: Long = 0L): InkStroke {
        return InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(x = 0f, y = y, timestamp = 100L + idOffset),
                InkPoint(x = 100f, y = y, timestamp = 120L + idOffset)
            )
        )
    }

    // --- InkEngine Transactional Eraser ---

    @Test
    fun inkEngine_transactionalEraseFiveStrokes_createsExactlyOneUndoEntry() {
        val fiveStrokes = (1..5).map { idx -> horizontalStroke(y = idx * 100f, idOffset = idx * 10L) }
        val engine = InkEngine()
        engine.load(fiveStrokes)

        assertEquals(5, engine.strokes.size)
        assertFalse(engine.canUndo)

        engine.beginEraseTransaction()
        for (idx in 1..5) {
            val removed = engine.eraseNearInTransaction(x = 50f, y = idx * 100f, radius = 20f)
            assertEquals("Expected stroke $idx to be erased", 1, removed)
            // Undo stack must not be mutated until endEraseTransaction() commits
            assertFalse(engine.canUndo)
        }

        assertTrue(engine.strokes.isEmpty())
        assertTrue(engine.endEraseTransaction())
        assertTrue(engine.canUndo)
        assertFalse(engine.canRedo)

        // Single undo restores all 5 strokes and empties the undo stack (proving exactly 1 entry)
        assertTrue(engine.undo())
        assertEquals(fiveStrokes, engine.strokes)
        assertFalse(engine.canUndo)
    }

    @Test
    fun inkEngine_transactionalEraseMisses_returnsFalseAndDoesNotPolluteUndoOrRedoStack() {
        val stroke1 = horizontalStroke(y = 100f, idOffset = 10L)
        val stroke2 = horizontalStroke(y = 200f, idOffset = 20L)
        val engine = InkEngine()
        engine.load(listOf(stroke1))
        assertTrue(engine.addStroke(stroke2))
        assertTrue(engine.undo())
        assertTrue(engine.canRedo)
        assertFalse(engine.canUndo)

        engine.beginEraseTransaction()
        assertEquals(0, engine.eraseNearInTransaction(x = 5000f, y = 5000f, radius = 24f))
        assertEquals(0, engine.eraseNearInTransaction(x = Float.NaN, y = 100f, radius = 24f))
        assertEquals(0, engine.eraseNearInTransaction(x = 50f, y = 100f, radius = -10f))
        assertFalse(engine.endEraseTransaction())

        assertEquals(listOf(stroke1), engine.strokes)
        assertFalse(engine.canUndo)
        assertTrue("Miss-only erase transaction must preserve redo stack", engine.canRedo)
    }

    @Test
    fun inkEngine_eraseNearInTransactionWithoutBegin_autoStartsCleanly() {
        val strokes = listOf(
            horizontalStroke(y = 100f, idOffset = 10L),
            horizontalStroke(y = 200f, idOffset = 20L),
            horizontalStroke(y = 300f, idOffset = 30L)
        )
        val engine = InkEngine()
        engine.load(strokes)

        // Do not call beginEraseTransaction() explicitly
        assertEquals(1, engine.eraseNearInTransaction(x = 50f, y = 100f, radius = 20f))
        assertEquals(1, engine.eraseNearInTransaction(x = 50f, y = 200f, radius = 20f))
        assertEquals(1, engine.strokes.size)
        assertFalse(engine.canUndo)

        assertTrue(engine.endEraseTransaction())
        assertTrue(engine.canUndo)

        // Single undo restores both erased strokes
        assertTrue(engine.undo())
        assertEquals(strokes, engine.strokes)
        assertFalse(engine.canUndo)
    }

    @Test
    fun inkEngine_redoAfterUndoingTransactionalErase_reErasesAllStrokesInOneStep() {
        val fiveStrokes = (1..5).map { idx -> horizontalStroke(y = idx * 100f, idOffset = idx * 10L) }
        val engine = InkEngine()
        engine.load(fiveStrokes)

        engine.beginEraseTransaction()
        for (idx in 1..5) {
            assertEquals(1, engine.eraseNearInTransaction(x = 50f, y = idx * 100f, radius = 20f))
        }
        assertTrue(engine.endEraseTransaction())
        assertTrue(engine.strokes.isEmpty())

        assertTrue(engine.undo())
        assertEquals(fiveStrokes, engine.strokes)
        assertTrue(engine.canRedo)

        assertTrue(engine.redo())
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.canRedo)
        assertTrue(engine.canUndo)
    }

    @Test
    fun inkEngine_beginEraseTransaction_isIdempotentMidTransaction() {
        val strokes = listOf(
            horizontalStroke(y = 100f, idOffset = 10L),
            horizontalStroke(y = 200f, idOffset = 20L)
        )
        val engine = InkEngine()
        engine.load(strokes)

        engine.beginEraseTransaction()
        assertEquals(1, engine.eraseNearInTransaction(x = 50f, y = 100f, radius = 20f))
        // Repeated begin call must not overwrite the original pre-transaction snapshot
        engine.beginEraseTransaction()
        assertEquals(1, engine.eraseNearInTransaction(x = 50f, y = 200f, radius = 20f))
        assertTrue(engine.endEraseTransaction())

        assertTrue(engine.undo())
        assertEquals(strokes, engine.strokes)
    }

    // --- CanvasZoomHelper.computeAtomicPinchPan ---

    @Test
    fun canvasZoomHelper_computeAtomicPinchPan_purePinchKeepsDocumentPointUnderFocusInvariant() {
        val oldZoom = 1.0f
        val scaleFactor = 2.0f
        val oldScrollX = 120f
        val oldScrollY = 240f
        val focusX = 300f
        val focusY = 180f

        val (docBeforeX, docBeforeY) = CanvasZoomHelper.screenToDoc(
            screenX = focusX,
            screenY = focusY,
            scrollX = oldScrollX,
            scrollY = oldScrollY,
            zoom = oldZoom
        )

        val result = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = scaleFactor,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = focusX,
            prevFocusY = focusY,
            currFocusX = focusX,
            currFocusY = focusY
        )

        assertEquals(2.0f, result.newZoom, 1e-4f)
        assertEquals(540f, result.newScrollX, 1e-4f)
        assertEquals(660f, result.newScrollY, 1e-4f)

        val (docAfterX, docAfterY) = CanvasZoomHelper.screenToDoc(
            screenX = focusX,
            screenY = focusY,
            scrollX = result.newScrollX,
            scrollY = result.newScrollY,
            zoom = result.newZoom
        )
        assertEquals(docBeforeX, docAfterX, 1e-3f)
        assertEquals(docBeforeY, docAfterY, 1e-3f)
    }

    @Test
    fun canvasZoomHelper_computeAtomicPinchPan_pureTwoFingerPanShiftsScrollByPrevMinusCurrFocus() {
        val oldZoom = 1.5f
        val oldScrollX = 200f
        val oldScrollY = 300f
        val prevFocusX = 400f
        val prevFocusY = 500f
        val currFocusX = 350f
        val currFocusY = 580f

        val result = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = 1.0f,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = prevFocusX,
            prevFocusY = prevFocusY,
            currFocusX = currFocusX,
            currFocusY = currFocusY
        )

        assertEquals(oldZoom, result.newZoom, 1e-4f)
        assertEquals(oldScrollX + (prevFocusX - currFocusX), result.newScrollX, 1e-3f)
        assertEquals(oldScrollY + (prevFocusY - currFocusY), result.newScrollY, 1e-3f)
    }

    @Test
    fun canvasZoomHelper_computeAtomicPinchPan_combinedPinchPanLocksDocumentPointAndClampsScroll() {
        val oldZoom = 1.0f
        val scaleFactor = 1.5f
        val oldScrollX = 100f
        val oldScrollY = 200f
        val prevFocusX = 200f
        val prevFocusY = 300f
        val currFocusX = 260f
        val currFocusY = 240f

        val (docPrevX, docPrevY) = CanvasZoomHelper.screenToDoc(
            screenX = prevFocusX,
            screenY = prevFocusY,
            scrollX = oldScrollX,
            scrollY = oldScrollY,
            zoom = oldZoom
        )

        val unclamped = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = scaleFactor,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = prevFocusX,
            prevFocusY = prevFocusY,
            currFocusX = currFocusX,
            currFocusY = currFocusY,
            maxScrollX = 2000f,
            maxScrollY = 2000f
        )

        assertEquals(1.5f, unclamped.newZoom, 1e-4f)
        assertEquals(190f, unclamped.newScrollX, 1e-3f)
        assertEquals(510f, unclamped.newScrollY, 1e-3f)

        val (docCurrX, docCurrY) = CanvasZoomHelper.screenToDoc(
            screenX = currFocusX,
            screenY = currFocusY,
            scrollX = unclamped.newScrollX,
            scrollY = unclamped.newScrollY,
            zoom = unclamped.newZoom
        )
        assertEquals(docPrevX, docCurrX, 1e-3f)
        assertEquals(docPrevY, docCurrY, 1e-3f)

        // Upper-bound scroll clamping
        val upperClamped = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = scaleFactor,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = prevFocusX,
            prevFocusY = prevFocusY,
            currFocusX = currFocusX,
            currFocusY = currFocusY,
            maxScrollX = 150f,
            maxScrollY = 400f
        )
        assertEquals(150f, upperClamped.newScrollX, 1e-4f)
        assertEquals(400f, upperClamped.newScrollY, 1e-4f)

        // Lower-bound scroll clamping to 0f and zoom clamping to MAX_ZOOM
        val lowerClamped = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = 2.0f,
            scaleFactor = 0.5f,
            oldScrollX = 10f,
            oldScrollY = 10f,
            prevFocusX = 200f,
            prevFocusY = 200f,
            currFocusX = 300f,
            currFocusY = 300f,
            maxScrollX = 1000f,
            maxScrollY = 1000f
        )
        assertEquals(1.0f, lowerClamped.newZoom, 1e-4f)
        assertEquals(0f, lowerClamped.newScrollX, 1e-4f)
        assertEquals(0f, lowerClamped.newScrollY, 1e-4f)
    }

    @Test
    fun canvasZoomHelper_computeAtomicPinchPan_sanitizesNonFiniteInputs() {
        val allNonFinite = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = Float.NaN,
            scaleFactor = Float.POSITIVE_INFINITY,
            oldScrollX = Float.NEGATIVE_INFINITY,
            oldScrollY = Float.NaN,
            prevFocusX = Float.POSITIVE_INFINITY,
            prevFocusY = Float.NaN,
            currFocusX = Float.NaN,
            currFocusY = Float.NEGATIVE_INFINITY,
            maxScrollX = Float.NaN,
            maxScrollY = Float.POSITIVE_INFINITY
        )

        assertTrue(allNonFinite.newZoom.isFinite())
        assertTrue(allNonFinite.newScrollX.isFinite())
        assertTrue(allNonFinite.newScrollY.isFinite())
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, allNonFinite.newZoom, 1e-4f)
        assertEquals(0f, allNonFinite.newScrollX, 1e-4f)
        assertEquals(0f, allNonFinite.newScrollY, 1e-4f)

        val nonPositiveScale = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = 1.5f,
            scaleFactor = -2f,
            oldScrollX = 100f,
            oldScrollY = 100f,
            prevFocusX = 200f,
            prevFocusY = 200f,
            currFocusX = 200f,
            currFocusY = 200f
        )
        assertEquals(1.5f, nonPositiveScale.newZoom, 1e-4f)
        assertEquals(100f, nonPositiveScale.newScrollX, 1e-3f)
        assertEquals(100f, nonPositiveScale.newScrollY, 1e-3f)
    }

    // --- CanvasZoomHelper.computeDampedFlingStep ---

    @Test
    fun canvasZoomHelper_computeDampedFlingStep_decaysMonotonicallyAndSnapsToStoppedBelowThreshold() {
        val dt = 0.016f
        val friction = 4.5f
        val stopThreshold = 25f

        var velocity = FlingVelocity(vx = 1200f, vy = -900f)
        val firstStep = CanvasZoomHelper.computeDampedFlingStep(
            vx = velocity.vx,
            vy = velocity.vy,
            dtSeconds = dt,
            friction = friction,
            stopThresholdPxPerSec = stopThreshold
        )
        val expectedDecay = exp(-friction * dt)
        assertFalse(firstStep.isStopped)
        assertEquals(1200f * expectedDecay, firstStep.vx, 1e-3f)
        assertEquals(-900f * expectedDecay, firstStep.vy, 1e-3f)

        var previousSpeed = hypot(velocity.vx, velocity.vy)
        velocity = firstStep
        var steps = 1
        while (!velocity.isStopped && steps < 200) {
            val currentSpeed = hypot(velocity.vx, velocity.vy)
            assertTrue("Expected monotonic speed decay at step $steps", currentSpeed < previousSpeed)
            assertTrue("Active fling speed must stay >= threshold", currentSpeed >= stopThreshold)
            previousSpeed = currentSpeed
            velocity = CanvasZoomHelper.computeDampedFlingStep(
                vx = velocity.vx,
                vy = velocity.vy,
                dtSeconds = dt,
                friction = friction,
                stopThresholdPxPerSec = stopThreshold
            )
            steps++
        }

        assertTrue("Fling should stop cleanly within 200 frames", velocity.isStopped)
        assertEquals(0f, velocity.vx, 0f)
        assertEquals(0f, velocity.vy, 0f)

        // Speed already below threshold snaps immediately to (0f, 0f)
        val belowThreshold = CanvasZoomHelper.computeDampedFlingStep(
            vx = 15f,
            vy = 15f,
            dtSeconds = dt,
            friction = friction,
            stopThresholdPxPerSec = stopThreshold
        )
        assertTrue(belowThreshold.isStopped)
        assertEquals(0f, belowThreshold.vx, 0f)
        assertEquals(0f, belowThreshold.vy, 0f)
    }

    @Test
    fun canvasZoomHelper_computeDampedFlingStep_sanitizesNonFiniteVelocityDtAndClampsDtBounds() {
        val nonFiniteCases = listOf(
            CanvasZoomHelper.computeDampedFlingStep(Float.NaN, 500f, 0.016f),
            CanvasZoomHelper.computeDampedFlingStep(500f, Float.POSITIVE_INFINITY, 0.016f),
            CanvasZoomHelper.computeDampedFlingStep(500f, 500f, Float.NaN),
            CanvasZoomHelper.computeDampedFlingStep(500f, 500f, Float.POSITIVE_INFINITY),
            CanvasZoomHelper.computeDampedFlingStep(500f, 500f, 0.016f, friction = Float.NaN),
            CanvasZoomHelper.computeDampedFlingStep(500f, 500f, 0.016f, stopThresholdPxPerSec = Float.POSITIVE_INFINITY)
        )

        for (result in nonFiniteCases) {
            assertTrue(result.vx.isFinite())
            assertTrue(result.vy.isFinite())
            assertTrue(result.isStopped)
            assertEquals(0f, result.vx, 0f)
            assertEquals(0f, result.vy, 0f)
        }

        // Negative dt clamps to 0f (no amplification)
        val negativeDt = CanvasZoomHelper.computeDampedFlingStep(vx = 400f, vy = -300f, dtSeconds = -0.05f)
        assertFalse(negativeDt.isStopped)
        assertEquals(400f, negativeDt.vx, 1e-4f)
        assertEquals(-300f, negativeDt.vy, 1e-4f)

        // Large dt clamps to 0.1f
        val largeDt = CanvasZoomHelper.computeDampedFlingStep(vx = 1000f, vy = 0f, dtSeconds = 1.0f, friction = 4.5f)
        assertEquals(1000f * exp(-0.45f), largeDt.vx, 1e-3f)
        assertEquals(0f, largeDt.vy, 1e-4f)
    }
}
