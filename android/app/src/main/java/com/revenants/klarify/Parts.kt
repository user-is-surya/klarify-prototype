package com.revenants.klarify

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The largest font size, up to the one in [style], at which no word is wider than [room] pixels. */
fun TextMeasurer.fit(text: String, style: TextStyle, room: Int, oneLine: Boolean = false): TextUnit {
    val parts = if (oneLine) listOf(text) else text.split(' ')
    var s = style.fontSize.value
    while (s > 4f && parts.any { measure(it, style.copy(fontSize = s.sp), softWrap = false).size.width + 1 > room }) s *= .96f
    return s.sp
}

/** As large as [style] asks for, but never so large that a word would be cut in two. Grows with the phone's font size. */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start, oneLine: Boolean = false, color: Color = Color.Unspecified) = BoxWithConstraints(modifier) {
    val measure = rememberTextMeasurer()
    val room = constraints.maxWidth
    val size = remember(text, style, room, LocalDensity.current, oneLine) { measure.fit(text, style, room, oneLine) }
    Text(text, Modifier.align(if (align == TextAlign.Center) Alignment.Center else Alignment.CenterStart), color = color, style = style.copy(fontSize = size),
        textAlign = align, softWrap = !oneLine, maxLines = if (oneLine) 1 else Int.MAX_VALUE)
}

/** Very large system fonts would push what matters off the screen, so the few giant words stop growing at [most]. */
@Composable
fun TextStyle.atMost(most: Dp) = with(LocalDensity.current) { if (fontSize.toPx() > most.toPx()) copy(fontSize = most.toSp()) else this@atMost }

@Composable
fun ScreenTitle(text: String) = FitText(text, MaterialTheme.typography.headlineLarge, Modifier.fillMaxWidth().semantics { heading() })

@Composable
fun DemoTag() = Text(Txt.DEMO(), Modifier.background(Look.pane, RoundedCornerShape(8.dp)).border(2.dp, Look.ink, RoundedCornerShape(8.dp))
    .padding(horizontal = 12.dp, vertical = 5.dp), color = Look.ink, style = MaterialTheme.typography.labelLarge)

/** A sound's icon on its level's sign. [off] draws only the outline. */
@Composable
fun SoundSign(sound: Sound, level: Level, size: Dp, modifier: Modifier = Modifier, off: Boolean = false) {
    val sign = Look.sign(level)
    val skin = if (off) Modifier.border(2.dp, Look.soft, sign) else Modifier.background(Look.lamp(level), sign)
    Box(modifier.size(size).then(skin), Alignment.Center) {
        Icon(painterResource(sound.icon), null, Modifier.size(size * (if (level == Level.IMPORTANT) .46f else .56f)), tint = if (off) Look.soft else Look.on(level))
    }
}

@Composable
fun Act(text: String, modifier: Modifier = Modifier, strong: Boolean = true, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val m = modifier.heightIn(min = 54.dp)
    val pad = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    val inside: @Composable () -> Unit = {
        icon?.let { Icon(painterResource(it), null, Modifier.padding(end = 10.dp).size(24.dp)) }
        FitText(text, MaterialTheme.typography.labelLarge)
    }
    if (strong) Button(onClick, m, enabled, shape, ButtonDefaults.buttonColors(Look.ink, Look.pane), contentPadding = pad) { inside() }
    else OutlinedButton(onClick, m, enabled, shape, border = BorderStroke(2.dp, if (enabled) Look.ink else Look.ink.copy(alpha = .3f)), contentPadding = pad) { inside() }
}

/** False if the person has turned animations off in Android's settings. */
@Composable
fun motion() = remember { ValueAnimator.areAnimatorsEnabled() }

/** Draws the vibration pattern of a level: what you see here is what you feel. */
@Composable
fun Buzz(level: Level, modifier: Modifier) {
    val color = LocalContentColor.current
    val feel = when (level) { Level.URGENT -> Txt.FEEL_URGENT(); Level.IMPORTANT -> Txt.FEEL_IMPORTANT(); Level.INFO -> Txt.FEEL_INFO() }
    Canvas(modifier.semantics { contentDescription = feel }) {
        val parts = when (level) {
            Level.URGENT -> List(4) { it * 1150f to 900f }
            Level.IMPORTANT -> listOf(0f to 450f, 650f to 450f)
            Level.INFO -> listOf(0f to 200f)
        }
        val k = size.width / 4350f
        parts.forEach { (at, len) -> drawRoundRect(color, Offset(at * k, 0f), Size(len * k, size.height), CornerRadius(size.height / 4)) }
    }
}

enum class Line { LISTENING, LOOKING, LOST, DEAF }

/** The home screen's one picture, edge to edge: a slow ripple while listening, dashes while looking, a break when lost, flat when deaf. */
@Composable
fun SignalLine(line: Line, modifier: Modifier) {
    val color = LocalContentColor.current
    // One breath takes eight seconds. Without animation it rests at a fixed height.
    val still = remember { mutableFloatStateOf(.8f) }
    val breath by if (line == Line.LISTENING && motion()) rememberInfiniteTransition(label = "breath")
        .animateFloat(.45f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse), label = "breath") else still
    Canvas(modifier) {
        val mid = size.height / 2
        val w = 7.dp.toPx()
        val dash = if (line == Line.LOOKING) PathEffect.dashPathEffect(floatArrayOf(18.dp.toPx(), 20.dp.toPx())) else null
        when (line) {
            Line.LOST -> {
                val cut = size.width * .12f
                val c = size.width * .5f
                drawLine(color, Offset(0f, mid), Offset(c - cut, mid), w, StrokeCap.Round)
                drawLine(color, Offset(c + cut, mid), Offset(size.width, mid), w, StrokeCap.Round)
                drawLine(color, Offset(c - cut, mid - cut * .6f), Offset(c - cut, mid + cut * .6f), w, StrokeCap.Round)
                drawLine(color, Offset(c + cut, mid - cut * .6f), Offset(c + cut, mid + cut * .6f), w, StrokeCap.Round)
            }
            Line.LISTENING -> {
                val p = Path()
                val step = 2.dp.toPx()
                var x = 0f
                while (x <= size.width + step) {
                    val d = (x - size.width / 2) / size.width
                    val y = mid - (mid - w) * breath * sin(d * 2 * PI.toFloat() * 5f + PI.toFloat() / 2) * exp(-(d * d) / .05f)
                    if (x == 0f) p.moveTo(x, y) else p.lineTo(x, y)
                    x += step
                }
                drawPath(p, color, style = Stroke(w, cap = StrokeCap.Round))
            }
            else -> drawLine(color, Offset(0f, mid), Offset(size.width, mid), w, StrokeCap.Round, dash)
        }
    }
}
