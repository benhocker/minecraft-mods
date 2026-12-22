"""Composes and synthesizes all of Merrydeep's sound: the town theme (our own tune), the laugh track,
the creepy noises and the stings. No samples, no recordings.

Run:  python3 tools/make_audio.py      (needs: pip install numpy soundfile)

Writes six music loops of the same 36 bars at 120 bpm (72 s): the full band, then one for each fuse,
with an instrument fewer every time. The steel drum (it carries the tune) goes first, and in the end
there's only a marimba, not quite in tune. Every note is
mixed in with wrap-around, so ringing tails cross the loop point and the seam is silent.
Everything else is mono, so the game can place it somewhere in the world.
"""
import os
import struct

import numpy as np
import soundfile as sf

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = "src/main/resources/assets/merrydeep/sounds"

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

tracks = {name: np.zeros((N, 2)) for name in ("steel", "marimba", "guitar", "bass", "shaker", "flat")}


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
        add("flat", start + swing(beat), marimba(freq(midi(root + step) - 0.35), 0.24 if k else 0.32), 0.30)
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


def write_music(name, parts, gain):
    back = encode(f"music/{name}", np.tanh(sum(tracks[p] for p in parts) * gain))
    seam = np.abs(back[0] - back[-1]).max()
    assert seam < 0.12, f"click at the loop point: {seam:.3f}"


GAIN = 0.75
write_music("main_street", ["steel", "marimba", "guitar", "bass", "shaker"], GAIN)
write_music("main_street_missing", ["marimba", "guitar", "bass", "shaker"], GAIN)
write_music("main_street_missing_2", ["marimba", "bass", "shaker"], GAIN)
write_music("main_street_missing_3", ["marimba", "bass"], GAIN)
write_music("main_street_missing_4", ["flat"], GAIN)
write_music("off_air", ["guitar", "bass"], 1.3)        # afterwards: whoever is left, playing because they like it


# ---------------------------------------------------------------- everything below is mono
# The pearl's own copy of the tune: mono, so it comes from the lamp.
encode("pearl/theme", np.tanh(sum(tracks[p] for p in ("steel", "marimba", "bass")).mean(axis=1) * 0.9))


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
    """A dull little studio: a burst of dying noise as the echo."""
    n = int(size * SR)
    echo = shape_noise(rng, n, lambda f: 1 / (1 + (f / 2500) ** 2)) * np.exp(-6 * np.arange(n) / n)
    echo /= np.sqrt((echo ** 2).sum())
    size = 1 << (len(s) + n).bit_length()
    return s + wet * np.fft.irfft(np.fft.rfft(s, size) * np.fft.rfft(echo, size), size)[:len(s)]


def laugher(rng, length, pitch, rate, laughs, throat):
    """One person: a run of "ha"s, each a buzzy note with a breath in front, falling in pitch and running down."""
    out = np.zeros(int(length * SR))
    vowel = [(760 * throat, 130, 1), (1220 * throat, 160, .55), (2700 * throat, 260, .22), (3600 * throat, 350, .1)]
    at = 0.0
    for k in range(laughs):
        t = seconds(rng.uniform(0.10, 0.15))
        x = t / t[-1]
        f0 = pitch * (1.16 - 0.035 * k) * (1 + 0.12 * np.sin(np.pi * x)) * (1 + 0.012 * np.sin(2 * np.pi * rng.uniform(20, 32) * t))
        phase = 2 * np.pi * np.cumsum(f0) / SR
        note = sum(formants(h * pitch, vowel) * np.sin(h * phase) / h ** 0.35 for h in range(1, int(5000 / pitch) + 1))
        breath = shape_noise(rng, len(t), lambda f: formants(f, vowel))
        s = note * swell(x, 0.8) + 1.1 * breath * np.exp(-9 * x)
        mix_at(out, at, s * (0.92 ** k) * rng.uniform(0.75, 1.1))
        at += rng.uniform(0.9, 1.1) / rate
    return out


def crowd(seed, length, people, laughs):
    rng = np.random.default_rng(seed)
    out = np.zeros(int(length * SR))
    for _ in range(people):
        low = rng.random() < 0.5
        s = laugher(rng, length, rng.uniform(115, 175) if low else rng.uniform(210, 330), rng.uniform(4.3, 5.8),
                    int(rng.integers(*laughs)), rng.uniform(0.9, 1.0) if low else rng.uniform(1.05, 1.2))
        mix_at(out, rng.gamma(2, 0.09), s * rng.uniform(0.3, 1))
    return room(rng, out, 0.5, 0.5)


write_sound("laugh_1", crowd(1, 2.4, 22, (5, 10)), 0.8)
write_sound("laugh_2", crowd(2, 3.2, 34, (8, 15)), 0.8)
write_sound("laugh_3", crowd(3, 1.8, 12, (3, 7)), 0.7)


def crowd_wrong(seed, length, pitch, rate):
    """The same people, all laughing exactly together, too low, and then all stopping."""
    rng = np.random.default_rng(seed)
    out = np.zeros(int(length * SR))
    for i in range(16):
        together = np.random.default_rng(seed)         # the same seed for everyone: the same timing
        out += laugher(together, length, pitch * 2 ** ((i % 5 - 2) / 12) * rng.uniform(0.99, 1.01), rate, 40, 0.82 + 0.02 * (i % 7))
    out *= np.linspace(0.5, 1, len(out))
    return np.concatenate([out, np.zeros(SR // 10)])


write_sound("laugh_wrong_1", crowd_wrong(11, 2.6, 118, 3.4), 0.8)
write_sound("laugh_wrong_2", crowd_wrong(12, 3.4, 92, 2.6), 0.8)


def rope_creak():
    """Fibers sticking and slipping: a slow, uneven run of tiny snaps ringing a wooden beam."""
    rng = np.random.default_rng(21)
    out = np.zeros(int(3.4 * SR))
    t = seconds(0.09)
    for start, end, lo, hi in ((0.1, 1.5, 14, 46), (1.9, 3.1, 40, 11)):
        at = start
        while at < end:
            x = (at - start) / (end - start)
            snap = sum(g * np.sin(2 * np.pi * f * (1 + 0.25 * x) * t) * np.exp(-t * d) for f, d, g in ((310, 60, 1), (540, 75, .7), (930, 110, .4), (1710, 160, .2)))
            mix_at(out, at, snap * swell(x, 0.6) * rng.uniform(0.6, 1))
            at += rng.uniform(0.75, 1.25) / (lo + (hi - lo) * x)
    return room(rng, out, 0.6, 0.5)


def felt_drag():
    """Something soft and heavy pulled along a floorboard in three goes, bumping over the joins."""
    rng = np.random.default_rng(22)
    out = np.zeros(int(3.8 * SR))
    for at, n in ((0.0, 0.9), (1.2, 0.7), (2.2, 1.3)):
        t = seconds(n)
        rub = shape_noise(rng, len(t), lambda f: f / (150 + f) / (1 + (f / 900) ** 2))
        mix_at(out, at, rub * swell(t / n, 0.7) * (0.75 + 0.25 * np.sin(2 * np.pi * 17 * t)))
        k = seconds(0.18)
        mix_at(out, at + n * 0.8, 0.6 * np.sin(2 * np.pi * (70 + 40 * np.exp(-k * 40)) * k) * np.exp(-k * 26))
    return room(rng, out, 0.5, 0.4)


def studio_hum():
    """Mains hum and a lamp warming up, then a relay letting go."""
    rng = np.random.default_rng(23)
    t = seconds(5)
    hum = sum(g * np.sin(2 * np.pi * 60 * h * t + h) for h, g in ((1, .6), (2, 1), (3, .35), (4, .5), (6, .22), (10, .1)))
    hum *= 1 + 0.25 * np.sin(2 * np.pi * 0.7 * t)
    out = hum + 0.1 * shape_noise(rng, len(t), lambda f: 1 / (1 + ((f - 3100) / 60) ** 2))
    out *= np.minimum(1, t / 1.6) * (t < 4.6)
    k = seconds(0.03)
    mix_at(out, 4.6, 3 * shape_noise(rng, len(k), lambda f: f / (1 + (f / 2400) ** 2)) * np.exp(-k * 160))
    return out


def whisper():
    """Breath through a mouth that keeps changing shape. It isn't saying anything; the shapes are random."""
    rng = np.random.default_rng(24)
    out = np.zeros(int(3.6 * SR))
    at = 0.05
    while at < 3.1:
        t = seconds(rng.uniform(0.09, 0.24))
        first, second = rng.uniform(350, 900), rng.uniform(1100, 2500)
        hiss = rng.random() < 0.3                      # an s or an f, not a vowel
        curve = (lambda f: 1 / (1 + ((f - 5600) / 1500) ** 2)) if hiss else (lambda f: formants(f, [(first, 120, 1), (second, 180, .9), (3300, 400, .4)]) * f / (300 + f))
        mix_at(out, at, shape_noise(rng, len(t), curve) * swell(t / t[-1], 0.7) * (0.35 if hiss else rng.uniform(0.6, 1)))
        at += len(t) / SR * rng.uniform(0.6, 0.95) + (rng.uniform(0.15, 0.35) if rng.random() < 0.16 else 0)
    return room(rng, out, 0.35, 0.25)


write_sound("creepy/rope_creak", rope_creak(), 0.6)
write_sound("creepy/felt_drag", felt_drag(), 0.6)
write_sound("creepy/studio_hum", studio_hum(), 0.5)
write_sound("creepy/whisper", whisper(), 0.5)


def shriek(t, notes, bend, rng):
    """A cluster of raw buzzing notes that lurch upward together."""
    out = np.zeros(len(t))
    for f in notes:
        phase = 2 * np.pi * np.cumsum(f * bend * (1 + 0.02 * np.sin(2 * np.pi * rng.uniform(9, 14) * t + rng.uniform(0, 6)))) / SR
        out += sum(np.sin(h * phase) / h for h in range(1, 9))
    return out / len(notes)


def boom(t, f):
    return np.sin(2 * np.pi * np.cumsum(f * (1 + 2.5 * np.exp(-t * 30))) / SR) * np.exp(-t * 5)


def sting_face():
    """The whole audience at once: a cluster a semitone apart, a gasp of breath and a drop underneath."""
    rng = np.random.default_rng(31)
    t = seconds(1.6)
    cry = shriek(t, [523 * 2 ** (n / 12) for n in (0, 1, 2, 6, 7, 13, 14)], 1 + 0.22 * np.minimum(1, t / 0.12), rng)
    gasp = shape_noise(rng, len(t), lambda f: formants(f, [(900, 200, 1), (2100, 400, .8), (4200, 900, .5)]))
    return np.tanh(2.6 * (cry * np.exp(-t * 2.1) + 0.9 * gasp * np.exp(-t * 3) + 1.1 * boom(t, 48)))


def sting_mailbox():
    """A tin flap banging open, then the arm: a zip of felt and a short, high stab."""
    rng = np.random.default_rng(32)
    t = seconds(1.3)
    bang = sum(g * np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d, g in ((417, 9, 1), (683, 12, .9), (1131, 15, .8), (1874, 20, .7), (2963, 28, .6)))
    clap = shape_noise(rng, len(t), lambda f: f / (400 + f)) * np.exp(-t * 45)
    late = np.maximum(0, t - 0.05)
    stab = shriek(t, [698, 740, 1047, 1109, 1480], 1 + 0.6 * np.minimum(1, late / 0.09), rng) * np.exp(-late * 4.5) * (t > 0.05)
    return np.tanh(2.4 * (0.6 * bang + 1.2 * clap + 1.2 * stab + 0.9 * boom(t, 62)))


# Vorbis overshoots a little on anything this harsh, so these leave it room.
write_sound("sting/hold_for_laughs", sting_face(), 0.85)
write_sound("sting/special_delivery", sting_mailbox(), 0.85)


def sting_house():
    """A door hitting the wall, then a roar: a deep voice with far too much throat, sliding down."""
    rng = np.random.default_rng(33)
    t = seconds(1.5)
    bang = sum(g * np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d, g in ((96, 14, 1), (187, 18, .8), (402, 30, .5)))
    clap = shape_noise(rng, len(t), lambda f: 1 / (1 + (f / 1800) ** 2)) * np.exp(-t * 40)
    late = np.maximum(0, t - 0.06)
    f0 = 150 * np.exp(-late * 0.9) * (1 + 0.09 * np.sin(2 * np.pi * 27 * t))
    phase = 2 * np.pi * np.cumsum(f0) / SR
    mouth = [(620, 160, 1), (1050, 200, .8), (2500, 400, .5)]
    roar = sum(formants(h * 140, mouth) * np.sin(h * phase) for h in range(1, 24)) * np.minimum(1, late / 0.03) * np.exp(-late * 2.4)
    return np.tanh(2.2 * (1.3 * bang + clap + 0.55 * roar + 0.8 * boom(t, 41)))


def sting_understudy():
    """Three running steps, each closer, then two notes rubbing against each other and cut dead."""
    rng = np.random.default_rng(34)
    t = seconds(1.2)
    out = np.zeros(len(t))
    k = seconds(0.09)
    for i, at in enumerate((0.0, 0.08, 0.15)):
        mix_at(out, at, (0.5 + 0.3 * i) * (np.sin(2 * np.pi * 90 * k) + shape_noise(rng, len(k), lambda f: 1 / (1 + (f / 900) ** 2))) * np.exp(-k * 45))
    late = np.maximum(0, t - 0.2)
    scrape = shriek(t, [1244, 1319, 1865, 1976], 1 - 0.25 * np.minimum(1, late / 0.7), rng) * (t > 0.2) * (t < 0.95) * np.exp(-late * 1.2)
    return np.tanh(2.4 * (out + 1.3 * scrape + 0.9 * (t > 0.2) * np.sin(2 * np.pi * 55 * t) * np.exp(-late * 4)))


def sting_black():
    """The lamps slam back on, one after another, over a whole room breathing in."""
    rng = np.random.default_rng(35)
    t = seconds(1.7)
    out = np.zeros(len(t))
    k = seconds(0.5)
    for i, at in enumerate((0.0, 0.11, 0.2)):
        clang = sum(g * np.sin(2 * np.pi * f * (1 + 0.06 * i) * k) * np.exp(-k * d) for f, d, g in ((233, 8, 1), (311, 10, .9), (466, 12, .7), (1240, 22, .5)))
        mix_at(out, at, clang)
    gasp = shape_noise(rng, len(t), lambda f: formants(f, [(700, 200, .8), (1900, 500, 1), (5200, 1200, .7)])) * np.minimum(1, t / 0.45) ** 2 * (t < 0.62)
    cluster = shriek(t, [220 * 2 ** (n / 12) for n in (0, 1, 6, 7, 11, 12)], 1 + 0.0 * t, rng) * np.exp(-t * 2)
    return np.tanh(2.1 * (0.6 * out + 1.6 * gasp + 0.8 * cluster + boom(t, 38)))


def sting_pudding():
    """A wet pop, a slither going up, and a yelp on top."""
    rng = np.random.default_rng(36)
    t = seconds(1.1)
    pop = np.sin(2 * np.pi * np.cumsum(140 + 700 * np.exp(-t * 38)) / SR) * np.exp(-t * 18)
    wet = shape_noise(rng, len(t), lambda f: formants(f, [(480, 140, 1), (1300, 300, .6)])) * (0.6 + 0.4 * np.sin(2 * np.pi * 31 * t)) * np.exp(-t * 4)
    f0 = 380 + 900 * np.minimum(1, t / 0.16) - 500 * np.maximum(0, t - 0.2)
    phase = 2 * np.pi * np.cumsum(f0 * (1 + 0.04 * np.sin(2 * np.pi * 19 * t))) / SR
    yelp = sum(np.sin(h * phase) / h for h in range(1, 7)) * np.minimum(1, t / 0.02) * np.exp(-t * 4.2)
    return np.tanh(2.3 * (1.4 * pop + 1.1 * wet + 0.8 * yelp + 0.6 * boom(t, 58)))


def sting_sun():
    """Two tonnes of plywood stopping at once: a brass blare gone flat, a cable twang and a thud you can feel."""
    rng = np.random.default_rng(37)
    t = seconds(1.8)
    out = np.zeros(len(t))
    for f in (98, 104, 147, 196, 208):
        phase = 2 * np.pi * np.cumsum(f * (1 - 0.12 * np.minimum(1, t / 1.2)) * (1 + 0.006 * np.sin(2 * np.pi * 5.5 * t + f))) / SR
        out += sum(np.sin(h * phase) / h ** 0.7 for h in range(1, 14)) / 5
    blare = out * np.minimum(1, t / 0.015) * np.exp(-t * 1.9)
    twang = sum(np.sin(2 * np.pi * f * (1 + 0.4 * np.exp(-t * 9)) * t) * np.exp(-t * 6) for f in (311, 623, 941))
    crack = shape_noise(rng, len(t), lambda f: f / (600 + f) / (1 + (f / 5000) ** 2)) * np.exp(-t * 26)
    return np.tanh(1.9 * (0.6 * blare + 0.4 * twang + crack + 1.4 * boom(t, 33)))


def sting_behind():
    """No thud at all: one breath in your ear, and then every laugh in the room at once, wrong."""
    rng = np.random.default_rng(38)
    t = seconds(1.3)
    breath = shape_noise(rng, len(t), lambda f: formants(f, [(1500, 300, 1), (3200, 600, .8)])) * np.exp(-t * 16)
    out = np.zeros(len(t))
    for i in range(9):
        out += laugher(np.random.default_rng(38), 1.3, 170 * 2 ** ((i % 5) * 1.05 / 12), 9.5, 20, 0.8 + 0.05 * i)
    out *= np.exp(-t * 1.4) / np.abs(out).max()
    screech = shriek(t, [880, 932, 1397, 1480], 1 + 0.12 * np.sin(2 * np.pi * 9.5 * t), rng) * np.exp(-t * 3)
    return np.tanh(2.5 * (0.8 * breath + 1.1 * out + 0.9 * screech))


def sting_full_house():
    """Fourteen seats folding down at once, and everyone in them taking the same breath and holding one note."""
    rng = np.random.default_rng(51)
    t = seconds(1.5)
    out = np.zeros(len(t))
    k = seconds(0.12)
    for i in range(14):
        knock = (np.sin(2 * np.pi * rng.uniform(150, 260) * k) + 0.6 * shape_noise(rng, len(k), lambda f: 1 / (1 + (f / 1600) ** 2))) * np.exp(-k * 38)
        mix_at(out, i * 0.011, knock * rng.uniform(0.6, 1))
    late = np.maximum(0, t - 0.12)
    choir = np.zeros(len(t))
    for n in (0, 1, 3, 6, 7, 13):
        f0 = 247 * 2 ** (n / 12)
        phase = 2 * np.pi * f0 * np.cumsum(1 + 0.01 * np.sin(2 * np.pi * rng.uniform(5, 7) * t)) / SR
        choir += sum(formants(h * f0, [(820, 140, 1), (1250, 180, .7), (2900, 300, .3)]) * np.sin(h * phase) for h in range(1, 14))
    choir *= np.minimum(1, late / 0.03) * np.exp(-late * 1.8)
    return np.tanh(2.2 * (0.7 * out + 0.55 * choir + boom(t, 44)))


def sting_sandbag():
    """A pulley running away, a rope snapping tight, and a sack of something with a voice in it."""
    rng = np.random.default_rng(52)
    t = seconds(1.3)
    zip_ = shape_noise(rng, len(t), lambda f: 1 / (1 + ((f - 2600) / 900) ** 2)) * (t < 0.07) * (t / 0.07)
    late = np.maximum(0, t - 0.07)
    on = t >= 0.07
    twang = sum(np.sin(2 * np.pi * f * (1 + 0.7 * np.exp(-late * 14)) * late) * np.exp(-late * d) for f, d in ((139, 5), (278, 7), (421, 10))) * on
    sack = shape_noise(rng, len(t), lambda f: 1 / (1 + (f / 500) ** 2)) * np.exp(-late * 20) * on
    phase = 2 * np.pi * np.cumsum(420 * (1 + 0.5 * np.exp(-late * 6)) * (1 + 0.07 * np.sin(2 * np.pi * 23 * t))) / SR
    howl = sum(np.sin(h * phase) / h ** 0.8 for h in range(1, 10)) * np.minimum(1, late / 0.02) * np.exp(-late * 3.4) * on
    return np.tanh(2.2 * (zip_ + 0.6 * twang + 1.4 * sack + 0.8 * howl + 1.2 * boom(late, 40) * on))


def sting_early_exit():
    """All the running stops on the same step. Then the one that didn't leave, very high and very close."""
    rng = np.random.default_rng(53)
    t = seconds(1.2)
    stamp = np.sin(2 * np.pi * 74 * t) * np.exp(-t * 16) + 0.7 * shape_noise(rng, len(t), lambda f: 1 / (1 + (f / 1100) ** 2)) * np.exp(-t * 28)
    late = np.maximum(0, t - 0.1)
    squeal = shriek(t, [932, 988, 1397, 1568, 1661], 1 + 0.35 * np.minimum(1, late / 0.4), rng) * (t > 0.1) * np.exp(-late * 2.8)
    gasp = shape_noise(rng, len(t), lambda f: formants(f, [(1100, 250, 1), (2600, 500, .8)])) * (t > 0.1) * np.exp(-late * 7)
    return np.tanh(2.4 * (1.6 * stamp + 1.2 * squeal + 0.7 * gasp))


def sting_cutout():
    """A plank slapped down hard, the spring still wobbling behind it, and a party horn that means it."""
    rng = np.random.default_rng(54)
    t = seconds(1.2)
    slap = shape_noise(rng, len(t), lambda f: f / (500 + f) / (1 + (f / 4200) ** 2)) * np.exp(-t * 34) + 0.8 * np.sin(2 * np.pi * 205 * t) * np.exp(-t * 24)
    spring = np.sin(2 * np.pi * np.cumsum(190 + 120 * np.sin(2 * np.pi * 15 * t) * np.exp(-t * 3)) / SR) * np.exp(-t * 4)
    late = np.maximum(0, t - 0.05)
    phase = 2 * np.pi * np.cumsum(587 * (1 + 0.18 * np.minimum(1, late / 0.05) - 0.25 * np.maximum(0, late - 0.4))) / SR
    horn = sum(np.sign(np.sin(m * phase)) * g for m, g in ((1, 1), (1.059, .8), (1.498, .6))) * (t > 0.05) * np.exp(-late * 2.6)
    return np.tanh(2.0 * (1.5 * slap + 0.6 * spring + 0.45 * horn + 0.8 * boom(t, 52)))


for name, make in (("wrong_house", sting_house), ("understudy", sting_understudy), ("cut_to_black", sting_black),
                   ("pudding_surprise", sting_pudding), ("sun_drop", sting_sun), ("behind_you", sting_behind),
                   ("full_house", sting_full_house), ("sandbag", sting_sandbag), ("early_exit", sting_early_exit), ("cutout", sting_cutout)):
    write_sound(f"sting/{name}", make(), 0.65 if name in ("understudy", "full_house") else 0.85)     # those are all buzz, so louder for their size


def clock_ring():
    """A small tin clock in a panic: two bells hit by turns, far too fast."""
    t = seconds(0.9)
    out = np.zeros(len(t))
    k = seconds(0.25)
    for i in range(16):
        f = 1870 if i % 2 else 2140
        mix_at(out, i * 0.046, sum(g * np.sin(2 * np.pi * f * m * k) * np.exp(-k * d) for m, d, g in ((1, 14, 1), (2.76, 26, .5), (5.4, 45, .25))) * (1 - 0.03 * i))
    return out


def clock_stop():
    """One enormous tick, and then the whole town's machinery winding down to nothing."""
    rng = np.random.default_rng(41)
    t = seconds(1.8)
    tick = sum(g * np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d, g in ((1240, 60, 1), (760, 45, .9), (178, 12, 1.2)))
    fall = np.exp(-t * 2.2)
    phase = 2 * np.pi * np.cumsum(330 * fall + 28) / SR
    hum = sum(np.sin(h * phase) / h for h in range(1, 9)) * fall
    air = shape_noise(rng, len(t), lambda f: 1 / (1 + (f / 700) ** 2)) * fall
    return np.tanh(1.6 * (tick + 0.6 * hum + 0.4 * air + 0.7 * boom(t, 45)))


write_sound("clock/ring", clock_ring(), 0.6)
write_sound("clock/stop", clock_stop(), 0.8)
