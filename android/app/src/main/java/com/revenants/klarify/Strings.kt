package com.revenants.klarify

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** English or Tamil, chosen in Settings. */
fun tr(en: String, ta: String) = if (Repo.ui.value.tamil) ta else en

/**
 * Every sentence the app can show, in both languages. Sound and alert-level names sit beside their icons in Model.kt.
 * [where] says which screen it is on, for docs/tamil-review.md. StringsTest fails if a Tamil version is missing,
 * or if other files contain wording of their own.
 */
enum class Txt(val where: String, val en: String, val ta: String) {
    // ---- tabs ----
    TAB_HOME("Tabs", "Home", "முகப்பு"),
    HISTORY("Tabs and History", "History", "வரலாறு"),
    SOUNDS("Tabs and Sounds", "Sounds", "சத்தங்கள்"),
    SETTINGS("Tabs and Settings", "Settings", "அமைப்பு"),

    // ---- home ----
    LOOKING("Home and ongoing notification", "Looking for Klarify", "Klarify தேடுகிறது"),
    LOOKING_MORE("Home, board not found", "Turn the board on and join the same Wi-Fi.", "கருவியை ஆன் செய்து அதே Wi-Fi-யில் இணையுங்கள்."),
    LOST("Home, board lost", "Not listening", "கேட்கவில்லை"),
    LOST_MORE("Home, board lost", "Klarify stopped answering. Check its power and Wi-Fi.", "கருவி பதில் தரவில்லை. மின்சாரம், Wi-Fi சரிபார்க்கவும்."),
    DEAF("Home, microphone fault", "Cannot hear", "மைக் கோளாறு"),
    DEAF_MORE("Home and notification, microphone fault", "The board is on, but its microphone is not working. Check the wiring.", "கருவி ஆன் ஆகியுள்ளது, ஆனால் மைக் வேலை செய்யவில்லை. இணைப்பைச் சரிபார்க்கவும்."),
    LISTENING("Home and ongoing notification", "Listening", "கேட்கிறது"),
    LISTENING_MORE("Home", "You will feel a buzz when something at home needs you.", "வீட்டில் ஏதாவது சத்தம் வந்தால் ஃபோன் அதிரும்."),
    CONNECT("Home button, board not found or lost", "Connect or try the demo", "இணைக்க அல்லது டெமோ பார்க்க"),
    WHISTLES("Home, whistle counter on", "Whistles: %1\$s of %2\$s", "விசில்: %2\$s-ல் %1\$s"),
    LAST_ALERT("Home", "Last alert", "கடைசி அறிவிப்பு"),
    DEMO("Label on every demo screen", "Demo", "டெமோ"),

    // ---- alerts ----
    GOT_IT("Alert button and notification button", "Got it", "சரி"),
    FEEL_URGENT("Urgent alert, read aloud by TalkBack", "Feels like four long buzzes", "நான்கு நீண்ட அதிர்வுகள்"),
    FEEL_IMPORTANT("Important alert, read aloud by TalkBack", "Feels like two firm buzzes", "இரண்டு அழுத்தமான அதிர்வுகள்"),
    FEEL_INFO("Info alert, read aloud by TalkBack", "Feels like one short buzz", "ஒரு சிறிய அதிர்வு"),
    JUST_NOW("Alert", "just now", "இப்போது"),
    SECONDS_AGO("Alert", "%1\$s seconds ago", "%1\$s விநாடி முன்"),
    MINUTE_AGO("Alert", "1 minute ago", "1 நிமிடம் முன்"),
    MINUTES_AGO("Alert", "%1\$s minutes ago", "%1\$s நிமிடங்கள் முன்"),

    // ---- history ----
    TODAY("History", "Today", "இன்று"),
    YESTERDAY("History", "Yesterday", "நேற்று"),
    NO_ALERTS("History, empty", "Alerts will be listed here, newest first.", "அறிவிப்புகள் இங்கே வரும். புதியது மேலே இருக்கும்."),
    CLEAR("History", "Clear history", "வரலாற்றை அழி"),
    ASLEEP("History, after the level", "silent during sleep", "உறக்க நேரம்"),
    AM("Times, 4 am to noon", "%1\$s\u00A0am", "காலை\u00A0%1\$s"),
    NOON("Times, noon to 4 pm", "%1\$s\u00A0pm", "மதியம்\u00A0%1\$s"),
    EVENING("Times, 4 pm to 8 pm", "%1\$s\u00A0pm", "மாலை\u00A0%1\$s"),
    NIGHT("Times, 8 pm to midnight", "%1\$s\u00A0pm", "இரவு\u00A0%1\$s"),
    LATE_NIGHT("Times, midnight to 4 am", "%1\$s\u00A0am", "இரவு\u00A0%1\$s"),

    // ---- sounds ----
    SOUNDS_MORE("Sounds", "Turn off any sound you do not need.", "தேவையில்லாத சத்தத்தை அணைக்கலாம்."),
    SOUNDS_OFFLINE("Sounds, board not found", "Connect to Klarify to change these.", "இவற்றை மாற்ற முதலில் கருவியுடன் இணையுங்கள்."),
    TRIAL("Sounds", "Trial: may miss this sound", "சோதனை: சில நேரம் தவறலாம்"),
    ON("Switches, read aloud by TalkBack", "On", "ஆன்"),
    OFF("Whistle counter; switches, read aloud by TalkBack", "Off", "ஆஃப்"),
    COUNTER("Sounds", "Whistle counter", "விசில் எண்ணிக்கை"),
    COUNTER_MORE("Sounds", "Get a soft buzz for each cooker whistle, and an urgent alert when it is time to turn off the stove.", "ஒவ்வொரு குக்கர் விசிலுக்கும் லேசான அதிர்வு வரும். அடுப்பை அணைக்கும் நேரம் வந்ததும் அவசர அறிவிப்பு வரும்."),
    FEWER("Whistle counter, minus button, read aloud by TalkBack", "Fewer", "குறைக்க"),
    MORE("Whistle counter, plus button, read aloud by TalkBack", "More", "கூட்ட"),
    COUNT_AGAIN("Sounds", "Start counting again (%1\$s so far)", "மீண்டும் முதலிலிருந்து எண்ண (இதுவரை %1\$s)"),
    COUNT_RESET("Message", "Count started again from 0", "எண்ணிக்கை 0-லிருந்து மீண்டும் தொடங்கியது"),

    // ---- settings: language and setup ----
    LANGUAGE("Settings, shown in both languages at once", "Language / மொழி", "மொழி / Language"),
    BOARD("Settings", "Klarify board", "Klarify கருவி"),
    NOT_FOUND_YET("Settings", "Not found yet", "இன்னும் கிடைக்கவில்லை"),
    NOT_ANSWERING("Settings; %1\$s is the board's address", "Not answering at %1\$s", "%1\$s முகவரியில் பதில் இல்லை"),
    CONNECTED("Settings; Wi-Fi name, then address", "Connected on %1\$s, %2\$s", "%1\$s-ல் இணைந்துள்ளது, %2\$s"),
    OWN_HOTSPOT("Settings, used in place of the Wi-Fi name", "its own hotspot", "கருவியின் சொந்த ஹாட்ஸ்பாட்"),
    FIND_STEP("Setup step 2", "Find the board on your Wi-Fi.", "உங்கள் Wi-Fi-யில் கருவியைத் தேடுங்கள்."),
    DONE("Setup step, read aloud by TalkBack", "Done", "முடிந்தது"),
    ADDRESS("Settings, text box", "Address, if it is not found", "கிடைக்கவில்லை என்றால், முகவரி"),
    SEARCH("Settings, button", "Search", "தேடு"),
    SEARCHING("Settings, button", "Searching", "தேடுகிறது"),
    USE_ADDRESS("Settings, button", "Use address", "இந்த முகவரியைப் பயன்படுத்து"),
    NOT_FOUND("Message", "Klarify was not found on this Wi-Fi", "இந்த Wi-Fi-யில் Klarify கிடைக்கவில்லை"),
    USING("Message; %1\$s is an address", "Using %1\$s", "%1\$s பயன்படுத்தப்படுகிறது"),
    PAIR("Settings, button", "Pair", "இந்த ஃபோனை இணை"),
    PAIRED("Message", "Paired", "ஃபோன் இணைந்தது"),
    PAIR_MORE("Setup step 3", "Pair once so this phone can change settings. Within 2 minutes of turning the board on, or after pressing its BOOT button, tap Pair.", "அமைப்புகளை மாற்ற இந்த ஃபோனை ஒரு முறை இணைக்க வேண்டும். கருவியை ஆன் செய்த அல்லது அதன் BOOT பட்டனை அழுத்திய 2 நிமிடங்களுக்குள் “இந்த ஃபோனை இணை” என்பதைத் தட்டவும்."),
    NEW_WIFI("Settings", "New Wi-Fi: join the hotspot Klarify-Setup (password klarify123), then open 192.168.4.1 in your browser.", "புதிய Wi-Fi: Klarify-Setup ஹாட்ஸ்பாட்டில் இணையுங்கள் (கடவுச்சொல் klarify123). பிறகு பிரவுசரில் 192.168.4.1 திறக்கவும்."),
    OPEN_WIFI("Settings, button", "Open Wi-Fi settings", "Wi-Fi அமைப்பைத் திற"),

    // ---- settings: the rest ----
    DEMO_BOARD("Settings, Demo", "The board plays a stored sound into its detector, without using the microphone.", "மைக்கைப் பயன்படுத்தாமல், கருவி சேமித்த சத்தத்தை வைத்துச் சோதிக்கும்."),
    DEMO_PHONE("Settings, Demo", "No board connected, so the phone only shows what an alert looks and feels like.", "கருவி இணைக்கப்படவில்லை. அறிவிப்பு எப்படித் தெரியும், எப்படி அதிரும் என்று ஃபோன் மட்டும் காட்டும்."),
    PLAYING("Message; %1\$s is a sound", "Playing %1\$s", "ஒலிக்கிறது: %1\$s"),
    SLEEP("Settings", "Sleep mode", "உறக்க நேரம்"),
    SLEEP_ONLY("Settings, Sleep mode", "Only urgent alerts", "அவசர அறிவிப்புகள் மட்டும்"),
    SLEEP_MORE("Settings, Sleep mode", "Others wait in History", "மற்றவை வரலாற்றில் இருக்கும்"),
    FROM("Settings, Sleep mode, button; %1\$s is a time", "From %1\$s", "தொடக்கம்: %1\$s"),
    TO("Settings, Sleep mode, button; %1\$s is a time", "To %1\$s", "முடிவு: %1\$s"),
    FAMILY("Settings", "Family alert", "குடும்பத்துக்கு அறிவிப்பு"),
    FAMILY_TELL("Settings, Family alert", "Tell family if I miss it", "நான் கவனிக்காவிட்டால் குடும்பத்துக்குச் சொல்"),
    FAMILY_MORE("Settings, Family alert", "After 2 minutes without Got it, an urgent alert's name is sent over the internet", "2 நிமிடங்களுக்குள் “சரி” தட்டாவிட்டால், அவசரச் சத்தத்தின் பெயர் இணையம் வழியாக அனுப்பப்படும்"),
    INVITE("Settings, button and share sheet", "Invite family", "குடும்பத்தை அழைக்க"),
    INVITE_TEXT("Text sent to family; %1\$s is the private topic", "Get my missed Klarify alerts: install the free ntfy app and subscribe to %1\$s", "நான் கவனிக்காத Klarify அறிவிப்புகளைப் பெற, இலவச ntfy ஆப்பை நிறுவி %1\$s என்பதில் சேருங்கள்"),
    PHONE("Settings", "Phone", "ஃபோன்"),
    PHONE_OK("Settings, Phone", "Klarify may run while the screen is off.", "திரை அணைந்திருந்தாலும் Klarify இயங்கும்."),
    PHONE_BAD("Settings, Phone", "Android may stop Klarify when the screen is off.", "திரை அணைந்ததும் Android Klarify-ஐ நிறுத்திவிடலாம்."),
    KEEP_RUNNING("Settings, button", "Keep Klarify running", "Klarify-ஐ எப்போதும் இயங்க விடு"),
    WATCH("Settings, Phone", "Smartwatch: in your watch's own app, turn on notifications for Klarify.", "ஸ்மார்ட்வாட்ச்: உங்கள் வாட்ச் ஆப்பில் Klarify அறிவிப்புகளை ஆன் செய்யவும்."),
    UPDATES("Settings", "Updates", "அப்டேட்கள்"),
    VERSION_UNKNOWN("Settings, Updates", "Connect to see the board's version.", "கருவியின் பதிப்பைப் பார்க்க இணையுங்கள்."),
    VERSION("Settings, Updates; version, then a result from the list below", "Board version %1\$s. Last check: %2\$s.", "கருவியின் பதிப்பு %1\$s. கடைசி சோதனை: %2\$s."),
    CHECK("Settings, button", "Check now", "இப்போது சோதி"),
    CHECKING("Message", "Checking for a new version", "புதிய பதிப்பு உள்ளதா என்று சோதிக்கிறது"),

    // ---- notifications ----
    CH_URGENT("Android notification settings", "Urgent alerts", "அவசர அறிவிப்புகள்"),
    CH_IMPORTANT("Android notification settings", "Important alerts", "முக்கிய அறிவிப்புகள்"),
    CH_INFO("Android notification settings", "Other alerts", "மற்ற அறிவிப்புகள்"),
    CH_OFFLINE("Android notification settings", "Klarify stopped listening", "Klarify கேட்பது நின்றால்"),
    CH_RUNNING("Android notification settings", "Connection", "இணைப்பு"),
    DEMO_ALERT("Notification; %1\$s is what to do", "Demo. %1\$s", "டெமோ. %1\$s"),
    NOT_LISTENING("Notification, board lost or microphone fault", "Klarify is not listening", "Klarify கேட்கவில்லை"),
    LOST_NOTE("Notification, board lost", "Sounds at home will not reach you. Check Klarify's power and Wi-Fi.", "வீட்டுச் சத்தங்கள் உங்களுக்குத் தெரியாது. மின்சாரம், Wi-Fi சரிபார்க்கவும்."),
    RUN_LOST("Ongoing notification", "Not connected", "இணைப்பு இல்லை"),
    RUN_MIC("Ongoing notification", "Microphone problem", "மைக் கோளாறு"),

    // ---- errors ----
    NO_ADDRESS("Message", "Klarify is not connected", "Klarify இணைக்கப்படவில்லை"),
    PAIR_FIRST("Message", "Pair this phone with Klarify first (Settings)", "முதலில் இந்த ஃபோனை Klarify உடன் இணைக்கவும் (அமைப்பு)"),
    REFUSED("Message", "Klarify could not do that", "Klarify-ஆல் அதைச் செய்ய முடியவில்லை"),
    UNREACHABLE("Message", "Could not reach Klarify. Check the Wi-Fi", "Klarify-ஐ அடைய முடியவில்லை. Wi-Fi சரிபார்க்கவும்"),
    PRESS_BOOT("Message", "Press the BOOT button on the board, then tap Pair within 2 minutes", "கருவியின் BOOT பட்டனை அழுத்தி, 2 நிமிடங்களுக்குள் “இந்த ஃபோனை இணை” என்பதைத் தட்டவும்"),

    // ---- sent by the board in English; fromBoard() finds the Tamil ----
    B_SOUND_OFF("Message from the board", "Turn this sound on first, in Sounds", "முதலில் “சத்தங்கள்” பக்கத்தில் இந்தச் சத்தத்தை ஆன் செய்யவும்"),
    B_UNCHECKED("Updates, from the board", "not checked yet", "இன்னும் சோதிக்கவில்லை"),
    B_LATEST("Updates, from the board", "up to date", "புதிய பதிப்பே உள்ளது"),
    B_NO_GITHUB("Updates, from the board; %1\$s is an error number", "could not reach GitHub (%1\$s)", "GitHub-ஐ அடைய முடியவில்லை (%1\$s)"),
    B_SKIPPED("Updates, from the board; %1\$s is a version", "skipped %1\$s (it failed before)", "%1\$s தவிர்க்கப்பட்டது (முன்பு தோல்வியடைந்தது)"),
    B_WAITING("Updates, from the board; %1\$s is a version", "%1\$s waiting for a quiet moment", "%1\$s அமைதியான நேரத்துக்குக் காத்திருக்கிறது"),
    B_INSTALLING("Updates, from the board; %1\$s is a version", "installing %1\$s", "%1\$s நிறுவப்படுகிறது"),
    B_RESTARTING("Updates, from the board; %1\$s is a version", "restarting into %1\$s", "%1\$s பதிப்புடன் மீண்டும் தொடங்குகிறது"),
    B_FAILED("Updates, from the board; the technical reason is shown only in English", "update failed", "அப்டேட் தோல்வியடைந்தது"),
    B_OTHER("Updates, if the board sends wording the app does not know", "unknown", "தெரியவில்லை");

    operator fun invoke(vararg args: Any): String = fill(tr(en, ta), args)

    companion object {
        private fun fill(s: String, args: Array<out Any>) = args.foldIndexed(s) { i, t, a -> t.replace("%${i + 1}\$s", a.toString()) }

        /** The board speaks English. In English its words are shown as they are; in Tamil, known ones are translated. */
        fun fromBoard(text: String, unknown: Txt): String {
            if (!Repo.ui.value.tamil) return text
            if (text.startsWith(B_FAILED.en)) return B_FAILED()
            entries.filter { it.name.startsWith("B_") }.forEach { t ->
                val m = Regex(t.en.split("%1\$s").joinToString("(.+)") { Regex.escape(it) }).matchEntire(text)
                if (m != null) return t(*m.groupValues.drop(1).toTypedArray())
            }
            return unknown()
        }

        /** A time of day such as "7:05 pm" or "இரவு 7:05", or "19:05" on a phone set to 24 hours. */
        fun clock(minute: Int, h24: Boolean = false): String {
            val h = minute / 60
            val mm = (minute % 60).toString().padStart(2, '0')
            if (h24) return "${h.toString().padStart(2, '0')}:$mm"
            return (when { h < 4 -> LATE_NIGHT; h < 12 -> AM; h < 16 -> NOON; h < 20 -> EVENING; else -> NIGHT })("${(h + 11) % 12 + 1}:$mm")
        }

        /** "Today", "Yesterday" or a date. */
        fun day(at: Long, now: Long): String {
            fun key(c: Calendar) = c[Calendar.YEAR] * 1000 + c[Calendar.DAY_OF_YEAR]
            fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
            return when (key(cal(at))) {
                key(cal(now)) -> TODAY()
                key(cal(now).apply { add(Calendar.DAY_OF_YEAR, -1) }) -> YESTERDAY()
                else -> SimpleDateFormat("d MMMM", Locale(tr("en", "ta"))).format(Date(at))
            }
        }
    }
}
