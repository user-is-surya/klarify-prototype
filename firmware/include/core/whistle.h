// Cooker whistle counter. With a target set, each whistle is a soft (info) alert and reaching the target is urgent.
#pragma once
#include <stdint.h>

#include "pipeline.h"

class WhistleCounter {
 public:
  static constexpr int kWhistleClass = 1;
  static constexpr uint32_t kGapMs = 3000;            // quiet time that separates two whistles
  static constexpr uint32_t kSessionMs = 45 * 60000;  // a count older than this belongs to another meal

  void set_target(int n) { target_ = n < 0 ? 0 : (n > 20 ? 20 : n); count_ = 0; seen_ = false; }
  int target() const { return target_; }
  int count() const { return count_; }

  // Call for every classified window; may rewrite r.outcome / r.ev.level.
  void apply(WindowResult& r, uint32_t now_ms) {
    if (r.cls != kWhistleClass) return;
    if (seen_ && now_ms - last_ms_ >= kSessionMs) { count_ = 0; seen_ = false; }
    bool same_whistle = seen_ && counted_ && now_ms - last_ms_ < kGapMs;
    if (!same_whistle) counted_ = false;
    last_ms_ = now_ms;
    seen_ = true;
    if (r.outcome == OUT_NONE) return;
    if (same_whistle) {
      if (target_ > 0) r.outcome = OUT_NONE;  // still the whistle that was already counted
      return;
    }
    counted_ = true;
    count_++;
    if (target_ > 0) r.ev.level = count_ >= target_ ? LEVEL_URGENT : LEVEL_INFO;
  }

 private:
  int target_ = 0, count_ = 0;
  uint32_t last_ms_ = 0;
  bool seen_ = false, counted_ = false;
};
