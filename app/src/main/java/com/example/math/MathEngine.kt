package com.example.math

import com.example.model.GraphFunction
import com.example.model.GraphPoint
import com.example.model.GraphSpec
import com.example.model.MathSolution
import com.example.model.MathStep
import com.example.model.PointKind
import com.example.model.QuickExample
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

object MathEngine {

    val QUICK_EXAMPLES = listOf(
        QuickExample(
            id = "fractions",
            label = "Suma de fracciones",
            expression = "3/4 + 5/6 - 1/12"
        ),
        QuickExample(
            id = "quadratic",
            label = "Ecuación cuadrática",
            expression = "2x^2 - 5x + 2 = 0"
        ),
        QuickExample(
            id = "system",
            label = "Sistema de ecuaciones",
            expression = "2x + y = 8; x - y = 1"
        ),
        QuickExample(
            id = "linear_paren",
            label = "Ecuación con paréntesis",
            expression = "2(x - 3) + 4 = 10"
        ),
        QuickExample(
            id = "inequality",
            label = "Desigualdad lineal",
            expression = "-2x + 6 <= 14"
        ),
        QuickExample(
            id = "derivative",
            label = "Derivada polinómica",
            expression = "derivada de 3x^3 - 4x^2 + 5x - 2"
        ),
        QuickExample(
            id = "powers",
            label = "Potencias (7²)",
            expression = "7^5 / 7^3"
        ),
        QuickExample(
            id = "radicals",
            label = "Raíz exacta",
            expression = "sqrt(50)"
        )
    )

    data class Fraction(val rawNum: Long, val rawDen: Long = 1L) {
        val num: Long
        val den: Long
        val gcdUsed: Long

        init {
            require(rawDen != 0L) { "Denominador cero" }
            val sign = if (rawDen < 0L) -1L else 1L
            val nSigned = rawNum * sign
            val dAbs = abs(rawDen)
            val g = gcd(abs(nSigned), dAbs)
            gcdUsed = if (nSigned == 0L) dAbs else g
            num = if (nSigned == 0L) 0L else nSigned / g
            den = if (nSigned == 0L) 1L else dAbs / g
        }

        operator fun plus(other: Fraction): Fraction =
            Fraction(num * other.den + other.num * den, den * other.den)

        operator fun minus(other: Fraction): Fraction =
            Fraction(num * other.den - other.num * den, den * other.den)

        operator fun times(other: Fraction): Fraction =
            Fraction(num * other.num, den * other.den)

        operator fun div(other: Fraction): Fraction {
            require(other.num != 0L) { "División por cero" }
            return Fraction(num * other.den, den * other.num)
        }

        operator fun unaryMinus(): Fraction = Fraction(-num, den)

        fun pow(exp: Int): Fraction {
            if (exp == 0) return Fraction(1, 1)
            val absExp = abs(exp)
            var res = Fraction(1, 1)
            repeat(absExp) { res *= this }
            return if (exp < 0) Fraction(res.den, res.num) else res
        }

        fun toDouble(): Double = num.toDouble() / den.toDouble()

        fun toLatex(): String {
            if (den == 1L) return num.toString()
            return if (num < 0) "-\\frac{${abs(num)}}{$den}" else "\\frac{$num}{$den}"
        }

        fun toPlain(): String = if (den == 1L) num.toString() else "$num/$den"
    }

    fun gcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0L) 1L else x
    }

    fun lcm(a: Long, b: Long): Long {
        val ax = abs(a)
        val by = abs(b)
        if (ax == 0L || by == 0L) return 0L
        return (ax / gcd(ax, by)) * by
    }

    fun formatDecimal(value: Double): String {
        if (!value.isFinite()) return ""
        val rounded = (value * 10000.0).roundToLong() / 10000.0
        if (abs(rounded - rounded.roundToLong()) < 1e-9) {
            return rounded.roundToLong().toString()
        }
        return rounded.toString()
    }

    fun formatRawPreviewLatex(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        return cleaned
            .replace(Regex("(\\d+)\\s*/\\s*(\\d+)"), "\\\\frac{$1}{$2}")
            .replace("*", " \\cdot ")
            .replace("sqrt(", "\\sqrt{")
            .let { str ->
                var s = str
                val open = Regex("\\\\sqrt\\{").findAll(s).count()
                if (open > 0) {
                    s = s.replace(Regex("\\\\sqrt\\{([^)]+)\\)"), "\\\\sqrt{$1}")
                }
                s
            }
            .replace("<=", "\\le ")
            .replace(">=", "\\ge ")
            .replace("!=", "\\neq ")
            .replace(";", "\\\\")
    }

    fun solveLocalMathProblem(
        rawInput: String,
        preferSymbolicForm: Boolean = true,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val input = rawInput.trim()
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("≤", "<=")
            .replace("≥", ">=")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("π", "pi")
            .replace(Regex("""√\s*\("""), "sqrt(")
            .replace(Regex("""√\s*(\d+(?:\.\d+)?)"""), "sqrt($1)")
        if (input.isEmpty()) return null

        // 1. Percentage problems (e.g., "25% de 240", "15% of 80")
        solvePercentage(input, onlyPowers)?.let { return it }

        // 2. Polynomial derivatives (e.g., "derivada de 3x^3 - 4x + 1", "d/dx (x^2 + 3x)")
        solveDerivative(input)?.let { return it }

        // 3. 2x2 Linear system separated by ; or newline (or comma with 2 equations)
        if (input.contains(";") || input.contains("\n") ||
            (input.count { it == '=' } == 2 && input.contains(","))
        ) {
            val parts = input.split(Regex("[;\\n,]+")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size == 2 && parts.all { it.contains("=") }) {
                solveLinearSystem2x2(parts[0], parts[1])?.let { return it }
            }
        }

        // 4. Function definition for analysis & graphing (y = ... or f(x) = ...)
        if (Regex("""^(y|f\s*\(\s*x\s*\))\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(input) &&
            !input.contains(";")
        ) {
            solveFunctionAnalysis(input)?.let { return it }
        }

        // 5. Linear inequalities (<, <=, >, >=)
        solveLinearInequality(input)?.let { return it }

        // 6. Single equation with '='
        if (input.contains("=") && !input.contains("<") && !input.contains(">")) {
            val sides = input.split("=")
            if (sides.size == 2) {
                val detectedVar = LocalEquationSolver.detectSingleUnknownVariable(input)
                if (detectedVar != null && !detectedVar.equals("x", ignoreCase = true)) {
                    val normLhs = LocalEquationSolver.replaceVariableName(sides[0], detectedVar, "x")
                    val normRhs = LocalEquationSolver.replaceVariableName(sides[1], detectedVar, "x")
                    val normInput = LocalEquationSolver.replaceVariableName(input, detectedVar, "x")
                    val solved = solveSingleVarQuadraticOrLinear(normLhs, normRhs, normInput)
                        ?: solveLinearWithParenthesesOrFractions(normLhs, normRhs, normInput)
                    if (solved != null) {
                        return restoreVariableInSolution(solved, originalInput = input, varName = detectedVar)
                    }
                    LocalEquationSolver.solveEquationLocal(normLhs, normRhs, input, detectedVar)?.let { return it }
                } else if (detectedVar.equals("x", ignoreCase = true) || (detectedVar == null && !input.contains("y", ignoreCase = true))) {
                    solveSingleVarQuadraticOrLinear(sides[0], sides[1], input)?.let { return it }
                    solveLinearWithParenthesesOrFractions(sides[0], sides[1], input)?.let { return it }
                    LocalEquationSolver.solveEquationLocal(sides[0], sides[1], input, "x")?.let { return it }
                }
            }
        }

        // 7. Symbolic expressions: powers, roots/radicals, pi/e constants, logs, notable trig, factorials, scientific AST
        if (!input.contains("=")) {
            SymbolicMathSolvers.solve(input, preferSymbolicForm, onlyPowers)?.let { return it }
            solveFractionArithmetic(input, onlyPowers)?.let { return it }
            solveGeneralArithmetic(input, preferSymbolicForm, onlyPowers)?.let { return it }
            LocalEquationSolver.solveScientificExpression(input, onlyPowers)?.let { return it }
        }

        return null
    }

    private fun restoreVariableInSolution(
        sol: MathSolution,
        originalInput: String,
        varName: String
    ): MathSolution {
        val v = varName
        return sol.copy(
            problemLatex = formatRawPreviewLatex(originalInput),
            exactResultLatex = LocalEquationSolver.replaceVariableName(sol.exactResultLatex, "x", v),
            decimalApproximation = sol.decimalApproximation?.let {
                LocalEquationSolver.replaceVariableName(it, "x", v)
            },
            steps = sol.steps.map { s ->
                s.copy(
                    title = LocalEquationSolver.replaceVariableName(s.title, "x", v),
                    ruleApplied = LocalEquationSolver.replaceVariableName(s.ruleApplied, "x", v),
                    explanation = LocalEquationSolver.replaceVariableName(s.explanation, "x", v),
                    mathLatex = LocalEquationSolver.replaceVariableName(s.mathLatex, "x", v)
                )
            }
        )
    }

    private fun solvePercentage(input: String, onlyPowers: Boolean = false): MathSolution? {
        val m = Regex("""^([+-]?\d+(?:\.\d+)?)\s*%\s*(?:de|of)\s*([+-]?\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE)
            .matchEntire(input) ?: return null
        val pct = m.groupValues[1].toDoubleOrNull() ?: return null
        val base = m.groupValues[2].toDoubleOrNull() ?: return null

        val pctFrac = toExactFractionOrDecimal(pct) ?: return null
        val baseFrac = toExactFractionOrDecimal(base) ?: return null
        val fracPct = pctFrac / Fraction(100, 1)
        val rawMultNum = fracPct.num * baseFrac.num
        val rawMultDen = fracPct.den * baseFrac.den
        val result = fracPct * baseFrac

        val pctStr = formatDecimal(pct)
        val baseStr = formatDecimal(base)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el porcentaje y la cantidad base",
                ruleApplied = "Planteamiento porcentual (p% de B)",
                explanation = "Reconocemos el porcentaje a calcular ($pctStr%) y la cantidad total base ($baseStr).",
                mathLatex = "$pctStr\\% \\text{ de } $baseStr"
            ),
            MathStep(
                stepNumber = 2,
                title = "Expresar el porcentaje como fracción sobre 100",
                ruleApplied = "Definición de porcentaje: p% = p/100",
                explanation = "Un porcentaje representa partes por cada cien unidades, por lo que escribimos $pctStr dividido entre 100.",
                mathLatex = "$pctStr\\% = \\frac{$pctStr}{100}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Simplificar la fracción del porcentaje",
                ruleApplied = if (fracPct.gcdUsed > 1L) "Simplificación por MCD = ${fracPct.gcdUsed}" else "Fracción irreducible",
                explanation = if (fracPct.gcdUsed > 1L) {
                    "Dividimos numerador y denominador entre ${fracPct.gcdUsed} antes de multiplicar."
                } else {
                    "La fracción ya no admite simplificación adicional."
                },
                mathLatex = "\\frac{$pctStr}{100} = ${fracPct.toLatex()}",
                simplificationNote = if (fracPct.gcdUsed > 1L) "Se dividió numerador y denominador entre ${fracPct.gcdUsed}." else null
            ),
            MathStep(
                stepNumber = 4,
                title = "Plantear y operar el producto con la base",
                ruleApplied = "Multiplicación de fracción por cantidad",
                explanation = "Multiplicamos la fracción simplificada ${fracPct.toPlain()} por $baseStr.",
                mathLatex = "${fracPct.toLatex()} \\times $baseStr = \\frac{$rawMultNum}{$rawMultDen}"
            ),
            MathStep(
                stepNumber = 5,
                title = "Simplificar al resultado exacto y verificar",
                ruleApplied = if (result.gcdUsed > 1L) "Reducción por MCD = ${result.gcdUsed}" else "Verificación del resultado exacto",
                explanation = "Reducimos la fracción a su mínima expresión para obtener el resultado definitivo.",
                mathLatex = "\\frac{$rawMultNum}{$rawMultDen} = ${result.toLatex()}",
                simplificationNote = if (result.gcdUsed > 1L) "Fracción simplificada por MCD = ${result.gcdUsed}." else null
            )
        )

        val powForm = SymbolicMathSolvers.toPowerFormLatex(result, forceSinglePrimeExp = onlyPowers)
        val finalSteps = if (onlyPowers && powForm != null) {
            steps + MathStep(
                stepNumber = 6,
                title = "Expresar el resultado en potencias",
                ruleApplied = "Modo solo potencias",
                explanation = "Descomponemos el resultado exacto en potencias primas sin mostrar el número desarrollado.",
                mathLatex = powForm
            )
        } else {
            steps
        }
        return MathSolution(
            id = "pct-${System.currentTimeMillis()}",
            title = "Cálculo exacto de porcentaje",
            topic = "Aritmética y Porcentajes",
            problemLatex = "$pctStr\\% \\text{ de } $baseStr",
            steps = finalSteps,
            exactResultLatex = if (onlyPowers && powForm != null) powForm else result.toLatex(),
            decimalApproximation = if (onlyPowers) null else formatDecimal(result.toDouble()),
            fullNumberLatex = if (onlyPowers) null else result.toLatex(),
            powerFormLatex = powForm,
            isOnlyPowersResult = onlyPowers
        )
    }

    private fun solveDerivative(input: String): MathSolution? {
        val cleaned = input
            .replace(Regex("""^(?:derivada\s+de|derivar|d/dx)\s*""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.length == input.trim().length) return null // Not explicitly a derivative request

        val expr = cleaned.removeSurrounding("(", ")").trim()
        val terms = parsePolynomialTerms(expr) ?: return null
        if (terms.isEmpty()) return null

        val derivTerms = terms.mapNotNull { (coef, exp) ->
            if (exp == 0) null else (coef * exp) to (exp - 1)
        }

        val origLatex = formatPolynomialLatex(terms)
        val splitDerivLatex = terms.joinToString(" + ") { (coef, exp) ->
            "\\frac{d}{dx}\\left(${formatPolynomialTermStandalone(coef, exp)}\\right)"
        }.replace("+ \\frac{d}{dx}\\left(-", "- \\frac{d}{dx}\\left(")
        val coeffAndExpSteps = terms.joinToString("\\\\ ") { (coef, exp) ->
            val termLatex = formatPolynomialTermStandalone(coef, exp)
            when (exp) {
                0 -> "\\text{Constante: } $termLatex \\to c = ${formatDecimal(coef)},\\ n = 0"
                1 -> "\\text{Término lineal: } $termLatex \\to c = ${formatDecimal(coef)},\\ n = 1"
                else -> "$termLatex \\to c = ${formatDecimal(coef)},\\ n = $exp"
            }
        }
        val powerFormulaLines = terms.joinToString("\\\\ ") { (coef, exp) ->
            val termLatex = formatPolynomialTermStandalone(coef, exp)
            when (exp) {
                0 -> "\\frac{d}{dx}($termLatex) = 0"
                1 -> "\\frac{d}{dx}($termLatex) = ${formatDecimal(coef)} \\cdot 1 \\cdot x^{0}"
                else -> "\\frac{d}{dx}($termLatex) = ${formatDecimal(coef)} \\cdot $exp x^{$exp - 1}"
            }
        }
        val simplifiedTermLines = terms.joinToString("\\\\ ") { (coef, exp) ->
            val termLatex = formatPolynomialTermStandalone(coef, exp)
            when (exp) {
                0 -> "\\frac{d}{dx}($termLatex) = 0"
                1 -> "\\frac{d}{dx}($termLatex) = ${formatDecimal(coef)}"
                else -> "\\frac{d}{dx}($termLatex) = ${formatPolynomialTermStandalone(coef * exp, exp - 1)}"
            }
        }
        val derivLatex = if (derivTerms.isEmpty()) "0" else formatPolynomialLatex(derivTerms)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la función polinómica a derivar",
                ruleApplied = "Notación diferencial f(x) → f'(x)",
                explanation = "Escribimos el operador derivada d/dx sobre el polinomio completo ordenado por grados.",
                mathLatex = "f(x) = $origLatex \\implies f'(x) = \\frac{d}{dx}\\left($origLatex\\right)"
            ),
            MathStep(
                stepNumber = 2,
                title = "Aplicar la linealidad de la derivada",
                ruleApplied = "Regla de la suma y resta: d/dx(u ± v) = u' ± v'",
                explanation = "Separamos la derivada del polinomio como la suma algebraica de las derivadas de cada término individual.",
                mathLatex = splitDerivLatex
            ),
            MathStep(
                stepNumber = 3,
                title = "Extraer coeficiente y exponente de cada término",
                ruleApplied = "Identificación de parámetros c y n en cxⁿ",
                explanation = "Reconocemos el coeficiente c y el exponente n en cada monomio antes de aplicar la fórmula.",
                mathLatex = coeffAndExpSteps
            ),
            MathStep(
                stepNumber = 4,
                title = "Aplicar la regla de la potencia en cada término",
                ruleApplied = "Regla de la potencia: d/dx(cxⁿ) = c·n·xⁿ⁻¹ y d/dx(k) = 0",
                explanation = "Bajamos cada exponente multiplicando al coeficiente y restamos 1 al exponente; toda constante se anula.",
                mathLatex = powerFormulaLines
            ),
            MathStep(
                stepNumber = 5,
                title = "Operar productos y exponentes intermedios",
                ruleApplied = "Simplificación algebraica término a término",
                explanation = "Calculamos los nuevos coeficientes y reducimos los exponentes resultantes en cada término.",
                mathLatex = simplifiedTermLines
            ),
            MathStep(
                stepNumber = 6,
                title = "Reunir los términos para expresar f'(x)",
                ruleApplied = "Forma polinómica final de la derivada",
                explanation = "Agrupamos todos los términos no nulos para obtener la función derivada completa.",
                mathLatex = "f'(x) = $derivLatex"
            )
        )

        val fExpr = formatPolynomialEvalExpr(terms)
        val dfExpr = if (derivTerms.isEmpty()) "0" else formatPolynomialEvalExpr(derivTerms)

        return MathSolution(
            id = "deriv-${System.currentTimeMillis()}",
            title = "Derivada de función polinómica",
            topic = "Cálculo Diferencial",
            problemLatex = "\\frac{d}{dx}($origLatex)",
            steps = steps,
            exactResultLatex = "f'(x) = $derivLatex",
            graphSpec = GraphSpec(
                xRange = -5.0 to 5.0,
                yRange = -8.0 to 8.0,
                functions = listOf(
                    GraphFunction(fExpr, "f(x) = $origLatex", "f(x)", "#0284C7"),
                    GraphFunction(dfExpr, "f'(x) = $derivLatex", "f'(x)", "#059669")
                ),
                points = emptyList()
            )
        )
    }

    private fun parsePolynomialTerms(expr: String): List<Pair<Double, Int>>? {
        val clean = expr.replace("\\s+".toRegex(), "")
        if (clean.isEmpty() || !Regex("""^[+\-0-9.xX^*]+$""").matches(clean)) return null
        val norm = if (clean.startsWith("+") || clean.startsWith("-")) clean else "+$clean"
        val termRegex = Regex("""([+-])([^+-]+)""")
        val grouped = linkedMapOf<Int, Double>()
        var len = 0
        for (m in termRegex.findAll(norm)) {
            len += m.value.length
            val sign = if (m.groupValues[1] == "-") -1.0 else 1.0
            val body = m.groupValues[2].lowercase().replace("*", "")
            val (coef, exp) = when {
                body.contains("x^") -> {
                    val idx = body.indexOf("x^")
                    val cStr = body.substring(0, idx)
                    val eStr = body.substring(idx + 2)
                    val c = if (cStr.isEmpty()) 1.0 else cStr.toDoubleOrNull() ?: return null
                    val e = eStr.toIntOrNull() ?: return null
                    (sign * c) to e
                }
                body.contains("x") -> {
                    val cStr = body.replace("x", "")
                    val c = if (cStr.isEmpty()) 1.0 else cStr.toDoubleOrNull() ?: return null
                    (sign * c) to 1
                }
                else -> {
                    val c = body.toDoubleOrNull() ?: return null
                    (sign * c) to 0
                }
            }
            grouped[exp] = (grouped[exp] ?: 0.0) + coef
        }
        if (len != norm.length) return null
        return grouped.entries
            .filter { abs(it.value) > 1e-9 }
            .sortedByDescending { it.key }
            .map { it.value to it.key }
    }

    private fun formatPolynomialTermStandalone(coef: Double, exp: Int): String {
        val absC = abs(coef)
        val sign = if (coef < 0) "-" else ""
        val cStr = if (exp > 0 && abs(absC - 1.0) < 1e-9) "" else formatDecimal(absC)
        return when (exp) {
            0 -> "$sign${formatDecimal(absC)}"
            1 -> "$sign${cStr}x"
            else -> "$sign${cStr}x^{$exp}"
        }
    }

    private fun formatPolynomialLatex(terms: List<Pair<Double, Int>>): String {
        return terms.mapIndexed { idx, (coef, exp) ->
            val absC = abs(coef)
            val sign = when {
                idx == 0 && coef < 0 -> "-"
                idx == 0 -> ""
                coef < 0 -> " - "
                else -> " + "
            }
            val cStr = if (exp > 0 && abs(absC - 1.0) < 1e-9) "" else formatDecimal(absC)
            val xPart = when (exp) {
                0 -> ""
                1 -> "x"
                else -> "x^{$exp}"
            }
            "$sign$cStr$xPart"
        }.joinToString("")
    }

    private fun formatPolynomialEvalExpr(terms: List<Pair<Double, Int>>): String {
        return terms.mapIndexed { idx, (coef, exp) ->
            val prefix = if (idx == 0) "" else " + "
            val body = when (exp) {
                0 -> "(${formatDecimal(coef)})"
                1 -> "(${formatDecimal(coef)})*x"
                else -> "(${formatDecimal(coef)})*x^$exp"
            }
            "$prefix$body"
        }.joinToString("")
    }

    private fun solveFunctionAnalysis(input: String): MathSolution? {
        val compiled = MathEval.compileMathExpression(input) ?: return null
        val rhs = input.replace(Regex("""^(y|f\s*\(\s*x\s*\))\s*=\s*""", RegexOption.IGNORE_CASE), "").trim()
        val y0 = compiled(0.0)
        val sampleXs = listOf(-2.0, -1.0, 0.0, 1.0, 2.0)
        val sampleRows = sampleXs.mapNotNull { x ->
            val y = compiled(x)
            if (y.isFinite()) x to y else null
        }

        // Approximate roots in [-10, 10] via sign changes
        val points = mutableListOf<GraphPoint>()
        if (y0.isFinite()) {
            points.add(GraphPoint(0.0, y0, "Corte Y (0, ${formatDecimal(y0)})", PointKind.Y_INTERCEPT))
        }
        var prevX = -10.0
        var prevY = compiled(prevX)
        for (idx in 1..400) {
            val x = -10.0 + idx * 0.05
            val y = compiled(x)
            if (prevY.isFinite() && y.isFinite()) {
                if (abs(y) < 1e-4) {
                    if (points.none { it.kind == PointKind.X_INTERCEPT && abs(it.x - x) < 0.2 }) {
                        points.add(GraphPoint(x, 0.0, "Raíz (${formatDecimal(x)}, 0)", PointKind.X_INTERCEPT))
                    }
                } else if (prevY * y < 0 && abs(y - prevY) < 20.0) {
                    val rootX = prevX - prevY * (x - prevX) / (y - prevY)
                    if (points.none { it.kind == PointKind.X_INTERCEPT && abs(it.x - rootX) < 0.2 }) {
                        points.add(GraphPoint(rootX, 0.0, "Raíz (${formatDecimal(rootX)}, 0)", PointKind.X_INTERCEPT))
                    }
                }
            }
            prevX = x
            prevY = y
        }

        val tableLatex = sampleRows.joinToString(",\\quad ") { (sx, sy) ->
            "f(${formatDecimal(sx)}) = ${formatDecimal(sy)}"
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la regla de correspondencia",
                ruleApplied = "Evaluación de función real f(x)",
                explanation = "Analizamos la expresión f(x) = $rhs para obtener su corte con el eje Y, sus valores en puntos clave y su gráfica.",
                mathLatex = "f(x) = ${formatRawPreviewLatex(rhs)}"
            ),
            MathStep(
                stepNumber = 2,
                title = "Calcular la intersección con el eje Y (x = 0)",
                ruleApplied = "Evaluación en x = 0",
                explanation = if (y0.isFinite()) {
                    "Al sustituir x = 0 obtenemos el punto de corte vertical (0, ${formatDecimal(y0)})."
                } else {
                    "La función presenta una restricción de dominio en x = 0."
                },
                mathLatex = if (y0.isFinite()) "f(0) = ${formatDecimal(y0)}" else "f(0) \\text{ indefinido}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Tabla de valores y raíces aproximadas",
                ruleApplied = "Tabulación en el plano cartesiano",
                explanation = "Evaluamos puntos representativos para trazar la curva en la pestaña Gráfica.",
                mathLatex = tableLatex.ifEmpty { "f(x) = ${formatRawPreviewLatex(rhs)}" }
            )
        )

        val yVals = sampleRows.map { it.second }.filter { abs(it) < 50 }
        val yMin = min(-5.0, (yVals.minOrNull() ?: -5.0) - 2.0)
        val yMax = max(5.0, (yVals.maxOrNull() ?: 5.0) + 2.0)

        return MathSolution(
            id = "fn-${System.currentTimeMillis()}",
            title = "Análisis y gráfica de función",
            topic = "Funciones y Gráficas",
            problemLatex = formatRawPreviewLatex(input),
            steps = steps,
            exactResultLatex = "f(x) = ${formatRawPreviewLatex(rhs)}",
            decimalApproximation = if (y0.isFinite()) "Corte Y: (0, ${formatDecimal(y0)})" else null,
            graphSpec = GraphSpec(
                xRange = -6.0 to 6.0,
                yRange = yMin to yMax,
                functions = listOf(
                    GraphFunction(
                        expr = rhs,
                        latex = "y = ${formatRawPreviewLatex(rhs)}",
                        label = "y = $rhs",
                        colorHex = "#0284C7"
                    )
                ),
                points = points.take(6)
            )
        )
    }

    private fun solveLinearInequality(input: String): MathSolution? {
        val op = when {
            input.contains("<=") -> "<="
            input.contains(">=") -> ">="
            input.contains("<") -> "<"
            input.contains(">") -> ">"
            else -> return null
        }
        val parts = input.split(op)
        if (parts.size != 2) return null

        val lhs = parseLinearExpr(parts[0]) ?: return null
        val rhs = parseLinearExpr(parts[1]) ?: return null

        val a = lhs.xCoef - rhs.xCoef
        val b = rhs.constTerm - lhs.constTerm
        if (a.num == 0L) return null

        val flipped = a.num < 0L
        val finalOp = if (!flipped) op else when (op) {
            "<" -> ">"
            "<=" -> ">="
            ">" -> "<"
            ">=" -> "<="
            else -> op
        }
        val solFrac = b / a

        val opLatex = when (op) {
            "<=" -> "\\le"
            ">=" -> "\\ge"
            else -> op
        }
        val finalOpLatex = when (finalOp) {
            "<=" -> "\\le"
            ">=" -> "\\ge"
            else -> finalOp
        }

        val step2RhsLatex = if (lhs.constTerm.num == 0L) {
            rhs.constTerm.toLatex()
        } else if (lhs.constTerm.num > 0L) {
            "${rhs.constTerm.toLatex()} - ${lhs.constTerm.toLatex()}"
        } else {
            "${rhs.constTerm.toLatex()} + ${(-lhs.constTerm).toLatex()}"
        }
        val step2LhsLatex = if (rhs.xCoef.num == 0L) {
            formatLinearCoeffLatex(lhs.xCoef, "x")
        } else if (rhs.xCoef.num > 0L) {
            "${formatLinearCoeffLatex(lhs.xCoef, "x")} - ${formatLinearCoeffLatex(rhs.xCoef, "x")}"
        } else {
            "${formatLinearCoeffLatex(lhs.xCoef, "x")} + ${formatLinearCoeffLatex(-rhs.xCoef, "x")}"
        }
        val intervalLatex = when (finalOp) {
            "<" -> "x \\in \\left(-\\infty, ${solFrac.toLatex()}\\right)"
            "<=" -> "x \\in \\left(-\\infty, ${solFrac.toLatex()}\\right]"
            ">" -> "x \\in \\left(${solFrac.toLatex()}, +\\infty\\right)"
            else -> "x \\in \\left[${solFrac.toLatex()}, +\\infty\\right)"
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar ambos miembros de la desigualdad",
                ruleApplied = "Análisis inicial de inecuación lineal",
                explanation = "Observamos los términos con x y las constantes en cada miembro de la desigualdad.",
                mathLatex = "${formatLinearSideLatex(lhs)} $opLatex ${formatLinearSideLatex(rhs)}"
            ),
            MathStep(
                stepNumber = 2,
                title = "Transponer incógnitas y términos independientes",
                ruleApplied = "Propiedad aditiva de las desigualdades",
                explanation = "Pasamos los términos en x al miembro izquierdo y las constantes al derecho cambiando su signo.",
                mathLatex = "$step2LhsLatex $opLatex $step2RhsLatex"
            ),
            MathStep(
                stepNumber = 3,
                title = "Reducir términos semejantes",
                ruleApplied = "Simplificación algebraica de cada miembro",
                explanation = "Operamos los coeficientes de x y las constantes para obtener la forma ax $op b.",
                mathLatex = "${formatLinearCoeffLatex(a, "x")} $opLatex ${b.toLatex()}"
            ),
            MathStep(
                stepNumber = 4,
                title = if (flipped) {
                    "Dividir entre ${a.toPlain()} e invertir la desigualdad"
                } else {
                    "Dividir ambos miembros entre ${a.toPlain()}"
                },
                ruleApplied = if (flipped) {
                    "Cambio de sentido al dividir por negativo"
                } else {
                    "Propiedad de monotonía (divisor positivo)"
                },
                explanation = if (flipped) {
                    "Como el coeficiente de x (${a.toPlain()}) es negativo, al dividir ambos lados se invierte obligatoriamente el signo de la desigualdad."
                } else {
                    "Dividimos ambos lados entre ${a.toPlain()} manteniendo exactamente el sentido de la desigualdad."
                },
                mathLatex = "x $finalOpLatex \\frac{${b.toLatex()}}{${a.toLatex()}}"
            ),
            MathStep(
                stepNumber = 5,
                title = "Simplificar a fracción irreducible",
                ruleApplied = if (solFrac.gcdUsed > 1L) "Simplificación por MCD = ${solFrac.gcdUsed}" else "Reducción de signos y MCD = 1",
                explanation = "Simplificamos los signos y dividimos numerador y denominador por su Máximo Común Divisor.",
                mathLatex = "x $finalOpLatex ${solFrac.toLatex()}",
                simplificationNote = if (solFrac.gcdUsed > 1L) {
                    "Se dividió numerador y denominador entre ${solFrac.gcdUsed}."
                } else null
            ),
            MathStep(
                stepNumber = 6,
                title = "Expresar el conjunto solución en intervalo",
                ruleApplied = "Notación de intervalo real",
                explanation = "Representamos todos los valores reales de x que satisfacen la desigualdad obtenida.",
                mathLatex = "$intervalLatex"
            )
        )

        return MathSolution(
            id = "ineq-${System.currentTimeMillis()}",
            title = "Resolución de desigualdad lineal",
            topic = "Álgebra y Desigualdades",
            problemLatex = formatRawPreviewLatex(input),
            steps = steps,
            exactResultLatex = "x $finalOpLatex ${solFrac.toLatex()}",
            decimalApproximation = "x ${finalOp.replace("<=", "≤").replace(">=", "≥")} ${formatDecimal(solFrac.toDouble())}"
        )
    }

    private data class LinearExpr(val xCoef: Fraction, val constTerm: Fraction) {
        operator fun plus(other: LinearExpr) = LinearExpr(xCoef + other.xCoef, constTerm + other.constTerm)
        operator fun minus(other: LinearExpr) = LinearExpr(xCoef - other.xCoef, constTerm - other.constTerm)
        operator fun unaryMinus() = LinearExpr(-xCoef, -constTerm)
        fun scale(f: Fraction) = LinearExpr(xCoef * f, constTerm * f)
    }

    private class LinearParser(private val tokens: List<String>) {
        var pos = 0

        fun peek() = tokens.getOrNull(pos)

        fun parseExpr(): LinearExpr? {
            var left = parseTerm() ?: return null
            while (peek() == "+" || peek() == "-") {
                val op = tokens[pos++]
                val right = parseTerm() ?: return null
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun parseTerm(): LinearExpr? {
            var left = parseFactor() ?: return null
            while (peek() == "*" || peek() == "/") {
                val op = tokens[pos++]
                val right = parseFactor() ?: return null
                if (op == "*") {
                    left = when {
                        left.xCoef.num == 0L -> right.scale(left.constTerm)
                        right.xCoef.num == 0L -> left.scale(right.constTerm)
                        else -> return null
                    }
                } else {
                    if (right.xCoef.num != 0L || right.constTerm.num == 0L) return null
                    left = LinearExpr(left.xCoef / right.constTerm, left.constTerm / right.constTerm)
                }
            }
            return left
        }

        private fun parseFactor(): LinearExpr? {
            val t = peek() ?: return null
            return when {
                t == "-" -> {
                    pos++
                    parseFactor()?.unaryMinus()
                }
                t == "+" -> {
                    pos++
                    parseFactor()
                }
                t == "(" -> {
                    pos++
                    val inner = parseExpr() ?: return null
                    if (peek() != ")") return null
                    pos++
                    inner
                }
                t.equals("x", ignoreCase = true) -> {
                    pos++
                    LinearExpr(Fraction(1, 1), Fraction(0, 1))
                }
                else -> {
                    val d = t.toDoubleOrNull() ?: return null
                    val f = toExactFractionOrDecimal(d) ?: return null
                    pos++
                    LinearExpr(Fraction(0, 1), f)
                }
            }
        }
    }

    private fun parseLinearExpr(raw: String): LinearExpr? {
        val tokens = tokenizeAlgebra(raw) ?: return null
        val parser = LinearParser(tokens)
        val res = parser.parseExpr() ?: return null
        return if (parser.pos == tokens.size) res else null
    }

    private fun tokenizeAlgebra(raw: String): List<String>? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        val rawTokens = mutableListOf<String>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    i++
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    rawTokens.add(s.substring(start, i))
                }
                c == 'x' || c == 'X' -> {
                    rawTokens.add("x")
                    i++
                }
                c in charArrayOf('+', '-', '*', '/', '(', ')') -> {
                    rawTokens.add(c.toString())
                    i++
                }
                else -> return null
            }
        }
        val out = mutableListOf<String>()
        for (idx in rawTokens.indices) {
            val cur = rawTokens[idx]
            if (idx > 0) {
                val prev = rawTokens[idx - 1]
                val prevVal = prev == ")" || prev == "x" || prev.toDoubleOrNull() != null
                val curVal = cur == "(" || cur == "x" || cur.toDoubleOrNull() != null
                if (prevVal && curVal) out.add("*")
            }
            out.add(cur)
        }
        return out
    }

    private fun formatLinearCoeffLatex(coef: Fraction, varName: String): String {
        return when {
            coef.num == 1L && coef.den == 1L -> varName
            coef.num == -1L && coef.den == 1L -> "-$varName"
            else -> "${coef.toLatex()}$varName"
        }
    }

    private fun solveLinearWithParenthesesOrFractions(
        lhsRaw: String,
        rhsRaw: String,
        originalInput: String
    ): MathSolution? {
        val lhs = parseLinearExpr(lhsRaw) ?: return null
        val rhs = parseLinearExpr(rhsRaw) ?: return null

        val a = lhs.xCoef - rhs.xCoef
        val b = rhs.constTerm - lhs.constTerm
        if (a.num == 0L) return null

        val solFrac = b / a
        val lhsCheck = lhs.xCoef * solFrac + lhs.constTerm
        val rhsCheck = rhs.xCoef * solFrac + rhs.constTerm
        val transpLhs = if (rhs.xCoef.num == 0L) {
            formatLinearCoeffLatex(lhs.xCoef, "x")
        } else if (rhs.xCoef.num > 0L) {
            "${formatLinearCoeffLatex(lhs.xCoef, "x")} - ${formatLinearCoeffLatex(rhs.xCoef, "x")}"
        } else {
            "${formatLinearCoeffLatex(lhs.xCoef, "x")} + ${formatLinearCoeffLatex(-rhs.xCoef, "x")}"
        }
        val transpRhs = if (lhs.constTerm.num == 0L) {
            rhs.constTerm.toLatex()
        } else if (lhs.constTerm.num > 0L) {
            "${rhs.constTerm.toLatex()} - ${lhs.constTerm.toLatex()}"
        } else {
            "${rhs.constTerm.toLatex()} + ${(-lhs.constTerm).toLatex()}"
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la ecuación lineal original",
                ruleApplied = "Planteamiento de la igualdad algebraica",
                explanation = "Analizamos la expresión para detectar paréntesis, multiplicaciones o fracciones antes de despejar x.",
                mathLatex = formatRawPreviewLatex(originalInput)
            ),
            MathStep(
                stepNumber = 2,
                title = "Desarrollar paréntesis y reducir cada miembro",
                ruleApplied = "Propiedad distributiva a(b + c) = ab + ac",
                explanation = "Expandimos los paréntesis y agrupamos coeficientes de x y constantes en cada lado de la igualdad.",
                mathLatex = "${formatLinearSideLatex(lhs)} = ${formatLinearSideLatex(rhs)}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Transponer incógnitas y constantes",
                ruleApplied = "Transposición de términos entre miembros",
                explanation = "Llevamos los términos con x al lado izquierdo y los términos independientes al derecho cambiando su signo.",
                mathLatex = "$transpLhs = $transpRhs"
            ),
            MathStep(
                stepNumber = 4,
                title = "Reducir términos semejantes",
                ruleApplied = "Suma y resta de coeficientes y constantes",
                explanation = "Operamos cada miembro hasta llegar a la ecuación reducida ax = b.",
                mathLatex = "${formatLinearCoeffLatex(a, "x")} = ${b.toLatex()}"
            ),
            MathStep(
                stepNumber = 5,
                title = "Despejar x y simplificar por MCD",
                ruleApplied = if (solFrac.gcdUsed > 1L) "Simplificación por MCD = ${solFrac.gcdUsed}" else "Propiedad uniforme de la división",
                explanation = "Dividimos ambos miembros entre ${a.toPlain()} para obtener la fracción irreducible.",
                mathLatex = "x = \\frac{${b.toLatex()}}{${a.toLatex()}} = ${solFrac.toLatex()}",
                simplificationNote = if (solFrac.gcdUsed > 1L) {
                    "Se dividió numerador y denominador entre ${solFrac.gcdUsed}."
                } else null
            ),
            MathStep(
                stepNumber = 6,
                title = "Comprobar la solución sustituyendo en la ecuación",
                ruleApplied = "Verificación de igualdad",
                explanation = "Sustituimos x = ${solFrac.toPlain()} en ambos miembros para confirmar que la igualdad se cumple.",
                mathLatex = "${lhsCheck.toLatex()} = ${rhsCheck.toLatex()}"
            )
        )

        val solVal = solFrac.toDouble()
        val cVal = (lhs.constTerm - rhs.constTerm).toDouble()
        val aVal = a.toDouble()
        val expr = "(${formatDecimal(aVal)})*x + (${formatDecimal(cVal)})"

        return MathSolution(
            id = "linp-${System.currentTimeMillis()}",
            title = "Resolución de ecuación lineal",
            topic = "Álgebra Lineal",
            problemLatex = formatRawPreviewLatex(originalInput),
            steps = steps,
            exactResultLatex = "x = ${solFrac.toLatex()}",
            decimalApproximation = formatDecimal(solVal),
            graphSpec = GraphSpec(
                xRange = min(-4.0, solVal - 4.0) to max(4.0, solVal + 4.0),
                yRange = min(-4.0, cVal - 3.0) to max(4.0, cVal + 3.0),
                functions = listOf(
                    GraphFunction(
                        expr = expr,
                        latex = "y = ${formatDecimal(aVal)}x + ${formatDecimal(cVal)}",
                        label = "y = ${formatDecimal(aVal)}x + ${formatDecimal(cVal)}",
                        colorHex = "#0284C7"
                    )
                ),
                points = listOf(
                    GraphPoint(solVal, 0.0, "Raíz (${formatDecimal(solVal)}, 0)", PointKind.X_INTERCEPT),
                    GraphPoint(0.0, cVal, "Corte Y (0, ${formatDecimal(cVal)})", PointKind.Y_INTERCEPT)
                )
            )
        )
    }

    private fun formatLinearSideLatex(expr: LinearExpr): String {
        val parts = mutableListOf<String>()
        if (expr.xCoef.num != 0L) {
            parts.add(formatLinearCoeffLatex(expr.xCoef, "x"))
        }
        if (expr.constTerm.num != 0L) {
            val c = expr.constTerm
            if (parts.isEmpty()) {
                parts.add(c.toLatex())
            } else if (c.num < 0L) {
                parts.add(" - ${(-c).toLatex()}")
            } else {
                parts.add(" + ${c.toLatex()}")
            }
        }
        return if (parts.isEmpty()) "0" else parts.joinToString("")
    }

    private fun solveGeneralArithmetic(
        raw: String,
        preferSymbolicForm: Boolean = true,
        onlyPowers: Boolean = false
    ): MathSolution? {
        return ArithmeticStepReducer.solve(raw, preferSymbolicForm, onlyPowers)
    }

    private fun solveFractionArithmetic(expr: String, onlyPowers: Boolean = false): MathSolution? {
        val normalized = expr.replace("\\frac", "")
        val tokenRegex = Regex("""^\s*([+-]?\s*\d+(?:\s*/\s*\d+)?)(\s*[+-]\s*\d+(?:\s*/\s*\d+)?)*\s*$""")
        if (!tokenRegex.matches(normalized)) return null

        val termMatches = Regex("""([+-]?)\s*(\d+)(?:\s*/\s*(\d+))?""").findAll(normalized).toList()
        if (termMatches.isEmpty()) return null

        data class RawTerm(val sign: Int, val num: Long, val den: Long)
        val terms = mutableListOf<RawTerm>()
        for (m in termMatches) {
            if (m.value.isBlank()) continue
            val sign = if (m.groupValues[1] == "-") -1 else 1
            val n = m.groupValues[2].toLongOrNull() ?: return null
            val d = m.groupValues[3].ifBlank { "1" }.toLongOrNull() ?: return null
            if (d == 0L) return null
            terms.add(RawTerm(sign, n, d))
        }
        if (terms.isEmpty()) return null

        val problemLatex = terms.mapIndexed { idx, t ->
            val frac = if (t.den == 1L) "${t.num}" else "\\frac{${t.num}}{${t.den}}"
            when {
                idx == 0 && t.sign < 0 -> "-$frac"
                idx == 0 -> frac
                t.sign < 0 -> " - $frac"
                else -> " + $frac"
            }
        }.joinToString("")

        var commonDen = 1L
        for (t in terms) {
            commonDen = lcm(commonDen, t.den)
        }

        val scaledNums = terms.map { t -> t.sign * t.num * (commonDen / t.den) }
        val sumNum = scaledNums.sum()

        val rawGcd = if (sumNum == 0L) commonDen else gcd(abs(sumNum), commonDen)
        val finalFrac = Fraction(sumNum, commonDen)

        val steps = mutableListOf<MathStep>()
        val densText = terms.map { it.den }.distinct().joinToString(", ")

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Calcular el Mínimo Común Múltiplo (MCM)",
                ruleApplied = "Denominador común para suma y resta",
                explanation = "Buscamos el menor múltiplo común de los denominadores ($densText) para expresar todas las fracciones con el mismo denominador: MCM = $commonDen.",
                mathLatex = "\\text{MCM}($densText) = $commonDen"
            )
        )

        val eqFracsLatex = terms.mapIndexed { idx, t ->
            val factor = commonDen / t.den
            val scaledAbs = abs(scaledNums[idx])
            val prefix = when {
                idx == 0 && t.sign < 0 -> "-"
                idx == 0 -> ""
                t.sign < 0 -> " - "
                else -> " + "
            }
            if (factor == 1L) {
                "$prefix\\frac{$scaledAbs}{$commonDen}"
            } else {
                "$prefix\\frac{${t.num} \\cdot $factor}{${t.den} \\cdot $factor}"
            }
        }.joinToString("")

        val eqResolvedLatex = scaledNums.mapIndexed { idx, v ->
            val prefix = when {
                idx == 0 && v < 0 -> "-"
                idx == 0 -> ""
                v < 0 -> " - "
                else -> " + "
            }
            "$prefix\\frac{${abs(v)}}{$commonDen}"
        }.joinToString("")

        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Convertir a fracciones equivalentes",
                ruleApplied = "Amplificación de fracciones",
                explanation = "Multiplicamos numerador y denominador de cada término para llevarlo al denominador común $commonDen.",
                mathLatex = "$eqFracsLatex = $eqResolvedLatex"
            )
        )

        val numeratorExpr = scaledNums.mapIndexed { idx, v ->
            when {
                idx == 0 -> v.toString()
                v < 0 -> " - ${abs(v)}"
                else -> " + $v"
            }
        }.joinToString("")

        steps.add(
            MathStep(
                stepNumber = 3,
                title = "Operar los numeradores manteniendo el denominador común",
                ruleApplied = "Suma y resta de fracciones homogéneas",
                explanation = "Con el mismo denominador, sumamos o restamos directamente los numeradores conservando el denominador común $commonDen.",
                mathLatex = "\\frac{$numeratorExpr}{$commonDen} = \\frac{$sumNum}{$commonDen}"
            )
        )

        val simpLatex = if (rawGcd > 1L) {
            "\\frac{$sumNum}{$commonDen} = \\frac{$sumNum \\div $rawGcd}{$commonDen \\div $rawGcd} = ${finalFrac.toLatex()}"
        } else {
            "\\text{MCD}(${abs(sumNum)}, $commonDen) = 1 \\implies ${finalFrac.toLatex()}"
        }
        val simpNote = if (rawGcd > 1L) {
            "Se dividió numerador y denominador entre $rawGcd."
        } else {
            "La fracción ya es irreducible (MCD = 1)."
        }

        steps.add(
            MathStep(
                stepNumber = 4,
                title = "Simplificar a fracción irreducible",
                ruleApplied = "Máximo Común Divisor (MCD = $rawGcd)",
                explanation = if (rawGcd > 1L) {
                    "Calculamos MCD(${abs(sumNum)}, $commonDen) = $rawGcd y dividimos numerador y denominador entre $rawGcd para obtener la fracción irreducible."
                } else {
                    "Comprobamos que MCD(${abs(sumNum)}, $commonDen) = 1, por lo que la fracción ya está en su mínima expresión."
                },
                mathLatex = simpLatex,
                simplificationNote = simpNote
            )
        )

        val powForm = SymbolicMathSolvers.toPowerFormLatex(finalFrac, forceSinglePrimeExp = onlyPowers)
        if (onlyPowers && powForm != null) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Expresar el resultado en potencias",
                    ruleApplied = "Modo solo potencias",
                    explanation = "Descomponemos la fracción irreducible en potencias sin mostrar el valor numérico expandido.",
                    mathLatex = powForm
                )
            )
        }

        return MathSolution(
            id = "frac-${System.currentTimeMillis()}",
            title = "Operación exacta con fracciones",
            topic = "Aritmética y Fracciones",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = if (onlyPowers && powForm != null) powForm else finalFrac.toLatex(),
            decimalApproximation = if (onlyPowers) null else formatDecimal(finalFrac.toDouble()),
            fullNumberLatex = if (onlyPowers) null else finalFrac.toLatex(),
            powerFormLatex = powForm,
            isOnlyPowersResult = onlyPowers,
            graphSpec = null
        )
    }

    private fun parsePolyCoefficients(side: String): Triple<Double, Double, Double>? {
        val clean = side.replace("\\s+".toRegex(), "")
        if (clean.isEmpty()) return null
        if (!Regex("""^[+\-0-9.xX^*]+$""").matches(clean)) return null

        val norm = if (clean.startsWith("+") || clean.startsWith("-")) clean else "+$clean"
        val termRegex = Regex("""([+-])([^+-]+)""")
        var a = 0.0
        var b = 0.0
        var c = 0.0
        var matchedLength = 0

        for (m in termRegex.findAll(norm)) {
            matchedLength += m.value.length
            val sign = if (m.groupValues[1] == "-") -1.0 else 1.0
            val body = m.groupValues[2].lowercase().replace("*", "")
            when {
                body.contains("x^2") -> {
                    val coefStr = body.replace("x^2", "")
                    val coef = if (coefStr.isEmpty()) 1.0 else coefStr.toDoubleOrNull() ?: return null
                    a += sign * coef
                }
                body.contains("x") && !body.contains("^") -> {
                    val coefStr = body.replace("x", "")
                    val coef = if (coefStr.isEmpty()) 1.0 else coefStr.toDoubleOrNull() ?: return null
                    b += sign * coef
                }
                !body.contains("x") -> {
                    val v = body.toDoubleOrNull() ?: return null
                    c += sign * v
                }
                else -> return null
            }
        }
        if (matchedLength != norm.length) return null
        return Triple(a, b, c)
    }

    private fun formatTermLatex(coef: Double, varPart: String, isFirst: Boolean): String {
        if (abs(coef) < 1e-9) return ""
        val sign = if (coef < 0) "-" else if (!isFirst) "+" else ""
        val absC = abs(coef)
        val cText = when {
            varPart.isNotEmpty() && abs(absC - 1.0) < 1e-9 -> ""
            else -> formatDecimal(absC)
        }
        val spacer = if (!isFirst && sign.isNotEmpty()) " $sign " else sign
        return "$spacer$cText$varPart"
    }

    private fun toExactFractionOrDecimal(value: Double): Fraction? {
        for (den in 1L..1000L) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den.toDouble()) < 1e-9) {
                return Fraction(num, den)
            }
        }
        return null
    }

    private fun solveSingleVarQuadraticOrLinear(
        lhsRaw: String,
        rhsRaw: String,
        originalInput: String
    ): MathSolution? {
        val lhs = parsePolyCoefficients(lhsRaw) ?: return null
        val rhs = parsePolyCoefficients(rhsRaw) ?: return null

        val a = lhs.first - rhs.first
        val b = lhs.second - rhs.second
        val c = lhs.third - rhs.third

        val problemLatex = originalInput.trim()

        if (abs(a) < 1e-9) {
            if (abs(b) < 1e-9) return null
            val solVal = -c / b
            val bFrac = toExactFractionOrDecimal(b)
            val cFrac = toExactFractionOrDecimal(-c)
            val solFrac = if (bFrac != null && cFrac != null) cFrac / bFrac else toExactFractionOrDecimal(solVal)

            val bStr = formatDecimal(b)
            val negCStr = formatDecimal(-c)
            val transpX = if (abs(rhs.second) < 1e-9) {
                "${formatDecimal(lhs.second)}x"
            } else if (rhs.second > 0) {
                "${formatDecimal(lhs.second)}x - ${formatDecimal(rhs.second)}x"
            } else {
                "${formatDecimal(lhs.second)}x + ${formatDecimal(-rhs.second)}x"
            }
            val transpC = if (abs(lhs.third) < 1e-9) {
                formatDecimal(rhs.third)
            } else if (lhs.third > 0) {
                "${formatDecimal(rhs.third)} - ${formatDecimal(lhs.third)}"
            } else {
                "${formatDecimal(rhs.third)} + ${formatDecimal(-lhs.third)}"
            }
            val checkLhs = lhs.second * solVal + lhs.third
            val checkRhs = rhs.second * solVal + rhs.third

            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar la ecuación lineal de primer grado",
                    ruleApplied = "Forma general ax + b = cx + d",
                    explanation = "Analizamos los términos con x y las constantes en ambos miembros de la igualdad.",
                    mathLatex = formatRawPreviewLatex(originalInput)
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Transponer incógnitas y constantes",
                    ruleApplied = "Transposición de términos",
                    explanation = "Reorganizamos la ecuación pasando los términos con x al lado izquierdo y las constantes al derecho.",
                    mathLatex = "$transpX = $transpC"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Reducir términos semejantes",
                    ruleApplied = "Agrupación de coeficientes y constantes",
                    explanation = "Sumamos y restamos los términos semejantes para obtener la forma simple bx = c.",
                    mathLatex = "${bStr}x = $negCStr"
                ),
                MathStep(
                    stepNumber = 4,
                    title = "Despejar la incógnita x dividiendo entre $bStr",
                    ruleApplied = "Propiedad uniforme de la división",
                    explanation = "Dividimos ambos miembros entre $bStr para dejar aislada la variable x.",
                    mathLatex = "x = \\frac{$negCStr}{$bStr}"
                ),
                MathStep(
                    stepNumber = 5,
                    title = "Simplificar a su forma irreducible",
                    ruleApplied = if (solFrac != null && solFrac.gcdUsed > 1L) {
                        "Simplificación por MCD = ${solFrac.gcdUsed}"
                    } else {
                        "Expresión exacta irreducible"
                    },
                    explanation = "Reducimos la fracción dividiendo numerador y denominador por su Máximo Común Divisor.",
                    mathLatex = if (solFrac != null) {
                        "x = \\frac{$negCStr}{$bStr} = ${solFrac.toLatex()}"
                    } else {
                        "x = \\frac{$negCStr}{$bStr} \\approx ${formatDecimal(solVal)}"
                    },
                    simplificationNote = if (solFrac != null && solFrac.gcdUsed > 1L) {
                        "Se dividió numerador y denominador entre ${solFrac.gcdUsed}."
                    } else null
                ),
                MathStep(
                    stepNumber = 6,
                    title = "Comprobar la solución obtenida",
                    ruleApplied = "Sustitución en la ecuación original",
                    explanation = "Reemplazamos x = ${solFrac?.toPlain() ?: formatDecimal(solVal)} para verificar que ambos lados coinciden.",
                    mathLatex = "${formatDecimal(checkLhs)} = ${formatDecimal(checkRhs)}"
                )
            )

            val expr = "${formatDecimal(b)}*x + ${formatDecimal(c)}"
            val graph = GraphSpec(
                xRange = min(-4.0, solVal - 4.0) to max(4.0, solVal + 4.0),
                yRange = min(-4.0, c - 3.0) to max(4.0, c + 3.0),
                functions = listOf(
                    GraphFunction(
                        expr = expr,
                        latex = "y = ${formatDecimal(b)}x + ${formatDecimal(c)}",
                        label = "y = ${formatDecimal(b)}x + ${formatDecimal(c)}",
                        colorHex = "#0284C7"
                    )
                ),
                points = listOf(
                    GraphPoint(solVal, 0.0, "Raíz (${formatDecimal(solVal)}, 0)", PointKind.X_INTERCEPT),
                    GraphPoint(0.0, c, "Corte Y (0, ${formatDecimal(c)})", PointKind.Y_INTERCEPT)
                )
            )

            return MathSolution(
                id = "lin-${System.currentTimeMillis()}",
                title = "Resolución de ecuación lineal",
                topic = "Álgebra Lineal",
                problemLatex = problemLatex,
                steps = steps,
                exactResultLatex = "x = ${solFrac?.toLatex() ?: formatDecimal(solVal)}",
                decimalApproximation = formatDecimal(solVal),
                graphSpec = graph
            )
        }

        val disc = b * b - 4.0 * a * c
        val aStr = formatDecimal(a)
        val bStr = formatDecimal(b)
        val cStr = formatDecimal(c)

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Identificar los coeficientes de la ecuación cuadrática",
                ruleApplied = "Forma estándar ax² + bx + c = 0",
                explanation = "Comparamos la ecuación con la forma general para extraer los coeficientes a = $aStr, b = $bStr y c = $cStr.",
                mathLatex = "a = $aStr,\\quad b = $bStr,\\quad c = $cStr"
            )
        )

        val discDesc = when {
            disc > 1e-9 -> "Como Δ = ${formatDecimal(disc)} > 0, existen dos soluciones reales distintas."
            abs(disc) <= 1e-9 -> "Como Δ = 0, existe una única solución real doble."
            else -> "Como Δ = ${formatDecimal(disc)} < 0, no existen soluciones reales (son complejas conjugadas)."
        }

        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Calcular el discriminante (Δ)",
                ruleApplied = "Discriminante Δ = b² − 4ac",
                explanation = "Sustituimos en Δ = b² − 4ac. $discDesc",
                mathLatex = "\\Delta = ($bStr)^2 - 4($aStr)($cStr) = ${formatDecimal(b * b)} - ${formatDecimal(4 * a * c)} = ${formatDecimal(disc)}"
            )
        )

        val vertexX = -b / (2.0 * a)
        val vertexY = a * vertexX * vertexX + b * vertexX + c
        val parabolaExpr = "$aStr*x^2 + ($bStr)*x + ($cStr)"
        val parabolaLatex = buildString {
            append("y = ")
            append(formatTermLatex(a, "x^2", true))
            append(formatTermLatex(b, "x", false))
            append(formatTermLatex(c, "", false))
        }

        val points = mutableListOf(
            GraphPoint(
                vertexX,
                vertexY,
                "Vértice (${formatDecimal(vertexX)}, ${formatDecimal(vertexY)})",
                PointKind.VERTEX
            ),
            GraphPoint(
                0.0,
                c,
                "Corte Y (0, $cStr)",
                PointKind.Y_INTERCEPT
            )
        )

        val exactResultLatex: String
        val decimalApprox: String?

        if (disc < -1e-9) {
            val realPart = -b / (2.0 * a)
            val imagPart = sqrt(-disc) / (2.0 * a)
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Aplicar la fórmula cuadrática en los complejos",
                    ruleApplied = "Fórmula general con Δ < 0",
                    explanation = "La raíz de un número negativo introduce la unidad imaginaria i = √(-1).",
                    mathLatex = "x = \\frac{-($bStr) \\pm \\sqrt{${formatDecimal(disc)}}}{2($aStr)} = ${formatDecimal(realPart)} \\pm ${formatDecimal(imagPart)}i"
                )
            )
            exactResultLatex = "x = ${formatDecimal(realPart)} \\pm ${formatDecimal(imagPart)}i"
            decimalApprox = null
        } else if (abs(disc) <= 1e-9) {
            val r = -b / (2.0 * a)
            val rFrac = toExactFractionOrDecimal(r)
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Aplicar la fórmula cuadrática general",
                    ruleApplied = "Fórmula general (raíz doble)",
                    explanation = "Como Δ = 0, el término ±√Δ se anula y ambas raíces coinciden.",
                    mathLatex = "x = \\frac{-($bStr)}{2($aStr)} = ${rFrac?.toLatex() ?: formatDecimal(r)}",
                    simplificationNote = if (rFrac != null && rFrac.gcdUsed > 1L) {
                        "Se dividió numerador y denominador entre ${rFrac.gcdUsed}."
                    } else null
                )
            )
            points.add(GraphPoint(r, 0.0, "Raíz doble (${formatDecimal(r)}, 0)", PointKind.X_INTERCEPT))
            exactResultLatex = "x = ${rFrac?.toLatex() ?: formatDecimal(r)}"
            decimalApprox = formatDecimal(r)
        } else {
            val sqrtDisc = sqrt(disc)
            val isPerfectSquare = abs(sqrtDisc - sqrtDisc.roundToLong()) < 1e-9
            val negB = -b
            val twoA = 2.0 * a

            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Aplicar la fórmula cuadrática general",
                    ruleApplied = "Fórmula general de Bhaskara",
                    explanation = "Reemplazamos a, b y √Δ = ${formatDecimal(sqrtDisc)} en la fórmula general.",
                    mathLatex = "x = \\frac{-($bStr) \\pm \\sqrt{${formatDecimal(disc)}}}{2($aStr)} = \\frac{${formatDecimal(negB)} \\pm ${formatDecimal(sqrtDisc)}}{${formatDecimal(twoA)}}"
                )
            )

            val x1 = (negB + sqrtDisc) / twoA
            val x2 = (negB - sqrtDisc) / twoA
            val f1 = toExactFractionOrDecimal(x1)
            val f2 = toExactFractionOrDecimal(x2)

            if (isPerfectSquare && f1 != null && f2 != null) {
                val num1 = (negB + sqrtDisc).roundToLong()
                val num2 = (negB - sqrtDisc).roundToLong()
                val denLong = twoA.roundToLong()
                val g1 = if (num1 == 0L) denLong else gcd(abs(num1), abs(denLong))
                val g2 = if (num2 == 0L) denLong else gcd(abs(num2), abs(denLong))

                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Calcular y simplificar las dos raíces",
                        ruleApplied = "Separación de signos y simplificación por MCD",
                        explanation = "Calculamos x₁ sumando y x₂ restando, simplificando cada fracción hasta su forma irreducible.",
                        mathLatex = "x_1 = \\frac{$num1}{$denLong} = ${f1.toLatex()},\\qquad x_2 = \\frac{$num2}{$denLong} = ${f2.toLatex()}",
                        simplificationNote = "Simplificado por MCD ($g1 y $g2 respectivamente)."
                    )
                )
                exactResultLatex = "x_1 = ${f1.toLatex()},\\quad x_2 = ${f2.toLatex()}"
            } else {
                val discInt = disc.roundToLong()
                val isIntAll = abs(disc - discInt) < 1e-9 &&
                    abs(negB - negB.roundToLong()) < 1e-9 &&
                    abs(twoA - twoA.roundToLong()) < 1e-9 &&
                    discInt > 0L

                val simplifiedRadicalLatex = if (isIntAll) {
                    val (outR, inR) = SymbolicMathSolvers.simplifySquareRoot(discInt)
                    val bInt = negB.roundToLong()
                    val denInt = twoA.roundToLong()
                    val g = gcd(gcd(abs(bInt), abs(outR)), abs(denInt))
                    val bSim = bInt / g
                    val outSim = outR / g
                    val denSim = denInt / g
                    val radPart = SymbolicMathSolvers.formatRadicalLatex(outSim, inR)
                    val numExpr = if (bSim == 0L) "\\pm $radPart" else "$bSim \\pm $radPart"
                    if (denSim == 1L) numExpr else "\\frac{$numExpr}{$denSim}"
                } else {
                    "\\frac{${formatDecimal(negB)} \\pm \\sqrt{${formatDecimal(disc)}}}{${formatDecimal(twoA)}}"
                }

                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Simplificar radicales exactos antes del valor decimal",
                        ruleApplied = "Extracción de factores del radical y aproximación de ramas",
                        explanation = "Simplificamos la raíz cuadrada a su forma exacta y calculamos los valores decimales x₁ y x₂.",
                        mathLatex = "x = $simplifiedRadicalLatex \\implies x_1 \\approx ${formatDecimal(x1)},\\quad x_2 \\approx ${formatDecimal(x2)}"
                    )
                )
                exactResultLatex = "x = $simplifiedRadicalLatex"
            }

            decimalApprox = "x₁ ≈ ${formatDecimal(x1)}, x₂ ≈ ${formatDecimal(x2)}"
            points.add(GraphPoint(x1, 0.0, "x₁ (${formatDecimal(x1)}, 0)", PointKind.X_INTERCEPT))
            points.add(GraphPoint(x2, 0.0, "x₂ (${formatDecimal(x2)}, 0)", PointKind.X_INTERCEPT))
        }

        val allXs = points.map { it.x } + listOf(0.0)
        val allYs = points.map { it.y } + listOf(0.0)
        val xMin = (allXs.min() - 3.0)
        val xMax = (allXs.max() + 3.0)
        val yMin = (allYs.min() - 3.0)
        val yMax = (allYs.max() + 3.0)

        return MathSolution(
            id = "quad-${System.currentTimeMillis()}",
            title = "Resolución de ecuación cuadrática",
            topic = "Álgebra y Funciones",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = exactResultLatex,
            decimalApproximation = decimalApprox,
            graphSpec = GraphSpec(
                xRange = xMin to xMax,
                yRange = yMin to yMax,
                functions = listOf(
                    GraphFunction(
                        expr = parabolaExpr,
                        latex = parabolaLatex,
                        label = parabolaLatex,
                        colorHex = "#0284C7"
                    )
                ),
                points = points
            )
        )
    }

    private fun parseLinear2VarEquation(eq: String): Triple<Double, Double, Double>? {
        val sides = eq.split("=")
        if (sides.size != 2) return null

        fun parseSide(side: String): Triple<Double, Double, Double>? {
            val clean = side.replace("\\s+".toRegex(), "")
            if (clean.isEmpty() || !Regex("""^[+\-0-9.xyXY*]+$""").matches(clean)) return null
            val norm = if (clean.startsWith("+") || clean.startsWith("-")) clean else "+$clean"
            val termRegex = Regex("""([+-])([^+-]+)""")
            var cx = 0.0
            var cy = 0.0
            var c = 0.0
            var len = 0
            for (m in termRegex.findAll(norm)) {
                len += m.value.length
                val sign = if (m.groupValues[1] == "-") -1.0 else 1.0
                val body = m.groupValues[2].lowercase().replace("*", "")
                when {
                    body.contains("x") && !body.contains("y") -> {
                        val s = body.replace("x", "")
                        val v = if (s.isEmpty()) 1.0 else s.toDoubleOrNull() ?: return null
                        cx += sign * v
                    }
                    body.contains("y") && !body.contains("x") -> {
                        val s = body.replace("y", "")
                        val v = if (s.isEmpty()) 1.0 else s.toDoubleOrNull() ?: return null
                        cy += sign * v
                    }
                    !body.contains("x") && !body.contains("y") -> {
                        val v = body.toDoubleOrNull() ?: return null
                        c += sign * v
                    }
                    else -> return null
                }
            }
            if (len != norm.length) return null
            return Triple(cx, cy, c)
        }

        val l = parseSide(sides[0]) ?: return null
        val r = parseSide(sides[1]) ?: return null
        val a = l.first - r.first
        val b = l.second - r.second
        val c = r.third - l.third
        return Triple(a, b, c)
    }

    private fun solveLinearSystem2x2(eq1: String, eq2: String): MathSolution? {
        val (a1, b1, c1) = parseLinear2VarEquation(eq1) ?: return null
        val (a2, b2, c2) = parseLinear2VarEquation(eq2) ?: return null

        val det = a1 * b2 - a2 * b1
        if (abs(det) < 1e-9) return null

        val xVal = (c1 * b2 - c2 * b1) / det
        val yVal = (a1 * c2 - a2 * c1) / det

        val xFrac = toExactFractionOrDecimal(xVal)
        val yFrac = toExactFractionOrDecimal(yVal)

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Escribir el sistema en forma estándar",
                ruleApplied = "Sistema lineal 2×2: ax + by = c",
                explanation = "Ordenamos ambas ecuaciones con las variables x e y en el miembro izquierdo y las constantes en el derecho.",
                mathLatex = "\\text{(1) } ${eq1.trim()} \\\\\\ \\text{(2) } ${eq2.trim()}"
            )
        )

        val mult1 = b2
        val mult2 = -b1
        val combinedACoef = a1 * mult1 + a2 * mult2
        val combinedConst = c1 * mult1 + c2 * mult2

        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Eliminar la variable y mediante reducción",
                ruleApplied = "Método de eliminación (suma y resta)",
                explanation = "Multiplicamos la ecuación (1) por ${formatDecimal(mult1)} y la ecuación (2) por ${formatDecimal(mult2)} y sumamos término a término para eliminar y.",
                mathLatex = "${formatDecimal(combinedACoef)}x = ${formatDecimal(combinedConst)}"
            )
        )

        val xGcd = xFrac?.gcdUsed ?: 1L
        steps.add(
            MathStep(
                stepNumber = 3,
                title = "Despejar x y simplificar la fracción",
                ruleApplied = if (xGcd > 1L) "Simplificación por MCD = $xGcd" else "Despeje exacto",
                explanation = "Dividimos entre ${formatDecimal(combinedACoef)} para obtener x en forma irreducible.",
                mathLatex = if (xFrac != null) {
                    "x = \\frac{${formatDecimal(combinedConst)}}{${formatDecimal(combinedACoef)}} = ${xFrac.toLatex()}"
                } else {
                    "x = ${formatDecimal(xVal)}"
                },
                simplificationNote = if (xGcd > 1L) "Se dividió numerador y denominador entre $xGcd." else null
            )
        )

        val yGcd = yFrac?.gcdUsed ?: 1L
        steps.add(
            MathStep(
                stepNumber = 4,
                title = "Sustituir x en la primera ecuación para hallar y",
                ruleApplied = "Sustitución regresiva",
                explanation = "Reemplazamos x = ${xFrac?.toPlain() ?: formatDecimal(xVal)} en la primera ecuación (${eq1.trim()}) para despejar y en su forma exacta irreducible.",
                mathLatex = "y = ${yFrac?.toLatex() ?: formatDecimal(yVal)}",
                simplificationNote = if (yGcd > 1L) "Se dividió numerador y denominador entre $yGcd." else null
            )
        )

        val functions = mutableListOf<GraphFunction>()
        if (abs(b1) > 1e-9) {
            functions.add(
                GraphFunction(
                    expr = "(${formatDecimal(c1)} - (${formatDecimal(a1)})*x) / (${formatDecimal(b1)})",
                    latex = eq1.trim(),
                    label = eq1.trim(),
                    colorHex = "#0284C7"
                )
            )
        }
        if (abs(b2) > 1e-9) {
            functions.add(
                GraphFunction(
                    expr = "(${formatDecimal(c2)} - (${formatDecimal(a2)})*x) / (${formatDecimal(b2)})",
                    latex = eq2.trim(),
                    label = eq2.trim(),
                    colorHex = "#059669"
                )
            )
        }

        val graph = GraphSpec(
            xRange = (xVal - 5.0) to (xVal + 5.0),
            yRange = (yVal - 5.0) to (yVal + 5.0),
            functions = functions,
            points = listOf(
                GraphPoint(
                    xVal,
                    yVal,
                    "Intersección (${formatDecimal(xVal)}, ${formatDecimal(yVal)})",
                    PointKind.INTERSECTION
                )
            )
        )

        val exactResult = "x = ${xFrac?.toLatex() ?: formatDecimal(xVal)},\\quad y = ${yFrac?.toLatex() ?: formatDecimal(yVal)}"
        val decimalApprox = if (xFrac?.den != 1L || yFrac?.den != 1L) {
            "x ≈ ${formatDecimal(xVal)}, y ≈ ${formatDecimal(yVal)}"
        } else null

        return MathSolution(
            id = "sys-${System.currentTimeMillis()}",
            title = "Sistema de ecuaciones lineales 2×2",
            topic = "Álgebra Lineal y Gráficas",
            problemLatex = "${eq1.trim()} \\\\\\ ${eq2.trim()}",
            steps = steps,
            exactResultLatex = exactResult,
            decimalApproximation = decimalApprox,
            graphSpec = graph
        )
    }
}
