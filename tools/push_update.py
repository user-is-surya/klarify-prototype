"""Sends the newest firmware build to a board on the same Wi-Fi. No cable, no touching the board.
  python tools/push_update.py [--ip 192.168.1.50] [--no-build]
Raise kFirmwareVersion in firmware/include/core/config.h first: boards refuse the same or an older version."""
from __future__ import annotations

import argparse
import subprocess
import sys
import time
import uuid
from pathlib import Path

import board
import ota_sign

ROOT = Path(__file__).resolve().parents[1]
BIN = ROOT / "firmware" / ".pio" / "build" / "esp32dev" / "firmware.bin"


def upload(ip: str, signed: bytes) -> tuple[int, dict]:
    b = uuid.uuid4().hex
    body = (f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="klarify-ota.bin"\r\n'
            "Content-Type: application/octet-stream\r\n\r\n").encode() + signed + f"\r\n--{b}--\r\n".encode()
    return board.post(ip, "/update?key=klarify", body, {"Content-Type": f"multipart/form-data; boundary={b}"}, timeout=120)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--ip")
    ap.add_argument("--no-build", action="store_true")
    a = ap.parse_args()
    version = ota_sign.firmware_version()
    if not a.no_build:
        subprocess.run([sys.executable, ROOT / "tools" / "embed_portal.py"], check=True)
        subprocess.run([Path(sys.executable).parent / "pio", "run", "-d", ROOT / "firmware", "-s"], check=True)
    ip = a.ip or board.find()
    if not ip:
        raise SystemExit("No board found. Is the laptop on the same Wi-Fi? You can also pass --ip.")
    print(f"Board at {ip} runs {board.get(ip, '/api/version')['version']}. Sending {version}...", flush=True)
    code, j = upload(ip, ota_sign.sign(BIN.read_bytes(), version))
    if code != 200:
        raise SystemExit("The board refused the update: " + j.get("error", str(code)))
    print("Sent. Waiting for the board to restart...", flush=True)
    end = time.time() + 90
    while time.time() < end:
        time.sleep(3)
        try:
            if board.get(ip, "/api/version", 3)["version"] == version:
                print(f"Done. The board now runs {version}.")
                return
        except OSError:
            pass
    raise SystemExit("The board did not come back with the new version. It restores the old one by itself within 3 minutes.")


if __name__ == "__main__":
    main()
