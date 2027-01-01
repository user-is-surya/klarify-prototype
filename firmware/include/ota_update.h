// Writes a signed update to the spare app slot. Nothing boots unless the signature and version check out.
#pragma once
#include <Arduino.h>
#include <Update.h>
#include <mbedtls/ecdsa.h>
#include <mbedtls/sha256.h>

#include "core/ota_format.h"
#include "ota_pubkey.h"

class OtaWriter {
 public:
  bool begin() {
    err_ = "";
    split_.reset();
    mbedtls_sha256_init(&sha_);
    mbedtls_sha256_starts_ret(&sha_, 0);
    if (Update.isRunning()) Update.abort();
    return Update.begin(UPDATE_SIZE_UNKNOWN) || fail(Update.errorString());
  }
  bool write(const uint8_t* d, size_t n) {
    bool ok = split_.feed(d, n, [this](const uint8_t* p, size_t k) {
      mbedtls_sha256_update_ret(&sha_, p, k);
      return Update.write(const_cast<uint8_t*>(p), k) == k;
    });
    if (!ok) { fail(Update.errorString()); Update.abort(); }
    return ok;
  }
  bool finish(const char* running_version) {
    if (!split_.has_trailer()) return reject("That file is not a signed Klarify update");
    mbedtls_sha256_update_ret(&sha_, (const uint8_t*)split_.version(), kOtaVersionLen);
    uint8_t hash[32];
    mbedtls_sha256_finish_ret(&sha_, hash);
    if (!signature_ok(hash)) return reject("The update's signature is wrong");
    if (version_cmp(split_.version(), running_version) <= 0) return reject("The board already has this version or a newer one");
    return Update.end(true) || fail(Update.errorString());
  }
  void abort() { Update.abort(); }
  const String& error() const { return err_; }
  const char* version() const { return split_.version(); }

 private:
  bool fail(const String& why) { err_ = why; return false; }
  bool reject(const char* why) { Update.abort(); return fail(why); }
  bool signature_ok(const uint8_t* hash) {
    mbedtls_ecp_group g;
    mbedtls_ecp_point q;
    mbedtls_mpi r, s;
    mbedtls_ecp_group_init(&g);
    mbedtls_ecp_point_init(&q);
    mbedtls_mpi_init(&r);
    mbedtls_mpi_init(&s);
    bool ok = mbedtls_ecp_group_load(&g, MBEDTLS_ECP_DP_SECP256R1) == 0 &&
              mbedtls_ecp_point_read_binary(&g, &q, kOtaPubKey, sizeof(kOtaPubKey)) == 0 &&
              mbedtls_mpi_read_binary(&r, split_.signature(), 32) == 0 &&
              mbedtls_mpi_read_binary(&s, split_.signature() + 32, 32) == 0 &&
              mbedtls_ecdsa_verify(&g, hash, 32, &q, &r, &s) == 0;
    mbedtls_mpi_free(&s);
    mbedtls_mpi_free(&r);
    mbedtls_ecp_point_free(&q);
    mbedtls_ecp_group_free(&g);
    return ok;
  }
  TrailerSplitter split_;
  mbedtls_sha256_context sha_;
  String err_;
};
