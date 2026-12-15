package com.ideanotes.pro

import com.ideanotes.pro.media.ImageTransformHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Story07CanvasObjectsModuleTest {

    @Test
    fun decodeBitmap_streamPath_performsTwoPassBoundsProbeBeforeAllocatingPixels() {
        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/media/ImageTransformHelper.kt").readText()
        val decodeBitmapBlock = extractBlock(source, "private fun decodeBitmap(context: Context, sourceUri: String): Bitmap?")

        // Local file and file:// paths must delegate to sampled file decoding
        assertTrue(
            "decodeBitmap must delegate local paths to decodeFileSampled",
            decodeBitmapBlock.contains("return decodeFileSampled(directFile.absolutePath)") &&
                decodeBitmapBlock.contains("return decodeFileSampled(localFile.absolutePath)")
        )

        val boundsFlagIdx = decodeBitmapBlock.indexOf("inJustDecodeBounds = true")
        val firstDecodeIdx = decodeBitmapBlock.indexOf("BitmapFactory.decodeStream(inputStream, null, boundsOpts)")
        val sampleComputeIdx = decodeBitmapBlock.indexOf(
            "computeSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DECODE_DIMENSION_PX)"
        )
        val inSampleAssignIdx = decodeBitmapBlock.indexOf("inSampleSize =")
        val secondDecodeIdx = decodeBitmapBlock.indexOf("BitmapFactory.decodeStream(inputStream, null, decodeOpts)")

        assertTrue("Expected inJustDecodeBounds = true bounds probe", boundsFlagIdx >= 0)
        assertTrue("Expected bounds-only decodeStream pass after inJustDecodeBounds = true", firstDecodeIdx > boundsFlagIdx)
        assertTrue("Expected computeSampleSize with MAX_DECODE_DIMENSION_PX after bounds probe", sampleComputeIdx > firstDecodeIdx)
        assertTrue("Expected inSampleSize assignment after computeSampleSize", inSampleAssignIdx > sampleComputeIdx)
        assertTrue("Expected pixel-allocating decodeStream after inSampleSize is set", secondDecodeIdx > inSampleAssignIdx)
    }

    @Test
    fun decodeFileSampled_performsTwoPassBoundsProbeBeforeAllocatingPixels() {
        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/media/ImageTransformHelper.kt").readText()
        val decodeFileBlock = extractBlock(source, "private fun decodeFileSampled(filePath: String): Bitmap?")

        val boundsFlagIdx = decodeFileBlock.indexOf("inJustDecodeBounds = true")
        val firstDecodeIdx = decodeFileBlock.indexOf("BitmapFactory.decodeFile(filePath, boundsOpts)")
        val sampleComputeIdx = decodeFileBlock.indexOf(
            "computeSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DECODE_DIMENSION_PX)"
        )
        val inSampleAssignIdx = decodeFileBlock.indexOf("inSampleSize =")
        val secondDecodeIdx = decodeFileBlock.indexOf("BitmapFactory.decodeFile(filePath, decodeOpts)")

        assertTrue("Expected inJustDecodeBounds = true bounds probe", boundsFlagIdx >= 0)
        assertTrue("Expected bounds-only decodeFile pass after inJustDecodeBounds = true", firstDecodeIdx > boundsFlagIdx)
        assertTrue("Expected computeSampleSize with MAX_DECODE_DIMENSION_PX after bounds probe", sampleComputeIdx > firstDecodeIdx)
        assertTrue("Expected inSampleSize assignment after computeSampleSize", inSampleAssignIdx > sampleComputeIdx)
        assertTrue("Expected pixel-allocating decodeFile after inSampleSize is set", secondDecodeIdx > inSampleAssignIdx)
    }

    @Test
    fun maxDecodeDimensionPx_is2048AndUsedConsistentlyAcrossSampledDecode() {
        assertEquals(2048, ImageTransformHelper.MAX_DECODE_DIMENSION_PX)

        // Default maxDimPx must match MAX_DECODE_DIMENSION_PX (2048) with integer floor division
        assertEquals(1, ImageTransformHelper.computeSampleSize(2048, 2048))
        assertEquals(2, ImageTransformHelper.computeSampleSize(2049, 1000))
        assertEquals(2, ImageTransformHelper.computeSampleSize(4096, 3072))
        assertEquals(2, ImageTransformHelper.computeSampleSize(4097, 3072))
        assertEquals(4, ImageTransformHelper.computeSampleSize(4098, 3072))
        assertEquals(4, ImageTransformHelper.computeSampleSize(8192, 6144))

        // Non-positive inputs return 1 safely
        assertEquals(1, ImageTransformHelper.computeSampleSize(0, 0))
        assertEquals(1, ImageTransformHelper.computeSampleSize(-100, 2048))
        assertEquals(1, ImageTransformHelper.computeSampleSize(2048, -1))
        assertEquals(1, ImageTransformHelper.computeSampleSize(4096, 4096, maxDimPx = 0))

        // Verify both sampled decode paths reference MAX_DECODE_DIMENSION_PX
        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/media/ImageTransformHelper.kt").readText()
        val decodeBitmapBlock = extractBlock(source, "private fun decodeBitmap(context: Context, sourceUri: String): Bitmap?")
        val decodeFileBlock = extractBlock(source, "private fun decodeFileSampled(filePath: String): Bitmap?")
        assertTrue(decodeBitmapBlock.contains("MAX_DECODE_DIMENSION_PX"))
        assertTrue(decodeFileBlock.contains("MAX_DECODE_DIMENSION_PX"))
    }

    @Test
    fun computeSampleSize_alwaysProducesPowerOfTwoKeepingDecodedDimensionsWithinMax() {
        val dimensions = listOf(
            4000 to 3000,
            6000 to 4000,
            12000 to 9000,
            1000 to 10000,
            10000 to 1000,
            16384 to 16384
        )

        for (maxDim in listOf(ImageTransformHelper.MAX_DECODE_DIMENSION_PX, 1024)) {
            for ((w, h) in dimensions) {
                val sampleSize = ImageTransformHelper.computeSampleSize(w, h, maxDim)
                assertTrue("sampleSize ($sampleSize) must be >= 1", sampleSize >= 1)
                assertEquals(
                    "sampleSize ($sampleSize) must be a power of two",
                    0,
                    sampleSize and (sampleSize - 1)
                )
                assertTrue(
                    "Decoded width (${w / sampleSize}) must be <= $maxDim",
                    (w / sampleSize) <= maxDim
                )
                assertTrue(
                    "Decoded height (${h / sampleSize}) must be <= $maxDim",
                    (h / sampleSize) <= maxDim
                )
            }
        }
    }

    private fun locateCanvasObjectsFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("feature/canvas-objects/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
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
