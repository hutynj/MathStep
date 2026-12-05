package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MathStepExtraColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val formulaSurface: Color,
    val emeraldAccent: Color,
    val emeraldContainer: Color,
    val emeraldBorder: Color,
    val onEmeraldContainer: Color,
    val tutorialBannerBg: Color,
    val tutorialBannerBorder: Color,
    val onTutorialBanner: Color,
    val operatorHighlightBg: Color,
    val graphGrid: Color,
    val graphAxis: Color,
    val graphLabel: Color,
    val calcMemoryBg: Color,
    val calcMemoryFg: Color,
    val calcSciBg: Color,
    val calcSciFg: Color,
    val calcClearBg: Color,
    val calcClearFg: Color,
    val calcDigitBg: Color,
    val calcDigitFg: Color,
    val calcOpBg: Color,
    val calcOpFg: Color,
    val calcEqualsBg: Color,
    val calcEqualsFg: Color,
    val calcEqBg: Color,
    val calcEqFg: Color,
    val calcAlgebraBg: Color,
    val calcAlgebraFg: Color,
    val calcConstBg: Color,
    val calcConstFg: Color
)

val LocalMathStepColors = staticCompositionLocalOf {
    MathStepExtraColors(
        isDark = false,
        cardBorder = Slate200,
        formulaSurface = Slate50,
        emeraldAccent = Emerald700,
        emeraldContainer = Emerald50,
        emeraldBorder = Emerald200,
        onEmeraldContainer = Emerald800,
        tutorialBannerBg = Sky50,
        tutorialBannerBorder = Sky300,
        onTutorialBanner = Sky700,
        operatorHighlightBg = Color(0x220284C7),
        graphGrid = Slate200,
        graphAxis = Slate400,
        graphLabel = Slate600,
        calcMemoryBg = Slate200,
        calcMemoryFg = Slate900,
        calcSciBg = Slate900,
        calcSciFg = Color.White,
        calcClearBg = Red50,
        calcClearFg = Red600,
        calcDigitBg = Sky50,
        calcDigitFg = Slate900,
        calcOpBg = Emerald50,
        calcOpFg = Emerald800,
        calcEqualsBg = Emerald600,
        calcEqualsFg = Color.White,
        calcEqBg = Violet600,
        calcEqFg = Color.White,
        calcAlgebraBg = Color(0xFFF5F3FF),
        calcAlgebraFg = Color(0xFF5B21B6),
        calcConstBg = Color(0xFFFFFBEB),
        calcConstFg = Color(0xFF92400E)
    )
}

private val LightColorScheme = lightColorScheme(
    primary = Sky600,
    onPrimary = Color.White,
    primaryContainer = Sky50,
    onPrimaryContainer = Sky700,
    secondary = Slate700,
    onSecondary = Color.White,
    secondaryContainer = Slate100,
    onSecondaryContainer = Slate800,
    tertiary = Emerald600,
    onTertiary = Color.White,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate200,
    outlineVariant = Slate300,
    error = Red600,
    onError = Color.White,
    errorContainer = Red50,
    onErrorContainer = Red600
)

private val DarkColorScheme = darkColorScheme(
    primary = Sky400,
    onPrimary = Slate950,
    primaryContainer = Sky950,
    onPrimaryContainer = Sky300,
    secondary = Slate300,
    onSecondary = Slate950,
    secondaryContainer = Slate800,
    onSecondaryContainer = Slate100,
    tertiary = Emerald400,
    onTertiary = Slate950,
    background = Slate950,
    onBackground = Slate100,
    surface = Slate900,
    onSurface = Slate100,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate800,
    outlineVariant = Slate700,
    error = Red400,
    onError = Slate950,
    errorContainer = Red950,
    onErrorContainer = Red400
)

@Composable
fun MathStepTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) {
        MathStepExtraColors(
            isDark = true,
            cardBorder = Slate800,
            formulaSurface = Slate950,
            emeraldAccent = Emerald400,
            emeraldContainer = Emerald950.copy(alpha = 0.7f),
            emeraldBorder = Color(0xFF065F46),
            onEmeraldContainer = Emerald200,
            tutorialBannerBg = Sky950.copy(alpha = 0.6f),
            tutorialBannerBorder = Sky700,
            onTutorialBanner = Sky300,
            operatorHighlightBg = Color(0x2E38BDF8),
            graphGrid = Slate800,
            graphAxis = Slate500,
            graphLabel = Slate400,
            calcMemoryBg = Slate800,
            calcMemoryFg = Slate100,
            calcSciBg = Slate950,
            calcSciFg = Slate100,
            calcClearBg = Red950,
            calcClearFg = Red400,
            calcDigitBg = Sky950,
            calcDigitFg = Sky300,
            calcOpBg = Emerald950,
            calcOpFg = Emerald200,
            calcEqualsBg = Emerald600,
            calcEqualsFg = Color.White,
            calcEqBg = Violet600,
            calcEqFg = Color.White,
            calcAlgebraBg = Color(0xFF2E1065),
            calcAlgebraFg = Color(0xFFDDD6FE),
            calcConstBg = Color(0xFF451A03),
            calcConstFg = Color(0xFFFDE68A)
        )
    } else {
        MathStepExtraColors(
            isDark = false,
            cardBorder = Slate200,
            formulaSurface = Slate50,
            emeraldAccent = Emerald700,
            emeraldContainer = Emerald50,
            emeraldBorder = Emerald200,
            onEmeraldContainer = Emerald800,
            tutorialBannerBg = Sky50,
            tutorialBannerBorder = Color(0xFFBAE6FD),
            onTutorialBanner = Sky700,
            operatorHighlightBg = Color(0x220284C7),
            graphGrid = Slate200,
            graphAxis = Slate400,
            graphLabel = Slate600,
            calcMemoryBg = Slate200,
            calcMemoryFg = Slate900,
            calcSciBg = Slate900,
            calcSciFg = Color.White,
            calcClearBg = Red50,
            calcClearFg = Red600,
            calcDigitBg = Sky50,
            calcDigitFg = Slate900,
            calcOpBg = Emerald50,
            calcOpFg = Emerald800,
            calcEqualsBg = Emerald600,
            calcEqualsFg = Color.White,
            calcEqBg = Violet600,
            calcEqFg = Color.White,
            calcAlgebraBg = Color(0xFFF5F3FF),
            calcAlgebraFg = Color(0xFF5B21B6),
            calcConstBg = Color(0xFFFFFBEB),
            calcConstFg = Color(0xFF92400E)
        )
    }

    CompositionLocalProvider(LocalMathStepColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
