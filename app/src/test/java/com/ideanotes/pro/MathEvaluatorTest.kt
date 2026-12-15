package com.ideanotes.pro

import com.ideanotes.pro.math.MathExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun arithmetic_basicOperationsAndDecimals() {
        val add = MathExpressionEvaluator.evaluate("12 + 30").getOrThrow()
        assertEquals("42", add.formattedResult)
        assertEquals(42.0, add.numericValue, 1e-9)

        val sub = MathExpressionEvaluator.evaluate("15 - 23").getOrThrow()
        assertEquals("-8", sub.formattedResult)
        assertEquals(-8.0, sub.numericValue, 1e-9)

        val mul = MathExpressionEvaluator.evaluate("7.5 * 4").getOrThrow()
        assertEquals("30", mul.formattedResult)

        val div = MathExpressionEvaluator.evaluate("1 / 2").getOrThrow()
        assertEquals("0.5", div.formattedResult)

        val floatingNoise = MathExpressionEvaluator.evaluate("0.1 + 0.2").getOrThrow()
        assertEquals("0.3", floatingNoise.formattedResult)
    }

    @Test
    fun operatorPrecedence_andUnaryOperators() {
        assertEquals("14", MathExpressionEvaluator.evaluate("2 + 3 * 4").getOrThrow().formattedResult)
        assertEquals("17", MathExpressionEvaluator.evaluate("20 - 12 / 4").getOrThrow().formattedResult)
        assertEquals("-4", MathExpressionEvaluator.evaluate("-2^2").getOrThrow().formattedResult)
        assertEquals("4", MathExpressionEvaluator.evaluate("(-2)^2").getOrThrow().formattedResult)
        assertEquals("5", MathExpressionEvaluator.evaluate("+5").getOrThrow().formattedResult)
        assertEquals("7", MathExpressionEvaluator.evaluate("10 + -3").getOrThrow().formattedResult)
    }

    @Test
    fun parentheses_nestedAndImplicitMultiplication() {
        assertEquals("20", MathExpressionEvaluator.evaluate("(2 + 3) * 4").getOrThrow().formattedResult)
        assertEquals("10", MathExpressionEvaluator.evaluate("((2 + 3) * (4 + 6)) / 5").getOrThrow().formattedResult)
        assertEquals("14", MathExpressionEvaluator.evaluate("2(3+4)").getOrThrow().formattedResult)
        assertEquals("45", MathExpressionEvaluator.evaluate("(2+3)(4+5)").getOrThrow().formattedResult)
        assertEquals("20", MathExpressionEvaluator.evaluate("(2+3)4").getOrThrow().formattedResult)
    }

    @Test
    fun powers_rightAssociativeAndNegativeExponents() {
        // Right-associative: 2^(3^2) = 2^9 = 512 (NOT (2^3)^2 = 64)
        val tower = MathExpressionEvaluator.evaluate("2^3^2").getOrThrow()
        assertEquals("512", tower.formattedResult)
        assertEquals(512.0, tower.numericValue, 1e-9)

        assertEquals("0.125", MathExpressionEvaluator.evaluate("2^-3").getOrThrow().formattedResult)
        assertEquals("2", MathExpressionEvaluator.evaluate("4^0.5").getOrThrow().formattedResult)
    }

    @Test
    fun percentagePostfix_andBinaryModulo() {
        assertEquals("0.5", MathExpressionEvaluator.evaluate("50%").getOrThrow().formattedResult)
        assertEquals("30", MathExpressionEvaluator.evaluate("200 * 15%").getOrThrow().formattedResult)
        assertEquals("0.75", MathExpressionEvaluator.evaluate("50% + 25%").getOrThrow().formattedResult)
        assertEquals("2", MathExpressionEvaluator.evaluate("17 % 5").getOrThrow().formattedResult)
        assertEquals("1", MathExpressionEvaluator.evaluate("10 % (2 + 1)").getOrThrow().formattedResult)
    }

    @Test
    fun sqrt_functionAndRadicalSymbol() {
        assertEquals("12", MathExpressionEvaluator.evaluate("sqrt(144)").getOrThrow().formattedResult)
        assertEquals("12", MathExpressionEvaluator.evaluate("√144").getOrThrow().formattedResult)
        assertEquals("5", MathExpressionEvaluator.evaluate("√(9+16)").getOrThrow().formattedResult)
        assertEquals("6", MathExpressionEvaluator.evaluate("2√9").getOrThrow().formattedResult)
        assertEquals("1.414214", MathExpressionEvaluator.evaluate("√2").getOrThrow().formattedResult)
    }

    @Test
    fun ocrNormalization_cleansHandwrittenSymbolsAndTrailingEquals() {
        assertEquals("25 * 4 + sqrt(144)", MathExpressionEvaluator.normalizeOcrMath("25 x 4 + √144 ="))

        val combined = MathExpressionEvaluator.evaluate("25 x 4 + √144 =").getOrThrow()
        assertEquals("112", combined.formattedResult)
        assertEquals(112.0, combined.numericValue, 1e-9)

        val unicodeOps = MathExpressionEvaluator.evaluate("2 × 3 · 4 ÷ 2 − 1 = ?").getOrThrow()
        assertEquals("11", unicodeOps.formattedResult)

        val enDash = MathExpressionEvaluator.evaluate("10 – 4 =").getOrThrow()
        assertEquals("6", enDash.formattedResult)

        val uppercaseX = MathExpressionEvaluator.evaluate("2 X (3 + 5)").getOrThrow()
        assertEquals("16", uppercaseX.formattedResult)

        val implicitPi = MathExpressionEvaluator.evaluate("3π").getOrThrow()
        assertEquals("3*pi", implicitPi.normalizedExpression)
        assertEquals("9.424778", implicitPi.formattedResult)
    }

    @Test
    fun scientificFunctions_andConstants() {
        assertEquals("3.141593", MathExpressionEvaluator.evaluate("pi").getOrThrow().formattedResult)
        assertEquals("2.718282", MathExpressionEvaluator.evaluate("e").getOrThrow().formattedResult)
        assertEquals("0", MathExpressionEvaluator.evaluate("sin(0)").getOrThrow().formattedResult)
        assertEquals("0", MathExpressionEvaluator.evaluate("sin(pi)").getOrThrow().formattedResult)
        assertEquals("1", MathExpressionEvaluator.evaluate("sin(pi / 2)").getOrThrow().formattedResult)
        assertEquals("1", MathExpressionEvaluator.evaluate("cos(0)").getOrThrow().formattedResult)
        assertEquals("-1", MathExpressionEvaluator.evaluate("cos(pi)").getOrThrow().formattedResult)
        assertEquals("0", MathExpressionEvaluator.evaluate("tan(0)").getOrThrow().formattedResult)
        assertEquals("42.5", MathExpressionEvaluator.evaluate("abs(-42.5)").getOrThrow().formattedResult)
        assertEquals("3", MathExpressionEvaluator.evaluate("log(1000)").getOrThrow().formattedResult)
        assertEquals("1", MathExpressionEvaluator.evaluate("ln(e)").getOrThrow().formattedResult)
    }

    @Test
    fun errors_divisionByZeroDomainAndOverflowReturnFailure() {
        assertTrue(MathExpressionEvaluator.evaluate("10 / 0").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("5 / (3 - 3)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("10 % 0").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("sqrt(-4)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("log(0)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("ln(-2)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("10^1000").isFailure)
    }

    @Test
    fun errors_plainNonMathTextAndMalformedSyntaxReturnFailure() {
        assertTrue(MathExpressionEvaluator.evaluate("").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("   ").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("=?").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("Hello world").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("Meeting notes for Friday").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("Buy 2 apples").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("(2 + 3").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("2 + 3)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("2 + * 3").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("sqrt 16").isFailure)
    }
}
