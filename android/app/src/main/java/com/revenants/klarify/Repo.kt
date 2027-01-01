package com.revenants.klarify

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class Ui(
    val address: String? = null, val board: BoardState? = null, val offline: Boolean = false, val alerts: List<Alert> = emptyList(),
    val paired: Boolean = false, val appDemo: Boolean = false, val sleepOn: Boolean = false, val sleepFrom: Int = 22 * 60,
    val sleepTo: Int = 7 * 60, val familyTopic: String = "", val message: String? = null, val tamil: Boolean = false,
)

/** App state shared by the service and the screens. Nothing here leaves the phone except requests to the board. */
object Repo {
    val ui = MutableStateFlow(Ui())
    private lateinit var prefs: SharedPreferences
    private var ready = false

    fun init(c: Context) {
        if (ready) return
        ready = true
        prefs = c.applicationContext.getSharedPreferences("klarify", Context.MODE_PRIVATE)
        val topic = prefs.getString("topic", null) ?: ("klarify-" + UUID.randomUUID().toString().replace("-", "").take(20)).also {
            prefs.edit { putString("topic", it) }
        }
        ui.value = Ui(
            address = prefs.getString("address", null), alerts = Alert.list(prefs.getString("alerts", "[]")!!),
            paired = prefs.contains("token"), sleepOn = prefs.getBoolean("sleepOn", false),
            sleepFrom = prefs.getInt("sleepFrom", 22 * 60), sleepTo = prefs.getInt("sleepTo", 7 * 60), familyTopic = topic,
            tamil = prefs.getBoolean("tamil", false),
        )
    }

    fun say(text: String?) = ui.update { it.copy(message = text) }

    fun setAddress(a: String?) {
        prefs.edit { putString("address", a) }
        ui.update { it.copy(address = a, board = if (a == it.address) it.board else null) }
    }

    fun setTamil(on: Boolean) {
        prefs.edit { putBoolean("tamil", on) }
        ui.update { it.copy(tamil = on) }
    }

    fun setSleep(on: Boolean, from: Int, to: Int) {
        prefs.edit { putBoolean("sleepOn", on); putInt("sleepFrom", from); putInt("sleepTo", to) }
        ui.update { it.copy(sleepOn = on, sleepFrom = from, sleepTo = to) }
    }

    fun addAlert(a: Alert) = setAlerts((listOf(a) + ui.value.alerts).take(200))
    fun ackAll() = setAlerts(ui.value.alerts.map { if (it.acked) it else it.copy(acked = true) })
    fun clearHistory() = setAlerts(emptyList())
    private fun setAlerts(l: List<Alert>) {
        ui.update { it.copy(alerts = l) }
        prefs.edit { putString("alerts", JSONArray(l.map { it.json() }).toString()) }
    }

    // ---- board requests: call from a background thread ----
    fun fetchState(address: String): BoardState = BoardState.parse(request(address, "/api/state", "GET").second)

    /** Sends a change to the board. Returns null on success, or a message to show. */
    fun command(path: String, vararg args: Pair<String, String>): String? {
        val address = ui.value.address ?: return "Klarify is not connected"
        return try {
            val q = args.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
            val (code, body) = request(address, path + if (q.isEmpty()) "" else "?$q", "POST")
            when {
                code == 200 -> null
                code == 401 -> { prefs.edit { remove("token") }; ui.update { it.copy(paired = false) }; "Pair this phone with Klarify first (Settings)" }
                else -> runCatching { org.json.JSONObject(body).getString("error") }.getOrDefault("Klarify could not do that")
            }
        } catch (e: java.io.IOException) { "Could not reach Klarify. Check the Wi-Fi" }
    }

    fun pair(): String? {
        val address = ui.value.address ?: return "Klarify is not connected"
        return try {
            val (code, body) = request(address, "/api/pair", "POST")
            if (code != 200) return "Press the BOOT button on the board, then tap Pair within 2 minutes"
            prefs.edit { putString("token", org.json.JSONObject(body).getString("token")) }
            ui.update { it.copy(paired = true) }
            null
        } catch (e: java.io.IOException) { "Could not reach Klarify. Check the Wi-Fi" }
    }

    private fun request(address: String, path: String, method: String): Pair<Int, String> {
        val c = URL("http://$address$path").openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 3000
            c.readTimeout = 4000
            c.useCaches = false
            c.setRequestProperty("Connection", "close")  // the board serves one connection at a time
            prefs.getString("token", null)?.let { if (method == "POST") c.setRequestProperty("X-Klarify-Token", it) }
            if (method == "POST") { c.doOutput = true; c.setFixedLengthStreamingMode(0); c.outputStream.close() }
            val code = c.responseCode
            return code to ((if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "")
        } finally { c.disconnect() }
    }
}
