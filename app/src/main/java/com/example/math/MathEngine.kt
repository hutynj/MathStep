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
import kotlin.math.sqrt

object MathEngine {

    data class Fraction(val rawNum: Long, val rawDen: Long = 1L) {
        val num: Long
        val den: Long
        val gcdUsed: Long

        init {
            require(rawDen != 0L) { "Denominador cero" }
            require(rawNum != Long.MIN_VALUE && rawDen != Long.MIN_VALUE) { "Desbordamiento numérico en fracción" }
            val sign = if (rawDen < 0L) -1L else 1L
            val nSigned = Math.multiplyExact(rawNum, sign)
            val dAbs = abs(rawDen)
            val g = gcd(abs(nSigned), dAbs)
            gcdUsed = if (nSigned == 0L) dAbs else g
            num = if (nSigned == 0L) 0L else nSigned / g
            den = if (nSigned == 0L) 1L else dAbs / g
        }

        operator fun plus(other: Fraction): Fraction {
            val g = gcd(den, other.den)
            val leftScale = other.den / g
            val rightScale = den / g
            val n = Math.addExact(Math.multiplyExact(num, leftScale), Math.multiplyExact(other.num, rightScale))
            val d = Math.multiplyExact(den / g, other.den)
            return Fraction(n, d)
        }

        operator fun minus(other: Fraction): Fraction {
            val g = gcd(den, other.den)
            val leftScale = other.den / g
            val rightScale = den / g
            val n = Math.subtractExact(Math.multiplyExact(num, leftScale), Math.multiplyExact(other.num, rightScale))
            val d = Math.multiplyExact(den / g, other.den)
            return Fraction(n, d)
        }

        operator fun times(other: Fraction): Fraction {
            val g1 = gcd(abs(num), other.den)
            val g2 = gcd(abs(other.num), den)
            return Fraction(
                Math.multiplyExact(num / g1, other.num / g2),
                Math.multiplyExact(den / g2, other.den / g1)
            )
        }

        operator fun div(other: Fraction): Fraction {
            require(other.num != 0L) { "División por cero" }
            val g1 = gcd(abs(num), abs(other.num))
            val g2 = gcd(den, other.den)
            return Fraction(
                Math.multiplyExact(num / g1, other.den / g2),
                Math.multiplyExact(den / g2, other.num / g1)
            )
        }

        operator fun unaryMinus(): Fraction = Fraction(Math.negateExact(num), den)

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
        if (a == Long.MIN_VALUE || b == Long.MIN_VALUE) return 1L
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
        if (a == Long.MIN_VALUE || b == Long.MIN_VALUE) throw ArithmeticException("MCM overflow")
        val ax = abs(a)
        val by = abs(b)
        if (ax == 0L || by == 0L) return 0L
        return Math.multiplyExact(ax / gcd(ax, by), by)
    }

    fun formatDecimal(value: Double): String {
        if (!value.isFinite()) return ""
        val rounded = (value * 10000.0).roundToLong() / 10000.0
        if (abs(rounded - rounded.roundToLong()) < 1e-9) {
            return rounded.roundToLong().toString()
        }
        return rounded.toString()
    }

    private val REGEX_PREVIEW_FRAC = Regex("""(?<!\{)(\b\d+)\s*/\s*(\d+)(?!\})""")
    private val REGEX_NEG_SUPERSCRIPT = Regex("""⁻([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
    private val REGEX_POS_SUPERSCRIPT = Regex("""([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
    private val REGEX_PREVIEW_SQRT_VAR = Regex("""√\s*([a-zA-Z0-9_.]+)""")
    private val REGEX_PREVIEW_CBRT_VAR = Regex("""∛\s*([a-zA-Z0-9_.]+)""")
    private val REGEX_PREVIEW_EMPTY_SQRT = Regex("""√(?!\s*[\{\[])""")
    private val REGEX_PREVIEW_EMPTY_CBRT = Regex("""∛(?!\s*[\{\[])""")
    private val REGEX_PREVIEW_EMPTY_POW = Regex("""\^\{\s*\}""")
    private val REGEX_PREVIEW_ABS = Regex("""(?<!\\left)(?<!\\right)\|([^|]+)\|""")

    private val REGEX_PREP_PREFIX = Regex(
        """^(?:por\s+favor\s+)?(?:corrige|corregir|verifica|verificar|comprueba|comprobar|resuelve|resolver|calcula|calcular|ecuaci[oó]n|ejercicio)\s*[:\-]?\s+""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_PREP_SQRT_PAREN = Regex("""√\s*\(""")
    private val REGEX_PREP_CBRT_PAREN = Regex("""∛\s*\(""")
    private val REGEX_PREP_ABS = Regex("""\|([^|]+)\|""")
    private val REGEX_PREP_FACT_DE = Regex("""\bfactorial\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_RAIZ_CUAD_DE = Regex("""\bra[ií]z\s+cuadrada\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_RAIZ_CUB_DE = Regex("""\bra[ií]z\s+c[uú]bica\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_RAIZ_DE = Regex("""\bra[ií]z\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_ARCSEN_DE = Regex("""\barc(?:o)?sen(?:o)?\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_ARCCOS_DE = Regex("""\barc(?:o)?cos(?:eno)?\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_ARCTAN_DE = Regex("""\barc(?:o)?tan(?:gente)?\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_SEN_DE = Regex("""\b(?:seno|sen)\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_COS_DE = Regex("""\bcoseno\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_TAN_DE = Regex("""\btangente\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_LN_DE = Regex("""\blogaritmo\s+natural\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_LOG_DE = Regex("""\blogaritmo\s+de\b""", RegexOption.IGNORE_CASE)
    private val REGEX_PREP_INV_DE = Regex("""\binverso\s+de\s+([+-]?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val REGEX_SPACED_MULT_X = Regex("""(\d+(?:\.\d+)?)\s+[xX]\s+(\d+(?:\.\d+)?)""")
    private val REGEX_DECIMAL_COMMA = Regex("""(\d),(\d)""")
    private val REGEX_OP_PLUS_MINUS = Regex("""\+\s*-""")
    private val REGEX_OP_MINUS_PLUS = Regex("""-\s*\+""")
    private val REGEX_OP_PLUS_PLUS = Regex("""\+\s*\+""")
    private val REGEX_OP_MINUS_MINUS = Regex("""-\s*-""")

    private val REGEX_SYS_SPLIT = Regex("[;\\n,]+")
    private val REGEX_FN_HEADER_CHECK = Regex("""^(?:y|[fghp]\s*\(\s*[a-zA-Z]\s*\))\s*=""", RegexOption.IGNORE_CASE)
    private val REGEX_PLAIN_NUMBER = Regex("""^[+-]?\d+(?:\.\d+)?$""")
    private val REGEX_PERCENT_OF = Regex("""^([+-]?\d+(?:\.\d+)?)\s*%\s*(?:de|of)\s*([+-]?\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE)
    private val REGEX_DERIV_PREFIX = Regex("""^(?:derivada\s+de|derivar|d/dx)\s*""", RegexOption.IGNORE_CASE)
    private val REGEX_WS = Regex("\\s+")
    private val REGEX_POLY_ALLOWED = Regex("""^[+\-0-9.xX^*]+$""")
    private val REGEX_POLY_TERM = Regex("""([+-])([^+-]+)""")
    private val REGEX_FN_CALL_EVAL = Regex(
        """^([fghp])\s*\(\s*([a-zA-Z])\s*\)\s*=\s*(.+?)\s*[;,]\s*\1\s*\(\s*([^)]+)\s*\)$""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_FN_EVAL_WORD = Regex(
        """^(?:evaluar\s+)?(.+?)\s+(?:en|para|cuando|si)\s+([a-zA-Z])\s*=\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_FN_ANALYSIS_HEADER = Regex("""^(y|[fghp]\s*\(\s*([a-zA-Z])\s*\))\s*=\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val REGEX_FN_ANALYSIS_STRIP = Regex("""^(y|[fghp]\s*\(\s*x\s*\))\s*=\s*""", RegexOption.IGNORE_CASE)
    private val REGEX_FRAC_ARITH_WHOLE = Regex("""^\s*([+-]?\s*\d+(?:\s*/\s*\d+)?)(\s*[+-]\s*\d+(?:\s*/\s*\d+)?)*\s*$""")
    private val REGEX_FRAC_ARITH_TERM = Regex("""([+-]?)\s*(\d+)(?:\s*/\s*(\d+))?""")
    private val REGEX_POLY_QUAD_TERM = Regex("""^(?:\d+(?:\.\d+)?\*)?x(?:\^2)?$""")
    private val REGEX_LITERAL_DEC = Regex("""^([+-]?\d+)\.(\d{1,8})$""")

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

    fun formatRawPreviewLatex(raw: String): String {
        val cleaned = normalizeSpanishMathPhrasing(raw.trim())
        if (cleaned.isEmpty()) return ""
        var s = cleaned
            .replace(REGEX_PREVIEW_FRAC, "\\\\frac{$1}{$2}")
            .replace("×", " \\cdot ")
            .replace("*", " \\cdot ")
            .replace("÷", " \\div ")
            .replace("−", "-")
            .replace(REGEX_NEG_SUPERSCRIPT) { m -> "^{-${superscriptsToAscii(m.groupValues[1])}}" }
            .replace(REGEX_POS_SUPERSCRIPT) { m -> "^{${superscriptsToAscii(m.groupValues[1])}}" }
            .replace("π", "\\pi ")
            .replace("log2(", "\\log_{2}(")

        s = replaceFuncCallWithLatexBraces(s, "∛", "\\sqrt[3]")
        s = replaceFuncCallWithLatexBraces(s, "√", "\\sqrt")
        s = replaceFuncCallWithLatexBraces(s, "cbrt", "\\sqrt[3]")
        s = replaceFuncCallWithLatexBraces(s, "sqrt", "\\sqrt")
        s = s.replace(REGEX_PREVIEW_SQRT_VAR, "\\\\sqrt{$1}")
        s = s.replace(REGEX_PREVIEW_CBRT_VAR, "\\\\sqrt[3]{$1}")
        s = s.replace(REGEX_PREVIEW_EMPTY_SQRT, "\\\\sqrt{\\\\square}")
        s = s.replace(REGEX_PREVIEW_EMPTY_CBRT, "\\\\sqrt[3]{\\\\square}")
        s = s.replace(REGEX_PREVIEW_EMPTY_POW, "^{\\\\square}")
        s = formatCaretExponentsForPreview(s)
        s = s.replace("||", "\uE001")
        s = s.replace(REGEX_PREVIEW_ABS, "\\\\left|$1\\\\right|")
        s = s.replace("\uE001", "\\left|\\square\\right|")

        return s
            .replace("≤", "\\le ")
            .replace("≥", "\\ge ")
            .replace("≠", "\\neq ")
            .replace("<=", "\\le ")
            .replace(">=", "\\ge ")
            .replace("!=", "\\neq ")
            .replace(";", "\\\\")
    }

    private fun formatCaretExponentsForPreview(input: String): String {
        if (!input.contains('^')) return input
        val sb = StringBuilder(input.length + 12)
        var i = 0
        while (i < input.length) {
            if (input[i] == '^') {
                var j = i + 1
                while (j < input.length && input[j].isWhitespace()) j++
                when {
                    j >= input.length -> {
                        sb.append("^{\\square}")
                        i = input.length
                    }
                    input[j] == '{' -> {
                        sb.append('^')
                        i = j
                    }
                    input[j] == '(' -> {
                        var depth = 1
                        var k = j + 1
                        while (k < input.length && depth > 0) {
                            if (input[k] == '(') depth++ else if (input[k] == ')') depth--
                            k++
                        }
                        val inner = (if (depth == 0) input.substring(j + 1, k - 1) else input.substring(j + 1)).trim()
                        sb.append("^{").append(inner.ifEmpty { "\\square" }).append('}')
                        i = if (depth == 0) k else input.length
                    }
                    input[j].isDigit() || input[j] == '-' || input[j] == '+' -> {
                        val start = j
                        var k = j
                        if (input[k] == '-' || input[k] == '+') k++
                        val numStart = k
                        while (k < input.length && (input[k].isDigit() || input[k] == '.')) k++
                        if (k > numStart) {
                            sb.append("^{").append(input.substring(start, k)).append('}')
                            i = k
                        } else {
                            sb.append("^{\\square}")
                            i = j
                        }
                    }
                    input[j].isLetter() -> {
                        sb.append("^{").append(input[j]).append('}')
                        i = j + 1
                    }
                    else -> {
                        sb.append("^{\\square}")
                        i = j
                    }
                }
            } else {
                sb.append(input[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun replaceFuncCallWithLatexBraces(
        input: String,
        funcName: String,
        latexPrefix: String
    ): String {
        val needle = "$funcName("
        if (!input.contains(needle, ignoreCase = true)) return input
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            if (input.startsWith(needle, startIndex = i, ignoreCase = true) &&
                (i == 0 || !input[i - 1].isLetterOrDigit())
            ) {
                var j = i + needle.length
                var depth = 1
                while (j < input.length && depth > 0) {
                    if (input[j] == '(') depth++
                    else if (input[j] == ')') depth--
                    if (depth > 0) j++
                }
                val rawInner = if (depth == 0) {
                    input.substring(i + needle.length, j)
                } else {
                    input.substring(i + needle.length)
                }
                val inner = replaceFuncCallWithLatexBraces(rawInner, funcName, latexPrefix)
                out.append(latexPrefix).append('{').append(inner.ifBlank { "\\square" }).append('}')
                i = if (depth == 0) j + 1 else input.length
                continue
            }
            out.append(input[i])
            i++
        }
        return out.toString()
    }

    fun convertLatexRootsToInline(raw: String): String {
        if (!raw.contains("\\sqrt")) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            if (raw.startsWith("\\sqrt", startIndex = i)) {
                var p = i + 5
                while (p < raw.length && raw[p].isWhitespace()) p++
                var rootIndex: String? = null
                if (p < raw.length && raw[p] == '[') {
                    val closeIdx = raw.indexOf(']', p + 1)
                    if (closeIdx > p) {
                        rootIndex = raw.substring(p + 1, closeIdx).trim()
                        p = closeIdx + 1
                        while (p < raw.length && raw[p].isWhitespace()) p++
                    }
                }
                val argGroup = extractBraceGroup(raw, p)
                if (argGroup != null) {
                    val inner = convertLatexRootsToInline(argGroup.first.trim())
                        .replace("\\square", "")
                        .trim()
                    when (rootIndex) {
                        "3" -> out.append("∛($inner)")
                        null, "2" -> out.append("√($inner)")
                        else -> out.append("($inner)^(1/$rootIndex)")
                    }
                    i = argGroup.second
                    continue
                }
            }
            out.append(raw[i])
            i++
        }
        return out.toString()
    }

    private val SPANISH_NUMBER_WORDS = mapOf(
        "cero" to "0",
        "uno" to "1",
        "dos" to "2",
        "tres" to "3",
        "cuatro" to "4",
        "cinco" to "5",
        "seis" to "6",
        "siete" to "7",
        "ocho" to "8",
        "nueve" to "9",
        "diez" to "10",
        "once" to "11",
        "doce" to "12",
        "trece" to "13",
        "catorce" to "14",
        "quince" to "15",
        "dieciseis" to "16",
        "dieciséis" to "16",
        "diecisiete" to "17",
        "dieciocho" to "18",
        "diecinueve" to "19",
        "veinte" to "20",
        "veintiuno" to "21",
        "veintidos" to "22",
        "veintidós" to "22",
        "veintitres" to "23",
        "veintitrés" to "23",
        "veinticuatro" to "24",
        "veinticinco" to "25",
        "veintiseis" to "26",
        "veintiséis" to "26",
        "veintisiete" to "27",
        "veintiocho" to "28",
        "veintinueve" to "29",
        "treinta" to "30",
        "cuarenta" to "40",
        "cincuenta" to "50",
        "sesenta" to "60",
        "setenta" to "70",
        "ochenta" to "80",
        "noventa" to "90",
        "cien" to "100"
    )

    private val SPANISH_TENS_MAP = mapOf(
        "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50,
        "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90
    )
    private val SPANISH_UNITS_MAP = mapOf(
        "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5,
        "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9
    )

    private val REGEX_SPANISH_MATH_CUE = Regex(
        """\b(?:elevado|cuadrado|cubo|m[aá]s|menos|multiplicado|dividido|entre|igual\s+a|ra[ií]z|seno?|coseno|tangente|logaritmo|factorial|inverso)\b""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_COMPOUND_TENS = Regex(
        """\b(treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa)\s+y\s+(uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve)\b""",
        RegexOption.IGNORE_CASE
    )
    private val REGEX_SPANISH_WORD = Regex("""\b[a-záéíóú]+\b""", RegexOption.IGNORE_CASE)
    private val REGEX_IGUAL_A = Regex("""\bigual\s+a\b""", RegexOption.IGNORE_CASE)
    private val REGEX_POR_CIENTO = Regex("""(\d+(?:\.\d+)?)\s+por\s+ciento\b""", RegexOption.IGNORE_CASE)
    private val REGEX_AL_CUADRADO = Regex("""(\)|[a-zA-Z0-9_.]+)\s+al\s+cuadrado\b""", RegexOption.IGNORE_CASE)
    private val REGEX_AL_CUBO = Regex("""(\)|[a-zA-Z0-9_.]+)\s+al\s+cubo\b""", RegexOption.IGNORE_CASE)
    private val REGEX_ELEVADO_PAREN = Regex("""\s*\belevado\s+a(?:\s+la)?\s+\(([^()]+)\)""", RegexOption.IGNORE_CASE)
    private val REGEX_ELEVADO_NEG = Regex("""\s*\belevado\s+a(?:\s+la)?\s+(?:-\s*|menos\s+)(\d+(?:\.\d+)?|[a-zA-Z])\b""", RegexOption.IGNORE_CASE)
    private val REGEX_ELEVADO_VAL = Regex("""\s*\belevado\s+a(?:\s+la)?\s+(\d+(?:\.\d+)?|[a-zA-Z])\b""", RegexOption.IGNORE_CASE)
    private val REGEX_A_LA_PAREN = Regex("""(?<![a-zA-Z])(\d+(?:\.\d+)?|\)|[a-zA-Z])\s+a\s+la\s+\(([^()]+)\)""", RegexOption.IGNORE_CASE)
    private val REGEX_A_LA_NEG = Regex("""(?<![a-zA-Z])(\d+(?:\.\d+)?|\)|[a-zA-Z])\s+a\s+la\s+(?:-\s*|menos\s+)(\d+(?:\.\d+)?|[a-zA-Z])\b""", RegexOption.IGNORE_CASE)
    private val REGEX_A_LA_VAL = Regex("""(?<![a-zA-Z])(\d+(?:\.\d+)?|\)|[a-zA-Z])\s+a\s+la\s+(\d+(?:\.\d+)?|[a-zA-Z])\b""", RegexOption.IGNORE_CASE)
    private val REGEX_MAS = Regex("""\bm[aá]s\b""", RegexOption.IGNORE_CASE)
    private val REGEX_MENOS = Regex("""\bmenos\b""", RegexOption.IGNORE_CASE)
    private val REGEX_MULT_POR = Regex("""\bmultiplicado\s+por\b""", RegexOption.IGNORE_CASE)
    private val REGEX_DIV_ENTRE = Regex("""\bdividido\s+(?:entre|por)\b""", RegexOption.IGNORE_CASE)
    private val REGEX_INFIX_POR = Regex("""(?<=[\d\)xyz])\s+por\s+(?=[\d\(xyz])""", RegexOption.IGNORE_CASE)
    private val REGEX_INFIX_ENTRE = Regex("""(?<=[\d\)xyz])\s+entre\s+(?=[\d\(xyz])""", RegexOption.IGNORE_CASE)
    private val REGEX_CARET_SPACES = Regex("""\s*\^\s*""")
    private val REGEX_MULTI_SPACES = Regex("""\s{2,}""")

    internal fun normalizeSpanishMathPhrasing(raw: String): String {
        if (raw.isBlank() || !raw.any { it.isLetter() }) return raw
        if (!REGEX_SPANISH_MATH_CUE.containsMatchIn(raw)) return raw
        var t = raw

        t = REGEX_COMPOUND_TENS.replace(t) { m ->
            val tens = SPANISH_TENS_MAP[m.groupValues[1].lowercase()] ?: 0
            val unit = SPANISH_UNITS_MAP[m.groupValues[2].lowercase()] ?: 0
            (tens + unit).toString()
        }

        t = REGEX_SPANISH_WORD.replace(t) { m ->
            SPANISH_NUMBER_WORDS[m.value.lowercase()] ?: m.value
        }

        t = t
            .replace(REGEX_IGUAL_A, " = ")
            .replace(REGEX_POR_CIENTO, "$1%")
            .replace(REGEX_AL_CUADRADO, "$1^2")
            .replace(REGEX_AL_CUBO, "$1^3")
            .replace(REGEX_ELEVADO_PAREN, "^($1)")
            .replace(REGEX_ELEVADO_NEG, "^(-$1)")
            .replace(REGEX_ELEVADO_VAL, "^$1")
            .replace(REGEX_A_LA_PAREN, "$1^($2)")
            .replace(REGEX_A_LA_NEG, "$1^(-$2)")
            .replace(REGEX_A_LA_VAL, "$1^$2")
            .replace(REGEX_MAS, " + ")
            .replace(REGEX_MENOS, " - ")
            .replace(REGEX_MULT_POR, " * ")
            .replace(REGEX_DIV_ENTRE, " / ")
            .replace(REGEX_INFIX_POR, " * ")
            .replace(REGEX_INFIX_ENTRE, " / ")
            .replace(REGEX_CARET_SPACES, "^")
            .replace(REGEX_MULTI_SPACES, " ")
            .trim()
        return t
    }

    private fun replaceSpanishFunctionPrefix(
        input: String,
        prefixRegex: Regex,
        funcName: String,
        asSuffix: Boolean = false
    ): String {
        var current = input
        var safety = 0
        while (safety < 16) {
            safety++
            val match = prefixRegex.find(current) ?: break
            var argStart = match.range.last + 1
            while (argStart < current.length && current[argStart].isWhitespace()) argStart++
            if (argStart >= current.length) break
            val (argContent, argEnd) = if (current[argStart] == '(') {
                var depth = 1
                var k = argStart + 1
                while (k < current.length && depth > 0) {
                    if (current[k] == '(') depth++ else if (current[k] == ')') depth--
                    k++
                }
                val inner = if (depth == 0) current.substring(argStart + 1, k - 1) else current.substring(argStart + 1)
                inner.trim() to if (depth == 0) k else current.length
            } else {
                var k = argStart
                if (current[k] == '+' || current[k] == '-') k++
                while (k < current.length && !current[k].isWhitespace() &&
                    (current[k].isLetterOrDigit() || current[k] in "._*/^")
                ) {
                    k++
                }
                if (k == argStart) break
                current.substring(argStart, k) to k
            }
            val replacement = if (asSuffix) {
                if (argContent.any { !it.isDigit() && it != '.' }) "($argContent)$funcName" else "$argContent$funcName"
            } else {
                "$funcName($argContent)"
            }
            current = current.substring(0, match.range.first) + replacement + current.substring(argEnd)
        }
        return current
    }

    /**
     * Converts balanced LaTeX fractions `\frac{num}{den}` (including nested braces) into
     * unambiguous inline math syntax compatible with arithmetic, linear, and AST parsers.
     */
    fun convertLatexFractionsToInline(raw: String): String {
        if (!raw.contains("\\frac")) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            if (raw.startsWith("\\frac", startIndex = i)) {
                var p = i + 5
                while (p < raw.length && raw[p].isWhitespace()) p++
                val numGroup = extractBraceGroup(raw, p)
                if (numGroup != null) {
                    var q = numGroup.second
                    while (q < raw.length && raw[q].isWhitespace()) q++
                    val denGroup = extractBraceGroup(raw, q)
                    if (denGroup != null) {
                        val numInner = convertLatexFractionsToInline(numGroup.first.trim())
                        val denInner = convertLatexFractionsToInline(denGroup.first.trim())
                        if (numInner.isNotEmpty() && denInner.isNotEmpty()) {
                            var look = denGroup.second
                            while (look < raw.length && raw[look].isWhitespace()) look++
                            val nextChar = raw.getOrNull(look)
                            val isPlainDigits = numInner.all { it.isDigit() } && denInner.all { it.isDigit() }
                            val needsParenForFollow = nextChar != null && (nextChar.isLetter() || nextChar == '(')
                            when {
                                isPlainDigits && !needsParenForFollow -> out.append("$numInner/$denInner")
                                isPlainDigits && needsParenForFollow -> out.append("($numInner/$denInner)")
                                else -> out.append("(($numInner)/($denInner))")
                            }
                            i = denGroup.second
                            continue
                        }
                    }
                }
            }
            out.append(raw[i])
            i++
        }
        return out.toString()
    }

    private fun extractBraceGroup(text: String, startIndex: Int): Pair<String, Int>? {
        if (startIndex >= text.length || text[startIndex] != '{') return null
        var depth = 0
        var i = startIndex
        while (i < text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return text.substring(startIndex + 1, i) to (i + 1)
                    }
                }
            }
            i++
        }
        return null
    }

    data class PreprocessedInput(
        val normalized: String,
        val corrections: List<String>
    )

    fun preprocessAndCorrectInput(rawInput: String): PreprocessedInput {
        val corrections = mutableListOf<String>()
        var text = rawInput.trim()
        if (text.isEmpty()) return PreprocessedInput("", corrections)

        // Strip conversational prefixes that shouldn't block local equation solving or correction
        val stripped = text.replace(REGEX_PREP_PREFIX, "").trim()
        if (stripped != text && stripped.isNotEmpty()) {
            text = stripped
            corrections.add("Se limpió el texto introductorio alrededor de la expresión")
        }

        val withInlineFracs = convertLatexFractionsToInline(text)
        if (withInlineFracs != text) {
            text = withInlineFracs
            corrections.add("Fracciones LaTeX normalizadas")
        }

        text = text
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("≤", "<=")
            .replace("≥", ">=")
            .replace("≠", "!=")
            .replace(REGEX_NEG_SUPERSCRIPT) { m -> "^(-${superscriptsToAscii(m.groupValues[1])})" }
            .replace(REGEX_POS_SUPERSCRIPT) { m -> "^(${superscriptsToAscii(m.groupValues[1])})" }
            .replace("π", "pi")
            .replace(REGEX_PREP_SQRT_PAREN, "sqrt(")
            .replace(REGEX_PREVIEW_SQRT_VAR, "sqrt($1)")
            .replace(REGEX_PREP_CBRT_PAREN, "cbrt(")
            .replace(REGEX_PREVIEW_CBRT_VAR, "cbrt($1)")
            .replace(REGEX_PREP_ABS, "abs($1)")

        // Normalize Spanish natural phrasing for offline scientific & power operations
        val beforePhrase = text
        text = normalizeSpanishMathPhrasing(text)
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_FACT_DE, "!", asSuffix = true)
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_RAIZ_CUAD_DE, "sqrt")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_RAIZ_CUB_DE, "cbrt")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_RAIZ_DE, "sqrt")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_ARCSEN_DE, "asin")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_ARCCOS_DE, "acos")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_ARCTAN_DE, "atan")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_SEN_DE, "sin")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_COS_DE, "cos")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_TAN_DE, "tan")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_LN_DE, "ln")
        text = replaceSpanishFunctionPrefix(text, REGEX_PREP_LOG_DE, "log")
        text = text.replace(REGEX_PREP_INV_DE, "($1)^(-1)")
        if (text != beforePhrase) {
            corrections.add("Expresión verbal convertida a notación matemática")
        }

        // Convert spaced multiplication like "5 x 4" (only when no '=' is present and flanked by numbers)
        if (!text.contains("=")) {
            if (REGEX_SPACED_MULT_X.containsMatchIn(text)) {
                text = REGEX_SPACED_MULT_X.replace(text, "$1 * $2")
                corrections.add("Operador 'x' interpretado como multiplicación")
            }
        }

        if (text.contains("==")) {
            text = text.replace("==", "=")
            corrections.add("Se normalizó '==' a '='")
        }

        // Convert Spanish decimal commas (e.g. 0,5 or 2,5x) into dots
        if (REGEX_DECIMAL_COMMA.containsMatchIn(text)) {
            text = REGEX_DECIMAL_COMMA.replace(text, "$1.$2")
            corrections.add("Coma decimal convertida a punto")
        }

        // Strip dangling trailing '=' (e.g., "2x + 5 =" or "3 + 4 =")
        if (text.endsWith("=") && text.count { it == '=' } == 1) {
            text = text.dropLast(1).trim()
            corrections.add("Se eliminó un signo '=' incompleto al final")
        }

        // Collapse accidental double operators (e.g., "+-", "--", "++") without touching <=, >=, !=
        val collapsedOps = text
            .replace(REGEX_OP_PLUS_MINUS, " - ")
            .replace(REGEX_OP_MINUS_PLUS, " - ")
            .replace(REGEX_OP_PLUS_PLUS, " + ")
            .replace(REGEX_OP_MINUS_MINUS, " + ")
            .replace(REGEX_MULTI_SPACES, " ")
            .trim()
        if (collapsedOps != text) {
            text = collapsedOps
            corrections.add("Signos consecutivos simplificados")
        }

        // Auto-balance unmatched parentheses (e.g. "2(x - 3 = 10" or "(3 + 4^2")
        val openCount = text.count { it == '(' }
        val closeCount = text.count { it == ')' }
        if (openCount > closeCount) {
            val missing = openCount - closeCount
            if (text.contains("=") && !text.contains(";")) {
                val eqIdx = text.indexOf('=')
                val lhsPart = text.substring(0, eqIdx).trimEnd()
                val rhsPart = text.substring(eqIdx + 1)
                val lhsDiff = lhsPart.count { it == '(' } - lhsPart.count { it == ')' }
                if (lhsDiff > 0) {
                    val fixedLhs = lhsPart + ")".repeat(lhsDiff)
                    val rhsDiff = rhsPart.count { it == '(' } - rhsPart.count { it == ')' }
                    val fixedRhs = if (rhsDiff > 0) rhsPart + ")".repeat(rhsDiff) else rhsPart
                    text = "$fixedLhs = $fixedRhs"
                } else {
                    text += ")".repeat(missing)
                }
            } else {
                text += ")".repeat(missing)
            }
            corrections.add("Paréntesis faltantes cerrados automáticamente")
        } else if (closeCount > openCount) {
            var extra = closeCount - openCount
            while (extra > 0 && text.endsWith(")")) {
                text = text.dropLast(1).trimEnd()
                extra--
            }
            if (extra != closeCount - openCount) {
                corrections.add("Paréntesis de cierre sobrante eliminado")
            }
        }

        return PreprocessedInput(text.trim(), corrections)
    }

    private fun attachAutoCorrections(sol: MathSolution, corrections: List<String>): MathSolution {
        if (corrections.isEmpty() || sol.steps.isEmpty()) return sol
        val first = sol.steps.first()
        val correctionText = "Corrección automática: ${corrections.joinToString("; ")}."
        val mergedNote = if (first.simplificationNote.isNullOrBlank()) {
            correctionText
        } else {
            "${first.simplificationNote} $correctionText"
        }
        return sol.copy(steps = listOf(first.copy(simplificationNote = mergedNote)) + sol.steps.drop(1))
    }

    fun solveLocalMathProblem(
        rawInput: String,
        preferSymbolicForm: Boolean = true,
        onlyPowers: Boolean = false,
        angleUnit: AngleUnit? = null
    ): MathSolution? {
        val prep = preprocessAndCorrectInput(rawInput)
        val input = prep.normalized
        if (input.isEmpty()) return null

        val solved = solveNormalizedMathProblem(input, preferSymbolicForm, onlyPowers, angleUnit) ?: return null
        return attachAutoCorrections(solved, prep.corrections)
    }

    private fun solveNormalizedMathProblem(
        input: String,
        preferSymbolicForm: Boolean,
        onlyPowers: Boolean,
        angleUnit: AngleUnit?
    ): MathSolution? {
        // 1. Percentage problems (e.g., "25% de 240", "15% of 80")
        solvePercentage(input, onlyPowers)?.let { return it }

        // 2. Polynomial derivatives, integrals, and Ruffini factorization
        solveDerivative(input)?.let { return it }
        CalculusAndPolySolvers.solveIntegral(input)?.let { return it }
        CalculusAndPolySolvers.solvePolynomialFactorization(input)?.let { return it }

        // 3. Function evaluation at a point (e.g., "f(x) = 2x^2 + 1; f(3)" or "evaluar x^2 - 1 en x = 4")
        solveFunctionEvaluationAtPoint(input, onlyPowers, angleUnit)?.let { return it }

        // 4. 2x2 Linear system separated by ; or newline (or comma with 2 equations)
        if (input.contains(";") || input.contains("\n") ||
            (input.count { it == '=' } == 2 && input.contains(","))
        ) {
            val parts = input.split(REGEX_SYS_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size == 2 && parts.all { it.contains("=") }) {
                solveLinearSystem2x2(parts[0], parts[1])?.let { return it }
            }
        }

        // 5. Function definition for analysis & graphing (y = ... or f(x) = ... / g(x) = ... / f(t) = ...)
        if (REGEX_FN_HEADER_CHECK.containsMatchIn(input) &&
            !input.contains(";")
        ) {
            val eqSides = input.split("=")
            val rhsTrim = if (eqSides.size == 2) eqSides[1].trim() else ""
            val isPlainNumber = rhsTrim.matches(REGEX_PLAIN_NUMBER)
            val isConstantExprY = eqSides.size == 2 &&
                eqSides[0].trim().equals("y", ignoreCase = true) &&
                !isPlainNumber &&
                LocalEquationSolver.detectSingleUnknownVariable(rhsTrim) == null
            if (!isConstantExprY) {
                solveFunctionAnalysis(input, angleUnit)?.let { return it }
            }
        }

        // 6. Linear inequalities (<, <=, >, >=, !=)
        solveLinearInequality(input, angleUnit, onlyPowers)?.let { return it }

        // 7. Single equation with '='
        if (input.contains("=") && !input.contains("<") && !input.contains(">") &&
            !input.contains("!=") && !input.contains("≠")
        ) {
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
                    LocalEquationSolver.solveEquationLocal(normLhs, normRhs, input, detectedVar, angleUnit, onlyPowers)?.let { return it }
                } else if (detectedVar.equals("x", ignoreCase = true)) {
                    solveSingleVarQuadraticOrLinear(sides[0], sides[1], input)?.let { return it }
                    solveLinearWithParenthesesOrFractions(sides[0], sides[1], input)?.let { return it }
                    LocalEquationSolver.solveEquationLocal(sides[0], sides[1], input, "x", angleUnit, onlyPowers)?.let { return it }
                } else if (detectedVar == null && !input.contains("y", ignoreCase = true)) {
                    // Constant equality verification and correction (e.g., "3 + 5 = 9" -> "3 + 5 = 8")
                    LocalEquationSolver.verifyOrCorrectNumericEquality(sides[0], sides[1], input, angleUnit, onlyPowers)?.let { return it }
                    solveSingleVarQuadraticOrLinear(sides[0], sides[1], input)?.let { return it }
                    solveLinearWithParenthesesOrFractions(sides[0], sides[1], input)?.let { return it }
                    LocalEquationSolver.solveEquationLocal(sides[0], sides[1], input, "x", angleUnit, onlyPowers)?.let { return it }
                }
            }
        }

        // 8. Symbolic expressions: powers, roots/radicals, pi/e constants, logs, notable trig, factorials, scientific AST
        if (!input.contains("=")) {
            SymbolicMathSolvers.solve(input, preferSymbolicForm, onlyPowers, angleUnit)?.let { return it }
            solveFractionArithmetic(input, onlyPowers)?.let { return it }
            solveGeneralArithmetic(input, preferSymbolicForm, onlyPowers)?.let { return it }
            LocalEquationSolver.solveScientificExpression(input, onlyPowers, angleUnit)?.let { return it }

            // 9. Standalone algebraic/transcendental function expression in a single variable (e.g., "sin(x)", "x^2 - 4", "10^x")
            val singleVar = LocalEquationSolver.detectSingleUnknownVariable(input)
            if (singleVar != null) {
                solveFunctionAnalysis("f($singleVar) = $input", angleUnit)?.let { return it }
            }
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
        val m = REGEX_PERCENT_OF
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
            .replace(REGEX_DERIV_PREFIX, "")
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

    internal fun parsePolynomialTerms(expr: String): List<Pair<Double, Int>>? {
        val clean = expr.replace(REGEX_WS, "")
        if (clean.isEmpty() || !REGEX_POLY_ALLOWED.matches(clean)) return null
        val norm = if (clean.startsWith("+") || clean.startsWith("-")) clean else "+$clean"
        val grouped = linkedMapOf<Int, Double>()
        var len = 0
        for (m in REGEX_POLY_TERM.findAll(norm)) {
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

    internal fun formatPolynomialTermStandalone(coef: Double, exp: Int): String {
        val absC = abs(coef)
        val sign = if (coef < 0) "-" else ""
        val cStr = if (exp > 0 && abs(absC - 1.0) < 1e-9) "" else formatDecimal(absC)
        return when (exp) {
            0 -> "$sign${formatDecimal(absC)}"
            1 -> "$sign${cStr}x"
            else -> "$sign${cStr}x^{$exp}"
        }
    }

    internal fun formatPolynomialLatex(terms: List<Pair<Double, Int>>): String {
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

    internal fun formatPolynomialEvalExpr(terms: List<Pair<Double, Int>>): String {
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

    private fun solveFunctionEvaluationAtPoint(
        input: String,
        onlyPowers: Boolean,
        angleUnit: AngleUnit?
    ): MathSolution? {
        val useDegrees = angleUnit == AngleUnit.DEG
        var fnName = "f"
        var varName = "x"
        var rawExpr: String? = null
        var rawPoint: String? = null

        // Pattern 1: "f(x) = 2x^2 + 1; f(3)"
        val callMatch = REGEX_FN_CALL_EVAL.matchEntire(input.trim())
        if (callMatch != null) {
            fnName = callMatch.groupValues[1]
            varName = callMatch.groupValues[2]
            rawExpr = callMatch.groupValues[3].trim()
            rawPoint = callMatch.groupValues[4].trim()
        } else {
            // Pattern 2: "evaluar 2x^2 + 1 en x = 3" or "2x^2 + 1 para x = 3"
            val evalMatch = REGEX_FN_EVAL_WORD.matchEntire(input.trim())
            if (evalMatch != null) {
                rawExpr = evalMatch.groupValues[1].trim()
                varName = evalMatch.groupValues[2]
                rawPoint = evalMatch.groupValues[3].trim()
            }
        }

        if (rawExpr == null || rawPoint == null) return null

        val pointVal = MathEval.compileMathExpression(
            LocalEquationSolver.normalizePercentOperators(rawPoint),
            useDegrees = useDegrees
        )?.invoke(0.0) ?: return null
        if (!pointVal.isFinite()) return null

        val exprForEval = if (!varName.equals("x", ignoreCase = true)) {
            LocalEquationSolver.replaceVariableName(rawExpr, varName, "x")
        } else {
            rawExpr
        }
        val compiled = MathEval.compileMathExpression(
            LocalEquationSolver.normalizePercentOperators(exprForEval),
            useDegrees = useDegrees
        ) ?: return null
        val yVal = compiled(pointVal)
        if (!yVal.isFinite()) return null

        val xStr = formatDecimal(pointVal)
        val yStr = formatDecimal(yVal)
        val substitutedExpr = LocalEquationSolver.replaceVariableName(rawExpr, varName, "($xStr)")
        val exprLatex = formatRawPreviewLatex(rawExpr)
        val subLatex = formatRawPreviewLatex(substitutedExpr)
        val powForm = toExactFractionOrDecimal(yVal)?.let {
            SymbolicMathSolvers.toPowerFormLatex(it, forceSinglePrimeExp = onlyPowers)
        }
        val finalLatex = if (onlyPowers && powForm != null) powForm else yStr

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la función y el valor a evaluar",
                ruleApplied = "Sustitución funcional $fnName($varName)",
                explanation = "Evaluamos la expresión $fnName($varName) sustituyendo $varName = $xStr.",
                mathLatex = "$fnName($varName) = $exprLatex,\\quad $varName = $xStr"
            ),
            MathStep(
                stepNumber = 2,
                title = "Reemplazar la variable por $xStr",
                ruleApplied = "Sustitución directa",
                explanation = "Cambiamos cada aparición de $varName por el valor numérico ($xStr).",
                mathLatex = "$fnName($xStr) = $subLatex"
            ),
            MathStep(
                stepNumber = 3,
                title = "Operar y obtener el valor final",
                ruleApplied = "Evaluación aritmética/científica local",
                explanation = "Resolvemos todas las operaciones respetando la prioridad de paréntesis, potencias y funciones.",
                mathLatex = "$fnName($xStr) = $finalLatex"
            )
        )

        return MathSolution(
            id = "fneval-${System.currentTimeMillis()}",
            title = "Evaluación exacta de función",
            topic = "Funciones y Gráficas",
            problemLatex = "$fnName($varName) = $exprLatex,\\; $fnName($xStr)",
            steps = steps,
            exactResultLatex = "$fnName($xStr) = $finalLatex",
            decimalApproximation = if (onlyPowers) null else yStr,
            fullNumberLatex = if (onlyPowers) null else yStr,
            powerFormLatex = powForm,
            isOnlyPowersResult = onlyPowers,
            graphSpec = GraphSpec(
                xRange = min(-4.0, pointVal - 3.0) to max(4.0, pointVal + 3.0),
                yRange = min(-4.0, yVal - 3.0) to max(4.0, yVal + 3.0),
                functions = listOf(
                    GraphFunction(
                        expr = exprForEval,
                        latex = "y = $exprLatex",
                        label = "$fnName($varName)",
                        colorHex = "#0284C7"
                    )
                ),
                points = listOf(
                    GraphPoint(pointVal, yVal, "$fnName($xStr) = $yStr", PointKind.INTERSECTION)
                )
            )
        )
    }

    private fun solveFunctionAnalysis(input: String, angleUnit: AngleUnit? = null): MathSolution? {
        val useDegrees = angleUnit == AngleUnit.DEG
        val headerMatch = REGEX_FN_ANALYSIS_HEADER
            .matchEntire(input.trim())
        val rawVar = headerMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() } ?: "x"
        val rawRhs = headerMatch?.groupValues?.get(3)?.trim()
            ?: input.replace(REGEX_FN_ANALYSIS_STRIP, "").trim()
        val rhsForEval = if (!rawVar.equals("x", ignoreCase = true)) {
            LocalEquationSolver.replaceVariableName(rawRhs, rawVar, "x")
        } else {
            rawRhs
        }

        val compiled = MathEval.compileMathExpression(
            LocalEquationSolver.normalizePercentOperators(rhsForEval),
            useDegrees = useDegrees
        ) ?: return null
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

        val rhsLatex = formatRawPreviewLatex(rawRhs)
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la regla de correspondencia",
                ruleApplied = "Evaluación de función real f($rawVar)",
                explanation = "Analizamos la expresión f($rawVar) = $rawRhs para obtener su corte con el eje Y, sus valores en puntos clave y su gráfica.",
                mathLatex = "f($rawVar) = $rhsLatex"
            ),
            MathStep(
                stepNumber = 2,
                title = "Calcular la intersección con el eje Y ($rawVar = 0)",
                ruleApplied = "Evaluación en $rawVar = 0",
                explanation = if (y0.isFinite()) {
                    "Al sustituir $rawVar = 0 obtenemos el punto de corte vertical (0, ${formatDecimal(y0)})."
                } else {
                    "La función presenta una restricción de dominio en $rawVar = 0."
                },
                mathLatex = if (y0.isFinite()) "f(0) = ${formatDecimal(y0)}" else "f(0) \\text{ indefinido}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Tabla de valores y raíces aproximadas",
                ruleApplied = "Tabulación en el plano cartesiano",
                explanation = "Evaluamos puntos representativos para trazar la curva en la pestaña Gráfica.",
                mathLatex = tableLatex.ifEmpty { "f($rawVar) = $rhsLatex" }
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
            exactResultLatex = "f($rawVar) = $rhsLatex",
            decimalApproximation = if (y0.isFinite()) "Corte Y: (0, ${formatDecimal(y0)})" else null,
            graphSpec = GraphSpec(
                xRange = -6.0 to 6.0,
                yRange = yMin to yMax,
                functions = listOf(
                    GraphFunction(
                        expr = rhsForEval,
                        latex = "y = $rhsLatex",
                        label = "y = $rawRhs",
                        colorHex = "#0284C7"
                    )
                ),
                points = points.take(6)
            )
        )
    }

    private fun solveLinearInequality(
        input: String,
        angleUnit: AngleUnit? = null,
        onlyPowers: Boolean = false
    ): MathSolution? {
        val op = when {
            input.contains("!=") -> "!="
            input.contains("<=") -> "<="
            input.contains(">=") -> ">="
            input.contains("<") -> "<"
            input.contains(">") -> ">"
            else -> return null
        }
        val detectedVar = LocalEquationSolver.detectSingleUnknownVariable(input)
        val normalizedInput = if (detectedVar != null && !detectedVar.equals("x", ignoreCase = true)) {
            LocalEquationSolver.replaceVariableName(input, detectedVar, "x")
        } else {
            input
        }
        val parts = normalizedInput.split(op)
        if (parts.size != 2) return null

        val lhs = try {
            parseLinearExpr(parts[0])
        } catch (_: ArithmeticException) {
            null
        }
        val rhs = try {
            parseLinearExpr(parts[1])
        } catch (_: ArithmeticException) {
            null
        }
        if (lhs == null || rhs == null) {
            if (detectedVar == null && !input.contains("y", ignoreCase = true)) {
                val origParts = input.split(op)
                if (origParts.size == 2) {
                    return LocalEquationSolver.verifyConstantInequality(
                        origParts[0],
                        origParts[1],
                        op,
                        input,
                        angleUnit
                    )
                }
            }
            if (op == "!=" && detectedVar != null) {
                val eqInput = "${parts[0]} = ${parts[1]}"
                val solvedEq = solveSingleVarQuadraticOrLinear(parts[0], parts[1], eqInput)
                    ?: LocalEquationSolver.solveEquationLocal(parts[0], parts[1], eqInput, "x", angleUnit, onlyPowers)
                if (solvedEq != null) {
                    val neqSol = when {
                        solvedEq.exactResultLatex.contains("Identidad", ignoreCase = true) -> solvedEq.copy(
                            title = "Desigualdad (≠) sin solución",
                            topic = "Álgebra y Desigualdades",
                            problemLatex = formatRawPreviewLatex(input),
                            exactResultLatex = "\\text{Sin solución real}",
                            decimalApproximation = "Contradicción (identidad bajo ≠)"
                        )
                        solvedEq.exactResultLatex.contains("Sin solución", ignoreCase = true) -> solvedEq.copy(
                            title = "Desigualdad (≠) siempre verdadera",
                            topic = "Álgebra y Desigualdades",
                            problemLatex = formatRawPreviewLatex(input),
                            exactResultLatex = "\\forall x \\in \\mathbb{R}",
                            decimalApproximation = "Válida para todo x ∈ ℝ"
                        )
                        else -> solvedEq.copy(
                            title = "Resolución de desigualdad (≠)",
                            topic = "Álgebra y Desigualdades",
                            problemLatex = formatRawPreviewLatex(input),
                            exactResultLatex = solvedEq.exactResultLatex.replace(" = ", " \\neq "),
                            decimalApproximation = solvedEq.decimalApproximation?.replace(" = ", " ≠ ")?.replace("≈", "≠")
                        )
                    }
                    return if (!detectedVar.equals("x", ignoreCase = true)) {
                        restoreVariableInSolution(neqSol, originalInput = input, varName = detectedVar)
                    } else {
                        neqSol
                    }
                }
            }
            return null
        }

        val (a, b) = try {
            (lhs.xCoef - rhs.xCoef) to (rhs.constTerm - lhs.constTerm)
        } catch (_: ArithmeticException) {
            return null
        }
        if (a.num == 0L) {
            val lCross = java.math.BigInteger.valueOf(lhs.constTerm.num).multiply(java.math.BigInteger.valueOf(rhs.constTerm.den))
            val rCross = java.math.BigInteger.valueOf(rhs.constTerm.num).multiply(java.math.BigInteger.valueOf(lhs.constTerm.den))
            val cmp = lCross.compareTo(rCross)
            val isTrue = when (op) {
                "!=" -> cmp != 0
                "<" -> cmp < 0
                "<=" -> cmp <= 0
                ">" -> cmp > 0
                ">=" -> cmp >= 0
                else -> false
            }
            val lhsLatex = lhs.constTerm.toLatex()
            val rhsLatex = rhs.constTerm.toLatex()
            val opLatex = when (op) {
                "!=" -> "\\neq"
                "<=" -> "\\le"
                ">=" -> "\\ge"
                else -> op
            }
            if (detectedVar != null) {
                val baseSol = MathSolution(
                    id = "ineqconstvar-${System.currentTimeMillis()}",
                    title = if (isTrue) "Desigualdad siempre verdadera" else "Desigualdad sin solución",
                    topic = "Álgebra y Desigualdades",
                    problemLatex = formatRawPreviewLatex(input),
                    steps = listOf(
                        MathStep(
                            stepNumber = 1,
                            title = "Reducir ambos miembros de la desigualdad",
                            ruleApplied = "Eliminación de incógnitas semejantes",
                            explanation = "Al simplificar los términos con x, la variable se cancela en ambos lados.",
                            mathLatex = "${formatLinearSideLatex(lhs)} $opLatex ${formatLinearSideLatex(rhs)} \\implies $lhsLatex $opLatex $rhsLatex"
                        ),
                        MathStep(
                            stepNumber = 2,
                            title = "Evaluar la proposición resultante",
                            ruleApplied = if (isTrue) "Desigualdad verdadera ∀x ∈ ℝ" else "Desigualdad falsa (conjunto vacío)",
                            explanation = if (isTrue) {
                                "La relación $lhsLatex $op $rhsLatex es siempre cierta independientemente del valor de x."
                            } else {
                                "La relación $lhsLatex $op $rhsLatex es falsa para cualquier número real x."
                            },
                            mathLatex = if (isTrue) "\\forall x \\in \\mathbb{R}" else "\\text{Sin solución real}"
                        )
                    ),
                    exactResultLatex = if (isTrue) "\\forall x \\in \\mathbb{R}" else "\\text{Sin solución real}",
                    decimalApproximation = if (isTrue) "Válida para todo x ∈ ℝ" else "Sin solución (contradicción)"
                )
                return if (!detectedVar.equals("x", ignoreCase = true)) {
                    restoreVariableInSolution(baseSol, originalInput = input, varName = detectedVar)
                } else {
                    baseSol
                }
            }
            val verdict = if (isTrue) "Verdadera" else "Falsa"
            val displayRel = if (op == "!=") {
                if (isTrue) "\\neq" else "="
            } else {
                opLatex
            }
            return MathSolution(
                id = "ineq-const-${System.currentTimeMillis()}",
                title = if (op == "!=") "Verificación de desigualdad (≠)" else "Verificación de desigualdad numérica",
                topic = "Desigualdades",
                problemLatex = formatRawPreviewLatex(input),
                steps = listOf(
                    MathStep(
                        stepNumber = 1,
                        title = "Evaluar ambos lados",
                        ruleApplied = "Comparación directa de valores",
                        explanation = "Calculamos cada lado de la relación para comprobar su validez.",
                        mathLatex = "$lhsLatex $displayRel $rhsLatex"
                    )
                ),
                exactResultLatex = "\\text{$verdict: } $lhsLatex $displayRel $rhsLatex",
                decimalApproximation = verdict
            )
        }

        val flipped = op != "!=" && a.num < 0L
        val finalOp = if (!flipped) op else when (op) {
            "<" -> ">"
            "<=" -> ">="
            ">" -> "<"
            ">=" -> "<="
            else -> op
        }
        val solFrac = try {
            b / a
        } catch (_: ArithmeticException) {
            return null
        }

        val opLatex = when (op) {
            "!=" -> "\\neq"
            "<=" -> "\\le"
            ">=" -> "\\ge"
            else -> op
        }
        val finalOpLatex = when (finalOp) {
            "!=" -> "\\neq"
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
            "!=" -> "x \\in \\mathbb{R} \\setminus \\{${solFrac.toLatex()}\\}"
            "<" -> "x \\in \\left(-\\infty, ${solFrac.toLatex()}\\right)"
            "<=" -> "x \\in \\left(-\\infty, ${solFrac.toLatex()}\\right]"
            ">" -> "x \\in \\left(${solFrac.toLatex()}, +\\infty\\right)"
            else -> "x \\in \\left[${solFrac.toLatex()}, +\\infty\\right)"
        }

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar ambos miembros de la desigualdad",
                ruleApplied = if (op == "!=") "Análisis inicial de relación ≠" else "Análisis inicial de inecuación lineal",
                explanation = "Observamos los términos con x y las constantes en cada miembro de la expresión.",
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

        val baseSolution = MathSolution(
            id = "ineq-${System.currentTimeMillis()}",
            title = "Resolución de desigualdad lineal",
            topic = "Álgebra y Desigualdades",
            problemLatex = formatRawPreviewLatex(input),
            steps = steps,
            exactResultLatex = "x $finalOpLatex ${solFrac.toLatex()}",
            decimalApproximation = "x ${finalOp.replace("<=", "≤").replace(">=", "≥")} ${formatDecimal(solFrac.toDouble())}"
        )
        return if (detectedVar != null && !detectedVar.equals("x", ignoreCase = true)) {
            restoreVariableInSolution(baseSolution, originalInput = input, varName = detectedVar)
        } else {
            baseSolution
        }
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
                    val f = parseLiteralToFraction(t) ?: return null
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
                c == '+' || c == '-' || c == '*' || c == '/' || c == '(' || c == ')' -> {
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
    ): MathSolution? = try {
        val lhs = parseLinearExpr(lhsRaw) ?: return null
        val rhs = parseLinearExpr(rhsRaw) ?: return null

        val a = lhs.xCoef - rhs.xCoef
        val b = rhs.constTerm - lhs.constTerm
        if (a.num == 0L) {
            val isIdentity = b.num == 0L
            val expandedLhs = formatLinearSideLatex(lhs)
            val expandedRhs = formatLinearSideLatex(rhs)
            val probLatex = formatRawPreviewLatex(originalInput)
            val diagSteps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Identificar la ecuación original",
                    ruleApplied = "Análisis de igualdad lineal",
                    explanation = "Analizamos ambos miembros de la ecuación antes de agrupar la incógnita.",
                    mathLatex = probLatex
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Desarrollar paréntesis y reducir cada lado",
                    ruleApplied = "Propiedad distributiva a(b + c) = ab + ac",
                    explanation = "Expandimos los términos en cada miembro de la igualdad.",
                    mathLatex = "$expandedLhs = $expandedRhs"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Agrupar los términos con x",
                    ruleApplied = "Transposición de variables",
                    explanation = "Al pasar los términos con x al primer miembro, los coeficientes se cancelan entre sí.",
                    mathLatex = "0x = ${b.toLatex()}"
                ),
                MathStep(
                    stepNumber = 4,
                    title = if (isIdentity) "Detectar identidad algebraica" else "Detectar inconsistencia o error algebraico",
                    ruleApplied = if (isIdentity) "0 = 0 (identidad verdadera)" else "0 = ${b.toPlain()} (contradicción)",
                    explanation = if (isIdentity) {
                        "Ambos miembros son algebraicamente equivalentes: la igualdad se cumple siempre."
                    } else {
                        "El término izquierdo ($expandedLhs) difiere del derecho ($expandedRhs) en ${(-b).toPlain()}, lo cual es imposible."
                    },
                    mathLatex = "0 = ${b.toLatex()}"
                ),
                MathStep(
                    stepNumber = 5,
                    title = if (isIdentity) "Verificar con un ejemplo numérico" else "Mostrar la forma corregida del miembro derecho",
                    ruleApplied = if (isIdentity) "Sustitución de prueba" else "Corrección de igualdad",
                    explanation = if (isIdentity) {
                        "Para cualquier número real x elegido, ambos miembros dan exactamente el mismo valor."
                    } else {
                        "Para que la igualdad fuera válida, el segundo miembro debería coincidir con $expandedLhs."
                    },
                    mathLatex = if (isIdentity) "$expandedLhs \\equiv $expandedRhs" else "$expandedLhs = $expandedLhs"
                ),
                MathStep(
                    stepNumber = 6,
                    title = "Conclusión definitiva",
                    ruleApplied = if (isIdentity) "Infinitas soluciones reales" else "Conjunto solución vacío",
                    explanation = if (isIdentity) {
                        "La ecuación es una identidad válida para todo x ∈ ℝ."
                    } else {
                        "La ecuación original no tiene solución real porque es inconsistente."
                    },
                    mathLatex = if (isIdentity) "\\forall x \\in \\mathbb{R}" else "\\text{Sin solución real}"
                )
            )
            return MathSolution(
                id = "lindiag-${System.currentTimeMillis()}",
                title = if (isIdentity) "Identidad algebraica verificada" else "Ecuación incompatible / error detectado",
                topic = "Álgebra y Verificación",
                problemLatex = probLatex,
                steps = diagSteps,
                exactResultLatex = if (isIdentity) {
                    "\\text{Identidad: } \\forall x \\in \\mathbb{R}"
                } else {
                    "\\text{Sin solución (contradicción)}"
                },
                decimalApproximation = if (isIdentity) {
                    "Válida para todo x ∈ ℝ"
                } else {
                    "Incorrecta: $expandedLhs ≠ $expandedRhs"
                }
            )
        }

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
            fullNumberLatex = solFrac.toLatex(),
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
    } catch (_: ArithmeticException) {
        null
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
        val normalized = convertLatexFractionsToInline(expr)
        if (!REGEX_FRAC_ARITH_WHOLE.matches(normalized)) return null

        val termMatches = REGEX_FRAC_ARITH_TERM.findAll(normalized).toList()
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

        val commonDen: Long
        val scaledNums: List<Long>
        val sumNum: Long
        val finalFrac: Fraction
        try {
            var cd = 1L
            for (t in terms) {
                cd = lcm(cd, t.den)
            }
            commonDen = cd
            scaledNums = terms.map { t ->
                Math.multiplyExact(t.sign.toLong(), Math.multiplyExact(t.num, commonDen / t.den))
            }
            var acc = 0L
            for (v in scaledNums) {
                acc = Math.addExact(acc, v)
            }
            sumNum = acc
            finalFrac = Fraction(sumNum, commonDen)
        } catch (_: ArithmeticException) {
            return null
        }

        val rawGcd = if (sumNum == 0L) commonDen else gcd(abs(sumNum), commonDen)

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
        val clean = side.replace(REGEX_WS, "")
        if (clean.isEmpty()) return null
        if (!REGEX_POLY_ALLOWED.matches(clean)) return null

        val norm = if (clean.startsWith("+") || clean.startsWith("-")) clean else "+$clean"
        var a = 0.0
        var b = 0.0
        var c = 0.0
        var matchedLength = 0

        for (m in REGEX_POLY_TERM.findAll(norm)) {
            matchedLength += m.value.length
            val sign = if (m.groupValues[1] == "-") -1.0 else 1.0
            val rawBody = m.groupValues[2].lowercase()
            if (rawBody.contains("*") && !REGEX_POLY_QUAD_TERM.matches(rawBody)) {
                return null
            }
            val body = rawBody.replace("*", "")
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

    private fun parseLiteralToFraction(token: String): Fraction? {
        val decMatch = REGEX_LITERAL_DEC.matchEntire(token.trim())
        if (decMatch != null) {
            val intPart = decMatch.groupValues[1]
            val fracPart = decMatch.groupValues[2]
            val sign = if (intPart.startsWith("-")) -1L else 1L
            val numStr = intPart.removePrefix("-").removePrefix("+") + fracPart
            val rawNum = numStr.toLongOrNull()
            if (rawNum != null) {
                var den = 1L
                repeat(fracPart.length) { den *= 10L }
                return try {
                    Fraction(sign * rawNum, den)
                } catch (_: ArithmeticException) {
                    null
                }
            }
        }
        val d = token.toDoubleOrNull() ?: return null
        return toExactFractionOrDecimal(d)
    }

    internal fun toExactFractionOrDecimal(value: Double): Fraction? {
        if (!value.isFinite() || abs(value) > 1e9) return null
        for (den in 1L..1000L) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den.toDouble()) < 1e-9) {
                return try {
                    Fraction(num, den)
                } catch (_: ArithmeticException) {
                    null
                }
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
                fullNumberLatex = solFrac?.toLatex() ?: formatDecimal(solVal),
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
            val imagPart = abs(sqrt(-disc) / (2.0 * a))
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
            val isRationalSqrt = !isPerfectSquare &&
                toExactFractionOrDecimal(sqrtDisc) != null &&
                f1 != null && f2 != null &&
                abs(a * f1.toDouble() * f1.toDouble() + b * f1.toDouble() + c) < 1e-8 &&
                abs(a * f2.toDouble() * f2.toDouble() + b * f2.toDouble() + c) < 1e-8

            if ((isPerfectSquare || isRationalSqrt) && f1 != null && f2 != null) {
                val rawNum1 = negB + sqrtDisc
                val rawNum2 = negB - sqrtDisc
                val allInts = abs(rawNum1 - rawNum1.roundToLong()) < 1e-9 &&
                    abs(rawNum2 - rawNum2.roundToLong()) < 1e-9 &&
                    abs(twoA - twoA.roundToLong()) < 1e-9

                if (allInts) {
                    val num1 = rawNum1.roundToLong()
                    val num2 = rawNum2.roundToLong()
                    val denLong = twoA.roundToLong()
                    val g1 = if (num1 == 0L) abs(denLong) else gcd(abs(num1), abs(denLong))
                    val g2 = if (num2 == 0L) abs(denLong) else gcd(abs(num2), abs(denLong))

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
                } else {
                    val n1Str = formatDecimal(rawNum1)
                    val n2Str = formatDecimal(rawNum2)
                    val dStr = formatDecimal(twoA)
                    steps.add(
                        MathStep(
                            stepNumber = 4,
                            title = "Calcular las dos raíces exactas",
                            ruleApplied = "Separación de signos y reducción racional",
                            explanation = "Calculamos x₁ sumando y x₂ restando, reduciendo cada cociente a su forma exacta.",
                            mathLatex = "x_1 = \\frac{$n1Str}{$dStr} = ${f1.toLatex()},\\qquad x_2 = \\frac{$n2Str}{$dStr} = ${f2.toLatex()}"
                        )
                    )
                }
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
                    val signFlip = if (denInt < 0L) -1L else 1L
                    val bSim = (bInt / g) * signFlip
                    val outSim = outR / g
                    val denSim = abs(denInt / g)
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

    private data class Linear2VarExpr(val cx: Fraction, val cy: Fraction, val constTerm: Fraction) {
        operator fun plus(other: Linear2VarExpr) =
            Linear2VarExpr(cx + other.cx, cy + other.cy, constTerm + other.constTerm)
        operator fun minus(other: Linear2VarExpr) =
            Linear2VarExpr(cx - other.cx, cy - other.cy, constTerm - other.constTerm)
        operator fun unaryMinus() = Linear2VarExpr(-cx, -cy, -constTerm)
        fun scale(f: Fraction) = Linear2VarExpr(cx * f, cy * f, constTerm * f)
    }

    private class Linear2VarParser(private val tokens: List<String>) {
        var pos = 0

        fun peek() = tokens.getOrNull(pos)

        fun parseExpr(): Linear2VarExpr? {
            var left = parseTerm() ?: return null
            while (peek() == "+" || peek() == "-") {
                val op = tokens[pos++]
                val right = parseTerm() ?: return null
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun parseTerm(): Linear2VarExpr? {
            var left = parseFactor() ?: return null
            while (peek() == "*" || peek() == "/") {
                val op = tokens[pos++]
                val right = parseFactor() ?: return null
                if (op == "*") {
                    left = when {
                        left.cx.num == 0L && left.cy.num == 0L -> right.scale(left.constTerm)
                        right.cx.num == 0L && right.cy.num == 0L -> left.scale(right.constTerm)
                        else -> return null
                    }
                } else {
                    if (right.cx.num != 0L || right.cy.num != 0L || right.constTerm.num == 0L) return null
                    left = Linear2VarExpr(
                        left.cx / right.constTerm,
                        left.cy / right.constTerm,
                        left.constTerm / right.constTerm
                    )
                }
            }
            return left
        }

        private fun parseFactor(): Linear2VarExpr? {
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
                    Linear2VarExpr(Fraction(1, 1), Fraction(0, 1), Fraction(0, 1))
                }
                t.equals("y", ignoreCase = true) -> {
                    pos++
                    Linear2VarExpr(Fraction(0, 1), Fraction(1, 1), Fraction(0, 1))
                }
                else -> {
                    val f = parseLiteralToFraction(t) ?: return null
                    pos++
                    Linear2VarExpr(Fraction(0, 1), Fraction(0, 1), f)
                }
            }
        }
    }

    private fun tokenize2VarAlgebra(raw: String): List<String>? {
        val s = convertLatexFractionsToInline(raw.trim())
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
                c == 'y' || c == 'Y' -> {
                    rawTokens.add("y")
                    i++
                }
                c == '+' || c == '-' || c == '*' || c == '/' || c == '(' || c == ')' -> {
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
                val prevVal = prev == ")" || prev == "x" || prev == "y" || prev.toDoubleOrNull() != null
                val curVal = cur == "(" || cur == "x" || cur == "y" || cur.toDoubleOrNull() != null
                if (prevVal && curVal) out.add("*")
            }
            out.add(cur)
        }
        return out
    }

    private fun parseLinear2VarEquation(eq: String): Triple<Fraction, Fraction, Fraction>? {
        val sides = eq.split("=")
        if (sides.size != 2) return null

        fun parseSide(side: String): Linear2VarExpr? {
            val tokens = tokenize2VarAlgebra(side) ?: return null
            val parser = Linear2VarParser(tokens)
            val res = parser.parseExpr() ?: return null
            return if (parser.pos == tokens.size) res else null
        }

        val l = parseSide(sides[0]) ?: return null
        val r = parseSide(sides[1]) ?: return null
        val a = l.cx - r.cx
        val b = l.cy - r.cy
        val c = r.constTerm - l.constTerm
        return Triple(a, b, c)
    }

    private fun formatStandard2VarLatex(a: Fraction, b: Fraction, c: Fraction): String {
        val parts = mutableListOf<String>()
        if (a.num != 0L) parts.add(formatLinearCoeffLatex(a, "x"))
        if (b.num != 0L) {
            val bTerm = formatLinearCoeffLatex(if (b.num < 0L) -b else b, "y")
            if (parts.isEmpty()) {
                parts.add(if (b.num < 0L) "-$bTerm" else bTerm)
            } else {
                parts.add(if (b.num < 0L) " - $bTerm" else " + $bTerm")
            }
        }
        val lhs = if (parts.isEmpty()) "0" else parts.joinToString("")
        return "$lhs = ${c.toLatex()}"
    }

    private fun solveLinearSystem2x2(eq1: String, eq2: String): MathSolution? = try {
        val (a1F, b1F, c1F) = parseLinear2VarEquation(eq1) ?: return null
        val (a2F, b2F, c2F) = parseLinear2VarEquation(eq2) ?: return null

        val detF = a1F * b2F - a2F * b1F
        val a1 = a1F.toDouble()
        val b1 = b1F.toDouble()
        val c1 = c1F.toDouble()
        val a2 = a2F.toDouble()
        val b2 = b2F.toDouble()
        val c2 = c2F.toDouble()

        val std1Latex = formatStandard2VarLatex(a1F, b1F, c1F)
        val std2Latex = formatStandard2VarLatex(a2F, b2F, c2F)

        val functions = mutableListOf<GraphFunction>()
        if (abs(b1) > 1e-9) {
            functions.add(
                GraphFunction(
                    expr = "(${formatDecimal(c1)} - (${formatDecimal(a1)})*x) / (${formatDecimal(b1)})",
                    latex = std1Latex,
                    label = std1Latex,
                    colorHex = "#0284C7"
                )
            )
        }
        if (abs(b2) > 1e-9) {
            functions.add(
                GraphFunction(
                    expr = "(${formatDecimal(c2)} - (${formatDecimal(a2)})*x) / (${formatDecimal(b2)})",
                    latex = std2Latex,
                    label = std2Latex,
                    colorHex = "#059669"
                )
            )
        }

        // Handle singular / degenerate systems (det == 0): parallel vs coincident lines
        if (detF.num == 0L || abs(detF.toDouble()) < 1e-9) {
            val eq1ZeroBad = a1F.num == 0L && b1F.num == 0L && c1F.num != 0L
            val eq2ZeroBad = a2F.num == 0L && b2F.num == 0L && c2F.num != 0L
            val proportionalConstants = (a1F * c2F == a2F * c1F) && (b1F * c2F == b2F * c1F)
            val isCoincident = !eq1ZeroBad && !eq2ZeroBad && proportionalConstants

            val steps = listOf(
                MathStep(
                    stepNumber = 1,
                    title = "Escribir el sistema en forma estándar ax + by = c",
                    ruleApplied = "Normalización de fracciones y paréntesis",
                    explanation = "Simplificamos paréntesis y fracciones en ambas ecuaciones para comparar sus coeficientes.",
                    mathLatex = "\\text{(1) } $std1Latex \\\\\\ \\text{(2) } $std2Latex"
                ),
                MathStep(
                    stepNumber = 2,
                    title = "Calcular el determinante principal (Δ)",
                    ruleApplied = "Determinante Δ = a₁b₂ − a₂b₁",
                    explanation = "Calculamos el determinante de la matriz de coeficientes para determinar si las rectas se cortan.",
                    mathLatex = "\\Delta = (${a1F.toLatex()})(${b2F.toLatex()}) - (${a2F.toLatex()})(${b1F.toLatex()}) = 0"
                ),
                MathStep(
                    stepNumber = 3,
                    title = "Comprobar la proporcionalidad de los términos independientes",
                    ruleApplied = "Criterio de Rouché-Frobenius (Δ = 0)",
                    explanation = if (isCoincident) {
                        "Todos los coeficientes y las constantes guardan exactamente la misma proporción."
                    } else {
                        "Las pendientes coinciden, pero los términos independientes no guardan la misma proporción."
                    },
                    mathLatex = if (isCoincident) {
                        "a_1 c_2 = a_2 c_1 \\land b_1 c_2 = b_2 c_1"
                    } else {
                        "\\text{Rectas paralelas con distinta ordenada al origen}"
                    }
                ),
                MathStep(
                    stepNumber = 4,
                    title = if (isCoincident) "Identificar rectas coincidentes" else "Identificar rectas paralelas",
                    ruleApplied = if (isCoincident) "Sistema compatible indeterminado" else "Sistema incompatible",
                    explanation = if (isCoincident) {
                        "Ambas ecuaciones representan exactamente la misma recta en el plano cartesiano."
                    } else {
                        "Las dos rectas tienen igual pendiente pero nunca se intersectan en ningún punto."
                    },
                    mathLatex = if (isCoincident) "0 = 0" else "0 = \\text{cte} \\neq 0"
                ),
                MathStep(
                    stepNumber = 5,
                    title = "Interpretar gráficamente en el plano",
                    ruleApplied = if (isCoincident) "Superposición total de rectas" else "Paralelismo sin punto de corte",
                    explanation = if (isCoincident) {
                        "Cada punto sobre la recta satisface simultáneamente las dos ecuaciones."
                    } else {
                        "En la pestaña Gráfica puedes verificar visualmente ambas rectas paralelas."
                    },
                    mathLatex = "\\text{(1) } $std1Latex,\\quad \\text{(2) } $std2Latex"
                ),
                MathStep(
                    stepNumber = 6,
                    title = "Conclusión del conjunto solución",
                    ruleApplied = if (isCoincident) "Infinitas soluciones" else "Conjunto solución vacío (∅)",
                    explanation = if (isCoincident) {
                        "El sistema admite infinitas soluciones paramétricas."
                    } else {
                        "El sistema no tiene solución en ℝ²."
                    },
                    mathLatex = if (isCoincident) {
                        "\\text{Infinitas soluciones (rectas coincidentes)}"
                    } else {
                        "\\text{Sin solución (rectas paralelas)}"
                    }
                )
            )

            return MathSolution(
                id = "sysdeg-${System.currentTimeMillis()}",
                title = if (isCoincident) {
                    "Sistema compatible indeterminado"
                } else {
                    "Sistema incompatible (sin solución)"
                },
                topic = "Álgebra Lineal y Gráficas",
                problemLatex = "${formatRawPreviewLatex(eq1)} \\\\\\ ${formatRawPreviewLatex(eq2)}",
                steps = steps,
                exactResultLatex = if (isCoincident) {
                    "\\text{Infinitas soluciones (rectas coincidentes)}"
                } else {
                    "\\text{Sin solución (rectas paralelas)}"
                },
                decimalApproximation = if (isCoincident) {
                    "Infinitas soluciones (rectas coincidentes)"
                } else {
                    "Sin solución (rectas paralelas)"
                },
                graphSpec = if (functions.isNotEmpty()) {
                    GraphSpec(
                        xRange = -6.0 to 6.0,
                        yRange = -6.0 to 6.0,
                        functions = functions,
                        points = emptyList()
                    )
                } else null
            )
        }

        val xFrac = (c1F * b2F - c2F * b1F) / detF
        val yFrac = (a1F * c2F - a2F * c1F) / detF
        val xVal = xFrac.toDouble()
        val yVal = yFrac.toDouble()

        val steps = mutableListOf<MathStep>()
        steps.add(
            MathStep(
                stepNumber = 1,
                title = "Escribir el sistema en forma estándar",
                ruleApplied = "Sistema lineal 2×2: ax + by = c",
                explanation = "Desarrollamos paréntesis o fracciones y ordenamos x e y en el miembro izquierdo.",
                mathLatex = "\\text{(1) } $std1Latex \\\\\\ \\text{(2) } $std2Latex"
            )
        )

        val mult1 = b2F
        val mult2 = -b1F
        val combinedACoef = a1F * mult1 + a2F * mult2
        val combinedConst = c1F * mult1 + c2F * mult2

        steps.add(
            MathStep(
                stepNumber = 2,
                title = "Eliminar la variable y mediante reducción",
                ruleApplied = "Método de eliminación (suma y resta)",
                explanation = "Multiplicamos la ecuación (1) por ${mult1.toPlain()} y la ecuación (2) por ${mult2.toPlain()} y sumamos término a término para eliminar y.",
                mathLatex = "${formatLinearCoeffLatex(combinedACoef, "x")} = ${combinedConst.toLatex()}"
            )
        )

        val xGcd = xFrac.gcdUsed
        steps.add(
            MathStep(
                stepNumber = 3,
                title = "Despejar x y simplificar la fracción",
                ruleApplied = if (xGcd > 1L) "Simplificación por MCD = $xGcd" else "Despeje exacto",
                explanation = "Dividimos entre ${combinedACoef.toPlain()} para obtener x en forma irreducible.",
                mathLatex = "x = \\frac{${combinedConst.toLatex()}}{${combinedACoef.toLatex()}} = ${xFrac.toLatex()}",
                simplificationNote = if (xGcd > 1L) "Se dividió numerador y denominador entre $xGcd." else null
            )
        )

        val yGcd = yFrac.gcdUsed
        val subEqTitle = if (b1F.num == 0L) {
            "Sustituir x en la segunda ecuación para hallar y"
        } else {
            "Sustituir x en la primera ecuación para hallar y"
        }
        val subEqDesc = if (b1F.num == 0L) {
            "la segunda ecuación ($std2Latex)"
        } else {
            "la primera ecuación ($std1Latex)"
        }
        steps.add(
            MathStep(
                stepNumber = 4,
                title = subEqTitle,
                ruleApplied = "Sustitución regresiva",
                explanation = "Reemplazamos x = ${xFrac.toPlain()} en $subEqDesc para despejar y en su forma exacta irreducible.",
                mathLatex = "y = ${yFrac.toLatex()}",
                simplificationNote = if (yGcd > 1L) "Se dividió numerador y denominador entre $yGcd." else null
            )
        )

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

        val exactResult = "x = ${xFrac.toLatex()},\\quad y = ${yFrac.toLatex()}"
        val decimalApprox = if (xFrac.den != 1L || yFrac.den != 1L) {
            "x ≈ ${formatDecimal(xVal)}, y ≈ ${formatDecimal(yVal)}"
        } else null

        return MathSolution(
            id = "sys-${System.currentTimeMillis()}",
            title = "Sistema de ecuaciones lineales 2×2",
            topic = "Álgebra Lineal y Gráficas",
            problemLatex = "${formatRawPreviewLatex(eq1)} \\\\\\ ${formatRawPreviewLatex(eq2)}",
            steps = steps,
            exactResultLatex = exactResult,
            decimalApproximation = decimalApprox,
            graphSpec = graph
        )
    } catch (_: ArithmeticException) {
        null
    }
}
