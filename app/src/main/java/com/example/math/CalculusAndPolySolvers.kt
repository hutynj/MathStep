package com.example.math

import com.example.model.GraphFunction
import com.example.model.GraphPoint
import com.example.model.GraphSpec
import com.example.model.MathSolution
import com.example.model.MathStep
import com.example.model.PointKind
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic offline solvers for:
 * 1. Indefinite & definite polynomial integrals (power rule + Barrow's theorem).
 * 2. Polynomial factorization over ℚ using Common Factor + Rational Root Theorem (Ruffini).
 */
object CalculusAndPolySolvers {

    private data class FracPolyTerm(val coef: MathEngine.Fraction, val exp: Int)

    private val DEF_BOUNDS_FIRST_REGEX = Regex(
        """^(?:integral\s+de|integrar)\s+([+-]?(?:\d+(?:\.\d+)?(?:\s*/\s*\d+)?))\s+(?:a|hasta)\s+([+-]?(?:\d+(?:\.\d+)?(?:\s*/\s*\d+)?))\s+de\s+(.+?)(?:\s*dx)?$""",
        RegexOption.IGNORE_CASE
    )
    private val DEF_POLY_FIRST_REGEX = Regex(
        """^(?:integral\s+de|integrar|∫)\s+(.+?)(?:\s*dx)?\s+(?:entre|desde)\s+([+-]?(?:\d+(?:\.\d+)?(?:\s*/\s*\d+)?))\s+(?:y|hasta|a)\s+([+-]?(?:\d+(?:\.\d+)?(?:\s*/\s*\d+)?))$""",
        RegexOption.IGNORE_CASE
    )
    private val INDEF_INT_REGEX = Regex(
        """^(?:integral\s+de|integrar|int|∫)\s*(.+?)(?:\s*dx)?$""",
        RegexOption.IGNORE_CASE
    )
    private val FACTOR_CMD_REGEX = Regex(
        """^(?:factorizar|factoriza|factorizaci[oó]n|ruffini)\s*(?:de|:)?\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_EQ_ZERO_REGEX = Regex("""=\s*0\s*$""")

    fun solveIntegral(rawInput: String): MathSolution? {
        val trimmed = rawInput.trim()

        // 1. Definite integral: "integral de a a b de poly"
        val defBoundsFirst = DEF_BOUNDS_FIRST_REGEX.matchEntire(trimmed)

        // 2. Definite integral: "integral de poly entre a y b" / "integral de poly desde a hasta b"
        val defPolyFirst = DEF_POLY_FIRST_REGEX.matchEntire(trimmed)

        if (defBoundsFirst != null) {
            val aStr = defBoundsFirst.groupValues[1].trim()
            val bStr = defBoundsFirst.groupValues[2].trim()
            val expr = defBoundsFirst.groupValues[3].trim()
            return solveDefinitePolyIntegral(expr, aStr, bStr)
        }
        if (defPolyFirst != null) {
            val expr = defPolyFirst.groupValues[1].trim()
            val aStr = defPolyFirst.groupValues[2].trim()
            val bStr = defPolyFirst.groupValues[3].trim()
            return solveDefinitePolyIntegral(expr, aStr, bStr)
        }

        // 3. Indefinite integral: "integral de ...", "integrar ...", "∫ ... dx"
        val indefMatch = INDEF_INT_REGEX.matchEntire(trimmed) ?: return null

        val expr = indefMatch.groupValues[1]
            .trim()
            .removeSurrounding("(", ")")
            .trim()
        val terms = MathEngine.parsePolynomialTerms(expr) ?: return null
        if (terms.isEmpty()) return null

        val fracTerms = terms.mapNotNull { (c, e) ->
            MathEngine.toExactFractionOrDecimal(c)?.let { FracPolyTerm(it, e) }
        }
        if (fracTerms.size != terms.size) return null

        val antiTerms = fracTerms.map { t ->
            FracPolyTerm(t.coef / MathEngine.Fraction((t.exp + 1).toLong(), 1L), t.exp + 1)
        }

        val origLatex = MathEngine.formatPolynomialLatex(terms)
        val splitIntLatex = terms.joinToString(" + ") { (coef, exp) ->
            "\\int ${MathEngine.formatPolynomialTermStandalone(coef, exp)}\\,dx"
        }.replace("+ \\int -", "- \\int ")

        val ruleLines = fracTerms.joinToString("\\\\ ") { t ->
            val termLatex = MathEngine.formatPolynomialTermStandalone(t.coef.toDouble(), t.exp)
            val newExp = t.exp + 1
            if (t.exp == 0) {
                "\\int $termLatex\\,dx = ${t.coef.toLatex()}x"
            } else {
                "\\int $termLatex\\,dx = \\frac{${t.coef.toLatex()}}{$newExp}x^{$newExp}"
            }
        }

        val antiLatex = formatFracPolyLatex(antiTerms)
        val fEval = MathEngine.formatPolynomialEvalExpr(terms)
        val antiEval = formatFracPolyEvalExpr(antiTerms)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el integrando polinómico",
                ruleApplied = "Integral indefinida ∫ f(x) dx",
                explanation = "Reconocemos la función polinómica a integrar respecto a la variable x.",
                mathLatex = "\\int \\left($origLatex\\right)\\,dx"
            ),
            MathStep(
                stepNumber = 2,
                title = "Aplicar la linealidad de la integral",
                ruleApplied = "∫(u ± v)dx = ∫u dx ± ∫v dx",
                explanation = "Separamos la integral del polinomio en la suma algebraica de las integrales de cada término.",
                mathLatex = splitIntLatex
            ),
            MathStep(
                stepNumber = 3,
                title = "Aplicar la regla de la potencia para integrales",
                ruleApplied = "∫ c·xⁿ dx = c·xⁿ⁺¹ / (n + 1)",
                explanation = "Sumamos 1 al exponente de cada término y dividimos su coeficiente entre el nuevo exponente.",
                mathLatex = ruleLines
            ),
            MathStep(
                stepNumber = 4,
                title = "Simplificar los coeficientes fraccionarios",
                ruleApplied = "Reducción de fracciones por MCD",
                explanation = "Reducimos cada coeficiente resultante a su fracción irreducible.",
                mathLatex = "F(x) = $antiLatex"
            ),
            MathStep(
                stepNumber = 5,
                title = "Añadir la constante de integración (+ C)",
                ruleApplied = "Familia de primitivas (C ∈ ℝ)",
                explanation = "Como la derivada de cualquier constante es cero, sumamos C para representar todas las primitivas.",
                mathLatex = "\\int \\left($origLatex\\right)\\,dx = $antiLatex + C"
            ),
            MathStep(
                stepNumber = 6,
                title = "Verificar derivando la primitiva F(x)",
                ruleApplied = "Comprobación: d/dx [F(x) + C] = f(x)",
                explanation = "Derivando término a término F(x) recuperamos exactamente el polinomio original f(x).",
                mathLatex = "\\frac{d}{dx}\\left($antiLatex + C\\right) = $origLatex"
            )
        )

        return MathSolution(
            id = "int-${System.currentTimeMillis()}",
            title = "Integral indefinida de polinomio",
            topic = "Cálculo Integral",
            problemLatex = "\\int \\left($origLatex\\right)\\,dx",
            steps = steps,
            exactResultLatex = "$antiLatex + C",
            graphSpec = GraphSpec(
                xRange = -4.0 to 4.0,
                yRange = -8.0 to 8.0,
                functions = listOf(
                    GraphFunction(fEval, "f(x) = $origLatex", "f(x)", "#0284C7"),
                    GraphFunction(antiEval, "F(x) = $antiLatex", "F(x)", "#059669")
                ),
                points = emptyList()
            )
        )
    }

    private fun solveDefinitePolyIntegral(
        rawExpr: String,
        aStr: String,
        bStr: String
    ): MathSolution? {
        val expr = rawExpr.trim().removeSurrounding("(", ")").trim()
        val terms = MathEngine.parsePolynomialTerms(expr) ?: return null
        if (terms.isEmpty()) return null

        val fracTerms = terms.mapNotNull { (c, e) ->
            MathEngine.toExactFractionOrDecimal(c)?.let { FracPolyTerm(it, e) }
        }
        if (fracTerms.size != terms.size) return null

        val aDouble = MathEval.compileMathExpression(aStr)?.invoke(0.0) ?: return null
        val bDouble = MathEval.compileMathExpression(bStr)?.invoke(0.0) ?: return null
        val aFrac = MathEngine.toExactFractionOrDecimal(aDouble) ?: return null
        val bFrac = MathEngine.toExactFractionOrDecimal(bDouble) ?: return null

        val antiTerms = fracTerms.map { t ->
            FracPolyTerm(t.coef / MathEngine.Fraction((t.exp + 1).toLong(), 1L), t.exp + 1)
        }

        val fb = evalFracPoly(antiTerms, bFrac)
        val fa = evalFracPoly(antiTerms, aFrac)
        val resFrac = fb - fa
        val resDouble = resFrac.toDouble()

        val origLatex = MathEngine.formatPolynomialLatex(terms)
        val antiLatex = formatFracPolyLatex(antiTerms)
        val aLatex = aFrac.toLatex()
        val bLatex = bFrac.toLatex()

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el integrando y los límites [$aStr, $bStr]",
                ruleApplied = "Integral definida ∫ₐᵇ f(x) dx",
                explanation = "Identificamos el polinomio f(x) y los límites inferior ($aStr) y superior ($bStr).",
                mathLatex = "\\int_{$aLatex}^{$bLatex} \\left($origLatex\\right)\\,dx"
            ),
            MathStep(
                stepNumber = 2,
                title = "Calcular la función primitiva F(x)",
                ruleApplied = "Regla de la potencia: ∫ c·xⁿ dx = c·xⁿ⁺¹/(n + 1)",
                explanation = "Integramos cada monomio del polinomio y simplificamos sus coeficientes.",
                mathLatex = "F(x) = $antiLatex"
            ),
            MathStep(
                stepNumber = 3,
                title = "Evaluar F(x) en el límite superior x = $bStr",
                ruleApplied = "Sustitución F(b)",
                explanation = "Sustituimos x = ${bFrac.toPlain()} en la primitiva F(x).",
                mathLatex = "F($bLatex) = ${fb.toLatex()}"
            ),
            MathStep(
                stepNumber = 4,
                title = "Evaluar F(x) en el límite inferior x = $aStr",
                ruleApplied = "Sustitución F(a)",
                explanation = "Sustituimos x = ${aFrac.toPlain()} en la primitiva F(x).",
                mathLatex = "F($aLatex) = ${fa.toLatex()}"
            ),
            MathStep(
                stepNumber = 5,
                title = "Aplicar la regla de Barrow: F(b) − F(a)",
                ruleApplied = "Teorema Fundamental del Cálculo",
                explanation = "Restamos los valores obtenidos en los límites superior e inferior.",
                mathLatex = "\\left[${antiLatex}\\right]_{$aLatex}^{$bLatex} = ${fb.toLatex()} - (${fa.toLatex()}) = ${resFrac.toLatex()}"
            ),
            MathStep(
                stepNumber = 6,
                title = "Confirmar el valor exacto y decimal",
                ruleApplied = "Área neta bajo la curva f(x) en [$aStr, $bStr]",
                explanation = "Simplificamos la fracción resultante por MCD (${resFrac.gcdUsed}) y calculamos su equivalente decimal.",
                mathLatex = "\\int_{$aLatex}^{$bLatex} \\left($origLatex\\right)\\,dx = ${resFrac.toLatex()} \\approx ${MathEngine.formatDecimal(resDouble)}"
            )
        )

        val fEval = MathEngine.formatPolynomialEvalExpr(terms)
        val fFn = MathEval.compileMathExpression(fEval)
        val faY = fFn?.invoke(aDouble)?.takeIf { it.isFinite() } ?: 0.0
        val fbY = fFn?.invoke(bDouble)?.takeIf { it.isFinite() } ?: 0.0
        val xLo = min(aDouble, bDouble) - 2.0
        val xHi = max(aDouble, bDouble) + 2.0
        val yMin = min(-3.0, min(faY, fbY) - 2.0)
        val yMax = max(3.0, max(faY, fbY) + 2.0)

        return MathSolution(
            id = "defint-${System.currentTimeMillis()}",
            title = "Integral definida (Regla de Barrow)",
            topic = "Cálculo Integral",
            problemLatex = "\\int_{$aLatex}^{$bLatex} \\left($origLatex\\right)\\,dx",
            steps = steps,
            exactResultLatex = resFrac.toLatex(),
            decimalApproximation = MathEngine.formatDecimal(resDouble),
            fullNumberLatex = resFrac.toLatex(),
            graphSpec = GraphSpec(
                xRange = xLo to xHi,
                yRange = yMin to yMax,
                functions = listOf(
                    GraphFunction(fEval, "f(x) = $origLatex", "f(x)", "#0284C7")
                ),
                points = listOf(
                    GraphPoint(aDouble, faY, "a = $aStr", PointKind.OTHER),
                    GraphPoint(bDouble, fbY, "b = $bStr", PointKind.OTHER)
                )
            )
        )
    }

    fun solvePolynomialFactorization(rawInput: String): MathSolution? {
        val m = FACTOR_CMD_REGEX.matchEntire(rawInput.trim()) ?: return null

        var body = m.groupValues[1].trim()
        body = body.replace(TRAILING_EQ_ZERO_REGEX, "").trim()
            .removeSurrounding("(", ")")
            .trim()
        val terms = MathEngine.parsePolynomialTerms(body) ?: return null
        val maxDeg = terms.maxOfOrNull { it.second } ?: return null
        if (maxDeg < 2) return null

        val fracTerms = terms.mapNotNull { (c, e) ->
            MathEngine.toExactFractionOrDecimal(c)?.let { FracPolyTerm(it, e) }
        }
        if (fracTerms.size != terms.size) return null

        // Clear rational denominators so we work on exact Long integers
        var commonDen = 1L
        fracTerms.forEach { commonDen = MathEngine.lcm(commonDen, it.coef.den) }

        val intCoeffsDesc = LongArray(maxDeg + 1)
        for (t in fracTerms) {
            val idx = maxDeg - t.exp
            val scaled = t.coef * MathEngine.Fraction(commonDen, 1L)
            if (scaled.den != 1L) return null
            intCoeffsDesc[idx] += scaled.num
        }

        // Factor out x^minPow if trailing coefficients are zero
        var xPowerFactor = 0
        var lastNonZero = maxDeg
        while (lastNonZero > 0 && intCoeffsDesc[lastNonZero] == 0L) {
            xPowerFactor++
            lastNonZero--
        }
        var current = intCoeffsDesc.copyOfRange(0, lastNonZero + 1).toMutableList()
        if (current.isEmpty()) return null

        // Factor out common integer GCD and keep leading coefficient positive
        var gcdAll = 0L
        current.forEach { gcdAll = if (gcdAll == 0L) abs(it) else MathEngine.gcd(gcdAll, abs(it)) }
        if (gcdAll == 0L) return null
        val leadSign = if (current[0] < 0L) -1L else 1L
        val numContent = leadSign * gcdAll
        current = current.map { it / numContent }.toMutableList()

        val reducedBeforeRuffini = current.toList()
        val extractedRoots = mutableListOf<MathEngine.Fraction>()
        val ruffiniTrace = mutableListOf<String>()

        while (current.size - 1 >= 1) {
            val root = findRationalRoot(current) ?: break
            val q = root.den
            val p = root.num
            // Synthetic division by (x - p/q), then divide quotient by q so integer coefficients stay clean
            val next = mutableListOf<Long>()
            var acc = current[0]
            next.add(acc)
            for (i in 1 until current.size) {
                val mult = try {
                    Math.multiplyExact(acc, p)
                } catch (_: ArithmeticException) {
                    Long.MIN_VALUE
                }
                if (mult == Long.MIN_VALUE || mult % q != 0L) {
                    acc = Long.MIN_VALUE
                    break
                }
                acc = try {
                    Math.addExact(current[i], mult / q)
                } catch (_: ArithmeticException) {
                    Long.MIN_VALUE
                }
                if (acc == Long.MIN_VALUE) break
                if (i < current.size - 1) next.add(acc)
            }
            if (acc != 0L) break

            // Divide integer quotient by q to correspond to factor (q x - p)
            if (next.any { it % q != 0L }) break
            val divided = next.map { it / q }.toMutableList()
            extractedRoots.add(root)
            ruffiniTrace.add(
                "r = ${root.toLatex()} \\implies (${formatLinearFactorLatex(q, p)}) \\text{ con cociente } ${formatLongPolyLatex(divided)}"
            )
            current = divided
        }

        val hasResidualFactor = current.size > 1
        val residualGcd = if (hasResidualFactor) {
            var g = 0L
            current.forEach { g = if (g == 0L) abs(it) else MathEngine.gcd(g, abs(it)) }
            g.coerceAtLeast(1L)
        } else 1L
        val finalResidual = if (hasResidualFactor && residualGcd > 1L) {
            current.map { it / residualGcd }
        } else {
            current.toList()
        }
        val extraScale = (if (hasResidualFactor) residualGcd else 1L) * numContent

        val overallScalar = MathEngine.Fraction(extraScale, commonDen)
        val factorParts = mutableListOf<String>()

        if (!(overallScalar.num == 1L && overallScalar.den == 1L)) {
            if (overallScalar.num == -1L && overallScalar.den == 1L) {
                factorParts.add("-")
            } else {
                factorParts.add(overallScalar.toLatex())
            }
        }
        when (xPowerFactor) {
            1 -> factorParts.add("x")
            in 2..100 -> factorParts.add("x^{$xPowerFactor}")
        }
        // Group duplicate linear roots nicely or list in order
        val groupedRoots = linkedMapOf<MathEngine.Fraction, Int>()
        extractedRoots.forEach { r -> groupedRoots[r] = (groupedRoots[r] ?: 0) + 1 }
        for ((r, mult) in groupedRoots) {
            val baseF = "(${formatLinearFactorLatex(r.den, r.num)})"
            factorParts.add(if (mult == 1) baseF else "$baseF^{$mult}")
        }
        if (hasResidualFactor && !(finalResidual.size == 1 && finalResidual[0] == 1L)) {
            factorParts.add("(${formatLongPolyLatex(finalResidual)})")
        }

        if (xPowerFactor == 0 && extractedRoots.isEmpty() && overallScalar.num == 1L && overallScalar.den == 1L) {
            // Truly irreducible over Q (or no rational roots) — still give clear feedback
            val origLatex = MathEngine.formatPolynomialLatex(terms)
            return MathSolution(
                id = "poly-irred-${System.currentTimeMillis()}",
                title = "Análisis de factorización polinómica",
                topic = "Álgebra y Polinomios",
                problemLatex = origLatex,
                steps = listOf(
                    MathStep(1, "Identificar el polinomio", "Grado $maxDeg", "Analizamos los coeficientes del polinomio.", origLatex),
                    MathStep(2, "Probar candidatos racionales (Teorema de Gauss)", "Posibles raíces p/q", "Divisores del término independiente entre divisores del coeficiente principal.", "\\text{Sin raíces racionales en } \\mathbb{Q}"),
                    MathStep(3, "Concluir irreducibilidad racional", "Factorización en ℚ", "El polinomio no admite factores lineales con coeficientes racionales.", origLatex)
                ),
                exactResultLatex = origLatex,
                simplificationNoteIfNeeded = null
            )
        }

        val factoredLatex = factorParts.joinToString("").let { s ->
            if (s.isEmpty()) "1" else s
        }
        val origLatex = MathEngine.formatPolynomialLatex(terms)
        val realRoots = buildList {
            if (xPowerFactor > 0) add(0.0)
            extractedRoots.forEach { r ->
                val v = r.toDouble()
                if (none { abs(it - v) < 1e-9 }) add(v)
            }
        }.sorted()

        val rootsSummaryLatex = if (realRoots.isEmpty()) {
            "\\text{Sin raíces racionales simples}"
        } else {
            realRoots.joinToString(",\\quad ") { r ->
                "x = ${MathEngine.toExactFractionOrDecimal(r)?.toLatex() ?: MathEngine.formatDecimal(r)}"
            }
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el polinomio de grado $maxDeg",
                ruleApplied = "Ordenación descendente de potencias",
                explanation = "Partimos del polinomio completo ordenado de mayor a menor exponente.",
                mathLatex = "P(x) = $origLatex"
            ),
            MathStep(
                stepNumber = 2,
                title = if (xPowerFactor > 0 || abs(overallScalar.toDouble() - 1.0) > 1e-9) {
                    "Extraer factor común numérico y en x"
                } else {
                    "Buscar divisores candidatos p/q"
                },
                ruleApplied = if (xPowerFactor > 0) "Extracción de factor común" else "Teorema de la raíz racional (Gauss)",
                explanation = if (xPowerFactor > 0) {
                    val xLabel = if (xPowerFactor == 1) "x" else "x^$xPowerFactor"
                    "Extraemos el factor común $xLabel antes de aplicar Ruffini al polinomio reducido."
                } else {
                    "Las posibles raíces racionales son cocientes p/q donde p divide al término independiente y q al coeficiente principal."
                },
                mathLatex = run {
                    val step2Scalar = MathEngine.Fraction(numContent, commonDen)
                    val scalarStr = when {
                        step2Scalar.num == 1L && step2Scalar.den == 1L -> ""
                        step2Scalar.num == -1L && step2Scalar.den == 1L -> "-"
                        else -> step2Scalar.toLatex()
                    }
                    val xLatex = when (xPowerFactor) {
                        0 -> ""
                        1 -> "x"
                        else -> "x^{$xPowerFactor}"
                    }
                    if (scalarStr.isNotEmpty() || xPowerFactor > 0) {
                        "$scalarStr$xLatex\\left(${formatLongPolyLatex(reducedBeforeRuffini)}\\right)"
                    } else {
                        "P(x) = $origLatex"
                    }
                }
            ),
            MathStep(
                stepNumber = 3,
                title = "Aplicar la regla de Ruffini (división sintética)",
                ruleApplied = "Evaluación sucesiva de raíces P(r) = 0",
                explanation = "Probamos candidatos hasta anular el resto y reducimos el grado del cociente.",
                mathLatex = if (ruffiniTrace.isNotEmpty()) ruffiniTrace.joinToString("\\\\ ") else "P(x) = $factoredLatex"
            ),
            MathStep(
                stepNumber = 4,
                title = "Construir los factores lineales",
                ruleApplied = "Raíz r = p/q ⟹ factor (qx − p)",
                explanation = "Cada raíz racional encontrada aporta un factor lineal de primer grado.",
                mathLatex = factoredLatex
            ),
            MathStep(
                stepNumber = 5,
                title = "Listar las raíces racionales obtenidas",
                ruleApplied = "Ceros del polinomio P(x) = 0",
                explanation = "Igualando cada factor lineal a cero obtenemos los puntos de corte con el eje X.",
                mathLatex = rootsSummaryLatex
            ),
            MathStep(
                stepNumber = 6,
                title = "Confirmar la factorización completa",
                ruleApplied = "Forma factorizada verificada",
                explanation = "El producto de todos los factores reproduce exactamente el polinomio original P(x).",
                mathLatex = "$origLatex = $factoredLatex"
            )
        )

        val fEval = MathEngine.formatPolynomialEvalExpr(terms)
        val xMin = min(-4.0, (realRoots.minOrNull() ?: 0.0) - 2.0)
        val xMax = max(4.0, (realRoots.maxOrNull() ?: 0.0) + 2.0)

        return MathSolution(
            id = "polyfac-${System.currentTimeMillis()}",
            title = "Factorización polinómica (Ruffini)",
            topic = "Álgebra y Polinomios",
            problemLatex = origLatex,
            steps = steps,
            exactResultLatex = factoredLatex,
            decimalApproximation = if (realRoots.isNotEmpty()) {
                "Raíces: ${realRoots.joinToString(", ") { MathEngine.formatDecimal(it) }}"
            } else null,
            graphSpec = GraphSpec(
                xRange = xMin to xMax,
                yRange = -8.0 to 8.0,
                functions = listOf(
                    GraphFunction(fEval, "P(x) = $origLatex", "P(x)", "#0284C7")
                ),
                points = realRoots.map { r ->
                    GraphPoint(r, 0.0, "Raíz (${MathEngine.formatDecimal(r)}, 0)", PointKind.X_INTERCEPT)
                }
            )
        )
    }

    private fun MathSolution(
        id: String,
        title: String,
        topic: String,
        problemLatex: String,
        steps: List<MathStep>,
        exactResultLatex: String,
        simplificationNoteIfNeeded: String?
    ): MathSolution = MathSolution(
        id = id,
        title = title,
        topic = topic,
        problemLatex = problemLatex,
        steps = steps,
        exactResultLatex = exactResultLatex,
        decimalApproximation = simplificationNoteIfNeeded
    )

    private fun findRationalRoot(coeffsDesc: List<Long>): MathEngine.Fraction? {
        val a0 = abs(coeffsDesc.last())
        val an = abs(coeffsDesc.first())
        if (an == 0L) return null
        if (a0 == 0L) return MathEngine.Fraction(0L, 1L)

        val pDivs = divisorsOf(a0)
        val qDivs = divisorsOf(an)
        for (q in qDivs) {
            for (pAbs in pDivs) {
                for (sign in longArrayOf(1L, -1L)) {
                    val p = sign * pAbs
                    if (MathEngine.gcd(abs(p), q) != 1L) continue
                    if (evaluatesToZero(coeffsDesc, p, q)) {
                        return MathEngine.Fraction(p, q)
                    }
                }
            }
        }
        return null
    }

    private fun evaluatesToZero(coeffsDesc: List<Long>, p: Long, q: Long): Boolean {
        // Homogeneous evaluation: sum(c_i * p^(deg-i) * q^i) using BigInteger to avoid overflow
        var pPow = java.math.BigInteger.ONE
        val pBig = java.math.BigInteger.valueOf(p)
        val qBig = java.math.BigInteger.valueOf(q)
        val qPows = Array(coeffsDesc.size) { java.math.BigInteger.ONE }
        for (k in 1 until coeffsDesc.size) {
            qPows[k] = qPows[k - 1].multiply(qBig)
        }
        var total = java.math.BigInteger.ZERO
        val deg = coeffsDesc.size - 1
        for (i in deg downTo 0) {
            val cBig = java.math.BigInteger.valueOf(coeffsDesc[i])
            val term = cBig.multiply(pPow).multiply(qPows[i])
            total = total.add(term)
            pPow = pPow.multiply(pBig)
        }
        return total == java.math.BigInteger.ZERO
    }

    private fun divisorsOf(n: Long): List<Long> {
        val absN = abs(n).coerceAtMost(100_000L)
        if (absN == 0L) return listOf(1L)
        val small = mutableListOf<Long>()
        val large = mutableListOf<Long>()
        var d = 1L
        while (d * d <= absN) {
            if (absN % d == 0L) {
                small.add(d)
                val q = absN / d
                if (q != d) large.add(q)
            }
            d++
        }
        return small + large.reversed()
    }

    private fun formatLinearFactorLatex(q: Long, p: Long): String {
        val xPart = if (q == 1L) "x" else "${q}x"
        return when {
            p == 0L -> xPart
            p > 0L -> "$xPart - $p"
            else -> "$xPart + ${abs(p)}"
        }
    }

    private fun formatLongPolyLatex(coeffsDesc: List<Long>): String {
        val deg = coeffsDesc.size - 1
        val parts = mutableListOf<String>()
        coeffsDesc.forEachIndexed { idx, c ->
            if (c != 0L) {
                val exp = deg - idx
                val absC = abs(c)
                val sign = when {
                    parts.isEmpty() && c < 0L -> "-"
                    parts.isEmpty() -> ""
                    c < 0L -> " - "
                    else -> " + "
                }
                val cStr = if (exp > 0 && absC == 1L) "" else absC.toString()
                val xPart = when (exp) {
                    0 -> ""
                    1 -> "x"
                    else -> "x^{$exp}"
                }
                parts.add("$sign$cStr$xPart")
            }
        }
        return if (parts.isEmpty()) "0" else parts.joinToString("")
    }

    private fun evalFracPoly(terms: List<FracPolyTerm>, x: MathEngine.Fraction): MathEngine.Fraction {
        var total = MathEngine.Fraction(0L, 1L)
        for (t in terms) {
            total += t.coef * x.pow(t.exp)
        }
        return total
    }

    private fun formatFracPolyLatex(terms: List<FracPolyTerm>): String {
        return terms.mapIndexed { idx, t ->
            val neg = t.coef.num < 0L
            val absFrac = if (neg) -t.coef else t.coef
            val sign = when {
                idx == 0 && neg -> "-"
                idx == 0 -> ""
                neg -> " - "
                else -> " + "
            }
            val cStr = if (t.exp > 0 && absFrac.num == 1L && absFrac.den == 1L) "" else absFrac.toLatex()
            val xPart = when (t.exp) {
                0 -> ""
                1 -> "x"
                else -> "x^{${t.exp}}"
            }
            "$sign$cStr$xPart"
        }.joinToString("").ifEmpty { "0" }
    }

    private fun formatFracPolyEvalExpr(terms: List<FracPolyTerm>): String {
        return terms.mapIndexed { idx, t ->
            val prefix = if (idx == 0) "" else " + "
            val cStr = "(${t.coef.toPlain()})"
            when (t.exp) {
                0 -> "$prefix$cStr"
                1 -> "$prefix$cStr*x"
                else -> "$prefix$cStr*x^${t.exp}"
            }
        }.joinToString("").ifEmpty { "0" }
    }
}
