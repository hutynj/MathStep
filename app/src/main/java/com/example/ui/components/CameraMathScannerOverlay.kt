package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.OfflineOcrSolver
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraMathScannerOverlay(
    onDismiss: () -> Unit,
    onUseExpression: (expression: String, solveImmediately: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onDismiss)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedPermanently by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedPermanently = true
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var liveDetectedText by remember { mutableStateOf("") }
    var capturedDraftText by remember { mutableStateOf<String?>(null) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val offlineOcrSolver = remember(context) { OfflineOcrSolver(context) }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("camera_scanner_overlay"),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.96f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Permiso de cámara requerido",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "MathStep necesita acceso a la cámara para leer ecuaciones escritas a mano o impresas directamente con ML Kit en tu dispositivo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Cancelar")
                                }
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("camera_grant_permission_button")
                                ) {
                                    Text(if (permissionDeniedPermanently) "Reintentar" else "Permitir")
                                }
                            }
                        }
                    }
                }
            } else {
                val cameraController = remember(context) {
                    LifecycleCameraController(context).apply {
                        setEnabledUseCases(
                            CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
                        )
                    }
                }
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                val liveRecognizer = remember {
                    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                }
                val isAnalyzing = remember { AtomicBoolean(false) }
                val isDisposed = remember { AtomicBoolean(false) }
                val isReviewOpen = remember { AtomicBoolean(false) }
                val lastAnalysisMs = remember { AtomicLong(0L) }

                LaunchedEffect(capturedDraftText) {
                    isReviewOpen.set(capturedDraftText != null)
                }

                DisposableEffect(lifecycleOwner, cameraController) {
                    cameraController.bindToLifecycle(lifecycleOwner)
                    cameraController.setImageAnalysisAnalyzer(analysisExecutor) { imageProxy ->
                        val now = SystemClock.elapsedRealtime()
                        if (isDisposed.get() ||
                            isReviewOpen.get() ||
                            now - lastAnalysisMs.get() < 450L ||
                            !isAnalyzing.compareAndSet(false, true)
                        ) {
                            imageProxy.close()
                            return@setImageAnalysisAnalyzer
                        }
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            isAnalyzing.set(false)
                            imageProxy.close()
                            return@setImageAnalysisAnalyzer
                        }
                        lastAnalysisMs.set(now)
                        val inputImage = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )
                        liveRecognizer.process(inputImage)
                            .addOnSuccessListener { visionText ->
                                val normalized = OfflineOcrSolver.normalizeOcrMathText(visionText.text)
                                if (normalized.isNotBlank() && !isDisposed.get()) {
                                    liveDetectedText = normalized
                                }
                            }
                            .addOnCompleteListener {
                                isAnalyzing.set(false)
                                imageProxy.close()
                            }
                    }
                    onDispose {
                        isDisposed.set(true)
                        try {
                            cameraController.enableTorch(false)
                        } catch (_: Exception) {
                        }
                        try {
                            cameraController.clearImageAnalysisAnalyzer()
                            cameraController.unbind()
                        } catch (_: Exception) {
                        }
                        try {
                            liveRecognizer.close()
                        } catch (_: Exception) {
                        }
                        analysisExecutor.shutdownNow()
                    }
                }

                // Live CameraX Preview
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = cameraController
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top Bar Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("camera_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cerrar escáner de cámara",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        Text(
                            text = "Enfoca tu ecuación escrita a mano",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        IconButton(
                            onClick = {
                                val hasFlash = try {
                                    cameraController.cameraInfo?.hasFlashUnit() == true
                                } catch (_: Exception) {
                                    false
                                }
                                if (hasFlash) {
                                    val next = !torchEnabled
                                    try {
                                        cameraController.enableTorch(next)
                                        torchEnabled = next
                                    } catch (_: Exception) {
                                        torchEnabled = false
                                    }
                                } else {
                                    torchEnabled = false
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("camera_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                contentDescription = if (torchEnabled) "Apagar linterna" else "Encender linterna",
                                tint = if (torchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Bottom Live Preview + Capture / Review Sheet
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (captureError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = captureError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = capturedDraftText != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Texto matemático detectado (ML Kit)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Puedes tocar los números para ajustarlos antes de resolver.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = capturedDraftText.orEmpty(),
                                    onValueChange = { capturedDraftText = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("camera_detected_edit_field"),
                                    textStyle = TextStyle(
                                        fontFamily = IbmPlexMonoFontFamily,
                                        fontSize = 16.sp
                                    ),
                                    minLines = 1,
                                    maxLines = 3
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            capturedDraftText = null
                                            captureError = null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text("Reintentar")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val text = capturedDraftText.orEmpty().trim()
                                            if (text.isNotEmpty()) {
                                                onUseExpression(text, false)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("camera_use_text_button")
                                    ) {
                                        Text("Editar")
                                    }
                                    Button(
                                        onClick = {
                                            val text = capturedDraftText.orEmpty().trim()
                                            if (text.isNotEmpty()) {
                                                onUseExpression(text, true)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .heightIn(min = 48.dp)
                                            .testTag("camera_solve_now_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Resolver")
                                    }
                                }
                            }
                        }
                    }

                    if (capturedDraftText == null) {
                        if (liveDetectedText.isNotBlank()) {
                            Surface(
                                onClick = { capturedDraftText = liveDetectedText },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Lectura en vivo (toca para capturar)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = liveDetectedText,
                                            fontFamily = IbmPlexMonoFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Usar lectura en vivo",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Capture Photo Button
                        Button(
                            onClick = {
                                if (isProcessingCapture) return@Button
                                isProcessingCapture = true
                                captureError = null
                                val outFile = createScannerTempFile(context)
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                                cameraController.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            val uri: Uri = outputFileResults.savedUri ?: FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                outFile
                                            )
                                            scope.launch {
                                                val ocrRes = try {
                                                    offlineOcrSolver.extractMathExpression(uri)
                                                } finally {
                                                    outFile.delete()
                                                }
                                                isProcessingCapture = false
                                                ocrRes.fold(
                                                    onSuccess = { extracted ->
                                                        if (extracted.isNotBlank()) {
                                                            capturedDraftText = extracted
                                                        } else if (liveDetectedText.isNotBlank()) {
                                                            capturedDraftText = liveDetectedText
                                                        } else {
                                                            captureError = "No se detectó texto matemático claro. Acerca más la cámara e intenta otra vez."
                                                        }
                                                    },
                                                    onFailure = { err ->
                                                        if (liveDetectedText.isNotBlank()) {
                                                            capturedDraftText = liveDetectedText
                                                        } else {
                                                            captureError = err.localizedMessage
                                                                ?: "Error al procesar la imagen con ML Kit."
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            outFile.delete()
                                            isProcessingCapture = false
                                            if (liveDetectedText.isNotBlank()) {
                                                capturedDraftText = liveDetectedText
                                            } else {
                                                captureError = "No se pudo capturar la foto: ${exception.message ?: "error de cámara"}"
                                            }
                                        }
                                    }
                                )
                            },
                            enabled = !isProcessingCapture,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("camera_capture_button")
                        ) {
                            if (isProcessingCapture) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Procesando escritura...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = "Capturar ejercicio matemático",
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Capturar y leer", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun createScannerTempFile(context: Context): File {
    val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
    dir.listFiles()?.forEach { file ->
        if (file.lastModified() < cutoff) {
            file.delete()
        }
    }
    return File(dir, "mlkit_scan_${System.currentTimeMillis()}.jpg")
}
