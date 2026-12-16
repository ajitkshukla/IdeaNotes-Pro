package com.ideanotes.pro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.FunctionGraph
import com.ideanotes.pro.math.LinearEquationSolver
import com.ideanotes.pro.math.MatrixMath
import com.ideanotes.pro.math.PolynomialIntegral

internal val mathExamples = listOf(
    "Graph" to "plot(x^2 - 4)",
    "Integral" to "integrate(3x^2 + 2x - 1)",
    "System" to "x + y = 3\nx - y = 1",
    "Determinant" to "det([1,2;3,4])",
    "Inverse" to "inv([1,2;3,4])",
    "Multiply" to "mul([1,2;3,4],[5;6])",
    "Transpose" to "transpose([1,2;3,4])"
)

internal data class MathDetails(
    val answer: String? = null,
    val steps: List<String> = emptyList(),
    val graph: List<List<Pair<Float, Float>>> = emptyList()
)

/** Call on the computation dispatcher. The note stores a reusable expression. */
internal fun mathDetails(source: String): MathDetails {
    if (source.length > 2048) return MathDetails()
    val input = source.trim()
    if (input.startsWith("plot(", true)) {
        val lines = FunctionGraph.sample(input)
        return MathDetails(input.takeIf { lines.isNotEmpty() }, graph = lines)
    }
    val answer = CalculationPreview.render(input) ?: return MathDetails()
    val steps = when {
        '=' in input || '＝' in input -> LinearEquationSolver.steps(input)
        '[' in input -> MatrixMath.steps(input)
        else -> PolynomialIntegral.steps(input)
    }
    return MathDetails(answer, steps)
}

@Composable
internal fun GraphPreview(lines: List<List<Pair<Float, Float>>>) {
    val axis = MaterialTheme.colorScheme.onSurface
    val curve = MaterialTheme.colorScheme.primary
    val visible = lines.any { series -> series.any { it.second in -10f..10f } }
    Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Canvas(Modifier.sizeIn(maxWidth = 260.dp, maxHeight = 260.dp).fillMaxWidth().aspectRatio(1f)
            .semantics { contentDescription = "Function graph. Both axes range from minus ten to ten." }) {
            val unit = size.minDimension / 20f
            clipRect {
                for (i in -10..10) {
                    val color = axis.copy(alpha = if (i == 0) .72f else if (i % 5 == 0) .23f else .09f)
                    val x = center.x + i * unit
                    val y = center.y + i * unit
                    val width = if (i == 0) 1.2.dp.toPx() else .65.dp.toPx()
                    drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
                    drawLine(color, Offset(0f, y), Offset(size.width, y), width)
                }
                // Clip in data coordinates before scaling to avoid huge Canvas coordinates.
                for (line in lines) for (index in 1 until line.size) {
                    val (x0, y0) = line[index - 1]
                    val (x1, y1) = line[index]
                    if (minOf(y0, y1) > 10f || maxOf(y0, y1) < -10f) continue
                    fun point(x: Float, y: Float): Offset {
                        val clipped = y.coerceIn(-10f, 10f)
                        val along = if (clipped == y) x else
                            (x0 + (x1 - x0) * ((clipped.toDouble() - y0) / (y1.toDouble() - y0))).toFloat()
                        return Offset(center.x + unit * along, center.y - unit * clipped)
                    }
                    drawLine(curve, point(x0, y0), point(x1, y1), 2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
    }
    Text("x and y from −10 to 10 · 1 unit per square · radians", style = MaterialTheme.typography.bodySmall)
    if (!visible) Text("No sampled points inside this window.", style = MaterialTheme.typography.bodySmall)
}
