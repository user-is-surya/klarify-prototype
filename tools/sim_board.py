"""A pretend v2 board for trying the app and tools without hardware. Same API as firmware/src/main.cpp.
  python tools/sim_board.py [--port 8080]      From the Android emulator its address is 10.0.2.2:8080."""
from __future__ import annotations

import argparse
import json
import re
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric import ec

import ota_sign
from sounds import SOUNDS

LEVEL = dict(zip(SOUNDS, ["none", "urgent", "info", "important", "urgent", "info", "info", "important", "info"]))
TOKEN = "0123456789abcdef0123456789abcdef"


def board_public_key():
    raw = bytes(int(n) for n in re.search(r"\{([^}]*)\}", ota_sign.PUB.read_text()).group(1).split(","))
    return ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), raw)


class Board:
    def __init__(self, pubkey=None):
        self.lock, self.pubkey = threading.Lock(), pubkey
        self.version = ota_sign.firmware_version()
        self.boot()
        self.muted: set[str] = {"door_knock", "water_running", "rain"}  # trial sounds start off
        self.target, self.family, self.mic_ok, self.input = 0, False, True, "mic"

    def boot(self):
        self.t0, self.seq, self.acked, self.history, self.whistles = time.monotonic(), 0, 0, [], 0

    def now(self) -> int:
        return int((time.monotonic() - self.t0) * 1000)

    def fire(self, sound: str, source: str):
        with self.lock:
            self.input = source
            level, muted = LEVEL[sound], sound in self.muted
            if sound == "cooker_whistle":
                self.whistles += 1
                if self.target:
                    level = "urgent" if self.whistles >= self.target else "info"
            self.seq += not muted
            self.history = [{"t_ms": self.now(), "sound": sound, "level": level, "muted": muted}] + self.history[:19]

    def state(self) -> dict:
        with self.lock:
            return {"input": self.input, "connected": self.mic_ok, "uptime_ms": self.now(), "seq": self.seq, "current": None,
                    "history": self.history, "muted": sorted(self.muted), "id": "51m51m51", "version": self.version,
                    "mic_ok": self.mic_ok, "mic_level": 40, "acked_seq": self.acked, "whistles": self.whistles,
                    "whistle_target": self.target, "family": self.family, "wifi": "Simulated Wi-Fi", "rssi": -50,
                    "update": "up to date", "pairing": True}


def make_handler(b: Board):
    class H(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass

        def reply(self, obj, code=200):
            data = json.dumps(obj).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            p = urlparse(self.path).path
            self.reply(b.state() if p == "/api/state" else {"version": b.version} if p == "/api/version" else {"error": "not found"},
                       200 if p in ("/api/state", "/api/version") else 404)

        def do_POST(self):
            u = urlparse(self.path)
            q = {k: v[0] for k, v in parse_qs(u.query).items()}
            body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
            if u.path == "/api/pair":
                return self.reply({"ok": True, "id": "51m51m51", "token": TOKEN})
            if u.path == "/update":
                return self.update(q, body)
            if u.path == "/sim":  # test hook, not on the real board: ?fire=doorbell or ?mic=0
                if "fire" in q:
                    b.fire(q["fire"], "mic")
                if "mic" in q:
                    b.mic_ok = q["mic"] == "1"
                return self.reply({"ok": True})
            if self.headers.get("X-Klarify-Token") != TOKEN:
                return self.reply({"ok": False, "error": "Not paired"}, 401)
            if u.path == "/api/mute" and q.get("sound") in SOUNDS[1:]:
                (b.muted.add if q.get("on") == "1" else b.muted.discard)(q["sound"])
            elif u.path == "/api/demo" and q.get("sound") in SOUNDS[1:]:
                if q["sound"] in b.muted:
                    return self.reply({"ok": False, "error": "Turn this sound on first, in Sounds"}, 409)
                threading.Timer(1.5, b.fire, (q["sound"], "clip")).start()
            elif u.path == "/api/config":
                if "whistles" in q:
                    b.target, b.whistles = max(0, min(20, int(q["whistles"]))), 0
                if "family" in q:
                    b.family = q["family"] == "1"
            elif u.path == "/api/ack":
                b.acked = b.seq
            elif u.path != "/api/check-update":
                return self.reply({"ok": False, "error": "Unknown"}, 400)
            self.reply({"ok": True})

        def update(self, q, body):
            if q.get("key") != "klarify":
                return self.reply({"ok": False, "error": "Wrong password"}, 403)
            edge = body[: body.index(b"\r\n")]
            data = body[body.index(b"\r\n\r\n") + 4 : body.rindex(b"\r\n" + edge)]
            try:
                v = ota_sign.verify(data, b.pubkey or board_public_key())
            except (ValueError, InvalidSignature):
                return self.reply({"ok": False, "error": "That file is not a signed Klarify update"}, 500)
            if tuple(map(int, v.split("."))) <= tuple(map(int, b.version.split("."))):
                return self.reply({"ok": False, "error": "The board already has this version or a newer one"}, 500)
            b.version = v
            b.boot()
            self.reply({"ok": True})

    return H


def serve(port: int = 0, pubkey=None) -> tuple[ThreadingHTTPServer, Board]:
    b = Board(pubkey)
    s = ThreadingHTTPServer(("127.0.0.1", port), make_handler(b))
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s, b


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8080)
    a = ap.parse_args()
    serve(a.port)
    print(f"Simulated board on http://127.0.0.1:{a.port}  (emulator: 10.0.2.2:{a.port})", flush=True)
    threading.Event().wait()
