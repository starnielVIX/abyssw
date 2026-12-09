"""Generates the original textures of the mod (run from the repository root: python3 tools/textures.py)."""
from PIL import Image

ROOT = 'src/main/resources/assets/abysse/textures'


def save(image, path):
    import os
    os.makedirs(os.path.dirname(f'{ROOT}/{path}'), exist_ok=True)
    image.save(f'{ROOT}/{path}')


def curse_warding_box():
    """A small dark wooden box bound with pale bands, a violet seal on the lid."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    wood = [(74, 48, 34), (86, 56, 40), (62, 40, 28)]
    for y in range(4, 14):
        for x in range(2, 14):
            px[x, y] = wood[(x * 3 + y * 5) % 3] + (255,)
    for x in range(2, 14):
        px[x, 4] = (110, 74, 52, 255)          # lid edge
        px[x, 7] = (40, 26, 18, 255)           # lid seam
        px[x, 13] = (40, 26, 18, 255)          # bottom
    for y in range(4, 14):
        px[2, y] = (40, 26, 18, 255)
        px[13, y] = (40, 26, 18, 255)
        for x in (5, 10):                      # pale bands
            px[x, y] = (196, 188, 160, 255)
    for x in range(1, 15):
        px[x, 3] = (52, 34, 24, 255)           # lid top
    for (x, y) in ((7, 5), (8, 5), (7, 6), (8, 6)):
        px[x, y] = (150, 70, 190, 255)         # seal
    px[7, 5] = (200, 140, 235, 255)
    for (x, y) in ((7, 9), (8, 9), (7, 10), (8, 10)):
        px[x, y] = (170, 160, 130, 255)        # clasp
    save(img, 'item/curse_warding_box.png')


HEART = [
    "..XX.XX..",
    ".X##X##X.",
    "X#######X",
    "X#######X",
    "X#######X",
    ".X#####X.",
    "..X###X..",
    "...X#X...",
    "....X....",
]


def cursed_heart():
    """A black heart with a dull violet crack: a heart the curse has taken."""
    img = Image.new('RGBA', (9, 9), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(HEART):
        for x, c in enumerate(row):
            if c == 'X':
                px[x, y] = (8, 6, 10, 255)
            elif c == '#':
                px[x, y] = (34, 28, 40, 255)
    for (x, y) in ((2, 2), (3, 3), (4, 3), (5, 4), (5, 5), (4, 6)):
        px[x, y] = (88, 52, 110, 255)
    px[2, 1] = (70, 64, 80, 255)
    save(img, 'gui/sprites/hud/cursed_heart.png')


if __name__ == '__main__':
    curse_warding_box()
    cursed_heart()
