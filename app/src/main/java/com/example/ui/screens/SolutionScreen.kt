package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MathStepUiState
import com.example.SolutionUiState
import com.example.model.MathOperatorDef
import com.example.model.MathSolution
import com.example.ui.components.MathFormulaView
import com.example.ui.components.MathRichText
import com.example.ui.components.OrbitLoadingIndicator
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors
import kotlinx.coroutines.delay

@Composable
fun SolutionScreen(
    uiState: MathStepUiState,
    onRetry: () -> Unit,
    onCancelSolve: () -> Unit,
    onGoToInput: () -> Unit,
    onGoToGraph: () -> Unit,
    onToggleTutorialMode: () -> Unit,
    onToggleSymbolicForm: () -> Unit,
    onOperatorClick: (MathOperatorDef) -> Unit,
    onDismissOperator: () -> Unit,
    onToggleGuidedMode: () -> Unit,
    onStepBack: () -> Unit,
    onStepForward: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current

    when (val solState = uiState.solutionState) {
        is SolutionUiState.Loading -> {
            var elapsedSeconds by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(1000L)
                    elapsedSeconds++
                }
            }

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                OrbitLoadingIndicator(
                    size = 44.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.size(16.dp))
                Text(
                    text = solState.statusMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.size(6.dp))
                val subtitle = if (solState.stepsGenerated > 0) {
                    "${solState.stepsGenerated} pasos generados · ${elapsedSeconds}s"
                } else {
                    "Modo rápido activo · ${elapsedSeconds}s"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.size(18.dp))
                OutlinedButton(
                    onClick = onCancelSolve,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_solve_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancelar resolución",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancelar", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        is SolutionUiState.Error -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "No se pudo completar la resolución",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = solState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onRetry,
                                modifier = Modifier.heightIn(min = 44.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Intentar de nuevo",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Intentar de nuevo")
                            }
                            Button(
                                onClick = onGoToInput,
                                modifier = Modifier.heightIn(min = 44.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Volver a Entrada")
                            }
                        }
                    }
                }
            }
        }

        is SolutionUiState.Idle -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Text(
                            text = "Solución didáctica paso a paso",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Escribe una ecuación con el teclado matemático, sube una foto del ejercicio o elige uno de los ejemplos rápidos en Entrada para ver el procedimiento completo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = extraColors.cardBorder)

                        PillarRow(
                            title = "1. Regla en cada paso",
                            desc = "Cada línea explica la propiedad o teorema aplicado."
                        )
                        PillarRow(
                            title = "2. Fracción irreducible",
                            desc = "Mostramos el MCD que divide numerador y denominador antes del decimal."
                        )
                        PillarRow(
                            title = "3. Gráfica cartesiana",
                            desc = "Visualiza raíces, vértices e intersecciones con zoom táctil."
                        )

                        Button(
                            onClick = onGoToInput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Ir a Entrada")
                        }
                    }
                }
            }
        }

        is SolutionUiState.Success -> {
            SolutionContent(
                solution = solState.solution,
                tutorialMode = uiState.tutorialMode,
                preferSymbolicForm = uiState.preferSymbolicForm,
                activeOperatorDef = uiState.activeOperatorDef,
                guidedMode = uiState.guidedMode,
                visibleSteps = uiState.visibleSteps,
                onGoToInput = onGoToInput,
                onGoToGraph = onGoToGraph,
                onToggleTutorialMode = onToggleTutorialMode,
                onToggleSymbolicForm = onToggleSymbolicForm,
                onOperatorClick = onOperatorClick,
                onDismissOperator = onDismissOperator,
                onToggleGuidedMode = onToggleGuidedMode,
                onStepBack = onStepBack,
                onStepForward = onStepForward,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun PillarRow(title: String, desc: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SolutionContent(
    solution: MathSolution,
    tutorialMode: Boolean,
    preferSymbolicForm: Boolean,
    activeOperatorDef: MathOperatorDef?,
    guidedMode: Boolean,
    visibleSteps: Int,
    onGoToInput: () -> Unit,
    onGoToGraph: () -> Unit,
    onToggleTutorialMode: () -> Unit,
    onToggleSymbolicForm: () -> Unit,
    onOperatorClick: (MathOperatorDef) -> Unit,
    onDismissOperator: () -> Unit,
    onToggleGuidedMode: () -> Unit,
    onStepBack: () -> Unit,
    onStepForward: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(solution.id) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val displayedSteps = if (guidedMode) {
        solution.steps.take(visibleSteps.coerceIn(1, solution.steps.size))
    } else {
        solution.steps
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Unboxed Metadata + Actions
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extraColors.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = solution.topic,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${solution.steps.size} pasos",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val durationMs = solution.solveDurationMs
                    if (durationMs != null) {
                        val sourceLabel = solution.solveSource ?: "Local"
                        val timeLabel = if (durationMs < 1000.0) {
                            String.format(java.util.Locale.US, "%.1f ms", durationMs)
                        } else {
                            String.format(java.util.Locale.US, "%.2f s", durationMs / 1000.0)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sourceLabel == "IA") {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                extraColors.emeraldAccent.copy(alpha = 0.14f)
                            },
                            modifier = Modifier.testTag("solve_latency_badge")
                        ) {
                            Text(
                                text = "$sourceLabel · $timeLabel",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = IbmPlexMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (sourceLabel == "IA") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    extraColors.emeraldAccent
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Text(
                    text = solution.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Horizontal action chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleTutorialMode,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("tutorial_mode_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (tutorialMode) MaterialTheme.colorScheme.primary else extraColors.cardBorder
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (tutorialMode) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                extraColors.formulaSurface
                            },
                            contentColor = if (tutorialMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.School,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Modo tutorial", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = onToggleGuidedMode,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("guided_mode_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = extraColors.formulaSurface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FormatListNumbered,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (guidedMode) "Ver todos" else "Guiado paso a paso",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("Problema: ${solution.problemLatex}")
                                solution.steps.forEach { s ->
                                    appendLine("Paso ${s.stepNumber} (${s.ruleApplied}): ${s.mathLatex}")
                                }
                                append("Resultado exacto: ${solution.exactResultLatex}")
                            }
                            clipboard.setText(AnnotatedString(summary))
                            copied = true
                        },
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("copy_latex_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = extraColors.formulaSurface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copiar solución en LaTeX",
                            modifier = Modifier.size(16.dp),
                            tint = if (copied) extraColors.emeraldAccent else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (copied) "Copiado" else "Copiar LaTeX",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (solution.graphSpec != null) {
                        OutlinedButton(
                            onClick = onGoToGraph,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("open_graph_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoGraph,
                                contentDescription = "Ver gráfica cartesiana",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ver gráfica", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Always-visible "Solo potencias" toggle bar (no horizontal scroll needed)
                Surface(
                    onClick = onToggleSymbolicForm,
                    shape = RoundedCornerShape(10.dp),
                    color = if (preferSymbolicForm) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        extraColors.formulaSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (preferSymbolicForm) MaterialTheme.colorScheme.primary else extraColors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Calculate,
                                contentDescription = null,
                                tint = if (preferSymbolicForm) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "Solo potencias",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (preferSymbolicForm) {
                                        "Activo: oculta los números completos y deja solo potencias"
                                    } else {
                                        "Desactivado: muestra el número completo y la potencia"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferSymbolicForm,
                            onCheckedChange = { onToggleSymbolicForm() },
                            modifier = Modifier.testTag("symbolic_mode_chip")
                        )
                    }
                }

                // Tutorial Mode Banner
                AnimatedVisibility(visible = tutorialMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extraColors.tutorialBannerBg,
                        border = BorderStroke(1.dp, extraColors.tutorialBannerBorder)
                    ) {
                        Text(
                            text = "Modo tutorial activo: toca cualquier operador resaltado (+, −, ÷, =, ±, √, MCD, barra de fracción) para ver su definición matemática.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extraColors.onTutorialBanner,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Active Operator Tooltip Card
                AnimatedVisibility(visible = tutorialMode && activeOperatorDef != null) {
                    activeOperatorDef?.let { op ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = op.symbol,
                                            fontFamily = IbmPlexMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = op.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Text(
                                        text = op.definition,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                IconButton(onClick = onDismissOperator) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Cerrar definición",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Problem Statement Box
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extraColors.formulaSurface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Planteamiento del ejercicio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MathFormulaView(
                            latex = solution.problemLatex,
                            fontSize = 18.sp,
                            tutorialMode = tutorialMode,
                            onOperatorClick = onOperatorClick
                        )
                    }
                }
            }
        }

        // Guided Mode Step Controls
        if (guidedMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extraColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mostrando $visibleSteps de ${solution.steps.size} pasos",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onStepBack,
                            enabled = visibleSteps > 1,
                            modifier = Modifier.heightIn(min = 38.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Paso anterior",
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Anterior", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = onStepForward,
                            enabled = visibleSteps < solution.steps.size,
                            modifier = Modifier.heightIn(min = 38.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Siguiente", style = MaterialTheme.typography.labelMedium)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Siguiente paso",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Step-by-Step Cards
        displayedSteps.forEach { step ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extraColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Paso ${step.stepNumber}",
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    MathRichText(
                        text = step.ruleApplied,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    MathRichText(
                        text = step.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extraColors.formulaSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            MathFormulaView(
                                latex = step.mathLatex,
                                fontSize = 17.sp,
                                tutorialMode = tutorialMode,
                                onOperatorClick = onOperatorClick
                            )
                        }
                    }

                    if (!step.simplificationNote.isNullOrBlank()) {
                        Text(
                            text = "Simplificación verificada: ${step.simplificationNote}",
                            style = MaterialTheme.typography.labelMedium,
                            color = extraColors.emeraldAccent
                        )
                    }
                }
            }
        }

        // Final Irreducible / Split Result Card
        if (!guidedMode || visibleSteps >= solution.steps.size) {
            val isOnlyPowers = preferSymbolicForm || solution.isOnlyPowersResult
            val fullNumLatex = solution.fullNumberLatex ?: solution.exactResultLatex
            val powFormLatex = solution.powerFormLatex
            val showSplitCard = !isOnlyPowers &&
                !powFormLatex.isNullOrBlank() &&
                powFormLatex != fullNumLatex

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extraColors.emeraldContainer,
                border = BorderStroke(1.dp, extraColors.emeraldBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isOnlyPowers -> "Solo potencias"
                                showSplitCard -> "Resultado final exacto"
                                else -> "Resultado final exacto (forma irreducible)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = extraColors.onEmeraldContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onToggleSymbolicForm,
                            shape = RoundedCornerShape(20.dp),
                            color = if (isOnlyPowers) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isOnlyPowers) MaterialTheme.colorScheme.primary else extraColors.emeraldBorder
                            ),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("final_only_powers_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Calculate,
                                    contentDescription = "Alternar modo solo potencias",
                                    tint = if (isOnlyPowers) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        extraColors.onEmeraldContainer
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isOnlyPowers) "Ver números" else "Solo potencias",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isOnlyPowers) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        extraColors.onEmeraldContainer
                                    }
                                )
                            }
                        }
                    }

                    if (isOnlyPowers) {
                        val powerOnlyLatex = powFormLatex ?: solution.exactResultLatex
                        Text(
                            text = if (powerOnlyLatex.contains("^")) "Potencia" else "Forma exacta",
                            style = MaterialTheme.typography.labelMedium,
                            color = extraColors.onEmeraldContainer.copy(alpha = 0.85f)
                        )
                        MathFormulaView(
                            latex = powerOnlyLatex,
                            fontSize = 21.sp
                        )
                    } else if (showSplitCard) {
                        HorizontalDivider(color = extraColors.emeraldBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Resultado",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extraColors.onEmeraldContainer
                                )
                                MathFormulaView(
                                    latex = fullNumLatex,
                                    fontSize = 19.sp
                                )
                            }

                            VerticalDivider(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp),
                                thickness = 1.5.dp,
                                color = extraColors.emeraldBorder
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (powFormLatex!!.contains("^")) "Potencia" else "Forma exacta",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extraColors.onEmeraldContainer
                                )
                                MathFormulaView(
                                    latex = powFormLatex,
                                    fontSize = 19.sp
                                )
                            }
                        }
                    } else {
                        MathFormulaView(
                            latex = solution.exactResultLatex,
                            fontSize = 20.sp
                        )
                        if (!solution.decimalApproximation.isNullOrBlank() &&
                            solution.decimalApproximation != solution.exactResultLatex
                        ) {
                            HorizontalDivider(color = extraColors.emeraldBorder)
                            Text(
                                text = "Equivalente decimal aproximado: ${solution.decimalApproximation}",
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 12.sp,
                                color = extraColors.onEmeraldContainer
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onGoToInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("solve_another_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, extraColors.cardBorder)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Resolver otra ecuación", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Box(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    androidx.compose.foundation.layout.Box(modifier = modifier) {
        content()
    }
}
