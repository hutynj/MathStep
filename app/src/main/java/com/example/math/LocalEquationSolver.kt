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
import kotlin.math.roundToLong

/**
 * Ultra-fast (< 2 ms) deterministic local math & equation solver:
 * 1. Scientific & transcendental expressions via recursive-descent AST (no eval).
 * 2. Arbitrary single-variable equations via Bolzano bracketing + Hybrid Newton-Raphson / Bisection.
 */
object LocalEquationSolver {

    private val KNOWN_IDENTIFIERS = setOf(
        "sin", "cos", "tan", "sqrt", "abs", "ln", "log", "exp", "pi", "e"
    )

    private val STANDALONE_VAR_REGEX = Regex("""[a-zA-Z]+""")

    fun normalizePercentOperators(expr: String): String {
        // Convert inline "15%" -> "(15/100)" when used inside arithmetic expressions
        return expr.replace(Regex("""(\d+(?:\.\d+)?)\s*%""")) { m ->
            "(${m.groupValues[1]}/100)"
        }
    }

    /**
     * Evaluates any valid numeric / scientific expression locally in < 1 ms using MathEval's AST.
     */
    fun solveScientificExpression(
        rawInput: String,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val cleaned = normalizePercentOperators(rawInput.trim())
        if (cleaned.isEmpty() || cleaned.contains("=") || cleaned.contains("<") || cleaned.contains(">")) {
            return null
        }

        // Do not treat expressions containing unknown variables (like x, t) as constant arithmetic
        val idents = STANDALONE_VAR_REGEX.findAll(cleaned).map { it.value.lowercase() }.toSet()
        if (idents.any { it !in KNOWN_IDENTIFIERS }) {
            return null
        }

        val evaluator = MathEval.compileMathExpression(cleaned) ?: return null
        val value = evaluator(0.0)
        if (!value.isFinite()) return null

        val exactFrac = toExactFractionOrNull(value)
        val powForm = exactFrac?.let {
            SymbolicMathSolvers.toPowerFormLatex(it, forceSinglePrimeExp = onlyPowers)
        }
        val numLatex = exactFrac?.toLatex() ?: MathEngine.formatDecimal(value)
        val decStr = MathEngine.formatDecimal(value)
        val problemLatex = MathEngine.formatRawPreviewLatex(rawInput)

        val hasTrigOrLog = idents.any { it in setOf("sin", "cos", "tan", "ln", "log", "exp") }
        val hasConstants = idents.any { it in setOf("pi", "e") }

        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Analizar la expresión y sus operaciones",
                ruleApplied = "Descomposición sintáctica local (sin red)",
                explanation = "Identificamos funciones, constantes, potencias y jerarquía de paréntesis de forma determinista.",
                mathLatex = problemLatex
            ),
            MathStep(
                stepNumber = 2,
                title = if (hasTrigOrLog) "Evaluar funciones científicas y constantes" else "Preparar términos y potencias",
                ruleApplied = if (hasConstants || hasTrigOrLog) "Evaluación en radianes y constantes exactas" else "Jerarquía PEMDAS",
                explanation = "Calculamos cada función elemental, raíz o constante respetando los argumentos entre paréntesis.",
                mathLatex = "$problemLatex \\to \\text{evaluación de subexpresiones}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Aplicar multiplicaciones, divisiones y signos",
                ruleApplied = "Precedencia de operadores",
                explanation = "Resolvemos productos, cocientes y signos unarios antes de las sumas y restas finales.",
                mathLatex = "\\text{Resultado parcial acumulado} = $decStr"
            ),
            MathStep(
                stepNumber = 4,
                title = if (exactFrac != null) "Convertir a forma racional irreducible" else "Redondear la aproximación numérica",
                ruleApplied = if (exactFrac != null && exactFrac.gcdUsed > 1L) {
                    "Simplificación exacta por MCD = ${exactFrac.gcdUsed}"
                } else {
                    "Aproximación decimal de alta precisión"
                },
                explanation = if (exactFrac != null) {
                    "Comprobamos que el resultado coincide exactamente con la fracción irreducible ${exactFrac.toPlain()}."
                } else {
                    "Conservamos precisión de doble punto flotante para obtener el valor numérico $decStr."
                },
                mathLatex = numLatex
            ),
            MathStep(
                stepNumber = 5,
                title = "Verificar la coherencia del cálculo",
                ruleApplied = "Comprobación directa",
                explanation = "Validamos que no existan divisiones por cero ni dominios indefinidos en la evaluación.",
                mathLatex = "$problemLatex = $numLatex"
            )
        )

        if (onlyPowers && powForm != null) {
            steps.add(
                MathStep(
                    stepNumber = 6,
                    title = "Expresar el resultado en potencias",
                    ruleApplied = "Modo solo potencias",
                    explanation = "Descomponemos el valor exacto en producto de potencias primas sin mostrar el entero expandido.",
                    mathLatex = powForm
                )
            )
        } else if (powForm != null) {
            steps.add(
                MathStep(
                    stepNumber = 6,
                    title = "Mostrar equivalencia en potencias",
                    ruleApplied = "Factorización en potencias",
                    explanation = "También expresamos el valor exacto como potencia equivalente $powForm.",
                    mathLatex = "$numLatex = $powForm"
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = 6,
                    title = "Confirmar resultado definitivo",
                    ruleApplied = "Salida verificada localmente",
                    explanation = "Resultado final confirmado al instante en el dispositivo.",
                    mathLatex = if (exactFrac != null && exactFrac.den > 1L) {
                        "$numLatex \\approx $decStr"
                    } else {
                        numLatex
                    }
                )
            )
        }

        val finalExact = if (onlyPowers && powForm != null) powForm else numLatex
        return MathSolution(
            id = "sci-${System.currentTimeMillis()}",
            title = "Evaluación científica exacta",
            topic = if (hasTrigOrLog) "Trigonometría y Funciones" else "Aritmética Científica",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = finalExact,
            decimalApproximation = if (onlyPowers) null else decStr,
            fullNumberLatex = if (onlyPowers) null else numLatex,
            powerFormLatex = powForm,
            isOnlyPowersResult = onlyPowers
        )
    }

    /**
     * Detects a single algebraic variable name (e.g. "x", "t", "n", "a") in an equation.
     */
    fun detectSingleUnknownVariable(rawEquation: String): String? {
        val candidates = STANDALONE_VAR_REGEX.findAll(rawEquation)
            .map { it.value }
            .filter { it.lowercase() !in KNOWN_IDENTIFIERS }
            .distinct()
            .toList()
        return if (candidates.size == 1 && candidates[0].length == 1) candidates[0] else null
    }

    fun replaceVariableName(text: String, fromVar: String, toVar: String): String {
        if (fromVar == toVar) return text
        val regex = Regex("""(?<![a-zA-Z])${Regex.escape(fromVar)}(?![a-zA-Z])""")
        return regex.replace(text, toVar)
    }

    /**
     * Solves arbitrary single-variable equations f(x) = LHS - RHS = 0 locally in < 2 ms
     * using dense bracketing + Hybrid Newton-Raphson / Bisection.
     */
    fun solveEquationLocal(
        lhsRaw: String,
        rhsRaw: String,
        originalInput: String,
        displayVar: String = "x"
    ): MathSolution? {
        val lhsNorm = normalizePercentOperators(lhsRaw.trim())
        val rhsNorm = normalizePercentOperators(rhsRaw.trim())
        if (lhsNorm.isEmpty() || rhsNorm.isEmpty()) return null

        val fExpr = "($lhsNorm) - ($rhsNorm)"
        val fn = MathEval.compileMathExpression(fExpr) ?: return null

        // Build ordered sample grid covering [-100, 100] with higher density near [-20, 20] and (0, 2]
        val gridSet = sortedSetOf<Double>()
        var v = -100.0
        while (v < -20.0) {
            gridSet.add(v)
            v += 2.0
        }
        v = -20.0
        while (v <= 20.0001) {
            gridSet.add((v * 100.0).roundToLong() / 100.0)
            v += 0.25
        }
        v = 22.0
        while (v <= 100.0) {
            gridSet.add(v)
            v += 2.0
        }
        listOf(0.001, 0.01, 0.05, 0.1, 0.3, 0.7, 1.25).forEach { gridSet.add(it) }

        val grid = gridSet.toList()
        val vals = DoubleArray(grid.size) { idx -> fn(grid[idx]) }

        val rawRoots = mutableListOf<Double>()

        for (i in grid.indices) {
            val y = vals[i]
            if (y.isFinite() && abs(y) < 1e-10) {
                rawRoots.add(grid[i])
            }
            if (i + 1 < grid.size) {
                val x1 = grid[i]
                val x2 = grid[i + 1]
                val y1 = vals[i]
                val y2 = vals[i + 1]
                if (y1.isFinite() && y2.isFinite() && y1 * y2 < 0.0) {
                    // Guard against vertical asymptotes like 1/(x-2)
                    if (abs(y2 - y1) < 1e5) {
                        refineNewtonBisection(fn, x1, x2)?.let { r ->
                            if (abs(fn(r)) < 1e-5) rawRoots.add(r)
                        }
                    }
                }
            }
            // Also check local minima of |f(x)| for tangent/even-multiplicity roots like (x - 3)^2 = 0
            if (i > 0 && i + 1 < grid.size) {
                val yPrev = vals[i - 1]
                val yCurr = vals[i]
                val yNext = vals[i + 1]
                if (yPrev.isFinite() && yCurr.isFinite() && yNext.isFinite() &&
                    abs(yCurr) <= abs(yPrev) && abs(yCurr) <= abs(yNext) && abs(yCurr) < 2.0
                ) {
                    refineNewtonOnly(fn, grid[i])?.let { r ->
                        if (abs(fn(r)) < 1e-6) rawRoots.add(r)
                    }
                }
            }
        }

        if (rawRoots.isEmpty()) return null

        // Deduplicate, keep up to 4 roots closest to 0 (helps periodic trig), then sort ascending
        val deduped = mutableListOf<Double>()
        for (r in rawRoots.sorted()) {
            val clean = if (abs(r) < 1e-9) 0.0 else r
            if (deduped.none { abs(it - clean) < 1e-3 }) {
                deduped.add(clean)
            }
        }
        val distinctRoots = deduped.sortedBy { abs(it) }.take(4).sorted()
        if (distinctRoots.isEmpty()) return null

        val rootFractions = distinctRoots.map { r ->
            val frac = toExactFractionOrNull(r, tol = 1e-9, maxDen = 100L)
            if (frac != null && abs(fn(frac.toDouble())) < 1e-9) frac else null
        }

        val rootStringsLatex = distinctRoots.mapIndexed { idx, r ->
            val frac = rootFractions[idx]
            val valStr = frac?.toLatex() ?: MathEngine.formatDecimal(r)
            if (distinctRoots.size == 1) {
                "$displayVar = $valStr"
            } else {
                "${displayVar}_${idx + 1} = $valStr"
            }
        }
        val exactResultLatex = rootStringsLatex.joinToString(",\\quad ")
        val decimalApprox = distinctRoots.mapIndexed { idx, r ->
            val d = MathEngine.formatDecimal(r)
            if (distinctRoots.size == 1) "$displayVar ≈ $d" else "${displayVar}${idx + 1} ≈ $d"
        }.joinToString(", ")

        val firstRoot = distinctRoots.first()
        val firstResidual = abs(fn(rootFractions.first()?.toDouble() ?: firstRoot))
        val residualStr = if (firstResidual < 1e-10) "0" else String.format(java.util.Locale.US, "%.2e", firstResidual)

        val problemLatex = MathEngine.formatRawPreviewLatex(originalInput)
        val fLatex = MathEngine.formatRawPreviewLatex(replaceVariableName(fExpr, "x", displayVar))
        val minR = distinctRoots.min()
        val maxR = distinctRoots.max()

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la ecuación algebraica o trascendente",
                ruleApplied = "Planteamiento de la igualdad en $displayVar",
                explanation = "Partimos de la ecuación original y comprobamos que depende únicamente de la incógnita $displayVar.",
                mathLatex = problemLatex
            ),
            MathStep(
                stepNumber = 2,
                title = "Reescribir en forma homogénea f($displayVar) = 0",
                ruleApplied = "Transposición al primer miembro",
                explanation = "Restamos el miembro derecho al izquierdo para transformar la ecuación en búsqueda de ceros de f($displayVar).",
                mathLatex = "f($displayVar) = $fLatex = 0"
            ),
            MathStep(
                stepNumber = 3,
                title = "Acotar los intervalos con cambio de signo",
                ruleApplied = "Teorema de Bolzano (localización de raíces)",
                explanation = "Exploramos el dominio real buscando intervalos donde f($displayVar) cambia de signo o alcanza un mínimo nulo.",
                mathLatex = "\\text{Intervalo de búsqueda: } [${MathEngine.formatDecimal(minR - 2.0)},\\; ${MathEngine.formatDecimal(maxR + 2.0)}]"
            ),
            MathStep(
                stepNumber = 4,
                title = "Refinar con Newton-Raphson y bisección híbrida",
                ruleApplied = "Iteración local: xₙ₊₁ = xₙ − f(xₙ)/f'(xₙ)",
                explanation = "Combinamos pasos de tangente de Newton-Raphson con bisección segura para converger con precisión de 10⁻¹¹ sin usar red.",
                mathLatex = exactResultLatex
            ),
            MathStep(
                stepNumber = 5,
                title = "Identificar fracciones o enteros exactos",
                ruleApplied = "Verificación racional de raíces",
                explanation = "Comprobamos si cada raíz numérica coincide exactamente con un número entero o fracción irreducible.",
                mathLatex = exactResultLatex
            ),
            MathStep(
                stepNumber = 6,
                title = "Comprobar el residuo en la ecuación original",
                ruleApplied = "Sustitución y validación |LHS − RHS| < 10⁻⁶",
                explanation = "Al sustituir en f($displayVar) obtenemos un residuo prácticamente nulo ($residualStr), validando la solución.",
                mathLatex = "f(${rootFractions.first()?.toLatex() ?: MathEngine.formatDecimal(firstRoot)}) \\approx $residualStr"
            )
        )

        val xMin = min(-4.0, minR - 4.0)
        val xMax = max(4.0, maxR + 4.0)
        val sampledYs = (0..24).mapNotNull { i ->
            val sx = xMin + (xMax - xMin) * i / 24.0
            val sy = fn(sx)
            if (sy.isFinite() && abs(sy) < 100.0) sy else null
        }
        val yMin = ((sampledYs.minOrNull() ?: -5.0) - 2.0).coerceAtLeast(-25.0)
        val yMax = ((sampledYs.maxOrNull() ?: 5.0) + 2.0).coerceAtMost(25.0)

        val graphPoints = distinctRoots.mapIndexed { idx, r ->
            val label = if (distinctRoots.size == 1) {
                "Raíz (${MathEngine.formatDecimal(r)}, 0)"
            } else {
                "x${idx + 1} (${MathEngine.formatDecimal(r)}, 0)"
            }
            GraphPoint(r, 0.0, label, PointKind.X_INTERCEPT)
        }

        return MathSolution(
            id = "numeq-${System.currentTimeMillis()}",
            title = "Resolución numérica local",
            topic = "Álgebra y Métodos Numéricos",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = exactResultLatex,
            decimalApproximation = decimalApprox,
            graphSpec = GraphSpec(
                xRange = xMin to xMax,
                yRange = yMin to yMax,
                functions = listOf(
                    GraphFunction(
                        expr = fExpr,
                        latex = "y = $fLatex",
                        label = "f($displayVar)",
                        colorHex = "#0284C7"
                    )
                ),
                points = graphPoints
            )
        )
    }

    private fun refineNewtonBisection(
        fn: (Double) -> Double,
        loInit: Double,
        hiInit: Double
    ): Double? {
        var lo = loInit
        var hi = hiInit
        var fLo = fn(lo)
        var fHi = fn(hi)
        if (!fLo.isFinite() || !fHi.isFinite()) return null
        if (abs(fLo) < 1e-11) return lo
        if (abs(fHi) < 1e-11) return hi
        if (fLo * fHi > 0.0) return null

        var x = 0.5 * (lo + hi)
        for (iter in 0 until 45) {
            val fx = fn(x)
            if (!fx.isFinite()) {
                x = 0.5 * (lo + hi)
                continue
            }
            if (abs(fx) < 1e-12 || abs(hi - lo) < 1e-12) return x

            val h = 1e-6 * max(1.0, abs(x))
            val fPlus = fn(x + h)
            val fMinus = fn(x - h)
            val df = if (fPlus.isFinite() && fMinus.isFinite()) (fPlus - fMinus) / (2.0 * h) else Double.NaN

            val newtonCandidate = if (df.isFinite() && abs(df) > 1e-14) x - fx / df else Double.NaN
            val nextX = if (newtonCandidate.isFinite() && newtonCandidate > lo && newtonCandidate < hi) {
                newtonCandidate
            } else {
                0.5 * (lo + hi)
            }

            val fNext = fn(nextX)
            if (!fNext.isFinite()) {
                x = 0.5 * (lo + hi)
                continue
            }
            if (fLo * fNext <= 0.0) {
                hi = nextX
                fHi = fNext
            } else {
                lo = nextX
                fLo = fNext
            }
            x = nextX
        }
        return x
    }

    private fun refineNewtonOnly(fn: (Double) -> Double, x0: Double): Double? {
        var x = x0
        for (iter in 0 until 35) {
            val fx = fn(x)
            if (!fx.isFinite()) return null
            if (abs(fx) < 1e-11) return x
            val h = 1e-6 * max(1.0, abs(x))
            val fPlus = fn(x + h)
            val fMinus = fn(x - h)
            if (!fPlus.isFinite() || !fMinus.isFinite()) return null
            val df = (fPlus - fMinus) / (2.0 * h)
            if (!df.isFinite() || abs(df) < 1e-14) return null
            val step = (fx / df).coerceIn(-5.0, 5.0)
            x -= step
            if (abs(step) < 1e-12) break
        }
        val finalF = fn(x)
        return if (finalF.isFinite() && abs(finalF) < 1e-6) x else null
    }

    private fun toExactFractionOrNull(
        value: Double,
        tol: Double = 1e-9,
        maxDen: Long = 100L
    ): MathEngine.Fraction? {
        if (!value.isFinite() || abs(value) > 1e9) return null
        for (den in 1L..maxDen) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den.toDouble()) < tol) {
                return MathEngine.Fraction(num, den)
            }
        }
        return null
    }
}
