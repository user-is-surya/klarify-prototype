// Signed update file: <app image> + 96-byte trailer.
//   0..7 "KLSIG1\0\0"   8..23 version, NUL padded   24..87 ECDSA P-256 signature r||s   88..95 zero
// The signature covers SHA-256(image || version field). Written by tools/ota_sign.py.
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

constexpr size_t kOtaTrailer = 96;
constexpr size_t kOtaVersionLen = 16;
inline const char kOtaMagic[8] = {'K', 'L', 'S', 'I', 'G', '1', 0, 0};

// <0, 0, >0 like strcmp, for "major.minor.patch" (missing parts are 0).
inline int version_cmp(const char* a, const char* b) {
  for (int i = 0; i < 3; i++) {
    char *ea, *eb;
    long x = strtol(a, &ea, 10), y = strtol(b, &eb, 10);
    if (x != y) return x < y ? -1 : 1;
    a = *ea == '.' ? ea + 1 : ea;
    b = *eb == '.' ? eb + 1 : eb;
  }
  return 0;
}

// Splits a byte stream into image bytes and the final 96-byte trailer, without knowing the length up front.
class TrailerSplitter {
 public:
  void reset() { n_ = 0; }
  // Calls sink(const uint8_t*, size_t) -> bool for image bytes. False if the sink failed.
  template <class F>
  bool feed(const uint8_t* d, size_t len, F sink) {
    size_t total = n_ + len;
    size_t release = total > kOtaTrailer ? total - kOtaTrailer : 0;
    size_t from_tail = release < n_ ? release : n_;
    if (from_tail && !sink(tail_, from_tail)) return false;
    memmove(tail_, tail_ + from_tail, n_ - from_tail);
    n_ -= from_tail;
    size_t from_new = release - from_tail;
    if (from_new && !sink(d, from_new)) return false;
    memcpy(tail_ + n_, d + from_new, len - from_new);
    n_ += len - from_new;
    return true;
  }
  bool has_trailer() const { return n_ == kOtaTrailer && memcmp(tail_, kOtaMagic, 8) == 0 && tail_[8 + kOtaVersionLen - 1] == 0; }
  const char* version() const { return (const char*)tail_ + 8; }
  const uint8_t* signature() const { return tail_ + 24; }

 private:
  uint8_t tail_[kOtaTrailer];
  size_t n_ = 0;
};
