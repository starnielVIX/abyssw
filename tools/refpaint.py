"""Paints the faces of box-model cubes from reference pictures (pixel-art sprites drawn by PixelLab and kept in
tools/pixellab/creatures/<creature>/), instead of the flat palette painting of narehates.py.

A cube carries `ref`: {face: spec}, face in top, bottom, right, front, left, back ('*' for the others), as the
renderer shows them (see render_geo.faces: every face reads unmirrored from outside, side faces upright, top and
bottom with the front at the bottom; +X is the creature's left). A spec is (picture, (x0, y0, x1, y1), flags):
the rectangle is cut out of the picture, turned by the flags, shrunk to the face (each face pixel takes the commonest
colour of its block of picture pixels, so the drawn palette is kept), and written to the box-UV layout.
Flags: h = mirror left-right, v = mirror top-bottom, r = quarter turn clockwise, R = half turn, d = darker
(undersides), o = opaque (holes filled). A spec of None leaves the face transparent (thin planes: cut-out edges).
`marks` on a cube: [(face, x, y, colour)] single pixels drawn over (eyes).
`shear` in a spec: (x origin, slope) straightens a slanted part of a picture first (column y shift).
"""
from collections import Counter

from PIL import Image


class Refs:
    def __init__(self, folder):
        self.folder = folder
        self.cache = {}

    def get(self, name):
        if name not in self.cache:
            self.cache[name] = Image.open(f'{self.folder}/{name}.png').convert('RGBA')
        return self.cache[name]


def sheared(img, x0, slope):
    """Shifts every column up by (x - x0) * slope pixels, so a part slanting down to the right comes out level."""
    out = Image.new('RGBA', img.size, (0, 0, 0, 0))
    src, dst = img.load(), out.load()
    for x in range(img.width):
        dy = round((x - x0) * slope)
        for y in range(img.height):
            sy = y + dy
            if 0 <= sy < img.height:
                dst[x, y] = src[x, sy]
    return out


def shrink(img, w, h, opaque=False):
    """Each target pixel takes the commonest opaque colour of its block (pixel art keeps its palette); it is
    transparent when less than half of the block is opaque, unless opaque."""
    src = img.load()
    out = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    dst = out.load()
    sw, sh = img.size
    fill = Counter(src[x, y][:3] for x in range(sw) for y in range(sh) if src[x, y][3] > 127).most_common(1)
    fill = fill[0][0] if fill else (0, 0, 0)
    for j in range(h):
        for i in range(w):
            xa, xb = i * sw // w, max(i * sw // w + 1, (i + 1) * sw // w)
            ya, yb = j * sh // h, max(j * sh // h + 1, (j + 1) * sh // h)
            block = [src[x, y] for x in range(xa, xb) for y in range(ya, yb)]
            solid = [p[:3] for p in block if p[3] > 127]
            # Outline pixels (near black) only win when the block is mostly outline.
            light = [c for c in solid if sum(c) > 90]
            pick = light if len(light) * 3 >= len(solid) else solid
            if len(solid) * 2 >= len(block):
                dst[i, j] = Counter(pick).most_common(1)[0][0] + (255,)
            elif opaque:
                dst[i, j] = (Counter(pick).most_common(1)[0][0] if pick else fill) + (255,)
    return out


def picture(refs, spec, w, h):
    name, box, flags = spec[0], spec[1], spec[2] if len(spec) > 2 else ''
    img = refs.get(name)
    if len(spec) > 3:
        img = sheared(img, *spec[3])
    img = img.crop(box)
    if 'h' in flags:
        img = img.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    if 'v' in flags:
        img = img.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
    if 'r' in flags:
        img = img.transpose(Image.Transpose.ROTATE_270)
    if 'R' in flags:
        img = img.transpose(Image.Transpose.ROTATE_180)
    out = shrink(img, w, h, 'o' in flags)
    if 'd' in flags:
        px = out.load()
        for j in range(h):
            for i in range(w):
                r, g, b, a = px[i, j]
                px[i, j] = (int(r * 0.72), int(g * 0.72), int(b * 0.75), a)
    return out


def face_rects(cube):
    """Texture rectangles of the faces in the box-UV layout (same as render_geo.faces)."""
    w, h, d = (max(1, int(round(s))) for s in cube.size)
    u, v = cube.uv
    return {
        'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d),
        'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
        'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h),
    }


def paint(img, cube, refs):
    rects = face_rects(cube)
    for face, (fx, fy, fw, fh) in rects.items():
        spec = cube.ref.get(face, cube.ref.get('*'))
        if spec is None:
            continue
        img.paste(picture(refs, spec, fw, fh), (fx, fy))
    px = img.load()
    for face, x, y, colour in getattr(cube, 'marks', ()):
        fx, fy, fw, fh = rects[face]
        px[fx + x, fy + y] = colour + (255,)


def ref(cube, marks=(), **faces):
    """Gives a cube its reference painting (faces as keyword arguments, star= for the others)."""
    if 'star' in faces:
        faces['*'] = faces.pop('star')
    cube.ref = faces
    cube.marks = list(marks)
    return cube
