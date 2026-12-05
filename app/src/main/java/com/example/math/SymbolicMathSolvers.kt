package com.example.math

import com.example.model.AngleUnit
import com.example.model.MathSolution
import com.example.model.MathStep
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object SymbolicMathSolvers {

    private val POW_FAC_REQ_REGEX = Regex(
        """^(?:(?:en\s+)?potencia\s+de\s+(\d+)|(\d+)\s+(?:como|en)\s+potencia)$""",
        RegexOption.IGNORE_CASE
    )
    private val FRAC_POW_REGEX = Regex("""^\(\s*([+-]?\d+)\s*/\s*(\d+)\s*\)\s*\^\s*\(?([+-]?\d+)\)?$""")
    private val WS_REGEX = Regex("""\s+""")
    private val RAIZ_CUAD_REGEX = Regex("""ra[ií]z\s+cuadrada\s+de\s+""", RegexOption.IGNORE_CASE)
    private val RAIZ_CUB_REGEX = Regex("""ra[ií]z\s+c[uú]bica\s+de\s+""", RegexOption.IGNORE_CASE)
    private val FRAC_EXP_ROOT_REGEX = Regex("""^(\d+)\s*\^\s*\(\s*1\s*/\s*(\d+)\s*\)$""")
    private val NTH_ROOT_REGEX = Regex("""^sqrt\s*\[\s*(\d+)\s*\]\s*\(\s*(\d+)\s*\)$""", RegexOption.IGNORE_CASE)
    private val CBRT_REGEX = Regex("""^cbrt\s*\(\s*(\d+)\s*\)$""", RegexOption.IGNORE_CASE)
    private val FRAC_SQRT_REGEX = Regex("""^sqrt\s*\(\s*(\d+)\s*/\s*(\d+)\s*\)$""", RegexOption.IGNORE_CASE)
    private val RAD_TERM_REGEX = Regex("""([+-]?)\s*(?:(\d+)\s*\*?\s*)?sqrt\s*\(?\s*(\d+)\s*\)?""", RegexOption.IGNORE_CASE)
    private val WORD_PI_REGEX = Regex("""\bpi\b""", RegexOption.IGNORE_CASE)
    private val WORD_E_REGEX = Regex("""\be\b""")
    private val LN_E_REGEX = Regex("""^ln\s*\(\s*e\s*(?:\^\s*([+-]?\d+))?\s*\)$""", RegexOption.IGNORE_CASE)
    private val LOG_GEN_REGEX = Regex(
        """^(?:(ln)|(log)(?:_?(\d+))?)\s*\(\s*(\d+(?:\.\d+)?)\s*\)$""",
        RegexOption.IGNORE_CASE
    )
    private val NOTABLE_TRIG_REGEX = Regex("""^(sin|sen|cos|tan)\s*\(\s*([^)]+)\s*\)$""", RegexOption.IGNORE_CASE)
    private val FACTORIAL_REGEX = Regex("""^(\d+)\s*!$""")

    fun solve(
        input: String,
        preferSymbolicForm: Boolean,
        onlyPowers: Boolean = false,
        angleUnit: AngleUnit? = null
    ): MathSolution? {
        // 1. Explicit power factorization request: "potencia de 49", "49 en potencia"
        solvePowerFactorizationRequest(input, preferSymbolicForm, onlyPowers)?.let { return it }

        // 2. Factorials (e.g., "5!", "6! / 4!", "4! + 3!")
        solveFactorialExpression(input, preferSymbolicForm, onlyPowers)?.let { return it }

        // 3. Notable trigonometry (e.g., "sin(30)", "cos(pi/6)", "tan(60)")
        solveNotableTrigExpression(input, preferSymbolicForm, onlyPowers, angleUnit)?.let { return it }

        // 4. Logarithms (e.g., "log2(8)", "log(1000)", "ln(e^3)", "ln(10)", "log(50)")
        solveLogarithmExpression(input, preferSymbolicForm, onlyPowers)?.let { return it }

        // 5. Roots & Radicals (e.g., "sqrt(50)", "sqrt(49)", "sqrt[3](54)", "sqrt(12) + sqrt(27)")
        solveRootExpression(input, preferSymbolicForm, onlyPowers)?.let { return it }

        // 6. Expressions with pi / e constants (e.g., "pi * 3^2", "2 * pi * 5", "3*pi + 5*pi")
        solveConstantExpression(input, preferSymbolicForm, onlyPowers)?.let { return it }

        // 7. Powers & Exponent laws (e.g., "7^2", "7^5 / 7^3", "7^3 * 7^2", "(7^2)^3", "7 * 7", "2^3 * 5^3", "(2/3)^3")
        solvePowerExpression(input, preferSymbolicForm, onlyPowers)?.let { return it }

        return null
    }

    fun simplifySquareRoot(n: Long): Pair<Long, Long> {
        if (n <= 0L) return 0L to n
        var outside = 1L
        var inside = n
        var factor = 2L
        while (factor * factor <= inside) {
            val sq = factor * factor
            while (inside % sq == 0L) {
                outside *= factor
                inside /= sq
            }
            factor++
        }
        return outside to inside
    }

    fun simplifyNthRoot(n: Long, index: Int): Pair<Long, Long> {
        if (n == 0L) return 0L to 0L
        if (n < 0L || index < 2) return 1L to n
        var outside = 1L
        var inside = n
        var factor = 2L
        while (true) {
            val p = powLong(factor, index) ?: break
            if (p > inside) break
            while (inside % p == 0L) {
                outside *= factor
                inside /= p
            }
            factor++
        }
        return outside to inside
    }

    fun formatRadicalLatex(outside: Long, inside: Long, index: Int = 2): String {
        if (outside == 0L || inside == 0L) return "0"
        if (inside == 1L) return outside.toString()
        val rootPrefix = if (index == 2) "\\sqrt{$inside}" else "\\sqrt[$index]{$inside}"
        return when (outside) {
            1L -> rootPrefix
            -1L -> "-$rootPrefix"
            else -> "$outside$rootPrefix"
        }
    }

    private fun powLong(base: Long, exp: Int): Long? {
        if (exp < 0) return null
        if (exp == 0) return 1L
        var res = 1L
        repeat(exp) {
            if (base != 0L && abs(res) > Long.MAX_VALUE / abs(base).coerceAtLeast(1L)) return null
            res *= base
        }
        return res
    }

    private fun factorizePerfectPower(n: Long): Pair<Long, Int>? {
        if (n <= 1L) return null
        for (exp in 30 downTo 2) {
            val root = n.toDouble().pow(1.0 / exp.toDouble()).roundToLong()
            if (root >= 2L && powLong(root, exp) == n) {
                return root to exp
            }
        }
        return null
    }

    fun primeFactorPowers(n: Long): List<Pair<Long, Int>> {
        var rem = abs(n)
        if (rem <= 1L) return emptyList()
        val out = mutableListOf<Pair<Long, Int>>()
        var p = 2L
        while (p * p <= rem) {
            if (rem % p == 0L) {
                var count = 0
                while (rem % p == 0L) {
                    rem /= p
                    count++
                }
                out.add(p to count)
            }
            p += if (p == 2L) 1L else 2L
        }
        if (rem > 1L) out.add(rem to 1)
        return out
    }

    fun toPowerFormLatex(
        frac: MathEngine.Fraction,
        forceSinglePrimeExp: Boolean = false
    ): String? {
        val sign = if (frac.num < 0L) "-" else ""
        if (frac.den == 1L) {
            val absN = abs(frac.num)
            if (absN <= 1L) return null
            val perfect = factorizePerfectPower(absN)
            if (perfect != null) {
                return "$sign${perfect.first}^{${perfect.second}}"
            }
            val factors = primeFactorPowers(absN)
            if (factors.isEmpty()) return null
            if (factors.size == 1 && factors[0].second == 1) {
                return if (forceSinglePrimeExp) "$sign${absN}^{1}" else null
            }
            val hasExponentGt1 = factors.any { it.second >= 2 }
            if (!hasExponentGt1 && !forceSinglePrimeExp) return null
            val body = factors.joinToString(" \\times ") { (p, e) ->
                if (e > 1 || (forceSinglePrimeExp && !hasExponentGt1)) "$p^{$e}" else "$p"
            }
            return "$sign$body"
        }

        val absNum = abs(frac.num)
        val den = frac.den
        if (absNum >= 1L && den >= 2L) {
            for (e in 20 downTo 2) {
                val rN = if (absNum == 1L) 1L else absNum.toDouble().pow(1.0 / e.toDouble()).roundToLong()
                val rD = den.toDouble().pow(1.0 / e.toDouble()).roundToLong()
                if (rN >= 1L && rD >= 2L && powLong(rN, e) == absNum && powLong(rD, e) == den) {
                    return if (frac.num < 0L && e % 2 == 1) {
                        "\\left(-\\frac{$rN}{$rD}\\right)^{$e}"
                    } else {
                        "$sign\\left(\\frac{$rN}{$rD}\\right)^{$e}"
                    }
                }
            }
        }
        val numPow = if (absNum <= 1L) absNum.toString() else toPowerFormLatex(MathEngine.Fraction(absNum, 1L), forceSinglePrimeExp)
        val denPow = toPowerFormLatex(MathEngine.Fraction(den, 1L), forceSinglePrimeExp)
        return if ((numPow != null && numPow.contains("^")) || (denPow != null && denPow.contains("^"))) {
            "$sign\\frac{${numPow ?: absNum.toString()}}{${denPow ?: den.toString()}}"
        } else {
            null
        }
    }

    private fun solvePowerFactorizationRequest(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val m = POW_FAC_REQ_REGEX.matchEntire(input.trim()) ?: return null
        val n = (m.groupValues[1].ifEmpty { m.groupValues[2] }).toLongOrNull() ?: return null
        val perfect = factorizePerfectPower(n) ?: return null
        val (base, exp) = perfect
        val expandedMult = List(exp) { base.toString() }.joinToString(" \\times ")
        val powLatex = "$base^{$exp}"

        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el número entero a factorizar",
                ruleApplied = "Análisis numérico para notación exponencial",
                explanation = "Partimos del número $n$ y verificamos si puede escribirse como multiplicación repetida de una misma base.",
                mathLatex = "$n"
            ),
            MathStep(
                stepNumber = 2,
                title = "Dividir sucesivamente entre la base candidata ($base)",
                ruleApplied = "Descomposición factorial por divisiones sucesivas",
                explanation = "Dividimos $n$ entre $base$ repetidamente hasta llegar a 1 para confirmar que todos los factores coinciden.",
                mathLatex = "$n \\div $base = ${n / base}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Descomponer en factores iguales",
                ruleApplied = "Factorización completa en base $base",
                explanation = "Escribimos $n$ como el producto explícito de sus $exp factores iguales.",
                mathLatex = "$n = $expandedMult"
            ),
            MathStep(
                stepNumber = 4,
                title = "Contar factores para determinar el exponente",
                ruleApplied = "Definición de potencia: a × a × ... × a = aⁿ",
                explanation = "La base $base se multiplica por sí misma $exp veces, por lo que el exponente es $exp.",
                mathLatex = "\\text{Base} = $base,\\quad \\text{Exponente} = $exp"
            )
        )
        if (onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Expresar el resultado únicamente en potencia",
                    ruleApplied = "Modo solo potencias",
                    explanation = "Representamos la expresión exclusivamente en forma de potencia: $powLatex.",
                    mathLatex = powLatex
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Expresar la potencia exacta y comprobar su valor",
                    ruleApplied = "Equivalencia entre la potencia y el número completo",
                    explanation = "Obtenemos la potencia $powLatex y confirmamos que representa exactamente el número $n$.",
                    mathLatex = "$n = $powLatex \\implies \\text{valor completo} = $n"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "powfac-${System.currentTimeMillis()}",
            title = "Expresión numérica en forma de potencia",
            topic = "Aritmética y Potencias",
            problemLatex = n.toString(),
            steps = steps,
            exactResultLatex = if (showSym) powLatex else n.toString(),
            decimalApproximation = if (onlyPowers) null else n.toString(),
            representedValue = if (onlyPowers) null else if (showSym) n.toString() else powLatex,
            fullNumberLatex = if (onlyPowers) null else n.toString(),
            powerFormLatex = powLatex,
            isOnlyPowersResult = onlyPowers
        )
    }

    // -------------------------------------------------------------------------
    // 1. POWERS & EXPONENT LAWS
    // -------------------------------------------------------------------------
    private data class PowerFactor(
        val baseNum: Long,
        val baseDen: Long,
        val exp: Int,
        val isDivisor: Boolean
    )

    private fun solvePowerExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val cleaned = input.trim()
        // Reject equations, inequalities, variables, functions
        if (cleaned.contains("=") || cleaned.contains("<") || cleaned.contains(">") ||
            cleaned.any { it.isLetter() }
        ) return null

        // Case A: Power of a fraction: (a/b)^k
        val fracPowMatch = FRAC_POW_REGEX
            .matchEntire(cleaned)
        if (fracPowMatch != null) {
            val n = fracPowMatch.groupValues[1].toLongOrNull() ?: return null
            val d = fracPowMatch.groupValues[2].toLongOrNull() ?: return null
            val e = fracPowMatch.groupValues[3].toIntOrNull() ?: return null
            if (d == 0L || abs(e) > 10 || (n == 0L && e < 0)) return null
            val frac = MathEngine.Fraction(n, d)
            val result = frac.pow(e)
            val powerForm = if (e < 0) {
                "\\left(${frac.toLatex()}\\right)^{$e} = \\left(\\frac{${frac.den}}{${frac.num}}\\right)^{${abs(e)}}"
            } else {
                "\\left(${frac.toLatex()}\\right)^{$e}"
            }
            val posBaseNum = if (e < 0) frac.den else frac.num
            val posBaseDen = if (e < 0) frac.num else frac.den
            val posExp = abs(e)

            val numPowVal = powLong(posBaseNum, posExp) ?: result.num
            val denPowVal = powLong(posBaseDen, posExp) ?: result.den
            val numChain = if (posExp in 2..5) List(posExp) { posBaseNum.toString() }.joinToString(" \\times ") + " = $numPowVal" else "$posBaseNum^{$posExp} = $numPowVal"
            val denChain = if (posExp in 2..5) List(posExp) { posBaseDen.toString() }.joinToString(" \\times ") + " = $denPowVal" else "$posBaseDen^{$posExp} = $denPowVal"

            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar la base fraccionaria y el exponente",
                    ruleApplied = "Análisis de potencia fraccionaria",
                    explanation = "Reconocemos la fracción base (${frac.toPlain()}) y el exponente ($e).",
                    mathLatex = "\\left(${frac.toLatex()}\\right)^{$e}"
                ),
                MathStep(
                    stepNumber = 2,
                    title = if (e < 0) "Invertir la fracción por el exponente negativo" else "Preparar la distribución del exponente",
                    ruleApplied = if (e < 0) "Exponente negativo: (a/b)⁻ⁿ = (b/a)ⁿ" else "Potencia con exponente positivo",
                    explanation = if (e < 0) {
                        "Invertimos numerador y denominador para transformar el exponente negativo en positivo ($posExp)."
                    } else {
                        "Confirmamos que el exponente $posExp es positivo y se aplica a toda la fracción."
                    },
                    mathLatex = powerForm
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Distribuir el exponente al numerador y denominador",
                    ruleApplied = "Potencia de un cociente: (a/b)ⁿ = aⁿ / bⁿ",
                    explanation = "Elevamos por separado el numerador ($posBaseNum) y el denominador ($posBaseDen) al exponente $posExp.",
                    mathLatex = "\\left(\\frac{$posBaseNum}{$posBaseDen}\\right)^{$posExp} = \\frac{$posBaseNum^{$posExp}}{$posBaseDen^{$posExp}}"
                )
            )
            val symbolicLatex = if (e < 0) "\\left(\\frac{$posBaseNum}{$posBaseDen}\\right)^{$posExp}" else "\\left(${frac.toLatex()}\\right)^{$e}"
            if (onlyPowers) {
                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Mantener el resultado en forma de potencia",
                        ruleApplied = "Modo solo potencias",
                        explanation = "Conservamos la expresión compacta en potencia sin desarrollar a número completo.",
                        mathLatex = symbolicLatex
                    )
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Operación intermedia: desarrollar el numerador",
                        ruleApplied = "Cálculo de $posBaseNum^$posExp",
                        explanation = "Calculamos paso a paso la potencia del numerador como producto repetido.",
                        mathLatex = "$posBaseNum^{$posExp} = $numChain"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 5,
                        title = "Operación intermedia: desarrollar el denominador",
                        ruleApplied = "Cálculo de $posBaseDen^$posExp",
                        explanation = "Calculamos ahora la potencia del denominador antes de simplificar la fracción.",
                        mathLatex = "$posBaseDen^{$posExp} = $denChain"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 6,
                        title = "Sustituir y simplificar la fracción resultante",
                        ruleApplied = if (result.gcdUsed > 1L) "Simplificación por MCD = ${result.gcdUsed}" else "Fracción irreducible",
                        explanation = "Reemplazamos los valores calculados y verificamos la fracción irreducible equivalente.",
                        mathLatex = "\\frac{$numPowVal}{$denPowVal} = ${result.toLatex()}",
                        simplificationNote = if (result.gcdUsed > 1L) "Se dividió numerador y denominador entre ${result.gcdUsed}." else null
                    )
                )
            }
            val fullNumberText = if (result.den == 1L) result.num.toString() else "${result.toPlain()} (≈ ${MathEngine.formatDecimal(result.toDouble())})"
            val showSym = onlyPowers || preferSymbolic
            return MathSolution(
                id = "powfrac-${System.currentTimeMillis()}",
                title = "Potencia de fracción paso a paso",
                topic = "Aritmética y Potencias",
                problemLatex = "\\left(${frac.toLatex()}\\right)^{$e}",
                steps = steps,
                exactResultLatex = if (showSym) symbolicLatex else result.toLatex(),
                decimalApproximation = if (onlyPowers) null else MathEngine.formatDecimal(result.toDouble()),
                representedValue = if (onlyPowers) null else if (showSym) fullNumberText else symbolicLatex,
                fullNumberLatex = if (onlyPowers) null else result.toLatex(),
                powerFormLatex = symbolicLatex,
                isOnlyPowersResult = onlyPowers
            )
        }

        // Case B: Product / quotient of power factors (must contain '^' OR repeated identical base multiplication like 7 * 7)
        val hasCaret = cleaned.contains("^")
        val factors = parsePowerChain(cleaned) ?: return null
        if (factors.isEmpty()) return null

        val allSameBase = factors.all { it.baseNum == factors[0].baseNum && it.baseDen == factors[0].baseDen && it.baseDen == 1L }
        val samePositiveExp = factors.size >= 2 &&
            factors.all { it.baseDen == 1L && it.exp == factors[0].exp && it.exp > 1 && !it.isDivisor }

        if (!hasCaret) {
            // Only handle non-caret here if it's repeated multiplication of the exact same integer, e.g. 7 * 7 or 2 * 2 * 2
            val validRepeated = factors.size >= 2 && allSameBase && factors.none { it.isDivisor } && abs(factors[0].baseNum) > 1L
            if (!validRepeated) return null
        }

        if (allSameBase) {
            val base = factors[0].baseNum
            val signedExps = factors.map { if (it.isDivisor) -it.exp else it.exp }
            val netExp = signedExps.sum()
            if (abs(netExp) > 18 || (base == 0L && netExp < 0)) return null

            val expExprLatex = signedExps.mapIndexed { idx, e ->
                when {
                    idx == 0 -> e.toString()
                    e < 0 -> " - ${abs(e)}"
                    else -> " + $e"
                }
            }.joinToString("")

            val inputLatex = factors.mapIndexed { idx, f ->
                val term = if (f.exp == 1) "${f.baseNum}" else "${f.baseNum}^{${f.exp}}"
                when {
                    idx == 0 -> term
                    f.isDivisor -> " \\div $term"
                    else -> " \\times $term"
                }
            }.joinToString("")

            val numericFrac = MathEngine.Fraction(base, 1L).pow(netExp)
            val symbolicPow = if (netExp == 1) "$base^{1}" else "$base^{$netExp}"

            val steps = mutableListOf<MathStep>()
            if (factors.size == 1) {
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Identificar la base y el exponente",
                        ruleApplied = "Notación exponencial aⁿ",
                        explanation = "Reconocemos la base ($base) y el número de veces que indica el exponente ($netExp).",
                        mathLatex = "$base^{$netExp}"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Aplicar el significado del exponente",
                        ruleApplied = if (netExp < 0) "Exponente negativo: a⁻ⁿ = 1 / aⁿ" else "Definición de potencia entera",
                        explanation = if (netExp < 0) {
                            "Convertimos el exponente negativo en su recíproco con exponente positivo."
                        } else {
                            "Planteamos la multiplicación repetida de la base $base tantas veces como indica $netExp."
                        },
                        mathLatex = if (netExp < 0) "$base^{$netExp} = \\frac{1}{$base^{${abs(netExp)}}}" else "$base^{$netExp}"
                    )
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = 1,
                        title = "Identificar la base común ($base) y los exponentes",
                        ruleApplied = "Reconocimiento de factores con igual base",
                        explanation = "Observamos que todos los factores comparten la misma base $base con distintos exponentes.",
                        mathLatex = inputLatex
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 2,
                        title = "Aplicar leyes de los exponentes con igual base",
                        ruleApplied = "Producto suma exponentes (aᵐ·aⁿ = aᵐ⁺ⁿ) y cociente resta (aᵐ÷aⁿ = aᵐ⁻ⁿ)",
                        explanation = "Mantenemos la base $base y planteamos la suma o resta algebraica de los exponentes.",
                        mathLatex = "$inputLatex = $base^{$expExprLatex}"
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 3,
                        title = "Calcular el exponente resultante",
                        ruleApplied = "Aritmética de exponentes",
                        explanation = "Operamos los exponentes para obtener la forma compacta en potencia antes de expandirla.",
                        mathLatex = "$base^{$expExprLatex} = $symbolicPow"
                    )
                )
            }

            val fullRep = if (numericFrac.den == 1L) {
                numericFrac.num.toString()
            } else {
                "${numericFrac.toPlain()} (≈ ${MathEngine.formatDecimal(numericFrac.toDouble())})"
            }

            if (onlyPowers) {
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Conservar el resultado únicamente en potencia",
                        ruleApplied = "Modo solo potencias",
                        explanation = "Dejamos la respuesta final expresada exclusivamente como potencia ($symbolicPow) sin desarrollar el número completo.",
                        mathLatex = symbolicPow
                    )
                )
            } else {
                val expansionLatex = buildPowerExpansionLatex(base, netExp, numericFrac)
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Operación intermedia: desarrollar la potencia paso a paso",
                        ruleApplied = "Desarrollo de factores repetidos de $symbolicPow",
                        explanation = "Desglosamos la multiplicación repetida que representa $symbolicPow antes de pasar al resultado numérico.",
                        mathLatex = expansionLatex
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = steps.size + 1,
                        title = "Establecer la equivalencia entre potencia y número completo",
                        ruleApplied = "Relación forma simbólica ↔ valor numérico",
                        explanation = "Dejamos explícitos tanto el resultado en potencia ($symbolicPow) como el número completo que representa ($fullRep).",
                        mathLatex = "$symbolicPow = ${numericFrac.toLatex()}"
                    )
                )
            }

            val showSym = onlyPowers || preferSymbolic
            return MathSolution(
                id = "pow-${System.currentTimeMillis()}",
                title = "Resolución con leyes de potencias",
                topic = "Aritmética y Potencias",
                problemLatex = inputLatex,
                steps = steps,
                exactResultLatex = if (showSym) symbolicPow else numericFrac.toLatex(),
                decimalApproximation = if (onlyPowers) null else MathEngine.formatDecimal(numericFrac.toDouble()),
                representedValue = if (onlyPowers) null else if (showSym) fullRep else symbolicPow,
                fullNumberLatex = if (onlyPowers) null else numericFrac.toLatex(),
                powerFormLatex = symbolicPow,
                isOnlyPowersResult = onlyPowers
            )
        }

        if (samePositiveExp) {
            val commonExp = factors[0].exp
            val combinedBase = try {
                factors.fold(1L) { acc, f -> Math.multiplyExact(acc, f.baseNum) }
            } catch (_: ArithmeticException) {
                return null
            }
            val numericVal = powLong(combinedBase, commonExp) ?: return null
            val inputLatex = factors.joinToString(" \\times ") { "${it.baseNum}^{${it.exp}}" }
            val basesMult = factors.joinToString(" \\times ") { it.baseNum.toString() }
            val symbolicPow = "$combinedBase^{$commonExp}"
            val expansion = buildPowerExpansionLatex(combinedBase, commonExp, MathEngine.Fraction(numericVal, 1L))

            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar el exponente común ($commonExp)",
                    ruleApplied = "Reconocimiento de factores con igual exponente",
                    explanation = "Todos los factores de la expresión tienen el mismo exponente $commonExp.",
                    mathLatex = inputLatex
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Agrupar las bases bajo un único exponente",
                    ruleApplied = "Potencia de un producto: aⁿ · bⁿ = (a · b)ⁿ",
                    explanation = "Encerramos el producto de las bases dentro de un paréntesis con el exponente común $commonExp.",
                    mathLatex = "$inputLatex = ($basesMult)^{$commonExp}"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Multiplicar las bases internas",
                    ruleApplied = "Cálculo de la base resultante",
                    explanation = "Operamos el producto dentro del paréntesis para obtener la potencia compacta.",
                    mathLatex = "($basesMult)^{$commonExp} = $symbolicPow"
                )
            )
            if (onlyPowers) {
                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Mantener el resultado únicamente en potencia",
                        ruleApplied = "Modo solo potencias",
                        explanation = "Conservamos $symbolicPow como resultado final en potencia sin desarrollar el número completo.",
                        mathLatex = symbolicPow
                    )
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = 4,
                        title = "Operación intermedia: desarrollar la potencia",
                        ruleApplied = "Multiplicación repetida de $symbolicPow",
                        explanation = "Expandimos $symbolicPow paso a paso como producto repetido de $combinedBase.",
                        mathLatex = expansion
                    )
                )
                steps.add(
                    MathStep(
                        stepNumber = 5,
                        title = "Verificar potencia final y número completo",
                        ruleApplied = "Equivalencia forma exponencial ↔ entero",
                        explanation = "Confirmamos que la potencia exacta $symbolicPow representa al número $numericVal.",
                        mathLatex = "$symbolicPow = $numericVal"
                    )
                )
            }

            val showSym = onlyPowers || preferSymbolic
            return MathSolution(
                id = "powexp-${System.currentTimeMillis()}",
                title = "Potencia con exponente común",
                topic = "Aritmética y Potencias",
                problemLatex = inputLatex,
                steps = steps,
                exactResultLatex = if (showSym) symbolicPow else numericVal.toString(),
                decimalApproximation = if (onlyPowers) null else numericVal.toString(),
                representedValue = if (onlyPowers) null else if (showSym) numericVal.toString() else symbolicPow,
                fullNumberLatex = if (onlyPowers) null else numericVal.toString(),
                powerFormLatex = symbolicPow,
                isOnlyPowersResult = onlyPowers
            )
        }

        return null
    }

    private fun buildPowerExpansionLatex(base: Long, exp: Int, numericFrac: MathEngine.Fraction): String {
        val baseStr = if (base < 0) "($base)" else base.toString()
        return when {
            exp == 0 -> "$baseStr^{0} = 1"
            exp == 1 -> "$baseStr^{1} = $base"
            exp in 2..6 -> {
                val multChain = List(exp) { baseStr }.joinToString(" \\times ")
                "$baseStr^{$exp} = $multChain = ${numericFrac.toLatex()}"
            }
            exp < 0 -> {
                val posE = abs(exp)
                val denomPow = powLong(base, posE)
                if (posE in 2..5 && denomPow != null) {
                    val multChain = List(posE) { baseStr }.joinToString(" \\times ")
                    "$baseStr^{$exp} = \\frac{1}{$baseStr^{$posE}} = \\frac{1}{$multChain} = ${numericFrac.toLatex()}"
                } else {
                    "$baseStr^{$exp} = \\frac{1}{$baseStr^{$posE}} = ${numericFrac.toLatex()}"
                }
            }
            else -> "$baseStr^{$exp} = ${numericFrac.toLatex()}"
        }
    }

    private fun parsePowerChain(raw: String): List<PowerFactor>? {
        val s = raw.replace(WS_REGEX, "")
        if (s.isEmpty()) return null
        val factors = mutableListOf<PowerFactor>()
        var i = 0
        var nextIsDivisor = false

        while (i < s.length) {
            // Pattern: (base^a)^b
            if (s[i] == '(') {
                val close = s.indexOf(')', i + 1)
                if (close < 0) return null
                val inner = s.substring(i + 1, close)
                i = close + 1
                var outerExp = 1
                if (i < s.length && s[i] == '^') {
                    i++
                    val expStart = i
                    if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                    while (i < s.length && s[i].isDigit()) i++
                    outerExp = s.substring(expStart, i).toIntOrNull() ?: return null
                }
                val innerParts = inner.split("^")
                if (innerParts.size == 1) {
                    val b = innerParts[0].toLongOrNull() ?: return null
                    factors.add(PowerFactor(b, 1L, outerExp, nextIsDivisor))
                } else if (innerParts.size == 2) {
                    val b = innerParts[0].toLongOrNull() ?: return null
                    val e1 = innerParts[1].toIntOrNull() ?: return null
                    factors.add(PowerFactor(b, 1L, e1 * outerExp, nextIsDivisor))
                } else {
                    return null
                }
            } else {
                val numStart = i
                val hadMinus = s[i] == '-'
                if (s[i] == '-' || s[i] == '+') i++
                while (i < s.length && s[i].isDigit()) i++
                val base = s.substring(numStart, i).toLongOrNull() ?: return null
                var exp = 1
                if (i < s.length && s[i] == '^') {
                    if (hadMinus) return null
                    i++
                    val expStart = i
                    if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                    while (i < s.length && s[i].isDigit()) i++
                    exp = s.substring(expStart, i).toIntOrNull() ?: return null
                }
                factors.add(PowerFactor(base, 1L, exp, nextIsDivisor))
            }

            if (i < s.length) {
                when (s[i]) {
                    '*' -> {
                        nextIsDivisor = false
                        i++
                    }
                    '/' -> {
                        nextIsDivisor = true
                        i++
                    }
                    else -> return null
                }
            }
        }
        return factors
    }

    // -------------------------------------------------------------------------
    // 2. ROOTS & RADICALS (square roots, nth roots, radical sums)
    // -------------------------------------------------------------------------
    private fun solveRootExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val norm = input.trim()
            .replace("√", "sqrt")
            .replace(RAIZ_CUAD_REGEX, "sqrt(")
            .replace(RAIZ_CUB_REGEX, "cbrt(")
            .let { str ->
                if (str.startsWith("sqrt(") && !str.endsWith(")")) "$str)"
                else if (str.startsWith("cbrt(") && !str.endsWith(")")) "$str)"
                else str
            }

        // Case A: Fractional power root like 27^(1/3) or 50^(1/2)
        val fracExpMatch = FRAC_EXP_ROOT_REGEX.matchEntire(norm.replace(" ", ""))
        if (fracExpMatch != null) {
            val rad = fracExpMatch.groupValues[1].toLongOrNull() ?: return null
            val idx = fracExpMatch.groupValues[2].toIntOrNull() ?: return null
            if (idx >= 2) {
                return buildSingleRootSolution(rad, idx, 1L, preferSymbolic, onlyPowers, fromFractionalExponent = true)
            }
        }

        // Case B: Nth root sqrt[n](rad) or cbrt(rad)
        val nthMatch = NTH_ROOT_REGEX
            .matchEntire(norm)
        if (nthMatch != null) {
            val idx = nthMatch.groupValues[1].toIntOrNull() ?: return null
            val rad = nthMatch.groupValues[2].toLongOrNull() ?: return null
            if (idx >= 2) {
                return buildSingleRootSolution(rad, idx, 1L, preferSymbolic, onlyPowers)
            }
        }
        val cbrtMatch = CBRT_REGEX.matchEntire(norm)
        if (cbrtMatch != null) {
            val rad = cbrtMatch.groupValues[1].toLongOrNull() ?: return null
            return buildSingleRootSolution(rad, 3, 1L, preferSymbolic, onlyPowers)
        }

        // Case C: Fraction under square root sqrt(9/16)
        val fracSqrtMatch = FRAC_SQRT_REGEX
            .matchEntire(norm)
        if (fracSqrtMatch != null) {
            val num = fracSqrtMatch.groupValues[1].toLongOrNull() ?: return null
            val den = fracSqrtMatch.groupValues[2].toLongOrNull() ?: return null
            if (den == 0L) return null
            val frac = MathEngine.Fraction(num, den)
            val (outN, inN) = simplifySquareRoot(frac.num)
            val (outD, inD) = simplifySquareRoot(frac.den)
            // Rationalize denominator if needed: (outN * sqrt(inN * inD)) / (outD * inD)
            val combinedIn = inN * inD
            val (extraOut, finalIn) = simplifySquareRoot(combinedIn)
            val totalNumCoef = outN * extraOut
            val totalDen = outD * inD
            val coefFrac = MathEngine.Fraction(totalNumCoef, totalDen)
            val isZeroFrac = frac.num == 0L
            val isExactRational = isZeroFrac || finalIn == 1L
            val exactLatex = when {
                isZeroFrac -> "0"
                finalIn == 1L -> coefFrac.toLatex()
                else -> {
                    val numPart = if (coefFrac.num == 1L) "\\sqrt{$finalIn}" else "${coefFrac.num}\\sqrt{$finalIn}"
                    if (coefFrac.den == 1L) numPart else "\\frac{$numPart}{${coefFrac.den}}"
                }
            }
            val numericVal = sqrt(num.toDouble() / den.toDouble())
            val numericStr = MathEngine.formatDecimal(numericVal)

            val steps = mutableListOf(
                MathStep(
                    stepNumber = 1,
                    title = "Simplificar la fracción interior bajo el radical",
                    ruleApplied = if (frac.gcdUsed > 1L) "Simplificación por MCD = ${frac.gcdUsed}" else "Fracción irreducible bajo la raíz",
                    explanation = "Antes de extraer raíces, reducimos la fracción interior a su mínima expresión.",
                    mathLatex = "\\sqrt{\\frac{$num}{$den}} = \\sqrt{\\frac{${frac.num}}{${frac.den}}}"
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Separar la raíz del numerador y del denominador",
                    ruleApplied = "Propiedad del cociente bajo radical: √(a/b) = √a / √b",
                    explanation = "Distribuimos la raíz cuadrada al numerador y al denominador por separado.",
                    mathLatex = "\\sqrt{\\frac{${frac.num}}{${frac.den}}} = \\frac{\\sqrt{${frac.num}}}{\\sqrt{${frac.den}}}"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Extraer factores cuadrados en numerador y denominador",
                    ruleApplied = "Simplificación individual de radicales",
                    explanation = "Descomponemos cada radicando para extraer sus factores con raíz cuadrada exacta.",
                    mathLatex = "\\frac{\\sqrt{${frac.num}}}{\\sqrt{${frac.den}}} = \\frac{${formatRadicalLatex(outN, inN)}}{${formatRadicalLatex(outD, inD)}}"
                ),
                MathStep(
                    stepNumber = 4,
                    title = if (inD > 1L) "Racionalizar y simplificar por MCD" else "Simplificar la fracción de coeficientes",
                    ruleApplied = if (inD > 1L) "Racionalización del denominador" else "Reducción por MCD",
                    explanation = if (inD > 1L) {
                        "Multiplicamos numerador y denominador por √$inD para eliminar la raíz del denominador y reducimos."
                    } else {
                        "El denominador quedó racional y simplificamos el resultado radical exacto."
                    },
                    mathLatex = "\\frac{${formatRadicalLatex(outN, inN)}}{${formatRadicalLatex(outD, inD)}} = $exactLatex"
                )
            )
            val powEquiv = if (isExactRational) toPowerFormLatex(coefFrac, forceSinglePrimeExp = onlyPowers) else null
            val symbolicOrPow = powEquiv ?: exactLatex
            if (onlyPowers) {
                steps.add(
                    MathStep(
                        stepNumber = 5,
                        title = "Expresar el resultado en forma simbólica / potencia",
                        ruleApplied = "Modo solo potencias y forma exacta",
                        explanation = "Conservamos la forma compacta sin expandir a decimales.",
                        mathLatex = symbolicOrPow
                    )
                )
            } else {
                steps.add(
                    MathStep(
                        stepNumber = 5,
                        title = "Operación intermedia: equivalencia numérica decimal",
                        ruleApplied = "Evaluación decimal del radical exacto",
                        explanation = "Calculamos el valor decimal completo que representa la forma radical exacta.",
                        mathLatex = "$exactLatex ${if (!isExactRational) "\\approx" else "="} $numericStr"
                    )
                )
            }
            val showSym = onlyPowers || preferSymbolic
            val fullDisplay = if (isExactRational) coefFrac.toLatex() else numericStr
            return MathSolution(
                id = "sqrtfrac-${System.currentTimeMillis()}",
                title = "Simplificación exacta de raíz fraccionaria",
                topic = "Radicales y Raíces",
                problemLatex = "\\sqrt{\\frac{$num}{$den}}",
                steps = steps,
                exactResultLatex = if (onlyPowers) symbolicOrPow else if (showSym) exactLatex else fullDisplay,
                decimalApproximation = if (onlyPowers) null else numericStr,
                representedValue = if (onlyPowers) null else if (showSym && !isExactRational) numericStr else null,
                fullNumberLatex = if (onlyPowers) null else fullDisplay,
                powerFormLatex = if (isExactRational) powEquiv else exactLatex,
                isOnlyPowersResult = onlyPowers
            )
        }

        // Case D: Sum / difference of square roots like "sqrt(12) + sqrt(27)" or "3*sqrt(8) - sqrt(2)"
        val compact = norm.replace(WS_REGEX, "")
        val matches = RAD_TERM_REGEX.findAll(compact).toList()
        if (matches.isEmpty()) return null
        val consumedLength = matches.sumOf { it.value.length }
        if (consumedLength != compact.length) return null

        if (matches.size == 1) {
            val m = matches[0]
            if (m.groupValues[1] == "-") return null
            val mult = m.groupValues[2].ifEmpty { "1" }.toLongOrNull() ?: return null
            val rad = m.groupValues[3].toLongOrNull() ?: return null
            return buildSingleRootSolution(rad, 2, mult, preferSymbolic, onlyPowers)
        }

        // Multi-term radical sum/difference
        data class RadTerm(val coef: Long, val rad: Long, val outFactor: Long, val baseRad: Long)
        val parsedTerms = matches.map { m ->
            val sign = if (m.groupValues[1] == "-") -1L else 1L
            val mult = m.groupValues[2].ifEmpty { "1" }.toLongOrNull() ?: return null
            val rad = m.groupValues[3].toLongOrNull() ?: return null
            val (outF, inR) = simplifySquareRoot(rad)
            RadTerm(sign * mult, rad, sign * mult * outF, inR)
        }

        val problemLatex = parsedTerms.mapIndexed { idx, t ->
            val absC = abs(t.coef)
            val sign = when {
                idx == 0 && t.coef < 0 -> "-"
                idx == 0 -> ""
                t.coef < 0 -> " - "
                else -> " + "
            }
            val cStr = if (absC == 1L) "" else absC.toString()
            "$sign$cStr\\sqrt{${t.rad}}"
        }.joinToString("")

        val simplifiedTermsLatex = parsedTerms.mapIndexed { idx, t ->
            val absOut = abs(t.outFactor)
            val sign = when {
                idx == 0 && t.outFactor < 0 -> "-"
                idx == 0 -> ""
                t.outFactor < 0 -> " - "
                else -> " + "
            }
            val core = if (t.baseRad == 1L) absOut.toString() else formatRadicalLatex(absOut, t.baseRad)
            "$sign$core"
        }.joinToString("")

        val groupedByRad = linkedMapOf<Long, Long>()
        for (t in parsedTerms) {
            groupedByRad[t.baseRad] = (groupedByRad[t.baseRad] ?: 0L) + t.outFactor
        }
        val combinedParts = groupedByRad.entries.filter { it.value != 0L }
        val exactLatex = if (combinedParts.isEmpty()) {
            "0"
        } else {
            combinedParts.mapIndexed { idx, (rad, coef) ->
                val absC = abs(coef)
                val sign = when {
                    idx == 0 && coef < 0 -> "-"
                    idx == 0 -> ""
                    coef < 0 -> " - "
                    else -> " + "
                }
                val body = if (rad == 1L) absC.toString() else formatRadicalLatex(absC, rad)
                "$sign$body"
            }.joinToString("")
        }

        val numericVal = parsedTerms.sumOf { it.coef.toDouble() * sqrt(it.rad.toDouble()) }
        val numericStr = MathEngine.formatDecimal(numericVal)
        val hasIrrational = combinedParts.any { it.key > 1L }

        val factoredTermsLatex = parsedTerms.mapIndexed { idx, t ->
            val absC = abs(t.coef)
            val sign = when {
                idx == 0 && t.coef < 0 -> "-"
                idx == 0 -> ""
                t.coef < 0 -> " - "
                else -> " + "
            }
            val cStr = if (absC == 1L) "" else absC.toString()
            val (outF, inR) = simplifySquareRoot(t.rad)
            val insideExpr = if (outF > 1L && inR > 1L) "${outF}^{2} \\cdot $inR" else if (outF > 1L) "${outF}^{2}" else "${t.rad}"
            "$sign$cStr\\sqrt{$insideExpr}"
        }.joinToString("")

        val groupedCoeffsLatex = groupedByRad.entries.joinToString(" + ") { (rad, _) ->
            val termsWithRad = parsedTerms.filter { it.baseRad == rad }
            val sumStr = termsWithRad.mapIndexed { i, it ->
                val v = it.outFactor
                if (i == 0) v.toString() else if (v < 0) " - ${abs(v)}" else " + $v"
            }.joinToString("")
            when {
                rad == 0L -> "0"
                rad == 1L -> "($sumStr)"
                else -> "($sumStr)\\sqrt{$rad}"
            }
        }

        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar los radicales de la operación",
                ruleApplied = "Análisis de suma y resta de radicales",
                explanation = "Observamos si los radicandos son distintos para factorizarlos y buscar radicales semejantes.",
                mathLatex = problemLatex
            ),
            MathStep(
                stepNumber = 2,
                title = "Factorizar cada radicando como cuadrado por factor",
                ruleApplied = "Descomposición en factores cuadrados",
                explanation = "Reescribimos cada número bajo la raíz separando el mayor cuadrado perfecto posible.",
                mathLatex = "$problemLatex = $factoredTermsLatex"
            ),
            MathStep(
                stepNumber = 3,
                title = "Extraer factores cuadrados fuera de cada raíz",
                ruleApplied = "Propiedad √(a²·b) = a√b",
                explanation = "Sacamos la raíz cuadrada de cada factor elevado al cuadrado hacia el coeficiente exterior.",
                mathLatex = "$factoredTermsLatex = $simplifiedTermsLatex"
            ),
            MathStep(
                stepNumber = 4,
                title = "Agrupar radicales con el mismo radicando",
                ruleApplied = "Factorización de radicales semejantes",
                explanation = "Reunimos entre paréntesis los coeficientes que multiplican al mismo radical.",
                mathLatex = "$simplifiedTermsLatex = $groupedCoeffsLatex"
            ),
            MathStep(
                stepNumber = 5,
                title = "Operar los coeficientes para obtener la forma exacta",
                ruleApplied = "Reducción de términos radicales semejantes",
                explanation = "Sumamos o restamos los coeficientes para dejar la expresión radical simplificada.",
                mathLatex = "$groupedCoeffsLatex = $exactLatex"
            )
        )
        val integerPow = if (!hasIrrational) {
            exactLatex.toLongOrNull()?.let { toPowerFormLatex(MathEngine.Fraction(it, 1L), forceSinglePrimeExp = onlyPowers) }
        } else null
        val symbolicOrPow = integerPow ?: exactLatex

        if (onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = 6,
                    title = "Mantener la forma simbólica o en potencia",
                    ruleApplied = "Modo solo potencias y forma exacta",
                    explanation = "Expresamos el resultado final sin expandirlo a decimal completo.",
                    mathLatex = symbolicOrPow
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = 6,
                    title = "Operación intermedia: equivalencia numérica completa",
                    ruleApplied = "Evaluación decimal del radical exacto",
                    explanation = "Calculamos el valor decimal completo que representa la forma radical obtenida.",
                    mathLatex = "$exactLatex ${if (hasIrrational) "\\approx" else "="} $numericStr"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "radsum-${System.currentTimeMillis()}",
            title = "Operación exacta con radicales",
            topic = "Radicales y Raíces",
            problemLatex = problemLatex,
            steps = steps,
            exactResultLatex = if (onlyPowers) symbolicOrPow else if (showSym || !hasIrrational) exactLatex else numericStr,
            decimalApproximation = if (onlyPowers) null else numericStr,
            representedValue = if (onlyPowers) null else if (showSym && hasIrrational) numericStr else null,
            fullNumberLatex = if (onlyPowers) null else numericStr,
            powerFormLatex = if (hasIrrational) exactLatex else integerPow,
            isOnlyPowersResult = onlyPowers
        )
    }

    private fun buildSingleRootSolution(
        radicand: Long,
        index: Int,
        multiplier: Long,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false,
        fromFractionalExponent: Boolean = false
    ): MathSolution {
        val (outFactor, inFactor) = simplifyNthRoot(radicand, index)
        val totalOutside = multiplier * outFactor
        val exactLatex = formatRadicalLatex(totalOutside, inFactor, index)
        val numericVal = multiplier.toDouble() * radicand.toDouble().pow(1.0 / index.toDouble())
        val numericStr = MathEngine.formatDecimal(numericVal)

        val probLatex = when {
            fromFractionalExponent -> "$radicand^{\\frac{1}{$index}}"
            multiplier == 1L && index == 2 -> "\\sqrt{$radicand}"
            multiplier == 1L -> "\\sqrt[$index]{$radicand}"
            else -> "$multiplier\\sqrt{$radicand}"
        }

        val steps = mutableListOf<MathStep>()
        val rootCmd = if (index == 2) "\\sqrt" else "\\sqrt[$index]"
        val baseRadLatex = if (multiplier == 1L) "$rootCmd{$radicand}" else "$multiplier$rootCmd{$radicand}"

        steps.add(
            MathStep(
                stepNumber = 1,
                title = if (fromFractionalExponent) "Convertir el exponente fraccionario a radical" else "Identificar el índice y el radicando",
                ruleApplied = if (fromFractionalExponent) "Equivalencia a^(1/n) = ⁿ√a" else "Análisis del radical de índice $index",
                explanation = if (fromFractionalExponent) {
                    "Un exponente 1/$index equivale a calcular la raíz de índice $index de $radicand."
                } else {
                    "Analizamos el radicando $radicand bajo una raíz de índice $index para extraer factores exactos."
                },
                mathLatex = if (fromFractionalExponent) "$probLatex = $baseRadLatex" else probLatex
            )
        )

        if (radicand == 0L) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Evaluar la raíz de cero",
                    ruleApplied = "Propiedad ⁿ√0 = 0",
                    explanation = "Toda raíz de índice positivo de 0 es exactamente 0.",
                    mathLatex = "$baseRadLatex = 0"
                )
            )
        } else if (outFactor > 1L) {
            val powFactor = powLong(outFactor, index) ?: radicand
            val multPrefix = if (multiplier != 1L) "$multiplier" else ""
            val productInside = if (inFactor == 1L) "$powFactor" else "$powFactor \\times $inFactor"
            val powerInside = if (inFactor == 1L) "$outFactor^{$index}" else "$outFactor^{$index} \\times $inFactor"

            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Buscar la mayor potencia exacta de exponente $index",
                    ruleApplied = "Factorización del radicando ($radicand)",
                    explanation = "Descomponemos $radicand separando la mayor potencia de grado $index ($outFactor^$index = $powFactor).",
                    mathLatex = "$baseRadLatex = $multPrefix$rootCmd{$productInside} = $multPrefix$rootCmd{$powerInside}"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Separar el producto en raíces individuales",
                    ruleApplied = "Propiedad de radicales: $rootCmd{a·b} = $rootCmd{a} · $rootCmd{b}",
                    explanation = if (inFactor == 1L) {
                        "La potencia dentro de la raíz coincide con el índice $index."
                    } else {
                        "Separamos el factor con potencia exacta de la parte irreducible del radicando."
                    },
                    mathLatex = if (inFactor == 1L) {
                        "$multPrefix$rootCmd{$outFactor^{$index}}"
                    } else {
                        "$multPrefix$rootCmd{$outFactor^{$index}} \\cdot $rootCmd{$inFactor}"
                    }
                )
            )
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Extraer la raíz exacta y operar coeficientes",
                    ruleApplied = "Cancelación de índice y exponente: $rootCmd{a^$index} = a",
                    explanation = "Extraemos $outFactor fuera del radical${if (multiplier != 1L) " y multiplicamos por $multiplier ($multiplier × $outFactor = $totalOutside)" else ""}.",
                    mathLatex = "${if (multiplier != 1L) "$multiplier \\cdot $outFactor" else "$outFactor"}${if (inFactor == 1L) "" else "$rootCmd{$inFactor}"} = $exactLatex"
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Comprobar divisores de potencia $index en $radicand",
                    ruleApplied = "Verificación de factores primos",
                    explanation = "Probamos potencias de exponente $index (2^$index, 3^$index, ...) y comprobamos que ninguna divide exactamente a $radicand.",
                    mathLatex = "$baseRadLatex \\implies \\text{sin factor } a^{$index} > 1"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Confirmar radical irreducible",
                    ruleApplied = "Forma radical mínima",
                    explanation = "Como no existen factores extraíbles, $exactLatex ya está en su forma radical exacta irreducible.",
                    mathLatex = "$baseRadLatex = $exactLatex"
                )
            )
        }

        val hasIrrational = inFactor > 1L
        val rationalPowForm = if (!hasIrrational) {
            toPowerFormLatex(MathEngine.Fraction(totalOutside, 1L), forceSinglePrimeExp = onlyPowers)
        } else {
            null
        }
        val onlyPowResult = rationalPowForm ?: exactLatex

        if (onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = if (hasIrrational) "Conservar la forma radical exacta" else "Expresar el resultado únicamente en potencia",
                    ruleApplied = "Modo solo potencias y forma exacta",
                    explanation = "Dejamos el resultado final en su forma simbólica/exponencial sin desarrollar el número completo.",
                    mathLatex = onlyPowResult
                )
            )
        } else if (hasIrrational) {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Operación intermedia: calcular el valor numérico completo",
                    ruleApplied = "Aproximación decimal del radical exacto",
                    explanation = "Evaluamos el radical irreducible $exactLatex para conocer el número decimal que representa.",
                    mathLatex = "$exactLatex \\approx $numericStr"
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = steps.size + 1,
                    title = "Comprobar el resultado elevando al índice $index",
                    ruleApplied = "Verificación por operación inversa ($totalOutside^$index)",
                    explanation = "Comprobamos que elevar el resultado al índice $index devuelve el radicando original.",
                    mathLatex = "$totalOutside^{$index} = ${powLong(totalOutside, index) ?: numericStr}"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "root-${System.currentTimeMillis()}",
            title = if (hasIrrational) "Simplificación exacta de radical" else "Cálculo exacto de raíz",
            topic = "Radicales y Raíces",
            problemLatex = probLatex,
            steps = steps,
            exactResultLatex = if (onlyPowers) onlyPowResult else if (showSym || !hasIrrational) exactLatex else numericStr,
            decimalApproximation = if (onlyPowers) null else numericStr,
            representedValue = if (onlyPowers) null else if (showSym && hasIrrational) numericStr else null,
            fullNumberLatex = if (onlyPowers) null else numericStr,
            powerFormLatex = if (hasIrrational) exactLatex else rationalPowForm,
            isOnlyPowersResult = onlyPowers
        )
    }

    // -------------------------------------------------------------------------
    // 3. EXACT CONSTANTS (pi / e)
    // -------------------------------------------------------------------------
    private fun solveConstantExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val norm = input.trim().replace("π", "pi")
        val hasPi = WORD_PI_REGEX.containsMatchIn(norm)
        val hasE = WORD_E_REGEX.containsMatchIn(norm)
        val symName = when {
            hasPi && !hasE -> "pi"
            hasE && !hasPi -> "e"
            else -> return null
        }

        // Reject equations or other variables
        if (norm.contains("=") || norm.contains("<") || norm.contains(">")) return null
        val targetConstRegex = if (symName == "pi") WORD_PI_REGEX else WORD_E_REGEX
        val withoutConst = norm.replace(targetConstRegex, "")
        if (withoutConst.any { it.isLetter() }) return null

        val constDisplay = if (symName == "pi") "\\pi" else "e"
        val constVal = if (symName == "pi") Math.PI else Math.E

        // Verify the expression is strictly linear-homogeneous in the constant (k * const)
        // so nonlinear expressions like pi^2, sqrt(pi), ln(pi), 1/pi, or pi + 1 are rejected.
        val fnAtConst = MathEval.compileMathExpression(
            norm.replace(targetConstRegex, "($constVal)")
        ) ?: return null
        val fnAt1 = MathEval.compileMathExpression(
            norm.replace(targetConstRegex, "(1.0)")
        ) ?: return null
        val fnAt2 = MathEval.compileMathExpression(
            norm.replace(targetConstRegex, "(2.0)")
        ) ?: return null

        val totalNumeric = fnAtConst(0.0)
        val valAt1 = fnAt1(0.0)
        val valAt2 = fnAt2(0.0)
        if (!totalNumeric.isFinite() || !valAt1.isFinite() || !valAt2.isFinite()) return null
        if (abs(valAt2 - 2.0 * valAt1) > 1e-8 || abs(totalNumeric - valAt1 * constVal) > 1e-8) return null
        val ratio = valAt1

        // Find exact rational multiple of the constant
        val ratioFrac = toExactFraction(ratio) ?: return null
        if (ratioFrac.num == 0L) return null

        val symbolicLatex = when {
            ratioFrac.num == 1L && ratioFrac.den == 1L -> constDisplay
            ratioFrac.num == -1L && ratioFrac.den == 1L -> "-$constDisplay"
            ratioFrac.den == 1L -> "${ratioFrac.num}$constDisplay"
            ratioFrac.num == 1L -> "\\frac{$constDisplay}{${ratioFrac.den}}"
            ratioFrac.num == -1L -> "-\\frac{$constDisplay}{${ratioFrac.den}}"
            else -> "\\frac{${ratioFrac.num}$constDisplay}{${ratioFrac.den}}"
        }

        val numStr = MathEngine.formatDecimal(totalNumeric)
        val preview = MathEngine.formatRawPreviewLatex(input).replace("pi", "\\pi")

        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la constante exacta ($constDisplay)",
                ruleApplied = "Aritmética simbólica exacta",
                explanation = "Reconocemos la constante irracional $constDisplay y separamos las operaciones numéricas que la multiplican.",
                mathLatex = preview
            ),
            MathStep(
                stepNumber = 2,
                title = "Resolver potencias y coeficientes numéricos",
                ruleApplied = "Jerarquía PEMDAS sobre el coeficiente",
                explanation = "Evaluamos primero las potencias, multiplicaciones o fracciones del coeficiente conservando $constDisplay sin aproximar.",
                mathLatex = "$preview = ${ratioFrac.toLatex()}$constDisplay"
            ),
            MathStep(
                stepNumber = 3,
                title = "Consolidar la forma simbólica exacta",
                ruleApplied = "Expresión irreducible en múltiplos de $constDisplay",
                explanation = "Escribimos el resultado exacto simplificado en términos de $constDisplay.",
                mathLatex = symbolicLatex
            )
        )
        if (!onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = 4,
                    title = "Sustituir el valor decimal de la constante",
                    ruleApplied = "Valor conocido: $constDisplay ≈ ${MathEngine.formatDecimal(constVal)}",
                    explanation = "Antes de obtener el número final, sustituimos la constante por su aproximación decimal.",
                    mathLatex = "$symbolicLatex \\approx ${ratioFrac.toLatex()} \\times ${MathEngine.formatDecimal(constVal)}"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Operación intermedia: calcular el valor numérico completo",
                    ruleApplied = "Evaluación decimal final",
                    explanation = "Multiplicamos el coeficiente exacto por ${MathEngine.formatDecimal(constVal)} para saber el número completo que representa.",
                    mathLatex = "${ratioFrac.toLatex()} \\times ${MathEngine.formatDecimal(constVal)} = $numStr"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "const-${System.currentTimeMillis()}",
            title = "Expresión exacta con constante $constDisplay",
            topic = "Constantes Exactas",
            problemLatex = preview,
            steps = steps,
            exactResultLatex = if (showSym) symbolicLatex else numStr,
            decimalApproximation = if (onlyPowers) null else numStr,
            representedValue = if (onlyPowers) null else if (showSym) numStr else symbolicLatex,
            fullNumberLatex = if (onlyPowers) null else numStr,
            powerFormLatex = symbolicLatex,
            isOnlyPowersResult = onlyPowers
        )
    }

    // -------------------------------------------------------------------------
    // 4. LOGARITHMS
    // -------------------------------------------------------------------------
    private fun solveLogarithmExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val s = input.trim()
        val lnMatch = LN_E_REGEX.matchEntire(s.replace(" ", ""))
        if (lnMatch != null) {
            val exp = lnMatch.groupValues[1].ifEmpty { "1" }.toIntOrNull() ?: return null
            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar el logaritmo natural y su base",
                    ruleApplied = "Definición: ln(x) = log_e(x)",
                    explanation = "El logaritmo natural tiene como base implícita al número de Euler e.",
                    mathLatex = "\\ln(e^{$exp}) = \\log_{e}(e^{$exp})"
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Aplicar propiedad del logaritmo de una potencia",
                    ruleApplied = "ln(aⁿ) = n · ln(a)",
                    explanation = "Extraemos el exponente $exp multiplicando delante del logaritmo.",
                    mathLatex = "\\ln(e^{$exp}) = $exp \\cdot \\ln(e)"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Evaluar ln(e) = 1",
                    ruleApplied = "Identidad fundamental: log_b(b) = 1",
                    explanation = "Como el argumento coincide con la base e, su logaritmo vale exactamente 1.",
                    mathLatex = "$exp \\cdot \\ln(e) = $exp \\cdot 1"
                ),
                MathStep(
                    stepNumber = 4,
                    title = "Obtener y comprobar el resultado",
                    ruleApplied = "Forma exponencial equivalente",
                    explanation = "Multiplicamos para obtener el valor final y confirmamos la igualdad.",
                    mathLatex = "\\ln(e^{$exp}) = $exp"
                )
            )
            return MathSolution(
                id = "log-${System.currentTimeMillis()}",
                title = "Logaritmo natural exacto",
                topic = "Logaritmos y Exponentes",
                problemLatex = "\\ln(e^{$exp})",
                steps = steps,
                exactResultLatex = exp.toString(),
                decimalApproximation = exp.toString()
            )
        }

        val logMatch = LOG_GEN_REGEX.matchEntire(s.replace(" ", "")) ?: return null

        val isLn = logMatch.groupValues[1].isNotEmpty()
        val baseInt = if (isLn) null else (logMatch.groupValues[3].ifEmpty { "10" }.toIntOrNull() ?: return null)
        val argVal = logMatch.groupValues[4].toDoubleOrNull() ?: return null
        if (argVal <= 0.0 || (baseInt != null && baseInt <= 1)) return null

        val probLatex = when {
            isLn -> "\\ln(${MathEngine.formatDecimal(argVal)})"
            baseInt == 10 -> "\\log_{10}(${MathEngine.formatDecimal(argVal)})"
            else -> "\\log_{$baseInt}(${MathEngine.formatDecimal(argVal)})"
        }

        // Check if arg is an exact integer power of baseInt (e.g., log2(8) = 3, log(1000) = 3)
        val argLong = argVal.roundToLong()
        if (baseInt != null && abs(argVal - argLong.toDouble()) < 1e-9) {
            for (k in 0..20) {
                if (powLong(baseInt.toLong(), k) == argLong) {
                    val multChain = if (k in 2..6) {
                        List(k) { baseInt.toString() }.joinToString(" \\times ") + " = $argLong"
                    } else {
                        "$baseInt^{$k} = $argLong"
                    }
                    val steps = listOf(
                        MathStep(
                            stepNumber = 1,
                            title = "Identificar la base ($baseInt) y el argumento ($argLong)",
                            ruleApplied = "Definición de logaritmo: log_b(N) = x ⟺ bˣ = N",
                            explanation = "Buscamos a qué exponente debemos elevar la base $baseInt para obtener $argLong.",
                            mathLatex = "$probLatex = x \\iff $baseInt^{x} = $argLong"
                        ),
                        MathStep(
                            stepNumber = 2,
                            title = "Descomponer $argLong como producto de la base $baseInt",
                            ruleApplied = "Factorización en base $baseInt",
                            explanation = "Multiplicamos $baseInt sucesivamente hasta alcanzar $argLong.",
                            mathLatex = multChain
                        ),
                        MathStep(
                            stepNumber = 3,
                            title = "Expresar el argumento como potencia de base $baseInt",
                            ruleApplied = "Conversión exponencial: $argLong = $baseInt^$k",
                            explanation = "Sustituimos $argLong por su forma exponencial $baseInt^{$k} dentro del logaritmo.",
                            mathLatex = "$probLatex = \\log_{$baseInt}($baseInt^{$k})"
                        ),
                        MathStep(
                            stepNumber = 4,
                            title = "Aplicar la regla del exponente e identidad inversa",
                            ruleApplied = "log_b(bᵏ) = k · log_b(b) = k",
                            explanation = "Bajamos el exponente $k y aplicamos que log_$baseInt($baseInt) = 1.",
                            mathLatex = "\\log_{$baseInt}($baseInt^{$k}) = $k \\cdot \\log_{$baseInt}($baseInt) = $k"
                        ),
                        MathStep(
                            stepNumber = 5,
                            title = "Comprobar la solución en forma exponencial",
                            ruleApplied = "Verificación bᵏ = N",
                            explanation = "Confirmamos que al elevar $baseInt a la potencia $k resulta exactamente $argLong.",
                            mathLatex = "$baseInt^{$k} = $argLong \\implies $probLatex = $k"
                        )
                    )
                    val kPow = toPowerFormLatex(MathEngine.Fraction(k.toLong(), 1L), forceSinglePrimeExp = onlyPowers)
                    return MathSolution(
                        id = "logex-${System.currentTimeMillis()}",
                        title = "Logaritmo exacto por potencias",
                        topic = "Logaritmos y Exponentes",
                        problemLatex = probLatex,
                        steps = steps,
                        exactResultLatex = if (onlyPowers && kPow != null) kPow else k.toString(),
                        decimalApproximation = if (onlyPowers) null else k.toString(),
                        fullNumberLatex = if (onlyPowers) null else k.toString(),
                        powerFormLatex = kPow,
                        isOnlyPowersResult = onlyPowers
                    )
                }
            }
        }

        val numVal = when {
            isLn -> ln(argVal)
            baseInt == 10 -> log10(argVal)
            else -> ln(argVal) / ln(baseInt!!.toDouble())
        }
        val numStr = MathEngine.formatDecimal(numVal)
        val baseDisplay = if (isLn) "e" else baseInt.toString()
        val argDisp = MathEngine.formatDecimal(argVal)
        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar base ($baseDisplay) y argumento ($argDisp)",
                ruleApplied = "Definición de logaritmo: log_b(N) = x ⟺ bˣ = N",
                explanation = "Planteamos la ecuación exponencial equivalente para determinar si existe un exponente entero exacto.",
                mathLatex = "$probLatex = x \\iff $baseDisplay^{x} = $argDisp"
            ),
            MathStep(
                stepNumber = 2,
                title = "Verificar si $argDisp es potencia exacta de $baseDisplay",
                ruleApplied = "Análisis de potencias exactas",
                explanation = "Comprobamos que $argDisp no coincide con ninguna potencia entera de la base $baseDisplay.",
                mathLatex = "$argDisp \\neq $baseDisplay^{k} \\quad (k \\in \\mathbb{Z})"
            ),
            MathStep(
                stepNumber = 3,
                title = if (isLn || baseInt == 10) "Mantener la forma logarítmica simbólica exacta" else "Expresar mediante cambio de base",
                ruleApplied = if (isLn || baseInt == 10) "Expresión simbólica irreducible" else "Fórmula de cambio de base: log_b(N) = ln(N)/ln(b)",
                explanation = if (isLn || baseInt == 10) {
                    "Conservamos la notación exacta $probLatex para no perder precisión decimal."
                } else {
                    "Reescribimos el logaritmo en base $baseInt usando logaritmos naturales."
                },
                mathLatex = if (isLn || baseInt == 10) probLatex else "$probLatex = \\frac{\\ln($argDisp)}{\\ln($baseInt)}"
            )
        )
        if (!onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = 4,
                    title = "Operación intermedia: calcular el equivalente decimal",
                    ruleApplied = "Evaluación numérica del logaritmo",
                    explanation = "Calculamos la aproximación decimal para conocer el número real completo que representa $probLatex.",
                    mathLatex = "$probLatex \\approx $numStr"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Comprobar la aproximación exponencial",
                    ruleApplied = "Verificación inversa",
                    explanation = "Confirmamos que $baseDisplay elevado a $numStr se aproxima a $argDisp.",
                    mathLatex = "$baseDisplay^{$numStr} \\approx $argDisp"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "lognum-${System.currentTimeMillis()}",
            title = "Evaluación de logaritmo",
            topic = "Logaritmos y Exponentes",
            problemLatex = probLatex,
            steps = steps,
            exactResultLatex = if (showSym) probLatex else numStr,
            decimalApproximation = if (onlyPowers) null else numStr,
            representedValue = if (onlyPowers) null else if (showSym) numStr else probLatex,
            fullNumberLatex = if (onlyPowers) null else numStr,
            powerFormLatex = probLatex,
            isOnlyPowersResult = onlyPowers
        )
    }

    // -------------------------------------------------------------------------
    // 5. NOTABLE TRIGONOMETRY
    // -------------------------------------------------------------------------
    private data class TrigExact(val exactLatex: String, val numeric: Double)

    private fun solveNotableTrigExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false,
        angleUnit: AngleUnit? = null
    ): MathSolution? {
        val m = NOTABLE_TRIG_REGEX
            .matchEntire(input.trim()) ?: return null
        val fnRaw = m.groupValues[1].lowercase()
        val fnLatex = when (fnRaw) {
            "sin", "sen" -> "\\sin"
            "cos" -> "\\cos"
            else -> "\\tan"
        }
        val argStr = m.groupValues[2].trim().replace("π", "pi")
        val hasPi = argStr.contains("pi", ignoreCase = true)
        val hasDegSymbol = argStr.contains("°")
        if (angleUnit == AngleUnit.RAD && !hasPi && !hasDegSymbol) {
            return null
        }
        val isRadians = hasPi && !hasDegSymbol

        val deg: Int = if (isRadians) {
            val compiled = MathEval.compileMathExpression(
                argStr.replace("pi", "(${Math.PI})", ignoreCase = true)
            ) ?: return null
            val rad = compiled(0.0)
            if (!rad.isFinite()) return null
            val degDouble = rad * 180.0 / Math.PI
            if (!degDouble.isFinite() || abs(degDouble - degDouble.roundToLong()) > 1e-6) return null
            degDouble.roundToLong().toInt()
        } else {
            val d = argStr.replace("°", "").toDoubleOrNull() ?: return null
            if (abs(d - d.roundToLong()) > 1e-6) return null
            d.roundToLong().toInt()
        }

        val normDeg = ((deg % 360) + 360) % 360
        if (normDeg !in setOf(0, 30, 45, 60, 90, 120, 135, 150, 180, 210, 225, 240, 270, 300, 315, 330)) {
            return null
        }

        val radAngle = normDeg * Math.PI / 180.0
        val exact: TrigExact = when (fnRaw) {
            "sin", "sen" -> trigSinExact(normDeg, sin(radAngle))
            "cos" -> trigCosExact(normDeg, cos(radAngle))
            else -> trigTanExact(normDeg, tan(radAngle)) ?: return null
        }

        val argLatex = if (isRadians) MathEngine.formatRawPreviewLatex(argStr).replace("pi", "\\pi") else "$deg^{\\circ}"
        val numStr = MathEngine.formatDecimal(exact.numeric)
        val hasRadical = exact.exactLatex.contains("\\sqrt") || exact.exactLatex.contains("\\frac")

        val quadrantText = when {
            normDeg in 1..89 -> "primer cuadrante (I)"
            normDeg in 91..179 -> "segundo cuadrante (II)"
            normDeg in 181..269 -> "tercer cuadrante (III)"
            normDeg in 271..359 -> "cuarto cuadrante (IV)"
            else -> "eje coordenado"
        }
        val refAngle = when {
            normDeg <= 90 -> normDeg
            normDeg <= 180 -> 180 - normDeg
            normDeg <= 270 -> normDeg - 180
            else -> 360 - normDeg
        }
        val signDesc = if (exact.numeric < -1e-9) "negativo (−)" else if (exact.numeric > 1e-9) "positivo (+)" else "cero (0)"

        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la razón trigonométrica y el ángulo",
                ruleApplied = "Conversión a ángulo notable en grados",
                explanation = "Reconocemos la función $fnLatex y ubicamos el ángulo equivalente $normDeg°.",
                mathLatex = "$fnLatex($argLatex) = $fnLatex($normDeg^{\\circ})"
            ),
            MathStep(
                stepNumber = 2,
                title = "Determinar el cuadrante y el ángulo de referencia",
                ruleApplied = "Reducción al primer cuadrante",
                explanation = "El ángulo $normDeg° se sitúa en el $quadrantText con ángulo de referencia $refAngle°.",
                mathLatex = "\\theta_{\\text{ref}} = $refAngle^{\\circ}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Determinar el signo en el $quadrantText",
                ruleApplied = "Regla de signos en el círculo unitario",
                explanation = "En el $quadrantText, el valor de $fnLatex($normDeg°) tiene signo $signDesc.",
                mathLatex = "\\text{Signo de } $fnLatex($normDeg^{\\circ}) : $signDesc"
            ),
            MathStep(
                stepNumber = 4,
                title = "Obtener el valor exacto por triángulo notable",
                ruleApplied = "Triángulos notables (30°−60°−90° y 45°−45°−90°)",
                explanation = "Aplicamos la razón exacta en fracción y radical correspondiente al ángulo de referencia $refAngle°.",
                mathLatex = "$fnLatex($normDeg^{\\circ}) = ${exact.exactLatex}"
            )
        )
        if (!onlyPowers) {
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Operación intermedia: calcular la equivalencia decimal",
                    ruleApplied = "Conversión de forma exacta a número completo",
                    explanation = "Evaluamos numéricamente ${exact.exactLatex} para conocer su representación decimal.",
                    mathLatex = "${exact.exactLatex} ${if (exact.exactLatex.contains("\\sqrt")) "\\approx" else "="} $numStr"
                )
            )
        }

        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "trig-${System.currentTimeMillis()}",
            title = "Valor trigonométrico exacto",
            topic = "Trigonometría",
            problemLatex = "$fnLatex($argLatex)",
            steps = steps,
            exactResultLatex = if (onlyPowers) exact.exactLatex else if (showSym || !hasRadical) exact.exactLatex else numStr,
            decimalApproximation = if (onlyPowers) null else numStr,
            representedValue = if (onlyPowers) null else if (showSym && hasRadical) numStr else null,
            fullNumberLatex = if (onlyPowers) null else numStr,
            powerFormLatex = if (hasRadical) exact.exactLatex else null,
            isOnlyPowersResult = onlyPowers
        )
    }

    private fun trigSinExact(deg: Int, numeric: Double): TrigExact = when (deg) {
        0, 180 -> TrigExact("0", 0.0)
        90 -> TrigExact("1", 1.0)
        270 -> TrigExact("-1", -1.0)
        30, 150 -> TrigExact("\\frac{1}{2}", 0.5)
        210, 330 -> TrigExact("-\\frac{1}{2}", -0.5)
        45, 135 -> TrigExact("\\frac{\\sqrt{2}}{2}", numeric)
        225, 315 -> TrigExact("-\\frac{\\sqrt{2}}{2}", numeric)
        60, 120 -> TrigExact("\\frac{\\sqrt{3}}{2}", numeric)
        240, 300 -> TrigExact("-\\frac{\\sqrt{3}}{2}", numeric)
        else -> TrigExact(MathEngine.formatDecimal(numeric), numeric)
    }

    private fun trigCosExact(deg: Int, numeric: Double): TrigExact =
        trigSinExact((deg + 90) % 360, numeric)

    private fun trigTanExact(deg: Int, numeric: Double): TrigExact? = when (deg) {
        0, 180 -> TrigExact("0", 0.0)
        90, 270 -> null // undefined
        45, 225 -> TrigExact("1", 1.0)
        135, 315 -> TrigExact("-1", -1.0)
        30, 210 -> TrigExact("\\frac{\\sqrt{3}}{3}", numeric)
        150, 330 -> TrigExact("-\\frac{\\sqrt{3}}{3}", numeric)
        60, 240 -> TrigExact("\\sqrt{3}", numeric)
        120, 300 -> TrigExact("-\\sqrt{3}", numeric)
        else -> TrigExact(MathEngine.formatDecimal(numeric), numeric)
    }

    // -------------------------------------------------------------------------
    // 6. FACTORIALS
    // -------------------------------------------------------------------------
    private fun solveFactorialExpression(
        input: String,
        preferSymbolic: Boolean,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val m = FACTORIAL_REGEX.matchEntire(input.trim()) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        if (n < 0 || n > 15) return null

        var prod = 1L
        for (k in 2..n) prod *= k
        val chainLatex = if (n <= 1) "1" else (n downTo 1).joinToString(" \\times ")

        val partialSteps = if (n >= 3) {
            var acc = n.toLong()
            val lines = mutableListOf<String>()
            for (k in (n - 1) downTo 1) {
                val prev = acc
                acc *= k
                lines.add("$prev \\times $k = $acc")
            }
            lines.joinToString(",\\quad ")
        } else {
            "$chainLatex = $prod"
        }

        val prodPow = toPowerFormLatex(MathEngine.Fraction(prod, 1L), forceSinglePrimeExp = onlyPowers)
        val steps = mutableListOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar el entero n del factorial",
                ruleApplied = "Notación factorial n!",
                explanation = "El símbolo factorial indica el producto de todos los enteros positivos desde 1 hasta $n.",
                mathLatex = "$n!"
            ),
            MathStep(
                stepNumber = 2,
                title = "Expresar la definición decreciente",
                ruleApplied = "n! = n × (n − 1) × ... × 1",
                explanation = "Desglosamos todos los factores enteros desde $n hasta 1.",
                mathLatex = "$n! = $chainLatex"
            )
        )
        if (onlyPowers) {
            val onlyRes = prodPow ?: "$n!"
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Factorizar cada número compuesto en potencias primas",
                    ruleApplied = "Descomposición en factores primos",
                    explanation = "Reescribimos cada factor compuesto en potencias de números primos para agrupar los exponentes.",
                    mathLatex = "$n! = $onlyRes"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 4,
                    title = "Conservar el resultado en potencias sin expandir",
                    ruleApplied = "Modo solo potencias",
                    explanation = "Dejamos el factorial factorizado en potencias sin mostrar el número entero completo.",
                    mathLatex = onlyRes
                )
            )
        } else {
            steps.add(
                MathStep(
                    stepNumber = 3,
                    title = "Operación intermedia: multiplicar de forma progresiva",
                    ruleApplied = "Asociatividad de la multiplicación",
                    explanation = "Calculamos paso a paso los productos acumulados de izquierda a derecha.",
                    mathLatex = partialSteps
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 4,
                    title = "Consolidar el valor numérico del factorial",
                    ruleApplied = "Resultado entero del producto completo",
                    explanation = "Completamos las multiplicaciones para obtener el número completo $prod.",
                    mathLatex = "$chainLatex = $prod"
                )
            )
            steps.add(
                MathStep(
                    stepNumber = 5,
                    title = "Relacionar notación compacta y valor completo",
                    ruleApplied = "Equivalencia $n! ↔ $prod",
                    explanation = "Mostramos tanto la expresión compacta $n! como el número completo que representa ($prod).",
                    mathLatex = "$n! = $prod${if (prodPow != null) " = $prodPow" else ""}"
                )
            )
        }

        val onlyPowRes = prodPow ?: "$n!"
        val showSym = onlyPowers || preferSymbolic
        return MathSolution(
            id = "fact-${System.currentTimeMillis()}",
            title = "Cálculo de factorial",
            topic = "Combinatoria y Factoriales",
            problemLatex = "$n!",
            steps = steps,
            exactResultLatex = if (onlyPowers) onlyPowRes else if (showSym && n >= 2) "$n!" else prod.toString(),
            decimalApproximation = if (onlyPowers) null else prod.toString(),
            representedValue = if (onlyPowers) null else if (showSym && n >= 2) prod.toString() else if (n >= 2) "$n!" else null,
            fullNumberLatex = if (onlyPowers) null else prod.toString(),
            powerFormLatex = prodPow ?: if (n >= 2) "$n!" else null,
            isOnlyPowersResult = onlyPowers
        )
    }

    private fun toExactFraction(value: Double): MathEngine.Fraction? {
        if (!value.isFinite() || abs(value) > 1e9) return null
        for (den in 1L..1000L) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den.toDouble()) < 1e-10) {
                return MathEngine.Fraction(num, den)
            }
        }
        return null
    }
}
