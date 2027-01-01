// INMP441 sample conditioning: 16 kHz 32-bit in -> DC removal, low-pass, decimate by 2, gain -> 8 kHz int16 out.
#pragma once
#include <math.h>
#include <stddef.h>
#include <stdint.h>

class MicDsp {
 public:
  static constexpr int kTaps = 31;

  MicDsp() {  // windowed-sinc low-pass at 3.6 kHz for a 16 kHz input
    const double fc = 3600.0 / 16000.0, pi = 3.14159265358979;
    double sum = 0;
    for (int i = 0; i < kTaps; i++) {
      double m = i - (kTaps - 1) / 2.0;
      double s = m == 0 ? 2 * fc : sin(2 * pi * fc * m) / (pi * m);
      h_[i] = (float)(s * (0.54 - 0.46 * cos(2 * pi * i / (kTaps - 1))));
      sum += h_[i];
    }
    for (int i = 0; i < kTaps; i++) h_[i] = (float)(h_[i] / sum);
  }

  // Returns true when an output sample is ready.
  bool push(int32_t raw, int16_t& out) {
    float x = (float)raw / 2147483648.0f;
    float y = x - px_ + 0.98f * py_;  // high-pass, about 50 Hz
    px_ = x;
    py_ = y;
    z_[pos_] = y;
    pos_ = (pos_ + 1) % kTaps;
    odd_ = !odd_;
    if (odd_) return false;
    float acc = 0;
    for (int i = 0; i < kTaps; i++) acc += h_[i] * z_[(pos_ + i) % kTaps];  // symmetric filter
    acc *= kGain * 32768.0f;
    out = (int16_t)(acc > 32767.0f ? 32767.0f : (acc < -32768.0f ? -32768.0f : acc));
    return true;
  }

 private:
  static constexpr float kGain = 8.0f;  // the mic is quiet: 94 dB SPL is only -26 dBFS
  float h_[kTaps], z_[kTaps] = {0};
  float px_ = 0, py_ = 0;
  int pos_ = 0;
  bool odd_ = false;
};
