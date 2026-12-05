package com.example.math

import net.objecthunter.exp4j.ExpressionBuilder
import net.objecthunter.exp4j.function.Function
import net.objecthunter.exp4j.operator.Operator
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Offline mathematical and scientific expression evaluator backed by exp4j.
 * Evaluates arithmetic, powers, roots, factorials, constants (pi, e),
 * logarithms (log base 10, ln base e, log2), and trigonometric/hyperbolic functions
 * completely offline with friendly domain and syntax error messages.
 */
class OfflineCalculator {

    sealed interface EvaluationResult {
        data class Success(
            val value: Double,
            val formatted: String,
            val normalizedExpression: String
        ) : EvaluationResult

        data class Error(val message: String) : EvaluationResult
    }

    private val factorialOperator = object : Operator("!", 1, true, PRECEDENCE_POWER + 1) {
        override fun apply(vararg args: Double): Double {
            val v = args[0]
            if (!v.isFinite() || v < 0.0 || abs(v - v.roundToLong().toDouble()) > 1e-9) {
                throw IllegalArgumentException("FACTORIAL_NON_INT")
            }
            val n = v.roundToLong()
            if (n > 170L) {
                throw IllegalArgumentException("FACTORIAL_OVERFLOW")
            }
            var acc = 1.0
            for (k in 2L..n) {
                acc *= k.toDouble()
            }
            return acc
        }
    }

    private val degFunctions: List<Function> by lazy { buildFunctions(useDegrees = true) }
    private val radFunctions: List<Function> by lazy { buildFunctions(useDegrees = false) }

    private fun buildFunctions(useDegrees: Boolean): List<Function> {
        fun toRad(v: Double): Double = if (useDegrees) v * PI / 180.0 else v
        fun fromRad(r: Double): Double = if (useDegrees) r * 180.0 / PI else r

        return listOf(
            object : Function("sin", 1) {
                override fun apply(vararg args: Double): Double = sin(toRad(args[0]))
            },
            object : Function("cos", 1) {
                override fun apply(vararg args: Double): Double = cos(toRad(args[0]))
            },
            object : Function("tan", 1) {
                override fun apply(vararg args: Double): Double {
                    val rad = toRad(args[0])
                    val c = cos(rad)
                    if (!c.isFinite() || abs(c) < 1e-12) {
                        throw ArithmeticException("TAN_UNDEFINED")
                    }
                    return tan(rad)
                }
            },
            object : Function("asin", 1) {
                override fun apply(vararg args: Double): Double {
                    val v = args[0]
                    if (v < -1.0 || v > 1.0) throw ArithmeticException("DOMAIN_TRIG_INV")
                    return fromRad(asin(v))
                }
            },
            object : Function("acos", 1) {
                override fun apply(vararg args: Double): Double {
                    val v = args[0]
                    if (v < -1.0 || v > 1.0) throw ArithmeticException("DOMAIN_TRIG_INV")
                    return fromRad(acos(v))
                }
            },
            object : Function("atan", 1) {
                override fun apply(vararg args: Double): Double = fromRad(atan(args[0]))
            },
            object : Function("sinh", 1) {
                override fun apply(vararg args: Double): Double = sinh(args[0])
            },
            object : Function("cosh", 1) {
                override fun apply(vararg args: Double): Double = cosh(args[0])
            },
            object : Function("tanh", 1) {
                override fun apply(vararg args: Double): Double = tanh(args[0])
            },
            object : Function("sqrt", 1) {
                override fun apply(vararg args: Double): Double {
                    if (args[0] < 0.0) throw ArithmeticException("DOMAIN_SQRT")
                    return sqrt(args[0])
                }
            },
            object : Function("cbrt", 1) {
                override fun apply(vararg args: Double): Double = cbrt(args[0])
            },
            object : Function("abs", 1) {
                override fun apply(vararg args: Double): Double = abs(args[0])
            },
            // Scientific calculator convention: log = base 10, ln = natural log
            object : Function("log", 1) {
                override fun apply(vararg args: Double): Double {
                    if (args[0] <= 0.0) throw ArithmeticException("DOMAIN_LOG")
                    return log10(args[0])
                }
            },
            object : Function("log10", 1) {
                override fun apply(vararg args: Double): Double {
                    if (args[0] <= 0.0) throw ArithmeticException("DOMAIN_LOG")
                    return log10(args[0])
                }
            },
            object : Function("ln", 1) {
                override fun apply(vararg args: Double): Double {
                    if (args[0] <= 0.0) throw ArithmeticException("DOMAIN_LOG")
                    return ln(args[0])
                }
            },
            object : Function("log2", 1) {
                override fun apply(vararg args: Double): Double {
                    if (args[0] <= 0.0) throw ArithmeticException("DOMAIN_LOG")
                    return ln(args[0]) / ln(2.0)
                }
            },
            object : Function("exp", 1) {
                override fun apply(vararg args: Double): Double = exp(args[0])
            },
            object : Function("floor", 1) {
                override fun apply(vararg args: Double): Double = floor(args[0])
            },
            object : Function("ceil", 1) {
                override fun apply(vararg args: Double): Double = ceil(args[0])
            },
            object : Function("round", 1) {
                override fun apply(vararg args: Double): Double = round(args[0])
            }
        )
    }

    fun normalizeExpression(rawExpression: String, useDegrees: Boolean = true): String {
        val withFracs = MathEngine.convertLatexFractionsToInline(rawExpression.trim())
        var cleaned = MathEngine.normalizeSpanishMathPhrasing(withFracs)
        if (cleaned.isEmpty()) return ""

        cleaned = cleaned
            .replace(REGEX_LEADING_FN, "")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("π", "pi")
            .replace("PI", "pi")
            .replace(REGEX_NEG_SUPERSCRIPT) { m -> "^(-${superscriptsToAscii(m.groupValues[1])})" }
            .replace(REGEX_POS_SUPERSCRIPT) { m -> "^(${superscriptsToAscii(m.groupValues[1])})" }
            .replace(REGEX_ABS_BARS, "abs($1)")
            .replace(REGEX_PERCENT) { m -> "(${m.groupValues[1]}/100)" }
            .replace(REGEX_SEN_CALL, "sin(")
            .replace(REGEX_ARCSIN_CALL, "asin(")
            .replace(REGEX_ARCSEN_CALL, "asin(")
            .replace(REGEX_ARCCOS_CALL, "acos(")
            .replace(REGEX_ARCTAN_CALL, "atan(")
            .replace(REGEX_SQRT_PAREN, "sqrt(")
            .replace(REGEX_SQRT_ARG, "sqrt($1)")
            .replace(REGEX_CBRT_PAREN, "cbrt(")
            .replace(REGEX_CBRT_ARG, "cbrt($1)")
            .replace(REGEX_DEGREE) { m ->
                if (useDegrees) m.groupValues[1] else "(${m.groupValues[1]}*pi/180)"
            }
            .replace(REGEX_CLOSE_PAREN_MULT, ")*")
            .replace(REGEX_FACTORIAL_MULT, "!*")
            .replace(REGEX_NUM_PAREN_MULT, "$1*")
            .replace(REGEX_NUM_ALPHA_MULT, "$1*$2")
            .replace(REGEX_CONST_MULT, "$1*")
            .trim()

        // Auto-close unmatched opening parentheses cleanly
        val openCount = cleaned.count { it == '(' }
        val closeCount = cleaned.count { it == ')' }
        if (openCount > closeCount) {
            cleaned += ")".repeat(openCount - closeCount)
        }
        return cleaned
    }

    fun evaluate(
        rawExpression: String,
        useDegrees: Boolean = true,
        variableX: Double? = null
    ): EvaluationResult {
        val normalized = normalizeExpression(rawExpression, useDegrees)
        if (normalized.isEmpty() || normalized == "-") {
            return EvaluationResult.Error("Error de sintaxis")
        }
        if (normalized.contains("=")) {
            return EvaluationResult.Error("Error de sintaxis")
        }

        return try {
            val builder = ExpressionBuilder(normalized)
                .functions(if (useDegrees) degFunctions else radFunctions)
                .operator(factorialOperator)

            if (variableX != null) {
                builder.variable("x")
            }

            val expr = builder.build()
            if (variableX != null) {
                expr.setVariable("x", variableX)
            }

            val value = expr.evaluate()
            if (!value.isFinite()) {
                EvaluationResult.Error("Error matemático")
            } else {
                EvaluationResult.Success(
                    value = value,
                    formatted = formatNumber(value),
                    normalizedExpression = normalized
                )
            }
        } catch (ae: ArithmeticException) {
            val msg = when (ae.message) {
                "TAN_UNDEFINED" -> "Tangente indefinida"
                "DOMAIN_SQRT" -> "Error de dominio (√)"
                "DOMAIN_LOG" -> "Error de dominio (log)"
                "DOMAIN_TRIG_INV" -> "Fuera de dominio [-1, 1]"
                else -> "División entre cero"
            }
            EvaluationResult.Error(msg)
        } catch (iae: IllegalArgumentException) {
            val msg = when (iae.message) {
                "FACTORIAL_NON_INT" -> "Requiere entero ≥ 0"
                "FACTORIAL_OVERFLOW" -> "Número demasiado grande"
                else -> "Error de sintaxis"
            }
            EvaluationResult.Error(msg)
        } catch (_: Exception) {
            EvaluationResult.Error("Error de sintaxis")
        }
    }

    fun evaluateOrNull(
        rawExpression: String,
        useDegrees: Boolean = true,
        variableX: Double? = null
    ): Double? {
        return when (val res = evaluate(rawExpression, useDegrees, variableX)) {
            is EvaluationResult.Success -> res.value
            is EvaluationResult.Error -> null
        }
    }

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "Error"
        val clean = if (abs(value) < 1e-12) 0.0 else value
        val nearestInt = clean.roundToLong()
        if (abs(clean) < 1e12 && abs(clean - nearestInt.toDouble()) < 1e-10) {
            return nearestInt.toString()
        }
        if (abs(clean) >= 1e12 || (abs(clean) > 0.0 && abs(clean) < 1e-7)) {
            val sci = String.format(Locale.US, "%.8e", clean)
            return sci.replace(REGEX_SCI_ZERO_TRIM, "")
        }
        val formatted = String.format(Locale.US, "%.10f", clean)
            .trimEnd('0')
            .trimEnd('.')
        return if (formatted == "-0") "0" else formatted
    }

    companion object {
        val default: OfflineCalculator = OfflineCalculator()

        private val REGEX_LEADING_FN = Regex("""^(y|[fghp]\s*\(\s*x\s*\))\s*=\s*""", RegexOption.IGNORE_CASE)
        private val REGEX_NEG_SUPERSCRIPT = Regex("""⁻([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
        private val REGEX_POS_SUPERSCRIPT = Regex("""([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
        private val REGEX_ABS_BARS = Regex("""\|([^|]+)\|""")
        private val REGEX_PERCENT = Regex("""(\([^()]+\)|\d+(?:\.\d+)?)\s*%""")
        private val REGEX_SEN_CALL = Regex("""\bsen\s*\(""", RegexOption.IGNORE_CASE)
        private val REGEX_ARCSIN_CALL = Regex("""\barcsin\s*\(""", RegexOption.IGNORE_CASE)
        private val REGEX_ARCSEN_CALL = Regex("""\barcsen\s*\(""", RegexOption.IGNORE_CASE)
        private val REGEX_ARCCOS_CALL = Regex("""\barccos\s*\(""", RegexOption.IGNORE_CASE)
        private val REGEX_ARCTAN_CALL = Regex("""\barctan\s*\(""", RegexOption.IGNORE_CASE)
        private val REGEX_SQRT_PAREN = Regex("""√\s*\(""")
        private val REGEX_SQRT_ARG = Regex("""√\s*([a-zA-Z0-9_.]+)""")
        private val REGEX_CBRT_PAREN = Regex("""∛\s*\(""")
        private val REGEX_CBRT_ARG = Regex("""∛\s*([a-zA-Z0-9_.]+)""")
        private val REGEX_DEGREE = Regex("""(\d+(?:\.\d+)?)\s*°""")
        private val REGEX_CLOSE_PAREN_MULT = Regex("""\)\s*(?=\(|\d|[a-zA-Z])""")
        private val REGEX_FACTORIAL_MULT = Regex("""!\s*(?=\(|\d|[a-zA-Z])""")
        private val REGEX_NUM_PAREN_MULT = Regex("""(?<![a-zA-Z0-9_.])(\d+(?:\.\d+)?)\s*(?=\()""")
        private val REGEX_NUM_ALPHA_MULT = Regex("""(?<![a-zA-Z0-9_.])(\d+(?:\.\d+)?)(?!(?:e|E)[+-]?\d)([a-zA-Z])""")
        private val REGEX_CONST_MULT = Regex("""(?<![a-zA-Z0-9_.])(pi|e)(?=\d|\()""")
        private val REGEX_SCI_ZERO_TRIM = Regex("""\.?0+(?=e)""")

        private fun superscriptsToAscii(text: String): String = buildString(text.length) {
            for (ch in text) {
                append(
                    when (ch) {
                        '⁰' -> '0'; '¹' -> '1'; '²' -> '2'; '³' -> '3'; '⁴' -> '4'
                        '⁵' -> '5'; '⁶' -> '6'; '⁷' -> '7'; '⁸' -> '8'; '⁹' -> '9'
                        else -> ch
                    }
                )
            }
        }
    }
}
