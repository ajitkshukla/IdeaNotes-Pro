package com.ideanotes.pro

import android.view.InputDevice
import android.view.MotionEvent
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
    private var time = 10L

    init {
        view.shouldInterceptMotionEvent = { it.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS }
        view.onPinchStateChanged = { pinch.add(it) }
        view.onTwoFingerFling = { _, _ -> flings++ }
        view.onInterceptedMotionEvent = { pen.add(it.actionMasked to it.getPointerId(0)) }
    }

    // ID 7 is the stylus. The other IDs represent resting fingers.
    private fun send(action: Int, index: Int, vararg ids: Int, intercept: Boolean = false) {
        time += 10L
        val props = Array(ids.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = ids[i]
                toolType = if (id == 7) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(ids.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = ids[i] * 40f + time.toFloat()
                y = 50f
                pressure = 0.5f
            }
        }
        val event = MotionEvent.obtain(
            10L, time, action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            ids.size, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            assertTrue(if (intercept) view.onInterceptTouchEvent(event) else view.onTouchEvent(event))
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
}
