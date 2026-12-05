package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiMathSolver
import com.example.data.NetworkConnectivityObserver
import com.example.data.OfflineOcrSolver
import com.example.data.SessionPreferencesRepository
import com.example.math.LocalEquationSolver
import com.example.math.MathEngine
import com.example.math.MathEval
import com.example.math.OfflineCalculator
import com.example.math.ScientificCalculatorEngine
import com.example.math.ScientificCalculatorState
import com.example.math.SymbolicMathSolvers
import com.example.model.AngleUnit
import com.example.model.MathOperatorDef
import com.example.model.MathSolution
import com.example.model.MathStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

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
    val offlineMode: Boolean = false,
    val useCalculatorInterface: Boolean = true,
    val memoryValue: Double = 0.0,
    val angleUnit: AngleUnit = AngleUnit.DEG,
    val calcState: ScientificCalculatorState = ScientificCalculatorState(),
    val activeOperatorDef: MathOperatorDef? = null,
    val customGraphExprInput: String = "",
    val activeCustomGraphExpr: String? = null,
    val customGraphError: String? = null,
    val showCameraScanner: Boolean = false,
    val isExtractingOcr: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = SessionPreferencesRepository(application.applicationContext)
    private val connectivityObserver = NetworkConnectivityObserver(application.applicationContext)
    private val aiSolver = AiMathSolver(application.applicationContext)
    private val offlineOcrSolver = OfflineOcrSolver(application.applicationContext)
    private var solveJob: Job? = null

    private val solutionCache: MutableMap<String, MathSolution> = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, MathSolution>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MathSolution>?): Boolean {
                return size > 100
            }
        }
    )

    private val _uiState = MutableStateFlow(
        MathStepUiState(offlineMode = !connectivityObserver.isCurrentlyOnline())
    )
    val uiState: StateFlow<MathStepUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefsCombined = combine(
                prefsRepo.darkModeFlow,
                prefsRepo.historyFlow,
                prefsRepo.preferPowerFormFlow,
                prefsRepo.memoryValueFlow,
                prefsRepo.angleUnitFlow
            ) { savedDark, savedHistory, savedPref, savedMem, savedUnit ->
                StartupPrefsSnapshot(savedDark, savedHistory, savedPref, savedMem, savedUnit)
            }
            combine(prefsCombined, connectivityObserver.isOnlineFlow) { prefs, isOnline ->
                prefs to isOnline
            }.collect { (prefs, isOnline) ->
                _uiState.update {
                    it.copy(
                        darkModeOverride = prefs.darkModeOverride,
                        history = prefs.history,
                        preferSymbolicForm = prefs.preferSymbolicForm,
                        memoryValue = prefs.memoryValue,
                        angleUnit = prefs.angleUnit,
                        offlineMode = !isOnline
                    )
                }
            }
        }
    }

    private data class StartupPrefsSnapshot(
        val darkModeOverride: Boolean?,
        val history: List<MathSolution>,
        val preferSymbolicForm: Boolean,
        val memoryValue: Double,
        val angleUnit: AngleUnit
    )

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

    fun toggleAngleUnit() {
        val state = _uiState.value
        val next = if (state.angleUnit == AngleUnit.DEG) AngleUnit.RAD else AngleUnit.DEG
        _uiState.update { it.copy(angleUnit = next) }
        viewModelScope.launch { prefsRepo.setAngleUnit(next) }

        val currentSuccess = state.solutionState as? SolutionUiState.Success
        val expr = if (state.useCalculatorInterface) {
            state.calcState.displayText.trim()
        } else {
            state.textFieldValue.text.trim()
        }
        if (currentSuccess != null && state.inputMode == InputMode.TEXT && expr.isNotEmpty() &&
            TRIG_KEYWORD_REGEX.containsMatchIn(expr)
        ) {
            val startNanos = System.nanoTime()
            val cacheKey = buildCacheKey(expr, state.preferSymbolicForm, next)
            val cached = lookupCachedSolution(cacheKey, expr, state.preferSymbolicForm, next)
            if (cached != null) {
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                recordSolution(cached.copy(solveDurationMs = ms, solveSource = "Caché"), switchToSolution = false)
                return
            }
            val onlyPowers = state.preferSymbolicForm
            viewModelScope.launch {
                val localSol = withContext(Dispatchers.Default) {
                    MathEngine.solveLocalMathProblem(
                        rawInput = expr,
                        preferSymbolicForm = false,
                        onlyPowers = onlyPowers,
                        angleUnit = next
                    )
                }
                if (localSol != null) {
                    val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                    val timed = localSol.copy(solveDurationMs = ms, solveSource = "Local")
                    solutionCache[cacheKey] = timed
                    recordSolution(timed, switchToSolution = false)
                }
            }
        }
    }

    fun togglePreferSymbolicForm() {
        val state = _uiState.value
        val next = !state.preferSymbolicForm
        val updatedCalcState = if (state.calcState.justSolved && state.calcState.lastExpressionTokens.isNotEmpty()) {
            ScientificCalculatorEngine.solveOperation(
                state = state.calcState.copy(tokens = state.calcState.lastExpressionTokens, justSolved = false),
                angleUnit = state.angleUnit,
                onlyPowers = next
            )
        } else {
            state.calcState
        }
        _uiState.update { it.copy(preferSymbolicForm = next, calcState = updatedCalcState) }
        viewModelScope.launch {
            prefsRepo.setPreferPowerForm(next)
        }
        val currentSuccess = state.solutionState as? SolutionUiState.Success
        if (currentSuccess != null) {
            val expr = if (state.useCalculatorInterface) {
                state.calcState.displayText.trim()
            } else {
                state.textFieldValue.text.trim()
            }
            if (state.inputMode == InputMode.TEXT && expr.isNotEmpty()) {
                val startNanos = System.nanoTime()
                val cacheKey = buildCacheKey(expr, next, state.angleUnit)
                val cached = lookupCachedSolution(cacheKey, expr, next, state.angleUnit)
                if (cached != null) {
                    val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                    recordSolution(
                        cached.copy(solveDurationMs = ms, solveSource = "Caché"),
                        switchToSolution = state.currentTab == AppTab.SOLUCION
                    )
                    return
                }
                val shouldSwitch = state.currentTab == AppTab.SOLUCION
                val currentAngle = state.angleUnit
                viewModelScope.launch {
                    val localSol = withContext(Dispatchers.Default) {
                        MathEngine.solveLocalMathProblem(
                            rawInput = expr,
                            preferSymbolicForm = false,
                            onlyPowers = next,
                            angleUnit = currentAngle
                        )
                    }
                    if (localSol != null) {
                        val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                        val timed = localSol.copy(solveDurationMs = ms, solveSource = "Local")
                        solutionCache[cacheKey] = timed
                        recordSolution(timed, switchToSolution = shouldSwitch)
                    } else if (shouldSwitch) {
                        solve()
                    }
                }
                return
            }
            if (state.currentTab == AppTab.SOLUCION) {
                solve()
            }
        }
    }

    fun setInputMode(mode: InputMode) {
        _uiState.update { it.copy(inputMode = mode, inputValidationError = null) }
    }

    fun openOfflineCalculator() {
        _uiState.update {
            it.copy(
                currentTab = AppTab.ENTRADA,
                inputMode = InputMode.TEXT,
                useCalculatorInterface = true,
                inputValidationError = null
            )
        }
    }

    fun calcDisplayEdited(rawText: String, selectionStart: Int, selectionEnd: Int) {
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.updateFromEditedText(
                    state = it.calcState,
                    rawText = rawText,
                    rawSelectionStart = selectionStart,
                    rawSelectionEnd = selectionEnd
                ),
                inputValidationError = null
            )
        }
    }

    fun calcDisplaySelectionChanged(selectionStart: Int, selectionEnd: Int) {
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.setSelection(
                    state = it.calcState,
                    start = selectionStart,
                    end = selectionEnd
                )
            )
        }
    }

    fun openCameraScanner() {
        _uiState.update { it.copy(showCameraScanner = true, inputValidationError = null) }
    }

    fun closeCameraScanner() {
        _uiState.update { it.copy(showCameraScanner = false) }
    }

    fun useRecognizedMathText(text: String, solveNow: Boolean) {
        val cleaned = OfflineOcrSolver.normalizeOcrMathText(text).ifBlank { text.trim() }
        _uiState.update { state ->
            val editedCalc = ScientificCalculatorEngine.updateFromEditedText(
                state = state.calcState,
                rawText = cleaned,
                rawSelectionStart = cleaned.length,
                rawSelectionEnd = cleaned.length
            )
            state.copy(
                showCameraScanner = false,
                currentTab = AppTab.ENTRADA,
                inputMode = InputMode.TEXT,
                useCalculatorInterface = true,
                calcState = editedCalc,
                textFieldValue = TextFieldValue(cleaned, TextRange(cleaned.length)),
                inputValidationError = null
            )
        }
        if (solveNow && cleaned.isNotBlank()) {
            solve()
        }
    }

    fun extractTextFromSelectedImage() {
        val uri = _uiState.value.selectedImageUri ?: return
        if (_uiState.value.isExtractingOcr) return
        _uiState.update { it.copy(isExtractingOcr = true, inputValidationError = null) }
        viewModelScope.launch {
            val res = offlineOcrSolver.extractMathExpression(uri)
            res.fold(
                onSuccess = { extracted ->
                    if (extracted.isBlank()) {
                        _uiState.update {
                            it.copy(
                                isExtractingOcr = false,
                                inputValidationError = "ML Kit no detectó texto matemático claro en esta foto. Intenta con otra imagen más nítida."
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            val editedCalc = ScientificCalculatorEngine.updateFromEditedText(
                                state = state.calcState,
                                rawText = extracted,
                                rawSelectionStart = extracted.length,
                                rawSelectionEnd = extracted.length
                            )
                            state.copy(
                                isExtractingOcr = false,
                                inputMode = InputMode.TEXT,
                                useCalculatorInterface = true,
                                calcState = editedCalc,
                                textFieldValue = TextFieldValue(extracted, TextRange(extracted.length)),
                                inputValidationError = null
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExtractingOcr = false,
                            inputValidationError = "No se pudo leer la imagen con ML Kit: ${err.localizedMessage ?: "error de OCR"}"
                        )
                    }
                }
            )
        }
    }

    fun editCurrentSolutionProblem() {
        val currentSol = (_uiState.value.solutionState as? SolutionUiState.Success)?.solution
        _uiState.update { state ->
            val currentText = state.textFieldValue.text.trim()
            val seedText = if (currentText.isNotEmpty()) {
                currentText
            } else {
                val rawLatex = currentSol?.problemLatex.orEmpty()
                val withInlineFracs = MathEngine.convertLatexFractionsToInline(rawLatex)
                val withInlineRoots = MathEngine.convertLatexRootsToInline(withInlineFracs)
                withInlineRoots
                    .replace("\\cdot", "×")
                    .replace("\\times", "×")
                    .replace("\\div", "÷")
                    .replace("\\le", "≤")
                    .replace("\\ge", "≥")
                    .replace("\\neq", "≠")
                    .replace("\\pi", "π")
                    .replace("^{2}", "²")
                    .replace("^{3}", "³")
                    .replace(BRACE_CHARS_REGEX, "")
                    .replace("\\\\", "; ")
                    .trim()
            }
            val editedCalc = ScientificCalculatorEngine.updateFromEditedText(
                state = state.calcState,
                rawText = seedText,
                rawSelectionStart = seedText.length,
                rawSelectionEnd = seedText.length
            )
            state.copy(
                currentTab = AppTab.ENTRADA,
                inputMode = InputMode.TEXT,
                useCalculatorInterface = true,
                calcState = editedCalc,
                textFieldValue = TextFieldValue(seedText, TextRange(seedText.length)),
                inputValidationError = null
            )
        }
    }

    fun calcDigit(digit: String) {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendDigit(it.calcState, digit)) }
    }

    fun calcDot() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendDot(it.calcState)) }
    }

    fun calcOperator(op: String) {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendOperator(it.calcState, op)) }
    }

    fun calcVariable(variable: String) {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendVariable(it.calcState, variable)) }
    }

    fun calcFraction() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendFraction(it.calcState)) }
    }

    fun calcMathFunction(fn: String) {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.appendMathFunction(it.calcState, fn)) }
    }

    fun calcSquare() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applySquare(it.calcState, it.angleUnit))
        }
    }

    fun calcCube() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyCube(it.calcState, it.angleUnit))
        }
    }

    fun calcPower() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyPower(it.calcState))
        }
    }

    fun calcInverse() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyInverse(it.calcState, it.angleUnit))
        }
    }

    fun calcTenPower() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyTenPower(it.calcState, it.angleUnit))
        }
    }

    fun calcFactorial() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyFactorial(it.calcState, it.angleUnit))
        }
    }

    fun calcPercent() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.applyPercent(it.calcState))
        }
    }

    fun calcComparison(op: String) {
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.appendComparisonOperator(it.calcState, op),
                inputValidationError = null
            )
        }
    }

    fun calcSemicolon() {
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.appendSemicolon(it.calcState),
                inputValidationError = null
            )
        }
    }

    fun calcToggleSign() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.toggleSign(it.calcState)) }
    }

    fun calcClearEntry() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.clearEntry(it.calcState)) }
    }

    fun calcClearAll() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.clearAll()) }
    }

    fun calcBackspace() {
        _uiState.update { it.copy(calcState = ScientificCalculatorEngine.eraseLastInput(it.calcState)) }
    }

    fun calcEquationEquals() {
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.appendEquationEquals(it.calcState),
                inputValidationError = null
            )
        }
    }

    fun calcEquals() {
        val current = _uiState.value
        val expr = current.calcState.displayText
        val needsStepSolver = !current.calcState.justSolved && (
            expr.contains("=") ||
                expr.contains("≤") ||
                expr.contains("≥") ||
                expr.contains("≠") ||
                expr.contains("<") ||
                expr.contains(">") ||
                expr.contains(";") ||
                ScientificCalculatorEngine.containsUnknownVariable(expr)
            )
        if (needsStepSolver) {
            solveCalculatorExpressionSteps(current)
            return
        }
        _uiState.update {
            it.copy(
                calcState = ScientificCalculatorEngine.solveOperation(
                    state = it.calcState,
                    angleUnit = it.angleUnit,
                    onlyPowers = it.preferSymbolicForm
                )
            )
        }
    }

    fun calcMemoryClear() {
        _uiState.update { it.copy(memoryValue = 0.0) }
        viewModelScope.launch { prefsRepo.setMemoryValue(0.0) }
    }

    fun calcMemoryRead() {
        _uiState.update {
            it.copy(calcState = ScientificCalculatorEngine.recallMemory(it.memoryValue))
        }
    }

    fun calcMemoryStore() {
        val state = _uiState.value
        val (value, nextCalcState) = ScientificCalculatorEngine.evaluateForMemory(state.calcState, state.angleUnit)
        if (value == null) {
            _uiState.update { it.copy(calcState = nextCalcState) }
            return
        }
        _uiState.update { it.copy(memoryValue = value, calcState = nextCalcState) }
        viewModelScope.launch { prefsRepo.setMemoryValue(value) }
    }

    fun calcMemoryAdd() {
        val state = _uiState.value
        val (value, nextCalcState) = ScientificCalculatorEngine.evaluateForMemory(state.calcState, state.angleUnit)
        if (value == null) {
            _uiState.update { it.copy(calcState = nextCalcState) }
            return
        }
        val nextMem = state.memoryValue + value
        _uiState.update { it.copy(memoryValue = nextMem, calcState = nextCalcState) }
        viewModelScope.launch { prefsRepo.setMemoryValue(nextMem) }
    }

    fun calcMemorySubtract() {
        val state = _uiState.value
        val (value, nextCalcState) = ScientificCalculatorEngine.evaluateForMemory(state.calcState, state.angleUnit)
        if (value == null) {
            _uiState.update { it.copy(calcState = nextCalcState) }
            return
        }
        val nextMem = state.memoryValue - value
        _uiState.update { it.copy(memoryValue = nextMem, calcState = nextCalcState) }
        viewModelScope.launch { prefsRepo.setMemoryValue(nextMem) }
    }

    fun calcExplainSteps() {
        solveCalculatorExpressionSteps(_uiState.value)
    }

    private fun solveCalculatorExpressionSteps(state: MathStepUiState) {
        if (state.calcState.errorMessage != null) {
            _uiState.update {
                it.copy(inputValidationError = state.calcState.errorMessage)
            }
            return
        }
        val expr = ScientificCalculatorEngine.toStepByStepExpression(state.calcState).trim()
        if (expr.isEmpty()) {
            _uiState.update {
                it.copy(inputValidationError = "Ingresa una operación o ecuación en la calculadora.")
            }
            return
        }
        val displayExpr = ScientificCalculatorEngine.normalizeEditedDisplayText(expr)
        _uiState.update {
            it.copy(
                textFieldValue = TextFieldValue(displayExpr, TextRange(displayExpr.length)),
                inputValidationError = null
            )
        }

        solveJob?.cancel()
        val onlyPowers = state.preferSymbolicForm
        val angleUnit = state.angleUnit
        val useDegrees = angleUnit == AngleUnit.DEG
        val startNanos = System.nanoTime()

        val cacheKey = buildCacheKey(expr, onlyPowers, angleUnit)
        val cached = lookupCachedSolution(cacheKey, expr, onlyPowers, angleUnit)
        if (cached != null) {
            val ms = (System.nanoTime() - startNanos) / 1_000_000.0
            recordSolution(cached.copy(solveDurationMs = ms, solveSource = "Caché"), switchToSolution = true)
            return
        }

        solveJob = viewModelScope.launch {
            val localSol = withContext(Dispatchers.Default) {
                MathEngine.solveLocalMathProblem(
                    rawInput = expr,
                    preferSymbolicForm = false,
                    onlyPowers = onlyPowers,
                    angleUnit = angleUnit
                )
            }
            if (localSol != null) {
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                val timed = localSol.copy(solveDurationMs = ms, solveSource = "Local")
                solutionCache[cacheKey] = timed
                recordSolution(timed, switchToSolution = true)
                return@launch
            }

            val isSymbolicOrWorded = withContext(Dispatchers.Default) {
                expr.contains("=") ||
                    expr.contains(";") ||
                    expr.contains("<") ||
                    expr.contains(">") ||
                    expr.contains("!=") ||
                    expr.contains("≠") ||
                    LocalEquationSolver.detectSingleUnknownVariable(expr) != null ||
                    WORD_PROBLEM_REGEX.containsMatchIn(expr)
            }

            if (!isSymbolicOrWorded) {
                val evalRes = withContext(Dispatchers.Default) {
                    OfflineCalculator.default.evaluate(expr, useDegrees = useDegrees)
                }
                when (evalRes) {
                    is OfflineCalculator.EvaluationResult.Success -> {
                        val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                        val resolved = withContext(Dispatchers.Default) {
                            buildOfflineCalculatorStepSolution(
                                rawExpr = expr,
                                evalRes = evalRes,
                                angleUnit = angleUnit,
                                onlyPowers = onlyPowers,
                                durationMs = ms
                            )
                        }
                        solutionCache[cacheKey] = resolved
                        recordSolution(resolved, switchToSolution = true)
                        return@launch
                    }
                    is OfflineCalculator.EvaluationResult.Error -> {
                        _uiState.update {
                            it.copy(
                                inputValidationError = evalRes.message,
                                calcState = it.calcState.copy(
                                    errorMessage = evalRes.message
                                )
                            )
                        }
                        return@launch
                    }
                }
            }

            // Equations or natural-language problems entered via keyboard/OCR fall through to offline/cloud solver
            launchTextOrImageSolve(
                activeImage = null,
                textPrompt = expr,
                onlyPowers = onlyPowers,
                angleUnit = angleUnit,
                startNanos = startNanos
            )
        }
    }

    private fun buildOfflineCalculatorStepSolution(
        rawExpr: String,
        evalRes: OfflineCalculator.EvaluationResult.Success,
        angleUnit: AngleUnit,
        onlyPowers: Boolean,
        durationMs: Double
    ): MathSolution {
        val displayExpr = MathEngine.formatRawPreviewLatex(rawExpr).ifBlank { rawExpr }
        val angleDesc = if (angleUnit == AngleUnit.DEG) "grados sexagesimales (DEG)" else "radianes (RAD)"
        val hasPowExpr = rawExpr.contains('^') || rawExpr.contains('²') || rawExpr.contains('³')
        val exactInt = evalRes.formatted.toLongOrNull()
        val computedPowerForm = when {
            exactInt != null -> SymbolicMathSolvers.toPowerFormLatex(
                MathEngine.Fraction(exactInt, 1L),
                forceSinglePrimeExp = onlyPowers
            ) ?: if (hasPowExpr) displayExpr else null
            hasPowExpr -> displayExpr
            else -> null
        }
        val finalDisplay = if (onlyPowers && computedPowerForm != null) computedPowerForm else evalRes.formatted
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "Identificar la expresión científica",
                ruleApplied = "Normalización sintáctica (${angleUnit.shortLabel})",
                explanation = "Se analiza la expresión ingresada aplicando jerarquía de operaciones (paréntesis, potencias/raíces, multiplicación/división y suma/resta) en $angleDesc.",
                mathLatex = displayExpr
            ),
            MathStep(
                stepNumber = 2,
                title = "Evaluar funciones y operadores sin conexión",
                ruleApplied = "Evaluación científica OfflineCalculator (exp4j)",
                explanation = "Se evalúan las funciones científicas y constantes matemáticas directamente en el dispositivo sin necesidad de internet.",
                mathLatex = "${evalRes.normalizedExpression} = ${evalRes.formatted}"
            ),
            MathStep(
                stepNumber = 3,
                title = "Resultado final",
                ruleApplied = "Simplificación numérica",
                explanation = "El valor final obtenido para la expresión es $finalDisplay.",
                mathLatex = finalDisplay
            )
        )
        return MathSolution(
            id = "offline-calc-${System.currentTimeMillis()}",
            title = "Cálculo científico paso a paso",
            topic = "Calculadora Científica Offline",
            problemLatex = displayExpr,
            steps = steps,
            exactResultLatex = finalDisplay,
            decimalApproximation = if (onlyPowers) null else evalRes.formatted,
            fullNumberLatex = if (onlyPowers) null else evalRes.formatted,
            powerFormLatex = computedPowerForm,
            isOnlyPowersResult = onlyPowers,
            solveDurationMs = durationMs,
            solveSource = "Local"
        )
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

    fun toggleInputSign() {
        _uiState.update { state ->
            val raw = state.textFieldValue.text.trim()
            val nextText = when {
                raw.isEmpty() -> "-"
                raw.startsWith("-(") && raw.endsWith(")") -> raw.substring(2, raw.length - 1)
                raw.startsWith("-") -> raw.removePrefix("-")
                raw.contains(" ") || raw.contains("+") || raw.contains("*") || raw.contains("/") ||
                    raw.contains("×") || raw.contains("÷") || raw.contains("−") || raw.drop(1).contains("-") -> "-($raw)"
                else -> "-$raw"
            }
            state.copy(
                textFieldValue = TextFieldValue(text = nextText, selection = TextRange(nextText.length)),
                inputValidationError = null
            )
        }
    }

    fun memoryClear() {
        _uiState.update { it.copy(memoryValue = 0.0) }
        viewModelScope.launch { prefsRepo.setMemoryValue(0.0) }
    }

    fun memoryRead() {
        val memStr = MathEngine.formatDecimal(_uiState.value.memoryValue).ifBlank { "0" }
        insertSymbol(memStr)
    }

    fun memoryStore() {
        val v = resolveCurrentNumericForMemory() ?: return
        _uiState.update { it.copy(memoryValue = v) }
        viewModelScope.launch { prefsRepo.setMemoryValue(v) }
    }

    fun memoryAdd() {
        val v = resolveCurrentNumericForMemory() ?: return
        val next = _uiState.value.memoryValue + v
        _uiState.update { it.copy(memoryValue = next) }
        viewModelScope.launch { prefsRepo.setMemoryValue(next) }
    }

    fun memorySubtract() {
        val v = resolveCurrentNumericForMemory() ?: return
        val next = _uiState.value.memoryValue - v
        _uiState.update { it.copy(memoryValue = next) }
        viewModelScope.launch { prefsRepo.setMemoryValue(next) }
    }

    private fun resolveCurrentNumericForMemory(): Double? {
        val state = _uiState.value
        val useDegrees = state.angleUnit == AngleUnit.DEG
        val raw = state.textFieldValue.text.trim()
        if (raw.isNotEmpty() && !raw.contains("=")) {
            val norm = LocalEquationSolver.normalizePercentOperators(raw)
            val evaluated = MathEval.compileMathExpression(norm, useDegrees = useDegrees)?.invoke(0.0)
            if (evaluated != null && evaluated.isFinite()) return evaluated
        }
        val sol = (state.solutionState as? SolutionUiState.Success)?.solution
        if (sol != null) {
            val candidates = listOfNotNull(
                sol.fullNumberLatex,
                sol.decimalApproximation,
                sol.exactResultLatex
            )
            for (cand in candidates) {
                parseSingleNumericCandidate(cand, useDegrees)?.let { return it }
            }
        }
        _uiState.update {
            it.copy(inputValidationError = "Calcula o escribe una expresión o ecuación de solución única para guardarla en memoria (M).")
        }
        return null
    }

    private fun parseSingleNumericCandidate(rawCandidate: String, useDegrees: Boolean): Double? {
        val trimmed = rawCandidate.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains(";") || trimmed.contains("\\quad")) return null

        // Strip leading single variable assignment like "x = 6", "t = 5", "x ≈ 7.3891"
        val stripped = trimmed
            .replace(VAR_ASSIGN_PREFIX_REGEX, "")
            .trim()
        if (stripped.isEmpty()) return null

        stripped.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { return it }

        val inline = MathEngine.convertLatexFractionsToInline(stripped)
        if (!inline.contains("=")) {
            MathEval.compileMathExpression(inline, useDegrees = useDegrees)?.invoke(0.0)
                ?.takeIf { it.isFinite() }
                ?.let { return it }
        }
        return null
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

    fun generateSimilarPracticeProblem() {
        val sol = (_uiState.value.solutionState as? SolutionUiState.Success)?.solution ?: return
        val generated = buildPracticeVariation(sol)
        _uiState.update { state ->
            val editedCalc = ScientificCalculatorEngine.updateFromEditedText(
                state = state.calcState,
                rawText = generated,
                rawSelectionStart = generated.length,
                rawSelectionEnd = generated.length
            )
            state.copy(
                currentTab = AppTab.ENTRADA,
                inputMode = InputMode.TEXT,
                useCalculatorInterface = true,
                selectedImageUri = null,
                imageNote = "",
                calcState = editedCalc,
                textFieldValue = TextFieldValue(generated, TextRange(generated.length)),
                inputValidationError = null,
                solutionState = SolutionUiState.Idle
            )
        }
    }

    private fun buildPracticeVariation(sol: MathSolution): String {
        val topic = sol.topic.lowercase()
        val r = Random(System.nanoTime())
        fun nz(min: Int, max: Int): Int {
            var v = 0
            while (v == 0) v = r.nextInt(min, max + 1)
            return v
        }
        return when {
            topic.contains("fraccion") -> {
                val d1 = listOf(2, 3, 4, 5, 6).random(r)
                val d2 = listOf(3, 4, 5, 6, 8).random(r)
                val n1 = r.nextInt(1, d1)
                val n2 = r.nextInt(1, d2)
                val op = if (r.nextBoolean()) "+" else "-"
                "$n1/$d1 $op $n2/$d2"
            }
            topic.contains("desigualdad") -> {
                val a = nz(-6, 6)
                val b = nz(-10, 12)
                val c = a * nz(-5, 6) + b
                val op = listOf("<=", ">=", "<", ">").random(r)
                "${a}x ${if (b >= 0) "+ $b" else "- ${-b}"} $op $c"
            }
            topic.contains("lineal") && topic.contains("gráfica") -> {
                val xSol = nz(-4, 5)
                val ySol = nz(-4, 5)
                val a1 = nz(1, 4)
                val b1 = nz(-3, 3)
                val a2 = nz(1, 3)
                val b2 = if (a1 * (-b1) == a2 * b1) b1 + 1 else nz(-3, 3)
                val c1 = a1 * xSol + b1 * ySol
                val c2 = a2 * xSol + b2 * ySol
                val eq1 = "${a1}x ${if (b1 >= 0) "+ ${b1}y" else "- ${-b1}y"} = $c1"
                val eq2 = "${a2}x ${if (b2 >= 0) "+ ${b2}y" else "- ${-b2}y"} = $c2"
                "$eq1; $eq2"
            }
            topic.contains("polinom") -> {
                val r1 = nz(-4, 4)
                var r2 = nz(-4, 4)
                while (r2 == r1) r2 = nz(-4, 4)
                val r3 = nz(-3, 3)
                val c2 = -(r1 + r2 + r3)
                val c1 = r1 * r2 + r2 * r3 + r1 * r3
                val c0 = -(r1 * r2 * r3)
                fun fmtTerm(c: Int, p: String): String = when {
                    c == 0 -> ""
                    c > 0 -> " + ${if (c == 1) "" else c}$p"
                    else -> " - ${if (c == -1) "" else -c}$p"
                }
                val c0Str = if (c0 >= 0) " + $c0" else " - ${-c0}"
                "factorizar x^3${fmtTerm(c2, "x^2")}${fmtTerm(c1, "x")}$c0Str"
            }
            topic.contains("diferencial") -> {
                val a = nz(2, 6)
                val b = nz(-6, 6)
                val c = nz(1, 9)
                "derivada de ${a}x^3 ${if (b >= 0) "+ ${b}x^2" else "- ${-b}x^2"} + ${c}x"
            }
            topic.contains("integral") -> {
                val a = listOf(2, 3, 4, 6).random(r)
                val b = listOf(2, 4, 6).random(r)
                val c = nz(1, 8)
                if (sol.problemLatex.contains("int_{")) {
                    val hi = r.nextInt(1, 4)
                    "integral de 0 a $hi de ${a}x^2 + ${b}x + $c"
                } else {
                    "integral de ${a}x^2 ${if (b >= 0) "+ ${b}x" else "- ${-b}x"} + $c"
                }
            }
            topic.contains("logaritmo") -> {
                val base = listOf(2, 3, 5).random(r)
                val shift = nz(-3, 4)
                val rhs = base * base * base
                "$base^(x ${if (shift >= 0) "+ $shift" else "- ${-shift}"}) = $rhs"
            }
            topic.contains("trigonomet") -> {
                if (_uiState.value.angleUnit == AngleUnit.DEG) {
                    val fn = listOf("sin", "cos").random(r)
                    val ang = listOf(30, 45, 60, 120, 150).random(r)
                    "$fn($ang) + ${r.nextInt(1, 5)}"
                } else {
                    val k = listOf("0.5", "0.7071", "0.866").random(r)
                    "sin(x) = $k"
                }
            }
            topic.contains("funciones") && !topic.contains("deriv") -> {
                val r1 = nz(-5, 5)
                var r2 = nz(-5, 5)
                while (r2 == r1) r2 = nz(-5, 5)
                val b = -(r1 + r2)
                val c = r1 * r2
                val bStr = if (b == 0) "" else if (b > 0) " + ${b}x" else " - ${-b}x"
                val cStr = if (c == 0) "" else if (c > 0) " + $c" else " - ${-c}"
                "x^2$bStr$cStr = 0"
            }
            else -> {
                val a = nz(2, 6)
                val k = nz(-5, 5)
                val xAns = nz(-4, 7)
                val rhs = a * (xAns + k)
                "$a(x ${if (k >= 0) "+ $k" else "- ${-k}"}) = $rhs"
            }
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
        if (state.inputMode == InputMode.TEXT) {
            solveCalculatorExpressionSteps(state)
            return
        }
        val activeImage = state.selectedImageUri
        val textPrompt = state.imageNote.trim()

        if (activeImage == null && textPrompt.isEmpty()) {
            _uiState.update {
                it.copy(inputValidationError = "Selecciona una foto del ejercicio o escribe una indicación para resolverlo.")
            }
            return
        }

        // Cancel any previous in-flight AI request so calls never pile up.
        solveJob?.cancel()

        val onlyPowers = state.preferSymbolicForm
        val angleUnit = state.angleUnit
        val startNanos = System.nanoTime()
        launchTextOrImageSolve(
            activeImage = activeImage,
            textPrompt = textPrompt,
            onlyPowers = onlyPowers,
            angleUnit = angleUnit,
            startNanos = startNanos
        )
    }

    private fun launchTextOrImageSolve(
        activeImage: Uri?,
        textPrompt: String,
        onlyPowers: Boolean,
        angleUnit: AngleUnit,
        startNanos: Long
    ) {
        val state = _uiState.value
        // Passive automatic Offline Mode guard: detects lost connectivity and avoids network calls
        val currentlyOffline = !connectivityObserver.isCurrentlyOnline()
        if (currentlyOffline != state.offlineMode) {
            _uiState.update { it.copy(offlineMode = currentlyOffline) }
        }
        if (currentlyOffline) {
            handleOfflineSolve(
                activeImage = activeImage,
                textPrompt = textPrompt,
                onlyPowers = onlyPowers,
                angleUnit = angleUnit,
                startNanos = startNanos
            )
            return
        }

        // Verify real TCP/network reachability inside coroutine before sending Cloud AI requests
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
                val stillOnline = connectivityObserver.checkOnlineNow()
                if (!stillOnline) {
                    _uiState.update { it.copy(offlineMode = true) }
                    handleOfflineSolve(
                        activeImage = activeImage,
                        textPrompt = textPrompt,
                        onlyPowers = onlyPowers,
                        angleUnit = angleUnit,
                        startNanos = startNanos
                    )
                    return@launch
                }
                val result = aiSolver.solve(
                    promptText = textPrompt,
                    imageUri = activeImage,
                    onlyPowers = onlyPowers,
                    angleUnit = angleUnit,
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
                            solutionCache[buildCacheKey(textPrompt, onlyPowers, angleUnit)] = timed
                        }
                        recordSolution(timed, switchToSolution = true)
                    },
                    onFailure = { error ->
                        // Automatic offline fallback if Cloud AI failed due to connectivity loss
                        if (activeImage == null && textPrompt.isNotBlank()) {
                            val fallbackLocal = MathEngine.solveLocalMathProblem(
                                rawInput = textPrompt,
                                preferSymbolicForm = false,
                                onlyPowers = onlyPowers,
                                angleUnit = angleUnit
                            )
                            if (fallbackLocal != null) {
                                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                                val timed = fallbackLocal.copy(solveDurationMs = ms, solveSource = "Local")
                                recordSolution(timed, switchToSolution = true)
                                return@launch
                            }
                        } else if (activeImage != null) {
                            val ocrFallback = offlineOcrSolver.extractMathExpression(activeImage).getOrNull()
                            if (!ocrFallback.isNullOrBlank()) {
                                val localFromOcr = MathEngine.solveLocalMathProblem(
                                    rawInput = ocrFallback,
                                    preferSymbolicForm = false,
                                    onlyPowers = onlyPowers,
                                    angleUnit = angleUnit
                                )
                                if (localFromOcr != null) {
                                    val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                                    val timed = localFromOcr.copy(solveDurationMs = ms, solveSource = "OCR Local")
                                    _uiState.update {
                                        it.copy(textFieldValue = TextFieldValue(ocrFallback, TextRange(ocrFallback.length)))
                                    }
                                    recordSolution(timed, switchToSolution = true)
                                    return@launch
                                }
                            }
                        }
                        _uiState.update {
                            it.copy(
                                offlineMode = !connectivityObserver.isCurrentlyOnline(),
                                solutionState = SolutionUiState.Error(
                                    error.message ?: "No se pudo completar la resolución sin conexión."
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

    private fun handleOfflineSolve(
        activeImage: Uri?,
        textPrompt: String,
        onlyPowers: Boolean,
        angleUnit: AngleUnit,
        startNanos: Long
    ) {
        if (activeImage != null) {
            _uiState.update {
                it.copy(
                    inputValidationError = null,
                    solutionState = SolutionUiState.Loading("Leyendo ejercicio con OCR local (sin conexión)...", 0),
                    currentTab = AppTab.SOLUCION,
                    activeOperatorDef = null
                )
            }
            solveJob = viewModelScope.launch {
                val ocrRes = offlineOcrSolver.extractMathExpression(activeImage)
                ocrRes.fold(
                    onSuccess = { extracted ->
                        if (extracted.isBlank()) {
                            _uiState.update {
                                it.copy(
                                    solutionState = SolutionUiState.Error(
                                        "El OCR local no detectó texto matemático claro en la foto. Toma una foto más nítida o escríbelo en la pestaña Escribir."
                                    )
                                )
                            }
                            return@launch
                        }
                        val localFromOcr = MathEngine.solveLocalMathProblem(
                            rawInput = extracted,
                            preferSymbolicForm = false,
                            onlyPowers = onlyPowers,
                            angleUnit = angleUnit
                        )
                        if (localFromOcr != null) {
                            val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                            val timed = localFromOcr.copy(solveDurationMs = ms, solveSource = "OCR Local")
                            _uiState.update {
                                it.copy(
                                    textFieldValue = TextFieldValue(extracted, TextRange(extracted.length))
                                )
                            }
                            recordSolution(timed, switchToSolution = true)
                        } else {
                            _uiState.update { state ->
                                val editedCalc = ScientificCalculatorEngine.updateFromEditedText(
                                    state = state.calcState,
                                    rawText = extracted,
                                    rawSelectionStart = extracted.length,
                                    rawSelectionEnd = extracted.length
                                )
                                state.copy(
                                    currentTab = AppTab.ENTRADA,
                                    inputMode = InputMode.TEXT,
                                    useCalculatorInterface = true,
                                    calcState = editedCalc,
                                    textFieldValue = TextFieldValue(extracted, TextRange(extracted.length)),
                                    solutionState = SolutionUiState.Idle,
                                    inputValidationError = "Texto transcrito por OCR sin conexión: revisa o ajusta la expresión en la calculadora y pulsa Resolver."
                                )
                            }
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                solutionState = SolutionUiState.Error(
                                    "No se pudo leer la imagen sin conexión: ${err.localizedMessage ?: "error de OCR local"}"
                                )
                            )
                        }
                    }
                )
            }
            return
        }

        val prep = MathEngine.preprocessAndCorrectInput(textPrompt)
        val useDeg = angleUnit == AngleUnit.DEG
        if (!prep.normalized.contains("=") &&
            LocalEquationSolver.detectSingleUnknownVariable(prep.normalized) == null
        ) {
            val offlineEval = OfflineCalculator.default.evaluate(prep.normalized, useDegrees = useDeg)
            if (offlineEval is OfflineCalculator.EvaluationResult.Success) {
                val ms = (System.nanoTime() - startNanos) / 1_000_000.0
                val offlineSol = buildOfflineCalculatorStepSolution(
                    rawExpr = prep.normalized,
                    evalRes = offlineEval,
                    angleUnit = angleUnit,
                    onlyPowers = onlyPowers,
                    durationMs = ms
                )
                solutionCache[buildCacheKey(textPrompt, onlyPowers, angleUnit)] = offlineSol
                recordSolution(offlineSol, switchToSolution = true)
                return
            }
        }
        val compiledConst = if (!prep.normalized.contains("=") &&
            LocalEquationSolver.detectSingleUnknownVariable(prep.normalized) == null
        ) {
            MathEval.compileMathExpression(
                LocalEquationSolver.normalizePercentOperators(prep.normalized),
                useDegrees = useDeg
            )
        } else {
            null
        }
        val offlineMsg = if (compiledConst != null && !compiledConst(0.0).isFinite()) {
            "Error matemático en \"$textPrompt\": división entre cero o valor fuera de dominio (√ negativo, log ≤ 0)."
        } else {
            "Sin conexión detectada (modo offline automático): no pudimos interpretar \"$textPrompt\" como ecuación paso a paso. Puedes resolver cálculos directos con la calculadora científica o usar formatos como 3(x+2)=15, 2^(x+1)=16, ln(x)=2, sin(x)=0.5, 3x+2y=12; x-y=1, derivada de x^3-4x o integral de 3x^2."
        }
        _uiState.update {
            it.copy(
                inputValidationError = null,
                solutionState = SolutionUiState.Error(offlineMsg),
                currentTab = AppTab.SOLUCION,
                activeOperatorDef = null
            )
        }
    }

    private fun buildCacheKey(raw: String, onlyPowers: Boolean, angleUnit: AngleUnit): String {
        val normalized = raw.trim()
            .replace(WHITESPACE_COLLAPSE_REGEX, " ")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .lowercase()
        return "$normalized|pow=$onlyPowers|ang=${angleUnit.name}"
    }

    private fun lookupCachedSolution(
        cacheKey: String,
        rawPrompt: String,
        onlyPowers: Boolean,
        angleUnit: AngleUnit
    ): MathSolution? {
        solutionCache[cacheKey]?.let { return it }
        if (TRIG_KEYWORD_REGEX.containsMatchIn(rawPrompt)) {
            return null
        }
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
        val compiled = MathEval.compileMathExpression(
            raw,
            useDegrees = _uiState.value.angleUnit == AngleUnit.DEG
        )
        if (compiled == null) {
            _uiState.update {
                it.copy(
                    customGraphError = "Expresión no válida para graficar. Usa x, +, −, ×, ÷, ^, sin(x), √(x)."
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

    companion object {
        private val TRIG_KEYWORD_REGEX = Regex("""\b(arc|a)?(sin|sen|cos|tan)\b""", RegexOption.IGNORE_CASE)
        private val WORD_PROBLEM_REGEX = Regex("""\b(derivada|integral|l[ií]mite|sistema|ph|calcula|resuelve|factoriza)\b""", RegexOption.IGNORE_CASE)
        private val BRACE_CHARS_REGEX = Regex("""[{}]""")
        private val VAR_ASSIGN_PREFIX_REGEX = Regex("""^[a-zA-Z]\s*[=≈]\s*""")
        private val WHITESPACE_COLLAPSE_REGEX = Regex("""\s+""")
    }
}
