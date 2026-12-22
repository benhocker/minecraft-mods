"""Synthesizes all of Don't Wake It's sound. No samples, no recordings.

Run:  python3 tools/make_audio.py      (needs: pip install numpy soundfile)
Everything is mono, so the game can place it somewhere in the world.
"""
import os
import struct

import numpy as np
import soundfile as sf

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = "src/main/resources/assets/dontwakeit/sounds"
SR = 44100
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


def encode(name, samples):
    """Writes sounds/<name>.ogg and returns what a player will actually hear, decoded again."""
    path = f"{OUT}/{name}.ogg"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with sf.SoundFile(path, "w", SR, samples.ndim, format="OGG", subtype="VORBIS", compression_level=0.7 if samples.ndim == 2 else 0.2) as f:
        for i in range(0, len(samples), SR):  # libsndfile overflows its stack on very long Vorbis writes
            f.write(samples[i:i + SR])
    fix_serial(path)
    back, _ = sf.read(path)
    assert len(back) == len(samples), "the length must survive encoding"
    peak = np.abs(back).max()
    assert peak < 0.99, f"{name} clips: {peak:.2f}"
    print(f"{path}: {len(back) / SR:.1f} s, peak {peak:.2f}, rms {np.sqrt((back ** 2).mean()):.3f}, {os.path.getsize(path) // 1024} KB")
    return back


def seconds(n):
    return np.arange(int(n * SR)) / SR


def swell(x, power):
    """Up and down again as x goes from 0 to 1. Clipped, since sin(pi) can come out just under zero."""
    return np.maximum(0, np.sin(np.pi * x)) ** power


def write_sound(name, s, peak):
    s = s - s.mean()
    fade = min(len(s) // 4, 400)                       # no click at either end
    s[:40] *= np.linspace(0, 1, 40)
    s[-fade:] *= np.linspace(1, 0, fade)
    encode(name, s / np.abs(s).max() * peak)


def shape_noise(rng, n, curve):
    """Noise with a given loudness at each frequency."""
    spectrum = np.fft.rfft(rng.normal(size=n))
    s = np.fft.irfft(spectrum * curve(np.fft.rfftfreq(n, 1 / SR)), n)
    return s / np.abs(s).max()


def formants(f, peaks):
    """How loudly a throat passes frequency f, given (center, width, loudness) for each resonance."""
    return sum(g / (1 + ((f - c) / w) ** 2) for c, w, g in peaks)


def mix_at(out, at, s):
    i = int(at * SR)
    n = min(len(s), len(out) - i)
    if n > 0:
        out[i:i + n] += s[:n]


def room(rng, s, size, wet):
    """Stone, and a lot of it: a burst of dying noise as the echo."""
    n = int(size * SR)
    echo = shape_noise(rng, n, lambda f: 1 / (1 + (f / 2500) ** 2)) * np.exp(-6 * np.arange(n) / n)
    echo /= np.sqrt((echo ** 2).sum())
    size = 1 << (len(s) + n).bit_length()
    return s + wet * np.fft.irfft(np.fft.rfft(s, size) * np.fft.rfft(echo, size), size)[:len(s)]


def shriek(t, notes, bend, rng):
    """A cluster of raw buzzing notes that lurch upward together."""
    out = np.zeros(len(t))
    for f in notes:
        phase = 2 * np.pi * np.cumsum(f * bend * (1 + 0.02 * np.sin(2 * np.pi * rng.uniform(9, 14) * t + rng.uniform(0, 6)))) / SR
        out += sum(np.sin(h * phase) / h for h in range(1, 9))
    return out / len(notes)


def boom(t, f):
    return np.sin(2 * np.pi * np.cumsum(f * (1 + 2.5 * np.exp(-t * 30))) / SR) * np.exp(-t * 5)


def low(cut, power=2):
    return lambda f: 1 / (1 + (f / cut) ** power)


def groan():
    """The sleeper turning over: a very low voice, too big for a throat, sliding and settling, and grit falling after."""
    rng = np.random.default_rng(1)
    t = seconds(7)
    x = t / t[-1]
    f0 = 41 * (1 + 0.35 * swell(np.minimum(1, x * 1.5), 1) - 0.25 * x) * (1 + 0.05 * np.sin(2 * np.pi * 5.1 * t) * x)
    phase = 2 * np.pi * np.cumsum(f0) / SR
    s = sum(formants(h * 41, [(130, 60, 1), (330, 90, .6), (640, 160, .25)]) * np.sin(h * phase + h) for h in range(1, 28)) * swell(x, 0.7)
    s += 0.7 * shape_noise(rng, len(t), low(140)) * swell(x, 1.2)
    grit = np.zeros(len(t))
    for _ in range(60):
        k = seconds(rng.uniform(0.01, 0.04))
        mix_at(grit, rng.uniform(3.5, 6.6), shape_noise(rng, len(k), lambda f: f / (900 + f)) * np.exp(-k * 120) * rng.uniform(0.05, 0.3))
    return room(rng, np.tanh(1.4 * s / np.abs(s).max()) + grit, 2.2, 0.8)


def pick(seed):
    """Iron on stone down a long tunnel."""
    rng = np.random.default_rng(seed)
    t = seconds(1.6)
    f = rng.uniform(0.94, 1.06)
    ring = sum(g * np.sin(2 * np.pi * m * f * t) * np.exp(-t * d) for m, d, g in ((1870, 16, 1), (2790, 22, .7), (4410, 34, .4), (760, 26, .6)))
    crack = shape_noise(rng, len(t), lambda f: f / (700 + f)) * np.exp(-t * 60)
    return room(rng, ring + 1.6 * crack + 0.8 * np.sin(2 * np.pi * 95 * t) * np.exp(-t * 30), 1.4, 0.9)


def heartbeat():
    t = seconds(0.75)
    out = np.zeros(len(t))
    k = seconds(0.2)
    for at, g in ((0.0, 1), (0.24, 0.75)):
        mix_at(out, at, g * np.sin(2 * np.pi * np.cumsum(46 + 40 * np.exp(-k * 40)) / SR) * np.exp(-k * 17))
    return np.tanh(2 * out)


def breath(seed):
    """Out, slowly, through a throat full of dust."""
    rng = np.random.default_rng(seed)
    t = seconds(rng.uniform(1.5, 2.1))
    x = t / t[-1]
    air = shape_noise(rng, len(t), lambda f: formants(f, [(520, 140, 1), (1150, 260, .7), (2600, 500, .35)])) * swell(x ** 0.7, 1)
    rattle = np.zeros(len(t))
    at = 0.15
    while at < t[-1] - 0.1:
        k = seconds(0.03)
        mix_at(rattle, at, sum(np.sin(2 * np.pi * f * k) for f in (210, 390, 820)) * np.exp(-k * 130) * swell(at / t[-1], 1))
        at += rng.uniform(0.035, 0.06)
    return room(rng, air + 0.28 * rattle, 0.6, 0.4)


def sob():
    """A man crying as quietly as he can: a few caught breaths with a voice in them."""
    rng = np.random.default_rng(9)
    out = np.zeros(int(5.2 * SR))
    at = 0.1
    for k in range(7):
        t = seconds(rng.uniform(0.28, 0.6))
        x = t / t[-1]
        f0 = 172 * (1.12 - 0.22 * x) * (1 + 0.03 * np.sin(2 * np.pi * 8 * t)) * rng.uniform(0.92, 1.06)
        phase = 2 * np.pi * np.cumsum(f0) / SR
        voice = sum(formants(h * 165, [(430, 100, 1), (860, 140, .5), (2300, 300, .15)]) * np.sin(h * phase) / h ** 0.3 for h in range(1, 18))
        air = shape_noise(rng, len(t), lambda f: formants(f, [(480, 140, 1), (1700, 300, .7)]))
        mix_at(out, at, (0.7 * voice + 0.7 * air) * swell(x, 0.8) * rng.uniform(0.6, 1))
        at += len(t) / SR + (rng.uniform(0.02, 0.09) if k % 3 else rng.uniform(0.3, 0.6))
    return room(rng, out, 1.2, 0.6)


def caught():
    """Dragged: a long scrape over stone going down and away, and a door of rock shutting."""
    rng = np.random.default_rng(12)
    t = seconds(4)
    drag = shape_noise(rng, len(t), lambda f: f / (120 + f) / (1 + (f / 1100) ** 2)) * (0.6 + 0.4 * np.sin(2 * np.pi * (7 - t) * t)) * np.exp(-t * 0.7) * (t < 3)
    thud = np.zeros(len(t))
    k = seconds(0.9)
    mix_at(thud, 3.0, np.sin(2 * np.pi * np.cumsum(34 + 60 * np.exp(-k * 30)) / SR) * np.exp(-k * 6))
    return room(rng, drag + 0.9 * thud, 1.8, 0.7)


def step(seed):
    rng = np.random.default_rng(seed)
    t = seconds(0.4)
    s = np.sin(2 * np.pi * rng.uniform(58, 70) * t) * np.exp(-t * 26) + 0.6 * shape_noise(rng, len(t), low(900)) * np.exp(-t * 32)
    mix_at(s, 0.06, 0.25 * shape_noise(rng, int(0.2 * SR), lambda f: f / (1200 + f)) * np.exp(-seconds(0.2) * 26))     # nails and grit
    return s


def dust():
    rng = np.random.default_rng(15)
    t = seconds(1.4)
    return shape_noise(rng, len(t), lambda f: f / (400 + f) / (1 + (f / 3500) ** 2)) * np.minimum(1, t / 0.05) * np.exp(-t * 3.6) * (0.7 + 0.3 * shape_noise(rng, len(t), low(20)))


def sting_face():
    """A man's scream with the mine behind it: a cracked voice jumping up, a rack of stone slamming down, a drop underneath."""
    rng = np.random.default_rng(31)
    t = seconds(1.7)
    f0 = 330 * (1 + 0.7 * np.minimum(1, t / 0.09) - 0.3 * np.maximum(0, t - 0.5)) * (1 + 0.08 * np.sin(2 * np.pi * 31 * t))
    phase = 2 * np.pi * np.cumsum(f0) / SR
    scream = sum(formants(h * 500, [(1000, 250, 1), (1900, 400, .9), (3300, 600, .6)]) * np.sin(h * phase + rng.uniform(0, 6)) for h in range(1, 16))
    scream *= np.minimum(1, t / 0.01) * np.exp(-t * 2.2)
    slam = shape_noise(rng, len(t), low(1600)) * np.exp(-t * 18)
    cluster = shriek(t, [466, 494, 698, 740, 1397], 1 + 0.1 * np.minimum(1, t / 0.2), rng) * np.exp(-t * 2.6)
    return np.tanh(2.6 * (0.5 * scream + slam + 0.7 * cluster + 1.1 * boom(t, 40)))


# Vorbis overshoots a little on anything harsh, so nothing is written louder than 0.85.
write_sound("groan", groan(), 0.8)
for i in range(3):
    write_sound(f"pick_{i + 1}", pick(20 + i), 0.75)
    write_sound(f"breath_{i + 1}", breath(30 + i), 0.6)
    write_sound(f"step_{i + 1}", step(40 + i), 0.7)
write_sound("heartbeat", heartbeat(), 0.7)
write_sound("sob", sob(), 0.7)
write_sound("caught", caught(), 0.8)
write_sound("dust", dust(), 0.4)
write_sound("sting/face", sting_face(), 0.85)
