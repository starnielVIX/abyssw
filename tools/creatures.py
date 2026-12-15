"""Generates the GeckoLib models, animations and textures of the creatures of the Abyss, and their
entries in sounds.json (run from the repository root: python3 tools/creatures.py).

Every creature is an original design built from boxes with the helpers of narehates.py (bones,
box-UV packing, painting). Animations: idle and move (loops), attack and special (played once).
The front of a model is its north face (-Z). A positive X rotation tips the front down (checked on
the bent elder of the living city). Mirrored bones (left/right) get opposite Y and Z rotations.
Sounds are vanilla sound events played at another pitch ("type": "event"), unless tools/elevenlabs.py made one.
"""
import json
import math
import os
import random

from PIL import Image

import narehates as nh
import refpaint
from narehates import Bone, box, centred

ASSETS = nh.ASSETS
TEX = nh.TEX


# ---------------------------------------------------------------------------------- designs

def hammerbeak():
    """A cliff bird with a hammer-headed beak, modelled and painted after the PixelLab reference sprites of
    tools/pixellab/creatures/hammerbeak (side, front, top): a hunched slate body, a grey crest, a tan skull plate
    round red eyes, a bone beak swelling into a hooked hammer head, broad ragged wings and a fan tail."""
    def r(cube, marks=(), **faces):
        return refpaint.ref(cube, marks, **faces)
    eye = (205, 40, 40)
    wing = (62, 60, 122, 100)          # the right wing of the top view, straightened (root left, leading edge up)
    shear = (56, 0.45)
    beak_side = ('side', (104, 12, 114, 28), 'o')
    hammer_side = ('side', (111, 14, 121, 41), 'o')
    return dict(
        palette=dict(base=(78, 88, 108), shade=(56, 62, 80), light=(120, 130, 150), accent=(222, 210, 180), eye=(230, 60, 40)),
        refs='hammerbeak',
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 6, 0], 'root', cubes=[r(
                centred(0, 4, 1, 8, 7, 12),
                left=('side', (44, 13, 92, 47), 'ho'), right=('side', (44, 13, 92, 47), 'o'),
                top=('side', (56, 16, 92, 40), 'ro'), bottom=('side', (52, 38, 84, 48), 'do'),
                front=('front', (46, 62, 82, 80), 'o'), back=('side', (40, 22, 56, 40), 'o'))]),
            Bone('neck', [0, 10, -5], 'body', cubes=[r(
                centred(0, 7.5, -6.5, 6, 5, 3),
                left=('side', (84, 14, 96, 34), 'ho'), right=('side', (84, 14, 96, 34), 'o'),
                top=('side', (84, 10, 96, 20), 'ro'), front=('front', (50, 56, 78, 68), 'o'),
                star=('side', (60, 40, 80, 48), 'do'))]),
            Bone('head', [0, 11, -8], 'neck', cubes=[
                r(centred(0, 9, -10.5, 6, 6, 5),
                  marks=[('left', 1, 2, eye), ('right', 3, 2, eye), ('front', 0, 2, eye), ('front', 5, 2, eye)],
                  left=('side', (92, 9, 106, 31), 'ho'), right=('side', (92, 9, 106, 31), 'o'),
                  front=('front', (50, 42, 78, 60), 'o'), top=('side', (88, 8, 100, 16), 'ro'),
                  bottom=('side', (96, 26, 104, 32), 'o'), back=('side', (84, 14, 92, 30), 'o')),
                r(centred(0, 14.5, -9, 4, 2, 5), star=('front', (52, 38, 76, 46), 'o'), top=('side', (88, 8, 100, 16), 'ro')),
                # The ragged crest: a thin plane whose sides carry the drawn spikes (cut out).
                r(centred(0, 16.5, -8.5, 1, 4, 6), left=('side', (84, 2, 102, 13), 'h'), right=('side', (84, 2, 102, 13)),
                  star=None),
                r(centred(0, 9.5, -15, 3, 4, 4),
                  left=beak_side[:2] + ('ho',), right=beak_side, front=('front', (60, 40, 69, 74), 'o'),
                  star=('side', (104, 12, 114, 18), 'ro')),
                r(centred(0, 6.5, -18.5, 5, 7, 3),
                  left=hammer_side[:2] + ('ho',), right=hammer_side, front=('front', (60, 46, 69, 74), 'o'),
                  star=('side', (112, 16, 121, 30), 'o'))]),
            Bone('wing_l', [4, 10, 0], 'body', cubes=[
                r(box(3.5, 8.5, -4, 4, 2, 7), star=('top', (62, 62, 84, 80), 'o', shear)),
                r(box(4, 9.5, -4, 20, 1, 12), top=('top', wing, 'v', shear), bottom=('top', wing, 'vd', shear),
                  front=('top', (62, 62, 122, 66), 'o', shear), star=None)]),
            Bone('wing_r', [-4, 10, 0], 'body', cubes=[
                r(box(-7.5, 8.5, -4, 4, 2, 7), star=('top', (62, 62, 84, 80), 'o', shear)),
                r(box(-24, 9.5, -4, 20, 1, 12), top=('top', wing, 'R', shear), bottom=('top', wing, 'Rd', shear),
                  front=('top', (62, 62, 122, 66), 'ho', shear), star=None)]),
            Bone('tail', [0, 8, 6], 'body', cubes=[r(
                box(-5, 7.5, 6, 10, 1, 10), top=('side', (6, 16, 40, 52), 'r'), bottom=('side', (6, 16, 40, 52), 'rd'),
                star=None)]),
            Bone('leg_l', [2, 4, 1], 'body', cubes=[
                r(box(1, 1, 0, 2, 3, 2), star=('side', (64, 50, 70, 57), 'o')),
                r(box(0.5, 0, -1.5, 3, 1, 4), star=('side', (60, 54, 78, 58), 'o'))]),
            Bone('leg_r', [-2, 4, 1], 'body', cubes=[
                r(box(-3, 1, 0, 2, 3, 2), star=('side', (64, 50, 70, 57), 'o')),
                r(box(-3.5, 0, -1.5, 3, 1, 4), star=('side', (60, 54, 78, 58), 'o'))]),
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


def madokajack():
    """A vast eyeless raptor: a hooked bone skull with two horns, a long scaly body, two great wings in two
    segments and a pair of hind wings, a whip tail ending in a fin, talons hanging under the body."""
    return dict(
        palette=dict(base=(54, 48, 58), shade=(34, 30, 38), light=(214, 204, 186), accent=(120, 36, 34), eye=(10, 8, 10)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 14, 0], 'root', cubes=[centred(0, 10, 0, 12, 9, 22, paint='plates')]),
            Bone('neck', [0, 16, -10], 'body', cubes=[box(-3, 12, -18, 6, 6, 8)]),
            Bone('head', [0, 15, -18], 'neck', cubes=[
                box(-4, 11, -27, 8, 7, 9, paint='light'),
                box(-2, 9, -33, 4, 6, 6, paint='light'),
                box(-3.5, 18, -23, 1.5, 5, 1.5, paint='light'),
                box(2, 18, -23, 1.5, 5, 1.5, paint='light')]),
            Bone('jaw', [0, 11, -24], 'head', cubes=[box(-3, 9, -31, 6, 2, 7, paint='shade')]),
            Bone('wing_l', [6, 18, -4], 'body', cubes=[box(6, 17.5, -10, 22, 1, 14, paint='accent'),
                                                       box(6, 18, -11, 22, 1.5, 1.5, paint='light')]),
            Bone('wing_l2', [28, 18, -4], 'wing_l', cubes=[box(28, 17.5, -9, 18, 1, 10, paint='accent'),
                                                          box(28, 18, -10, 18, 1.5, 1.5, paint='light')]),
            Bone('wing_r', [-6, 18, -4], 'body', cubes=[box(-28, 17.5, -10, 22, 1, 14, paint='accent'),
                                                        box(-28, 18, -11, 22, 1.5, 1.5, paint='light')]),
            Bone('wing_r2', [-28, 18, -4], 'wing_r', cubes=[box(-46, 17.5, -9, 18, 1, 10, paint='accent'),
                                                           box(-46, 18, -10, 18, 1.5, 1.5, paint='light')]),
            Bone('hind_l', [6, 15, 7], 'body', cubes=[box(6, 14.5, 4, 12, 1, 8, paint='accent')]),
            Bone('hind_r', [-6, 15, 7], 'body', cubes=[box(-18, 14.5, 4, 12, 1, 8, paint='accent')]),
            Bone('tail', [0, 13, 11], 'body', cubes=[box(-2, 11, 11, 4, 4, 12)]),
            Bone('tail2', [0, 13, 23], 'tail', cubes=[box(-1, 12, 23, 2, 2, 12, paint='shade'),
                                                     box(-4, 12.5, 31, 8, 1, 5, paint='accent')]),
            Bone('leg_l', [3, 10, 0], 'body', cubes=[box(2, 2, -1, 2, 8, 2, paint='shade'), box(1.5, 0, -3, 3, 2, 4, paint='light')]),
            Bone('leg_r', [-3, 10, 0], 'body', cubes=[box(-4, 2, -1, 2, 8, 2, paint='shade'), box(-4.5, 0, -3, 3, 2, 4, paint='light')]),
        ])


def neritantan():
    """A small round rodent of the ledges: huge upright ears, a pink nose and two front teeth, a long tail
    curled up into a pale tuft."""
    return dict(
        palette=dict(base=(182, 150, 112), shade=(130, 104, 78), light=(236, 222, 196), accent=(226, 150, 150), eye=(20, 20, 20)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 4, 0], 'root', cubes=[centred(0, 2, 0.5, 5, 4, 7)]),
            Bone('head', [0, 5, -3], 'body', cubes=[
                box(-2, 3, -6.5, 4, 4, 4, eyes=[(0, 1, 1, 1), (3, 1, 1, 1)]),
                box(-0.5, 4, -7, 1, 1, 0.5, paint='accent'),
                box(-0.5, 2.5, -6.7, 1, 1, 0.5, paint='light')]),
            Bone('ear_l', [1, 7, -4.5], 'head', cubes=[box(0.5, 7, -5, 3, 5, 1, paint='light')]),
            Bone('ear_r', [-1, 7, -4.5], 'head', cubes=[box(-3.5, 7, -5, 3, 5, 1, paint='light')]),
            Bone('tail', [0, 4, 4], 'body', cubes=[box(-0.5, 3.5, 4, 1, 1, 6, paint='shade')]),
            Bone('tail2', [0, 4, 9.5], 'tail', cubes=[box(-0.5, 4, 9, 1, 5, 1, paint='shade'), box(-1, 9, 8.5, 2, 2, 2, paint='light')]),
            Bone('leg_fl', [1.5, 2, -2], 'body', cubes=[box(1, 0, -2.5, 1, 2, 1, paint='shade')]),
            Bone('leg_fr', [-1.5, 2, -2], 'body', cubes=[box(-2, 0, -2.5, 1, 2, 1, paint='shade')]),
            Bone('leg_bl', [1.5, 2, 2.5], 'body', cubes=[box(1, 0, 2, 1.5, 2, 1.5, paint='shade')]),
            Bone('leg_br', [-1.5, 2, 2.5], 'body', cubes=[box(-2.5, 0, 2, 1.5, 2, 1.5, paint='shade')]),
        ])


def amakagame():
    """A low flowering bush on a skirt of leaves; its top is two halves that open sideways on a red maw lined
    with pale teeth, two yellow eyes at the back of the throat."""
    jaw_l = [box(0, 5, -5.5, 5.5, 6, 11, paint='spots'),
             box(1.5, 11, -3, 2, 1.5, 2, paint='accent'), box(2, 11, 2, 2, 1.5, 2, paint='accent')]
    jaw_r = [box(-5.5, 5, -5.5, 5.5, 6, 11, paint='spots'),
             box(-3.5, 11, -1, 2, 1.5, 2, paint='accent')]
    for i in range(4):
        jaw_l.append(box(0.2, 3.5, -4.5 + i * 2.8, 1, 1.5, 1, paint='accent'))
        jaw_r.append(box(-1.2, 3.5, -4.5 + i * 2.8, 1, 1.5, 1, paint='accent'))
    return dict(
        palette=dict(base=(66, 112, 56), shade=(42, 74, 40), light=(156, 34, 46), accent=(238, 228, 204), eye=(250, 226, 120)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('base', [0, 0, 0], 'root', cubes=[
                centred(0, 0, 0, 12, 5, 12, paint='spots'),
                box(-8, 0, -2, 3, 2, 4, paint='shade'), box(5, 0, -2, 3, 2, 4, paint='shade'),
                box(-2, 0, -8, 4, 2, 3, paint='shade'), box(-2, 0, 5, 4, 2, 3, paint='shade')]),
            Bone('maw', [0, 5, 0], 'base', cubes=[centred(0, 4.5, 0, 10, 1, 10, paint='light'),
                                                 box(-3, 4.5, 2, 6, 2.5, 2, paint='light', eyes=[(1, 0, 1, 1), (4, 0, 1, 1)])]),
            Bone('jaw_l', [5.5, 5, 0], 'base', cubes=jaw_l),
            Bone('jaw_r', [-5.5, 5, 0], 'base', cubes=jaw_r),
        ])


def crimson_splitjaw():
    """A long crimson serpent with pale bone spines along its back, two pairs of fins, a bladed tail, and a
    snout split into four jaws (top, bottom and two sides) lined with fangs."""
    bones = [
        Bone('root', [0, 0, 0]),
        Bone('neck', [0, 11, 0], 'root', cubes=[box(-4, 7, -4, 8, 8, 8, paint='plates'), box(-0.5, 15, -2, 1, 2, 3, paint='light')]),
        Bone('head', [0, 11, -4], 'neck', cubes=[
            box(-4.5, 7, -12, 9, 8, 8, eyes=[(1, 2, 2, 1), (6, 2, 2, 1)]),
            box(-7, 12, -6, 14, 5, 1, paint='shade')]),
        Bone('jaw_top', [0, 13, -12], 'head', cubes=[box(-3, 13, -20, 6, 2, 8),
                                                    box(-2.5, 11.5, -19.5, 1, 1.5, 1, paint='accent'),
                                                    box(1.5, 11.5, -19.5, 1, 1.5, 1, paint='accent')]),
        Bone('jaw_low', [0, 9, -12], 'head', cubes=[box(-3, 8, -20, 6, 2, 8, paint='light'),
                                                   box(-2.5, 10, -19.5, 1, 1.5, 1, paint='accent'),
                                                   box(1.5, 10, -19.5, 1, 1.5, 1, paint='accent')]),
        Bone('jaw_l', [3, 11, -12], 'head', cubes=[box(3, 9.5, -19, 2, 3, 7, paint='shade'),
                                                  box(2.2, 10.5, -18.5, 1, 1, 1, paint='accent')]),
        Bone('jaw_r', [-3, 11, -12], 'head', cubes=[box(-5, 9.5, -19, 2, 3, 7, paint='shade'),
                                                   box(-3.2, 10.5, -18.5, 1, 1, 1, paint='accent')]),
    ]
    widths = [7, 6, 6, 5, 5, 4, 3]
    parent = 'neck'
    for i, w in enumerate(widths):
        z = 4 + 8 * i
        name = f'seg{i + 1}'
        bones.append(Bone(name, [0, 11, z], parent, cubes=[box(-w / 2, 11 - w / 2, z, w, w, 8, paint='plates'),
                                                         box(-0.5, 11 + w / 2, z + 3, 1, 2, 2, paint='light')]))
        parent = name
    bones.append(Bone('tail', [0, 11, 60], parent, cubes=[box(-1, 10, 60, 2, 2, 6, paint='shade'),
                                                          box(-0.5, 7, 63, 1, 8, 6, paint='light')]))
    bones += [
        Bone('fin_l', [3.5, 12, 6], 'seg1', cubes=[box(3.5, 11.5, 3, 10, 1, 7, paint='shade')]),
        Bone('fin_r', [-3.5, 12, 6], 'seg1', cubes=[box(-13.5, 11.5, 3, 10, 1, 7, paint='shade')]),
        Bone('fin_l2', [2.5, 12, 30], 'seg4', cubes=[box(2.5, 11.5, 28, 7, 1, 5, paint='shade')]),
        Bone('fin_r2', [-2.5, 12, 30], 'seg4', cubes=[box(-9.5, 11.5, 28, 7, 1, 5, paint='shade')]),
    ]
    return dict(palette=dict(base=(150, 28, 36), shade=(92, 16, 24), light=(230, 196, 160), accent=(244, 232, 210), eye=(250, 210, 60)),
                bones=bones)


def shroombear():
    """A heavy bear of the caps: shaggy grey-brown fur, a blunt snout, small sunk eyes and a grove of red
    mushroom caps growing out of its back and shoulders."""
    caps = []
    for (x, z, h, w) in ((-4, -6, 4, 7), (4, -3, 6, 8), (-3, 3, 7, 9), (4, 6, 3, 6), (0, -1, 9, 6)):
        caps.append(box(x - 1, 20, z - 1, 2, h, 2, paint='accent'))
        caps.append(box(x - w / 2, 20 + h, z - w / 2, w, 2, w, paint='light'))
        caps.append(box(x - 1, 22 + h, z - 1, 2, 0.5, 2, paint='accent'))
    return dict(
        palette=dict(base=(104, 88, 76), shade=(70, 58, 50), light=(168, 52, 44), accent=(232, 220, 196), eye=(240, 160, 60)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 14, 0], 'root', cubes=[centred(0, 8, 0, 18, 12, 22, paint='cracks')]),
            Bone('caps', [0, 20, 0], 'body', cubes=caps),
            Bone('head', [0, 15, -11], 'body', cubes=[
                box(-5, 10, -19, 10, 9, 8, eyes=[(2, 2, 1, 1), (7, 2, 1, 1)]),
                box(-3, 10, -22, 6, 5, 3, paint='shade'),
                box(-1, 13.5, -22.3, 2, 1.5, 0.3, paint='accent'),
                box(-5.5, 18, -14, 3, 3, 2, paint='shade'), box(2.5, 18, -14, 3, 3, 2, paint='shade')]),
            Bone('leg_fl', [5, 9, -7], 'body', cubes=[box(3, 0, -10, 5, 9, 5, paint='shade')]),
            Bone('leg_fr', [-5, 9, -7], 'body', cubes=[box(-8, 0, -10, 5, 9, 5, paint='shade')]),
            Bone('leg_bl', [5, 9, 7], 'body', cubes=[box(3, 0, 5, 5, 9, 5, paint='shade')]),
            Bone('leg_br', [-5, 9, 7], 'body', cubes=[box(-8, 0, 5, 5, 9, 5, paint='shade')]),
        ])


def amaranthine_deceptor():
    """A clump of deep red amaranth on a cushion of leaves; up close the flower heads are swarming tiny
    parasites with pin-point yellow eyes."""
    bones = [Bone('root', [0, 0, 0]),
             Bone('mound', [0, 0, 0], 'root', cubes=[centred(0, 0, 0, 10, 2, 10, paint='spots'),
                                                    box(-6, 0, -2, 2, 1, 4, paint='shade'), box(4, 0, -1, 2, 1, 3, paint='shade')])]
    for i, (x, z, h) in enumerate(((-2.5, -2, 5), (2.5, -1.5, 6), (0, 2, 7), (-3, 2.5, 4), (3, 3, 5), (0, -3.5, 4))):
        bones.append(Bone(f'flower{i + 1}', [x, 2, z], 'mound', cubes=[
            box(x - 0.5, 2, z - 0.5, 1, h, 1, paint='shade'),
            box(x - 1.5, 2 + h, z - 1.5, 3, 3, 3, paint='light', eyes=[(0, 1, 1, 1), (2, 0, 1, 1)] if i % 2 == 0 else [(1, 1, 1, 1)]),
            box(x - 1, 5 + h, z - 1, 2, 1.5, 2, paint='light')]))
    return dict(palette=dict(base=(62, 104, 54), shade=(40, 70, 38), light=(164, 30, 82), accent=(214, 96, 150), eye=(250, 224, 90)),
                bones=bones)


def kazura_squid():
    """A pale lilac squid that hangs under the caps: banded mantle pressed against the ceiling, two
    turquoise eyes, a black beak underneath, six dangling arms and two long club-ended whips."""
    bones = [Bone('root', [0, 0, 0]),
             Bone('mantle', [0, 15, 0], 'root', cubes=[
                 centred(0, 15, 0, 12, 10, 12, paint='bands', eyes=[(2, 3, 2, 2), (8, 3, 2, 2)]),
                 centred(0, 13.5, 0, 9, 1.5, 9, paint='shade'),
                 centred(0, 12, 0, 3, 1.5, 3, paint='accent')])]
    for i in range(6):
        a = 2 * math.pi * i / 6 + math.pi / 6
        x, z = round(4 * math.cos(a), 1), round(4 * math.sin(a), 1)
        bones.append(Bone(f'arm{i + 1}', [x, 14, z], 'mantle', cubes=[box(x - 0.75, 7, z - 0.75, 1.5, 7, 1.5, paint='light')]))
        bones.append(Bone(f'arm{i + 1}b', [x, 7, z], f'arm{i + 1}', cubes=[box(x - 0.5, 1, z - 0.5, 1, 6, 1, paint='light')]))
    for side, x in (('whip_l', 1.5), ('whip_r', -1.5)):
        bones.append(Bone(side, [x, 13, -1.5], 'mantle', cubes=[box(x - 0.5, 1, -2, 1, 12, 1, paint='shade'),
                                                             box(x - 1, -1, -2.5, 2, 2.5, 2, paint='light')]))
    return dict(palette=dict(base=(196, 176, 204), shade=(140, 112, 152), light=(226, 212, 232), accent=(34, 26, 32), eye=(40, 200, 186)),
                bones=bones)


def orb_piercer():
    """A great orb of slate-blue armour plates on four short claws, one wide red eye in front, bristling
    on every side with pale spines tipped in green venom."""
    def spine(axis, sign, a, b):
        # A spine standing out of the orb (centre y 16, half size 12) along one axis, with its venom tip.
        if axis == 'y':
            return [box(a - 0.75, 26, b - 0.75, 1.5, 7, 1.5, paint='light'), box(a - 0.5, 33, b - 0.5, 1, 1.5, 1, paint='accent')]
        if axis == 'x':
            x0 = 10 if sign > 0 else -17
            tip = 17 if sign > 0 else -18.5
            return [box(x0, a - 0.75, b - 0.75, 7, 1.5, 1.5, paint='light'), box(tip, a - 0.5, b - 0.5, 1.5, 1, 1, paint='accent')]
        z0 = 10 if sign > 0 else -17
        tip = 17 if sign > 0 else -18.5
        return [box(a - 0.75, b - 0.75, z0, 1.5, 1.5, 7, paint='light'), box(a - 0.5, b - 0.5, tip, 1, 1, 1.5, paint='accent')]

    def spines(axis, sign, points):
        return [c for (a, b) in points for c in spine(axis, sign, a, b)]

    grid = [(-7, -7), (0, -8), (7, -6), (-8, 0), (0, 0), (8, 1), (-6, 7), (1, 8), (7, 7)]
    side = [(10, -7), (17, 0), (23, 6), (9, 5), (22, -6), (16, -8), (15, 8)]
    return dict(
        texture=256,
        palette=dict(base=(70, 84, 98), shade=(44, 54, 66), light=(214, 224, 200), accent=(120, 210, 80), eye=(240, 64, 52)),
        bones=[
            Bone('root', [0, 0, 0]),
            # A rounded orb: a core and three slabs, each reaching out to one pair of faces.
            Bone('body', [0, 16, 0], 'root', cubes=[centred(0, 6, 0, 20, 20, 20, paint='plates'),
                                                   centred(0, 8, 0, 24, 16, 16, paint='plates'),
                                                   centred(0, 4, 0, 16, 24, 16, paint='plates'),
                                                   centred(0, 8, 0, 16, 16, 24, paint='plates', eyes=[(3, 5, 10, 5)]),
                                                   box(-6, 18, -12.5, 12, 2, 0.5, paint='shade')]),
            Bone('spines_top', [0, 16, 0], 'body', cubes=spines('y', 1, grid)),
            Bone('spines_l', [0, 16, 0], 'body', cubes=spines('x', 1, side)),
            Bone('spines_r', [0, 16, 0], 'body', cubes=spines('x', -1, side)),
            Bone('spines_back', [0, 16, 0], 'body', cubes=spines('z', 1, [(-7, 10), (0, 17), (7, 23), (-6, 22), (6, 9), (0, 8)])),
            Bone('spines_front', [0, 16, 0], 'body', cubes=spines('z', -1, [(-9, 24), (0, 25), (9, 24), (-9, 9), (9, 9), (0, 8)])),
            Bone('leg_fl', [8, 5, -8], 'root', cubes=[box(6, 0, -11, 4, 5, 4, paint='shade'), box(6.5, 0, -12.5, 3, 1, 1.5, paint='light')]),
            Bone('leg_fr', [-8, 5, -8], 'root', cubes=[box(-10, 0, -11, 4, 5, 4, paint='shade'), box(-9.5, 0, -12.5, 3, 1, 1.5, paint='light')]),
            Bone('leg_bl', [8, 5, 8], 'root', cubes=[box(6, 0, 7, 4, 5, 4, paint='shade')]),
            Bone('leg_br', [-8, 5, 8], 'root', cubes=[box(-10, 0, 7, 4, 5, 4, paint='shade')]),
        ])


def gravefin():
    """A long pale eyeless fish of the Sea of Corpses: a row of flat grey plates along its back like a
    line of headstones, a dark red mouth of needle teeth, a ribbon tail."""
    stones = [box(-0.5, 8, z, 1, h, 2.5, paint='shade') for z, h in ((-4.5, 3), (-1, 4), (2.5, 3))]
    return dict(
        palette=dict(base=(214, 206, 190), shade=(140, 138, 134), light=(236, 230, 216), accent=(120, 30, 40), eye=(40, 36, 34)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 5, 0], 'root', cubes=[box(-2.5, 2, -6, 5, 6, 10, paint='bands')] + stones),
            Bone('head', [0, 5, -6], 'body', cubes=[box(-2, 3.5, -12, 4, 4.5, 6), box(-1.5, 3, -12.5, 3, 1, 1, paint='accent')]),
            Bone('jaw', [0, 3.5, -6.5], 'head', cubes=[box(-1.8, 2, -12, 3.6, 1.5, 5.5, paint='light'),
                                                      box(-1.5, 3.5, -11.8, 1, 1, 1, paint='accent'), box(0.5, 3.5, -11.8, 1, 1, 1, paint='accent')]),
            Bone('fin_l', [2.5, 3, -3], 'body', cubes=[box(2.5, 2.5, -4, 4, 1, 3, paint='shade')]),
            Bone('fin_r', [-2.5, 3, -3], 'body', cubes=[box(-6.5, 2.5, -4, 4, 1, 3, paint='shade')]),
            Bone('tail1', [0, 5, 4], 'body', cubes=[box(-2, 3, 4, 4, 4.5, 7, paint='bands'), box(-0.5, 7.5, 6, 1, 3, 2.5, paint='shade')]),
            Bone('tail2', [0, 5, 11], 'tail1', cubes=[box(-1.2, 3.5, 11, 2.4, 3, 6)]),
            Bone('tail3', [0, 5, 17], 'tail2', cubes=[box(-0.5, 0.5, 17, 1, 9, 5, paint='light')]),
        ])


def glimmerbell():
    """A drifting bell of pale lilac flesh, lit from within (cyan glow spots), trailing glowing threads."""
    bones = [Bone('root', [0, 0, 0]),
             Bone('bell', [0, 14, 0], 'root', cubes=[
                 centred(0, 12, 0, 12, 6, 12, paint='spots'),
                 centred(0, 18, 0, 9, 3, 9, paint='spots'),
                 centred(0, 21, 0, 5, 1.5, 5, paint='light'),
                 centred(0, 11, 0, 13, 1, 13, paint='accent')])]
    for i in range(6):
        a = 2 * math.pi * i / 6
        x, z = round(4.5 * math.cos(a), 1), round(4.5 * math.sin(a), 1)
        bones.append(Bone(f'thread{i + 1}', [x, 11, z], 'bell', cubes=[box(x - 0.5, 3, z - 0.5, 1, 8, 1, paint='accent')]))
        bones.append(Bone(f'thread{i + 1}b', [x, 3, z], f'thread{i + 1}', cubes=[box(x - 0.5, -3, z - 0.5, 1, 6, 1, paint='light')]))
    return dict(palette=dict(base=(222, 208, 234), shade=(168, 148, 190), light=(242, 236, 250), accent=(130, 246, 230), eye=(250, 255, 240)),
                bones=bones)


def tidebound_sentinel():
    """A hulking crab-like warden: a teal-grey shell grown over with the wreckage of the sea (planks, a
    broken mast, barnacles), two great bone-pale claws, six legs, one lantern eye under the shell."""
    legs = []
    for side, sx in (('l', 1), ('r', -1)):
        for k, z in enumerate((-5, 1, 7)):
            x0 = 13 if sx > 0 else -16
            legs.append(Bone(f'leg_{side}{k + 1}', [14 * sx, 10, z + 1.5], 'body',
                             cubes=[box(x0, 0, z, 3, 10, 3, paint='shade'), box(x0 + (2 if sx > 0 else -1), 0, z, 2, 2, 3, paint='light')]))
    return dict(
        texture=256,
        palette=dict(base=(66, 86, 82), shade=(92, 70, 50), light=(196, 186, 160), accent=(206, 190, 132), eye=(252, 206, 84)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 12, 0], 'root', cubes=[
                centred(0, 8, 0, 28, 12, 22, paint='plates'),
                centred(0, 20, 2, 24, 7, 18, paint='cracks'),
                box(-11, 27, -3, 14, 2, 3, paint='shade'), box(1, 27, 4, 9, 2.5, 2, paint='shade'),
                box(4, 27, 0, 1.5, 9, 1.5, paint='shade'), box(1.5, 33, 0.25, 6, 1, 1, paint='shade'),
                box(-9, 26.5, 6, 3, 1.5, 3, paint='accent'), box(7, 26.5, -6, 2, 1, 2, paint='accent')]),
            Bone('head', [0, 14, -11], 'body', cubes=[box(-5, 10, -15, 10, 6, 4, eyes=[(4, 2, 2, 2)]),
                                                     box(-6, 15, -14, 12, 2, 3, paint='plates')]),
            Bone('claw_l', [12, 15, -9], 'body', cubes=[box(11, 12, -18, 4, 4, 9, paint='light')]),
            Bone('pincer_l', [13, 14, -18], 'claw_l', cubes=[box(10, 9, -27, 7, 7, 9, paint='light'), box(12.5, 9, -30, 2, 2, 3, paint='light')]),
            Bone('claw_r', [-12, 15, -9], 'body', cubes=[box(-15, 12, -18, 4, 4, 9, paint='light')]),
            Bone('pincer_r', [-13, 14, -18], 'claw_r', cubes=[box(-17, 9, -27, 7, 7, 9, paint='light'), box(-14.5, 9, -30, 2, 2, 3, paint='light')]),
        ] + legs)


def stray_narehate():
    """An explorer bent by the curse of the sixth layer: a hunched pale body, the pack grown into its back,
    a drooping hood of skin, two mismatched glowing eyes, one arm long enough to drag its knuckles, the other
    short and still holding a dead lantern."""
    return dict(
        palette=dict(base=(150, 140, 160), shade=(92, 72, 58), light=(222, 210, 190), accent=(220, 160, 70), eye=(170, 245, 220)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [2, 12, 0], 'root', cubes=[centred(2, 0, 0, 3, 12, 3)]),
            Bone('leg_r', [-2, 12, 0], 'root', cubes=[centred(-2, 0, 0, 3, 12, 3)]),
            Bone('body', [0, 12, 0], 'root', rotation=[18, 0, 0], cubes=[
                centred(0, 12, 0, 8, 12, 5),
                centred(0, 14, 4, 7, 8, 3, paint='shade'),
                centred(1, 22, 4, 3, 2, 2, paint='light')]),
            Bone('head', [0, 24, -1], 'body', cubes=[
                centred(0, 24, -1, 6, 6, 6, eyes=[(1, 2, 2, 2), (4, 3, 1, 1)]),
                centred(0, 28, 2, 7, 3, 7, paint='shade'),
                box(-3.5, 21, 3, 7, 4, 2, paint='shade'),
                box(2, 29, -2, 1, 4, 1, paint='light')]),
            Bone('arm_l', [5, 23, 0], 'body', cubes=[
                box(4, 5, -1, 2, 18, 2),
                box(3.5, 2, -1.5, 1, 3, 1, paint='light'), box(5, 2, -1.5, 1, 3, 1, paint='light'), box(4.2, 2, 0.5, 1, 3, 1, paint='light')]),
            Bone('arm_r', [-5, 23, 0], 'body', cubes=[
                box(-6.5, 15, -1.5, 3, 8, 3),
                box(-5.5, 11, -1, 1, 4, 1, paint='shade'),
                box(-6.5, 7, -2, 3, 4, 3, paint='accent')]),
        ])


def prismscale():
    """A low slate lizard whose back is a bed of violet crystal points: curled up, it is one more cluster among
    the crystals of the ruins."""
    crystals = []
    for k, (x, z, h, rx, rz) in enumerate(((-2.5, -4, 7, -12, 18), (2, -2, 9, 8, -14), (-1, 1, 11, 0, 6), (3, 3, 6, 14, -24),
                                            (-3, 4, 8, -10, 22), (0.5, 6, 5, 18, 0), (1, -6, 5, -20, -8))):
        crystals.append(Bone(f'crystal{k + 1}', [x, 7, z], 'body', rotation=[rx, 0, rz],
                             cubes=[centred(x, 7, z, 2, h, 2, paint='light' if k % 2 else 'accent'),
                                    centred(x, 7, z, 3, 2, 3, paint='accent')]))
    legs = []
    for name, x, z in (('leg_fl', 4.5, -5), ('leg_fr', -4.5, -5), ('leg_bl', 4.5, 5), ('leg_br', -4.5, 5)):
        legs.append(Bone(name, [x, 3, z], 'root', cubes=[centred(x + (1 if x > 0 else -1), 0, z, 3, 3, 3, paint='shade')]))
    return dict(
        palette=dict(base=(64, 58, 78), shade=(42, 38, 52), light=(214, 186, 246), accent=(150, 92, 214), eye=(250, 226, 255)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 4, 0], 'root', cubes=[box(-5, 2, -7, 10, 5, 14, paint='plates')]),
            Bone('head', [0, 5, -7], 'body', cubes=[box(-3, 2.5, -12, 6, 4, 5, eyes=[(0, 1, 1, 1), (5, 1, 1, 1)]),
                                                   box(-2, 6.5, -11, 4, 1, 3, paint='accent')]),
            Bone('tail', [0, 4.5, 7], 'body', cubes=[box(-1.5, 3, 7, 3, 3, 7), box(-1, 3.5, 14, 2, 2, 5, paint='shade'),
                                                    centred(0, 6, 10, 2, 3, 2, paint='light')]),
        ] + legs + crystals)


LIFT = 14


def turbinid_dragon():
    """A peaceful giant of layer 6, about 35 m tall once the renderer scales it (RENDER_SCALE of the Java class):
    six long slender cream legs with knees and small dark red hooves, a deep chest, flames of orange plumage tipped
    in dark brown on the shoulders and haunches, red ribbons hanging under the belly, a long neck rising in a
    gentle S and tapering, with a mane of feather tufts, a small fine head looking ahead with a crest of long
    orange plumes swept back, two wings raised on the back (a pale fan and long orange flight feathers), and the
    tail rolled up into a great flat cream spiral with a dark spiral line, bristling with red spikes. Painted by
    dragon_paint."""
    def tuft(x, y, z, w, length, d, tip='top'):
        c = box(x, y, z, w, length, d, paint='tuft')
        c.tip = tip
        return c

    legs = []
    for name, x, z in (('leg_fl', 3.8, -9), ('leg_fr', -3.8, -9), ('leg_ml', 4, 1.5), ('leg_mr', -4, 1.5),
                       ('leg_bl', 3.8, 11), ('leg_br', -3.8, 11)):
        legs.append(Bone(name, [x, 30, z], 'body', cubes=[
            centred(x, 22, z, 2.8, 8, 2.8, paint='leg'), centred(x, 16, z, 2.2, 7, 2.2, paint='leg'),
            centred(x, 14.5, z, 2.4, 2, 2.4, paint='leg'), centred(x, 3, z, 1.5, 12, 1.5, paint='leg'),
            centred(x, 2, z, 1.9, 1.5, 1.9, paint='leg'), centred(x, 0, z - 0.2, 2.2, 2, 2.4, paint='hoof')]))
    # The coil: a flat disc in the plane of the body, rounded from three boxes, its spiral painted from the centre.
    cy, cz, rad = 46.0, 27.0, 13.0
    coil = []
    for hh, dd, t in ((26, 15, 3.0), (22, 22, 3.3), (15, 26, 3.6)):
        c = centred(0, cy - hh / 2, cz, t, hh, dd, paint='coil')
        c.centre = (cy, cz)
        coil.append(c)
    spikes = []
    for k in range(16):
        angle = -100 + k * 360 / 16
        length = 7 if k % 2 == 0 else 4
        spikes.append(Bone(f'spike{k}', [0, cy, cz], 'coil', rotation=[round(angle, 1), 0, 0], cubes=[
            box(-0.6, cy - 0.8, cz + rad - 1.5, 1.2, 1.6, 2.5, paint='spine'),
            box(-0.4, cy - 0.5, cz + rad + 1, 0.8, 1.0, length, paint='spine')]))
    crest = []
    for k, (x, a, length) in enumerate(((-1.4, 18, 12), (-0.5, 38, 15), (0.5, 55, 13), (1.4, 25, 11))):
        crest.append(Bone(f'crest{k}', [x, 35.5, -43], 'head', rotation=[a, 0, 0], cubes=[
            box(x - 0.5, 35, -43, 1, 1.4, length, paint='flight')]))

    def neck_segment(z0, length, width, height):
        top = 31 + height
        # Each segment runs a little into the next one, so the joints stay closed when the neck bends.
        cubes = [box(-width / 2, 31, z0 - 1.5, width, height, length + 2.5, paint='cream'),
                 box(-width / 2 - 0.4, top, z0 - 1.5, width + 0.8, 1.4, length + 2.5, paint='plume')]
        z = z0 + 0.5
        k = 0
        while z < z0 + length - 1.5:
            cubes.append(tuft(-1.4, top + 1.4, z, 2.8, 2.5 + (k % 3) * 0.9, 2.2))
            z += 3.2
            k += 1
        return cubes

    def wing(sign):
        def x(at, w):
            return at if sign > 0 else -at - w
        cubes = [box(x(3, 9), 35.5, -3, 9, 1, 9, paint='feather')]
        for z, length in ((-3, 16), (-1.2, 15), (0.6, 13.5), (2.4, 12), (4.2, 10), (6, 8)):
            cubes.append(box(x(11.5, length), 35.6, z, length, 0.8, 1.7, paint='flight'))
        for z, length in ((-2.5, 7), (0, 6), (2.5, 5)):
            cubes.append(box(x(8.5, length), 36.3, z, length, 0.8, 2.2, paint='plume'))
        return cubes

    flanks = []
    for side in (1, -1):
        for z, length in ((-10, 5), (-7.5, 7), (-5, 6), (-2.5, 4), (6, 4), (8.5, 6), (11, 7), (13.5, 5)):
            flanks.append(tuft(4.3 if side > 0 else -5.3, 34 - length, z, 1, length, 2.3, tip='bottom'))
    ribbons = []
    for x, z, length in ((3, -3, 9), (-3.5, 2, 11), (2.5, 8, 7), (-3, -7, 6), (0.5, 4, 8)):
        ribbons += [box(x, 27 - length * 0.6, z, 1, length * 0.6, 1, paint='spine'),
                    box(x + 0.2, 27 - length, z + 0.2, 0.6, length * 0.4, 0.6, paint='spine')]
    bones = [
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 30, 0], 'root', cubes=[
                centred(0, 27.5, -5, 9, 9.5, 12, paint='cream'), centred(0, 28.5, -5.5, 10, 7.5, 9, paint='cream'),
                centred(0, 29, 6, 8, 7.5, 13, paint='cream'), centred(0, 29.5, 11, 8.6, 6.5, 6, paint='cream'),
                centred(0, 36.5, -5, 9.6, 2, 11, paint='plume'), centred(0, 36, 9, 8.6, 2, 9, paint='plume'),
            ] + flanks + ribbons),
            # The neck rises in a gentle S, tapering, a mane of feather tufts down its back.
            Bone('neck', [0, 35, -8], 'body', rotation=[-72, 0, 0], cubes=neck_segment(-21, 13, 5.2, 5)),
            Bone('neck2', [0, 35, -21], 'neck', rotation=[-10, 0, 0], cubes=neck_segment(-32, 11, 4.2, 4.2)),
            Bone('neck3', [0, 35, -32], 'neck2', rotation=[8, 0, 0], cubes=neck_segment(-41, 9, 3.5, 3.6)),
            # The small fine head looks straight ahead.
            Bone('head', [0, 34, -41], 'neck3', rotation=[74, 0, 0], cubes=[
                box(-2, 31.5, -47, 4, 4.5, 6.5, paint='face', eyes=[(0, 1, 1, 1), (3, 1, 1, 1)]),
                box(-1.4, 32, -52.5, 2.8, 2.8, 5.5, paint='cream'),
                box(-0.8, 32.3, -54.5, 1.6, 2, 2, paint='cream')]),
            Bone('jaw', [0, 32, -46], 'head', cubes=[box(-1.1, 31, -53.5, 2.2, 1, 7, paint='spine')]),
            # Two wings raised in a V on the back, swept back.
            Bone('wing_l', [3, 37, 1], 'body', rotation=[-10, -35, 50], cubes=wing(1)),
            Bone('wing_r', [-3, 37, 1], 'body', rotation=[-10, 35, -50], cubes=wing(-1)),
            Bone('tail', [0, 33, 14], 'body', rotation=[35, 0, 0], cubes=[box(-2, 31, 14, 4, 4, 10, paint='plume')]),
            Bone('coil', [0, cy, cz], 'body', cubes=coil),
        ] + spikes + crest
    # Long legs: everything above the hips is lifted by LIFT and the legs are stretched to reach it.
    hip = 30.0
    for bone in bones:
        bone.pivot[1] += LIFT
        for c in bone.cubes:
            c.origin[1] += LIFT
            if hasattr(c, 'centre'):
                c.centre = (c.centre[0] + LIFT, c.centre[1])
    stretch = (hip + LIFT) / hip
    for bone in legs:
        bone.pivot[1] += LIFT
        for c in bone.cubes:
            c.origin[1] *= stretch
            c.size[1] *= stretch
    return dict(
        texture=256,
        painter=dragon_paint,
        palette=dict(base=(238, 228, 200), shade=(62, 38, 28), light=(250, 244, 224), accent=(236, 150, 56),
                     eye=(60, 120, 190), spine=(190, 48, 58), hoof=(100, 24, 28), leg=(238, 230, 206),
                     feather=(222, 222, 204)),
        bones=bones + legs)


def dragon_paint(img, cube, palette, rng):
    """Paints one cube of the turbinid: cream hide, orange plumage in flames tipped with dark brown, pale feathers,
    long orange flight feathers, a spiral line on the coil (from its centre in model space)."""
    px = img.load()
    w, h, d = (max(1, int(round(v))) for v in cube.size)
    u, v = cube.uv
    kind = cube.paint
    faces = {
        'top': (u + d, v, w, d, 1.06), 'bottom': (u + d + w, v, w, d, 0.78),
        'east': (u, v + d, d, h, 0.9), 'north': (u + d, v + d, w, h, 1.0),
        'west': (u + d + w, v + d, d, h, 0.9), 'south': (u + 2 * d + w, v + d, w, h, 0.95),
    }
    deep = (214, 112, 40)
    pale = (250, 196, 110)
    rim = (232, 196, 170)

    def put(x, y, colour, f):
        px[x, y] = tuple(max(0, min(255, int(c * f))) for c in colour) + (255,)

    for name, (fx, fy, fw, fh, light) in faces.items():
        side = name not in ('top', 'bottom')
        for j in range(fh):
            for i in range(fw):
                n = rng.uniform(0.96, 1.04)
                # Soft light from above on the sides.
                grad = 1.04 - 0.14 * (j / max(1, fh - 1)) if side else 1.0
                colour = palette['base']
                if kind == 'plume':
                    # Flames: bright orange with streaks of deep orange and fine dark brown flicks.
                    t = (i * 2 + (j * 3 if side else j)) % 7
                    colour = palette['shade'] if t == 0 and rng.random() < 0.7 else deep if t in (1, 4) else palette['accent']
                    if rng.random() < 0.08:
                        colour = pale
                elif kind == 'tuft':
                    # A tuft of feathers: pale at the root, orange, dark brown at the tip.
                    tip_at_top = getattr(cube, 'tip', 'top') == 'top'
                    if side:
                        q = j / max(1, fh - 1)
                        q = q if tip_at_top else 1 - q
                        colour = palette['shade'] if q < 0.18 else deep if q < 0.4 else palette['accent'] if q < 0.8 else pale
                    else:
                        colour = palette['shade'] if (name == 'top') == tip_at_top else pale
                elif kind == 'flight':
                    # A long flight feather: orange, a dark brown edge, a pale shaft.
                    colour = palette['accent']
                    if side and (j == 0 or j == fh - 1):
                        colour = deep
                    if name == 'top' and j == fh // 2:
                        colour = pale
                    if rng.random() < 0.06:
                        colour = palette['shade']
                elif kind == 'feather':
                    colour = palette['feather'] if (i + j) % 4 else (200, 204, 186)
                    if name == 'top' and j >= fh - 2:
                        colour = (226, 120, 110)
                elif kind == 'coil':
                    colour = palette['light']
                    if name in ('east', 'west'):
                        x0, y0, z0 = cube.origin
                        y = y0 + cube.size[1] - j - 0.5
                        z = (z0 + cube.size[2] - i - 0.5) if name == 'east' else (z0 + i + 0.5)
                        dy, dz = y - cube.centre[0], z - cube.centre[1]
                        r = math.hypot(dy, dz)
                        a = math.atan2(dy, dz) + math.pi
                        step = 3.8
                        line = (r - step * a / (2 * math.pi)) % step
                        if r < 1.3 or line < 1.0:
                            colour = palette['shade']
                        elif line < 1.8:
                            colour = (214, 196, 170)
                        elif r > 11.5:
                            colour = rim
                    else:
                        colour = rim
                elif kind == 'spine':
                    colour = palette['spine'] if rng.random() > 0.15 else (150, 30, 40)
                elif kind == 'leg':
                    colour = palette['leg']
                    n = rng.uniform(0.98, 1.02)
                elif kind == 'hoof':
                    colour = palette['hoof']
                elif kind == 'face':
                    colour = palette['base'] if j > 0 or name == 'bottom' else palette['accent']
                put(fx + i, fy + j, colour, light * n * grad)
    fx, fy, fw, fh, _ = faces['north']
    for (ex, ey, ew, eh) in cube.eyes:
        for j in range(eh):
            for i in range(ew):
                px[fx + ex + i, fy + ey + j] = palette['eye'] + (255,)
    if cube.eyes:
        # The eyes look out of the sides of the head, a pale glint above them.
        for name in ('east', 'west'):
            sx, sy, sw, sh, _ = faces[name]
            px[sx + sw - 3, sy + 1] = palette['eye'] + (255,)
            px[sx + sw - 3, sy] = (250, 250, 240, 255)


def still_watcher():
    """A tall gaunt shape of ash-grey bone: long stilt legs, a narrow ribbed chest, arms hanging below the
    knees, a smooth pale mask for a face with two thin dark slits."""
    return dict(
        palette=dict(base=(112, 108, 106), shade=(70, 66, 66), light=(236, 232, 222), accent=(150, 140, 136), eye=(16, 10, 14)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('leg_l', [2, 19, 0], 'root', cubes=[centred(2, 0, 0, 2, 19, 2)]),
            Bone('leg_r', [-2, 19, 0], 'root', cubes=[centred(-2, 0, 0, 2, 19, 2)]),
            Bone('body', [0, 19, 0], 'root', cubes=[centred(0, 19, 0, 7, 15, 4, paint='bands'),
                                                   centred(0, 26, 0, 5, 2, 5, paint='shade')]),
            Bone('head', [0, 34, 0], 'body', cubes=[centred(0, 34, 0, 2, 2, 2, paint='shade'),
                                                   centred(0, 36, -0.5, 6, 7, 5, paint='light', eyes=[(1, 3, 1, 2), (4, 3, 1, 2)])]),
            Bone('arm_l', [4.5, 33, 0], 'body', cubes=[box(4, 11, -1, 2, 22, 2), box(4, 8, -1.5, 2, 3, 1, paint='light'),
                                                      box(4.8, 8, 0, 1, 3, 1, paint='light')]),
            Bone('arm_r', [-4.5, 33, 0], 'body', cubes=[box(-6, 11, -1, 2, 22, 2), box(-6, 8, -1.5, 2, 3, 1, paint='light'),
                                                       box(-5.8, 8, 0, 1, 3, 1, paint='light')]),
        ])


def hollow_hound():
    """A lean eyeless hound: grey hide stretched over showing ribs, long thin legs, a narrow head with no eyes
    at all, a wet red mouth and two great cupped ears turned forward; a whip tail."""
    legs = []
    for name, x, z in (('leg_fl', 2.5, -5), ('leg_fr', -2.5, -5), ('leg_bl', 2.5, 5), ('leg_br', -2.5, 5)):
        legs.append(Bone(name, [x, 9, z], 'root', cubes=[centred(x, 0, z, 2, 9, 2, paint='shade')]))
    return dict(
        palette=dict(base=(122, 118, 114), shade=(80, 74, 72), light=(204, 194, 180), accent=(150, 50, 52), eye=(150, 50, 52)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 11, 0], 'root', cubes=[box(-3, 8, -7, 6, 6, 14, paint='bands'), box(-2.5, 7.5, -5, 5, 1, 6, paint='light')]),
            Bone('head', [0, 13, -7], 'body', cubes=[box(-2, 10, -13, 4, 4, 6), box(-1.5, 9, -12.5, 3, 1, 5, paint='accent')]),
            Bone('ear_l', [1.5, 14, -9], 'head', rotation=[0, 0, -20], cubes=[box(1.5, 14, -10, 1, 5, 4, paint='light')]),
            Bone('ear_r', [-1.5, 14, -9], 'head', rotation=[0, 0, 20], cubes=[box(-2.5, 14, -10, 1, 5, 4, paint='light')]),
            Bone('tail', [0, 13, 7], 'body', rotation=[-30, 0, 0], cubes=[box(-0.5, 12.5, 7, 1, 1, 9, paint='shade')]),
        ] + legs)


def mirage_weaver():
    """A veiled figure of dusk violet that ends above the ground in tatters: a hood with a pale blank face,
    six thin arms along its sides, each trailing a long pale thread."""
    arms = []
    for k, (y, sx) in enumerate(((26, 1), (26, -1), (22, 1), (22, -1), (18, 1), (18, -1))):
        x0 = 4 if sx > 0 else -5
        name = f'arm{k + 1}'
        arms.append(Bone(name, [4 * sx, y, 0], 'body', rotation=[0, 0, -25 * sx - 8 * (k // 2) * sx],
                         cubes=[box(x0 + (0 if sx > 0 else 0), y - 9, -0.5, 1, 9, 1, paint='shade'),
                                box(x0 + 0.25, y - 21, -0.25, 0.5, 12, 0.5, paint='light')]))
    return dict(
        palette=dict(base=(62, 56, 84), shade=(38, 34, 54), light=(234, 230, 242), accent=(172, 152, 212), eye=(250, 250, 255)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('body', [0, 20, 0], 'root', cubes=[
                centred(0, 20, 0, 7, 9, 5), centred(0, 13, 0, 8, 7, 6), centred(0, 6, 0, 9, 7, 7, paint='shade'),
                centred(-2.5, 3, 1, 2, 3, 2, paint='shade'), centred(2, 4, -2, 2, 2, 2, paint='shade')]),
            Bone('head', [0, 29, 0], 'body', cubes=[centred(0, 29, 0, 6, 6, 6, paint='shade'),
                                                   box(-2, 30, -3.2, 4, 4, 1, paint='light', eyes=[(1, 1, 1, 1), (2, 1, 1, 1)]),
                                                   centred(0, 35, 1, 4, 2, 4, paint='accent')]),
        ] + arms)


def abyss_node():
    """A pillar of black flesh rooted in the floor, veined in violet, crowned with a cluster of crystal and a
    glowing slit."""
    return dict(
        palette=dict(base=(34, 24, 38), shade=(20, 14, 24), light=(206, 168, 255), accent=(132, 70, 192), eye=(240, 220, 255)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('base', [0, 0, 0], 'root', cubes=[centred(0, 0, 0, 14, 4, 14, paint='cracks'), centred(0, 4, 0, 10, 14, 10, paint='cracks',
                                                                                               eyes=[(4, 4, 2, 6)])]),
            Bone('crown', [0, 18, 0], 'base', cubes=[centred(0, 18, 0, 8, 10, 8, paint='accent'), centred(-2, 26, 1, 3, 9, 3, paint='light'),
                                                    centred(2.5, 26, -1, 3, 12, 3, paint='light'), centred(0, 28, 2.5, 2, 7, 2, paint='accent')]),
        ])


def abyss_heart():
    """A vast floating heart of black flesh veined with violet crystal, one great pale eye in its front, held in
    a cage of six bone ribs, crystals bursting through its top, four tendrils trailing beneath."""
    ribs = []
    for k in range(6):
        a = k * math.pi / 3 + math.pi / 6
        x, z = round(math.cos(a) * 13, 2), round(math.sin(a) * 13, 2)
        ribs.append(Bone(f'rib{k + 1}', [x, 26, z], 'core', rotation=[round(-math.sin(a) * 12, 1), 0, round(math.cos(a) * 12, 1)],
                         cubes=[centred(x, 12, z, 2, 28, 2, paint='light')]))
    tendrils = []
    for k, (x, z) in enumerate(((5, 4), (-5, 4), (5, -4), (-5, -4))):
        tendrils.append(Bone(f'tendril{k + 1}', [x, 12, z], 'core', cubes=[centred(x, 4, z, 3, 8, 3, paint='shade')]))
        tendrils.append(Bone(f'tendril{k + 1}b', [x, 4, z], f'tendril{k + 1}', cubes=[centred(x, -6, z, 2, 10, 2, paint='shade')]))
    return dict(
        texture=256,
        palette=dict(base=(40, 26, 44), shade=(24, 16, 28), light=(226, 216, 200), accent=(150, 80, 214), eye=(236, 228, 255)),
        bones=[
            Bone('root', [0, 0, 0]),
            Bone('core', [0, 26, 0], 'root', cubes=[
                centred(0, 14, 0, 20, 24, 18, paint='cracks', eyes=[(7, 8, 6, 5)]),
                centred(-6, 30, 0, 10, 10, 12, paint='cracks'), centred(6, 31, 1, 9, 9, 11, paint='cracks'),
                centred(-3, 39, 0, 4, 8, 4, paint='accent'), centred(3, 39, 2, 3, 11, 3, paint='light'), centred(1, 40, -3, 3, 7, 3, paint='accent')]),
        ] + ribs + tendrils)


DESIGNS = {'hammerbeak': hammerbeak, 'silkfang': silkfang, 'silkfang_matriarch': silkfang_matriarch,
           'corpse_weeper': corpse_weeper, 'weeper_alpha': weeper_alpha, 'inbyo': inbyo,
           'madokajack': madokajack, 'neritantan': neritantan, 'amakagame': amakagame, 'crimson_splitjaw': crimson_splitjaw,
           'shroombear': shroombear, 'amaranthine_deceptor': amaranthine_deceptor, 'kazura_squid': kazura_squid,
           'orb_piercer': orb_piercer, 'gravefin': gravefin, 'glimmerbell': glimmerbell,
           'tidebound_sentinel': tidebound_sentinel, 'stray_narehate': stray_narehate, 'prismscale': prismscale,
           'turbinid_dragon': turbinid_dragon, 'still_watcher': still_watcher, 'hollow_hound': hollow_hound,
           'mirage_weaver': mirage_weaver, 'abyss_node': abyss_node, 'abyss_heart': abyss_heart}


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


def raptor_animations(names):
    """The madokajack glides on slow beats, flaps hard when it hunts, strikes with its talons, screeches."""
    idle = {
        'wing_l': {'rotation': nh.keys([(0, 0, -8), (0, 0, 8)], 2.4)},
        'wing_r': {'rotation': nh.keys([(0, 0, 8), (0, 0, -8)], 2.4)},
        'wing_l2': {'rotation': nh.keys([(0, 0, -4), (0, 0, 6)], 2.4)},
        'wing_r2': {'rotation': nh.keys([(0, 0, 4), (0, 0, -6)], 2.4)},
        'body': {'position': nh.keys([(0, 0, 0), (0, 1.5, 0)], 2.4)},
        'tail': {'rotation': nh.keys([(0, 6, 0), (0, -6, 0)], 2.4)},
        'tail2': {'rotation': nh.keys([(0, 10, 0), (0, -10, 0)], 2.4)},
        'leg_l': {'rotation': [50, 0, 0]},
        'leg_r': {'rotation': [50, 0, 0]},
    }
    move = {
        'wing_l': {'rotation': nh.keys([(0, 0, -30), (0, 0, 25)], 0.9)},
        'wing_r': {'rotation': nh.keys([(0, 0, 30), (0, 0, -25)], 0.9)},
        'wing_l2': {'rotation': nh.keys([(0, 0, -15), (0, 0, 20)], 0.9)},
        'wing_r2': {'rotation': nh.keys([(0, 0, 15), (0, 0, -20)], 0.9)},
        'hind_l': {'rotation': nh.keys([(0, 0, -15), (0, 0, 15)], 0.9)},
        'hind_r': {'rotation': nh.keys([(0, 0, 15), (0, 0, -15)], 0.9)},
        'body': {'position': nh.keys([(0, 0, 0), (0, 2, 0)], 0.9)},
        'tail': {'rotation': nh.keys([(0, 8, 0), (0, -8, 0)], 1.8)},
        'tail2': {'rotation': nh.keys([(0, 14, 0), (0, -14, 0)], 1.8)},
        'leg_l': {'rotation': [60, 0, 0]},
        'leg_r': {'rotation': [60, 0, 0]},
    }
    attack = {
        'leg_l': {'rotation': {'0': [60, 0, 0], '0.15': [-60, 0, 0], '0.35': [10, 0, 0], '0.6': [60, 0, 0]}},
        'leg_r': {'rotation': {'0': [60, 0, 0], '0.15': [-60, 0, 0], '0.35': [10, 0, 0], '0.6': [60, 0, 0]}},
        'jaw': {'rotation': {'0': [0, 0, 0], '0.15': [35, 0, 0], '0.35': [0, 0, 0]}},
    }
    special = {
        'neck': {'rotation': {'0': [0, 0, 0], '0.2': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [0, 0, 0]}},
        'jaw': {'rotation': {'0': [0, 0, 0], '0.2': [45, 0, 0], '1.0': [45, 0, 0], '1.2': [0, 0, 0]}},
        'wing_l': {'rotation': {'0': [0, 0, 0], '0.2': [0, 0, -40], '1.0': [0, 0, -40], '1.2': [0, 0, 0]}},
        'wing_r': {'rotation': {'0': [0, 0, 0], '0.2': [0, 0, 40], '1.0': [0, 0, 40], '1.2': [0, 0, 0]}},
        'leg_l': {'rotation': {'0': [60, 0, 0], '0.2': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [60, 0, 0]}},
        'leg_r': {'rotation': {'0': [60, 0, 0], '0.2': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [60, 0, 0]}},
    }
    return idle, move, attack, special, (2.4, 0.9, 0.6, 1.2)


def rodent_animations(names):
    idle = {
        'ear_l': {'rotation': nh.keys([(0, 0, 0), (0, 0, 0), (-15, 0, -10), (0, 0, 0)], 2.0)},
        'ear_r': {'rotation': nh.keys([(0, 0, 0), (0, 0, 0), (0, 0, 0), (-15, 0, 10)], 2.0)},
        'head': {'rotation': nh.keys([(0, 0, 0), (6, 0, 0), (0, 0, 0), (0, 10, 0)], 2.0)},
        'tail': {'rotation': nh.keys([(0, 8, 0), (0, -8, 0)], 2.0)},
    }
    move = {
        'leg_fl': {'rotation': nh.keys([(40, 0, 0), (-40, 0, 0)], 0.4)},
        'leg_fr': {'rotation': nh.keys([(-40, 0, 0), (40, 0, 0)], 0.4)},
        'leg_bl': {'rotation': nh.keys([(-40, 0, 0), (40, 0, 0)], 0.4)},
        'leg_br': {'rotation': nh.keys([(40, 0, 0), (-40, 0, 0)], 0.4)},
        'body': {'position': nh.keys([(0, 0, 0), (0, 0.6, 0)], 0.2)},
        'ear_l': {'rotation': [30, 0, -10]},
        'ear_r': {'rotation': [30, 0, 10]},
        'tail': {'rotation': nh.keys([(-10, 10, 0), (-10, -10, 0)], 0.4)},
    }
    attack = {'head': {'rotation': {'0': [0, 0, 0], '0.1': [20, 0, 0], '0.2': [0, 0, 0], '0.3': [20, 0, 0], '0.4': [0, 0, 0]}}}
    # The alarm: up on the hind legs, ears spread, head thrown back.
    special = {
        'body': {'rotation': {'0': [0, 0, 0], '0.15': [-45, 0, 0], '1.0': [-45, 0, 0], '1.2': [0, 0, 0]}},
        'head': {'rotation': {'0': [0, 0, 0], '0.15': [-20, 0, 0], '1.0': [-20, 0, 0], '1.2': [0, 0, 0]}},
        'ear_l': {'rotation': {'0': [0, 0, 0], '0.15': [-10, 0, -25], '1.0': [-10, 0, -25], '1.2': [0, 0, 0]}},
        'ear_r': {'rotation': {'0': [0, 0, 0], '0.15': [-10, 0, 25], '1.0': [-10, 0, 25], '1.2': [0, 0, 0]}},
        'leg_fl': {'rotation': {'0': [0, 0, 0], '0.15': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [0, 0, 0]}},
        'leg_fr': {'rotation': {'0': [0, 0, 0], '0.15': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [0, 0, 0]}},
    }
    return idle, move, attack, special, (2.0, 0.4, 0.4, 1.2)


# Negative: the left half (+X) turns outward around its outer edge (checked in game).
OPEN_JAW = -70


def trap_animations(names):
    """Closed it is a bush in the draught (idle); open, the maw chews (move); special: it snaps open."""
    o = OPEN_JAW
    idle = {'base': {'rotation': nh.keys([(0, 0, 0), (2, 0, 1), (0, 0, 0), (-2, 0, -1)], 4.0)}}
    move = {
        'jaw_l': {'rotation': nh.keys([(0, 0, -o), (0, 0, -o + 30)], 0.6)},
        'jaw_r': {'rotation': nh.keys([(0, 0, o), (0, 0, o - 30)], 0.6)},
    }
    attack = {
        'jaw_l': {'rotation': {'0': [0, 0, -o], '0.12': [0, 0, -5], '0.35': [0, 0, -o]}},
        'jaw_r': {'rotation': {'0': [0, 0, o], '0.12': [0, 0, 5], '0.35': [0, 0, o]}},
    }
    special = {
        'jaw_l': {'rotation': {'0': [0, 0, 0], '0.08': [0, 0, -o - 15], '0.3': [0, 0, -o]}},
        'jaw_r': {'rotation': {'0': [0, 0, 0], '0.08': [0, 0, o + 15], '0.3': [0, 0, o]}},
        'base': {'position': {'0': [0, 0, 0], '0.08': [0, 1.5, 0], '0.3': [0, 0, 0]}},
    }
    return idle, move, attack, special, (4.0, 0.6, 0.35, 0.3)


def serpent_animations(names):
    """The splitjaw swims through the air in waves running down its body; its four jaws split to bite;
    special: rears and roars, jaws wide (dive into the rock, bursting out); sweep: a lash of the tail."""
    segs = [f'seg{i}' for i in range(1, 8)] + ['tail']

    def wave(amplitude, length, n=8):
        out = {}
        for i, seg in enumerate(segs):
            vals = []
            for k in range(n):
                a = 2 * math.pi * k / n + i * 0.9
                vals.append((round(3 * math.cos(a), 2), round(amplitude * math.sin(a), 2), 0))
            out[seg] = {'rotation': nh.keys(vals, length)}
        return out

    idle = wave(8, 3.2)
    idle['neck'] = {'rotation': nh.keys([(0, 5, 0), (0, -5, 0)], 3.2)}
    idle['fin_l'] = {'rotation': nh.keys([(0, 0, -10), (0, 0, 10)], 1.6)}
    idle['fin_r'] = {'rotation': nh.keys([(0, 0, 10), (0, 0, -10)], 1.6)}
    move = wave(14, 1.6)
    move['neck'] = {'rotation': nh.keys([(0, 8, 0), (0, -8, 0)], 1.6)}
    for fin, s in (('fin_l', 1), ('fin_r', -1), ('fin_l2', 1), ('fin_r2', -1)):
        move[fin] = {'rotation': nh.keys([(0, 0, -25 * s), (0, 0, 20 * s)], 0.8)}
    bite = {
        'jaw_top': [-45, 0, 0], 'jaw_low': [45, 0, 0], 'jaw_l': [0, 40, 0], 'jaw_r': [0, -40, 0],
    }
    attack = {bone: {'rotation': {'0': [0, 0, 0], '0.12': rot, '0.3': [0, 0, 0]}} for bone, rot in bite.items()}
    attack['head'] = {'rotation': {'0': [0, 0, 0], '0.12': [-10, 0, 0], '0.3': [10, 0, 0], '0.4': [0, 0, 0]}}
    special = {bone: {'rotation': {'0': [0, 0, 0], '0.2': [r[0] * 1.3, r[1] * 1.3, 0], '1.0': [r[0] * 1.3, r[1] * 1.3, 0], '1.2': [0, 0, 0]}}
               for bone, r in bite.items()}
    special['neck'] = {'rotation': {'0': [0, 0, 0], '0.2': [-30, 0, 0], '1.0': [-30, 0, 0], '1.2': [0, 0, 0]}}
    sweep = {}
    for seg in ('seg4', 'seg5', 'seg6', 'seg7', 'tail'):
        sweep[seg] = {'rotation': {'0': [0, 0, 0], '0.15': [0, 30, 0], '0.35': [0, -40, 0], '0.6': [0, 0, 0]}}
    return idle, move, attack, special, (3.2, 1.6, 0.4, 1.2), {'sweep': {'animation_length': 0.6, 'bones': sweep}}


def bear_animations(names):
    """It lumbers; it swipes with a forepaw; special: it curls up under its caps for 5 s."""
    idle = {
        'body': {'position': nh.keys([(0, 0, 0), (0, 0.4, 0)], 2.4)},
        'head': {'rotation': nh.keys([(4, 0, 0), (0, 12, 0), (4, 0, 0), (0, -12, 0)], 4.8)},
        'caps': {'rotation': nh.keys([(0, 0, 2), (0, 0, -2)], 2.4)},
    }
    move = {
        'leg_fl': {'rotation': nh.keys([(30, 0, 0), (-30, 0, 0)], 1.0)},
        'leg_fr': {'rotation': nh.keys([(-30, 0, 0), (30, 0, 0)], 1.0)},
        'leg_bl': {'rotation': nh.keys([(-30, 0, 0), (30, 0, 0)], 1.0)},
        'leg_br': {'rotation': nh.keys([(30, 0, 0), (-30, 0, 0)], 1.0)},
        'body': {'rotation': nh.keys([(0, 0, 3), (0, 0, -3)], 1.0)},
        'head': {'rotation': nh.keys([(6, 0, 0), (2, 0, 0)], 0.5)},
    }
    attack = {
        'leg_fl': {'rotation': {'0': [0, 0, 0], '0.15': [-80, 0, -20], '0.35': [20, 0, 0], '0.5': [0, 0, 0]}},
        'head': {'rotation': {'0': [0, 0, 0], '0.15': [-15, 0, 0], '0.35': [15, 0, 0], '0.5': [0, 0, 0]}},
        'body': {'rotation': {'0': [0, 0, 0], '0.15': [-8, 0, 0], '0.35': [6, 0, 0], '0.5': [0, 0, 0]}},
    }
    hold = lambda v: {'0': [0, 0, 0], '0.4': v, '4.6': v, '5.0': [0, 0, 0]}
    special = {
        'body': {'position': {'0': [0, 0, 0], '0.4': [0, -6, 0], '4.6': [0, -6, 0], '5.0': [0, 0, 0]}},
        'head': {'rotation': hold([60, 0, 0])},
        'leg_fl': {'rotation': hold([80, 0, 0])}, 'leg_fr': {'rotation': hold([80, 0, 0])},
        'leg_bl': {'rotation': hold([-80, 0, 0])}, 'leg_br': {'rotation': hold([-80, 0, 0])},
    }
    return idle, move, attack, special, (4.8, 1.0, 0.5, 5.0)


def swarm_animations(names):
    """Settled, the flowers sway; clinging (move), the swarm boils; attack: the heads dip to feed; special:
    the clump bursts open onto its prey."""
    flowers = sorted(n for n in names if n.startswith('flower'))
    idle, move, attack, special = {}, {}, {}, {}
    for i, f in enumerate(flowers):
        s = 1 if i % 2 == 0 else -1
        idle[f] = {'rotation': nh.keys([(4 * s, 0, 5), (-3 * s, 0, -4), (2, 0, 3 * s)], 3.0)}
        move[f] = {'rotation': nh.keys([(20 * s, 15, -15), (-15, -20 * s, 20), (10, 10, -20 * s), (-20 * s, 0, 15)], 0.4)}
        attack[f] = {'rotation': {'0': [0, 0, 0], '0.1': [35 * s, 0, 15], '0.3': [0, 0, 0]}}
        special[f] = {'rotation': {'0': [0, 0, 0], '0.1': [-40 * s, 0, 50 * s], '0.5': [0, 0, 0]}}
    move['mound'] = {'position': nh.keys([(0, 0, 0), (0.5, 0.5, -0.5), (-0.5, 0.3, 0.5)], 0.3)}
    special['mound'] = {'position': {'0': [0, 0, 0], '0.1': [0, 3, 0], '0.5': [0, 0, 0]}}
    return idle, move, attack, special, (3.0, 0.4, 0.3, 0.5)


def squid_animations(names):
    """Hanging, its arms drift (idle) or crawl (move, after it fell); attack: the whips lash; special: the
    whips shoot out to seize, or the mantle swells to throw its ink."""
    idle, move = {}, {}
    for i in range(1, 7):
        phase = i * 0.5
        idle[f'arm{i}'] = {'rotation': nh.keys([(6, 0, 4), (-4, 0, -6), (2, 0, 6)][int(phase) % 3:] + [(6, 0, 4), (-4, 0, -6), (2, 0, 6)][:int(phase) % 3], 3.0)}
        idle[f'arm{i}b'] = {'rotation': nh.keys([(10, 0, 0), (-8, 0, 0)], 1.5 + 0.1 * i)}
        move[f'arm{i}'] = {'rotation': nh.keys([(35, 0, 0), (-25, 0, 0)] if i % 2 else [(-25, 0, 0), (35, 0, 0)], 0.6)}
        move[f'arm{i}b'] = {'rotation': nh.keys([(20, 0, 0), (-10, 0, 0)], 0.6)}
    for w, s in (('whip_l', 1), ('whip_r', -1)):
        idle[w] = {'rotation': nh.keys([(-8, 0, 4 * s), (6, 0, -2 * s)], 2.2)}
        move[w] = {'rotation': nh.keys([(-30, 0, 0), (10, 0, 0)], 0.6)}
    idle['mantle'] = {'position': nh.keys([(0, 0, 0), (0, -0.4, 0)], 1.5)}
    attack = {w: {'rotation': {'0': [0, 0, 0], '0.12': [-95, 0, 0], '0.3': [-20, 0, 0], '0.45': [0, 0, 0]}} for w in ('whip_l', 'whip_r')}
    hold = {'0': [0, 0, 0], '0.15': [-80, 0, 0], '1.3': [-75, 0, 0], '1.5': [0, 0, 0]}
    special = {w: {'rotation': hold} for w in ('whip_l', 'whip_r')}
    for i in range(1, 7):
        special[f'arm{i}'] = {'rotation': {'0': [0, 0, 0], '0.15': [-30, 0, 0] if i <= 3 else [30, 0, 0], '1.5': [0, 0, 0]}}
    special['mantle'] = {'rotation': {'0': [0, 0, 0], '0.15': [-10, 0, 0], '1.5': [0, 0, 0]}}
    return idle, move, attack, special, (3.0, 0.6, 0.45, 1.5)


def orb_animations(names):
    """It scuttles on its claws; rams (attack); special: the spines rise and quiver for the 1.2 s wind-up of
    a volley; dodge: a sideways leap."""
    idle = {'body': {'position': nh.keys([(0, 0, 0), (0, 0.6, 0)], 2.0), 'rotation': nh.keys([(0, 6, 0), (0, -6, 0)], 4.0)}}
    for g in ('spines_top', 'spines_l', 'spines_r', 'spines_back', 'spines_front'):
        idle[g] = {'position': nh.keys([(0, 0, 0), (0, 0, 0), (0, 0.3, 0)], 1.0)}
    move = {
        'leg_fl': {'rotation': nh.keys([(35, 0, 0), (-35, 0, 0)], 0.5)},
        'leg_fr': {'rotation': nh.keys([(-35, 0, 0), (35, 0, 0)], 0.5)},
        'leg_bl': {'rotation': nh.keys([(-35, 0, 0), (35, 0, 0)], 0.5)},
        'leg_br': {'rotation': nh.keys([(35, 0, 0), (-35, 0, 0)], 0.5)},
        'body': {'rotation': nh.keys([(0, 0, 4), (0, 0, -4)], 0.5), 'position': nh.keys([(0, 0, 0), (0, 0.8, 0)], 0.25)},
    }
    attack = {'body': {'rotation': {'0': [0, 0, 0], '0.15': [-10, 0, 0], '0.3': [25, 0, 0], '0.5': [0, 0, 0]},
                       'position': {'0': [0, 0, 0], '0.15': [0, 0, 2], '0.3': [0, 0, -5], '0.5': [0, 0, 0]}}}
    out = {'spines_top': [0, 2.5, 0], 'spines_l': [2.5, 0, 0], 'spines_r': [-2.5, 0, 0], 'spines_back': [0, 0, 2.5], 'spines_front': [0, 0, -2]}
    special = {}
    for g, v in out.items():
        jitter = [v[0] * 1.2, v[1] * 1.2, v[2] * 1.2]
        special[g] = {'position': {'0': [0, 0, 0], '0.3': v, '0.45': jitter, '0.6': v, '0.75': jitter, '0.9': v, '1.2': [0, 0, 0]}}
    special['body'] = {'rotation': {'0': [0, 0, 0], '0.3': [0, 0, 3], '0.45': [0, 0, -3], '0.6': [0, 0, 3], '0.75': [0, 0, -3], '0.9': [0, 0, 0]}}
    dodge = {'body': {'rotation': {'0': [0, 0, 0], '0.15': [0, 0, 45], '0.35': [0, 0, -10], '0.5': [0, 0, 0]},
                      'position': {'0': [0, 0, 0], '0.15': [0, 3, 0], '0.5': [0, 0, 0]}}}
    return idle, move, attack, special, (4.0, 0.5, 0.5, 1.2), {'dodge': {'animation_length': 0.5, 'bones': dodge}}


def fish_animations(names):
    """It swims in waves down its tail; attack: the jaw drops; special: the leap, arched out of the water."""
    def swim(amp, length):
        out = {}
        for i, (bone, a) in enumerate((('body', 0.25), ('tail1', 0.6), ('tail2', 1.0), ('tail3', 1.3))):
            vals = [(0, round(amp * a * math.sin(2 * math.pi * k / 8 + i * 0.9), 2), 0) for k in range(8)]
            out[bone] = {'rotation': nh.keys(vals, length)}
        out['fin_l'] = {'rotation': nh.keys([(0, 0, -20), (0, 0, 15)], length / 2)}
        out['fin_r'] = {'rotation': nh.keys([(0, 0, 20), (0, 0, -15)], length / 2)}
        return out
    idle = swim(14, 2.0)
    move = swim(22, 0.8)
    attack = {'jaw': {'rotation': {'0': [0, 0, 0], '0.1': [40, 0, 0], '0.3': [0, 0, 0]}},
              'head': {'rotation': {'0': [0, 0, 0], '0.1': [-15, 0, 0], '0.3': [0, 0, 0]}}}
    special = {'body': {'rotation': {'0': [0, 0, 0], '0.2': [-25, 0, 0], '0.7': [25, 0, 0], '1.0': [0, 0, 0]}},
               'tail1': {'rotation': {'0': [0, 0, 0], '0.2': [20, 0, 0], '0.7': [-20, 0, 0], '1.0': [0, 0, 0]}},
               'jaw': {'rotation': {'0': [0, 0, 0], '0.3': [45, 0, 0], '0.6': [0, 0, 0]}}}
    return idle, move, attack, special, (2.0, 0.8, 0.3, 1.0)


def bell_animations(names):
    """The bell pulses and its threads drift; enthralling (move) it beats faster; special: the flash."""
    idle, move = {}, {}
    idle['bell'] = {'position': nh.keys([(0, 0, 0), (0, 0.8, 0)], 3.0)}
    move['bell'] = {'position': nh.keys([(0, 0, 0), (0, 1.0, 0)], 1.0), 'rotation': nh.keys([(0, 0, 0), (0, 60, 0), (0, 120, 0)], 3.0)}
    for i in range(1, 7):
        s = 1 if i % 2 else -1
        idle[f'thread{i}'] = {'rotation': nh.keys([(8 * s, 0, 5), (-6 * s, 0, -6)], 2.0 + 0.2 * i)}
        idle[f'thread{i}b'] = {'rotation': nh.keys([(12, 0, 0), (-10, 0, 0)], 1.4 + 0.1 * i)}
        move[f'thread{i}'] = {'rotation': nh.keys([(20 * s, 0, 15), (-20 * s, 0, -15)], 0.5)}
        move[f'thread{i}b'] = {'rotation': nh.keys([(25, 0, 0), (-25, 0, 0)], 0.5)}
    attack = {'bell': {'position': {'0': [0, 0, 0], '0.15': [0, 1.5, 0], '0.4': [0, 0, 0]}}}
    special = {'bell': {'position': {'0': [0, 0, 0], '0.1': [0, 2, 0], '0.6': [0, 0, 0]}}}
    for i in range(1, 7):
        a = 2 * math.pi * (i - 1) / 6
        special[f'thread{i}'] = {'rotation': {'0': [0, 0, 0], '0.1': [round(-45 * math.sin(a), 1), 0, round(45 * math.cos(a), 1)], '0.6': [0, 0, 0]}}
    return idle, move, attack, special, (4.0, 3.0, 0.4, 0.6)


def crab_animations(names):
    """It scuttles on six legs; attack: a swipe of the left claw; special: the right claw seizes and holds
    (2 s); slam: it rears, claws high, and crashes down at 1 s."""
    idle = {'body': {'position': nh.keys([(0, 0, 0), (0, 0.6, 0)], 2.4)},
            'pincer_l': {'rotation': nh.keys([(0, 0, 0), (0, -8, 0)], 1.2)},
            'pincer_r': {'rotation': nh.keys([(0, 0, 0), (0, 8, 0)], 1.4)},
            'claw_l': {'rotation': nh.keys([(0, 0, 0), (-5, 0, 0)], 2.4)},
            'claw_r': {'rotation': nh.keys([(0, 0, 0), (-5, 0, 0)], 2.4)}}
    move = {'body': {'rotation': nh.keys([(0, 0, 3), (0, 0, -3)], 0.6)}}
    for side in ('l', 'r'):
        for k in (1, 2, 3):
            a = 25 if (k + (side == 'l')) % 2 else -25
            move[f'leg_{side}{k}'] = {'rotation': nh.keys([(a, 0, 0), (-a, 0, 0)], 0.6)}
    attack = {'claw_l': {'rotation': {'0': [0, 0, 0], '0.15': [-30, -30, 0], '0.35': [10, 30, 0], '0.55': [0, 0, 0]}},
              'pincer_l': {'rotation': {'0': [0, 0, 0], '0.15': [0, -25, 0], '0.35': [0, 0, 0]}}}
    special = {'claw_r': {'rotation': {'0': [0, 0, 0], '0.2': [-40, 20, 0], '1.8': [-40, 20, 0], '2.0': [0, 0, 0]}},
               'pincer_r': {'rotation': {'0': [0, 0, 0], '0.1': [0, 30, 0], '0.25': [0, 0, 0], '2.0': [0, 0, 0]}}}
    slam = {'body': {'rotation': {'0': [0, 0, 0], '0.8': [-30, 0, 0], '1.0': [8, 0, 0], '1.4': [0, 0, 0]},
                     'position': {'0': [0, 0, 0], '0.8': [0, 4, 0], '1.0': [0, -1, 0], '1.4': [0, 0, 0]}},
            'claw_l': {'rotation': {'0': [0, 0, 0], '0.8': [-70, 0, -20], '1.0': [20, 0, 0], '1.4': [0, 0, 0]}},
            'claw_r': {'rotation': {'0': [0, 0, 0], '0.8': [-70, 0, 20], '1.0': [20, 0, 0], '1.4': [0, 0, 0]}}}
    return idle, move, attack, special, (2.4, 0.6, 0.55, 2.0), {'slam': {'animation_length': 1.4, 'bones': slam}}


def narehate_animations(names):
    """The stray shambles, its long arm dragging; attack: a sweep of the long arm; special: it throws its head
    back and shrieks, both arms up (the band turns on the striker)."""
    idle = {'body': {'rotation': nh.keys([(18, 0, 0), (20, 0, 2), (18, 0, 0), (20, 0, -2)], 3.0)},
            'head': {'rotation': nh.keys([(0, 0, 0), (0, 0, 14), (0, 0, 0), (0, 10, -4)], 3.0)},
            'arm_l': {'rotation': nh.keys([(-6, 0, 0), (6, 0, 0)], 3.0)}}
    move = {'leg_l': {'rotation': nh.keys([(28, 0, 0), (-28, 0, 0)], 1.1)},
            'leg_r': {'rotation': nh.keys([(-28, 0, 0), (28, 0, 0)], 1.1)},
            'arm_l': {'rotation': nh.keys([(-18, 0, 0), (12, 0, 0)], 1.1)},
            'arm_r': {'rotation': nh.keys([(14, 0, 0), (-14, 0, 0)], 1.1)},
            'body': {'rotation': nh.keys([(20, 0, 4), (20, 0, -4)], 1.1)}}
    attack = {'arm_l': {'rotation': {'0': [0, 0, 0], '0.2': [-150, 0, -20], '0.4': [10, 0, 0], '0.6': [0, 0, 0]}},
              'body': {'rotation': {'0': [18, 0, 0], '0.2': [0, -15, 0], '0.4': [30, 15, 0], '0.6': [18, 0, 0]}}}
    special = {'head': {'rotation': {'0': [0, 0, 0], '0.2': [-40, 0, 0], '0.9': [-40, 0, 0], '1.1': [0, 0, 0]}},
               'body': {'rotation': {'0': [18, 0, 0], '0.2': [-5, 0, 0], '0.9': [-5, 0, 0], '1.1': [18, 0, 0]}},
               'arm_l': {'rotation': {'0': [0, 0, 0], '0.2': [-160, 0, -25], '0.9': [-160, 0, -25], '1.1': [0, 0, 0]}},
               'arm_r': {'rotation': {'0': [0, 0, 0], '0.2': [-150, 0, 25], '0.9': [-150, 0, 25], '1.1': [0, 0, 0]}}}
    return idle, move, attack, special, (3.0, 1.1, 0.6, 1.1)


def lizard_animations(names):
    """Idle: perfectly still, a cluster among the others; move: a low scuttle, the tail swinging; attack: a
    lunge of the head; special (waking): the crystals bristle and it rises on its legs."""
    idle = {'body': {'position': nh.keys([(0, 0, 0), (0, 0, 0)], 4.0)}}
    move = {'tail': {'rotation': nh.keys([(0, 20, 0), (0, -20, 0)], 0.6)},
            'body': {'rotation': nh.keys([(0, 6, 0), (0, -6, 0)], 0.6)},
            'leg_fl': {'rotation': nh.keys([(35, 0, 0), (-35, 0, 0)], 0.6)},
            'leg_br': {'rotation': nh.keys([(35, 0, 0), (-35, 0, 0)], 0.6)},
            'leg_fr': {'rotation': nh.keys([(-35, 0, 0), (35, 0, 0)], 0.6)},
            'leg_bl': {'rotation': nh.keys([(-35, 0, 0), (35, 0, 0)], 0.6)}}
    attack = {'head': {'rotation': {'0': [0, 0, 0], '0.1': [-20, 0, 0], '0.25': [15, 0, 0], '0.4': [0, 0, 0]},
                       'position': {'0': [0, 0, 0], '0.15': [0, 0, -3], '0.4': [0, 0, 0]}}}
    special = {'body': {'position': {'0': [0, 0, 0], '0.3': [0, 2, 0], '1.0': [0, 0, 0]}}}
    for name in sorted(names):
        if name.startswith('crystal'):
            k = int(name[7:])
            flare = 22 if k % 2 else -22
            special[name] = {'rotation': {'0': [0, 0, 0], '0.3': [0, 0, flare], '0.7': [0, 0, flare], '1.0': [0, 0, 0]}}
    return idle, move, attack, special, (4.0, 0.6, 0.4, 1.0)


def dragon_animations(names):
    """The giant turbinid walks slowly on six thin legs in a tripod gait, the tall neck swaying; graze: the neck bows
    down to the ground; attack: it rears and stamps its forefeet; special: the gale, its small wings beat fast for
    3 s while it rears and the coil of its tail turns."""
    idle = {'neck': {'rotation': nh.keys([(0, 3, 0), (-2, 0, 0), (0, -3, 0), (-2, 0, 0)], 7.0)},
            'neck2': {'rotation': nh.keys([(0, 0, 0), (2, 0, 0), (0, 0, 0), (2, 0, 0)], 7.0)},
            'neck3': {'rotation': nh.keys([(0, 2, 0), (0, 0, 0), (0, -2, 0), (0, 0, 0)], 7.0)},
            'head': {'rotation': nh.keys([(0, -6, 0), (3, 0, 0), (0, 6, 0), (3, 0, 0)], 7.0)},
            'crest1': {'rotation': nh.keys([(0, 0, 0), (4, 0, 0)], 3.5)},
            'crest2': {'rotation': nh.keys([(0, 0, 0), (5, 0, 0)], 3.5)},
            'wing_l': {'rotation': nh.keys([(0, 0, 0), (0, 0, -6)], 3.5)},
            'wing_r': {'rotation': nh.keys([(0, 0, 0), (0, 0, 6)], 3.5)},
            'coil': {'rotation': nh.keys([(0, 0, 0), (3, 0, 0)], 3.5)},
            'jaw': {'rotation': nh.keys([(0, 0, 0), (0, 0, 0), (8, 0, 0), (0, 0, 0)], 7.0)}}
    # Tripod gait: front left, middle right and back left step together, then the three others.
    move = {leg: {'rotation': nh.keys([(14, 0, 0), (-14, 0, 0)] if leg in ('leg_fl', 'leg_mr', 'leg_bl')
                                      else [(-14, 0, 0), (14, 0, 0)], 2.8)}
            for leg in ('leg_fl', 'leg_fr', 'leg_ml', 'leg_mr', 'leg_bl', 'leg_br')}
    move |= {'body': {'position': nh.keys([(0, 0, 0), (0, 0.5, 0), (0, 0, 0), (0, 0.5, 0)], 2.8)},
             'neck': {'rotation': nh.keys([(2, 0, 0), (-2, 0, 0)], 1.4)},
             'coil': {'rotation': nh.keys([(0, 0, 0), (4, 0, 0)], 1.4)}}
    attack = {'body': {'rotation': {'0': [0, 0, 0], '0.5': [-12, 0, 0], '0.8': [3, 0, 0], '1.2': [0, 0, 0]}},
              'leg_fl': {'rotation': {'0': [0, 0, 0], '0.5': [-35, 0, 0], '0.8': [5, 0, 0], '1.2': [0, 0, 0]}},
              'leg_fr': {'rotation': {'0': [0, 0, 0], '0.5': [-35, 0, 0], '0.8': [5, 0, 0], '1.2': [0, 0, 0]}},
              'neck': {'rotation': {'0': [0, 0, 0], '0.5': [-6, 0, 0], '0.8': [14, 0, 0], '1.2': [0, 0, 0]}},
              'jaw': {'rotation': {'0': [0, 0, 0], '0.5': [30, 0, 0], '1.0': [0, 0, 0]}}}
    beat = {f'{t / 10:g}': [0, 0, (-40 if (t // 2) % 2 == 0 else 10)] for t in range(3, 31, 2)}
    special = {'body': {'rotation': {'0': [0, 0, 0], '0.3': [-10, 0, 0], '3.0': [-10, 0, 0], '3.2': [0, 0, 0]}},
               'neck': {'rotation': {'0': [0, 0, 0], '0.3': [-8, 0, 0], '3.0': [-8, 0, 0], '3.2': [0, 0, 0]}},
               'jaw': {'rotation': {'0': [0, 0, 0], '0.3': [35, 0, 0], '3.0': [35, 0, 0], '3.2': [0, 0, 0]}},
               'wing_l': {'rotation': {'0': [0, 0, 0]} | beat | {'3.2': [0, 0, 0]}},
               'wing_r': {'rotation': {'0': [0, 0, 0]} | {k: [0, 0, -v[2]] for k, v in beat.items()} | {'3.2': [0, 0, 0]}},
               'coil': {'rotation': {'0': [0, 0, 0], '1.0': [-120, 0, 0], '2.0': [-240, 0, 0], '3.0': [-360, 0, 0]}}}
    graze = {'neck': {'rotation': {'0': [0, 0, 0], '1.2': [55, 0, 0], '3.2': [55, 0, 0], '3.6': [52, 0, 0], '4.0': [55, 0, 0],
                                   '5.2': [0, 0, 0]}},
             'neck2': {'rotation': {'0': [0, 0, 0], '1.2': [15, 0, 0], '4.0': [15, 0, 0], '5.2': [0, 0, 0]}},
             'neck3': {'rotation': {'0': [0, 0, 0], '1.2': [10, 0, 0], '4.0': [10, 0, 0], '5.2': [0, 0, 0]}},
             'head': {'rotation': {'0': [0, 0, 0], '1.2': [10, 0, 0], '4.0': [10, 0, 0], '5.2': [0, 0, 0]}},
             'jaw': {'rotation': {'0': [0, 0, 0], '1.6': [0, 0, 0], '1.9': [14, 0, 0], '2.2': [0, 0, 0], '2.5': [14, 0, 0],
                                  '2.8': [0, 0, 0], '5.2': [0, 0, 0]}}}
    return idle, move, attack, special, (7.0, 2.8, 1.2, 3.2), {'graze': {'animation_length': 5.2, 'bones': graze}}


def watcher_animations(names):
    """Idle: nothing moves but a slow tilt of the mask; move: long fast strides, arms trailing; attack: both arms
    lash forward; special: the mask turns aside."""
    idle = {'head': {'rotation': nh.keys([(0, 0, 0), (0, 0, 6)], 6.0)}}
    move = {'leg_l': {'rotation': nh.keys([(35, 0, 0), (-35, 0, 0)], 0.7)},
            'leg_r': {'rotation': nh.keys([(-35, 0, 0), (35, 0, 0)], 0.7)},
            'arm_l': {'rotation': nh.keys([(25, 0, 0), (35, 0, 0)], 0.7)},
            'arm_r': {'rotation': nh.keys([(35, 0, 0), (25, 0, 0)], 0.7)},
            'body': {'rotation': nh.keys([(12, 0, 0), (14, 0, 0)], 0.35)}}
    attack = {'arm_l': {'rotation': {'0': [0, 0, 0], '0.15': [-140, 0, 15], '0.35': [-40, 0, 0], '0.5': [0, 0, 0]}},
              'arm_r': {'rotation': {'0': [0, 0, 0], '0.15': [-140, 0, -15], '0.35': [-40, 0, 0], '0.5': [0, 0, 0]}}}
    special = {'head': {'rotation': {'0': [0, 0, 0], '0.3': [0, 50, 20], '0.9': [0, 50, 20], '1.2': [0, 0, 0]}}}
    return idle, move, attack, special, (6.0, 0.7, 0.5, 1.2)


def hound_animations(names):
    """Idle: the ears turn this way and that, the head sniffs; move: a loping gallop; attack: a lunge and snap;
    special: the head jerks up, ears forward (it heard something)."""
    idle = {'ear_l': {'rotation': nh.keys([(0, 0, -20), (0, 20, -10), (0, 0, -20), (0, -10, -25)], 2.4)},
            'ear_r': {'rotation': nh.keys([(0, 0, 20), (0, 10, 25), (0, 0, 20), (0, -20, 10)], 2.4)},
            'head': {'rotation': nh.keys([(0, 0, 0), (8, 0, 0), (0, 0, 0), (-5, 0, 0)], 2.4)},
            'tail': {'rotation': nh.keys([(-30, 0, 0), (-30, 15, 0), (-30, 0, 0), (-30, -15, 0)], 2.4)}}
    move = {'leg_fl': {'rotation': nh.keys([(40, 0, 0), (-40, 0, 0)], 0.5)},
            'leg_fr': {'rotation': nh.keys([(30, 0, 0), (-45, 0, 0)], 0.5)},
            'leg_bl': {'rotation': nh.keys([(-40, 0, 0), (40, 0, 0)], 0.5)},
            'leg_br': {'rotation': nh.keys([(-45, 0, 0), (30, 0, 0)], 0.5)},
            'body': {'rotation': nh.keys([(4, 0, 0), (-4, 0, 0)], 0.5)},
            'ear_l': {'rotation': nh.keys([(-40, 0, -20), (-30, 0, -20)], 0.5)},
            'ear_r': {'rotation': nh.keys([(-40, 0, 20), (-30, 0, 20)], 0.5)}}
    attack = {'head': {'rotation': {'0': [0, 0, 0], '0.1': [-25, 0, 0], '0.25': [20, 0, 0], '0.4': [0, 0, 0]},
                       'position': {'0': [0, 0, 0], '0.15': [0, 0, -2], '0.4': [0, 0, 0]}}}
    special = {'head': {'rotation': {'0': [0, 0, 0], '0.15': [-30, 0, 0], '0.8': [-30, 0, 0], '1.0': [0, 0, 0]}},
               'ear_l': {'rotation': {'0': [0, 0, -20], '0.15': [-30, 0, 0], '0.8': [-30, 0, 0], '1.0': [0, 0, -20]}},
               'ear_r': {'rotation': {'0': [0, 0, 20], '0.15': [-30, 0, 0], '0.8': [-30, 0, 0], '1.0': [0, 0, 20]}}}
    return idle, move, attack, special, (2.4, 0.5, 0.4, 1.0)


def weaver_animations(names):
    """It drifts, bobbing; the six arms sway like weed in water; attack: the upper arms thrust; special: all six
    spread wide (weaving copies, drawing the darkness)."""
    arms = sorted(n for n in names if n.startswith('arm'))
    idle = {'body': {'position': nh.keys([(0, 0, 0), (0, 1.2, 0)], 3.0)}}
    for k, arm in enumerate(arms):
        s = 1 if k % 2 == 0 else -1
        idle[arm] = {'rotation': nh.keys([(10, 0, 0), (-10, 0, 6 * s)], 2.0 + 0.3 * k)}
    move = {'body': {'rotation': nh.keys([(15, 0, 0), (18, 0, 0)], 1.5), 'position': nh.keys([(0, 0, 0), (0, 1.0, 0)], 1.5)}}
    for k, arm in enumerate(arms):
        move[arm] = {'rotation': nh.keys([(30, 0, 0), (40, 0, 0)], 1.5)}
    attack = {}
    for arm in arms[:2]:
        attack[arm] = {'rotation': {'0': [0, 0, 0], '0.15': [-110, 0, 0], '0.35': [-60, 0, 0], '0.5': [0, 0, 0]}}
    special = {'head': {'rotation': {'0': [0, 0, 0], '0.3': [-20, 0, 0], '1.2': [-20, 0, 0], '1.5': [0, 0, 0]}}}
    for k, arm in enumerate(arms):
        s = 1 if k % 2 == 0 else -1
        special[arm] = {'rotation': {'0': [0, 0, 0], '0.3': [0, 0, -60 * s], '1.2': [0, 0, -60 * s], '1.5': [0, 0, 0]}}
    return idle, move, attack, special, (3.0, 1.5, 0.5, 1.5)


def node_animations(names):
    """The crown glows and swells slowly; attack: it recoils as it looses a shard; special: a deep pulse."""
    idle = {'crown': {'scale': nh.keys([(1, 1, 1), (1.06, 1.04, 1.06)], 2.0)}}
    move = idle
    attack = {'crown': {'rotation': {'0': [0, 0, 0], '0.1': [-12, 0, 0], '0.4': [0, 0, 0]}}}
    special = {'crown': {'scale': {'0': [1, 1, 1], '0.3': [1.2, 1.15, 1.2], '0.8': [1, 1, 1]}}}
    return idle, move, attack, special, (2.0, 2.0, 0.4, 0.8)


def heart_animations(names):
    """The Heart beats (the core swells twice), the ribs breathe, the tendrils trail; attack: the ribs open to
    loose shards; special: one great beat, ribs flung wide; beam: it draws in for 1.5 s, then holds its eye on
    the prey for 3 s."""
    ribs = sorted(n for n in names if n.startswith('rib'))
    tendrils = sorted(n for n in names if n.startswith('tendril'))
    beat = {'0': [1, 1, 1], '0.15': [1.07, 1.07, 1.07], '0.3': [1, 1, 1], '0.45': [1.05, 1.05, 1.05], '0.6': [1, 1, 1], '1.6': [1, 1, 1]}
    idle = {'core': {'scale': beat, 'position': nh.keys([(0, 0, 0), (0, 1.5, 0)], 3.2)}}
    for k, t in enumerate(tendrils):
        idle[t] = {'rotation': nh.keys([(12, 0, 6), (-12, 0, -6)], 2.4 + 0.2 * k)}
    move = {'core': {'scale': beat}}
    for k, t in enumerate(tendrils):
        move[t] = {'rotation': nh.keys([(30, 0, 8), (20, 0, -8)], 1.2 + 0.1 * k)}
    attack = {}
    for k, r in enumerate(ribs):
        attack[r] = {'scale': {'0': [1, 1, 1], '0.15': [1.3, 1.0, 1.3], '0.5': [1, 1, 1]}}
    special = {'core': {'scale': {'0': [1, 1, 1], '0.3': [1.18, 1.18, 1.18], '0.7': [0.95, 0.95, 0.95], '1.2': [1, 1, 1]}}}
    for r in ribs:
        special[r] = {'scale': {'0': [1, 1, 1], '0.3': [1.5, 1.05, 1.5], '1.0': [1, 1, 1]}}
    beam = {'core': {'scale': {'0': [1, 1, 1], '1.5': [0.88, 0.88, 0.88], '1.7': [1.12, 1.12, 1.12], '4.3': [1.12, 1.12, 1.12], '4.6': [1, 1, 1]},
                     'rotation': {'0': [0, 0, 0], '1.5': [10, 0, 0], '4.3': [10, 0, 0], '4.6': [0, 0, 0]}}}
    return idle, move, attack, special, (3.2, 1.2, 0.5, 1.2), {'beam': {'animation_length': 4.6, 'bones': beam}}


def animations(name, bones):
    names = {b.name for b in bones}
    extra = {}
    if name in ('hammerbeak', 'corpse_weeper'):
        idle, move, attack, special, lengths = flyer_animations(names)
    elif name == 'weeper_alpha':
        idle, move, attack, special, lengths = alpha_animations(names)
    elif name == 'inbyo':
        idle, move, attack, special, lengths = ape_animations(names)
    elif name == 'madokajack':
        idle, move, attack, special, lengths = raptor_animations(names)
    elif name == 'neritantan':
        idle, move, attack, special, lengths = rodent_animations(names)
    elif name == 'amakagame':
        idle, move, attack, special, lengths = trap_animations(names)
    elif name == 'crimson_splitjaw':
        idle, move, attack, special, lengths, extra = serpent_animations(names)
    elif name == 'shroombear':
        idle, move, attack, special, lengths = bear_animations(names)
    elif name == 'amaranthine_deceptor':
        idle, move, attack, special, lengths = swarm_animations(names)
    elif name == 'kazura_squid':
        idle, move, attack, special, lengths = squid_animations(names)
    elif name == 'orb_piercer':
        idle, move, attack, special, lengths, extra = orb_animations(names)
    elif name == 'gravefin':
        idle, move, attack, special, lengths = fish_animations(names)
    elif name == 'glimmerbell':
        idle, move, attack, special, lengths = bell_animations(names)
    elif name == 'tidebound_sentinel':
        idle, move, attack, special, lengths, extra = crab_animations(names)
    elif name == 'stray_narehate':
        idle, move, attack, special, lengths = narehate_animations(names)
    elif name == 'prismscale':
        idle, move, attack, special, lengths = lizard_animations(names)
    elif name == 'turbinid_dragon':
        idle, move, attack, special, lengths, extra = dragon_animations(names)
    elif name == 'still_watcher':
        idle, move, attack, special, lengths = watcher_animations(names)
    elif name == 'hollow_hound':
        idle, move, attack, special, lengths = hound_animations(names)
    elif name == 'mirage_weaver':
        idle, move, attack, special, lengths = weaver_animations(names)
    elif name == 'abyss_node':
        idle, move, attack, special, lengths = node_animations(names)
    elif name == 'abyss_heart':
        idle, move, attack, special, lengths, extra = heart_animations(names)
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
        } | extra,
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
    'madokajack': dict(
        ambient=[ev('minecraft:entity.phantom.ambient', 0.5), ev('minecraft:entity.ender_dragon.growl', 1.8, 0.3)],
        hurt=[ev('minecraft:entity.phantom.hurt', 0.6)],
        death=[ev('minecraft:entity.phantom.death', 0.45)],
        attack=[ev('minecraft:entity.phantom.bite', 0.7)],
        special=[ev('minecraft:entity.ender_dragon.flap', 0.8), ev('minecraft:entity.phantom.swoop', 0.6)]),
    'neritantan': dict(
        ambient=[ev('minecraft:entity.rabbit.ambient', 1.0), ev('minecraft:entity.fox.ambient', 1.6, 0.5)],
        hurt=[ev('minecraft:entity.rabbit.hurt', 1.3)],
        death=[ev('minecraft:entity.rabbit.death', 1.2)],
        attack=[ev('minecraft:entity.rabbit.attack', 1.3)],
        # The alarm cry.
        special=[ev('minecraft:entity.fox.screech', 1.8), ev('minecraft:entity.bat.ambient', 0.8)]),
    'amakagame': dict(
        ambient=[ev('minecraft:entity.generic.eat', 0.6, 0.6)],
        hurt=[ev('minecraft:block.azalea_leaves.break', 0.8), ev('minecraft:entity.slime.hurt', 0.6, 0.5)],
        death=[ev('minecraft:block.big_dripleaf.break', 0.6)],
        attack=[ev('minecraft:entity.evoker_fangs.attack', 0.9)],
        special=[ev('minecraft:entity.evoker_fangs.attack', 0.6), ev('minecraft:block.big_dripleaf.tilt_down', 0.6)]),
    'crimson_splitjaw': dict(
        ambient=[ev('minecraft:entity.ender_dragon.growl', 1.5, 0.5)],
        hurt=[ev('minecraft:entity.ender_dragon.hurt', 1.4)],
        death=[ev('minecraft:entity.ender_dragon.death', 1.7, 0.5)],
        attack=[ev('minecraft:entity.evoker_fangs.attack', 0.7), ev('minecraft:entity.phantom.bite', 0.6)],
        special=[ev('minecraft:entity.ravager.roar', 1.5), ev('minecraft:entity.warden.dig', 1.0)]),
    'shroombear': dict(
        ambient=[ev('minecraft:entity.polar_bear.ambient', 0.55), ev('minecraft:entity.hoglin.ambient', 0.6, 0.6)],
        hurt=[ev('minecraft:entity.polar_bear.hurt', 0.6), ev('minecraft:block.fungus.break', 0.7, 0.6)],
        death=[ev('minecraft:entity.polar_bear.death', 0.5)],
        attack=[ev('minecraft:entity.hoglin.attack', 0.7)],
        # Curling up under its caps.
        special=[ev('minecraft:entity.polar_bear.warning', 0.6), ev('minecraft:block.shroomlight.place', 0.5)]),
    'amaranthine_deceptor': dict(
        ambient=[ev('minecraft:block.flowering_azalea.step', 0.6, 0.4), ev('minecraft:entity.silverfish.ambient', 1.9, 0.25)],
        hurt=[ev('minecraft:entity.silverfish.hurt', 1.6)],
        death=[ev('minecraft:entity.silverfish.death', 1.5), ev('minecraft:block.flowering_azalea.break', 0.8)],
        attack=[ev('minecraft:entity.silverfish.ambient', 2.0, 0.6)],
        special=[ev('minecraft:entity.bee.loop_aggressive', 0.6), ev('minecraft:block.flowering_azalea.break', 0.6)]),
    'kazura_squid': dict(
        ambient=[ev('minecraft:entity.squid.ambient', 0.7), ev('minecraft:entity.glow_squid.ambient', 0.6, 0.6)],
        hurt=[ev('minecraft:entity.squid.hurt', 0.7)],
        death=[ev('minecraft:entity.squid.death', 0.6)],
        attack=[ev('minecraft:entity.guardian.attack', 1.6, 0.6)],
        special=[ev('minecraft:entity.squid.squirt', 0.6), ev('minecraft:entity.glow_squid.squirt', 0.7)]),
    'orb_piercer': dict(
        ambient=[ev('minecraft:entity.elder_guardian.ambient_land', 1.3, 0.7), ev('minecraft:entity.shulker.ambient', 0.6)],
        hurt=[ev('minecraft:entity.shulker.hurt_closed', 0.7), ev('minecraft:entity.elder_guardian.hurt_land', 1.2, 0.6)],
        death=[ev('minecraft:entity.elder_guardian.death', 1.3)],
        attack=[ev('minecraft:entity.shulker.shoot', 0.8), ev('minecraft:entity.puffer_fish.sting', 0.8)],
        # The spines rise for a volley.
        special=[ev('minecraft:entity.puffer_fish.blow_up', 0.5), ev('minecraft:entity.shulker.open', 0.6)]),
    'gravefin': dict(
        ambient=[ev('minecraft:entity.guardian.ambient', 0.6, 0.5)],
        hurt=[ev('minecraft:entity.guardian.hurt', 0.7)],
        death=[ev('minecraft:entity.guardian.death', 0.6)],
        attack=[ev('minecraft:entity.phantom.bite', 0.8), ev('minecraft:entity.guardian.attack', 1.4, 0.6)],
        # Bursting out of the water.
        special=[ev('minecraft:entity.generic.splash', 0.7), ev('minecraft:entity.guardian.ambient_land', 0.6)]),
    'glimmerbell': dict(
        ambient=[ev('minecraft:block.amethyst_block.chime', 0.6), ev('minecraft:block.amethyst_cluster.step', 0.5, 0.6)],
        hurt=[ev('minecraft:block.amethyst_block.hit', 0.7)],
        death=[ev('minecraft:block.amethyst_cluster.break', 0.6)],
        attack=[ev('minecraft:block.amethyst_block.chime', 1.2)],
        # The lure: a soft call.
        special=[ev('minecraft:block.bell.resonate', 1.6), ev('minecraft:entity.allay.ambient_without_item', 0.5)]),
    'tidebound_sentinel': dict(
        ambient=[ev('minecraft:entity.elder_guardian.ambient', 0.6, 0.8), ev('minecraft:entity.creaking.ambient', 0.5, 0.6)],
        hurt=[ev('minecraft:entity.iron_golem.hurt', 0.6), ev('minecraft:block.wood.hit', 0.5)],
        death=[ev('minecraft:entity.elder_guardian.death', 0.6)],
        attack=[ev('minecraft:entity.iron_golem.attack', 0.6), ev('minecraft:entity.generic.explode', 1.6, 0.5)],
        special=[ev('minecraft:entity.ravager.roar', 0.8), ev('minecraft:entity.elder_guardian.curse', 0.6, 0.6)]),
    'stray_narehate': dict(
        ambient=[ev('minecraft:entity.allay.ambient_without_item', 0.45, 0.6), ev('minecraft:entity.zombie_villager.ambient', 1.3, 0.5)],
        hurt=[ev('minecraft:entity.zombie_villager.hurt', 1.2)],
        death=[ev('minecraft:entity.zombie_villager.death', 1.1), ev('minecraft:entity.allay.death', 0.5, 0.6)],
        attack=[ev('minecraft:entity.zombie.attack_wooden_door', 1.5, 0.5)],
        # The shriek that turns the band on the striker.
        special=[ev('minecraft:entity.ghast.scream', 1.9, 0.6), ev('minecraft:entity.allay.hurt', 0.5)]),
    'prismscale': dict(
        ambient=[ev('minecraft:block.amethyst_cluster.step', 0.8), ev('minecraft:entity.silverfish.ambient', 0.6, 0.4)],
        hurt=[ev('minecraft:block.amethyst_block.hit', 0.6), ev('minecraft:entity.silverfish.hurt', 0.7, 0.6)],
        death=[ev('minecraft:block.amethyst_cluster.break', 0.5), ev('minecraft:block.glass.break', 0.7, 0.6)],
        attack=[ev('minecraft:entity.evoker_fangs.attack', 1.4, 0.7)],
        # Waking: the crystals ring.
        special=[ev('minecraft:block.amethyst_block.resonate', 0.6), ev('minecraft:block.amethyst_cluster.place', 0.7)]),
    'turbinid_dragon': dict(
        ambient=[ev('minecraft:entity.ender_dragon.growl', 0.9, 0.6), ev('minecraft:entity.breeze.idle_ground', 0.6, 0.6)],
        hurt=[ev('minecraft:entity.ender_dragon.hurt', 0.8)],
        death=[ev('minecraft:entity.ender_dragon.death', 1.2, 0.6)],
        attack=[ev('minecraft:entity.breeze.wind_burst', 0.7), ev('minecraft:entity.ravager.attack', 0.9, 0.7)],
        # The shell spins up the gale.
        special=[ev('minecraft:entity.breeze.inhale', 0.5), ev('minecraft:entity.ravager.roar', 1.1, 0.7)]),
    'still_watcher': dict(
        ambient=[ev('minecraft:entity.skeleton.ambient', 0.4, 0.5), ev('minecraft:block.bone_block.step', 0.6, 0.6)],
        hurt=[ev('minecraft:entity.skeleton.hurt', 0.5)],
        death=[ev('minecraft:entity.skeleton.death', 0.4), ev('minecraft:block.bone_block.break', 0.5)],
        attack=[ev('minecraft:entity.warden.attack_impact', 1.4, 0.7)],
        special=[ev('minecraft:block.bone_block.place', 0.5)]),
    'hollow_hound': dict(
        ambient=[ev('minecraft:entity.wolf.pant', 0.6), ev('minecraft:entity.warden.sniff', 1.6, 0.5)],
        hurt=[ev('minecraft:entity.wolf.hurt', 0.6)],
        death=[ev('minecraft:entity.wolf.death', 0.5)],
        attack=[ev('minecraft:entity.wolf.growl', 0.7), ev('minecraft:entity.phantom.bite', 0.8, 0.7)],
        # It heard something.
        special=[ev('minecraft:entity.warden.listening', 1.5), ev('minecraft:entity.wolf.growl', 0.5, 0.6)]),
    'mirage_weaver': dict(
        ambient=[ev('minecraft:entity.illusioner.ambient', 0.7, 0.6), ev('minecraft:entity.allay.ambient_without_item', 0.4, 0.5)],
        hurt=[ev('minecraft:entity.illusioner.hurt', 0.8)],
        death=[ev('minecraft:entity.illusioner.death', 0.7)],
        attack=[ev('minecraft:entity.illusioner.cast_spell', 1.2, 0.8)],
        # Weaving copies, drawing the dark.
        special=[ev('minecraft:entity.illusioner.prepare_mirror', 0.8), ev('minecraft:entity.illusioner.prepare_blindness', 0.7)]),
    'abyss_node': dict(
        ambient=[ev('minecraft:block.amethyst_block.resonate', 0.4, 0.5), ev('minecraft:block.sculk.spread', 0.6, 0.5)],
        hurt=[ev('minecraft:block.amethyst_block.hit', 0.5), ev('minecraft:block.sculk_shrieker.break', 0.8, 0.6)],
        death=[ev('minecraft:block.amethyst_cluster.break', 0.4), ev('minecraft:block.sculk_shrieker.break', 0.5)],
        attack=[ev('minecraft:entity.shulker.shoot', 0.6)],
        special=[ev('minecraft:block.beacon.ambient', 0.6)]),
    'abyss_heart': dict(
        ambient=[ev('minecraft:entity.warden.heartbeat', 0.5), ev('minecraft:entity.warden.heartbeat', 0.6)],
        hurt=[ev('minecraft:entity.warden.hurt', 0.5), ev('minecraft:block.amethyst_block.hit', 0.4, 0.6)],
        death=[ev('minecraft:entity.wither.death', 0.6), ev('minecraft:entity.warden.death', 0.5)],
        attack=[ev('minecraft:entity.shulker.shoot', 0.5), ev('minecraft:entity.warden.sonic_charge', 1.6, 0.5)],
        # A great beat, the beam gathering.
        special=[ev('minecraft:entity.warden.roar', 0.6), ev('minecraft:entity.warden.sonic_charge', 0.7)]),
}


def write_sounds():
    path = f'{ASSETS}/sounds.json'
    with open(path) as f:
        data = json.load(f)
    for creature, kinds in SOUNDS.items():
        for kind, sounds in kinds.items():
            key = f'entity.{creature}.{kind}'
            # A sound made by tools/elevenlabs.py replaces the vanilla mix.
            if os.path.exists(f'{ASSETS}/sounds/entity/{creature}/{kind}.ogg'):
                sounds = [{'name': f'abysse:entity/{creature}/{kind}'}]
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
        # Big models get a bigger texture sheet.
        nh.TEX = spec.get('texture', TEX)
        nh.pack(cubes)
        img = Image.new('RGBA', (nh.TEX, nh.TEX), (0, 0, 0, 0))
        rng = random.Random(name)
        refs = refpaint.Refs(f'tools/pixellab/creatures/{spec["refs"]}') if 'refs' in spec else None
        for cube in cubes:
            if hasattr(cube, 'ref'):
                refpaint.paint(img, cube, refs)
            elif 'painter' in spec:
                spec['painter'](img, cube, spec['palette'], rng)
            else:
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
