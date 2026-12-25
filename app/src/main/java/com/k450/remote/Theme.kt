package com.k450.remote

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Bleu de la LED « LINK » du caisson : réservé à l'action principale et à l'état de liaison. */
val LinkBlue = Color(0xFF4DA3FF)
val BarBlack = Color(0xFF0B0E11)
val BarText = Color(0xFFE6EDF5)
val BarDim = Color(0xFF9AA8B6)

private val Dark = darkColorScheme(
    primary = LinkBlue, onPrimary = Color(0xFF00264D),
    primaryContainer = Color(0xFF0F3B68), onPrimaryContainer = Color(0xFFD3E6FF),
    secondaryContainer = Color(0xFF2A343E), onSecondaryContainer = Color(0xFFDCE5EE),
    background = Color(0xFF14181C), onBackground = Color(0xFFE2E7EC),
    surface = Color(0xFF14181C), onSurface = Color(0xFFE2E7EC),
    surfaceVariant = Color(0xFF29313A), onSurfaceVariant = Color(0xFFB4C0CC),
    surfaceContainer = Color(0xFF1C2228), surfaceContainerHigh = Color(0xFF252D35),
    surfaceContainerHighest = Color(0xFF2F3841), outline = Color(0xFF6F7D8B),
    outlineVariant = Color(0xFF3B4651),
)

private val Light = lightColorScheme(
    primary = Color(0xFF0B5CAD), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E6FF), onPrimaryContainer = Color(0xFF00264D),
    secondaryContainer = Color(0xFFDAE3EC), onSecondaryContainer = Color(0xFF1C2833),
    background = Color(0xFFF4F6F8), onBackground = Color(0xFF171C21),
    surface = Color(0xFFF4F6F8), onSurface = Color(0xFF171C21),
    surfaceVariant = Color(0xFFDDE4EA), onSurfaceVariant = Color(0xFF45515D),
    surfaceContainer = Color(0xFFE9EDF1), surfaceContainerHigh = Color(0xFFE1E6EB),
    surfaceContainerHighest = Color(0xFFD8DFE5), outline = Color(0xFF707D8A),
    outlineVariant = Color(0xFFC0CAD3),
)

@Composable
fun K450Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
