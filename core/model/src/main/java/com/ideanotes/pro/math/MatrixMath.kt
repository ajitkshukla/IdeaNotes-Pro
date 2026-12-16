package com.ideanotes.pro.math

import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale

private typealias Grid = List<List<MatrixMath.Fraction>>

/** Exact small matrices. Columns are comma separated, rows are semicolon separated. */
object MatrixMath {
    private val scalar = Regex("""[+-]?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)""")
    private val pairSeparator = Regex("""\]\s*,\s*\[""")

    internal class Fraction(n: BigInteger, d: BigInteger = BigInteger.ONE) {
        private val numerator: BigInteger
        private val denominator: BigInteger

        init {
            require(d.signum() != 0)
            val factor = n.gcd(d)
            numerator = (if (d.signum() < 0) -n else n) / factor
            denominator = d.abs() / factor
        }

        fun isZero() = numerator.signum() == 0
        operator fun unaryMinus() = Fraction(-numerator, denominator)
        operator fun plus(other: Fraction) = Fraction(
            numerator * other.denominator + other.numerator * denominator,
            denominator * other.denominator
        )
        operator fun times(other: Fraction) = Fraction(numerator * other.numerator, denominator * other.denominator)
        operator fun div(other: Fraction) = Fraction(numerator * other.denominator, denominator * other.numerator)
        override fun toString() = if (denominator == BigInteger.ONE) numerator.toString() else "$numerator/$denominator"
    }

    private val zero = Fraction(BigInteger.ZERO)
    private val one = Fraction(BigInteger.ONE)

    private fun decimal(raw: String): Fraction {
        val text = raw.trim()
        require(text.length <= 48 && scalar.matches(text))
        val value = BigDecimal(text)
        return Fraction(value.unscaledValue(), BigInteger.TEN.pow(value.scale()))
    }

    private fun parseGrid(raw: String): Grid {
        val rows = raw.split(';')
        require(rows.size in 1..4)
        val matrix = rows.map { row ->
            val cells = row.split(',')
            require(cells.size in 1..4)
            cells.map { cell ->
                if ('/' in cell) decimal(cell.substringBefore('/')) / decimal(cell.substringAfter('/'))
                else decimal(cell)
            }
        }
        require(matrix.all { it.size == matrix.first().size })
        return matrix
    }

    private fun parse(input: String): Pair<String, List<Grid>> {
        require(input.length <= 2048)
        val text = input.trim().replace('−', '-')
        val op = text.substringBefore('(').trim().lowercase(Locale.ROOT)
        require(op in listOf("det", "inv", "transpose", "mul") && text.endsWith(')'))
        val args = text.substringAfter('(').dropLast(1).trim()
        require(args.startsWith('[') && args.endsWith(']'))
        val bodies = args.drop(1).dropLast(1).split(pairSeparator)
        require(bodies.size == if (op == "mul") 2 else 1)
        return op to bodies.map { parseGrid(it) }
    }

    private fun minor(a: Grid, row: Int, col: Int): Grid =
        a.filterIndexed { i, _ -> i != row }.map { line -> line.filterIndexed { j, _ -> j != col } }

    private fun cofactor(a: Grid, row: Int, col: Int): Fraction {
        val value = determinant(minor(a, row, col))
        return if ((row + col) % 2 == 0) value else -value
    }

    private fun determinant(a: Grid): Fraction {
        // The empty minor has determinant one, including for a 1x1 inverse.
        if (a.isEmpty()) return one
        require(a.size == a.first().size)
        if (a.size == 1) return a[0][0]
        return a.indices.fold(zero) { sum, j -> sum + a[0][j] * cofactor(a, 0, j) }
    }

    private fun format(a: Grid) = a.joinToString("; ", "[", "]") { it.joinToString(", ") }

    fun render(input: String): String? = try {
        val (op, matrices) = parse(input)
        val a = matrices.first()
        when (op) {
            "det" -> determinant(a).toString()
            "inv" -> {
                val det = determinant(a)
                require(!det.isZero())
                format(a.indices.map { i -> a.indices.map { j -> cofactor(a, j, i) / det } })
            }
            "transpose" -> format(a.first().indices.map { j -> a.map { row -> row[j] } })
            "mul" -> {
                val b = matrices[1]
                require(a.first().size == b.size)
                format(a.map { row ->
                    b.first().indices.map { col ->
                        row.indices.fold(zero) { sum, k -> sum + row[k] * b[k][col] }
                    }
                })
            }
            else -> null
        }
    } catch (_: IllegalArgumentException) {
        null
    }

    fun steps(input: String): List<String> = try {
        val (op, matrices) = parse(input)
        val grid = matrices.first()
        require(op == "det" && grid.size == 2 && grid.first().size == 2)
        val (a, b) = grid[0]
        val (c, d) = grid[1]
        listOf(
            "Multiply the main diagonal  ($a) × ($d) = ${a * d}",
            "Multiply the other diagonal  ($b) × ($c) = ${b * c}",
            "Subtract the products  (${a * d}) − (${b * c}) = ${determinant(grid)}"
        )
    } catch (_: IllegalArgumentException) {
        emptyList()
    }
}
