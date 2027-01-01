# Tamil wording to review

> **Machine-written and unreviewed.** No Tamil speaker has checked this wording yet. Please check it before relying on it, starting with the alerts.

Every sentence the Android app (version 2.1.0) can show is below. `{1}` and `{2}` are filled in by the app, for example with a number, a time or an address; they must stay in the Tamil.

To correct something, note the better Tamil in the last column. The wording itself is in `Strings.kt` (names of sounds and levels are in `Model.kt`), in `android/app/src/main/java/com/revenants/klarify/`.

Worth a careful look: the smoke alarm instruction, "Got it" (சரி), the words for the three alert levels, and "காலை / மதியம் / மாலை / இரவு" before times.

Not in the table: "Klarify", "English" and "தமிழ்" look the same in both languages. Android's own clock dialog and TalkBack's own words come from Android, not from this app.

| Screen | English | Tamil | Correction |
|---|---|---|---|
| Alert level, on alerts and in History | For your information | தகவல் | |
| Alert level, on alerts and in History | Important | முக்கியம் | |
| Alert level, on alerts and in History | Urgent | அவசரம் | |
| Sound name | Cooker whistle | குக்கர் விசில் | |
| Sound name | Smoke alarm | புகை அலாரம் | |
| Sound name | Baby crying | குழந்தை அழுகிறது | |
| Sound name | Water running | தண்ணீர் ஓடுகிறது | |
| Sound name | Calling bell | அழைப்பு மணி | |
| Sound name | Door knock | கதவு தட்டும் சத்தம் | |
| Sound name | Rain | மழை | |
| Sound name | Microwave | மைக்ரோவேவ் | |
| What to do, on the "Cooker whistle" alert | Check the stove | அடுப்பைப் பாருங்கள் | |
| What to do, on the "Smoke alarm" alert | Check for fire and get out if you see smoke | தீ உள்ளதா என்று பாருங்கள். புகை தெரிந்தால் வெளியேறுங்கள் | |
| What to do, on the "Baby crying" alert | Check on the baby | குழந்தையைப் பாருங்கள் | |
| What to do, on the "Water running" alert | Check the tap, tank and motor | குழாய், தொட்டி, மோட்டாரைப் பாருங்கள் | |
| What to do, on the "Calling bell" alert | Someone is at the door | வாசலில் யாரோ இருக்கிறார்கள் | |
| What to do, on the "Door knock" alert | Someone is at the door or gate | கதவு அல்லது கேட் அருகே யாரோ இருக்கிறார்கள் | |
| What to do, on the "Rain" alert | Bring the clothes in | துணிகளை உள்ளே எடுங்கள் | |
| What to do, on the "Microwave" alert | Your food is ready | உணவு தயார் | |
| Tabs | Home | முகப்பு | |
| Tabs and History | History | வரலாறு | |
| Tabs and Sounds | Sounds | சத்தங்கள் | |
| Tabs and Settings | Settings | அமைப்பு | |
| Home and ongoing notification | Looking for Klarify | Klarify தேடுகிறது | |
| Home, board not found | Turn the board on and join the same Wi-Fi. | கருவியை ஆன் செய்து அதே Wi-Fi-யில் இணையுங்கள். | |
| Home, board lost | Not listening | கேட்கவில்லை | |
| Home, board lost | Klarify stopped answering. Check its power and Wi-Fi. | கருவி பதில் தரவில்லை. மின்சாரம், Wi-Fi சரிபார்க்கவும். | |
| Home, microphone fault | Cannot hear | மைக் கோளாறு | |
| Home and notification, microphone fault | The board is on, but its microphone is not working. Check the wiring. | கருவி ஆன் ஆகியுள்ளது, ஆனால் மைக் வேலை செய்யவில்லை. இணைப்பைச் சரிபார்க்கவும். | |
| Home and ongoing notification | Listening | கேட்கிறது | |
| Home | You will feel a buzz when something at home needs you. | வீட்டில் ஏதாவது சத்தம் வந்தால் ஃபோன் அதிரும். | |
| Home button, board not found or lost | Connect or try the demo | இணைக்க அல்லது டெமோ பார்க்க | |
| Home, whistle counter on | Whistles: `{1}` of `{2}` | விசில்: `{2}`-ல் `{1}` | |
| Home | Last alert | கடைசி அறிவிப்பு | |
| Label on every demo screen | Demo | டெமோ | |
| Alert button and notification button | Got it | சரி | |
| Urgent alert, read aloud by TalkBack | Feels like four long buzzes | நான்கு நீண்ட அதிர்வுகள் | |
| Important alert, read aloud by TalkBack | Feels like two firm buzzes | இரண்டு அழுத்தமான அதிர்வுகள் | |
| Info alert, read aloud by TalkBack | Feels like one short buzz | ஒரு சிறிய அதிர்வு | |
| Alert | just now | இப்போது | |
| Alert | `{1}` seconds ago | `{1}` விநாடி முன் | |
| Alert | 1 minute ago | 1 நிமிடம் முன் | |
| Alert | `{1}` minutes ago | `{1}` நிமிடங்கள் முன் | |
| History | Today | இன்று | |
| History | Yesterday | நேற்று | |
| History, empty | Alerts will be listed here, newest first. | அறிவிப்புகள் இங்கே வரும். புதியது மேலே இருக்கும். | |
| History | Clear history | வரலாற்றை அழி | |
| History, after the level | silent during sleep | உறக்க நேரம் | |
| Times, 4 am to noon | `{1}` am | காலை `{1}` | |
| Times, noon to 4 pm | `{1}` pm | மதியம் `{1}` | |
| Times, 4 pm to 8 pm | `{1}` pm | மாலை `{1}` | |
| Times, 8 pm to midnight | `{1}` pm | இரவு `{1}` | |
| Times, midnight to 4 am | `{1}` am | இரவு `{1}` | |
| Sounds | Turn off any sound you do not need. | தேவையில்லாத சத்தத்தை அணைக்கலாம். | |
| Sounds, board not found | Connect to Klarify to change these. | இவற்றை மாற்ற முதலில் கருவியுடன் இணையுங்கள். | |
| Sounds | Trial: may miss this sound | சோதனை: சில நேரம் தவறலாம் | |
| Switches, read aloud by TalkBack | On | ஆன் | |
| Whistle counter; switches, read aloud by TalkBack | Off | ஆஃப் | |
| Sounds | Whistle counter | விசில் எண்ணிக்கை | |
| Sounds | Get a soft buzz for each cooker whistle, and an urgent alert when it is time to turn off the stove. | ஒவ்வொரு குக்கர் விசிலுக்கும் லேசான அதிர்வு வரும். அடுப்பை அணைக்கும் நேரம் வந்ததும் அவசர அறிவிப்பு வரும். | |
| Whistle counter, minus button, read aloud by TalkBack | Fewer | குறைக்க | |
| Whistle counter, plus button, read aloud by TalkBack | More | கூட்ட | |
| Sounds | Start counting again (`{1}` so far) | மீண்டும் முதலிலிருந்து எண்ண (இதுவரை `{1}`) | |
| Message | Count started again from 0 | எண்ணிக்கை 0-லிருந்து மீண்டும் தொடங்கியது | |
| Settings, shown in both languages at once | Language / மொழி | மொழி / Language | |
| Settings | Klarify board | Klarify கருவி | |
| Settings | Not found yet | இன்னும் கிடைக்கவில்லை | |
| Settings; `{1}` is the board's address | Not answering at `{1}` | `{1}` முகவரியில் பதில் இல்லை | |
| Settings; Wi-Fi name, then address | Connected on `{1}`, `{2}` | `{1}`-ல் இணைந்துள்ளது, `{2}` | |
| Settings, used in place of the Wi-Fi name | its own hotspot | கருவியின் சொந்த ஹாட்ஸ்பாட் | |
| Setup step 2 | Find the board on your Wi-Fi. | உங்கள் Wi-Fi-யில் கருவியைத் தேடுங்கள். | |
| Setup step, read aloud by TalkBack | Done | முடிந்தது | |
| Settings, text box | Address, if it is not found | கிடைக்கவில்லை என்றால், முகவரி | |
| Settings, button | Search | தேடு | |
| Settings, button | Searching | தேடுகிறது | |
| Settings, button | Use address | இந்த முகவரியைப் பயன்படுத்து | |
| Message | Klarify was not found on this Wi-Fi | இந்த Wi-Fi-யில் Klarify கிடைக்கவில்லை | |
| Message; `{1}` is an address | Using `{1}` | `{1}` பயன்படுத்தப்படுகிறது | |
| Settings, button | Pair | இந்த ஃபோனை இணை | |
| Message | Paired | ஃபோன் இணைந்தது | |
| Setup step 3 | Pair once so this phone can change settings. Within 2 minutes of turning the board on, or after pressing its BOOT button, tap Pair. | அமைப்புகளை மாற்ற இந்த ஃபோனை ஒரு முறை இணைக்க வேண்டும். கருவியை ஆன் செய்த அல்லது அதன் BOOT பட்டனை அழுத்திய 2 நிமிடங்களுக்குள் “இந்த ஃபோனை இணை” என்பதைத் தட்டவும். | |
| Settings | New Wi-Fi: join the hotspot Klarify-Setup (password klarify123), then open 192.168.4.1 in your browser. | புதிய Wi-Fi: Klarify-Setup ஹாட்ஸ்பாட்டில் இணையுங்கள் (கடவுச்சொல் klarify123). பிறகு பிரவுசரில் 192.168.4.1 திறக்கவும். | |
| Settings, button | Open Wi-Fi settings | Wi-Fi அமைப்பைத் திற | |
| Settings, Demo | The board plays a stored sound into its detector, without using the microphone. | மைக்கைப் பயன்படுத்தாமல், கருவி சேமித்த சத்தத்தை வைத்துச் சோதிக்கும். | |
| Settings, Demo | No board connected, so the phone only shows what an alert looks and feels like. | கருவி இணைக்கப்படவில்லை. அறிவிப்பு எப்படித் தெரியும், எப்படி அதிரும் என்று ஃபோன் மட்டும் காட்டும். | |
| Message; `{1}` is a sound | Playing `{1}` | ஒலிக்கிறது: `{1}` | |
| Settings | Sleep mode | உறக்க நேரம் | |
| Settings, Sleep mode | Only urgent alerts | அவசர அறிவிப்புகள் மட்டும் | |
| Settings, Sleep mode | Others wait in History | மற்றவை வரலாற்றில் இருக்கும் | |
| Settings, Sleep mode, button; `{1}` is a time | From `{1}` | தொடக்கம்: `{1}` | |
| Settings, Sleep mode, button; `{1}` is a time | To `{1}` | முடிவு: `{1}` | |
| Settings | Family alert | குடும்பத்துக்கு அறிவிப்பு | |
| Settings, Family alert | Tell family if I miss it | நான் கவனிக்காவிட்டால் குடும்பத்துக்குச் சொல் | |
| Settings, Family alert | After 2 minutes without Got it, an urgent alert's name is sent over the internet | 2 நிமிடங்களுக்குள் “சரி” தட்டாவிட்டால், அவசரச் சத்தத்தின் பெயர் இணையம் வழியாக அனுப்பப்படும் | |
| Settings, button and share sheet | Invite family | குடும்பத்தை அழைக்க | |
| Text sent to family; `{1}` is the private topic | Get my missed Klarify alerts: install the free ntfy app and subscribe to `{1}` | நான் கவனிக்காத Klarify அறிவிப்புகளைப் பெற, இலவச ntfy ஆப்பை நிறுவி `{1}` என்பதில் சேருங்கள் | |
| Settings | Phone | ஃபோன் | |
| Settings, Phone | Klarify may run while the screen is off. | திரை அணைந்திருந்தாலும் Klarify இயங்கும். | |
| Settings, Phone | Android may stop Klarify when the screen is off. | திரை அணைந்ததும் Android Klarify-ஐ நிறுத்திவிடலாம். | |
| Settings, button | Keep Klarify running | Klarify-ஐ எப்போதும் இயங்க விடு | |
| Settings, Phone | Smartwatch: in your watch's own app, turn on notifications for Klarify. | ஸ்மார்ட்வாட்ச்: உங்கள் வாட்ச் ஆப்பில் Klarify அறிவிப்புகளை ஆன் செய்யவும். | |
| Settings | Updates | அப்டேட்கள் | |
| Settings, Updates | Connect to see the board's version. | கருவியின் பதிப்பைப் பார்க்க இணையுங்கள். | |
| Settings, Updates; version, then a result from the list below | Board version `{1}`. Last check: `{2}`. | கருவியின் பதிப்பு `{1}`. கடைசி சோதனை: `{2}`. | |
| Settings, button | Check now | இப்போது சோதி | |
| Message | Checking for a new version | புதிய பதிப்பு உள்ளதா என்று சோதிக்கிறது | |
| Android notification settings | Urgent alerts | அவசர அறிவிப்புகள் | |
| Android notification settings | Important alerts | முக்கிய அறிவிப்புகள் | |
| Android notification settings | Other alerts | மற்ற அறிவிப்புகள் | |
| Android notification settings | Klarify stopped listening | Klarify கேட்பது நின்றால் | |
| Android notification settings | Connection | இணைப்பு | |
| Notification; `{1}` is what to do | Demo. `{1}` | டெமோ. `{1}` | |
| Notification, board lost or microphone fault | Klarify is not listening | Klarify கேட்கவில்லை | |
| Notification, board lost | Sounds at home will not reach you. Check Klarify's power and Wi-Fi. | வீட்டுச் சத்தங்கள் உங்களுக்குத் தெரியாது. மின்சாரம், Wi-Fi சரிபார்க்கவும். | |
| Ongoing notification | Not connected | இணைப்பு இல்லை | |
| Ongoing notification | Microphone problem | மைக் கோளாறு | |
| Message | Klarify is not connected | Klarify இணைக்கப்படவில்லை | |
| Message | Pair this phone with Klarify first (Settings) | முதலில் இந்த ஃபோனை Klarify உடன் இணைக்கவும் (அமைப்பு) | |
| Message | Klarify could not do that | Klarify-ஆல் அதைச் செய்ய முடியவில்லை | |
| Message | Could not reach Klarify. Check the Wi-Fi | Klarify-ஐ அடைய முடியவில்லை. Wi-Fi சரிபார்க்கவும் | |
| Message | Press the BOOT button on the board, then tap Pair within 2 minutes | கருவியின் BOOT பட்டனை அழுத்தி, 2 நிமிடங்களுக்குள் “இந்த ஃபோனை இணை” என்பதைத் தட்டவும் | |
| Message from the board | Turn this sound on first, in Sounds | முதலில் “சத்தங்கள்” பக்கத்தில் இந்தச் சத்தத்தை ஆன் செய்யவும் | |
| Updates, from the board | not checked yet | இன்னும் சோதிக்கவில்லை | |
| Updates, from the board | up to date | புதிய பதிப்பே உள்ளது | |
| Updates, from the board; `{1}` is an error number | could not reach GitHub (`{1}`) | GitHub-ஐ அடைய முடியவில்லை (`{1}`) | |
| Updates, from the board; `{1}` is a version | skipped `{1}` (it failed before) | `{1}` தவிர்க்கப்பட்டது (முன்பு தோல்வியடைந்தது) | |
| Updates, from the board; `{1}` is a version | `{1}` waiting for a quiet moment | `{1}` அமைதியான நேரத்துக்குக் காத்திருக்கிறது | |
| Updates, from the board; `{1}` is a version | installing `{1}` | `{1}` நிறுவப்படுகிறது | |
| Updates, from the board; `{1}` is a version | restarting into `{1}` | `{1}` பதிப்புடன் மீண்டும் தொடங்குகிறது | |
| Updates, from the board; the technical reason is shown only in English | update failed | அப்டேட் தோல்வியடைந்தது | |
| Updates, if the board sends wording the app does not know | unknown | தெரியவில்லை | |
