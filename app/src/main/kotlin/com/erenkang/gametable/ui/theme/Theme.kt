package com.erenkang.gametable.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val FeltGreen = Color(0xFF0B3D2E)
val FeltGreenLight = Color(0xFF12513D)
val Gold = Color(0xFFF2C14E)
val CardRed = Color(0xFFD32F2F)
val CardYellow = Color(0xFFF9A825)
val CardGreen = Color(0xFF388E3C)
val CardBlue = Color(0xFF1976D2)
val CardInk = Color(0xFF1A1A1A)

private val DarkColors = darkColorScheme(
    primary = Gold,
    onPrimary = CardInk,
    secondary = CardBlue,
    background = FeltGreen,
    onBackground = Color(0xFFF3F3F3),
    surface = FeltGreenLight,
    onSurface = Color(0xFFF3F3F3),
    surfaceVariant = Color(0xFF1C6349),
    error = CardRed,
)

private val LightColors = lightColorScheme(
    primary = FeltGreen,
    onPrimary = Color.White,
    secondary = CardBlue,
    background = Color(0xFFEFE7D6),
    onBackground = CardInk,
    surface = Color(0xFFFFFDF7),
    onSurface = CardInk,
    error = CardRed,
)

@Composable
fun GametableTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MaterialTheme.typography,
        content = content,
    )
}
