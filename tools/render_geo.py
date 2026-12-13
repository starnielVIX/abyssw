"""Renders a GeckoLib box model (geo.json + texture) to a PNG, offline, to compare designs without the game
(python3 tools/render_geo.py <model.geo.json> <texture.png> <out.png> [yaw pitch] ...).

Orthographic view, painter's algorithm over the texels of every visible face, rest pose. The front of a model
is its north face (-Z); a positive bone X rotation tips the front down (as in tools/creatures.py).
"""
import json
import math
import sys

from PIL import Image, ImageDraw


def rot_x(p, a):
    x, y, z = p
    c, s = math.cos(a), math.sin(a)
    return x, y * c - z * s, y * s + z * c


def rot_y(p, a):
    x, y, z = p
    c, s = math.cos(a), math.sin(a)
    return x * c + z * s, y, -x * s + z * c


def rot_z(p, a):
    x, y, z = p
    c, s = math.cos(a), math.sin(a)
    return x * c - y * s, x * s + y * c, z


def bone_transform(bones, name):
    """The chain of (pivot, rotation) from the bone up to the root."""
    chain = []
    while name:
        b = bones[name]
        chain.append((b['pivot'], b.get('rotation') or [0, 0, 0]))
        name = b.get('parent')
    return chain


def apply(chain, p):
    for pivot, (rx, ry, rz) in chain:
        q = (p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2])
        q = rot_x(q, -math.radians(rx))
        q = rot_y(q, math.radians(ry))
        q = rot_z(q, math.radians(rz))
        p = (q[0] + pivot[0], q[1] + pivot[1], q[2] + pivot[2])
    return p


def faces(origin, size, uv):
    """(texture rectangle, top-left, top-right, bottom-left corners, outward normal) of the six faces, in the box-UV
    layout of vanilla ModelPart (which GeckoLib follows): every face reads unmirrored from outside, side faces upright,
    the top seen from above with the front (-Z) at the bottom. +X is the creature's left."""
    x0, y0, z0 = origin
    w, h, d = size
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    W, H, D = (max(1, int(round(s))) for s in size)
    u, v = uv
    return [
        ((u + D, v, W, D), (x0, y1, z1), (x1, y1, z1), (x0, y1, z0), (0, 1, 0)),
        ((u + D + W, v, W, D), (x0, y0, z1), (x1, y0, z1), (x0, y0, z0), (0, -1, 0)),
        ((u, v + D, D, H), (x0, y1, z1), (x0, y1, z0), (x0, y0, z1), (-1, 0, 0)),
        ((u + D, v + D, W, H), (x0, y1, z0), (x1, y1, z0), (x0, y0, z0), (0, 0, -1)),
        ((u + D + W, v + D, D, H), (x1, y1, z0), (x1, y1, z1), (x1, y0, z0), (1, 0, 0)),
        ((u + 2 * D + W, v + D, W, H), (x1, y1, z1), (x0, y1, z1), (x1, y0, z1), (0, 0, 1)),
    ]


def render(geo_path, tex_path, yaw=35, pitch=25, size=512, background=(34, 36, 44, 255)):
    geo = json.load(open(geo_path))['minecraft:geometry'][0]
    tex = Image.open(tex_path).convert('RGBA')
    px = tex.load()
    bones = {b['name']: b for b in geo['bones']}
    ya, pa = math.radians(yaw), math.radians(pitch)

    def view(p):
        q = rot_y(p, ya)
        q = rot_x(q, -pa)
        return q

    quads = []
    for b in geo['bones']:
        chain = bone_transform(bones, b['name'])
        for cube in b.get('cubes', []):
            for (fu, fv, fw, fh), tl, tr, bl, normal in faces(cube['origin'], cube['size'], cube['uv']):
                a, bb, c = (view(apply(chain, p)) for p in (tl, tr, bl))
                # Outward normal in view space from the corners (robust to bone rotations).
                e1 = [bb[i] - a[i] for i in range(3)]
                e2 = [c[i] - a[i] for i in range(3)]
                n = (e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0])
                # The camera stands at -Z of view space: a face is visible when its outward normal points to it.
                if n[2] >= 0:
                    continue
                for j in range(fh):
                    for i in range(fw):
                        col = px[fu + i, fv + j]
                        if col[3] == 0:
                            continue

                        def at(s, t):
                            return tuple(a[k] + e1[k] * s + e2[k] * t for k in range(3))
                        s0, s1, t0, t1 = i / fw, (i + 1) / fw, j / fh, (j + 1) / fh
                        pts = [at(s0, t0), at(s1, t0), at(s1, t1), at(s0, t1)]
                        depth = sum(p[2] for p in pts) / 4
                        quads.append((depth, pts, col, normal))
    if not quads:
        raise ValueError('nothing visible')
    xs = [p[0] for q in quads for p in q[1]]
    ys = [p[1] for q in quads for p in q[1]]
    span = max(max(xs) - min(xs), max(ys) - min(ys))
    scale = size * 0.86 / span
    cx, cy = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
    img = Image.new('RGBA', (size, size), background)
    draw = ImageDraw.Draw(img)
    shade = {(0, 1, 0): 1.0, (0, -1, 0): 0.55, (1, 0, 0): 0.8, (-1, 0, 0): 0.8, (0, 0, -1): 0.92, (0, 0, 1): 0.92}
    for depth, pts, col, normal in sorted(quads, key=lambda q: -q[0]):
        f = shade[normal]
        c = tuple(int(col[k] * f) for k in range(3)) + (255,)
        poly = [(size / 2 + (p[0] - cx) * scale, size / 2 - (p[1] - cy) * scale) for p in pts]
        draw.polygon(poly, fill=c, outline=c)
    return img


def main():
    geo, tex, out = sys.argv[1:4]
    angles = [float(a) for a in sys.argv[4:]] or [35, 25]
    views = [render(geo, tex, angles[k], angles[k + 1]) for k in range(0, len(angles), 2)]
    sheet = Image.new('RGBA', (512 * len(views), 512))
    for k, v in enumerate(views):
        sheet.paste(v, (512 * k, 0))
    sheet.save(out)


if __name__ == '__main__':
    main()
