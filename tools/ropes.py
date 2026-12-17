"""Draws the rope textures (original, by script): the climbing rope block (new and worn, a twisted
2-pixel rope down the middle of a cross model) and the rappel rope item (a coil with a loose end)."""
import math
import random
from PIL import Image

BLOCKS = "src/main/resources/assets/abysse/textures/block/"
ITEMS = "src/main/resources/assets/abysse/textures/item/"

NEW = [(196, 160, 104), (168, 132, 82), (132, 100, 60)]
WORN = [(170, 156, 128), (140, 126, 100), (104, 92, 72)]


def rope(colours, frayed, seed):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        # Two twisted strands: the lit one swaps side every 2 rows.
        left_lit = (y // 2) % 2 == 0
        img.putpixel((7, y), colours[0] + (255,) if left_lit else colours[1] + (255,))
        img.putpixel((8, y), colours[1] + (255,) if left_lit else colours[2] + (255,))
        if y % 4 == 3:
            img.putpixel((7 if left_lit else 8, y), colours[2] + (255,))
        if frayed and rnd.random() < 0.35:
            x = 6 if rnd.random() < 0.5 else 9
            img.putpixel((x, y), colours[1] + (200,))
    return img


def coil():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cx, cy = 7.5, 7.0
    for radius, shade in ((5.6, 1), (4.4, 0), (3.2, 1)):
        for k in range(160):
            t = k / 160 * 2 * math.pi
            x = int(round(cx + radius * math.cos(t)))
            y = int(round(cy + radius * 0.8 * math.sin(t)))
            lit = math.sin(t) < 0
            colour = NEW[shade if lit else shade + 1]
            img.putpixel((x, y), colour + (255,))
    for y in range(11, 16):
        img.putpixel((12, y), NEW[1] + (255,))
        img.putpixel((13, y), NEW[2] + (255,))
    img.putpixel((12, 15), NEW[2] + (255,))
    return img


if __name__ == "__main__":
    rope(NEW, False, 1).save(BLOCKS + "climbing_rope.png")
    rope(WORN, True, 2).save(BLOCKS + "climbing_rope_worn.png")
    # The rappel rope item is now drawn by PixelLab (tools/pixellab.py sheet2); this coil is only a stand-in.
    coil().save("tools/relics4/rappel_rope.png")
