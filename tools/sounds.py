"""Synthetic household sound generator for the Klarify prototype.

All sounds are synthesised (no recordings). render() returns int16 mono audio at 8 kHz.
"""
from __future__ import annotations

import numpy as np

SAMPLE_RATE = 8000

SOUNDS = ["background", "cooker_whistle", "doorbell", "baby_cry", "smoke_alarm", "microwave_beep",
          "door_knock", "water_running", "rain"]

LEVELS = {
    "background": "none",
    "cooker_whistle": "urgent",
    "smoke_alarm": "urgent",
    "baby_cry": "important",
    "doorbell": "info",
    "microwave_beep": "info",
    "door_knock": "info",
    "water_running": "important",
    "rain": "info",
}

_PEAK_LIMIT = 0.9  # fraction of full scale


def _pattern_env(n: int, segments: list[tuple[float, float]], rng: np.random.Generator) -> np.ndarray:
    """Cyclic on/off envelope from (duration_s, level) segments, random start phase, 5 ms edges."""
    cycle = sum(d for d, _ in segments)
    offset = rng.uniform(0, cycle)
    t = (np.arange(n) / SAMPLE_RATE + offset) % cycle
    env = np.zeros(n)
    start = 0.0
    for dur, level in segments:
        env[(t >= start) & (t < start + dur)] = level
        start += dur
    k = max(1, int(0.005 * SAMPLE_RATE))
    return np.convolve(env, np.ones(k) / k, mode="same")


def _noise(n: int, rng: np.random.Generator, tilt: float = 0.5) -> np.ndarray:
    """Unit-RMS coloured noise with a 1/f**tilt amplitude spectrum."""
    spec = rng.standard_normal(n // 2 + 1) + 1j * rng.standard_normal(n // 2 + 1)
    f = np.maximum(np.arange(n // 2 + 1), 1)
    spec *= 1.0 / f**tilt
    x = np.fft.irfft(spec, n)
    return x / (np.sqrt(np.mean(x**2)) + 1e-12)


def _tone(f_inst: np.ndarray) -> np.ndarray:
    return np.sin(2 * np.pi * np.cumsum(f_inst) / SAMPLE_RATE)


def _beeps(n, f0, on, off, count, pause, rng):
    segs = []
    for i in range(count):
        segs.append((on, 1.0))
        segs.append((off if i < count - 1 else pause, 0.0))
    env = _pattern_env(n, segs, rng)
    return env * _tone(np.full(n, f0)), env


def _band(n, rng, lo, hi):
    """Unit-RMS noise between lo and hi Hz with soft edges."""
    f = np.fft.rfftfreq(n, 1 / SAMPLE_RATE)
    gain = 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 8)
    x = np.fft.irfft(np.fft.rfft(rng.standard_normal(n)) * gain, n)
    return x / (np.sqrt(np.mean(x**2)) + 1e-12)


def _weight_valve(n, rng):
    """Indian cooker with a weight: a rush of steam, loud at once, spluttering, with little or no clear note."""
    env = _pattern_env(n, [(rng.uniform(1.5, 4.0), 1.0), (rng.uniform(0.8, 2.5), 0.0)], rng)
    t = np.arange(n) / SAMPLE_RATE
    splutter = 1 + rng.uniform(0.1, 0.5) * np.sin(2 * np.pi * rng.uniform(9, 24) * t + np.cumsum(rng.standard_normal(n)) * 0.01)
    f = rng.uniform(1500, 3400) * (1 + 0.02 * np.sin(2 * np.pi * rng.uniform(3, 9) * t))
    return env * splutter * (_band(n, rng, rng.uniform(1100, 2200), 3900) + rng.uniform(0.0, 1.6) * _tone(f)), env


def _cooker_whistle(n, rng):
    f0 = rng.uniform(2650, 3350)
    t = np.arange(n) / SAMPLE_RATE
    wobble = 0.04 * np.sin(2 * np.pi * rng.uniform(5, 8) * t + rng.uniform(0, 6.28))
    env = _pattern_env(n, [(rng.uniform(1.2, 1.8), 1.0), (rng.uniform(0.4, 0.7), 0.0)], rng)
    sig = _tone(f0 * (1 + wobble)) + 0.15 * _noise(n, rng, tilt=0.0)
    return env * sig, env


def _smoke_alarm(n, rng):
    on = rng.uniform(0.18, 0.25)
    return _beeps(n, rng.uniform(2900, 3300), on, on, 3, 1.0 + on, rng)


def _microwave(n, rng):
    on = rng.uniform(0.22, 0.28)
    return _beeps(n, rng.uniform(2000, 2400), on, on, 3, 1.5, rng)


def _any_knock(n, rng):
    """Wooden doors, hollow doors and metal gates."""
    return _knock(n, rng, rng.uniform(110, 420), rng.random() < 0.35, int(rng.integers(2, 6)))


def _knock(n, rng, f0=None, metal=False, hits=4):
    sig, env = np.zeros(n), np.zeros(n)
    f0 = f0 or rng.uniform(170, 230)
    t0 = -rng.uniform(0, 1.5)
    while t0 < n / SAMPLE_RATE:
        gap = rng.uniform(0.16, 0.32)
        for k in range(hits):
            s = int((t0 + k * gap) * SAMPLE_RATE)
            a, b = max(s, 0), min(s + int(0.25 * SAMPLE_RATE), n)
            if a >= b:
                continue
            tt = (np.arange(a, b) - s) / SAMPLE_RATE
            d = np.exp(-tt / (0.06 if metal else 0.022))
            hit = sum(g * np.sin(2 * np.pi * f0 * r * tt) for r, g in ((1, 1), (2.3, 0.6), (4.1, 0.5 if metal else 0.15)))
            sig[a:b] += rng.uniform(0.7, 1) * d * (hit + 0.5 * rng.standard_normal(b - a) * np.exp(-tt / 0.004))
            env[a:b] = np.maximum(env[a:b], np.exp(-tt / 0.12))
        t0 += 6 * gap + rng.uniform(0.4, 1.2)
    return sig, env


def _water(n, rng):
    """A tap or an overflowing tank: steady splash with bubbling."""
    x = _band(n, rng, rng.uniform(250, 900), rng.uniform(2200, 3900))
    bubbles = np.abs(_band(n, rng, 6, rng.uniform(20, 60)))
    return x * (0.6 + 0.4 * bubbles / bubbles.max() * 3), np.ones(n)


def _rain(n, rng):
    x = _band(n, rng, rng.uniform(300, 1200), 3900) * 0.5
    drops = rng.random(n) < rng.uniform(40, 250) / SAMPLE_RATE
    x += np.convolve(drops * rng.exponential(2.0, n), np.exp(-np.arange(40) / 8) * np.cos(np.arange(40) * rng.uniform(0.8, 2.4)), "same")
    if rng.random() < 0.4:
        x += rng.uniform(0.5, 1.5) * _band(n, rng, 20, 110)  # distant thunder
    return x, np.ones(n)


def _calling_bell(n, rng):
    """Calling bells common in Chennai flats: bird chirp, electric buzzer, short electronic tune."""
    kind, t = rng.integers(3), np.arange(n) / SAMPLE_RATE
    if kind == 0:
        env = _pattern_env(n, [(rng.uniform(0.05, 0.11), 1.0), (rng.uniform(0.03, 0.08), 0.0)], rng)
        env = env * (_pattern_env(n, [(rng.uniform(0.6, 1.4), 1.0), (rng.uniform(0.2, 0.7), 0.0)], rng) > 0.5)
        sweep = rng.uniform(300, 900) * np.sin(2 * np.pi * rng.uniform(8, 16) * t)
        return env * _tone(rng.uniform(1900, 3000) + sweep), env
    if kind == 1:
        env = _pattern_env(n, [(rng.uniform(0.6, 2.0), 1.0), (rng.uniform(0.5, 1.2), 0.0)], rng)
        phase = np.cumsum(np.full(n, rng.uniform(95, 480))) / SAMPLE_RATE
        return env * (np.sign(np.sin(2 * np.pi * phase)) + 0.3 * _band(n, rng, 800, 3500)), env
    notes = rng.choice([523, 587, 659, 698, 784, 880, 988, 1047, 1175, 1319], int(rng.integers(5, 10)))
    step = rng.uniform(0.12, 0.3)
    f = notes[(t / step).astype(int) % len(notes)] * float(rng.choice([1, 2]))
    d = np.exp(-(t % step) / (step * 1.2))
    return d * (_tone(f) + 0.3 * _tone(2 * f)), np.maximum(d, 0.2)


def _doorbell(n, rng):
    sig = np.zeros(n)
    env = np.zeros(n)
    cycle = rng.uniform(1.8, 2.3)
    t0 = -rng.uniform(0, cycle)
    while t0 < n / SAMPLE_RATE:
        for note_t, f in ((0.0, 659.0), (0.45, 523.0)):
            s = int(round((t0 + note_t) * SAMPLE_RATE))
            length = int(0.5 * SAMPLE_RATE)
            a, b = max(s, 0), min(s + length, n)
            if a >= b:
                continue
            tt = (np.arange(a, b) - s) / SAMPLE_RATE
            decay = np.exp(-tt / 0.18)
            attack = np.minimum(tt / 0.004, 1.0)
            note = np.sin(2 * np.pi * f * tt) + 0.3 * np.sin(2 * np.pi * 2 * f * tt)
            sig[a:b] += note * decay * attack
            env[a:b] = np.maximum(env[a:b], decay * attack)
        t0 += cycle
    return sig, env


def _baby_cry(n, rng):
    f0 = rng.uniform(350, 550)
    t = np.arange(n) / SAMPLE_RATE
    on, off = rng.uniform(0.7, 0.95), rng.uniform(0.25, 0.4)
    env = _pattern_env(n, [(on, 1.0), (off, 0.0)], rng)
    phase_in_burst = (t + rng.uniform(0, on + off)) % (on + off)
    contour = 1.0 - 0.15 * np.clip(phase_in_burst / on, 0, 1)
    vibrato = 0.05 * np.sin(2 * np.pi * rng.uniform(5, 6) * t)
    f = f0 * contour * (1 + vibrato)
    phase = 2 * np.pi * np.cumsum(f) / SAMPLE_RATE
    sig = np.zeros(n)
    for k in range(1, rng.integers(6, 9)):
        sig += np.sin(k * phase) / k**0.8
    return env * sig, env


def _background(n, rng):
    rms = rng.uniform(0.01, 0.10)
    x = rms * _noise(n, rng, tilt=rng.uniform(0.3, 1.0))
    if rng.random() < 0.4:  # mains hum
        t = np.arange(n) / SAMPLE_RATE
        for k in (1, 2, 3):
            x += rng.uniform(0.005, 0.03) / k * np.sin(2 * np.pi * 50 * k * t + rng.uniform(0, 6.28))
    for _ in range(rng.poisson(0.4 * n / SAMPLE_RATE)):  # clatter-like clicks
        s = int(rng.integers(0, max(1, n - 200)))
        length = int(rng.uniform(0.005, 0.02) * SAMPLE_RATE)
        tt = np.arange(min(length, n - s))
        x[s : s + len(tt)] += rng.uniform(0.15, 0.5) * rng.standard_normal(len(tt)) * np.exp(-tt / (length / 4))
    return x


_GENERATORS = {
    "cooker_whistle": _cooker_whistle,
    "smoke_alarm": _smoke_alarm,
    "microwave_beep": _microwave,
    "doorbell": _doorbell,
    "baby_cry": _baby_cry,
    "door_knock": _knock,
    "water_running": _water,
    "rain": _rain,
}


# Indian versions, used half of the time when training (variety=True). Demos keep the plain, predictable ones.
_VARIANTS = {"cooker_whistle": _weight_valve, "doorbell": _calling_bell, "door_knock": _any_knock}


def render(sound: str, duration_s: float, snr_db: float, rng: np.random.Generator, return_mask: bool = False,
           variety: bool = False):
    """Render `duration_s` seconds of `sound` plus ambient noise at `snr_db`. Returns int16 mono.
    With return_mask=True returns (audio, mask) where mask marks samples where the sound is audible."""
    if sound not in SOUNDS:
        raise ValueError(f"unknown sound {sound!r}")
    n = int(round(duration_s * SAMPLE_RATE))
    mask = np.zeros(n, dtype=bool)
    if sound == "background":
        x = _background(n, rng)
    else:
        gen = _VARIANTS[sound] if variety and sound in _VARIANTS and rng.random() < 0.5 else _GENERATORS[sound]
        sig, env = gen(n, rng)
        sig = sig / (np.max(np.abs(sig)) + 1e-12) * rng.uniform(0.25, 0.6)
        on = env > 0.5
        sig_rms = np.sqrt(np.mean(sig[on] ** 2)) if on.any() else np.sqrt(np.mean(sig**2)) + 1e-9
        noise = _noise(n, rng, tilt=0.5) * sig_rms / (10 ** (snr_db / 20))
        x = sig + noise
        mask = env > 0.1
    peak = np.max(np.abs(x))
    if peak > _PEAK_LIMIT:
        x = x * (_PEAK_LIMIT / peak)
    out = np.round(x * 32767).astype(np.int16)
    return (out, mask) if return_mask else out
