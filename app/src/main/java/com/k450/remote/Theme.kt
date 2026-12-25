@file:OptIn(ExperimentalTextApi::class)

package com.k450.remote

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Night = Color(0xFF240511)
val Wine = Color(0xFF3D0A20)
val Raspberry = Color(0xFFB8274A)
val Rule = Color(0xFF6B2740)
val Cream = Color(0xFFFFF1EC)
val Rose = Color(0xFFE3B9C5)

/** Les bleus sont réservés à l'ID SET, comme la LED du caisson. */
val Sky = Color(0xFFA9D5FF)
val SkyInk = Color(0xFF0A2340)
val LedBlue = Color(0xFF0A5FD0)
val Progress = Color(0xFF235FAE)

private val displayFonts = HashMap<Pair<Int, Int>, FontFamily>()

/** Anybody, police à chasse variable (50 à 150 %). Une famille est créée par couple utilisé. */
fun display(width: Int = 100, weight: Int = 800): FontFamily = displayFonts.getOrPut(width to weight) {
    FontFamily(
        Font(
            R.font.anybody, FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.width(width.toFloat()), FontVariation.weight(weight)),
        )
    )
}

private val Hanken = FontFamily(
    listOf(400, 700).map {
        Font(R.font.hanken_grotesk, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

private fun text(size: Int, line: Int, weight: Int = 400) =
    TextStyle(fontFamily = Hanken, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

private fun title(size: Int, line: Int, width: Int = 100, weight: Int = 800) =
    TextStyle(fontFamily = display(width, weight), fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

private val Type = Typography(
    displaySmall = title(44, 46, 88),
    headlineMedium = title(34, 36, 112),
    headlineSmall = title(26, 30, 110),
    titleLarge = title(22, 26, 100, 700),
    titleMedium = title(18, 21, 80, 600),
    titleSmall = text(17, 22, 700),
    bodyLarge = text(17, 23),
    bodyMedium = text(16, 21),
    bodySmall = text(14, 18),
    labelLarge = text(16, 20, 700),
    labelMedium = text(14, 17),
)

/** L'app sert surtout le soir devant la télé : une seule palette, sombre. */
@Composable
fun K450Theme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Cream, onPrimary = Wine, secondary = Sky, onSecondary = SkyInk,
        background = Wine, onBackground = Cream, surface = Night, onSurface = Cream,
        onSurfaceVariant = Rose, outline = Rose, outlineVariant = Rule,
        error = Color(0xFFFFB4A6), onError = Night,
        inverseSurface = Cream, inverseOnSurface = Wine,
    ),
    typography = Type,
    content = content,
)
