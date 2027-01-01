package com.revenants.klarify

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

val edge = 24.dp

// ---------------------------------------------------------------- home

@Composable
fun Home(ui: Ui, toSettings: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val b = ui.board
    val line = when { b == null -> Line.LOOKING; ui.offline -> Line.LOST; !b.hearing -> Line.DEAF; else -> Line.LISTENING }
    val (title, detail) = when (line) {
        Line.LOOKING -> Txt.LOOKING to Txt.LOOKING_MORE
        Line.LOST -> Txt.LOST to Txt.LOST_MORE
        Line.DEAF -> Txt.DEAF to Txt.DEAF_MORE
        Line.LISTENING -> Txt.LISTENING to Txt.LISTENING_MORE
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 14.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Klarify", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (b?.demo == true) DemoTag()
        }
        Column {
            if (line != Line.LISTENING) Icon(painterResource(if (line == Line.DEAF) R.drawable.ic_mic_off else if (line == Line.LOST) R.drawable.ic_offline else R.drawable.ic_listen),
                null, Modifier.padding(start = edge, bottom = 12.dp).size(72.dp))
            SignalLine(line, Modifier.fillMaxWidth().height(if (line == Line.LISTENING) 96.dp else 72.dp))
            Column(Modifier.padding(horizontal = edge, vertical = 20.dp)) {
                FitText(title(), MaterialTheme.typography.displayLarge.let { if (line == Line.LISTENING) it else it.copy(fontSize = it.fontSize * .74f) },
                    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite; heading() })
                Spacer(Modifier.height(8.dp))
                FitText(detail(), MaterialTheme.typography.bodyLarge)
                if (line == Line.LOOKING || line == Line.LOST) Button(toSettings, Modifier.padding(top = 22.dp).heightIn(min = 60.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(Look.pane, Look.ink)) { FitText(Txt.CONNECT(), MaterialTheme.typography.labelLarge) }
                if (b != null && !ui.offline && b.whistleTarget > 0)
                    FitText(Txt.WHISTLES(b.whistles, b.whistleTarget), MaterialTheme.typography.headlineMedium, Modifier.padding(top = 22.dp))
            }
        }
        val last = ui.alerts.firstOrNull()
        if (b != null && !ui.offline && last != null) Column(Modifier.fillMaxWidth().background(Look.pane).padding(start = edge, end = edge, top = 14.dp, bottom = 4.dp)) {
            Text(Txt.LAST_ALERT(), color = Look.soft, style = MaterialTheme.typography.labelMedium)
            AlertRow(last, withDay = true)
        } else Spacer(Modifier.height(40.dp))
    }
}

// ---------------------------------------------------------------- history

/** "Seconds ago" text that keeps itself up to date. */
@Composable
fun ago(at: Long): String {
    val s = (rememberNow() - at) / 1000
    return when { s < 10 -> Txt.JUST_NOW(); s < 60 -> Txt.SECONDS_AGO(s); s < 120 -> Txt.MINUTE_AGO(); else -> Txt.MINUTES_AGO(s / 60) }
}

@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(5000) } }
    return now
}

@Composable
private fun AlertRow(a: Alert, withDay: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    SoundSign(a.sound, a.level, 56.dp)
    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(1f)) {
        val c = LocalContext.current
        val minute = Calendar.getInstance().run { timeInMillis = a.at; get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) }
        val day = Txt.day(a.at, System.currentTimeMillis()).takeIf { withDay && it != Txt.TODAY() }
        FitText(a.sound.label, MaterialTheme.typography.titleMedium, color = Look.ink)
        FitText(listOfNotNull(a.level.word, Txt.ASLEEP().takeIf { a.quiet }, Txt.DEMO().takeIf { a.demo }, day, Txt.clock(minute, DateFormat.is24HourFormat(c))).joinToString(", "),
            MaterialTheme.typography.bodyMedium, color = Look.soft)
    }
}

@Composable
fun History(ui: Ui) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(edge)) {
    item { ScreenTitle(Txt.HISTORY()) }
    if (ui.alerts.isEmpty()) item { FitText(Txt.NO_ALERTS(), MaterialTheme.typography.bodyLarge, Modifier.padding(top = 12.dp)) }
    val now = System.currentTimeMillis()
    ui.alerts.groupBy { Txt.day(it.at, now) }.forEach { (day, alerts) ->
        item { Heading(day) }
        items(alerts) { AlertRow(it) }
    }
    if (ui.alerts.isNotEmpty()) item { Act(Txt.CLEAR(), Modifier.padding(top = 20.dp), strong = false) { Repo.clearHistory() } }
}

/** A heavy rule and a title: how every list and settings group begins. */
@Composable
fun Heading(text: String) = Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp)) {
    Box(Modifier.fillMaxWidth().height(4.dp).background(Look.ink))
    Spacer(Modifier.height(10.dp))
    FitText(text, MaterialTheme.typography.titleLarge, Modifier.semantics { heading() })
}

// ---------------------------------------------------------------- sounds

/** Runs a board command and shows its error, if any. */
@Composable
fun sender(): (String, Array<out Pair<String, String>>, Txt?) -> Unit {
    val scope = rememberCoroutineScope()
    return { path, args, done -> scope.launch(Dispatchers.IO) { (Repo.command(path, *args) ?: done?.invoke())?.let(Repo::say) } }
}

/** The whole row is the switch, so it is easy to hit. With a very large font the words get the full width below it. */
@Composable
fun SwitchRow(title: String, detail: String, on: Boolean, enabled: Boolean = true, sign: (@Composable () -> Unit)? = null, change: (Boolean) -> Unit) {
    val words: @Composable () -> Unit = {
        FitText(title, MaterialTheme.typography.titleMedium)
        FitText(detail, MaterialTheme.typography.bodyMedium, color = Look.soft)
    }
    val big = LocalDensity.current.fontScale > 1.3f
    val state = if (on) Txt.ON() else Txt.OFF()
    Column(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)
        .semantics { stateDescription = state }.padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            sign?.let { it(); Spacer(Modifier.width(16.dp)) }
            Column(Modifier.weight(1f).padding(end = 14.dp)) { if (!big) words() }
            Switch(on, null, enabled = enabled)
        }
        if (big) words()
    }
}

@Composable
fun Sounds(ui: Ui) {
    val send = sender()
    val b = ui.board
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(edge)) {
        ScreenTitle(Txt.SOUNDS())
        Spacer(Modifier.height(6.dp))
        FitText(if (b == null) Txt.SOUNDS_OFFLINE() else Txt.SOUNDS_MORE(), MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        Sound.entries.forEach { s ->
            var wanted by remember(b?.muted) { mutableStateOf<Boolean?>(null) }
            val on = wanted ?: (b?.muted?.contains(s.key) != true)
            SwitchRow(s.label, if (s.trial) Txt.TRIAL() else s.action, on, b != null, { SoundSign(s, s.usual, 52.dp, off = !on) }) {
                wanted = it
                send("/api/mute", arrayOf("sound" to s.key, "on" to if (it) "0" else "1"), null)
            }
        }
        Heading(Txt.COUNTER())
        FitText(Txt.COUNTER_MORE(), MaterialTheme.typography.bodyLarge)
        val n = b?.whistleTarget ?: 0
        Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Step("\u2212", Txt.FEWER(), n > 0) { send("/api/config", arrayOf("whistles" to "${n - 1}"), null) }
            FitText(if (n == 0) Txt.OFF() else "$n", MaterialTheme.typography.headlineLarge,
                Modifier.widthIn(min = 96.dp, max = 170.dp).padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, TextAlign.Center)
            Step("+", Txt.MORE(), b != null && n < 20) { send("/api/config", arrayOf("whistles" to "${n + 1}"), null) }
        }
        if (n > 0) Act(Txt.COUNT_AGAIN(b?.whistles ?: 0), strong = false) { send("/api/config", arrayOf("whistles" to "$n"), Txt.COUNT_RESET) }
    }
}

@Composable
private fun Step(sign: String, name: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.size(64.dp).alpha(if (enabled) 1f else .5f), enabled, RoundedCornerShape(14.dp), ButtonDefaults.buttonColors(Look.ink, Look.pane), contentPadding = PaddingValues(0.dp)) {
        FitText(sign, MaterialTheme.typography.headlineMedium, Modifier.clearAndSetSemantics { contentDescription = name }, oneLine = true)
    }
