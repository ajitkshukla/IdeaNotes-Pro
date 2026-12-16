package com.ideanotes.pro

import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import org.junit.Assert.*
import org.junit.Test

class PrecisionShapeTest {
    private fun draw(kind: ShapeKind, x: Float, y: Float) =
        ShapeStrokeGenerator.generate(kind, 0f, 0f, x, y, 1L, 2f, 10L)

    @Test fun closedShapesStayInsideReversedDrags() {
        for (kind in ShapeKind.entries - setOf(ShapeKind.LINE, ShapeKind.ARROW)) {
            val stroke = draw(kind, -50f, 24f)
            assertTrue(stroke.isShape)
            val points = stroke.points
            assertTrue(points.all { it.x in -50f..0f && it.y in 0f..24f })
            assertEquals(points.first().x, points.last().x, 0f)
            assertEquals(points.first().y, points.last().y, 0f)
            assertTrue(draw(kind, 0f, 0f).points.all { it.x.isFinite() && it.y.isFinite() })
        }
    }

    @Test fun roundAndSquareFitTheShorterSide() {
        for (kind in listOf(ShapeKind.SQUARE, ShapeKind.ROUND)) {
            val points = draw(kind, 60f, -20f).points
            assertEquals(20f, points.maxOf { it.x }, 0f)
            assertEquals(-20f, points.minOf { it.y }, 0f)
        }
    }
}
