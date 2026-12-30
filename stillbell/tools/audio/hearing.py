"""How loud a bell sounds to a person, through the speakers people use.

LUFS, the broadcast measure, is wrong for bells. It hardly accounts for how poorly we hear low tones, it does not know
that a phone cannot play them, and it does not know that a gong full of partials sounds louder than a bowl with three.
So this puts a model of each speaker in front of two models of hearing, and averages them, because they differ by a few
phon on single bells: Zwicker's (ISO 532-1) and Sottek's (ECMA-418-2). Zwicker's is known to make too much of low tones,
which CORRECTION puts right: with it, tones follow the equal-loudness contour of ISO 226:2003 at 60 phon.

The result is in phon. Ten more sounds twice as loud.
"""
import warnings

import numpy as np
from scipy.signal import butter, fftconvolve, firwin2, resample_poly, sosfreqz

warnings.filterwarnings("ignore", module="mosqito")
from mosqito.sq_metrics import loudness_ecma, loudness_zwtv  # noqa: E402

RATE = 48000
SECONDS = 2.0        # the loudest second of every bell is in here
BANDS = [20, 25, 31.5, 40, 50, 63, 80, 100, 125, 160, 200, 250, 315, 400, 500, 630, 800, 1000, 1250, 1600, 2000, 2500,
         3150, 4000, 5000, 6300, 8000, 10000, 12500]
CORRECTION = [3.4, -8.7, -11.4, -11.3, -10.2, -12.0, -11.1, -9.2, -9.1, -8.0, -6.7, -5.2, -3.4, -2.3, -1.4, -0.8, -0.1,
              -0.0, -2.5, -5.0, -2.3, -0.8, -2.4, -3.7, -5.1, -8.4, -9.2, -4.7, 10.1]
SOTTEK_1KHZ = [0.96, 1.69, 2.77, 4.47, 7.32]     # what his model says of a 1 kHz tone at 40, 50 ... 80 dB, thus phon
FREQS = np.geomspace(15, RATE / 2, 800)


def highpass(cutoff, order):
    response = sosfreqz(butter(order, cutoff, "high", fs=RATE, output="sos"), FREQS, fs=RATE)[1]
    return 20 * np.log10(np.abs(response) + 1e-9)


# name: (weight, frequency response in dB, plays mono, volume: dB SPL of a tone at -20 dBFS)
# The volumes are what makes the average bell comfortable on each. Phones differ, so there is a good and a usual one.
SPEAKERS = {
    "phone": (0.35, highpass(800, 2) + highpass(250, 2), True, 70),
    "good phone": (0.25, highpass(450, 2) + highpass(200, 2), False, 66),
    "bluetooth box": (0.20, highpass(75, 4), True, 63),
    "headphones": (0.20, 5 / (1 + (FREQS / 120) ** 2), False, 62),
}


def fir(freqs, gains_db):
    grid = np.concatenate([[0], np.geomspace(15, RATE / 2, 1500)])
    gains = np.interp(np.log(np.maximum(grid, 10)), np.log(freqs), gains_db)
    return firwin2(8191, grid, 10 ** (gains / 20), fs=RATE)


def loudest_second(sone, seconds):
    n = int(len(sone) / seconds)
    return max(np.convolve(sone, np.ones(n) / n, "valid").max(), 1e-9)


def zwicker(ear):
    ear = fftconvolve(ear, fir(BANDS, CORRECTION), "same")
    sone = loudest_second(loudness_zwtv(ear, RATE, field_type="free")[0], len(ear) / RATE)
    return 40 + 10 * np.log2(sone) if sone >= 1 else 40 * (sone + 0.0005) ** 0.35


def sottek(ear):
    sone = loudest_second(np.asarray(loudness_ecma(ear, RATE)[1]), len(ear) / RATE)
    slope = np.diff(np.log(SOTTEK_1KHZ))[[0, -1]] / 10
    known = np.log([SOTTEK_1KHZ[0] * np.exp(-20 * slope[0]), *SOTTEK_1KHZ, SOTTEK_1KHZ[-1] * np.exp(20 * slope[1])])
    return np.interp(np.log(sone), known, [20, 40, 50, 60, 70, 80, 100])


def phon(x, speaker):
    """Loudness of [x], which is stereo at 44.1 kHz: its loudest second, averaged over both ears."""
    _, response, mono, volume = SPEAKERS[speaker]
    x = resample_poly(x[:int(SECONDS * 44100)], 160, 147, axis=0)
    pascal = 2e-5 * 10 ** ((volume + 20) / 20)
    ears = [fftconvolve(ear, fir(FREQS, response), "same") * pascal for ear in ([x.mean(axis=1)] if mono else x.T)]
    return np.mean([model(ear) for model in (zwicker, sottek) for ear in ears])


def loudness(x):
    """Per speaker, and the weighted average that the bells are matched by."""
    each = {name: float(phon(x, name)) for name in SPEAKERS}
    return each, sum(SPEAKERS[name][0] * level for name, level in each.items())
