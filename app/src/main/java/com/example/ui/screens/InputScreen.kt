package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.InputMode
import com.example.MathStepUiState
import com.example.SolutionUiState
import com.example.ui.components.OrbitLoadingIndicator
import com.example.ui.components.ScientificCalculatorPanel
import com.example.ui.theme.LocalMathStepColors

@Composable
fun InputScreen(
    uiState: MathStepUiState,
    onModeChange: (InputMode) -> Unit,
    onToggleAngleUnit: () -> Unit = {},
    onImageSelected: (Uri?) -> Unit,
    onImageNoteChange: (String) -> Unit,
    onToggleSymbolicForm: () -> Unit,
    onSolve: () -> Unit,
    onCalcDigit: (String) -> Unit = {},
    onCalcDot: () -> Unit = {},
    onCalcOperator: (String) -> Unit = {},
    onCalcVariable: (String) -> Unit = {},
    onCalcFraction: () -> Unit = {},
    onCalcMathFunction: (String) -> Unit = {},
    onCalcSquare: () -> Unit = {},
    onCalcCube: () -> Unit = {},
    onCalcPower: () -> Unit = {},
    onCalcInverse: () -> Unit = {},
    onCalcTenPower: () -> Unit = {},
    onCalcFactorial: () -> Unit = {},
    onCalcPercent: () -> Unit = {},
    onCalcComparison: (String) -> Unit = {},
    onCalcSemicolon: () -> Unit = {},
    onCalcToggleSign: () -> Unit = {},
    onCalcClearEntry: () -> Unit = {},
    onCalcClearAll: () -> Unit = {},
    onCalcBackspace: () -> Unit = {},
    onCalcEquals: () -> Unit = {},
    onCalcEquationEquals: () -> Unit = {},
    onCalcMemoryClear: () -> Unit = {},
    onCalcMemoryRead: () -> Unit = {},
    onCalcMemoryAdd: () -> Unit = {},
    onCalcMemorySubtract: () -> Unit = {},
    onCalcMemoryStore: () -> Unit = {},
    onCalcDisplayEdited: (String, Int, Int) -> Unit = { _, _, _ -> },
    onCalcDisplaySelectionChanged: (Int, Int) -> Unit = { _, _ -> },
    onOpenCameraScanner: () -> Unit = {},
    onExtractOcrFromImage: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val isLoading = uiState.solutionState is SolutionUiState.Loading

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImageSelected(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Hero Header
        Text(
            text = "Resolución paso a paso y calculadora científica",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        // Main Input Panel Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extraColors.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 2-way Mode Switcher (Calculadora | Imagen)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeTabButton(
                            selected = uiState.inputMode == InputMode.TEXT,
                            label = "Calculadora",
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Calculate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onClick = { onModeChange(InputMode.TEXT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_text_tab")
                        )
                        ModeTabButton(
                            selected = uiState.inputMode == InputMode.IMAGE,
                            label = "Imagen",
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onClick = { onModeChange(InputMode.IMAGE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_image_tab")
                        )
                    }
                }

                when (uiState.inputMode) {
                    InputMode.TEXT -> {
                        ScientificCalculatorPanel(
                            calcState = uiState.calcState,
                                memoryValue = uiState.memoryValue,
                                angleUnit = uiState.angleUnit,
                                onToggleAngleUnit = onToggleAngleUnit,
                                onDisplayEdited = onCalcDisplayEdited,
                                onDisplaySelectionChanged = onCalcDisplaySelectionChanged,
                                onDigit = onCalcDigit,
                                onDot = onCalcDot,
                                onOperator = onCalcOperator,
                                onVariable = onCalcVariable,
                                onFraction = onCalcFraction,
                                onMathFunction = onCalcMathFunction,
                                onSquare = onCalcSquare,
                                onCube = onCalcCube,
                                onPower = onCalcPower,
                                onInverse = onCalcInverse,
                                onTenPower = onCalcTenPower,
                                onFactorial = onCalcFactorial,
                                onPercent = onCalcPercent,
                                onComparison = onCalcComparison,
                                onSemicolon = onCalcSemicolon,
                                onToggleSign = onCalcToggleSign,
                                onClearEntry = onCalcClearEntry,
                                onClearAll = onCalcClearAll,
                                onBackspace = onCalcBackspace,
                                onEquals = onCalcEquals,
                                onEquationEquals = onCalcEquationEquals,
                                onMemoryClear = onCalcMemoryClear,
                                onMemoryRead = onCalcMemoryRead,
                                onMemoryAdd = onCalcMemoryAdd,
                                onMemorySubtract = onCalcMemorySubtract,
                                onMemoryStore = onCalcMemoryStore
                        )
                    }
                    InputMode.IMAGE -> {
                    // Image Input Mode
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (uiState.offlineMode) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = "Sin conexión",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Sin conexión (modo offline automático): las fotos se leen en el dispositivo con OCR local.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        val dashColor = MaterialTheme.colorScheme.outlineVariant
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .drawBehind {
                                    drawRoundRect(
                                        color = dashColor,
                                        style = Stroke(
                                            width = 2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                        ),
                                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                                    )
                                }
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.selectedImageUri != null) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = uiState.selectedImageUri,
                                        contentDescription = "Vista previa del ejercicio seleccionado",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(210.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(
                                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                                    )
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Cambiar foto", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = { onImageSelected(null) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Quitar foto",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Quitar", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onExtractOcrFromImage,
                                        enabled = !uiState.isExtractingOcr,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("extract_ocr_button"),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    ) {
                                        if (uiState.isExtractingOcr) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Leyendo texto manuscrito...", style = MaterialTheme.typography.labelMedium)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.DocumentScanner,
                                                contentDescription = "Extraer texto matemático con ML Kit",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Extraer texto y editar (ML Kit)", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(36.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Escanea o sube una foto de tu ejercicio",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Usa la cámara en vivo con ML Kit para problemas escritos a mano o elige una foto de tu galería.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(
                                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                                    )
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 46.dp)
                                                .testTag("pick_photo_button"),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                                contentDescription = "Elegir de galería",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Galería", style = MaterialTheme.typography.labelMedium)
                                        }

                                        OutlinedButton(
                                            onClick = onOpenCameraScanner,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 46.dp)
                                                .testTag("take_photo_button"),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CameraAlt,
                                                contentDescription = "Escanear con cámara ML Kit",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Cámara", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Nota o indicación adicional (opcional)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = uiState.imageNote,
                                onValueChange = onImageNoteChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("image_note_input"),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "Ej.: Resuelve por sustitución o grafica la función",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }
                    }
                }

                if (uiState.inputValidationError != null) {
                    Text(
                        text = uiState.inputValidationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(color = extraColors.cardBorder)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onToggleSymbolicForm,
                        shape = RoundedCornerShape(10.dp),
                        color = extraColors.formulaSurface,
                        border = BorderStroke(
                            1.dp,
                            if (uiState.preferSymbolicForm) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                extraColors.cardBorder
                            }
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Solo potencias (ej. 7², 2×5³)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Switch(
                                checked = uiState.preferSymbolicForm,
                                onCheckedChange = { onToggleSymbolicForm() },
                                modifier = Modifier.testTag("symbolic_form_switch")
                            )
                        }
                    }

                    if (uiState.offlineMode) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("passive_offline_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = "Sin conexión a internet",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (uiState.inputMode == InputMode.TEXT) {
                                        "Modo offline automático: la calculadora científica y los pasos funcionan 100% sin conexión."
                                    } else {
                                        "Sin conexión: modo offline activo automáticamente (resolución local instantánea)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSolve,
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("solve_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (isLoading) {
                            OrbitLoadingIndicator(
                                size = 26.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Resolviendo...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Resolver paso a paso", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTabButton(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
        tonalElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            icon()
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
