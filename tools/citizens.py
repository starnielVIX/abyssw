"""Generates the GeckoLib models, animations and textures of the citizens of Orth (run from the
repository root: python3 tools/citizens.py).

The citizens are people: one human body (legs 11, body 11, head 8 pixels high) dressed for each
trade. Skeleton, packing, geometry and animations come from tools/narehates.py; the painter here
reads any colour of the palette, with hair painted around the head, a trim at the bottom of the
clothes and small details (eyes, mouth, buttons) on the front faces.
"""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import narehates as nh  # noqa: E402

ASSETS = nh.ASSETS
TEX = nh.TEX


def cube(cx, y0, cz, w, h, d, paint, **extra):
    c = nh.centred(cx, y0, cz, w, h, d, paint=paint)
    c.hair = extra.get('hair')          # palette key of the hair around a head
    c.hair_rows = extra.get('hair_rows', 2)
    c.trim = extra.get('trim')          # palette key of the bottom row of the side faces
    c.marks = extra.get('marks', [])    # (u, v, w, h, key) on the north face
    c.spots = extra.get('spots')        # palette key of scattered spots (flour, soot)
    return c


def face(eyes='eye', mouth='mouth', brows=None):
    """Eyes, mouth and maybe brows on the north face of an 8 x 8 head."""
    marks = [(1, 4, 2, 1, eyes), (5, 4, 2, 1, eyes), (3, 6, 2, 1, mouth)]
    if brows:
        marks += [(1, 3, 2, 1, brows), (5, 3, 2, 1, brows)]
    return marks


def body(design):
    """The common body: legs (boots, trousers), torso, head, arms (sleeves, hands)."""
    sleeve = design.get('sleeve', 'coat')
    head_extra = dict(hair=design.get('hair'), hair_rows=design.get('hair_rows', 2),
                      marks=face(brows=design.get('brows')))
    bones = [
        nh.Bone('root', [0, 0, 0]),
        nh.Bone('leg_l', [2, 11, 0], 'root', cubes=[cube(2, 0, 0, 4, 3, 4, 'boots'),
                                                     cube(2, 3, 0, 4, 8, 4, design.get('legs', 'trousers'))]),
        nh.Bone('leg_r', [-2, 11, 0], 'root', cubes=[cube(-2, 0, 0, 4, 3, 4, 'boots'),
                                                      cube(-2, 3, 0, 4, 8, 4, design.get('legs', 'trousers'))]),
        nh.Bone('body', [0, 11, 0], 'root', cubes=[cube(0, 11, 0, 8, 11, 4, 'coat', trim=design.get('trim'),
                                                         marks=design.get('chest', []), spots=design.get('spots'))]
                + design.get('body_extra', [])),
        nh.Bone('head', [0, 22, 0], 'body', cubes=[cube(0, 22, 0, 8, 8, 8, 'skin', **head_extra)]
                + design.get('head_extra', [])),
        nh.Bone('arm_l', [5.5, 21, 0], 'body', cubes=[cube(5.5, 11, 0, 3, 2, 3, 'skin'),
                                                       cube(5.5, 13, 0, 3, 9, 3, sleeve, trim=design.get('cuff'))]),
        nh.Bone('arm_r', [-5.5, 21, 0], 'body', cubes=[cube(-5.5, 11, 0, 3, 2, 3, 'skin'),
                                                        cube(-5.5, 13, 0, 3, 9, 3, sleeve, trim=design.get('cuff'))]),
    ]
    return bones


SKIN = [(232, 190, 160), (198, 150, 112), (150, 104, 74), (240, 206, 180)]
COMMON = dict(eye=(34, 30, 40), mouth=(150, 80, 70), boots=(60, 44, 34), shirt=(226, 220, 204))


def design(skin, **colours):
    palette = dict(COMMON, skin=SKIN[skin])
    palette.update(colours)
    return palette


CITIZENS = {
    # The guild master: a dark coat with a white whistle, grey hair and a beard.
    'guild_master': dict(
        palette=design(0, coat=(44, 44, 58), trousers=(36, 36, 44), hair=(176, 176, 172), whistle=(246, 246, 240),
                       gold=(200, 170, 80)),
        hair='hair', hair_rows=3, brows='hair', trim='gold', cuff='gold',
        chest=[(3, 2, 2, 1, 'gold'), (3, 5, 2, 1, 'gold')],
        body_extra=[cube(0, 16, -2.5, 1, 3, 1, 'whistle')],
        head_extra=[cube(0, 21, -4.5, 6, 3, 1, 'hair')]),
    # The appraiser of the relic market: a purple robe down to the boots and a flat cap.
    'appraiser': dict(
        palette=design(3, coat=(96, 52, 120), trousers=(84, 44, 104), hair=(70, 46, 30), cap=(60, 34, 78),
                       gold=(214, 180, 70)),
        hair='hair', legs='coat', trim='gold', chest=[(3, 1, 2, 8, 'gold')],
        head_extra=[cube(0, 30, 0, 8, 2, 8, 'cap', trim='gold')]),
    # The curator of the museum: a brown coat over a white shirt, round glasses.
    'curator': dict(
        palette=design(1, coat=(110, 76, 48), trousers=(70, 56, 46), hair=(46, 34, 26), glass=(200, 210, 214)),
        hair='hair', brows='hair', chest=[(3, 0, 2, 11, 'shirt')],
        head_extra=[cube(0, 25.5, -4.5, 8, 1, 1, 'glass')]),
    # The smith: bare arms, a leather apron, a short black beard.
    'smith': dict(
        palette=design(2, coat=(120, 104, 92), trousers=(60, 52, 48), hair=(30, 26, 24), leather=(108, 70, 40),
                       soot=(50, 46, 44)),
        hair='hair', hair_rows=1, brows='hair', sleeve='skin', spots='soot',
        body_extra=[cube(0, 6, -2.5, 6, 14, 1, 'leather', trim='soot')],
        head_extra=[cube(0, 21, -4.5, 6, 2, 1, 'hair')]),
    # The innkeeper: white shirt, green apron, red-brown hair.
    'innkeeper': dict(
        palette=design(0, coat=(226, 220, 204), trousers=(70, 60, 50), hair=(150, 70, 40), apron=(60, 120, 64)),
        hair='hair', hair_rows=3, sleeve='coat', cuff='apron',
        body_extra=[cube(0, 7, -2.5, 6, 11, 1, 'apron')]),
    # The matron of the orphanage: a long dark blue dress and a white bonnet.
    'matron': dict(
        palette=design(3, coat=(40, 52, 96), trousers=(40, 52, 96), hair=(110, 80, 56), bonnet=(240, 238, 230),
                       collar=(240, 238, 230)),
        hair='hair', legs='coat', trim='collar', chest=[(1, 0, 6, 1, 'collar')],
        body_extra=[cube(0, 3, 0, 9, 9, 5, 'coat', trim='collar')],
        head_extra=[cube(0, 27, 0.5, 9, 4, 8, 'bonnet')]),
    # The miller: pale clothes dusted with flour, a wide straw hat.
    'miller': dict(
        palette=design(1, coat=(214, 206, 186), trousers=(170, 150, 112), hair=(120, 96, 60), straw=(214, 184, 92),
                       flour=(246, 244, 236), band=(140, 60, 40)),
        hair='hair', spots='flour', cuff='flour',
        head_extra=[cube(0, 30, 0, 12, 1, 12, 'straw'), cube(0, 31, 0, 8, 2, 8, 'straw', trim='band')]),
    # The harbour master: a navy coat with brass buttons, a peaked cap, a red scarf.
    'harbour_master': dict(
        palette=design(2, coat=(30, 40, 80), trousers=(30, 34, 54), hair=(60, 50, 44), scarf=(170, 40, 40),
                       brass=(210, 170, 70), cap=(26, 32, 64)),
        hair='hair', hair_rows=1, brows='hair', trim='brass', chest=[(2, 3, 1, 1, 'brass'), (5, 3, 1, 1, 'brass'),
                                                                     (2, 6, 1, 1, 'brass'), (5, 6, 1, 1, 'brass')],
        body_extra=[cube(0, 20, 0, 9, 2, 5, 'scarf')],
        head_extra=[cube(0, 30, 0, 8, 2, 8, 'cap', trim='brass'), cube(0, 30, -5, 6, 1, 2, 'cap')]),
}


# The inhabitants of the decorative quarters: two looks per quarter (model townsfolk/<quarter>_<n>).
RESIDENTS = {
    # Port: a fisher in oilskin with a knitted cap, a docker with a striped shirt.
    'port_0': dict(
        palette=design(2, coat=(196, 160, 52), trousers=(52, 58, 70), hair=(70, 54, 40), wool=(150, 46, 40)),
        hair='hair', hair_rows=1, brows='hair', trim='trousers',
        head_extra=[cube(0, 30, 0, 8, 2, 8, 'wool')]),
    'port_1': dict(
        palette=design(0, coat=(220, 220, 214), trousers=(44, 54, 84), hair=(40, 30, 24), stripe=(40, 60, 120)),
        hair='hair', brows='hair', sleeve='skin', chest=[(0, 2, 8, 1, 'stripe'), (0, 5, 8, 1, 'stripe'),
                                                          (0, 8, 8, 1, 'stripe')]),
    # Mills: a farmer with a straw hat and a smock, a farm girl with a scarf and a basket apron.
    'mills_0': dict(
        palette=design(1, coat=(130, 150, 96), trousers=(110, 90, 60), hair=(150, 120, 70), straw=(214, 184, 92)),
        hair='hair', spots='trousers',
        head_extra=[cube(0, 30, 0, 11, 1, 11, 'straw'), cube(0, 31, 0, 7, 2, 7, 'straw')]),
    'mills_1': dict(
        palette=design(3, coat=(176, 70, 60), trousers=(176, 70, 60), hair=(200, 160, 90), scarf=(236, 210, 120),
                       apron=(236, 230, 214)),
        hair='hair', hair_rows=3, legs='coat',
        body_extra=[cube(0, 6, -2.5, 6, 10, 1, 'apron')],
        head_extra=[cube(0, 28, 0.5, 9, 3, 8, 'scarf')]),
    # Cliffs: a rope-walker with a coil of rope across the chest, a gardener of hanging pots.
    'cliffs_0': dict(
        palette=design(2, coat=(90, 84, 70), trousers=(64, 60, 52), hair=(30, 26, 22), rope=(186, 160, 110)),
        hair='hair', hair_rows=1, chest=[(1, 1, 1, 1, 'rope'), (2, 2, 1, 1, 'rope'), (3, 3, 1, 1, 'rope'),
                                         (4, 4, 1, 1, 'rope'), (5, 5, 1, 1, 'rope'), (6, 6, 1, 1, 'rope')]),
    'cliffs_1': dict(
        palette=design(0, coat=(70, 120, 110), trousers=(60, 70, 60), hair=(120, 60, 40), leaf=(80, 140, 60)),
        hair='hair', hair_rows=3, brows='hair', cuff='leaf', trim='leaf'),
    # Towers: a bell-ringer in a long grey coat, a scholar in black with a white collar.
    'towers_0': dict(
        palette=design(1, coat=(110, 110, 118), trousers=(110, 110, 118), hair=(200, 200, 196), brass=(210, 170, 70)),
        hair='hair', hair_rows=1, legs='coat', trim='brass', chest=[(3, 2, 2, 2, 'brass')]),
    'towers_1': dict(
        palette=design(3, coat=(36, 34, 40), trousers=(30, 30, 34), hair=(80, 60, 40), collar=(236, 234, 226),
                       glass=(200, 210, 214)),
        hair='hair', brows='hair', chest=[(2, 0, 4, 1, 'collar')],
        head_extra=[cube(0, 25.5, -4.5, 8, 1, 1, 'glass')]),
    # Faubourg: a washerwoman with rolled sleeves and a headscarf, a tinker with a patched coat.
    'faubourg_0': dict(
        palette=design(1, coat=(150, 140, 120), trousers=(150, 140, 120), hair=(70, 50, 36), scarf=(90, 110, 150),
                       apron=(210, 204, 188)),
        hair='hair', legs='coat', sleeve='skin',
        body_extra=[cube(0, 4, -2.5, 6, 12, 1, 'apron')],
        head_extra=[cube(0, 28, 0.5, 9, 3, 8, 'scarf')]),
    'faubourg_1': dict(
        palette=design(2, coat=(96, 74, 56), trousers=(70, 62, 54), hair=(50, 40, 34), patch=(140, 110, 70),
                       soot=(50, 46, 44)),
        hair='hair', hair_rows=1, brows='hair', spots='soot',
        chest=[(1, 6, 2, 2, 'patch'), (5, 2, 2, 2, 'patch')]),
}


# The Seekers of the camp in the inverted forest (model seekers/<role>): explorers of the guild in moss-green and
# brown field clothes, goggles pushed up, brass and leather.
SEEKERS = {
    # The chief: a long dark green coat, a moon whistle, a grey beard, goggles on the brow.
    'chief': dict(
        palette=design(1, coat=(46, 70, 44), trousers=(52, 46, 38), hair=(150, 148, 140), whistle=(214, 214, 236),
                       brass=(200, 160, 70), goggle=(120, 180, 190)),
        hair='hair', hair_rows=2, brows='hair', legs='coat', trim='brass', cuff='brass',
        body_extra=[cube(0, 16, -2.5, 1, 3, 1, 'whistle')],
        head_extra=[cube(0, 21, -4.5, 6, 3, 1, 'hair'), cube(0, 27, -4.5, 8, 1, 1, 'goggle')]),
    # The doctor: a white coat over green, a red band on the arm, round glasses.
    'doctor': dict(
        palette=design(3, coat=(232, 230, 220), trousers=(70, 90, 64), hair=(60, 40, 30), red=(170, 40, 40),
                       glass=(200, 210, 214)),
        hair='hair', hair_rows=3, cuff='red', chest=[(3, 0, 2, 11, 'trousers')],
        head_extra=[cube(0, 25.5, -4.5, 8, 1, 1, 'glass')]),
    # The quartermaster: a heavy brown jacket, straps of leather, a cap.
    'quartermaster': dict(
        palette=design(2, coat=(110, 80, 50), trousers=(70, 60, 48), hair=(40, 30, 24), strap=(70, 44, 26),
                       cap=(80, 90, 60)),
        hair='hair', hair_rows=1, brows='hair',
        chest=[(1, 0, 1, 11, 'strap'), (6, 0, 1, 11, 'strap')],
        head_extra=[cube(0, 30, 0, 8, 2, 8, 'cap'), cube(0, 30, -5, 6, 1, 2, 'cap')]),
    # The artisan: bare arms, a leather apron with copper tools, a scarf on the head.
    'artisan': dict(
        palette=design(0, coat=(140, 110, 80), trousers=(64, 56, 48), hair=(120, 70, 40), leather=(100, 66, 38),
                       copper=(200, 110, 70), scarf=(70, 100, 60)),
        hair='hair', sleeve='skin', spots='copper',
        body_extra=[cube(0, 6, -2.5, 6, 14, 1, 'leather', trim='copper')],
        head_extra=[cube(0, 28, 0.5, 9, 3, 8, 'scarf')]),
    # The cartographer: a blue-grey coat with many pockets, ink on the cuffs, a feather in the hat.
    'cartographer': dict(
        palette=design(3, coat=(80, 96, 110), trousers=(60, 60, 64), hair=(170, 130, 70), ink=(30, 30, 60),
                       hat=(60, 50, 40), feather=(230, 230, 220)),
        hair='hair', hair_rows=3, cuff='ink', chest=[(1, 3, 2, 2, 'ink'), (5, 3, 2, 2, 'ink'), (1, 7, 2, 2, 'ink'),
                                                     (5, 7, 2, 2, 'ink')],
        head_extra=[cube(0, 30, 0, 10, 1, 10, 'hat'), cube(0, 31, 0, 7, 2, 7, 'hat'), cube(3, 32, 2, 1, 4, 1, 'feather')]),
    # The cook: a cream smock, a green apron, a round cap.
    'cook': dict(
        palette=design(2, coat=(222, 212, 186), trousers=(80, 70, 56), hair=(30, 24, 20), apron=(80, 110, 60),
                       cap=(236, 232, 222)),
        hair='hair', hair_rows=1, sleeve='coat', spots='apron',
        body_extra=[cube(0, 6, -2.5, 6, 12, 1, 'apron')],
        head_extra=[cube(0, 30, 0, 8, 3, 8, 'cap')]),
    # The two lookouts: hooded capes of moss, a spyglass at the belt.
    'lookout_east': dict(
        palette=design(1, coat=(70, 100, 50), trousers=(56, 50, 40), hair=(90, 60, 40), brass=(200, 160, 70)),
        hair='hair', legs='coat', trim='trousers', chest=[(6, 7, 1, 3, 'brass')],
        head_extra=[cube(0, 26, 0.5, 9, 6, 8, 'coat')]),
    'lookout_west': dict(
        palette=design(0, coat=(96, 80, 110), trousers=(56, 50, 40), hair=(200, 170, 110), brass=(200, 160, 70)),
        hair='hair', hair_rows=3, legs='coat', trim='trousers', chest=[(1, 7, 1, 3, 'brass')],
        head_extra=[cube(0, 26, 0.5, 9, 6, 8, 'coat')]),
    # The ferryman of the lift: oilskin and boots, a coil of rope across the chest.
    'ferryman': dict(
        palette=design(2, coat=(60, 90, 110), trousers=(50, 50, 56), hair=(30, 26, 22), rope=(186, 160, 110)),
        hair='hair', hair_rows=1, brows='hair',
        chest=[(1, 1, 1, 1, 'rope'), (2, 2, 1, 1, 'rope'), (3, 3, 1, 1, 'rope'), (4, 4, 1, 1, 'rope'),
               (5, 5, 1, 1, 'rope'), (6, 6, 1, 1, 'rope')]),
    # The apprentice: a red whistle, a short green jacket, unruly hair.
    'apprentice': dict(
        palette=design(3, coat=(90, 130, 70), trousers=(80, 64, 50), hair=(150, 80, 40), whistle=(200, 50, 40)),
        hair='hair', hair_rows=3, brows='hair', cuff='trousers',
        body_extra=[cube(0, 16, -2.5, 1, 3, 1, 'whistle')],
        head_extra=[cube(0, 30, 0, 9, 2, 9, 'hair')]),
}


def paint(img, c, palette, rng):
    px = img.load()
    w, h, d = (max(1, int(round(s))) for s in c.size)
    u, v = c.uv
    base = palette[c.paint]

    def put(x, y, colour, f):
        px[x, y] = tuple(max(0, min(255, int(k * f))) for k in colour) + (255,)

    faces = {
        'top': (u + d, v, w, d, 1.08),
        'bottom': (u + d + w, v, w, d, 0.72),
        'east': (u, v + d, d, h, 0.86),
        'north': (u + d, v + d, w, h, 1.0),
        'west': (u + d + w, v + d, d, h, 0.86),
        'south': (u + 2 * d + w, v + d, w, h, 0.92),
    }
    for name, (fx, fy, fw, fh, light) in faces.items():
        side = name not in ('top', 'bottom')
        for j in range(fh):
            for i in range(fw):
                colour = base
                if c.hair and (name == 'top' or name == 'south' and j < fh - 1
                               or name in ('east', 'west') and j < c.hair_rows + 1
                               or name == 'north' and j < c.hair_rows - 1):
                    colour = palette[c.hair]
                elif c.trim and side and j == fh - 1 and fh > 2:
                    colour = palette[c.trim]
                elif c.spots and rng.random() < 0.07:
                    colour = palette[c.spots]
                grad = 1.0 - 0.15 * (j / max(1, fh - 1)) if side else 1.0
                put(fx + i, fy + j, colour, light * rng.uniform(0.93, 1.05) * grad)
    fx, fy, _, _, _ = faces['north']
    for (mx, my, mw, mh, key) in c.marks:
        for j in range(mh):
            for i in range(mw):
                put(fx + mx + i, fy + my + j, palette[key], 1.0)


def write(folder, name, spec):
    bones = body(spec)
    cubes = [c for b in bones for c in b.cubes]
    nh.pack(cubes)
    img = Image.new('RGBA', (TEX, TEX), (0, 0, 0, 0))
    rng = random.Random(name)
    for c in cubes:
        paint(img, c, spec['palette'], rng)
    os.makedirs(f'{ASSETS}/textures/entity/{folder}', exist_ok=True)
    img.save(f'{ASSETS}/textures/entity/{folder}/{name}.png')
    nh.write_json(f'{ASSETS}/geckolib/models/entity/{folder}/{name}.geo.json', nh.geometry(f'{folder}_{name}', bones))
    nh.write_json(f'{ASSETS}/geckolib/animations/entity/{folder}/{name}.animation.json', nh.animations(name, bones))
    print(folder, name, len(bones), 'bones', len(cubes), 'cubes')


def main():
    for name, spec in CITIZENS.items():
        write('orth', name, spec)
    for name, spec in RESIDENTS.items():
        write('townsfolk', name, spec)
    for name, spec in SEEKERS.items():
        write('seekers', name, spec)


if __name__ == '__main__':
    main()
