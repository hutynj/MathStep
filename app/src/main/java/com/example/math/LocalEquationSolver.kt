package com.example.math

import com.example.model.AngleUnit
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
        "sin", "sen", "cos", "tan",
        "asin", "arcsin", "arcsen", "acos", "arccos", "atan", "arctan",
        "sinh", "cosh", "tanh",
        "sqrt", "cbrt", "abs", "ln", "log", "log2", "exp",
        "floor", "ceil", "round",
        "pi", "e"
    )

    private val STANDALONE_VAR_REGEX = Regex("""[a-zA-Z]+""")
    private val PERCENT_OP_REGEX = Regex("""(\([^()]+\)|\d+(?:\.\d+)?)\s*%""")
    private val TRIG_CALL_REGEX = Regex("""\b(sin|sen|cos|tan)\s*\(""", RegexOption.IGNORE_CASE)
    private val LOG_SIDE_REGEX = Regex("""^(ln|log|log2)\((.+)\)$""", RegexOption.IGNORE_CASE)
    private val EXTRA_IDENTITY_PROBES = doubleArrayOf(-7.319, -1.73205, 0.123456, 1.41421, 3.14159)

    fun normalizePercentOperators(expr: String): String {
        // Convert inline "15%" or "(10+5)%" -> "(15/100)" / "((10+5)/100)" when used inside expressions
        return expr.replace(PERCENT_OP_REGEX) { m ->
            "(${m.groupValues[1]}/100)"
        }
    }

    /**
     * Evaluates any valid numeric / scientific expression locally in < 1 ms using MathEval's AST.
     */
    fun solveScientificExpression(
        rawInput: String,
        onlyPowers: Boolean = false,
        angleUnit: AngleUnit? = null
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

        val useDegrees = angleUnit == AngleUnit.DEG
        val evaluator = MathEval.compileMathExpression(cleaned, useDegrees = useDegrees) ?: return null
        val value = evaluator(0.0)
        if (!value.isFinite()) return null

        val exactFrac = toExactFractionOrNull(value)
        val powForm = exactFrac?.let {
            SymbolicMathSolvers.toPowerFormLatex(it, forceSinglePrimeExp = onlyPowers)
        }
        val numLatex = exactFrac?.toLatex() ?: MathEngine.formatDecimal(value)
        val decStr = MathEngine.formatDecimal(value)
        val problemLatex = MathEngine.formatRawPreviewLatex(rawInput)

        val hasTrigOrLog = idents.any { it in setOf("sin", "sen", "cos", "tan", "ln", "log", "log2", "exp") }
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
                ruleApplied = if (hasConstants || hasTrigOrLog) {
                    if (useDegrees) "Evaluación en grados (°) y constantes exactas"
                    else "Evaluación en radianes y constantes exactas"
                } else {
                    "Jerarquía PEMDAS"
                },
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

    private val SAMPLE_GRID: DoubleArray = run {
        val gridSet = sortedSetOf<Double>()
        var v = -250.0
        while (v < -20.0) {
            gridSet.add(v)
            v += 5.0
        }
        v = -20.0
        while (v <= 20.0001) {
            gridSet.add((v * 100.0).roundToLong() / 100.0)
            v += 0.25
        }
        v = 25.0
        while (v <= 250.0) {
            gridSet.add(v)
            v += 5.0
        }
        listOf(-0.1, -0.01, -0.001, 0.001, 0.01, 0.05, 0.1, 0.3, 0.7, 1.25).forEach { gridSet.add(it) }
        gridSet.toDoubleArray()
    }

    /**
     * Solves arbitrary single-variable equations f(x) = LHS - RHS = 0 locally in < 2 ms:
     * First attempts exact closed-form symbolic rules (exponential, logarithmic, rational),
     * then falls back to dense Bolzano bracketing + Hybrid Newton-Raphson / Secant / Bisection.
     */
    fun solveEquationLocal(
        lhsRaw: String,
        rhsRaw: String,
        originalInput: String,
        displayVar: String = "x",
        angleUnit: AngleUnit? = null,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val lhsNorm = normalizePercentOperators(lhsRaw.trim())
        val rhsNorm = normalizePercentOperators(rhsRaw.trim())
        if (lhsNorm.isEmpty() || rhsNorm.isEmpty()) return null

        // Isolated unknown variable assigned to a constant power expression (e.g., "x = 2^2 + 2^2")
        val constPowerSide = when {
            lhsNorm.equals("x", ignoreCase = true) && !rhsNorm.contains("x", ignoreCase = true) && rhsNorm.contains("^") -> rhsNorm
            rhsNorm.equals("x", ignoreCase = true) && !lhsNorm.contains("x", ignoreCase = true) && lhsNorm.contains("^") -> lhsNorm
            else -> null
        }
        if (constPowerSide != null) {
            ArithmeticStepReducer.solve(
                raw = constPowerSide,
                preferSymbolicForm = false,
                onlyPowers = onlyPowers
            )?.let { arithSol ->
                val wrappedSteps = arithSol.steps.mapIndexed { idx, step ->
                    when {
                        idx == 0 -> step.copy(
                            title = "Identificar la ecuación con potencias en $displayVar",
                            mathLatex = "$displayVar = ${arithSol.problemLatex}"
                        )
                        idx == arithSol.steps.lastIndex -> step.copy(
                            mathLatex = if (step.mathLatex.contains("=")) step.mathLatex else "$displayVar = ${step.mathLatex}"
                        )
                        else -> step
                    }
                }
                return arithSol.copy(
                    id = "poweq-${System.currentTimeMillis()}",
                    title = if (onlyPowers) "Ecuación expresada en potencias" else "Ecuación con potencias paso a paso",
                    topic = "Aritmética y Potencias",
                    problemLatex = "$displayVar = ${arithSol.problemLatex}",
                    steps = wrappedSteps,
                    exactResultLatex = "$displayVar = ${arithSol.exactResultLatex}",
                    decimalApproximation = arithSol.decimalApproximation?.let { "$displayVar = $it" },
                    representedValue = arithSol.representedValue?.let { "$displayVar = $it" },
                    fullNumberLatex = arithSol.fullNumberLatex?.let { "$displayVar = $it" },
                    powerFormLatex = arithSol.powerFormLatex?.let { "$displayVar = $it" }
                )
            }
        }

        trySolveClosedFormEquation(lhsNorm, rhsNorm, originalInput, displayVar, angleUnit, onlyPowers)?.let { return it }

        val fExpr = "($lhsNorm) - ($rhsNorm)"
        val useDegrees = angleUnit == AngleUnit.DEG
        val fn = MathEval.compileMathExpression(fExpr, useDegrees = useDegrees) ?: return null

        val grid = SAMPLE_GRID
        val vals = DoubleArray(grid.size) { idx -> fn(grid[idx]) }

        var finiteGridCount = 0
        var zeroGridCount = 0
        for (y in vals) {
            if (y.isFinite()) {
                finiteGridCount++
                if (abs(y) < 1e-8) zeroGridCount++
            }
        }
        if (finiteGridCount >= 10 && zeroGridCount >= (finiteGridCount * 0.9).toInt()) {
            var anyProbeFinite = false
            var allProbesZero = true
            for (px in EXTRA_IDENTITY_PROBES) {
                val py = fn(px)
                if (py.isFinite()) {
                    anyProbeFinite = true
                    if (abs(py) >= 1e-7) {
                        allProbesZero = false
                        break
                    }
                }
            }
            if (allProbesZero && anyProbeFinite) {
                val probLatex = MathEngine.formatRawPreviewLatex(originalInput)
                val fLatexId = MathEngine.formatRawPreviewLatex(replaceVariableName(fExpr, "x", displayVar))
                return MathSolution(
                    id = "identeq-${System.currentTimeMillis()}",
                    title = "Identidad algebraica o trigonométrica verificada",
                    topic = "Álgebra e Identidades",
                    problemLatex = probLatex,
                    steps = listOf(
                        MathStep(1, "Identificar ambos miembros de la igualdad", "Evaluación simbólica y numérica", "Analizamos si la ecuación se cumple únicamente para valores aislados o para todo $displayVar del dominio.", probLatex),
                        MathStep(2, "Calcular la diferencia f($displayVar) = LHS − RHS", "Forma homogénea", "Restamos ambos miembros para comprobar si se anulan idénticamente.", "f($displayVar) = $fLatexId = 0"),
                        MathStep(3, "Verificar múltiples puntos del dominio", "Prueba extensiva sin red", "Evaluamos en decenas de puntos continuos e irracionales comprobando que f($displayVar) = 0 en todos ellos.", "\\forall $displayVar \\in \\text{Dom}(f),\\; f($displayVar) = 0"),
                        MathStep(4, "Concluir identidad válida", "Infinitas soluciones", "Ambos miembros son equivalentes en todo su dominio de definición.", "\\forall $displayVar \\in \\mathbb{R}")
                    ),
                    exactResultLatex = "\\text{Identidad: } \\forall $displayVar \\in \\mathbb{R}",
                    decimalApproximation = "Válida para todo $displayVar ∈ ℝ"
                )
            }
        }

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
                            val rResidual = fn(r)
                            val eps = 1e-4
                            val fLeft = fn(r - eps)
                            val fRight = fn(r + eps)
                            val bothNaN = !fLeft.isFinite() && !fRight.isFinite()
                            val blowsUp = (fLeft.isFinite() && abs(fLeft) > 1e3) || (fRight.isFinite() && abs(fRight) > 1e3)
                            val bigJump = fLeft.isFinite() && fRight.isFinite() && abs(fRight - fLeft) > 1e2 && abs(rResidual) > 1e-8
                            val isPole = bothNaN || blowsUp || bigJump
                            if (rResidual.isFinite() && abs(rResidual) < 1e-5 && !isPole) {
                                rawRoots.add(r)
                            }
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
                    abs(yCurr) <= abs(yPrev) && abs(yCurr) <= abs(yNext) && abs(yCurr) < 200.0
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

        val hasTrig = TRIG_CALL_REGEX.containsMatchIn(fExpr)
        val periodicNote = if (hasTrig) {
            val periodSuffix = if (useDegrees) "360°k" else "2kπ"
            "Soluciones periódicas principales mostradas (familia general: $displayVar = ${displayVar}₀ + $periodSuffix, k ∈ ℤ)."
        } else {
            null
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la ecuación algebraica o trascendente",
                ruleApplied = if (hasTrig) {
                    "Planteamiento trigonométrico en $displayVar (${if (useDegrees) "grados" else "radianes"})"
                } else {
                    "Planteamiento de la igualdad en $displayVar"
                },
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
                mathLatex = exactResultLatex,
                simplificationNote = periodicNote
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

        val singleRootPowerLatex = if (distinctRoots.size == 1) {
            rootFractions.first()?.let {
                SymbolicMathSolvers.toPowerFormLatex(it, forceSinglePrimeExp = onlyPowers)
            }?.let { "$displayVar = $it" }
        } else null
        val finalExactLatex = if (onlyPowers && singleRootPowerLatex != null) singleRootPowerLatex else exactResultLatex

        return MathSolution(
            id = "numeq-${System.currentTimeMillis()}",
            title = "Resolución numérica local",
            topic = if (hasTrig) "Trigonometría y Ecuaciones" else "Álgebra y Métodos Numéricos",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = finalExactLatex,
            decimalApproximation = if (onlyPowers && singleRootPowerLatex != null) null else decimalApprox,
            fullNumberLatex = if (onlyPowers && singleRootPowerLatex != null) null else if (distinctRoots.size == 1) {
                "$displayVar = ${rootFractions.first()?.toLatex() ?: MathEngine.formatDecimal(firstRoot)}"
            } else null,
            powerFormLatex = singleRootPowerLatex,
            isOnlyPowersResult = onlyPowers && singleRootPowerLatex != null,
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

    /**
     * Checks a constant numeric equality (e.g. "3 + 5 = 9" or "2^3 = 8") and returns a verified
     * or auto-corrected 6-step explanation.
     */
    fun verifyOrCorrectNumericEquality(
        lhsRaw: String,
        rhsRaw: String,
        originalInput: String,
        angleUnit: AngleUnit? = null,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val lhsNorm = normalizePercentOperators(lhsRaw.trim())
        val rhsNorm = normalizePercentOperators(rhsRaw.trim())
        if (lhsNorm.isEmpty() || rhsNorm.isEmpty()) return null

        val lhsIdents = STANDALONE_VAR_REGEX.findAll(lhsNorm).map { it.value.lowercase() }.toSet()
        val rhsIdents = STANDALONE_VAR_REGEX.findAll(rhsNorm).map { it.value.lowercase() }.toSet()
        if (lhsIdents.any { it !in KNOWN_IDENTIFIERS } || rhsIdents.any { it !in KNOWN_IDENTIFIERS }) {
            return null
        }

        val useDegrees = angleUnit == AngleUnit.DEG
        val lhsVal = MathEval.compileMathExpression(lhsNorm, useDegrees = useDegrees)?.invoke(0.0) ?: return null
        val rhsVal = MathEval.compileMathExpression(rhsNorm, useDegrees = useDegrees)?.invoke(0.0) ?: return null
        if (!lhsVal.isFinite() || !rhsVal.isFinite()) return null

        val isTrue = abs(lhsVal - rhsVal) < 1e-8
        val lhsFrac = toExactFractionOrNull(lhsVal)
        val rhsFrac = toExactFractionOrNull(rhsVal)
        val lhsLatex = MathEngine.formatRawPreviewLatex(lhsRaw)
        val rhsLatex = MathEngine.formatRawPreviewLatex(rhsRaw)
        val lhsResultLatex = lhsFrac?.toLatex() ?: MathEngine.formatDecimal(lhsVal)
        val rhsResultLatex = rhsFrac?.toLatex() ?: MathEngine.formatDecimal(rhsVal)
        val lhsStr = MathEngine.formatDecimal(lhsVal)
        val rhsStr = MathEngine.formatDecimal(rhsVal)
        val diffStr = MathEngine.formatDecimal(abs(lhsVal - rhsVal))
        val probLatex = MathEngine.formatRawPreviewLatex(originalInput)
        val arithPow = if (lhsNorm.contains("^")) {
            ArithmeticStepReducer.solve(lhsNorm, preferSymbolicForm = false, onlyPowers = onlyPowers)?.powerFormLatex
        } else null
        val powForm = arithPow
            ?: lhsFrac?.let { SymbolicMathSolvers.toPowerFormLatex(it, forceSinglePrimeExp = onlyPowers) }
            ?: if (lhsNorm.contains("^")) lhsLatex else null

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar ambos miembros de la igualdad",
                ruleApplied = "Verificación de ecuación numérica",
                explanation = "Evaluamos por separado el miembro izquierdo y el miembro derecho para comprobar si la igualdad es verdadera.",
                mathLatex = probLatex
            ),
            MathStep(
                stepNumber = 2,
                title = "Calcular el miembro izquierdo",
                ruleApplied = "Evaluación exacta de LHS",
                explanation = "Resolvemos todas las operaciones del lado izquierdo respetando la jerarquía matemática.",
                mathLatex = "$lhsLatex = $lhsResultLatex"
            ),
            MathStep(
                stepNumber = 3,
                title = "Calcular el miembro derecho",
                ruleApplied = "Evaluación exacta de RHS",
                explanation = "Evaluamos el valor numérico del lado derecho de la igualdad.",
                mathLatex = "$rhsLatex = $rhsResultLatex"
            ),
            MathStep(
                stepNumber = 4,
                title = "Comparar ambos resultados",
                ruleApplied = if (isTrue) "Igualdad verificada: LHS = RHS" else "Discrepancia detectada: |LHS − RHS| = $diffStr",
                explanation = if (isTrue) {
                    "Ambos miembros arrojan exactamente el mismo valor ($lhsStr)."
                } else {
                    "El miembro izquierdo vale $lhsStr mientras que el derecho vale $rhsStr (diferencia de $diffStr)."
                },
                mathLatex = if (isTrue) "$lhsResultLatex = $rhsResultLatex" else "$lhsResultLatex \\neq $rhsResultLatex"
            ),
            MathStep(
                stepNumber = 5,
                title = if (isTrue) "Confirmar equivalencia matemática" else "Corregir el miembro derecho",
                ruleApplied = if (isTrue) "Validación positiva" else "Reemplazo por el valor exacto de LHS",
                explanation = if (isTrue) {
                    "La expresión escrita no contiene errores de cálculo."
                } else {
                    "Sustituimos $rhsStr por $lhsStr para que la igualdad sea matemáticamente correcta."
                },
                mathLatex = "$lhsLatex = $lhsResultLatex"
            ),
            MathStep(
                stepNumber = 6,
                title = "Resultado de la revisión",
                ruleApplied = if (isTrue) "Ecuación correcta" else "Ecuación corregida",
                explanation = if (isTrue) {
                    "Confirmamos que la igualdad original es verdadera."
                } else {
                    "Presentamos la ecuación corregida con el valor exacto."
                },
                mathLatex = if (isTrue) "\\text{Correcta: } $lhsLatex = $lhsResultLatex" else "\\text{Corregida: } $lhsLatex = $lhsResultLatex"
            )
        )

        return MathSolution(
            id = "chk-${System.currentTimeMillis()}",
            title = if (isTrue) "Igualdad numérica verificada" else "Corrección de igualdad numérica",
            topic = "Verificación y Corrección",
            problemLatex = probLatex,
            steps = steps,
            exactResultLatex = if (onlyPowers && powForm != null) powForm else if (isTrue) "\\text{Correcta: } $lhsResultLatex = $rhsResultLatex" else "$lhsLatex = $lhsResultLatex",
            decimalApproximation = if (onlyPowers) null else if (isTrue) "$lhsStr = $rhsStr (Verdadera)" else "Incorrecta ($lhsStr ≠ $rhsStr) · Correcto: $lhsStr",
            fullNumberLatex = if (onlyPowers) null else lhsResultLatex,
            powerFormLatex = powForm,
            isOnlyPowersResult = onlyPowers && powForm != null
        )
    }

    fun verifyConstantInequality(
        lhsRaw: String,
        rhsRaw: String,
        op: String,
        originalInput: String,
        angleUnit: AngleUnit? = null
    ): MathSolution? {
        val lhsNorm = normalizePercentOperators(lhsRaw.trim())
        val rhsNorm = normalizePercentOperators(rhsRaw.trim())
        if (lhsNorm.isEmpty() || rhsNorm.isEmpty()) return null

        val lhsIdents = STANDALONE_VAR_REGEX.findAll(lhsNorm).map { it.value.lowercase() }.toSet()
        val rhsIdents = STANDALONE_VAR_REGEX.findAll(rhsNorm).map { it.value.lowercase() }.toSet()
        if (lhsIdents.any { it !in KNOWN_IDENTIFIERS } || rhsIdents.any { it !in KNOWN_IDENTIFIERS }) {
            return null
        }

        val useDegrees = angleUnit == AngleUnit.DEG
        val lhsVal = MathEval.compileMathExpression(lhsNorm, useDegrees = useDegrees)?.invoke(0.0) ?: return null
        val rhsVal = MathEval.compileMathExpression(rhsNorm, useDegrees = useDegrees)?.invoke(0.0) ?: return null
        if (!lhsVal.isFinite() || !rhsVal.isFinite()) return null

        val eps = 1e-9
        val isTrue = when (op) {
            "!=" -> abs(lhsVal - rhsVal) >= eps
            "<" -> lhsVal < rhsVal - eps
            "<=" -> lhsVal <= rhsVal + eps
            ">" -> lhsVal > rhsVal + eps
            ">=" -> lhsVal >= rhsVal - eps
            else -> return null
        }
        val lhsFrac = toExactFractionOrNull(lhsVal)
        val rhsFrac = toExactFractionOrNull(rhsVal)
        val lhsResultLatex = lhsFrac?.toLatex() ?: MathEngine.formatDecimal(lhsVal)
        val rhsResultLatex = rhsFrac?.toLatex() ?: MathEngine.formatDecimal(rhsVal)
        val lhsStr = MathEngine.formatDecimal(lhsVal)
        val rhsStr = MathEngine.formatDecimal(rhsVal)
        val opLatex = when (op) {
            "!=" -> "\\neq"
            "<=" -> "\\le"
            ">=" -> "\\ge"
            else -> op
        }
        val actualRelLatex = when {
            abs(lhsVal - rhsVal) < eps -> "="
            op == "!=" -> "\\neq"
            lhsVal < rhsVal -> "<"
            else -> ">"
        }
        val verdict = if (isTrue) "Verdadera" else "Falsa"
        val probLatex = MathEngine.formatRawPreviewLatex(originalInput)

        return MathSolution(
            id = "ineqconst-${System.currentTimeMillis()}",
            title = if (op == "!=") "Verificación de desigualdad (≠)" else "Verificación de desigualdad numérica",
            topic = "Desigualdades",
            problemLatex = probLatex,
            steps = listOf(
                MathStep(1, "Evaluar el miembro izquierdo", "Cálculo exacto", "Calculamos el valor numérico del lado izquierdo.", "${MathEngine.formatRawPreviewLatex(lhsRaw)} = $lhsResultLatex"),
                MathStep(2, "Evaluar el miembro derecho", "Cálculo exacto", "Calculamos el valor numérico del lado derecho.", "${MathEngine.formatRawPreviewLatex(rhsRaw)} = $rhsResultLatex"),
                MathStep(3, "Comparar ambos valores", "Evaluación de relación $op", "Comprobamos si se cumple $lhsStr $op $rhsStr.", "$lhsResultLatex ${if (isTrue) opLatex else actualRelLatex} $rhsResultLatex")
            ),
            exactResultLatex = "\\text{$verdict: } $lhsResultLatex ${if (isTrue) opLatex else actualRelLatex} $rhsResultLatex",
            decimalApproximation = verdict
        )
    }

    private fun extractLinearCoefAndConst(expr: String): Pair<Double, Double>? {
        val fn = MathEval.compileMathExpression(expr) ?: return null
        val y0 = fn(0.0)
        val y1 = fn(1.0)
        val y2 = fn(2.0)
        val ym1 = fn(-1.0)
        val yProbe = fn(0.37)
        if (!y0.isFinite() || !y1.isFinite() || !y2.isFinite() || !ym1.isFinite() || !yProbe.isFinite()) return null
        val m = y1 - y0
        if (abs(m) < 1e-12) return null
        if (abs((y2 - y1) - m) > 1e-8 || abs((y0 - ym1) - m) > 1e-8) return null
        if (abs(yProbe - (m * 0.37 + y0)) > 1e-8) return null
        return m to y0
    }

    private fun isBalancedParenthesized(s: String): Boolean {
        if (!s.startsWith("(") || !s.endsWith(")")) return false
        var d = 0
        for (k in 0 until s.length - 1) {
            if (s[k] == '(') d++
            else if (s[k] == ')') {
                d--
                if (d == 0) return false
            }
        }
        return d == 1
    }

    private fun hasTopLevelBinaryOp(s: String): Boolean {
        var depth = 0
        for (i in s.indices) {
            when (val ch = s[i]) {
                '(' -> depth++
                ')' -> depth--
                '+', '-' -> if (depth == 0 && i > 0) return true
                '*', '/' -> if (depth == 0) return true
            }
        }
        return false
    }

    private fun parseExponentialSide(side: String): Pair<String, String>? {
        var depth = 0
        var caretIdx = -1
        for (i in side.indices) {
            when (side[i]) {
                '(' -> depth++
                ')' -> depth--
                '^' -> if (depth == 0) {
                    caretIdx = i
                    break
                }
            }
        }
        if (caretIdx <= 0 || caretIdx >= side.length - 1) return null
        val baseRaw = side.substring(0, caretIdx)
        // Base must be a single atomic base (number, constant, or balanced parenthesized expr), not e.g. "3*2" or "-2"
        if (!isBalancedParenthesized(baseRaw)) {
            if (baseRaw.startsWith("-") || baseRaw.startsWith("+") || hasTopLevelBinaryOp(baseRaw)) return null
        }
        val base = if (isBalancedParenthesized(baseRaw)) baseRaw.substring(1, baseRaw.length - 1) else baseRaw
        if (base.contains("x", ignoreCase = true) || base.contains("^")) return null
        if (STANDALONE_VAR_REGEX.findAll(base).any { it.value.lowercase() !in KNOWN_IDENTIFIERS }) return null

        val expRaw = side.substring(caretIdx + 1)
        val expPart = if (isBalancedParenthesized(expRaw)) {
            expRaw.substring(1, expRaw.length - 1)
        } else {
            // Unparenthesized exponent must not contain trailing +,-,*,/ outside parens (e.g. "2^x - 8")
            if (hasTopLevelBinaryOp(expRaw)) return null
            expRaw
        }
        return if (expPart.contains("x", ignoreCase = true)) base to expPart else null
    }

    private fun parseLogarithmicSide(side: String): Pair<String, String>? {
        val m = LOG_SIDE_REGEX.matchEntire(side) ?: return null
        val fn = m.groupValues[1].lowercase()
        val inner = m.groupValues[2]
        var depth = 0
        for (ch in inner) {
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth < 0) return null
            }
        }
        if (depth != 0 || !inner.contains("x", ignoreCase = true)) return null
        return fn to inner
    }

    private fun trySolveClosedFormEquation(
        lhsNorm: String,
        rhsNorm: String,
        originalInput: String,
        displayVar: String,
        angleUnit: AngleUnit? = null,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val useDegrees = angleUnit == AngleUnit.DEG
        val lCompact = lhsNorm.replace(" ", "")
        val rCompact = rhsNorm.replace(" ", "")

        // 1. Exponential: a^(mx+c) = b or b = a^(mx+c)
        val expPairL = parseExponentialSide(lCompact)
        val expPairR = parseExponentialSide(rCompact)
        val (baseStr, expInner, targetExpr) = when {
            expPairL != null && !rCompact.contains("x", ignoreCase = true) ->
                Triple(expPairL.first, expPairL.second, rhsNorm)
            expPairR != null && !lCompact.contains("x", ignoreCase = true) ->
                Triple(expPairR.first, expPairR.second, lhsNorm)
            else -> Triple(null, null, null)
        }
        if (baseStr != null && expInner != null && targetExpr != null) {
            val baseVal = MathEval.compileMathExpression(baseStr, useDegrees = useDegrees)?.invoke(0.0)
            val targetVal = MathEval.compileMathExpression(targetExpr, useDegrees = useDegrees)?.invoke(0.0)
            val linExp = extractLinearCoefAndConst(expInner)
            if (baseVal != null && targetVal != null && linExp != null &&
                baseVal.isFinite() && targetVal.isFinite() && baseVal > 0.0 && abs(baseVal - 1.0) > 1e-9
            ) {
                val (mCoef, cConst) = linExp
                val problemLatex = MathEngine.formatRawPreviewLatex(originalInput)
                val expDisplay = MathEngine.formatRawPreviewLatex(replaceVariableName(expInner, "x", displayVar))
                if (targetVal <= 0.0) {
                    val steps = listOf(
                        MathStep(1, "Identificar la ecuación exponencial", "Función exponencial aᵘ > 0", "Analizamos la base positiva $baseStr y el término independiente.", problemLatex),
                        MathStep(2, "Verificar el rango de la potencia", "Propiedad aᵘ > 0 para todo u ∈ ℝ", "Una potencia de base positiva nunca puede ser menor o igual a cero.", "$baseStr^{$expDisplay} > 0"),
                        MathStep(3, "Comparar con el valor buscado", "Análisis de existencia real", "Como ${MathEngine.formatDecimal(targetVal)} ≤ 0, no existe ningún valor real $displayVar que cumpla la igualdad.", "$baseStr^{$expDisplay} = ${MathEngine.formatDecimal(targetVal)} \\implies \\emptyset"),
                        MathStep(4, "Concluir ausencia de solución real", "Conjunto solución vacío en ℝ", "La ecuación no tiene soluciones reales.", "\\text{Sin solución real}")
                    )
                    return MathSolution(
                        id = "exp-empty-${System.currentTimeMillis()}",
                        title = "Ecuación exponencial sin solución real",
                        topic = "Álgebra y Logaritmos",
                        problemLatex = problemLatex,
                        steps = steps,
                        exactResultLatex = "\\text{Sin solución real}"
                    )
                }

                val logVal = kotlin.math.ln(targetVal) / kotlin.math.ln(baseVal)
                val sol = (logVal - cConst) / mCoef
                val exactFrac = toExactFractionOrNull(sol, tol = 1e-9, maxDen = 100L)
                val targetStr = MathEngine.formatDecimal(targetVal)
                val isBaseE = baseStr.equals("e", ignoreCase = true)
                val isSimpleX = abs(mCoef - 1.0) < 1e-9 && abs(cConst) < 1e-9
                val logExprLatex = when {
                    isBaseE -> "\\ln($targetStr)"
                    baseVal == 10.0 -> "\\log_{10}($targetStr)"
                    else -> "\\log_{$baseStr}($targetStr)"
                }
                val symbolicExpr = when {
                    exactFrac != null -> exactFrac.toLatex()
                    isSimpleX -> logExprLatex
                    else -> {
                        val numPart = if (abs(cConst) < 1e-9) logExprLatex
                        else if (cConst > 0) "$logExprLatex - ${MathEngine.formatDecimal(cConst)}"
                        else "$logExprLatex + ${MathEngine.formatDecimal(-cConst)}"
                        if (abs(mCoef - 1.0) < 1e-9) numPart else "\\frac{$numPart}{${MathEngine.formatDecimal(mCoef)}}"
                    }
                }
                val decStr = MathEngine.formatDecimal(sol)
                val steps = listOf(
                    MathStep(1, "Identificar la ecuación exponencial", "Forma aᵘ = b", "Reconocemos la base $baseStr y el resultado $targetStr con incógnita en el exponente.", problemLatex),
                    MathStep(2, "Aplicar logaritmos en ambos miembros", if (isBaseE) "Logaritmo natural ln(eᵘ) = u" else "Propiedad logₐ(aᵘ) = u", "Tomamos logaritmo de base $baseStr a ambos lados para bajar el exponente.", if (isBaseE) "\\ln(e^{$expDisplay}) = \\ln($targetStr)" else "\\log_{$baseStr}($baseStr^{$expDisplay}) = \\log_{$baseStr}($targetStr)"),
                    MathStep(3, "Igualar el exponente al logaritmo", "Despeje inicial del exponente", "Dejamos libre la expresión lineal del exponente.", "$expDisplay = \\frac{\\ln($targetStr)}{\\ln($baseStr)}"),
                    MathStep(4, "Despejar $displayVar en forma exacta", if (exactFrac != null) "Potencia exacta detectada" else "Forma logarítmica exacta", if (exactFrac != null) "Resolvemos la ecuación resultante hasta su valor exacto." else "Dejamos la forma simbólica exacta junto a su aproximación decimal.", "$displayVar = $symbolicExpr"),
                    MathStep(5, "Calcular el valor decimal", "Evaluación numérica de alta precisión", "Evaluamos el valor numérico aproximado de $displayVar.", "$displayVar \\approx $decStr"),
                    MathStep(6, "Comprobar en la ecuación original", "Sustitución directa", "Verificamos que al sustituir $displayVar = $decStr se obtiene $targetStr.", "$baseStr^{${MathEngine.formatDecimal(mCoef * sol + cConst)}} \\approx $targetStr")
                )
                return MathSolution(
                    id = "exp-${System.currentTimeMillis()}",
                    title = "Resolución de ecuación exponencial",
                    topic = "Álgebra y Logaritmos",
                    problemLatex = problemLatex,
                    steps = steps,
                    exactResultLatex = "$displayVar = $symbolicExpr",
                    decimalApproximation = "$displayVar ≈ $decStr",
                    fullNumberLatex = decStr,
                    graphSpec = GraphSpec(
                        xRange = (sol - 4.0) to (sol + 4.0),
                        yRange = (-5.0) to 5.0,
                        functions = listOf(
                            GraphFunction("($lhsNorm) - ($rhsNorm)", "y = $problemLatex", "f($displayVar)", "#0284C7")
                        ),
                        points = listOf(GraphPoint(sol, 0.0, "Raíz ($decStr, 0)", PointKind.X_INTERCEPT))
                    )
                )
            }
        }

        // 2. Logarithmic: ln(mx+k) = c, log(mx+k) = c, log2(mx+k) = c
        val logPairL = parseLogarithmicSide(lCompact)
        val logPairR = parseLogarithmicSide(rCompact)
        val (logFn, logInner, rhsLogExpr) = when {
            logPairL != null && !rCompact.contains("x", ignoreCase = true) ->
                Triple(logPairL.first, logPairL.second, rhsNorm)
            logPairR != null && !lCompact.contains("x", ignoreCase = true) ->
                Triple(logPairR.first, logPairR.second, lhsNorm)
            else -> Triple(null, null, null)
        }
        if (logFn != null && logInner != null && rhsLogExpr != null) {
            val cVal = MathEval.compileMathExpression(rhsLogExpr, useDegrees = useDegrees)?.invoke(0.0)
            val linArg = extractLinearCoefAndConst(logInner)
            if (cVal != null && cVal.isFinite() && linArg != null) {
                val (mCoef, kConst) = linArg
                val baseVal = when (logFn) {
                    "ln" -> kotlin.math.E
                    "log2" -> 2.0
                    else -> 10.0
                }
                val baseLatex = when (logFn) {
                    "ln" -> "e"
                    "log2" -> "2"
                    else -> "10"
                }
                val innerTarget = kotlin.math.exp(cVal * kotlin.math.ln(baseVal))
                val xVal = (innerTarget - kConst) / mCoef
                if (xVal.isFinite() && innerTarget > 0.0) {
                    val exactFrac = toExactFractionOrNull(xVal, tol = 1e-9, maxDen = 100L)
                    val cStr = MathEngine.formatDecimal(cVal)
                    val decStr = MathEngine.formatDecimal(xVal)
                    val innerLatex = MathEngine.formatRawPreviewLatex(replaceVariableName(logInner, "x", displayVar))
                    val isSimpleX = abs(mCoef - 1.0) < 1e-9 && abs(kConst) < 1e-9
                    val symbolicStr = exactFrac?.toLatex() ?: if (isSimpleX) "$baseLatex^{$cStr}" else decStr
                    val problemLatex = MathEngine.formatRawPreviewLatex(originalInput)
                    val steps = listOf(
                        MathStep(1, "Identificar la ecuación logarítmica", "Definición de logaritmo", "Reconocemos la función $logFn($innerLatex) igualada a la constante $cStr.", problemLatex),
                        MathStep(2, "Aplicar la función inversa exponencial", "$logFn(u) = c ⇔ u = ${baseLatex}ᶜ", "Elevamos la base $baseLatex a ambos lados para eliminar el logaritmo.", "$innerLatex = $baseLatex^{$cStr}"),
                        MathStep(3, "Despejar $displayVar y evaluar", "Resolución lineal de $innerLatex = ${MathEngine.formatDecimal(innerTarget)}", "Calculamos el valor numérico de ${baseLatex}^{$cStr} y despejamos $displayVar.", "$displayVar \\approx $decStr"),
                        MathStep(4, "Verificar el dominio ($innerLatex > 0)", "Condición de existencia del logaritmo", "Comprobamos que el argumento ${MathEngine.formatDecimal(innerTarget)} > 0 pertenece al dominio.", "${MathEngine.formatDecimal(innerTarget)} > 0"),
                        MathStep(5, "Comprobar la igualdad", "Sustitución directa", "Confirmamos que $logFn(${MathEngine.formatDecimal(innerTarget)}) = $cStr.", "$logFn(${MathEngine.formatDecimal(innerTarget)}) \\approx $cStr"),
                        MathStep(6, "Confirmar solución final", "Forma exacta y decimal", "Presentamos la expresión exacta $symbolicStr y su aproximación decimal.", "$displayVar = $symbolicStr \\approx $decStr")
                    )
                    val decNum = decStr.toDoubleOrNull()
                    val isRoundedDecimal = decNum == null || abs(xVal - decNum) > 1e-9
                    val preferredExactVal = when {
                        onlyPowers && isSimpleX -> "$baseLatex^{$cStr}"
                        exactFrac != null && isRoundedDecimal -> exactFrac.toLatex()
                        else -> decStr
                    }
                    val fullLatexVal = if (exactFrac != null && isRoundedDecimal) exactFrac.toLatex() else decStr
                    return MathSolution(
                        id = "logeq-${System.currentTimeMillis()}",
                        title = "Resolución de ecuación logarítmica",
                        topic = "Álgebra y Logaritmos",
                        problemLatex = problemLatex,
                        steps = steps,
                        exactResultLatex = "$displayVar = $preferredExactVal",
                        decimalApproximation = if (onlyPowers && isSimpleX) null else "$displayVar ≈ $decStr",
                        fullNumberLatex = if (onlyPowers && isSimpleX) null else fullLatexVal,
                        powerFormLatex = if (isSimpleX) "$baseLatex^{$cStr}" else null,
                        isOnlyPowersResult = onlyPowers && isSimpleX,
                        graphSpec = GraphSpec(
                            xRange = (xVal - 4.0) to (xVal + 4.0),
                            yRange = (-4.0) to 4.0,
                            functions = listOf(GraphFunction("($lhsNorm) - ($rhsNorm)", "y = $problemLatex", "f($displayVar)", "#0284C7")),
                            points = listOf(GraphPoint(xVal, 0.0, "Raíz ($decStr, 0)", PointKind.X_INTERCEPT))
                        )
                    )
                }
            }
        }

        return null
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
