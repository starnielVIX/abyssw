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


DESIGNS = {'hammerbeak': hammerbeak, 'silkfang': silkfang, 'silkfang_matriarch': silkfang_matriarch}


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


def animations(name, bones):
    names = {b.name for b in bones}
    if name == 'hammerbeak':
        idle, move, attack, special, lengths = flyer_animations(names)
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
