package com.ideanotes.pro.ui

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.widget.FrameLayout
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.StylusMotionPredictor
import kotlin.math.hypot

/**
 * Native Android ViewGroup wrapper that intercepts stylus / ink MotionEvents BEFORE they can
 * ever reach child ComposeViews or BasicTextField, enforces pointer-ID palm rejection while a
 * stylus or tail eraser is active, and supports atomic 2-finger pinch-to-zoom, pan, and 2D fling.
 *
 * Why this is required on Android 14–16 (Lenovo Idea Tab Pro Gen 2):
 * Jetpack Compose's BasicTextField attaches an internal StylusHandwriting modifier that listens
 * with requireUnconsumed = false and triggers Gboard's system stylus-to-text IME, cancelling
 * Compose pointerInput gestures after 1 dot. Intercepting at ViewGroup.onInterceptTouchEvent
 * keeps pen events away from BasicTextField. Pen-only writing reserves touch for page
 * navigation. Typing and touch exploration still use the child view's native touch handling.
 */
class StylusInterceptFrameLayout(context: Context) : FrameLayout(context) {

    var reserveTouchForNavigation: () -> Boolean = { false }
    // An explicit Move tool can grant a specific card the first finger down.
    var allowCardTouch: (MotionEvent) -> Boolean = { false }
    var onPenContact: () -> Unit = {}
    var shouldInterceptMotionEvent: (MotionEvent) -> Boolean = { false }
    var onInterceptedMotionEvent: (MotionEvent) -> Unit = {}
    var onPredictedStylusPoint: (InkPoint?) -> Unit = {}

    var onPinchZoom: (scaleFactor: Float, focusX: Float, focusY: Float) -> Unit = { _, _, _ -> }
    var onPinchPan: (
        scaleFactor: Float,
        prevFocusX: Float,
        prevFocusY: Float,
        currFocusX: Float,
        currFocusY: Float
    ) -> Unit = { _, _, _, _, _ -> }
    var onTwoFingerFling: (velocityX: Float, velocityY: Float) -> Unit = { _, _ -> }
    var onCancelActiveStroke: () -> Unit = {}
    var onPinchStateChanged: (Boolean) -> Unit = {}

    private val motionPredictor = StylusMotionPredictor()

    // A reserved touch is neither an ink capture nor a child click. Retain the stream
    // so a second finger can navigate or a pen can take over before the palm lifts.
    private var navigationOnly = false
    private val accessibility = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    private var capturing = false
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var activeToolType: Int = MotionEvent.TOOL_TYPE_UNKNOWN

    private var pinching = false
    private var prevPinchSpan = 0f
    private var pinchStartSpan = 0f
    private var pinchScaleStarted = false
    private var prevFocusX = 0f
    private var prevFocusY = 0f
    private var lastPinchTimeMs = 0L
    private var flingVx = 0f
    private var flingVy = 0f

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            isAutoHandwritingEnabled = false
        }
    }

    private fun computeSpan(ev: MotionEvent): Float {
        return hypot(ev.getX(1) - ev.getX(0), ev.getY(1) - ev.getY(0))
    }

    private fun isStylusOrEraserTool(toolType: Int): Boolean {
        return toolType == MotionEvent.TOOL_TYPE_STYLUS ||
            toolType == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun isTwoFingerGesture(ev: MotionEvent): Boolean {
        if (ev.pointerCount < 2) return false
        for (i in 0 until ev.pointerCount) {
            if (isStylusOrEraserTool(ev.getToolType(i))) {
                return false
            }
        }
        return true
    }

    private fun obtainSinglePointerEvent(
        source: MotionEvent,
        pointerIndex: Int,
        action: Int,
        includeHistory: Boolean = false
    ): MotionEvent {
        val props = MotionEvent.PointerProperties()
        source.getPointerProperties(pointerIndex, props)
        val propsArray = arrayOf(props)
        val coords = MotionEvent.PointerCoords()
        val coordsArray = arrayOf(coords)
        val downTime = if (action == MotionEvent.ACTION_DOWN) source.eventTime else source.downTime

        if (includeHistory && source.historySize > 0) {
            source.getHistoricalPointerCoords(pointerIndex, 0, coords)
            val synthetic = MotionEvent.obtain(
                downTime,
                source.getHistoricalEventTime(0),
                action,
                1,
                propsArray,
                coordsArray,
                source.metaState,
                source.buttonState,
                source.xPrecision,
                source.yPrecision,
                source.deviceId,
                source.edgeFlags,
                source.source,
                source.flags
            )
            for (h in 1 until source.historySize) {
                source.getHistoricalPointerCoords(pointerIndex, h, coords)
                synthetic.addBatch(source.getHistoricalEventTime(h), coordsArray, source.metaState)
            }
            source.getPointerCoords(pointerIndex, coords)
            synthetic.addBatch(source.eventTime, coordsArray, source.metaState)
            return synthetic
        }

        source.getPointerCoords(pointerIndex, coords)
        return MotionEvent.obtain(
            downTime,
            source.eventTime,
            action,
            1,
            propsArray,
            coordsArray,
            source.metaState,
            source.buttonState,
            source.xPrecision,
            source.yPrecision,
            source.deviceId,
            source.edgeFlags,
            source.source,
            source.flags
        )
    }

    private fun resetCaptureState(cancelStroke: Boolean) {
        motionPredictor.reset()
        onPredictedStylusPoint(null)
        if (cancelStroke) {
            onCancelActiveStroke()
        }
        capturing = false
        activePointerId = MotionEvent.INVALID_POINTER_ID
        activeToolType = MotionEvent.TOOL_TYPE_UNKNOWN
    }

    private fun startPinchPan(ev: MotionEvent) {
        pinching = true
        prevPinchSpan = computeSpan(ev).coerceAtLeast(1f)
        pinchStartSpan = prevPinchSpan
        pinchScaleStarted = false
        prevFocusX = (ev.getX(0) + ev.getX(1)) * 0.5f
        prevFocusY = (ev.getY(0) + ev.getY(1)) * 0.5f
        lastPinchTimeMs = ev.eventTime
        flingVx = 0f
        flingVy = 0f
        parent?.requestDisallowInterceptTouchEvent(true)
        onPinchStateChanged(true)
    }

    private fun endPinchPan(emitFling: Boolean) {
        val vx = flingVx
        val vy = flingVy
        pinching = false
        prevPinchSpan = 0f
        pinchStartSpan = 0f
        pinchScaleStarted = false
        prevFocusX = 0f
        prevFocusY = 0f
        lastPinchTimeMs = 0L
        flingVx = 0f
        flingVy = 0f
        if (emitFling && hypot(vx, vy) > FLING_VELOCITY_THRESHOLD_PX_PER_SEC) {
            onTwoFingerFling(vx, vy)
        }
        onPinchStateChanged(false)
    }

    private val navigationSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var navigationPointer = MotionEvent.INVALID_POINTER_ID
    private var navigationDragging = false
    private var navigationX = 0f
    private var navigationY = 0f

    private fun trackReservedFinger(ev: MotionEvent) {
        val eligible = navigationOnly && ev.pointerCount == 1 &&
            (ev.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER ||
                ev.getToolType(0) == MotionEvent.TOOL_TYPE_UNKNOWN) &&
            ev.touchMajor <= 30f * resources.displayMetrics.density &&
            ev.x.isFinite() && ev.y.isFinite()
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && eligible) {
            navigationPointer = ev.getPointerId(0)
            navigationDragging = false
            navigationX = ev.x
            navigationY = ev.y
            return
        }
        // Never resume from a resting palm after the pen or second finger lifts.
        if (ev.actionMasked != MotionEvent.ACTION_MOVE || !eligible ||
            navigationPointer == MotionEvent.INVALID_POINTER_ID ||
            ev.getPointerId(0) != navigationPointer || capturing || pinching
        ) {
            navigationPointer = MotionEvent.INVALID_POINTER_ID
            navigationDragging = false
            return
        }
        if (!navigationDragging) {
            if (hypot(ev.x - navigationX, ev.y - navigationY) <= navigationSlop) return
            navigationDragging = true
        }
        onPinchPan(1f, navigationX, navigationY, ev.x, ev.y)
        navigationX = ev.x
        navigationY = ev.y
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            val tool = ev.getToolType(ev.actionIndex)
            if (isStylusOrEraserTool(tool)) {
                // A child text selector can disallow interception after a finger DOWN.
                // Relock before dispatch even in that case and let the pen take over.
                onPenContact()
                if (ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                    requestDisallowInterceptTouchEvent(false)
                }
            }
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                navigationOnly = (tool == MotionEvent.TOOL_TYPE_FINGER || tool == MotionEvent.TOOL_TYPE_UNKNOWN) &&
                    reserveTouchForNavigation() && accessibility?.isTouchExplorationEnabled != true &&
                    !(tool == MotionEvent.TOOL_TYPE_FINGER && allowCardTouch(ev))
            }
        }
        trackReservedFinger(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        return when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (navigationOnly) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                val intercept = shouldInterceptMotionEvent(ev)
                capturing = intercept
                if (intercept) {
                    activePointerId = ev.getPointerId(0)
                    activeToolType = ev.getToolType(0)
                    parent?.requestDisallowInterceptTouchEvent(true)
                } else {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    activeToolType = MotionEvent.TOOL_TYPE_UNKNOWN
                }
                intercept
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (capturing && isStylusOrEraserTool(activeToolType)) {
                    true
                } else if (isTwoFingerGesture(ev)) {
                    if (capturing) {
                        resetCaptureState(cancelStroke = true)
                    }
                    startPinchPan(ev)
                    true
                } else if (!capturing && isStylusOrEraserTool(ev.getToolType(ev.actionIndex))) {
                    val pointerIdx = ev.actionIndex
                    val synthetic = obtainSinglePointerEvent(ev, pointerIdx, MotionEvent.ACTION_DOWN)
                    try {
                        if (shouldInterceptMotionEvent(synthetic)) {
                            if (pinching) endPinchPan(emitFling = false)
                            capturing = true
                            activePointerId = ev.getPointerId(pointerIdx)
                            activeToolType = ev.getToolType(pointerIdx)
                            motionPredictor.reset()
                            motionPredictor.recordSample(
                                synthetic.x,
                                synthetic.y,
                                synthetic.eventTime,
                                synthetic.pressure
                            )
                            onPredictedStylusPoint(null)
                            parent?.requestDisallowInterceptTouchEvent(true)
                            onInterceptedMotionEvent(synthetic)
                            true
                        } else {
                            false
                        }
                    } finally {
                        synthetic.recycle()
                    }
                } else {
                    capturing
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinching) true else capturing
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pinching) {
                    endPinchPan(emitFling = ev.actionMasked == MotionEvent.ACTION_UP)
                    true
                } else {
                    val was = capturing
                    if (was) {
                        resetCaptureState(cancelStroke = false)
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        activeToolType = MotionEvent.TOOL_TYPE_UNKNOWN
                    }
                    was
                }
            }
            else -> false
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (navigationOnly) return true
                if (!capturing && !shouldInterceptMotionEvent(event)) {
                    return false
                }
                capturing = true
                activePointerId = event.getPointerId(0)
                activeToolType = event.getToolType(0)
                parent?.requestDisallowInterceptTouchEvent(true)
                motionPredictor.reset()
                motionPredictor.recordSample(event.x, event.y, event.eventTime, event.pressure)
                onPredictedStylusPoint(null)
                onInterceptedMotionEvent(event)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (capturing && isStylusOrEraserTool(activeToolType)) {
                    // Reject stray palm or finger touches while stylus/eraser is actively writing.
                    return true
                }
                if (isTwoFingerGesture(event)) {
                    if (capturing) {
                        resetCaptureState(cancelStroke = true)
                    }
                    startPinchPan(event)
                    return true
                }
                if (!capturing && isStylusOrEraserTool(event.getToolType(event.actionIndex))) {
                    val pointerIdx = event.actionIndex
                    val synthetic = obtainSinglePointerEvent(event, pointerIdx, MotionEvent.ACTION_DOWN)
                    try {
                        if (shouldInterceptMotionEvent(synthetic)) {
                            if (pinching) endPinchPan(emitFling = false)
                            capturing = true
                            activePointerId = event.getPointerId(pointerIdx)
                            activeToolType = event.getToolType(pointerIdx)
                            motionPredictor.reset()
                            motionPredictor.recordSample(
                                synthetic.x,
                                synthetic.y,
                                synthetic.eventTime,
                                synthetic.pressure
                            )
                            onPredictedStylusPoint(null)
                            parent?.requestDisallowInterceptTouchEvent(true)
                            onInterceptedMotionEvent(synthetic)
                            return true
                        }
                    } finally {
                        synthetic.recycle()
                    }
                }
                if (capturing) return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinching) {
                    if (event.pointerCount >= 2) {
                        val currFocusX = (event.getX(0) + event.getX(1)) * 0.5f
                        val currFocusY = (event.getY(0) + event.getY(1)) * 0.5f
                        val span = computeSpan(event)
                        // A translation-only gesture must not turn into zoom from
                        // small spacing fluctuations between two moving fingers.
                        val scaleFactor = when {
                            span < 10f || prevPinchSpan < 10f -> 1f
                            pinchScaleStarted -> (span / prevPinchSpan).coerceIn(0.85f, 1.18f)
                            kotlin.math.abs(span - pinchStartSpan) >=
                                maxOf(pinchStartSpan * 0.06f, navigationSlop) -> {
                                pinchScaleStarted = true
                                (span / pinchStartSpan.coerceAtLeast(10f)).coerceIn(0.85f, 1.18f)
                            }
                            else -> 1f
                        }
                        onPinchPan(scaleFactor, prevFocusX, prevFocusY, currFocusX, currFocusY)
                        onPinchZoom(scaleFactor, currFocusX, currFocusY)

                        val dt = event.eventTime - lastPinchTimeMs
                        if (dt in 1L..100L) {
                            val instVx = (currFocusX - prevFocusX) * 1000f / dt.toFloat()
                            val instVy = (currFocusY - prevFocusY) * 1000f / dt.toFloat()
                            flingVx = flingVx * 0.4f + instVx * 0.6f
                            flingVy = flingVy * 0.4f + instVy * 0.6f
                        }

                        prevFocusX = currFocusX
                        prevFocusY = currFocusY
                        prevPinchSpan = span
                        lastPinchTimeMs = event.eventTime
                    }
                    return true
                }
                if (!capturing) return navigationOnly
                val ptrIdx = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    event.findPointerIndex(activePointerId)
                } else {
                    0
                }
                if (ptrIdx in 0 until event.pointerCount) {
                    for (h in 0 until event.historySize) {
                        motionPredictor.recordSample(
                            event.getHistoricalX(ptrIdx, h),
                            event.getHistoricalY(ptrIdx, h),
                            event.getHistoricalEventTime(h),
                            event.getHistoricalPressure(ptrIdx, h)
                        )
                    }
                    motionPredictor.recordSample(
                        event.getX(ptrIdx),
                        event.getY(ptrIdx),
                        event.eventTime,
                        event.getPressure(ptrIdx)
                    )
                    if (ptrIdx > 0) {
                        val synthetic = obtainSinglePointerEvent(
                            event,
                            ptrIdx,
                            MotionEvent.ACTION_MOVE,
                            includeHistory = true
                        )
                        try {
                            onInterceptedMotionEvent(synthetic)
                        } finally {
                            synthetic.recycle()
                        }
                    } else {
                        onInterceptedMotionEvent(event)
                    }
                    onPredictedStylusPoint(motionPredictor.predictNextPoint())
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (pinching && event.pointerCount <= 2) {
                    endPinchPan(emitFling = true)
                    return true
                }
                if (capturing) {
                    val liftedPointerId = event.getPointerId(event.actionIndex)
                    if (liftedPointerId == activePointerId) {
                        motionPredictor.reset()
                        onPredictedStylusPoint(null)
                        val synthetic = obtainSinglePointerEvent(
                            event,
                            event.actionIndex,
                            MotionEvent.ACTION_UP
                        )
                        try {
                            onInterceptedMotionEvent(synthetic)
                        } finally {
                            synthetic.recycle()
                        }
                        capturing = false
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        activeToolType = MotionEvent.TOOL_TYPE_UNKNOWN
                    }
                    // Otherwise a stray palm/finger lifted while the active stylus is still down; ignore it.
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pinching) {
                    endPinchPan(emitFling = event.actionMasked == MotionEvent.ACTION_UP)
                    return true
                }
                if (!capturing) return navigationOnly
                motionPredictor.reset()
                onPredictedStylusPoint(null)
                val ptrIdx = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    event.findPointerIndex(activePointerId)
                } else {
                    0
                }
                if (ptrIdx > 0 && ptrIdx < event.pointerCount) {
                    val synthetic = obtainSinglePointerEvent(event, ptrIdx, event.actionMasked)
                    try {
                        onInterceptedMotionEvent(synthetic)
                    } finally {
                        synthetic.recycle()
                    }
                } else {
                    onInterceptedMotionEvent(event)
                }
                capturing = false
                activePointerId = MotionEvent.INVALID_POINTER_ID
                activeToolType = MotionEvent.TOOL_TYPE_UNKNOWN
                return true
            }
        }
        return navigationOnly || super.onTouchEvent(event)
    }

    companion object {
        private const val FLING_VELOCITY_THRESHOLD_PX_PER_SEC = 150f
    }
}
