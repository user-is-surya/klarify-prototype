"""Downloads the public real-sound clips used for training into data/real/<group>/ and records where each came from.

Sources: FSD50K (per-clip Creative Commons licences) and AudioSet, both via Hugging Face mirrors.
ESC-50 (CC BY-NC) is read from an unpacked copy: see train_real.py --esc50.
Audio is NOT committed to git. Usage: python tools/fetch_sounds.py [--only fsd|audioset]
"""
from __future__ import annotations

import argparse
import csv
import io
import json
import time
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "data" / "real"
FSD = "https://huggingface.co/datasets/Fhrozen/FSD50k/resolve/main/"
SEARCH = "https://datasets-server.huggingface.co/search?"

# group -> (FSD50K label, max clips)
FSD_GROUPS = {
    "doorbell": ("Doorbell", 200), "microwave": ("Microwave_oven", 220), 
    "bg_boiling": ("Boiling", 80), "bg_dishes": ("Dishes_and_pots_and_pans", 120), "bg_speech": ("Speech", 220),
    "bg_music": ("Music", 260), "bg_fan": ("Mechanical_fan", 100), "bg_ringtone": ("Ringtone", 80),
    "bg_siren": ("Siren", 50),
    # Chennai additions: three new alerts, and everyday local noise that must NOT raise one.
    "knock": ("Knock", 260), "water": ("Water_tap_and_faucet", 400), "rain": ("Rain", 260),
    "bg_horn": ("Vehicle_horn_and_car_horn_and_honking", 130), "bg_traffic": ("Traffic_noise_and_roadway_noise", 90),
    "bg_motorcycle": ("Motorcycle", 80), "bg_dog": ("Bark", 120), "bg_crow": ("Crow", 70), "bg_birds": ("Chirp_and_tweet", 100),
    "bg_temple_bell": ("Church_bell", 100), "bg_tabla": ("Tabla", 70), "bg_crackers": ("Fireworks", 100),
    "bg_mixie": ("Power_tool", 110), "bg_crowd": ("Chatter", 80),
}
# group -> (search text, exact AudioSet label)
AS_GROUPS = {
    "smoke": ("smoke detector", "Smoke detector, smoke alarm"), "baby": ("infant cry", "Baby cry, infant cry"),
    "doorbell": ("doorbell", "Doorbell"), "microwave": ("microwave oven", "Microwave oven"),
    "steam_whistle": ("steam whistle", "Steam whistle"),
}


def get(url: str, tries: int = 4, timeout: int = 60) -> bytes:
    for i in range(tries):
        try:
            return urllib.request.urlopen(url, timeout=timeout).read()
        except Exception:
            if i == tries - 1:
                raise
            time.sleep(2 * (i + 1))
    raise AssertionError


def save(job) -> dict | None:
    url, path, meta = job
    try:
        if not path.exists():
            data = get(url)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
        return {"file": path.relative_to(OUT).as_posix(), **meta}
    except Exception as e:
        print("skip", path.name, e)
        return None


def fsd_jobs() -> list:
    jobs, seen = [], set()
    for split in ("dev", "eval"):
        rows = list(csv.DictReader(io.StringIO(get(FSD + f"labels/{split}.csv").decode())))
        for group, (label, cap) in FSD_GROUPS.items():
            share = cap * (3 if split == "dev" else 1) // 4 if group.startswith("bg_") else cap
            n = 0
            for r in rows:
                labels = r["labels"].split(",")
                if label not in labels or r["fname"] in seen or n >= share:
                    continue
                if group.startswith("bg_") and {"Doorbell", "Microwave_oven", "Alarm", "Crying_and_sobbing", "Knock", "Water_tap_and_faucet", "Rain"} & set(labels) \
                        and group not in ("bg_ringtone", "bg_siren"):
                    continue
                seen.add(r["fname"])
                n += 1
                jobs.append((FSD + f"clips/{split}/{r['fname']}.wav", OUT / group / f"fsd_{r['fname']}.wav",
                             {"source": f"FSD50K {split}", "id": r["fname"], "labels": r["labels"]}))
    return jobs


def audioset_jobs(group: str) -> list:
    text, label = AS_GROUPS[group]
    jobs = []
    for split in ("train", "test"):
        off = 0
        while off < 200:
            q = urllib.parse.urlencode({"dataset": "agkphysics/AudioSet", "config": "balanced", "split": split,
                                        "query": text, "offset": off, "length": 50})
            try:
                r = json.loads(get(SEARCH + q, tries=5, timeout=90))
            except Exception as e:
                print("audioset", group, split, e)
                break
            for row in (x["row"] for x in r["rows"]):
                if label in row["human_labels"]:
                    a = row["audio"]
                    jobs.append(((a[0] if isinstance(a, list) else a)["src"], OUT / group / f"as_{row['video_id']}.wav",
                                 {"source": f"AudioSet {split}", "id": row["video_id"],
                                  "labels": ",".join(row["human_labels"])}))
            off += 50
            if off >= r["num_rows_total"]:
                break
    return jobs


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", choices=["fsd", "audioset"])
    a = ap.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    for name in (["fsd", "audioset"] if not a.only else [a.only]):
        if name == "fsd":
            jobs = fsd_jobs()
        else:
            with ThreadPoolExecutor(5) as ex:
                jobs = [j for js in ex.map(audioset_jobs, AS_GROUPS) for j in js]
        print(name, len(jobs), "clips")
        with ThreadPoolExecutor(16) as ex:
            rows = [r for r in ex.map(save, jobs) if r]
        log = OUT / f"sources_{name}.csv"
        if log.exists():  # AudioSet arrives over several runs: keep what earlier runs recorded
            new = {r["file"] for r in rows}
            rows = [r for r in csv.DictReader(open(log, encoding="utf-8")) if r["file"] not in new] + rows
        with open(log, "w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, ["file", "source", "id", "labels"])
            w.writeheader()
            w.writerows(rows)
        print(name, "saved", len(rows))


if __name__ == "__main__":
    main()
