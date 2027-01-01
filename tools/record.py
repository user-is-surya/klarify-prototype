"""Records training clips through the board's own microphone, over the local network.
  python tools/record.py doorbell --seconds 5 --count 10       (sound names: see tools/sounds.py; "background" too)
Clips go to data/real/mine/<sound>/ on this laptop and nowhere else. Then run tools/train_real.py --refresh."""
from __future__ import annotations

import argparse
import socket
import time
from pathlib import Path

import numpy as np
from scipy.io import wavfile

import board
from sounds import SOUNDS

OUT = Path(__file__).resolve().parents[1] / "data" / "real" / "mine"


def capture(ip: str, tok: str, seconds: float, port: int = 82) -> np.ndarray:
    need = int(seconds * 8000) * 2
    buf = bytearray()
    with socket.create_connection((ip, port), timeout=5) as s:
        s.sendall(tok.encode() + b"\n")
        while len(buf) < need:
            d = s.recv(4096)
            if not d:
                raise SystemExit("The board closed the recording. Is the microphone connected?")
            buf += d
    return np.frombuffer(bytes(buf[:need]), dtype="<i2")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("sound", choices=SOUNDS)
    ap.add_argument("--seconds", type=float, default=5)
    ap.add_argument("--count", type=int, default=5)
    ap.add_argument("--ip")
    a = ap.parse_args()
    ip = a.ip or board.find() or exit("No board found. Pass --ip if you know its address.")
    tok = board.token(ip)
    d = OUT / a.sound
    d.mkdir(parents=True, exist_ok=True)
    for i in range(a.count):
        input(f"[{i + 1}/{a.count}] Press Enter, then make the sound: {a.sound}")
        x = capture(ip, tok, a.seconds)
        f = d / f"{a.sound}_{time.strftime('%Y%m%d_%H%M%S')}.wav"
        wavfile.write(f, 8000, x)
        peak = int(np.abs(x.astype(int)).max())
        print(f"  saved {f.name}, peak {peak * 100 // 32768}%" + ("  TOO QUIET, move closer" if peak < 800 else "  CLIPPED, move back" if peak > 32000 else ""))


if __name__ == "__main__":
    main()
