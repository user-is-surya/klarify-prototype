package com.revenants.klarify

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

/**
 * One alert, filling the whole screen over whatever was open. Each level has its own colour, sign and arrangement:
 * urgent is centred under a white banner, important is a large diamond at the left, info sits quietly at the bottom.
 * "Got it" never scrolls away.
 */
@Composable
fun AlertScreen(a: Alert, gotIt: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Klarify", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (a.demo) DemoTag()
    }
    if (a.level == Level.URGENT) FitText(a.level.word, MaterialTheme.typography.headlineLarge.atMost(50.dp).copy(color = Look.red),
        Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 24.dp, vertical = 6.dp), TextAlign.Center)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // Long words, Tamil and large fonts need more height. Shrink the sign first, then the name, so that what to do stays in view.
        val measure = rememberTextMeasurer()
        val density = LocalDensity.current
        val type = MaterialTheme.typography
        val full = (maxHeight * .32f).coerceIn(88.dp, 210.dp)
        val room = with(density) { (maxWidth - 48.dp).roundToPx() }
        val (sign, name, action) = remember(a.id, type, density, maxWidth, maxHeight, a.sound.label) {
            val sizes = listOf(1f, .9f, .8f, .7f, .6f, .5f, .42f, .36f, .3f, .24f, .2f).map { k ->
                val n = type.displayLarge.run { copy(fontSize = fontSize * k) }
                val d = type.headlineMedium.run { copy(fontSize = fontSize * (.35f + .65f * k)) }
                Triple((full * k).coerceAtLeast(44.dp), n.copy(fontSize = measure.fit(a.sound.label, n, room)), d.copy(fontSize = measure.fit(a.sound.action, d, room)))
            }
            fun tall(t: String, style: TextStyle) = measure.measure(t, style, constraints = Constraints(maxWidth = room)).size.height
            fun fits(size: Triple<Dp, TextStyle, TextStyle>, all: Boolean): Boolean {
                val (s, n, d) = size
                val info = if (a.level == Level.INFO) tall(a.level.word, type.titleLarge) else 0
                val end = if (all) tall(Txt.JUST_NOW(), type.bodyLarge) else 0
                return with(density) { (s + if (all) 92.dp else 44.dp).toPx() } + tall(a.sound.label, n) + tall(a.sound.action, d) + info + end <= with(density) { maxHeight.toPx() }
            }
            // When space is very short, the pattern and the time may need a scroll; the name and what to do should not.
            sizes.take(6).firstOrNull { fits(it, true) } ?: sizes.firstOrNull { fits(it, false) } ?: sizes.last()
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = if (a.level == Level.INFO) Arrangement.Bottom else Arrangement.Center,
            horizontalAlignment = if (a.level == Level.URGENT) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            when (a.level) {
                Level.URGENT -> UrgentSign(a.sound, sign)
                Level.IMPORTANT -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(sign * .84f).background(Look.ink, Look.sign(a.level)), Alignment.Center) {
                        Icon(painterResource(a.sound.icon), null, Modifier.size(sign * .4f), tint = Look.amber)
                    }
                    Spacer(Modifier.width(16.dp))
                    FitText(a.level.word, MaterialTheme.typography.headlineLarge.atMost(50.dp), Modifier.weight(1f))
                }
                Level.INFO -> {
                    Box(Modifier.size(sign * .8f).border(5.dp, Color.White, Look.sign(a.level)), Alignment.Center) {
                        Icon(painterResource(a.sound.icon), null, Modifier.size(sign * .44f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(a.level.word, style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.height(if (a.level == Level.INFO) 2.dp else 18.dp))
            val align = if (a.level == Level.URGENT) TextAlign.Center else TextAlign.Start
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }) {
                FitText(a.sound.label, name, Modifier.fillMaxWidth(), align)
                Spacer(Modifier.height(8.dp))
                Text(a.sound.action, Modifier.fillMaxWidth(), style = action, textAlign = align)
            }
            Spacer(Modifier.height(20.dp))
            Buzz(a.level, Modifier.fillMaxWidth().height(20.dp))
            Spacer(Modifier.height(8.dp))
            Text(ago(a.at), style = MaterialTheme.typography.bodyLarge)
        }
    }
    val (back, front) = if (a.level == Level.IMPORTANT) Look.ink to Color.White else Color.White to Look.lamp(a.level)
    Button(gotIt, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp).heightIn(min = 84.dp), shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(back, front), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        FitText(Txt.GOT_IT(), MaterialTheme.typography.headlineLarge.atMost(50.dp), align = TextAlign.Center, oneLine = true)
    }
}

/** A white stop sign with a second edge that swells slowly, about once in three seconds. Nothing flashes. */
@Composable
private fun UrgentSign(sound: Sound, size: Dp) {
    val still = remember { mutableFloatStateOf(1f) }
    val swell by if (motion()) rememberInfiniteTransition(label = "swell")
        .animateFloat(.9f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "swell") else still
    Box(Modifier.size(size), Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = swell; scaleY = swell }.border(5.dp, Color.White, Look.sign(Level.URGENT)))
        Box(Modifier.fillMaxSize(.82f).background(Color.White, Look.sign(Level.URGENT)), Alignment.Center) {
            Icon(painterResource(sound.icon), null, Modifier.fillMaxSize(.66f), tint = Look.red)
        }
    }
}
