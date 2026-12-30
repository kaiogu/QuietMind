#!/usr/bin/env python3
"""Rebuild every bell in the app from source, match their loudness, and check that silence is silent.

Usage: build_bells.py /path/to/VCSL OUT_DIR      (VCSL: https://github.com/sgossner/VCSL, CC0)
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import bilinear, lfilter

import bellclean
import bowlsynth

RATE = bellclean.RATE
STRUCK = "Idiophones/Struck Idiophones"
LOUDNESS = -17.0     # loudest 400 ms, LUFS; the same for every bell so switching never startles
CEILING = -1.5       # dBFS

# name: (recording or None for a modelled bell, longest length in seconds)
BELLS = {
    "gong_deep": (f"{STRUCK}/Gong 1/gong_f.wav", 28),
    "gong_warm": (f"{STRUCK}/Gong 1/gong_2_f.wav", 24),
    "chime": (f"{STRUCK}/Hand Chimes/sus_E3_r01_main.wav", 16),
    "bowl_large": (None, 34),
    "bowl_small": (None, 24),
    "tingsha": (None, 14),
}


def k_weight(x):
    """ITU-R BS.1770 weighting."""
    def shelf():
        f0, g, q = 1681.974450955533, 3.999843853973347, 0.7071752369554196
        k, vh = np.tan(np.pi * f0 / RATE), 10 ** (g / 20)
        vb, a0 = vh ** 0.4996667741545416, 1 + k / q + k * k
        return ([(vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0],
                [1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0])

    def highpass():
        f0, q = 38.13547087602444, 0.5003270373238773
        k = np.tan(np.pi * f0 / RATE)
        a0 = 1 + k / q + k * k
        return [1, -2, 1], [1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0]
    for b, a in (shelf(), highpass()):
        x = lfilter(b, a, x, axis=0)
    return x


def loudness(x):
    n = int(0.4 * RATE)
    power = np.cumsum((k_weight(x) ** 2).sum(axis=1))
    return -0.691 + 10 * np.log10((power[n:] - power[:-n]).max() / n)


def build(job):
    name, source, seconds, library, out = job
    if source:
        y, at = bellclean.clean(bellclean.load(str(Path(library) / source)))
    else:
        y, at = bowlsynth.render(name), 0
    y = bellclean.finish(y, at, seconds - 0.1)
    y *= 10 ** ((LOUDNESS - loudness(y)) / 20)
    y *= min(1.0, 10 ** (CEILING / 20) / np.abs(y).max())
    # Whole seconds, so that the lengths in Bell.kt are exact and the timer can plan around them.
    y = np.vstack([y, np.zeros((-len(y) % RATE, 2))])
    path = Path(out) / f"{name}.flac"
    # 16 bit without dither on purpose: dither is a constant hiss, and would start and stop with the bell.
    sf.write(path, np.round(y * 32767).astype(np.int16), RATE, subtype="PCM_16", format="FLAC")
    return check(path)


def check(path):
    pcm, _ = sf.read(path, dtype="int16", always_2d=True)
    x = pcm / 32768
    db = lambda v: 20 * np.log10(max(float(v), 1e-7))
    tail = x[-int(0.25 * RATE):]
    edge = max(np.abs(np.diff(pcm[:int(0.002 * RATE)].astype(int), axis=0)).max(), 0)
    ok = not pcm[:32].any() and not pcm[-1024:].any() and db(np.abs(tail).max()) < -80
    return (f"{path.name:18s} {len(x) / RATE:5.1f}s {path.stat().st_size / 1e6:5.2f}MB "
            f"{loudness(x):6.1f}LUFS peak {db(np.abs(x).max()):5.1f} "
            f"last 250ms {db(np.abs(tail).max()):7.1f}dBFS first step {edge:4d}  {'OK' if ok else 'FAIL'}"), ok


if __name__ == "__main__":
    library, out = sys.argv[1:3]
    Path(out).mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor() as pool:
        results = list(pool.map(build, [(n, s, sec, library, out) for n, (s, sec) in BELLS.items()]))
    print("\n".join(line for line, _ in results))
    sys.exit(0 if all(ok for _, ok in results) else 1)
