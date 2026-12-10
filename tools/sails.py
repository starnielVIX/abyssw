"""Generates the GeckoLib model, animation and texture of the sails of the windmills of Orth (run from the
repository root: python3 tools/sails.py).

The sails are four lattice arms on a hub that turns slowly in the plane in front of the mill. The entity
stands in the block in front of the axle; the rotor turns about the centre of that block. All four arms share
one piece of the texture.
"""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import narehates as nh  # noqa: E402

ASSETS = nh.ASSETS
TEX = 128
HUB_Y = 8           # centre of the block, in pixels
SPAR = 112          # length of an arm, 7 blocks
CLOTH_FROM = 24     # the canvas starts 1.5 blocks from the hub
CLOTH_W = 36
CLOTH_L = 88

WOOD = (112, 80, 52)
DARK = (78, 54, 34)
CANVAS = (226, 216, 190)
IRON = (70, 70, 76)

# Box UV origins of the three shared footprints.
UV_SPAR = [0, 0]
UV_CLOTH = [8, 0]
UV_HUB = [82, 0]


def faces(uv, w, h, d):
    u, v = uv
    return {
        'top': (u + d, v, w, d),
        'bottom': (u + d + w, v, w, d),
        'east': (u, v + d, d, h),
        'north': (u + d, v + d, w, h),
        'west': (u + d + w, v + d, d, h),
        'south': (u + 2 * d + w, v + d, w, h),
    }


def fill(px, rect, colour_at, rng):
    x0, y0, w, h = rect
    for j in range(h):
        for i in range(w):
            c = colour_at(i, j, w, h)
            n = rng.uniform(0.92, 1.06)
            px[x0 + i, y0 + j] = tuple(max(0, min(255, int(k * n))) for k in c) + (255,)


def texture():
    img = Image.new('RGBA', (TEX, TEX), (0, 0, 0, 0))
    px = img.load()
    rng = random.Random('sails')
    for rect in faces(UV_SPAR, 2, SPAR, 2).values():
        fill(px, rect, lambda i, j, w, h: DARK if j % 16 == 0 else WOOD, rng)

    def canvas(i, j, w, h):
        # A wooden frame and laths every 8 pixels across, canvas between them.
        if i in (0, w - 1) or j in (0, h - 1) or j % 8 == 0:
            return WOOD
        if i % 12 == 0:
            return DARK
        return CANVAS
    for name, rect in faces(UV_CLOTH, CLOTH_W, CLOTH_L, 1).items():
        fill(px, rect, canvas if name in ('north', 'south') else (lambda i, j, w, h: WOOD), rng)
    for name, rect in faces(UV_HUB, 6, 6, 4).items():
        fill(px, rect, lambda i, j, w, h: IRON if i in (0, w - 1) or j in (0, h - 1) else DARK, rng)
    return img


def cube(origin, size, uv):
    return {'origin': origin, 'size': size, 'uv': uv}


def geometry():
    bones = [
        {'name': 'root', 'pivot': [0, 0, 0]},
        {'name': 'rotor', 'parent': 'root', 'pivot': [0, HUB_Y, 0],
         'cubes': [cube([-3, HUB_Y - 3, -2], [6, 6, 4], UV_HUB)]},
    ]
    for n in range(4):
        bones.append({
            'name': f'arm_{n}', 'parent': 'rotor', 'pivot': [0, HUB_Y, 0], 'rotation': [0, 0, 90 * n],
            'cubes': [cube([-1, HUB_Y, -1], [2, SPAR, 2], UV_SPAR),
                      cube([1, HUB_Y + CLOTH_FROM, -1.5], [CLOTH_W, CLOTH_L, 1], UV_CLOTH)],
        })
    return {
        'format_version': '1.12.0',
        'minecraft:geometry': [{
            'description': {
                'identifier': 'geometry.abysse.mill_sails',
                'texture_width': TEX, 'texture_height': TEX,
                'visible_bounds_width': 16, 'visible_bounds_height': 16,
                'visible_bounds_offset': [0, 0.5, 0],
            },
            'bones': bones,
        }],
    }


def animation():
    # One turn every 12 seconds, against the clock seen from the front.
    return {
        'format_version': '1.8.0',
        'animations': {
            'spin': {'loop': True, 'animation_length': 12.0,
                     'bones': {'rotor': {'rotation': {'0': [0, 0, 0], '6': [0, 0, -180], '12': [0, 0, -360]}}}},
        },
    }


def main():
    os.makedirs(f'{ASSETS}/textures/entity', exist_ok=True)
    texture().save(f'{ASSETS}/textures/entity/mill_sails.png')
    nh.write_json(f'{ASSETS}/geckolib/models/entity/mill_sails.geo.json', geometry())
    nh.write_json(f'{ASSETS}/geckolib/animations/entity/mill_sails.animation.json', animation())
    print('mill_sails written')


if __name__ == '__main__':
    main()
