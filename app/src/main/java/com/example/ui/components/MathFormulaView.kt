package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MathOperatorCatalog
import com.example.model.MathOperatorDef
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors

private fun fontFamilyForMathText(text: String): FontFamily {
    val needsFallback = text.any { ch ->
        ch.code > 0x7E && ch !in "²³×÷−±°"
    }
    return if (needsFallback) FontFamily.SansSerif else IbmPlexMonoFontFamily
}

sealed interface MathNode {
    data class Sequence(val items: List<MathNode>) : MathNode
    data class TextRun(val text: String, val isItalicVar: Boolean = false) : MathNode
    data class Operator(val display: String, val lookupKey: String) : MathNode
    data class Fraction(val num: MathNode, val den: MathNode) : MathNode
    data class Binom(val top: MathNode, val bottom: MathNode) : MathNode
    data class Sqrt(val inner: MathNode, val index: MathNode? = null) : MathNode
    data class Power(val base: MathNode, val exponent: MathNode) : MathNode
    data class Subscript(val base: MathNode, val sub: MathNode) : MathNode
    data class Boxed(val inner: MathNode) : MathNode
    data class OverAccent(val base: MathNode, val accent: String) : MathNode
    data class Cases(val rows: List<MathNode>) : MathNode
    data class Matrix(val rows: List<List<MathNode>>, val leftDelim: String, val rightDelim: String) : MathNode
    data class Space(val wide: Boolean = false) : MathNode
}

@Composable
fun MathFormulaView(
    latex: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    tutorialMode: Boolean = false,
    centerAlign: Boolean = true,
    onOperatorClick: ((MathOperatorDef) -> Unit)? = null
) {
    val isInspection = LocalInspectionMode.current
    val katexAvailable = remember { !isInspection && KatexAssetLoader.isKatexAvailable() }
    val useNativeInteractive = (tutorialMode && onOperatorClick != null) || !katexAvailable

    if (useNativeInteractive) {
        val lines = remember(latex) { parseLatexLines(latex) }
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = if (centerAlign) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lines.forEach { lineNode ->
                RenderTopLevelMathNode(
                    node = lineNode,
                    fontSize = fontSize,
                    tutorialMode = tutorialMode,
                    centerAlign = centerAlign,
                    onOperatorClick = onOperatorClick
                )
            }
        }
    } else {
        var katexReady by remember(latex) { mutableStateOf(false) }
        Box(modifier = modifier.fillMaxWidth()) {
            if (!katexReady) {
                val fallbackLines = remember(latex) { parseLatexLines(latex) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (centerAlign) Alignment.CenterHorizontally else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fallbackLines.forEach { lineNode ->
                        RenderTopLevelMathNode(
                            node = lineNode,
                            fontSize = fontSize,
                            tutorialMode = false,
                            centerAlign = centerAlign,
                            onOperatorClick = null
                        )
                    }
                }
            }
            KaTeXFormulaView(
                latex = latex,
                fontSize = fontSize,
                centerAlign = centerAlign,
                onReady = { katexReady = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (katexReady) 1f else 0f)
            )
        }
    }
}

@Composable
fun MathRichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, primaryColor) {
        buildInlineMathAnnotatedString(text, mathHighlightColor = primaryColor)
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenderTopLevelMathNode(
    node: MathNode,
    fontSize: TextUnit,
    tutorialMode: Boolean,
    centerAlign: Boolean,
    onOperatorClick: ((MathOperatorDef) -> Unit)?
) {
    if (node is MathNode.Sequence) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (centerAlign) {
                Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
            } else {
                Arrangement.spacedBy(2.dp, Alignment.Start)
            },
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
        ) {
            node.items.forEachIndexed { idx, child ->
                val unary = isUnarySignAt(node.items, idx)
                Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                    RenderMathNode(
                        node = child,
                        fontSize = fontSize,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick,
                        isUnaryOperator = unary
                    )
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            contentAlignment = if (centerAlign) Alignment.Center else Alignment.CenterStart
        ) {
            RenderMathNode(
                node = node,
                fontSize = fontSize,
                tutorialMode = tutorialMode,
                onOperatorClick = onOperatorClick
            )
        }
    }
}

private fun isUnarySignAt(items: List<MathNode>, idx: Int): Boolean {
    val child = items.getOrNull(idx) as? MathNode.Operator ?: return false
    if (child.lookupKey != "-" && child.lookupKey != "+") return false
    if (idx == 0) return true
    val prev = items[idx - 1]
    if (prev is MathNode.Operator) return true
    if (prev is MathNode.TextRun && prev.text in listOf("(", "[", "{", ",", ";")) return true
    return false
}

@Composable
private fun RenderMathNode(
    node: MathNode,
    fontSize: TextUnit,
    tutorialMode: Boolean,
    onOperatorClick: ((MathOperatorDef) -> Unit)?,
    isUnaryOperator: Boolean = false
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val extraColors = LocalMathStepColors.current

    when (node) {
        is MathNode.Sequence -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                node.items.forEachIndexed { idx, child ->
                    RenderMathNode(
                        node = child,
                        fontSize = fontSize,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick,
                        isUnaryOperator = isUnarySignAt(node.items, idx)
                    )
                }
            }
        }

        is MathNode.TextRun -> {
            val opDef = if (node.text.trim() == "MCD") MathOperatorCatalog.lookup("MCD") else null
            if (tutorialMode && opDef != null && onOperatorClick != null) {
                TappableOperatorBadge(
                    display = node.text,
                    fontSize = fontSize,
                    def = opDef,
                    onClick = onOperatorClick
                )
            } else {
                Text(
                    text = node.text,
                    color = textColor,
                    fontFamily = fontFamilyForMathText(node.text),
                    fontSize = fontSize,
                    fontStyle = if (node.isItalicVar) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        is MathNode.Operator -> {
            val opDef = MathOperatorCatalog.lookup(node.lookupKey)
            if (tutorialMode && opDef != null && onOperatorClick != null) {
                Box(modifier = Modifier.padding(horizontal = 3.dp)) {
                    TappableOperatorBadge(
                        display = node.display,
                        fontSize = fontSize,
                        def = opDef,
                        onClick = onOperatorClick
                    )
                }
            } else {
                Text(
                    text = if (isUnaryOperator) node.display else " ${node.display} ",
                    color = textColor,
                    fontFamily = fontFamilyForMathText(node.display),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        is MathNode.Fraction -> {
            val childFont = (fontSize.value * 0.84f).sp
            val fracDef = MathOperatorCatalog.lookup("frac-line")
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 3.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RenderMathNode(
                        node = node.num,
                        fontSize = childFont,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
                val barModifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 22.dp)
                    .let { base ->
                        if (tutorialMode && fracDef != null && onOperatorClick != null) {
                            base
                                .clip(RoundedCornerShape(3.dp))
                                .clickable { onOperatorClick(fracDef) }
                                .padding(vertical = 4.dp)
                        } else {
                            base.padding(vertical = 2.dp)
                        }
                    }
                Box(modifier = barModifier) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (tutorialMode && fracDef != null) 2.2.dp else 1.5.dp)
                            .background(if (tutorialMode && fracDef != null) primaryColor else textColor)
                    )
                }
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RenderMathNode(
                        node = node.den,
                        fontSize = childFont,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
            }
        }

        is MathNode.Binom -> {
            val childFont = (fontSize.value * 0.84f).sp
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "(",
                    color = textColor,
                    fontFamily = IbmPlexMonoFontFamily,
                    fontSize = (fontSize.value * 1.45f).sp
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    RenderMathNode(node.top, childFont, tutorialMode, onOperatorClick)
                    RenderMathNode(node.bottom, childFont, tutorialMode, onOperatorClick)
                }
                Text(
                    text = ")",
                    color = textColor,
                    fontFamily = IbmPlexMonoFontFamily,
                    fontSize = (fontSize.value * 1.45f).sp
                )
            }
        }

        is MathNode.Sqrt -> {
            val sqrtDef = MathOperatorCatalog.lookup("sqrt")
            val isEmptyInner = (node.inner is MathNode.TextRun && node.inner.text.isBlank()) ||
                (node.inner is MathNode.Sequence && node.inner.items.isEmpty())
            val effectiveInner = if (isEmptyInner) MathNode.TextRun("□") else node.inner
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.index != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Top)
                            .padding(end = 1.dp, top = 1.dp)
                    ) {
                        RenderMathNode(
                            node = node.index,
                            fontSize = (fontSize.value * 0.62f).sp,
                            tutorialMode = tutorialMode,
                            onOperatorClick = onOperatorClick
                        )
                    }
                }
                if (tutorialMode && sqrtDef != null && onOperatorClick != null) {
                    TappableOperatorBadge(
                        display = "√",
                        fontSize = fontSize,
                        def = sqrtDef,
                        onClick = onOperatorClick
                    )
                } else {
                    Text(
                        text = "√",
                        color = textColor,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (fontSize.value * 1.15f).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .widthIn(min = 20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(if (tutorialMode) primaryColor else textColor)
                    )
                    Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                        RenderMathNode(
                            node = effectiveInner,
                            fontSize = fontSize,
                            tutorialMode = tutorialMode,
                            onOperatorClick = onOperatorClick
                        )
                    }
                }
            }
        }

        is MathNode.Power -> {
            val expFont = (fontSize.value * 0.7f).sp
            val powDef = MathOperatorCatalog.lookup("^")
            Row(verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.padding(top = 2.dp)) {
                    RenderMathNode(
                        node = node.base,
                        fontSize = fontSize,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
                val expModifier = if (tutorialMode && powDef != null && onOperatorClick != null) {
                    Modifier
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(extraColors.operatorHighlightBg)
                        .clickable { onOperatorClick(powDef) }
                        .padding(horizontal = 3.dp)
                } else {
                    Modifier.padding(bottom = 6.dp)
                }
                Box(modifier = expModifier) {
                    RenderMathNode(
                        node = node.exponent,
                        fontSize = expFont,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
            }
        }

        is MathNode.Subscript -> {
            val subFont = (fontSize.value * 0.7f).sp
            Row(verticalAlignment = Alignment.Bottom) {
                Box(modifier = Modifier.padding(bottom = 2.dp)) {
                    RenderMathNode(
                        node = node.base,
                        fontSize = fontSize,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
                Box(modifier = Modifier.padding(top = 6.dp)) {
                    RenderMathNode(
                        node = node.sub,
                        fontSize = subFont,
                        tutorialMode = tutorialMode,
                        onOperatorClick = onOperatorClick
                    )
                }
            }
        }

        is MathNode.Boxed -> {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.5.dp, primaryColor)
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    RenderMathNode(node.inner, fontSize, tutorialMode, onOperatorClick)
                }
            }
        }

        is MathNode.OverAccent -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(IntrinsicSize.Max)
            ) {
                if (node.accent == "overline") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(textColor)
                    )
                } else {
                    Text(
                        text = node.accent,
                        color = textColor,
                        fontFamily = IbmPlexMonoFontFamily,
                        fontSize = (fontSize.value * 0.65f).sp
                    )
                }
                RenderMathNode(node.base, fontSize, tutorialMode, onOperatorClick)
            }
        }

        is MathNode.Cases -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "{",
                    color = primaryColor,
                    fontFamily = IbmPlexMonoFontFamily,
                    fontSize = (fontSize.value * (1.2f + 0.4f * node.rows.size.coerceAtMost(4))).sp,
                    fontWeight = FontWeight.Light
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    node.rows.forEach { rowNode ->
                        RenderMathNode(rowNode, fontSize, tutorialMode, onOperatorClick)
                    }
                }
            }
        }

        is MathNode.Matrix -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .border(
                        width = 0.dp,
                        color = Color.Transparent
                    )
            ) {
                Text(
                    text = node.leftDelim,
                    color = textColor,
                    fontFamily = IbmPlexMonoFontFamily,
                    fontSize = (fontSize.value * (1.15f + 0.38f * node.rows.size.coerceAtMost(4))).sp,
                    fontWeight = FontWeight.Light
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    node.rows.forEach { rowCells ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowCells.forEach { cell ->
                                RenderMathNode(cell, fontSize, tutorialMode, onOperatorClick)
                            }
                        }
                    }
                }
                Text(
                    text = node.rightDelim,
                    color = textColor,
                    fontFamily = IbmPlexMonoFontFamily,
                    fontSize = (fontSize.value * (1.15f + 0.38f * node.rows.size.coerceAtMost(4))).sp,
                    fontWeight = FontWeight.Light
                )
            }
        }

        is MathNode.Space -> {
            Spacer(modifier = Modifier.width(if (node.wide) 18.dp else 10.dp))
        }
    }
}

@Composable
private fun TappableOperatorBadge(
    display: String,
    fontSize: TextUnit,
    def: MathOperatorDef,
    onClick: (MathOperatorDef) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val bg = LocalMathStepColors.current.operatorHighlightBg
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .clickable { onClick(def) }
            .drawBehind {
                val strokeWidth = 1.5.dp.toPx()
                val y = size.height - strokeWidth / 2f
                drawLine(
                    color = primary,
                    start = Offset(2f, y),
                    end = Offset(size.width - 2f, y),
                    strokeWidth = strokeWidth,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                )
            }
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = display,
            color = primary,
            fontFamily = fontFamilyForMathText(display),
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private val REGEX_INLINE_DOLLAR = Regex("""(?<!\\)\$""")
private val REGEX_LATEX_LINEBREAK = Regex("""\\\\+""")
private val REGEX_SIMPLE_FRAC = Regex("""\\(?:d|t)?frac\{([^{}]+)\}\{([^{}]+)\}""")
private val REGEX_SIMPLE_SQRT = Regex("""\\sqrt\{([^{}]+)\}""")
private val REGEX_SIMPLE_CMD = Regex("""\\(?:text|mathrm|mathbf|operatorname)\{([^{}]+)\}""")

fun normalizeLatexForDisplay(rawLatex: String): String {
    var s = rawLatex.trim()
    if (s.isEmpty()) return ""

    // Remove enclosing Markdown backticks or LaTeX math delimiters
    s = s.removeSurrounding("```latex", "```")
        .removeSurrounding("```", "```")
        .trim()
    if ((s.startsWith("$$") && s.endsWith("$$") && s.length >= 4)) {
        s = s.substring(2, s.length - 2).trim()
    } else if (s.startsWith("$") && s.endsWith("$") && s.length >= 2 && s.count { it == '$' } == 2) {
        s = s.substring(1, s.length - 1).trim()
    } else if (s.startsWith("\\[") && s.endsWith("\\]") && s.length >= 4) {
        s = s.substring(2, s.length - 2).trim()
    } else if (s.startsWith("\\(") && s.endsWith("\\)") && s.length >= 4) {
        s = s.substring(2, s.length - 2).trim()
    }

    // Strip any inline $ delimiters Gemini might leave inside mathLatex strings
    s = s.replace("$$", " ")
        .replace(REGEX_INLINE_DOLLAR, "")
        .replace("\\(", "")
        .replace("\\)", "")
        .replace("\\[", "")
        .replace("\\]", "")

    // Strip sizing commands and invisible delimiters
    s = s.replace("\\left.", "")
        .replace("\\right.", "")
        .replace("\\left", "")
        .replace("\\right", "")
        .replace("\\bigl", "")
        .replace("\\bigr", "")
        .replace("\\Bigl", "")
        .replace("\\Bigr", "")
        .replace("\\displaystyle", "")
        .replace("\\textstyle", "")
        .replace("\\limits", "")
    return s.trim()
}

private fun parseLatexLines(rawLatex: String): List<MathNode> {
    val cleaned = normalizeLatexForDisplay(rawLatex)
    if (cleaned.isEmpty()) return emptyList()

    // If the entire string contains a top-level \begin{cases}...\end{cases} or matrix or aligned block,
    // let LatexParser parse environments intact across '\\' linebreaks!
    if (cleaned.contains("\\begin{")) {
        return listOf(LatexParser(cleaned).parseSequence())
    }

    val rawLines = cleaned.split(REGEX_LATEX_LINEBREAK)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    return rawLines.map { LatexParser(it).parseSequence() }
}

private class LatexParser(private val src: String) {
    private var i = 0

    fun parseSequence(stopChar: Char? = null, stopToken: String? = null): MathNode {
        val items = mutableListOf<MathNode>()
        while (i < src.length) {
            if (stopToken != null && src.startsWith(stopToken, i)) {
                i += stopToken.length
                break
            }
            val ch = src[i]
            if (stopChar != null && ch == stopChar) {
                i++
                break
            }
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (ch == '&') {
                i++
                items.add(MathNode.Space(false))
                continue
            }
            val atom = parseAtom()
            if (atom != null) {
                items.add(applyScripts(atom))
            }
        }
        return when (items.size) {
            0 -> MathNode.TextRun("")
            1 -> items[0]
            else -> MathNode.Sequence(items)
        }
    }

    private fun applyScripts(base: MathNode): MathNode {
        var current = base
        while (i < src.length) {
            while (i < src.length && src[i].isWhitespace()) i++
            if (i >= src.length) break
            when (src[i]) {
                '^' -> {
                    i++
                    val exp = parseGroupOrSingle() ?: MathNode.TextRun("")
                    current = MathNode.Power(current, exp)
                }
                '_' -> {
                    i++
                    val sub = parseGroupOrSingle() ?: MathNode.TextRun("")
                    current = MathNode.Subscript(current, sub)
                }
                else -> break
            }
        }
        return current
    }

    private fun parseGroupOrSingle(): MathNode? {
        while (i < src.length && src[i].isWhitespace()) i++
        if (i >= src.length) return null
        return if (src[i] == '{') {
            i++
            parseSequence(stopChar = '}')
        } else {
            parseAtom()
        }
    }

    private fun parseBracketOptionalRaw(): String? {
        val saved = i
        while (i < src.length && src[i].isWhitespace()) i++
        if (i >= src.length || src[i] != '[') {
            i = saved
            return null
        }
        i++
        val start = i
        var depth = 1
        while (i < src.length && depth > 0) {
            if (src[i] == '[') depth++
            else if (src[i] == ']') depth--
            if (depth > 0) i++
        }
        val content = src.substring(start, i)
        if (i < src.length && src[i] == ']') i++
        return content
    }

    private fun parseAtom(): MathNode? {
        if (i >= src.length) return null
        val ch = src[i]
        return when {
            ch == '{' -> {
                i++
                parseSequence(stopChar = '}')
            }
            ch == '\\' -> parseCommand()
            ch == '+' -> {
                i++
                MathNode.Operator("+", "+")
            }
            ch == '-' || ch == '−' -> {
                i++
                MathNode.Operator("−", "-")
            }
            ch == '*' || ch == '×' || ch == '·' -> {
                i++
                MathNode.Operator("×", "*")
            }
            ch == '÷' -> {
                i++
                MathNode.Operator("÷", "/")
            }
            ch == '=' -> {
                i++
                MathNode.Operator("=", "=")
            }
            ch == '<' -> {
                i++
                if (i < src.length && src[i] == '=') {
                    i++
                    MathNode.Operator("≤", "<=")
                } else {
                    MathNode.Operator("<", "<")
                }
            }
            ch == '>' -> {
                i++
                if (i < src.length && src[i] == '=') {
                    i++
                    MathNode.Operator("≥", ">=")
                } else {
                    MathNode.Operator(">", ">")
                }
            }
            ch == '±' -> {
                i++
                MathNode.Operator("±", "±")
            }
            ch == 'Δ' -> {
                i++
                MathNode.Operator("Δ", "Δ")
            }
            ch == '≤' -> {
                i++
                MathNode.Operator("≤", "<=")
            }
            ch == '≥' -> {
                i++
                MathNode.Operator("≥", ">=")
            }
            ch == '≠' -> {
                i++
                MathNode.Operator("≠", "!=")
            }
            ch == '⇒' -> {
                i++
                MathNode.Operator("⇒", "⇒")
            }
            ch == '√' || ch == '∛' -> {
                val isCube = ch == '∛'
                val idxNode = if (isCube) MathNode.TextRun("3") else null
                i++
                while (i < src.length && src[i].isWhitespace()) i++
                if (i < src.length && src[i] == '(') {
                    i++
                    val inner = parseSequence(stopChar = ')')
                    val isEmpty = (inner is MathNode.Sequence && inner.items.isEmpty()) ||
                        (inner is MathNode.TextRun && inner.text.isBlank())
                    MathNode.Sqrt(if (isEmpty) MathNode.TextRun("□") else inner, index = idxNode)
                } else if (i < src.length && (src[i].isDigit() || src[i].isLetter())) {
                    val start = i
                    while (i < src.length && (src[i].isDigit() || src[i] == '.')) i++
                    if (i == start && src[i].isLetter()) i++
                    MathNode.Sqrt(MathNode.TextRun(src.substring(start, i)), index = idxNode)
                } else {
                    MathNode.Sqrt(MathNode.TextRun("□"), index = idxNode)
                }
            }
            ch.isDigit() -> {
                val start = i
                while (i < src.length && (src[i].isDigit() || src[i] == '.')) i++
                MathNode.TextRun(src.substring(start, i))
            }
            ch.isLetter() -> {
                val start = i
                while (i < src.length && src[i].isLetter()) i++
                val word = src.substring(start, i)
                when (word) {
                    "sin", "cos", "tan", "cot", "sec", "csc",
                    "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
                    "ln", "log", "exp", "abs", "lim", "max", "min", "det" ->
                        MathNode.TextRun(word, isItalicVar = false)
                    "MCD", "MCM" -> MathNode.TextRun(word, isItalicVar = false)
                    "pi" -> MathNode.TextRun("π", isItalicVar = false)
                    else -> MathNode.TextRun(word, isItalicVar = word.length == 1)
                }
            }
            else -> {
                i++
                MathNode.TextRun(ch.toString())
            }
        }
    }

    private fun parseCommand(): MathNode {
        i++ // skip '\'
        if (i >= src.length) return MathNode.TextRun("")
        if (!src[i].isLetter()) {
            val sym = src[i++]
            return when (sym) {
                ',', ';', ':', '!' -> MathNode.Space(false)
                ' ' -> MathNode.TextRun(" ")
                '{', '}', '%', '$', '&', '_', '#' -> MathNode.TextRun(sym.toString())
                '|' -> MathNode.TextRun("‖")
                '\\' -> MathNode.Space(true)
                else -> MathNode.TextRun(sym.toString())
            }
        }
        val start = i
        while (i < src.length && src[i].isLetter()) i++
        val cmd = src.substring(start, i)
        // Skip optional '*' after commands like \begin{align*} or \operatorname*
        if (i < src.length && src[i] == '*') i++

        return when (cmd) {
            "frac", "dfrac", "tfrac", "cfrac" -> {
                val num = parseGroupOrSingle() ?: MathNode.TextRun("")
                val den = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.Fraction(num, den)
            }
            "binom" -> {
                val top = parseGroupOrSingle() ?: MathNode.TextRun("")
                val bottom = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.Binom(top, bottom)
            }
            "sqrt" -> {
                val optIdx = parseBracketOptionalRaw()?.let { LatexParser(it).parseSequence() }
                val rawInner = parseGroupOrSingle() ?: MathNode.TextRun("□")
                val isEmpty = (rawInner is MathNode.Sequence && rawInner.items.isEmpty()) ||
                    (rawInner is MathNode.TextRun && rawInner.text.isBlank())
                MathNode.Sqrt(inner = if (isEmpty) MathNode.TextRun("□") else rawInner, index = optIdx)
            }
            "boxed" -> {
                val inner = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.Boxed(inner)
            }
            "overline" -> {
                val inner = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.OverAccent(inner, "overline")
            }
            "bar" -> {
                val inner = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.OverAccent(inner, "¯")
            }
            "vec" -> {
                val inner = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.OverAccent(inner, "→")
            }
            "hat" -> {
                val inner = parseGroupOrSingle() ?: MathNode.TextRun("")
                MathNode.OverAccent(inner, "^")
            }
            "cancel" -> parseGroupOrSingle() ?: MathNode.TextRun("")
            "color", "textcolor" -> {
                extractBracedRaw() // discard color name
                parseGroupOrSingle() ?: MathNode.TextRun("")
            }
            "mathbb" -> {
                val ch = extractBracedRaw().trim()
                val mapped = when (ch) {
                    "R" -> "ℝ"
                    "N" -> "ℕ"
                    "Z" -> "ℤ"
                    "Q" -> "ℚ"
                    "C" -> "ℂ"
                    else -> ch
                }
                MathNode.TextRun(mapped)
            }
            "text", "textrm", "textbf", "textit", "mathrm", "mathbf", "mathsf", "mathcal", "operatorname", "emph" -> {
                val innerText = extractBracedRaw()
                MathNode.TextRun(innerText)
            }
            "begin" -> parseEnvironment()
            "cdot", "times", "ast" -> MathNode.Operator("×", "*")
            "div" -> MathNode.Operator("÷", "/")
            "pm" -> MathNode.Operator("±", "±")
            "mp" -> MathNode.Operator("∓", "±")
            "le", "leq" -> MathNode.Operator("≤", "<=")
            "ge", "geq" -> MathNode.Operator("≥", ">=")
            "neq", "ne" -> MathNode.Operator("≠", "!=")
            "approx" -> MathNode.Operator("≈", "approx")
            "equiv" -> MathNode.Operator("≡", "=")
            "sim", "simeq", "cong" -> MathNode.Operator("≅", "=")
            "propto" -> MathNode.Operator("∝", "=")
            "implies", "Rightarrow" -> MathNode.Operator("⇒", "⇒")
            "to", "rightarrow" -> MathNode.Operator("→", "⇒")
            "leftarrow" -> MathNode.Operator("←", "⇒")
            "leftrightarrow", "Leftrightarrow", "iff" -> MathNode.Operator("⇔", "⇒")
            "in" -> MathNode.Operator("∈", "in")
            "notin" -> MathNode.Operator("∉", "in")
            "subset" -> MathNode.Operator("⊂", "subset")
            "subseteq" -> MathNode.Operator("⊆", "subset")
            "cup" -> MathNode.Operator("∪", "cup")
            "cap" -> MathNode.Operator("∩", "cap")
            "forall" -> MathNode.TextRun("∀")
            "exists" -> MathNode.TextRun("∃")
            "therefore" -> MathNode.TextRun("∴")
            "because" -> MathNode.TextRun("∵")
            "perp" -> MathNode.TextRun("⊥")
            "parallel" -> MathNode.TextRun("∥")
            "angle" -> MathNode.TextRun("∠")
            "circ", "degree" -> MathNode.TextRun("°")
            "infty" -> MathNode.TextRun("∞")
            "emptyset", "varnothing" -> MathNode.TextRun("∅")
            "partial" -> MathNode.TextRun("∂")
            "nabla" -> MathNode.TextRun("∇")
            "sum" -> MathNode.TextRun("∑")
            "prod" -> MathNode.TextRun("∏")
            "int" -> MathNode.TextRun("∫")
            "oint" -> MathNode.TextRun("∮")
            "ldots", "cdots", "dots" -> MathNode.TextRun("…")
            "quad" -> MathNode.Space(false)
            "qquad" -> MathNode.Space(true)
            "hspace" -> {
                extractBracedRaw()
                MathNode.Space(false)
            }
            // Greek lowercase
            "alpha" -> MathNode.TextRun("α")
            "beta" -> MathNode.TextRun("β")
            "gamma" -> MathNode.TextRun("γ")
            "delta" -> MathNode.TextRun("δ")
            "epsilon", "varepsilon" -> MathNode.TextRun("ε")
            "zeta" -> MathNode.TextRun("ζ")
            "eta" -> MathNode.TextRun("η")
            "theta", "vartheta" -> MathNode.TextRun("θ")
            "iota" -> MathNode.TextRun("ι")
            "kappa" -> MathNode.TextRun("κ")
            "lambda" -> MathNode.TextRun("λ")
            "mu" -> MathNode.TextRun("μ")
            "nu" -> MathNode.TextRun("ν")
            "xi" -> MathNode.TextRun("ξ")
            "pi", "varpi" -> MathNode.TextRun("π")
            "rho", "varrho" -> MathNode.TextRun("ρ")
            "sigma", "varsigma" -> MathNode.TextRun("σ")
            "tau" -> MathNode.TextRun("τ")
            "upsilon" -> MathNode.TextRun("υ")
            "phi", "varphi" -> MathNode.TextRun("φ")
            "chi" -> MathNode.TextRun("χ")
            "psi" -> MathNode.TextRun("ψ")
            "omega" -> MathNode.TextRun("ω")
            // Greek uppercase
            "Gamma" -> MathNode.TextRun("Γ")
            "Delta" -> MathNode.Operator("Δ", "Δ")
            "Theta" -> MathNode.TextRun("Θ")
            "Lambda" -> MathNode.TextRun("Λ")
            "Xi" -> MathNode.TextRun("Ξ")
            "Pi" -> MathNode.TextRun("Π")
            "Sigma" -> MathNode.TextRun("Σ")
            "Phi" -> MathNode.TextRun("Φ")
            "Psi" -> MathNode.TextRun("Ψ")
            "Omega" -> MathNode.TextRun("Ω")
            // Standard math function names
            "sin", "cos", "tan", "cot", "sec", "csc",
            "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
            "ln", "log", "exp", "lim", "max", "min", "sup", "inf", "det", "gcd", "lcm", "mod", "pmod" ->
                MathNode.TextRun(cmd)
            "langle" -> MathNode.TextRun("⟨")
            "rangle" -> MathNode.TextRun("⟩")
            "lfloor" -> MathNode.TextRun("⌊")
            "rfloor" -> MathNode.TextRun("⌋")
            "lceil" -> MathNode.TextRun("⌈")
            "rceil" -> MathNode.TextRun("⌉")
            else -> MathNode.TextRun(cmd)
        }
    }

    private fun parseEnvironment(): MathNode {
        val envName = extractBracedRaw().trim()
        if (envName == "array") {
            extractBracedRaw() // discard column alignment spec like {cc}
        }
        val endMarker = "\\end{$envName}"
        val endIdx = src.indexOf(endMarker, i)
        val body = if (endIdx >= i) {
            val raw = src.substring(i, endIdx)
            i = endIdx + endMarker.length
            raw
        } else {
            val raw = src.substring(i)
            i = src.length
            raw
        }

        val rawRows = body.split(REGEX_LATEX_LINEBREAK).map { it.trim() }.filter { it.isNotEmpty() }
        return when (envName) {
            "cases" -> {
                val rows = rawRows.map { row ->
                    val cleanedRow = row.replace("&", " ")
                    LatexParser(cleanedRow).parseSequence()
                }
                MathNode.Cases(rows)
            }
            "pmatrix", "bmatrix", "vmatrix", "matrix" -> {
                val rows = rawRows.map { row ->
                    row.split("&").map { cell -> LatexParser(cell.trim()).parseSequence() }
                }
                val (lDelim, rDelim) = when (envName) {
                    "bmatrix" -> "[" to "]"
                    "vmatrix" -> "|" to "|"
                    "matrix" -> "" to ""
                    else -> "(" to ")"
                }
                MathNode.Matrix(rows, lDelim, rDelim)
            }
            else -> {
                // aligned, align, align*, gather, array -> render each line cleanly stacked
                val rows = rawRows.map { row ->
                    LatexParser(row.replace("&", " ")).parseSequence()
                }
                if (rows.size == 1) rows[0] else MathNode.Cases(rows).let {
                    // Use stacked matrix without delimiters for aligned equations
                    MathNode.Matrix(rows.map { listOf(it) }, "", "")
                }
            }
        }
    }

    private fun extractBracedRaw(): String {
        while (i < src.length && src[i].isWhitespace()) i++
        if (i >= src.length || src[i] != '{') return ""
        i++
        val start = i
        var depth = 1
        while (i < src.length && depth > 0) {
            if (src[i] == '{') depth++
            else if (src[i] == '}') depth--
            if (depth > 0) i++
        }
        val content = src.substring(start, i)
        if (i < src.length && src[i] == '}') i++
        return content
    }
}

/**
 * Formats prose strings that may include inline LaTeX ($...$, \(...\), \frac{}{}, \sqrt{}, ^{}, _{})
 * and Markdown bold (**...**) or inline code (`...`) into a clean AnnotatedString.
 */
fun buildInlineMathAnnotatedString(
    raw: String,
    mathHighlightColor: Color = Color.Unspecified
): AnnotatedString {
    if (raw.isBlank()) return AnnotatedString("")

    return buildAnnotatedString {
        var idx = 0
        while (idx < raw.length) {
            // 1. Display/inline dollar math: $$...$$ or $...$
            if (raw.startsWith("$$", idx)) {
                val end = raw.indexOf("$$", idx + 2)
                if (end > idx + 2) {
                    appendInlineLatexSpan(raw.substring(idx + 2, end), mathHighlightColor)
                    idx = end + 2
                    continue
                }
            }
            if (raw[idx] == '$' && (idx == 0 || raw[idx - 1] != '\\')) {
                val end = raw.indexOf('$', idx + 1)
                if (end > idx + 1) {
                    appendInlineLatexSpan(raw.substring(idx + 1, end), mathHighlightColor)
                    idx = end + 1
                    continue
                }
            }
            // 2. \( ... \) or \[ ... \]
            if (raw.startsWith("\\(", idx)) {
                val end = raw.indexOf("\\)", idx + 2)
                if (end > idx + 2) {
                    appendInlineLatexSpan(raw.substring(idx + 2, end), mathHighlightColor)
                    idx = end + 2
                    continue
                }
            }
            if (raw.startsWith("\\[", idx)) {
                val end = raw.indexOf("\\]", idx + 2)
                if (end > idx + 2) {
                    appendInlineLatexSpan(raw.substring(idx + 2, end), mathHighlightColor)
                    idx = end + 2
                    continue
                }
            }
            // 3. Markdown **bold**
            if (raw.startsWith("**", idx)) {
                val end = raw.indexOf("**", idx + 2)
                if (end > idx + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(convertSimpleLatexTokens(raw.substring(idx + 2, end)))
                    }
                    idx = end + 2
                    continue
                }
            }
            // 4. Markdown `code`
            if (raw[idx] == '`') {
                val end = raw.indexOf('`', idx + 1)
                if (end > idx + 1) {
                    appendInlineLatexSpan(raw.substring(idx + 1, end), mathHighlightColor)
                    idx = end + 1
                    continue
                }
            }
            // 5. Bare LaTeX command or power outside $...$ (e.g. \frac{1}{2} or 7^{2})
            if (raw[idx] == '\\') {
                val nextSpace = raw.indexOf(' ', idx).let { if (it == -1) raw.length else it }
                val chunk = raw.substring(idx, nextSpace)
                appendInlineLatexSpan(chunk, Color.Unspecified)
                idx = nextSpace
                continue
            }
            if (raw[idx] == '^' && idx + 1 < raw.length) {
                idx++
                val exp = if (raw[idx] == '{') {
                    val close = raw.indexOf('}', idx + 1)
                    if (close > idx) {
                        val inner = raw.substring(idx + 1, close)
                        idx = close + 1
                        inner
                    } else {
                        raw[idx++].toString()
                    }
                } else {
                    raw[idx++].toString()
                }
                withStyle(
                    SpanStyle(
                        baselineShift = BaselineShift.Superscript,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(convertSimpleLatexTokens(exp))
                }
                continue
            }

            append(raw[idx])
            idx++
        }
    }
}

private fun AnnotatedString.Builder.appendInlineLatexSpan(
    latexChunk: String,
    highlightColor: Color
) {
    val converted = convertSimpleLatexTokens(latexChunk.trim())
    val style = SpanStyle(
        fontFamily = IbmPlexMonoFontFamily,
        fontWeight = FontWeight.Medium,
        color = highlightColor
    )
    withStyle(style) {
        var k = 0
        while (k < converted.length) {
            if (converted[k] == '^' && k + 1 < converted.length) {
                k++
                val exp = if (converted[k] == '{') {
                    val close = converted.indexOf('}', k + 1)
                    if (close > k) {
                        val sub = converted.substring(k + 1, close)
                        k = close + 1
                        sub
                    } else converted[k++].toString()
                } else converted[k++].toString()
                withStyle(
                    SpanStyle(
                        baselineShift = BaselineShift.Superscript,
                        fontSize = 10.sp
                    )
                ) {
                    append(exp)
                }
            } else if (converted[k] == '_' && k + 1 < converted.length) {
                k++
                val sub = if (converted[k] == '{') {
                    val close = converted.indexOf('}', k + 1)
                    if (close > k) {
                        val s = converted.substring(k + 1, close)
                        k = close + 1
                        s
                    } else converted[k++].toString()
                } else converted[k++].toString()
                withStyle(
                    SpanStyle(
                        baselineShift = BaselineShift.Subscript,
                        fontSize = 10.sp
                    )
                ) {
                    append(sub)
                }
            } else {
                append(converted[k])
                k++
            }
        }
    }
}

private fun convertSimpleLatexTokens(input: String): String {
    var s = input
    // Convert \frac{a}{b} -> (a/b) or a/b
    repeat(3) {
        s = s.replace(REGEX_SIMPLE_FRAC) { m -> "${m.groupValues[1]}/${m.groupValues[2]}" }
    }
    s = s.replace(REGEX_SIMPLE_SQRT) { m -> "√(${m.groupValues[1]})" }
    s = s.replace(REGEX_SIMPLE_CMD) { m -> m.groupValues[1] }
    return s
        .replace("\\left", "")
        .replace("\\right", "")
        .replace("\\times", "×")
        .replace("\\cdot", "×")
        .replace("\\div", "÷")
        .replace("\\pm", "±")
        .replace("\\le", "≤")
        .replace("\\leq", "≤")
        .replace("\\ge", "≥")
        .replace("\\geq", "≥")
        .replace("\\neq", "≠")
        .replace("\\ne", "≠")
        .replace("\\approx", "≈")
        .replace("\\implies", "⇒")
        .replace("\\Rightarrow", "⇒")
        .replace("\\to", "→")
        .replace("\\rightarrow", "→")
        .replace("\\infty", "∞")
        .replace("\\Delta", "Δ")
        .replace("\\pi", "π")
        .replace("\\theta", "θ")
        .replace("\\alpha", "α")
        .replace("\\beta", "β")
        .replace("\\gamma", "γ")
        .replace("\\lambda", "λ")
        .replace("\\circ", "°")
        .replace("\\%", "%")
        .replace("\\quad", " ")
        .replace("\\,", " ")
}
