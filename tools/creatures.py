"""Generates the GeckoLib models, animations and textures of the creatures of the Abyss, and their
entries in sounds.json (run from the repository root: python3 tools/creatures.py).

Every creature is an original design built from boxes with the helpers of narehates.py (bones,
box-UV packing, painting). Animations: idle and move (loops), attack and special (played once).
The front of a model is its north face (-Z). A positive X rotation tips the front down (checked on
the bent elder of the living city). Mirrored bones (left/right) get opposite Y and Z rotations.
Sounds are vanilla sound events played at another pitch ("type": "event").
"""
import json
import os
import random

from PIL import Image

import narehates as nh
from narehates import Bone, box, centred

ASSETS = nh.ASSETS


# ---------------------------------------------------------------------------------- designs

def hammerbeak():
    """A cliff bird with a hammer-headed beak: slate body, broad ragged wings, a fan tail."""
    return dict(
        palette=dict(base=(78, 88, 108), shade=(56, 62, 80), light=(120, 130, 150), accent=(222, 210, 180), eye=(230, 60, 40)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 6, 0], 'root', cubes=[centred(0, 3, 0, 7, 6, 11)]),
            Bone('neck', [0, 7, -5], 'body', cubes=[box(-2, 5, -8, 4, 4, 4, paint='light')]),
            Bone('head', [0, 8, -8], 'neck', cubes=[
                box(-2.5, 6, -12, 5, 5, 5, eyes=[(0, 1, 1, 1), (4, 1, 1, 1)]),
                box(-1, 7, -17, 2, 2, 5, paint='accent'),
                box(-3, 6, -19, 6, 4, 2, paint='accent')]),
            Bone('wing_l', [3.5, 8, 0], 'body', cubes=[box(3.5, 7.5, -4, 12, 1, 9, paint='plates'),
                                                       box(15.5, 7.5, -2, 4, 1, 6, paint='shade')]),
            Bone('wing_r', [-3.5, 8, 0], 'body', cubes=[box(-15.5, 7.5, -4, 12, 1, 9, paint='plates'),
                                                        box(-19.5, 7.5, -2, 4, 1, 6, paint='shade')]),
            Bone('tail', [0, 6, 5], 'body', cubes=[box(-3.5, 5.5, 5, 7, 1, 7, paint='shade')]),
            Bone('leg_l', [2, 3, 1], 'body', cubes=[box(1.5, 0, 0.5, 1, 3, 1, paint='accent')]),
            Bone('leg_r', [-2, 3, 1], 'body', cubes=[box(-2.5, 0, 0.5, 1, 3, 1, paint='accent')]),
        ])


def spinner(scale, legs, palette, crown):
    """The silkfang body plan: a fanged head with a pale mask, a slim thorax, a long abdomen ending in a
    spinneret, and long two-segment legs (a beam out of the thorax, a stilt down to the ground)."""
    s = scale

    def v(x):
        return round(x * s * 2) / 2

    hy = v(5)          # height of the underside of the body
    th = v(4)          # thorax height
    bones = [
        Bone('root', [0, 0, 0]),
        Bone('body', [0, hy, 0], 'root', cubes=[centred(0, hy, 0, v(6), th, v(6))]),
        Bone('head', [0, hy + th / 2, -v(3)], 'body', cubes=[
            box(-v(2.5), hy, -v(7), v(5), v(4), v(4), eyes=[(1, 1, 1, 1), (int(v(5)) - 2, 1, 1, 1)] + ([(4, 2, 2, 1)] if v(5) > 5 else [])),
            box(-v(2), hy + v(1), -v(7.5), v(4), v(2), 0.5, paint='accent')]),
        Bone('fang_l', [v(1), hy, -v(7)], 'head', cubes=[box(v(0.5), hy - v(2), -v(7.5), 1, v(2), 1, paint='accent')]),
        Bone('fang_r', [-v(1), hy, -v(7)], 'head', cubes=[box(-v(0.5) - 1, hy - v(2), -v(7.5), 1, v(2), 1, paint='accent')]),
        Bone('abdomen', [0, hy + th / 2, v(3)], 'body', cubes=[
            box(-v(4), hy - v(0.5), v(3), v(8), v(6), v(10), paint='bands'),
            box(-v(1), hy + v(1), v(13), v(2), v(2), v(1.5), paint='light')]),
    ]
    if crown:
        bones.append(Bone('crown', [0, hy + v(4), -v(5)], 'head', cubes=[
            box(-v(2) + i * v(1.5), hy + v(4), -v(6), 1, v(2) + (1 if i in (1, 2) else 0), 1, paint='accent') for i in range(4)]))
    # Legs: front to back, z positions along the thorax.
    zs = [-v(2.5), -v(0.8), v(0.8), v(2.5)][:legs // 2] if legs == 8 else [-v(2), 0, v(2)]
    reach = v(6)
    # Splay: front legs reach forward, back legs backward.
    splay = [40, 12, -12, -40] if legs == 8 else [35, 0, -35]
    for i, z in enumerate(zs):
        for side in (1, -1):
            name = f'leg_{"l" if side > 0 else "r"}{i + 1}'
            x0 = v(3) * side
            beam = box(x0 if side > 0 else x0 - reach, hy + th - 1, z - 0.5, reach, 1, 1, paint='shade')
            stilt = box(x0 + reach * side - (1 if side > 0 else 0), 0, z - 0.5, 1, hy + th - 1, 1, paint='shade')
            yaw = splay[i] * side
            bones.append(Bone(name, [x0, hy + th - 0.5, z], 'body', rotation=[0, yaw, 0] if yaw else None, cubes=[beam, stilt]))
    return dict(palette=palette, bones=bones)


def silkfang():
    return spinner(1.0, 6, dict(base=(92, 70, 96), shade=(60, 44, 66), light=(214, 206, 220), accent=(236, 232, 222),
                                eye=(160, 230, 255)), crown=False)


def silkfang_matriarch():
    return spinner(2.0, 8, dict(base=(70, 46, 82), shade=(44, 28, 54), light=(226, 216, 232), accent=(246, 240, 226),
                                eye=(255, 90, 160)), crown=True)


def weeper(scale, palette, faces):
    """The Corpse-Weeper body plan: a hunched pale bird, a long drooping neck, a mask of a face with dark
    streaks running down from the eyes, ragged wings, long dangling legs. The alpha has three faces."""
    s = scale

    def v(x):
        return round(x * s * 2) / 2

    head_cubes = [box(-v(2), v(4), -v(11), v(4), v(5), v(3), paint='light', eyes=[(1, 1, 1, 1), (int(v(4)) - 2, 1, 1, 1)]),
                  box(-v(1.5), v(2.5), -v(11.5), 1, v(2.5), 0.5, paint='accent'),
                  box(v(1.5) - 1, v(2.5), -v(11.5), 1, v(2.5), 0.5, paint='accent')]
    bones = [
        Bone('root', [0, 0, 0]),
        Bone('body', [0, v(7), 0], 'root', cubes=[centred(0, v(5), 0, v(6), v(5), v(9))]),
        Bone('neck', [0, v(9), -v(4)], 'body', cubes=[box(-v(1), v(5), -v(8), v(2), v(5), v(4), paint='light')]),
        Bone('head', [0, v(7), -v(8)], 'neck', cubes=head_cubes),
        Bone('wing_l', [v(3), v(9.5), 0], 'body', cubes=[box(v(3), v(9), -v(3.5), v(11), 1, v(8), paint='plates'),
                                                          box(v(5), v(8), v(3.5), v(8), 1, v(2), paint='accent')]),
        Bone('wing_r', [-v(3), v(9.5), 0], 'body', cubes=[box(-v(14), v(9), -v(3.5), v(11), 1, v(8), paint='plates'),
                                                           box(-v(13), v(8), v(3.5), v(8), 1, v(2), paint='accent')]),
        Bone('tail', [0, v(7), v(4.5)], 'body', cubes=[box(-v(1.5), v(6.5), v(4.5), v(3), 1, v(6), paint='shade')]),
        Bone('leg_l', [v(1.5), v(5), v(1)], 'body', cubes=[box(v(1), 0, v(0.5), 1, v(5), 1, paint='shade')]),
        Bone('leg_r', [-v(1.5), v(5), v(1)], 'body', cubes=[box(-v(1) - 1, 0, v(0.5), 1, v(5), 1, paint='shade')]),
    ]
    if faces > 1:
        for side, name in ((1, 'head_l'), (-1, 'head_r')):
            x0 = v(2.5) if side > 0 else -v(2.5) - v(3)
            bones.append(Bone(name, [v(1.5) * side, v(7), -v(8)], 'neck', rotation=[0, -25 * side, 0], cubes=[
                box(x0, v(3.5), -v(10.5), v(3), v(4), v(2.5), paint='light', eyes=[(0, 1, 1, 1), (int(v(3)) - 1, 1, 1, 1)]),
                box(x0 + 0.5, v(2), -v(11), 1, v(2), 0.5, paint='accent')]))
        bones.append(Bone('crest', [0, v(10), -v(9)], 'head', cubes=[
            box(-v(2) + i * v(1.3), v(9), -v(10), 1, v(2.5) + (1 if i in (1, 2) else 0), 1, paint='shade') for i in range(4)]))
    return dict(palette=palette, bones=bones)


def corpse_weeper():
    return weeper(1.0, dict(base=(176, 170, 160), shade=(110, 104, 98), light=(232, 226, 214), accent=(40, 34, 40), eye=(20, 16, 20)), 1)


def weeper_alpha():
    return weeper(1.8, dict(base=(150, 142, 136), shade=(86, 78, 76), light=(226, 218, 204), accent=(70, 20, 30), eye=(140, 20, 30)), 3)


def inbyo():
    """A heavy ape: broad hunched shoulders, knuckle-walking arms longer than its legs, a small head under a
    bony crest, two tusks, moss on the back."""
    return dict(
        palette=dict(base=(96, 84, 72), shade=(66, 58, 50), light=(132, 118, 100), accent=(88, 124, 64), eye=(240, 200, 80)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [3, 9, 2], 'root', cubes=[centred(3, 0, 2, 4, 9, 4)]),
            Bone('leg_r', [-3, 9, 2], 'root', cubes=[centred(-3, 0, 2, 4, 9, 4)]),
            Bone('body', [0, 9, 2], 'root', rotation=[20, 0, 0], cubes=[
                centred(0, 9, 1, 12, 13, 9),
                centred(0, 18, 4.5, 11, 3, 3, paint='spots'),
                centred(0, 14, 5, 9, 5, 2, paint='spots')]),
            Bone('head', [0, 22, -1], 'body', cubes=[
                centred(0, 21, -4, 6, 6, 5, eyes=[(1, 2, 1, 1), (4, 2, 1, 1)]),
                centred(0, 27, -3, 2, 2, 6, paint='light'),
                box(-2.5, 20, -7, 1, 3, 1, paint='light'),
                box(1.5, 20, -7, 1, 3, 1, paint='light')]),
            Bone('arm_l', [7.5, 20, 0], 'body', cubes=[centred(8, 0, -1, 4, 20, 4), centred(8, -1, -1.5, 5, 2, 5, paint='shade')]),
            Bone('arm_r', [-7.5, 20, 0], 'body', cubes=[centred(-8, 0, -1, 4, 20, 4), centred(-8, -1, -1.5, 5, 2, 5, paint='shade')]),
        ])


DESIGNS = {'hammerbeak': hammerbeak, 'silkfang': silkfang, 'silkfang_matriarch': silkfang_matriarch,
           'corpse_weeper': corpse_weeper, 'weeper_alpha': weeper_alpha, 'inbyo': inbyo}


# ---------------------------------------------------------------------------------- animations

def flyer_animations(names):
    idle, move, attack, special = {}, {}, {}, {}
    idle['wing_l'] = {'rotation': nh.keys([(0, 0, -25), (0, 0, 20)], 1.2)}
    idle['wing_r'] = {'rotation': nh.keys([(0, 0, 25), (0, 0, -20)], 1.2)}
    idle['body'] = {'position': nh.keys([(0, 0, 0), (0, 1, 0)], 1.2)}
    idle['tail'] = {'rotation': nh.keys([(0, 0, 0), (-6, 0, 0)], 1.2)}
    move['wing_l'] = {'rotation': nh.keys([(0, 0, -35), (0, 0, 30)], 0.5)}
    move['wing_r'] = {'rotation': nh.keys([(0, 0, 35), (0, 0, -30)], 0.5)}
    move['body'] = {'rotation': nh.keys([(8, 0, 0), (6, 0, 0)], 0.5), 'position': nh.keys([(0, 0, 0), (0, 1, 0)], 0.5)}
    move['neck'] = {'rotation': nh.keys([(-8, 0, 0), (-6, 0, 0)], 0.5)}
    for leg in ('leg_l', 'leg_r'):
        move[leg] = {'rotation': [60, 0, 0]}
        idle[leg] = {'rotation': [40, 0, 0]}
    attack['neck'] = {'rotation': {'0': [0, 0, 0], '0.12': [-30, 0, 0], '0.25': [45, 0, 0], '0.5': [0, 0, 0]}}
    attack['head'] = {'rotation': {'0': [0, 0, 0], '0.12': [-15, 0, 0], '0.25': [25, 0, 0], '0.5': [0, 0, 0]}}
    # The dive: wings swept back along the body, beak first.
    special['body'] = {'rotation': {'0': [0, 0, 0], '0.2': [45, 0, 0], '1.3': [45, 0, 0], '1.6': [0, 0, 0]}}
    special['wing_l'] = {'rotation': {'0': [0, 0, 0], '0.2': [0, -60, -10], '1.3': [0, -60, -10], '1.6': [0, 0, 0]}}
    special['wing_r'] = {'rotation': {'0': [0, 0, 0], '0.2': [0, 60, 10], '1.3': [0, 60, 10], '1.6': [0, 0, 0]}}
    special['neck'] = {'rotation': {'0': [0, 0, 0], '0.2': [-20, 0, 0], '1.3': [-20, 0, 0], '1.6': [0, 0, 0]}}
    return idle, move, attack, special, (1.2, 0.5, 0.5, 1.6)


def spinner_animations(bones, slow):
    k = slow
    names = {b.name for b in bones}
    base = {b.name: (b.rotation or [0, 0, 0])[1] for b in bones}
    legs = sorted(n for n in names if n.startswith('leg_'))
    idle, move, attack, special = {}, {}, {}, {}
    for leg in legs:
        side = 1 if leg.startswith('leg_l') else -1
        n = int(leg[-1])
        # Alternating gait: l1, r2, l3, r4 together, then the others.
        phase = (n + (0 if side > 0 else 1)) % 2
        a, b = (25, -25) if phase else (-25, 25)
        y = base[leg]
        move[leg] = {'rotation': nh.keys([(0, y + a * side, -10 * side * (1 - phase)), (0, y + b * side, -10 * side * phase)], 0.6 * k)}
        idle[leg] = {'rotation': nh.keys([(0, y, 0), (0, y + 3 * side * (1 if phase else -1), 0)], 3.0 * k)}
    idle['abdomen'] = {'rotation': nh.keys([(0, 0, 0), (-4, 0, 0)], 3.0 * k)}
    idle['fang_l'] = {'rotation': nh.keys([(0, 0, 0), (0, 12, 0), (0, 0, 0), (0, 0, 0)], 3.0 * k)}
    idle['fang_r'] = {'rotation': nh.keys([(0, 0, 0), (0, -12, 0), (0, 0, 0), (0, 0, 0)], 3.0 * k)}
    move['abdomen'] = {'rotation': nh.keys([(-3, 3, 0), (-3, -3, 0)], 0.6 * k)}
    move['body'] = {'position': nh.keys([(0, 0, 0), (0, 0.5, 0)], 0.3 * k)}
    t = 0.5 * k
    attack['head'] = {'rotation': {'0': [0, 0, 0], f'{0.4 * t:.3g}': [-20, 0, 0], f'{0.6 * t:.3g}': [20, 0, 0], f'{t:.3g}': [0, 0, 0]}}
    attack['body'] = {'position': {'0': [0, 0, 0], f'{0.4 * t:.3g}': [0, 0, 2], f'{0.6 * t:.3g}': [0, 0, -3], f'{t:.3g}': [0, 0, 0]}}
    attack['fang_l'] = {'rotation': {'0': [0, 0, 0], f'{0.4 * t:.3g}': [0, 35, 0], f'{0.6 * t:.3g}': [0, -15, 0], f'{t:.3g}': [0, 0, 0]}}
    attack['fang_r'] = {'rotation': {'0': [0, 0, 0], f'{0.4 * t:.3g}': [0, -35, 0], f'{0.6 * t:.3g}': [0, 15, 0], f'{t:.3g}': [0, 0, 0]}}
    # Special: rears up, front legs raised, spinneret aimed forward under the body.
    u = 0.8 * k
    special['body'] = {'rotation': {'0': [0, 0, 0], f'{0.3 * u:.3g}': [-25, 0, 0], f'{0.7 * u:.3g}': [-25, 0, 0], f'{u:.3g}': [0, 0, 0]}}
    special['abdomen'] = {'rotation': {'0': [0, 0, 0], f'{0.3 * u:.3g}': [50, 0, 0], f'{0.7 * u:.3g}': [50, 0, 0], f'{u:.3g}': [0, 0, 0]}}
    for leg in legs:
        if leg.endswith('1'):
            side = 1 if leg.startswith('leg_l') else -1
            y = base[leg]
            special[leg] = {'rotation': {'0': [0, y, 0], f'{0.3 * u:.3g}': [0, y + 20 * side, 40 * side],
                                         f'{0.7 * u:.3g}': [0, y + 20 * side, 40 * side], f'{u:.3g}': [0, y, 0]}}
    if 'crown' in names:
        special['crown'] = {'rotation': {'0': [0, 0, 0], f'{0.3 * u:.3g}': [-30, 0, 0], f'{u:.3g}': [0, 0, 0]}}
    return idle, move, attack, special, (3.0 * k, 0.6 * k, t, u)


def alpha_animations(names):
    """The alpha flies like a weeper; on the ground (idle) she folds her wings and weeps, heads bowed."""
    _, move, attack, special, _ = flyer_animations(names)
    idle = {
        'wing_l': {'rotation': [0, -55, -30]},
        'wing_r': {'rotation': [0, 55, 30]},
        'neck': {'rotation': nh.keys([(30, 0, 0), (36, 0, 0)], 2.0)},
        'head': {'rotation': nh.keys([(15, 0, 0), (20, 0, 4), (15, 0, 0), (20, 0, -4)], 2.0)},
        'tail': {'rotation': [20, 0, 0]},
    }
    for side, name in ((1, 'head_l'), (-1, 'head_r')):
        idle[name] = {'rotation': nh.keys([(10, -25 * side, 0), (18, -25 * side, 0)], 2.0)}
        move[name] = {'rotation': [0, -25 * side, 0]}
    # Attack while resting: a sob that shakes the whole body; special: the chorus, all three heads up.
    special = dict(special)
    special['neck'] = {'rotation': {'0': [0, 0, 0], '0.3': [-40, 0, 0], '1.2': [-40, 0, 0], '1.6': [0, 0, 0]}}
    for side, name in ((1, 'head_l'), (-1, 'head_r')):
        special[name] = {'rotation': {'0': [0, -25 * side, 0], '0.3': [-30, -45 * side, 0], '1.2': [-30, -45 * side, 0], '1.6': [0, -25 * side, 0]}}
    special.pop('body', None)
    special.pop('wing_l', None)
    special.pop('wing_r', None)
    special['wing_l'] = {'rotation': {'0': [0, 0, 0], '0.3': [0, 0, -50], '1.2': [0, 0, -50], '1.6': [0, 0, 0]}}
    special['wing_r'] = {'rotation': {'0': [0, 0, 0], '0.3': [0, 0, 50], '1.2': [0, 0, 50], '1.6': [0, 0, 0]}}
    return idle, move, attack, special, (2.0, 0.5, 0.5, 1.6)


def ape_animations(names):
    idle = {
        'body': {'rotation': nh.keys([(20, 0, 0), (22, 0, 0)], 3.0)},
        'head': {'rotation': nh.keys([(0, 0, 0), (0, 15, 0), (0, 0, 0), (0, -15, 0)], 4.0)},
        'arm_l': {'rotation': nh.keys([(-20, 0, 0), (-22, 0, -2)], 3.0)},
        'arm_r': {'rotation': nh.keys([(-20, 0, 0), (-22, 0, 2)], 3.0)},
    }
    move = {
        'body': {'rotation': nh.keys([(22, 0, 3), (22, 0, -3)], 0.9)},
        'arm_l': {'rotation': nh.keys([(-45, 0, 0), (5, 0, 0)], 0.9)},
        'arm_r': {'rotation': nh.keys([(5, 0, 0), (-45, 0, 0)], 0.9)},
        'leg_l': {'rotation': nh.keys([(25, 0, 0), (-25, 0, 0)], 0.9)},
        'leg_r': {'rotation': nh.keys([(-25, 0, 0), (25, 0, 0)], 0.9)},
    }
    attack = {
        'body': {'rotation': {'0': [20, 0, 0], '0.25': [-10, 0, 0], '0.45': [40, 0, 0], '0.7': [20, 0, 0]}},
        'arm_l': {'rotation': {'0': [-20, 0, 0], '0.25': [-170, 0, -10], '0.45': [-40, 0, 0], '0.7': [-20, 0, 0]}},
        'arm_r': {'rotation': {'0': [-20, 0, 0], '0.25': [-170, 0, 10], '0.45': [-40, 0, 0], '0.7': [-20, 0, 0]}},
    }
    beat_l, beat_r = {}, {}
    for i in range(6):
        t = 0.15 + i * 0.15
        beat_l[f'{t:.3g}'] = [-95, 0, 25] if i % 2 == 0 else [-60, 0, 5]
        beat_r[f'{t:.3g}'] = [-60, 0, -5] if i % 2 == 0 else [-95, 0, -25]
    beat_l['0'] = [-20, 0, 0]
    beat_r['0'] = [-20, 0, 0]
    beat_l['1.2'] = [-20, 0, 0]
    beat_r['1.2'] = [-20, 0, 0]
    special = {
        'body': {'rotation': {'0': [20, 0, 0], '0.15': [-15, 0, 0], '1.05': [-15, 0, 0], '1.2': [20, 0, 0]}},
        'head': {'rotation': {'0': [0, 0, 0], '0.15': [-25, 0, 0], '1.05': [-25, 0, 0], '1.2': [0, 0, 0]}},
        'arm_l': {'rotation': beat_l},
        'arm_r': {'rotation': beat_r},
    }
    return idle, move, attack, special, (4.0, 0.9, 0.7, 1.2)


def animations(name, bones):
    names = {b.name for b in bones}
    if name in ('hammerbeak', 'corpse_weeper'):
        idle, move, attack, special, lengths = flyer_animations(names)
    elif name == 'weeper_alpha':
        idle, move, attack, special, lengths = alpha_animations(names)
    elif name == 'inbyo':
        idle, move, attack, special, lengths = ape_animations(names)
    else:
        idle, move, attack, special, lengths = spinner_animations(bones, 1.6 if name == 'silkfang_matriarch' else 1.0)
    li, lm, la, ls = lengths
    return {
        'format_version': '1.8.0',
        'animations': {
            'idle': {'loop': True, 'animation_length': li, 'bones': idle},
            'move': {'loop': True, 'animation_length': lm, 'bones': move},
            'attack': {'animation_length': la, 'bones': attack},
            'special': {'animation_length': ls, 'bones': special},
        },
    }


# ---------------------------------------------------------------------------------- sounds

def ev(name, pitch, volume=1.0):
    return {'name': name, 'type': 'event', 'pitch': pitch, 'volume': volume}


SOUNDS = {
    'hammerbeak': dict(
        ambient=[ev('minecraft:entity.parrot.ambient', 0.55), ev('minecraft:entity.phantom.ambient', 1.6, 0.4)],
        hurt=[ev('minecraft:entity.parrot.hurt', 0.6)],
        death=[ev('minecraft:entity.parrot.death', 0.5)],
        attack=[ev('minecraft:entity.phantom.bite', 1.3)],
        special=[ev('minecraft:entity.phantom.swoop', 1.4)]),
    'silkfang': dict(
        ambient=[ev('minecraft:entity.spider.ambient', 1.35, 0.8)],
        hurt=[ev('minecraft:entity.spider.hurt', 1.3)],
        death=[ev('minecraft:entity.spider.death', 1.3)],
        attack=[ev('minecraft:entity.spider.ambient', 1.8)],
        special=[ev('minecraft:entity.llama.spit', 0.7)]),
    'silkfang_matriarch': dict(
        ambient=[ev('minecraft:entity.spider.ambient', 0.5), ev('minecraft:entity.warden.ambient', 1.6, 0.5)],
        hurt=[ev('minecraft:entity.spider.hurt', 0.5)],
        death=[ev('minecraft:entity.spider.death', 0.45), ev('minecraft:entity.ravager.death', 1.4, 0.6)],
        attack=[ev('minecraft:entity.ravager.attack', 1.3)],
        special=[ev('minecraft:entity.llama.spit', 0.4), ev('minecraft:entity.warden.roar', 1.7, 0.6)]),
    'corpse_weeper': dict(
        ambient=[ev('minecraft:entity.ghast.ambient', 1.6, 0.35), ev('minecraft:entity.ghast.ambient', 1.8, 0.3)],
        hurt=[ev('minecraft:entity.parrot.hurt', 0.7)],
        death=[ev('minecraft:entity.ghast.death', 1.8, 0.6)],
        attack=[ev('minecraft:entity.phantom.bite', 1.6)],
        # A human voice: the call it throws to lure.
        special=[ev('minecraft:entity.villager.ambient', 0.85), ev('minecraft:entity.player.hurt', 1.0),
                 ev('minecraft:entity.wandering_trader.ambient', 0.9)]),
    'weeper_alpha': dict(
        ambient=[ev('minecraft:entity.ghast.ambient', 1.1, 0.8)],
        hurt=[ev('minecraft:entity.ghast.hurt', 1.3)],
        death=[ev('minecraft:entity.ghast.death', 1.0)],
        attack=[ev('minecraft:entity.phantom.bite', 1.0)],
        special=[ev('minecraft:entity.ghast.scream', 1.2), ev('minecraft:entity.ghast.scream', 0.9)]),
    'inbyo': dict(
        ambient=[ev('minecraft:entity.polar_bear.ambient', 0.7)],
        hurt=[ev('minecraft:entity.polar_bear.hurt', 0.8)],
        death=[ev('minecraft:entity.polar_bear.death', 0.7)],
        attack=[ev('minecraft:entity.ravager.attack', 1.2)],
        special=[ev('minecraft:entity.ravager.roar', 1.3)]),
}


def write_sounds():
    path = f'{ASSETS}/sounds.json'
    with open(path) as f:
        data = json.load(f)
    for creature, kinds in SOUNDS.items():
        for kind, sounds in kinds.items():
            key = f'entity.{creature}.{kind}'
            data[key] = {'sounds': sounds, 'subtitle': f'subtitles.abysse.{key}'}
    with open(path, 'w') as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write('\n')


# ---------------------------------------------------------------------------------- output

def main():
    for name, design in DESIGNS.items():
        spec = design()
        bones = spec['bones']
        cubes = [c for b in bones for c in b.cubes]
        nh.pack(cubes)
        img = Image.new('RGBA', (nh.TEX, nh.TEX), (0, 0, 0, 0))
        rng = random.Random(name)
        for cube in cubes:
            nh.paint(img, cube, spec['palette'], rng)
        os.makedirs(f'{ASSETS}/textures/entity/creature', exist_ok=True)
        img.save(f'{ASSETS}/textures/entity/creature/{name}.png')
        geo = nh.geometry(name, bones)
        # Wide creatures: the culling box must hold the whole model.
        span = max(max(abs(c.origin[0]), abs(c.origin[0] + c.size[0]), abs(c.origin[2]), abs(c.origin[2] + c.size[2]))
                   for c in cubes)
        geo['minecraft:geometry'][0]['description']['visible_bounds_width'] = max(3, round(2 * span / 16 + 1))
        nh.write_json(f'{ASSETS}/geckolib/models/entity/creature/{name}.geo.json', geo)
        nh.write_json(f'{ASSETS}/geckolib/animations/entity/creature/{name}.animation.json', animations(name, bones))
        print(name, len(bones), 'bones', len(cubes), 'cubes')
    write_sounds()


if __name__ == '__main__':
    main()
