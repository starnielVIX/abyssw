"""Draws the six curiosities of the Great Fault (layer 3, original, by script, 16x16): still hourglass, bone key, vein
shard, spiral shell, pale plume, fault lens. Writes them straight into the textures of the mod."""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from relics4 import blank, blob, shade  # noqa: E402

OUT = "src/main/resources/assets/abysse/textures/item/"


def put(img, x, y, colour):
    if 0 <= x < 16 and 0 <= y < 16:
        img.putpixel((x, y), colour if len(colour) == 4 else colour + (255,))


def outline(img, colour=(40, 28, 22)):
    """A dark rim round every drawn pixel (where a transparent pixel touches a drawn one)."""
    drawn = {(x, y) for y in range(16) for x in range(16) if img.getpixel((x, y))[3] > 0}
    for x, y in [(x, y) for y in range(16) for x in range(16)]:
        if (x, y) in drawn:
            continue
        if any((x + dx, y + dy) in drawn for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            put(img, x, y, colour)


def still_hourglass():
    img = blank()
    wood = (110, 72, 40)
    for x in range(4, 12):
        put(img, x, 2, shade(wood, 1.1))
        put(img, x, 13, shade(wood, 0.8))
    for y in range(3, 13):
        half = abs(y - 7.5)
        w = 0.6 + half * 0.55
        for x in range(16):
            if abs(x + 0.5 - 8) <= w:
                glass = (200, 220, 225, 255)
                put(img, x, y, shade(glass[:3], 0.95 + 0.1 * (x < 8)))
        # The sand: held in the middle, a little heap at the top half only.
        for x in range(16):
            if abs(x + 0.5 - 8) <= w - 0.6 and 5 <= y <= 7:
                put(img, x, y, shade((214, 170, 96), 1.0 - 0.05 * (y - 5)))
    put(img, 7, 8, (214, 170, 96))
    put(img, 8, 8, (214, 170, 96))
    for y in range(3, 13):
        put(img, 3, y, shade(wood, 0.9))
        put(img, 12, y, shade(wood, 0.7))
    outline(img)
    return img


def bone_key():
    img = blank()
    bone = (226, 214, 188)
    blob(img, 5.0, 5.0, 3.2, 3.2, bone)
    put(img, 4, 4, (0, 0, 0, 0))
    put(img, 5, 4, (0, 0, 0, 0))
    put(img, 4, 5, (0, 0, 0, 0))
    put(img, 5, 5, (0, 0, 0, 0))
    for k in range(9):
        x = 7 + k
        y = 7 + k
        if x < 15 and y < 15:
            put(img, x, y, shade(bone, 1.0 - 0.02 * k))
            put(img, x - 1, y, shade(bone, 0.85))
    for tooth in ((11, 13), (12, 14), (13, 12)):
        put(img, *tooth, shade(bone, 0.8))
    outline(img, (70, 60, 48))
    return img


def vein_shard():
    img = blank()
    rock = (222, 196, 150)
    pts = [(8, 1), (12, 6), (11, 14), (5, 13), (4, 5)]
    for y in range(16):
        for x in range(16):
            inside = True
            for i in range(len(pts)):
                ax, ay = pts[i]
                bx, by = pts[(i + 1) % len(pts)]
                if (bx - ax) * (y + 0.5 - ay) - (by - ay) * (x + 0.5 - ax) < 0:
                    inside = False
                    break
            if inside:
                put(img, x, y, shade(rock, 1.05 - 0.02 * y + 0.05 * (x < 8)))
    for t in range(40):
        s = t / 39
        x = int(5.5 + s * 5 + math.sin(s * 9) * 1.2)
        y = int(2.5 + s * 11)
        if img.getpixel((x, y))[3] > 0:
            put(img, x, y, (170, 46, 36))
    outline(img, (84, 52, 34))
    return img


def spiral_shell():
    img = blank()
    shell = (236, 200, 170)
    for k in range(900):
        t = k / 900 * 3.2 * math.pi
        r = 1.0 + t * 0.62
        x = int(8 - r * math.cos(t))  # turning the wrong way
        y = int(8 + r * math.sin(t) * 0.9)
        put(img, x, y, shade(shell, 0.75 + 0.3 * math.cos(t * 2)))
    blob(img, 8.5, 8.5, 2.2, 2.0, (212, 180, 152))
    for k in range(500):
        t = k / 500 * 3.2 * math.pi
        r = 1.0 + t * 0.62
        x = int(8 - r * math.cos(t) * 0.92)
        y = int(8 + r * math.sin(t) * 0.82)
        put(img, x, y, (150, 90, 70))
    outline(img, (90, 60, 48))
    return img


def pale_plume():
    img = blank()
    vane = (232, 232, 240)
    # The quill from the bottom left to the top right; the vane around it, wider in the middle, a notch or two.
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            t = ((px - 2.5) + (13.5 - py)) / 22.0
            if t < 0.08 or t > 1.0:
                continue
            d = abs((px - 2.5) - (13.5 - py)) / math.sqrt(2)
            width = 2.6 * math.sin(math.pi * min(1.0, t * 1.1))
            if d <= width and not (abs(t - 0.55) < 0.03 and px > py):
                put(img, x, y, shade(vane, 1.0 if px + 0.0 < 16 - py else 0.82))
    for k in range(13):
        put(img, 2 + k, 13 - k, (160, 150, 140))
    outline(img, (96, 96, 112))
    return img


def fault_lens():
    img = blank()
    rim = (120, 98, 70)
    for y in range(16):
        for x in range(16):
            u = (x + 0.5 - 8) / 6.2
            v = (y + 0.5 - 8) / 6.2
            q = u * u + v * v
            if q <= 1.0:
                if q > 0.72:
                    put(img, x, y, shade(rim, 1.1 - 0.3 * v))
                else:
                    put(img, x, y, (205, 228, 222, 200))
    for x, y in ((6, 5), (7, 5), (5, 6), (5, 7)):
        put(img, x, y, (255, 255, 255))
    outline(img)
    return img


def main():
    for name, draw in (("still_hourglass", still_hourglass), ("bone_key", bone_key), ("vein_shard", vein_shard),
                       ("spiral_shell", spiral_shell), ("pale_plume", pale_plume), ("fault_lens", fault_lens)):
        draw().save(OUT + name + ".png")
        print("wrote", name)


if __name__ == "__main__":
    main()
