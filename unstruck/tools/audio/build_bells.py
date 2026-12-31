#!/usr/bin/env python3
"""Rebuild every bell in the app from source, match their loudness, and check that silence is silent.

Usage: build_bells.py SOURCES OUT_DIR

SOURCES holds two folders:
  vcsl/     https://github.com/sgossner/VCSL (CC0)
  jambati/  https://zenodo.org/records/25522840 (CC BY 4.0, Dmytro Hontarenko / JAMBATI, so credit is required)
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
import soundfile as sf

import bellclean
import hearing
import tingsha

RATE = bellclean.RATE
STRUCK = "vcsl/Idiophones/Struck Idiophones"
JAMBATI = "jambati/hand-forged-nepalese-jambati-singing-bowl"
LOUDNESS = 67.0      # phon, see hearing.py; the same for every bell, so that none startles and none is missed
CEILING = -1.5       # dBFS

# name: (recording or None for a modelled bell, stretch to use in seconds, longest length in seconds)
BELLS = {
    "gong_deep": (f"{STRUCK}/Gong 1/gong_f.wav", None, 28),
    "gong_warm": (f"{STRUCK}/Gong 1/gong_2_f.wav", None, 24),
    "chime": (f"{STRUCK}/Hand Chimes/sus_E3_r01_main.wav", None, 16),
    "bowl_large": (f"{JAMBATI}-164-4-hz-e3-205-mm-0109201094.wav", (1.6, 26.9), 20),
    # Struck twice; this is the first strike and the rest after it.
    "bowl_small": (f"{JAMBATI}-342-3-hz-f4-132-mm-0109130484.wav", (1.1, 15.8), 15),
    "tingsha": (None, None, 14),
}


def match(y):
    """The gain that makes a bell sound as loud as the others."""
    gain = 0.0
    for _ in range(2):
        gain += LOUDNESS - hearing.loudness(y * 10 ** (gain / 20))[1]
    y = y * 10 ** (gain / 20)
    if np.abs(y).max() > 10 ** (CEILING / 20):
        raise ValueError("cannot be as loud as the others without clipping, lower LOUDNESS")
    return y


def build(job):
    name, source, stretch, seconds, sources, out = job
    if source:
        x = bellclean.load(str(Path(sources) / source))
        if stretch:
            x = x[int(stretch[0] * RATE):int(stretch[1] * RATE)]
        y, at = bellclean.clean(x, knocks=name.startswith("bowl"))
    else:
        y, at = tingsha.render(), 0
    y = bellclean.finish(y, at, seconds - 0.1)
    y = match(y)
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
    each, average = hearing.loudness(x)
    return (f"{path.name:18s} {len(x) / RATE:5.1f}s {path.stat().st_size / 1e6:5.2f}MB "
            f"{average:5.1f} phon ({', '.join(f'{name} {level:.0f}' for name, level in each.items())}) "
            f"peak {db(np.abs(x).max()):5.1f} "
            f"last 250ms {db(np.abs(tail).max()):7.1f}dBFS first step {edge:4d}  {'OK' if ok else 'FAIL'}"), ok


if __name__ == "__main__":
    sources, out = sys.argv[1:3]
    Path(out).mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor() as pool:
        results = list(pool.map(build, [(n, *bell, sources, out) for n, bell in BELLS.items()]))
    print("\n".join(line for line, _ in results))
    sys.exit(0 if all(ok for _, ok in results) else 1)
