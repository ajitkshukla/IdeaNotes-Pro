package com.ideanotes.pro

import com.ideanotes.pro.media.ImageTransformHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for STORY-07 [ImageTransformHelper] bitmap sampling
 * and aspect-ratio-preserving canvas size clamping.
 */
class Story07ImageSamplingUnitTest {

    private fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0

    @Test
    fun maxDecodeDimensionConstant_is2048Px() {
        assertEquals(2048, ImageTransformHelper.MAX_DECODE_DIMENSION_PX)
    }

    @Test
    fun computeSampleSize_returnsOneForInBoundsAndInvalidInputs() {
        assertEquals(1, ImageTransformHelper.computeSampleSize(1024, 768))
        assertEquals(1, ImageTransformHelper.computeSampleSize(2048, 2048))

        // Zero and negative dimensions or maxDimPx
        assertEquals(1, ImageTransformHelper.computeSampleSize(0, 1024))
        assertEquals(1, ImageTransformHelper.computeSampleSize(1024, 0))
        assertEquals(1, ImageTransformHelper.computeSampleSize(-4096, 3072))
        assertEquals(1, ImageTransformHelper.computeSampleSize(4096, -3072))
        assertEquals(1, ImageTransformHelper.computeSampleSize(4096, 3072, maxDimPx = 0))
        assertEquals(1, ImageTransformHelper.computeSampleSize(4096, 3072, maxDimPx = -512))
    }

    @Test
    fun computeSampleSize_returnsExpectedPowerOfTwoSamplesWithinMaxDimPx() {
        assertEquals(2, ImageTransformHelper.computeSampleSize(4096, 3072))
        assertEquals(4, ImageTransformHelper.computeSampleSize(8192, 6144))

        val testCases = listOf(
            Triple(3000, 2000, 2048),
            Triple(6000, 4000, 2048),
            Triple(12000, 9000, 2048),
            Triple(1000, 5000, 2048),
            Triple(4096, 2048, 512)
        )

        for ((srcW, srcH, maxDim) in testCases) {
            val sample = ImageTransformHelper.computeSampleSize(srcW, srcH, maxDim)
            assertTrue("Sample size $sample for ${srcW}x${srcH} must be a power of two", isPowerOfTwo(sample))
            assertTrue("Sampled width ${srcW / sample} must be <= $maxDim", (srcW / sample) <= maxDim)
            assertTrue("Sampled height ${srcH / sample} must be <= $maxDim", (srcH / sample) <= maxDim)
            if (sample > 1) {
                val half = sample / 2
                assertTrue(
                    "Sample size $sample should be the smallest power of two fitting $maxDim",
                    (srcW / half) > maxDim || (srcH / half) > maxDim
                )
            }
        }
    }

    @Test
    fun clampSizePreservingAspect_preservesAspectRatioFor16x9_4x3_and_9x16AndClampsExtremes() {
        val minW = ImageTransformHelper.DEFAULT_MIN_WIDTH_DP
        val maxW = ImageTransformHelper.DEFAULT_MAX_WIDTH_DP
        val minH = ImageTransformHelper.DEFAULT_MIN_HEIGHT_DP
        val maxH = ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP

        val ratiosAndInputs = listOf(
            Triple(16f / 9f, 480f, 270f),
            Triple(16f / 9f, 20f, 10f),      // extreme small landscape
            Triple(16f / 9f, 2000f, 1500f),  // extreme large landscape
            Triple(4f / 3f, 400f, 300f),
            Triple(4f / 3f, 1600f, 1200f),   // extreme large 4:3
            Triple(9f / 16f, 270f, 480f),
            Triple(9f / 16f, 50f, 90f),      // extreme small portrait
            Triple(9f / 16f, 900f, 1600f)    // extreme large portrait (height-constrained)
        )

        for ((ratio, reqW, reqH) in ratiosAndInputs) {
            val (clampedW, clampedH) = ImageTransformHelper.clampSizePreservingAspect(
                widthDp = reqW,
                heightDp = reqH,
                aspectRatio = ratio,
                minW = minW,
                maxW = maxW,
                minH = minH,
                maxH = maxH
            )
            assertTrue("Width $clampedW must be within [$minW..$maxW]", clampedW in minW..maxW)
            assertTrue("Height $clampedH must be within [$minH..$maxH]", clampedH in minH..maxH)
            assertEquals("Aspect ratio must be preserved for ratio=$ratio", ratio, clampedW / clampedH, 1e-3f)
        }

        // Verify exact clamped endpoints for height-constrained portrait and min-height-constrained landscape
        val (portraitW, portraitH) = ImageTransformHelper.clampSizePreservingAspect(900f, 1600f, 9f / 16f)
        assertEquals(405f, portraitW, 1e-3f)
        assertEquals(720f, portraitH, 1e-3f)

        val (tinyLandscapeW, tinyLandscapeH) = ImageTransformHelper.clampSizePreservingAspect(20f, 10f, 16f / 9f)
        assertEquals(142.2222f, tinyLandscapeW, 1e-2f)
        assertEquals(80f, tinyLandscapeH, 1e-3f)
    }

    @Test
    fun clampSizePreservingAspect_fallsBackToClampSizeDpOnInvalidAspectRatio() {
        val invalidRatios = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            0f,
            -1.5f
        )

        val testSizes = listOf(
            320f to 240f,
            20f to 1500f,
            Float.NaN to Float.POSITIVE_INFINITY
        )

        for (badRatio in invalidRatios) {
            for ((w, h) in testSizes) {
                val expected = ImageTransformHelper.clampSizeDp(w, h)
                val actual = ImageTransformHelper.clampSizePreservingAspect(w, h, badRatio)
                assertEquals("Expected fallback width for aspectRatio=$badRatio", expected.first, actual.first, 1e-4f)
                assertEquals("Expected fallback height for aspectRatio=$badRatio", expected.second, actual.second, 1e-4f)
            }
        }
    }
}
