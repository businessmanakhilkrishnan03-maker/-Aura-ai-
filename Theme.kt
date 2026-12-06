package com.aura.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object AuraColors {
    val Bg = Color(0xFF03040B)
    val Navy = Color(0xFF0A1230)
    val Surface = Color(0xFF0D1736)
    val Blue = Color(0xFF00B8FF)
    val Violet = Color(0xFF8B5CF6)
    val Text = Color(0xFFE6ECFF)
    val Muted = Color(0xFF8A96B8)
}

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AuraColors.Blue,
            onPrimary = Color.Black,
            secondary = AuraColors.Violet,
            background = AuraColors.Bg,
            onBackground = AuraColors.Text,
            surface = AuraColors.Surface,
            onSurface = AuraColors.Text,
            surfaceVariant = AuraColors.Navy,
            onSurfaceVariant = AuraColors.Muted
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(AuraColors.Bg, AuraColors.Navy)))
        ) { content() }
    }
}
