package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.MathSolution
import com.example.model.MathSolutionJson
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "AiMathSolver"

class AiMathSolver(private val appContext: Context) {

    private val solutionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Título breve en español"),
            "topic" to Schema.string(description = "Área, ej.: Álgebra, Cálculo"),
            "problemLatex" to Schema.string(description = "Enunciado en LaTeX puro"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "ruleApplied" to Schema.string(),
                        "explanation" to Schema.string(),
                        "mathLatex" to Schema.string(),
                        "simplificationNote" to Schema.string()
                    ),
                    optionalProperties = listOf("simplificationNote")
                ),
                description = "Pasos secuenciales (mínimo 6)"
            ),
            "exactResultLatex" to Schema.string(description = "Resultado final en LaTeX puro"),
            "decimalApproximation" to Schema.string(),
            "fullNumberLatex" to Schema.string(description = "Valor numérico exacto en LaTeX"),
            "powerFormLatex" to Schema.string(description = "Equivalente en potencias o forma exacta en LaTeX"),
            "isOnlyPowersResult" to Schema.boolean(),
            "graphSpec" to Schema.obj(
                properties = mapOf(
                    "xRange" to Schema.array(items = Schema.double()),
                    "yRange" to Schema.array(items = Schema.double()),
                    "functions" to Schema.array(
                        items = Schema.obj(
                            properties = mapOf(
                                "expr" to Schema.string(),
                                "latex" to Schema.string(),
                                "label" to Schema.string(),
                                "color" to Schema.string()
                            )
                        )
                    ),
                    "points" to Schema.array(
                        items = Schema.obj(
                            properties = mapOf(
                                "x" to Schema.double(),
                                "y" to Schema.double(),
                                "label" to Schema.string(),
                                "kind" to Schema.enumeration(
                                    values = listOf("vertex", "intersection", "x-intercept", "y-intercept", "other")
                                )
                            )
                        )
                    )
                ),
                optionalProperties = listOf("points")
            )
        ),
        optionalProperties = listOf(
            "decimalApproximation",
            "fullNumberLatex",
            "powerFormLatex",
            "isOnlyPowersResult",
            "graphSpec"
        )
    )

    // Primary ultra-fast model: gemini-3.5-flash-lite eliminates thinking pauses for 1-3s responses.
    private val primaryUltraFastModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = solutionSchema
            maxOutputTokens = 1400
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = config
        )
    }

    // Secondary reasoning fallback: gemini-3.8-flash with LOW thinking if flash-lite fails.
    private val reasoningFallbackModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = solutionSchema
            maxOutputTokens = 1600
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.LOW
                includeThoughts = false
            }
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config
        )
    }

    suspend fun solve(
        promptText: String,
        imageUri: Uri?,
        onlyPowers: Boolean = false,
        onProgress: (statusMessage: String, stepsGenerated: Int) -> Unit = { _, _ -> }
    ): Result<MathSolution> {
        return try {
            val bitmap = if (imageUri != null) {
                onProgress("Preparando imagen...", 0)
                decodeAndScaleBitmap(imageUri)
            } else {
                null
            }

            val instructions = buildInstructions(promptText, onlyPowers)
            val requestContent = content {
                if (bitmap != null) image(bitmap)
                text(instructions)
            }

            onProgress("Conectando con Gemini Flash-Lite...", 0)

            val jsonText = try {
                streamModelResponse(
                    model = primaryUltraFastModel,
                    requestContent = requestContent,
                    timeoutMs = 30_000L,
                    onProgress = onProgress
                )
            } catch (primaryErr: Exception) {
                if (primaryErr is CancellationException && primaryErr !is TimeoutCancellationException) {
                    throw primaryErr
                }
                Log.w(TAG, "gemini-3.5-flash-lite failed or timed out, falling back to gemini-3.8-flash", primaryErr)
                onProgress("Cambiando a Gemini Flash...", 0)
                streamModelResponse(
                    model = reasoningFallbackModel,
                    requestContent = requestContent,
                    timeoutMs = 30_000L,
                    onProgress = onProgress
                )
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("El modelo devolvió una respuesta vacía."))
            }

            onProgress("Formateando solución...", 6)

            val normalizedJson = extractJsonObject(jsonText)
            val jsonObject = JSONObject(normalizedJson)
            val parsed = MathSolutionJson.fromJson(
                obj = jsonObject,
                fallbackId = "ai-${System.currentTimeMillis()}"
            )
            val solution = if (onlyPowers) {
                val powDisplay = parsed.powerFormLatex ?: parsed.exactResultLatex
                parsed.copy(
                    exactResultLatex = powDisplay,
                    powerFormLatex = powDisplay,
                    fullNumberLatex = null,
                    decimalApproximation = null,
                    representedValue = null,
                    isOnlyPowersResult = true
                )
            } else {
                parsed.copy(
                    fullNumberLatex = parsed.fullNumberLatex ?: parsed.exactResultLatex,
                    isOnlyPowersResult = false
                )
            }

            if (solution.steps.isEmpty() || solution.exactResultLatex.isBlank()) {
                return Result.failure(IllegalStateException("No pudimos interpretar los pasos de la solución."))
            }

            Result.success(solution)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI math generation timed out", e)
            Result.failure(Exception("La IA tardó demasiado en responder. Intenta de nuevo o usa una foto más nítida."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            Result.failure(
                Exception(e.localizedMessage ?: "Error al resolver el ejercicio con Gemini AI.")
            )
        }
    }

    private suspend fun streamModelResponse(
        model: GenerativeModel,
        requestContent: Content,
        timeoutMs: Long,
        onProgress: (statusMessage: String, stepsGenerated: Int) -> Unit
    ): String {
        val accumulated = StringBuilder()
        var lastReportedSteps = -1
        var firstChunkSeen = false

        withTimeout(timeoutMs) {
            model.generateContentStream(requestContent).collect { chunk ->
                val chunkText = chunk.text.orEmpty()
                if (chunkText.isNotEmpty()) {
                    accumulated.append(chunkText)
                    if (!firstChunkSeen) {
                        firstChunkSeen = true
                        onProgress("Analizando planteamiento...", 0)
                    }
                    val stepCount = STEP_NUMBER_REGEX.findAll(accumulated).count()
                    if (stepCount > lastReportedSteps) {
                        lastReportedSteps = stepCount
                        val msg = if (stepCount > 0) {
                            "Generando paso $stepCount..."
                        } else {
                            "Analizando planteamiento..."
                        }
                        onProgress(msg, stepCount)
                    }
                    if (accumulated.contains("\"exactResultLatex\"") && lastReportedSteps >= 1) {
                        onProgress("Verificando resultado final...", lastReportedSteps)
                    }
                }
            }
        }
        return accumulated.toString().trim()
    }

    private fun buildInstructions(promptText: String, onlyPowers: Boolean): String = buildString {
        appendLine("Tutor STEM en español. Responde JSON ultra conciso:")
        appendLine("1. 6 pasos claros y cortos (máx. 12 palabras por explanation).")
        appendLine("2. Simplifica fracciones por MCD antes de decimales.")
        appendLine("3. LaTeX puro en problemLatex, mathLatex, exactResultLatex, fullNumberLatex y powerFormLatex (sin $, $$ ni ```).")
        if (onlyPowers) {
            appendLine("4. SOLO POTENCIAS: resultado final solo en potencias (ej. '7^{2}'). Sin decimales ni fullNumberLatex. isOnlyPowersResult=true.")
        } else {
            appendLine("4. COMPLETO: exactResultLatex y fullNumberLatex con el valor exacto; si aplica, powerFormLatex con la potencia equivalente. isOnlyPowersResult=false.")
        }
        appendLine("5. Omite graphSpec salvo ecuaciones o funciones con x/y.")
        appendLine("6. Solo JSON válido.")
        if (promptText.isNotBlank()) {
            appendLine()
            appendLine("Ejercicio: ${promptText.trim()}")
        } else {
            appendLine()
            appendLine("Transcribe el ejercicio de la imagen en problemLatex y resuélvelo.")
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val first = trimmed.indexOf('{')
        val last = trimmed.lastIndexOf('}')
        return if (first >= 0 && last > first) {
            trimmed.substring(first, last + 1)
        } else {
            trimmed
        }
    }

    private suspend fun decodeAndScaleBitmap(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val raw = appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: throw IllegalArgumentException("No se pudo leer la imagen seleccionada.")

        val maxDim = 768
        val largest = max(raw.width, raw.height)
        if (largest <= maxDim) return@withContext raw

        val scale = maxDim.toFloat() / largest.toFloat()
        val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
        val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(raw, targetW, targetH, true)
    }

    companion object {
        private val STEP_NUMBER_REGEX = Regex("\"stepNumber\"\\s*:\\s*\\d+")
    }
}
