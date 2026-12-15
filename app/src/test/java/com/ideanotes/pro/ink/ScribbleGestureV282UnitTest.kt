package com.ideanotes.pro.ink

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ScribbleGestureV282UnitTest {

    private fun makeStroke(points: List<InkPoint>): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 3.5f,
        points = points
    )

    @Test
    fun detectScribble_144HzSubPixelHorizontal4PassInCompactCell_returnsNonNullBounds() {
        // Synthesize a 144 Hz (~7ms/sample) genuine 4-pass horizontal scratch-out (-> <- -> <-, 3 reversals)
        // over a compact >= 24px wide span with width >= height * 1.25f inside a 100x40px table cell,
        // using sub-threshold per-sample deltas (|dx| = 0.9f < 1.5f).
        val points = mutableListOf<InkPoint>()
        var t = 1_000L
        var x = 20f
        var y = 14f
        val dxStep = 0.9f
        val dyDrift = 0.1f
        val stepsPerPass = 28 // 28 * 0.9f = 25.2px span (>= 24px), total height = 112 * 0.1f = 11.2px

        points.add(InkPoint(x, y, t))

        // 4 alternating passes: right -> left -> right -> left (3 X reversals)
        for (pass in 0 until 4) {
            val dir = if (pass % 2 == 0) 1f else -1f
            repeat(stepsPerPass) {
                x += dir * dxStep
                y += dyDrift
                t += 7L
                points.add(InkPoint(x, y, t))
            }
        }

        val stroke = makeStroke(points)
        val bounds = PenGestureDetector.detectScribble(stroke, compactMode = true)
        assertNotNull("Expected 144 Hz sub-pixel 4-pass horizontal scratch-out in compact cell to be detected", bounds)
        assertTrue("Expected compact horizontal span >= 24px", bounds!!.width in 24f..30f)
        assertTrue("Expected horizontal aspect ratio width >= height * 1.25f", bounds.width >= bounds.height * 1.25f)
        assertTrue("Expected stroke to stay inside 100x40px cell", bounds.height <= 40f)
    }

    @Test
    fun detectScribble_compactVertical5PassScratchOutInCell_returnsNonNullBounds() {
        // Synthesize a 144 Hz genuine 5-pass vertical scratch-out (down -> up -> down -> up -> down, 4 reversals)
        // inside a 100x40px table cell with sub-threshold |dy| = 0.9f per sample.
        val points = mutableListOf<InkPoint>()
        var t = 2_000L
        var x = 44f
        var y = 6f
        val dyStep = 0.9f
        val dxDrift = 0.08f
        val stepsPerPass = 28 // 28 * 0.9f = 25.2px vertical span (>= 24px), width = 140 * 0.08f = 11.2px

        points.add(InkPoint(x, y, t))

        // 5 alternating passes: down -> up -> down -> up -> down (4 Y reversals)
        for (pass in 0 until 5) {
            val dir = if (pass % 2 == 0) 1f else -1f
            repeat(stepsPerPass) {
                y += dir * dyStep
                x += dxDrift
                t += 7L
                points.add(InkPoint(x, y, t))
            }
        }

        val stroke = makeStroke(points)
        val bounds = PenGestureDetector.detectScribble(stroke, compactMode = true)
        assertNotNull("Expected compact 5-pass vertical scratch-out in cell to be detected", bounds)
        assertTrue("Expected vertical span >= 24px", bounds!!.height >= 24f)
        assertTrue("Expected vertical scratch-out to fit in 100x40px cell", bounds.width <= 100f && bounds.height <= 40f)
    }

    @Test
    fun detectScribble_compactDiagonal4PassScratchOutInCell_returnsNonNullBounds() {
        // Synthesize a 144 Hz genuine 4-pass diagonal scratch-out (down-right -> up-left -> down-right -> up-left,
        // 3 reversals in both X and Y) inside a 100x40px cell with sub-threshold per-sample deltas.
        val points = mutableListOf<InkPoint>()
        var t = 3_000L
        var x = 30f
        var y = 6f
        val step = 0.85f
        val stepsPerPass = 30 // 30 * 0.85f = 25.5px span in X and Y (>= 24px)

        points.add(InkPoint(x, y, t))

        // Pass 1: down-right
        repeat(stepsPerPass) {
            x += step
            y += step
            t += 7L
            points.add(InkPoint(x, y, t))
        }
        // Pass 2: up-left
        repeat(stepsPerPass) {
            x -= step
            y -= step * 0.94f
            t += 7L
            points.add(InkPoint(x, y, t))
        }
        // Pass 3: down-right
        repeat(stepsPerPass) {
            x += step
            y += step * 0.96f
            t += 7L
            points.add(InkPoint(x, y, t))
        }
        // Pass 4: up-left
        repeat(stepsPerPass) {
            x -= step
            y -= step * 0.94f
            t += 7L
            points.add(InkPoint(x, y, t))
        }

        val stroke = makeStroke(points)
        val bounds = PenGestureDetector.detectScribble(stroke, compactMode = true)
        assertNotNull("Expected compact 4-pass diagonal scratch-out in cell to be detected", bounds)
        assertTrue("Expected diagonal major span >= 24px", maxOf(bounds!!.width, bounds.height) >= 24f)
        assertTrue("Expected diagonal scratch-out to fit in 100x40px cell", bounds.width <= 100f && bounds.height <= 40f)
    }

    @Test
    fun detectScribble_singleLettersAndThisIsSoGoodInCompactCell_neverFalseTrigger() {
        val adversarialStrokes: Map<String, List<Pair<Float, Float>>> = linkedMapOf(
            // Single lowercase & uppercase letters with curves, loops, or 2-reversal S/Z geometry
            "s" to listOf(
                34f to 10f, 22f to 10f, 14f to 14f, 16f to 20f,
                28f to 24f, 36f to 30f, 24f to 34f, 12f to 32f
            ),
            "S" to listOf(
                38f to 8f, 24f to 6f, 12f to 12f, 16f to 19f,
                30f to 24f, 38f to 31f, 24f to 38f, 12f to 34f
            ),
            "g" to listOf(
                32f to 14f, 18f to 12f, 14f to 22f, 26f to 26f,
                34f to 16f, 32f to 38f, 20f to 42f, 14f to 34f
            ),
            "o" to listOf(
                28f to 10f, 14f to 14f, 12f to 26f, 24f to 34f,
                36f to 26f, 34f to 14f, 26f to 10f
            ),
            "d" to listOf(
                30f to 18f, 16f to 18f, 14f to 30f, 28f to 32f,
                32f to 6f, 32f to 34f, 38f to 32f
            ),
            "e" to listOf(
                14f to 24f, 34f to 22f, 28f to 12f, 14f to 18f,
                16f to 32f, 34f to 32f
            ),
            "a" to listOf(
                32f to 16f, 16f to 16f, 14f to 30f, 28f to 32f,
                34f to 18f, 34f to 34f, 40f to 32f
            ),
            "z" to listOf(
                10f to 12f, 36f to 12f, 10f to 36f, 36f to 36f
            ),
            "3" to listOf(
                12f to 10f, 34f to 10f, 26f to 20f, 18f to 22f,
                36f to 28f, 28f to 38f, 12f to 36f
            ),
            "5" to listOf(
                34f to 10f, 14f to 10f, 14f to 22f, 34f to 24f,
                34f to 34f, 14f to 36f
            ),
            "8" to listOf(
                24f to 10f, 14f to 16f, 34f to 28f, 24f to 36f,
                14f to 28f, 34f to 16f, 24f to 10f
            ),
            // Cursive words from "this is so good"
            "this" to listOf(
                10f to 10f, 12f to 34f, 22f to 28f, 30f to 8f,
                30f to 34f, 36f to 20f, 44f to 20f, 46f to 34f,
                56f to 22f, 58f to 34f, 68f to 28f, 82f to 20f,
                72f to 24f, 86f to 32f, 74f to 34f
            ),
            "is" to listOf(
                12f to 18f, 14f to 34f, 26f to 28f, 40f to 18f,
                30f to 20f, 44f to 28f, 34f to 34f, 50f to 32f
            ),
            "so" to listOf(
                30f to 16f, 16f to 18f, 28f to 28f, 14f to 34f,
                34f to 28f, 48f to 18f, 38f to 26f, 48f to 34f,
                58f to 24f, 48f to 18f, 64f to 20f
            ),
            "good" to listOf(
                26f to 16f, 14f to 20f, 24f to 28f, 28f to 18f,
                26f to 42f, 18f to 38f, 36f to 24f, 48f to 18f,
                42f to 32f, 54f to 26f, 68f to 18f, 62f to 32f,
                76f to 26f, 92f to 20f, 84f to 32f, 98f to 28f,
                102f to 8f, 102f to 34f, 112f to 32f
            )
        )

        var baseTime = 7_000L
        for ((label, waypoints) in adversarialStrokes) {
            val stroke = interpolateWaypoints(
                waypoints = waypoints,
                startTimeMs = baseTime,
                stepMs = 8L,
                samplesPerSegment = 5
            )
            baseTime += 500L

            assertNull(
                "Handwritten '$label' must never trigger scribble in compactMode = true",
                PenGestureDetector.detectScribble(stroke, compactMode = true)
            )
            assertNull(
                "Handwritten '$label' must never trigger scribble in compactMode = false",
                PenGestureDetector.detectScribble(stroke, compactMode = false)
            )
        }
    }

    @Test
    fun detectScribble_handwritingHe_returnsNullInBothModes() {
        // Cursive "He": tall down-stem, trace up to crossbar, right stem, right-progressing 'e' loop
        val heWaypoints = listOf(
            10f to 6f,
            10f to 32f,
            10f to 19f,
            24f to 19f,
            24f to 6f,
            24f to 32f,
            34f to 26f,
            44f to 22f,
            40f to 16f,
            34f to 22f,
            38f to 30f,
            50f to 28f
        )
        val heStroke = interpolateWaypoints(heWaypoints, startTimeMs = 4_000L, stepMs = 10L, samplesPerSegment = 4)
        assertNull("Handwriting 'He' must not trigger scribble (compactMode = false)", PenGestureDetector.detectScribble(heStroke, compactMode = false))
        assertNull("Handwriting 'He' must not trigger scribble (compactMode = true)", PenGestureDetector.detectScribble(heStroke, compactMode = true))
    }

    @Test
    fun detectScribble_handwritingIt_returnsNullInBothModes() {
        // Cursive "it": short stem of 'i', connector up to 't' stem, down and tail right
        val itWaypoints = listOf(
            12f to 18f,
            13f to 30f,
            20f to 26f,
            26f to 8f,
            27f to 30f,
            36f to 28f
        )
        val itStroke = interpolateWaypoints(itWaypoints, startTimeMs = 5_000L, stepMs = 10L, samplesPerSegment = 4)
        assertNull("Handwriting 'it' must not trigger scribble (compactMode = false)", PenGestureDetector.detectScribble(itStroke, compactMode = false))
        assertNull("Handwriting 'it' must not trigger scribble (compactMode = true)", PenGestureDetector.detectScribble(itStroke, compactMode = true))
    }

    @Test
    fun detectScribble_cursiveWaveMOrW_returnsNullInBothModes() {
        // Cursive "m" / "w" sine-like wave progressing monotonically right
        val cursiveWavePoints = mutableListOf<InkPoint>()
        var t = 6_000L
        val totalSamples = 90
        for (i in 0..totalSamples) {
            val progress = i.toFloat() / totalSamples
            val x = 10f + progress * 90f // 90px monotonic rightward progression
            val y = 20f - 10f * sin(progress * 6.0 * PI).toFloat() // 3 smooth humps (height 20px)
            cursiveWavePoints.add(InkPoint(x, y, t))
            t += 7L
        }
        val cursiveWaveStroke = makeStroke(cursiveWavePoints)
        assertNull("Cursive 'm'/'w' wave must not trigger scribble (compactMode = false)", PenGestureDetector.detectScribble(cursiveWaveStroke, compactMode = false))
        assertNull("Cursive 'm'/'w' wave must not trigger scribble (compactMode = true)", PenGestureDetector.detectScribble(cursiveWaveStroke, compactMode = true))
    }

    private fun interpolateWaypoints(
        waypoints: List<Pair<Float, Float>>,
        startTimeMs: Long,
        stepMs: Long,
        samplesPerSegment: Int
    ): InkStroke {
        val points = mutableListOf<InkPoint>()
        var t = startTimeMs
        for (seg in 0 until waypoints.lastIndex) {
            val (x0, y0) = waypoints[seg]
            val (x1, y1) = waypoints[seg + 1]
            val startIdx = if (seg == 0) 0 else 1
            for (s in startIdx..samplesPerSegment) {
                val frac = s.toFloat() / samplesPerSegment
                points.add(InkPoint(x0 + (x1 - x0) * frac, y0 + (y1 - y0) * frac, t))
                t += stepMs
            }
        }
        return makeStroke(points)
    }
}
