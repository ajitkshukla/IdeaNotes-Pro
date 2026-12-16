package com.ideanotes.pro

import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.LinearEquationSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinearEquationSolverTest {
    @Test fun solvesBothSidesAndRecognizedOperators() {
        assertEquals("x = 5", LinearEquationSolver.solve(" 2(X − 1) ＝ x + 3 "))
        assertEquals("x = -2", LinearEquationSolver.solve("3 × (x + 4) ÷ 2 = 3"))
        assertEquals("x = 4", LinearEquationSolver.solve("5 = −(x - 9)"))
        assertEquals("x = 0", LinearEquationSolver.solve("2x = x"))
    }

    @Test fun fractionsAndDecimalCancellationAreExact() {
        assertEquals("x = -2/3", LinearEquationSolver.solve("-6x = 4"))
        assertEquals("x = 3/2", LinearEquationSolver.solve("x/3 = .5"))
        assertEquals("x = 1/10", LinearEquationSolver.solve("0.2 - x = .1"))
        assertEquals("All real x", LinearEquationSolver.solve(".1x + .2x = .3x"))
        assertEquals("No solution", LinearEquationSolver.solve("x = x + .0000000000000000001"))
    }

    @Test fun malformedAndNonlinearInputIsRejected() {
        for (s in listOf(
            "x*x=1", "x²=1", "x^2=4", "x(x+1)=3", "x*(x-x)=0", "1/x=3", "x/(x-x+1)=2",
            "x/0=3", "x/(3-3)=4", "x=", "=x", "x==1", "x=2=3", "x=.", "x=1.2.3",
            "x=3 4", "x=2y", "(x=1", "x=1)", "x=()", "x=2!", "2=2", "x=3?",
            "(".repeat(25) + "x" + ")".repeat(25) + "=1", "1".repeat(513) + "x=3"
        )) assertNull(s, LinearEquationSolver.solve(s))
    }

    @Test fun previewKeepsArithmeticAndRefusesNonlinearFallback() {
        assertEquals("2x=3  →  x = 3/2", CalculationPreview.render("2x=3"))
        assertEquals("6", CalculationPreview.render("2x3=")?.substringAfterLast(" = "))
        assertEquals("30", CalculationPreview.render("15% of 200")?.substringAfterLast(" = "))
        assertNull(CalculationPreview.render("x*x=3"))
        assertNull(CalculationPreview.render("x=3=4"))
    }
}
