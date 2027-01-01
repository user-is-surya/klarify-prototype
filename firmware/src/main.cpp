// Klarify ESP32 firmware v2. Detection logic lives in include/core/ (tested natively on a PC).
//   audio task : INMP441 mic (default), stored demo clip, or PCM frames from the laptop over USB serial
//   loop()     : web server, serial parser, LEDs, Wi-Fi upkeep, discovery broadcast
//   net task   : update checks on GitHub Releases, optional family alert through ntfy
#include <Arduino.h>
#include <ESPmDNS.h>
#include <HTTPClient.h>
#include <Preferences.h>
#include <WebServer.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <WiFiUdp.h>
#include <driver/i2s.h>
#include <esp_ota_ops.h>
#include <freertos/stream_buffer.h>

#include "clips.h"
#include "core/alert.h"
#include "core/config.h"
#include "core/led.h"
#include "core/mic_dsp.h"
#include "core/pipeline.h"
#include "core/protocol.h"
#include "core/state.h"
#include "core/whistle.h"
#include "core/wifi_frame.h"
#include "ota_update.h"
#include "portal.h"
#include "setup_page.h"

// ---- pins ------------------------------------------------------------------------------------
static constexpr int kPinSck = 26, kPinWs = 25, kPinSd = 33;
static constexpr int kPinBoard = 2, kPinRed = 18, kPinAmber = 19, kPinBlue = 21, kPinMotor = 22, kPinBoot = 0;

// ---- settings --------------------------------------------------------------------------------
static constexpr const char* kApSsid = "Klarify-Setup";
static constexpr const char* kApPass = "klarify123";
static constexpr const char* kOtaKey = "klarify";  // only guards against slips; signatures do the real work
static constexpr const char* kRelease = "https://github.com/user-is-surya/klarify-prototype/releases/latest/download/";
static constexpr uint32_t kPairWindowMs = 120000, kUpdateEveryMs = 15 * 60000, kFamilyAfterMs = 120000;
static constexpr uint32_t kHealthyByMs = 180000;
static constexpr float kMicGate = 120.0f;  // int16 RMS after gain; quieter than this is never an alert
static constexpr int kMaxNets = 3;
static constexpr uint32_t kUsbPairWindowMs = 15 * 60000;
static constexpr uint16_t kUdpPort = 4210, kRecordPort = 82;

enum Source { SRC_MIC = 0, SRC_CLIP = 1, SRC_USB = 2 };
static const char* const kSourceName[] = {"mic", "clip", "synthetic"};

// ---- shared state (guarded by `mtx`) ------------------------------------------------------------
static SemaphoreHandle_t mtx;
struct Lock {
  Lock() { xSemaphoreTake(mtx, portMAX_DELAY); }
  ~Lock() { xSemaphoreGive(mtx); }
};
static AlertEngine engine;
static Pipeline pipeline(engine);
static StateStore state;
static WhistleCounter whistles;
static Level led_level = LEVEL_NONE;
static uint32_t led_event_ms = 0;
static uint32_t last_usb_ms = 0;
static bool usb_seen = false;
static int clip_cls = 0;  // >0 while a demo clip is playing
static size_t clip_pos = 0;
static uint32_t last_alert_ms = 0;
static bool any_alert = false;

static volatile uint32_t windows_done = 0;
static volatile float mic_rms = 0;
static volatile bool mic_ok = false;
static volatile bool want_update_check = false;
static volatile bool updating = false;
static char update_note[64] = "not checked yet";

static Preferences prefs;
static String token, family_topic, dev_id;
static bool family_on = false;
static uint32_t pair_until = kPairWindowMs;
static uint32_t reboot_at = 0;
static WebServer server(80);
static WiFiServer rec_server(kRecordPort);
static WiFiUDP udp;
static StreamBufferHandle_t rec_buf;
static volatile bool recording = false;
static OtaWriter ota;

// ---- audio -----------------------------------------------------------------------------------
static void feed(const int16_t* s, size_t n, Source src) {
  uint32_t now = millis();
  WindowResult r;
  bool done;
  {
    Lock l;
    state.set_input(kSourceName[src]);
    state.on_pcm(now);
    done = pipeline.push_samples(s, n, now, r);
    if (done) {
      whistles.apply(r, now);
      state.on_window(r, now);
      if (r.outcome == OUT_ALERT) {
        led_level = r.ev.level;
        led_event_ms = last_alert_ms = now;
        any_alert = true;
      }
    }
  }
  if (done) {
    windows_done = windows_done + 1;
    const char* o = r.outcome == OUT_ALERT ? "alert" : (r.outcome == OUT_MUTED ? "muted" : "none");
    if (src == SRC_USB || r.cls) Serial.printf("CLS %s %s %lu\n", kClassNames[r.cls], o, (unsigned long)now);
  }
}

static int16_t mulaw_decode(uint8_t u) {
  u = ~u;
  int t = (((u & 0x0F) << 3) + 0x84) << ((u & 0x70) >> 4);
  return (int16_t)((u & 0x80) ? (0x84 - t) : (t - 0x84));
}

static void mic_begin() {
  i2s_config_t c = {};
  c.mode = (i2s_mode_t)(I2S_MODE_MASTER | I2S_MODE_RX);
  c.sample_rate = 16000;
  c.bits_per_sample = I2S_BITS_PER_SAMPLE_32BIT;
  c.channel_format = I2S_CHANNEL_FMT_RIGHT_LEFT;  // read both slots, so L/R may be wired either way
  c.communication_format = I2S_COMM_FORMAT_STAND_I2S;
  c.dma_buf_count = 8;
  c.dma_buf_len = 256;
  i2s_pin_config_t p = {};
  p.mck_io_num = I2S_PIN_NO_CHANGE;
  p.bck_io_num = kPinSck;
  p.ws_io_num = kPinWs;
  p.data_out_num = I2S_PIN_NO_CHANGE;
  p.data_in_num = kPinSd;
  if (i2s_driver_install(I2S_NUM_0, &c, 0, nullptr) != ESP_OK || i2s_set_pin(I2S_NUM_0, &p) != ESP_OK) {
    Serial.println("MIC driver failed");
    return;
  }
  gpio_set_pull_mode((gpio_num_t)kPinSd, GPIO_PULLDOWN_ONLY);  // an unplugged mic reads as zeros, not noise
}

static void audio_task(void*) {
  static int32_t raw[512];     // 256 stereo frames = 16 ms
  static int16_t block[kBlockSamples];
  static MicDsp dsp;
  size_t fill = 0;
  int slot = 0;
  double energy[2] = {0, 0}, block_acc = 0;
  uint32_t dead_blocks = 0, blocks = 0;
  Source prev = SRC_MIC;
  for (;;) {
    size_t got = 0;
    i2s_read(I2S_NUM_0, raw, sizeof(raw), &got, pdMS_TO_TICKS(200));
    if (!got) {
      mic_ok = false;
      vTaskDelay(pdMS_TO_TICKS(50));
      continue;
    }
    for (size_t i = 0; i < got / 8; i++) {
      energy[0] += fabs((double)raw[2 * i]);
      energy[1] += fabs((double)raw[2 * i + 1]);
      int16_t s;
      if (!dsp.push(raw[2 * i + slot], s)) continue;
      block_acc += (double)s * s;
      block[fill++] = s;
      if (fill < (size_t)kBlockSamples) continue;
      fill = 0;

      // 50 ms of mic audio is ready. Judge the mic, then pick which input feeds the detector.
      float rms = sqrt(block_acc / kBlockSamples);
      block_acc = 0;
      mic_rms = rms;
      dead_blocks = rms < 0.5f ? dead_blocks + 1 : 0;  // a live mic always has some self-noise
      mic_ok = dead_blocks < 20;
      if (++blocks % 20 == 0) {
        slot = energy[1] > energy[0] * 2 ? 1 : (energy[0] > energy[1] * 2 ? 0 : slot);
        energy[0] = energy[1] = 0;
      }
      if (recording) xStreamBufferSend(rec_buf, block, sizeof(block), 0);

      Source src = SRC_MIC;
      {
        Lock l;
        if (usb_seen && millis() - last_usb_ms < 2000) src = SRC_USB;
        else if (clip_cls) src = SRC_CLIP;
        if (src != prev) {
          if (src != SRC_USB) pipeline.reset();  // never mix two inputs in one window
          pipeline.set_gate(src == SRC_MIC ? kMicGate : 0);
          engine.set_fast(src != SRC_MIC);
          prev = src;
        }
        if (src == SRC_CLIP) {  // replace the mic block, keeping real-time pace
          const Clip& c = kClips[clip_cls];
          for (int k = 0; k < kBlockSamples; k++) block[k] = clip_pos < c.len ? mulaw_decode(c.data[clip_pos++]) : 0;
          if (clip_pos >= c.len) clip_cls = 0;
        }
      }
      if (src == SRC_USB || updating) continue;
      if (src == SRC_MIC && !mic_ok) continue;  // the portal then shows "not listening" instead of a false calm
      feed(block, kBlockSamples, src);
    }
  }
}

// ---- USB serial input (the laptop feeder and Klarify-Setup.exe) --------------------------------------
static void save_wifi(const String& ssid, const String& pass) {
  int at = kMaxNets - 1;  // replace the same name if present, otherwise drop the oldest
  for (int i = 0; i < kMaxNets; i++) if (prefs.getString(("s" + String(i)).c_str(), "") == ssid) at = min(at, i);
  for (int i = at; i > 0; i--) {
    prefs.putString(("s" + String(i)).c_str(), prefs.getString(("s" + String(i - 1)).c_str(), ""));
    prefs.putString(("p" + String(i)).c_str(), prefs.getString(("p" + String(i - 1)).c_str(), ""));
  }
  prefs.putString("s0", ssid);
  prefs.putString("p0", pass);
}

static void handle_frame(const Frame& f) {
  static int16_t samples[kHop];
  if (f.type == kFramePing) {
    Serial.print("PONG klarify-fw ");
    Serial.println(kFirmwareVersion);
    return;
  }
  if (f.type == kFrameWifi) {
    std::string ssid, pass;
    if (!parse_wifi_frame(f.payload, f.len, ssid, pass)) {
      Serial.println("WIFI rejected");
      return;
    }
    save_wifi(ssid.c_str(), pass.c_str());
    prefs.putBool("usbsetup", true);  // whoever holds the cable owns the board: allow time to install the app
    Serial.println("WIFI saved");
    reboot_at = millis() + 500;
    return;
  }
  if (f.type != kFramePcm || f.len < 2) return;
  size_t n = (f.len - 2) / 2;
  if (n > (size_t)kHop) n = kHop;
  for (size_t i = 0; i < n; i++) samples[i] = (int16_t)(f.payload[2 + 2 * i] | (f.payload[3 + 2 * i] << 8));
  {
    Lock l;
    if (!usb_seen || millis() - last_usb_ms >= 2000) {
      pipeline.reset();
      pipeline.set_gate(0);
      engine.set_fast(true);
    }
    usb_seen = true;
    last_usb_ms = millis();
  }
  feed(samples, n, SRC_USB);
}

static void serial_poll() {
  static FrameParser parser;
  static Frame frame;
  int budget = 2048;  // bytes per pass so the web server keeps getting CPU time
  while (budget-- > 0 && Serial.available()) {
    if (parser.feed((uint8_t)Serial.read(), frame)) {
      do { handle_frame(frame); } while (parser.drain(frame));
    }
  }
}

// ---- web API --------------------------------------------------------------------------------
static String json_safe(String s) {
  String o;
  for (char c : s) {
    if (c == '"' || c == '\\') o += '\\';
    if ((uint8_t)c >= 0x20) o += c;
  }
  return o;
}
static void ok() { server.send(200, "application/json", "{\"ok\":true}"); }
static void fail(int code, const char* why) {
  server.send(code, "application/json", String("{\"ok\":false,\"error\":\"") + why + "\"}");
}
static bool on_setup_hotspot() { return server.client().localIP() == WiFi.softAPIP(); }
static bool pairing_open() { return on_setup_hotspot() || (int32_t)(pair_until - millis()) > 0; }
// Header rather than a cookie, so another website cannot make a browser send it.
static bool authed() {
  if (server.header("X-Klarify-Token") == token) return true;
  fail(401, "Not paired. Press the BOOT button on the board, then pair again within 2 minutes");
  return false;
}

static void route_state() {
  static char json_buf[3072], extra[640];
  size_t n;
  {
    Lock l;
    snprintf(extra, sizeof(extra),
             "\"id\":\"%s\",\"version\":\"%s\",\"mic_ok\":%s,\"mic_level\":%d,\"acked_seq\":%lu,\"whistles\":%d,"
             "\"whistle_target\":%d,\"family\":%s,\"wifi\":\"%s\",\"rssi\":%d,\"update\":\"%s\",\"pairing\":%s",
             dev_id.c_str(), kFirmwareVersion, mic_ok ? "true" : "false", (int)mic_rms,
             (unsigned long)state.acked_seq(), whistles.count(), whistles.target(), family_on ? "true" : "false",
             json_safe(WiFi.SSID()).c_str(), (int)WiFi.RSSI(), update_note, pairing_open() ? "true" : "false");
    state.set_extra(extra);
    n = state.to_json(json_buf, sizeof(json_buf), millis());
  }
  server.sendHeader("Cache-Control", "no-store");
  server.send(200, "application/json", n ? json_buf : "{}");
}

static int class_arg() {
  String sound = server.arg("sound");
  for (int c = 1; c < kNumClasses; c++) if (sound == kClassNames[c]) return c;
  return 0;
}

static void route_mute() {
  if (!authed()) return;
  int c = class_arg();
  if (!c) return fail(400, "Unknown sound");
  bool on = server.arg("on") == "1";
  {
    Lock l;
    engine.set_muted(c, on);
    state.set_muted(c, on);
  }
  uint16_t mask = prefs.getUShort("mute16", kTrialMutes);
  prefs.putUShort("mute16", on ? mask | (1 << c) : mask & ~(1 << c));
  ok();
}

static void route_demo() {
  if (!authed()) return;
  int c = class_arg();
  if (!c) return fail(400, "Unknown sound");
  if (engine.is_muted(c)) return fail(409, "Turn this sound on first, in Sounds");
  Lock l;
  clip_cls = c;
  clip_pos = 0;
  ok();
}

static void route_config() {
  if (!authed()) return;
  if (server.hasArg("whistles")) {
    int n = server.arg("whistles").toInt();
    Lock l;
    whistles.set_target(n);
    prefs.putInt("whistles", whistles.target());
  }
  if (server.hasArg("topic")) {
    String t = server.arg("topic");
    for (char ch : t) if (!isalnum((unsigned char)ch) && ch != '-' && ch != '_') return fail(400, "Bad topic");
    Lock l;
    family_topic = t;
    prefs.putString("topic", t);
  }
  if (server.hasArg("family")) {
    Lock l;
    family_on = server.arg("family") == "1" && family_topic.length() >= 12;
    prefs.putBool("family", family_on);
  }
  ok();
}

static void route_pair() {
  if (!pairing_open()) return fail(403, "Press the BOOT button on the board, then try again within 2 minutes");
  server.send(200, "application/json", "{\"ok\":true,\"id\":\"" + dev_id + "\",\"token\":\"" + token + "\"}");
}

static void route_wifi() {
  if (!authed()) return;
  String ssid = server.arg("ssid"), pass = server.arg("pass");
  if (!wifi_details_ok(ssid.length(), pass.length())) return fail(400, "Check the Wi-Fi name and password");
  save_wifi(ssid, pass);
  ok();
  reboot_at = millis() + 1500;
}

static void route_networks() {
  int n = WiFi.scanNetworks();
  String j = "[";
  for (int i = 0; i < n && i < 20; i++) j += String(i ? "," : "") + "\"" + json_safe(WiFi.SSID(i)) + "\"";
  WiFi.scanDelete();
  server.send(200, "application/json", j + "]");
}

static bool upload_authorized = false;
static String upload_error;
static bool upload_ok = false;
static void ota_upload() {
  HTTPUpload& up = server.upload();
  if (up.status == UPLOAD_FILE_START) {
    upload_ok = false;
    upload_error = "";
    upload_authorized = server.arg("key") == kOtaKey;
    if (!upload_authorized) upload_error = "Wrong password";
    else if (updating) { upload_error = "Another update is running"; upload_authorized = false; }
    else { updating = true; if (!ota.begin()) upload_error = ota.error(); }
  } else if (up.status == UPLOAD_FILE_WRITE) {
    if (upload_authorized && !upload_error.length() && !ota.write(up.buf, up.currentSize)) upload_error = ota.error();
  } else if (up.status == UPLOAD_FILE_END) {
    if (upload_authorized && !upload_error.length()) {
      upload_ok = ota.finish(kFirmwareVersion);
      if (upload_ok) prefs.putString("trying", ota.version());
      else upload_error = ota.error();
    }
    if (upload_authorized) updating = false;
  } else if (up.status == UPLOAD_FILE_ABORTED) {
    if (upload_authorized) { ota.abort(); updating = false; }
    upload_error = "Upload interrupted";
  }
}
static void ota_done() {
  server.sendHeader("Connection", "close");
  if (upload_ok) {
    ok();
    reboot_at = millis() + 1000;
  } else {
    fail(upload_error == "Wrong password" ? 403 : 500, upload_error.length() ? upload_error.c_str() : "No file received");
  }
  upload_ok = upload_authorized = false;
}

static void web_begin() {
  static const char* headers[] = {"X-Klarify-Token"};
  server.collectHeaders(headers, 1);
  server.on("/", HTTP_GET, []() {
    if (on_setup_hotspot() && !prefs.getString("s0", "").length()) {
      server.sendHeader("Location", "/setup");
      server.send(302, "text/plain", "");
      return;
    }
    server.send_P(200, "text/html; charset=utf-8", PORTAL_HTML);
  });
  server.on("/setup", HTTP_GET, []() { server.send_P(200, "text/html; charset=utf-8", SETUP_HTML); });
  server.on("/update", HTTP_GET, []() { server.send_P(200, "text/html; charset=utf-8", UPDATE_HTML); });
  server.on("/update", HTTP_POST, ota_done, ota_upload);
  server.on("/api/state", HTTP_GET, route_state);
  server.on("/api/version", HTTP_GET, []() {
    server.sendHeader("Cache-Control", "no-store");
    server.send(200, "application/json", String("{\"version\":\"") + kFirmwareVersion + "\"}");
  });
  server.on("/api/pair", HTTP_POST, route_pair);
  server.on("/api/mute", HTTP_POST, route_mute);
  server.on("/api/demo", HTTP_POST, route_demo);
  server.on("/api/config", HTTP_POST, route_config);
  server.on("/api/wifi", HTTP_POST, route_wifi);
  server.on("/api/networks", HTTP_GET, route_networks);
  server.on("/api/ack", HTTP_POST, []() {
    if (!authed()) return;
    { Lock l; state.ack(); }
    ok();
  });
  server.on("/api/check-update", HTTP_POST, []() {
    if (!authed()) return;
    want_update_check = true;
    ok();
  });
  server.begin();
  rec_server.begin();
}

// Raw 8 kHz int16 mic audio for the laptop recorder. Runs only while a paired client is connected.
static void record_poll() {
  static WiFiClient client;
  static uint8_t buf[1600];
  if (!recording) {
    client = rec_server.available();
    if (!client) return;
    client.setTimeout(1);
    String t = client.readStringUntil('\n');
    t.trim();
    if (t != token) { client.stop(); return; }
    xStreamBufferReset(rec_buf);
    recording = true;
  }
  size_t n = xStreamBufferReceive(rec_buf, buf, sizeof(buf), 0);
  if (!client.connected() || (n && client.write(buf, n) != n)) {
    recording = false;
    client.stop();
  }
}

// ---- Wi-Fi ------------------------------------------------------------------------------------
static bool ap_on = false;
static void ap_set(bool on) {
  if (on == ap_on) return;
  ap_on = on;
  if (on) {
    WiFi.mode(WIFI_AP_STA);
    WiFi.softAP(kApSsid, kApPass, 6, 0, 4);
    Serial.println("WIFI setup hotspot on: join Klarify-Setup, open http://192.168.4.1");
  } else {
    WiFi.softAPdisconnect(true);
    WiFi.mode(WIFI_STA);
  }
}

static void wifi_poll() {
  static uint32_t next_try = 0, connected_at = 0, lost_at = 1;
  static int idx = 0;
  static bool was = false, mdns = false;
  uint32_t now = millis();
  bool up = WiFi.status() == WL_CONNECTED;
  if (up && !was) {
    connected_at = now;
    Serial.printf("WIFI connected %s http://%s\n", WiFi.SSID().c_str(), WiFi.localIP().toString().c_str());
    if (!mdns && MDNS.begin("klarify")) {
      MDNS.addService("klarify", "tcp", 80);
      mdns = true;
    }
  }
  if (!up && was) { lost_at = now; next_try = now; }
  was = up;
  if (up) {
    if (ap_on && now - connected_at > 60000 && !WiFi.softAPgetStationNum()) ap_set(false);
    return;
  }
  bool have = prefs.getString("s0", "").length() > 0;
  if (!have || now - lost_at > 30000) ap_set(true);
  // Connection attempts change the radio channel and would drop someone who is using the setup page.
  if (!have || (int32_t)(now - next_try) < 0 || (ap_on && WiFi.softAPgetStationNum())) return;
  String s;
  for (int i = 0; i < kMaxNets && !s.length(); i++) {
    s = prefs.getString(("s" + String(idx)).c_str(), "");
    if (s.length()) {
      String p = prefs.getString(("p" + String(idx)).c_str(), "");
      WiFi.begin(s.c_str(), p.length() ? p.c_str() : nullptr);
    }
    idx = (idx + 1) % kMaxNets;
  }
  next_try = now + 12000;
}

static void beacon_poll() {
  static uint32_t last = 0;
  if (millis() - last < 2000) return;
  last = millis();
  char m[128];
  auto send = [&](IPAddress ip, IPAddress to) {
    snprintf(m, sizeof(m), "{\"klarify\":\"%s\",\"ip\":\"%s\",\"version\":\"%s\"}", dev_id.c_str(), ip.toString().c_str(), kFirmwareVersion);
    if (udp.beginPacket(to, kUdpPort)) { udp.write((const uint8_t*)m, strlen(m)); udp.endPacket(); }
  };
  if (WiFi.status() == WL_CONNECTED) send(WiFi.localIP(), WiFi.broadcastIP());
  if (ap_on) send(WiFi.softAPIP(), IPAddress(192, 168, 4, 255));
}

// ---- background internet work ------------------------------------------------------------------
static bool quiet_for_update() {
  Lock l;
  return !any_alert || millis() - last_alert_ms > 300000;
}

static void note(const String& s) { Lock l; strlcpy(update_note, json_safe(s).c_str(), sizeof(update_note)); }

static void check_update() {
  // The signature, not TLS, decides whether an image is trusted, so certificates are not checked here.
  WiFiClientSecure tls;
  tls.setInsecure();
  HTTPClient http;
  http.setFollowRedirects(HTTPC_FORCE_FOLLOW_REDIRECTS);
  http.setTimeout(15000);
  http.begin(tls, String(kRelease) + "version.txt");
  int code = http.GET();
  String v = code == 200 ? http.getString() : "";
  http.end();
  v.trim();
  if (code == 404) return note("up to date");
  if (code != 200 || !v.length() || v.length() > 15) return note("could not reach GitHub (" + String(code) + ")");
  if (version_cmp(v.c_str(), kFirmwareVersion) <= 0) return note("up to date");
  if (v == prefs.getString("failed", "")) return note("skipped " + v + " (it failed before)");
  if (!quiet_for_update()) return note(v + " waiting for a quiet moment");

  if (updating) return;
  updating = true;
  note("installing " + v);
  http.begin(tls, String(kRelease) + "klarify-ota.bin");
  code = http.GET();
  bool good = code == 200 && ota.begin();
  if (good) {
    int left = http.getSize();
    WiFiClient* s = http.getStreamPtr();
    static uint8_t buf[2048];
    uint32_t last = millis();
    while (good && left != 0 && millis() - last < 20000) {
      size_t n = s->available();
      if (!n) {
        if (!http.connected()) break;
        delay(5);
        continue;
      }
      int r = s->readBytes(buf, min(min(n, sizeof(buf)), left > 0 ? (size_t)left : sizeof(buf)));
      last = millis();
      good = ota.write(buf, r);
      if (left > 0) left -= r;
    }
    if (left > 0) good = false;
    if (good) good = ota.finish(kFirmwareVersion);
    else ota.abort();
  }
  http.end();
  updating = false;
  if (!good) return note("update failed: " + (ota.error().length() ? ota.error() : String("download stopped")));
  prefs.putString("trying", ota.version());
  note("restarting into " + v);
  reboot_at = millis() + 1000;
}

static void send_family(const AlertEvent& ev, const String& topic) {
  WiFiClientSecure tls;
  tls.setInsecure();  // only the sound's name is sent
  HTTPClient http;
  http.setTimeout(10000);
  http.begin(tls, "https://ntfy.sh/" + topic);
  http.addHeader("Title", "Klarify: " + String(kClassLabels[ev.cls]));
  http.addHeader("Priority", "5");
  int code = http.POST(String(kClassLabels[ev.cls]) + " was heard and nobody has tapped Got it yet.");
  Serial.printf("FAMILY alert sent, HTTP %d\n", code);
  http.end();
}

static void net_task(void*) {
  uint32_t last_check = 0, family_seq = 0;
  bool checked = false;
  for (;;) {
    vTaskDelay(pdMS_TO_TICKS(1000));
    if (WiFi.status() != WL_CONNECTED) continue;
    bool send = false;
    AlertEvent ev;
    String topic;
    {
      Lock l;
      ev = state.last_alert();
      if (family_on && state.seq() > state.acked_seq() && state.seq() != family_seq && ev.level == LEVEL_URGENT &&
          millis() - ev.ms > kFamilyAfterMs) {
        send = true;
        family_seq = state.seq();
        topic = family_topic;
      }
    }
    if (send) send_family(ev, topic);
    if (want_update_check || (!checked && millis() > 60000) || (checked && millis() - last_check > kUpdateEveryMs)) {
      want_update_check = false;
      checked = true;
      last_check = millis();
      check_update();
    }
  }
}

// ---- new-version health check ---------------------------------------------------------------------
// Arduino would accept a new image at once; this hook makes it wait until health_poll() approves it.
extern "C" bool verifyRollbackLater() { return true; }

static void health_poll() {
  static bool settled = false;
  if (settled) return;
  esp_ota_img_states_t st;
  if (esp_ota_get_state_partition(esp_ota_get_running_partition(), &st) != ESP_OK || st != ESP_OTA_IMG_PENDING_VERIFY) {
    settled = true;
    return;
  }
  // A missing mic must not reject an update, so the audio path counts as healthy when the task is alive.
  bool net_ok = !prefs.getString("s0", "").length() || WiFi.status() == WL_CONNECTED;
  if (net_ok && millis() > 15000) {
    esp_ota_mark_app_valid_cancel_rollback();
    Serial.println("OTA new version accepted");
    settled = true;
  } else if (millis() > kHealthyByMs) {
    Serial.println("OTA new version could not rejoin Wi-Fi, restoring the old one");
    esp_ota_mark_app_invalid_rollback_and_reboot();
    settled = true;
  }
}

// ---- main ------------------------------------------------------------------------------------
static void lights_poll() {
  Level lv;
  uint32_t since;
  {
    Lock l;
    lv = led_level;
    since = millis() - led_event_ms;
  }
  bool on = led_state(lv, since);
  digitalWrite(kPinBoard, on);
  digitalWrite(kPinRed, on && lv == LEVEL_URGENT);
  digitalWrite(kPinAmber, on && lv == LEVEL_IMPORTANT);
  digitalWrite(kPinBlue, on && lv == LEVEL_INFO);
  // Urgent LEDs flicker too fast to feel, so the motor gets its own long pulses.
  digitalWrite(kPinMotor, lv == LEVEL_URGENT ? since < 5000 && since % 1000 < 700 : on);
}

void setup() {
  for (int p : {kPinBoard, kPinRed, kPinAmber, kPinBlue, kPinMotor}) {
    pinMode(p, OUTPUT);
    digitalWrite(p, LOW);
  }
  pinMode(kPinBoot, INPUT_PULLUP);
  Serial.setRxBufferSize(8192);
  Serial.begin(921600);
  mtx = xSemaphoreCreateMutex();
  rec_buf = xStreamBufferCreate(8000, 1);

  prefs.begin("klarify", false);
  char id[9];
  snprintf(id, sizeof(id), "%08lx", (unsigned long)(ESP.getEfuseMac() >> 16));
  dev_id = id;
  WiFi.persistent(false);
  WiFi.mode(WIFI_STA);  // the radio must be on before esp_random() is truly random
  token = prefs.getString("token", "");
  if (token.length() != 32) {
    token = "";
    for (int i = 0; i < 4; i++) {
      char h[9];
      snprintf(h, sizeof(h), "%08lx", (unsigned long)esp_random());
      token += h;
    }
    prefs.putString("token", token);
  }
  String trying = prefs.getString("trying", "");
  if (trying.length()) {
    if (trying != kFirmwareVersion) prefs.putString("failed", trying);  // we are back on the old version
    prefs.remove("trying");
  }
  uint16_t mask = prefs.getUShort("mute16", kTrialMutes);
  for (int c = 1; c < kNumClasses; c++) {
    engine.set_muted(c, mask & (1 << c));
    state.set_muted(c, mask & (1 << c));
  }
  whistles.set_target(prefs.getInt("whistles", 0));
  family_topic = prefs.getString("topic", "");
  family_on = prefs.getBool("family", false);

  if (prefs.getBool("usbsetup", false)) {
    prefs.remove("usbsetup");
    pair_until = millis() + kUsbPairWindowMs;
  }

  WiFi.onEvent([](WiFiEvent_t, WiFiEventInfo_t i) { Serial.printf("WIFI failed %d\n", (int)i.wifi_sta_disconnected.reason); },
               ARDUINO_EVENT_WIFI_STA_DISCONNECTED);  // Klarify-Setup.exe turns the number into advice
  WiFi.setHostname("klarify");
  WiFi.setSleep(false);
  udp.begin(kUdpPort);
  web_begin();
  mic_begin();
  pipeline.set_gate(kMicGate);
  xTaskCreatePinnedToCore(audio_task, "audio", 8192, nullptr, 2, nullptr, 1);
  xTaskCreatePinnedToCore(net_task, "net", 12288, nullptr, 1, nullptr, 0);
  Serial.printf("KLARIFY %s id %s\n", kFirmwareVersion, dev_id.c_str());
}

void loop() {
  serial_poll();
  server.handleClient();
  wifi_poll();
  beacon_poll();
  record_poll();
  lights_poll();
  health_poll();
  if (digitalRead(kPinBoot) == LOW) pair_until = millis() + kPairWindowMs;
  static uint32_t last_mic = 0;
  if (millis() - last_mic > 2000 && !(usb_seen && millis() - last_usb_ms < 5000)) {
    last_mic = millis();
    Serial.printf("MIC %s level %d heap %u\n", mic_ok ? "ok" : "NOT FOUND", (int)mic_rms, ESP.getFreeHeap());
  }
  if (reboot_at && (int32_t)(millis() - reboot_at) >= 0) ESP.restart();
  delay(1);
}
