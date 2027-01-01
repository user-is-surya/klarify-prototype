package com.revenants.klarify

import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/** Android's own dialogs (here the clock) follow the phone's language. This makes them follow the app's. */
private fun Context.inAppLanguage(): Context = ContextThemeWrapper(this, R.style.Klarify).also {
    it.applyOverrideConfiguration(Configuration().apply { fontScale = 0f; setLocale(Locale(if (Repo.ui.value.tamil) "ta" else "en", "IN")) })
}

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(ui: Ui) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val send = sender()
    val b = ui.board
    val body = MaterialTheme.typography.bodyLarge
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(edge)) {
        ScreenTitle(Txt.SETTINGS())

        Heading(Txt.LANGUAGE())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false to "English", true to "தமிழ்").forEach { (ta, name) ->
                val on = ui.tamil == ta
                Box(Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Look.ink else Look.pane)
                    .border(2.dp, Look.ink, RoundedCornerShape(14.dp)).selectable(on, role = Role.RadioButton) { Repo.setTamil(ta) }.padding(8.dp), Alignment.Center) {
                    FitText(name, MaterialTheme.typography.titleLarge.copy(color = if (on) Look.pane else Look.ink), align = TextAlign.Center, oneLine = true)
                }
            }
        }

        Heading(Txt.BOARD())
        FitText(if (b == null) Txt.NOT_FOUND_YET() else if (ui.offline) Txt.NOT_ANSWERING(ui.address ?: "") else Txt.CONNECTED(b.wifi.ifEmpty { Txt.OWN_HOTSPOT() }, ui.address ?: ""), body)
        Spacer(Modifier.height(10.dp))
        if (b != null && ui.paired) Finder(ui) else {
            SetupStep(1, b != null, Txt.LOOKING_MORE())
            SetupStep(2, b != null, Txt.FIND_STEP()) { Finder(ui) }
            SetupStep(3, ui.paired, Txt.PAIR_MORE()) {
                if (!ui.paired) Act(Txt.PAIR(), enabled = b != null) { scope.launch(Dispatchers.IO) { Repo.say(Repo.pair() ?: Txt.PAIRED()) } }
            }
        }
        Spacer(Modifier.height(14.dp))
        FitText(Txt.NEW_WIFI(), body)
        Act(Txt.OPEN_WIFI(), Modifier.padding(top = 10.dp), strong = false) { c.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }

        Heading(Txt.DEMO())
        val onBoard = b != null && !ui.offline
        FitText(if (onBoard) Txt.DEMO_BOARD() else Txt.DEMO_PHONE(), body)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Sound.entries.forEach { s ->
                Act(s.label, Modifier.padding(top = 10.dp), strong = false, icon = s.icon) {
                    if (onBoard) scope.launch(Dispatchers.IO) { Repo.say(Repo.command("/api/demo", "sound" to s.key) ?: Txt.PLAYING(s.label.lowercase())) } else AlertService.start(c, s)
                }
            }
        }

        Heading(Txt.SLEEP())
        SwitchRow(Txt.SLEEP_ONLY(), Txt.SLEEP_MORE(), ui.sleepOn) { Repo.setSleep(it, ui.sleepFrom, ui.sleepTo) }
        fun pick(at: Int, set: (Int) -> Unit) = TimePickerDialog(c.inAppLanguage(), { _, h, m -> set(h * 60 + m) }, at / 60, at % 60, false).show()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Act(Txt.FROM(Txt.clock(ui.sleepFrom)), Modifier.padding(top = 8.dp), strong = false) { pick(ui.sleepFrom) { Repo.setSleep(ui.sleepOn, it, ui.sleepTo) } }
            Act(Txt.TO(Txt.clock(ui.sleepTo)), Modifier.padding(top = 8.dp), strong = false) { pick(ui.sleepTo) { Repo.setSleep(ui.sleepOn, ui.sleepFrom, it) } }
        }

        Heading(Txt.FAMILY())
        SwitchRow(Txt.FAMILY_TELL(), Txt.FAMILY_MORE(), b?.family == true, b != null) { send("/api/config", arrayOf("topic" to ui.familyTopic, "family" to if (it) "1" else "0"), null) }
        Act(Txt.INVITE(), Modifier.padding(top = 8.dp), strong = false) {
            c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Txt.INVITE_TEXT(ui.familyTopic)), Txt.INVITE()))
        }

        Heading(Txt.PHONE())
        val exempt = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        FitText(if (exempt) Txt.PHONE_OK() else Txt.PHONE_BAD(), body)
        if (!exempt) Act(Txt.KEEP_RUNNING(), Modifier.padding(top = 10.dp)) {
            c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")))
        }
        FitText(Txt.WATCH(), body, Modifier.padding(top = 14.dp))

        Heading(Txt.UPDATES())
        FitText(if (b == null) Txt.VERSION_UNKNOWN() else Txt.VERSION(b.version, Txt.fromBoard(b.update, Txt.B_OTHER)), body)
        Act(Txt.CHECK(), Modifier.padding(top = 10.dp), strong = false, enabled = b != null) { send("/api/check-update", emptyArray(), Txt.CHECKING) }
    }
}

/** Searches the Wi-Fi for the board, or uses an address typed by hand. */
@Composable
private fun Finder(ui: Ui) = Column {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var busy by remember { mutableStateOf(false) }
    var typed by rememberSaveable(ui.address) { mutableStateOf(ui.address ?: "") }
    val byHand = typed.isNotEmpty() && typed != ui.address
    val label = Txt.ADDRESS()  // read here so the spoken label follows a language change
    FitText(label, MaterialTheme.typography.bodyMedium, color = Look.soft)
    OutlinedTextField(typed, { typed = it.filter { ch -> ch.isLetterOrDigit() || ch in ".:-" } }, Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .semantics { contentDescription = label }, singleLine = true, textStyle = MaterialTheme.typography.titleMedium, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    Act(if (busy) Txt.SEARCHING() else if (byHand) Txt.USE_ADDRESS() else Txt.SEARCH(), Modifier.padding(top = 4.dp), strong = byHand || ui.board == null, enabled = !busy) {
        focus.clearFocus()
        busy = true
        scope.launch(Dispatchers.IO) {
            val hit = if (byHand) typed else Discovery.find(c)
            if (hit != null) Repo.setAddress(hit)
            Repo.say(if (hit == null) Txt.NOT_FOUND() else Txt.USING(hit))
            busy = false
        }
    }
}

@Composable
private fun SetupStep(n: Int, done: Boolean, text: String, action: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
    val finished = Txt.DONE()
    Box(Modifier.size(42.dp).background(if (done) Look.ink else Look.pane, CircleShape).border(3.dp, Look.ink, CircleShape)
        .semantics { if (done) stateDescription = finished }, Alignment.Center) {
        Text(if (done) "\u2713" else "$n", color = if (done) Look.pane else Look.ink, style = MaterialTheme.typography.labelLarge.atMost(22.dp))
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f).padding(top = 6.dp)) {
        FitText(text, MaterialTheme.typography.bodyLarge)
        action?.let { Spacer(Modifier.height(10.dp)); it() }
    }
}
