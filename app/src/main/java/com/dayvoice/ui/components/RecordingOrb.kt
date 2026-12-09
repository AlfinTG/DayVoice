package com.dayvoice.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The visual centre of the recording screen.
 *
 * Calm rings breathe slowly while the small bars around the rim move with the
 * microphone level. Every value is animated with a spring or a slow tween, so
 * the motion stays smooth instead of jumping with each sound level update.
 */
@Composable
fun RecordingOrb(
    listening: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
    diameter: Dp = 260.dp
) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "orb")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val smooth by animateFloatAsState(
        targetValue = if (listening) level.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "level"
    )

    Canvas(modifier = modifier.size(diameter)) {
        val centre = center
        val base = size.minDimension / 2f
        val core = base * (0.46f + breath * 0.015f)

        // Soft halo behind the core.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    scheme.primary.copy(alpha = if (listening) 0.32f else 0.16f),
                    scheme.primary.copy(alpha = 0f)
                ),
                center = centre,
                radius = core * 1.9f
            ),
            radius = core * 1.9f,
            center = centre
        )

        // Two slow rings that grow and fade while listening.
        if (listening) {
            repeat(2) { index ->
                val phase = ((breath + index * 0.5f) % 1f)
                drawCircle(
                    color = scheme.primary.copy(alpha = (1f - phase) * 0.18f),
                    radius = core * (1.05f + phase * 0.65f),
                    center = centre
                )
            }
        }

        // Bars around the rim, driven by the live microphone level.
        val bars = 48
        val barRadius = base * 0.72f
        val amplitude = if (listening) 0.3f + smooth * 0.7f else 0.12f
        for (index in 0 until bars) {
            val angleStep = index.toFloat() / bars * 2 * PI
            val angle = (angleStep + spin * 0.08f).toDouble()
            val wave = ((sin(angleStep * 4.0 + spin * 1.6) + 1.0) / 2.0).toFloat()
            val length = (base * (0.035f + 0.14f * amplitude * wave)).toDouble()
            val startRadius = barRadius.toDouble()
            val endRadius = startRadius + length
            val dirX = cos(angle)
            val dirY = sin(angle)
            drawLine(
                color = scheme.primary.copy(alpha = 0.18f + 0.55f * amplitude * wave),
                start = Offset(
                    (centre.x + dirX * startRadius).toFloat(),
                    (centre.y + dirY * startRadius).toFloat()
                ),
                end = Offset(
                    (centre.x + dirX * endRadius).toFloat(),
                    (centre.y + dirY * endRadius).toFloat()
                ),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // The core circle.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    if (listening) scheme.primary else scheme.primaryContainer,
                    if (listening) scheme.primary.copy(alpha = 0.86f) else scheme.primary
                ),
                center = Offset(centre.x, centre.y - core * 0.3f),
                radius = core * 1.6f
            ),
            radius = core,
            center = centre
        )
    }
}
