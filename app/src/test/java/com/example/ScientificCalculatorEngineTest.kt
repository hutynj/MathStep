package com.example

import com.example.math.MathEngine
import com.example.math.MathEval
import com.example.math.OfflineCalculator
import com.example.math.ScientificCalculatorEngine
import com.example.math.ScientificCalculatorState
import com.example.model.AngleUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScientificCalculatorEngineTest {

    @Test
    fun basicArithmeticAndOrderOfOperationsWorkOffline() {
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendDigit(s, "2")
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendDigit(s, "3")
        s = ScientificCalculatorEngine.appendOperator(s, "*")
        s = ScientificCalculatorEngine.appendDigit(s, "4")
        assertEquals("2+3×4", s.displayText)

        s = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertNull(s.errorMessage)
        assertEquals("14", s.displayText)
        assertTrue(s.justSolved)
    }

    @Test
    fun scientificFunctionsSinCosTanLogLnSqrtPiEWorkInDegAndRad() {
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendMathFunction(s, "sin(")
        s = ScientificCalculatorEngine.appendDigit(s, "3")
        s = ScientificCalculatorEngine.appendDigit(s, "0")
        s = ScientificCalculatorEngine.appendOperator(s, ")")
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendMathFunction(s, "log(")
        s = ScientificCalculatorEngine.appendDigit(s, "1")
        s = ScientificCalculatorEngine.appendDigit(s, "0")
        s = ScientificCalculatorEngine.appendDigit(s, "0")
        // Unclosed paren should auto-close cleanly on '='
        s = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertNull(s.errorMessage)
        assertEquals("2.5", s.displayText)

        // cos(pi) in RAD = -1
        var rad = ScientificCalculatorState()
        rad = ScientificCalculatorEngine.appendMathFunction(rad, "cos(")
        rad = ScientificCalculatorEngine.appendMathFunction(rad, "PI")
        rad = ScientificCalculatorEngine.solveOperation(rad, AngleUnit.RAD)
        assertNull(rad.errorMessage)
        assertEquals("-1", rad.displayText)

        // ln(e) = 1
        var lnState = ScientificCalculatorState()
        lnState = ScientificCalculatorEngine.appendMathFunction(lnState, "ln(")
        lnState = ScientificCalculatorEngine.appendMathFunction(lnState, "e")
        lnState = ScientificCalculatorEngine.solveOperation(lnState, AngleUnit.DEG)
        assertNull(lnState.errorMessage)
        assertEquals("1", lnState.displayText)
    }

    @Test
    fun eraseLastInputRemovesWholeFunctionTokenAndClearsProperly() {
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendDigit(s, "5")
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendMathFunction(s, "sqrt(")
        assertEquals("5+√()", s.displayText)
        assertEquals(4, s.selectionStart)

        s = ScientificCalculatorEngine.eraseLastInput(s)
        assertEquals("5+", s.displayText)

        s = ScientificCalculatorEngine.clearEntry(s)
        assertEquals("5", s.displayText)

        s = ScientificCalculatorEngine.clearAll()
        assertEquals("0", s.displayText)
    }

    @Test
    fun unaryOperationsSquareCubeInverseTenPowerFactorialWorkAndGuardErrors() {
        var s = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "9")
        s = ScientificCalculatorEngine.applySquare(s, AngleUnit.DEG)
        assertEquals("9²", s.displayText)
        assertEquals("", s.expressionLabel)
        assertEquals(false, s.justSolved)
        s = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertEquals("81", s.displayText)

        var c = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "3")
        c = ScientificCalculatorEngine.applyCube(c, AngleUnit.DEG)
        assertEquals("3³", c.displayText)
        assertEquals("", c.expressionLabel)
        c = ScientificCalculatorEngine.solveOperation(c, AngleUnit.DEG)
        assertEquals("27", c.displayText)

        var inv = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "4")
        inv = ScientificCalculatorEngine.applyInverse(inv, AngleUnit.DEG)
        assertEquals("4^(-1)", inv.displayText)
        assertEquals("", inv.expressionLabel)
        inv = ScientificCalculatorEngine.solveOperation(inv, AngleUnit.DEG)
        assertEquals("0.25", inv.displayText)

        var tp = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "3")
        tp = ScientificCalculatorEngine.applyTenPower(tp, AngleUnit.DEG)
        assertEquals("10^(3)", tp.displayText)
        assertEquals("", tp.expressionLabel)
        tp = ScientificCalculatorEngine.solveOperation(tp, AngleUnit.DEG)
        assertEquals("1000", tp.displayText)

        // Prefix 10^x from clean state inserts 10^() with cursor inside
        var tpPrefix = ScientificCalculatorEngine.applyTenPower(ScientificCalculatorState(), AngleUnit.DEG)
        assertEquals("10^()", tpPrefix.displayText)
        assertEquals(4, tpPrefix.selectionStart)
        tpPrefix = ScientificCalculatorEngine.appendDigit(tpPrefix, "2")
        assertEquals("10^(2)", tpPrefix.displayText)
        tpPrefix = ScientificCalculatorEngine.solveOperation(tpPrefix, AngleUnit.DEG)
        assertEquals("100", tpPrefix.displayText)

        var f = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "5")
        f = ScientificCalculatorEngine.applyFactorial(f, AngleUnit.DEG)
        assertEquals("5!", f.displayText)
        assertEquals("", f.expressionLabel)
        f = ScientificCalculatorEngine.solveOperation(f, AngleUnit.DEG)
        assertEquals("120", f.displayText)

        // Division by zero on 0^(-1) and negative sqrt produce inline messages only after '=', never throw
        var zeroInv = ScientificCalculatorEngine.applyInverse(ScientificCalculatorState(), AngleUnit.DEG)
        assertEquals("0^(-1)", zeroInv.displayText)
        assertNull(zeroInv.errorMessage)
        zeroInv = ScientificCalculatorEngine.solveOperation(zeroInv, AngleUnit.DEG)
        assertNotNull(zeroInv.errorMessage)

        var negSqrt = ScientificCalculatorEngine.appendMathFunction(ScientificCalculatorState(), "sqrt(")
        negSqrt = ScientificCalculatorEngine.toggleSign(negSqrt)
        negSqrt = ScientificCalculatorEngine.appendDigit(negSqrt, "9")
        negSqrt = ScientificCalculatorEngine.solveOperation(negSqrt, AngleUnit.DEG)
        assertNotNull(negSqrt.errorMessage)

        // Continuing typing after error resets cleanly
        val recovered = ScientificCalculatorEngine.appendDigit(negSqrt, "7")
        assertNull(recovered.errorMessage)
        assertEquals("7", recovered.displayText)
    }

    @Test
    fun toggleSignAndDotAndMemoryRecallBehavePredictably() {
        var s = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "1")
        s = ScientificCalculatorEngine.appendDot(s)
        s = ScientificCalculatorEngine.appendDot(s) // Duplicate dot ignored
        s = ScientificCalculatorEngine.appendDigit(s, "5")
        assertEquals("1.5", s.displayText)

        s = ScientificCalculatorEngine.toggleSign(s)
        assertEquals("-1.5", s.displayText)
        s = ScientificCalculatorEngine.toggleSign(s)
        assertEquals("1.5", s.displayText)

        val recalled = ScientificCalculatorEngine.recallMemory(42.5)
        assertEquals("42.5", recalled.displayText)

        // Expression exported from calculator solves cleanly via MathEngine offline
        val stepExpr = ScientificCalculatorEngine.toStepByStepExpression(
            ScientificCalculatorEngine.appendMathFunction(
                ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
                    .let { ScientificCalculatorEngine.appendOperator(it, "+") },
                "sqrt("
            ).let { ScientificCalculatorEngine.appendDigit(it, "9") }
        )
        val sol = MathEngine.solveLocalMathProblem(stepExpr, angleUnit = AngleUnit.DEG)
        assertNotNull(sol)
        assertEquals("5", sol!!.decimalApproximation)
    }

    @Test
    fun mathEvalParsesScientificNotationLiteralsWithoutBreakingEulerE() {
        val sci = MathEval.compileMathExpression("1.5e-3 + 2.5e2")
        assertNotNull(sci)
        assertEquals(250.0015, sci!!(0.0), 1e-9)

        val euler = MathEval.compileMathExpression("2e + 1")
        assertNotNull(euler)
        assertEquals(2.0 * kotlin.math.E + 1.0, euler!!(0.0), 1e-9)
    }

    @Test
    fun standaloneFunctionsAndNamedFunctionsSolveAndGraphOffline() {
        val sinSol = MathEngine.solveLocalMathProblem("sin(x)", angleUnit = AngleUnit.RAD)
        assertNotNull(sinSol)
        assertEquals("Funciones y Gráficas", sinSol!!.topic)
        assertNotNull(sinSol.graphSpec)

        val expSol = MathEngine.solveLocalMathProblem("10^x")
        assertNotNull(expSol)
        assertEquals("Corte Y: (0, 1)", expSol!!.decimalApproximation)

        val invSol = MathEngine.solveLocalMathProblem("x^-1")
        assertNotNull(invSol)
        assertNotNull(invSol!!.graphSpec)

        val gSol = MathEngine.solveLocalMathProblem("g(t) = t^2 - 9")
        assertNotNull(gSol)
        assertEquals("Corte Y: (0, -9)", gSol!!.decimalApproximation)
        assertTrue(gSol.graphSpec!!.points.any { kotlin.math.abs(it.x - 3.0) < 0.01 })
    }

    @Test
    fun functionEvaluationAtPointAndExtendedTrigWorkOffline() {
        val fCall = MathEngine.solveLocalMathProblem("f(x) = 2x^2 + 1; f(3)")
        assertNotNull(fCall)
        assertEquals("f(3) = 19", fCall!!.exactResultLatex)

        val evalPhrase = MathEngine.solveLocalMathProblem(
            "evaluar sin(x) + 1 en x = 30",
            angleUnit = AngleUnit.DEG
        )
        assertNotNull(evalPhrase)
        assertEquals("1.5", evalPhrase!!.decimalApproximation)

        val asinDeg = MathEngine.solveLocalMathProblem("asin(0.5)", angleUnit = AngleUnit.DEG)
        assertNotNull(asinDeg)
        assertEquals("30", asinDeg!!.decimalApproximation)

        val degreeSymbolInRad = MathEngine.solveLocalMathProblem("sin(30°)", angleUnit = AngleUnit.RAD)
        assertNotNull(degreeSymbolInRad)
        assertEquals("0.5", degreeSymbolInRad!!.decimalApproximation)
    }

    @Test
    fun spanishScientificPhrasingAndSpacedMultiplicationSolveOffline() {
        val fact = MathEngine.solveLocalMathProblem("factorial de 5")
        assertNotNull(fact)
        assertEquals("120", fact!!.decimalApproximation)

        val root = MathEngine.solveLocalMathProblem("raíz cuadrada de 144")
        assertNotNull(root)
        assertEquals("12", root!!.decimalApproximation)

        val sinDe = MathEngine.solveLocalMathProblem("seno de 30", angleUnit = AngleUnit.DEG)
        assertNotNull(sinDe)
        assertEquals("0.5", sinDe!!.decimalApproximation)

        val mult = MathEngine.solveLocalMathProblem("5 x 4")
        assertNotNull(mult)
        assertEquals("20", mult!!.decimalApproximation)
    }

    @Test
    fun offlineCalculatorEvaluatesBasicScientificConstantsAndErrorsViaExp4j() {
        val calc = OfflineCalculator()

        val arith = calc.evaluate("2 + 3 * 4 - 6 / 2")
        assertTrue(arith is OfflineCalculator.EvaluationResult.Success)
        assertEquals("11", (arith as OfflineCalculator.EvaluationResult.Success).formatted)

        val trigDeg = calc.evaluate("sin(30) + cos(60)", useDegrees = true)
        assertTrue(trigDeg is OfflineCalculator.EvaluationResult.Success)
        assertEquals(1.0, (trigDeg as OfflineCalculator.EvaluationResult.Success).value, 1e-9)

        val trigRad = calc.evaluate("cos(pi)", useDegrees = false)
        assertTrue(trigRad is OfflineCalculator.EvaluationResult.Success)
        assertEquals("-1", (trigRad as OfflineCalculator.EvaluationResult.Success).formatted)

        val logs = calc.evaluate("log(100) + ln(e) + log2(8)")
        assertTrue(logs is OfflineCalculator.EvaluationResult.Success)
        assertEquals("6", (logs as OfflineCalculator.EvaluationResult.Success).formatted)

        val fact = calc.evaluate("5! + sqrt(16)")
        assertTrue(fact is OfflineCalculator.EvaluationResult.Success)
        assertEquals("124", (fact as OfflineCalculator.EvaluationResult.Success).formatted)

        val sciLit = calc.evaluate("1.5e-3 + 2.5e2")
        assertTrue(sciLit is OfflineCalculator.EvaluationResult.Success)
        assertEquals(250.0015, (sciLit as OfflineCalculator.EvaluationResult.Success).value, 1e-9)

        val withVar = calc.evaluate("2*x^2 - 3*x + 1", variableX = 4.0)
        assertTrue(withVar is OfflineCalculator.EvaluationResult.Success)
        assertEquals("21", (withVar as OfflineCalculator.EvaluationResult.Success).formatted)

        val divZero = calc.evaluate("10 / 0")
        assertTrue(divZero is OfflineCalculator.EvaluationResult.Error)

        val negSqrt = calc.evaluate("sqrt(-9)")
        assertTrue(negSqrt is OfflineCalculator.EvaluationResult.Error)
    }

    @Test
    fun calculatorPreservesExpressionForStepsAfterPressingEquals() {
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendDigit(s, "2")
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendDigit(s, "3")
        s = ScientificCalculatorEngine.appendOperator(s, "*")
        s = ScientificCalculatorEngine.appendDigit(s, "4")

        s = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertEquals("14", s.displayText)
        assertTrue(s.justSolved)

        val exprForSteps = ScientificCalculatorEngine.toStepByStepExpression(s)
        assertEquals("2+3*4", exprForSteps)
        val sol = MathEngine.solveLocalMathProblem(exprForSteps, angleUnit = AngleUnit.DEG)
        assertNotNull(sol)
        assertEquals("14", sol!!.decimalApproximation)
    }

    @Test
    fun touchCursorSelectionAndPhoneKeyboardEditNumbersAnywhere() {
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendDigit(s, "2")
        s = ScientificCalculatorEngine.appendDigit(s, "5")
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendDigit(s, "3")
        assertEquals("25+3", s.displayText)

        // User taps between '2' and '5' on touch screen and inserts '9'
        s = ScientificCalculatorEngine.setSelection(s, 1, 1)
        s = ScientificCalculatorEngine.appendDigit(s, "9")
        assertEquals("295+3", s.displayText)

        // User edits via phone keyboard (replacing with multiplication and root)
        s = ScientificCalculatorEngine.updateFromEditedText(s, "12*sqrt(9)", 10, 10)
        assertEquals("12×√(9)", s.displayText)

        val solved = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertNull(solved.errorMessage)
        assertEquals("36", solved.displayText)
    }

    @Test
    fun unicodeSignsSolveAndFormatCleanlyAcrossMathEngine() {
        val root = MathEngine.solveLocalMathProblem("√(50)", preferSymbolicForm = true)
        assertNotNull(root)
        assertEquals("5\\sqrt{2}", root!!.exactResultLatex)

        val absSol = MathEngine.solveLocalMathProblem("|-5| + ∛(27)")
        assertNotNull(absSol)
        assertEquals("8", absSol!!.decimalApproximation)

        val ineq = MathEngine.solveLocalMathProblem("-2x + 6 ≤ 14")
        assertNotNull(ineq)
        assertEquals("x \\ge -4", ineq!!.exactResultLatex)

        val ocrSingle = com.example.data.OfflineOcrSolver.normalizeOcrMathText("1) 5 X 4 + sqrt(9)")
        assertEquals("5 × 4 + √(9)", ocrSingle)

        val ocrSystem = com.example.data.OfflineOcrSolver.normalizeOcrMathText("2x + y = 8\nx - y = 1")
        assertEquals("2x + y = 8; x - y = 1", ocrSystem)

        assertTrue(com.example.ui.components.KatexAssetLoader.isKatexAvailable())

        val katexTex = com.example.ui.components.prepareKatexDisplayLatex(
            "√(25 + √(16)) + ∛(27) + x² × π ≤ 10",
            centerAlign = true
        )
        assertEquals("\\sqrt{25 + \\sqrt{16}} + \\sqrt[3]{27} + x^{2} \\times \\pi \\le 10", katexTex)
    }

    @Test
    fun offlineCalculatorSupportsImplicitMultiplicationAndAttachedKeyboardTokens() {
        val calc = OfflineCalculator()

        val implicitMul = calc.evaluate("2(3 + 4) + (1 + 2)(3 + 1) + 2√(9)")
        assertTrue(implicitMul is OfflineCalculator.EvaluationResult.Success)
        assertEquals("32", (implicitMul as OfflineCalculator.EvaluationResult.Success).formatted)

        val piMul = calc.evaluate("2π", useDegrees = false)
        assertTrue(piMul is OfflineCalculator.EvaluationResult.Success)
        assertEquals(2.0 * kotlin.math.PI, (piMul as OfflineCalculator.EvaluationResult.Success).value, 1e-9)

        val logBases = calc.evaluate("log2(8) + log10(1000)")
        assertTrue(logBases is OfflineCalculator.EvaluationResult.Success)
        assertEquals("6", (logBases as OfflineCalculator.EvaluationResult.Success).formatted)

        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.updateFromEditedText(s, "2pi+sqrt(9)", 3, 3)
        assertEquals("2π+√(9)", s.displayText)
        assertEquals(2, s.selectionStart)
        val res = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG)
        assertNull(res.errorMessage)
        assertEquals(2.0 * kotlin.math.PI + 3.0, res.displayText.toDouble(), 1e-7)
    }

    @Test
    fun incompleteRootsPowersAbsNeverCollapseAndExportFormatsCleanly() {
        // Preview must never emit bare \sqrt{}( or blank radicals
        assertEquals("\\sqrt{\\square}", MathEngine.formatRawPreviewLatex("√()"))
        assertEquals("\\sqrt{\\square}", MathEngine.formatRawPreviewLatex("√("))
        assertEquals("\\sqrt{25}", MathEngine.formatRawPreviewLatex("√(25"))
        assertEquals("\\sqrt[3]{27}", MathEngine.formatRawPreviewLatex("∛(27"))
        assertEquals("\\sqrt{\\square}", MathEngine.formatRawPreviewLatex("√"))
        assertEquals("10^{\\square}", MathEngine.formatRawPreviewLatex("10^("))
        assertEquals("2^{10}", MathEngine.formatRawPreviewLatex("2^10"))
        assertEquals("\\left|\\square\\right|", MathEngine.formatRawPreviewLatex("||"))

        // KaTeX prep must also avoid zero-width \sqrt{}(
        assertEquals("\\sqrt{\\square}", com.example.ui.components.prepareKatexDisplayLatex("√(", true))
        assertEquals("\\sqrt{25}", com.example.ui.components.prepareKatexDisplayLatex("√(25", true))
        assertEquals("\\sqrt[3]{\\square}", com.example.ui.components.prepareKatexDisplayLatex("∛()", true))
        assertEquals("\\sqrt{\\square}", com.example.ui.components.prepareKatexDisplayLatex("\\sqrt{}", true))

        // Export readable math text conversion
        val exported = com.example.export.SolutionExporter.formatLatexForExport(
            "\\frac{2^{2} + \\sqrt{9}}{3} \\times \\sqrt[3]{27} \\le 10"
        )
        assertTrue(exported.contains("2²"))
        assertTrue(exported.contains("√(9)"))
        assertTrue(exported.contains("∛(27)"))
        assertTrue(exported.contains("≤ 10"))
    }

    @Test
    fun autoClosingParenthesesForRootsAndFunctionsWorkSmoothly() {
        // Root inserts balanced √() with cursor inside, so typing 5 shows √(5) not √(5
        var r = ScientificCalculatorState()
        r = ScientificCalculatorEngine.appendMathFunction(r, "√(")
        assertEquals("√()", r.displayText)
        assertEquals(2, r.selectionStart)
        r = ScientificCalculatorEngine.appendDigit(r, "5")
        assertEquals("√(5)", r.displayText)
        assertEquals(3, r.selectionStart)

        // Functions and '(' auto-pair and ')' steps out cleanly
        var expr = ScientificCalculatorState()
        expr = ScientificCalculatorEngine.appendOperator(expr, "(")
        assertEquals("()", expr.displayText)
        expr = ScientificCalculatorEngine.appendDigit(expr, "2")
        expr = ScientificCalculatorEngine.appendOperator(expr, "+")
        expr = ScientificCalculatorEngine.appendDigit(expr, "3")
        expr = ScientificCalculatorEngine.appendOperator(expr, ")")
        expr = ScientificCalculatorEngine.appendOperator(expr, "×")
        expr = ScientificCalculatorEngine.appendDigit(expr, "4")
        assertEquals("(2+3)×4", expr.displayText)
        val solved = ScientificCalculatorEngine.solveOperation(expr, AngleUnit.DEG)
        assertNull(solved.errorMessage)
        assertEquals("20", solved.displayText)

        // Sin + cos with balanced parentheses
        var trig = ScientificCalculatorState()
        trig = ScientificCalculatorEngine.appendMathFunction(trig, "sin(")
        trig = ScientificCalculatorEngine.appendDigit(trig, "3")
        trig = ScientificCalculatorEngine.appendDigit(trig, "0")
        trig = ScientificCalculatorEngine.appendOperator(trig, ")")
        trig = ScientificCalculatorEngine.appendOperator(trig, "+")
        trig = ScientificCalculatorEngine.appendMathFunction(trig, "cos(")
        trig = ScientificCalculatorEngine.appendDigit(trig, "6")
        trig = ScientificCalculatorEngine.appendDigit(trig, "0")
        assertEquals("sin(30)+cos(60)", trig.displayText)
        val trigSolved = ScientificCalculatorEngine.solveOperation(trig, AngleUnit.DEG)
        assertNull(trigSolved.errorMessage)
        assertEquals("1", trigSolved.displayText)
    }

    @Test
    fun equationEqualsBuildsEqualitiesLikeMinus5Equals7Times2AndSolvesCleanly() {
        var eq = ScientificCalculatorState()
        eq = ScientificCalculatorEngine.toggleSign(eq)
        eq = ScientificCalculatorEngine.appendDigit(eq, "5")
        eq = ScientificCalculatorEngine.appendEquationEquals(eq)
        eq = ScientificCalculatorEngine.appendDigit(eq, "7")
        eq = ScientificCalculatorEngine.appendOperator(eq, "×")
        eq = ScientificCalculatorEngine.appendDigit(eq, "2")
        assertEquals("-5=7×2", eq.displayText)

        // Duplicate '=' right after '=' is ignored
        val noDup = ScientificCalculatorEngine.appendEquationEquals(eq.copy(tokens = listOf("-", "5", "="), displayText = "-5="))
        assertEquals("-5=", noDup.displayText)

        val expr = ScientificCalculatorEngine.toStepByStepExpression(eq)
        assertEquals("-5=7*2", expr)
        val sol = MathEngine.solveLocalMathProblem(expr, angleUnit = AngleUnit.DEG)
        assertNotNull(sol)
        assertTrue(sol!!.decimalApproximation?.contains("-5 ≠ 14") == true)

        // Also verify middle dot '·' equality & single-variable linear product RHS (-5x = 7 · 2)
        val dotEq = MathEngine.solveLocalMathProblem("-5 = 7 · 2")
        assertNotNull(dotEq)
        assertTrue(dotEq!!.decimalApproximation?.contains("-5 ≠ 14") == true)

        val linProdEq = MathEngine.solveLocalMathProblem("-5x = 7 · 2")
        assertNotNull(linProdEq)
        assertEquals("-2.8", linProdEq!!.decimalApproximation)
    }

    @Test
    fun calculatorOnlyPowersModeShowsCompactPowerFormsAndContinuesCleanly() {
        // 5³ + 5³ = 2×5³ instead of 250 when Solo potencias is active
        var s = ScientificCalculatorState()
        s = ScientificCalculatorEngine.appendDigit(s, "5")
        s = ScientificCalculatorEngine.applyCube(s, AngleUnit.DEG)
        s = ScientificCalculatorEngine.appendOperator(s, "+")
        s = ScientificCalculatorEngine.appendDigit(s, "5")
        s = ScientificCalculatorEngine.applyCube(s, AngleUnit.DEG)
        assertEquals("5³+5³", s.displayText)

        val powerSolved = ScientificCalculatorEngine.solveOperation(s, AngleUnit.DEG, onlyPowers = true)
        assertNull(powerSolved.errorMessage)
        assertEquals("2×5³", powerSolved.displayText)
        assertTrue(powerSolved.justSolved)

        // Continuing arithmetic from power result ("2×5³" + 1 = 251)
        var cont = ScientificCalculatorEngine.appendOperator(powerSolved, "+")
        cont = ScientificCalculatorEngine.appendDigit(cont, "1")
        val contNormal = ScientificCalculatorEngine.solveOperation(cont, AngleUnit.DEG, onlyPowers = false)
        assertEquals("251", contNormal.displayText)

        // 2² + 2² = 2³
        var samePow = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
        samePow = ScientificCalculatorEngine.applySquare(samePow, AngleUnit.DEG)
        samePow = ScientificCalculatorEngine.appendOperator(samePow, "+")
        samePow = ScientificCalculatorEngine.appendDigit(samePow, "2")
        samePow = ScientificCalculatorEngine.applySquare(samePow, AngleUnit.DEG)
        val samePowRes = ScientificCalculatorEngine.solveOperation(samePow, AngleUnit.DEG, onlyPowers = true)
        assertEquals("2³", samePowRes.displayText)

        // (3+4)² = 7²
        var baseParen = ScientificCalculatorEngine.appendOperator(ScientificCalculatorState(), "(")
        baseParen = ScientificCalculatorEngine.appendDigit(baseParen, "3")
        baseParen = ScientificCalculatorEngine.appendOperator(baseParen, "+")
        baseParen = ScientificCalculatorEngine.appendDigit(baseParen, "4")
        baseParen = ScientificCalculatorEngine.appendOperator(baseParen, ")")
        baseParen = ScientificCalculatorEngine.applySquare(baseParen, AngleUnit.DEG)
        val baseParenRes = ScientificCalculatorEngine.solveOperation(baseParen, AngleUnit.DEG, onlyPowers = true)
        assertEquals("7²", baseParenRes.displayText)

        // Multi-digit superscript run like 2¹⁰ evaluates cleanly to 1024
        val multiSup = ScientificCalculatorEngine.updateFromEditedText(ScientificCalculatorState(), "2¹⁰", 3, 3)
        val multiSupNormal = ScientificCalculatorEngine.solveOperation(multiSup, AngleUnit.DEG, onlyPowers = false)
        assertEquals("1024", multiSupNormal.displayText)
    }

    @Test
    fun polynomialVariablesPowersAndSignToggleWorkCleanly() {
        // Polynomial: 2x²+3x-5=0 built with x and x²
        var poly = ScientificCalculatorState()
        poly = ScientificCalculatorEngine.appendDigit(poly, "2")
        poly = ScientificCalculatorEngine.appendVariable(poly, "x")
        poly = ScientificCalculatorEngine.applySquare(poly, AngleUnit.DEG)
        poly = ScientificCalculatorEngine.appendOperator(poly, "+")
        poly = ScientificCalculatorEngine.appendDigit(poly, "3")
        poly = ScientificCalculatorEngine.appendVariable(poly, "x")
        poly = ScientificCalculatorEngine.appendOperator(poly, "-")
        poly = ScientificCalculatorEngine.appendDigit(poly, "5")
        poly = ScientificCalculatorEngine.appendEquationEquals(poly)
        poly = ScientificCalculatorEngine.appendDigit(poly, "0")
        assertEquals("2x²+3x-5=0", poly.displayText)
        assertTrue(ScientificCalculatorEngine.containsUnknownVariable(poly.displayText))

        val polySol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(poly))
        assertNotNull(polySol)
        assertTrue(polySol!!.exactResultLatex.contains("1"))

        // Sign toggle on 2x^3 produces -2x^3 and toggles back
        var cubed = ScientificCalculatorState()
        cubed = ScientificCalculatorEngine.appendDigit(cubed, "2")
        cubed = ScientificCalculatorEngine.appendVariable(cubed, "x")
        cubed = ScientificCalculatorEngine.applyPower(cubed)
        cubed = ScientificCalculatorEngine.appendDigit(cubed, "3")
        assertEquals("2x^3", cubed.displayText)
        cubed = ScientificCalculatorEngine.toggleSign(cubed)
        assertEquals("-2x^3", cubed.displayText)
        cubed = ScientificCalculatorEngine.toggleSign(cubed)
        assertEquals("2x^3", cubed.displayText)

        // Variable y and containsUnknownVariable ignores exp(
        var withY = ScientificCalculatorEngine.appendVariable(ScientificCalculatorState(), "y")
        assertEquals("y", withY.displayText)
        assertTrue(ScientificCalculatorEngine.containsUnknownVariable("2y+1=5"))
        assertEquals(false, ScientificCalculatorEngine.containsUnknownVariable("exp(2)"))
    }

    @Test
    fun fractionsPreserveSlashSolveArithmeticAndFormatOnlyPowers() {
        var frac = ScientificCalculatorState()
        frac = ScientificCalculatorEngine.appendDigit(frac, "1")
        frac = ScientificCalculatorEngine.appendFraction(frac)
        frac = ScientificCalculatorEngine.appendDigit(frac, "2")
        frac = ScientificCalculatorEngine.appendOperator(frac, "+")
        frac = ScientificCalculatorEngine.appendDigit(frac, "3")
        frac = ScientificCalculatorEngine.appendFraction(frac)
        frac = ScientificCalculatorEngine.appendDigit(frac, "4")
        assertEquals("1/2+3/4", frac.displayText)

        // Edited text keeps '/' for fractions while '÷' remains '÷'
        val edited = ScientificCalculatorEngine.updateFromEditedText(ScientificCalculatorState(), "1/2+6÷2", 7, 7)
        assertEquals("1/2+6÷2", edited.displayText)

        val numeric = ScientificCalculatorEngine.solveOperation(frac, AngleUnit.DEG, onlyPowers = false)
        assertNull(numeric.errorMessage)
        assertEquals("1.25", numeric.displayText)

        val onlyPow = ScientificCalculatorEngine.solveOperation(frac, AngleUnit.DEG, onlyPowers = true)
        assertNull(onlyPow.errorMessage)
        assertEquals("(5¹/2²)", onlyPow.displayText)

        var contFrac = ScientificCalculatorEngine.appendOperator(onlyPow, "+")
        contFrac = ScientificCalculatorEngine.appendDigit(contFrac, "1")
        val contFracSolved = ScientificCalculatorEngine.solveOperation(contFrac, AngleUnit.DEG, onlyPowers = false)
        assertEquals("2.25", contFracSolved.displayText)

        val stepExpr = ScientificCalculatorEngine.toStepByStepExpression(frac)
        assertEquals("1/2+3/4", stepExpr)
        val stepSol = MathEngine.solveLocalMathProblem(stepExpr, angleUnit = AngleUnit.DEG)
        assertNotNull(stepSol)
        assertEquals("\\frac{5}{4}", stepSol!!.exactResultLatex)
    }

    @Test
    fun secondPageOperationsInequalitiesSystemsPercentAbsAndLog2WorkEndToEnd() {
        // 2x + 3 ≤ 11
        var ineq = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
        ineq = ScientificCalculatorEngine.appendVariable(ineq, "x")
        ineq = ScientificCalculatorEngine.appendOperator(ineq, "+")
        ineq = ScientificCalculatorEngine.appendDigit(ineq, "3")
        ineq = ScientificCalculatorEngine.appendComparisonOperator(ineq, "≤")
        ineq = ScientificCalculatorEngine.appendDigit(ineq, "1")
        ineq = ScientificCalculatorEngine.appendDigit(ineq, "1")
        assertEquals("2x+3≤11", ineq.displayText)
        val ineqSol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(ineq))
        assertNotNull(ineqSol)
        assertEquals("x \\le 4", ineqSol!!.exactResultLatex)

        // x + 2 > 5 and x - 1 < 4
        var gt = ScientificCalculatorEngine.appendVariable(ScientificCalculatorState(), "x")
        gt = ScientificCalculatorEngine.appendOperator(gt, "+")
        gt = ScientificCalculatorEngine.appendDigit(gt, "2")
        gt = ScientificCalculatorEngine.appendComparisonOperator(gt, ">")
        gt = ScientificCalculatorEngine.appendDigit(gt, "5")
        val gtSol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(gt))
        assertNotNull(gtSol)
        assertEquals("x > 3", gtSol!!.exactResultLatex)

        var lt = ScientificCalculatorEngine.appendVariable(ScientificCalculatorState(), "x")
        lt = ScientificCalculatorEngine.appendOperator(lt, "-")
        lt = ScientificCalculatorEngine.appendDigit(lt, "1")
        lt = ScientificCalculatorEngine.appendComparisonOperator(lt, "<")
        lt = ScientificCalculatorEngine.appendDigit(lt, "4")
        val ltSol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(lt))
        assertNotNull(ltSol)
        assertEquals("x < 5", ltSol!!.exactResultLatex)

        // 2x + 3 ≠ 9
        var neq = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
        neq = ScientificCalculatorEngine.appendVariable(neq, "x")
        neq = ScientificCalculatorEngine.appendOperator(neq, "+")
        neq = ScientificCalculatorEngine.appendDigit(neq, "3")
        neq = ScientificCalculatorEngine.appendComparisonOperator(neq, "≠")
        neq = ScientificCalculatorEngine.appendDigit(neq, "9")
        val neqSol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(neq))
        assertNotNull(neqSol)
        assertEquals("x \\neq 3", neqSol!!.exactResultLatex)

        // Constant ≠ verification: 5 ≠ 7
        val constNeq = MathEngine.solveLocalMathProblem("5 ≠ 7")
        assertNotNull(constNeq)
        assertEquals("Verdadera", constNeq!!.decimalApproximation)

        // 2x2 system using ';'
        var sys = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
        sys = ScientificCalculatorEngine.appendVariable(sys, "x")
        sys = ScientificCalculatorEngine.appendOperator(sys, "+")
        sys = ScientificCalculatorEngine.appendVariable(sys, "y")
        sys = ScientificCalculatorEngine.appendEquationEquals(sys)
        sys = ScientificCalculatorEngine.appendDigit(sys, "8")
        sys = ScientificCalculatorEngine.appendSemicolon(sys)
        sys = ScientificCalculatorEngine.appendVariable(sys, "x")
        sys = ScientificCalculatorEngine.appendOperator(sys, "-")
        sys = ScientificCalculatorEngine.appendVariable(sys, "y")
        sys = ScientificCalculatorEngine.appendEquationEquals(sys)
        sys = ScientificCalculatorEngine.appendDigit(sys, "1")
        assertEquals("2x+y=8;x-y=1", sys.displayText)
        val sysSol = MathEngine.solveLocalMathProblem(ScientificCalculatorEngine.toStepByStepExpression(sys))
        assertNotNull(sysSol)
        assertTrue(sysSol!!.exactResultLatex.contains("3"))
        assertTrue(sysSol.exactResultLatex.contains("2"))

        // Percent: 20% × 150 = 30
        var pct = ScientificCalculatorEngine.appendDigit(ScientificCalculatorState(), "2")
        pct = ScientificCalculatorEngine.appendDigit(pct, "0")
        pct = ScientificCalculatorEngine.applyPercent(pct)
        pct = ScientificCalculatorEngine.appendOperator(pct, "×")
        pct = ScientificCalculatorEngine.appendDigit(pct, "1")
        pct = ScientificCalculatorEngine.appendDigit(pct, "5")
        pct = ScientificCalculatorEngine.appendDigit(pct, "0")
        val pctSolved = ScientificCalculatorEngine.solveOperation(pct, AngleUnit.DEG)
        assertNull(pctSolved.errorMessage)
        assertEquals("30", pctSolved.displayText)

        // abs(-7) + log2(8) = 10
        var fn = ScientificCalculatorEngine.appendMathFunction(ScientificCalculatorState(), "abs(")
        fn = ScientificCalculatorEngine.toggleSign(fn)
        fn = ScientificCalculatorEngine.appendDigit(fn, "7")
        fn = ScientificCalculatorEngine.appendOperator(fn, ")")
        fn = ScientificCalculatorEngine.appendOperator(fn, "+")
        fn = ScientificCalculatorEngine.appendMathFunction(fn, "log2(")
        fn = ScientificCalculatorEngine.appendDigit(fn, "8")
        val fnSolved = ScientificCalculatorEngine.solveOperation(fn, AngleUnit.DEG)
        assertNull(fnSolved.errorMessage)
        assertEquals("10", fnSolved.displayText)

        // OfflineCalculator & MathEval edge cases: 5!(2), (10+10)%, 2¹⁰, 2⁻³
        val calc = OfflineCalculator()
        val factParen = calc.evaluate("5!(2)")
        assertTrue(factParen is OfflineCalculator.EvaluationResult.Success)
        assertEquals("240", (factParen as OfflineCalculator.EvaluationResult.Success).formatted)

        val parenPct = calc.evaluate("(10+10)% * 50")
        assertTrue(parenPct is OfflineCalculator.EvaluationResult.Success)
        assertEquals("10", (parenPct as OfflineCalculator.EvaluationResult.Success).formatted)

        val multiSup = calc.evaluate("2¹⁰")
        assertTrue(multiSup is OfflineCalculator.EvaluationResult.Success)
        assertEquals("1024", (multiSup as OfflineCalculator.EvaluationResult.Success).formatted)

        val negMultiSup = calc.evaluate("2⁻³")
        assertTrue(negMultiSup is OfflineCalculator.EvaluationResult.Success)
        assertEquals("0.125", (negMultiSup as OfflineCalculator.EvaluationResult.Success).formatted)

        val evalSup = MathEval.compileMathExpression("2¹⁰ + 2⁻²")
        assertNotNull(evalSup)
        assertEquals(1024.25, evalSup!!(0.0), 1e-9)
    }
}
