"""Draws the Drifter spawn egg (our own pixels, no Mojang art).

Run from anywhere:  python3 mods/hollow-reef/tools/make_spawn_egg.py
It writes the same file every run; commit the output.
"""
import os

from PIL import Image

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = "src/main/resources/assets/hollowreef/textures/item/drifter_spawn_egg.png"

BASE = (11, 42, 51, 255)      # 0x0B2A33, the egg colour from the 1.21.1 version
SHADE = (6, 24, 30, 255)
LIGHT = (30, 78, 88, 255)
SPOT = (127, 224, 208, 255)   # 0x7FE0D0
OUTLINE = (2, 10, 12, 255)

img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
px = img.load()
# Egg outline: half-widths per row, narrow top, round bottom.
rows = {2: 2, 3: 3, 4: 4, 5: 4, 6: 5, 7: 5, 8: 5, 9: 6, 10: 6, 11: 6, 12: 5, 13: 4, 14: 3}
cx = 7.5
for y, hw in rows.items():
    for x in range(16):
        d = abs(x + 0.5 - cx)
        if d <= hw:
            edge = d > hw - 1 or y in (2, 14)
            if edge:
                px[x, y] = OUTLINE
            elif x + 0.5 > cx + hw * 0.4 or y >= 13:
                px[x, y] = SHADE
            elif x + 0.5 < cx - hw * 0.3 and y <= 7:
                px[x, y] = LIGHT
            else:
                px[x, y] = BASE
for x, y in [(6, 4), (9, 6), (5, 8), (8, 9), (10, 11), (6, 12), (7, 6)]:
    if px[x, y][3]:
        px[x, y] = SPOT
os.makedirs(os.path.dirname(OUT), exist_ok=True)
img.save(OUT)
print("wrote", OUT)
