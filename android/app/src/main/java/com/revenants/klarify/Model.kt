package com.revenants.klarify

import org.json.JSONArray
import org.json.JSONObject

enum class Level(private val en: String, private val ta: String) {
    INFO("For your information", "தகவல்"), IMPORTANT("Important", "முக்கியம்"), URGENT("Urgent", "அவசரம்");

    val word get() = tr(en, ta)

    companion object {
        fun of(s: String) = when (s) { "urgent" -> URGENT; "important" -> IMPORTANT; else -> INFO }
    }
}

/** English or Tamil, chosen in Settings. */
fun tr(en: String, ta: String) = if (Repo.ui.value.tamil) ta else en

enum class Sound(val key: String, private val en: String, private val ta: String, private val doEn: String, private val doTa: String,
                 val icon: Int, val usual: Level, val trial: Boolean = false) {
    WHISTLE("cooker_whistle", "Cooker whistle", "குக்கர் விசில்", "Check the stove", "அடுப்பைப் பாருங்கள்", R.drawable.ic_cooker_whistle, Level.URGENT),
    SMOKE("smoke_alarm", "Smoke alarm", "புகை அலாரம்", "Check for fire and get out if you see smoke", "தீ உள்ளதா என்று பாருங்கள். புகை தெரிந்தால் வெளியேறுங்கள்", R.drawable.ic_smoke_alarm, Level.URGENT),
    BABY("baby_cry", "Baby crying", "குழந்தை அழுகிறது", "Check on the baby", "குழந்தையைப் பாருங்கள்", R.drawable.ic_baby_cry, Level.IMPORTANT),
    WATER("water_running", "Water running", "தண்ணீர் ஓடுகிறது", "Check the tap, tank and motor", "குழாய், தொட்டி, மோட்டாரைப் பாருங்கள்", R.drawable.ic_water_running, Level.IMPORTANT, true),
    DOORBELL("doorbell", "Calling bell", "அழைப்பு மணி", "Someone is at the door", "வாசலில் யாரோ இருக்கிறார்கள்", R.drawable.ic_doorbell, Level.INFO),
    KNOCK("door_knock", "Door knock", "கதவு தட்டும் சத்தம்", "Someone is at the door or gate", "கதவு அல்லது கேட் அருகே யாரோ இருக்கிறார்கள்", R.drawable.ic_door_knock, Level.INFO, true),
    RAIN("rain", "Rain", "மழை", "Bring the clothes in", "துணிகளை உள்ளே எடுங்கள்", R.drawable.ic_rain, Level.INFO, true),
    MICROWAVE("microwave_beep", "Microwave", "மைக்ரோவேவ்", "Your food is ready", "உணவு தயார்", R.drawable.ic_microwave_beep, Level.INFO);

    val label get() = tr(en, ta)
    val action get() = tr(doEn, doTa)

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

/** One /api/state reply from the board. */
data class BoardState(
    val id: String, val version: String, val input: String, val hearing: Boolean, val micOk: Boolean, val uptimeMs: Long,
    val seq: Long, val ackedSeq: Long, val whistles: Int, val whistleTarget: Int, val family: Boolean, val wifi: String,
    val update: String, val muted: Set<String>,
    val history: List<Entry>,  // newest first, muted ones removed
) {
    data class Entry(val atUptimeMs: Long, val sound: Sound, val level: Level)

    val demo get() = input != "mic"

    companion object {
        fun parse(text: String): BoardState {
            val j = JSONObject(text)
            val h = j.getJSONArray("history")
            return BoardState(
                j.optString("id"), j.optString("version"), j.optString("input"), j.optBoolean("connected"),
                j.optBoolean("mic_ok", true), j.getLong("uptime_ms"), j.getLong("seq"), j.optLong("acked_seq"),
                j.optInt("whistles"), j.optInt("whistle_target"), j.optBoolean("family"), j.optString("wifi"),
                j.optString("update"), j.getJSONArray("muted").let { m -> (0 until m.length()).map(m::getString).toSet() },
                (0 until h.length()).map(h::getJSONObject).filter { !it.getBoolean("muted") }.mapNotNull { e ->
                    Sound.of(e.getString("sound"))?.let { Entry(e.getLong("t_ms"), it, Level.of(e.getString("level"))) }
                },
            )
        }
    }
}

data class Alert(val id: Long, val sound: Sound, val level: Level, val at: Long, val demo: Boolean, val acked: Boolean, val quiet: Boolean = false) {
    fun json(): JSONObject = JSONObject().put("id", id).put("s", sound.key).put("l", level.name).put("t", at)
        .put("d", demo).put("a", acked).put("q", quiet)

    companion object {
        fun list(text: String): List<Alert> = runCatching {
            val a = JSONArray(text)
            (0 until a.length()).map(a::getJSONObject).mapNotNull { o ->
                Sound.of(o.getString("s"))?.let {
                    Alert(o.getLong("id"), it, Level.valueOf(o.getString("l")), o.getLong("t"), o.getBoolean("d"), o.getBoolean("a"), o.optBoolean("q"))
                }
            }
        }.getOrDefault(emptyList())
    }
}
