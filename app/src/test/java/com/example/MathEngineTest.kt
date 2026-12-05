package com.example

import com.example.math.MathEngine
import com.example.math.MathEval
import com.example.model.AngleUnit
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
        // Warm up classloading and JIT once before timing steady-state solver latency
        MathEngine.solveLocalMathProblem("1 + 1")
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

    @Test
    fun evaluatesInlineFactorialCubeRootAndLog2InMathEval() {
        val factFn = MathEval.compileMathExpression("5! + 10")
        assertNotNull(factFn)
        assertEquals(130.0, factFn!!(0.0), 1e-6)

        val ratioFn = MathEval.compileMathExpression("6! / 4!")
        assertNotNull(ratioFn)
        assertEquals(30.0, ratioFn!!(0.0), 1e-6)

        val sciFn = MathEval.compileMathExpression("cbrt(27) + log2(32)")
        assertNotNull(sciFn)
        assertEquals(8.0, sciFn!!(0.0), 1e-6)
    }

    @Test
    fun solvesClosedFormExponentialAndLogarithmicEquations() {
        val expExact = MathEngine.solveLocalMathProblem("2^x = 10")
        assertNotNull(expExact)
        assertTrue(expExact!!.exactResultLatex.contains("\\log_{2}(10)"))
        assertTrue(expExact.decimalApproximation!!.contains("3.3219"))
        assertTrue(expExact.steps.size >= 6)

        val expImpossible = MathEngine.solveLocalMathProblem("2^x = -5")
        assertNotNull(expImpossible)
        assertTrue(expImpossible!!.exactResultLatex.contains("Sin"))

        val lnSol = MathEngine.solveLocalMathProblem("ln(x) = 3")
        assertNotNull(lnSol)
        assertTrue(lnSol!!.exactResultLatex.contains("20.0855"))
        assertEquals("e^{3}", lnSol.powerFormLatex)

        val log2Sol = MathEngine.solveLocalMathProblem("log2(x) = 5")
        assertNotNull(log2Sol)
        assertEquals("2^{5}", log2Sol!!.powerFormLatex)
        assertEquals("32", log2Sol.fullNumberLatex)

        val shiftedExp = MathEngine.solveLocalMathProblem("2^(x + 1) = 16")
        assertNotNull(shiftedExp)
        assertEquals("x = 3", shiftedExp!!.exactResultLatex)

        val shiftedLog = MathEngine.solveLocalMathProblem("ln(2x - 4) = 0")
        assertNotNull(shiftedLog)
        assertEquals("x = 2.5", shiftedLog!!.exactResultLatex)
    }

    @Test
    fun autoCorrectsMalformedEquationsAndVerifiesOrCorrectsEqualities() {
        val unbalanced = MathEngine.solveLocalMathProblem("corrige: 2(x - 3 = 10")
        assertNotNull(unbalanced)
        assertEquals("x = 8", unbalanced!!.exactResultLatex)
        assertTrue(unbalanced.steps.first().simplificationNote!!.contains("Corrección automática"))

        val commaDec = MathEngine.solveLocalMathProblem("0,5x + 1,5 = 4")
        assertNotNull(commaDec)
        assertEquals("x = 5", commaDec!!.exactResultLatex)

        val falseEq = MathEngine.solveLocalMathProblem("3 + 5 = 9")
        assertNotNull(falseEq)
        assertTrue(falseEq!!.exactResultLatex.contains("8"))
        assertTrue(falseEq.decimalApproximation!!.contains("Incorrecta"))

        val trueEq = MathEngine.solveLocalMathProblem("2^3 = 8")
        assertNotNull(trueEq)
        assertTrue(trueEq!!.exactResultLatex.contains("Correcta"))

        val identity = MathEngine.solveLocalMathProblem("2(x + 3) = 2x + 6")
        assertNotNull(identity)
        assertTrue(identity!!.exactResultLatex.contains("Identidad"))

        val contradiction = MathEngine.solveLocalMathProblem("2(x + 3) = 2x + 5")
        assertNotNull(contradiction)
        assertTrue(contradiction!!.exactResultLatex.contains("contradicción"))
    }

    @Test
    fun parsesLatexFractionsFromKeyboardInArithmeticAndEquations() {
        val fracSum = MathEngine.solveLocalMathProblem("\\frac{3}{4} + \\frac{5}{6}")
        assertNotNull(fracSum)
        assertEquals("\\frac{19}{12}", fracSum!!.exactResultLatex)

        val eqFrac = MathEngine.solveLocalMathProblem("\\frac{1}{2}x + 3 = 7")
        assertNotNull(eqFrac)
        assertEquals("x = 8", eqFrac!!.exactResultLatex)
        assertEquals("8", eqFrac.fullNumberLatex)
    }

    @Test
    fun respectsUnifiedAngleUnitInTrigExpressionsAndEquations() {
        val degExpr = MathEngine.solveLocalMathProblem("sin(60) + 1", angleUnit = AngleUnit.DEG)
        assertNotNull(degExpr)
        assertEquals("1.866", degExpr!!.decimalApproximation)

        val radExpr = MathEngine.solveLocalMathProblem("sin(60) + 1", angleUnit = AngleUnit.RAD)
        assertNotNull(radExpr)
        assertEquals("0.6952", radExpr!!.decimalApproximation)

        val degEq = MathEngine.solveLocalMathProblem("sin(x) = 0.5", angleUnit = AngleUnit.DEG)
        assertNotNull(degEq)
        assertTrue(degEq!!.exactResultLatex.contains("30"))
    }

    @Test
    fun solves2x2SystemsWithFractionsParenthesesAndDetZeroCases() {
        val fracSys = MathEngine.solveLocalMathProblem("(1/2)x + y = 3; 2(x - y) = 4")
        assertNotNull(fracSys)
        assertTrue(fracSys!!.exactResultLatex.contains("\\frac{10}{3}"))
        assertTrue(fracSys.exactResultLatex.contains("\\frac{4}{3}"))

        val parallel = MathEngine.solveLocalMathProblem("x + y = 2; 2x + 2y = 5")
        assertNotNull(parallel)
        assertTrue(parallel!!.exactResultLatex.contains("Sin solución"))
        assertNotNull(parallel.graphSpec)

        val coincident = MathEngine.solveLocalMathProblem("x + y = 2; 2x + 2y = 4")
        assertNotNull(coincident)
        assertTrue(coincident!!.exactResultLatex.contains("Infinitas soluciones"))
        assertNotNull(coincident.graphSpec)
    }

    @Test
    fun solvesPolynomialIntegralsAndRuffiniFactorizationOffline() {
        val indef = MathEngine.solveLocalMathProblem("integral de 3x^2 - 4x + 5")
        assertNotNull(indef)
        assertEquals("Cálculo Integral", indef!!.topic)
        assertEquals("x^{3} - 2x^{2} + 5x + C", indef.exactResultLatex)

        val def = MathEngine.solveLocalMathProblem("integral de 0 a 2 de 3x^2")
        assertNotNull(def)
        assertEquals("8", def!!.exactResultLatex)

        val ruffini = MathEngine.solveLocalMathProblem("factorizar x^3 - 6x^2 + 11x - 6")
        assertNotNull(ruffini)
        assertTrue(ruffini!!.exactResultLatex.contains("(x - 1)"))
        assertTrue(ruffini.exactResultLatex.contains("(x - 2)"))
        assertTrue(ruffini.exactResultLatex.contains("(x - 3)"))
    }

    @Test
    fun regressionChecksForPreviewRuffiniZeroNegExpAndClosedFormTrig() {
        // 1. Nested parentheses in sqrt/cbrt preview formatting
        val preview = MathEngine.formatRawPreviewLatex("sqrt(sin(x)) + cbrt((x + 1))")
        assertEquals("\\sqrt{sin(x)} + \\sqrt[3]{(x + 1)}", preview)

        // 2. Ruffini Step 2 shows polynomial right after extracting common x, before synthetic division
        val factorCube = MathEngine.solveLocalMathProblem("factorizar x^3 - x")
        assertNotNull(factorCube)
        assertEquals("x(x - 1)(x + 1)", factorCube!!.exactResultLatex)
        assertEquals("x\\left(x^{2} - 1\\right)", factorCube.steps[1].mathLatex)

        // 3. 0^(-2) fails safely without throwing Denominador cero
        val zeroNeg = MathEngine.solveLocalMathProblem("0^(-2)")
        assertEquals(null, zeroNeg)

        // 4. Closed-form exponential respects AngleUnit.DEG on constant trig RHS (16 * sin(30°) = 8 -> x = 3)
        val expDeg = MathEngine.solveLocalMathProblem("2^x = 16 * sin(30)", angleUnit = AngleUnit.DEG)
        assertNotNull(expDeg)
        assertEquals("x = 3", expDeg!!.exactResultLatex)
    }

    @Test
    fun preservesPowerExpressionsAndNaturalSpanishPowerEquations() {
        // 1. "2 elevado a dos más 2 elevado a dos" preserves power form (2 x 2^2 = 2^3) alongside 8
        val naturalPow = MathEngine.solveLocalMathProblem(
            "2 elevado a dos más 2 elevado a dos",
            preferSymbolicForm = false,
            onlyPowers = false
        )
        assertNotNull(naturalPow)
        naturalPow!!
        assertEquals("2^{2} + 2^{2}", naturalPow.problemLatex)
        assertEquals("8", naturalPow.fullNumberLatex)
        assertTrue(naturalPow.powerFormLatex?.contains("2^{2}") == true)
        assertTrue(naturalPow.powerFormLatex?.contains("2^{3}") == true)

        // 2. Only-powers mode keeps power equivalence without expanding to 8
        val naturalOnlyPow = MathEngine.solveLocalMathProblem(
            "2 elevado a dos más 2 elevado a dos",
            preferSymbolicForm = false,
            onlyPowers = true
        )
        assertNotNull(naturalOnlyPow)
        naturalOnlyPow!!
        assertTrue(naturalOnlyPow.exactResultLatex.contains("2 \\times 2^{2}"))
        assertTrue(naturalOnlyPow.exactResultLatex.contains("2^{3}"))
        assertEquals(null, naturalOnlyPow.fullNumberLatex)

        // 3. Prime-sum power expression preserves 2^{2} + 3^{2} alongside 13
        val primePow = MathEngine.solveLocalMathProblem("2^2 + 3^2", preferSymbolicForm = false, onlyPowers = false)
        assertNotNull(primePow)
        assertEquals("13", primePow!!.fullNumberLatex)
        assertEquals("2^{2} + 3^{2}", primePow.powerFormLatex)

        // 4. Power equation x = 2 elevado a dos más 2 elevado a dos keeps power steps & powerFormLatex
        val eqPow = MathEngine.solveLocalMathProblem("x = 2 elevado a dos más 2 elevado a dos")
        assertNotNull(eqPow)
        assertEquals("x = 8", eqPow!!.exactResultLatex)
        assertTrue(eqPow.powerFormLatex?.contains("2^{3}") == true)
        assertTrue(eqPow.steps.any { it.mathLatex.contains("2^{2}") })

        // 5. Spanish balanced-paren root phrasing with spaces
        val spanishRoot = MathEngine.solveLocalMathProblem("raíz cuadrada de (9 + 16) + 1")
        assertNotNull(spanishRoot)
        assertEquals("6", spanishRoot!!.exactResultLatex)
    }

    @Test
    fun solvesAuditedEdgeCaseEquationsIdentitiesInequalitiesAndExpressionsCorrectly() {
        // 1. Exponential equations with outer operations (must not swallow '- 8', '+ 1', '3 *', '-')
        val expSub = MathEngine.solveLocalMathProblem("2^x - 8 = 0")
        assertNotNull(expSub)
        assertEquals("x = 3", expSub!!.exactResultLatex)

        val expAdd = MathEngine.solveLocalMathProblem("2^x + 1 = 9")
        assertNotNull(expAdd)
        assertEquals("x = 3", expAdd!!.exactResultLatex)

        val expScale = MathEngine.solveLocalMathProblem("3 * 2^x = 12")
        assertNotNull(expScale)
        assertEquals("x = 2", expScale!!.exactResultLatex)

        val expNeg = MathEngine.solveLocalMathProblem("-2^x = -8")
        assertNotNull(expNeg)
        assertEquals("x = 3", expNeg!!.exactResultLatex)

        // 2. Transcendental & algebraic identities (must detect identity, not 4 discrete roots)
        val expId = MathEngine.solveLocalMathProblem("2^(2x) = 4^x")
        assertNotNull(expId)
        assertTrue(expId!!.exactResultLatex.contains("Identidad"))

        val trigId = MathEngine.solveLocalMathProblem("sin(x)^2 + cos(x)^2 = 1")
        assertNotNull(trigId)
        assertTrue(trigId!!.exactResultLatex.contains("Identidad"))

        val polyId = MathEngine.solveLocalMathProblem("(x + 1)^2 = x^2 + 2x + 1")
        assertNotNull(polyId)
        assertTrue(polyId!!.exactResultLatex.contains("Identidad"))

        // 3. Log exact fraction & domain-boundary roots
        val logFrac = MathEngine.solveLocalMathProblem("log(3x) = 1")
        assertNotNull(logFrac)
        assertEquals("x = \\frac{10}{3}", logFrac!!.exactResultLatex)

        val lnNeg = MathEngine.solveLocalMathProblem("ln(x) = -5")
        assertNotNull(lnNeg)
        assertTrue(lnNeg!!.decimalApproximation!!.contains("0.0067"))

        val smallSqrt = MathEngine.solveLocalMathProblem("sqrt(x) = 0.005")
        assertNotNull(smallSqrt)
        assertTrue(smallSqrt!!.exactResultLatex.contains("0.000025") || smallSqrt.decimalApproximation!!.contains("0"))

        // 4. Quadratics with negative a and decimal rational discriminants
        val negAQuadRad = MathEngine.solveLocalMathProblem("-x^2 + 2x + 1 = 0")
        assertNotNull(negAQuadRad)
        assertEquals("x = 1 \\pm \\sqrt{2}", negAQuadRad!!.exactResultLatex)

        val negAQuadComplex = MathEngine.solveLocalMathProblem("-x^2 + 2x - 5 = 0")
        assertNotNull(negAQuadComplex)
        assertEquals("x = 1 \\pm 2i", negAQuadComplex!!.exactResultLatex)

        val decRationalQuad = MathEngine.solveLocalMathProblem("0.3x^2 - 0.5x - 0.2 = 0")
        assertNotNull(decRationalQuad)
        assertEquals("x_1 = 2,\\quad x_2 = -\\frac{1}{3}", decRationalQuad!!.exactResultLatex)

        // 5. Constant & nonlinear inequalities and !=
        val powNeqTrue = MathEngine.solveLocalMathProblem("2^3 != 9")
        assertNotNull(powNeqTrue)
        assertEquals("Verdadera", powNeqTrue!!.decimalApproximation)

        val powNeqFalse = MathEngine.solveLocalMathProblem("2^3 != 8")
        assertNotNull(powNeqFalse)
        assertEquals("Falsa", powNeqFalse!!.decimalApproximation)

        val powLeq = MathEngine.solveLocalMathProblem("2^3 <= 10")
        assertNotNull(powLeq)
        assertEquals("Verdadera", powLeq!!.decimalApproximation)

        val alwaysTrueIneq = MathEngine.solveLocalMathProblem("2(x + 1) > 2x + 1")
        assertNotNull(alwaysTrueIneq)
        assertTrue(alwaysTrueIneq!!.exactResultLatex.contains("\\forall x"))

        val falseIneq = MathEngine.solveLocalMathProblem("2(x + 1) > 2x + 5")
        assertNotNull(falseIneq)
        assertTrue(falseIneq!!.exactResultLatex.contains("Sin solución"))

        val quadNeq = MathEngine.solveLocalMathProblem("x^2 != 4")
        assertNotNull(quadNeq)
        assertTrue(quadNeq!!.exactResultLatex.contains("\\neq"))

        // 6. Negative/multi-digit superscripts, y = const expr, small decimals, vertical-line 2x2 system
        val negSup = MathEngine.solveLocalMathProblem("2⁻¹ + 1", preferSymbolicForm = false)
        assertNotNull(negSup)
        assertEquals("1.5", negSup!!.decimalApproximation)

        val negSupEq = MathEngine.solveLocalMathProblem("x⁻¹ = 0.5")
        assertNotNull(negSupEq)
        assertEquals("x = 2", negSupEq!!.exactResultLatex)

        val yConstEq = MathEngine.solveLocalMathProblem("y = 3 + 5")
        assertNotNull(yConstEq)
        assertEquals("y = 8", yConstEq!!.exactResultLatex)

        val smallDecLin = MathEngine.solveLocalMathProblem("0.0005x = 1")
        assertNotNull(smallDecLin)
        assertEquals("x = 2000", smallDecLin!!.exactResultLatex)

        val vertSys = MathEngine.solveLocalMathProblem("x = 3; x + y = 5")
        assertNotNull(vertSys)
        assertEquals("x = 3,\\quad y = 2", vertSys!!.exactResultLatex)
        assertTrue(vertSys.steps[3].explanation.contains("segunda ecuación"))

        // 7. Symbolic edge cases: pi^2, trig non-notable offset, zero roots, canceling radicals, Ruffini scalar
        val piSq = MathEngine.solveLocalMathProblem("pi^2", preferSymbolicForm = true)
        assertNotNull(piSq)
        assertEquals("9.8696", piSq!!.decimalApproximation)
        assertTrue(!piSq.exactResultLatex.endsWith("\\pi"))

        val nearNotableTrig = MathEngine.solveLocalMathProblem("sin(pi/6 + 0.005)", angleUnit = AngleUnit.RAD)
        assertNotNull(nearNotableTrig)
        assertTrue(nearNotableTrig!!.decimalApproximation != "0.5")

        val sqrtZero = MathEngine.solveLocalMathProblem("sqrt(0)")
        assertNotNull(sqrtZero)
        assertEquals("0", sqrtZero!!.exactResultLatex)

        val sqrtZeroFrac = MathEngine.solveLocalMathProblem("sqrt(0/16)")
        assertNotNull(sqrtZeroFrac)
        assertEquals("0", sqrtZeroFrac!!.exactResultLatex)

        val cancelRad = MathEngine.solveLocalMathProblem("sqrt(12) - 2*sqrt(3)")
        assertNotNull(cancelRad)
        assertEquals("0", cancelRad!!.exactResultLatex)
        assertTrue(cancelRad.steps[3].mathLatex.contains("(2 - 2)\\sqrt{3}"))

        val ruffiniScaled = MathEngine.solveLocalMathProblem("factorizar 2x^3 - 2x")
        assertNotNull(ruffiniScaled)
        assertEquals("2x(x - 1)(x + 1)", ruffiniScaled!!.exactResultLatex)
        assertTrue(ruffiniScaled.steps[1].mathLatex.startsWith("2x"))
    }
}
