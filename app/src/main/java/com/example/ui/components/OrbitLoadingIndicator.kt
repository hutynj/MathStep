package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class OrbitKeyframe(
    val xFactor: Float,
    val scale: Float,
    val alpha: Float
)

private val ORBIT_KEYFRAMES = arrayOf(
    OrbitKeyframe(0.250f, 0.736840f, 0.65f),  // 0%
    OrbitKeyframe(0.235f, 0.684208f, 0.58f),  // 5%
    OrbitKeyframe(0.182f, 0.631576f, 0.51f),  // 10%
    OrbitKeyframe(0.129f, 0.578944f, 0.44f),  // 15%
    OrbitKeyframe(0.076f, 0.526312f, 0.37f),  // 20%
    OrbitKeyframe(0.000f, 0.473680f, 0.30f),  // 25%
    OrbitKeyframe(-0.076f, 0.526312f, 0.37f), // 30%
    OrbitKeyframe(-0.129f, 0.578944f, 0.44f), // 35%
    OrbitKeyframe(-0.182f, 0.631576f, 0.51f), // 40%
    OrbitKeyframe(-0.235f, 0.684208f, 0.58f), // 45%
    OrbitKeyframe(-0.250f, 0.736840f, 0.65f), // 50%
    OrbitKeyframe(-0.235f, 0.789472f, 0.72f), // 55%
    OrbitKeyframe(-0.182f, 0.842104f, 0.79f), // 60%
    OrbitKeyframe(-0.129f, 0.894736f, 0.86f), // 65%
    OrbitKeyframe(-0.076f, 0.947368f, 0.93f), // 70%
    OrbitKeyframe(0.000f, 1.000000f, 1.00f),  // 75%
    OrbitKeyframe(0.076f, 0.947368f, 0.93f),  // 80%
    OrbitKeyframe(0.129f, 0.894736f, 0.86f),  // 85%
    OrbitKeyframe(0.182f, 0.842104f, 0.79f),  // 90%
    OrbitKeyframe(0.235f, 0.789472f, 0.72f),  // 95%
    OrbitKeyframe(0.250f, 0.736840f, 0.65f)   // 100%
)

private fun sampleOrbit(progress: Float): OrbitKeyframe {
    val wrapped = ((progress % 1f) + 1f) % 1f
    val scaled = wrapped * 20f
    val idx = scaled.toInt().coerceIn(0, 19)
    val frac = scaled - idx
    val a = ORBIT_KEYFRAMES[idx]
    val b = ORBIT_KEYFRAMES[idx + 1]
    return OrbitKeyframe(
        xFactor = a.xFactor + (b.xFactor - a.xFactor) * frac,
        scale = a.scale + (b.scale - a.scale) * frac,
        alpha = a.alpha + (b.alpha - a.alpha) * frac
    )
}

/**
 * Custom 3D-depth two-dot orbital loading indicator matching the user's CSS keyframes
 * (--uib-size, --uib-dot-size = size * 0.4, --uib-speed = 1500ms linear infinite).
 */
@Composable
fun OrbitLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    durationMillis: Int = 1500
) {
    val transition = rememberInfiniteTransition(label = "orbit_loading")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_phase"
    )

    val dotHeight = size * 0.4f
    Canvas(
        modifier = modifier
            .size(width = size, height = dotHeight)
            .semantics { contentDescription = "Cargando solución" }
    ) {
        val uibSizePx = this.size.width
        val baseRadius = (uibSizePx * 0.4f) / 2f
        val centerY = this.size.height / 2f
        val centerX = this.size.width / 2f

        val dotA = sampleOrbit(progress)
        val dotB = sampleOrbit(progress + 0.5f)

        // Draw background (smaller) dot first so foreground dot naturally overlaps in front
        val first = if (dotA.scale <= dotB.scale) dotA else dotB
        val second = if (dotA.scale <= dotB.scale) dotB else dotA

        drawCircle(
            color = color.copy(alpha = first.alpha.coerceIn(0f, 1f)),
            radius = baseRadius * first.scale,
            center = Offset(centerX + uibSizePx * first.xFactor, centerY)
        )
        drawCircle(
            color = color.copy(alpha = second.alpha.coerceIn(0f, 1f)),
            radius = baseRadius * second.scale,
            center = Offset(centerX + uibSizePx * second.xFactor, centerY)
        )
    }
}
