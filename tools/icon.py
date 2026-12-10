"""Generates the world icon the mod gives to Abyss worlds (run from the repository root: python3 tools/icon.py).

A 64x64 view from above: the open sea, the ring of mountains, the town on its plateau and the dark hole.
"""
import math

from PIL import Image

SIZE = 64


def main():
    img = Image.new('RGBA', (SIZE, SIZE))
    px = img.load()
    c = (SIZE - 1) / 2
    for y in range(SIZE):
        for x in range(SIZE):
            r = math.hypot(x - c, y - c)
            a = math.atan2(y - c, x - c)
            wobble = 1.2 * math.sin(a * 7) + 0.8 * math.sin(a * 13 + 1)
            if r < 13 + wobble * 0.5:
                depth = max(0.0, 1 - r / 13)
                px[x, y] = (int(20 - 14 * depth), int(16 - 12 * depth), int(30 - 20 * depth), 255)
            elif r < 18 + wobble * 0.3:
                roof = (x * 3 + y * 5) % 7 < 2
                px[x, y] = (170, 70, 52, 255) if roof else (196, 186, 160, 255)
            elif r < 23 + wobble:
                h = (r - 18) / 5
                grey = int(110 + 60 * (1 - abs(h - 0.5) * 2))
                px[x, y] = (grey, grey - 4, grey - 10, 255)
            else:
                wave = 8 if (x + 2 * y) % 9 == 0 else 0
                px[x, y] = (24 + wave, 70 + wave, 128 + wave, 255)
    img.save('src/main/resources/assets/abysse/world_icon.png')


if __name__ == '__main__':
    main()
