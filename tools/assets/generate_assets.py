"""Generates the board textures and sounds of the app (our own work, CC0). Needs Pillow.

Run from the repository root: python tools/assets/generate_assets.py
"""

import math
import random
import struct
import wave

from PIL import Image

RES = "app/src/main/res"
SIZE = 512
RATE = 22050


def noise(rng, cells_x, cells_y):
    """Smooth value noise in 0..1 as a flat list of SIZE*SIZE."""
    small = Image.new("L", (cells_x, cells_y))
    small.putdata([rng.randrange(256) for _ in range(cells_x * cells_y)])
    return [v / 255 for v in small.resize((SIZE, SIZE), Image.BICUBIC).tobytes()]


def mix(a, b, t):
    return tuple(round(x + (y - x) * min(max(t, 0.0), 1.0)) for x, y in zip(a, b))


def save(name, pixels):
    image = Image.new("RGB", (SIZE, SIZE))
    image.putdata(pixels)
    image.save(f"{RES}/drawable-nodpi/{name}.jpg", quality=82)


def wood(name, base, grain, seed):
    rng = random.Random(seed)
    warp, fibre, tone = noise(rng, 6, 5), noise(rng, 256, 12), noise(rng, 5, 3)
    pixels = []
    for i in range(SIZE * SIZE):
        x = i % SIZE
        ring = 0.5 + 0.5 * math.sin(x / 9 + warp[i] * 14)
        t = ring**3 * 0.55 + (fibre[i] - 0.5) * 0.6 + (tone[i] - 0.5) * 0.5
        pixels.append(mix(base, grain, t))
    save(name, pixels)


def marble(name, base, vein, seed):
    rng = random.Random(seed)
    octaves = [noise(rng, n, n) for n in (5, 11, 23, 61)]
    pixels = []
    for i in range(SIZE * SIZE):
        x, y = i % SIZE, i // SIZE
        turbulence = sum((o[i] - 0.5) / 2**k for k, o in enumerate(octaves))
        line = 1 - abs(math.sin((x + y * 0.6) / 70 + turbulence * 6))
        pixels.append(mix(base, vein, line**8 * 0.8 + turbulence * 0.25))
    save(name, pixels)


def knock(freq, seconds, gain=0.8, seed=1):
    """A short wooden knock: two decaying partials and a click of noise."""
    rng = random.Random(seed)
    out = []
    for n in range(int(RATE * seconds)):
        t = n / RATE
        body = math.sin(2 * math.pi * freq * t) + 0.5 * math.sin(2 * math.pi * freq * 2.76 * t) * math.exp(-t * 60)
        click = (rng.random() * 2 - 1) * math.exp(-t * 500)
        out.append(gain * (body * math.exp(-t * 45) * 0.6 + click * 0.4))
    return out


def tone(freq, seconds, gain=0.5):
    out = []
    for n in range(int(RATE * seconds)):
        t = n / RATE
        envelope = min(1.0, t * 200) * math.exp(-t * 6) * min(1.0, (seconds - t) * 100)
        out.append(gain * envelope * math.sin(2 * math.pi * freq * t))
    return out


def silence(seconds):
    return [0.0] * int(RATE * seconds)


def sound(name, samples):
    with wave.open(f"{RES}/raw/{name}.wav", "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s)) * 32767)) for s in samples))


wood("board_wood_light", (222, 188, 134), (181, 139, 88), 1)
wood("board_wood_dark", (150, 102, 62), (94, 58, 34), 2)
marble("board_marble_light", (232, 230, 224), (150, 148, 150), 3)
marble("board_marble_dark", (92, 108, 104), (190, 204, 196), 4)

sound("sound_move", knock(320, 0.09))
sound("sound_capture", knock(230, 0.07, 1.0, 2) + knock(380, 0.09, 0.9, 3))
sound("sound_check", knock(320, 0.07) + tone(880, 0.2))
sound("sound_castle", knock(320, 0.11) + silence(0.02) + knock(290, 0.09, seed=4))
sound("sound_promote", tone(523, 0.1) + tone(659, 0.1) + tone(784, 0.2))
sound("sound_game_start", tone(440, 0.12) + tone(659, 0.25))
sound("sound_game_end", tone(659, 0.15) + tone(523, 0.15) + tone(392, 0.3))
sound("sound_clock", knock(900, 0.05, 0.7, 5))
sound("sound_low_time", tone(988, 0.1) + silence(0.06) + tone(988, 0.12))
sound("sound_flag", tone(196, 0.3, 0.8) + tone(147, 0.3, 0.8))
