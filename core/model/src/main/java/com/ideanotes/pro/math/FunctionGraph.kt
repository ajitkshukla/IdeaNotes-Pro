package com.ideanotes.pro.math

import kotlin.math.abs

/** Bounded sampling of an explicit plot command. Invoke on a worker dispatcher. */
object FunctionGraph {
    private const val INTERVALS = 400

    fun sample(input: String): List<List<Pair<Float, Float>>> {
        if (input.length > 512) return emptyList()
        val command = input.trim()
        if (!command.startsWith("plot(", ignoreCase = true) || !command.endsWith(')')) return emptyList()
        val expression = command.substring(5, command.lastIndex)
        if (expression.any { it in "=?！!" }) return emptyList()
        val evaluate = try {
            MathExpressionEvaluator.graphFunction(expression)
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        fun at(x: Double): Double? = try {
            evaluate(x).takeIf { it.toFloat().isFinite() }
        } catch (_: ArithmeticException) {
            null
        }

        val segments = mutableListOf<List<Pair<Float, Float>>>()
        var line = mutableListOf<Pair<Float, Float>>()
        fun split() {
            if (line.size >= 2) segments.add(line)
            line = mutableListOf()
        }
        var previous: Double? = null
        try {
            for (i in 0..INTERVALS) {
                val x = (i - INTERVALS / 2) * 20.0 / INTERVALS
                val y = at(x)
                val left = previous
                previous = y
                if (y == null) {
                    split()
                    continue
                }
                if (left != null) {
                    // A line across a pole (even between grid points) can look like a root.
                    // Break when the midpoint is undefined or strongly departs from the chord.
                    val middle = at(x - 10.0 / INTERVALS)
                    val span = abs(y - left)
                    if (middle == null || abs(middle - (y + left) / 2) > 0.45 * span + 0.01) split()
                }
                line.add(x.toFloat() to y.toFloat())
            }
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        split()
        return segments
    }
}
