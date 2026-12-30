"""Draws the six small relics of the layer 1 caches (original, by script, 16x16): warm stone, echo shell,
weighted feather, mist pearl, muffled bell, ancient coin; and the relic probe.

Replaced by the PixelLab pictures (tools/pixellab.py sheet2, then apply): this script writes the stand-ins to
tools/relics4/ only, as a fallback."""
import math
import os

from PIL import Image

ITEMS = "tools/relics4/"


def blank():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def shade(base, k):
    return tuple(max(0, min(255, int(c * k))) for c in base) + (255,)


def blob(img, cx, cy, rx, ry, base, light=(-0.6, -0.7), outline=0.45):
    for y in range(16):
        for x in range(16):
            u = (x + 0.5 - cx) / rx
            v = (y + 0.5 - cy) / ry
            q = u * u + v * v
            if q <= 1.0:
                lit = 1.0 + 0.35 * (-(u * light[0] + v * light[1])) - 0.15 * q
                if q > 0.78:
                    lit = outline + 0.25
                img.putpixel((x, y), shade(base, lit))


def warm_stone():
    img = blank()
    blob(img, 8, 9, 6.2, 4.6, (150, 128, 112))
    for x, y in ((6, 8), (7, 8), (9, 10)):
        img.putpixel((x, y), (214, 150, 96, 255))
    img.putpixel((5, 7), (236, 196, 150, 255))
    return img


def echo_shell():
    img = blank()
    cx, cy = 8.0, 8.5
    for k in range(400):
        t = k / 400 * 3.2 * math.pi
        rr = 1.0 + t * 0.62
        for w in (0.0, 0.5):
            x = int(cx + (rr + w) * math.cos(t))
            y = int(cy + (rr + w) * math.sin(t) * 0.9)
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), shade((232, 214, 196), 0.75 + 0.25 * math.cos(t)))
    for y in range(16):
        for x in range(16):
            if img.getpixel((x, y))[3] == 0:
                u, v = (x + 0.5 - cx) / 6.3, (y + 0.5 - cy) / 5.8
                if u * u + v * v < 1.0:
                    img.putpixel((x, y), (196, 150, 160, 255))
    return img


def weighted_feather():
    img = blank()
    ax, ay, bx, by = 3.0, 13.5, 13.0, 2.5
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            t = ((px - ax) * (bx - ax) + (py - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2)
            if t < 0 or t > 1:
                continue
            qx, qy = ax + t * (bx - ax), ay + t * (by - ay)
            dist = math.hypot(px - qx, py - qy)
            width = 0 if t < 0.18 else 3.0 * math.sin(math.pi * (t - 0.18) / 0.82) ** 0.7
            if dist < 0.6:
                img.putpixel((x, y), (70, 66, 64, 255))
            elif dist < width:
                side = (px - qx) * (by - ay) - (py - qy) * (bx - ax)
                k = 1.0 if side > 0 else 0.82
                if (x + y) % 3 == 0:
                    k -= 0.12
                img.putpixel((x, y), shade((150, 148, 150), k))
    return img


def mist_pearl():
    img = blank()
    blob(img, 8, 8, 5.4, 5.4, (206, 214, 224))
    for k in range(30):
        t = k / 30 * 2 * math.pi
        x = int(8 + 2.6 * math.cos(t) * (1 + 0.3 * math.sin(3 * t)))
        y = int(8 + 1.6 * math.sin(t))
        img.putpixel((x, y), (168, 176, 192, 255))
    img.putpixel((6, 5), (255, 255, 255, 255))
    return img


def muffled_bell():
    img = blank()
    base = (178, 132, 70)
    for y in range(3, 13):
        half = 1.6 + (y - 3) * 0.42 + (1.2 if y >= 11 else 0)
        for x in range(16):
            if abs(x + 0.5 - 8) <= half:
                k = 1.15 - 0.5 * (x + 0.5 - 8 + half) / (2 * half)
                img.putpixel((x, y), shade(base, k if y < 12 else 0.6))
    for x in (7, 8):
        img.putpixel((x, 2), shade(base, 0.7))
    img.putpixel((7, 1), shade(base, 0.6))
    img.putpixel((8, 1), shade(base, 0.6))
    return img


def ancient_coin():
    img = blank()
    blob(img, 8, 8, 5.6, 5.6, (196, 194, 170), outline=0.5)
    for y in range(16):
        for x in range(16):
            u, v = x + 0.5 - 8, y + 0.5 - 8
            if 3.0 < math.hypot(u, v) < 3.8:
                img.putpixel((x, y), (150, 148, 128, 255))
    for x, y in ((7, 7), (8, 8), (8, 7)):
        img.putpixel((x, y), (140, 138, 118, 255))
    return img


def relic_probe():
    img = blank()
    # A brass rod with a wooden grip, a round dial with a needle at the top.
    for i in range(9):
        x, y = 2 + i, 13 - i
        wood = i < 4
        img.putpixel((x, y), (110, 78, 46, 255) if wood else (196, 158, 72, 255))
        img.putpixel((x + 1, y), (84, 58, 34, 255) if wood else (150, 116, 48, 255))
    blob(img, 11.5, 4.5, 3.6, 3.6, (200, 164, 80), outline=0.55)
    for x, y in ((11, 4), (12, 3), (11, 5)):
        img.putpixel((x, y), (236, 230, 210, 255))
    img.putpixel((12, 4), (170, 40, 40, 255))
    return img


if __name__ == "__main__":
    os.makedirs(ITEMS, exist_ok=True)
    for name, draw in (("relic_probe", relic_probe), ("warm_stone", warm_stone), ("echo_shell", echo_shell), ("weighted_feather", weighted_feather),
                       ("mist_pearl", mist_pearl), ("muffled_bell", muffled_bell), ("ancient_coin", ancient_coin)):
        draw().save(ITEMS + name + ".png")
