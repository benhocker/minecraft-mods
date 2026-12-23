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


def lamp_pop():
    """A filament going: a tick, a pop, and glass ringing in a wire cage."""
    rng = np.random.default_rng(50)
    t = seconds(0.6)
    ring = sum(g * np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d, g in ((3100, 22, .5), (4370, 30, .4), (1240, 26, .3)))
    return shape_noise(rng, len(t), lambda f: f / (800 + f)) * np.exp(-t * 70) + 0.5 * ring + 0.6 * np.sin(2 * np.pi * 150 * t) * np.exp(-t * 40)


def rock_shift(seed):
    """Tonnes of stone sliding over stone, trying not to be heard."""
    rng = np.random.default_rng(seed)
    t = seconds(2.4)
    s = shape_noise(rng, len(t), lambda f: f / (50 + f) / (1 + (f / 260) ** 2)) * swell(t / t[-1], 0.8) * (0.7 + 0.3 * np.sin(2 * np.pi * 9 * t + 3 * np.sin(5 * t)))
    for _ in range(26):
        k = seconds(0.05)
        mix_at(s, rng.uniform(0.3, 2.2), shape_noise(rng, len(k), lambda f: f / (600 + f)) * np.exp(-k * 90) * rng.uniform(0.05, 0.25))
    return room(rng, s, 1.2, 0.5)


def lift_bell():
    rng = np.random.default_rng(53)
    t = seconds(3)
    out = np.zeros(len(t))
    for at in (0, 0.5):
        k = seconds(2.4)
        mix_at(out, at, sum(g * np.sin(2 * np.pi * f * k) * np.exp(-k * d) for f, d, g in ((622, 1.8, 1), (746, 2.4, .5), (1244, 3.5, .5), (1871, 6, .35), (3320, 12, .2))))
    return room(rng, out, 1.6, 0.6)


def slap(seed):
    rng = np.random.default_rng(seed)
    t = seconds(0.35)
    return room(rng, shape_noise(rng, len(t), lambda f: f / (250 + f) / (1 + (f / 2600) ** 2)) * np.exp(-t * 55) + 0.7 * np.sin(2 * np.pi * 130 * t) * np.exp(-t * 45), 0.3, 0.3)


def tool_hum():
    t = seconds(1.8)
    return sum(g * np.sin(2 * np.pi * f * t + 2 * np.sin(2 * np.pi * 3 * t)) for f, g in ((110, 1), (165, .6), (220.7, .5), (331, .3))) * swell(t / t[-1], 1.2)


def sleeping():
    """The loop under everything: one breath in and one out, sixteen seconds long, and dripping. The ends meet."""
    rng = np.random.default_rng(57)
    n = int(16 * SR)
    t = np.arange(n) / SR
    x = t / 16
    inn, out = np.maximum(0, np.sin(2 * np.pi * x)) ** 1.4, np.maximum(0, -np.sin(2 * np.pi * x)) ** 1.2
    # Noise shaped by a whole-length transform wraps round, so the loop has no seam.
    s = 0.8 * shape_noise(rng, n, low(170, 3)) * inn + shape_noise(rng, n, low(110, 3)) * out + 0.16 * shape_noise(rng, n, low(300))
    s += 0.3 * out * np.sin(2 * np.pi * 38 * t) * (1 + 0.5 * np.sin(2 * np.pi * 6 * t))
    for _ in range(9):
        k = seconds(0.25)
        f = rng.uniform(900, 1700)
        mix_at(s, rng.uniform(0.2, 15.5), 0.10 * np.sin(2 * np.pi * np.cumsum(f * (1 + 0.5 * np.exp(-k * 60))) / SR) * np.exp(-k * 30))
    return s


def sting_runs():
    """Boots, flat out, on you in half a second, and a bellow going past."""
    rng = np.random.default_rng(61)
    t = seconds(1.6)
    out = np.zeros(len(t))
    for i, at in enumerate(np.cumsum([0, .13, .12, .11, .10, .10, .10])):
        k = seconds(0.12)
        mix_at(out, at, (0.4 + 0.12 * i) * (np.sin(2 * np.pi * 72 * k) + shape_noise(rng, len(k), low(1200))) * np.exp(-k * 34))
    late = np.maximum(0, t - 0.35)
    f0 = 210 * (1.25 - 0.5 * np.minimum(1, late / 0.8)) * (1 + 0.1 * np.sin(2 * np.pi * 26 * t))
    phase = 2 * np.pi * np.cumsum(f0) / SR
    bellow = sum(formants(h * 200, [(700, 200, 1), (1300, 260, .8), (2700, 400, .4)]) * np.sin(h * phase) for h in range(1, 20)) * np.minimum(1, late / 0.05) * np.exp(-late * 2.2)
    return np.tanh(2.4 * (0.9 * out + 0.6 * bellow + 0.6 * boom(t, 44)))


def sting_behind():
    """A breath in, right in your ear, and two saws of strings."""
    rng = np.random.default_rng(62)
    t = seconds(1.3)
    gasp = shape_noise(rng, len(t), lambda f: formants(f, [(900, 250, 1), (2300, 500, .9)])) * np.minimum(1, t / 0.12) * (t < 0.2) + 0
    late = np.maximum(0, t - 0.14)
    cry = shriek(t, [1109, 1175, 1661, 1760, 2349], 1 - 0.15 * np.minimum(1, late / 0.8), rng) * (t > 0.14) * np.exp(-late * 2.8)
    return np.tanh(2.6 * (0.7 * gasp + 1.2 * cry + 1.0 * boom(late, 46) * (t > 0.14)))


def sting_cave_in():
    """A crack like a rifle, then the roof."""
    rng = np.random.default_rng(63)
    t = seconds(3)
    crack = shape_noise(rng, len(t), lambda f: f / (900 + f)) * np.exp(-t * 40)
    fall = shape_noise(rng, len(t), low(420)) * np.minimum(1, t / 0.12) * np.exp(-t * 1.3)
    for _ in range(40):
        k = seconds(0.12)
        mix_at(fall, 0.1 + rng.gamma(2, 0.35), (np.sin(2 * np.pi * rng.uniform(60, 170) * k) + shape_noise(rng, len(k), low(1500))) * np.exp(-k * 40) * rng.uniform(0.1, 0.5))
    return np.tanh(2.2 * (1.2 * crack + fall + 0.9 * boom(t, 36)))


def sting_hands():
    """Every hand at once, flat, and a room full of people starting to shout and being stopped."""
    rng = np.random.default_rng(64)
    t = seconds(1.2)
    hit = shape_noise(rng, len(t), low(2400)) * np.exp(-t * 30)
    voices = np.zeros(len(t))
    for _ in range(9):
        f0 = rng.uniform(140, 320)
        phase = 2 * np.pi * np.cumsum(f0 * (1 + 0.25 * np.minimum(1, t / 0.3)) * (1 + 0.03 * np.sin(2 * np.pi * rng.uniform(5, 9) * t))) / SR
        voices += sum(formants(h * f0, [(780, 160, 1), (1300, 220, .7), (2800, 400, .4)]) * np.sin(h * phase + rng.uniform(0, 6)) for h in range(1, 14))
    voices *= (t < 0.75) * np.minimum(1, t / 0.02) / np.abs(voices).max()
    return np.tanh(2.6 * (1.3 * hit + 0.9 * voices + boom(t, 50)))


def sting_eye():
    """Something wet opening, and the deepest horn there is."""
    rng = np.random.default_rng(65)
    t = seconds(2.6)
    wet = shape_noise(rng, len(t), lambda f: formants(f, [(420, 160, 1), (1500, 300, .5)])) * np.exp(-t * 14)
    phase = 2 * np.pi * np.cumsum(55 * (1 - 0.18 * np.minimum(1, t / 1.6)) * (1 + 0.012 * np.sin(2 * np.pi * 6 * t))) / SR
    horn = sum(np.sin(h * m * phase) / h ** 0.6 for m in (1, 1.0595, 1.414) for h in range(1, 16)) / 6 * np.minimum(1, t / 0.03) * np.exp(-t * 0.9)
    return np.tanh(2.2 * (wet + 0.7 * horn + 0.8 * boom(t, 31)))


def singing():
    """A dozen people humming a lullaby to a hole, none of them quite together, and one of them flat."""
    rng = np.random.default_rng(80)
    out = np.zeros(int(8.4 * SR))
    tune = [(0, 1.3), (3, .65), (2, 1.3), (0, .65), (-4, 1.3), (-2, .65), (0, 1.9)]      # semitones over A, seconds
    for voice in range(12):
        part = (0, 0, 0, -12, -12, 7, 3)[voice % 7]
        at, off = rng.uniform(0, 0.12), rng.normal(0, 0.12) - (0.6 if voice == 5 else 0)
        for step_, length in tune:
            t = seconds(length + 0.25)
            f0 = 220 * 2 ** ((step_ + part + off) / 12) * (1 + 0.008 * np.sin(2 * np.pi * rng.uniform(4.5, 6) * t + rng.uniform(0, 6)))
            phase = 2 * np.pi * np.cumsum(f0) / SR
            hum = sum(formants(h * 220, [(280, 120, 1), (950, 160, .18)]) * np.sin(h * phase) for h in range(1, 7))
            mix_at(out, at, hum * np.minimum(1, t / 0.15) * np.minimum(1, (t[-1] - t) / 0.25) * rng.uniform(0.6, 1))
            at += length
    return room(rng, out / np.abs(out).max(), 2.4, 0.9)


def sting_crowd():
    """A whole village breathing in, and then all of them."""
    rng = np.random.default_rng(81)
    t = seconds(1.9)
    voices = np.zeros(len(t))
    for _ in range(16):
        f0 = rng.uniform(180, 520)
        phase = 2 * np.pi * np.cumsum(f0 * (1 + 0.5 * np.minimum(1, t / 0.25) - 0.25 * t / t[-1]) * (1 + 0.04 * np.sin(2 * np.pi * rng.uniform(5, 11) * t))) / SR
        voices += sum(formants(h * f0, [(850, 180, 1), (1500, 260, .8), (3000, 400, .6)]) * np.sin(h * phase + rng.uniform(0, 6)) for h in range(1, 12))
    voices *= np.minimum(1, t / 0.015) * np.exp(-t * 1.6) / np.abs(voices).max()
    return np.tanh(2.8 * (1.1 * voices + boom(t, 40) + 0.3 * shape_noise(rng, len(t), low(1800)) * np.exp(-t * 9)))


def drag(seed):
    """A pick head pulled over rock by somebody who isn't in a hurry: scrape, catch, scrape."""
    rng = np.random.default_rng(seed)
    t = seconds(1.7)
    ring = [(rng.uniform(1700, 2300), 60, 1), (rng.uniform(3100, 3900), 90, .7), (rng.uniform(5200, 6200), 160, .4)]
    scrape = shape_noise(rng, len(t), lambda f: formants(f, ring) + 0.25 * low(900)(f))
    judder = 0.55 + 0.45 * np.sin(2 * np.pi * np.cumsum(17 + 5 * np.sin(2 * np.pi * 1.3 * t)) / SR)
    return room(rng, scrape * judder * swell(np.minimum(1, t / 1.3), 0.7), 1.6, 0.6)


def chitter(seed):
    """Small hard teeth, very fast, and then a pause to listen."""
    rng = np.random.default_rng(seed)
    out, at = np.zeros(int(0.9 * SR)), 0.02
    while at < 0.55:
        t = seconds(0.03)
        f = rng.uniform(2300, 3400)
        mix_at(out, at, (np.sin(2 * np.pi * f * t) + 0.6 * rng.normal(size=len(t))) * np.exp(-t * 220) * rng.uniform(0.5, 1))
        at += rng.uniform(0.028, 0.06) if rng.random() < 0.9 else 0.14
    return room(rng, out, 0.6, 0.35)


def whistle():
    """A pea whistle, two notes, blown by somebody with no breath left."""
    rng = np.random.default_rng(92)
    t = seconds(1.5)
    on = np.where(t < 0.32, swell(np.minimum(1, t / 0.32), 0.3), np.where(t > 0.42, swell(np.clip((t - 0.42) / 1.05, 0, 1), 0.4), 0))
    f = np.where(t < 0.4, 2050, 2280 - 240 * np.clip((t - 0.8) / 0.6, 0, 1)) * (1 + 0.035 * np.sign(np.sin(2 * np.pi * 27 * t)))
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR)
    air = shape_noise(rng, len(t), lambda f: formants(f, [(2200, 500, 1)]))
    return room(rng, on * (0.8 * tone + 0.5 * air), 2.2, 0.8)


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
for i in range(3):
    write_sound(f"slap_{i + 1}", slap(70 + i), 0.75)
for i in range(2):
    write_sound(f"rock_shift_{i + 1}", rock_shift(75 + i), 0.6)
write_sound("lamp_pop", lamp_pop(), 0.6)
write_sound("lift_bell", lift_bell(), 0.6)
write_sound("tool_hum", tool_hum(), 0.4)
s = sleeping()
encode("sleeping", s / np.abs(s).max() * 0.45)          # no fades: the ends have to meet
for name, make in (("runs", sting_runs), ("behind", sting_behind), ("cave_in", sting_cave_in), ("hands", sting_hands), ("eye", sting_eye), ("crowd", sting_crowd)):
    write_sound(f"sting/{name}", make(), 0.85)
write_sound("singing", singing(), 0.6)
for i in range(2):
    write_sound(f"drag_{i + 1}", drag(90 + i), 0.6)
for i in range(3):
    write_sound(f"chitter_{i + 1}", chitter(94 + i), 0.6)
write_sound("whistle", whistle(), 0.6)
