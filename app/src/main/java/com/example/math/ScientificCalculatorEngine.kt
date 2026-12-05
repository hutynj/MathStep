package com.example.math

import com.example.model.AngleUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

data class ScientificCalculatorState(
    val tokens: List<String> = emptyList(),
    val expressionLabel: String = "",
    val displayText: String = "0",
    val errorMessage: String? = null,
    val justSolved: Boolean = false,
    val lastExpressionTokens: List<String> = emptyList(),
    val selectionStart: Int = 1,
    val selectionEnd: Int = 1
)

sealed interface CalcEvalResult {
    data class Success(val value: Double, val formatted: String, val evalExpression: String) : CalcEvalResult
    data class Error(val message: String) : CalcEvalResult
}

/**
 * Pure deterministic offline scientific calculator engine backed by [OfflineCalculator] (exp4j),
 * supporting digits, operators, trig/log/√/∛/factorial, x², x³, x⁻¹, 10ˣ,
 * touch/keyboard inline editing at any cursor position, token-safe Del, CE/C, (+/-), DEG/RAD,
 * and persistent M registers.
 */
object ScientificCalculatorEngine {

    private val BINARY_OPS = setOf("+", "-", "−", "×", "·", "÷", "/")
    private val SUPERSCRIPT_DIGITS = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9'
    )
    private val SUPERSCRIPT_RUN_REGEX = Regex("""([⁰¹²³⁴⁵⁶⁷⁸⁹]+)""")
    private val ASCII_TO_SUPERSCRIPT = SUPERSCRIPT_DIGITS.entries.associate { (sup, ascii) -> ascii to sup }
    private val LATEX_EXP_INT_REGEX = Regex("""\^\{(-?\d+)\}""")
    private val LATEX_EXP_GEN_REGEX = Regex("""\^\{([^{}]+)\}""")
    private val LATEX_FRAC_REGEX = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
    private val DOUBLE_PARENS_FRAC_REGEX = Regex("""\(\(([^()]+/[^()]+)\)\)""")
    private val WS_REGEX = Regex("""\s+""")
    private val HAS_WORDS_REGEX = Regex("""\s[a-zA-ZáéíóúñÁÉÍÓÚÑ]""")
    private val UNKNOWN_VAR_REGEX = Regex("""(?<![a-zA-Z])[xyXY](?![a-zA-Z])""")
    private val EDIT_SQRT_REGEX = Regex("""(?<![a-zA-Z])sqrt\(""", RegexOption.IGNORE_CASE)
    private val EDIT_CBRT_REGEX = Regex("""(?<![a-zA-Z])cbrt\(""", RegexOption.IGNORE_CASE)
    private val EDIT_PI_REGEX = Regex("""(?<![a-zA-Z])pi(?![a-zA-Z])""", RegexOption.IGNORE_CASE)
    private val KNOWN_MULTI_TOKENS = listOf(
        "arcsin(", "arcsen(", "arccos(", "arctan(",
        "asin(", "acos(", "atan(",
        "sinh(", "cosh(", "tanh(",
        "sin(", "cos(", "tan(",
        "sqrt(", "cbrt(", "log2(", "log(", "ln(", "abs(", "exp(",
        "√(", "∛("
    )

    fun setSelection(
        state: ScientificCalculatorState,
        start: Int,
        end: Int
    ): ScientificCalculatorState {
        val len = state.displayText.length
        val s = start.coerceIn(0, len)
        val e = end.coerceIn(0, len)
        return if (s == state.selectionStart && e == state.selectionEnd) {
            state
        } else {
            state.copy(selectionStart = minOf(s, e), selectionEnd = maxOf(s, e))
        }
    }

    /**
     * Applies edits typed directly with the phone keyboard or modified via touch selection.
     */
    fun updateFromEditedText(
        state: ScientificCalculatorState,
        rawText: String,
        rawSelectionStart: Int,
        rawSelectionEnd: Int
    ): ScientificCalculatorState {
        val normalized = normalizeEditedDisplayText(rawText)
        if (normalized.isEmpty()) {
            return ScientificCalculatorState(
                tokens = emptyList(),
                expressionLabel = "",
                displayText = "",
                errorMessage = null,
                justSolved = false,
                lastExpressionTokens = emptyList(),
                selectionStart = 0,
                selectionEnd = 0
            )
        }
        val clampedStart = rawSelectionStart.coerceIn(0, rawText.length)
        val clampedEnd = rawSelectionEnd.coerceIn(0, rawText.length)
        val mappedStart = normalizeEditedDisplayText(rawText.substring(0, clampedStart)).length
            .coerceIn(0, normalized.length)
        val mappedEnd = normalizeEditedDisplayText(rawText.substring(0, clampedEnd)).length
            .coerceIn(0, normalized.length)
        val parsedTokens = tokenizeDisplayText(normalized)
        return ScientificCalculatorState(
            tokens = parsedTokens,
            expressionLabel = "",
            displayText = normalized,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = minOf(mappedStart, mappedEnd),
            selectionEnd = maxOf(mappedStart, mappedEnd)
        )
    }

    fun appendDigit(state: ScientificCalculatorState, digit: String): ScientificCalculatorState {
        require(digit.length == 1 && digit[0].isDigit())
        if (state.errorMessage != null || state.justSolved) {
            return ScientificCalculatorState(
                tokens = listOf(digit),
                displayText = digit,
                selectionStart = 1,
                selectionEnd = 1
            )
        }
        if (isEditingMidExpression(state)) {
            return spliceDisplayText(state, digit)
        }
        val current = state.tokens
        val nextTokens = when {
            current.isEmpty() -> listOf(digit)
            current.size == 1 && current[0] == "0" -> listOf(digit)
            current.last() == "0" && current.size >= 2 &&
                (current[current.size - 2] in BINARY_OPS || current[current.size - 2] == "(" || current[current.size - 2].endsWith("(") || current[current.size - 2] == "=") ->
                current.dropLast(1) + digit
            else -> current + digit
        }
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendDot(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null || state.justSolved) {
            return ScientificCalculatorState(
                tokens = listOf("0", "."),
                displayText = "0.",
                selectionStart = 2,
                selectionEnd = 2
            )
        }
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            var left = start - 1
            while (left >= 0 && base[left].isDigit()) left--
            if (left >= 0 && base[left] == '.') return state
            var right = state.selectionEnd.coerceIn(0, base.length)
            while (right < base.length && base[right].isDigit()) right++
            if (right < base.length && base[right] == '.') return state
            val prevChar = base.getOrNull(start - 1)
            val snippet = if (prevChar == null || !prevChar.isDigit()) "0." else "."
            return spliceDisplayText(state, snippet)
        }
        val current = state.tokens
        var idx = current.lastIndex
        while (idx >= 0) {
            val tok = current[idx]
            if (tok == ".") return state
            if (tok.length != 1 || !tok[0].isDigit()) break
            idx--
        }
        val last = current.lastOrNull()
        val needsLeadingZero = last == null || last.length != 1 || !last[0].isDigit()
        val nextTokens = if (needsLeadingZero) current + listOf("0", ".") else current + "."
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendVariable(state: ScientificCalculatorState, rawVar: String): ScientificCalculatorState {
        val variable = rawVar.trim().lowercase()
        require(variable.length == 1 && (variable == "x" || variable == "y"))
        if (state.errorMessage != null || state.justSolved || state.tokens.isEmpty() || state.tokens == listOf("0")) {
            return ScientificCalculatorState(
                tokens = listOf(variable),
                displayText = variable,
                selectionStart = 1,
                selectionEnd = 1
            )
        }
        if (isEditingMidExpression(state)) {
            return spliceDisplayText(state, variable)
        }
        val nextTokens = state.tokens + variable
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = "",
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendFraction(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null) {
            return ScientificCalculatorState(
                tokens = listOf("0", "/"),
                displayText = "0/",
                selectionStart = 2,
                selectionEnd = 2
            )
        }
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            val end = state.selectionEnd.coerceIn(0, base.length)
            if (start == end) {
                val prev = base.getOrNull(start - 1) ?: return state
                if (prev == '/' || prev == '(' || prev == '=' || prev == '^') return state
                if (prev.toString() in BINARY_OPS) {
                    val updated = base.substring(0, start - 1) + "/" + base.substring(start)
                    return state.copy(
                        tokens = tokenizeDisplayText(updated),
                        expressionLabel = "",
                        displayText = updated,
                        errorMessage = null,
                        justSolved = false,
                        lastExpressionTokens = emptyList(),
                        selectionStart = start,
                        selectionEnd = start
                    )
                }
            }
            return spliceDisplayText(state, "/")
        }
        val baseTokens = if (state.justSolved) {
            tokenizeDisplayText(state.displayText)
        } else {
            state.tokens
        }
        val nextTokens = when {
            baseTokens.isEmpty() || baseTokens == listOf("-") -> listOf("0", "/")
            baseTokens.last() == "/" -> return state
            baseTokens.last() in BINARY_OPS -> baseTokens.dropLast(1) + "/"
            baseTokens.last().endsWith("(") || baseTokens.last() == "=" || baseTokens.last() == "^" -> return state
            else -> baseTokens + "/"
        }
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = if (state.justSolved) "" else state.expressionLabel,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendOperator(state: ScientificCalculatorState, rawOp: String): ScientificCalculatorState {
        val op = when (rawOp) {
            "*" -> "×"
            "−" -> "-"
            else -> rawOp
        }
        if (state.errorMessage != null) {
            return when (op) {
                "(" -> ScientificCalculatorState(
                    tokens = listOf("(", ")"),
                    displayText = "()",
                    selectionStart = 1,
                    selectionEnd = 1
                )
                "-" -> ScientificCalculatorState(tokens = listOf("-"), displayText = "-", selectionStart = 1, selectionEnd = 1)
                ")" -> ScientificCalculatorState()
                else -> ScientificCalculatorState(
                    tokens = listOf("0", op),
                    displayText = "0$op",
                    selectionStart = 2,
                    selectionEnd = 2
                )
            }
        }

        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            val end = state.selectionEnd.coerceIn(0, base.length)
            if (op == "(") {
                return spliceDisplayText(state, "()", cursorOffsetFromSnippetEnd = -1)
            }
            if (op == ")") {
                if (start == end && base.getOrNull(start) == ')') {
                    val nextPos = (start + 1).coerceAtMost(base.length)
                    return state.copy(selectionStart = nextPos, selectionEnd = nextPos)
                }
                val openCount = base.count { it == '(' }
                val closeCount = base.count { it == ')' }
                if (openCount <= closeCount) return state
                val prev = base.getOrNull(start - 1)
                if (prev == '(' || prev?.toString() in BINARY_OPS) return state
                return spliceDisplayText(state, ")")
            }
            if (start == end && start > 0) {
                val prev = base[start - 1]
                if ((prev == '(' || prev == '=' || prev == '^') && op != "-" && op != "+") {
                    return state
                }
                if (prev.toString() in BINARY_OPS) {
                    val updated = base.substring(0, start - 1) + op + base.substring(start)
                    val newTokens = tokenizeDisplayText(updated)
                    return state.copy(
                        tokens = newTokens,
                        expressionLabel = "",
                        displayText = updated,
                        errorMessage = null,
                        justSolved = false,
                        lastExpressionTokens = emptyList(),
                        selectionStart = start,
                        selectionEnd = start
                    )
                }
            }
            return spliceDisplayText(state, op)
        }

        if (op == "(") {
            if (state.justSolved || state.tokens.isEmpty() || state.tokens == listOf("0")) {
                return ScientificCalculatorState(
                    tokens = listOf("(", ")"),
                    displayText = "()",
                    selectionStart = 1,
                    selectionEnd = 1
                )
            }
            val next = state.tokens + listOf("(", ")")
            val nextDisplay = buildDisplayString(next)
            val insideCursor = (nextDisplay.length - 1).coerceAtLeast(0)
            return state.copy(
                tokens = next,
                displayText = nextDisplay,
                justSolved = false,
                selectionStart = insideCursor,
                selectionEnd = insideCursor
            )
        }

        if (op == ")") {
            if (state.justSolved || state.tokens.isEmpty()) return state
            val openCount = state.tokens.sumOf { t -> if (t.endsWith("(")) 1 else 0 }
            val closeCount = state.tokens.count { it == ")" }
            if (openCount <= closeCount) return state
            val last = state.tokens.last()
            if (last.endsWith("(") || last in BINARY_OPS) return state
            val next = state.tokens + ")"
            val nextDisplay = buildDisplayString(next)
            return state.copy(
                tokens = next,
                displayText = nextDisplay,
                justSolved = false,
                selectionStart = nextDisplay.length,
                selectionEnd = nextDisplay.length
            )
        }

        val baseTokens = if (state.justSolved) {
            tokenizeDisplayText(state.displayText)
        } else {
            state.tokens
        }

        val nextTokens = when {
            baseTokens.isEmpty() -> if (op == "-") listOf("-") else listOf("0", op)
            baseTokens == listOf("-") -> if (op == "-") baseTokens else listOf("0", op)
            baseTokens.last() in BINARY_OPS -> baseTokens.dropLast(1) + op
            baseTokens.last().endsWith("(") || baseTokens.last() == "=" || baseTokens.last() == "^" -> {
                if (op == "-" || op == "+") baseTokens + op else return state
            }
            else -> baseTokens + op
        }

        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = if (state.justSolved) "" else state.expressionLabel,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendEquationEquals(state: ScientificCalculatorState): ScientificCalculatorState =
        appendRelationOperator(state, "=")

    fun appendComparisonOperator(state: ScientificCalculatorState, op: String): ScientificCalculatorState {
        require(op in setOf("≤", "≥", "≠", "<", ">"))
        return appendRelationOperator(state, op)
    }

    private fun appendRelationOperator(state: ScientificCalculatorState, rel: String): ScientificCalculatorState {
        if (state.errorMessage != null) return state
        val relations = setOf("=", "≤", "≥", "≠", "<", ">")
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            val prev = base.getOrNull(start - 1)?.toString()
            val next = base.getOrNull(start)?.toString()
            if (prev in relations || next in relations) {
                return state
            }
            return spliceDisplayText(state, rel)
        }
        val baseTokens = if (state.justSolved) {
            numberToTokens(state.displayText)
        } else if (state.tokens.isEmpty()) {
            listOf("0")
        } else {
            state.tokens
        }
        val last = baseTokens.last()
        if (last in relations || baseTokens == listOf("-") || last.endsWith("(") || last == ";" || last == "^") {
            return state
        }
        val nextTokens = if (last in BINARY_OPS) {
            baseTokens.dropLast(1) + rel
        } else {
            baseTokens + rel
        }
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = "",
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendSemicolon(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null) return state
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            if (start == 0) return state
            val prev = base.getOrNull(start - 1)
            val next = base.getOrNull(start)
            if (prev == ';' || next == ';' || prev == '(') return state
            return spliceDisplayText(state, ";")
        }
        val active = state.tokens
        if (active.isEmpty() || active == listOf("0") || active == listOf("-")) return state
        val last = active.last()
        if (last == ";" || last in BINARY_OPS || last.endsWith("(") || last == "^" || last in setOf("=", "≤", "≥", "≠", "<", ">")) {
            return state
        }
        val nextTokens = active + ";"
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = "",
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun appendMathFunction(state: ScientificCalculatorState, fnOrConst: String): ScientificCalculatorState {
        val token = when (fnOrConst.lowercase()) {
            "pi" -> "π"
            "sqrt(" -> "√("
            "cbrt(" -> "∛("
            else -> fnOrConst
        }
        val opensParen = token.endsWith("(")
        if (state.errorMessage != null || state.justSolved || state.tokens.isEmpty() || state.tokens == listOf("0")) {
            return if (opensParen) {
                val display = "$token)"
                ScientificCalculatorState(
                    tokens = listOf(token, ")"),
                    displayText = display,
                    selectionStart = token.length,
                    selectionEnd = token.length
                )
            } else {
                ScientificCalculatorState(
                    tokens = listOf(token),
                    displayText = token,
                    selectionStart = token.length,
                    selectionEnd = token.length
                )
            }
        }
        if (isEditingMidExpression(state)) {
            return if (opensParen) {
                spliceDisplayText(state, "$token)", cursorOffsetFromSnippetEnd = -1)
            } else {
                spliceDisplayText(state, token)
            }
        }
        val next = if (opensParen) state.tokens + listOf(token, ")") else state.tokens + token
        val nextDisplay = buildDisplayString(next)
        val cursorPos = if (opensParen) (nextDisplay.length - 1).coerceAtLeast(0) else nextDisplay.length
        return state.copy(
            tokens = next,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = cursorPos,
            selectionEnd = cursorPos
        )
    }

    fun eraseLastInput(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null) {
            val baseDisplay = buildDisplayString(state.tokens)
            return state.copy(
                displayText = baseDisplay,
                errorMessage = null,
                selectionStart = baseDisplay.length,
                selectionEnd = baseDisplay.length
            )
        }
        if (state.tokens.isEmpty()) {
            return ScientificCalculatorState()
        }
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val len = base.length
            val start = state.selectionStart.coerceIn(0, len)
            val end = state.selectionEnd.coerceIn(0, len)
            if (start != end) {
                val updatedText = base.removeRange(start, end)
                if (updatedText.isEmpty()) return ScientificCalculatorState()
                val newTokens = tokenizeDisplayText(updatedText)
                return state.copy(
                    tokens = newTokens,
                    displayText = updatedText,
                    errorMessage = null,
                    justSolved = false,
                    selectionStart = start,
                    selectionEnd = start
                )
            }
            if (start == 0) return state

            // If cursor is inside an empty pair like √(|), sin(|), or (|), remove the whole empty pair
            if (base.getOrNull(start) == ')') {
                val matchedPrefix = (KNOWN_MULTI_TOKENS + "(").firstOrNull { prefix ->
                    start >= prefix.length && base.substring(start - prefix.length, start).equals(prefix, ignoreCase = true)
                }
                if (matchedPrefix != null) {
                    val removeStart = start - matchedPrefix.length
                    val updatedText = base.removeRange(removeStart, start + 1)
                    if (updatedText.isEmpty()) return ScientificCalculatorState()
                    val newTokens = tokenizeDisplayText(updatedText)
                    return state.copy(
                        tokens = newTokens,
                        displayText = updatedText,
                        errorMessage = null,
                        justSolved = false,
                        selectionStart = removeStart,
                        selectionEnd = removeStart
                    )
                }
            }

            // If cursor is right after a multi-char function prefix (e.g. "sin("), delete the whole prefix
            val matchedFnBefore = KNOWN_MULTI_TOKENS.firstOrNull { fn ->
                start >= fn.length && base.substring(start - fn.length, start).equals(fn, ignoreCase = true)
            }
            val removeStart = if (matchedFnBefore != null) start - matchedFnBefore.length else start - 1
            val updatedText = base.removeRange(removeStart, start)
            if (updatedText.isEmpty()) return ScientificCalculatorState()
            val newTokens = tokenizeDisplayText(updatedText)
            return state.copy(
                tokens = newTokens,
                displayText = updatedText,
                errorMessage = null,
                justSolved = false,
                selectionStart = removeStart,
                selectionEnd = removeStart
            )
        }
        val popped = if (
            state.tokens.size >= 2 &&
            state.tokens.last() == ")" &&
            state.tokens[state.tokens.lastIndex - 1].endsWith("(")
        ) {
            state.tokens.dropLast(2)
        } else {
            state.tokens.dropLast(1)
        }
        if (popped.isEmpty()) {
            return ScientificCalculatorState()
        }
        val nextDisplay = buildDisplayString(popped)
        return state.copy(
            tokens = popped,
            expressionLabel = if (state.justSolved) "" else state.expressionLabel,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun clearAll(): ScientificCalculatorState = ScientificCalculatorState()

    fun clearEntry(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null || state.justSolved || state.tokens.isEmpty()) {
            return ScientificCalculatorState()
        }
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            if (start == 0) return state
            var idx = start - 1
            if (base[idx].isDigit() || base[idx] == '.') {
                while (idx >= 0 && (base[idx].isDigit() || base[idx] == '.')) idx--
                val removeStart = idx + 1
                val updated = base.removeRange(removeStart, start)
                if (updated.isEmpty()) return ScientificCalculatorState()
                return state.copy(
                    tokens = tokenizeDisplayText(updated),
                    displayText = updated,
                    errorMessage = null,
                    justSolved = false,
                    selectionStart = removeStart,
                    selectionEnd = removeStart
                )
            }
            return eraseLastInput(state)
        }
        val last = state.tokens.last()
        val trimmed = if (last.length == 1 && (last[0].isDigit() || last == ".")) {
            var idx = state.tokens.lastIndex
            while (idx >= 0) {
                val t = state.tokens[idx]
                if (t.length == 1 && (t[0].isDigit() || t == ".")) idx-- else break
            }
            state.tokens.subList(0, idx + 1)
        } else {
            state.tokens.dropLast(1)
        }
        if (trimmed.isEmpty()) return ScientificCalculatorState()
        val nextDisplay = buildDisplayString(trimmed)
        return state.copy(
            tokens = trimmed,
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun toggleSign(state: ScientificCalculatorState): ScientificCalculatorState {
        if (state.errorMessage != null) {
            return ScientificCalculatorState(tokens = listOf("-"), displayText = "-", selectionStart = 1, selectionEnd = 1)
        }
        if (state.justSolved) {
            val v = state.displayText.toDoubleOrNull()
            if (v != null && abs(v) > 1e-15) {
                val negated = formatCalculatorNumber(-v)
                return state.copy(
                    tokens = numberToTokens(negated),
                    displayText = negated,
                    expressionLabel = "",
                    lastExpressionTokens = emptyList(),
                    selectionStart = negated.length,
                    selectionEnd = negated.length
                )
            }
            if (state.displayText == "0") {
                return ScientificCalculatorState(tokens = listOf("-"), displayText = "-", selectionStart = 1, selectionEnd = 1)
            }
            val toggled = if (state.displayText.startsWith("-")) {
                state.displayText.removePrefix("-")
            } else {
                "-${state.displayText}"
            }
            return state.copy(
                tokens = tokenizeDisplayText(toggled),
                displayText = toggled,
                expressionLabel = "",
                lastExpressionTokens = emptyList(),
                selectionStart = toggled.length,
                selectionEnd = toggled.length
            )
        }
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val pos = state.selectionStart.coerceIn(0, base.length)
            var numStart = pos
            while (numStart > 0) {
                val ch = base[numStart - 1]
                val isTermChar = ch.isDigit() || ch == '.' || ch == 'x' || ch == 'y' ||
                    ch == 'π' || ch == 'e' || ch == '²' || ch == '³' || ch == '%' ||
                    (ch == '^' && numStart >= 2)
                if (isTermChar) {
                    numStart--
                } else {
                    break
                }
            }
            val updatedAndCursor: Pair<String, Int> = when {
                numStart > 0 && base[numStart - 1] == '-' -> {
                    val beforeMinus = base.getOrNull(numStart - 2)
                    if (beforeMinus == null || beforeMinus == '(' || beforeMinus == '=' || beforeMinus == ';' ||
                        beforeMinus == '≤' || beforeMinus == '≥' || beforeMinus == '≠' ||
                        beforeMinus == '^' || beforeMinus.toString() in BINARY_OPS
                    ) {
                        base.removeRange(numStart - 1, numStart) to (pos - 1).coerceAtLeast(0)
                    } else {
                        base.substring(0, numStart - 1) + "+" + base.substring(numStart) to pos
                    }
                }
                numStart > 0 && base[numStart - 1] == '+' ->
                    base.substring(0, numStart - 1) + "-" + base.substring(numStart) to pos
                else ->
                    base.substring(0, numStart) + "-" + base.substring(numStart) to (pos + 1)
            }
            val (updated, newCursor) = updatedAndCursor
            if (updated.isEmpty()) return ScientificCalculatorState()
            return state.copy(
                tokens = tokenizeDisplayText(updated),
                displayText = updated,
                errorMessage = null,
                justSolved = false,
                selectionStart = newCursor,
                selectionEnd = newCursor
            )
        }
        val tokens = state.tokens
        if (tokens.isEmpty() || tokens == listOf("0")) {
            return ScientificCalculatorState(tokens = listOf("-"), displayText = "-", selectionStart = 1, selectionEnd = 1)
        }
        if (tokens == listOf("-")) {
            return ScientificCalculatorState()
        }

        var start = tokens.lastIndex
        val last = tokens.last()
        val isTermEnd = (last.length == 1 && (last[0].isDigit() || last == ".")) ||
            last in setOf("x", "y", "π", "e", "²", "³", "%")
        if (isTermEnd) {
            while (start > 0) {
                val prev = tokens[start - 1]
                val isTermPrev = (prev.length == 1 && (prev[0].isDigit() || prev == ".")) ||
                    prev in setOf("x", "y", "π", "e", "²", "³", "%") ||
                    (prev == "^" && start >= 2)
                if (isTermPrev) start-- else break
            }
        } else {
            val next = if (tokens.last() == "-") tokens.dropLast(1) else tokens + "-"
            if (next.isEmpty()) return ScientificCalculatorState()
            val nextDisplay = buildDisplayString(next)
            return state.copy(
                tokens = next,
                displayText = nextDisplay,
                selectionStart = nextDisplay.length,
                selectionEnd = nextDisplay.length
            )
        }

        val prevIdx = start - 1
        val nextTokens = when {
            prevIdx == 0 && tokens[0] == "-" -> tokens.drop(1)
            prevIdx >= 1 && tokens[prevIdx] == "-" && (
                tokens[prevIdx - 1] in BINARY_OPS ||
                    tokens[prevIdx - 1].endsWith("(") ||
                    tokens[prevIdx - 1] in setOf("=", "≤", "≥", "≠", "<", ">", ";", "^")
                ) ->
                tokens.take(prevIdx) + tokens.drop(start)
            prevIdx >= 0 && tokens[prevIdx] == "+" ->
                tokens.take(prevIdx) + "-" + tokens.drop(start)
            prevIdx >= 0 && tokens[prevIdx] == "-" ->
                tokens.take(prevIdx) + "+" + tokens.drop(start)
            else -> tokens.take(start) + "-" + tokens.drop(start)
        }

        if (nextTokens.isEmpty()) return ScientificCalculatorState()
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            displayText = nextDisplay,
            errorMessage = null,
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun solveOperation(
        state: ScientificCalculatorState,
        angleUnit: AngleUnit,
        onlyPowers: Boolean = false
    ): ScientificCalculatorState {
        if (state.tokens.isEmpty() && state.displayText.isBlank()) {
            return ScientificCalculatorState(
                expressionLabel = "0 =",
                displayText = "0",
                justSolved = true,
                lastExpressionTokens = listOf("0"),
                selectionStart = 1,
                selectionEnd = 1
            )
        }
        val activeTokens = if (state.tokens.isEmpty()) listOf("0") else state.tokens
        val balanced = autoCloseDisplayTokens(activeTokens)
        return when (val res = evaluateTokens(balanced, angleUnit)) {
            is CalcEvalResult.Success -> {
                val exprLabel = "${buildDisplayString(balanced)} ="
                val displayResult = if (onlyPowers) {
                    computeOnlyPowersDisplay(res.evalExpression, res.value, angleUnit) ?: res.formatted
                } else {
                    res.formatted
                }
                val resultTokens = if (displayResult == res.formatted) {
                    numberToTokens(displayResult)
                } else {
                    tokenizeDisplayText(displayResult)
                }
                ScientificCalculatorState(
                    tokens = resultTokens,
                    expressionLabel = exprLabel,
                    displayText = displayResult,
                    errorMessage = null,
                    justSolved = true,
                    lastExpressionTokens = balanced,
                    selectionStart = displayResult.length,
                    selectionEnd = displayResult.length
                )
            }
            is CalcEvalResult.Error -> {
                val currentExpr = buildDisplayString(activeTokens)
                state.copy(
                    expressionLabel = currentExpr,
                    displayText = currentExpr,
                    errorMessage = res.message,
                    justSolved = false,
                    lastExpressionTokens = emptyList(),
                    selectionStart = currentExpr.length,
                    selectionEnd = currentExpr.length
                )
            }
        }
    }

    private fun computeOnlyPowersDisplay(
        evalExpression: String,
        numericValue: Double,
        angleUnit: AngleUnit
    ): String? {
        val arithPow = ArithmeticStepReducer.solve(
            raw = evalExpression,
            preferSymbolicForm = false,
            onlyPowers = true
        )?.powerFormLatex
        latexPowerToCalculatorDisplay(arithPow)?.let { return it }

        val symPow = SymbolicMathSolvers.solve(
            input = evalExpression,
            preferSymbolicForm = false,
            onlyPowers = true,
            angleUnit = angleUnit
        )?.powerFormLatex
        latexPowerToCalculatorDisplay(symPow)?.let { return it }

        val exactFrac = toExactFractionOrNull(numericValue) ?: return null
        val fracPow = SymbolicMathSolvers.toPowerFormLatex(exactFrac, forceSinglePrimeExp = true)
        return latexPowerToCalculatorDisplay(fracPow)
    }

    internal fun latexPowerToCalculatorDisplay(rawLatex: String?): String? {
        if (rawLatex.isNullOrBlank()) return null
        var s = rawLatex.substringAfterLast(" = ").trim()
        if (s.isEmpty()) return null
        if (s.contains("\\text") || s.contains("\\sqrt") || s.contains("\\sin") ||
            s.contains("\\cos") || s.contains("\\tan") || s.contains("\\log") ||
            s.contains("\\ln") || s.contains("\\pi")
        ) {
            return null
        }

        s = s.replace("\\left(", "(")
            .replace("\\right)", ")")
            .replace("\\times", "×")
            .replace("\\cdot", "×")
            .replace("\\div", "÷")
            .replace(LATEX_EXP_INT_REGEX) { m ->
                val exp = m.groupValues[1]
                if (exp.startsWith("-")) {
                    "^($exp)"
                } else {
                    buildString(exp.length) {
                        for (ch in exp) append(ASCII_TO_SUPERSCRIPT[ch] ?: ch)
                    }
                }
            }
            .replace(LATEX_EXP_GEN_REGEX, "^($1)")
            .replace(LATEX_FRAC_REGEX, "($1/$2)")
            .replace(DOUBLE_PARENS_FRAC_REGEX, "($1)")
            .replace("*", "×")
            .replace(WS_REGEX, "")
            .trim()

        if (s.isEmpty() || s.contains('\\') || s.contains('{') || s.contains('}')) {
            return null
        }
        return s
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

    fun applySquare(state: ScientificCalculatorState, angleUnit: AngleUnit): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("²"), "²")

    fun applyCube(state: ScientificCalculatorState, angleUnit: AngleUnit): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("³"), "³")

    fun applyPower(state: ScientificCalculatorState): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("^"), "^")

    fun applyInverse(state: ScientificCalculatorState, angleUnit: AngleUnit): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("^", "(", "-", "1", ")"), "^(-1)")

    fun applyTenPower(state: ScientificCalculatorState, angleUnit: AngleUnit): ScientificCalculatorState {
        if (state.errorMessage != null || state.justSolved || state.tokens.isEmpty() || state.tokens == listOf("0")) {
            return ScientificCalculatorState(
                tokens = listOf("1", "0", "^", "(", ")"),
                displayText = "10^()",
                selectionStart = 4,
                selectionEnd = 4
            )
        }
        if (isEditingMidExpression(state)) {
            return spliceDisplayText(state, "10^()", cursorOffsetFromSnippetEnd = -1)
        }
        val active = state.tokens
        val last = active.last()
        if (last in BINARY_OPS || last.endsWith("(") || last == "=") {
            val nextTokens = active + listOf("1", "0", "^", "(", ")")
            val nextDisplay = buildDisplayString(nextTokens)
            val insideCursor = (nextDisplay.length - 1).coerceAtLeast(0)
            return state.copy(
                tokens = nextTokens,
                expressionLabel = "",
                displayText = nextDisplay,
                errorMessage = null,
                justSolved = false,
                lastExpressionTokens = emptyList(),
                selectionStart = insideCursor,
                selectionEnd = insideCursor
            )
        }
        val argStart = findTrailingOperandStart(active)
        val prefix = active.take(argStart)
        val operand = active.drop(argStart)
        val wrappedOperand = if (operand.firstOrNull() == "(" && operand.lastOrNull() == ")") {
            operand.drop(1).dropLast(1)
        } else {
            operand
        }
        val nextTokens = prefix + listOf("1", "0", "^", "(") + wrappedOperand + listOf(")")
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = "",
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    fun applyFactorial(state: ScientificCalculatorState, angleUnit: AngleUnit): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("!"), "!")

    fun applyPercent(state: ScientificCalculatorState): ScientificCalculatorState =
        appendPostfixTokens(state, listOf("%"), "%")

    fun recallMemory(memoryValue: Double): ScientificCalculatorState {
        val formatted = formatCalculatorNumber(memoryValue)
        return ScientificCalculatorState(
            tokens = numberToTokens(formatted),
            expressionLabel = "MR",
            displayText = formatted,
            errorMessage = null,
            justSolved = true,
            selectionStart = formatted.length,
            selectionEnd = formatted.length
        )
    }

    fun evaluateForMemory(state: ScientificCalculatorState, angleUnit: AngleUnit): Pair<Double?, ScientificCalculatorState> {
        if (state.errorMessage != null) return null to state
        val effectiveTokens = if (state.tokens.isEmpty()) listOf("0") else state.tokens
        return when (val res = evaluateTokens(effectiveTokens, angleUnit)) {
            is CalcEvalResult.Success -> res.value to state
            is CalcEvalResult.Error -> null to state.copy(
                errorMessage = res.message
            )
        }
    }

    fun toStepByStepExpression(state: ScientificCalculatorState): String {
        val rawDisplay = state.displayText.trim()
        val hasWords = HAS_WORDS_REGEX.containsMatchIn(rawDisplay)
        if (!state.justSolved && rawDisplay.isNotEmpty() && (rawDisplay.contains(';') || hasWords)) {
            val normalized = rawDisplay
                .replace("×", "*")
                .replace("·", "*")
                .replace("÷", "/")
                .replace("−", "-")
                .replace("π", "pi")
                .replace("√(", "sqrt(")
                .replace("∛(", "cbrt(")
                .replace("≤", "<=")
                .replace("≥", ">=")
                .replace("≠", "!=")
                .replace("⁻¹", "^(-1)")
            return SUPERSCRIPT_RUN_REGEX.replace(normalized) { m ->
                "^" + m.groupValues[1].map { ch -> SUPERSCRIPT_DIGITS[ch] ?: ch }.joinToString("")
            }
        }
        val targetTokens = if (state.justSolved && state.lastExpressionTokens.isNotEmpty()) {
            state.lastExpressionTokens
        } else {
            state.tokens
        }
        if (targetTokens.isEmpty()) return state.displayText
        return buildEvalString(autoCloseDisplayTokens(targetTokens))
    }

    private fun appendPostfixTokens(
        state: ScientificCalculatorState,
        suffixTokens: List<String>,
        suffixText: String
    ): ScientificCalculatorState {
        if (state.errorMessage != null) return state
        if (isEditingMidExpression(state)) {
            val base = state.displayText
            val start = state.selectionStart.coerceIn(0, base.length)
            val prev = base.getOrNull(start - 1) ?: return state
            val canAttach = prev.isDigit() || prev == ')' || prev == 'π' || prev == 'e' || prev == 'x' || prev == 'y'
            if (!canAttach) return state
            return spliceDisplayText(state, suffixText)
        }
        if (state.justSolved) {
            val src = tokenizeDisplayText(state.displayText)
            val isSimplePositiveNumber = state.displayText.isNotEmpty() &&
                state.displayText.all { it.isDigit() || it == '.' }
            val wrapped = if (isSimplePositiveNumber) {
                src
            } else {
                listOf("(") + src + listOf(")")
            }
            val nextTokens = wrapped + suffixTokens
            val nextDisplay = buildDisplayString(nextTokens)
            return ScientificCalculatorState(
                tokens = nextTokens,
                expressionLabel = "",
                displayText = nextDisplay,
                errorMessage = null,
                justSolved = false,
                lastExpressionTokens = emptyList(),
                selectionStart = nextDisplay.length,
                selectionEnd = nextDisplay.length
            )
        }
        val active = if (state.tokens.isEmpty()) listOf("0") else state.tokens
        val last = active.last()
        if (last.endsWith("(") || last in BINARY_OPS || last == "=" || last == "^") return state
        val nextTokens = active + suffixTokens
        val nextDisplay = buildDisplayString(nextTokens)
        return state.copy(
            tokens = nextTokens,
            expressionLabel = "",
            displayText = nextDisplay,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = nextDisplay.length,
            selectionEnd = nextDisplay.length
        )
    }

    private fun findTrailingOperandStart(tokens: List<String>): Int {
        if (tokens.isEmpty()) return 0
        var idx = tokens.lastIndex
        if (tokens[idx] == ")") {
            var depth = 1
            idx--
            while (idx >= 0 && depth > 0) {
                val tok = tokens[idx]
                if (tok == ")") depth++
                else if (tok.endsWith("(")) depth--
                if (depth > 0) idx--
            }
            return idx.coerceAtLeast(0)
        }
        while (idx > 0) {
            val prev = tokens[idx - 1]
            if (prev in BINARY_OPS || prev.endsWith("(")) break
            idx--
        }
        return idx
    }

    fun evaluateTokens(tokens: List<String>, angleUnit: AngleUnit): CalcEvalResult {
        if (tokens.isEmpty()) return CalcEvalResult.Success(0.0, "0", "0")
        val balanced = autoCloseDisplayTokens(tokens)
        val expr = buildEvalString(balanced)
        if (expr.isBlank() || expr == "-") {
            return CalcEvalResult.Error("Error de sintaxis")
        }
        val useDegrees = angleUnit == AngleUnit.DEG
        return when (val evalRes = OfflineCalculator.default.evaluate(expr, useDegrees = useDegrees)) {
            is OfflineCalculator.EvaluationResult.Success ->
                CalcEvalResult.Success(evalRes.value, evalRes.formatted, evalRes.normalizedExpression)
            is OfflineCalculator.EvaluationResult.Error ->
                CalcEvalResult.Error(evalRes.message)
        }
    }

    fun containsUnknownVariable(displayText: String): Boolean {
        return UNKNOWN_VAR_REGEX.containsMatchIn(displayText)
    }

    fun buildDisplayString(tokens: List<String>): String {
        if (tokens.isEmpty()) return "0"
        return tokens.joinToString("") { tok ->
            when (tok) {
                "*" -> "×"
                "sqrt(" -> "√("
                "cbrt(" -> "∛("
                else -> tok
            }
        }
    }

    private fun buildEvalString(tokens: List<String>): String {
        if (tokens.isEmpty()) return "0"
        val joined = tokens.joinToString("") { tok ->
            when (tok) {
                "×", "·" -> "*"
                "÷" -> "/"
                "−" -> "-"
                "π" -> "pi"
                "√(" -> "sqrt("
                "∛(" -> "cbrt("
                "≤" -> "<="
                "≥" -> ">="
                "≠" -> "!="
                "⁻¹" -> "^(-1)"
                else -> tok
            }
        }
        return SUPERSCRIPT_RUN_REGEX.replace(joined) { m ->
            "^" + m.groupValues[1].map { ch -> SUPERSCRIPT_DIGITS[ch] ?: ch }.joinToString("")
        }
    }

    private fun autoCloseDisplayTokens(tokens: List<String>): List<String> {
        val openCount = tokens.sumOf { t -> if (t.endsWith("(")) 1 else 0 }
        val closeCount = tokens.count { it == ")" }
        val missing = (openCount - closeCount).coerceAtLeast(0)
        return if (missing == 0) tokens else tokens + List(missing) { ")" }
    }

    private fun isEditingMidExpression(state: ScientificCalculatorState): Boolean {
        val len = state.displayText.length
        return state.selectionStart != state.selectionEnd || state.selectionStart < len
    }

    private fun spliceDisplayText(
        state: ScientificCalculatorState,
        snippet: String,
        cursorOffsetFromSnippetEnd: Int = 0
    ): ScientificCalculatorState {
        val base = state.displayText
        val start = state.selectionStart.coerceIn(0, base.length)
        val end = state.selectionEnd.coerceIn(0, base.length)
        val updated = base.substring(0, start) + snippet + base.substring(end)
        val newCursor = (start + snippet.length + cursorOffsetFromSnippetEnd).coerceIn(0, updated.length)
        val newTokens = tokenizeDisplayText(updated)
        return state.copy(
            tokens = newTokens,
            expressionLabel = "",
            displayText = updated,
            errorMessage = null,
            justSolved = false,
            lastExpressionTokens = emptyList(),
            selectionStart = newCursor,
            selectionEnd = newCursor
        )
    }

    internal fun normalizeEditedDisplayText(raw: String): String {
        return raw
            .replace("*", "×")
            .replace(EDIT_SQRT_REGEX, "√(")
            .replace(EDIT_CBRT_REGEX, "∛(")
            .replace(EDIT_PI_REGEX, "π")
    }

    fun tokenizeDisplayText(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            if (text[i].isWhitespace()) {
                i++
                continue
            }
            var matchedMulti: String? = null
            for (fn in KNOWN_MULTI_TOKENS) {
                if (text.startsWith(fn, startIndex = i, ignoreCase = true)) {
                    matchedMulti = when (fn) {
                        "sqrt(" -> "√("
                        "cbrt(" -> "∛("
                        else -> fn
                    }
                    i += fn.length
                    break
                }
            }
            if (matchedMulti != null) {
                out.add(matchedMulti)
                continue
            }
            val ch = text[i]
            out.add(
                when (ch) {
                    '*' -> "×"
                    else -> ch.toString()
                }
            )
            i++
        }
        return out
    }

    fun numberToTokens(text: String): List<String> {
        if (text.isBlank()) return listOf("0")
        if (text.contains('E') || text.contains('e')) return listOf(text)
        return text.map { it.toString() }
    }

    fun formatCalculatorNumber(value: Double): String = OfflineCalculator.default.formatNumber(value)
}
