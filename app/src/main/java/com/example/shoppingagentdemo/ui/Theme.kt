package com.example.shoppingagentdemo.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF006874),
    secondary = Color(0xFF7D5260),
    tertiary = Color(0xFF4E5F2D),
    background = Color(0xFFFBFCFE),
    surface = Color(0xFFFFFFFF),
)

@Composable
fun ShoppingAgentTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}
