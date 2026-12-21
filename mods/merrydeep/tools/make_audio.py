"""Composes and synthesizes Merrydeep's town theme (our own tune, no samples).

Run:  python3 tools/make_audio.py      (needs: pip install numpy soundfile)

Writes two loops of the same 36 bars at 120 bpm (72 s): the full band, and the one that plays
after the first fuse, where the steel drum (it carries the tune) has gone missing. Every note is
mixed in with wrap-around, so ringing tails cross the loop point and the seam is silent.
"""
import os
import struct

import numpy as np
import soundfile as sf

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = "src/main/resources/assets/merrydeep/sounds/music"

SR = 44100
BEAT = 0.5
BARS = 36
N = int(BARS * 4 * BEAT * SR)
SCALE = [0, 2, 4, 5, 7, 9, 11]
ROOT = 62  # D4


def midi(degree):
    """Scale degree of D major, 1 = D4, 8 = D5, 0 = the C# below."""
    d = degree - 1
    return ROOT + 12 * (d // 7) + SCALE[d % 7]


def freq(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def marimba(f, vel):
    t = np.arange(int(0.9 * SR)) / SR
    s = np.sin(2 * np.pi * f * t) * np.exp(-t * 5.5)
    s += 0.35 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t * 22)
    s += 0.10 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t * 50)
    return vel * s * np.minimum(1, t / 0.002)


def steel_drum(f, vel):
    t = np.arange(int(1.3 * SR)) / SR
    vib = 1 + 0.0025 * np.sin(2 * np.pi * 6 * t)
    phase = 2 * np.pi * f * np.cumsum(vib) / SR
    s = np.sin(phase) * np.exp(-t * 3.2)
    s += 0.55 * np.sin(2.003 * phase) * np.exp(-t * 4.5)
    s += 0.28 * np.sin(3.01 * phase + 0.4) * np.exp(-t * 7)
    s += 0.12 * np.sin(4.17 * phase) * np.exp(-t * 14)
    return vel * s * np.minimum(1, t / 0.006)


def nylon(f, vel, seed):
    """Karplus-Strong pluck, one string period at a time."""
    period = max(2, int(round(SR / f)))
    buf = np.random.default_rng(seed).uniform(-1, 1, period)
    for _ in range(3):  # a soft fingertip, not a pick
        buf = (buf + np.roll(buf, 1)) / 2
    buf -= buf.mean()
    buf /= np.abs(buf).max()
    n = int(1.1 * SR)
    chunks = []
    for _ in range(n // period + 1):
        chunks.append(buf)
        buf = 0.994 * (0.55 * buf + 0.45 * np.roll(buf, 1))
    s = np.concatenate(chunks)[:n]
    s[-2000:] *= np.linspace(1, 0, 2000)
    s[:90] *= np.linspace(0, 1, 90)
    return vel * s


def shaker(vel, seed):
    t = np.arange(int(0.07 * SR)) / SR
    noise = np.diff(np.random.default_rng(seed).uniform(-1, 1, len(t) + 1))
    return vel * noise * np.sin(np.pi * t / t[-1]) ** 2


# ---- the tune: (beat, scale degree, loudness) over two bars each
A1 = [(0, 5, 1), (0.5, 9, .8), (1.5, 8, .9), (2.5, 6, .8), (3, 5, .7), (4, 3, 1), (5.5, 4, .8), (6, 6, .9), (7, 5, .7)]
A2 = [(0.5, 7, 1), (1, 9, .8), (2, 11, 1), (3.5, 9, .7), (4, 8, .9), (4.5, 6, .7), (5.5, 7, .8), (6.5, 5, .9)]
A3 = [(0, 6, 1), (0.5, 10, .8), (1.5, 9, .9), (2.5, 8, .8), (3, 6, .7), (4, 4, 1), (5.5, 5, .8), (6, 7, .9), (7, 9, .7)]
A4 = [(0, 8, 1), (1.5, 5, .8), (2, 6, .7), (3, 3, .8), (4, 1, 1), (5, 5, .6), (5.5, 8, .9)]
A5 = [(0, 8, 1), (1.5, 10, .8), (2, 9, .7), (3, 7, .8), (4, 8, 1), (5.5, 12, .9), (6, 8, .6)]
B1 = [(0, 6, .9), (1, 8, .8), (1.5, 10, .9), (3, 13, .9), (4, 12, .9), (5.5, 10, .8), (6.5, 7, .7)]
B2 = [(0, 11, .9), (1, 8, .8), (1.5, 6, .8), (3, 4, .8), (4, 5, .9), (5, 7, .8), (5.5, 9, .9), (7, 12, .8)]
B3 = [(0, 10, .9), (0.5, 8, .8), (1.5, 6, .8), (2.5, 8, .8), (4, 9, .9), (4.5, 7, .7), (5.5, 9, .8), (6.5, 11, .9)]
C1 = [(0, 12, .8), (0.5, 9, .7), (1, 7, .7), (2.5, 5, .8), (4, 11, .8), (4.5, 8, .7), (5, 6, .7), (6.5, 4, .8)]
C2 = [(0, 6, .8), (1.5, 7, .8), (2, 9, .8), (3.5, 10, .8), (4, 9, .9), (5.5, 7, .7), (7, 4, .6)]

FORM = [A1, A2, A3, A4, A1, A2, A3, A5, B1, B2, B3, B2, A1, A2, A3, A5, C1, C2]
# one chord per bar, as the degree of its root
CHORDS = [1, 3, 5, 6, 4, 2, 6, 1] + [1, 3, 5, 6, 4, 5, 5, 1] + [6, 3, 4, 5, 6, 2, 4, 5] + [1, 3, 5, 6, 4, 5, 5, 1] + [5, 4, 6, 5]
assert len(FORM) * 2 == BARS == len(CHORDS)

tracks = {name: np.zeros((N, 2)) for name in ("steel", "marimba", "guitar", "bass", "shaker")}


def add(track, beat, sound, pan):
    at = int(round(beat * BEAT * SR))
    idx = (at + np.arange(len(sound))) % N
    tracks[track][idx, 0] += sound * np.cos(pan * np.pi / 2)
    tracks[track][idx, 1] += sound * np.sin(pan * np.pi / 2)


def swing(beat):
    return beat + (0.07 if beat % 1 == 0.5 else 0)


for i, phrase in enumerate(FORM):
    for beat, degree, vel in phrase:
        add("steel", i * 8 + swing(beat), steel_drum(freq(midi(degree + 7)), 0.30 * vel), 0.58)

for bar, root in enumerate(CHORDS):
    start = bar * 4
    # marimba: a bubbling broken chord
    for k, (beat, step) in enumerate([(0, 0), (0.5, 4), (1, 2), (1.5, 7), (2.5, 4), (3, 2), (3.5, 4)]):
        add("marimba", start + swing(beat), marimba(freq(midi(root + step)), 0.24 if k else 0.32), 0.30)
    # guitar: off-beat strums
    for beat in (0.5, 1.5, 2.5, 3.5):
        for s, step in enumerate((0, 2, 4)):
            add("guitar", start + swing(beat) + s * 0.03, nylon(freq(midi(root + step)), 0.17, bar * 100 + int(beat * 10) + s), 0.72)
    # low plucked bass
    for beat, step, vel in ((0, 0, .5), (1.5, 4, .34), (2, 0, .44), (3, 4, .34)):
        add("bass", start + beat, nylon(freq(midi(root + step) - 24), vel, bar * 7 + int(beat * 2)), 0.5)
    for eighth in range(8):
        add("shaker", start + swing(eighth / 2), shaker(0.05 if eighth % 2 else 0.028, bar * 8 + eighth), 0.4)


def ogg_crc(data):
    crc = 0
    for b in data:
        crc = ((crc << 8) & 0xFFFFFFFF) ^ CRC[(crc >> 24) ^ b]
    return crc


CRC = []
for i in range(256):
    r = i << 24
    for _ in range(8):
        r = ((r << 1) ^ 0x04C11DB7 if r & 0x80000000 else r << 1) & 0xFFFFFFFF
    CRC.append(r)


def fix_serial(path):
    """The encoder picks a random stream number; pin it so the same tune is the same file."""
    data = bytearray(open(path, "rb").read())
    p = 0
    while p < len(data):
        assert data[p:p + 4] == b"OggS"
        segments = data[p + 26]
        size = 27 + segments + sum(data[p + 27:p + 27 + segments])
        data[p + 14:p + 18] = struct.pack("<I", 2026)
        data[p + 22:p + 26] = bytes(4)
        data[p + 22:p + 26] = struct.pack("<I", ogg_crc(data[p:p + size]))
        p += size
    open(path, "wb").write(data)


def write(name, parts, gain):
    mix = np.tanh(sum(tracks[p] for p in parts) * gain)
    path = f"{OUT}/{name}.ogg"
    os.makedirs(OUT, exist_ok=True)
    with sf.SoundFile(path, "w", SR, 2, format="OGG", subtype="VORBIS", compression_level=0.7) as f:
        for i in range(0, N, SR):  # libsndfile overflows its stack on very long Vorbis writes
            f.write(mix[i:i + SR])
    fix_serial(path)
    back, _ = sf.read(path)
    assert len(back) == N, "the loop must keep its exact length"
    seam = np.abs(back[0] - back[-1]).max()
    assert seam < 0.12, f"click at the loop point: {seam:.3f}"
    print(f"{path}: {N / SR:.0f} s, peak {np.abs(back).max():.2f}, rms {np.sqrt((back ** 2).mean()):.3f}, "
          f"seam {seam:.3f}, {os.path.getsize(path) // 1024} KB")


GAIN = 0.75
write("main_street", ["steel", "marimba", "guitar", "bass", "shaker"], GAIN)
write("main_street_missing", ["marimba", "guitar", "bass", "shaker"], GAIN)
