package com.ideanotes.pro.math

import java.math.BigDecimal
import java.math.BigInteger

/** A shared route for typed and corrected ink. An ending '=' still prompts arithmetic. */
object CalculationPreview {
    fun render(input: String): String? {
        if (input.length > 2048) return null
        val source = input.trim().replace('＝', '=')
        if (source.startsWith('∫') || source.startsWith("integrate(", ignoreCase = true)) {
            return PolynomialIntegral.render(source)?.let { "$source = $it" }
        }
        when (source.substringBefore('(').trim().lowercase()) {
            "det", "inv", "transpose", "mul" -> return MatrixMath.render(source)?.let { "$source = $it" }
        }
        if (source.count { it == '=' } == 2) {
            return LinearEquationSolver.solveSystem(source)?.let { "$source  →  $it" }
        }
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

    fun steps(input: String): List<String> {
        if (input.length > 2048) return emptyList()
        val work = mutableListOf<String>()
        val result = when (input.count { it == '=' || it == '＝' }) {
            1 -> solve(input.trim(), work)
            2 -> solveSystem(input, work)
            else -> null
        } ?: return emptyList()
        return work + result
    }

    fun solve(raw: String): String? = solve(raw, null)

    private fun solve(raw: String, work: MutableList<String>?): String? {
        if (raw.length > 512) return null
        val expression = raw.replace('X', 'x').replace('＝', '=')
            .replace('×', '*').replace('·', '*').replace('÷', '/')
            .replace('−', '-').replace('–', '-').replace('—', '-')
        if ('x' !in expression || expression.count { it == '=' } != 1) return null
        return try {
            val left = Parser(expression.substringBefore('=')).parse()
            val right = Parser(expression.substringAfter('=')).parse()
            val diff = left + -right
            work?.add("Collect x terms and clear denominators  ${diff.a}x = ${-diff.b}")
            when {
                diff.a == zero && diff.b == zero -> "All real x"
                diff.a == zero -> "No solution"
                else -> {
                    work?.add("Divide both sides by ${diff.a}  →  x = (${-diff.b}) / (${diff.a})")
                    "x = " + ratio(-diff.b, diff.a)
                }
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun solveSystem(raw: String): String? = solveSystem(raw, null)

    private fun solveSystem(raw: String, work: MutableList<String>?): String? {
        if (raw.length > 2048) return null
        val rows = raw.trim().replace("\r\n", "\n").replace('\r', '\n')
            .replace('X', 'x').replace('Y', 'y').replace('＝', '=')
            .replace('×', '*').replace('·', '*').replace('÷', '/')
            .replace('−', '-').replace('–', '-').replace('—', '-')
            .replace('；', ';').split(';', '\n').map { it.trim() }
        if (rows.size != 2 || rows.any { it.length > 512 || it.count { c -> c == '=' } != 1 }) return null
        if (rows.none { 'x' in it || 'y' in it }) return null
        return try {
            val (p, q) = rows.map {
                Parser(it.substringBefore('='), true).parse() +
                    -Parser(it.substringAfter('='), true).parse()
            }
            // Clear each nonzero denominator to obtain a*x + yCoeff*y = -b.
            val det = p.a * q.yCoeff - q.a * p.yCoeff
            val dx = p.yCoeff * q.b - q.yCoeff * p.b
            val dy = q.a * p.b - p.a * q.b
            if (work != null) {
                work.add("Collect terms and clear denominators\n${p.row()}\n${q.row()}")
                work.add("D = (${p.a})(${q.yCoeff}) − (${q.a})(${p.yCoeff}) = $det")
                work.add("Dx = (${-p.b})(${q.yCoeff}) − (${-q.b})(${p.yCoeff}) = $dx")
                work.add("Dy = (${p.a})(${-q.b}) − (${q.a})(${-p.b}) = $dy")
                work.add(when {
                    det != zero -> "Divide by D  →  x = ($dx)/($det), y = ($dy)/($det)"
                    p.contradiction() || q.contradiction() -> "A row equates zero with a nonzero value."
                    dx != zero || dy != zero -> "D is zero but a replacement determinant is nonzero."
                    else -> "Both equations are consistent and impose at most one independent constraint."
                })
            }
            when {
                det != zero -> "x = " + ratio(dx, det) + ", y = " + ratio(dy, det)
                dx != zero || dy != zero || p.contradiction() || q.contradiction() ->
                    "No solution"
                else -> "Infinitely many solutions"
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun ratio(n: BigInteger, d: BigInteger): String {
        val gcd = n.gcd(d)
        val numerator = (if (d.signum() < 0) -n else n) / gcd
        val denominator = d.abs() / gcd
        return if (denominator == one) "$numerator" else "$numerator/$denominator"
    }

    // Track variable occurrences even after cancellation to reject x*(y-y).
    private data class Form(
        val a: BigInteger, val b: BigInteger, val d: BigInteger,
        val hasVariable: Boolean, val yCoeff: BigInteger = BigInteger.ZERO
    ) {
        fun row() = "${a}x " + (if (yCoeff.signum() < 0) "− " else "+ ") + "${yCoeff.abs()}y = ${-b}"

        fun contradiction() = a == zero && yCoeff == zero && b != zero

        operator fun unaryMinus() = copy(a = -a, b = -b, yCoeff = -yCoeff)

        operator fun plus(rhs: Form) = Form(
            a * rhs.d + rhs.a * d, b * rhs.d + rhs.b * d, d * rhs.d,
            hasVariable || rhs.hasVariable, yCoeff * rhs.d + rhs.yCoeff * d
        )

        operator fun times(rhs: Form): Form {
            require(!hasVariable || !rhs.hasVariable)
            return Form(
                a * rhs.b + b * rhs.a, b * rhs.b, d * rhs.d,
                hasVariable || rhs.hasVariable, yCoeff * rhs.b + b * rhs.yCoeff
            )
        }

        operator fun div(rhs: Form): Form {
            require(!rhs.hasVariable && rhs.b != zero)
            return Form(a * rhs.d, b * rhs.d, d * rhs.b, hasVariable, yCoeff * rhs.d)
        }
    }

    private class Parser(val source: String, private val allowY: Boolean = false) {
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
                    'x', 'y', '(' -> Unit // implicit multiplication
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
                'y' -> {
                    require(allowY)
                    pos++
                    Form(zero, zero, one, true, one)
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
