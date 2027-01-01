"""Trains the v2 random forest on REAL recordings (FSD50K, AudioSet, ESC-50, plus data/real/mine/<sound>/*.wav)
with generated sounds filling the classes that have too few, and exports firmware/include/model.h.

Recordings are split by file, so no recording is in both training and test.
Usage: python tools/train_real.py --esc50 <ESC-50-master folder>
"""
from __future__ import annotations

import argparse
import csv
import json
import zlib
from concurrent.futures import ProcessPoolExecutor
from math import gcd
from pathlib import Path

import numpy as np
import soundfile
from scipy.signal import resample_poly
from sklearn.ensemble import RandomForestClassifier

from features import N_FEATURES, WINDOW, extract
from sounds import SOUNDS, _noise, render

ROOT = Path(__file__).resolve().parents[1]
REAL = ROOT / "data" / "real"
HOP = 4000
GROUP_CLASS = {"doorbell": "doorbell", "microwave": "microwave_beep", "smoke": "smoke_alarm", "baby": "baby_cry",
               "steam_whistle": None, "knock": "door_knock", "water": "water_running", "rain": "rain"}
ESC_CLASS = {"crying_baby": "baby_cry", "door_wood_knock": "door_knock", "rain": "rain", "thunderstorm": "rain"}
N = len(SOUNDS)
SLOW = [SOUNDS.index("water_running"), SOUNDS.index("rain")]  # long sounds: see kClassWindows in config.h
TRIAL = [SOUNDS.index("door_knock"), *SLOW]
POSITIVE_LABELS = {"Doorbell", "Microwave_oven", "Crying_and_sobbing", "Knock", "Water_tap_and_faucet", "Rain", "Toilet_flush"}
ESC_BG = {"vacuum_cleaner", "washing_machine", "clock_tick", "keyboard_typing",
          "door_wood_creaks", "footsteps", "laughing", "coughing", "sneezing", "clapping", "wind", "church_bells", "fireworks", "airplane", "train", "helicopter",
          "dog", "cat", "crow", "rooster", "chirping_birds", "car_horn", "engine", "glass_breaking", "can_opening",
          "crackling_fire", "brushing_teeth", "snoring", "breathing", "drinking_sipping", "mouse_click", "siren", "insects"}


def load8k(path: Path) -> np.ndarray:
    x, sr = soundfile.read(path, dtype="float64", frames=-1)  # WAV or FLAC, whatever the extension says
    if x.ndim > 1:
        x = x.mean(axis=1)
    if sr != 8000:
        g = gcd(8000, sr)
        x = resample_poly(x, 8000 // g, sr // g)
    return x - x.mean()


def to_i16(x: np.ndarray) -> np.ndarray:
    return np.clip(x * 32767, -32768, 32767).astype(np.int16)


def is_test(key: str) -> bool:
    return zlib.crc32(key.encode()) % 4 == 0


def windows(x: np.ndarray, hop: int) -> list[np.ndarray]:
    if len(x) < WINDOW:
        x = np.pad(x, (0, WINDOW - len(x)))
    return [x[i : i + WINDOW] for i in range(0, len(x) - WINDOW + 1, hop)]


def tonal(f: np.ndarray, lo: float, hi: float, ratio: float) -> bool:
    return lo <= f[0] <= hi and f[7] >= ratio


_BG: list[np.ndarray] = []


def _init_bg(paths: list[str]) -> None:
    for p in paths:
        x = load8k(Path(p))
        if len(x) >= 8000 and np.abs(x).max() > 1e-3:
            _BG.append(x / np.abs(x).max())


def mix_bg(x: np.ndarray, rng: np.random.Generator, snr_db: float) -> np.ndarray:
    if not _BG:
        return x
    b = _BG[int(rng.integers(len(_BG)))]
    b = np.resize(b[int(rng.integers(0, max(1, len(b) - WINDOW))):], len(x))
    px, pb = np.sqrt(np.mean(x**2)), np.sqrt(np.mean(b**2)) + 1e-9
    return x + b * (px / pb) * 10 ** (-snr_db / 20)


def job_file(args) -> list[tuple[np.ndarray, int, bool, str]]:
    """One recording -> (features, label, is_test, key) rows. Training windows also get augmented copies."""
    path, label = args
    p = Path(path)
    key = p.stem
    rng = np.random.default_rng(zlib.crc32(key.encode()))
    try:
        x = load8k(p)
    except Exception as e:
        print("unreadable", p.name, e)
        return []
    if not len(x) or np.abs(x).max() < 1e-3:
        return []
    x = x[: 8000 * (6 if label == 0 or label in SLOW else 12)] / np.abs(x).max() * 0.7
    test, rows = is_test(key), []  # test recordings keep every window, so alerts are judged as on the board
    peak = max(np.sqrt(np.mean(w**2)) for w in windows(x, HOP))
    name = SOUNDS[label]
    gain = 10 ** rng.uniform(-1.4, 0)
    for w in windows(x * gain, HOP if (test or label == 0 or label in SLOW) else HOP // 2):
        f = extract(to_i16(w))
        if test:
            rows.append((f, label, True, key))
            continue
        if label and np.sqrt(np.mean(w**2)) < 0.3 * peak * gain:
            continue  # silence around the sound
        # These datasets label whole clips; keep only windows that hold the actual tone.
        if name == "microwave_beep" and not tonal(f, 700, 3900, 0.06):
            continue
        if name == "smoke_alarm" and not tonal(f, 1500, 3950, 0.05):
            continue
        rows.append((f, label, False, key))
        if label and label not in SLOW:
            for _ in range(2):
                rows.append((extract(to_i16(0.8 * mix_bg(w, rng, rng.uniform(5, 25)))), label, test, key))
    return rows


def job_synth(args) -> list[tuple[np.ndarray, int, bool, str]]:
    """Generated sound over a real background recording."""
    label, seed, test = args
    rng = np.random.default_rng(seed)
    gain = 10 ** rng.uniform(-1.4, 0)  # quiet to loud, as a microphone across the room hears it
    if label == 0:  # steady noise: mic hiss, fans, mains hum
        x = render("background", 1.0, 0, rng) / 32768.0 if seed % 2 else _noise(WINDOW, rng, rng.uniform(0.0, 1.2)) * 0.2
        return [(extract(to_i16(x * gain)), 0, test, f"synth{seed}")]
    clip, mask = render(SOUNDS[label], 4.0, 40.0, rng, return_mask=True, variety=True)
    off = int(rng.integers(0, len(clip) - WINDOW + 1))
    if np.mean(mask[off : off + WINDOW]) < 0.1:
        return []
    w = clip[off : off + WINDOW] / 32768.0
    return [(extract(to_i16(gain * 0.5 * mix_bg(w, rng, rng.uniform(3, 25)))), label, test, f"synth{seed}")]


def write_model(rf: RandomForestClassifier, conf: np.ndarray, out: Path, note: str) -> int:
    feat, thr, left, right, roots, seen = [], [], [], [], [], {}
    for est in rf.estimators_:
        t, base = est.tree_, len(feat)
        roots.append(base)
        for i in range(t.node_count):
            leaf = t.children_left[i] == -1
            if leaf:
                v = t.value[i][0]
                p = tuple(np.round(v / v.sum() * 255).astype(int).tolist())
                left.append(seen.setdefault(p, len(seen)))
            else:
                left.append(base + int(t.children_left[i]))
            feat.append(-1 if leaf else int(t.feature[i]))
            thr.append(0.0 if leaf else float(np.float32(t.threshold[i])))
            right.append(0 if leaf else base + int(t.children_right[i]))
    probs = list(seen)
    assert len(feat) < 65536 and list(rf.classes_) == list(range(len(SOUNDS)))
    arr = lambda v: ",".join(map(str, v))
    out.write_text(
        "// GENERATED by tools/train_real.py - do not edit.\n"
        f"// {note}\n// classes: {', '.join(f'{i}={n}' for i, n in enumerate(SOUNDS))}\n"
        "#pragma once\n#include <stdint.h>\n\n"
        f"constexpr int kModelTrees = {len(roots)};\nconstexpr int kModelClasses = {len(SOUNDS)};\n"
        f"static const float kMinConfidence[] = {{{', '.join(f'{c:.3f}f' for c in conf)}}};  // per class\n"
        f"static const uint16_t kRoot[] = {{{arr(roots)}}};\n"
        f"static const int8_t kFeat[] = {{{arr(feat)}}};\n"
        f"static const float kThr[] = {{{','.join(f'{v:.8e}f' for v in thr)}}};\n"
        f"static const uint16_t kLeft[] = {{{arr(left)}}};  // child, or leaf row\n"
        f"static const uint16_t kRight[] = {{{arr(right)}}};\n"
        f"static const uint8_t kLeaf[][{len(SOUNDS)}] = {{{','.join('{' + arr(p) + '}' for p in probs)}}};\n\n"
        "static inline int model_predict(const float* f, float* confidence) {\n"
        "  uint32_t votes[kModelClasses] = {0};\n"
        "  for (int t = 0; t < kModelTrees; t++) {\n"
        "    int i = kRoot[t];\n"
        "    while (kFeat[i] >= 0) i = f[kFeat[i]] <= kThr[i] ? kLeft[i] : kRight[i];\n"
        "    for (int c = 0; c < kModelClasses; c++) votes[c] += kLeaf[kLeft[i]][c];\n"
        "  }\n"
        "  int best = 0;\n"
        "  for (int c = 1; c < kModelClasses; c++) if (votes[c] > votes[best]) best = c;\n"
        "  *confidence = (float)votes[best] / (255.0f * kModelTrees);\n"
        "  return best;\n}\n", newline="\n")
    return len(feat)


def decide(P: np.ndarray, conf: np.ndarray) -> np.ndarray:
    c = P.argmax(1)
    return np.where(P.max(1) >= conf[c], c, 0)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--esc50", type=Path, required=True)
    ap.add_argument("--trees", type=int, default=28)
    ap.add_argument("--synth", type=int, default=400, help="generated clips per class")
    ap.add_argument("--max-false", type=float, default=30.0, help="validation limit: false alerts per hour of background")
    ap.add_argument("--refresh", action="store_true", help="recompute data/features.npz after changing sounds or features")
    a = ap.parse_args()

    files: list[tuple[str, int]] = []
    labels = {r["file"]: r["labels"] for f in REAL.glob("sources_*.csv") for r in csv.DictReader(open(f, encoding="utf-8"))}
    for d in sorted(p for p in REAL.iterdir() if p.is_dir()):
        if d.name == "mine":
            files += [(str(f), SOUNDS.index(s.name)) for s in d.iterdir() if s.name in SOUNDS for f in s.glob("*.wav")]
            continue
        cls = GROUP_CLASS.get(d.name, "background")
        if cls:
            files += [(str(f), SOUNDS.index(cls)) for f in d.glob("*.wav")
                      if cls != "background" or not POSITIVE_LABELS & set(labels.get(f"{d.name}/{f.name}", "").split(","))]
    for r in csv.DictReader(open(a.esc50 / "meta" / "esc50.csv")):
        lab = SOUNDS.index(ESC_CLASS[r["category"]]) if r["category"] in ESC_CLASS else (0 if r["category"] in ESC_BG else None)
        if lab is not None:
            files.append((str(a.esc50 / "audio" / r["filename"]), lab))

    bg = [f for f, l in files if l == 0]
    bg_tr = [f for f in bg if not is_test(Path(f).stem)][::6]
    synth = [(c, 10_000 * c + i, i % 5 == 0) for c in range(N) for i in range(a.synth * (4 if c == 0 else 1))]
    cache = ROOT / "data" / "features.npz"
    if cache.exists() and not a.refresh:
        z = np.load(cache)
        (Xr, yr, tr, kr), (Xs, ys, ts) = [z[n] for n in ("Xr", "yr", "tr", "kr")], [z[n] for n in ("Xs", "ys", "ts")]
    else:
        with ProcessPoolExecutor(8, initializer=_init_bg, initargs=(bg_tr,)) as ex:
            real_rows = [r for rs in ex.map(job_file, files, chunksize=8) for r in rs]
            syn_rows = [r for rs in ex.map(job_synth, synth, chunksize=32) for r in rs]
        Xr, yr, tr, kr = (np.array([r[i] for r in real_rows]) for i in range(4))
        Xs, ys, ts = (np.array([r[i] for r in syn_rows]) for i in range(3))
        np.savez(cache, Xr=Xr, yr=yr, tr=tr, kr=kr, Xs=Xs, ys=ys, ts=ts)
    print("windows: real", len(yr), "generated", len(ys), flush=True)

    def fit(mask):
        X, y = np.vstack([Xr[mask], Xs[~ts]]), np.concatenate([yr[mask], ys[~ts]])
        gen = np.r_[np.zeros(mask.sum(), bool), np.ones((~ts).sum(), bool)]
        w = np.zeros(len(y))
        for c in range(N):  # every sound counts the same and background four times; generated variants get 35 % of a sound
            real, syn = (y == c) & ~gen, (y == c) & gen
            total = 4.0 if c == 0 else 1.0
            share = 0.0 if not syn.any() else (0.35 if real.any() else 1.0)
            if real.any():
                w[real] = total * (1 - share) / real.sum()
            if syn.any():
                w[syn] = total * share / syn.sum()
        return RandomForestClassifier(a.trees, max_depth=16, min_samples_leaf=4, max_leaf_nodes=700, max_samples=0.6,
                                      max_features=8, n_jobs=8, random_state=0).fit(X, y, sample_weight=w * len(y) / w.sum())

    def score(Q):
        """How strongly one recording triggers each class: an alert happens when this reaches the class threshold."""
        top, best, out = Q.argmax(1), Q.max(1), np.zeros(N)
        for c in range(1, N):
            v = np.where(top == c, best, 0)
            # Long sounds must win at least 60 % of the windows, or their counter never climbs.
            out[c] = np.sort(v)[int(0.4 * len(v))] if c in SLOW else (np.minimum(v[1:], v[:-1]).max() if len(v) > 1 else 0)
        return out

    def per_recording(P, mask):
        y, k, X, P = yr[mask], kr[mask], Xr[mask], P[mask]
        rows = np.split(np.arange(len(k)), np.flatnonzero(k[1:] != k[:-1]) + 1)  # rows of one recording are adjacent
        rows = [m for m in rows if len(m) >= 2 and not (
            y[m[0]] == 5 and sum(tonal(f, 700, 3900, 0.06) for f in X[m]) < 2)]  # a microwave humming without beeping
        return np.array([score(P[m]) for m in rows]), np.array([y[m[0]] for m in rows])

    # Per-class thresholds come from 4-fold predictions on the training recordings only, never the test ones.
    fold = np.array([zlib.crc32((k + "v").encode()) % 4 for k in kr])
    Pcv = np.zeros((len(yr), N))
    for f in range(4):
        Pcv[~tr & (fold == f)] = fit(~tr & (fold != f)).predict_proba(Xr[~tr & (fold == f)])
    sc, lab = per_recording(Pcv, ~tr)
    hours = (~tr & (yr == 0)).sum() * 0.5 / 3600
    limit = int(a.max_false / (N - 1) * hours)  # false alerts allowed per class
    conf = np.zeros(N)
    for c in range(1, N):
        bg_scores = np.sort(sc[lab == 0][:, c])[::-1]
        # Trial sounds start switched off (kTrialMutes), so whoever turns one on gets the more sensitive setting.
        conf[c] = np.clip(bg_scores[limit * 2 if c in TRIAL else limit] + 0.005, 0.35 if c in SLOW else 0.5, 0.95)
    rf = fit(~tr)
    n = write_model(rf, conf, ROOT / "firmware" / "include" / "model.h",
                    "Random forest: real recordings plus generated sounds over real backgrounds.")
    P = np.zeros((len(yr), N))
    P[tr] = rf.predict_proba(Xr[tr])
    sc, lab = per_recording(P, tr)
    fired = sc >= np.maximum(conf, 1e-9)
    mins = (tr & (yr == 0)).sum() * 0.5 / 60
    false = fired[lab == 0].sum(0)
    ps = decide(rf.predict_proba(Xs[ts]), conf)
    rep = {"trees": a.trees, "nodes": n, "confidence": dict(zip(SOUNDS[1:], conf[1:].round(3).tolist())),
           "false_alerts_per_hour_background": round(float(false[1:].sum() / (mins / 60)), 2),
           "false_alerts_by_sound": dict(zip(SOUNDS[1:], false[1:].tolist())), "background_minutes_tested": round(float(mins), 1),
           "real_recordings": {SOUNDS[i]: {"alerted": int(fired[lab == i][:, i].sum()), "of": int((lab == i).sum()),
                                           "taken_for": {SOUNDS[j]: int(v) for j, v in enumerate(fired[lab == i].sum(0)) if v and j != i},
                                           "train_files": int(len(np.unique(kr[(yr == i) & ~tr])))} for i in range(1, N)},
           "generated_window_recall": {SOUNDS[i]: round(float(np.mean(ps[ys[ts] == i] == i)), 3) for i in range(N)}}
    (ROOT / "docs" / "model-report.json").write_text(json.dumps(rep, indent=2) + "\n")
    print(json.dumps(rep, indent=1))


if __name__ == "__main__":
    main()
