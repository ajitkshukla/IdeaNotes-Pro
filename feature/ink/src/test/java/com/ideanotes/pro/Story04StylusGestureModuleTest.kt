package com.ideanotes.pro

import com.ideanotes.pro.ui.CanvasZoomHelper
import com.ideanotes.pro.ui.FlingVelocity
import com.ideanotes.pro.ui.StylusInterceptFrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier
import kotlin.jvm.functions.Function1
import kotlin.jvm.functions.Function2
import kotlin.jvm.functions.Function3
import kotlin.jvm.functions.Function5
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

class Story04StylusGestureModuleTest {

    @Test
    fun stylusInterceptFrameLayout_exposesPinchPanFlingAndLegacyCallbacks() {
        val clazz = StylusInterceptFrameLayout::class.java

        val getOnPinchPan = clazz.getMethod("getOnPinchPan")
        val setOnPinchPan = clazz.getMethod("setOnPinchPan", Function5::class.java)
        assertEquals(Function5::class.java, getOnPinchPan.returnType)
        assertTrue(Modifier.isPublic(getOnPinchPan.modifiers))
        assertTrue(Modifier.isPublic(setOnPinchPan.modifiers))

        val getOnTwoFingerFling = clazz.getMethod("getOnTwoFingerFling")
        val setOnTwoFingerFling = clazz.getMethod("setOnTwoFingerFling", Function2::class.java)
        assertEquals(Function2::class.java, getOnTwoFingerFling.returnType)
        assertTrue(Modifier.isPublic(getOnTwoFingerFling.modifiers))
        assertTrue(Modifier.isPublic(setOnTwoFingerFling.modifiers))

        val getOnPinchZoom = clazz.getMethod("getOnPinchZoom")
        val setOnPinchZoom = clazz.getMethod("setOnPinchZoom", Function3::class.java)
        assertEquals(Function3::class.java, getOnPinchZoom.returnType)
        assertTrue(Modifier.isPublic(getOnPinchZoom.modifiers))
        assertTrue(Modifier.isPublic(setOnPinchZoom.modifiers))

        val getOnPredictedStylusPoint = clazz.getMethod("getOnPredictedStylusPoint")
        val setOnPredictedStylusPoint = clazz.getMethod("setOnPredictedStylusPoint", Function1::class.java)
        assertEquals(Function1::class.java, getOnPredictedStylusPoint.returnType)
        assertTrue(Modifier.isPublic(getOnPredictedStylusPoint.modifiers))
        assertTrue(Modifier.isPublic(setOnPredictedStylusPoint.modifiers))

        assertNotNull(clazz.getMethod("getOnCancelActiveStroke"))
        assertNotNull(clazz.getMethod("getOnPinchStateChanged"))
    }

    @Test
    fun stylusInterceptFrameLayout_tracksPointerIdPalmRejectionAndPinchPanFlingFields() {
        val clazz = StylusInterceptFrameLayout::class.java

        // Pointer-ID palm rejection state fields
        assertEquals(Int::class.java, clazz.getDeclaredField("activePointerId").type)
        assertEquals(Int::class.java, clazz.getDeclaredField("activeToolType").type)
        assertEquals(Boolean::class.java, clazz.getDeclaredField("capturing").type)

        // 2D pinch-pan-fling state fields
        assertEquals(Float::class.java, clazz.getDeclaredField("prevFocusX").type)
        assertEquals(Float::class.java, clazz.getDeclaredField("prevFocusY").type)
        assertEquals(Float::class.java, clazz.getDeclaredField("flingVx").type)
        assertEquals(Float::class.java, clazz.getDeclaredField("flingVy").type)
        assertEquals(Boolean::class.java, clazz.getDeclaredField("pinching").type)
        assertEquals(Float::class.java, clazz.getDeclaredField("prevPinchSpan").type)
        assertEquals(Long::class.java, clazz.getDeclaredField("lastPinchTimeMs").type)
    }

    @Test
    fun stylusInterceptFrameLayout_sourceContract_rejectsStylusAndEraserInTwoFingerGesture() {
        val source = locateStylusInterceptSource().readText()

        assertTrue(
            "isStylusOrEraserTool must check TOOL_TYPE_STYLUS",
            source.contains("MotionEvent.TOOL_TYPE_STYLUS")
        )
        assertTrue(
            "isStylusOrEraserTool must check TOOL_TYPE_ERASER",
            source.contains("MotionEvent.TOOL_TYPE_ERASER")
        )

        val twoFingerBlock = extractBlock(source, "private fun isTwoFingerGesture(ev: MotionEvent): Boolean")
        assertTrue(
            "isTwoFingerGesture must require at least 2 pointers",
            twoFingerBlock.contains("ev.pointerCount < 2")
        )
        assertTrue(
            "isTwoFingerGesture must iterate all pointers and reject stylus/eraser tools",
            twoFingerBlock.contains("for (i in 0 until ev.pointerCount)") &&
                twoFingerBlock.contains("isStylusOrEraserTool(ev.getToolType(i))") &&
                twoFingerBlock.contains("return false")
        )
    }

    @Test
    fun stylusInterceptFrameLayout_sourceContract_ignoresStrayPalmsOnPointerDownAndUp() {
        val source = locateStylusInterceptSource().readText()

        val interceptBlock = extractBlock(source, "override fun onInterceptTouchEvent(ev: MotionEvent): Boolean")
        val touchBlock = extractBlock(source, "override fun onTouchEvent(event: MotionEvent): Boolean")

        // ACTION_POINTER_DOWN must guard stylus/eraser capture BEFORE starting 2-finger pinch
        val interceptGuardIdx = interceptBlock.indexOf("if (capturing && isStylusOrEraserTool(activeToolType))")
        val interceptPinchIdx = interceptBlock.indexOf("isTwoFingerGesture(ev)")
        assertTrue(
            "onInterceptTouchEvent ACTION_POINTER_DOWN must reject stray palms while stylus/eraser is capturing",
            interceptGuardIdx >= 0 && interceptPinchIdx > interceptGuardIdx
        )

        val touchGuardIdx = touchBlock.indexOf("if (capturing && isStylusOrEraserTool(activeToolType))")
        val touchPinchIdx = touchBlock.indexOf("isTwoFingerGesture(event)")
        assertTrue(
            "onTouchEvent ACTION_POINTER_DOWN must reject stray palms while stylus/eraser is capturing",
            touchGuardIdx >= 0 && touchPinchIdx > touchGuardIdx
        )

        // ACTION_POINTER_UP must only release capture when liftedPointerId == activePointerId
        assertTrue(
            "ACTION_POINTER_UP must compare liftedPointerId against activePointerId",
            touchBlock.contains("val liftedPointerId = event.getPointerId(event.actionIndex)") &&
                touchBlock.contains("if (liftedPointerId == activePointerId)")
        )
    }

    @Test
    fun stylusInterceptFrameLayout_sourceContract_actionCancelNeverEmitsTwoFingerFling() {
        val source = locateStylusInterceptSource().readText()

        val endPinchBlock = extractBlock(source, "private fun endPinchPan(emitFling: Boolean)")
        assertTrue(
            "endPinchPan must gate onTwoFingerFling on emitFling and velocity threshold",
            endPinchBlock.contains("if (emitFling && hypot(vx, vy) > FLING_VELOCITY_THRESHOLD_PX_PER_SEC)") &&
                endPinchBlock.contains("onTwoFingerFling(vx, vy)")
        )

        val interceptBlock = extractBlock(source, "override fun onInterceptTouchEvent(ev: MotionEvent): Boolean")
        assertTrue(
            "onInterceptTouchEvent must pass emitFling = ev.actionMasked == MotionEvent.ACTION_UP",
            interceptBlock.contains("endPinchPan(emitFling = ev.actionMasked == MotionEvent.ACTION_UP)")
        )

        val touchBlock = extractBlock(source, "override fun onTouchEvent(event: MotionEvent): Boolean")
        assertTrue(
            "onTouchEvent must pass emitFling = event.actionMasked == MotionEvent.ACTION_UP",
            touchBlock.contains("endPinchPan(emitFling = event.actionMasked == MotionEvent.ACTION_UP)")
        )
    }

    @Test
    fun canvasZoomHelper_atomicPinchPan_30ConsecutiveFrames_preservesAnchorWithZeroDrift() {
        var zoom = 1.0f
        var scrollX = 400f
        var scrollY = 600f
        var focusX = 500f
        var focusY = 700f

        val (anchorDocX, anchorDocY) = CanvasZoomHelper.screenToDoc(
            screenX = focusX,
            screenY = focusY,
            scrollX = scrollX,
            scrollY = scrollY,
            zoom = zoom
        )

        val frameScale = 1.02f
        val panStepX = 6.5f
        val panStepY = -4.2f

        for (frame in 1..30) {
            val nextFocusX = focusX + panStepX
            val nextFocusY = focusY + panStepY

            val result = CanvasZoomHelper.computeAtomicPinchPan(
                oldZoom = zoom,
                scaleFactor = frameScale,
                oldScrollX = scrollX,
                oldScrollY = scrollY,
                prevFocusX = focusX,
                prevFocusY = focusY,
                currFocusX = nextFocusX,
                currFocusY = nextFocusY,
                maxScrollX = 20_000f,
                maxScrollY = 20_000f
            )

            zoom = result.newZoom
            scrollX = result.newScrollX
            scrollY = result.newScrollY
            focusX = nextFocusX
            focusY = nextFocusY

            assertTrue("Zoom must remain bounded at frame $frame", zoom in CanvasZoomHelper.MIN_ZOOM..CanvasZoomHelper.MAX_ZOOM)

            val (currDocX, currDocY) = CanvasZoomHelper.screenToDoc(
                screenX = focusX,
                screenY = focusY,
                scrollX = scrollX,
                scrollY = scrollY,
                zoom = zoom
            )
            assertEquals("Zero X drift expected at frame $frame", anchorDocX, currDocX, 1e-2f)
            assertEquals("Zero Y drift expected at frame $frame", anchorDocY, currDocY, 1e-2f)
        }

        val expectedZoom = frameScale.toDouble().pow(30.0).toFloat()
        assertEquals(expectedZoom, zoom, 1e-3f)
    }

    @Test
    fun canvasZoomHelper_dampedFlingStep_60HzAnd144HzDecay_convergesSmoothlyAndEquivalently() {
        val initialVx = 1800f
        val initialVy = -1200f

        fun simulate(fps: Int, durationSec: Float): Pair<FlingVelocity, Boolean> {
            val dt = 1f / fps.toFloat()
            val steps = (fps * durationSec).toInt()
            var state = FlingVelocity(initialVx, initialVy)
            var prevSpeed = hypot(state.vx, state.vy)
            var monotonic = true

            for (i in 0 until steps) {
                state = CanvasZoomHelper.computeDampedFlingStep(state.vx, state.vy, dt)
                val speed = hypot(state.vx, state.vy)
                if (!speed.isFinite() || speed > prevSpeed + 1e-4f) {
                    monotonic = false
                }
                prevSpeed = speed
            }
            return state to monotonic
        }

        // At 0.5s, both 60Hz and 144Hz should decay smoothly and match each other (frame-rate independent)
        val (mid60, monotonic60) = simulate(fps = 60, durationSec = 0.5f)
        val (mid144, monotonic144) = simulate(fps = 144, durationSec = 0.5f)

        assertTrue("60Hz fling decay must be monotonically non-increasing", monotonic60)
        assertTrue("144Hz fling decay must be monotonically non-increasing", monotonic144)
        assertFalse("60Hz fling should still be gliding at 0.5s", mid60.isStopped)
        assertFalse("144Hz fling should still be gliding at 0.5s", mid144.isStopped)
        assertTrue("60Hz and 144Hz vx should match after 0.5s", abs(mid60.vx - mid144.vx) < 1.0f)
        assertTrue("60Hz and 144Hz vy should match after 0.5s", abs(mid60.vy - mid144.vy) < 1.0f)

        // By 2.0s, both 60Hz and 144Hz must converge cleanly to a full stop
        val (end60, endMonotonic60) = simulate(fps = 60, durationSec = 2.0f)
        val (end144, endMonotonic144) = simulate(fps = 144, durationSec = 2.0f)

        assertTrue(endMonotonic60)
        assertTrue(endMonotonic144)
        assertTrue("60Hz fling must converge to stopped", end60.isStopped)
        assertTrue("144Hz fling must converge to stopped", end144.isStopped)
        assertEquals(FlingVelocity(0f, 0f), end60)
        assertEquals(FlingVelocity(0f, 0f), end144)
    }

    private fun locateStylusInterceptSource(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/ui/StylusInterceptFrameLayout.kt"),
            File("feature/ink/src/main/java/com/ideanotes/pro/ui/StylusInterceptFrameLayout.kt")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate StylusInterceptFrameLayout.kt from ${File(".").absolutePath}")
    }

    private fun extractBlock(source: String, signature: String): String {
        val startIdx = source.indexOf(signature)
        assertTrue("Expected signature not found: $signature", startIdx >= 0)
        val openBrace = source.indexOf('{', startIdx)
        assertTrue("Expected opening brace for: $signature", openBrace >= 0)

        var depth = 0
        for (i in openBrace until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(startIdx, i + 1)
                    }
                }
            }
        }
        error("Unclosed block for signature: $signature")
    }
}
