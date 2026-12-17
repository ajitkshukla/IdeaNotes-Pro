package com.ideanotes.pro

import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.FunctionGraph
import com.ideanotes.pro.math.LinearEquationSolver
import com.ideanotes.pro.math.MatrixMath
import com.ideanotes.pro.math.PolynomialIntegral
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedMathTest {
    @Test fun singleEquationStepsCollectAndReduceExactly() {
        val steps = LinearEquationSolver.steps("3(x + 1) = 4")
        assertTrue(steps.size >= 3)
        assertTrue(steps.first().contains("3x = 1"))
        assertEquals("x = 1/3", steps.last())
        assertEquals("All real x", LinearEquationSolver.steps("x=x").last())
        assertEquals("No solution", LinearEquationSolver.steps("x=x+1").last())
    }

    @Test fun systemStepsShowCorrectDeterminantsAndSolutions() {
        val steps = LinearEquationSolver.steps("x+y=3\nx-y=1")
        for ((label, value) in mapOf("D" to -2, "Dx" to -4, "Dy" to -2)) {
            assertTrue(label, steps.any { it.startsWith("$label =") && it.endsWith("= $value") })
        }
        assertEquals("x = 2, y = 1", steps.last())
        assertEquals("No solution", LinearEquationSolver.steps("x+y=2;2x+2y=5").last())
        assertEquals("Infinitely many solutions", LinearEquationSolver.steps("x+y=2;2x+2y=4").last())
    }

    @Test fun invalidEquationsHaveNoWorkedSolution() {
        for (input in listOf("2+2", "x=", "x*x=1", "x/0=2", "x+y=3;x*y=2", "x=1;y=2;x=3")) {
            assertTrue(input, LinearEquationSolver.steps(input).isEmpty())
        }
    }

    @Test fun determinantAndStepsReachTheSameAnswer() {
        val input = "det([1,2;3,4])"
        assertEquals("-2", MatrixMath.render(input))
        val steps = MatrixMath.steps(input)
        assertTrue(steps.size >= 2 && steps.last().endsWith("-2"))
        assertTrue(CalculationPreview.render(input)?.contains("-2") == true)
        assertEquals("1", MatrixMath.render("det([1,2,3;0,1,4;5,6,0])"))
    }

    @Test fun inverseAndProductRemainExact() {
        val inverse = MatrixMath.render("inv([1,2;3,4])")
        assertEquals("[-2, 1; 3/2, -1/2]", inverse)
        assertEquals("[1, 0; 0, 1]", MatrixMath.render("mul([1,2;3,4],$inverse)"))
        assertEquals("[1/2]", MatrixMath.render("inv([2])"))
        assertEquals("[11]", MatrixMath.render("mul([1,2],[3;4])"))
        assertEquals("[1/2]", MatrixMath.render("mul([0.1,0.2],[1;2])"))
    }

    @Test fun transposeExchangesRowsAndColumns() {
        assertEquals("[1, 4; 2, 5; 3, 6]", MatrixMath.render("transpose([1,2,3;4,5,6])"))
    }

    @Test fun invalidMatricesReturnNoAnswer() {
        for (bad in listOf(
            "inv([1,2;2,4])", "det([1,2,3;4,5,6])", "transpose([1;2,3])",
            "det([1/0])", "mul([1,2],[1,2])", "det([])", "det([x])",
            "transpose([1,2,3,4,5])", "inv([1,2;3,4])junk"
        )) assertNull(bad, MatrixMath.render(bad))
    }

    @Test fun equivalentIntegralNotationsAndPreview() {
        val answer = "x^3 + x^2 - x + C"
        for (input in listOf("integrate(3x^2 + 2x - 1)", "∫ (3x² + 2x - 1) dx")) {
            assertEquals(answer, PolynomialIntegral.render(input))
            assertTrue(CalculationPreview.render(input)?.contains(answer) == true)
            val steps = PolynomialIntegral.steps(input)
            assertTrue(steps.size >= 3 && steps.any { "x^3" in it } && steps.any { "+ C" in it })
        }
    }

    @Test fun integrateCombinesLikeTermsAndReducesCoefficients() {
        assertEquals("x^2/2 + C", PolynomialIntegral.render("integrate(0.5x + x/2)"))
        assertEquals("-x^3/6 + C", PolynomialIntegral.render("integrate(-1/2*x^2)"))
        assertEquals("0 + C", PolynomialIntegral.render("integrate(x-x)"))
    }

    @Test fun unsupportedIntegrandsDoNotFabricateSteps() {
        for (bad in listOf("integrate(sin(x))", "integrate(x^-1)", "integrate(x/0)",
            "integrate(x^33)", "integrate()", "∫ x dy", "integrate(2x+)")) {
            assertNull(bad, PolynomialIntegral.render(bad))
            assertTrue(bad, PolynomialIntegral.steps(bad).isEmpty())
        }
    }

    @Test fun parabolaSamplesUseSignedVariableOverEntireDomain() {
        val line = FunctionGraph.sample("plot(x^2)").single()
        assertEquals(-10f, line.first().first, 0f)
        assertEquals(10f, line.last().first, 0f)
        assertTrue(line.any { it.first == 0f && it.second == 0f })
        assertTrue(line.zipWithNext().all { (a, b) -> a.first < b.first })
        for ((x, y) in line) assertEquals(x * x, y, 0.0001f)
    }

    @Test fun highFrequencySineDoesNotAliasToTheXAxis() {
        val samples = FunctionGraph.sample("plot(sin(40*pi*x))").flatten()
        assertTrue(samples.any { it.second >= 0.9f })
        assertTrue(samples.any { it.second <= -0.9f })
    }

    @Test fun reciprocalNeverConnectsAcrossPoles() {
        for (pole in listOf(0f, 0.023f)) {
            val lines = FunctionGraph.sample(if (pole == 0f) "plot(1/x)" else "plot(1/(x-0.023))")
            assertTrue(lines.any { line -> line.all { it.first < pole } })
            assertTrue(lines.any { line -> line.all { it.first > pole } })
            for (line in lines) {
                assertTrue(line.size >= 2)
                assertTrue(line.all { it.first < pole } || line.all { it.first > pole })
                assertTrue(line.all { it.second.isFinite() })
            }
        }
    }

    @Test fun invalidPlotsAndMissingDomainsYieldNoSegments() {
        for (bad in listOf("x^2", "plot()", "plot(1/0)", "plot(bad(x))",
            "plot(x=1)", "plot(x+)", "plot(" + "x+".repeat(260) + "1)")) {
            assertTrue(bad, FunctionGraph.sample(bad).isEmpty())
        }
    }
}
