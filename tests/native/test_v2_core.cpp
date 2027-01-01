// v2 core: whistle counter, signed-update trailer, version order, mic filter, input gate, state extras, demo clips.
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <iterator>
#include <string>
#include <vector>

#include "clips.h"
#include "core/wifi_frame.h"
#include "core/mic_dsp.h"
#include "core/ota_format.h"
#include "core/pipeline.h"
#include "core/state.h"
#include "core/whistle.h"

static const double M_PI_ = 3.14159265358979;
static int fails = 0;
#define CHECK(c, name) do { if (!(c)) { printf("FAIL %s\n", name); fails++; } } while (0)

static WindowResult win(int cls, Outcome o) {
  WindowResult r = {};
  r.cls = cls; r.outcome = o; r.ev.cls = cls; r.ev.level = kClassLevel[cls];
  return r;
}

static void whistle() {
  WhistleCounter w;
  w.set_target(2);
  uint32_t t = 1000;
  auto r = win(1, OUT_NONE); w.apply(r, t);
  r = win(1, OUT_ALERT); w.apply(r, t += 500);
  CHECK(w.count() == 1 && r.ev.level == LEVEL_INFO && r.outcome == OUT_ALERT, "first_whistle_is_soft");
  for (int i = 0; i < 8; i++) { r = win(1, OUT_NONE); w.apply(r, t += 500); }
  r = win(1, OUT_ALERT); w.apply(r, t += 500);
  CHECK(w.count() == 1 && r.outcome == OUT_NONE, "long_whistle_counts_once");
  r = win(1, OUT_NONE); w.apply(r, t += 6000);
  r = win(1, OUT_ALERT); w.apply(r, t += 500);
  CHECK(w.count() == 2 && r.ev.level == LEVEL_URGENT, "target_is_urgent");
  r = win(2, OUT_ALERT); w.apply(r, t += 500);
  CHECK(r.ev.level == LEVEL_INFO && w.count() == 2, "other_sounds_untouched");
  w.set_target(0);
  r = win(1, OUT_ALERT); w.apply(r, t += 9000);
  CHECK(r.ev.level == LEVEL_URGENT, "no_target_keeps_urgent");
}

static void ota(const char* path) {
  {
    std::string n, w;
    const uint8_t good[] = "Home\0secret12", open_net[] = "Cafe\0", no_cut[] = "Home", short_pw[] = "Home\0abc";
    CHECK(parse_wifi_frame(good, sizeof(good) - 1, n, w) && n == "Home" && w == "secret12" &&
          parse_wifi_frame(open_net, sizeof(open_net) - 1, n, w) && n == "Cafe" && w.empty() &&
          !parse_wifi_frame(no_cut, sizeof(no_cut) - 1, n, w) && !parse_wifi_frame(short_pw, sizeof(short_pw) - 1, n, w), "wifi_frame");
  }
  CHECK(version_cmp("2.0.0", "1.2") > 0 && version_cmp("2.0.1", "2.0.1") == 0 && version_cmp("2.9.0", "2.10.0") < 0 &&
        version_cmp("2", "2.0.0") == 0, "version_order");
  std::ifstream f(path, std::ios::binary);
  std::string s((std::istreambuf_iterator<char>(f)), {});
  for (size_t chunk : {1ul, 7ul, 95ul, 96ul, 97ul, 1436ul, 100000ul}) {
    TrailerSplitter sp;
    std::string img;
    for (size_t i = 0; i < s.size(); i += chunk)
      sp.feed((const uint8_t*)s.data() + i, std::min(chunk, s.size() - i), [&](const uint8_t* p, size_t n) { img.append((const char*)p, n); return true; });
    CHECK(img == s.substr(0, s.size() - 96), "image_bytes_exact");
    CHECK(sp.has_trailer() && !strcmp(sp.version(), "9.8.7") && !memcmp(sp.signature(), s.data() + s.size() - 72, 64), "trailer");
  }
  TrailerSplitter sp;
  sp.feed((const uint8_t*)s.data(), 500, [](const uint8_t*, size_t) { return true; });
  CHECK(!sp.has_trailer(), "unsigned_file_rejected");
}

static double mic_gain(double hz) {  // output RMS / (input RMS * 8)
  MicDsp d;
  double acc = 0; int n = 0; int16_t o;
  for (int i = 0; i < 16000; i++)
    if (d.push((int32_t)((0.05 * sin(2 * M_PI_ * hz * i / 16000) + 0.1) * 2147483647.0), o) && i > 8000) { acc += (double)o * o; n++; }
  return sqrt(acc / n) / (0.05 / sqrt(2) * 8 * 32768);
}

static int16_t mulaw(uint8_t u) {
  u = ~u;
  int t = (((u & 0x0F) << 3) + 0x84) << ((u & 0x70) >> 4);
  return (int16_t)((u & 0x80) ? (0x84 - t) : (t - 0x84));
}

static void long_sounds() {
  const int W = 7;
  AlertEngine e;
  AlertEvent ev;
  int alerts = 0, first = -1;
  for (int i = 0; i < 30; i++) alerts += e.update(W, i * 500, ev) == OUT_ALERT;  // 15 s of tap
  for (int i = 30; i < 70; i++) alerts += e.update(0, i * 500, ev) == OUT_ALERT;
  CHECK(alerts == 0, "short_tap_use_is_silent");
  for (int i = 0; i < 200; i++)  // left running, every 8th window misheard
    if (e.update(i % 8 == 7 ? 0 : W, 100000 + i * 500, ev) == OUT_ALERT) { alerts++; if (first < 0) first = i; }
  CHECK(alerts == 1 && first >= 40 && first < 65 && ev.level == LEVEL_IMPORTANT, "running_water_alerts_once");
  e.reset();
  alerts = 0;
  for (int i = 0; i < 20; i++) alerts += e.update(i % 2 ? 2 : W, 900000 + i * 500, ev) == OUT_ALERT;
  CHECK(alerts == 0, "alternating_labels_are_silent");
  e.reset();
  e.set_fast(true);
  for (int i = 0; i < 4; i++) alerts += e.update(W, 950000 + i * 500, ev) == OUT_ALERT;
  CHECK(alerts == 1, "demo_mode_is_quick");
}

int main(int, char** argv) {
  whistle();
  long_sounds();
  ota(argv[1]);
  CHECK(fabs(mic_gain(1000) - 1) < 0.05 && fabs(mic_gain(3000) - 1) < 0.1, "mic_passband_and_dc_removed");
  CHECK(mic_gain(6000) < 0.05, "mic_no_aliasing");

  for (int c = 1; c < kNumClasses; c++) {  // each demo clip must raise its own alert and no other
    AlertEngine e;
    e.set_fast(true);
    static Pipeline* p; p = new Pipeline(e);
    bool right = false, wrong = false;
    for (size_t i = 0; i + 400 <= kClips[c].len; i += 400) {
      int16_t b[400];
      for (int k = 0; k < 400; k++) b[k] = mulaw(kClips[c].data[i + k]);
      WindowResult r;
      if (p->push_samples(b, 400, (uint32_t)(i / 8 + 50), r) && r.outcome == OUT_ALERT) (r.cls == c ? right : wrong) = true;
    }
    delete p;
    printf("clip %s right=%d wrong=%d\n", kClassNames[c], right, wrong);
    CHECK(right && !wrong, kClassNames[c]);
  }

  AlertEngine e;
  static Pipeline p(e);
  p.set_gate(120);
  std::vector<int16_t> quiet(8000);
  for (int i = 0; i < 8000; i++) quiet[i] = (int16_t)(60 * sin(2 * M_PI_ * 3000 * i / 8000));
  WindowResult r;
  CHECK(p.push_samples(quiet.data(), 8000, 1000, r) && r.cls == 0, "quiet_input_is_background");

  StateStore st;
  st.set_input("mic");
  st.set_extra("\"a\":1");
  st.on_window(win(4, OUT_ALERT), 0);
  CHECK(st.seq() == 1 && st.acked_seq() == 0, "unacked");
  st.ack();
  char j[2304];
  st.to_json(j, sizeof j, 10);
  CHECK(st.acked_seq() == 1 && strstr(j, "\"input\":\"mic\"") && strstr(j, "],\"a\":1}"), "ack_and_extra_json");
  printf(fails ? "FAILED\n" : "OK\n");
  return fails != 0;
}
