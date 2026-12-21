package com.ideanotes.pro

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import com.ideanotes.pro.ui.CanvasInputMode
import com.ideanotes.pro.ui.StylusInterceptFrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class StylusTakeoverTest {
    private val view = StylusInterceptFrameLayout(RuntimeEnvironment.getApplication())
    private val pinch = mutableListOf<Boolean>()
    private val pen = mutableListOf<Pair<Int, Int>>()
    private var flings = 0
    private var dispatchThroughParent = false
    private var mode = CanvasInputMode.WRITING
    private val delivered = mutableListOf<Int>()
    private var time = 10L

    init {
        view.shouldInterceptMotionEvent = { it.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS }
        view.onPinchStateChanged = { pinch.add(it) }
        view.onTwoFingerFling = { _, _ -> flings++ }
        view.onInterceptedMotionEvent = { pen.add(it.actionMasked to it.getPointerId(0)) }
    }

    // ID 7 is the stylus. The other IDs represent resting fingers.
    private fun send(action: Int, index: Int, vararg ids: Int, intercept: Boolean = false, vertical: Float? = null, major: Float = 0f, spread: Float = 40f) {
        time += 10L
        val props = Array(ids.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = ids[i]
                toolType = if (id == 7) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(ids.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = if (vertical == null) ids[i] * spread + time.toFloat() else 120f
                y = vertical ?: 50f
                touchMajor = major
                pressure = 0.5f
            }
        }
        val event = MotionEvent.obtain(
            10L, time, action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            ids.size, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            assertTrue(when {
                dispatchThroughParent -> view.dispatchTouchEvent(event)
                intercept -> view.onInterceptTouchEvent(event)
                else -> view.onTouchEvent(event)
            })
        } finally {
            event.recycle()
        }
    }

    private fun assertStroke() {
        assertEquals(listOf(MotionEvent.ACTION_DOWN to 7, MotionEvent.ACTION_MOVE to 7, MotionEvent.ACTION_UP to 7), pen)
        assertEquals(0, flings)
    }

    @Test
    fun penStopsMovingPinchAndTracksPointerAfterPalmLift() {
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 2, intercept = true)
        send(MotionEvent.ACTION_MOVE, 0, 1, 2)
        send(MotionEvent.ACTION_POINTER_DOWN, 2, 1, 2, 7)
        assertEquals(listOf(true, false), pinch)
        send(MotionEvent.ACTION_POINTER_UP, 0, 1, 2, 7)
        send(MotionEvent.ACTION_MOVE, 0, 2, 7)
        send(MotionEvent.ACTION_POINTER_UP, 1, 2, 7)
        assertStroke()
    }

    @Test
    fun palmFirstAndAnotherFingerRestingDuringPenStroke() {
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 7, intercept = true)
        send(MotionEvent.ACTION_POINTER_DOWN, 2, 1, 7, 2)
        send(MotionEvent.ACTION_MOVE, 0, 1, 7, 2)
        send(MotionEvent.ACTION_POINTER_UP, 1, 1, 7, 2)
        assertTrue(pinch.isEmpty())
        assertStroke()
    }

    private fun attachChild() {
        dispatchThroughParent = true
        view.reserveTouchForNavigation = { mode == CanvasInputMode.WRITING }
        view.onPenContact = { mode = CanvasInputMode.WRITING }
        view.addView(object : View(view.context) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                delivered.add(event.actionMasked)
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    parent.requestDisallowInterceptTouchEvent(true)
                }
                return true
            }
        }, 1000, 300)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 1000, 300)
    }

    @Test fun penAfterTypingBlocksImmediateAndDelayedPalmTapsUntilTypeIsChosenAgain() {
        attachChild()
        mode = CanvasInputMode.TYPING
        send(MotionEvent.ACTION_DOWN, 0, 7)
        send(MotionEvent.ACTION_MOVE, 0, 7)
        send(MotionEvent.ACTION_UP, 0, 7)
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_UP, 0, 1)
        time += 500L
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertStroke()
        assertTrue(delivered.isEmpty())
        mode = CanvasInputMode.TYPING
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), delivered)
    }

    @Test fun moveExemptionAppliesOnlyToFingerDownOnAnEligibleCard() {
        attachChild()
        var move = true
        view.allowCardTouch = { event -> move && event.x < 110f }
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_MOVE, 0, 1)
        send(MotionEvent.ACTION_UP, 0, 1)
        val drag = listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)
        assertEquals(drag, delivered)
        // Outside the card, and again on it after leaving Move, a palm must be ignored.
        send(MotionEvent.ACTION_DOWN, 0, 4)
        send(MotionEvent.ACTION_UP, 0, 4)
        move = false
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertEquals(drag, delivered)
        assertTrue(pen.isEmpty())
    }

    @Test fun penTakesOverFromChildWithInterceptionDisabled() {
        attachChild()
        mode = CanvasInputMode.TYPING
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 7)
        send(MotionEvent.ACTION_POINTER_UP, 0, 1, 7)
        send(MotionEvent.ACTION_MOVE, 0, 7)
        send(MotionEvent.ACTION_UP, 0, 7)
        assertStroke()
        assertEquals(CanvasInputMode.WRITING, mode)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), delivered)
    }

    @Test fun reservedTouchCanNavigateOrYieldToPenWithoutActivatingChild() {
        attachChild()
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 2)
        send(MotionEvent.ACTION_MOVE, 0, 1, 2)
        send(MotionEvent.ACTION_POINTER_UP, 1, 1, 2)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertEquals(listOf(true, false), pinch)
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 7)
        send(MotionEvent.ACTION_MOVE, 0, 1, 7)
        send(MotionEvent.ACTION_POINTER_UP, 1, 1, 7)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertTrue(delivered.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), pen.map { it.first })
    }

    @Test fun reservedVerticalDragPansWithoutInkZoomOrChildEvents() {
        attachChild()
        val moves = mutableListOf<Float>()
        view.onPinchPan = { scale, oldX, oldY, x, y ->
            assertEquals(1f, scale, 0f)
            assertEquals(oldX, x, 0f)
            moves.add(y - oldY)
        }
        fun finger(action: Int, y: Float, major: Float = 0f) =
            send(action, 0, 1, vertical = y, major = major)

        finger(MotionEvent.ACTION_DOWN, 250f)
        finger(MotionEvent.ACTION_MOVE, 249f)
        assertTrue(moves.isEmpty())
        finger(MotionEvent.ACTION_MOVE, 125f)
        finger(MotionEvent.ACTION_MOVE, 75f)
        finger(MotionEvent.ACTION_UP, 75f)
        assertTrue(moves.isNotEmpty())
        assertEquals(-50f, moves.last(), 0.01f)
        moves.clear()
        val palm = 80f * view.resources.displayMetrics.density
        finger(MotionEvent.ACTION_DOWN, 240f, palm)
        finger(MotionEvent.ACTION_MOVE, 120f, palm)
        finger(MotionEvent.ACTION_MOVE, 50f, palm)
        finger(MotionEvent.ACTION_UP, 50f, palm)
        assertTrue(moves.isEmpty())
        assertTrue(pinch.isEmpty())
        assertTrue(delivered.isEmpty())
        assertTrue(pen.isEmpty())
        assertEquals(0, flings)
    }

    @Test fun reservedDragCannotResumeOnRemainingPalmAfterPenOrPinch() {
        attachChild()
        var pans = 0
        view.onPinchPan = { _, _, _, _, _ -> pans++ }
        for (second in listOf(7, 2)) {
            val before = pans
            send(MotionEvent.ACTION_DOWN, 0, 1)
            time += 100L
            send(MotionEvent.ACTION_MOVE, 0, 1)
            send(MotionEvent.ACTION_MOVE, 0, 1)
            assertTrue(pans > before)
            send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, second)
            send(MotionEvent.ACTION_MOVE, 0, 1, second)
            send(MotionEvent.ACTION_POINTER_UP, 1, 1, second)
            val afterLift = pans
            time += 100L
            send(MotionEvent.ACTION_MOVE, 0, 1)
            send(MotionEvent.ACTION_MOVE, 0, 1)
            send(MotionEvent.ACTION_UP, 0, 1)
            assertEquals(afterLift, pans)
        }
        assertEquals(listOf(true, false), pinch)
        assertEquals(
            listOf(MotionEvent.ACTION_DOWN to 7, MotionEvent.ACTION_MOVE to 7, MotionEvent.ACTION_UP to 7),
            pen
        )
        assertTrue(delivered.isEmpty())
    }

    @Test fun twoFingerTranslationIgnoresSmallSpanJitterButAllowsIntentionalPinch() {
        attachChild()
        val scales = mutableListOf<Float>()
        val pans = mutableListOf<Float>()
        view.onPinchPan = { scale, oldX, _, x, _ ->
            scales.add(scale)
            pans.add(x - oldX)
        }
        send(MotionEvent.ACTION_DOWN, 0, 1)
        send(MotionEvent.ACTION_POINTER_DOWN, 1, 1, 2)
        send(MotionEvent.ACTION_MOVE, 0, 1, 2, spread = 41f)
        send(MotionEvent.ACTION_MOVE, 0, 1, 2, spread = 39f)
        assertEquals(listOf(1f, 1f), scales)
        assertTrue(pans.all { it > 0f })
        send(MotionEvent.ACTION_MOVE, 0, 1, 2, spread = 65f)
        assertTrue(scales.last() > 1f)
        send(MotionEvent.ACTION_POINTER_UP, 1, 1, 2)
        send(MotionEvent.ACTION_UP, 0, 1)
        assertTrue(pen.isEmpty())
    }

}
