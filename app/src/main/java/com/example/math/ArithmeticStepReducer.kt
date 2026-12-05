package com.example.math

import com.example.model.MathSolution
import com.example.model.MathStep
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

object ArithmeticStepReducer {

    private sealed interface Expr {
        data class Num(val value: MathEngine.Fraction) : Expr
        data class Neg(val inner: Expr) : Expr
        data class Paren(val inner: Expr) : Expr
        data class Sqrt(val inner: Expr) : Expr
        data class Pow(val base: Expr, val exp: Expr) : Expr
        data class Bin(val op: Char, val left: Expr, val right: Expr) : Expr
    }

    fun solve(
        raw: String,
        preferSymbolicForm: Boolean = true,
        onlyPowers: Boolean = false
    ): MathSolution? = try {
        solveInternal(raw, preferSymbolicForm, onlyPowers)
    } catch (_: ArithmeticException) {
        null
    }

    private fun solveInternal(
        raw: String,
        preferSymbolicForm: Boolean,
        onlyPowers: Boolean
    ): MathSolution? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val tokens = tokenize(cleaned) ?: return null
        val parser = Parser(tokens)
        val initialExpr = parser.parseExpr() ?: return null
        if (parser.pos != tokens.size) return null

        val originalLatex = toLatex(initialExpr)

        // Check if top-level is (expr)^k or expr^k that evaluates cleanly to a single power
        val topPow = initialExpr as? Expr.Pow
        val topExpValue = (topPow?.exp as? Expr.Num)?.value

        if (onlyPowers) {
            solveOnlyPowersMode(initialExpr, originalLatex)?.let { return it }
        }

        val samePowerGroup = detectSamePowerSumGrouping(initialExpr)

        var current = initialExpr
        val steps = mutableListOf<MathStep>()

        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Identificar la expresión y el orden de operaciones",
                ruleApplied = "Jerarquía PEMDAS: Paréntesis → Potencias/Raíces → Multiplicación/División → Suma/Resta",
                explanation = "Analizamos la estructura completa del ejercicio para resolverlo paso a paso respetando la prioridad de cada operación.",
                mathLatex = originalLatex
            )
        )

        if (samePowerGroup != null) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Agrupar potencias idénticas manteniendo el exponente",
                    ruleApplied = "Suma de potencias iguales: k · aⁿ",
                    explanation = "Como se repiten ${samePowerGroup.count} potencias idénticas, podemos expresarlas en forma de potencia agrupada antes de calcular el número.",
                    mathLatex = "$originalLatex = ${samePowerGroup.displayLatex}"
                )
            )
        }

        var safety = 0
        var lastPowerBaseLatex: String? = null
        var lastPowerExpInt: Int? = null
        var lastPowerExpandedValue: MathEngine.Fraction? = null

        while (current !is Expr.Num && safety < 24) {
            safety++
            val beforeLatex = toLatex(current)
            val reduction = reduceOneStep(current) ?: return null
            current = reduction.nextExpr
            val afterLatex = toLatex(current)

            if (topPow != null && current is Expr.Num && topExpValue != null &&
                topExpValue.den == 1L && abs(topExpValue.num) <= 12L &&
                reduction.stepTitle.contains("potencia", ignoreCase = true)
            ) {
                // Capture the final power form right before turning into Num
                lastPowerBaseLatex = reduction.powerBaseLatex
                lastPowerExpInt = reduction.powerExpInt
                lastPowerExpandedValue = current.value
            }

            // Add the detailed calculation step for this sub-operation
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = reduction.stepTitle,
                    ruleApplied = reduction.ruleApplied,
                    explanation = reduction.explanation,
                    mathLatex = reduction.detailLatex,
                    simplificationNote = reduction.simplificationNote
                )
            )

            // If there is still an outer expression around the reduced sub-step, show the explicit substitution step!
            if (current !is Expr.Num && beforeLatex != afterLatex && reduction.showSubstitutionStep) {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Sustituir el resultado parcial en la expresión",
                        ruleApplied = "Reemplazo equivalente paso a paso",
                        explanation = "Reemplazamos el valor calculado dentro de la expresión completa para continuar con el siguiente paso.",
                        mathLatex = "$beforeLatex = $afterLatex"
                    )
                )
            }
        }

        val finalVal = (current as? Expr.Num)?.value ?: return null
        val valPowForm = SymbolicMathSolvers.toPowerFormLatex(
            finalVal,
            forceSinglePrimeExp = onlyPowers
        )
        val hasAnyPower = containsPowerNode(initialExpr)
        val effectivePowerForm = when {
            samePowerGroup != null -> samePowerGroup.displayLatex
            valPowForm != null -> valPowForm
            hasAnyPower -> originalLatex
            else -> null
        }

        if (onlyPowers) {
            val onlyPowStr = effectivePowerForm ?: finalVal.toLatex()
            val onlySteps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar la expresión a expresar en potencias",
                    ruleApplied = "Análisis numérico y factorial",
                    explanation = "Analizamos la operación para expresar el resultado final en forma de potencias.",
                    mathLatex = originalLatex
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Conservar o descomponer el resultado en potencias",
                    ruleApplied = "Teorema fundamental de la aritmética",
                    explanation = "Mantenemos el resultado en notación de potencias sin dejar un número entero expandido.",
                    mathLatex = "$originalLatex = $onlyPowStr"
                )
            )
            return MathSolution(
                id = "arithonlypow-${System.currentTimeMillis()}",
                title = "Resultado expresado en potencias",
                topic = "Aritmética y Potencias",
                problemLatex = originalLatex,
                steps = onlySteps,
                exactResultLatex = onlyPowStr,
                decimalApproximation = null,
                representedValue = null,
                fullNumberLatex = null,
                powerFormLatex = onlyPowStr,
                isOnlyPowersResult = true
            )
        }

        // Special handling when top-level expression reduced directly from base^exp to finalVal
        if (lastPowerBaseLatex != null && lastPowerExpInt != null && lastPowerExpandedValue != null) {
            val powForm = "${lastPowerBaseLatex}^{$lastPowerExpInt}"
            val fullRep = if (finalVal.den == 1L) {
                finalVal.num.toString()
            } else {
                "${finalVal.toPlain()} (≈ ${MathEngine.formatDecimal(finalVal.toDouble())})"
            }
            return MathSolution(
                id = "arithpow-${System.currentTimeMillis()}",
                title = "Resolución paso a paso con potencia",
                topic = "Aritmética y Potencias",
                problemLatex = originalLatex,
                steps = steps,
                exactResultLatex = if (preferSymbolicForm) powForm else finalVal.toLatex(),
                decimalApproximation = MathEngine.formatDecimal(finalVal.toDouble()),
                representedValue = if (preferSymbolicForm) fullRep else powForm,
                fullNumberLatex = finalVal.toLatex(),
                powerFormLatex = powForm,
                isOnlyPowersResult = false
            )
        }

        // If the final step didn't explicitly end with "= finalResult", or if we want a closing verification step
        val lastMath = steps.lastOrNull()?.mathLatex.orEmpty()
        if (!lastMath.endsWith(finalVal.toLatex()) || steps.size < 6) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Verificar el resultado final",
                    ruleApplied = if (finalVal.den == 1L) "Comprobación de resultado entero exacto" else "Fracción irreducible (MCD = 1)",
                    explanation = if (finalVal.den == 1L) {
                        "Confirmamos que cada operación respetó la jerarquía PEMDAS y los signos, obteniendo ${finalVal.num}."
                    } else {
                        "Confirmamos que la fracción ${finalVal.toPlain()} es irreducible y equivale a ${MathEngine.formatDecimal(finalVal.toDouble())}."
                    },
                    mathLatex = "$originalLatex = ${finalVal.toLatex()}",
                    simplificationNote = if (finalVal.gcdUsed > 1L) {
                        "Se dividió numerador y denominador entre ${finalVal.gcdUsed}."
                    } else null
                )
            )
        }

        if (effectivePowerForm != null && samePowerGroup == null) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Conservar la equivalencia en potencias",
                    ruleApplied = "Expresión con potencias y descomposición factorial",
                    explanation = "Mantenemos también la expresión en forma de potencia junto al resultado numérico ${finalVal.toPlain()}.",
                    mathLatex = "${finalVal.toLatex()} = $effectivePowerForm"
                )
            )
        }

        return MathSolution(
            id = "arith-${System.currentTimeMillis()}",
            title = if (hasAnyPower) "Resolución con potencias paso a paso" else "Resolución aritmética paso a paso",
            topic = if (hasAnyPower) "Aritmética y Potencias" else "Aritmética y Jerarquía de Operaciones",
            problemLatex = originalLatex,
            steps = steps,
            exactResultLatex = finalVal.toLatex(),
            decimalApproximation = MathEngine.formatDecimal(finalVal.toDouble()),
            representedValue = effectivePowerForm,
            fullNumberLatex = finalVal.toLatex(),
            powerFormLatex = effectivePowerForm,
            isOnlyPowersResult = false
        )
    }

    private fun evalExprExact(expr: Expr): MathEngine.Fraction? = when (expr) {
        is Expr.Num -> expr.value
        is Expr.Neg -> evalExprExact(expr.inner)?.let { -it }
        is Expr.Paren -> evalExprExact(expr.inner)
        is Expr.Sqrt -> {
            val v = evalExprExact(expr.inner) ?: return null
            if (v.num < 0L) return null
            val rn = sqrt(v.num.toDouble()).roundToLong()
            val rd = sqrt(v.den.toDouble()).roundToLong()
            if (rn * rn == v.num && rd * rd == v.den) MathEngine.Fraction(rn, rd) else null
        }
        is Expr.Pow -> {
            val b = evalExprExact(expr.base) ?: return null
            val e = evalExprExact(expr.exp) ?: return null
            if (e.den != 1L || abs(e.num) > 12L || (b.num == 0L && e.num < 0L)) return null
            b.pow(e.num.toInt())
        }
        is Expr.Bin -> {
            val l = evalExprExact(expr.left) ?: return null
            val r = evalExprExact(expr.right) ?: return null
            when (expr.op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> if (r.num == 0L) null else l / r
                else -> null
            }
        }
    }

    private fun containsPowerNode(expr: Expr): Boolean = when (expr) {
        is Expr.Pow -> true
        is Expr.Neg -> containsPowerNode(expr.inner)
        is Expr.Paren -> containsPowerNode(expr.inner)
        is Expr.Sqrt -> containsPowerNode(expr.inner)
        is Expr.Bin -> containsPowerNode(expr.left) || containsPowerNode(expr.right)
        is Expr.Num -> false
    }

    private data class SamePowerGrouping(
        val count: Int,
        val baseLatex: String,
        val expInt: Int,
        val groupedLatex: String,
        val combinedPowerLatex: String?,
        val displayLatex: String
    )

    private fun detectSamePowerSumGrouping(expr: Expr): SamePowerGrouping? {
        val terms = mutableListOf<Expr>()
        fun collectAdd(e: Expr): Boolean = when (e) {
            is Expr.Paren -> collectAdd(e.inner)
            is Expr.Bin -> if (e.op == '+') collectAdd(e.left) && collectAdd(e.right) else false
            is Expr.Pow -> {
                terms.add(e)
                true
            }
            else -> false
        }
        if (!collectAdd(expr) || terms.size < 2) return null

        val firstPow = terms.first() as? Expr.Pow ?: return null
        val firstBaseVal = evalExprExact(firstPow.base) ?: return null
        val firstExpVal = evalExprExact(firstPow.exp) ?: return null
        if (firstExpVal.den != 1L || firstExpVal.num !in 1L..12L) return null
        val expInt = firstExpVal.num.toInt()
        val rawBaseLatex = toLatex(firstPow.base)
        val baseLatex = if (firstBaseVal.den == 1L && firstBaseVal.num >= 0L) {
            firstBaseVal.num.toString()
        } else {
            "($rawBaseLatex)"
        }

        for (t in terms.drop(1)) {
            val p = t as? Expr.Pow ?: return null
            val bVal = evalExprExact(p.base) ?: return null
            val eVal = evalExprExact(p.exp) ?: return null
            if (bVal != firstBaseVal || eVal != firstExpVal) return null
        }

        val count = terms.size
        val groupedLatex = "$count \\times $baseLatex^{$expInt}"
        var combinedPowerLatex: String? = null
        if (firstBaseVal.den == 1L && firstBaseVal.num > 1L) {
            var rem = count.toLong()
            var extraPow = 0
            while (rem > 1L && rem % firstBaseVal.num == 0L) {
                rem /= firstBaseVal.num
                extraPow++
            }
            if (rem == 1L && extraPow >= 1) {
                combinedPowerLatex = "$baseLatex^{${expInt + extraPow}}"
            }
        }
        val displayLatex = if (combinedPowerLatex != null) {
            "$groupedLatex = $combinedPowerLatex"
        } else {
            groupedLatex
        }
        return SamePowerGrouping(
            count = count,
            baseLatex = baseLatex,
            expInt = expInt,
            groupedLatex = groupedLatex,
            combinedPowerLatex = combinedPowerLatex,
            displayLatex = displayLatex
        )
    }

    private fun solveOnlyPowersMode(initialExpr: Expr, originalLatex: String): MathSolution? {
        if (!containsPowerNode(initialExpr)) return null

        var unwrapped = initialExpr
        while (unwrapped is Expr.Paren) unwrapped = unwrapped.inner

        // Case 0: Sum of identical powers like 2^2 + 2^2 -> 2 * 2^2 = 2^3
        detectSamePowerSumGrouping(unwrapped)?.let { group ->
            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar las potencias repetidas en la suma",
                    ruleApplied = "Modo solo potencias: suma de potencias iguales",
                    explanation = "Contamos cuántas veces se repite exactamente la misma potencia ${group.baseLatex}^{${group.expInt}}.",
                    mathLatex = originalLatex
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Expresar la suma repetida como multiplicación por la potencia",
                    ruleApplied = "aⁿ + aⁿ + … (k veces) = k · aⁿ",
                    explanation = "Agrupamos los ${group.count} sumandos iguales manteniendo la potencia sin desarrollar.",
                    mathLatex = "$originalLatex = ${group.groupedLatex}"
                )
            )
            if (group.combinedPowerLatex != null) {
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Unificar potencias de igual base",
                        ruleApplied = "Producto de potencias de igual base: aᵐ · aⁿ = aᵐ⁺ⁿ",
                        explanation = "Sumamos los exponentes de la base ${group.baseLatex} para dejar la expresión compacta en potencia.",
                        mathLatex = "${group.groupedLatex} = ${group.combinedPowerLatex}"
                    )
                )
            }
            return MathSolution(
                id = "powonly-same-${System.currentTimeMillis()}",
                title = "Resolución en modo solo potencias",
                topic = "Aritmética y Potencias",
                problemLatex = originalLatex,
                steps = steps,
                exactResultLatex = group.displayLatex,
                decimalApproximation = null,
                representedValue = null,
                fullNumberLatex = null,
                powerFormLatex = group.displayLatex,
                isOnlyPowersResult = true
            )
        }

        // Case A: Top-level power like (3 + 4)^2 -> reduce base to 7, stop at 7^{2} without expanding to 49
        val unwrappedPow = unwrapped as? Expr.Pow
        if (unwrappedPow != null) {
            val expVal = evalExprExact(unwrappedPow.exp) ?: return null
            if (expVal.den != 1L || abs(expVal.num) > 12L) return null
            val expInt = expVal.num.toInt()
            var baseExpr = unwrappedPow.base
            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar la potencia a conservar",
                    ruleApplied = "Modo solo potencias: resolver la base sin expandir el exponente",
                    explanation = "Simplificamos primero las operaciones dentro de la base y conservamos el exponente $expInt al final.",
                    mathLatex = originalLatex
                )
            )
            var safety = 0
            while (baseExpr !is Expr.Num && safety < 20) {
                safety++
                if (baseExpr is Expr.Paren && baseExpr.inner is Expr.Num) {
                    baseExpr = baseExpr.inner
                    break
                }
                val before = toLatex(Expr.Pow(baseExpr, unwrappedPow.exp))
                val red = reduceOneStep(baseExpr) ?: return null
                baseExpr = red.nextExpr
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = red.stepTitle,
                        ruleApplied = red.ruleApplied,
                        explanation = red.explanation,
                        mathLatex = red.detailLatex,
                        simplificationNote = red.simplificationNote
                    )
                )
                val after = toLatex(Expr.Pow(baseExpr, unwrappedPow.exp))
                if (before != after && red.showSubstitutionStep) {
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Sustituir en la expresión de potencia",
                            ruleApplied = "Reemplazo equivalente",
                            explanation = "Sustituimos el valor simplificado manteniendo el exponente $expInt.",
                            mathLatex = "$before = $after"
                        )
                    )
                }
            }
            val baseFrac = (baseExpr as? Expr.Num)?.value ?: return null
            val baseLatex = if (baseFrac.den == 1L && baseFrac.num >= 0L) baseFrac.num.toString() else "(${baseFrac.toLatex()})"
            val powResult = "$baseLatex^{$expInt}"
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Mantener el resultado únicamente en potencia",
                    ruleApplied = "Modo solo potencias",
                    explanation = "Dejamos $powResult como resultado final en potencia sin desarrollar el número completo.",
                    mathLatex = powResult
                )
            )
            return MathSolution(
                id = "powonly-top-${System.currentTimeMillis()}",
                title = "Resolución en modo solo potencias",
                topic = "Aritmética y Potencias",
                problemLatex = originalLatex,
                steps = steps,
                exactResultLatex = powResult,
                decimalApproximation = null,
                representedValue = null,
                fullNumberLatex = null,
                powerFormLatex = powResult,
                isOnlyPowersResult = true
            )
        }

        // Case B: Multi-power expressions like 6^2 - 4^5 -> prime-power decomposition & factorization
        val finalVal = evalExprExact(initialExpr) ?: return null
        val finalPowLatex = SymbolicMathSolvers.toPowerFormLatex(finalVal, forceSinglePrimeExp = true)
            ?: return null

        val bin = initialExpr as? Expr.Bin
        if (bin != null && (bin.op == '+' || bin.op == '-') &&
            bin.left is Expr.Pow && bin.right is Expr.Pow
        ) {
            val lBase = evalExprExact(bin.left.base)
            val lExp = evalExprExact(bin.left.exp)
            val rBase = evalExprExact(bin.right.base)
            val rExp = evalExprExact(bin.right.exp)
            if (lBase != null && lExp != null && rBase != null && rExp != null &&
                lBase.den == 1L && lBase.num > 1L && lExp.den == 1L && lExp.num in 1L..12L &&
                rBase.den == 1L && rBase.num > 1L && rExp.den == 1L && rExp.num in 1L..12L
            ) {
                val lFactors = SymbolicMathSolvers.primeFactorPowers(lBase.num)
                val rFactors = SymbolicMathSolvers.primeFactorPowers(rBase.num)
                val lScaled = lFactors.associate { (p, e) -> p to (e * lExp.num.toInt()) }
                val rScaled = rFactors.associate { (p, e) -> p to (e * rExp.num.toInt()) }
                val opLatex = if (bin.op == '+') "+" else "-"

                fun formatFactorMap(map: Map<Long, Int>): String =
                    map.entries.sortedBy { it.key }.joinToString(" \\times ") { (p, e) -> "$p^{$e}" }

                val lBaseDecomp = if (lFactors.size == 1 && lFactors[0].second == 1) {
                    "${lBase.num}"
                } else {
                    lFactors.joinToString(" \\times ") { (p, e) -> if (e == 1) "$p" else "$p^{$e}" }
                }
                val rBaseDecomp = if (rFactors.size == 1 && rFactors[0].second == 1) {
                    "${rBase.num}"
                } else {
                    rFactors.joinToString(" \\times ") { (p, e) -> if (e == 1) "$p" else "$p^{$e}" }
                }
                val lPowExpanded = formatFactorMap(lScaled)
                val rPowExpanded = formatFactorMap(rScaled)

                val commonPrimes = lScaled.keys.intersect(rScaled.keys)
                    .associateWith { p -> minOf(lScaled.getValue(p), rScaled.getValue(p)) }
                    .filterValues { it > 0 }

                val steps = mutableListOf(
                    MathStep(
                        stepNumber = 1,
                        title = "Identificar las potencias de la expresión",
                        ruleApplied = "Modo solo potencias: descomposición de bases",
                        explanation = "Trabajamos directamente con las bases y exponentes sin expandir a números enteros completos.",
                        mathLatex = originalLatex
                    ),
                    MathStep(
                        stepNumber = 2,
                        title = "Factorizar cada base en números primos",
                        ruleApplied = "Descomposición en factores primos",
                        explanation = "Expresamos las bases ${lBase.num} y ${rBase.num} como productos de potencias primas.",
                        mathLatex = "${lBase.num} = $lBaseDecomp,\\qquad ${rBase.num} = $rBaseDecomp"
                    ),
                    MathStep(
                        stepNumber = 3,
                        title = "Aplicar potencia de un producto y potencia de una potencia",
                        ruleApplied = "(a·b)ⁿ = aⁿ·bⁿ y (aᵐ)ⁿ = aᵐ·ⁿ",
                        explanation = "Multiplicamos cada exponente interno por el exponente externo correspondiente.",
                        mathLatex = "$originalLatex = $lPowExpanded $opLatex $rPowExpanded"
                    )
                )

                if (commonPrimes.isNotEmpty()) {
                    val gcdLatex = formatFactorMap(commonPrimes)
                    val lRem = lScaled.mapValues { (p, e) -> e - (commonPrimes[p] ?: 0) }.filterValues { it > 0 }
                    val rRem = rScaled.mapValues { (p, e) -> e - (commonPrimes[p] ?: 0) }.filterValues { it > 0 }
                    val lRemLatex = if (lRem.isEmpty()) "1" else formatFactorMap(lRem)
                    val rRemLatex = if (rRem.isEmpty()) "1" else formatFactorMap(rRem)
                    steps.add(
                        MathStep(
                            stepNumber = 4,
                            title = "Extraer el factor común en potencias",
                            ruleApplied = "Factorización por máximo común divisor en potencias",
                            explanation = "Sacamos factor común $gcdLatex para reducir los exponentes interiores.",
                            mathLatex = "$lPowExpanded $opLatex $rPowExpanded = $gcdLatex \\cdot \\left($lRemLatex $opLatex $rRemLatex\\right)"
                        )
                    )
                    val gcdNum = commonPrimes.entries.fold(1L) { acc, (p, e) ->
                        var r = acc
                        repeat(e) { r *= p }
                        r
                    }
                    val innerFrac = MathEngine.Fraction(finalVal.num / gcdNum, 1L)
                    val innerPow = SymbolicMathSolvers.toPowerFormLatex(innerFrac, forceSinglePrimeExp = true)
                        ?: innerFrac.toLatex()
                    steps.add(
                        MathStep(
                            stepNumber = 5,
                            title = "Factorizar el término residual en potencias",
                            ruleApplied = "Reducción del paréntesis a potencias primas",
                            explanation = "Expresamos el factor restante dentro del paréntesis como producto de potencias.",
                            mathLatex = "\\left($lRemLatex $opLatex $rRemLatex\\right) = $innerPow"
                        )
                    )
                }

                if (commonPrimes.isEmpty() && finalPowLatex.endsWith("^{1}")) {
                    val preservedLatex = "$lPowExpanded $opLatex $rPowExpanded"
                    steps.add(
                        MathStep(
                            stepNumber = steps.size + 1,
                            title = "Conservar la suma o resta en potencias",
                            ruleApplied = "Sin factor común entre potencias",
                            explanation = "Como las bases primas no comparten factores comunes ni forman una potencia exacta mayor, conservamos las potencias sin expandir.",
                            mathLatex = "$originalLatex = $preservedLatex"
                        )
                    )
                    return MathSolution(
                        id = "powonly-bin-keep-${System.currentTimeMillis()}",
                        title = "Resolución en modo solo potencias",
                        topic = "Aritmética y Potencias",
                        problemLatex = originalLatex,
                        steps = steps,
                        exactResultLatex = preservedLatex,
                        decimalApproximation = null,
                        representedValue = null,
                        fullNumberLatex = null,
                        powerFormLatex = preservedLatex,
                        isOnlyPowersResult = true
                    )
                }

                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Resultado final expresado únicamente en potencias",
                        ruleApplied = "Modo solo potencias (sin número completo)",
                        explanation = "Agrupamos los factores finales para expresar toda la solución exclusivamente en potencias.",
                        mathLatex = "$originalLatex = $finalPowLatex"
                    )
                )

                return MathSolution(
                    id = "powonly-bin-${System.currentTimeMillis()}",
                    title = "Resolución en modo solo potencias",
                    topic = "Aritmética y Potencias",
                    problemLatex = originalLatex,
                    steps = steps,
                    exactResultLatex = finalPowLatex,
                    decimalApproximation = null,
                    representedValue = null,
                    fullNumberLatex = null,
                    powerFormLatex = finalPowLatex,
                    isOnlyPowersResult = true
                )
            }
        }

        // General fallback for any other expression with powers in onlyPowers mode
        val fallbackPow = if (finalPowLatex.endsWith("^{1}")) originalLatex else finalPowLatex
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la expresión con potencias",
                ruleApplied = "Modo solo potencias",
                explanation = "Analizamos la operación para expresar el resultado final exclusivamente como potencias.",
                mathLatex = originalLatex
            ),
            MathStep(
                stepNumber = 2,
                title = "Conservar o expresar el resultado en potencias",
                ruleApplied = "Factorización en potencias",
                explanation = "Mantenemos las potencias y sus factores primos sin mostrar el número entero desarrollado.",
                mathLatex = "$originalLatex = $fallbackPow"
            )
        )
        return MathSolution(
            id = "powonly-gen-${System.currentTimeMillis()}",
            title = "Resolución en modo solo potencias",
            topic = "Aritmética y Potencias",
            problemLatex = originalLatex,
            steps = steps,
            exactResultLatex = fallbackPow,
            decimalApproximation = null,
            representedValue = null,
            fullNumberLatex = null,
            powerFormLatex = fallbackPow,
            isOnlyPowersResult = true
        )
    }

    private data class StepReduction(
        val nextExpr: Expr,
        val stepTitle: String,
        val ruleApplied: String,
        val explanation: String,
        val detailLatex: String,
        val showSubstitutionStep: Boolean = true,
        val simplificationNote: String? = null,
        val powerBaseLatex: String? = null,
        val powerExpInt: Int? = null
    )

    private fun reduceOneStep(expr: Expr): StepReduction? {
        // Priority 1: Resolve innermost parentheses containing a non-Num, or unwrap Paren(Num)
        reduceParen(expr)?.let { return it }
        // Priority 2: Resolve unary minus on Num if it's inside an operation or standalone
        reduceUnaryMinus(expr)?.let { return it }
        // Priority 3: Resolve Pow or Sqrt whose operands are Num
        reducePowerOrSqrt(expr)?.let { return it }
        // Priority 4: Resolve leftmost * or / whose operands are Num
        reduceMulDiv(expr)?.let { return it }
        // Priority 5: Resolve leftmost + or - whose operands are Num
        reduceAddSub(expr)?.let { return it }
        return null
    }

    private fun reduceParen(expr: Expr): StepReduction? {
        return when (expr) {
            is Expr.Paren -> {
                if (expr.inner is Expr.Num) {
                    val v = expr.inner.value
                    StepReduction(
                        nextExpr = Expr.Num(v),
                        stepTitle = "Eliminar paréntesis ya resuelto",
                        ruleApplied = "Simplificación de agrupación",
                        explanation = "Como dentro del paréntesis ya queda un único valor (${v.toPlain()}), retiramos los paréntesis.",
                        detailLatex = "(${v.toLatex()}) = ${v.toLatex()}",
                        showSubstitutionStep = false
                    )
                } else {
                    val innerRed = reduceOneStep(expr.inner) ?: return null
                    val newInner = innerRed.nextExpr
                    val unwrapped = if (newInner is Expr.Num) newInner else Expr.Paren(newInner)
                    innerRed.copy(nextExpr = unwrapped)
                }
            }
            is Expr.Neg -> reduceParen(expr.inner)?.let { it.copy(nextExpr = Expr.Neg(it.nextExpr)) }
            is Expr.Sqrt -> reduceParen(expr.inner)?.let { it.copy(nextExpr = Expr.Sqrt(it.nextExpr)) }
            is Expr.Pow -> {
                val skipBaseParen = expr.base is Expr.Paren && expr.base.inner is Expr.Num &&
                    (expr.base.inner.value.num < 0L || expr.base.inner.value.den != 1L)
                val baseRed = if (skipBaseParen) null else reduceParen(expr.base)?.let {
                    it.copy(nextExpr = Expr.Pow(it.nextExpr, expr.exp))
                }
                baseRed ?: reduceParen(expr.exp)?.let { it.copy(nextExpr = Expr.Pow(expr.base, it.nextExpr)) }
            }
            is Expr.Bin -> reduceParen(expr.left)?.let { it.copy(nextExpr = Expr.Bin(expr.op, it.nextExpr, expr.right)) }
                ?: reduceParen(expr.right)?.let { it.copy(nextExpr = Expr.Bin(expr.op, expr.left, it.nextExpr)) }
            is Expr.Num -> null
        }
    }

    private fun reduceUnaryMinus(expr: Expr): StepReduction? {
        return when (expr) {
            is Expr.Neg -> {
                if (expr.inner is Expr.Num) {
                    val neg = -expr.inner.value
                    StepReduction(
                        nextExpr = Expr.Num(neg),
                        stepTitle = "Aplicar signo negativo",
                        ruleApplied = "Opuesto aditivo",
                        explanation = "Aplicamos el signo negativo al valor ${expr.inner.value.toPlain()}.",
                        detailLatex = "-${expr.inner.value.toLatex()} = ${neg.toLatex()}",
                        showSubstitutionStep = false
                    )
                } else {
                    reduceUnaryMinus(expr.inner)?.let { it.copy(nextExpr = Expr.Neg(it.nextExpr)) }
                }
            }
            is Expr.Sqrt -> reduceUnaryMinus(expr.inner)?.let { it.copy(nextExpr = Expr.Sqrt(it.nextExpr)) }
            is Expr.Pow -> reduceUnaryMinus(expr.base)?.let { it.copy(nextExpr = Expr.Pow(it.nextExpr, expr.exp)) }
                ?: reduceUnaryMinus(expr.exp)?.let { it.copy(nextExpr = Expr.Pow(expr.base, it.nextExpr)) }
            is Expr.Bin -> reduceUnaryMinus(expr.left)?.let { it.copy(nextExpr = Expr.Bin(expr.op, it.nextExpr, expr.right)) }
                ?: reduceUnaryMinus(expr.right)?.let { it.copy(nextExpr = Expr.Bin(expr.op, expr.left, it.nextExpr)) }
            else -> null
        }
    }

    private fun unwrapPowOperand(e: Expr): MathEngine.Fraction? = when (e) {
        is Expr.Num -> e.value
        is Expr.Paren -> (e.inner as? Expr.Num)?.value
        else -> null
    }

    private fun reducePowerOrSqrt(expr: Expr): StepReduction? {
        return when (expr) {
            is Expr.Pow -> {
                val b = unwrapPowOperand(expr.base)
                val e = unwrapPowOperand(expr.exp)
                if (b != null && e != null) {
                    if (e.den != 1L || abs(e.num) > 12L || (b.num == 0L && e.num < 0L)) return null
                    val expInt = e.num.toInt()
                    val res = b.pow(expInt)
                    val baseDisplay = if (b.den == 1L && b.num >= 0) b.num.toString() else "(${b.toLatex()})"
                    val detail = buildDetailedPowerStepsLatex(b, expInt, res)

                    StepReduction(
                        nextExpr = Expr.Num(res),
                        stepTitle = "Desarrollar la potencia $baseDisplay^$expInt",
                        ruleApplied = "Definición de potencia: multiplicar la base $expInt veces",
                        explanation = if (expInt >= 2) {
                            "Antes de combinar con otros términos, desarrollamos $baseDisplay^$expInt paso a paso como producto repetido."
                        } else {
                            "Evaluamos la potencia $baseDisplay^$expInt aplicando las reglas de exponentes."
                        },
                        detailLatex = detail,
                        showSubstitutionStep = true,
                        powerBaseLatex = baseDisplay,
                        powerExpInt = expInt
                    )
                } else {
                    reducePowerOrSqrt(expr.base)?.let { it.copy(nextExpr = Expr.Pow(it.nextExpr, expr.exp)) }
                        ?: reducePowerOrSqrt(expr.exp)?.let { it.copy(nextExpr = Expr.Pow(expr.base, it.nextExpr)) }
                }
            }
            is Expr.Sqrt -> {
                if (expr.inner is Expr.Num) {
                    val v = expr.inner.value
                    if (v.num < 0L) return null
                    val rn = sqrt(v.num.toDouble()).roundToLong()
                    val rd = sqrt(v.den.toDouble()).roundToLong()
                    if (rn * rn != v.num || rd * rd != v.den) return null
                    val res = MathEngine.Fraction(rn, rd)
                    val detail = if (v.den == 1L && rn > 1L) {
                        "\\sqrt{${v.num}} = \\sqrt{${rn}^{2}} = $rn"
                    } else {
                        "\\sqrt{${v.toLatex()}} = ${res.toLatex()}"
                    }
                    StepReduction(
                        nextExpr = Expr.Num(res),
                        stepTitle = "Calcular la raíz cuadrada exacta",
                        ruleApplied = "Operación inversa de la potencia al cuadrado",
                        explanation = "Expresamos el radicando como potencia al cuadrado para extraer su raíz exacta.",
                        detailLatex = detail,
                        showSubstitutionStep = true
                    )
                } else {
                    reducePowerOrSqrt(expr.inner)?.let { it.copy(nextExpr = Expr.Sqrt(it.nextExpr)) }
                }
            }
            is Expr.Neg -> reducePowerOrSqrt(expr.inner)?.let { it.copy(nextExpr = Expr.Neg(it.nextExpr)) }
            is Expr.Bin -> reducePowerOrSqrt(expr.left)?.let { it.copy(nextExpr = Expr.Bin(expr.op, it.nextExpr, expr.right)) }
                ?: reducePowerOrSqrt(expr.right)?.let { it.copy(nextExpr = Expr.Bin(expr.op, expr.left, it.nextExpr)) }
            else -> null
        }
    }

    private fun reduceMulDiv(expr: Expr): StepReduction? {
        if (expr !is Expr.Bin) return null

        // Check left child first
        reduceMulDiv(expr.left)?.let {
            return it.copy(nextExpr = Expr.Bin(expr.op, it.nextExpr, expr.right))
        }

        if ((expr.op == '*' || expr.op == '/') && expr.left is Expr.Num && expr.right is Expr.Num) {
            val l = expr.left.value
            val r = expr.right.value
            if (expr.op == '/' && r.num == 0L) return null
            val res = if (expr.op == '*') l * r else l / r

            val detail = if (expr.op == '*') {
                if (l.den == 1L && r.den == 1L) {
                    "${l.toLatex()} \\times ${r.toLatex()} = ${res.toLatex()}"
                } else {
                    val rawNum = l.num * r.num
                    val rawDen = l.den * r.den
                    val baseStep = "\\frac{${l.num} \\times ${r.num}}{${l.den} \\times ${r.den}} = \\frac{$rawNum}{$rawDen}"
                    if (res.gcdUsed > 1L) "$baseStep = ${res.toLatex()}" else baseStep
                }
            } else {
                if (l.den == 1L && r.den == 1L && res.den == 1L) {
                    "${l.toLatex()} \\div ${r.toLatex()} = ${res.toLatex()}"
                } else if (l.den == 1L && r.den == 1L) {
                    "\\frac{${l.num}}{${r.num}} = ${res.toLatex()}"
                } else {
                    val inv = MathEngine.Fraction(r.den, r.num)
                    val rawNum = l.num * inv.num
                    val rawDen = l.den * inv.den
                    "${l.toLatex()} \\div ${r.toLatex()} = ${l.toLatex()} \\times ${inv.toLatex()} = \\frac{$rawNum}{$rawDen} = ${res.toLatex()}"
                }
            }

            return StepReduction(
                nextExpr = Expr.Num(res),
                stepTitle = if (expr.op == '*') "Realizar la multiplicación" else "Realizar la división",
                ruleApplied = if (expr.op == '*') {
                    "Prioridad de multiplicación (izquierda a derecha)"
                } else {
                    "Prioridad de división y simplificación irreducible"
                },
                explanation = if (expr.op == '*') {
                    "Multiplicamos ${l.toPlain()} por ${r.toPlain()} antes de continuar con sumas o restas."
                } else {
                    "Dividimos ${l.toPlain()} entre ${r.toPlain()} simplificando la fracción resultante."
                },
                detailLatex = detail,
                showSubstitutionStep = true,
                simplificationNote = if (res.gcdUsed > 1L) "Simplificado por MCD = ${res.gcdUsed}." else null
            )
        }

        // Wait: in left-associative AST for a + b * c, expr.op is '+' and expr.right is b * c.
        // We MUST allow reducing mul/div in right child when parent is '+' or '-'!
        reduceMulDiv(expr.right)?.let {
            return it.copy(nextExpr = Expr.Bin(expr.op, expr.left, it.nextExpr))
        }
        return null
    }

    private fun reduceAddSub(expr: Expr): StepReduction? {
        if (expr !is Expr.Bin) return null

        // Left-to-right for + and -
        reduceAddSub(expr.left)?.let {
            return it.copy(nextExpr = Expr.Bin(expr.op, it.nextExpr, expr.right))
        }

        if ((expr.op == '+' || expr.op == '-') && expr.left is Expr.Num && expr.right is Expr.Num) {
            val l = expr.left.value
            val r = expr.right.value
            val res = if (expr.op == '+') l + r else l - r
            val opSym = if (expr.op == '+') "+" else "-"

            val detail = when {
                l.den == 1L && r.den == 1L && expr.op == '-' && l.num >= 0 && r.num > l.num -> {
                    // Pedagogical sign-comparison step for e.g. 36 - 1024 = -(1024 - 36) = -988
                    "${l.num} - ${r.num} = -(${r.num} - ${l.num}) = ${res.toLatex()}"
                }
                l.den == 1L && r.den == 1L -> {
                    "${l.toLatex()} $opSym ${r.toLatex()} = ${res.toLatex()}"
                }
                else -> {
                    val cd = MathEngine.lcm(l.den, r.den)
                    val lScaled = l.num * (cd / l.den)
                    val rScaled = r.num * (cd / r.den)
                    val combined = if (expr.op == '+') lScaled + rScaled else lScaled - rScaled
                    val unsimplified = "\\frac{$lScaled}{$cd} $opSym \\frac{$rScaled}{$cd} = \\frac{$combined}{$cd}"
                    if (res.gcdUsed > 1L || res.den == 1L) "$unsimplified = ${res.toLatex()}" else unsimplified
                }
            }

            return StepReduction(
                nextExpr = Expr.Num(res),
                stepTitle = if (expr.op == '+') "Realizar la suma" else "Realizar la resta",
                ruleApplied = if (l.den != 1L || r.den != 1L) {
                    "Mínimo común múltiplo de denominadores (MCM = ${MathEngine.lcm(l.den, r.den)})"
                } else if (expr.op == '-' && l.num >= 0 && r.num > l.num) {
                    "Resta de enteros: signo del mayor valor absoluto"
                } else {
                    "Suma y resta de izquierda a derecha"
                },
                explanation = if (expr.op == '-' && l.num >= 0 && r.num > l.num) {
                    "Como ${r.num} es mayor que ${l.num}, conservamos el signo negativo y restamos ${r.num} − ${l.num}."
                } else if (l.den != 1L || r.den != 1L) {
                    "Llevamos ambas fracciones al mismo denominador común y operamos los numeradores."
                } else {
                    "Calculamos la operación indicada manteniendo el orden de izquierda a derecha."
                },
                detailLatex = detail,
                showSubstitutionStep = true,
                simplificationNote = if (res.gcdUsed > 1L) "Fracción reducida por MCD = ${res.gcdUsed}." else null
            )
        }

        reduceAddSub(expr.right)?.let {
            return it.copy(nextExpr = Expr.Bin(expr.op, expr.left, it.nextExpr))
        }
        return null
    }

    private fun buildDetailedPowerStepsLatex(
        base: MathEngine.Fraction,
        exp: Int,
        result: MathEngine.Fraction
    ): String {
        val bStr = if (base.den == 1L && base.num >= 0) base.num.toString() else "(${base.toLatex()})"
        return when {
            exp == 0 -> "$bStr^{0} = 1"
            exp == 1 -> "$bStr^{1} = ${result.toLatex()}"
            exp == 2 -> "$bStr^{2} = $bStr \\times $bStr = ${result.toLatex()}"
            exp in 3..6 && base.den == 1L && abs(base.num) <= 20L -> {
                val multChain = List(exp) { bStr }.joinToString(" \\times ")
                val pairVal = base.num * base.num
                val partialChain = when (exp) {
                    3 -> "$pairVal \\times $bStr"
                    4 -> "$pairVal \\times $pairVal"
                    5 -> {
                        val fourth = pairVal * pairVal
                        "$pairVal \\times $pairVal \\times $bStr = $fourth \\times $bStr"
                    }
                    else -> {
                        val fourth = pairVal * pairVal
                        "$pairVal \\times $pairVal \\times $pairVal = $fourth \\times $pairVal"
                    }
                }
                "$bStr^{$exp} = $multChain = $partialChain = ${result.toLatex()}"
            }
            exp < 0 -> {
                val posE = abs(exp)
                val denomRes = base.pow(posE)
                "$bStr^{$exp} = \\frac{1}{$bStr^{$posE}} = \\frac{1}{${denomRes.toLatex()}} = ${result.toLatex()}"
            }
            else -> "$bStr^{$exp} = ${result.toLatex()}"
        }
    }

    private fun toLatex(expr: Expr): String = when (expr) {
        is Expr.Num -> expr.value.toLatex()
        is Expr.Neg -> "-${toLatex(expr.inner)}"
        is Expr.Paren -> "(${toLatex(expr.inner)})"
        is Expr.Sqrt -> "\\sqrt{${toLatex(expr.inner)}}"
        is Expr.Pow -> {
            val baseTex = when (expr.base) {
                is Expr.Num -> if (expr.base.value.den == 1L && expr.base.value.num >= 0) {
                    expr.base.value.num.toString()
                } else {
                    "(${expr.base.value.toLatex()})"
                }
                else -> toLatex(expr.base)
            }
            val expTex = toLatex(expr.exp)
            "$baseTex^{$expTex}"
        }
        is Expr.Bin -> {
            val l = toLatex(expr.left)
            val r = toLatex(expr.right)
            when (expr.op) {
                '+' -> "$l + $r"
                '-' -> "$l - $r"
                '*' -> "$l \\times $r"
                '/' -> if (expr.left is Expr.Num && expr.right is Expr.Num &&
                    expr.left.value.den == 1L && expr.right.value.den == 1L
                ) {
                    "\\frac{$l}{$r}"
                } else {
                    "$l \\div $r"
                }
                else -> "$l ${expr.op} $r"
            }
        }
    }

    private class Parser(private val tokens: List<String>) {
        var pos = 0

        fun peek() = tokens.getOrNull(pos)

        fun parseExpr(): Expr? {
            var left = parseTerm() ?: return null
            while (peek() == "+" || peek() == "-") {
                val op = tokens[pos++][0]
                val right = parseTerm() ?: return null
                left = Expr.Bin(op, left, right)
            }
            return left
        }

        private fun parseTerm(): Expr? {
            var left = parseUnary() ?: return null
            while (peek() == "*" || peek() == "/") {
                val op = tokens[pos++][0]
                val right = parseUnary() ?: return null
                left = if (op == '/' && left is Expr.Num && right is Expr.Num &&
                    left.value.den == 1L && right.value.den == 1L &&
                    right.value.num > 1L && MathEngine.gcd(left.value.num, right.value.num) == 1L
                ) {
                    Expr.Num(MathEngine.Fraction(left.value.num, right.value.num))
                } else {
                    Expr.Bin(op, left, right)
                }
            }
            return left
        }

        private fun parseUnary(): Expr? {
            val t = peek() ?: return null
            return when (t) {
                "-" -> {
                    pos++
                    val inner = parseUnary() ?: return null
                    if (inner is Expr.Num) Expr.Num(-inner.value) else Expr.Neg(inner)
                }
                "+" -> {
                    pos++
                    parseUnary()
                }
                else -> parsePower()
            }
        }

        private fun parsePower(): Expr? {
            val base = parsePrimary() ?: return null
            if (peek() == "^") {
                pos++
                val exp = parseUnary() ?: return null
                return Expr.Pow(base, exp)
            }
            return base
        }

        private fun parsePrimary(): Expr? {
            val t = peek() ?: return null
            return when {
                t == "(" -> {
                    pos++
                    val inner = parseExpr() ?: return null
                    if (peek() != ")") return null
                    pos++
                    Expr.Paren(inner)
                }
                t.equals("sqrt", ignoreCase = true) -> {
                    pos++
                    if (peek() != "(") return null
                    pos++
                    val inner = parseExpr() ?: return null
                    if (peek() != ")") return null
                    pos++
                    Expr.Sqrt(inner)
                }
                else -> {
                    val d = t.toDoubleOrNull() ?: return null
                    val f = toExactFractionOrNull(d) ?: return null
                    pos++
                    Expr.Num(f)
                }
            }
        }
    }

    private fun tokenize(raw: String): List<String>? {
        val s = raw.trim()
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
                c.isLetter() -> {
                    val start = i
                    while (i < s.length && s[i].isLetter()) i++
                    val word = s.substring(start, i).lowercase()
                    if (word != "sqrt") return null
                    rawTokens.add(word)
                }
                c in charArrayOf('+', '-', '*', '/', '^', '(', ')') -> {
                    rawTokens.add(c.toString())
                    i++
                }
                else -> return null
            }
        }
        if (rawTokens.isEmpty()) return rawTokens
        val result = mutableListOf<String>()
        for (idx in rawTokens.indices) {
            val curr = rawTokens[idx]
            if (idx > 0) {
                val prev = rawTokens[idx - 1]
                val prevIsNumOrClose = prev == ")" || prev[0].isDigit() || prev[0] == '.'
                val currIsOpenOrSqrtOrNum = curr == "(" || curr == "sqrt" || curr[0].isDigit() || curr[0] == '.'
                val isTwoNumbers = (prev[0].isDigit() || prev[0] == '.') && (curr[0].isDigit() || curr[0] == '.')
                if (prevIsNumOrClose && currIsOpenOrSqrtOrNum && !isTwoNumbers) {
                    result.add("*")
                }
            }
            result.add(curr)
        }
        return result
    }

    private fun toExactFractionOrNull(value: Double): MathEngine.Fraction? {
        for (den in 1L..1000L) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den.toDouble()) < 1e-9) {
                return MathEngine.Fraction(num, den)
            }
        }
        return null
    }
}
