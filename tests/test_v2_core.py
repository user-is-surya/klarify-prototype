
import pytest
from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import serialization

from native_build import ROOT, build, run
import ota_sign


@pytest.fixture(scope="module")
def signed(tmp_path_factory):
    d = tmp_path_factory.mktemp("ota")
    ota_sign.keygen(d / "k" / "key.pem", d / "pub.h")
    image = bytes(i * 7 % 256 for i in range(5000))
    return d, image, ota_sign.sign(image, "9.8.7", d / "k" / "key.pem")


def test_v2_core_native(signed, tmp_path):
    f = tmp_path / "signed.bin"
    f.write_bytes(signed[2])
    r = run(build(ROOT / "tests" / "native" / "test_v2_core.cpp", tmp_path / "t_v2.exe"), str(f))
    assert r.returncode == 0, r.stdout.decode() + r.stderr.decode()


def test_signature_covers_image_and_version(signed):
    d, _, s = signed
    pub = serialization.load_pem_private_key((d / "k" / "key.pem").read_bytes(), None).public_key()
    assert ota_sign.verify(s, pub) == "9.8.7"
    for i in (10, len(s) - 96 + 9):  # one image byte, one version byte
        bad = bytearray(s)
        bad[i] ^= 1
        with pytest.raises(InvalidSignature):
            ota_sign.verify(bytes(bad), pub)


def test_keygen_never_replaces_a_key(signed):
    with pytest.raises(SystemExit):
        ota_sign.keygen(signed[0] / "k" / "key.pem", signed[0] / "pub.h")
