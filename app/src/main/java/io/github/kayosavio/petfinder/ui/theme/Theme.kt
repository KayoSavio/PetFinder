package io.github.kayosavio.petfinder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Green = Color(0xFF2E7D32)
val Orange = Color(0xFFF57C00)
val AlertRed = Color(0xFFD32F2F)

private val Light = lightColorScheme(
    primary = Green,
    secondary = Orange,
    tertiary = Color(0xFF6D4C41),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF81C784),
    secondary = Color(0xFFFFB74D),
    tertiary = Color(0xFFBCAAA4),
)

@Composable
fun PetFinderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
