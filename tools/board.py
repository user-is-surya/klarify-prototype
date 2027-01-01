"""Shared helpers for talking to a v2 board on the local network."""
from __future__ import annotations

import json
import socket
import time
import urllib.error
import urllib.request
from pathlib import Path

TOKEN_FILE = Path(__file__).resolve().parents[1] / "keys" / "board_tokens.json"  # git-ignored


def find(timeout: float = 8.0) -> str | None:
    """Waits for the board's broadcast (UDP 4210, every 2 s); falls back to klarify.local."""
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        s.bind(("", 4210))
        s.settimeout(0.5)
        end = time.time() + timeout
        while time.time() < end:
            try:
                data, addr = s.recvfrom(256)
                if "klarify" in json.loads(data):
                    return addr[0]
            except (socket.timeout, ValueError):
                pass
    try:
        return socket.gethostbyname("klarify.local")
    except OSError:
        return None


def get(ip: str, path: str, timeout: float = 5) -> dict:
    with urllib.request.urlopen(f"http://{ip}{path}", timeout=timeout) as r:
        return json.load(r)


def post(ip: str, path: str, body: bytes = b"", headers: dict | None = None, timeout: float = 10) -> tuple[int, dict]:
    req = urllib.request.Request(f"http://{ip}{path}", data=body, headers=headers or {}, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")


def token(ip: str) -> str:
    """Saved token for this board, or pairs now (needs BOOT pressed or power-up within 2 minutes)."""
    saved = json.loads(TOKEN_FILE.read_text()) if TOKEN_FILE.exists() else {}
    bid = get(ip, "/api/state")["id"]
    if bid not in saved:
        code, j = post(ip, "/api/pair")
        if code != 200:
            raise SystemExit("Not paired: " + j.get("error", "press BOOT on the board and run this again"))
        saved[bid] = j["token"]
        TOKEN_FILE.parent.mkdir(exist_ok=True)
        TOKEN_FILE.write_text(json.dumps(saved))
    return saved[bid]
