"""Update push and board API against the simulated board."""
import re
import socket
import threading

import numpy as np
import pytest
from cryptography.hazmat.primitives import serialization

import board
import ota_sign
import push_update
import record
import sim_board
from native_build import ROOT


@pytest.fixture
def sim(tmp_path):
    ota_sign.keygen(tmp_path / "key.pem", tmp_path / "pub.h")
    pub = serialization.load_pem_private_key((tmp_path / "key.pem").read_bytes(), None).public_key()
    s, b = sim_board.serve(0, pub)
    yield f"127.0.0.1:{s.server_address[1]}", b, lambda v, img=b"\xe9" + b"x" * 9000: ota_sign.sign(img, v, tmp_path / "key.pem")
    s.shutdown()


def test_signed_newer_update_is_installed(sim):
    ip, b, sign = sim
    b.version = "2.0.0"
    assert push_update.upload(ip, sign("2.0.1")) == (200, {"ok": True})
    assert board.get(ip, "/api/version")["version"] == "2.0.1"


def test_bad_updates_are_refused(sim):
    ip, b, sign = sim
    b.version = "2.0.0"
    good = sign("2.0.1")
    for bad in (good[:-96], good[:50] + b"!" + good[51:], good[:4000], sign("2.0.0"), sign("1.9.9")):
        assert push_update.upload(ip, bad)[0] == 500
    assert b.version == "2.0.0"


def test_changes_need_the_token(sim):
    ip, b, _ = sim
    assert board.post(ip, "/api/mute?sound=doorbell&on=1")[0] == 401
    tok = {"X-Klarify-Token": board.post(ip, "/api/pair")[1]["token"]}
    assert board.post(ip, "/api/mute?sound=doorbell&on=1", headers=tok)[0] == 200
    assert board.get(ip, "/api/state")["muted"] == ["door_knock", "doorbell", "rain", "water_running"]


def test_simulator_and_firmware_have_the_same_routes():
    fw = (ROOT / "firmware/src/main.cpp").read_text(encoding="utf-8")
    sim = (ROOT / "tools/sim_board.py").read_text(encoding="utf-8")
    app = (ROOT / "android/app/src/main/java/com/revenants/klarify").glob("*.kt")
    used = set(re.findall(r'"(/api/[a-z-]+)"', " ".join(f.read_text(encoding="utf-8") for f in app)))
    assert used and all(f'"{r}"' in fw and f'"{r}"' in sim for r in used)


def test_recorder_reads_the_stream():
    want = (np.arange(8000) % 1000).astype("<i2")
    srv = socket.create_server(("127.0.0.1", 0))

    def board_side():
        c, _ = srv.accept()
        assert c.recv(64) == b"tok\n"
        c.sendall(want.tobytes())

    threading.Thread(target=board_side, daemon=True).start()
    assert np.array_equal(record.capture("127.0.0.1", "tok", 1.0, srv.getsockname()[1]), want)
