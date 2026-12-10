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


# ---------------------------------------------------------------------------- relics (phase 8)

def _canvas():
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    return img, img.load()


def _disc(px, cx, cy, r, colour, rim=None, rim_width=1.0):
    for y in range(16):
        for x in range(16):
            d = ((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2) ** 0.5
            if d <= r:
                px[x, y] = (rim if rim is not None and d > r - rim_width else colour) + (255,)


def _line(px, x0, y0, x1, y1, colour):
    steps = max(abs(x1 - x0), abs(y1 - y0), 1)
    for i in range(steps + 1):
        x = round(x0 + (x1 - x0) * i / steps)
        y = round(y0 + (y1 - y0) * i / steps)
        if 0 <= x < 16 and 0 <= y < 16:
            px[x, y] = colour + (255,)


def bone_needle():
    """A long ivory needle laid across, its eye at the top with a loop of dark thread."""
    img, px = _canvas()
    _line(px, 3, 13, 12, 4, (226, 218, 196))
    _line(px, 4, 13, 12, 5, (186, 176, 150))
    px[12, 3] = (226, 218, 196, 255)
    px[13, 3] = (226, 218, 196, 255)
    px[13, 2] = (186, 176, 150, 255)
    px[12, 4] = (0, 0, 0, 0)                     # the eye
    for (x, y) in ((14, 4), (14, 5), (13, 6), (12, 7), (13, 8), (14, 8)):
        px[x, y] = (96, 40, 40, 255)             # thread
    px[2, 14] = (240, 236, 220, 255)             # the point
    save(img, 'item/bone_needle.png')


def echo_stone():
    """A dark teal pebble with pale rings around a bright core: the echo held in the stone."""
    img, px = _canvas()
    for y in range(16):
        for x in range(16):
            d = (((x + 0.5 - 8) / 6.2) ** 2 + ((y + 0.5 - 8.5) / 5.2) ** 2) ** 0.5
            if d <= 1.0:
                ring = int(d * 6) % 2 == 0
                px[x, y] = ((52, 112, 116) if ring else (28, 70, 78)) + (255,)
    _disc(px, 8, 8.5, 1.3, (170, 240, 230))
    px[5, 5] = (120, 180, 176, 255)
    save(img, 'item/echo_stone.png')


def dewdrop_crystal():
    """A clear blue drop of crystal, pointed at the top, a white glint on its side."""
    img, px = _canvas()
    for y in range(2, 15):
        half = 0.0 if y < 4 else min(5.0, (y - 3) * 1.4) if y < 10 else 5.0 - (y - 10) * 1.1
        for x in range(16):
            if abs(x + 0.5 - 8) <= half + 0.5:
                shade = (90, 170, 230) if x < 8 else (50, 110, 190)
                px[x, y] = shade + (255,)
    px[8, 2] = (150, 210, 250, 255)
    px[8, 3] = (120, 190, 245, 255)
    for (x, y) in ((6, 8), (6, 9), (7, 7)):
        px[x, y] = (236, 248, 255, 255)
    save(img, 'item/dewdrop_crystal.png')


def ever_full_flask():
    """A round flask of greenish glass full of water to the brim, a pale cork."""
    img, px = _canvas()
    _disc(px, 8, 10, 5.4, (70, 130, 200), rim=(150, 196, 180))
    for y in range(3, 6):
        for x in (7, 8):
            px[x, y] = (150, 196, 180, 255)
    for x in (7, 8):
        px[x, 2] = (196, 160, 110, 255)
        px[x, 1] = (176, 140, 96, 255)
    px[5, 8] = (220, 240, 255, 255)
    px[6, 7] = (220, 240, 255, 255)
    save(img, 'item/ever_full_flask.png')


def featherstone():
    """A flat grey stone with the white print of a feather across it."""
    img, px = _canvas()
    for y in range(16):
        for x in range(16):
            d = (((x + 0.5 - 8) / 6.5) ** 2 + ((y + 0.5 - 8.5) / 5.0) ** 2) ** 0.5
            if d <= 1.0:
                px[x, y] = ((120, 120, 128) if (x + y) % 3 else (104, 104, 112)) + (255,)
    _line(px, 4, 11, 12, 6, (240, 240, 236))
    for i in range(5, 12, 2):
        px[i, 9 - (i - 4) * 5 // 8] = (214, 214, 220, 255)
        px[i, 11 - (i - 4) * 5 // 8] = (214, 214, 220, 255)
    save(img, 'item/featherstone.png')


def silent_sandals():
    """A pair of soft grey felt sandals with dark straps, seen from above."""
    img, px = _canvas()
    for (x0, y0) in ((2, 3), (9, 4)):
        for y in range(y0, y0 + 10):
            for x in range(x0, x0 + 5):
                if (y == y0 or y == y0 + 9) and x in (x0, x0 + 4):
                    continue
                px[x, y] = (150, 146, 140, 255)
        for x in range(x0, x0 + 5):
            px[x, y0 + 3] = (60, 54, 58, 255)
            px[x, y0 + 6] = (60, 54, 58, 255)
    save(img, 'item/silent_sandals.png')


def deepwater_scale():
    """A great fish scale, blue at the root and shining green at the rim, with growth lines."""
    img, px = _canvas()
    for y in range(16):
        for x in range(16):
            d = ((x + 0.5 - 8) ** 2 + (y + 0.5 - 4) ** 2) ** 0.5
            if d <= 10.5 and y >= 3 and abs(x + 0.5 - 8) <= 6.5:
                t = min(1.0, d / 10.5)
                colour = (int(30 + 60 * t), int(80 + 140 * t), int(150 + 40 * t))
                if int(d) % 3 == 0:
                    colour = (colour[0] + 30, colour[1] + 20, min(255, colour[2] + 40))
                px[x, y] = colour + (255,)
    save(img, 'item/deepwater_scale.png')


def star_compass():
    """A dark round case set with eight pale star points; 16 frames of a gold needle turning."""
    import math
    for frame in range(16):
        img, px = _canvas()
        _disc(px, 8, 8, 7.2, (36, 34, 58), rim=(150, 130, 70))
        for k in range(8):
            a = k * math.pi / 4
            px[round(7.5 + math.sin(a) * 5.4), round(7.5 - math.cos(a) * 5.4)] = (220, 220, 250, 255)
        a = frame * 2 * math.pi / 16
        for i in range(-2, 6):
            x = round(7.5 + math.sin(a) * i * 0.9)
            y = round(7.5 - math.cos(a) * i * 0.9)
            px[x, y] = ((250, 210, 90) if i > 0 else (120, 110, 130)) + (255,)
        px[8, 8] = (250, 250, 230, 255)
        save(img, f'item/star_compass_{frame:02d}.png')


def sun_sphere():
    """A small sphere of white-gold light in a pale halo."""
    img, px = _canvas()
    _disc(px, 8, 8, 7.0, (250, 220, 120))
    for y in range(16):
        for x in range(16):
            d = ((x + 0.5 - 8) ** 2 + (y + 0.5 - 8) ** 2) ** 0.5
            if 5.2 < d <= 7.0:
                px[x, y] = (250, 200, 90, 150)
    _disc(px, 8, 8, 5.2, (255, 236, 150))
    _disc(px, 7, 7, 2.6, (255, 252, 230))
    save(img, 'item/sun_sphere.png')


def thousand_men_pins():
    """Three long iron pins with dark red heads, fanned out."""
    img, px = _canvas()
    for (x0, y0, x1, y1) in ((3, 2, 6, 14), (8, 1, 8, 14), (13, 2, 10, 14)):
        _line(px, x0, y0, x1, y1, (176, 180, 190))
        px[x0, y0] = (150, 30, 40, 255)
        if 0 <= x0 + 1 < 16:
            px[min(15, x0 + 1), y0] = (110, 20, 30, 255)
    save(img, 'item/thousand_men_pins.png')


def pressure_pearl():
    """A pale pearl girdled with a dark blue band, a bright glint."""
    img, px = _canvas()
    _disc(px, 8, 8, 6.2, (226, 228, 236), rim=(170, 176, 196))
    for x in range(2, 15):
        for y in (8, 9):
            if px[x, y][3]:
                px[x, y] = (40, 60, 120, 255)
    px[6, 5] = (255, 255, 255, 255)
    px[5, 6] = (246, 248, 255, 255)
    save(img, 'item/pressure_pearl.png')


def ward_lantern():
    """A small dark iron lantern whose glass glows violet-white."""
    img, px = _canvas()
    for y in range(4, 14):
        for x in range(4, 12):
            edge = x in (4, 11) or y in (4, 13)
            px[x, y] = (50, 48, 56, 255) if edge else (210, 190, 250, 255)
    for x in range(5, 11):
        px[x, 3] = (50, 48, 56, 255)
    for (x, y) in ((7, 1), (8, 1), (6, 2), (9, 2)):
        px[x, y] = (70, 68, 76, 255)
    for y in range(5, 13):
        px[8, y] = (250, 244, 255, 255)
    save(img, 'item/ward_lantern.png')


def blaze_reap():
    """A pickaxe with a curved double head of red-orange metal glowing at the tips, a long brown haft."""
    img, px = _canvas()
    _line(px, 2, 14, 9, 7, (126, 84, 50))
    _line(px, 3, 14, 10, 7, (92, 60, 36))
    head = ((3, 4), (4, 3), (5, 3), (6, 3), (7, 3), (8, 4), (9, 5), (10, 6), (11, 7), (12, 8), (12, 9), (12, 10), (12, 11))
    for (x, y) in head:
        px[x, y] = (196, 58, 30, 255)
    for (x, y) in ((5, 4), (6, 4), (7, 4), (8, 5), (9, 6), (10, 7), (11, 8), (11, 9)):
        px[x, y] = (150, 40, 24, 255)
    for (x, y) in ((4, 2), (5, 2), (6, 2), (7, 2), (13, 9), (13, 10)):
        px[x, y] = (240, 120, 40, 255)
    for (x, y) in ((2, 5), (13, 12)):
        px[x, y] = (255, 210, 100, 255)
    save(img, 'item/blaze_reap.png')


def aubade_mirror():
    """An oval hand mirror in a silver frame, its glass the pink and gold of dawn."""
    img, px = _canvas()
    for y in range(16):
        for x in range(16):
            d = (((x + 0.5 - 8) / 4.8) ** 2 + ((y + 0.5 - 6) / 5.6) ** 2) ** 0.5
            if d <= 1.0:
                if d > 0.8:
                    px[x, y] = (200, 204, 214, 255)
                else:
                    t = (y - 1) / 10
                    px[x, y] = (int(250 - 20 * t), int(170 + 60 * t), int(190 - 80 * t), 255)
    for y in range(12, 16):
        px[8, y] = (170, 174, 186, 255)
        px[7, y] = (200, 204, 214, 255)
    px[6, 4] = (255, 250, 240, 255)
    save(img, 'item/aubade_mirror.png')


def unheard_bell():
    """A dark bronze bell without a clapper, a pale crack running down its side."""
    img, px = _canvas()
    for y in range(3, 14):
        half = 2.2 + (y - 3) * 0.45
        for x in range(16):
            if abs(x + 0.5 - 8) <= half:
                px[x, y] = ((112, 82, 50) if x < 8 else (84, 60, 38)) + (255,)
    for x in range(2, 14):
        px[x, 13] = (64, 46, 30, 255)
    for (x, y) in ((7, 1), (8, 1), (7, 2), (8, 2)):
        px[x, y] = (84, 60, 38, 255)
    for (x, y) in ((9, 5), (9, 6), (10, 7), (10, 8), (9, 9), (10, 10)):
        px[x, y] = (226, 220, 200, 255)
    save(img, 'item/unheard_bell.png')


def rank_whistles():
    """The red, blue, moon and black whistles: the shape of the white whistle in the colour of the rank."""
    colours = {
        'red': ([(196, 52, 44), (176, 40, 34), (214, 70, 60)], (130, 30, 26)),
        'blue': ([(58, 96, 196), (46, 80, 170), (80, 120, 214)], (34, 56, 128)),
        'moon': ([(214, 206, 150), (196, 188, 130), (232, 226, 176)], (150, 144, 96)),
        'black': ([(52, 50, 58), (40, 38, 46), (70, 68, 78)], (26, 24, 30)),
    }
    for name, (body, shade) in colours.items():
        img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        px = img.load()
        for i in range(9):
            x, y = 3 + i, 12 - i
            for (ox, oy) in ((0, 0), (1, 0), (0, -1), (1, 1), (-1, 0)):
                px[x + ox, y + oy] = body[(i + ox) % 3] + (255,)
            px[x + 1, y + 1] = shade + (255,)
        for (x, y) in ((2, 13), (1, 14), (2, 14), (3, 13)):
            px[x, y] = shade + (255,)
        px[7, 8] = (20, 18, 16, 255)
        px[8, 8] = (40, 36, 32, 255)
        for (x, y) in ((12, 3), (13, 3), (13, 2), (12, 2)):
            px[x, y] = (150, 150, 158, 255)
        px[13, 3] = (0, 0, 0, 0)
        for (x, y) in ((14, 2), (14, 1), (15, 1), (13, 1)):
            px[x, y] = (70, 52, 40, 255)
        if name == 'moon':
            for (x, y) in ((5, 9), (6, 8)):
                px[x, y] = (250, 250, 236, 255)
        save(img, f'item/{name}_whistle.png')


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
    bone_needle()
    echo_stone()
    dewdrop_crystal()
    ever_full_flask()
    featherstone()
    silent_sandals()
    deepwater_scale()
    star_compass()
    sun_sphere()
    thousand_men_pins()
    pressure_pearl()
    ward_lantern()
    blaze_reap()
    aubade_mirror()
    unheard_bell()
    rank_whistles()
