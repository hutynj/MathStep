package com.example.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.MathSolution
import com.example.model.MathStep
import com.example.ui.components.normalizeLatexForDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object SolutionExporter {

    private const val PAGE_WIDTH_PT = 595
    private const val PAGE_HEIGHT_PT = 842
    private const val IMAGE_WIDTH_PX = 1080
    private const val MAX_IMAGE_HEIGHT_PX = 12_000

    private val SUPERSCRIPT_MAP = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ'
    )

    private val SUBSCRIPT_MAP = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
    )
    private val REGEX_BRACES = Regex("""[{}]""")
    private val REGEX_MULTI_SPACES = Regex("""[ \t]{2,}""")

    /**
     * Converts LaTeX math strings into clean, human-readable Unicode mathematical notation
     * suitable for Android Canvas/PDF rendering and plain-text sharing.
     */
    fun formatLatexForExport(rawLatex: String): String {
        if (rawLatex.isBlank()) return ""
        var s = normalizeLatexForDisplay(rawLatex)
        s = convertBalancedCommandArgs(s, "\\text") { it }
        s = convertBalancedCommandArgs(s, "\\textrm") { it }
        s = convertBalancedCommandArgs(s, "\\textbf") { it }
        s = convertBalancedCommandArgs(s, "\\mathrm") { it }
        s = convertBalancedCommandArgs(s, "\\operatorname") { it }
        s = convertBalancedCommandArgs(s, "\\boxed") { "[$it]" }
        s = convertFractionsForExport(s)
        s = convertRootsForExport(s)
        s = convertExponentsAndSubscriptsForExport(s)

        s = s
            .replace("\\times", "×")
            .replace("\\cdot", "×")
            .replace("\\div", "÷")
            .replace("\\pm", "±")
            .replace("\\mp", "∓")
            .replace("\\leq", "≤")
            .replace("\\le", "≤")
            .replace("\\geq", "≥")
            .replace("\\ge", "≥")
            .replace("\\neq", "≠")
            .replace("\\ne", "≠")
            .replace("\\approx", "≈")
            .replace("\\implies", "⇒")
            .replace("\\Rightarrow", "⇒")
            .replace("\\rightarrow", "→")
            .replace("\\to", "→")
            .replace("\\pi", "π")
            .replace("\\infty", "∞")
            .replace("\\square", "□")
            .replace("\\Delta", "Δ")
            .replace("\\theta", "θ")
            .replace("\\alpha", "α")
            .replace("\\beta", "β")
            .replace("\\gamma", "γ")
            .replace("\\ln", "ln")
            .replace("\\log", "log")
            .replace("\\sin", "sin")
            .replace("\\cos", "cos")
            .replace("\\tan", "tan")
            .replace("\\qquad", "   ")
            .replace("\\quad", "  ")
            .replace("\\\\", "\n")
            .replace(REGEX_BRACES, "")
            .replace(REGEX_MULTI_SPACES, " ")
            .trim()
        return s
    }

    private fun convertBalancedCommandArgs(
        input: String,
        command: String,
        transform: (String) -> String
    ): String {
        if (!input.contains(command)) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            if (input.startsWith(command, i)) {
                var p = i + command.length
                while (p < input.length && input[p].isWhitespace()) p++
                val group = extractBraceGroup(input, p)
                if (group != null) {
                    val inner = convertBalancedCommandArgs(group.first, command, transform)
                    sb.append(transform(inner))
                    i = group.second
                    continue
                }
            }
            sb.append(input[i])
            i++
        }
        return sb.toString()
    }

    private fun convertFractionsForExport(input: String): String {
        var s = input
            .replace("\\dfrac", "\\frac")
            .replace("\\tfrac", "\\frac")
            .replace("\\cfrac", "\\frac")
        if (!s.contains("\\frac")) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s.startsWith("\\frac", i)) {
                var p = i + 5
                while (p < s.length && s[p].isWhitespace()) p++
                val num = extractBraceGroup(s, p)
                if (num != null) {
                    var q = num.second
                    while (q < s.length && s[q].isWhitespace()) q++
                    val den = extractBraceGroup(s, q)
                    if (den != null) {
                        val n = convertFractionsForExport(num.first.trim())
                        val d = convertFractionsForExport(den.first.trim())
                        val simpleN = n.all { it.isLetterOrDigit() }
                        val simpleD = d.all { it.isLetterOrDigit() }
                        val nOut = if (simpleN) n else "($n)"
                        val dOut = if (simpleD) d else "($d)"
                        sb.append("$nOut/$dOut")
                        i = den.second
                        continue
                    }
                }
            }
            sb.append(s[i])
            i++
        }
        return sb.toString()
    }

    private fun convertRootsForExport(input: String): String {
        if (!input.contains("\\sqrt")) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            if (input.startsWith("\\sqrt", i)) {
                var p = i + 5
                while (p < input.length && input[p].isWhitespace()) p++
                var idx: String? = null
                if (p < input.length && input[p] == '[') {
                    val close = input.indexOf(']', p + 1)
                    if (close > p) {
                        idx = input.substring(p + 1, close).trim()
                        p = close + 1
                        while (p < input.length && input[p].isWhitespace()) p++
                    }
                }
                val group = extractBraceGroup(input, p)
                if (group != null) {
                    val inner = convertRootsForExport(group.first.trim())
                    val prefix = when (idx) {
                        null, "", "2" -> "√"
                        "3" -> "∛"
                        else -> "${toUnicodeSup(idx)}√"
                    }
                    sb.append("$prefix($inner)")
                    i = group.second
                    continue
                }
            }
            sb.append(input[i])
            i++
        }
        return sb.toString()
    }

    private fun convertExponentsAndSubscriptsForExport(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '^' || ch == '_') {
                val isSup = ch == '^'
                val nextIdx = i + 1
                if (nextIdx < input.length && input[nextIdx] == '{') {
                    val group = extractBraceGroup(input, nextIdx)
                    if (group != null) {
                        val inner = group.first.trim()
                        if (isSup) {
                            sb.append(toUnicodeSup(inner))
                        } else {
                            sb.append(toUnicodeSub(inner))
                        }
                        i = group.second
                        continue
                    }
                } else if (nextIdx < input.length && isSup && input[nextIdx].isDigit()) {
                    var k = nextIdx
                    while (k < input.length && input[k].isDigit()) k++
                    sb.append(toUnicodeSup(input.substring(nextIdx, k)))
                    i = k
                    continue
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun toUnicodeSup(raw: String): String {
        if (raw.isNotEmpty() && raw.all { it in SUPERSCRIPT_MAP }) {
            return raw.map { SUPERSCRIPT_MAP.getValue(it) }.joinToString("")
        }
        return "^($raw)"
    }

    private fun toUnicodeSub(raw: String): String {
        if (raw.isNotEmpty() && raw.all { it in SUBSCRIPT_MAP }) {
            return raw.map { SUBSCRIPT_MAP.getValue(it) }.joinToString("")
        }
        return "_$raw"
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

    private data class ExportTypography(
        val brandPaint: TextPaint,
        val topicPaint: TextPaint,
        val titlePaint: TextPaint,
        val sectionLabelPaint: TextPaint,
        val stepNumPaint: TextPaint,
        val stepTitlePaint: TextPaint,
        val rulePaint: TextPaint,
        val bodyPaint: TextPaint,
        val mathPaint: TextPaint,
        val notePaint: TextPaint,
        val resultLabelPaint: TextPaint,
        val resultMathPaint: TextPaint,
        val approxPaint: TextPaint,
        val footerPaint: TextPaint,
        val cardFillPaint: Paint,
        val cardBorderPaint: Paint,
        val badgeFillPaint: Paint,
        val mathFillPaint: Paint,
        val brandBgPaint: Paint,
        val emeraldFillPaint: Paint,
        val emeraldBorderPaint: Paint,
        val scratchRect: RectF
    )

    private fun createTypography(scale: Float): ExportTypography {
        val sansRegular = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val sansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val sansSemi = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val monoSemi = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

        fun tp(tf: Typeface, sizePt: Float, color: Int): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = sizePt * scale
            this.color = color
        }

        return ExportTypography(
            brandPaint = tp(sansBold, 11f, Color.WHITE),
            topicPaint = tp(sansSemi, 11f, Color.parseColor("#1D4ED8")),
            titlePaint = tp(sansBold, 18f, Color.parseColor("#0F172A")),
            sectionLabelPaint = tp(sansSemi, 10.5f, Color.parseColor("#475569")),
            stepNumPaint = tp(sansBold, 11f, Color.WHITE),
            stepTitlePaint = tp(sansBold, 13f, Color.parseColor("#0F172A")),
            rulePaint = tp(sansSemi, 10.5f, Color.parseColor("#2563EB")),
            bodyPaint = tp(sansRegular, 11.5f, Color.parseColor("#334155")),
            mathPaint = tp(monoSemi, 13f, Color.parseColor("#0F172A")),
            notePaint = tp(sansSemi, 10.5f, Color.parseColor("#047857")),
            resultLabelPaint = tp(sansBold, 11.5f, Color.parseColor("#065F46")),
            resultMathPaint = tp(monoSemi, 15.5f, Color.parseColor("#064E3B")),
            approxPaint = tp(sansRegular, 11f, Color.parseColor("#047857")),
            footerPaint = tp(sansRegular, 9.5f, Color.parseColor("#64748B")),
            cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            },
            cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1.2f * scale
            },
            badgeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2563EB")
                style = Paint.Style.FILL
            },
            mathFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F1F5F9")
                style = Paint.Style.FILL
            },
            brandBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                style = Paint.Style.FILL
            },
            emeraldFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#ECFDF5")
                style = Paint.Style.FILL
            },
            emeraldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * scale
            },
            scratchRect = RectF()
        )
    }

    private fun buildStaticLayout(text: CharSequence, paint: TextPaint, width: Int): StaticLayout {
        val safeW = width.coerceAtLeast(40)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun resolveResultSummaryLines(
        solution: MathSolution,
        preferSymbolicForm: Boolean
    ): List<Pair<String, String>> {
        val isOnlyPowers = preferSymbolicForm || solution.isOnlyPowersResult
        val fullNum = solution.fullNumberLatex ?: solution.exactResultLatex
        val powForm = solution.powerFormLatex
        return when {
            isOnlyPowers -> {
                val display = formatLatexForExport(powForm ?: solution.exactResultLatex)
                listOf("Solo potencias" to display)
            }
            !powForm.isNullOrBlank() && powForm != fullNum -> {
                listOf(
                    "Resultado numérico" to formatLatexForExport(fullNum),
                    (if (powForm.contains("^")) "Forma en potencia" else "Forma exacta") to formatLatexForExport(powForm)
                )
            }
            else -> {
                listOf("Resultado final exacto" to formatLatexForExport(solution.exactResultLatex))
            }
        }
    }

    private data class StepLayoutBlock(
        val step: MathStep,
        val titleLayout: StaticLayout,
        val ruleLayout: StaticLayout,
        val bodyLayout: StaticLayout,
        val mathLayout: StaticLayout,
        val noteLayout: StaticLayout?,
        val totalHeight: Float,
        val mathBoxHeight: Float
    )

    private fun measureStepBlock(
        step: MathStep,
        cardWidth: Float,
        pad: Float,
        badgeSize: Float,
        gap: Float,
        typo: ExportTypography
    ): StepLayoutBlock {
        val headerTextWidth = (cardWidth - pad * 2f - badgeSize - gap).toInt().coerceAtLeast(60)
        val innerWidth = (cardWidth - pad * 2f).toInt().coerceAtLeast(60)
        val mathInnerWidth = (innerWidth - pad * 1.4f).toInt().coerceAtLeast(60)

        val titleLayout = buildStaticLayout(step.title, typo.stepTitlePaint, headerTextWidth)
        val ruleLayout = buildStaticLayout(step.ruleApplied, typo.rulePaint, innerWidth)
        val bodyLayout = buildStaticLayout(formatLatexForExport(step.explanation), typo.bodyPaint, innerWidth)
        val mathLayout = buildStaticLayout(formatLatexForExport(step.mathLatex), typo.mathPaint, mathInnerWidth)
        val noteLayout = step.simplificationNote?.takeIf { it.isNotBlank() }?.let {
            buildStaticLayout("Simplificación: ${formatLatexForExport(it)}", typo.notePaint, innerWidth)
        }

        val headerHeight = maxOf(badgeSize, titleLayout.height.toFloat())
        val mathBoxHeight = mathLayout.height + pad * 1.0f
        var h = pad + headerHeight + gap * 0.7f +
            ruleLayout.height + gap * 0.5f +
            bodyLayout.height + gap * 0.8f +
            mathBoxHeight + pad
        if (noteLayout != null) {
            h += gap * 0.6f + noteLayout.height
        }
        return StepLayoutBlock(
            step = step,
            titleLayout = titleLayout,
            ruleLayout = ruleLayout,
            bodyLayout = bodyLayout,
            mathLayout = mathLayout,
            noteLayout = noteLayout,
            totalHeight = h,
            mathBoxHeight = mathBoxHeight
        )
    }

    private fun drawStepBlock(
        canvas: Canvas,
        block: StepLayoutBlock,
        left: Float,
        top: Float,
        cardWidth: Float,
        pad: Float,
        badgeSize: Float,
        gap: Float,
        scale: Float,
        typo: ExportTypography
    ) {
        val radius = 12f * scale
        val rect = typo.scratchRect
        rect.set(left, top, left + cardWidth, top + block.totalHeight)
        canvas.drawRoundRect(rect, radius, radius, typo.cardFillPaint)
        canvas.drawRoundRect(rect, radius, radius, typo.cardBorderPaint)

        val cx = left + pad + badgeSize / 2f
        val cy = top + pad + badgeSize / 2f
        canvas.drawCircle(cx, cy, badgeSize / 2f, typo.badgeFillPaint)
        val numText = block.step.stepNumber.toString()
        val numW = typo.stepNumPaint.measureText(numText)
        val fm = typo.stepNumPaint.fontMetrics
        val numBaseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(numText, cx - numW / 2f, numBaseline, typo.stepNumPaint)

        canvas.save()
        canvas.translate(left + pad + badgeSize + gap, top + pad)
        block.titleLayout.draw(canvas)
        canvas.restore()

        var y = top + pad + maxOf(badgeSize, block.titleLayout.height.toFloat()) + gap * 0.7f

        canvas.save()
        canvas.translate(left + pad, y)
        block.ruleLayout.draw(canvas)
        canvas.restore()
        y += block.ruleLayout.height + gap * 0.5f

        canvas.save()
        canvas.translate(left + pad, y)
        block.bodyLayout.draw(canvas)
        canvas.restore()
        y += block.bodyLayout.height + gap * 0.8f

        rect.set(left + pad, y, left + cardWidth - pad, y + block.mathBoxHeight)
        canvas.drawRoundRect(rect, 8f * scale, 8f * scale, typo.mathFillPaint)
        canvas.save()
        canvas.translate(left + pad + pad * 0.7f, y + pad * 0.5f)
        block.mathLayout.draw(canvas)
        canvas.restore()
        y += block.mathBoxHeight

        if (block.noteLayout != null) {
            y += gap * 0.6f
            canvas.save()
            canvas.translate(left + pad, y)
            block.noteLayout.draw(canvas)
            canvas.restore()
        }
    }

    suspend fun exportAsShareableImage(
        context: Context,
        solution: MathSolution,
        preferSymbolicForm: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val scale = IMAGE_WIDTH_PX.toFloat() / PAGE_WIDTH_PT.toFloat()
            val typo = createTypography(scale)
            val margin = 28f * scale
            val contentWidth = IMAGE_WIDTH_PX - margin * 2f
            val pad = 16f * scale
            val gap = 10f * scale
            val badgeSize = 24f * scale
            val innerWidth = (contentWidth - pad * 2f).toInt()

            val brandText = "MathStep"
            val brandBadgeH = 24f * scale
            val brandBadgeW = typo.brandPaint.measureText(brandText) + 24f * scale
            val topicLayout = buildStaticLayout(solution.topic, typo.topicPaint, (contentWidth - brandBadgeW - gap).toInt())
            val titleLayout = buildStaticLayout(solution.title, typo.titlePaint, contentWidth.toInt())

            val problemLabelLayout = buildStaticLayout("PROBLEMA", typo.sectionLabelPaint, innerWidth)
            val problemMathLayout = buildStaticLayout(
                formatLatexForExport(solution.problemLatex),
                typo.mathPaint,
                innerWidth
            )
            val problemBoxH = pad + problemLabelLayout.height + gap * 0.5f + problemMathLayout.height + pad

            val stepBlocks = solution.steps.map { step ->
                measureStepBlock(step, contentWidth, pad, badgeSize, gap, typo)
            }

            val resultEntries = resolveResultSummaryLines(solution, preferSymbolicForm)
            val resultLayouts = resultEntries.map { (label, valText) ->
                buildStaticLayout(label.uppercase(), typo.resultLabelPaint, innerWidth) to
                    buildStaticLayout(valText, typo.resultMathPaint, innerWidth)
            }
            val approxText = if (!preferSymbolicForm && !solution.isOnlyPowersResult &&
                !solution.decimalApproximation.isNullOrBlank() &&
                solution.decimalApproximation != solution.exactResultLatex
            ) {
                "Aproximación decimal: ${solution.decimalApproximation}"
            } else null
            val approxLayout = approxText?.let { buildStaticLayout(it, typo.approxPaint, innerWidth) }

            var resultBoxH = pad * 2f
            resultLayouts.forEachIndexed { idx, (lLayout, vLayout) ->
                if (idx > 0) resultBoxH += gap * 0.8f
                resultBoxH += lLayout.height + gap * 0.3f + vLayout.height
            }
            if (approxLayout != null) {
                resultBoxH += gap * 0.8f + approxLayout.height
            }

            val footerLayout = buildStaticLayout("Generado con MathStep · Resolución matemática paso a paso", typo.footerPaint, contentWidth.toInt())

            val totalHeight = (
                margin +
                    maxOf(brandBadgeH, topicLayout.height.toFloat()) + gap * 0.6f +
                    titleLayout.height + gap * 1.2f +
                    problemBoxH + gap * 1.2f +
                    stepBlocks.sumOf { it.totalHeight.toDouble() + gap.toDouble() }.toFloat() +
                    resultBoxH + gap * 1.2f +
                    footerLayout.height + margin
                ).toInt().coerceIn(320, MAX_IMAGE_HEIGHT_PX)

            val bitmap = Bitmap.createBitmap(IMAGE_WIDTH_PX, totalHeight, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.parseColor("#F8FAFC"))

            var y = margin
            val brandRect = typo.scratchRect
            brandRect.set(margin, y, margin + brandBadgeW, y + brandBadgeH)
            canvas.drawRoundRect(brandRect, 8f * scale, 8f * scale, typo.brandBgPaint)
            val bFm = typo.brandPaint.fontMetrics
            val bBaseline = brandRect.centerY() - (bFm.ascent + bFm.descent) / 2f
            canvas.drawText(brandText, margin + 12f * scale, bBaseline, typo.brandPaint)

            canvas.save()
            canvas.translate(margin + brandBadgeW + gap, y + (brandBadgeH - topicLayout.height) / 2f)
            topicLayout.draw(canvas)
            canvas.restore()

            y += maxOf(brandBadgeH, topicLayout.height.toFloat()) + gap * 0.6f
            canvas.save()
            canvas.translate(margin, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + gap * 1.2f

            // Problem card
            val probRect = typo.scratchRect
            probRect.set(margin, y, margin + contentWidth, y + problemBoxH)
            canvas.drawRoundRect(probRect, 12f * scale, 12f * scale, typo.cardFillPaint)
            canvas.drawRoundRect(probRect, 12f * scale, 12f * scale, typo.cardBorderPaint)
            canvas.save()
            canvas.translate(margin + pad, y + pad)
            problemLabelLayout.draw(canvas)
            canvas.translate(0f, problemLabelLayout.height + gap * 0.5f)
            problemMathLayout.draw(canvas)
            canvas.restore()
            y += problemBoxH + gap * 1.2f

            // Steps
            for (block in stepBlocks) {
                if (y + block.totalHeight > totalHeight - margin) break
                drawStepBlock(canvas, block, margin, y, contentWidth, pad, badgeSize, gap, scale, typo)
                y += block.totalHeight + gap
            }

            // Result card
            if (y + resultBoxH <= totalHeight - margin * 0.5f) {
                val resRect = typo.scratchRect
                resRect.set(margin, y, margin + contentWidth, y + resultBoxH)
                canvas.drawRoundRect(resRect, 12f * scale, 12f * scale, typo.emeraldFillPaint)
                canvas.drawRoundRect(resRect, 12f * scale, 12f * scale, typo.emeraldBorderPaint)
                var ry = y + pad
                resultLayouts.forEachIndexed { idx, (lLayout, vLayout) ->
                    if (idx > 0) ry += gap * 0.8f
                    canvas.save()
                    canvas.translate(margin + pad, ry)
                    lLayout.draw(canvas)
                    canvas.translate(0f, lLayout.height + gap * 0.3f)
                    vLayout.draw(canvas)
                    canvas.restore()
                    ry += lLayout.height + gap * 0.3f + vLayout.height
                }
                if (approxLayout != null) {
                    ry += gap * 0.8f
                    canvas.save()
                    canvas.translate(margin + pad, ry)
                    approxLayout.draw(canvas)
                    canvas.restore()
                }
                y += resultBoxH + gap * 1.1f
            }

            if (y + footerLayout.height <= totalHeight) {
                canvas.save()
                canvas.translate(margin, y)
                footerLayout.draw(canvas)
                canvas.restore()
            }

                val exportDir = prepareExportDir(context)
                val outFile = File(exportDir, "mathstep_solucion_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    suspend fun exportAsPdf(
        context: Context,
        solution: MathSolution,
        preferSymbolicForm: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val scale = 1f
            val typo = createTypography(scale)
            val margin = 36f
            val contentWidth = PAGE_WIDTH_PT - margin * 2f
            val pad = 14f
            val gap = 9f
            val badgeSize = 22f
            val innerWidth = (contentWidth - pad * 2f).toInt()
            val maxPageBottom = PAGE_HEIGHT_PT - margin - 18f

            val pdf = PdfDocument()
            try {
                var pageNumber = 1
                var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create())
                var canvas = page.canvas
                canvas.drawColor(Color.parseColor("#F8FAFC"))
                var y = margin

                fun drawFooter(c: Canvas, pNum: Int) {
                    val foot = buildStaticLayout(
                        "MathStep · Página $pNum",
                        typo.footerPaint,
                        contentWidth.toInt()
                    )
                    c.save()
                    c.translate(margin, PAGE_HEIGHT_PT - margin - foot.height)
                    foot.draw(c)
                    c.restore()
                }

                fun startNextPage() {
                    drawFooter(canvas, pageNumber)
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create())
                    canvas = page.canvas
                    canvas.drawColor(Color.parseColor("#F8FAFC"))
                    y = margin
                }

                // Header on page 1
                val brandText = "MathStep"
                val brandBadgeH = 22f
                val brandBadgeW = typo.brandPaint.measureText(brandText) + 22f
                val topicLayout = buildStaticLayout(solution.topic, typo.topicPaint, (contentWidth - brandBadgeW - gap).toInt())
                val titleLayout = buildStaticLayout(solution.title, typo.titlePaint, contentWidth.toInt())

                val brandRect = typo.scratchRect
                brandRect.set(margin, y, margin + brandBadgeW, y + brandBadgeH)
                canvas.drawRoundRect(brandRect, 7f, 7f, typo.brandBgPaint)
                val bFm = typo.brandPaint.fontMetrics
                val bBaseline = brandRect.centerY() - (bFm.ascent + bFm.descent) / 2f
                canvas.drawText(brandText, margin + 11f, bBaseline, typo.brandPaint)

                canvas.save()
                canvas.translate(margin + brandBadgeW + gap, y + (brandBadgeH - topicLayout.height) / 2f)
                topicLayout.draw(canvas)
                canvas.restore()

                y += maxOf(brandBadgeH, topicLayout.height.toFloat()) + gap * 0.6f
                canvas.save()
                canvas.translate(margin, y)
                titleLayout.draw(canvas)
                canvas.restore()
                y += titleLayout.height + gap * 1.1f

                // Problem box
                val problemLabelLayout = buildStaticLayout("PROBLEMA", typo.sectionLabelPaint, innerWidth)
                val problemMathLayout = buildStaticLayout(formatLatexForExport(solution.problemLatex), typo.mathPaint, innerWidth)
                val problemBoxH = pad + problemLabelLayout.height + gap * 0.5f + problemMathLayout.height + pad
                if (y + problemBoxH > maxPageBottom) startNextPage()
                val probRect = typo.scratchRect
                probRect.set(margin, y, margin + contentWidth, y + problemBoxH)
                canvas.drawRoundRect(probRect, 10f, 10f, typo.cardFillPaint)
                canvas.drawRoundRect(probRect, 10f, 10f, typo.cardBorderPaint)
                canvas.save()
                canvas.translate(margin + pad, y + pad)
                problemLabelLayout.draw(canvas)
                canvas.translate(0f, problemLabelLayout.height + gap * 0.5f)
                problemMathLayout.draw(canvas)
                canvas.restore()
                y += problemBoxH + gap * 1.1f

                // Steps with clean pagination
                for (step in solution.steps) {
                    val block = measureStepBlock(step, contentWidth, pad, badgeSize, gap, typo)
                    if (y + block.totalHeight > maxPageBottom && y > margin + 20f) {
                        startNextPage()
                    }
                    drawStepBlock(canvas, block, margin, y, contentWidth, pad, badgeSize, gap, scale, typo)
                    y += block.totalHeight + gap
                }

                // Result card
                val resultEntries = resolveResultSummaryLines(solution, preferSymbolicForm)
                val resultLayouts = resultEntries.map { (label, valText) ->
                    buildStaticLayout(label.uppercase(), typo.resultLabelPaint, innerWidth) to
                        buildStaticLayout(valText, typo.resultMathPaint, innerWidth)
                }
                val approxText = if (!preferSymbolicForm && !solution.isOnlyPowersResult &&
                    !solution.decimalApproximation.isNullOrBlank() &&
                    solution.decimalApproximation != solution.exactResultLatex
                ) {
                    "Aproximación decimal: ${solution.decimalApproximation}"
                } else null
                val approxLayout = approxText?.let { buildStaticLayout(it, typo.approxPaint, innerWidth) }

                var resultBoxH = pad * 2f
                resultLayouts.forEachIndexed { idx, (lLayout, vLayout) ->
                    if (idx > 0) resultBoxH += gap * 0.7f
                    resultBoxH += lLayout.height + gap * 0.3f + vLayout.height
                }
                if (approxLayout != null) {
                    resultBoxH += gap * 0.7f + approxLayout.height
                }

                if (y + resultBoxH > maxPageBottom && y > margin + 20f) {
                    startNextPage()
                }
                val resRect = typo.scratchRect
                resRect.set(margin, y, margin + contentWidth, y + resultBoxH)
                canvas.drawRoundRect(resRect, 10f, 10f, typo.emeraldFillPaint)
                canvas.drawRoundRect(resRect, 10f, 10f, typo.emeraldBorderPaint)
                var ry = y + pad
                resultLayouts.forEachIndexed { idx, (lLayout, vLayout) ->
                    if (idx > 0) ry += gap * 0.7f
                    canvas.save()
                    canvas.translate(margin + pad, ry)
                    lLayout.draw(canvas)
                    canvas.translate(0f, lLayout.height + gap * 0.3f)
                    vLayout.draw(canvas)
                    canvas.restore()
                    ry += lLayout.height + gap * 0.3f + vLayout.height
                }
                if (approxLayout != null) {
                    ry += gap * 0.7f
                    canvas.save()
                    canvas.translate(margin + pad, ry)
                    approxLayout.draw(canvas)
                    canvas.restore()
                }

                drawFooter(canvas, pageNumber)
                pdf.finishPage(page)

                val exportDir = prepareExportDir(context)
                val outFile = File(exportDir, "mathstep_solucion_${System.currentTimeMillis()}.pdf")
                FileOutputStream(outFile).use { fos ->
                    pdf.writeTo(fos)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            } finally {
                pdf.close()
            }
        }
    }

    private fun prepareExportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val existing = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        existing.drop(2).forEach { it.delete() }
        return dir
    }

    fun shareExportedFile(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String,
        subject: String
    ): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newRawUri(chooserTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
