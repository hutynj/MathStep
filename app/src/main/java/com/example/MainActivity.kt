package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MenuBook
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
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
        selectedIcon = Icons.Filled.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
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
                        OutlinedButton(
                            onClick = onToggleDarkMode,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .heightIn(min = 40.dp)
                                .testTag("theme_toggle_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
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
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isDark) "Modo claro" else "Modo oscuro",
                                style = MaterialTheme.typography.labelMedium
                            )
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
                            onSelectQuickExample = viewModel::applyQuickExample,
                            onModeChange = viewModel::setInputMode,
                            onToggleKeyboard = viewModel::toggleKeyboard,
                            onTextChange = viewModel::updateTextFieldValue,
                            onInsertSymbol = viewModel::insertSymbol,
                            onBackspace = viewModel::backspaceInput,
                            onClear = viewModel::clearInput,
                            onImageSelected = viewModel::setSelectedImage,
                            onImageNoteChange = viewModel::updateImageNote,
                            onToggleSymbolicForm = viewModel::togglePreferSymbolicForm,
                            onSolve = viewModel::solve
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
                            onStepForward = viewModel::stepForward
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
    }
}
