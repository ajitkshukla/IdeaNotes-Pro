package com.ideanotes.pro

import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.LinearEquationSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinearSystemTest {
    private fun solve(input: String) = LinearEquationSolver.solveSystem(input)

    @Test fun solvesBothSeparatorsAndDisplaysTheAnswer() {
        for (separator in listOf(";", "\n", "\r\n", "；")) {
            val input = "x+y=3" + separator + "x-y=1"
            val answer = "x = 2, y = 1"
            assertEquals(answer, solve(input))
            assertTrue(CalculationPreview.render(input)?.contains(answer) == true)
        }
    }

    @Test fun exactDecimalsAndReducedFractions() {
        assertEquals("x = 2, y = 1", solve("0.1x+0.2y=0.4;x-y=1"))
        assertEquals("x = 1/2, y = -1/3", solve("6(x+y)=1;6(x-y)=5"))
        assertEquals("x = 0, y = 3", solve("y=3;2x=y-3"))
    }

    @Test fun distinguishesDependentAndInconsistentRows() {
        assertEquals("Infinitely many solutions", solve("x+y=3;2x+2y=6"))
        assertEquals("No solution", solve("x+y=3;2x+2y=7"))
        assertEquals("Infinitely many solutions", solve("x-x=0;y-y=0"))
        assertEquals("Infinitely many solutions", solve("x-x=0;x+y=1"))
        assertEquals("No solution", solve("x-x=1;y-y=0"))
        assertEquals("No solution", solve("x+y=1;y-y=1"))
    }

    @Test fun rejectsInvalidAndNonlinearInput() {
        for (input in listOf(
            "x+y=3", "x+y=3;", "x+y=3;x-y=1;x=2", "x+y=;x-y=1",
            "x*y=2;x+y=3", "x/(y-y+1)=2;x+y=3", "x/0=1;y=2",
            "x+z=2;y=1", "x==2;y=1", "1".repeat(513) + "x=1;y=1"
        )) assertNull(input, solve(input))
    }

    @Test fun preservesSingleEquationAndArithmetic() {
        assertEquals("x = 1/3", LinearEquationSolver.solve("3x=1"))
        assertTrue(CalculationPreview.render("2(x+3)=10")?.contains("x = 2") == true)
        assertTrue(CalculationPreview.render("2+3")?.endsWith("= 5") == true)
    }
}
