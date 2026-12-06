package com.aura.assistant.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aura.assistant.Mode
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AuraOrb(mode: Mode, level: Float, size: Dp = 160.dp) {
    val t = rememberInfiniteTransition(label = "orb")
    val busy = mode == Mode.THINKING
    val pulse by t.animateFloat(
        initialValue = 0.94f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(if (busy) 700 else 2200, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val spin by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (busy) 2200 else 9000, easing = LinearEasing)),
        label = "spin"
    )
    val lvl by animateFloatAsState(if (mode == Mode.LISTENING) level else 0f, label = "lvl")

    Canvas(Modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        val k = pulse * (1f + 0.15f * lvl)

        drawCircle(
            Brush.radialGradient(
                listOf(AuraColors.Violet.copy(alpha = 0.35f), Color.Transparent), center = c, radius = r
            ),
            radius = r
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFBFE9FF), AuraColors.Blue, AuraColors.Violet, AuraColors.Navy),
                center = Offset(c.x - r * 0.15f, c.y - r * 0.15f), radius = r * 0.7f
            ),
            radius = r * 0.55f * k
        )
        rotate(spin, pivot = c) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(AuraColors.Blue, AuraColors.Violet, Color.Transparent, AuraColors.Blue), center = c
                ),
                startAngle = 0f, sweepAngle = 280f, useCenter = false,
                topLeft = Offset(c.x - r * 0.75f, c.y - r * 0.75f),
                size = Size(r * 1.5f, r * 1.5f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun Waveform(active: Boolean, level: Float, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(
        initialValue = 0f, targetValue = 6.2832f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "phase"
    )
    val amp by animateFloatAsState(if (active) 0.15f + 0.85f * level else 0.05f, label = "amp")

    Canvas(modifier) {
        val bars = 28
        val gap = size.width / bars
        for (i in 0 until bars) {
            val h = (0.15f + abs(sin(phase + i * 0.45f))) * amp * size.height * 0.5f + 3.dp.toPx()
            val x = gap * i + gap / 2f
            drawLine(
                brush = Brush.verticalGradient(
                    listOf(AuraColors.Blue, AuraColors.Violet),
                    startY = size.height / 2f - h, endY = size.height / 2f + h
                ),
                start = Offset(x, size.height / 2f - h),
                end = Offset(x, size.height / 2f + h),
                strokeWidth = gap * 0.5f,
                cap = StrokeCap.Round
            )
        }
    }
}
