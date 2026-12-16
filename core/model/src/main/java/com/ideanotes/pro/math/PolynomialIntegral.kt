package com.ideanotes.pro.math

import java.math.BigDecimal
import java.math.BigInteger

/** Exact indefinite integration of expanded polynomials in x. */
object PolynomialIntegral {
    private const val NUMBER = """(?:[0-9]+(?:\.[0-9]+)?|\.[0-9]+)"""
    private val scalar = Regex("""($NUMBER)(?:\s*/\s*($NUMBER))?""")
    private val monomial = Regex(
        """(?:($NUMBER)(?:\s*/\s*($NUMBER))?\s*\*?\s*)?x(?:\s*\^\s*([0-9]{1,2}))?(?:\s*/\s*($NUMBER))?"""
    )
    private val differential = Regex("""d\s*x$""")

    fun render(input: String): String? {
        val terms = parse(input) ?: return null
        val answer = StringBuilder()
        for ((degree, coefficient) in terms) {
            if (coefficient.n.signum() < 0) {
                answer.append(if (answer.isEmpty()) "-" else " - ")
            } else if (answer.isNotEmpty()) {
                answer.append(" + ")
            }
            answer.append(coefficient.integrate(degree).magnitude(degree + 1))
        }
        return answer.toString().ifEmpty { "0" } + " + C"
    }

    fun steps(input: String): List<String> {
        val terms = parse(input) ?: return emptyList()
        if (terms.isEmpty()) return listOf("∫ 0 dx = 0 + C")
        return terms.map { (degree, coefficient) ->
            val sign = if (coefficient.n.signum() < 0) "-" else ""
            val term = sign + coefficient.magnitude(degree)
            val result = sign + coefficient.integrate(degree).magnitude(degree + 1)
            "∫ $term dx → raise the power to ${degree + 1} and divide by ${degree + 1} → $result"
        } + "Add one constant of integration (+ C)."
    }

    private fun parse(input: String): Map<Int, Fraction>? {
        if (input.length > 512) return null
        val source = input.trim().lowercase().replace('−', '-').replace('×', '*')
            .replace('·', '*').replace('÷', '/').replace("²", "^2").replace("³", "^3")
        val body = when {
            source.startsWith("integrate(") && source.endsWith(')') ->
                source.substring("integrate(".length, source.lastIndex).trim()
            source.startsWith('∫') && differential.containsMatchIn(source) -> {
                val expr = source.drop(1).replace(differential, "").trim()
                if (expr.startsWith('(') && expr.endsWith(')')) expr.drop(1).dropLast(1).trim() else expr
            }
            else -> return null
        }
        if (body.isEmpty()) return null
        val terms = sortedMapOf<Int, Fraction>(reverseOrder())
        var pos = 0
        while (pos < body.length) {
            val negative = body[pos] == '-'
            if (negative || body[pos] == '+') pos++
            val start = pos
            while (pos < body.length && body[pos] != '+' && body[pos] != '-') pos++
            val text = body.substring(start, pos).trim()
            val variable = monomial.matchEntire(text)
            val groups = (variable ?: scalar.matchEntire(text) ?: return null).groups
            val degree = if (variable == null) 0 else groups[3]?.value?.toInt() ?: 1
            if (degree > 32) return null
            val num = BigDecimal(groups[1]?.value ?: "1")
            val divisor = BigDecimal(groups[2]?.value ?: "1") *
                BigDecimal(if (variable == null) "1" else groups[4]?.value ?: "1")
            if (divisor.signum() == 0) return null
            val numerator = num.unscaledValue() * BigInteger.TEN.pow(divisor.scale())
            val denominator = divisor.unscaledValue() * BigInteger.TEN.pow(num.scale())
            val coefficient = Fraction(if (negative) -numerator else numerator, denominator)
            terms[degree] = terms[degree]?.plus(coefficient) ?: coefficient
        }
        return terms.filterValues { it.n.signum() != 0 }
    }

    private data class Fraction(val n: BigInteger, val d: BigInteger) {
        operator fun plus(rhs: Fraction) = Fraction(n * rhs.d + rhs.n * d, d * rhs.d)

        fun integrate(degree: Int) = Fraction(n, d * BigInteger.valueOf(degree + 1L))

        fun magnitude(degree: Int): String {
            val gcd = n.gcd(d)
            val num = n.abs() / gcd
            val den = d / gcd
            val coefficient = if (degree > 0 && num == BigInteger.ONE) "" else num.toString()
            val power = when (degree) {
                0 -> ""
                1 -> "x"
                else -> "x^$degree"
            }
            return coefficient + power + if (den == BigInteger.ONE) "" else "/$den"
        }
    }
}
