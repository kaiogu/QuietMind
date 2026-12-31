#!/usr/bin/env python3
"""Physically modelled tingsha, because no free recording was clean enough.

A struck cymbal is a sum of decaying modes. Each mode comes as a pair a few hertz apart, because nothing made
by hand is perfectly round, and the pair is what makes it shimmer. Nothing is recorded, so there is no noise
floor to remove.
"""
import numpy as np

RATE = 44100

# modes: (frequency Hz, split Hz, relative level dB, seconds to fall 60 dB)
# Two small cymbals tuned slightly apart and struck rim to rim, the second a moment after the first.
TINGSHA = dict(seconds=14, contact_ms=0.15, pairs=[(0.0, 1.0), (0.004, 1.0062)], modes=[
    (2217.0, 1.7, 0, 15), (5316.0, 2.6, -9, 7), (6014.0, 3.4, -14, 5), (9480.0, 5.0, -21, 2.4)])


def strike(modes, contact_ms, seconds, rng, detune=1.0):
    t = np.arange(int(seconds * RATE)) / RATE
    out = np.zeros((len(t), 2))
    for i, (freq, split, level, t60) in enumerate(modes):
        for side, sign in enumerate((-1, 1)):
            f = (freq + sign * split / 2) * detune
            angle = np.pi / 4 + sign * (0.16 + 0.05 * i)         # the pair sits slightly apart in stereo
            decay = 6.91 / (t60 * (1 + sign * 0.04))
            wave = np.exp(-decay * t) * np.sin(2 * np.pi * f * t + rng.uniform(0, 0.4))
            amp = 10 ** (level / 20) * (1.0 if side == 0 else 0.26 + 0.05 * i)
            out += amp * wave[:, None] * np.array([np.cos(angle), np.sin(angle)])
    # The two rims stay in contact for a moment, which softens the top end. Any longer and it cancels the main tone.
    pulse = np.sin(np.linspace(0, np.pi, max(3, int(contact_ms / 1000 * RATE))))
    pulse /= pulse.sum()
    size = len(out) + len(pulse)
    spectrum = np.fft.rfft(out, size, axis=0) * np.fft.rfft(pulse, size)[:, None]
    return np.fft.irfft(spectrum, size, axis=0)[:len(out)]


def render():
    rng = np.random.default_rng(7)
    out = np.zeros((int(TINGSHA["seconds"] * RATE), 2))
    for delay, detune in TINGSHA["pairs"]:
        hit = strike(TINGSHA["modes"], TINGSHA["contact_ms"], TINGSHA["seconds"], rng, detune)
        d = int(delay * RATE)
        out[d:] += hit[:len(out) - d]
    return out
