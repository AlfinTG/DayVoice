package com.dayvoice.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * The most important control in the app: a large, clear microphone button.
 * It shows a calm pulse while listening and a stop icon while recording.
 */
@Composable
fun MicButton(
    listening: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 132
) {
    val scheme = MaterialTheme.colorScheme
    val pulse = rememberInfiniteTransition(label = "micPulse").animateFloat(
        initialValue = 1f,
        targetValue = if (listening) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (listening) {
            Surface(
                modifier = Modifier
                    .size((size + 28).dp)
                    .scale(pulse.value),
                shape = CircleShape,
                color = scheme.primary.copy(alpha = 0.18f)
            ) {}
        }
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = if (enabled) scheme.primary else scheme.surfaceVariant,
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(size.dp)
                .semantics {
                    contentDescription = if (listening) "Stop recording" else "Start recording your day"
                }
        ) {
            Box(Modifier.background(Color.Transparent), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = null,
                    tint = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
                    modifier = Modifier.size((size / 2.6).dp)
                )
            }
        }
    }
}

/** Simple audio level meter: 5 rounded bars that move with the microphone level. */
@Composable
fun Waveform(
    level: Float,
    listening: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 9,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Canvas(modifier = modifier) {
        val barWidth = size.width / (barCount * 1.7f)
        val gap = (size.width - barWidth * barCount) / (barCount - 1).coerceAtLeast(1)
        val centreY = size.height / 2f
        for (index in 0 until barCount) {
            val sway = if (listening) {
                abs(sin(phase + index * 0.7f)) * 0.45f + 0.25f
            } else {
                0.12f
            }
            val height = (size.height * (0.22f + level * 0.7f * sway)).coerceIn(4f, size.height)
            val x = index * (barWidth + gap) + barWidth / 2f
            drawLine(
                color = color.copy(alpha = if (listening) 0.9f else 0.35f),
                start = Offset(x, centreY - height / 2),
                end = Offset(x, centreY + height / 2),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

/** Small row of dots used to show how many entries a day has. */
@Composable
fun EntryDots(count: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(count.coerceAtMost(3)) {
            Box(
                Modifier
                    .size(4.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}
