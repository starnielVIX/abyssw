"""Draws two relics of the forest of layer 2 (original, by script, 16x16): root ring and hollow flute. Writes them
straight into the textures of the mod.

On 2026-12-30 the PixelLab account had 4 generations left, too few for a sheet: dusk compass, sap amber, canopy seed
and whisper leaf were drawn by Pixen (`tools/pixellab.py pixen3`, "pixen3" in choices.json, written by `apply`);
root ring and hollow flute keep these drawings. """
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from relics4 import blank, blob, shade  # noqa: E402

OUT = "src/main/resources/assets/abysse/textures/item/"


def put(img, x, y, colour):
    if 0 <= x < 16 and 0 <= y < 16:
        img.putpixel((x, y), colour if len(colour) == 4 else colour + (255,))


def root_ring():
    img = blank()
    for k in range(720):
        t = k / 720 * 2 * math.pi
        for rr in (4.4, 5.0, 5.6):
            x = int(8 + rr * math.cos(t))
            y = int(8 + rr * math.sin(t))
            twist = 0.7 + 0.3 * math.sin(t * 6 + rr)
            put(img, x, y, shade((92, 64, 42), twist if rr != 5.6 else 0.5))
    for t in (0.6, 2.4, 4.4):
        put(img, int(8 + 6.2 * math.cos(t)), int(8 + 6.2 * math.sin(t)), (70, 48, 30))
    put(img, 5, 4, (150, 116, 84))
    return img


def hollow_flute():
    img = blank()
    for k in range(12):
        x, y = 2 + k, 13 - k
        for o in (0, 1, 2):
            put(img, x + o, y, shade((224, 206, 164), (1.1, 0.95, 0.8)[o]))
        put(img, x - 1, y, (110, 90, 62))
        put(img, x + 3, y, (110, 90, 62))
    for k in (3, 6, 9):
        for o in (0, 1, 2):
            put(img, 2 + k + o, 13 - k, (156, 118, 74))
    put(img, 14, 1, (90, 70, 46))
    put(img, 15, 0, (90, 70, 46))
    return img


if __name__ == "__main__":
    for name, draw in (("root_ring", root_ring), ("hollow_flute", hollow_flute)):
        draw().save(OUT + name + ".png")
