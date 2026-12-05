package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MathStepUiState
import com.example.SolutionUiState
import com.example.math.MathEval
import com.example.model.AngleUnit
import com.example.model.GraphFunction
import com.example.model.PointKind
import com.example.ui.theme.Amber600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors
import com.example.ui.theme.Red600
import com.example.ui.theme.Sky600
import com.example.ui.theme.Violet600
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphScreen(
    uiState: MathStepUiState,
    onCustomExprChange: (String) -> Unit,
    onPlotCustomExpr: () -> Unit,
    onClearCustomExpr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val graphSpec = (uiState.solutionState as? SolutionUiState.Success)?.solution?.graphSpec

    val initialXRange = remember(graphSpec) { graphSpec?.xRange ?: (-6.0 to 6.0) }
    val initialYRange = remember(graphSpec) { graphSpec?.yRange ?: (-5.0 to 5.0) }

    var xRange by remember(graphSpec) { mutableStateOf(initialXRange) }
    var yRange by remember(graphSpec) { mutableStateOf(initialYRange) }
    var cursorMathPos by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    LaunchedEffect(graphSpec) {
        xRange = initialXRange
        yRange = initialYRange
        cursorMathPos = null
    }

    val activeFunctions = remember(graphSpec, uiState.activeCustomGraphExpr) {
        val base = graphSpec?.functions.orEmpty()
        val custom = uiState.activeCustomGraphExpr
        if (!custom.isNullOrBlank()) {
            base + GraphFunction(
                expr = custom,
                latex = "y = $custom",
                label = "y = $custom",
                colorHex = if (base.isEmpty()) "#0284C7" else "#D97706"
            )
        } else {
            base
        }
    }

    val compiledFunctions = remember(activeFunctions, uiState.angleUnit) {
        val useDegrees = uiState.angleUnit == AngleUnit.DEG
        activeFunctions.mapNotNull { fn ->
            val lambda = MathEval.compileMathExpression(fn.expr, useDegrees = useDegrees)
                ?: return@mapNotNull null
            Triple(fn, parseHexColor(fn.colorHex), lambda)
        }
    }

    val points = graphSpec?.points.orEmpty()
    val hasPlotData = compiledFunctions.isNotEmpty() || points.isNotEmpty()

    fun zoomBy(factor: Double) {
        val cx = (xRange.first + xRange.second) / 2.0
        val cy = (yRange.first + yRange.second) / 2.0
        val halfW = ((xRange.second - xRange.first) / 2.0) * factor
        val halfH = ((yRange.second - yRange.first) / 2.0) * factor
        if (halfW < 0.25 || halfW > 500.0) return
        xRange = (cx - halfW) to (cx + halfW)
        yRange = (cy - halfH) to (cy + halfH)
    }

    fun resetView() {
        xRange = initialXRange
        yRange = initialYRange
        cursorMathPos = null
    }

    val textMeasurer = rememberTextMeasurer()
    val latestXRange by rememberUpdatedState(xRange)
    val latestYRange by rememberUpdatedState(yRange)
    val curvePath = remember { Path() }
    val labelStyle = remember(extraColors.graphLabel) {
        TextStyle(
            fontFamily = IbmPlexMonoFontFamily,
            fontSize = 10.sp,
            color = extraColors.graphLabel
        )
    }
    val axisTitleStyle = remember(labelStyle) {
        labelStyle.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
    }
    val ptLabelStyle = remember(extraColors.graphLabel) {
        TextStyle(
            fontFamily = IbmPlexMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = extraColors.graphLabel
        )
    }
    val xTitle = remember(axisTitleStyle, textMeasurer) { textMeasurer.measure("x", axisTitleStyle) }
    val yTitle = remember(axisTitleStyle, textMeasurer) { textMeasurer.measure("y", axisTitleStyle) }
    val tickLayoutCache = remember(labelStyle, textMeasurer) { LruCache<String, TextLayoutResult>(96) }
    val pointLayouts = remember(points, ptLabelStyle, textMeasurer) {
        points.map { textMeasurer.measure(it.label, ptLabelStyle) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extraColors.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Plano cartesiano interactivo",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Arrastra para moverte, pellizca para hacer zoom o toca el plano para inspeccionar coordenadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Zoom / Reset Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { zoomBy(0.75) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("graph_zoom_in"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Icon(Icons.Outlined.ZoomIn, contentDescription = "Acercar gráfica", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Acercar", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { zoomBy(1.33) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("graph_zoom_out"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Icon(Icons.Outlined.ZoomOut, contentDescription = "Alejar gráfica", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Alejar", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { resetView() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("graph_reset"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = "Centrar vista", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Centrar", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }

                // Quick Function Plotter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = uiState.customGraphExprInput,
                        onValueChange = onCustomExprChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_graph_input"),
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = IbmPlexMonoFontFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        placeholder = {
                            Text(
                                text = "Ej.: x^2 - 4 o sin(x)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onPlotCustomExpr() })
                    )

                    OutlinedButton(
                        onClick = onPlotCustomExpr,
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("plot_custom_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text("Graficar", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (uiState.customGraphError != null) {
                    Text(
                        text = uiState.customGraphError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (uiState.activeCustomGraphExpr != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Función añadida: y = ${uiState.activeCustomGraphExpr}",
                            fontFamily = IbmPlexMonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedButton(
                            onClick = onClearCustomExpr,
                            modifier = Modifier.heightIn(min = 34.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Quitar", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Cartesian Plane Canvas
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extraColors.formulaSurface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.25f)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                .testTag("cartesian_graph_canvas")
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val curX = latestXRange
                                        val curY = latestYRange
                                        val spanX = curX.second - curX.first
                                        val spanY = curY.second - curY.first
                                        val dxMath = (pan.x / size.width.toFloat()) * spanX
                                        val dyMath = (pan.y / size.height.toFloat()) * spanY

                                        var newXMin = curX.first - dxMath
                                        var newXMax = curX.second - dxMath
                                        var newYMin = curY.first + dyMath
                                        var newYMax = curY.second + dyMath

                                        if (zoom != 1f && zoom > 0f) {
                                            val cx = (newXMin + newXMax) / 2.0
                                            val cy = (newYMin + newYMax) / 2.0
                                            val halfW = ((newXMax - newXMin) / 2.0) / zoom
                                            val halfH = ((newYMax - newYMin) / 2.0) / zoom
                                            if (halfW in 0.25..500.0) {
                                                newXMin = cx - halfW
                                                newXMax = cx + halfW
                                                newYMin = cy - halfH
                                                newYMax = cy + halfH
                                            }
                                        }
                                        xRange = newXMin to newXMax
                                        yRange = newYMin to newYMax
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures { tapOffset ->
                                        val curX = latestXRange
                                        val curY = latestYRange
                                        val mx = curX.first + (tapOffset.x / size.width) * (curX.second - curX.first)
                                        val my = curY.second - (tapOffset.y / size.height) * (curY.second - curY.first)
                                        cursorMathPos = mx to my
                                    }
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f) return@Canvas

                            val xMin = xRange.first
                            val xMax = xRange.second
                            val yMin = yRange.first
                            val yMax = yRange.second
                            val xSpan = xMax - xMin
                            val ySpan = yMax - yMin

                            fun toPxX(x: Double): Float = (((x - xMin) / xSpan) * w).toFloat()
                            fun toPxY(y: Double): Float = (((yMax - y) / ySpan) * h).toFloat()

                            fun measureTick(txt: String): TextLayoutResult {
                                return tickLayoutCache.get(txt) ?: textMeasurer.measure(txt, labelStyle).also {
                                    tickLayoutCache.put(txt, it)
                                }
                            }

                            val originX = toPxX(0.0)
                            val originY = toPxY(0.0)

                            val xStep = chooseGridStep(xSpan)
                            val yStep = chooseGridStep(ySpan)
                            val gridStrokePx = 1.dp.toPx()

                            // Vertical gridlines
                            val startX = ceil(xMin / xStep) * xStep
                            var gx = startX
                            while (gx <= xMax + xStep * 0.001) {
                                val px = toPxX(gx)
                                drawLine(
                                    color = extraColors.graphGrid,
                                    start = Offset(px, 0f),
                                    end = Offset(px, h),
                                    strokeWidth = gridStrokePx
                                )
                                if (abs(gx) > 1e-6) {
                                    val measured = measureTick(MathEval.formatPlotNumber(gx))
                                    val textY = originY.coerceIn(4f, h - measured.size.height - 4f)
                                    val textX = (px + 4f).coerceIn(2f, w - measured.size.width - 2f)
                                    drawText(measured, topLeft = Offset(textX, textY))
                                }
                                gx += xStep
                            }

                            // Horizontal gridlines
                            val startY = ceil(yMin / yStep) * yStep
                            var gy = startY
                            while (gy <= yMax + yStep * 0.001) {
                                val py = toPxY(gy)
                                drawLine(
                                    color = extraColors.graphGrid,
                                    start = Offset(0f, py),
                                    end = Offset(w, py),
                                    strokeWidth = gridStrokePx
                                )
                                if (abs(gy) > 1e-6) {
                                    val measured = measureTick(MathEval.formatPlotNumber(gy))
                                    val textX = (originX + 5f).coerceIn(4f, w - measured.size.width - 4f)
                                    val textY = (py - measured.size.height - 2f).coerceIn(2f, h - measured.size.height - 2f)
                                    drawText(measured, topLeft = Offset(textX, textY))
                                }
                                gy += yStep
                            }

                            // X & Y Axes
                            val axisStrokePx = 1.6.dp.toPx()
                            if (originX in 0f..w) {
                                drawLine(
                                    color = extraColors.graphAxis,
                                    start = Offset(originX, 0f),
                                    end = Offset(originX, h),
                                    strokeWidth = axisStrokePx
                                )
                            }
                            if (originY in 0f..h) {
                                drawLine(
                                    color = extraColors.graphAxis,
                                    start = Offset(0f, originY),
                                    end = Offset(w, originY),
                                    strokeWidth = axisStrokePx
                                )
                            }

                            // Axis letters x / y
                            drawText(
                                xTitle,
                                topLeft = Offset(
                                    w - xTitle.size.width - 6f,
                                    (originY - xTitle.size.height - 4f).coerceIn(4f, h - xTitle.size.height - 4f)
                                )
                            )
                            drawText(
                                yTitle,
                                topLeft = Offset(
                                    (originX + 6f).coerceIn(4f, w - yTitle.size.width - 4f),
                                    4f
                                )
                            )

                            // Function Curves (360 samples with asymptote clipping)
                            val samples = 360
                            val yMid = (yMin + yMax) / 2.0
                            val clipLimit = ySpan * 4.0
                            val jumpLimit = ySpan * 1.5
                            val curveStroke = Stroke(
                                width = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )

                            compiledFunctions.forEach { (_, curveColor, fn) ->
                                curvePath.reset()
                                var inSegment = false
                                var prevY: Double? = null

                                for (i in 0..samples) {
                                    val x = xMin + (i.toDouble() / samples) * xSpan
                                    val y = fn(x)
                                    if (!y.isFinite() || abs(y - yMid) > clipLimit) {
                                        inSegment = false
                                        prevY = null
                                        continue
                                    }
                                    if (prevY != null && abs(y - prevY) > jumpLimit) {
                                        inSegment = false
                                    }
                                    val px = toPxX(x)
                                    val py = toPxY(y)
                                    if (!inSegment) {
                                        curvePath.moveTo(px, py)
                                        inSegment = true
                                    } else {
                                        curvePath.lineTo(px, py)
                                    }
                                    prevY = y
                                }

                                drawPath(
                                    path = curvePath,
                                    color = curveColor,
                                    style = curveStroke
                                )
                            }

                            // Tap Trace Markers on Curves
                            cursorMathPos?.let { (cx, _) ->
                                val px = toPxX(cx)
                                drawLine(
                                    color = extraColors.graphAxis.copy(alpha = 0.55f),
                                    start = Offset(px, 0f),
                                    end = Offset(px, h),
                                    strokeWidth = gridStrokePx
                                )
                                val outerR = 6.dp.toPx()
                                val innerR = 4.2.dp.toPx()
                                compiledFunctions.forEach { (_, curveColor, fn) ->
                                    val cy = fn(cx)
                                    if (cy.isFinite()) {
                                        val py = toPxY(cy)
                                        if (py in -20f..(h + 20f)) {
                                            drawCircle(
                                                color = Color.White,
                                                radius = outerR,
                                                center = Offset(px, py)
                                            )
                                            drawCircle(
                                                color = curveColor,
                                                radius = innerR,
                                                center = Offset(px, py)
                                            )
                                        }
                                    }
                                }
                            }

                            // Notable Points
                            val ptOuterR = 6.5.dp.toPx()
                            val ptInnerR = 4.5.dp.toPx()
                            points.forEachIndexed { idx, pt ->
                                val px = toPxX(pt.x)
                                val py = toPxY(pt.y)
                                if (px in -10f..(w + 10f) && py in -10f..(h + 10f)) {
                                    val ptColor = pointKindColor(pt.kind)
                                    drawCircle(
                                        color = Color.White,
                                        radius = ptOuterR,
                                        center = Offset(px, py)
                                    )
                                    drawCircle(
                                        color = ptColor,
                                        radius = ptInnerR,
                                        center = Offset(px, py)
                                    )
                                    val measured = pointLayouts[idx]
                                    val lx = (px + 8f).coerceIn(4f, (w - measured.size.width - 4f).coerceAtLeast(4f))
                                    val ly = (py - measured.size.height - 6f).coerceIn(4f, (h - measured.size.height - 4f).coerceAtLeast(4f))
                                    drawText(measured, topLeft = Offset(lx, ly))
                                }
                            }
                        }

                        HorizontalDivider(color = extraColors.cardBorder)

                        // Coordinate Readout Bar
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val cursorText = cursorMathPos?.let { (cx, cy) ->
                                val curveVal = compiledFunctions.firstOrNull()?.let { (_, _, fn) ->
                                    val fy = fn(cx)
                                    if (fy.isFinite()) " · f(x) = ${MathEval.formatPlotNumber(fy)}" else ""
                                } ?: ""
                                "Cursor: (${MathEval.formatPlotNumber(cx)}, ${MathEval.formatPlotNumber(cy)})$curveVal"
                            } ?: "Rango X: [${MathEval.formatPlotNumber(xRange.first)}, ${MathEval.formatPlotNumber(xRange.second)}] · Rango Y: [${MathEval.formatPlotNumber(yRange.first)}, ${MathEval.formatPlotNumber(yRange.second)}]"

                            Text(
                                text = cursorText,
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (!hasPlotData) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Explore,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Se activa automáticamente con ecuaciones, funciones o sistemas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Legend Row
                if (hasPlotData) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        compiledFunctions.forEach { (fn, color, _) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(color)
                                )
                                Text(
                                    text = fn.label,
                                    fontFamily = IbmPlexMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        points.forEach { pt ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(pointKindColor(pt.kind))
                                )
                                Text(
                                    text = pt.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun chooseGridStep(span: Double): Double {
    val rough = span / 6.0
    val pow10 = 10.0.pow(floor(log10(rough.coerceAtLeast(1e-6))))
    val norm = rough / pow10
    return when {
        norm < 1.5 -> 1.0 * pow10
        norm < 3.5 -> 2.0 * pow10
        norm < 7.5 -> 5.0 * pow10
        else -> 10.0 * pow10
    }
}

private fun pointKindColor(kind: PointKind): Color = when (kind) {
    PointKind.VERTEX -> Amber600
    PointKind.INTERSECTION -> Violet600
    PointKind.X_INTERCEPT -> Emerald600
    PointKind.Y_INTERCEPT -> Sky600
    PointKind.OTHER -> Red600
}

private fun parseHexColor(hex: String): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(value or 0xFF000000L)
            8 -> Color(value)
            else -> Sky600
        }
    } catch (_: Exception) {
        Sky600
    }
}
