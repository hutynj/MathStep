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
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalMathStepColors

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
        MathKeyDef("−", " - ", "Insertar resta"),
        MathKeyDef("×", "*", "Insertar multiplicación"),
        MathKeyDef("=", " = ", "Insertar signo igual"),
        MathKeyDef(";", "; ", "Separar ecuaciones del sistema"),
        MathKeyDef("( )", "()", "Insertar paréntesis", -1),
        MathKeyDef("frac", "\\frac{}{}", "Insertar fracción LaTeX", -3)
    ),
    "Potencias, Raíces y Variables" to listOf(
        MathKeyDef("x", "x", "Insertar variable x"),
        MathKeyDef("y", "y", "Insertar variable y"),
        MathKeyDef("x²", "^2", "Insertar al cuadrado"),
        MathKeyDef("xⁿ", "^", "Insertar exponente"),
        MathKeyDef("√", "sqrt()", "Insertar raíz cuadrada", -1),
        MathKeyDef("|x|", "abs()", "Insertar valor absoluto", -1),
        MathKeyDef("π", "pi", "Insertar constante pi"),
        MathKeyDef("e", "e", "Insertar constante e")
    ),
    "Funciones y Comparación" to listOf(
        MathKeyDef("sin", "sin()", "Insertar seno", -1),
        MathKeyDef("cos", "cos()", "Insertar coseno", -1),
        MathKeyDef("tan", "tan()", "Insertar tangente", -1),
        MathKeyDef("ln", "ln()", "Insertar logaritmo natural", -1),
        MathKeyDef("log", "log()", "Insertar logaritmo base 10", -1),
        MathKeyDef("≤", " <= ", "Insertar menor o igual"),
        MathKeyDef("≥", " >= ", "Insertar mayor o igual"),
        MathKeyDef("≠", " != ", "Insertar distinto de")
    )
)

@Composable
fun MathKeyboard(
    onInsert: (String, Int) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current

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
                Text(
                    text = "Teclado matemático",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onBackspace,
                        modifier = Modifier
                            .heightIn(min = 38.dp)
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
                            .heightIn(min = 38.dp)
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

            KEY_GROUPS.forEach { (groupTitle, keys) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = groupTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    keys.chunked(4).forEach { rowKeys ->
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
                        }
                    }
                }
            }
        }
    }
}
