"""Draws the item, egg and block textures of the mod with PixelLab (https://www.pixellab.ai), an AI for pixel art.

Run from the repository root:
    python3 tools/pixellab.py sheet   # one sheet of 64 item icons, 16x16 (about 10 generations)
    python3 tools/pixellab.py frames  # downloads the candidates of that sheet again (free)
    python3 tools/pixellab.py sheet2  # second sheet (layer 1 rebuild): small relics, relic probe, rappel rope
    python3 tools/pixellab.py frames2 # downloads the candidates of the second sheet again (free)
    python3 tools/pixellab.py sheet3  # third sheet (layer 2 rebuild): the six relics of the forest
    python3 tools/pixellab.py frames3 # downloads the candidates of the third sheet again (free)
    python3 tools/pixellab.py pixen3 <names>  # one Pixen picture per relic of the forest (1 generation each)
    python3 tools/pixellab.py tiles   # block textures, one 32x32 surface each (1 generation each)
    python3 tools/pixellab.py apply   # writes the chosen pictures into the textures of the mod (free)

The API token is never in this file: requests go out without one and the network of the build machine adds it
(or set PIXELLAB_TOKEN to send it yourself). What PixelLab drew is kept in tools/pixellab/ so `apply` can be run
again without spending anything; tools/pixellab/choices.json says which candidate became which texture.
"""
import base64
import io
import json
import os
import sys
import time
import urllib.request

from PIL import Image

API = 'https://api.pixellab.ai/v2'
ASSETS = 'src/main/resources/assets/abysse'
RAW = 'tools/pixellab'

# What each item looks like (one icon each, two candidates per item on the sheet).
ITEMS = {
    'aubade_mirror': 'small round hand mirror, silver frame and handle, glass glowing pink and gold like dawn',
    'red_whistle': 'small slender red whistle hanging on a short cord',
    'blue_whistle': 'small slender blue whistle hanging on a short cord',
    'moon_whistle': 'small slender ivory whistle with a crescent moon mark, on a short cord',
    'black_whistle': 'small slender black iron whistle hanging on a short cord',
    'white_whistle': 'small slender pure white whistle glowing faintly, on a short cord',
    'blaze_reap': 'heavy pickaxe with a red-hot glowing orange head and a dark wooden handle',
    'bone_needle': 'long thin pale bone needle with a red thread',
    'curse_warding_box': 'small wooden box with brass corners and a purple charm on the lid',
    'deepwater_scale': 'large shimmering teal fish scale',
    'depth_meter': 'brass pocket gauge with a round dial and a red needle',
    'dewdrop_crystal': 'blue teardrop shaped crystal',
    'echo_stone': 'round dark teal stone with glowing concentric rings',
    'ever_full_flask': 'round glass flask full of blue water with a cork',
    'explorer_notebook': 'brown leather notebook closed with a strap',
    'featherstone': 'flat grey stone with a white feather pattern',
    'grappling_hook': 'iron grappling hook with three prongs and a coiled rope',
    'headlamp': 'leather head strap with a round glowing yellow lamp',
    'ice_pick': 'climbing ice pick with an iron head and a wooden handle',
    'pressure_pearl': 'white pearl with a blue band around it',
    'silent_sandals': 'pair of soft grey cloth sandals',
    'star_compass': 'round dark blue compass face with a gold rim and tiny stars, no needle',
    'sun_sphere': 'glowing golden orb like a small sun',
    'thousand_men_pins': 'three long silver pins with red heads',
    'unheard_bell': 'small dark bronze bell with a crack',
    'ward_lantern': 'small iron lantern with violet glowing glass',
    'eternal_flower': 'small white flower with a pale blue centre on a thin green stem',
    'silk': 'tangle of white spider silk strands',
    'egg': 'plain white egg with grey speckles',
}
# Extra candidates for the pictures that matter most (fills the sheet to 64).
EXTRA = ['egg', 'egg', 'star_compass', 'curse_warding_box', 'ward_lantern', 'depth_meter']

# Second sheet (layer 1 rebuild, 2026-12-17): four candidates per item; choices.json "items2" picks them.
ITEMS2 = {
    'warm_stone': 'smooth grey pebble with a faint warm orange glow in its cracks',
    'echo_shell': 'pale cream spiral sea shell with a pink inside',
    'weighted_feather': 'grey feather made of dark stone, heavy looking',
    'mist_pearl': 'cloudy white pearl with swirling grey mist inside',
    'muffled_bell': 'small bronze hand bell without a clapper',
    'ancient_coin': 'worn pale silver coin with a faded symbol',
    'relic_probe': 'brass dowsing rod with a wooden grip and a small round dial with a red needle at the tip',
    'rappel_rope': 'coil of brown climbing rope with a loose end',
}

# Third sheet (layer 2 rebuild, 2026-12-30): the six relics of the forest, four candidates each ("items3").
ITEMS3 = {
    'whisper_leaf': 'dry curled golden brown leaf with pale glowing veins',
    'sap_amber': 'drop of orange amber with a tiny glowing green insect inside',
    'root_ring': 'ring made of a twisted dark petrified root',
    'hollow_flute': 'short pale wooden flute without finger holes, carved with spirals',
    'dusk_compass': 'small round brass compass with a violet glass face and a needle pointing down',
    'canopy_seed': 'large green seed shaped like a folded leaf, with a mossy tuft',
}


# Block textures: full 16x16 tiles, seen on every face of the block.
TILES = {
    'rotten_planks': 'flat floor seen straight from above: rotten dark wooden planks laid horizontally edge to edge, '
                     'moss in the cracks, small holes',
    'bouncy_cap': 'flat surface seen straight from above: pink rubbery mushroom cap flesh with round white spots '
                  'scattered all over',
    'fragile_cap': 'flat surface seen straight from above: pale beige brittle dry mushroom cap flesh covered in thin '
                   'dark cracks',
    'steam_vent': 'flat ground seen straight from above: dark grey volcanic rock with thin glowing orange cracks running '
                  'across it',
}


def request(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(API + path, data=data, method=method)
    req.add_header('Content-Type', 'application/json')
    token = os.environ.get('PIXELLAB_TOKEN')
    if token:
        req.add_header('Authorization', f'Bearer {token}')
    with urllib.request.urlopen(req, timeout=300) as res:
        return json.loads(res.read())


def download(url):
    # The file host turns away the default Python user agent.
    with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'abysse-tools'}), timeout=120) as res:
        return Image.open(io.BytesIO(res.read())).convert('RGBA')


def decode(image):
    data = image['base64'].split(',', 1)[-1]
    return Image.open(io.BytesIO(base64.b64decode(data))).convert('RGBA')


def sheet(folder='sheet', items=None, per_item=2, extra=None):
    items = ITEMS if items is None else items
    extra = EXTRA if extra is None else extra
    order = [name for name in items for _ in range(per_item)] + extra
    descriptions = [f'item icon, {items[name]}' for name in order]
    job = request('POST', '/create-1-direction-object', {
        'description': 'item icons of an explorer in a fantasy adventure game, readable at 16 pixels',
        'size': 16,
        'view': 'sidescroller',
        'item_descriptions': descriptions,
    })
    print('queued', job.get('object_id'), job.get('n_frames'), 'frames, usage', job.get('usage'))
    os.makedirs(f'{RAW}/{folder}', exist_ok=True)
    with open(f'{RAW}/{folder}/order.json', 'w') as f:
        json.dump({'object_id': job['object_id'], 'order': order}, f, indent=1)
    frames(folder)


def frames(folder='sheet'):
    """Waits for the sheet and downloads its candidates (free: can be run again if a download failed)."""
    with open(f'{RAW}/{folder}/order.json') as f:
        object_id = json.load(f)['object_id']
    detail = {}
    for _ in range(120):
        detail = request('GET', f'/objects/{object_id}')
        if detail.get('status') in ('review', 'completed', 'failed'):
            break
        time.sleep(10)
    if detail.get('status') == 'failed' or not detail.get('frame_urls'):
        raise SystemExit(f"no frames: {detail.get('status')}")
    for i, url in enumerate(detail['frame_urls']):
        download(url).save(f'{RAW}/{folder}/{i:02d}.png')
    print('saved', len(detail['frame_urls']), 'frames of object', object_id)


def pixen(folder, items, names):
    """One Pixen picture per item at 16x16 (1 generation each): cheaper than a sheet when few generations are left."""
    os.makedirs(f'{RAW}/{folder}', exist_ok=True)
    for name in names:
        res = request('POST', '/create-image-pixen', {
            'description': f'item icon of an explorer in a fantasy adventure game, {items[name]}, centered, readable at 16 pixels',
            'image_size': {'width': 16, 'height': 16}, 'no_background': True, 'view': 'side', 'outline': 'single color black outline',
            'detail': 'medium detail'})
        decode(res['image']).save(f'{RAW}/{folder}/{name}.png')
        print('drew', name)


def tiles():
    """Block textures: Pixen draws a 32x32 surface filling the frame (1 generation each); `apply` cuts the 16x16 window
    that tiles best. (Tiles Pro needs a paid tier, and Pixen at 16x16 draws an object, not a surface.)"""
    os.makedirs(f'{RAW}/tiles', exist_ok=True)
    for name, description in TILES.items():
        res = request('POST', '/create-image-pixen', {
            'description': f'{description}. It fills the entire image to every edge, no border, no frame, no object, '
                           'a repeating texture',
            'image_size': {'width': 32, 'height': 32}, 'no_background': False, 'view': 'high top-down',
            'outline': 'lineless', 'detail': 'medium detail'})
        decode(res['image']).save(f'{RAW}/tiles/{name}.png')
        print(name, res.get('usage'))


def seamless(image):
    """The 16x16 window of a 32x32 drawing whose opposite edges match best (so the block tiles without a seam).

    When Pixen drew a lump on a background instead of a surface, only windows inside the lump count (no background,
    no outline)."""
    px = image.load()
    corner = px[0, 0]
    lump = corner[3] < 255 or min(corner[:3]) > 240

    def background(x, y):
        r, g, b, a = px[x, y]
        return a < 255 or min(r, g, b) > 240

    def solid(x, y):
        # Inside the lump: neither background nor its outer outline (cracks drawn inside are kept).
        return not lump or not any(background(x + dx, y + dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                                   if 0 <= x + dx < image.width and 0 <= y + dy < image.height)

    def gap(c1, c2):
        return sum(abs(a - b) for a, b in zip(px[c1], px[c2]))

    best = None
    for oy in range(image.height - 15):
        for ox in range(image.width - 15):
            if not all(solid(ox + x, oy + y) for y in range(16) for x in range(16)):
                continue
            score = sum(gap((ox + 15, oy + i), (ox, oy + i)) + gap((ox + i, oy + 15), (ox + i, oy)) for i in range(16))
            if best is None or score < best[0]:
                best = (score, ox, oy)
    if best is None:
        raise SystemExit('no solid 16x16 window')
    return image.crop((best[1], best[2], best[1] + 16, best[2] + 16))


def hue(image, degrees, only=lambda h: True):
    """Turns the hue of the coloured pixels (whose hue passes `only`) by some degrees."""
    import colorsys
    out = image.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            h, l, sat = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            if a and sat > 0.2 and only(h * 360):
                r, g, b = colorsys.hls_to_rgb((h + degrees / 360) % 1, l, sat)
                px[x, y] = (int(r * 255), int(g * 255), int(b * 255), a)
    return out


def lighten(image, factor):
    out = image.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = tuple(min(255, int(c * factor)) for c in (r, g, b)) + (a,)
    return out


# Touches after the choice: the lantern glass is violet in the mod, the silk must show against the sky.
FIXES = {
    'ward_lantern': lambda image: hue(image, 60, lambda h: 180 <= h <= 260),
    'silk': lambda image: lighten(image, 1.9),
}


def apply():
    with open(f'{RAW}/choices.json') as f:
        choices = json.load(f)
    for name, frame in choices['items'].items():
        image = Image.open(f'{RAW}/sheet/{frame:02d}.png').convert('RGBA')
        image = FIXES.get(name, lambda i: i)(image)
        if name == 'egg':
            eggs(image)
        elif name == 'star_compass':
            compass(image)
        else:
            folder = 'block' if name in ('eternal_flower', 'silk') else 'item'
            image.save(f'{ASSETS}/textures/{folder}/{name}.png')
    for name, frame in choices.get('items2', {}).items():
        Image.open(f'{RAW}/sheet2/{frame:02d}.png').convert('RGBA').save(f'{ASSETS}/textures/item/{name}.png')
    for name in choices.get('pixen3', []):
        Image.open(f'{RAW}/pixen3/{name}.png').convert('RGBA').save(f'{ASSETS}/textures/item/{name}.png')
    for name, frame in choices.get('items3', {}).items():
        Image.open(f'{RAW}/sheet3/{frame:02d}.png').convert('RGBA').save(f'{ASSETS}/textures/item/{name}.png')
    for name in TILES:
        seamless(Image.open(f'{RAW}/tiles/{name}.png').convert('RGBA')).save(f'{ASSETS}/textures/block/{name}.png')


def compass(face):
    """The 16 frames of the star compass: the drawn face, and a needle turned a sixteenth of a turn per frame
    (frame 0 points up, then clockwise, as the range_dispatch of the item model expects)."""
    import math
    face = face.copy()
    px = face.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a and r > 120 and g < 70 and b < 70:  # the needle PixelLab drew: painted over with the dial
                px[x, y] = (1, 16, 73, 255)
    for n in range(16):
        img = face.copy()
        dial = img.load()
        angle = 2 * math.pi * n / 16
        for step, colour in [(s, (246, 228, 90, 255)) for s in range(1, 6)] + [(-s, (190, 36, 37, 255)) for s in range(1, 4)]:
            x = int(math.floor(8 + math.sin(angle) * step))
            y = int(math.floor(8 - math.cos(angle) * step))
            if dial[x, y][3]:
                dial[x, y] = colour
        dial[8, 8] = (255, 255, 255, 255)
        img.save(f'{ASSETS}/textures/item/star_compass_{n:02d}.png')


def eggs(drawn):
    """One egg per mob: the shape and light of the egg PixelLab drew, in the two colours of the mob's texture
    (tools/eggs.py), with its marks: spots for creatures, a crooked band for dwellers, a straight band for citizens."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import eggs as plain  # noqa: E402

    src = drawn.load()

    def lum(c):
        return (c[0] * 299 + c[1] * 587 + c[2] * 114) / 255000

    filled = [(x, y) for y in range(16) for x in range(16) if src[x, y][3]]
    shell = max(lum(src[p]) for p in filled)
    rows = [y for _, y in filled]
    top, bottom = min(rows), max(rows)

    def edge(x, y):
        return any(not (0 <= x + dx < 16 and 0 <= y + dy < 16) or src[x + dx, y + dy][3] == 0
                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))

    def paint(name, texture, kind, seed):
        base, marks = plain.palette(texture)
        out = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        dst = out.load()
        for x, y in filled:
            light = lum(src[x, y]) / shell
            # Marks drawn on the egg's own 14 rows, whatever its height in the drawing.
            row = 1 + round((y - top) * 13 / max(1, bottom - top))
            speckle = light < 0.62 and not edge(x, y)
            colour = marks if speckle or plain.mark(kind, x, row, seed) else base
            dst[x, y] = plain.shade(colour, 0.45 if edge(x, y) else max(0.55, min(1.3, 0.3 + light)))
        out.save(f'{ASSETS}/textures/item/{name}_spawn_egg.png')

    for i, name in enumerate(plain.CREATURES):
        paint(name, f'{ASSETS}/textures/entity/creature/{name}.png', 'spots', i)
    for i, name in enumerate(plain.NAREHATES):
        paint(f'narehate_{name}', f'{ASSETS}/textures/entity/narehate/{name}.png', 'crooked', i)
    for i, name in enumerate(plain.CITIZENS):
        paint(f'orth_{name}', f'{ASSETS}/textures/entity/orth/{name}.png', 'band', i)
    for i, name in enumerate(plain.SEEKERS):
        paint(f'seekers_{name}', f'{ASSETS}/textures/entity/seekers/{name}.png', 'band', i + 20)


if __name__ == '__main__':
    {'sheet': sheet, 'frames': frames, 'tiles': tiles, 'apply': apply,
     'sheet2': lambda: sheet('sheet2', ITEMS2, 4, []), 'frames2': lambda: frames('sheet2'),
     'pixen3': lambda: pixen('pixen3', ITEMS3, sys.argv[2:]),
     'sheet3': lambda: sheet('sheet3', ITEMS3, int(sys.argv[2]) if len(sys.argv) > 2 else 4, []), 'frames3': lambda: frames('sheet3')}[sys.argv[1]]()
