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


def white_whistle():
    """A pale bone-white whistle on a dark cord, lying diagonally: mouthpiece bottom left, ring top right."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    white = [(236, 234, 226), (222, 220, 210), (246, 245, 240)]
    shade = (176, 172, 160)
    # Body: a thick diagonal from (3, 12) to (11, 4).
    for i in range(9):
        x, y = 3 + i, 12 - i
        for (ox, oy) in ((0, 0), (1, 0), (0, -1), (1, 1), (-1, 0)):
            px[x + ox, y + oy] = white[(i + ox) % 3] + (255,)
        px[x + 1, y + 1] = shade + (255,)
    # Mouthpiece, darker tip.
    for (x, y) in ((2, 13), (1, 14), (2, 14), (3, 13)):
        px[x, y] = (200, 196, 184, 255)
    # Air hole.
    px[7, 8] = (60, 56, 52, 255)
    px[8, 8] = (90, 86, 80, 255)
    # Ring and cord at the top end.
    for (x, y) in ((12, 3), (13, 3), (13, 2), (12, 2)):
        px[x, y] = (150, 150, 158, 255)
    px[13, 3] = (0, 0, 0, 0)
    for (x, y) in ((14, 2), (14, 1), (15, 1), (13, 1)):
        px[x, y] = (70, 52, 40, 255)
    save(img, 'item/white_whistle.png')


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


def eternal_flower():
    """A white five-petal flower on a thin pale stem, a faint blue heart: it never wilts."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    stem = (120, 168, 120, 255)
    for y in range(8, 16):
        px[8 if y > 11 else 7, y] = stem
    for (x, y) in ((6, 12), (5, 11), (9, 14), (10, 13)):
        px[x, y] = (96, 150, 100, 255)          # leaves
    petals = [(7, 2), (8, 2), (6, 3), (7, 3), (8, 3), (9, 3),       # top petal
              (3, 4), (4, 4), (4, 5), (5, 5), (3, 5),                # left petal
              (11, 4), (12, 4), (10, 5), (11, 5), (12, 5),           # right petal
              (4, 7), (5, 7), (5, 8), (4, 8), (6, 7),                # lower left
              (10, 7), (11, 7), (10, 8), (11, 8), (9, 7)]            # lower right
    for (x, y) in petals:
        px[x, y] = (244, 246, 250, 255)
    for (x, y) in ((6, 4), (9, 4), (6, 6), (9, 6), (5, 6), (10, 6), (7, 7), (8, 7)):
        px[x, y] = (226, 230, 238, 255)          # petal bases
    for (x, y) in ((7, 4), (8, 4), (7, 5), (8, 5), (7, 6), (8, 6)):
        px[x, y] = (200, 220, 245, 255)          # heart
    px[7, 5] = (150, 190, 240, 255)
    px[8, 5] = (170, 205, 245, 255)
    save(img, 'block/eternal_flower.png')


def steam_vent():
    """Dark porous rock, cracked by glowing orange seams, pale mineral crust around the pores."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = ((x * 7 + y * 13) ^ (x * y)) % 5
            px[x, y] = (46 + v * 4, 42 + v * 3, 44 + v * 3, 255)
    cracks = [(2, 3), (3, 4), (4, 4), (5, 5), (6, 6), (7, 6), (8, 7), (9, 8), (10, 8), (11, 9), (12, 10),
              (8, 8), (8, 9), (7, 10), (6, 11), (6, 12), (13, 3), (12, 4), (12, 5), (11, 6), (10, 7)]
    for i, (x, y) in enumerate(cracks):
        px[x, y] = (230, 120, 40, 255) if i % 3 else (255, 176, 72, 255)
    for (x, y) in ((3, 12), (12, 13), (13, 13), (2, 9), (14, 6)):
        px[x, y] = (20, 18, 20, 255)            # pores
        for (dx, dy) in ((1, 0), (0, 1), (-1, 0)):
            if 0 <= x + dx < 16 and 0 <= y + dy < 16:
                px[x + dx, y + dy] = (170, 164, 150, 255)
    save(img, 'block/steam_vent.png')


def rotten_planks():
    """Dark, damp planks: grey-brown boards, green rot creeping along the seams, split ends."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 255))
    px = img.load()
    for y in range(16):
        board = y // 4
        for x in range(16):
            v = ((x * 5 + y * 11 + board * 7) ^ (x * 3)) % 6
            px[x, y] = (78 + v * 3 - board * 2, 60 + v * 2, 44 + v, 255)
        if y % 4 == 3:
            for x in range(16):
                px[x, y] = (40, 32, 26, 255)     # seam between boards
    for x, y in ((3, 2), (4, 2), (5, 3), (10, 6), (11, 6), (12, 7), (1, 10), (2, 11), (13, 11), (14, 10), (7, 14), (8, 14)):
        px[x, y] = (70, 92, 52, 255)             # rot
    for x, y in ((6, 5), (6, 6), (9, 9), (9, 10), (12, 13), (4, 1)):
        px[x, y] = (34, 26, 22, 255)             # splits
    save(img, 'block/rotten_planks.png')


def fragile_cap():
    """Pale, chalky mushroom flesh crossed by fine cracks."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = ((x * 9 + y * 5) ^ (x + y * 3)) % 5
            px[x, y] = (214 + v * 4, 204 + v * 4, 184 + v * 3, 255)
    for x, y in ((1, 4), (2, 5), (3, 5), (4, 6), (5, 6), (6, 7), (7, 7), (8, 8), (8, 9), (9, 10), (10, 10),
                 (11, 11), (12, 11), (13, 12), (9, 3), (10, 2), (11, 2), (6, 12), (5, 13), (4, 14)):
        px[x, y] = (138, 124, 104, 255)
    save(img, 'block/fragile_cap.png')


def bouncy_cap():
    """Glossy rose mushroom skin with paler round spots."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = ((x * 3 + y * 7) ^ (x * y)) % 4
            px[x, y] = (196 + v * 6, 84 + v * 5, 128 + v * 5, 255)
    for cx, cy in ((4, 4), (11, 3), (8, 10), (2, 12), (13, 12)):
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if abs(dx) + abs(dy) < 2:
                    px[(cx + dx) % 16, (cy + dy) % 16] = (246, 196, 214, 255)
        px[cx, cy] = (255, 228, 238, 255)
    save(img, 'block/bouncy_cap.png')


def burnt_torch():
    """A torch burnt out long ago: grey stick, charred black head (torch layout, columns 7-8)."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(8, 16):
        px[7, y] = (92, 78, 64, 255)
        px[8, y] = (70, 58, 48, 255)
    for x, y, c in ((7, 6, (34, 30, 30)), (8, 6, (52, 46, 44)), (7, 7, (24, 22, 22)), (8, 7, (40, 36, 34))):
        px[x, y] = c + (255,)
    save(img, 'block/burnt_torch.png')


def silk():
    """Silkfang silk: a dense pale mat of crossing threads, thicker knots, see-through gaps."""
    import random
    rng = random.Random('silk')
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for _ in range(9):
        x, y = rng.uniform(0, 16), rng.uniform(0, 16)
        dx, dy = rng.choice(((1, 0.35), (0.35, 1), (1, -0.4), (-0.4, 1)))
        for t in range(-20, 20):
            ix, iy = int(x + dx * t * 0.5) % 16, int(y + dy * t * 0.5) % 16
            px[ix, iy] = (236, 232, 240, rng.randint(170, 220))
    for _ in range(5):
        x, y = rng.randrange(1, 15), rng.randrange(1, 15)
        for ox, oy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            px[x + ox, y + oy] = (250, 248, 252, 245)
    save(img, 'block/silk.png')


def depth_meter():
    """A round brass gauge on a short chain: pale dial, dark depth marks, a red needle."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    cx, cy = 8.0, 9.0
    for y in range(16):
        for x in range(16):
            r = ((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2) ** 0.5
            if r <= 6.2:
                px[x, y] = (176, 132, 58, 255) if r > 5.0 else (226, 218, 192, 255)
            if 5.0 < r <= 6.2 and x + y < 16:
                px[x, y] = (214, 172, 86, 255)       # brass highlight
    for (x, y) in ((8, 4), (12, 8), (4, 8), (5, 5), (11, 5)):
        px[x, y] = (60, 52, 44, 255)                 # depth marks
    for (x, y) in ((8, 9), (9, 10), (10, 11), (7, 8)):
        px[x, y] = (190, 36, 30, 255)                # needle
    px[8, 9] = (40, 34, 30, 255)
    for (x, y) in ((8, 2), (8, 1), (7, 0), (9, 0)):
        px[x, y] = (150, 120, 70, 255)               # ring and chain
    save(img, 'item/depth_meter.png')


def headlamp():
    """A leather headband seen from the front with a round brass lamp, its glass glowing pale yellow."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for x in range(1, 15):
        for y in (9, 10, 11):
            px[x, y] = (104, 68, 40, 255) if y != 10 else (124, 84, 50, 255)
    for x in (1, 14):
        px[x, 8] = (90, 58, 34, 255)
        px[x, 12] = (90, 58, 34, 255)
    for y in range(4, 13):
        for x in range(4, 12):
            r = ((x + 0.5 - 8) ** 2 + (y + 0.5 - 8) ** 2) ** 0.5
            if r <= 4.2:
                px[x, y] = (150, 116, 56, 255) if r > 3.0 else (250, 238, 160, 255)
    px[7, 7] = (255, 255, 230, 255)
    px[8, 7] = (255, 250, 210, 255)
    save(img, 'item/headlamp.png')


def ice_pick():
    """An ice pick lying diagonally: a wooden haft, a steel head with a long pick and a short adze."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    wood = [(120, 84, 50), (98, 66, 38)]
    for i in range(10):
        x, y = 2 + i, 14 - i
        px[x, y] = wood[i % 2] + (255,)
        px[x + 1, y] = (78, 52, 30, 255)
    px[2, 14] = (60, 60, 66, 255)                    # spike at the foot
    steel = (190, 196, 204, 255)
    dark = (120, 126, 136, 255)
    for (x, y) in ((12, 4), (11, 3), (13, 5), (12, 3)):
        px[x, y] = steel                             # head on the haft
    for i in range(5):
        px[7 + i, 1 + i // 2] = steel if i % 2 == 0 else dark   # long pick
    px[6, 1] = dark
    for (x, y) in ((13, 3), (14, 3), (14, 2), (15, 2)):
        px[x, y] = dark                              # adze
    save(img, 'item/ice_pick.png')


def grappling_hook():
    """Three iron prongs on a shank, a coil of rope beside it."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    iron = (150, 152, 158, 255)
    dark = (96, 98, 106, 255)
    for y in range(2, 10):
        px[11, y] = iron                             # shank
    for (x, y) in ((8, 3), (9, 4), (10, 5), (14, 3), (13, 4), (12, 5), (11, 1), (8, 2), (14, 2)):
        px[x, y] = dark if y < 3 else iron           # prongs
    px[11, 10] = dark                                # eye
    px[11, 11] = (0, 0, 0, 0)
    rope = [(176, 140, 92), (150, 116, 72)]
    for y in range(8, 16):
        for x in range(1, 10):
            r = ((x + 0.5 - 5) ** 2 + ((y + 0.5 - 12) * 1.2) ** 2) ** 0.5
            if 2.0 <= r <= 4.2:
                px[x, y] = rope[(x + y) % 2] + (255,)
    for (x, y) in ((9, 10), (10, 10)):
        px[x, y] = rope[0] + (255,)
    save(img, 'item/grappling_hook.png')


def explorer_notebook():
    """A worn notebook bound in brown leather, a strap across it, pale page edges, a bookmark cord."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    leather = [(92, 58, 34), (104, 66, 38), (84, 52, 30)]
    for y in range(2, 15):
        for x in range(3, 13):
            px[x, y] = leather[(x * 7 + y * 3) % 3] + (255,)
    for y in range(3, 14):
        px[13, y] = (232, 224, 200, 255)             # page edges
    for x in range(4, 14):
        px[x, 14] = (214, 204, 178, 255)
    for x in range(3, 14):
        px[x, 8] = (52, 34, 22, 255)                 # strap
    px[12, 8] = (180, 150, 90, 255)                  # buckle
    for (x, y) in ((6, 4), (7, 4), (8, 4), (6, 5), (8, 5)):
        px[x, y] = (196, 170, 110, 255)              # embossed mark
    px[10, 15] = (160, 40, 36, 255)                  # bookmark
    px[10, 14] = (160, 40, 36, 255)
    save(img, 'item/explorer_notebook.png')


if __name__ == '__main__':
    eternal_flower()
    steam_vent()
    rotten_planks()
    fragile_cap()
    bouncy_cap()
    burnt_torch()
    curse_warding_box()
    white_whistle()
    cursed_heart()
    silk()
    depth_meter()
    headlamp()
    ice_pick()
    grappling_hook()
    explorer_notebook()
