package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.components.CameraMathScannerOverlay
import com.example.ui.screens.GraphScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InputScreen
import com.example.ui.screens.SolutionScreen
import com.example.ui.theme.LocalMathStepColors
import com.example.ui.theme.MathStepTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = uiState.darkModeOverride ?: systemDark

            MathStepTheme(darkTheme = isDark) {
                MathStepApp(
                    uiState = uiState,
                    isDark = isDark,
                    onToggleDarkMode = { viewModel.toggleDarkMode(isDark) },
                    viewModel = viewModel
                )
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val DESTINATIONS = listOf(
    NavDestination(
        tab = AppTab.ENTRADA,
        label = "Entrada",
        selectedIcon = Icons.Filled.Edit,
        unselectedIcon = Icons.Outlined.Edit,
        testTag = "nav_input"
    ),
    NavDestination(
        tab = AppTab.SOLUCION,
        label = "Solución",
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
        testTag = "nav_solution"
    ),
    NavDestination(
        tab = AppTab.GRAFICA,
        label = "Gráfica",
        selectedIcon = Icons.Filled.AutoGraph,
        unselectedIcon = Icons.Outlined.AutoGraph,
        testTag = "nav_graph"
    ),
    NavDestination(
        tab = AppTab.HISTORIAL,
        label = "Historial",
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MathStepApp(
    uiState: MathStepUiState,
    isDark: Boolean,
    onToggleDarkMode: () -> Unit,
    viewModel: MainViewModel
) {
    val extraColors = LocalMathStepColors.current

    // Return to Entrada when user presses system Back from any secondary tab.
    BackHandler(enabled = uiState.currentTab != AppTab.ENTRADA) {
        viewModel.selectTab(AppTab.ENTRADA)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "MathStep",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(end = 10.dp)
                        ) {
                            ConnectionStatusPill(isOnline = !uiState.offlineMode)

                            OutlinedButton(
                                onClick = onToggleDarkMode,
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("theme_toggle_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, extraColors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = extraColors.formulaSurface,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = if (isDark) "Cambiar a modo claro" else "Cambiar a modo oscuro",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isDark) "Claro" else "Oscuro",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    Column {
                        HorizontalDivider(color = extraColors.cardBorder)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DESTINATIONS.forEach { dest ->
                                val selected = uiState.currentTab == dest.tab
                                val badgeCount = when (dest.tab) {
                                    AppTab.HISTORIAL -> uiState.history.size
                                    else -> 0
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    modifier = Modifier.testTag(dest.testTag),
                                    icon = {
                                        if (badgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge { Text(badgeCount.toString()) }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        DESTINATIONS.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (uiState.currentTab) {
                        AppTab.ENTRADA -> InputScreen(
                            uiState = uiState,
                            onModeChange = viewModel::setInputMode,
                            onToggleAngleUnit = viewModel::toggleAngleUnit,
                            onImageSelected = viewModel::setSelectedImage,
                            onImageNoteChange = viewModel::updateImageNote,
                            onToggleSymbolicForm = viewModel::togglePreferSymbolicForm,
                            onSolve = viewModel::solve,
                            onCalcDigit = viewModel::calcDigit,
                            onCalcDot = viewModel::calcDot,
                            onCalcOperator = viewModel::calcOperator,
                            onCalcVariable = viewModel::calcVariable,
                            onCalcFraction = viewModel::calcFraction,
                            onCalcMathFunction = viewModel::calcMathFunction,
                            onCalcSquare = viewModel::calcSquare,
                            onCalcCube = viewModel::calcCube,
                            onCalcPower = viewModel::calcPower,
                            onCalcInverse = viewModel::calcInverse,
                            onCalcTenPower = viewModel::calcTenPower,
                            onCalcFactorial = viewModel::calcFactorial,
                            onCalcPercent = viewModel::calcPercent,
                            onCalcComparison = viewModel::calcComparison,
                            onCalcSemicolon = viewModel::calcSemicolon,
                            onCalcToggleSign = viewModel::calcToggleSign,
                            onCalcClearEntry = viewModel::calcClearEntry,
                            onCalcClearAll = viewModel::calcClearAll,
                            onCalcBackspace = viewModel::calcBackspace,
                            onCalcEquals = viewModel::calcEquals,
                            onCalcEquationEquals = viewModel::calcEquationEquals,
                            onCalcMemoryClear = viewModel::calcMemoryClear,
                            onCalcMemoryRead = viewModel::calcMemoryRead,
                            onCalcMemoryAdd = viewModel::calcMemoryAdd,
                            onCalcMemorySubtract = viewModel::calcMemorySubtract,
                            onCalcMemoryStore = viewModel::calcMemoryStore,
                            onCalcDisplayEdited = viewModel::calcDisplayEdited,
                            onCalcDisplaySelectionChanged = viewModel::calcDisplaySelectionChanged,
                            onOpenCameraScanner = viewModel::openCameraScanner,
                            onExtractOcrFromImage = viewModel::extractTextFromSelectedImage
                        )

                        AppTab.SOLUCION -> SolutionScreen(
                            uiState = uiState,
                            onRetry = viewModel::solve,
                            onCancelSolve = viewModel::cancelSolve,
                            onGoToInput = { viewModel.selectTab(AppTab.ENTRADA) },
                            onGoToGraph = { viewModel.selectTab(AppTab.GRAFICA) },
                            onToggleTutorialMode = viewModel::toggleTutorialMode,
                            onToggleSymbolicForm = viewModel::togglePreferSymbolicForm,
                            onOperatorClick = viewModel::showOperatorDefinition,
                            onDismissOperator = viewModel::dismissOperatorDefinition,
                            onToggleGuidedMode = viewModel::toggleGuidedMode,
                            onStepBack = viewModel::stepBack,
                            onStepForward = viewModel::stepForward,
                            onPracticeSimilar = viewModel::generateSimilarPracticeProblem,
                            onOpenOfflineCalculator = viewModel::openOfflineCalculator,
                            onEditProblem = viewModel::editCurrentSolutionProblem
                        )

                        AppTab.GRAFICA -> GraphScreen(
                            uiState = uiState,
                            onCustomExprChange = viewModel::updateCustomGraphExprInput,
                            onPlotCustomExpr = viewModel::plotCustomGraphExpr,
                            onClearCustomExpr = viewModel::clearCustomGraphExpr
                        )

                        AppTab.HISTORIAL -> HistoryScreen(
                            history = uiState.history,
                            onSelectSolution = viewModel::openHistorySolution,
                            onClearHistory = viewModel::clearHistory
                        )
                    }
                }
            }
        }

        if (uiState.showCameraScanner) {
            CameraMathScannerOverlay(
                onDismiss = viewModel::closeCameraScanner,
                onUseExpression = viewModel::useRecognizedMathText
            )
        }
    }
}

@Composable
private fun ConnectionStatusPill(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalMathStepColors.current
    val dotColor by animateColorAsState(
        targetValue = if (isOnline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
        animationSpec = tween(durationMillis = 450),
        label = "connection_dot_color"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isOnline) extraColors.emeraldContainer else MaterialTheme.colorScheme.errorContainer,
        animationSpec = tween(durationMillis = 450),
        label = "connection_bg_color"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isOnline) extraColors.emeraldBorder else MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = 450),
        label = "connection_border_color"
    )
    val textColor by animateColorAsState(
        targetValue = if (isOnline) extraColors.onEmeraldContainer else MaterialTheme.colorScheme.onErrorContainer,
        animationSpec = tween(durationMillis = 450),
        label = "connection_text_color"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .testTag("connection_status_badge")
            .semantics(mergeDescendants = true) {
                contentDescription = if (isOnline) "Estado de red: con conexión" else "Estado de red: sin conexión"
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            AnimatedContent(
                targetState = isOnline,
                transitionSpec = {
                    (fadeIn(tween(300)) + slideInVertically { -it / 2 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically { it / 2 })
                },
                label = "connection_status_text"
            ) { online ->
                Text(
                    text = if (online) "Con conexión" else "Sin conexión",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
