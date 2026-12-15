package com.ideanotes.pro.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

/**
 * Dimensions and uniform downscale factor for the offscreen committed-ink backing bitmap.
 */
data class BackingBitmapSpec(
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val scale: Float
)

/**
 * Offscreen bitmap cache for committed [InkStroke]s.
 *
 * Renders all non-excluded committed strokes into a single bounded ARGB_8888 [Bitmap] wrapped as
 * a Compose [ImageBitmap], reusing a pooled [Path] and [Paint] to eliminate per-frame allocations
 * while an active stylus stroke is being drawn on top.
 */
class CommittedInkBitmapCache {

    private var backingBitmap: Bitmap? = null
    private var cachedImageBitmap: ImageBitmap? = null
    private var backingCanvas: Canvas? = null

    private val reusablePath = Path()
    private val reusablePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private var cachedStrokesRef: List<InkStroke>? = null
    private var cachedStrokesSnapshot: List<InkStroke>? = null
    private var cachedStrokesSize: Int = -1
    private var cachedExcludedIndices: Set<Int>? = null
    private var cachedCanvasWidthPx: Int = 0
    private var cachedCanvasHeightPx: Int = 0
    private var cachedIsDarkCanvas: Boolean = false
    private var hasValidCache: Boolean = false

    /**
     * Number of full offscreen renders performed due to cache misses.
     */
    var renderCount: Int = 0
        private set

    fun computeBackingSize(
        canvasWidthPx: Int,
        canvasHeightPx: Int,
        maxDimPx: Int = MAX_BITMAP_DIM_PX
    ): BackingBitmapSpec = Companion.computeBackingSize(canvasWidthPx, canvasHeightPx, maxDimPx)

    /**
     * Returns the cached [ImageBitmap] in O(1) when `(strokes, excludedIndices, canvasWidthPx,
     * canvasHeightPx)` matches the last render; otherwise re-renders committed strokes offscreen.
     */
    fun getOrRender(
        strokes: List<InkStroke>,
        excludedIndices: Set<Int>,
        canvasWidthPx: Int,
        canvasHeightPx: Int,
        isDarkCanvas: Boolean = false
    ): ImageBitmap? {
        if (strokes.isEmpty() ||
            (excludedIndices.size >= strokes.size && strokes.indices.all { it in excludedIndices })
        ) {
            dropBackingBitmap()
            return null
        }

        val spec = computeBackingSize(canvasWidthPx, canvasHeightPx)
        if (spec.bitmapWidth <= 0 || spec.bitmapHeight <= 0) {
            return null
        }

        if (isCacheHit(strokes, excludedIndices, canvasWidthPx, canvasHeightPx, isDarkCanvas)) {
            return cachedImageBitmap
        }

        val bitmap = obtainBackingBitmap(spec.bitmapWidth, spec.bitmapHeight) ?: return null
        val canvas = backingCanvas ?: Canvas(bitmap).also { backingCanvas = it }

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val saveCount = canvas.save()
        if (spec.scale != 1f) {
            canvas.scale(spec.scale, spec.scale)
        }

        for (index in strokes.indices) {
            if (index in excludedIndices) continue
            drawStroke(canvas, strokes[index], isDarkCanvas)
        }

        canvas.restoreToCount(saveCount)

        val imageBitmap = bitmap.asImageBitmap()
        cachedImageBitmap = imageBitmap
        cachedStrokesRef = strokes
        cachedStrokesSnapshot = strokes.toList()
        cachedStrokesSize = strokes.size
        cachedExcludedIndices = if (excludedIndices.isEmpty()) emptySet() else excludedIndices.toSet()
        cachedCanvasWidthPx = canvasWidthPx
        cachedCanvasHeightPx = canvasHeightPx
        cachedIsDarkCanvas = isDarkCanvas
        hasValidCache = true
        renderCount++

        return imageBitmap
    }

    /**
     * Marks the cached image stale while retaining the backing [Bitmap] for reuse on the next render.
     */
    fun invalidate() {
        hasValidCache = false
        cachedImageBitmap = null
        cachedStrokesRef = null
        cachedStrokesSnapshot = null
        cachedStrokesSize = -1
        cachedExcludedIndices = null
    }

    /**
     * Invalidates the cache and drops references to the backing [Bitmap] without calling
     * [Bitmap.recycle] synchronously, letting `NativeAllocationRegistry` reclaim memory safely
     * once hardware RenderThread finishes any in-flight frame.
     */
    fun dropBackingBitmap() {
        backingBitmap = null
        backingCanvas = null
        cachedImageBitmap = null
        cachedCanvasWidthPx = 0
        cachedCanvasHeightPx = 0
        invalidate()
    }

    /**
     * Invalidates the cache and recycles the offscreen backing [Bitmap].
     * Strictly reserved for disposal (e.g. `DisposableEffect.onDispose`).
     */
    fun release() {
        invalidate()
        backingBitmap?.takeIf { !it.isRecycled }?.recycle()
        backingBitmap = null
        backingCanvas = null
        cachedCanvasWidthPx = 0
        cachedCanvasHeightPx = 0
    }

    /**
     * Alias for [release] retained for backwards compatibility with existing callers/tests.
     */
    fun recycle() = release()

    private fun isCacheHit(
        strokes: List<InkStroke>,
        excludedIndices: Set<Int>,
        canvasWidthPx: Int,
        canvasHeightPx: Int,
        isDarkCanvas: Boolean
    ): Boolean {
        if (!hasValidCache || cachedImageBitmap == null) return false
        if (canvasWidthPx != cachedCanvasWidthPx || canvasHeightPx != cachedCanvasHeightPx) return false
        if (cachedIsDarkCanvas != isDarkCanvas) return false
        val bmp = backingBitmap
        if (bmp == null || bmp.isRecycled) return false

        val sameStrokes = (strokes !is MutableList && strokes === cachedStrokesRef && strokes.size == cachedStrokesSize) ||
            (strokes.size == cachedStrokesSize && strokes == cachedStrokesSnapshot)
        if (!sameStrokes) return false

        return excludedIndices === cachedExcludedIndices || excludedIndices == cachedExcludedIndices
    }

    private fun obtainBackingBitmap(width: Int, height: Int): Bitmap? {
        val existing = backingBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            return existing
        }
        // Never call existing.recycle() synchronously during Compose draw; RenderThread may still
        // reference the prior bitmap on Android 15/16. Drop references so NativeAllocationRegistry
        // reclaims it safely once the in-flight frame completes.
        backingBitmap = null
        backingCanvas = null
        cachedImageBitmap = null
        val created = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            invalidate()
            return null
        } ?: return null
        backingBitmap = created
        backingCanvas = Canvas(created)
        return created
    }

    private fun drawStroke(canvas: Canvas, stroke: InkStroke, isDarkCanvas: Boolean) {
        val pts = stroke.points
        if (pts.isEmpty()) return

        reusablePaint.color = AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
            stroke.colorArgb,
            isDarkCanvas,
            stroke.isHighlighter
        ).toInt()
        if (stroke.isHighlighter) {
            reusablePaint.alpha = HIGHLIGHTER_ALPHA
        }

        if (pts.size == 1) {
            val pt = pts[0]
            if (!pt.x.isFinite() || !pt.y.isFinite()) return
            val width = VariablePressureNib.computeSegmentWidth(
                baseWidth = stroke.strokeWidth,
                pressure = pt.pressure,
                isHighlighter = stroke.isHighlighter,
                isShape = stroke.isShape
            )
            reusablePaint.style = Paint.Style.FILL
            canvas.drawCircle(pt.x, pt.y, width * 0.5f, reusablePaint)
            reusablePaint.style = Paint.Style.STROKE
            return
        }

        if (stroke.isShape || stroke.isHighlighter) {
            reusablePath.rewind()
            var started = false
            var prevX = 0f
            var prevY = 0f
            for (i in pts.indices) {
                val pt = pts[i]
                if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                if (!started) {
                    reusablePath.moveTo(pt.x, pt.y)
                    prevX = pt.x
                    prevY = pt.y
                    started = true
                } else if (stroke.isShape) {
                    reusablePath.lineTo(pt.x, pt.y)
                    prevX = pt.x
                    prevY = pt.y
                } else {
                    reusablePath.quadTo(
                        prevX,
                        prevY,
                        (prevX + pt.x) * 0.5f,
                        (prevY + pt.y) * 0.5f
                    )
                    prevX = pt.x
                    prevY = pt.y
                }
            }
            if (started) {
                reusablePaint.style = Paint.Style.STROKE
                reusablePaint.strokeWidth = stroke.strokeWidth
                canvas.drawPath(reusablePath, reusablePaint)
            }
            return
        }

        val segments = VariablePressureNib.buildVariablePressureSegments(stroke)
        reusablePaint.style = Paint.Style.STROKE
        for (segment in segments) {
            reusablePaint.strokeWidth = segment.width
            canvas.drawLine(segment.x0, segment.y0, segment.x1, segment.y1, reusablePaint)
        }
    }

    companion object {
        const val MAX_BITMAP_DIM_PX = 4096
        private const val HIGHLIGHTER_ALPHA = 89 // ~0.35f * 255

        fun computeBackingSize(
            canvasWidthPx: Int,
            canvasHeightPx: Int,
            maxDimPx: Int = MAX_BITMAP_DIM_PX
        ): BackingBitmapSpec {
            if (canvasWidthPx <= 0 || canvasHeightPx <= 0) {
                return BackingBitmapSpec(0, 0, 1f)
            }
            val safeMaxDim = maxDimPx.coerceAtLeast(1)
            val maxSide = maxOf(canvasWidthPx, canvasHeightPx)
            if (maxSide <= safeMaxDim) {
                return BackingBitmapSpec(canvasWidthPx, canvasHeightPx, 1f)
            }
            val scale = safeMaxDim.toFloat() / maxSide.toFloat()
            val bitmapWidth = (canvasWidthPx * scale).roundToInt().coerceIn(1, safeMaxDim)
            val bitmapHeight = (canvasHeightPx * scale).roundToInt().coerceIn(1, safeMaxDim)
            return BackingBitmapSpec(
                bitmapWidth = bitmapWidth,
                bitmapHeight = bitmapHeight,
                scale = scale
            )
        }

        /**
         * Returns true only when the backing bitmap can be allocated at exact 1:1 native canvas resolution
         * (scale == 1f) without downscaling blur and without being magnified by canvas zoom.
         */
        fun shouldUseNativeBitmapCache(
            canvasWidthPx: Int,
            canvasHeightPx: Int,
            canvasZoom: Float = 1f,
            maxDimPx: Int = MAX_BITMAP_DIM_PX
        ): Boolean {
            if (canvasWidthPx <= 0 || canvasHeightPx <= 0) return false
            if (!canvasZoom.isFinite() || canvasZoom > 1.05f) return false
            val safeMaxDim = maxDimPx.coerceAtLeast(1)
            return maxOf(canvasWidthPx, canvasHeightPx) <= safeMaxDim
        }
    }
}
