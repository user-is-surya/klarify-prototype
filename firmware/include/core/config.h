// Shared constants for the Klarify core (portable C++, no Arduino includes).
#pragma once
#include <stddef.h>
#include <stdint.h>

constexpr int kSampleRate = 8000;
constexpr int kWindow = 8000;     // 1 s
constexpr int kHop = 4000;        // 0.5 s
constexpr int kFrame = 512;
constexpr int kFrameStep = 256;
constexpr int kNumFrames = (kWindow - kFrame) / kFrameStep + 1;  // 30
constexpr int kNumBins = 255;     // bins k = 1..255
constexpr int kNumBands = 16;
constexpr int kNumMod = kNumBands / 2;  // pairs of bands whose change over time is measured
constexpr int kNumFeatures = 10 + kNumBands + 2 * kNumMod;
// Band edges (FFT bins, upper edge exclusive), identical to tools/features.py BAND_EDGES.
constexpr int kBandEdges[kNumBands + 1] = {1, 4, 7, 11, 16, 22, 29, 37, 47, 59, 74, 93, 117, 146, 180, 216, 256};
constexpr int kNumClasses = 9;
constexpr int kBlockSamples = 400;  // 50 ms per serial block
inline const char* const kFirmwareVersion = "2.0.0";  // shown on the portal; bump with every release
constexpr uint32_t kInputGapMs = 1000;  // no audio for longer than this = input stopped: drop stale state

enum Level { LEVEL_NONE = 0, LEVEL_INFO = 1, LEVEL_IMPORTANT = 2, LEVEL_URGENT = 3 };

// Class order is identical to tools/sounds.py SOUNDS.
inline const char* const kClassNames[kNumClasses] = {
    "background", "cooker_whistle", "doorbell", "baby_cry", "smoke_alarm", "microwave_beep",
    "door_knock", "water_running", "rain"};
inline const char* const kClassLabels[kNumClasses] = {
    "Background", "Cooker whistle", "Doorbell", "Baby crying", "Smoke alarm", "Microwave beep",
    "Door knock", "Water running", "Rain"};
inline const Level kClassLevel[kNumClasses] = {
    LEVEL_NONE, LEVEL_URGENT, LEVEL_INFO, LEVEL_IMPORTANT, LEVEL_URGENT, LEVEL_INFO,
    LEVEL_INFO, LEVEL_IMPORTANT, LEVEL_INFO};

// Half-second windows needed before an alert. Running water only matters if it was left on (about 20 s), and a
// passing hiss is not rain. kFastWindows replaces the long waits in demo modes.
inline const int kClassWindows[kNumClasses] = {0, 2, 2, 2, 2, 2, 2, 40, 12};
constexpr int kFastWindows = 4;
// Sounds that start switched off because they still miss too many real recordings: door_knock, water_running, rain.
constexpr uint16_t kTrialMutes = (1 << 6) | (1 << 7) | (1 << 8);

inline const char* level_name(Level l) {
  switch (l) {
    case LEVEL_URGENT: return "urgent";
    case LEVEL_IMPORTANT: return "important";
    case LEVEL_INFO: return "info";
    default: return "none";
  }
}
