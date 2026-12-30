#!/usr/bin/env python3
"""Physically modelled singing bowls and tingsha.

A struck bowl is a sum of decaying modes. Each mode comes as a pair a fraction of a hertz apart, because
no hand-hammered bowl is perfectly round, and that pair is what makes a bowl slowly pulse. Nothing is
recorded, so there is no noise floor to remove.
"""
import numpy as np

RATE = 44100

# (frequency Hz, split Hz, relative level dB, seconds to fall 60 dB)
BOWLS = {
    "bowl_large": dict(contact_ms=6.0, seconds=34, modes=[
        (187.0, 0.55, 0, 42), (521.0, 0.95, -5, 25), (971.0, 1.45, -13, 13),
        (1523.0, 2.1, -22, 7.5), (2174.0, 2.9, -31, 4.2), (2925.0, 3.6, -38, 2.6)]),
    "bowl_small": dict(contact_ms=3.2, seconds=24, modes=[
        (418.0, 0.8, 0, 27), (1158.0, 1.5, -7, 14), (2141.0, 2.3, -15, 7.5),
        (3347.0, 3.2, -24, 4.0), (4758.0, 4.4, -32, 2.2)]),
}
# Two small cymbals tuned slightly apart and struck rim to rim, the second a moment after the first.
TINGSHA = dict(seconds=14, contact_ms=0.7, pairs=[(0.0, 1.0), (0.004, 1.0062)], modes=[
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
    # A felt mallet stays in contact for a few milliseconds, which softens the attack and the top end.
    pulse = np.sin(np.linspace(0, np.pi, max(3, int(contact_ms / 1000 * RATE))))
    pulse /= pulse.sum()
    size = len(out) + len(pulse)
    spectrum = np.fft.rfft(out, size, axis=0) * np.fft.rfft(pulse, size)[:, None]
    return np.fft.irfft(spectrum, size, axis=0)[:len(out)]


def render(name):
    rng = np.random.default_rng(7)
    if name != "tingsha":
        return strike(rng=rng, **BOWLS[name])
    out = np.zeros((int(TINGSHA["seconds"] * RATE), 2))
    for delay, detune in TINGSHA["pairs"]:
        hit = strike(TINGSHA["modes"], TINGSHA["contact_ms"], TINGSHA["seconds"], rng, detune)
        d = int(delay * RATE)
        out[d:] += hit[:len(out) - d]
    return out
