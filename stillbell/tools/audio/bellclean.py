#!/usr/bin/env python3
"""Clean a recording of a struck bell, bowl or gong so that it starts and ends in true silence.

Most bell samples have an audible noise floor: you hear the hiss switch on just before the strike and
switch off again when the file ends. A plain noise gate only moves that switch. A struck bell gives us
something better to work with, because after the strike every partial can only decay:

  1. learn the noise spectrum from the quietest stretch of the recording
  2. per frequency band, follow the partial's decay for as long as it is above the noise
  3. once it sinks into the noise, stop using the recording's level and keep the band falling at the
     rate it was already falling, so the ring-out carries on past the point where the noise took over
  4. land on exact digital zero with a long, smooth fade

With --knocks it also removes bumps and handling noise during the ring: a band that suddenly gets louder,
long after the strike, is not the bell. Not for gongs, whose upper partials do swell after the strike.

Usage: bellclean.py IN OUT.wav [--seconds N] [--start S] [--peak DBFS] [--knocks]
"""
import argparse
import subprocess

import numpy as np
import soundfile as sf
from scipy.ndimage import maximum_filter1d, minimum_filter1d, uniform_filter1d
from scipy.signal import butter, istft, sosfiltfilt, stft

RATE = 44100
WIN, HOP = 4096, 1024
FRAMES_PER_S = RATE / HOP


def load(path):
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", path, "-f", "f64le", "-ac", "2", "-ar", str(RATE), "-"],
        capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float64).reshape(-1, 2).copy()


def db(x):
    return 20 * np.log10(np.maximum(x, 1e-12))


def onset(x):
    """First sample of the strike: the earliest point that clearly leaves the pre-strike level."""
    env = maximum_filter1d(np.abs(x).max(axis=1), 64)
    return int(np.argmax(env > env.max() * 0.02))


def noise_profile(power):
    """Mean noise power per band, from the quietest second of that band (minimum statistics)."""
    n = max(4, int(FRAMES_PER_S))
    if power.shape[1] <= n:
        return power.min(axis=1)
    return uniform_filter1d(power, n, axis=1, mode="nearest").min(axis=1)


def knock_gain(power, seconds=3.0, margin_db=2.0):
    """Gain that keeps every band from rising again. The window is long enough to let a bowl pulse slowly."""
    n = int(seconds * FRAMES_PER_S)
    if power.shape[1] <= n:
        return np.ones_like(power)
    recent = maximum_filter1d(uniform_filter1d(power, 5, axis=1), n, axis=1, origin=(n - 1) // 2)
    ceiling = np.full_like(power, np.inf)
    ceiling[:, n:] = np.minimum.accumulate(recent[:, n:], axis=1) * 10 ** (margin_db / 10)
    return np.sqrt(np.minimum(1, ceiling / np.maximum(power, 1e-30)))


def decay_gain(power, noise, margin_db=9.0, slowest=4.0):
    """Gain per band and frame that removes the noise and extends each band's own decay."""
    bands, frames = power.shape
    smooth = uniform_filter1d(power, 9, axis=1, mode="nearest")
    clean = np.maximum(smooth - noise[:, None], 0)
    gain = clean / np.maximum(smooth, 1e-30)                     # Wiener
    level = 10 * np.log10(np.maximum(clean, 1e-30))
    floor = 10 * np.log10(np.maximum(noise, 1e-30))
    t = np.arange(frames) / FRAMES_PER_S
    for b in range(bands):
        above = level[b] > floor[b] + margin_db
        if not above.any():
            gain[b] = 0
            continue
        last = len(above) - 1 - int(np.argmax(above[::-1]))
        if last >= frames - 2:
            continue                                             # still ringing when the file ends
        first = max(0, last - int(3 * FRAMES_PER_S))
        fit = np.arange(first, last + 1)[above[first:last + 1]]
        slope = -20.0                                            # dB per second, if there is no fit
        if len(fit) > 12:
            slope = np.polyfit(t[fit], level[b, fit], 1)[0]
        slope = np.clip(slope, -90.0, -slowest)
        target = level[b, last] + slope * (t[last:] - t[last])
        actual = 10 * np.log10(np.maximum(smooth[b, last:], 1e-30))
        gain[b, last:] = np.minimum(1, 10 ** ((target - actual) / 20))
    # Neighbouring bands share a gain, otherwise isolated survivors twinkle ("musical noise").
    return uniform_filter1d(gain, 3, axis=0, mode="nearest")


def clean(x, knocks=False):
    x = sosfiltfilt(butter(2, 28, "highpass", fs=RATE, output="sos"), x, axis=0)
    start = onset(x)
    _, _, spec = stft(x.T, RATE, nperseg=WIN, noverlap=WIN - HOP)
    power = (np.abs(spec) ** 2).mean(axis=0)
    # The strike itself is broadband and must keep its bite, so learn and filter after it only.
    strike = int(start / HOP) + 6
    held = knock_gain(power[:, strike:]) if knocks else np.ones_like(power[:, strike:])
    ring = power[:, strike:] * held ** 2
    noise = noise_profile(ring) * 1.6
    gain = np.ones_like(power)
    gain[:, strike:] = decay_gain(ring, noise) * held
    blend = int(0.15 * FRAMES_PER_S)
    ramp = np.linspace(0, 1, blend)
    gain[:, strike:strike + blend] = 1 - ramp + ramp * gain[:, strike:strike + blend]
    _, y = istft(spec * gain, RATE, nperseg=WIN, noverlap=WIN - HOP)
    return y.T[:len(x)], start


def finish(y, start, seconds=None, peak_dbfs=-3.0):
    """Trim to the strike, fade to exact zero and normalise."""
    lead = int(0.004 * RATE)
    y = y[max(0, start - lead):].copy()
    ramp = 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, lead))
    y[:lead] *= ramp[:, None]
    peak = np.abs(y).max()
    env = np.sqrt(uniform_filter1d((y ** 2).mean(axis=1), 4096))
    audible = np.nonzero(env > peak * 10 ** (-72 / 20))[0]
    end = min(len(y), (audible[-1] if len(audible) else len(y)) + int(0.5 * RATE))
    if seconds:
        end = min(end, int(seconds * RATE))
    y = y[:end]
    # A fade over the last 45 % whose slope starts at zero: the ear hears a longer decay, not a fade.
    n = int(end * 0.45)
    y[-n:] *= (np.cos(np.linspace(0, np.pi / 2, n)) ** 2)[:, None] ** 1.5
    y = np.vstack([np.zeros((64, 2)), y, np.zeros((2048, 2))])
    return y * (10 ** (peak_dbfs / 20) / np.abs(y).max())


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("source")
    ap.add_argument("out")
    ap.add_argument("--seconds", type=float)
    ap.add_argument("--start", type=float, default=0)
    ap.add_argument("--peak", type=float, default=-3.0)
    ap.add_argument("--knocks", action="store_true")
    a = ap.parse_args()
    cleaned, at = clean(load(a.source)[int(a.start * RATE):], a.knocks)
    sf.write(a.out, finish(cleaned, at, a.seconds, a.peak), RATE, subtype="PCM_24")
