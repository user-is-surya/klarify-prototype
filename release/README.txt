KLARIFY v2 - MANUAL SETUP
=========================
EASIER: download Klarify-Setup.exe instead, double-click it and choose 1. It does steps 1 and 2 for you.
Use this folder only if that program does not work on your laptop.

You need: a Windows laptop, the ESP32, a USB DATA cable, 2.4 GHz Wi-Fi, an Android phone.
The microphone can be added later. Everything except real listening works without it.

1. INSTALL ON THE BOARD (once, over USB)
   - Unzip this folder. Plug in the ESP32. Double-click flash.bat and wait for "Done".
   - If it says no port was found: try another cable, then install the CP210x or CH340 USB driver.
   - If it stops at "Connecting...", hold the BOOT button on the board until it continues.
   After this, updates arrive over Wi-Fi. You should not need the cable again.

2. CONNECT IT TO WI-FI
   - On your phone, join the Wi-Fi "Klarify-Setup". Password: klarify123
   - If the phone says there is no internet, stay connected.
   - Open http://192.168.4.1 in the browser. Choose your Wi-Fi, type its password, tap Connect.
   - Put your phone back on your normal Wi-Fi.
   - If Klarify-Setup comes back after about a minute, the password was wrong. Do this step again.

3. INSTALL THE APP
   - Copy Klarify.apk to the phone and open it. Allow installing from this source.
   - Allow notifications. In Settings, tap "Keep Klarify running".
   - Press the BOOT button on the board once, then tap Pair in the app's Settings.

SOUNDS
   On from the start: cooker whistle, calling bell, baby crying, smoke alarm, microwave.
   Trial, switched off until you turn them on in the app's Sounds tab: door knock, water running, rain.
   They still miss many real sounds. Water alerts after about 20 seconds of flow, rain after about 6.
   Tamil: Settings > Language.

4. TRY IT
   - Settings > Demo: tap a sound. The phone should buzz within a few seconds.
   - Watch: in the watch's own phone app, turn on notifications for Klarify.

5. ADD THE MICROPHONE (INMP441)     UNPLUG USB FIRST
      VDD -> 3V3   (NEVER 5V or VIN, it destroys the microphone)
      GND -> GND        L/R -> GND
      SCK -> GPIO26 (D26)
      WS  -> GPIO25 (D25)
      SD  -> GPIO33 (D33)
   Optional: red LED GPIO18, amber GPIO19, blue GPIO21, each through a 220 ohm resistor to GND.
   Plug in again. The app should say "Listening". "Cannot hear" means a loose or swapped wire.

UPDATES
   The board checks for updates a minute after it starts and every 15 minutes. "Check now" in the app does it at once.
   A bad update is undone by the board itself within about 3 minutes. Leave it plugged in.

IF THE MICROPHONE FAILS ON DEMO DAY
   a) App > Settings > Demo plays stored sounds through the board's real detector.
   b) Or plug the board into the laptop, run klarify-feeder.exe and press 1 to 8.
   c) With no board at all, the same Demo buttons show the alerts on the phone.
   The app marks all of these as "Demo".

Klarify is a student prototype. Do not rely on it as your only smoke alarm.
