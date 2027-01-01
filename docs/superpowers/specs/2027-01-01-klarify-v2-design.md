# Klarify v2: a working product

Status: awaiting approval. Builds on the v1.2 prototype (`2026-11-20-klarify-prototype-design.md`).

Items marked **(call)** were chosen by the builder, not by the team. Everything else came from the conversation or the Review 1 documents.

## Why

People with hearing loss miss household sounds that matter. Klarify hears them and turns them into alerts that can be seen and felt. v1.2 proved the idea with computer-generated audio sent over USB. v2 has to hear a real room through a real microphone, alert an Android phone and a watch, and be updated without anyone touching the board.

## Goals

1. Detect real sounds with the INMP441 microphone.
2. An Android app that alerts the phone, and the watch through mirrored notifications.
3. Updates sent from the laptop, both on the same Wi-Fi and to a board at a friend's house.
4. A demo that still works if the mic, laptop, Wi-Fi or board fails.
5. A much better UI, directed by the team's prompts.
6. Something to see at every milestone.

**Not in v2:** iPhone app, a separate watch app, cloud accounts, several rooms at once, battery and enclosure. The presentation and report follow as separate work.

**This fails if:** simulated input is passed off as real detection, the app stays quiet while the board is offline, audio leaves the home network, or a bad update leaves the friend's board dead.

## Approaches considered

| Approach | For | Against |
|---|---|---|
| **A. Android app talking directly to the board (picked)** | Own alerts and vibration patterns, watch actions, works without internet | Android only |
| B. Page on the board, alerts through ntfy | Any phone, less to build | Alerts need internet and look like another app's |
| C. Cloud service between board and app | Works away from home | Needs hosting and accounts, fails on bad internet |

The team picked A. ntfy is kept only for family alerts.

## How it fits together

```
INMP441 mic ─┐
stored clips ─┼─> ESP32: classify > confirm > alert ──Wi-Fi──> Android app ──> watch
laptop USB ──┘        │            │                            (Got it, mute, teach)
                LEDs, vibration    └──internet──> ntfy (family alert, optional)
                      ▲
   updates: laptop on same Wi-Fi, or GitHub Releases
```

## Board

### Wiring (call)

| Part | Pin | ESP32 |
|---|---|---|
| INMP441 | VDD / GND | 3V3 / GND (never 5V) |
| INMP441 | L/R | GND |
| INMP441 | SCK / WS / SD | GPIO26 / GPIO25 / GPIO33 |
| LEDs, 220 ohm each (optional) | red / amber / blue | GPIO18 / 19 / 21 |
| Vibration motor (optional) | through a transistor and diode | GPIO22 |

The built-in LED on GPIO2 keeps working, so only the mic is required.

### Audio

- Sample the mic at 16 kHz, low-pass filter, and reduce to the 8 kHz the existing pipeline expects **(call)**. The mic's clock would be at its lower limit at 8 kHz.
- Audio runs in its own task so Wi-Fi and updates cannot interrupt it.
- There is one active input: `mic`, `clip` or `usb`. It is reported in every state message. The mic is the default.
- Mic self-test: detects a missing, stuck or silent mic, then asks for a clap. A mic fault also raises an app warning during normal use.

### Wi-Fi and pairing

- With no saved Wi-Fi, the board opens a password-protected `Klarify-Setup` hotspot. The app or the board's web page sends it the home Wi-Fi details, which are stored on the board only.
- If saved Wi-Fi is unavailable, the setup hotspot returns while the board keeps retrying.
- The app finds the board through mDNS, then a UDP broadcast, then a typed IP address. The broadcast covers phone hotspots, where mDNS is unreliable.
- Changing anything on the board needs a token. The app gets one during setup, or within two minutes of power-up or a BOOT button press **(call)**.
- The board pushes JSON lines to the app over TCP, with a heartbeat every 5 seconds **(call)**.
- The existing web page stays as a basic status, setup and update page.

### Updates

- **Same Wi-Fi:** one laptop command finds the board, sends the update and confirms the new version.
- **Anywhere:** the board checks the public GitHub repository's releases at start-up, every 15 minutes, and when asked from the app.
- Every image is signed on the laptop. The board installs only a correctly signed, newer version. The private key never enters git.
- Updates wait until no alert has occurred for 5 minutes.
- A new version must run its audio task and rejoin Wi-Fi before it is accepted. Otherwise the board restores the old version and skips the failed one.
- The first v2 install is over USB. Publishing a release always needs the team's go-ahead.

## Sounds and model

- v2 sounds: cooker whistle, doorbell, baby cry, smoke alarm, microwave beep, and tank overflow (important level). Background covers TV, talking, fans and ordinary tap use.
- A laptop recorder captures labelled clips through the board's own mic over local Wi-Fi. It runs only when started by hand. Phone recordings and public datasets fill gaps, with licences noted.
- The current decision tree was trained only on generated sounds. Retrain on real ones and compare it with a small random forest **(call)**. Choose on recordings from sessions kept out of training, and add a confidence threshold.
- Review 1 named Edge Impulse. v2 keeps the project's own training code because it already runs and is tested **(call)**. The report must say so.
- Tank overflow is the riskiest sound because it resembles a tap. If it fails testing, it ships switched off and is reported honestly.

## App

Kotlin and Jetpack Compose, Android 8 and later **(call)**. Colours, type and spacing live in one theme so UI prompts can restyle the app without touching its logic.

| Screen | Shows |
|---|---|
| Home | Listening, alerting or offline; the current alert; "Got it" |
| History | Past alerts, and "Wrong sound" on each |
| Sounds | Mute, whistle counter, teach a sound |
| Settings | Board and Wi-Fi, sleep mode, family alert, updates, mic test, demo |

- A foreground service holds the connection, so alerts arrive with the screen off. Setup asks for notification permission and a battery exemption.
- Each level has its own notification channel and vibration: long repeating, two firm, one soft. Level is always shown in words and shape as well as colour.
- The watch receives mirrored notifications. "Got it" appears where the watch supports actions. The watch may use its own vibration pattern.

## Features

| Feature | Behaviour |
|---|---|
| Got it | Urgent alerts repeat every 30 seconds until acknowledged, for up to 10 minutes |
| Family alert | Off by default. After 2 minutes without "Got it", the board sends the sound's name to a private ntfy topic. Needs internet |
| Offline warning | The app alerts after 20 seconds without a heartbeat, and again when the board returns |
| Whistle counter | Set a number. Each whistle is a soft alert; reaching the number is urgent |
| Sleep mode | On a schedule, only urgent alerts reach the phone. Others go to History |
| Teach a sound | Record it five times through the board. Up to three sounds, matched by similarity and stored on the board |
| Wrong sound | Saves that alert's short clip on the phone. It leaves only if the user exports it |

Timings are **(call)** and kept as settings in code.

## Fallback demo

| If this fails | Use | What is real |
|---|---|---|
| Nothing | Mic | Everything |
| Mic | Tap a sound in the app; the board plays a stored clip into its classifier | Classification, alerts, app, watch |
| Mic, and clips are not enough | Laptop feeder over USB, as in v1.2 | Same |
| Board | The app simulates alerts | App and watch only |

All but the first show a "Demo" label in the app. For bad venue Wi-Fi, the board joins a phone hotspot saved beforehand.

## Order of work

Each milestone ends with something to see: screenshots, a clickable preview or a short run.

1. **Board foundation:** mic, Wi-Fi, both update routes, stored clips, recorder. First, so that the one USB flash already contains updates.
2. **App:** connection, alerts, history, offline warning, demo mode. Shown in an Android emulator against a simulated board.
3. **Features:** the rest of the table above.
4. **UI:** restyle from the team's prompts.
5. **Real sounds:** record, retrain and test, once mic and board are together.

Hardware can overtake this order: when the parts are together, mic bring-up and recording come first.

## Testing

- Existing tests keep passing. New board logic is tested natively on the PC; the app is tested against a simulated board.
- Update tests cover a wrong signature, an older version, an interrupted download and a version that fails to start. The last needs a real board.
- On real hardware, measure what Review 1 promised: detection rate for urgent sounds, false alerts per day, and delay from sound to buzz. Target under 3 seconds to the phone **(call)**.
- No real-world accuracy figure is claimed until it has been measured.

## Left to the builder

File layout, message field names, filter design, model size, similarity threshold and the placeholder visual style used before the UI prompts arrive.
