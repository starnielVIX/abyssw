"""Draws the cloud textures of the Abyss (original, from seeded noise):
abyss_clouds.png  256x256 tileable sheet for the sea of clouds (white, alpha from fractal noise),
cloud_bank.png    128x128 soft round bank (fractal noise inside a radial falloff)."""
import math
import random
from PIL import Image

OUT = "src/main/resources/assets/abysse/textures/environment/"


def lattice(n, seed):
    rnd = random.Random(seed)
    return [[rnd.random() for _ in range(n)] for _ in range(n)]


def smooth(t):
    return t * t * (3 - 2 * t)


def value_noise(x, y, grid, n):
    x0, y0 = int(math.floor(x)) % n, int(math.floor(y)) % n
    x1, y1 = (x0 + 1) % n, (y0 + 1) % n
    fx, fy = smooth(x - math.floor(x)), smooth(y - math.floor(y))
    a = grid[y0][x0] * (1 - fx) + grid[y0][x1] * fx
    b = grid[y1][x0] * (1 - fx) + grid[y1][x1] * fx
    return a * (1 - fy) + b * fy


def fractal(u, v, octaves, base, seed):
    """Tileable on [0, 1) x [0, 1): every octave uses a lattice that wraps."""
    total, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        n = base * (2 ** o)
        grid = GRIDS.setdefault((seed, o, n), lattice(n, seed * 31 + o))
        total += amp * value_noise(u * n, v * n, grid, n)
        norm += amp
        amp *= 0.5
    return total / norm


GRIDS = {}


def sea():
    size = 256
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            n = fractal(x / size, y / size, 5, 4, 7)
            a = max(0.0, min(1.0, (n - 0.32) / 0.38))
            shade = int(232 + 23 * n)
            px[x, y] = (shade, shade, min(255, shade + 4), int(255 * a ** 0.8))
    img.save(OUT + "abyss_clouds.png")


def bank():
    size = 128
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1
            r = math.hypot(dx, dy)
            n = fractal(x / size, y / size, 4, 3, 11)
            edge = max(0.0, 1.0 - (r / (0.65 + 0.35 * n)) ** 2)
            a = max(0.0, min(1.0, edge * (0.55 + 0.6 * n)))
            shade = int(236 + 19 * n)
            px[x, y] = (shade, shade, min(255, shade + 3), int(230 * a))
    img.save(OUT + "cloud_bank.png")


if __name__ == "__main__":
    sea()
    bank()
