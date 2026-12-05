package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.math.MathEngine
import com.example.model.AngleUnit
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors
import kotlin.math.abs

data class MathKeyDef(
    val label: String,
    val insert: String,
    val description: String,
    val cursorOffset: Int = 0
)

private val KEY_GROUPS: List<Pair<String, List<MathKeyDef>>> = listOf(
    "Operaciones y Fracciones" to listOf(
        MathKeyDef("a/b", "/", "Insertar barra de fracción"),
        MathKeyDef("+", " + ", "Insertar suma"),
        MathKeyDef("−", " − ", "Insertar resta"),
        MathKeyDef("×", " × ", "Insertar multiplicación"),
        MathKeyDef("÷", " ÷ ", "Insertar división"),
        MathKeyDef("=", " = ", "Insertar signo igual"),
        MathKeyDef(";", "; ", "Separar ecuaciones del sistema"),
        MathKeyDef("( )", "()", "Insertar paréntesis", -1)
    ),
    "Potencias, Raíces y Constantes" to listOf(
        MathKeyDef("x", "x", "Insertar variable x"),
        MathKeyDef("y", "y", "Insertar variable y"),
        MathKeyDef("x²", "²", "Insertar al cuadrado"),
        MathKeyDef("x³", "³", "Insertar al cubo"),
        MathKeyDef("xⁿ", "^", "Insertar exponente"),
        MathKeyDef("10ⁿ", "10^()", "Insertar potencia de diez", -1),
        MathKeyDef("x⁻¹", "^(-1)", "Insertar inverso multiplicativo"),
        MathKeyDef("n!", "!", "Insertar factorial"),
        MathKeyDef("√", "√()", "Insertar raíz cuadrada", -1),
        MathKeyDef("∛", "∛()", "Insertar raíz cúbica", -1),
        MathKeyDef("π", "π", "Insertar constante pi"),
        MathKeyDef("e", "e", "Insertar constante e")
    ),
    "Funciones, Porcentaje y Comparación" to listOf(
        MathKeyDef("sin", "sin()", "Insertar seno", -1),
        MathKeyDef("cos", "cos()", "Insertar coseno", -1),
        MathKeyDef("tan", "tan()", "Insertar tangente", -1),
        MathKeyDef("|x|", "||", "Insertar valor absoluto", -1),
        MathKeyDef("ln", "ln()", "Insertar logaritmo natural", -1),
        MathKeyDef("log", "log()", "Insertar logaritmo base 10", -1),
        MathKeyDef("log₂", "log2()", "Insertar logaritmo base 2", -1),
        MathKeyDef("%", "%", "Insertar porcentaje"),
        MathKeyDef("≤", " ≤ ", "Insertar menor o igual"),
        MathKeyDef("≥", " ≥ ", "Insertar mayor o igual"),
        MathKeyDef("≠", " ≠ ", "Insertar distinto de")
    )
)

@Composable
fun MathKeyboard(
    onInsert: (String, Int) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    memoryValue: Double = 0.0,
    angleUnit: AngleUnit = AngleUnit.DEG,
    onToggleAngleUnit: () -> Unit = {},
    onMemoryClear: () -> Unit = {},
    onMemoryRead: () -> Unit = {},
    onMemoryAdd: () -> Unit = {},
    onMemorySubtract: () -> Unit = {},
    onMemoryStore: () -> Unit = {},
    onToggleSign: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val hasMemory = abs(memoryValue) > 1e-12

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("math_keyboard"),
        shape = RoundedCornerShape(12.dp),
        color = extraColors.formulaSurface,
        border = BorderStroke(1.dp, extraColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Teclado",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = onToggleAngleUnit,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .testTag("angle_unit_toggle")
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("memory_indicator_badge")
                        ) {
                            Text(
                                text = "M=${MathEngine.formatDecimal(memoryValue)}",
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onBackspace,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("keyboard_backspace_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "Borrar último carácter",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Borrar", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("keyboard_clear_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, extraColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CleaningServices,
                            contentDescription = "Limpiar entrada matemática",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Limpiar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Scientific Memory Registers Row (MC, MR, M+, M-, MS)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Memoria científica",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val memoryButtons = listOf(
                        Triple("MC", "Borrar memoria", Pair("memory_clear_button", onMemoryClear)),
                        Triple("MR", "Recuperar memoria", Pair("memory_read_button", onMemoryRead)),
                        Triple("M+", "Sumar resultado a memoria", Pair("memory_add_button", onMemoryAdd)),
                        Triple("M−", "Restar resultado de memoria", Pair("memory_subtract_button", onMemorySubtract)),
                        Triple("MS", "Guardar resultado en memoria", Pair("memory_store_button", onMemoryStore))
                    )
                    memoryButtons.forEach { (label, desc, tagAndAction) ->
                        val (tag, action) = tagAndAction
                        OutlinedButton(
                            onClick = action,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag(tag)
                                .semantics { contentDescription = desc },
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (hasMemory && (label == "MC" || label == "MR")) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    extraColors.cardBorder
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (hasMemory && label == "MR") {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(
                                text = label,
                                fontFamily = IbmPlexMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            KEY_GROUPS.forEachIndexed { groupIndex, (groupTitle, keys) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = groupTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val rows = keys.chunked(4)
                    rows.forEachIndexed { rowIdx, rowKeys ->
                        val isLastRowOfLastGroup =
                            groupIndex == KEY_GROUPS.lastIndex && rowIdx == rows.lastIndex && rowKeys.size == 3
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowKeys.forEach { keyDef ->
                                OutlinedButton(
                                    onClick = { onInsert(keyDef.insert, keyDef.cursorOffset) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .semantics { contentDescription = keyDef.description },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, extraColors.cardBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Text(
                                        text = keyDef.label,
                                        fontFamily = IbmPlexMonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (isLastRowOfLastGroup) {
                                OutlinedButton(
                                    onClick = onToggleSign,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("toggle_sign_button")
                                        .semantics { contentDescription = "Cambiar signo de la expresión" },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, extraColors.cardBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Text(
                                        text = "(−)",
                                        fontFamily = IbmPlexMonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
