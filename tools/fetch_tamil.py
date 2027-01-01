"""Tamil speech (FLEURS ta_in, Google, CC BY 4.0) as background, so that talking and TV at home never raise an alert."""
from __future__ import annotations

import tarfile
import urllib.request
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "data" / "real"
FLEURS = "https://huggingface.co/datasets/google/fleurs/resolve/main/data/ta_in/audio/dev.tar.gz"


def tamil(limit: int = 250) -> None:
    d = OUT / "bg_tamil"
    d.mkdir(parents=True, exist_ok=True)
    n = 0
    with urllib.request.urlopen(FLEURS, timeout=60) as r, tarfile.open(fileobj=r, mode="r|gz") as t:
        for m in t:
            if m.isfile() and m.name.endswith(".wav"):
                (d / f"ta_{Path(m.name).name}").write_bytes(t.extractfile(m).read())
                n += 1
                if n >= limit:
                    break
    print("tamil", n)


if __name__ == "__main__":
    tamil()
