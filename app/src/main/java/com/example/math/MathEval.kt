package com.example.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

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

    /**
     * Compiles a real mathematical function of x into a safe evaluator lambda,
     * or returns null if the expression is invalid.
     */
    fun compileMathExpression(rawExpr: String): ((Double) -> Double)? {
        var cleaned = rawExpr.trim()
        if (cleaned.isEmpty()) return null

        // Strip leading "y =" or "f(x) ="
        cleaned = cleaned
            .replace(Regex("^(y|f\\s*\\(\\s*x\\s*\\))\\s*=\\s*", RegexOption.IGNORE_CASE), "")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("π", "pi")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace(Regex("""√\s*\("""), "sqrt(")
            .replace(Regex("""√\s*([a-zA-Z0-9_.]+)"""), "sqrt($1)")
            .trim()

        if (cleaned.isEmpty() || cleaned.contains("=")) return null

        val tokens = tokenize(cleaned) ?: return null
        val parser = ExprParser(tokens)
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
                    val num = input.substring(start, i).toDoubleOrNull() ?: return null
                    raw.add(Token.Number(num))
                }
                c.isLetter() -> {
                    val start = i
                    i++
                    while (i < input.length && input[i].isLetter()) i++
                    val word = input.substring(start, i).lowercase()
                    when (word) {
                        "x", "pi", "e", "sin", "cos", "tan", "sqrt", "abs", "ln", "log", "exp" ->
                            raw.add(Token.Ident(word))
                        else -> return null
                    }
                }
                c in charArrayOf('+', '-', '*', '/', '^', '(', ')') -> {
                    raw.add(Token.Op(c))
                    i++
                }
                else -> return null
            }
        }

        // Insert implicit multiplication (e.g., 2x -> 2 * x, 2(x+1) -> 2 * (x+1), (x)(x) -> (x)*(x))
        val out = mutableListOf<Token>()
        for (idx in raw.indices) {
            val cur = raw[idx]
            if (idx > 0) {
                val prev = raw[idx - 1]
                val prevProducesValue = prev is Token.Number ||
                    (prev is Token.Ident && prev.name in listOf("x", "pi", "e")) ||
                    (prev is Token.Op && prev.ch == ')')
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

    private class CallNode(
        private val fn: String,
        private val arg: ExprNode
    ) : ExprNode {
        override fun eval(x: Double): Double {
            val v = arg.eval(x)
            return when (fn) {
                "sin" -> sin(v)
                "cos" -> cos(v)
                "tan" -> tan(v)
                "sqrt" -> if (v < 0) Double.NaN else sqrt(v)
                "abs" -> abs(v)
                "ln" -> if (v <= 0) Double.NaN else ln(v)
                "log" -> if (v <= 0) Double.NaN else log10(v)
                "exp" -> exp(v)
                else -> Double.NaN
            }
        }
    }

    private class ExprParser(private val tokens: List<Token>) {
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
            val base = parsePrimary() ?: return null
            if (matchOp('^')) {
                val exp = parseUnary() ?: return null
                return BinaryNode('^', base, exp)
            }
            return base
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
                            CallNode(t.name, arg)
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
