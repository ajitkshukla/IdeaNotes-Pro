package com.ideanotes.pro.ink

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

interface HandwritingRecognitionService {
    val languageTag: String
    suspend fun ensureModelDownloaded(): Result<Unit>
    suspend fun recognize(strokes: List<InkStroke>): Result<String>

    suspend fun recognizeTableCells(
        table: DetectedTable,
        allStrokes: List<InkStroke>
    ): Map<Pair<Int, Int>, String> {
        if (table.cellStrokeIndices.isEmpty() || allStrokes.isEmpty()) return emptyMap()
        val results = linkedMapOf<Pair<Int, Int>, String>()
        val sortedEntries = table.cellStrokeIndices.entries
            .sortedWith(
                compareBy<Map.Entry<Pair<Int, Int>, List<Int>>> { it.key.first }
                    .thenBy { it.key.second }
            )
        for ((cellKey, strokeIndices) in sortedEntries) {
            if (strokeIndices.isEmpty()) continue
            val cellStrokes = strokeIndices.mapNotNull { idx ->
                if (idx in allStrokes.indices) allStrokes[idx] else null
            }
            if (cellStrokes.isEmpty()) continue
            val recognized = recognize(cellStrokes).getOrNull()?.trim().orEmpty()
            if (recognized.isNotBlank()) {
                results[cellKey] = recognized
            }
        }
        return results
    }
}

class HandwritingRecognizer(
    override val languageTag: String = "en-US"
) : HandwritingRecognitionService {

    private val model: DigitalInkRecognitionModel by lazy {
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
            ?: error("Unsupported handwriting language tag: $languageTag")
        DigitalInkRecognitionModel.builder(identifier).build()
    }

    override suspend fun ensureModelDownloaded(): Result<Unit> = runSuspendCatching {
        val manager = RemoteModelManager.getInstance()
        val isDownloaded = manager.isModelDownloaded(model).await()
        if (!isDownloaded) {
            manager.download(model, DownloadConditions.Builder().build()).await()
        }
    }

    override suspend fun recognize(strokes: List<InkStroke>): Result<String> = runSuspendCatching {
        val handwritingStrokes = InkEngine.filterForOcr(strokes)
        if (handwritingStrokes.isEmpty()) return@runSuspendCatching ""

        val overallBounds = computeOverallBounds(handwritingStrokes) ?: return@runSuspendCatching ""

        ensureModelDownloaded().getOrThrow()

        val contentWidth = overallBounds.width.coerceAtLeast(0f)
        val contentHeight = overallBounds.height.coerceAtLeast(0f)
        val padding = maxOf(MIN_WRITING_AREA_PADDING, contentHeight * 0.25f)
        val offsetX = padding - overallBounds.minX
        val offsetY = padding - overallBounds.minY

        val inkBuilder = Ink.builder()
        var validStrokeCount = 0
        for (stroke in handwritingStrokes) {
            val strokeBuilder = Ink.Stroke.builder()
            var pointCount = 0
            var lastTimestamp = Long.MIN_VALUE
            for (pt in stroke.points) {
                if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                val monotonicTs = if (lastTimestamp != Long.MIN_VALUE && pt.timestamp < lastTimestamp) {
                    lastTimestamp
                } else {
                    pt.timestamp
                }
                lastTimestamp = monotonicTs
                strokeBuilder.addPoint(
                    Ink.Point.create(pt.x + offsetX, pt.y + offsetY, monotonicTs)
                )
                pointCount++
            }
            if (pointCount > 0) {
                inkBuilder.addStroke(strokeBuilder.build())
                validStrokeCount++
            }
        }

        if (validStrokeCount == 0) return@runSuspendCatching ""

        val writingArea = WritingArea(
            (contentWidth + padding * 2f).coerceAtLeast(MIN_WRITING_AREA_DIMENSION),
            (contentHeight + padding * 2f).coerceAtLeast(MIN_WRITING_AREA_DIMENSION)
        )
        val recognitionContext = RecognitionContext.builder()
            .setPreContext("")
            .setWritingArea(writingArea)
            .build()

        val recognizer = DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(model).build()
        )
        try {
            val result = recognizer.recognize(inkBuilder.build(), recognitionContext).await()
            result.candidates
                .firstOrNull { !it.text.isNullOrBlank() }
                ?.text
                ?.trim()
                .orEmpty()
        } finally {
            recognizer.close()
        }
    }

    override suspend fun recognizeTableCells(
        table: DetectedTable,
        allStrokes: List<InkStroke>
    ): Map<Pair<Int, Int>, String> {
        return super.recognizeTableCells(table, allStrokes)
    }

    private fun computeOverallBounds(strokes: List<InkStroke>): InkBounds? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var hasPoint = false
        for (stroke in strokes) {
            for (pt in stroke.points) {
                if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
                hasPoint = true
            }
        }
        return if (hasPoint) InkBounds(minX, minY, maxX, maxY) else null
    }

    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private companion object {
        const val MIN_WRITING_AREA_PADDING = 24f
        const val MIN_WRITING_AREA_DIMENSION = 64f
    }
}
