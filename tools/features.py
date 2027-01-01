"""Reference (Python) feature extraction. The C++ twin lives in firmware/include/core/features.h
and must follow exactly the same definition (see docs plan, Task 2)."""
from __future__ import annotations

import numpy as np

SAMPLE_RATE = 8000
WINDOW = 8000
FRAME = 512
STEP = 256
N_FRAMES = (WINDOW - FRAME) // STEP + 1  # 30
BIN_HZ = SAMPLE_RATE / FRAME  # 15.625
N_BINS = 255  # bins k = 1..255
SILENCE_RMS = 1e-4

FEATURE_NAMES = [
    "dom_freq", "centroid", "flatness", "bandwidth", "duty",
    "pulses", "freq_std", "peak_ratio", "rms_cv", "harm2",
]
BAND_EDGES = [1, 4, 7, 11, 16, 22, 29, 37, 47, 59, 74, 93, 117, 146, 180, 216, 256]  # bins, upper edge exclusive
FEATURE_NAMES += [f"band{i}" for i in range(len(BAND_EDGES) - 1)]
N_MOD = (len(BAND_EDGES) - 1) // 2
FEATURE_NAMES += [f"swing{i}" for i in range(N_MOD)] + [f"rough{i}" for i in range(N_MOD)]  # change over time
N_FEATURES = len(FEATURE_NAMES)

_HANN = 0.5 * (1.0 - np.cos(2.0 * np.pi * np.arange(FRAME) / FRAME))
_K = np.arange(1, N_BINS + 1, dtype=np.float64)


def extract(window: np.ndarray) -> np.ndarray:
    """int16 window of 8000 samples -> float32 vector of N_FEATURES features."""
    x = np.asarray(window, dtype=np.float64) / 32768.0
    out = np.zeros(N_FEATURES, dtype=np.float64)
    out[2] = 1.0  # flatness default (silence)

    starts = np.arange(N_FRAMES) * STEP
    frames = np.stack([x[s : s + FRAME] for s in starts])
    rms = np.sqrt(np.mean(frames**2, axis=1))
    max_rms = rms.max()
    if max_rms < SILENCE_RMS:
        return out.astype(np.float32)

    mags = np.abs(np.fft.rfft(frames * _HANN, axis=1))[:, 1 : N_BINS + 1]  # k = 1..255
    active = rms >= 0.5 * max_rms
    idx = np.nonzero(active)[0]

    peaks = np.argmax(mags, axis=1) + 1  # bin number k
    m, pk = mags[idx], peaks[idx].astype(np.float64)
    tot = m.sum(axis=1) + 1e-12
    c = (m @ _K) / tot
    top = m[np.arange(len(idx)), peaks[idx] - 1]
    harm = [m[i, min(2 * p - 1, N_BINS) - 1 : min(2 * p + 1, N_BINS)].max() for i, p in enumerate(peaks[idx])]

    out[0] = np.sort(pk)[(len(pk) - 1) // 2] * BIN_HZ
    out[1] = np.mean(c) * BIN_HZ
    out[2] = np.mean(np.exp(np.mean(np.log(m + 1e-9), axis=1)) / (np.mean(m, axis=1) + 1e-9))
    out[3] = np.mean(np.sqrt((((_K - c[:, None]) ** 2) * m).sum(axis=1) / tot)) * BIN_HZ
    out[4] = len(idx) / N_FRAMES
    out[5] = np.sum(active[idx] & ~np.r_[False, active][idx])
    out[6] = np.std(pk * BIN_HZ)
    out[7] = np.mean(top / tot)
    out[8] = np.std(rms) / (np.mean(rms) + 1e-9)
    out[9] = np.mean(harm / (top + 1e-9))
    bands = (np.add.reduceat(m, np.array(BAND_EDGES[:-1]) - 1, axis=1) / tot[:, None]).sum(axis=0)
    nb = len(BAND_EDGES) - 1
    out[10 : 10 + nb] = np.log10(bands / len(idx) + 1e-4)
    lev = np.log10(np.add.reduceat(mags, np.array(BAND_EDGES[:-1:2]) - 1, axis=1) + 1e-2)
    out[10 + nb : 10 + nb + N_MOD] = lev.std(axis=0)
    out[10 + nb + N_MOD :] = np.abs(np.diff(lev, axis=0)).mean(axis=0)
    return out.astype(np.float32)
