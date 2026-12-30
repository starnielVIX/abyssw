"""Generates the spawn egg textures and item models (run from the repository root: python3 tools/eggs.py).

Each egg takes its two colours from the texture of the mob it hatches: the most common colour for
the shell, the most common colour far enough from it for the marks. Creatures get spots, dwellers of
« le Fanal » a crooked band, citizens of Orth a straight band.
"""
import json
import os
from collections import Counter

from PIL import Image

ASSETS = 'src/main/resources/assets/abysse'

CREATURES = [
    'hammerbeak', 'silkfang', 'silkfang_matriarch', 'corpse_weeper', 'inbyo', 'weeper_alpha', 'madokajack',
    'neritantan', 'amakagame', 'crimson_splitjaw', 'shroombear', 'amaranthine_deceptor', 'kazura_squid',
    'orb_piercer', 'gravefin', 'glimmerbell', 'tidebound_sentinel', 'stray_narehate', 'prismscale',
    'turbinid_dragon', 'still_watcher', 'hollow_hound', 'mirage_weaver', 'abyss_heart',
]
NAREHATES = ['pell', 'orrin', 'dagu', 'sesk', 'mauve', 'tilde', 'brann', 'quillo', 'ferrow', 'nusa']
CITIZENS = ['guild_master', 'appraiser', 'curator', 'smith', 'innkeeper', 'matron', 'miller', 'harbour_master']
SEEKERS = ['chief', 'doctor', 'quartermaster', 'artisan', 'cartographer', 'cook', 'lookout_east', 'lookout_west',
           'ferryman', 'apprentice']

# Egg outline: half-width per row (rows 1..14), narrower at the top.
HALF = {1: 1.5, 2: 2.5, 3: 3.2, 4: 3.8, 5: 4.2, 6: 4.6, 7: 4.9, 8: 5.0, 9: 5.0, 10: 5.0, 11: 4.8, 12: 4.3, 13: 3.6, 14: 2.4}
CX = 7.5


def palette(texture):
    """Shell and mark colours of an entity texture."""
    img = Image.open(texture).convert('RGBA')
    counts = Counter()
    for r, g, b, a in img.get_flattened_data():
        if a > 200:
            counts[(r // 16 * 16 + 8, g // 16 * 16 + 8, b // 16 * 16 + 8)] += 1
    ranked = [c for c, _ in counts.most_common()]
    base = ranked[0]
    for colour in ranked[1:]:
        if sum(abs(a - b) for a, b in zip(colour, base)) >= 90:
            return base, colour
    # A texture of one tone: marks of the same hue, darker or lighter.
    light = sum(base) / 3 > 110
    return base, tuple(max(0, min(255, int(c * (0.55 if light else 1.7)))) for c in base)


def shade(colour, f):
    return tuple(max(0, min(255, int(c * f))) for c in colour) + (255,)


def inside(x, y):
    half = HALF.get(y)
    return half is not None and abs(x + 0.5 - CX - 0.5) <= half + 0.01


def mark(kind, x, y, seed):
    if kind == 'spots':
        spots = [((4 + seed % 3, 5), 1.3), ((9, 4 + seed % 2), 1.0), ((10 - seed % 2, 9), 1.6), ((5, 11 - seed % 2), 1.2),
                 ((7 + seed % 2, 8), 0.8)]
        return any((x - sx) ** 2 + (y - sy) ** 2 <= r * r for (sx, sy), r in spots)
    if kind == 'crooked':
        return abs(y - (8 + (1 if (x + seed) % 4 < 2 else -1) * 0.8 - (x - 7) * 0.35)) <= 1.0
    return y in (8, 9) or (y == 4 and x % 2 == seed % 2)


def egg(name, texture, kind, seed):
    base, marks = palette(texture)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            if not inside(x, y):
                continue
            edge = not (inside(x - 1, y) and inside(x + 1, y) and inside(x, y - 1) and inside(x, y + 1))
            colour = marks if mark(kind, x, y, seed) else base
            # Light from the top left.
            light = 1.18 - 0.05 * (x - 4) - 0.03 * (y - 3)
            if edge:
                px[x, y] = shade(colour, 0.45)
            else:
                px[x, y] = shade(colour, max(0.7, min(1.25, light)))
    px[5, 4] = shade(base, 1.6) if inside(5, 4) else px[5, 4]
    px[5, 5] = shade(base, 1.4)
    path = f'{ASSETS}/textures/item/{name}_spawn_egg.png'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    with open(f'{ASSETS}/items/{name}_spawn_egg.json', 'w') as f:
        json.dump({'model': {'type': 'minecraft:model', 'model': f'abysse:item/{name}_spawn_egg'}}, f, indent=2)
        f.write('\n')
    with open(f'{ASSETS}/models/item/{name}_spawn_egg.json', 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'abysse:item/{name}_spawn_egg'}}, f, indent=2)
        f.write('\n')


def main():
    for i, name in enumerate(CREATURES):
        egg(name, f'{ASSETS}/textures/entity/creature/{name}.png', 'spots', i)
    for i, name in enumerate(NAREHATES):
        egg(f'narehate_{name}', f'{ASSETS}/textures/entity/narehate/{name}.png', 'crooked', i)
    for i, name in enumerate(CITIZENS):
        egg(f'orth_{name}', f'{ASSETS}/textures/entity/orth/{name}.png', 'band', i)
    for i, name in enumerate(SEEKERS):
        egg(f'seekers_{name}', f'{ASSETS}/textures/entity/seekers/{name}.png', 'band', i + 20)


if __name__ == '__main__':
    main()
