package com.ideanotes.pro

import com.ideanotes.pro.math.MathExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMathTest {
    private fun solve(expression: String) = MathExpressionEvaluator.evaluate(expression).getOrThrow()

    @Test
    fun factorialBindsBeforePowersAndNegation() {
        assertEquals("1", solve("0!").formattedResult)
        assertEquals("120", solve("(2 + 3)！ = ?").formattedResult)
        assertEquals("64", solve("2^3!").formattedResult)
        assertEquals("-6", solve("-3!").formattedResult)
        assertEquals("10", solve("5! / (3! × 2!)").formattedResult)
        assertEquals("30", solve("3!(2+3)").formattedResult)
        assertEquals(7.257415615307999E306, solve("170!").numericValue, 1e292)
    }

    @Test
    fun cubeRootsWorkForNegativeValuesDecimalsAndAdjacentFactors() {
        assertEquals("-3", solve("∛−27").formattedResult)
        assertEquals("-4", solve("cbrt(-64)").formattedResult)
        assertEquals("8", solve("2∛(8 × 8)").formattedResult)
        assertEquals("0.5", solve("∛.125").formattedResult)
        assertEquals("7", solve("√9 + ∛64").formattedResult)
    }

    @Test
    fun percentOfIsExplicitMultiplicationAndModuloIsUnchanged() {
        assertEquals("30", solve("15％ of 200").formattedResult)
        assertEquals("12.5", solve("25% OF (20 + 30)").formattedResult)
        assertEquals("0.75", solve("50% + 25%").formattedResult)
        assertEquals("2", solve("17 % 5").formattedResult)
        assertEquals("1", solve("10 % (2+1)").formattedResult)
    }

    @Test
    fun invalidOperandsAndMalformedInputsReturnFailures() {
        for (input in listOf("(-1)!", "1.5!", "171!", "5!!", "!5", "5!=3", "∛", "cbrt()", "15% of",
            "25% offer", "1/" + "9".repeat(320), "(10^300 * 10^300)^0")) {
            assertTrue(input, MathExpressionEvaluator.evaluate(input).isFailure)
        }
    }

    @Test
    fun rejectsExcessiveRecursionAndLongOcrInputWithoutStackOverflow() {
        for (input in listOf("(".repeat(200) + "1" + ")".repeat(200),
            "-".repeat(200) + "1", "1^".repeat(200) + "1", "1+".repeat(2000) + "1")) {
            assertTrue(MathExpressionEvaluator.evaluate(input).exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals("200", solve(List(200) { "1" }.joinToString("+")).formattedResult)
    }

    @Test fun displayedLargeNumberRoundTrips() {
        val display = solve("10^15").formattedResult
        assertEquals(1e15, solve(display).numericValue, 1.0)
    }

    @Test fun tinyFactorialReciprocalSurvivesDisplay() {
        val result = solve("1/20!")
        assertEquals(4.110317623312165e-19, result.numericValue, 1e-32)
        assertEquals(result.numericValue, solve(result.formattedResult).numericValue, 1e-24)
    }

    @Test fun eulerConstantStillSupportsImplicitMultiplication() {
        assertEquals(Math.E, solve("e").numericValue, 1e-12)
        assertEquals(2 * Math.E, solve("2e").numericValue, 1e-12)
        assertEquals(2 * Math.E + 3, solve("2 e+3").numericValue, 1e-12)
    }

    @Test fun radicalsConsumeEntireScientificLiteral() {
        assertEquals(1000.0, solve("√1e+6").numericValue, 1e-10)
        assertEquals(0.01, solve("∛1e-6").numericValue, 1e-12)
        assertEquals(-20.0, solve("∛-8E+3").numericValue, 1e-10)
    }

    @Test fun exactTrigZerosDoNotSuppressSmallMeasurements() {
        for (input in listOf("sin(pi)", "cos(-pi/2)", "tan(2*pi)")) {
            assertEquals("0", solve(input).formattedResult)
        }
        assertEquals(1e-19, solve("sin(1e-19)").numericValue, 1e-32)
        assertTrue(solve("sin(pi+1e-15)").numericValue < 0.0)
    }

    @Test fun tangentRejectsOddQuarterTurns() {
        for (input in listOf("tan(pi/2)", "tan(-3*pi/2)", "tan(5*π/2)", "tan(pi/4 + pi/4)")) {
            assertTrue(input, MathExpressionEvaluator.evaluate(input).isFailure)
        }
    }

    @Test fun undefinedTangentCannotBeMaskedByOuterOperations() {
        for (input in listOf("1/tan(pi/2)", "0*tan(-pi/2)", "tan(3*pi/2)^0")) {
            assertTrue(input, MathExpressionEvaluator.evaluate(input).isFailure)
        }
    }

    @Test fun tangentRemainsFiniteOnBothSidesOfPole() {
        val left = solve("tan(pi/2-1e-15)").numericValue
        val right = solve("tan(pi/2+1e-15)").numericValue
        assertTrue(left.isFinite() && left > 1e14)
        assertTrue(right.isFinite() && right < -1e14)
    }

    @Test fun tangentPreservesExactZerosAndOrdinaryValues() {
        for (input in listOf("tan(0)", "tan(pi)", "tan(-2*pi)")) {
            assertEquals(input, "0", solve(input).formattedResult)
        }
        assertEquals(1.0, solve("tan(pi/4)").numericValue, 1e-12)
        assertEquals(1e-19, solve("tan(1e-19)").numericValue, 1e-32)
    }

    @Test fun tangentRejectsPolesBeyond1024QuarterTurns() {
        for (angle in listOf("1025*pi/2", "-1025*pi/2", "4294967297*pi/2")) {
            val input = "tan($angle)"
            assertTrue(input, MathExpressionEvaluator.evaluate(input).isFailure)
        }
    }

    @Test fun tangentRemainsFiniteNearPositiveAndNegative1025QuarterTurns() {
        for (angle in listOf("1025*pi/2", "-1025*pi/2")) {
            val left = solve("tan($angle-1e-9)").numericValue
            val right = solve("tan($angle+1e-9)").numericValue
            assertTrue(angle, left.isFinite() && left > 9e8)
            assertTrue(angle, right.isFinite() && right < -9e8)
        }
    }

    @Test fun largeLiteralAnglesPreserveNumericTrigResults() {
        assertEquals(
            kotlin.math.tan(5000000000000000.0),
            solve("tan(5000000000000000)").numericValue,
            1e-12
        )
        assertEquals(
            kotlin.math.sin(3000000000000000.0),
            solve("sin(3000000000000000)").numericValue,
            1e-12
        )
    }
}
