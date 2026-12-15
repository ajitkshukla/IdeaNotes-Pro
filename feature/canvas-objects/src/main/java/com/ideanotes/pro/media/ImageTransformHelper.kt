package com.ideanotes.pro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Normalized image crop rectangle with coordinates in [0f, 1f].
 */
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isFullImage(epsilon: Float = 1e-4f): Boolean {
        return left <= epsilon &&
            top <= epsilon &&
            right >= 1f - epsilon &&
            bottom >= 1f - epsilon
    }

    /**
     * Clamps all edges to [0f, 1f], swaps inverted edges, and enforces a minimum
     * width and height span of [minSpan] (default 0.15f).
     */
    fun normalized(minSpan: Float = MIN_CROP_SPAN): CropRect {
        val effectiveMinSpan = if (minSpan.isFinite()) minSpan.coerceIn(0.01f, 1f) else MIN_CROP_SPAN

        val rawL = if (left.isFinite()) left.coerceIn(0f, 1f) else 0f
        val rawT = if (top.isFinite()) top.coerceIn(0f, 1f) else 0f
        val rawR = if (right.isFinite()) right.coerceIn(0f, 1f) else 1f
        val rawB = if (bottom.isFinite()) bottom.coerceIn(0f, 1f) else 1f

        var l = minOf(rawL, rawR)
        var r = maxOf(rawL, rawR)
        var t = minOf(rawT, rawB)
        var b = maxOf(rawT, rawB)

        if (r - l < effectiveMinSpan) {
            r = (l + effectiveMinSpan).coerceAtMost(1f)
            l = (r - effectiveMinSpan).coerceAtLeast(0f)
        }
        if (b - t < effectiveMinSpan) {
            b = (t + effectiveMinSpan).coerceAtMost(1f)
            t = (b - effectiveMinSpan).coerceAtLeast(0f)
        }

        return CropRect(
            left = l.coerceIn(0f, 1f),
            top = t.coerceIn(0f, 1f),
            right = r.coerceIn(0f, 1f),
            bottom = b.coerceIn(0f, 1f)
        )
    }

    companion object {
        const val MIN_CROP_SPAN: Float = 0.15f
        val FULL: CropRect = CropRect(0f, 0f, 1f, 1f)
    }
}

object ImageTransformHelper {

    const val DEFAULT_MIN_WIDTH_DP: Float = 100f
    const val DEFAULT_MAX_WIDTH_DP: Float = 900f
    const val DEFAULT_MIN_HEIGHT_DP: Float = 80f
    const val DEFAULT_MAX_HEIGHT_DP: Float = 720f
    const val MAX_DECODE_DIMENSION_PX: Int = 2048

    private const val CROPPED_IMAGES_DIR = "cropped_images"

    /**
     * Computes a power-of-two [BitmapFactory.Options.inSampleSize] so neither decoded
     * dimension exceeds [maxDimPx]. Returns `1` when inputs are non-positive.
     */
    fun computeSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        maxDimPx: Int = MAX_DECODE_DIMENSION_PX
    ): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimPx <= 0) return 1
        var sampleSize = 1
        while ((srcWidth / sampleSize) > maxDimPx || (srcHeight / sampleSize) > maxDimPx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * Clamps an image's (x, y) canvas position in pixels so x stays within [0f, maxWidthPx]
     * and y stays non-negative (notes scroll vertically).
     */
    fun clampPosition(x: Float, y: Float, maxWidthPx: Float): Pair<Float, Float> {
        val safeMaxX = if (maxWidthPx.isFinite() && maxWidthPx > 0f) maxWidthPx else 0f
        val safeX = if (x.isFinite()) x.coerceIn(0f, safeMaxX) else 0f
        val safeY = if (y.isFinite()) y.coerceAtLeast(0f) else 0f
        return safeX to safeY
    }

    /**
     * Clamps an image's display dimensions in dp to valid interactive bounds.
     */
    fun clampSizeDp(
        widthDp: Float,
        heightDp: Float,
        minW: Float = DEFAULT_MIN_WIDTH_DP,
        maxW: Float = DEFAULT_MAX_WIDTH_DP,
        minH: Float = DEFAULT_MIN_HEIGHT_DP,
        maxH: Float = DEFAULT_MAX_HEIGHT_DP
    ): Pair<Float, Float> {
        val loW = minOf(minW, maxW)
        val hiW = maxOf(minW, maxW)
        val loH = minOf(minH, maxH)
        val hiH = maxOf(minH, maxH)

        val safeW = if (widthDp.isFinite()) widthDp.coerceIn(loW, hiW) else 320f.coerceIn(loW, hiW)
        val safeH = if (heightDp.isFinite()) heightDp.coerceIn(loH, hiH) else 240f.coerceIn(loH, hiH)
        return safeW to safeH
    }

    /**
     * Clamps an image's display dimensions in dp while preserving [aspectRatio] (width / height).
     * Falls back to [clampSizeDp] when [aspectRatio] is non-finite or non-positive.
     */
    fun clampSizePreservingAspect(
        widthDp: Float,
        heightDp: Float,
        aspectRatio: Float,
        minW: Float = DEFAULT_MIN_WIDTH_DP,
        maxW: Float = DEFAULT_MAX_WIDTH_DP,
        minH: Float = DEFAULT_MIN_HEIGHT_DP,
        maxH: Float = DEFAULT_MAX_HEIGHT_DP
    ): Pair<Float, Float> {
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) {
            return clampSizeDp(widthDp, heightDp, minW, maxW, minH, maxH)
        }

        val loW = minOf(minW, maxW)
        val hiW = maxOf(minW, maxW)
        val loH = minOf(minH, maxH)
        val hiH = maxOf(minH, maxH)

        var w = if (widthDp.isFinite()) widthDp.coerceIn(loW, hiW) else 320f.coerceIn(loW, hiW)
        var h = w / aspectRatio
        if (h < loH || h > hiH) {
            h = h.coerceIn(loH, hiH)
            w = (h * aspectRatio).coerceIn(loW, hiW)
        }
        return w to h
    }

    /**
     * Decodes [sourceUri] via [Context.getContentResolver] or local [File], crops it using the
     * normalized [crop] rectangle, saves the result as a PNG under
     * `context.filesDir/cropped_images/`, and returns its `file://` URI.
     *
     * Never throws uncaught exceptions; all failures are captured in [Result.failure].
     */
    fun cropImageToLocalFile(
        context: Context,
        sourceUri: String,
        crop: CropRect
    ): Result<String> = runCatching {
        require(sourceUri.isNotBlank()) { "Source image URI is blank." }

        val normalizedCrop = crop.normalized()
        val sourceBitmap = decodeBitmap(context, sourceUri)
            ?: throw IllegalStateException("Unable to decode source image: $sourceUri")

        var croppedBitmap: Bitmap? = null
        try {
            val srcW = sourceBitmap.width
            val srcH = sourceBitmap.height
            require(srcW > 0 && srcH > 0) {
                "Decoded bitmap has invalid dimensions: ${srcW}x${srcH}"
            }

            val cropX = (normalizedCrop.left * srcW).roundToInt()
                .coerceIn(0, (srcW - 1).coerceAtLeast(0))
            val cropY = (normalizedCrop.top * srcH).roundToInt()
                .coerceIn(0, (srcH - 1).coerceAtLeast(0))
            val cropRightPx = (normalizedCrop.right * srcW).roundToInt()
                .coerceIn(cropX + 1, srcW)
            val cropBottomPx = (normalizedCrop.bottom * srcH).roundToInt()
                .coerceIn(cropY + 1, srcH)

            val cropW = (cropRightPx - cropX).coerceAtLeast(1)
            val cropH = (cropBottomPx - cropY).coerceAtLeast(1)

            croppedBitmap = Bitmap.createBitmap(sourceBitmap, cropX, cropY, cropW, cropH)

            val outDir = File(context.filesDir, CROPPED_IMAGES_DIR).apply {
                if (!exists()) mkdirs()
            }
            val fileName = "crop_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.png"
            val outFile = File(outDir, fileName)

            FileOutputStream(outFile).use { outputStream ->
                val compressed = croppedBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                check(compressed) { "Failed to encode cropped bitmap as PNG." }
                outputStream.flush()
            }

            Uri.fromFile(outFile).toString()
        } finally {
            if (croppedBitmap != null && croppedBitmap !== sourceBitmap && !croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }
            if (!sourceBitmap.isRecycled) {
                sourceBitmap.recycle()
            }
        }
    }

    private fun decodeBitmap(context: Context, sourceUri: String): Bitmap? {
        val trimmed = sourceUri.trim()
        if (trimmed.startsWith("/")) {
            val directFile = File(trimmed)
            if (directFile.exists() && directFile.isFile) {
                return decodeFileSampled(directFile.absolutePath)
            }
        }

        val parsedUri = Uri.parse(trimmed)
        if (parsedUri.scheme.equals("file", ignoreCase = true)) {
            val filePath = parsedUri.path
            if (!filePath.isNullOrBlank()) {
                val localFile = File(filePath)
                if (localFile.exists() && localFile.isFile) {
                    return decodeFileSampled(localFile.absolutePath)
                }
            }
        }

        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(parsedUri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, boundsOpts)
        } ?: return null

        val sample = computeSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DECODE_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
        }
        return context.contentResolver.openInputStream(parsedUri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, decodeOpts)
        }
    }

    private fun decodeFileSampled(filePath: String): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, boundsOpts)
        val sample = computeSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DECODE_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
        }
        return BitmapFactory.decodeFile(filePath, decodeOpts)
    }
}
