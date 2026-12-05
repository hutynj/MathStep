package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.math.MathEngine
import com.example.math.ScientificCalculatorState
import com.example.model.AngleUnit
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors
import kotlin.math.abs

private enum class CalcButtonRole {
    MEMORY,
    SCIENTIFIC,
    CONSTANT,
    ALGEBRA,
    NEUTRAL,
    CLEAR,
    DIGIT,
    OPERATOR,
    EQUALS,
    EQUATION_EQUALS
}

private data class CalcKeySpec(
    val label: String,
    val description: String,
    val role: CalcButtonRole,
    val testTag: String,
    val weight: Float,
    val onClick: () -> Unit
) {
    constructor(
        label: String,
        description: String,
        role: CalcButtonRole,
        testTag: String,
        onClick: () -> Unit
    ) : this(label, description, role, testTag, 1f, onClick)
}

@Composable
fun ScientificCalculatorPanel(
    calcState: ScientificCalculatorState,
    memoryValue: Double,
    angleUnit: AngleUnit,
    onToggleAngleUnit: () -> Unit,
    onDisplayEdited: (String, Int, Int) -> Unit = { _, _, _ -> },
    onDisplaySelectionChanged: (Int, Int) -> Unit = { _, _ -> },
    onDigit: (String) -> Unit,
    onDot: () -> Unit,
    onOperator: (String) -> Unit,
    onVariable: (String) -> Unit = {},
    onFraction: () -> Unit = {},
    onMathFunction: (String) -> Unit,
    onSquare: () -> Unit,
    onCube: () -> Unit,
    onPower: () -> Unit = {},
    onInverse: () -> Unit,
    onTenPower: () -> Unit,
    onFactorial: () -> Unit,
    onPercent: () -> Unit = {},
    onComparison: (String) -> Unit = {},
    onSemicolon: () -> Unit = {},
    onToggleSign: () -> Unit,
    onClearEntry: () -> Unit,
    onClearAll: () -> Unit,
    onBackspace: () -> Unit,
    onEquals: () -> Unit,
    onEquationEquals: () -> Unit = {},
    onMemoryClear: () -> Unit,
    onMemoryRead: () -> Unit,
    onMemoryAdd: () -> Unit,
    onMemorySubtract: () -> Unit,
    onMemoryStore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val hasMemory = abs(memoryValue) > 1e-12

    val rows: List<List<CalcKeySpec>> = remember(
        onMemoryClear,
        onMemoryRead,
        onMemoryAdd,
        onMemorySubtract,
        onMemoryStore,
        onMathFunction,
        onSquare,
        onCube,
        onPower,
        onTenPower,
        onInverse,
        onFactorial,
        onPercent,
        onFraction,
        onVariable,
        onEquationEquals,
        onBackspace,
        onClearAll,
        onOperator,
        onComparison,
        onSemicolon,
        onDigit,
        onToggleSign,
        onDot,
        onEquals
    ) {
        listOf(
            listOf(
                CalcKeySpec("MC", "Borrar memoria", CalcButtonRole.MEMORY, "calc_mc", onMemoryClear),
                CalcKeySpec("MR", "Recuperar memoria", CalcButtonRole.MEMORY, "calc_mr", onMemoryRead),
                CalcKeySpec("M+", "Sumar a memoria", CalcButtonRole.MEMORY, "calc_m_plus", onMemoryAdd),
                CalcKeySpec("M−", "Restar de memoria", CalcButtonRole.MEMORY, "calc_m_minus", onMemorySubtract),
                CalcKeySpec("MS", "Guardar en memoria", CalcButtonRole.MEMORY, "calc_ms", onMemoryStore),
                CalcKeySpec("|x|", "Valor absoluto", CalcButtonRole.SCIENTIFIC, "calc_abs") { onMathFunction("abs(") }
            ),
            listOf(
                CalcKeySpec("x²", "Elevar al cuadrado", CalcButtonRole.SCIENTIFIC, "calc_square", onSquare),
                CalcKeySpec("x³", "Elevar al cubo", CalcButtonRole.SCIENTIFIC, "calc_cube", onCube),
                CalcKeySpec("xʸ", "Elevar a cualquier exponente", CalcButtonRole.SCIENTIFIC, "calc_pow", onPower),
                CalcKeySpec("10ˣ", "Potencia de diez", CalcButtonRole.SCIENTIFIC, "calc_ten_pow", onTenPower),
                CalcKeySpec("x⁻¹", "Inverso multiplicativo", CalcButtonRole.SCIENTIFIC, "calc_inverse", onInverse),
                CalcKeySpec("n!", "Factorial", CalcButtonRole.SCIENTIFIC, "calc_fact", onFactorial)
            ),
            listOf(
                CalcKeySpec("sin", "Seno", CalcButtonRole.SCIENTIFIC, "calc_sin") { onMathFunction("sin(") },
                CalcKeySpec("cos", "Coseno", CalcButtonRole.SCIENTIFIC, "calc_cos") { onMathFunction("cos(") },
                CalcKeySpec("tan", "Tangente", CalcButtonRole.SCIENTIFIC, "calc_tan") { onMathFunction("tan(") },
                CalcKeySpec("√", "Raíz cuadrada", CalcButtonRole.SCIENTIFIC, "calc_sqrt") { onMathFunction("√(") },
                CalcKeySpec("∛", "Raíz cúbica", CalcButtonRole.SCIENTIFIC, "calc_cbrt") { onMathFunction("∛(") },
                CalcKeySpec("ln", "Logaritmo natural", CalcButtonRole.SCIENTIFIC, "calc_ln") { onMathFunction("ln(") }
            ),
            listOf(
                CalcKeySpec("log", "Logaritmo base 10", CalcButtonRole.SCIENTIFIC, "calc_log") { onMathFunction("log(") },
                CalcKeySpec("log₂", "Logaritmo base 2", CalcButtonRole.SCIENTIFIC, "calc_log2") { onMathFunction("log2(") },
                CalcKeySpec("%", "Porcentaje", CalcButtonRole.CONSTANT, "calc_percent", onPercent),
                CalcKeySpec("π", "Constante pi", CalcButtonRole.CONSTANT, "calc_pi") { onMathFunction("π") },
                CalcKeySpec("e", "Constante e", CalcButtonRole.CONSTANT, "calc_e") { onMathFunction("e") },
                CalcKeySpec("a/b", "Barra de fracción", CalcButtonRole.OPERATOR, "calc_fraction", onFraction)
            ),
            listOf(
                CalcKeySpec("x", "Incógnita x para polinomios y ecuaciones", CalcButtonRole.ALGEBRA, "calc_var_x") { onVariable("x") },
                CalcKeySpec("y", "Variable y", CalcButtonRole.ALGEBRA, "calc_var_y") { onVariable("y") },
                CalcKeySpec("=", "Signo igual para ecuaciones", CalcButtonRole.EQUATION_EQUALS, "calc_eq_equals", onEquationEquals),
                CalcKeySpec("DEL", "Borrar último elemento", CalcButtonRole.CLEAR, "calc_del", onBackspace),
                CalcKeySpec("AC", "Limpiar toda la calculadora", CalcButtonRole.CLEAR, "calc_ac", onClearAll),
                CalcKeySpec("÷", "Dividir", CalcButtonRole.OPERATOR, "calc_div") { onOperator("÷") }
            ),
            listOf(
                CalcKeySpec("≤", "Menor o igual", CalcButtonRole.ALGEBRA, "calc_le") { onComparison("≤") },
                CalcKeySpec("≥", "Mayor o igual", CalcButtonRole.ALGEBRA, "calc_ge") { onComparison("≥") },
                CalcKeySpec("7", "Siete", CalcButtonRole.DIGIT, "calc_7") { onDigit("7") },
                CalcKeySpec("8", "Ocho", CalcButtonRole.DIGIT, "calc_8") { onDigit("8") },
                CalcKeySpec("9", "Nueve", CalcButtonRole.DIGIT, "calc_9") { onDigit("9") },
                CalcKeySpec("×", "Multiplicar", CalcButtonRole.OPERATOR, "calc_mul") { onOperator("×") }
            ),
            listOf(
                CalcKeySpec("<", "Menor que", CalcButtonRole.ALGEBRA, "calc_lt") { onComparison("<") },
                CalcKeySpec(">", "Mayor que", CalcButtonRole.ALGEBRA, "calc_gt") { onComparison(">") },
                CalcKeySpec("4", "Cuatro", CalcButtonRole.DIGIT, "calc_4") { onDigit("4") },
                CalcKeySpec("5", "Cinco", CalcButtonRole.DIGIT, "calc_5") { onDigit("5") },
                CalcKeySpec("6", "Seis", CalcButtonRole.DIGIT, "calc_6") { onDigit("6") },
                CalcKeySpec("−", "Restar", CalcButtonRole.OPERATOR, "calc_sub") { onOperator("-") }
            ),
            listOf(
                CalcKeySpec("≠", "Distinto de", CalcButtonRole.ALGEBRA, "calc_neq") { onComparison("≠") },
                CalcKeySpec(";", "Separador de sistema de ecuaciones", CalcButtonRole.ALGEBRA, "calc_semicolon", onSemicolon),
                CalcKeySpec("1", "Uno", CalcButtonRole.DIGIT, "calc_1") { onDigit("1") },
                CalcKeySpec("2", "Dos", CalcButtonRole.DIGIT, "calc_2") { onDigit("2") },
                CalcKeySpec("3", "Tres", CalcButtonRole.DIGIT, "calc_3") { onDigit("3") },
                CalcKeySpec("+", "Sumar", CalcButtonRole.OPERATOR, "calc_add") { onOperator("+") }
            ),
            listOf(
                CalcKeySpec("(−)", "Cambiar signo", CalcButtonRole.OPERATOR, "calc_sign", onToggleSign),
                CalcKeySpec("(", "Abrir paréntesis", CalcButtonRole.OPERATOR, "calc_open_paren") { onOperator("(") },
                CalcKeySpec(")", "Cerrar paréntesis", CalcButtonRole.OPERATOR, "calc_close_paren") { onOperator(")") },
                CalcKeySpec("0", "Cero", CalcButtonRole.DIGIT, "calc_0") { onDigit("0") },
                CalcKeySpec(".", "Punto decimal", CalcButtonRole.OPERATOR, "calc_dot", onDot),
                CalcKeySpec("=", "Calcular resultado", CalcButtonRole.EQUALS, "calc_equals", onEquals)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("scientific_calculator_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Touch & Phone-Keyboard Editable Calculator Display Box
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = extraColors.formulaSurface,
            border = BorderStroke(
                1.dp,
                if (calcState.errorMessage != null) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                } else {
                    extraColors.cardBorder
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onToggleAngleUnit,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .testTag("calc_angle_unit_toggle")
                                .semantics {
                                    contentDescription = if (angleUnit == AngleUnit.DEG) {
                                        "Unidad angular grados. Toca para cambiar a radianes"
                                    } else {
                                        "Unidad angular radianes. Toca para cambiar a grados"
                                    }
                                }
                        ) {
                            Text(
                                text = angleUnit.shortLabel,
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }

                        if (hasMemory) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = extraColors.emeraldContainer,
                                border = BorderStroke(1.dp, extraColors.emeraldBorder),
                                modifier = Modifier.testTag("calc_memory_badge")
                            ) {
                                Text(
                                    text = "M=${MathEngine.formatDecimal(memoryValue)}",
                                    fontFamily = IbmPlexMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extraColors.onEmeraldContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "Toca para editar con teclado",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (calcState.expressionLabel.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = calcState.expressionLabel,
                            fontFamily = IbmPlexMonoFontFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1
                        )
                    }
                }

                val displayLen = calcState.displayText.length
                var imeComposition by remember { mutableStateOf<TextRange?>(null) }
                var lastImeSyncedText by remember { mutableStateOf(calcState.displayText) }
                if (calcState.displayText != lastImeSyncedText) {
                    imeComposition = null
                    lastImeSyncedText = calcState.displayText
                }
                val fieldValue = TextFieldValue(
                    text = calcState.displayText,
                    selection = TextRange(
                        calcState.selectionStart.coerceIn(0, displayLen),
                        calcState.selectionEnd.coerceIn(0, displayLen)
                    ),
                    composition = if (calcState.justSolved) null else imeComposition
                )

                BasicTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        imeComposition = next.composition
                        lastImeSyncedText = next.text
                        if (next.text != calcState.displayText) {
                            onDisplayEdited(next.text, next.selection.start, next.selection.end)
                        } else {
                            onDisplaySelectionChanged(next.selection.start, next.selection.end)
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = IbmPlexMonoFontFamily,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onEquals() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("calc_display_text")
                        .semantics {
                            contentDescription = "Pantalla editable de calculadora: ${calcState.displayText}"
                        }
                )

                if (calcState.errorMessage != null) {
                    Text(
                        text = calcState.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_error_text")
                    )
                }
            }
        }

        // 6-Column All-Visible Scientific Keypad
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { rowSpecs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowSpecs.forEach { key ->
                        val (bg, fg) = when (key.role) {
                            CalcButtonRole.MEMORY -> extraColors.calcMemoryBg to extraColors.calcMemoryFg
                            CalcButtonRole.SCIENTIFIC -> extraColors.calcSciBg to extraColors.calcSciFg
                            CalcButtonRole.CONSTANT -> extraColors.calcConstBg to extraColors.calcConstFg
                            CalcButtonRole.ALGEBRA -> extraColors.calcAlgebraBg to extraColors.calcAlgebraFg
                            CalcButtonRole.NEUTRAL -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
                            CalcButtonRole.CLEAR -> extraColors.calcClearBg to extraColors.calcClearFg
                            CalcButtonRole.DIGIT -> extraColors.calcDigitBg to extraColors.calcDigitFg
                            CalcButtonRole.OPERATOR -> extraColors.calcOpBg to extraColors.calcOpFg
                            CalcButtonRole.EQUALS -> extraColors.calcEqualsBg to extraColors.calcEqualsFg
                            CalcButtonRole.EQUATION_EQUALS -> extraColors.calcEqBg to extraColors.calcEqFg
                        }

                        Surface(
                            onClick = key.onClick,
                            shape = RoundedCornerShape(9.dp),
                            color = bg,
                            border = if (key.role == CalcButtonRole.EQUALS ||
                                key.role == CalcButtonRole.EQUATION_EQUALS ||
                                key.role == CalcButtonRole.SCIENTIFIC
                            ) {
                                null
                            } else {
                                BorderStroke(1.dp, extraColors.cardBorder)
                            },
                            modifier = Modifier
                                .weight(key.weight)
                                .heightIn(min = 48.dp)
                                .testTag(key.testTag)
                                .semantics { contentDescription = key.description }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = key.label,
                                    fontFamily = IbmPlexMonoFontFamily,
                                    fontSize = when {
                                        key.label.length >= 3 -> 11.5.sp
                                        key.label.length == 2 -> 13.sp
                                        key.role == CalcButtonRole.DIGIT ||
                                            key.role == CalcButtonRole.EQUALS ||
                                            key.role == CalcButtonRole.EQUATION_EQUALS -> 16.sp
                                        else -> 14.5.sp
                                    },
                                    fontWeight = if (key.role == CalcButtonRole.DIGIT ||
                                        key.role == CalcButtonRole.EQUALS ||
                                        key.role == CalcButtonRole.EQUATION_EQUALS
                                    ) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.SemiBold
                                    },
                                    color = fg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
