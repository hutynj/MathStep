package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiMathSolver
import com.example.data.SessionPreferencesRepository
import com.example.math.MathEngine
import com.example.math.MathEval
import com.example.model.MathOperatorDef
import com.example.model.MathSolution
import com.example.model.QuickExample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    ENTRADA,
    SOLUCION,
    GRAFICA,
    HISTORIAL
}

enum class InputMode {
    TEXT,
    IMAGE
}

sealed interface SolutionUiState {
    data object Idle : SolutionUiState
    data class Loading(
        val statusMessage: String = "Conectando con Gemini...",
        val stepsGenerated: Int = 0
    ) : SolutionUiState
    data class Success(val solution: MathSolution) : SolutionUiState
    data class Error(val message: String) : SolutionUiState
}

data class MathStepUiState(
    val currentTab: AppTab = AppTab.ENTRADA,
    val darkModeOverride: Boolean? = null,
    val inputMode: InputMode = InputMode.TEXT,
    val textFieldValue: TextFieldValue = TextFieldValue(""),
    val showKeyboard: Boolean = true,
    val selectedImageUri: Uri? = null,
    val imageNote: String = "",
    val inputValidationError: String? = null,
    val solutionState: SolutionUiState = SolutionUiState.Idle,
    val history: List<MathSolution> = emptyList(),
    val tutorialMode: Boolean = false,
    val guidedMode: Boolean = false,
    val visibleSteps: Int = 1,
    val preferSymbolicForm: Boolean = false,
    val activeOperatorDef: MathOperatorDef? = null,
    val customGraphExprInput: String = "",
    val activeCustomGraphExpr: String? = null,
    val customGraphError: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = SessionPreferencesRepository(application.applicationContext)
    private val aiSolver = AiMathSolver(application.applicationContext)
    private var solveJob: Job? = null

    private val solutionCache = object : LinkedHashMap<String, MathSolution>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MathSolution>?): Boolean {
            return size > 100
        }
    }

    private val _uiState = MutableStateFlow(MathStepUiState())
    val uiState: StateFlow<MathStepUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.darkModeFlow.collect { savedDark ->
                _uiState.update { it.copy(darkModeOverride = savedDark) }
            }
        }
        viewModelScope.launch {
            prefsRepo.historyFlow.collect { savedHistory ->
                _uiState.update { it.copy(history = savedHistory) }
            }
        }
        viewModelScope.launch {
            prefsRepo.preferPowerFormFlow.collect { savedPref ->
                _uiState.update { it.copy(preferSymbolicForm = savedPref) }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        val next = !currentlyDark
        _uiState.update { it.copy(darkModeOverride = next) }
        viewModelScope.launch {
            prefsRepo.setDarkMode(next)
        }
    }

    fun togglePreferSymbolicForm() {
        val state = _uiState.value
        val next = !state.preferSymbolicForm
        _uiState.update { it.copy(preferSymbolicForm = next) }
        viewModelScope.launch {
            prefsRepo.setPreferPowerForm(next)
        }
        val currentSuccess = state.solutionState as? SolutionUiState.Success
        if (currentSuccess != null) {
            val expr = state.textFieldValue.text.trim()
            if (state.inputMode == InputMode.TEXT && expr.isNotEmpty()) {
                val startNanos = System.nanoTime()
                val cacheKey = buildCacheKey(expr, next)
                val cached = lookupCachedSolution(cacheKey, expr, next)
                if (cached != null) {
                    val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                    recordSolution(
                        cached.copy(solveDurationMs = ms, solveSource = "Caché"),
                        switchToSolution = state.currentTab == AppTab.SOLUCION
                    )
                    return
                }
                val localSol = MathEngine.solveLocalMathProblem(
                    rawInput = expr,
                    preferSymbolicForm = false,
                    onlyPowers = next
                )
                if (localSol != null) {
                    val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                    val timed = localSol.copy(solveDurationMs = ms, solveSource = "Local")
                    solutionCache[cacheKey] = timed
                    recordSolution(timed, switchToSolution = state.currentTab == AppTab.SOLUCION)
                    return
                }
            }
            if (state.currentTab == AppTab.SOLUCION) {
                solve()
            }
        }
    }

    fun setInputMode(mode: InputMode) {
        _uiState.update { it.copy(inputMode = mode, inputValidationError = null) }
    }

    fun toggleKeyboard() {
        _uiState.update { it.copy(showKeyboard = !it.showKeyboard) }
    }

    fun updateTextFieldValue(value: TextFieldValue) {
        _uiState.update { it.copy(textFieldValue = value, inputValidationError = null) }
    }

    fun insertSymbol(snippet: String, cursorOffset: Int = 0) {
        _uiState.update { state ->
            val current = state.textFieldValue
            val text = current.text
            val start = current.selection.start.coerceIn(0, text.length)
            val end = current.selection.end.coerceIn(0, text.length)
            val minIdx = minOf(start, end)
            val maxIdx = maxOf(start, end)
            val updated = text.substring(0, minIdx) + snippet + text.substring(maxIdx)
            val newCursor = (minIdx + snippet.length + cursorOffset).coerceIn(0, updated.length)
            state.copy(
                textFieldValue = TextFieldValue(text = updated, selection = TextRange(newCursor)),
                inputValidationError = null
            )
        }
    }

    fun backspaceInput() {
        _uiState.update { state ->
            val current = state.textFieldValue
            val text = current.text
            if (text.isEmpty()) return@update state
            val start = current.selection.start.coerceIn(0, text.length)
            val end = current.selection.end.coerceIn(0, text.length)
            val minIdx = minOf(start, end)
            val maxIdx = maxOf(start, end)
            if (minIdx != maxIdx) {
                val updated = text.substring(0, minIdx) + text.substring(maxIdx)
                state.copy(
                    textFieldValue = TextFieldValue(updated, TextRange(minIdx)),
                    inputValidationError = null
                )
            } else if (minIdx > 0) {
                val updated = text.substring(0, minIdx - 1) + text.substring(minIdx)
                state.copy(
                    textFieldValue = TextFieldValue(updated, TextRange(minIdx - 1)),
                    inputValidationError = null
                )
            } else {
                state
            }
        }
    }

    fun clearInput() {
        _uiState.update {
            it.copy(
                textFieldValue = TextFieldValue(""),
                inputValidationError = null
            )
        }
    }

    fun setSelectedImage(uri: Uri?) {
        _uiState.update {
            it.copy(
                selectedImageUri = uri,
                inputMode = if (uri != null) InputMode.IMAGE else it.inputMode,
                inputValidationError = null
            )
        }
    }

    fun updateImageNote(note: String) {
        _uiState.update { it.copy(imageNote = note, inputValidationError = null) }
    }

    fun applyQuickExample(example: QuickExample) {
        solveJob?.cancel()
        val onlyPowers = _uiState.value.preferSymbolicForm
        val startNanos = System.nanoTime()
        val cacheKey = buildCacheKey(example.expression, onlyPowers)
        val cached = solutionCache[cacheKey]
        val resolved = if (cached != null) {
            val ms = (System.nanoTime() - startNanos) / 1_000_000.0
            cached.copy(solveDurationMs = ms, solveSource = "Caché")
        } else {
            MathEngine.solveLocalMathProblem(
                rawInput = example.expression,
                preferSymbolicForm = false,
                onlyPowers = onlyPowers
            )?.let { localSol ->
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                localSol.copy(solveDurationMs = ms, solveSource = "Local").also {
                    solutionCache[cacheKey] = it
                }
            }
        }
        _uiState.update {
            it.copy(
                inputMode = InputMode.TEXT,
                selectedImageUri = null,
                textFieldValue = TextFieldValue(
                    text = example.expression,
                    selection = TextRange(example.expression.length)
                ),
                inputValidationError = null
            )
        }
        if (resolved != null) {
            recordSolution(resolved, switchToSolution = true)
        }
    }

    fun cancelSolve() {
        solveJob?.cancel()
        solveJob = null
        _uiState.update {
            it.copy(
                solutionState = SolutionUiState.Idle,
                currentTab = AppTab.ENTRADA
            )
        }
    }

    fun solve() {
        val state = _uiState.value
        val activeImage = if (state.inputMode == InputMode.IMAGE) state.selectedImageUri else null
        val textPrompt = if (state.inputMode == InputMode.IMAGE) {
            state.imageNote.trim()
        } else {
            state.textFieldValue.text.trim()
        }

        if (state.inputMode == InputMode.TEXT && textPrompt.isEmpty()) {
            _uiState.update {
                it.copy(inputValidationError = "Escribe una ecuación o problema antes de resolver.")
            }
            return
        }
        if (state.inputMode == InputMode.IMAGE && activeImage == null && textPrompt.isEmpty()) {
            _uiState.update {
                it.copy(inputValidationError = "Selecciona una foto del ejercicio o escribe una indicación para resolverlo.")
            }
            return
        }

        // Cancel any previous in-flight AI request so calls never pile up.
        solveJob?.cancel()

        // Deterministic cache + local solver (< 1-15 ms) before ever touching Cloud AI
        val onlyPowers = state.preferSymbolicForm
        val startNanos = System.nanoTime()
        if (state.inputMode == InputMode.TEXT && activeImage == null) {
            val cacheKey = buildCacheKey(textPrompt, onlyPowers)
            val cached = lookupCachedSolution(cacheKey, textPrompt, onlyPowers)
            if (cached != null) {
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                recordSolution(
                    cached.copy(solveDurationMs = ms, solveSource = "Caché"),
                    switchToSolution = true
                )
                return
            }

            val localSol = MathEngine.solveLocalMathProblem(
                rawInput = textPrompt,
                preferSymbolicForm = false,
                onlyPowers = onlyPowers
            )
            if (localSol != null) {
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                val timed = localSol.copy(solveDurationMs = ms, solveSource = "Local")
                solutionCache[cacheKey] = timed
                recordSolution(timed, switchToSolution = true)
                return
            }
        }

        // Cloud AI solver via Firebase AI Logic (Gemini 3.5 Flash-Lite primary + 3.8 Flash fallback)
        _uiState.update {
            it.copy(
                inputValidationError = null,
                solutionState = SolutionUiState.Loading("Resolviendo con Gemini rápido...", 0),
                currentTab = AppTab.SOLUCION,
                activeOperatorDef = null
            )
        }

        solveJob = viewModelScope.launch {
            try {
                val result = aiSolver.solve(
                    promptText = textPrompt,
                    imageUri = activeImage,
                    onlyPowers = onlyPowers,
                    onProgress = { msg, steps ->
                        _uiState.update { current ->
                            if (current.solutionState is SolutionUiState.Loading) {
                                current.copy(
                                    solutionState = SolutionUiState.Loading(
                                        statusMessage = msg,
                                        stepsGenerated = steps
                                    )
                                )
                            } else {
                                current
                            }
                        }
                    }
                )
                result.fold(
                    onSuccess = { solution ->
                        val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                        val timed = solution.copy(solveDurationMs = ms, solveSource = "IA")
                        if (activeImage == null && textPrompt.isNotBlank()) {
                            solutionCache[buildCacheKey(textPrompt, onlyPowers)] = timed
                        }
                        recordSolution(timed, switchToSolution = true)
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                solutionState = SolutionUiState.Error(
                                    error.message ?: "No se pudo completar la resolución."
                                )
                            )
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun buildCacheKey(raw: String, onlyPowers: Boolean): String {
        val normalized = raw.trim()
            .replace(Regex("\\s+"), " ")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .lowercase()
        return "$normalized|pow=$onlyPowers"
    }

    private fun lookupCachedSolution(
        cacheKey: String,
        rawPrompt: String,
        onlyPowers: Boolean
    ): MathSolution? {
        solutionCache[cacheKey]?.let { return it }
        val normalizedPreview = MathEngine.formatRawPreviewLatex(rawPrompt).trim()
        val normalizedPlain = rawPrompt.trim()
        return _uiState.value.history.firstOrNull { item ->
            item.isOnlyPowersResult == onlyPowers &&
                (item.problemLatex.trim() == normalizedPlain ||
                    (normalizedPreview.isNotEmpty() && item.problemLatex.trim() == normalizedPreview))
        }?.also {
            solutionCache[cacheKey] = it
        }
    }

    private fun recordSolution(solution: MathSolution, switchToSolution: Boolean) {
        val currentHistory = _uiState.value.history
        val updatedHistory = (listOf(solution) + currentHistory.filter { it.problemLatex != solution.problemLatex })
            .take(6)

        _uiState.update {
            it.copy(
                solutionState = SolutionUiState.Success(solution),
                history = updatedHistory,
                guidedMode = false,
                visibleSteps = solution.steps.size,
                activeOperatorDef = null,
                activeCustomGraphExpr = if (solution.graphSpec != null) null else it.activeCustomGraphExpr,
                currentTab = if (switchToSolution) AppTab.SOLUCION else it.currentTab
            )
        }

        viewModelScope.launch {
            prefsRepo.saveHistory(updatedHistory)
        }
    }

    fun openHistorySolution(solution: MathSolution) {
        _uiState.update {
            it.copy(
                solutionState = SolutionUiState.Success(solution),
                guidedMode = false,
                visibleSteps = solution.steps.size,
                activeOperatorDef = null,
                currentTab = AppTab.SOLUCION
            )
        }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
        viewModelScope.launch {
            prefsRepo.clearHistory()
        }
    }

    fun toggleTutorialMode() {
        _uiState.update {
            val next = !it.tutorialMode
            it.copy(
                tutorialMode = next,
                activeOperatorDef = if (next) it.activeOperatorDef else null
            )
        }
    }

    fun showOperatorDefinition(def: MathOperatorDef) {
        _uiState.update { it.copy(activeOperatorDef = def) }
    }

    fun dismissOperatorDefinition() {
        _uiState.update { it.copy(activeOperatorDef = null) }
    }

    fun toggleGuidedMode() {
        _uiState.update { state ->
            val total = (state.solutionState as? SolutionUiState.Success)?.solution?.steps?.size ?: 1
            if (!state.guidedMode) {
                state.copy(guidedMode = true, visibleSteps = 1)
            } else {
                state.copy(guidedMode = false, visibleSteps = total)
            }
        }
    }

    fun stepBack() {
        _uiState.update { it.copy(visibleSteps = (it.visibleSteps - 1).coerceAtLeast(1)) }
    }

    fun stepForward() {
        _uiState.update { state ->
            val total = (state.solutionState as? SolutionUiState.Success)?.solution?.steps?.size ?: 1
            state.copy(visibleSteps = (state.visibleSteps + 1).coerceAtMost(total))
        }
    }

    fun updateCustomGraphExprInput(expr: String) {
        _uiState.update { it.copy(customGraphExprInput = expr, customGraphError = null) }
    }

    fun plotCustomGraphExpr() {
        val raw = _uiState.value.customGraphExprInput.trim()
        if (raw.isEmpty()) {
            _uiState.update {
                it.copy(customGraphError = "Ingresa una función en x, por ejemplo: x^2 - 4")
            }
            return
        }
        val compiled = MathEval.compileMathExpression(raw)
        if (compiled == null) {
            _uiState.update {
                it.copy(
                    customGraphError = "Expresión no válida para graficar. Usa x, +, -, *, /, ^, sin(x), sqrt(x)."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                activeCustomGraphExpr = raw,
                customGraphError = null
            )
        }
    }

    fun clearCustomGraphExpr() {
        _uiState.update {
            it.copy(
                customGraphExprInput = "",
                activeCustomGraphExpr = null,
                customGraphError = null
            )
        }
    }
}
