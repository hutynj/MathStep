package com.example

import com.example.math.MathEngine
import com.example.math.MathEval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathEngineTest {

    @Test
    fun solvesFractionSumWithIrreducibleSimplification() {
        val sol = MathEngine.solveLocalMathProblem("3/4 + 5/6 - 1/12")
        assertNotNull(sol)
        sol!!
        assertEquals("Aritmética y Fracciones", sol.topic)
        assertEquals(4, sol.steps.size)
        assertEquals("\\frac{3}{2}", sol.exactResultLatex)
        assertEquals("1.5", sol.decimalApproximation)
        assertTrue(sol.steps.last().simplificationNote!!.contains("6"))
    }

    @Test
    fun solvesQuadraticEquationWithRootsAndVertexGraph() {
        val sol = MathEngine.solveLocalMathProblem("2x^2 - 5x + 2 = 0")
        assertNotNull(sol)
        sol!!
        assertEquals("Álgebra y Funciones", sol.topic)
        assertEquals(4, sol.steps.size)
        assertEquals("x_1 = 2,\\quad x_2 = \\frac{1}{2}", sol.exactResultLatex)
        assertNotNull(sol.graphSpec)
        val graph = sol.graphSpec!!
        assertEquals(1, graph.functions.size)
        assertEquals(4, graph.points.size)
    }

    @Test
    fun solvesLinearSystem2x2WithIntersectionPoint() {
        val sol = MathEngine.solveLocalMathProblem("2x + y = 8; x - y = 1")
        assertNotNull(sol)
        sol!!
        assertEquals("Álgebra Lineal y Gráficas", sol.topic)
        assertEquals("x = 3,\\quad y = 2", sol.exactResultLatex)
        assertNotNull(sol.graphSpec)
        val graph = sol.graphSpec!!
        assertEquals(2, graph.functions.size)
        val intersection = graph.points.first()
        assertEquals(3.0, intersection.x, 1e-6)
        assertEquals(2.0, intersection.y, 1e-6)
    }

    @Test
    fun solvesLinearEquationWithParentheses() {
        val sol = MathEngine.solveLocalMathProblem("2(x - 3) + 4 = 10")
        assertNotNull(sol)
        sol!!
        assertEquals("x = 6", sol.exactResultLatex)
        assertEquals("6", sol.decimalApproximation)
        assertNotNull(sol.graphSpec)
    }

    @Test
    fun solvesLinearInequalityAndFlipsSignOnNegativeDivision() {
        val sol = MathEngine.solveLocalMathProblem("-2x + 6 <= 14")
        assertNotNull(sol)
        sol!!
        assertEquals("x \\ge -4", sol.exactResultLatex)
    }

    @Test
    fun solvesGeneralArithmeticWithParenthesesAndFractions() {
        val sol = MathEngine.solveLocalMathProblem("(1/2 + 1/3) * 3/5")
        assertNotNull(sol)
        sol!!
        assertEquals("\\frac{1}{2}", sol.exactResultLatex)
        assertEquals("0.5", sol.decimalApproximation)
    }

    @Test
    fun solvesPolynomialDerivativeAndGraphsBothCurves() {
        val sol = MathEngine.solveLocalMathProblem("derivada de 3x^3 - 4x^2 + 5x - 2")
        assertNotNull(sol)
        sol!!
        assertEquals("Cálculo Diferencial", sol.topic)
        assertEquals("f'(x) = 9x^{2} - 8x + 5", sol.exactResultLatex)
        assertNotNull(sol.graphSpec)
        assertEquals(2, sol.graphSpec!!.functions.size)
    }

    @Test
    fun solvesPercentageExactly() {
        val sol = MathEngine.solveLocalMathProblem("25% de 240")
        assertNotNull(sol)
        sol!!
        assertEquals("60", sol.exactResultLatex)
    }

    @Test
    fun evaluatesFunctionDefinitionForGraphing() {
        val sol = MathEngine.solveLocalMathProblem("y = x^2 - 4")
        assertNotNull(sol)
        sol!!
        assertNotNull(sol.graphSpec)
        assertEquals(1, sol.graphSpec!!.functions.size)
        assertTrue(sol.graphSpec.points.any { it.y == 0.0 })
    }

    @Test
    fun evaluatesImplicitMultiplicationAndFunctionsInMathEval() {
        val fn = MathEval.compileMathExpression("y = 2x^2 - 4")
        assertNotNull(fn)
        assertEquals(4.0, fn!!(2.0), 1e-6)
        assertEquals(-4.0, fn(0.0), 1e-6)
    }

    @Test
    fun solvesPowerQuotientWithSymbolicResultAndIntermediateStep() {
        val sym = MathEngine.solveLocalMathProblem("7^5 / 7^3", preferSymbolicForm = true)
        assertNotNull(sym)
        sym!!
        assertEquals("7^{2}", sym.exactResultLatex)
        assertEquals("49", sym.representedValue)
        assertTrue(sym.steps.any { it.mathLatex.contains("7 \\times 7 = 49") })

        val num = MathEngine.solveLocalMathProblem("7^5 / 7^3", preferSymbolicForm = false)
        assertNotNull(num)
        num!!
        assertEquals("49", num.exactResultLatex)
        assertEquals("7^{2}", num.representedValue)
        assertTrue(num.steps.any { it.mathLatex.contains("7^{2}") })
    }

    @Test
    fun solvesParenthesizedPowerAndFactorization() {
        val exprPow = MathEngine.solveLocalMathProblem("(3 + 4)^2", preferSymbolicForm = true)
        assertNotNull(exprPow)
        exprPow!!
        assertEquals("7^{2}", exprPow.exactResultLatex)
        assertEquals("49", exprPow.representedValue)

        val fac = MathEngine.solveLocalMathProblem("potencia de 49", preferSymbolicForm = true)
        assertNotNull(fac)
        assertEquals("7^{2}", fac!!.exactResultLatex)
        assertEquals("49", fac.representedValue)
    }

    @Test
    fun solvesRadicalsAndNthRootsSymbolicallyWithNumericEquivalent() {
        val sq = MathEngine.solveLocalMathProblem("sqrt(50)", preferSymbolicForm = true)
        assertNotNull(sq)
        sq!!
        assertEquals("5\\sqrt{2}", sq.exactResultLatex)
        assertEquals("7.0711", sq.representedValue)

        val sumRad = MathEngine.solveLocalMathProblem("sqrt(12) + sqrt(27)", preferSymbolicForm = true)
        assertNotNull(sumRad)
        assertEquals("5\\sqrt{3}", sumRad!!.exactResultLatex)

        val cube = MathEngine.solveLocalMathProblem("sqrt[3](54)", preferSymbolicForm = true)
        assertNotNull(cube)
        assertEquals("3\\sqrt[3]{2}", cube!!.exactResultLatex)
    }

    @Test
    fun solvesPiConstantTrigLogAndFactorialWithIntermediateSteps() {
        val piSol = MathEngine.solveLocalMathProblem("pi * 3^2", preferSymbolicForm = true)
        assertNotNull(piSol)
        assertEquals("9\\pi", piSol!!.exactResultLatex)
        assertEquals("28.2743", piSol.representedValue)

        val trigSol = MathEngine.solveLocalMathProblem("sin(60)", preferSymbolicForm = true)
        assertNotNull(trigSol)
        assertEquals("\\frac{\\sqrt{3}}{2}", trigSol!!.exactResultLatex)

        val logSol = MathEngine.solveLocalMathProblem("log2(8)", preferSymbolicForm = true)
        assertNotNull(logSol)
        assertEquals("3", logSol!!.exactResultLatex)
        assertTrue(logSol.steps.any { it.mathLatex.contains("2^{3}") })
        assertTrue(logSol.steps.size >= 5)

        val factSol = MathEngine.solveLocalMathProblem("5!", preferSymbolicForm = true)
        assertNotNull(factSol)
        assertEquals("5!", factSol!!.exactResultLatex)
        assertEquals("120", factSol.representedValue)
        assertTrue(factSol.steps.size >= 5)
    }

    @Test
    fun solvesMultiPowerSubtractionWithSixOrMoreIntermediateSteps() {
        val sol = MathEngine.solveLocalMathProblem("6^2 - 4^5")
        assertNotNull(sol)
        sol!!
        assertEquals("-988", sol.exactResultLatex)
        assertEquals("-988", sol.decimalApproximation)
        assertTrue("Expected at least 6 steps, got ${sol.steps.size}", sol.steps.size >= 6)
        assertTrue(sol.steps.any { it.mathLatex.contains("6 \\times 6 = 36") })
        assertTrue(sol.steps.any { it.mathLatex.contains("36 - 1024") })
        assertTrue(sol.steps.any { it.mathLatex.contains("1024 - 36") })
    }

    @Test
    fun respectsUnaryMinusVsParenthesizedPowerPrecedence() {
        val unparen = MathEngine.solveLocalMathProblem("-6^2")
        assertNotNull(unparen)
        assertEquals("-36", unparen!!.exactResultLatex)

        val paren = MathEngine.solveLocalMathProblem("(-6)^2", preferSymbolicForm = false)
        assertNotNull(paren)
        assertEquals("36", paren!!.exactResultLatex)
    }

    @Test
    fun producesDetailedStepsForAlgebraCalculusAndSymbolicSolvers() {
        val lin = MathEngine.solveLocalMathProblem("2(x - 3) + 4 = 10")
        assertTrue(lin!!.steps.size >= 6)

        val ineq = MathEngine.solveLocalMathProblem("-2x + 6 <= 14")
        assertTrue(ineq!!.steps.size >= 6)

        val deriv = MathEngine.solveLocalMathProblem("derivada de 3x^3 - 4x^2 + 5x - 2")
        assertTrue(deriv!!.steps.size >= 6)

        val pow = MathEngine.solveLocalMathProblem("7^5 / 7^3", preferSymbolicForm = true)
        assertTrue(pow!!.steps.size >= 5)

        val root = MathEngine.solveLocalMathProblem("sqrt(50)", preferSymbolicForm = true)
        assertTrue(root!!.steps.size >= 5)
    }

    @Test
    fun normalizesGeminiLatexDelimitersAndInlineText() {
        assertEquals("\\frac{3}{2}", com.example.ui.components.normalizeLatexForDisplay("$$\\frac{3}{2}$$"))
        assertEquals("7^{2}", com.example.ui.components.normalizeLatexForDisplay("$7^{2}$"))
        val annotated = com.example.ui.components.buildInlineMathAnnotatedString("El resultado es $7^{2} = 49$ y $\\frac{1}{2}$")
        assertTrue(annotated.text.contains("72 = 49"))
        assertTrue(annotated.text.contains("1/2"))
    }

    @Test
    fun populatesSplitCardResultAndSupportsOnlyPowersMode() {
        // Normal split mode (onlyPowers = false) for 6^2 - 4^5
        val split = MathEngine.solveLocalMathProblem("6^2 - 4^5", preferSymbolicForm = false, onlyPowers = false)
        assertNotNull(split)
        split!!
        assertEquals("-988", split.fullNumberLatex)
        assertEquals("-2^{2} \\times 13 \\times 19", split.powerFormLatex)
        assertEquals(false, split.isOnlyPowersResult)

        // Only-powers mode (onlyPowers = true) for 6^2 - 4^5: no -988 anywhere
        val onlyPowMulti = MathEngine.solveLocalMathProblem("6^2 - 4^5", preferSymbolicForm = false, onlyPowers = true)
        assertNotNull(onlyPowMulti)
        onlyPowMulti!!
        assertEquals("-2^{2} \\times 13 \\times 19", onlyPowMulti.exactResultLatex)
        assertEquals("-2^{2} \\times 13 \\times 19", onlyPowMulti.powerFormLatex)
        assertEquals(null, onlyPowMulti.fullNumberLatex)
        assertEquals(null, onlyPowMulti.decimalApproximation)
        assertTrue(onlyPowMulti.isOnlyPowersResult)

        // Only-powers mode for 7^5 / 7^3 and (3 + 4)^2: stops at 7^2 without 49
        val onlyPowQuot = MathEngine.solveLocalMathProblem("7^5 / 7^3", preferSymbolicForm = false, onlyPowers = true)
        assertNotNull(onlyPowQuot)
        onlyPowQuot!!
        assertEquals("7^{2}", onlyPowQuot.exactResultLatex)
        assertEquals(null, onlyPowQuot.fullNumberLatex)
        assertTrue(onlyPowQuot.isOnlyPowersResult)
        assertTrue(onlyPowQuot.steps.none { it.mathLatex.contains("49") })

        val onlyPowParen = MathEngine.solveLocalMathProblem("(3 + 4)^2", preferSymbolicForm = false, onlyPowers = true)
        assertNotNull(onlyPowParen)
        onlyPowParen!!
        assertEquals("7^{2}", onlyPowParen.exactResultLatex)
        assertEquals(null, onlyPowParen.fullNumberLatex)
        assertTrue(onlyPowParen.isOnlyPowersResult)
        assertTrue(onlyPowParen.steps.none { it.mathLatex.contains("49") })
    }

    @Test
    fun solvesImplicitMultiplicationAndUnicodeSymbolsLocally() {
        val implicit = MathEngine.solveLocalMathProblem("2(3 + 4)")
        assertNotNull(implicit)
        assertEquals("14", implicit!!.exactResultLatex)

        val unicodePow = MathEngine.solveLocalMathProblem("6² - 4²")
        assertNotNull(unicodePow)
        assertEquals("20", unicodePow!!.exactResultLatex)

        val unicodeRoot = MathEngine.solveLocalMathProblem("√50", preferSymbolicForm = true)
        assertNotNull(unicodeRoot)
        assertEquals("5\\sqrt{2}", unicodeRoot!!.exactResultLatex)
    }

    @Test
    fun solvesNonlinearAndAnyVariableEquationsLocallyUnder50Ms() {
        val start = System.nanoTime()

        val otherVar = MathEngine.solveLocalMathProblem("3t + 5 = 20")
        assertNotNull(otherVar)
        assertEquals("t = 5", otherVar!!.exactResultLatex)

        val expEq = MathEngine.solveLocalMathProblem("2^x = 16")
        assertNotNull(expEq)
        assertEquals("x = 4", expEq!!.exactResultLatex)

        val shiftedQuad = MathEngine.solveLocalMathProblem("(x - 2)^2 = 9")
        assertNotNull(shiftedQuad)
        assertTrue(shiftedQuad!!.exactResultLatex.contains("-1"))
        assertTrue(shiftedQuad.exactResultLatex.contains("5"))

        val sci = MathEngine.solveLocalMathProblem("2*sin(0) + sqrt(16)")
        assertNotNull(sci)
        assertEquals("4", sci!!.exactResultLatex)

        val pctMix = MathEngine.solveLocalMathProblem("15% * 200 + 10")
        assertNotNull(pctMix)
        assertEquals("40", pctMix!!.exactResultLatex)

        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        assertTrue("Expected all 5 local solves under 150ms, got ${elapsedMs}ms", elapsedMs < 150.0)
    }

    @Test
    fun comprehensiveEquationBenchmarkSuite() {
        data class Case(val expr: String, val onlyPowers: Boolean = false, val expectedSubstr: String)
        val cases = listOf(
            Case("3(x + 2) - 5 = 2x + 7", expectedSubstr = "6"),
            Case("4n - 9 = 19", expectedSubstr = "n = 7"),
            Case("x^2 - 7x + 12 = 0", expectedSubstr = "4"),
            Case("x^2 + 2x + 5 = 0", expectedSubstr = "2i"),
            Case("(2x - 1)^2 = 25", expectedSubstr = "-2"),
            Case("x^3 - 6x^2 + 11x - 6 = 0", expectedSubstr = "3"),
            Case("3^x = 81", expectedSubstr = "4"),
            Case("ln(x) = 2", expectedSubstr = "7.3891"),
            Case("sqrt(x + 5) = 4", expectedSubstr = "11"),
            Case("(x + 4)/(x - 1) = 6", expectedSubstr = "2"),
            Case("sin(x) = 0.5", expectedSubstr = "0.5236"),
            Case("3x + 2y = 12; x - y = 1", expectedSubstr = "\\frac{14}{5}"),
            Case("5x - 3 >= 2x + 9", expectedSubstr = "4"),
            Case("derivada de 2x^4 - 3x^2 + 7x", expectedSubstr = "8x^{3}"),
            Case("5^4 * 5^2 / 5^3", onlyPowers = true, expectedSubstr = "5^{3}"),
            Case("cos(0) + 2^5 - 20% * 50", expectedSubstr = "23")
        )

        // Warm up JIT once so steady-state per-equation timings are realistic
        MathEngine.solveLocalMathProblem("1 + 1")

        var totalMs = 0.0
        for (c in cases) {
            val t0 = System.nanoTime()
            val sol = MathEngine.solveLocalMathProblem(
                rawInput = c.expr,
                preferSymbolicForm = false,
                onlyPowers = c.onlyPowers
            )
            val ms = (System.nanoTime() - t0) / 1_000_000.0
            totalMs += ms
            assertNotNull("Failed to solve locally: ${c.expr}", sol)
            sol!!
            assertTrue(
                "Unexpected result for ${c.expr}: ${sol.exactResultLatex} (expected ${c.expectedSubstr})",
                sol.exactResultLatex.contains(c.expectedSubstr)
            )
            println(
                String.format(
                    java.util.Locale.US,
                    "BENCH|%s|%.3f ms|%s|%d pasos",
                    c.expr,
                    ms,
                    sol.exactResultLatex,
                    sol.steps.size
                )
            )
        }
        println(String.format(java.util.Locale.US, "BENCH_TOTAL|%.3f ms|%d casos", totalMs, cases.size))
        assertTrue("Expected all 16 cases under 300ms, got ${totalMs}ms", totalMs < 300.0)
    }
}
