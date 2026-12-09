"""Generates the GeckoLib models, animations and textures of the Narehate dwellers of the living
city (run from the repository root: python3 tools/narehates.py).

Every dweller is an original design built from boxes: a skeleton of bones (root, legs, body, head,
arms and extras), box-UV cubes packed on a 128 x 128 texture, painted with a palette, shading and
details (eyes on the front face of the head, bands, spots). Animations: idle, walk, sleep, talk.
The front of a model is its north face (-Z), as in Blockbench.
"""
import json
import os
import random

from PIL import Image

ASSETS = 'src/main/resources/assets/abysse'
TEX = 128


class Cube:
    def __init__(self, origin, size, paint='base', eyes=None, inflate=0.0):
        self.origin = origin
        self.size = size
        self.paint = paint
        self.eyes = eyes or []
        self.inflate = inflate
        self.uv = None


class Bone:
    def __init__(self, name, pivot, parent=None, rotation=None, cubes=()):
        self.name = name
        self.pivot = pivot
        self.parent = parent
        self.rotation = rotation
        self.cubes = list(cubes)


def box(x0, y0, z0, w, h, d, **kw):
    return Cube([x0, y0, z0], [w, h, d], **kw)


def centred(cx, y0, cz, w, h, d, **kw):
    """A box centred on (cx, cz) in X/Z, from y0 up."""
    return Cube([cx - w / 2, y0, cz - d / 2], [w, h, d], **kw)


# ---------------------------------------------------------------------------------- designs
# Each design: palette (base, shade, light, accent, eye) and bones. Eyes: (u, v, w, h) on the north
# face of the cube, from its top-left corner, in pixels.

def pell():
    """Baker: a squat dough-coloured dweller with a huge round head, short arms and an apron."""
    return dict(
        palette=dict(base=(226, 196, 180), shade=(190, 156, 142), light=(244, 222, 208), accent=(240, 238, 228), eye=(40, 30, 50)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [2.5, 4, 0], 'root', cubes=[centred(2.5, 0, 0, 3, 4, 3)]),
            Bone('leg_r', [-2.5, 4, 0], 'root', cubes=[centred(-2.5, 0, 0, 3, 4, 3)]),
            Bone('body', [0, 4, 0], 'root', cubes=[centred(0, 4, 0, 10, 9, 8),
                                                     centred(0, 5, -4.5, 7, 7, 1, paint='accent')]),
            Bone('head', [0, 13, 0], 'body', cubes=[centred(0, 13, 0, 9, 8, 8, eyes=[(1, 2, 3, 3), (5, 2, 3, 3)])]),
            Bone('arm_l', [5.5, 12, 0], 'body', cubes=[centred(6, 7, 0, 2, 5, 2)]),
            Bone('arm_r', [-5.5, 12, 0], 'body', cubes=[centred(-6, 7, 0, 2, 5, 2)]),
        ])


def orrin():
    """Cartographer: very tall and thin, a long neck, four small eyes, arms down to the knees."""
    return dict(
        palette=dict(base=(190, 160, 110), shade=(150, 122, 80), light=(214, 190, 146), accent=(120, 60, 50), eye=(20, 20, 30)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [1.5, 14, 0], 'root', cubes=[centred(1.5, 0, 0, 2, 14, 2)]),
            Bone('leg_r', [-1.5, 14, 0], 'root', cubes=[centred(-1.5, 0, 0, 2, 14, 2)]),
            Bone('body', [0, 14, 0], 'root', cubes=[centred(0, 14, 0, 6, 10, 4),
                                                      centred(0, 22, 0, 7, 2, 5, paint='accent')]),
            Bone('head', [0, 24, 0], 'body', cubes=[centred(0, 24, 0, 2, 4, 2),
                                                      centred(0, 28, -0.5, 5, 5, 5, eyes=[(0, 1, 1, 1), (4, 1, 1, 1), (1, 3, 1, 1), (3, 3, 1, 1)])]),
            Bone('arm_l', [4, 23, 0], 'body', cubes=[centred(4, 7, 0, 2, 16, 2)]),
            Bone('arm_r', [-4, 23, 0], 'body', cubes=[centred(-4, 7, 0, 2, 16, 2)]),
        ])


def dagu():
    """Smith: a heavy slate body glowing in its cracks, one huge arm, one small, two curved horns."""
    return dict(
        palette=dict(base=(70, 72, 80), shade=(48, 50, 58), light=(96, 98, 108), accent=(230, 120, 40), eye=(255, 170, 60)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [3, 7, 0], 'root', cubes=[centred(3, 0, 0, 4, 7, 4)]),
            Bone('leg_r', [-3, 7, 0], 'root', cubes=[centred(-3, 0, 0, 4, 7, 4)]),
            Bone('body', [0, 7, 0], 'root', cubes=[centred(0, 7, 0, 12, 10, 7, paint='cracks')]),
            Bone('head', [0, 17, -1], 'body', cubes=[centred(0, 17, -1, 6, 6, 6, eyes=[(1, 2, 1, 1), (4, 2, 1, 1)]),
                                                       centred(2.5, 23, -1, 1, 3, 1, paint='light'),
                                                       centred(-2.5, 23, -1, 1, 3, 1, paint='light'),
                                                       centred(3.5, 25, -1, 1, 1, 1, paint='light'),
                                                       centred(-3.5, 25, -1, 1, 1, 1, paint='light')]),
            Bone('arm_l', [7, 16, 0], 'body', cubes=[centred(7, 9, 0, 2, 8, 2)]),
            Bone('arm_r', [-8.5, 16, 0], 'body', cubes=[centred(-8.5, 3, 0, 5, 13, 5, paint='cracks')]),
        ])


def sesk():
    """Tavern keeper: a barrel of a body bound with bands, four arms to serve four tables."""
    return dict(
        palette=dict(base=(140, 100, 70), shade=(110, 76, 52), light=(168, 126, 92), accent=(70, 70, 76), eye=(250, 230, 120)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [2.5, 5, 0], 'root', cubes=[centred(2.5, 0, 0, 3, 5, 3)]),
            Bone('leg_r', [-2.5, 5, 0], 'root', cubes=[centred(-2.5, 0, 0, 3, 5, 3)]),
            Bone('body', [0, 5, 0], 'root', cubes=[centred(0, 5, 0, 10, 10, 10, paint='bands')]),
            Bone('head', [0, 15, 0], 'body', cubes=[centred(0, 15, 0, 6, 5, 6, eyes=[(1, 1, 1, 2), (4, 1, 1, 2)])]),
            Bone('arm_l', [5.5, 14, 0], 'body', cubes=[centred(6.5, 8, 0, 2, 6, 2)]),
            Bone('arm_r', [-5.5, 14, 0], 'body', cubes=[centred(-6.5, 8, 0, 2, 6, 2)]),
            Bone('arm_l2', [5.5, 10, 0], 'body', cubes=[centred(6.5, 4, -1, 2, 6, 2)]),
            Bone('arm_r2', [-5.5, 10, 0], 'body', cubes=[centred(-6.5, 4, -1, 2, 6, 2)]),
        ])


def mauve():
    """Gardener: mossy, broad leaf ears, a long tail, violet blossoms on the shoulders."""
    return dict(
        palette=dict(base=(110, 150, 90), shade=(80, 116, 66), light=(140, 180, 112), accent=(170, 110, 200), eye=(250, 250, 200)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [1.5, 8, 0], 'root', cubes=[centred(1.5, 0, 0, 2, 8, 2)]),
            Bone('leg_r', [-1.5, 8, 0], 'root', cubes=[centred(-1.5, 0, 0, 2, 8, 2)]),
            Bone('body', [0, 8, 0], 'root', cubes=[centred(0, 8, 0, 6, 8, 4),
                                                     centred(2.5, 15, 0, 2, 2, 2, paint='accent'),
                                                     centred(-2.5, 15, 0, 2, 2, 2, paint='accent')]),
            Bone('head', [0, 16, 0], 'body', cubes=[centred(0, 16, 0, 6, 6, 6, eyes=[(1, 2, 2, 1), (3, 2, 2, 1)])]),
            Bone('ear_l', [3, 20, 0], 'head', rotation=[0, 0, -30], cubes=[box(3, 19, -2.5, 6, 1, 5, paint='light')]),
            Bone('ear_r', [-3, 20, 0], 'head', rotation=[0, 0, 30], cubes=[box(-9, 19, -2.5, 6, 1, 5, paint='light')]),
            Bone('arm_l', [4, 15, 0], 'body', cubes=[centred(4, 8, 0, 2, 7, 2)]),
            Bone('arm_r', [-4, 15, 0], 'body', cubes=[centred(-4, 8, 0, 2, 7, 2)]),
            Bone('tail', [0, 9, 2], 'body', rotation=[-20, 0, 0], cubes=[box(-1, 8, 2, 2, 2, 10)]),
        ])


def tilde():
    """A child: small, a big head with wide eyes, ears like moth wings."""
    return dict(
        palette=dict(base=(170, 200, 220), shade=(132, 162, 186), light=(206, 226, 240), accent=(236, 210, 150), eye=(30, 40, 70)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [1, 4, 0], 'root', cubes=[centred(1, 0, 0, 2, 4, 2)]),
            Bone('leg_r', [-1, 4, 0], 'root', cubes=[centred(-1, 0, 0, 2, 4, 2)]),
            Bone('body', [0, 4, 0], 'root', cubes=[centred(0, 4, 0, 4, 5, 3)]),
            Bone('head', [0, 9, 0], 'body', cubes=[centred(0, 9, 0, 7, 7, 7, eyes=[(1, 2, 2, 3), (4, 2, 2, 3)])]),
            Bone('ear_l', [3.5, 14, 0], 'head', rotation=[0, -20, -20], cubes=[box(3.5, 12, -3, 1, 7, 6, paint='accent')]),
            Bone('ear_r', [-3.5, 14, 0], 'head', rotation=[0, 20, 20], cubes=[box(-4.5, 12, -3, 1, 7, 6, paint='accent')]),
            Bone('arm_l', [2.5, 8, 0], 'body', cubes=[centred(3, 4, 0, 1, 4, 1)]),
            Bone('arm_r', [-2.5, 8, 0], 'body', cubes=[centred(-3, 4, 0, 1, 4, 1)]),
        ])


def brann():
    """Bell-keeper, the elder: bent forward, a beard of tendrils, a small bell at the belt."""
    return dict(
        palette=dict(base=(200, 195, 180), shade=(160, 154, 140), light=(226, 222, 210), accent=(200, 170, 70), eye=(80, 40, 40)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [1.5, 7, 0], 'root', cubes=[centred(1.5, 0, 0, 2, 7, 2)]),
            Bone('leg_r', [-1.5, 7, 0], 'root', cubes=[centred(-1.5, 0, 0, 2, 7, 2)]),
            Bone('body', [0, 7, 0], 'root', rotation=[25, 0, 0], cubes=[centred(0, 7, 0, 7, 8, 5),
                                                                          centred(2, 6, -3, 2, 2, 2, paint='accent')]),
            Bone('head', [0, 15, -1], 'body', cubes=[centred(0, 15, -1.5, 5, 5, 5, eyes=[(1, 2, 1, 1), (3, 2, 1, 1)]),
                                                       centred(-1.5, 10, -3.5, 1, 5, 1, paint='shade'),
                                                       centred(0, 9, -3.5, 1, 6, 1, paint='shade'),
                                                       centred(1.5, 10, -3.5, 1, 5, 1, paint='shade')]),
            Bone('arm_l', [4.5, 14, 0], 'body', cubes=[centred(4.5, 4, 0, 2, 10, 2)]),
            Bone('arm_r', [-4.5, 14, 0], 'body', cubes=[centred(-4.5, 4, 0, 2, 10, 2)]),
        ])


def quillo():
    """Musician: slender and teal, a crest of quills down the back that rattles when it walks."""
    return dict(
        palette=dict(base=(80, 160, 160), shade=(56, 122, 124), light=(120, 196, 192), accent=(230, 230, 220), eye=(250, 120, 160)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [1.5, 10, 0], 'root', cubes=[centred(1.5, 0, 0, 2, 10, 2)]),
            Bone('leg_r', [-1.5, 10, 0], 'root', cubes=[centred(-1.5, 0, 0, 2, 10, 2)]),
            Bone('body', [0, 10, 0], 'root', cubes=[centred(0, 10, 0, 5, 9, 3)]),
            Bone('head', [0, 19, 0], 'body', cubes=[centred(0, 19, 0, 4, 6, 4, eyes=[(0, 2, 1, 1), (3, 2, 1, 1)])]),
            Bone('quills', [0, 18, 1.5], 'body', rotation=[-35, 0, 0], cubes=[
                box(-2, 18, 1.5, 1, 1, 6, paint='accent'), box(1, 18, 1.5, 1, 1, 6, paint='accent'),
                box(-0.5, 15, 1.5, 1, 1, 7, paint='accent'), box(-0.5, 21, 1.5, 1, 1, 5, paint='accent')]),
            Bone('arm_l', [3, 18, 0], 'body', cubes=[centred(3, 8, 0, 1, 10, 1)]),
            Bone('arm_r', [-3, 18, 0], 'body', cubes=[centred(-3, 8, 0, 1, 10, 1)]),
        ])


def ferrow():
    """Gatekeeper: tall, armoured in dark plates, three claws on each hand."""
    claws_l = [centred(6.5 + dx, -3, 0, 1, 3, 1, paint='accent') for dx in (-1, 0, 1)]
    claws_r = [centred(-6.5 + dx, -3, 0, 1, 3, 1, paint='accent') for dx in (-1, 0, 1)]
    return dict(
        palette=dict(base=(90, 30, 35), shade=(60, 18, 24), light=(122, 46, 50), accent=(30, 28, 32), eye=(250, 60, 60)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [3, 10, 0], 'root', cubes=[centred(3, 0, 0, 4, 10, 4)]),
            Bone('leg_r', [-3, 10, 0], 'root', cubes=[centred(-3, 0, 0, 4, 10, 4)]),
            Bone('body', [0, 10, 0], 'root', cubes=[centred(0, 10, 0, 10, 12, 6, paint='plates'),
                                                      centred(0, 20, 0, 12, 3, 7, paint='accent')]),
            Bone('head', [0, 22, 0], 'body', cubes=[centred(0, 22, 0, 6, 7, 6, eyes=[(1, 3, 2, 1), (3, 3, 2, 1)])]),
            Bone('arm_l', [6.5, 21, 0], 'body', cubes=[centred(6.5, 7, 0, 3, 14, 4, paint='plates')] + claws_l),
            Bone('arm_r', [-6.5, 21, 0], 'body', cubes=[centred(-6.5, 7, 0, 3, 14, 4, paint='plates')] + claws_r),
        ])


def nusa():
    """Healer and weaver: an upright torso on a long spotted abdomen with four thin legs."""
    legs = []
    for i, (side, z) in enumerate(((1, -1), (-1, -1), (1, 4), (-1, 4))):
        name = f'leg{"_l" if side > 0 else "_r"}{"" if z < 0 else "2"}'
        x = 3 * side
        legs.append(Bone(name, [x, 8, z], 'root', rotation=[0, 0, -35 * side],
                         cubes=[box(x if side > 0 else x - 1, 0, z - 0.5, 1, 9, 1, paint='shade')]))
    return dict(
        palette=dict(base=(120, 90, 150), shade=(88, 64, 112), light=(156, 124, 186), accent=(230, 200, 240), eye=(240, 240, 150)),
        bones=[Bone('root', [0, 0, 0])] + legs + [
            Bone('abdomen', [0, 8, 2], 'root', cubes=[box(-4, 5, 2, 8, 6, 10, paint='spots')]),
            Bone('body', [0, 8, 0], 'root', cubes=[centred(0, 8, 0, 5, 8, 4)]),
            Bone('head', [0, 16, 0], 'body', cubes=[centred(0, 16, 0, 5, 5, 5, eyes=[(1, 1, 1, 1), (3, 1, 1, 1), (2, 3, 1, 1)])]),
            Bone('arm_l', [3, 15, 0], 'body', cubes=[centred(3.5, 9, 0, 2, 7, 2)]),
            Bone('arm_r', [-3, 15, 0], 'body', cubes=[centred(-3.5, 9, 0, 2, 7, 2)]),
        ])


DESIGNS = {'pell': pell, 'orrin': orrin, 'dagu': dagu, 'sesk': sesk, 'mauve': mauve,
           'tilde': tilde, 'brann': brann, 'quillo': quillo, 'ferrow': ferrow, 'nusa': nusa}


# ---------------------------------------------------------------------------------- packing

def footprint(cube):
    w, h, d = (max(1, int(round(s))) for s in cube.size)
    return 2 * (d + w), d + h


def pack(cubes):
    """Shelf packing of the box-UV footprints on the texture."""
    order = sorted(cubes, key=lambda c: -footprint(c)[1])
    x = y = shelf = 0
    for cube in order:
        fw, fh = footprint(cube)
        if x + fw > TEX:
            x = 0
            y += shelf
            shelf = 0
        if y + fh > TEX:
            raise ValueError('texture too small')
        cube.uv = [x, y]
        x += fw
        shelf = max(shelf, fh)


# ---------------------------------------------------------------------------------- painting

def paint(img, cube, palette, rng):
    px = img.load()
    w, h, d = (max(1, int(round(s))) for s in cube.size)
    u, v = cube.uv
    kind = cube.paint
    base = palette.get(kind, palette['base']) if kind in ('accent', 'light', 'shade') else palette['base']

    def shade(colour, f):
        return tuple(max(0, min(255, int(c * f))) for c in colour) + (255,)

    faces = {
        'top': (u + d, v, w, d, 1.08),
        'bottom': (u + d + w, v, w, d, 0.72),
        'east': (u, v + d, d, h, 0.86),
        'north': (u + d, v + d, w, h, 1.0),
        'west': (u + d + w, v + d, d, h, 0.86),
        'south': (u + 2 * d + w, v + d, w, h, 0.92),
    }
    for name, (fx, fy, fw, fh, light) in faces.items():
        for j in range(fh):
            for i in range(fw):
                n = rng.uniform(0.9, 1.08)
                colour = base
                if kind == 'cracks' and rng.random() < 0.08:
                    colour = palette['accent']
                    n = 1.0
                elif kind == 'bands' and fh > 2 and j in (1, fh - 2):
                    colour = palette['accent']
                elif kind == 'plates' and (i % 4 == 0 or j % 4 == 0):
                    colour = palette['shade']
                elif kind == 'spots' and rng.random() < 0.12:
                    colour = palette['accent']
                # Darker towards the bottom of side faces.
                grad = 1.0 - 0.18 * (j / max(1, fh - 1)) if name not in ('top', 'bottom') else 1.0
                px[fx + i, fy + j] = shade(colour, light * n * grad)
    fx, fy, fw, fh, _ = faces['north']
    for (ex, ey, ew, eh) in cube.eyes:
        for j in range(eh):
            for i in range(ew):
                px[fx + ex + i, fy + ey + j] = palette['eye'] + (255,)
        # A pale glint in the top-left pixel of wide eyes.
        if ew > 1 and eh > 1:
            px[fx + ex, fy + ey] = (250, 250, 250, 255)


# ---------------------------------------------------------------------------------- output

def geometry(name, bones):
    out = []
    for bone in bones:
        b = {'name': bone.name, 'pivot': bone.pivot}
        if bone.parent:
            b['parent'] = bone.parent
        if bone.rotation:
            b['rotation'] = bone.rotation
        if bone.cubes:
            b['cubes'] = [{'origin': c.origin, 'size': c.size, 'uv': c.uv} for c in bone.cubes]
        out.append(b)
    top = max(c.origin[1] + c.size[1] for b in bones for c in b.cubes)
    return {
        'format_version': '1.12.0',
        'minecraft:geometry': [{
            'description': {
                'identifier': f'geometry.abysse.{name}',
                'texture_width': TEX, 'texture_height': TEX,
                'visible_bounds_width': 3, 'visible_bounds_height': max(2, round(top / 16 + 1)),
                'visible_bounds_offset': [0, top / 32, 0],
            },
            'bones': out,
        }],
    }


def keys(values, length):
    """Evenly spaced keyframes over the animation, the last one equal to the first."""
    n = len(values)
    return {f'{length * i / n:.4g}': list(val) for i, val in enumerate(values)} | {f'{length:.4g}': list(values[0])}


def animations(name, bones):
    names = {b.name for b in bones}
    legs = sorted(n for n in names if n.startswith('leg'))
    arms = sorted(n for n in names if n.startswith('arm'))
    idle, walk, sleep, talk = {}, {}, {}, {}
    if 'head' in names:
        idle['head'] = {'rotation': keys([(0, 0, 0), (3, 4, 0), (0, 0, 0), (2, -4, 0)], 4.0)}
        walk['head'] = {'rotation': keys([(2, 0, 0), (-2, 0, 0)], 1.0)}
        talk['head'] = {'rotation': {'0': [0, 0, 0], '0.25': [-12, 0, 0], '0.5': [2, 0, 0], '0.75': [-8, 6, 0],
                                     '1.0': [0, -6, 0], '1.5': [0, 0, 0]}}
        sleep['head'] = {'rotation': keys([(0, 0, 0), (4, 0, 0)], 4.0)}
    if 'body' in names:
        idle['body'] = {'rotation': keys([(0, 0, 0), (1.5, 0, 1), (0, 0, 0), (1.5, 0, -1)], 4.0)}
    for i, arm in enumerate(arms):
        side = 1 if arm.startswith('arm_l') else -1
        phase = (i // 2) % 2
        idle[arm] = {'rotation': keys([(0, 0, 0), (0, 0, -3 * side)], 3.0)}
        swing = [(-22, 0, 0), (22, 0, 0)] if (side > 0) != bool(phase) else [(22, 0, 0), (-22, 0, 0)]
        walk[arm] = {'rotation': keys(swing, 1.0)}
    if 'arm_r' in names:
        talk['arm_r'] = {'rotation': {'0': [0, 0, 0], '0.3': [-70, 10, 0], '0.7': [-55, -10, 0],
                                      '1.1': [-70, 10, 0], '1.5': [0, 0, 0]}}
    for i, leg in enumerate(legs):
        side = 1 if '_l' in leg else -1
        front = 1 if not leg.endswith('2') else -1
        sign = side * front
        base = next((b.rotation for b in bones if b.name == leg and b.rotation), [0, 0, 0])
        walk[leg] = {'rotation': keys([(base[0] + 28 * sign, base[1], base[2]),
                                       (base[0] - 28 * sign, base[1], base[2])], 1.0)}
    for extra, motion in (('tail', [(-20, 8, 0), (-20, -8, 0)]), ('quills', [(-35, 0, 0), (-30, 0, 3)]),
                          ('ear_l', [(0, 0, -30), (0, 0, -38)]), ('ear_r', [(0, 0, 30), (0, 0, 38)]),
                          ('abdomen', [(0, 0, 0), (3, 0, 0)])):
        if extra in names:
            idle[extra] = {'rotation': keys(motion, 3.0)}
            walk[extra] = {'rotation': keys(motion, 1.0)}
    # Asleep: lying on the side, breathing slowly.
    sleep['root'] = {'rotation': [0, 0, 90], 'position': [-4, 2, 0]}
    if 'body' in names:
        sleep['body'] = {'scale': keys([(1, 1, 1), (1.04, 1, 1.04)], 4.0)}
    return {
        'format_version': '1.8.0',
        'animations': {
            'idle': {'loop': True, 'animation_length': 4.0, 'bones': idle},
            'walk': {'loop': True, 'animation_length': 1.0, 'bones': walk},
            'sleep': {'loop': True, 'animation_length': 4.0, 'bones': sleep},
            'talk': {'animation_length': 1.5, 'bones': talk},
        },
    }


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f, indent=1)
        f.write('\n')


def main():
    for name, design in DESIGNS.items():
        spec = design()
        bones = spec['bones']
        cubes = [c for b in bones for c in b.cubes]
        pack(cubes)
        img = Image.new('RGBA', (TEX, TEX), (0, 0, 0, 0))
        rng = random.Random(name)
        for cube in cubes:
            paint(img, cube, spec['palette'], rng)
        os.makedirs(f'{ASSETS}/textures/entity/narehate', exist_ok=True)
        img.save(f'{ASSETS}/textures/entity/narehate/{name}.png')
        write_json(f'{ASSETS}/geckolib/models/entity/narehate/{name}.geo.json', geometry(name, bones))
        write_json(f'{ASSETS}/geckolib/animations/entity/narehate/{name}.animation.json', animations(name, bones))
        print(name, len(bones), 'bones', len(cubes), 'cubes')


if __name__ == '__main__':
    main()
