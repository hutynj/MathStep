package com.example.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

object MathEval {

    fun formatPlotNumber(n: Double): String {
        if (!n.isFinite()) return ""
        val rounded = (n * 100.0).roundToLong() / 100.0
        if (abs(rounded) < 1e-9) return "0"
        return if (abs(rounded - rounded.roundToLong()) < 1e-9) {
            rounded.roundToLong().toString()
        } else {
            rounded.toString()
        }
    }

    private val REGEX_LEADING_FN = Regex("^(y|[fghp]\\s*\\(\\s*x\\s*\\))\\s*=\\s*", RegexOption.IGNORE_CASE)
    private val REGEX_NEG_SUPERSCRIPT = Regex("""⁻([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
    private val REGEX_POS_SUPERSCRIPT = Regex("""([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
    private val REGEX_ABS_BARS = Regex("""\|([^|]+)\|""")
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

    /**
     * Compiles a real mathematical function of x into a safe evaluator lambda,
     * or returns null if the expression is invalid.
     */
    fun compileMathExpression(rawExpr: String, useDegrees: Boolean = false): ((Double) -> Double)? {
        val withFracs = MathEngine.convertLatexFractionsToInline(rawExpr.trim())
        var cleaned = MathEngine.normalizeSpanishMathPhrasing(withFracs)
        if (cleaned.isEmpty()) return null

        // Strip leading "y =" or "f(x) =" / "g(x) ="
        cleaned = cleaned
            .replace(REGEX_LEADING_FN, "")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("π", "pi")
            .replace(REGEX_NEG_SUPERSCRIPT) { m -> "^(-${superscriptsToAscii(m.groupValues[1])})" }
            .replace(REGEX_POS_SUPERSCRIPT) { m -> "^(${superscriptsToAscii(m.groupValues[1])})" }
            .replace(REGEX_ABS_BARS, "abs($1)")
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
            .trim()

        if (cleaned.isEmpty() || cleaned.contains("=")) return null

        val tokens = tokenize(cleaned) ?: return null
        val parser = ExprParser(tokens, useDegrees)
        val ast = parser.parseExpression() ?: return null
        if (!parser.isAtEnd()) return null

        // Validate by probing a couple of points (still allow vertical asymptotes like 1/x)
        return { x ->
            try {
                ast.eval(x)
            } catch (_: Exception) {
                Double.NaN
            }
        }
    }

    private sealed interface Token {
        data class Number(val value: Double) : Token
        data class Ident(val name: String) : Token
        data class Op(val ch: Char) : Token
    }

    private fun tokenize(input: String): List<Token>? {
        val raw = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var hasDot = c == '.'
                    i++
                    while (i < input.length && (input[i].isDigit() || (input[i] == '.' && !hasDot))) {
                        if (input[i] == '.') hasDot = true
                        i++
                    }
                    // Consume scientific notation exponent (e.g., 1.5e-8, 2E+6) only if followed by digits
                    if (i < input.length && (input[i] == 'e' || input[i] == 'E')) {
                        var expPos = i + 1
                        if (expPos < input.length && (input[expPos] == '+' || input[expPos] == '-')) {
                            expPos++
                        }
                        if (expPos < input.length && input[expPos].isDigit()) {
                            i = expPos
                            while (i < input.length && input[i].isDigit()) i++
                        }
                    }
                    val num = input.substring(start, i).toDoubleOrNull() ?: return null
                    raw.add(Token.Number(num))
                }
                c.isLetter() -> {
                    if (input.startsWith("log2", startIndex = i, ignoreCase = true) &&
                        (i + 4 >= input.length || !input[i + 4].isLetterOrDigit())
                    ) {
                        raw.add(Token.Ident("log2"))
                        i += 4
                    } else {
                        val start = i
                        i++
                        while (i < input.length && input[i].isLetter()) i++
                        val word = input.substring(start, i).lowercase()
                        when (word) {
                            "x", "pi", "e",
                            "sin", "cos", "tan",
                            "asin", "acos", "atan",
                            "sinh", "cosh", "tanh",
                            "sqrt", "cbrt", "abs", "ln", "log", "exp",
                            "floor", "ceil", "round" ->
                                raw.add(Token.Ident(word))
                            else -> return null
                        }
                    }
                }
                c == '+' || c == '-' || c == '*' || c == '/' || c == '^' || c == '(' || c == ')' || c == '!' -> {
                    raw.add(Token.Op(c))
                    i++
                }
                else -> return null
            }
        }

        // Insert implicit multiplication (e.g., 2x -> 2 * x, 2(x+1) -> 2 * (x+1), 5!(2) -> 5! * (2))
        val out = ArrayList<Token>(raw.size + 4)
        for (idx in raw.indices) {
            val cur = raw[idx]
            if (idx > 0) {
                val prev = raw[idx - 1]
                val prevProducesValue = prev is Token.Number ||
                    (prev is Token.Ident && (prev.name == "x" || prev.name == "pi" || prev.name == "e")) ||
                    (prev is Token.Op && (prev.ch == ')' || prev.ch == '!'))
                val curStartsValue = cur is Token.Number ||
                    cur is Token.Ident ||
                    (cur is Token.Op && cur.ch == '(')
                if (prevProducesValue && curStartsValue) {
                    out.add(Token.Op('*'))
                }
            }
            out.add(cur)
        }
        return out
    }

    private sealed interface ExprNode {
        fun eval(x: Double): Double
    }

    private class NumNode(private val value: Double) : ExprNode {
        override fun eval(x: Double): Double = value
    }

    private object VarXNode : ExprNode {
        override fun eval(x: Double): Double = x
    }

    private class UnaryMinusNode(private val inner: ExprNode) : ExprNode {
        override fun eval(x: Double): Double = -inner.eval(x)
    }

    private class BinaryNode(
        private val op: Char,
        private val left: ExprNode,
        private val right: ExprNode
    ) : ExprNode {
        override fun eval(x: Double): Double {
            val l = left.eval(x)
            val r = right.eval(x)
            return when (op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> if (abs(r) < 1e-12) Double.NaN else l / r
                '^' -> l.pow(r)
                else -> Double.NaN
            }
        }
    }

    private class FactorialNode(private val inner: ExprNode) : ExprNode {
        override fun eval(x: Double): Double {
            val v = inner.eval(x)
            if (!v.isFinite() || v < 0.0 || v > 170.0) return Double.NaN
            val n = v.roundToLong()
            if (abs(v - n.toDouble()) > 1e-9) return Double.NaN
            var acc = 1.0
            for (k in 2L..n) {
                acc *= k.toDouble()
            }
            return acc
        }
    }

    private class CallNode(
        private val fn: String,
        private val arg: ExprNode,
        private val useDegrees: Boolean = false
    ) : ExprNode {
        override fun eval(x: Double): Double {
            val v = arg.eval(x)
            val rad = if (useDegrees) v * PI / 180.0 else v
            return when (fn) {
                "sin" -> sin(rad)
                "cos" -> cos(rad)
                "tan" -> {
                    val c = cos(rad)
                    if (!c.isFinite() || abs(c) < 1e-12) Double.NaN else tan(rad)
                }
                "asin" -> if (v < -1.0 || v > 1.0) Double.NaN else if (useDegrees) asin(v) * 180.0 / PI else asin(v)
                "acos" -> if (v < -1.0 || v > 1.0) Double.NaN else if (useDegrees) acos(v) * 180.0 / PI else acos(v)
                "atan" -> if (useDegrees) atan(v) * 180.0 / PI else atan(v)
                "sinh" -> sinh(v)
                "cosh" -> cosh(v)
                "tanh" -> tanh(v)
                "sqrt" -> if (v < 0) Double.NaN else sqrt(v)
                "cbrt" -> kotlin.math.cbrt(v)
                "abs" -> abs(v)
                "ln" -> if (v <= 0) Double.NaN else ln(v)
                "log" -> if (v <= 0) Double.NaN else log10(v)
                "log2" -> if (v <= 0) Double.NaN else ln(v) / ln(2.0)
                "exp" -> exp(v)
                "floor" -> floor(v)
                "ceil" -> ceil(v)
                "round" -> round(v)
                else -> Double.NaN
            }
        }
    }

    private class ExprParser(
        private val tokens: List<Token>,
        private val useDegrees: Boolean = false
    ) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= tokens.size

        private fun peek(): Token? = tokens.getOrNull(pos)

        private fun matchOp(ch: Char): Boolean {
            val t = peek()
            if (t is Token.Op && t.ch == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): ExprNode? = parseAddSub()

        private fun parseAddSub(): ExprNode? {
            var node = parseMulDiv() ?: return null
            while (true) {
                val op = when {
                    matchOp('+') -> '+'
                    matchOp('-') -> '-'
                    else -> break
                }
                val right = parseMulDiv() ?: return null
                node = BinaryNode(op, node, right)
            }
            return node
        }

        private fun parseMulDiv(): ExprNode? {
            var node = parseUnary() ?: return null
            while (true) {
                val op = when {
                    matchOp('*') -> '*'
                    matchOp('/') -> '/'
                    else -> break
                }
                val right = parseUnary() ?: return null
                node = BinaryNode(op, node, right)
            }
            return node
        }

        private fun parseUnary(): ExprNode? {
            if (matchOp('-')) {
                val inner = parseUnary() ?: return null
                return UnaryMinusNode(inner)
            }
            if (matchOp('+')) {
                return parseUnary()
            }
            return parsePower()
        }

        private fun parsePower(): ExprNode? {
            val base = parsePostfix() ?: return null
            if (matchOp('^')) {
                val exp = parseUnary() ?: return null
                return BinaryNode('^', base, exp)
            }
            return base
        }

        private fun parsePostfix(): ExprNode? {
            var node = parsePrimary() ?: return null
            while (matchOp('!')) {
                node = FactorialNode(node)
            }
            return node
        }

        private fun parsePrimary(): ExprNode? {
            val t = peek() ?: return null
            return when (t) {
                is Token.Number -> {
                    pos++
                    NumNode(t.value)
                }
                is Token.Ident -> {
                    pos++
                    when (t.name) {
                        "x" -> VarXNode
                        "pi" -> NumNode(PI)
                        "e" -> NumNode(kotlin.math.E)
                        else -> {
                            if (!matchOp('(')) return null
                            val arg = parseExpression() ?: return null
                            if (!matchOp(')')) return null
                            CallNode(t.name, arg, useDegrees)
                        }
                    }
                }
                is Token.Op -> {
                    if (t.ch == '(') {
                        pos++
                        val inner = parseExpression() ?: return null
                        if (!matchOp(')')) return null
                        inner
                    } else {
                        null
                    }
                }
            }
        }
    }
}
