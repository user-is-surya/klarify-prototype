// Wi-Fi details sent by Klarify-Setup.exe over USB: "name\0password". Pure C++, tested on a PC.
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <string>

constexpr uint8_t kFrameWifi = 0x03;

inline bool wifi_details_ok(size_t ssid_len, size_t pass_len) {
  return ssid_len >= 1 && ssid_len <= 32 && (pass_len == 0 || (pass_len >= 8 && pass_len <= 63));
}

inline bool parse_wifi_frame(const uint8_t* p, size_t n, std::string& ssid, std::string& pass) {
  size_t cut = 0;
  while (cut < n && p[cut]) cut++;
  if (cut == n) return false;
  ssid.assign((const char*)p, cut);
  pass.assign((const char*)p + cut + 1, n - cut - 1);
  return pass.find('\0') == std::string::npos && wifi_details_ok(ssid.size(), pass.size());
}
