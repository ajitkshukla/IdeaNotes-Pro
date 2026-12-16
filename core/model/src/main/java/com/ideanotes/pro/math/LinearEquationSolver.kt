package com.ideanotes.pro.math

import java.math.BigDecimal
import java.math.BigInteger

/** A shared route for typed and corrected ink. An ending '=' still prompts arithmetic. */
object CalculationPreview {
    fun render(input: String): String? {
        if (input.length > 2048) return null
        val source = input.trim().replace('＝', '=')
        if (source.contains('x', ignoreCase = true) && '=' in source &&
            source.substringAfter('=').trim().any { it != '?' }
        ) {
            return LinearEquationSolver.solve(source)?.let { "$source  →  $it" }
        }
        return MathExpressionEvaluator.evaluate(source).getOrNull()?.let {
            "${it.normalizedExpression} = ${it.formattedResult}"
        }
    }
}

/** Exact affine arithmetic. No sampling, floating-point tolerances or external service. */
object LinearEquationSolver {
    private val zero = BigInteger.ZERO
    private val one = BigInteger.ONE

    fun solve(raw: String): String? {
        if (raw.length > 512) return null
        val expression = raw.replace('X', 'x').replace('＝', '=')
            .replace('×', '*').replace('·', '*').replace('÷', '/')
            .replace('−', '-').replace('–', '-').replace('—', '-')
        if ('x' !in expression || expression.count { it == '=' } != 1) return null
        return try {
            val left = Parser(expression.substringBefore('=')).parse()
            val right = Parser(expression.substringAfter('=')).parse()
            val diff = left + -right
            when {
                diff.a == zero && diff.b == zero -> "All real x"
                diff.a == zero -> "No solution"
                else -> {
                    val gcd = diff.a.gcd(diff.b)
                    val denominator = diff.a.abs() / gcd
                    val numerator = (if (diff.a.signum() < 0) diff.b else -diff.b) / gcd
                    if (denominator == one) "x = $numerator" else "x = $numerator/$denominator"
                }
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // (a*x + b)/d. Track occurrences separately so x*(x-x) and x/(x-x+1)
    // are rejected even when a coefficient simplifies to zero.
    private data class Form(val a: BigInteger, val b: BigInteger, val d: BigInteger, val hasX: Boolean) {
        operator fun unaryMinus() = copy(a = -a, b = -b)
        operator fun plus(rhs: Form) = Form(
            a * rhs.d + rhs.a * d, b * rhs.d + rhs.b * d, d * rhs.d, hasX || rhs.hasX
        )

        operator fun times(rhs: Form): Form {
            require(!hasX || !rhs.hasX)
            return Form(a * rhs.b + b * rhs.a, b * rhs.b, d * rhs.d, hasX || rhs.hasX)
        }

        operator fun div(rhs: Form): Form {
            require(!rhs.hasX && rhs.b != zero)
            return Form(a * rhs.d, b * rhs.d, d * rhs.b, hasX)
        }
    }

    private class Parser(val source: String) {
        var pos = 0

        private fun peek(): Char? {
            while (source.getOrNull(pos)?.isWhitespace() == true) pos++
            return source.getOrNull(pos)
        }

        fun parse(): Form = sum(0).also { require(peek() == null) }

        private fun sum(depth: Int): Form {
            require(depth <= 24)
            var result = product(depth)
            while (true) {
                val op = peek()
                if (op != '+' && op != '-') return result
                pos++
                val right = product(depth)
                result += if (op == '-') -right else right
            }
        }

        private fun product(depth: Int): Form {
            var result = factor(depth)
            while (true) {
                val op = peek()
                when (op) {
                    '*', '/' -> pos++
                    'x', '(' -> Unit // implicit multiplication
                    else -> return result
                }
                val right = factor(depth)
                result = if (op == '/') result / right else result * right
            }
        }

        private fun factor(depth: Int): Form {
            val sign = peek()
            if (sign == '-' || sign == '+') pos++
            val value = when (peek()) {
                'x' -> {
                    pos++
                    Form(one, zero, one, true)
                }
                '(' -> {
                    pos++
                    val nested = sum(depth + 1)
                    require(peek() == ')')
                    pos++
                    nested
                }
                else -> {
                    val start = pos
                    while (source.getOrNull(pos) in '0'..'9') pos++
                    if (source.getOrNull(pos) == '.') {
                        pos++
                        while (source.getOrNull(pos) in '0'..'9') pos++
                    }
                    require(pos > start)
                    val number = BigDecimal(source.substring(start, pos))
                    Form(zero, number.unscaledValue(), BigInteger.TEN.pow(number.scale()), false)
                }
            }
            return if (sign == '-') -value else value
        }
    }
}
