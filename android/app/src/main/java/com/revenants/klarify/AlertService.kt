package com.revenants.klarify

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/** Keeps asking the board for its state, with the screen off too, and raises the alerts. */
class AlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val logic = AlertLogic()
    private lateinit var notes: Notifier
    private lateinit var wake: PowerManager.WakeLock
    private var lastShown = 0L

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        notes = Notifier(this)
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        ServiceCompat.startForeground(this, Notifier.RUNNING, notes.running("Looking for Klarify"), type)
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "klarify:listen").apply { acquire() }
        scope.launch { loop() }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        i?.getStringExtra("demo")?.let { Sound.of(it) }?.let { s ->
            raise(s, s.usual, true)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (wake.isHeld) wake.release()
        super.onDestroy()
    }

    private suspend fun loop() {
        var fails = 0
        var status = ""
        var address: String? = null
        var micFault = false
        while (true) {
            val now = System.currentTimeMillis()
            if (Repo.ui.value.address != address) { address = Repo.ui.value.address; logic.reset() }
            val a = address
            try {
                val s = Repo.fetchState(a ?: throw java.io.IOException("no address"))
                fails = 0
                Repo.ui.update { it.copy(board = s) }
                logic.onState(s, now).forEach { raise(it.sound, it.level, s.demo) }
                if (s.hearing == micFault) {  // connected to the board, but is it hearing?
                    micFault = !s.hearing
                    if (micFault) notes.offline(tr("The board is on, but its microphone is not working. Check the wiring.", "மைக் வேலை செய்யவில்லை. இணைப்பைச் சரிபார்க்கவும்.")) else notes.clearOffline()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fails++
                // The router may have given the board a new address. Keep the old one if nothing answers.
                if (fails >= 3 || a == null) Discovery.find(this, 5000)?.let { if (it != a) { address = it; Repo.setAddress(it) } }
            }
            when (logic.link(System.currentTimeMillis())) {
                AlertLogic.Link.LOST -> notes.offline(tr("Sounds at home will not reach you. Check Klarify's power and Wi-Fi.", "வீட்டுச் சத்தங்கள் உங்களுக்குத் தெரியாது. மின்சாரம், Wi-Fi சரிபார்க்கவும்."))
                AlertLogic.Link.BACK -> if (!micFault) notes.clearOffline()
                null -> {}
            }
            Repo.ui.update { it.copy(offline = logic.offline) }
            val text = when {
                Repo.ui.value.board == null -> "Looking for Klarify"
                logic.offline -> "Not connected"
                micFault -> "Microphone problem"
                else -> "Listening"
            }
            if (text != status) { status = text; notes.updateRunning(text) }
            Repo.ui.value.alerts.firstOrNull { it.level == Level.URGENT }?.let {
                if (Repeat.due(it, lastShown, now)) { lastShown = now; notes.alert(it) }
            }
            delay(if (fails == 0) 700 else 1500)
        }
    }

    private fun raise(sound: Sound, level: Level, demo: Boolean) {
        val now = System.currentTimeMillis()
        val u = Repo.ui.value
        val minute = Calendar.getInstance().let { it[Calendar.HOUR_OF_DAY] * 60 + it[Calendar.MINUTE] }
        val quiet = level != Level.URGENT && u.sleepOn && Sleep.active(minute, u.sleepFrom, u.sleepTo)
        val a = Alert(now, sound, level, now, demo, acked = false, quiet = quiet)
        Repo.addAlert(a)
        if (quiet) return
        if (level == Level.URGENT) lastShown = now
        notes.alert(a)  // one notification per sound, so a doorbell never hides or waits for a smoke alarm
    }

    companion object {
        fun start(c: Context, demo: Sound? = null) =
            ContextCompat.startForegroundService(c, Intent(c, AlertService::class.java).apply { demo?.let { putExtra("demo", it.key) } })

        fun gotIt(c: Context) {
            Repo.ackAll()
            Notifier(c).clearAlerts()
            Repo.command("/api/ack")
        }
    }
}

class AckReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Repo.init(c)
        val p = goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { AlertService.gotIt(c) } finally { p.finish() } }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) AlertService.start(c)
    }
}
