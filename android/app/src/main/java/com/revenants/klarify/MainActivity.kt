package com.revenants.klarify

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        Repo.init(this)
        AlertService.start(this)
        setContent { KlarifyTheme { App() } }
    }
}

private enum class Tab(private val en: String, private val ta: String, val icon: Int) {
    HOME("Home", "முகப்பு", R.drawable.ic_listen), HISTORY("History", "வரலாறு", R.drawable.ic_history),
    SOUNDS("Sounds", "சத்தங்கள்", R.drawable.ic_sounds), SETTINGS("Settings", "அமைப்பு", R.drawable.ic_settings);

    val label get() = tr(en, ta)
}

@Composable
private fun App() {
    val ui by Repo.ui.collectAsState()
    var tab by remember { mutableStateOf(Tab.HOME) }
    val snack = remember { SnackbarHostState() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    LaunchedEffect(ui.message) { ui.message?.let { snack.showSnackbar(it); Repo.say(null) } }

    val open = ui.alerts.firstOrNull { !it.acked && !it.quiet && it.level == Level.URGENT && recent(it, Repeat.FOR_MS) }
        ?: ui.alerts.firstOrNull { !it.acked && !it.quiet && recent(it, 120_000) }
    val resting = if (ui.board == null || ui.offline) Look.dark else Look.glass
    val lamp by animateColorAsState(if (tab != Tab.HOME) Look.glass else open?.let { Look.lamp(it.level) } ?: resting, label = "lamp")
    val onLamp = if (tab != Tab.HOME) Look.ink else open?.let { Look.on(it.level) } ?: if (resting == Look.dark) Color.White else Look.ink

    val view = LocalView.current
    val activity = LocalActivity.current
    SideEffect { activity?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = onLamp == Look.ink } }

    Scaffold(
        containerColor = lamp, contentColor = onLamp, snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = Look.pane) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(tab == t, { tab = t }, { Icon(painterResource(t.icon), null) }, label = { Text(t.label) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                Tab.HOME -> Home(ui, open) { tab = Tab.SETTINGS }
                Tab.HISTORY -> History(ui)
                Tab.SOUNDS -> Sounds(ui)
                Tab.SETTINGS -> SettingsScreen(ui)
            }
        }
    }
}

private fun recent(a: Alert, ms: Long) = System.currentTimeMillis() - a.at < ms

@Composable
private fun Home(ui: Ui, open: Alert?, toSettings: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Klarify", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            if (open?.demo ?: (ui.board?.demo == true)) DemoTag()
        }
        Spacer(Modifier.height(56.dp))
        if (open != null) {
            Icon(painterResource(open.sound.icon), null, Modifier.size(104.dp))
            Spacer(Modifier.height(20.dp))
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
                Text(open.sound.label, style = MaterialTheme.typography.displayLarge)
                Spacer(Modifier.height(12.dp))
                Text(open.sound.action, style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(28.dp))
            Buzz(open.level, Modifier.fillMaxWidth().height(22.dp))
            Spacer(Modifier.height(10.dp))
            Text("${open.level.word}, ${ago(open.at)}", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(36.dp))
            Button({ scope.launch(Dispatchers.IO) { AlertService.gotIt(c) } }, Modifier.fillMaxWidth().height(68.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(Look.on(open.level), Look.lamp(open.level).let { if (open.level == Level.IMPORTANT) Color.White else it })) {
                Text(tr("Got it", "சரி"), style = MaterialTheme.typography.headlineMedium)
            }
        } else {
            val b = ui.board
            val (title, detail) = when {
                b == null -> tr("Looking for Klarify", "Klarify தேடுகிறது") to tr("Turn the board on and join the same Wi-Fi.", "கருவியை ஆன் செய்து அதே Wi-Fi-யில் இணையுங்கள்.")
                ui.offline -> tr("Not listening", "கேட்கவில்லை") to tr("Klarify stopped answering. Check its power and Wi-Fi.", "கருவி பதில் தரவில்லை. மின்சாரம், Wi-Fi சரிபார்க்கவும்.")
                !b.hearing -> tr("Cannot hear", "மைக் கோளாறு") to tr("The board is on, but its microphone is not working. Check the wiring.", "மைக் வேலை செய்யவில்லை. இணைப்பைச் சரிபார்க்கவும்.")
                else -> tr("Listening", "கேட்கிறது") to tr("You will feel a buzz when something at home needs you.", "வீட்டில் ஏதாவது சத்தம் வந்தால் ஃபோன் அதிரும்.")
            }
            Icon(painterResource(if (b == null || ui.offline || !b.hearing) R.drawable.ic_offline else R.drawable.ic_listen), null, Modifier.size(104.dp))
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.displayLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(14.dp))
            Text(detail, style = MaterialTheme.typography.bodyLarge)
            if (b == null || ui.offline) {
                Spacer(Modifier.height(24.dp))
                Button(toSettings, colors = ButtonDefaults.buttonColors(Color.White, Look.ink)) { Text("Connect or try the demo") }
            } else {
                if (b.whistleTarget > 0) {
                    Spacer(Modifier.height(28.dp))
                    Text("Whistles: ${b.whistles} of ${b.whistleTarget}", style = MaterialTheme.typography.headlineMedium)
                }
                ui.alerts.firstOrNull()?.let {
                    Spacer(Modifier.height(36.dp))
                    Text(tr("Last alert", "கடைசி அறிவிப்பு"), style = MaterialTheme.typography.titleMedium)
                    AlertRow(it)
                }
            }
        }
    }
}

@Composable
private fun DemoTag() = Text("Demo", Modifier.background(Look.pane, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
    color = Look.ink, style = MaterialTheme.typography.labelMedium)

/** Draws the vibration pattern of a level: what you see here is what you feel. */
@Composable
private fun Buzz(level: Level, modifier: Modifier) {
    val color = LocalContentColor.current
    val feel = when (level) { Level.URGENT -> "four long buzzes"; Level.IMPORTANT -> "two firm buzzes"; Level.INFO -> "one short buzz" }
    Canvas(modifier.semantics { contentDescription = "Feels like $feel" }) {
        val parts = when (level) {
            Level.URGENT -> List(4) { it * 1150f to 900f }
            Level.IMPORTANT -> listOf(0f to 450f, 650f to 450f)
            Level.INFO -> listOf(0f to 200f)
        }
        val k = size.width / 4350f
        parts.forEach { (at, len) -> drawRoundRect(color, Offset(at * k, 0f), Size(len * k, size.height), CornerRadius(size.height / 4)) }
    }
}

@Composable
private fun ago(at: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(at) { while (true) { now = System.currentTimeMillis(); delay(5000) } }
    val s = (now - at) / 1000
    return if (s < 10) tr("just now", "இப்போது") else if (s < 60) tr("$s seconds ago", "$s விநாடி முன்") else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
}

@Composable
private fun AlertRow(a: Alert) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(48.dp).background(Look.lamp(a.level), RoundedCornerShape(12.dp)), Alignment.Center) {
        Icon(painterResource(a.sound.icon), null, tint = Look.on(a.level))
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        Text(a.sound.label, style = MaterialTheme.typography.titleMedium)
        Text(a.level.word + (if (a.quiet) tr(", silent during sleep", ", உறக்க நேரம்") else "") + (if (a.demo) tr(", demo", ", டெமோ") else ""), style = MaterialTheme.typography.bodyMedium)
    }
    Text(DateUtils.formatDateTime(LocalContext.current, a.at, DateUtils.FORMAT_SHOW_TIME or if (DateUtils.isToday(a.at)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
        style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun History(ui: Ui) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp)) {
    item { Text(tr("History", "வரலாறு"), style = MaterialTheme.typography.headlineMedium); Spacer(Modifier.height(12.dp)) }
    if (ui.alerts.isEmpty()) item { Text("Alerts will be listed here, newest first.") }
    items(ui.alerts, key = { it.id }) { AlertRow(it); HorizontalDivider(color = Look.ink.copy(alpha = .15f)) }
    if (ui.alerts.isNotEmpty()) item { TextButton({ Repo.clearHistory() }, Modifier.padding(top = 12.dp)) { Text("Clear history") } }
}

/** Runs a board command and shows its error, if any. */
@Composable
private fun sender(): (String, Array<out Pair<String, String>>, String?) -> Unit {
    val scope = rememberCoroutineScope()
    return { path, args, done -> scope.launch(Dispatchers.IO) { (Repo.command(path, *args) ?: done)?.let(Repo::say) } }
}

@Composable
private fun Sounds(ui: Ui) {
    val send = sender()
    val b = ui.board
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(tr("Sounds", "சத்தங்கள்"), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(if (b == null) "Connect to Klarify to change these." else tr("Turn off any sound you do not need.", "தேவையில்லாத சத்தத்தை அணைக்கலாம்."), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        Sound.entries.forEach { s ->
            var wanted by remember(b?.muted) { mutableStateOf<Boolean?>(null) }
            val on = wanted ?: (b?.muted?.contains(s.key) != true)
            SettingRow(s.label, if (s.trial) tr("Trial: may miss this sound", "சோதனை: சில நேரம் தவறலாம்") else s.action, s.icon) {
                Switch(on, { wanted = it; send("/api/mute", arrayOf("sound" to s.key, "on" to if (it) "0" else "1"), null) }, enabled = b != null,
                    modifier = Modifier.semantics { contentDescription = "Alert me about ${s.label}" })
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Whistle counter", style = MaterialTheme.typography.headlineMedium)
        Text("Get a soft buzz for each cooker whistle, and an urgent alert when it is time to turn off the stove.", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        val n = b?.whistleTarget ?: 0
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ send("/api/config", arrayOf("whistles" to "${n - 1}"), null) }, enabled = n > 0) { Text("Fewer") }
            Text(if (n == 0) "Off" else "$n", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineMedium)
            OutlinedButton({ send("/api/config", arrayOf("whistles" to "${n + 1}"), null) }, enabled = b != null && n < 20) { Text("More") }
        }
        if (n > 0) TextButton({ send("/api/config", arrayOf("whistles" to "$n"), "Count started again from 0") }) { Text("Start counting again (${b?.whistles} so far)") }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, icon: Int? = null, control: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(painterResource(it), null, Modifier.size(30.dp)); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
        control()
    }

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).background(Look.pane, RoundedCornerShape(20.dp)).padding(18.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        content()
    }

@SuppressLint("BatteryLife")
@Composable
private fun SettingsScreen(ui: Ui) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val send = sender()
    val b = ui.board
    val focus = LocalFocusManager.current
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp)) {
        Text("Settings", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.headlineMedium)

        Section("Language / மொழி") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "English", true to "தமிழ்").forEach { (ta, name) -> FilterChip(ui.tamil == ta, { Repo.setTamil(ta) }, { Text(name, style = MaterialTheme.typography.labelLarge) }) }
            }
        }

        Section("Klarify board") {
            Text(if (b == null) "Not found yet" else if (ui.offline) "Not answering at ${ui.address}" else "Connected on ${b.wifi.ifEmpty { "its own hotspot" }}, ${ui.address}")
            var typed by remember(ui.address) { mutableStateOf(ui.address ?: "") }
            OutlinedTextField(typed, { typed = it.filter { ch -> ch.isLetterOrDigit() || ch in ".:-" } }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Address, if it is not found") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    focus.clearFocus()
                    busy = true
                    scope.launch(Dispatchers.IO) {
                        val hit = if (typed.isNotEmpty() && typed != ui.address) typed else Discovery.find(c)
                        if (hit != null) Repo.setAddress(hit)
                        Repo.say(if (hit == null) "Klarify was not found on this Wi-Fi" else "Using $hit")
                        busy = false
                    }
                }, enabled = !busy) { Text(if (busy) "Searching" else if (typed.isNotEmpty() && typed != ui.address) "Use address" else "Search") }
                if (!ui.paired) Button({ scope.launch(Dispatchers.IO) { Repo.say(Repo.pair() ?: "Paired") } }, enabled = b != null) { Text("Pair") }
            }
            if (!ui.paired) Text("Pair once so this phone can change settings. Within 2 minutes of turning the board on, or after pressing its BOOT button, tap Pair.", style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("New Wi-Fi: join the hotspot Klarify-Setup (password klarify123), then open 192.168.4.1 in your browser.", style = MaterialTheme.typography.bodyMedium)
            TextButton({ c.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text("Open Wi-Fi settings") }
        }

        Section("Demo") {
            val onBoard = b != null && !ui.offline
            Text(if (onBoard) "The board plays a stored sound into its detector, without using the microphone." else "No board connected, so the phone only shows what an alert looks and feels like.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Sound.entries.forEach { s ->
                    OutlinedButton({ if (onBoard) send("/api/demo", arrayOf("sound" to s.key), "Playing ${s.label.lowercase()}") else AlertService.start(c, s) }) { Text(s.label) }
                }
            }
        }

        Section("Sleep mode") {
            SettingRow("Only urgent alerts", "Others wait in History") { Switch(ui.sleepOn, { Repo.setSleep(it, ui.sleepFrom, ui.sleepTo) }) }
            fun pick(at: Int, set: (Int) -> Unit) = TimePickerDialog(c, { _, h, m -> set(h * 60 + m) }, at / 60, at % 60, false).show()
            fun show(m: Int) = "%d:%02d %s".format((m / 60 + 11) % 12 + 1, m % 60, if (m < 720) "am" else "pm")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pick(ui.sleepFrom) { Repo.setSleep(ui.sleepOn, it, ui.sleepTo) } }) { Text("From ${show(ui.sleepFrom)}") }
                OutlinedButton({ pick(ui.sleepTo) { Repo.setSleep(ui.sleepOn, ui.sleepFrom, it) } }) { Text("To ${show(ui.sleepTo)}") }
            }
        }

        Section("Family alert") {
            SettingRow("Tell family if I miss it", "After 2 minutes without Got it, an urgent alert's name is sent over the internet") {
                Switch(b?.family == true, { send("/api/config", arrayOf("topic" to ui.familyTopic, "family" to if (it) "1" else "0"), null) }, enabled = b != null)
            }
            TextButton({
                c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    "Get my missed Klarify alerts: install the free ntfy app and subscribe to ${ui.familyTopic}"), "Invite family"))
            }) { Text("Invite family") }
        }

        Section("Phone") {
            val exempt = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
            Text(if (exempt) "Klarify may run while the screen is off." else "Android may stop Klarify when the screen is off.")
            if (!exempt) Button({ c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))) }) { Text("Keep Klarify running") }
            Text("Smartwatch: in your watch's own app, turn on notifications for Klarify.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }

        Section("Updates") {
            Text(if (b == null) "Connect to see the board's version." else "Board version ${b.version}. Last check: ${b.update}.")
            TextButton({ send("/api/check-update", emptyArray(), "Checking for a new version") }, enabled = b != null) { Text("Check now") }
        }
    }
}
