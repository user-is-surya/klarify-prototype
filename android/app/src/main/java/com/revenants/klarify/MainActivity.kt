package com.revenants.klarify

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        Repo.init(this)
        AlertService.start(this)
        setContent { App() }
    }
}

enum class Tab(val label: Txt, val icon: Int) {
    HOME(Txt.TAB_HOME, R.drawable.ic_listen), HISTORY(Txt.HISTORY, R.drawable.ic_history),
    SOUNDS(Txt.SOUNDS, R.drawable.ic_sounds), SETTINGS(Txt.SETTINGS, R.drawable.ic_settings);
}

/** The alert that should fill the screen now: an urgent one first, otherwise the newest. */
fun openAlert(alerts: List<Alert>, now: Long): Alert? {
    val open = alerts.filter { !it.acked && !it.quiet }
    return open.firstOrNull { it.level == Level.URGENT && now - it.at < Repeat.FOR_MS } ?: open.firstOrNull { now - it.at < 120_000 }
}

@Composable
private fun App() {
    val ui by Repo.ui.collectAsState()
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    KlarifyTheme(ui.tamil) {
        Shell(ui) { scope.launch(Dispatchers.IO) { AlertService.gotIt(c) } }
    }
}

/** Everything on the screen. An alert covers all tabs until "Got it" or until its time is over. */
@Composable
fun Shell(ui: Ui, start: Tab = Tab.HOME, gotIt: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(start) }
    val tabs = rememberSaveableStateHolder()  // keeps each tab's scroll position while another tab or an alert is shown
    val snack = remember { SnackbarHostState() }
    rememberNow()  // so that an old alert leaves the screen even if nothing else changes
    val open = openAlert(ui.alerts, System.currentTimeMillis())
    LaunchedEffect(ui.message, open != null) {
        ui.message?.let { if (open == null) snack.showSnackbar(it); Repo.say(null) }  // never let a message cover an alert
    }

    val deaf = tab == Tab.HOME && (ui.board == null || ui.offline || !ui.board.hearing)
    val ground by animateColorAsState(open?.let { Look.lamp(it.level) } ?: if (deaf) Look.dark else Look.glass, tween(350), label = "ground")
    val text = open?.let { Look.on(it.level) } ?: if (deaf) Color.White else Look.ink

    val view = LocalView.current
    val activity = LocalActivity.current
    SideEffect {
        activity?.window?.let {
            WindowCompat.getInsetsController(it, view).run { isAppearanceLightStatusBars = text == Look.ink; isAppearanceLightNavigationBars = open == null || text == Look.ink }
        }
    }

    Scaffold(
        containerColor = ground, contentColor = text, snackbarHost = { if (open == null) SnackbarHost(snack) },
        bottomBar = { if (open == null) TabBar(tab) { tab = it } },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
            if (open != null) AlertScreen(open, gotIt) else tabs.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.HOME -> Home(ui) { tab = Tab.SETTINGS }
                    Tab.HISTORY -> History(ui)
                    Tab.SOUNDS -> Sounds(ui)
                    Tab.SETTINGS -> SettingsScreen(ui)
                }
            }
        }
    }
}

/** The open tab is a solid block, so it does not depend on colour alone. */
@Composable
private fun TabBar(tab: Tab, pick: (Tab) -> Unit) = BoxWithConstraints(
    Modifier.fillMaxWidth().background(Look.pane).windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
) {
    // One size for all four labels: the largest at which the longest still fits.
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val room = constraints.maxWidth / 4 - with(LocalDensity.current) { 8.dp.roundToPx() }
    val labels = Tab.entries.map { it.label() }
    val label = style.copy(fontSize = remember(labels, style, room, LocalDensity.current) { labels.minOf { measure.fit(it, style, room, oneLine = true).value }.sp })
    Row(Modifier.selectableGroup()) { Tabs(tab, label, pick) }
}

@Composable
private fun RowScope.Tabs(tab: Tab, label: TextStyle, pick: (Tab) -> Unit) {
    Tab.entries.forEach { t ->
        val on = t == tab
        Column(Modifier.weight(1f).background(if (on) Look.ink else Look.pane).selectable(on, role = Role.Tab) { pick(t) }.heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 10.dp),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(painterResource(t.icon), null, Modifier.size(26.dp), tint = if (on) Look.pane else Look.ink)
            Spacer(Modifier.height(4.dp))
            Text(t.label(), color = if (on) Look.pane else Look.ink, style = label, maxLines = 1, softWrap = false)
        }
    }
}
