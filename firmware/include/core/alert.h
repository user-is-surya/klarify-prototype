// Alert engine. Short sounds: two windows in a row with the same label confirm an alert. Long sounds (water, rain):
// a counter goes up for each matching window and down for each other one, so a brief gap does not start it again.
#pragma once
#include <stdint.h>

#include "config.h"

enum Outcome { OUT_NONE = 0, OUT_ALERT = 1, OUT_MUTED = 2 };

struct AlertEvent {
  int cls;
  Level level;
  uint32_t ms;
};

class AlertEngine {
 public:
  static constexpr uint32_t kRefireMs = 4000;
  static constexpr uint32_t kSlowRefireMs = 600000;  // still running after 10 minutes: remind once more

  // Call once per classified window. On OUT_ALERT / OUT_MUTED, `ev` is filled in.
  Outcome update(int cls, uint32_t now_ms, AlertEvent& ev) {
    for (int c = 1; c < kNumClasses; c++) {
      if (kClassWindows[c] <= 2) continue;
      int need = fast_ ? kFastWindows : kClassWindows[c];
      if (c != cls) {
        if (count_[c] > 0 && --count_[c] == 0) fired_[c] = false;
        continue;
      }
      if (count_[c] < need) count_[c]++;
      if (count_[c] < need || (fired_[c] && now_ms - fired_ms_[c] < kSlowRefireMs)) continue;
      fired_[c] = true;
      fired_ms_[c] = now_ms;
      prev_ = streak_ = 0;
      ev.cls = c;
      ev.level = kClassLevel[c];
      ev.ms = now_ms;
      return muted_[c] ? OUT_MUTED : OUT_ALERT;
    }
    if (cls > 0 && cls < kNumClasses && kClassWindows[cls] > 2) cls = 0;  // handled above
    if (cls <= 0 || cls >= kNumClasses) {
      prev_ = 0;
      streak_ = 0;
      return OUT_NONE;
    }
    streak_ = (cls == prev_) ? streak_ + 1 : 1;
    prev_ = cls;
    if (streak_ < 2) return OUT_NONE;
    bool fresh = (cls != last_event_cls_) || (now_ms - last_event_ms_ >= kRefireMs);
    if (!fresh) return OUT_NONE;
    last_event_cls_ = cls;
    last_event_ms_ = now_ms;
    ev.cls = cls;
    ev.level = kClassLevel[cls];
    ev.ms = now_ms;
    return muted_[cls] ? OUT_MUTED : OUT_ALERT;
  }

  // Forget the running streak and last alert (mutes are kept). Called when the audio input stops.
  void reset() {
    prev_ = 0;
    streak_ = 0;
    last_event_cls_ = -1;
    last_event_ms_ = 0;
    for (int c = 0; c < kNumClasses; c++) { count_[c] = 0; fired_[c] = false; }
  }

  // Demo modes: long sounds alert after about 2 seconds.
  void set_fast(bool on) { fast_ = on; }

  void set_muted(int cls, bool m) {
    if (cls > 0 && cls < kNumClasses) muted_[cls] = m;
  }
  bool is_muted(int cls) const { return cls > 0 && cls < kNumClasses && muted_[cls]; }

 private:
  int prev_ = 0;
  int streak_ = 0;
  int last_event_cls_ = -1;
  uint32_t last_event_ms_ = 0;
  bool muted_[kNumClasses] = {false};
  bool fast_ = false;
  int count_[kNumClasses] = {0};
  bool fired_[kNumClasses] = {false};
  uint32_t fired_ms_[kNumClasses] = {0};
};
