"""Procedural comic sound effects & upbeat synth bed for Lost in the Scrollverse (32.0s @ 44.1kHz stereo).

100% original mathematical audio synthesis via Python stdlib (math/struct/wave) — zero external licensed samples.
"""

from __future__ import annotations

import math
import os
import random
import struct
import wave

SAMPLE_RATE = 44100
DURATION_SEC = 32.0
NUM_SAMPLES = int(SAMPLE_RATE * DURATION_SEC)


def _clamp(v: float) -> float:
    return -0.96 if v < -0.96 else (0.96 if v > 0.96 else v)


def _add_tone(
    buf_l: list[float],
    buf_r: list[float],
    start_s: float,
    dur_s: float,
    f0: float,
    f1: float,
    amp: float,
    wave_type: str = "sine",
    pan: float = 0.0,
    attack_s: float = 0.008,
) -> None:
    i0 = max(0, int(start_s * SAMPLE_RATE))
    i1 = min(NUM_SAMPLES, int((start_s + dur_s) * SAMPLE_RATE))
    gl = amp * (0.707 * (1.0 - pan))
    gr = amp * (0.707 * (1.0 + pan))
    phase = 0.0
    total_n = max(1, i1 - i0)
    atk_n = max(1, int(attack_s * SAMPLE_RATE))
    for k, idx in enumerate(range(i0, i1)):
        u = k / float(total_n)
        freq = f0 + (f1 - f0) * u
        phase += 2.0 * math.pi * freq / SAMPLE_RATE
        env_atk = min(1.0, k / float(atk_n))
        env_dec = (1.0 - u) ** 1.65
        env = env_atk * env_dec
        if wave_type == "tri":
            raw = 2.0 * abs(2.0 * ((phase / (2.0 * math.pi)) % 1.0) - 1.0) - 1.0
        elif wave_type == "square":
            raw = 0.65 if math.sin(phase) >= 0 else -0.65
        else:
            raw = math.sin(phase)
        val = raw * env
        buf_l[idx] += val * gl
        buf_r[idx] += val * gr


def _add_whoosh(
    buf_l: list[float],
    buf_r: list[float],
    start_s: float,
    dur_s: float,
    amp: float,
    pan: float = 0.0,
    seed: int = 1,
) -> None:
    rng = random.Random(seed)
    i0 = max(0, int(start_s * SAMPLE_RATE))
    i1 = min(NUM_SAMPLES, int((start_s + dur_s) * SAMPLE_RATE))
    gl = amp * (0.707 * (1.0 - pan))
    gr = amp * (0.707 * (1.0 + pan))
    lp = 0.0
    total_n = max(1, i1 - i0)
    for k, idx in enumerate(range(i0, i1)):
        u = k / float(total_n)
        env = math.sin(math.pi * u) ** 1.4
        cutoff = 0.04 + 0.24 * math.sin(math.pi * u)
        n = rng.uniform(-1.0, 1.0)
        lp = lp + cutoff * (n - lp)
        val = lp * env
        buf_l[idx] += val * gl
        buf_r[idx] += val * gr


def generate_scrollverse_wav(out_wav: str) -> str:
    os.makedirs(os.path.dirname(os.path.abspath(out_wav)), exist_ok=True)
    buf_l = [0.0] * NUM_SAMPLES
    buf_r = [0.0] * NUM_SAMPLES

    # Scene 1 (0-4s): Phone drop thump, Buzz x2, Swipe whoosh, Portal riser, Boom
    _add_tone(buf_l, buf_r, 0.22, 0.18, 175.0, 58.0, 0.36, "sine", 0.0, 0.004)
    _add_tone(buf_l, buf_r, 0.30, 0.10, 520.0, 780.0, 0.14, "tri", -0.2)
    # BUZZ! x2
    for bt in (1.15, 1.65):
        _add_tone(buf_l, buf_r, bt, 0.22, 135.0, 118.0, 0.16, "square", 0.15)
        _add_tone(buf_l, buf_r, bt, 0.12, 880.0, 960.0, 0.08, "sine", -0.15)
    # SWIPE + Portal Zoom + Impact
    _add_whoosh(buf_l, buf_r, 2.25, 0.35, 0.26, 0.0, seed=11)
    _add_tone(buf_l, buf_r, 2.65, 1.25, 180.0, 740.0, 0.18, "tri", 0.0, 0.12)
    _add_tone(buf_l, buf_r, 3.88, 0.28, 135.0, 42.0, 0.44, "sine", 0.0, 0.003)
    _add_whoosh(buf_l, buf_r, 3.86, 0.22, 0.32, 0.0, seed=12)

    # Scene 2 (4-10s): Tunnel whooshes + stepped counter pop blips (12 -> 47 -> 128 -> 247)
    for k, wt in enumerate((4.6, 5.7, 6.9, 8.2, 9.3)):
        _add_whoosh(buf_l, buf_r, wt, 0.42, 0.22, -0.35 if k % 2 == 0 else 0.35, seed=20 + k)
    for k, (pt, freq) in enumerate(((4.4, 392.0), (5.6, 493.88), (7.1, 587.33), (8.7, 783.99))):
        _add_tone(buf_l, buf_r, pt, 0.14, freq * 0.85, freq, 0.22, "tri", 0.0, 0.005)
        _add_tone(buf_l, buf_r, pt, 0.09, freq * 1.5, freq * 2.0, 0.10, "sine", 0.0, 0.004)

    # Scene 3 (10-15s): Paper tear, accelerating playful clock ticks, bars transform chime
    _add_whoosh(buf_l, buf_r, 9.95, 0.26, 0.28, 0.0, seed=31)
    t_tick = 10.35
    step = 0.34
    idx = 0
    while t_tick < 13.75:
        freq = 1120.0 if idx % 2 == 0 else 860.0
        _add_tone(buf_l, buf_r, t_tick, 0.045, freq, freq * 0.72, 0.16, "tri", -0.18 if idx % 2 == 0 else 0.18, 0.002)
        t_tick += step
        step = max(0.11, step * 0.88)
        idx += 1
    _add_whoosh(buf_l, buf_r, 13.85, 0.35, 0.22, 0.0, seed=35)
    _add_tone(buf_l, buf_r, 14.0, 0.38, 440.0, 659.25, 0.18, "sine", 0.0, 0.02)

    # Scene 4 (15-21s): Bouncing category sticker bloops + proportional bar rise arpeggio
    for k in range(8):
        st = 15.18 + k * 0.24
        pitch = 360.0 + (k % 5) * 85.0
        _add_tone(buf_l, buf_r, st, 0.12, pitch * 0.75, pitch * 1.2, 0.15, "sine", (k % 3 - 1) * 0.32, 0.004)
    for k, note in enumerate((523.25, 587.33, 659.25, 783.99)):
        _add_tone(buf_l, buf_r, 17.85 + k * 0.22, 0.36, note, note, 0.17, "tri", (k - 1.5) * 0.18, 0.01)

    # Scene 5 (21-27s): Weekly / Monthly / Yearly Wrapped card slides + sparkle chord
    for k, ct in enumerate((21.35, 22.75, 24.15)):
        _add_whoosh(buf_l, buf_r, ct, 0.28, 0.23, (k - 1) * 0.3, seed=50 + k)
        _add_tone(buf_l, buf_r, ct + 0.06, 0.32, 523.25 * (1.12 ** k), 523.25 * (1.12 ** k), 0.16, "sine", 0.0, 0.008)
    _add_tone(buf_l, buf_r, 25.55, 0.55, 659.25, 987.77, 0.14, "sine", 0.0, 0.03)

    # Scene 6 (27-32s): Whirl riser -> comic BOOM! -> warm bright WrappiZ chord + sparkles
    _add_tone(buf_l, buf_r, 27.0, 1.45, 220.0, 880.0, 0.18, "tri", 0.0, 0.20)
    _add_whoosh(buf_l, buf_r, 28.15, 0.38, 0.28, 0.0, seed=60)
    _add_tone(buf_l, buf_r, 28.48, 0.40, 150.0, 44.0, 0.48, "sine", 0.0, 0.003)
    # Warm sunny major-7th comic chime on logo reveal
    for k, cf in enumerate((523.25, 659.25, 783.99, 987.77)):
        _add_tone(buf_l, buf_r, 28.56 + k * 0.04, 2.30, cf, cf, 0.13, "sine", (k - 1.5) * 0.16, 0.025)
    for k in range(5):
        _add_tone(buf_l, buf_r, 29.1 + k * 0.14, 0.22, 1174.66 + k * 140.0, 1318.51 + k * 150.0, 0.07, "sine", (k % 2 * 2 - 1) * 0.3, 0.006)

    with wave.open(out_wav, "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        frames = bytearray()
        for i in range(NUM_SAMPLES):
            l_s = int(_clamp(buf_l[i]) * 32767)
            r_s = int(_clamp(buf_r[i]) * 32767)
            frames.extend(struct.pack("<hh", l_s, r_s))
        wf.writeframes(bytes(frames))
    return out_wav


if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else r"d:\Github\Reelwrapp\scrollverse\renders\production\scrollverse_sfx.wav"
    print(f"AUDIO_GENERATED | path={generate_scrollverse_wav(out)}")
