package com.revenants.klarify

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.TimeZone

class StringsTest {
    private fun tamil(on: Boolean) { Repo.ui.value = Ui(tamil = on) }

    @After fun backToEnglish() = tamil(false)

    /** Everything the app can show: name, English, Tamil. */
    private val all = Txt.entries.map { Triple(it.name, it.en, it.ta) } + Level.entries.map { Triple(it.name, it.en, it.ta) } +
        Sound.entries.flatMap { listOf(Triple(it.name, it.en, it.ta), Triple("${it.name} action", it.doEn, it.doTa)) }

    private fun String.isTamil() = any { it in '\u0B80'..'\u0BFF' }

    @Test fun everyStringHasATamilVersion() =
        assertEquals("These have no Tamil", emptyList<String>(), all.filter { (_, en, ta) -> en.isBlank() || !ta.isTamil() || en == ta }.map { it.first })

    @Test fun bothLanguagesShowTheSameValues() = all.forEach { (name, en, ta) ->
        fun slots(s: String) = Regex("%\\d\\\$s").findAll(s).map { it.value }.toSet()
        assertEquals(name, slots(en), slots(ta))
        assertFalse("$name has a stray %", '%' in ta.replace(Regex("%\\d\\\$s"), ""))
    }

    /** Wording typed straight into a screen would skip translation, so it is not allowed outside Strings.kt and Model.kt. */
    @Test fun screensHaveNoWordingOfTheirOwn() {
        val fine = setOf("Klarify", "English", "தமிழ்", "Connection", "X-Klarify-Token", "BatteryLife", "no address")
        val files = File("src/main/java/com/revenants/klarify").listFiles()!!.filter { it.name != "Strings.kt" && it.name != "Model.kt" }
        assertTrue("run from the app module", files.size > 5)
        val found = files.flatMap { f ->
            val code = f.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("(?m)(^|\\s)//.*$"), "")
            Regex("\"((?:[^\"\\\\\n]|\\\\.)*)\"").findAll(code).map { it.groupValues[1] }.filter { s ->
                val words = s.replace(Regex("\\$\\{[^}]*\\}|\\$\\w+|\\\\u\\w{4}"), "")
                s !in fine && (words.isTamil() || Regex("[A-Za-z]{2,} [A-Za-z]{2,}|^[A-Z][a-z]").containsMatchIn(words))
            }.map { "${f.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test fun valuesAreFilledIn() {
        assertEquals("Whistles: 2 of 5", Txt.WHISTLES(2, 5))
        tamil(true)
        assertEquals("விசில்: 5-ல் 2", Txt.WHISTLES(2, 5))
    }

    @Test fun boardMessagesAreTranslated() {
        assertEquals("anything", Txt.fromBoard("anything", Txt.REFUSED))
        tamil(true)
        assertEquals(Txt.B_LATEST.ta, Txt.fromBoard("up to date", Txt.B_OTHER))
        assertEquals("2.1.0 அமைதியான நேரத்துக்குக் காத்திருக்கிறது", Txt.fromBoard("2.1.0 waiting for a quiet moment", Txt.B_OTHER))
        assertEquals("GitHub-ஐ அடைய முடியவில்லை (-1)", Txt.fromBoard("could not reach GitHub (-1)", Txt.B_OTHER))
        assertEquals("2.1.0 தவிர்க்கப்பட்டது (முன்பு தோல்வியடைந்தது)", Txt.fromBoard("skipped 2.1.0 (it failed before)", Txt.B_OTHER))
        assertEquals(Txt.B_FAILED.ta, Txt.fromBoard("update failed: download stopped", Txt.B_OTHER))
        assertEquals(Txt.REFUSED.ta, Txt.fromBoard("Bad topic", Txt.REFUSED))
    }

    @Test fun timesReadNaturally() {
        assertEquals(listOf("12:05 am", "9:30 am", "12:00 pm", "10:00 pm"), listOf(5, 570, 720, 1320).map { Txt.clock(it).replace('\u00A0', ' ') })
        assertEquals("19:05", Txt.clock(19 * 60 + 5, h24 = true))
        tamil(true)
        assertEquals(listOf("இரவு 12:05", "காலை 7:00", "மதியம் 1:00", "மாலை 6:00", "இரவு 10:00"), listOf(5, 420, 780, 1080, 1320).map { Txt.clock(it).replace('\u00A0', ' ') })
    }

    @Test fun daysReadNaturally() {
        val zone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        try {
            val noon = 1_798_785_000_000L  // 1 January 2027, 12:00 in Chennai, so yesterday is in another year
            assertEquals("Today", Txt.day(noon - 3_600_000, noon))
            assertEquals("Yesterday", Txt.day(noon - 86_400_000, noon))
            assertEquals("30 December", Txt.day(noon - 2 * 86_400_000, noon))
        } finally { TimeZone.setDefault(zone) }
    }
}

class LookTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + .05f) / (lo + .05f)
    }

    @Test fun textIsReadableOnEveryColour() {
        val pairs = Level.entries.map { Look.on(it) to Look.lamp(it) } + listOf(
            Look.red to Color.White, Look.blue to Color.White, Color.White to Look.ink, Look.amber to Look.ink, Look.ink to Look.glass, Look.ink to Look.pane,
            Look.pane to Look.ink, Look.soft to Look.glass, Look.soft to Look.pane, Color.White to Look.dark)
        pairs.forEach { (text, ground) -> assertTrue("$text on $ground is ${contrast(text, ground)}", contrast(text, ground) >= 4.5f) }
    }

    @Test fun eachLevelHasItsOwnSign() = assertEquals(3, Level.entries.map { Look.sign(it) }.toSet().size)
}

class OpenAlertTest {
    private fun alert(level: Level, at: Long) = Alert(at, Sound.SMOKE, level, at, false, false)
    private val now = 1_000_000L

    @Test fun anUrgentAlertStaysAboveNewerOnes() {
        val urgent = alert(Level.URGENT, now - 300_000)
        assertEquals(urgent, openAlert(listOf(alert(Level.INFO, now - 1000), urgent), now))
    }

    @Test fun alertsLeaveTheScreenWhenTheirTimeIsOver() {
        assertNull(openAlert(listOf(alert(Level.INFO, now - 120_000), alert(Level.URGENT, now - 600_000)), now))
        assertNotNull(openAlert(listOf(alert(Level.IMPORTANT, now - 119_000)), now))
    }

    @Test fun seenAndSilentAlertsDoNotFillTheScreen() {
        val a = alert(Level.URGENT, now)
        assertNull(openAlert(listOf(a.copy(acked = true), a.copy(quiet = true)), now))
    }
}
