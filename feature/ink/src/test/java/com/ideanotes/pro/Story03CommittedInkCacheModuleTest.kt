package com.ideanotes.pro

import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import com.ideanotes.pro.ink.BackingBitmapSpec
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import kotlin.math.abs

class Story03CommittedInkCacheModuleTest {

    @Test
    fun computeBackingSize_withinMaxDimReturnsExactSize_andZeroOrNegativeReturnsEmptySpec() {
        val cache = CommittedInkBitmapCache()

        // Within MAX_BITMAP_DIM_PX (4096) -> exact 1:1 dimensions with scale = 1f
        assertEquals(
            BackingBitmapSpec(bitmapWidth = 1080, bitmapHeight = 1920, scale = 1f),
            CommittedInkBitmapCache.computeBackingSize(1080, 1920)
        )
        assertEquals(
            BackingBitmapSpec(bitmapWidth = 4096, bitmapHeight = 4096, scale = 1f),
            cache.computeBackingSize(4096, 4096)
        )
        assertEquals(
            BackingBitmapSpec(bitmapWidth = 1, bitmapHeight = 1, scale = 1f),
            CommittedInkBitmapCache.computeBackingSize(1, 1)
        )

        // Zero or negative dimensions -> (0, 0, 1f)
        val expectedEmpty = BackingBitmapSpec(bitmapWidth = 0, bitmapHeight = 0, scale = 1f)
        assertEquals(expectedEmpty, CommittedInkBitmapCache.computeBackingSize(0, 0))
        assertEquals(expectedEmpty, CommittedInkBitmapCache.computeBackingSize(0, 1920))
        assertEquals(expectedEmpty, CommittedInkBitmapCache.computeBackingSize(1080, 0))
        assertEquals(expectedEmpty, CommittedInkBitmapCache.computeBackingSize(-500, 1920))
        assertEquals(expectedEmpty, CommittedInkBitmapCache.computeBackingSize(1080, -250))
        assertEquals(expectedEmpty, cache.computeBackingSize(-100, -200))
    }

    @Test
    fun computeBackingSize_tallScrollableCanvas_scalesDownUniformlyAndPreservesAspectRatio() {
        val canvasWidth = 1600
        val canvasHeight = 12000

        val spec = CommittedInkBitmapCache.computeBackingSize(canvasWidth, canvasHeight)

        assertTrue(
            "Max backing dimension must not exceed MAX_BITMAP_DIM_PX",
            maxOf(spec.bitmapWidth, spec.bitmapHeight) <= CommittedInkBitmapCache.MAX_BITMAP_DIM_PX
        )
        assertEquals(CommittedInkBitmapCache.MAX_BITMAP_DIM_PX, spec.bitmapHeight)
        assertEquals(4096f / 12000f, spec.scale, 1e-6f)
        assertEquals(546, spec.bitmapWidth)

        val originalAspect = canvasWidth.toFloat() / canvasHeight.toFloat()
        val scaledAspect = spec.bitmapWidth.toFloat() / spec.bitmapHeight.toFloat()
        assertTrue(
            "Aspect ratio should be preserved within rounding tolerance",
            abs(originalAspect - scaledAspect) < 0.001f
        )
    }

    @Test
    fun computeBackingSize_wideCanvas_scalesDownUniformlyToHalf() {
        val cache = CommittedInkBitmapCache()
        val spec = cache.computeBackingSize(canvasWidthPx = 8192, canvasHeightPx = 2048)

        assertEquals(4096, spec.bitmapWidth)
        assertEquals(1024, spec.bitmapHeight)
        assertEquals(0.5f, spec.scale, 1e-6f)
        assertTrue(maxOf(spec.bitmapWidth, spec.bitmapHeight) <= CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
    }

    @Test
    fun computeBackingSize_extremeAspectRatioAndCustomMaxDim_clampsSafelyToAtLeastOnePixel() {
        val narrowTall = CommittedInkBitmapCache.computeBackingSize(
            canvasWidthPx = 1,
            canvasHeightPx = 20000
        )
        assertEquals(1, narrowTall.bitmapWidth)
        assertEquals(CommittedInkBitmapCache.MAX_BITMAP_DIM_PX, narrowTall.bitmapHeight)

        val customMax = CommittedInkBitmapCache.computeBackingSize(
            canvasWidthPx = 4000,
            canvasHeightPx = 2000,
            maxDimPx = 1000
        )
        assertEquals(1000, customMax.bitmapWidth)
        assertEquals(500, customMax.bitmapHeight)
        assertEquals(0.25f, customMax.scale, 1e-6f)
    }

    @Test
    fun shouldUseNativeBitmapCache_nativeSinglePageAndBoundaryDimensions_returnsTrue() {
        assertTrue(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = 1.0f
            )
        )
        assertTrue(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 4096,
                canvasHeightPx = 4096,
                canvasZoom = 1.05f
            )
        )
    }

    @Test
    fun shouldUseNativeBitmapCache_exceedingMaxBitmapDimPx_returnsFalse() {
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 6000,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 60000,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 4097,
                canvasHeightPx = 2400,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 6000,
                canvasHeightPx = 2944,
                canvasZoom = 1.0f
            )
        )
    }

    @Test
    fun shouldUseNativeBitmapCache_zoomAboveThresholdNonFiniteOrNonPositiveDimensions_returnsFalse() {
        // Zoom > 1.05f
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = 1.06f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = 1.5f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = 2.0f
            )
        )

        // Non-finite zoom
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = Float.NaN
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = Float.POSITIVE_INFINITY
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 2400,
                canvasZoom = Float.NEGATIVE_INFINITY
            )
        )

        // Non-positive dimensions
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 0,
                canvasHeightPx = 2400,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = 0,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = -1,
                canvasHeightPx = 2400,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 2944,
                canvasHeightPx = -1,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 0,
                canvasHeightPx = -1,
                canvasZoom = 1.0f
            )
        )
    }

    @Test
    fun getOrRender_zeroOrNegativeDimensions_returnsNullWithoutIncrementingRenderCount() {
        val cache = CommittedInkBitmapCache()
        val sampleStrokes = listOf(
            InkStroke(
                colorArgb = 0xFF1A1C1EL,
                strokeWidth = 4f,
                points = listOf(
                    InkPoint(10f, 20f, 100L),
                    InkPoint(80f, 45f, 120L)
                )
            )
        )

        assertEquals(0, cache.renderCount)
        assertNull(cache.getOrRender(sampleStrokes, emptySet(), 0, 0))
        assertNull(cache.getOrRender(sampleStrokes, emptySet(), 0, 1080))
        assertNull(cache.getOrRender(sampleStrokes, emptySet(), 1080, 0))
        assertNull(cache.getOrRender(sampleStrokes, emptySet(), -1080, 1920))
        assertNull(cache.getOrRender(sampleStrokes, setOf(0), 1080, -1920))
        assertEquals(0, cache.renderCount)
    }

    @Test
    fun invalidateAndRecycle_executeCleanlyOnJvmWithoutThrowing() {
        val cache = CommittedInkBitmapCache()

        // Safe before any render
        cache.invalidate()
        cache.recycle()
        assertEquals(0, cache.renderCount)

        // Safe after zero-dimension getOrRender and repeated lifecycle calls
        cache.getOrRender(emptyList(), emptySet(), 0, 0)
        cache.invalidate()
        cache.invalidate()
        cache.recycle()
        cache.recycle()
        assertEquals(0, cache.renderCount)
    }

    @Test
    fun committedInkBitmapCache_contractAndPooledPaintPathFields_matchStory03Spec() {
        assertEquals(4096, CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)

        val clazz = CommittedInkBitmapCache::class.java

        // Verify pooled Path and Paint fields exist and remain stable across lifecycle resets
        val pathField = clazz.getDeclaredField("reusablePath")
        val paintField = clazz.getDeclaredField("reusablePaint")
        assertEquals(Path::class.java, pathField.type)
        assertEquals(Paint::class.java, paintField.type)

        val cache = CommittedInkBitmapCache()
        pathField.isAccessible = true
        paintField.isAccessible = true
        val initialPath = pathField.get(cache)
        val initialPaint = paintField.get(cache)
        assertNotNull(initialPath)
        assertNotNull(initialPaint)

        cache.invalidate()
        cache.recycle()
        assertSame("reusablePath must be pooled across invalidate/recycle", initialPath, pathField.get(cache))
        assertSame("reusablePaint must be pooled across invalidate/recycle", initialPaint, paintField.get(cache))

        // Verify public API methods and read-only renderCount contract
        val getOrRenderMethod = clazz.getMethod(
            "getOrRender",
            List::class.java,
            Set::class.java,
            Int::class.java,
            Int::class.java,
            Boolean::class.javaPrimitiveType
        )
        assertEquals(ImageBitmap::class.java, getOrRenderMethod.returnType)
        assertTrue(Modifier.isPublic(getOrRenderMethod.modifiers))

        val invalidateMethod = clazz.getMethod("invalidate")
        assertTrue(Modifier.isPublic(invalidateMethod.modifiers))

        val recycleMethod = clazz.getMethod("recycle")
        assertTrue(Modifier.isPublic(recycleMethod.modifiers))

        val getRenderCountMethod = clazz.getMethod("getRenderCount")
        assertEquals(Int::class.java, getRenderCountMethod.returnType)
        assertTrue(Modifier.isPublic(getRenderCountMethod.modifiers))
    }
}
