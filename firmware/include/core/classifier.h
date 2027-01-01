// Wraps the generated forest (model.h). Silence is handled here: the model never saw it in training.
#pragma once
#include "config.h"
#include "model.h"

// features: kNumFeatures floats -> class index (0..kNumClasses-1), 0 = background.
// Anything the forest is unsure about counts as background: a false alarm costs trust.
inline int classify(const float* features, float* confidence = nullptr) {
  if (confidence) *confidence = 1.0f;
  if (features[4] == 0.0f) return 0;  // duty == 0 only happens for silence
  float conf = 0.0f;
  int c = model_predict(features, &conf);
  if (confidence) *confidence = conf;
  if (c < 0 || c >= kNumClasses || conf < kMinConfidence[c]) return 0;
  return c;
}
