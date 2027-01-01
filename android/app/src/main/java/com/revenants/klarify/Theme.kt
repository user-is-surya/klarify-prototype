package com.revenants.klarify

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Every colour, shape and text size in the app. Restyle here. LookTest checks that text stays readable on each colour. */
object Look {
    val ink = Color(0xFF14213D)
    val glass = Color(0xFFDCE8E6)   // the app at rest
    val pane = Color(0xFFF1F6F5)
    val red = Color(0xFFC81E36)
    val amber = Color(0xFFF2A900)
    val blue = Color(0xFF2459D1)
    val dark = Color(0xFF47526B)    // not hearing: no board, board lost, microphone fault
    val soft = Color(0xFF43506B)    // quieter words on glass or pane

    fun lamp(l: Level) = when (l) { Level.URGENT -> red; Level.IMPORTANT -> amber; Level.INFO -> blue }
    fun on(l: Level) = if (l == Level.IMPORTANT) ink else Color.White

    private val octagon: Shape = GenericShape { s, _ ->
        val x = s.width * .293f; val y = s.height * .293f
        moveTo(x, 0f); lineTo(s.width - x, 0f); lineTo(s.width, y); lineTo(s.width, s.height - y)
        lineTo(s.width - x, s.height); lineTo(x, s.height); lineTo(0f, s.height - y); lineTo(0f, y); close()
    }
    private val diamond: Shape = GenericShape { s, _ ->
        moveTo(s.width / 2, 0f); lineTo(s.width, s.height / 2); lineTo(s.width / 2, s.height); lineTo(0f, s.height / 2); close()
    }

    /** Like road signs: stop, warning, information. They tell the levels apart without colour. */
    fun sign(l: Level): Shape = when (l) { Level.URGENT -> octagon; Level.IMPORTANT -> diamond; Level.INFO -> CircleShape }
}

/** Tamil letters stack above and below the line and must not be squeezed together, so they get more height and no tight spacing. */
private fun type(size: Int, weight: FontWeight, tamil: Boolean, tight: TextUnit = 0.em) = TextStyle(
    fontSize = size.sp, lineHeight = (if (tamil) 1.42f else if (size > 30) 1.12f else 1.38f).em, fontWeight = weight, letterSpacing = if (tamil) 0.em else tight,
)

@Composable
fun KlarifyTheme(tamil: Boolean, content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Look.ink, onPrimary = Color.White, secondary = Look.ink, background = Look.glass, onBackground = Look.ink, surface = Look.glass,
        onSurface = Look.ink, onSurfaceVariant = Look.ink, secondaryContainer = Look.ink, onSecondaryContainer = Color.White,
        surfaceContainer = Look.pane, surfaceVariant = Look.pane, surfaceContainerHighest = Look.pane, outline = Look.ink,
    ),
    typography = Typography(
        displayLarge = type(76, FontWeight.Black, tamil, (-0.03).em),     // the sound's name; FitText shrinks it to the screen
        headlineLarge = type(42, FontWeight.Black, tamil, (-0.025).em),   // screen titles
        headlineMedium = type(28, FontWeight.Bold, tamil, (-0.015).em),
        titleLarge = type(23, FontWeight.ExtraBold, tamil, (-0.01).em),
        titleMedium = type(19, FontWeight.Bold, tamil),
        bodyLarge = type(18, FontWeight.Normal, tamil),
        bodyMedium = type(16, FontWeight.Normal, tamil),
        labelLarge = type(17, FontWeight.Bold, tamil),
        labelMedium = type(14, FontWeight.Bold, tamil),
    ),
    content = content,
)
