package com.ideanotes.pro

import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.MathExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorSafetyTest {
    private fun solve(input: String) = MathExpressionEvaluator.evaluate(input).getOrThrow()

    private fun reject(vararg expressions: String) {
        for (input in expressions) {
            assertTrue("Expected failure for $input", MathExpressionEvaluator.evaluate(input).isFailure)
            assertNull(input, CalculationPreview.render(input))
        }
    }

    @Test fun reusableValuesRetainEveryBitWhenReentered() {
        for (input in listOf("0.00000149", "1000001234567890", "-1/7", "5e-324", "42", "1/3", "1/20!",
            "pi", "sqrt(2)", "0.1+0.2", "5²+10^-13")) {
            val original = solve(input)
            val reused = solve(original.reusableResult)
            assertEquals(input, original.numericValue.toBits(), reused.numericValue.toBits())
        }
    }

    @Test fun reusableAnswersCanBeUsedInFurtherCalculations() {
        val third = solve("1/3").reusableResult
        val large = solve("1000001234567890").reusableResult
        assertEquals(1.0, solve("($third)*3").numericValue, 0.0)
        assertEquals(1234567890.0, solve("($large)-10^15").numericValue, 0.0)
    }

    @Test fun extremeDisplaysAndPreviewsRetainEveryBit() {
        for (input in listOf("0.00000149", "-0.00099999999", "5e-324", "1/20!",
            "1000000000000000", "1000001234567890", "-1000001234567890")) {
            val result = solve(input)
            val preview = requireNotNull(CalculationPreview.render(input))
            assertEquals(input, "${result.normalizedExpression} = ${result.formattedResult}", preview)
            assertEquals(input, result.numericValue.toBits(), solve(preview.substringAfterLast(" = ")).numericValue.toBits())
        }
    }

    @Test fun ordinaryPreviewsKeepConciseDisplay() {
        for ((input, expected) in mapOf("pi" to "3.141593", "sqrt(2)" to "1.414214",
            "0.1+0.2" to "0.3", "5²+10^-13" to "25", "1/3" to "0.333333",
            "0.00100049" to "0.001")) {
            val result = solve(input)
            assertEquals(input, expected, result.formattedResult)
            assertEquals(input, "${result.normalizedExpression} = $expected", CalculationPreview.render(input))
        }
    }

    @Test fun previewKeepsSmallMeasurementsAndSignedPowers() {
        assertEquals("0.00000149 = 0.00000149", CalculationPreview.render("0.00000149 = ?"))
        assertEquals("2^-3 = 0.125", CalculationPreview.render("2⁻³"))
    }

    @Test fun rejectsUnderflowBeforeOuterOperationsCanHideIt() {
        reject("1e-400", "-1.2E-400", "1e-300*1e-300", "1e-300/1e100",
            "10^-400", "1e-323%", "(10^-400)!", "1+(1e-300*1e-300)", "cos(1e-400)")
    }

    @Test fun genuineZerosAndRepresentableSubnormalsRemainValid() {
        for (input in listOf("0e-400", "0.00E-900", "0*1e-300", "0/1e100", "0^400", "0%", "1-1")) {
            assertEquals(input, 0.0, solve(input).numericValue, 0.0)
        }
        assertEquals(Double.MIN_VALUE, solve("5e-324").numericValue, 0.0)
        assertEquals(Double.MIN_VALUE, solve("1e-323/2").numericValue, 0.0)
        assertEquals(Double.MIN_VALUE, solve("2^-1074").numericValue, 0.0)
    }

    @Test fun malformedSuperscriptsCannotChangeTheExpression() {
        reject("2²3", "2².5", "2²⁺³", "2⁻⁻³", "2⁺⁻³", "2⁻", "2⁺", "2²⁻")
    }

    @Test fun signedAndMultiDigitSuperscriptsRemainValid() {
        assertEquals(0.125, solve("2⁻³").numericValue, 0.0)
        assertEquals(8.0, solve("2⁺³").numericValue, 0.0)
        assertEquals(1024.0, solve("2¹⁰").numericValue, 0.0)
        assertEquals(7.0, solve("2²+3").numericValue, 0.0)
    }
}
