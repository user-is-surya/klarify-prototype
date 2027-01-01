package com.revenants.klarify

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Every colour and text size in the app. Restyle here. */
object Look {
    val ink = Color(0xFF14213D)
    val glass = Color(0xFFDCE8E6)   // the lamp at rest
    val pane = Color(0xFFF1F6F5)
    val red = Color(0xFFC81E36)
    val amber = Color(0xFFF2A900)
    val blue = Color(0xFF2459D1)
    val dark = Color(0xFF47526B)    // the lamp with no connection

    fun lamp(l: Level) = when (l) { Level.URGENT -> red; Level.IMPORTANT -> amber; Level.INFO -> blue }
    fun on(l: Level) = if (l == Level.IMPORTANT) ink else Color.White
}

@Composable
fun KlarifyTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Look.ink, onPrimary = Color.White, secondary = Look.ink, background = Look.glass, onBackground = Look.ink, surface = Look.glass,
        onSurface = Look.ink, onSurfaceVariant = Look.ink, secondaryContainer = Look.ink, onSecondaryContainer = Color.White,
        surfaceContainer = Look.pane, surfaceVariant = Look.pane, surfaceContainerHighest = Look.pane, outline = Look.ink,
    ),
    typography = Typography(
        displayLarge = TextStyle(fontSize = 58.sp, lineHeight = 70.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.035).em),
        headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em),
        titleMedium = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold),
        bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
        bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
        labelLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
        labelMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    ),
    content = content,
)
