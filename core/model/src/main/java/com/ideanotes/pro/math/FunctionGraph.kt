package com.ideanotes.pro.math

import kotlin.math.abs

/** Bounded sampling of an explicit plot command. Invoke on a worker dispatcher. */
object FunctionGraph {
    private const val INTERVALS = 1600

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
                    // A smooth peak can depart from the chord just like a pole.
                    // Retain it if the adjacent quarter samples bend back smoothly.
                    val midX = x - 10.0 / INTERVALS
                    val middle = at(midX)
                    val span = abs(y - left)
                    if (middle == null) {
                        split()
                    } else {
                        val deviation = abs(middle - (y + left) / 2)
                        if (deviation > 0.45 * span + 0.01) {
                            val a = at(midX - 5.0 / INTERVALS)
                            val b = at(midX + 5.0 / INTERVALS)
                            // Favor a gap for suspicious sign changes. An off-grid
                            // pole near the midpoint can otherwise look like a peak.
                            if (a == null || b == null ||
                                (left * y < 0 && span > 0.01) ||
                                abs(a - (left + middle) / 2) >= deviation * 0.75 ||
                                abs(b - (middle + y) / 2) >= deviation * 0.75
                            ) split() else line.add(midX.toFloat() to middle.toFloat())
                        }
                    }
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
