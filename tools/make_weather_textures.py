import math
import random
import sys
from PIL import Image

out = sys.argv[1]


class PeriodicNoise:
    def __init__(self, seed):
        self.rnd = random.Random(seed)
        self.cache = {}

    def lattice(self, x, y, px, py):
        key = (x % px, y % py, px, py)
        if key not in self.cache:
            self.cache[key] = self.rnd.random()
        return self.cache[key]

    def value(self, x, y, px, py):
        x0, y0 = math.floor(x), math.floor(y)
        fx, fy = x - x0, y - y0
        sx, sy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = self.lattice(x0, y0, px, py)
        b = self.lattice(x0 + 1, y0, px, py)
        c = self.lattice(x0, y0 + 1, px, py)
        d = self.lattice(x0 + 1, y0 + 1, px, py)
        return (a + (b - a) * sx) * (1 - sy) + (c + (d - c) * sx) * sy

    def fbm(self, x, y, px, py, octaves=4):
        total, amp, norm = 0.0, 1.0, 0.0
        for _ in range(octaves):
            total += self.value(x, y, px, py) * amp
            norm += amp
            amp *= 0.5
            x, y, px, py = x * 2, y * 2, px * 2, py * 2
        return total / norm


def clamp(v):
    return max(0, min(255, int(v)))


def funnel():
    w, h = 128, 256
    n = PeriodicNoise(11)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        v = y / h
        for x in range(w):
            u = x / w
            streak = n.fbm(u * 24 + v * 6, v * 3, 24, 3, 3)
            blot = n.fbm(u * 6, v * 8, 6, 8, 4)
            shade = 140 + 115 * (0.65 * streak + 0.35 * blot)
            alpha = 175 + 80 * min(1.0, 0.35 + 0.9 * blot * (0.6 + 0.6 * streak))
            px[x, y] = (clamp(shade), clamp(shade), clamp(shade + 4), clamp(alpha))
    return img


def puff(seed):
    s = 128
    rnd = random.Random(seed)
    n = PeriodicNoise(seed + 100)
    blobs = [(0.5, 0.55, 0.24)]
    for _ in range(14):
        a = rnd.random() * math.tau
        r = 0.1 + rnd.random() * 0.2
        blobs.append((0.5 + math.cos(a) * r, 0.52 + math.sin(a) * r * 0.85, 0.1 + rnd.random() * 0.12))
    img = Image.new("RGBA", (s, s))
    px = img.load()
    for y in range(s):
        for x in range(s):
            u, v = x / s, y / s
            dens = 0.0
            for bx, by, br in blobs:
                d2 = ((u - bx) ** 2 + (v - by) ** 2) / (br * br)
                dens += math.exp(-d2 * 1.6)
            detail = n.fbm(u * 8, v * 8, 8, 8, 4)
            dens = dens * (0.4 + 1.2 * detail)
            edge = max(0.0, 1 - (((u - 0.5) ** 2 + (v - 0.5) ** 2) ** 0.5) / 0.5)
            alpha = min(1.0, max(0.0, dens - 0.2) * 0.9) * min(1.0, edge * 2.5)
            light = 0.72 + 0.28 * (1 - v) + 0.12 * (detail - 0.5)
            g = 255 * min(1.0, light)
            px[x, y] = (clamp(g), clamp(g), clamp(g + 3), clamp(alpha * 255))
    return img


def cumulus(seed):
    s = 256
    rnd = random.Random(seed)
    n = PeriodicNoise(seed + 200)
    blobs = [(0.5, 0.56, 0.22)]
    for _ in range(22):
        a = rnd.uniform(math.pi * 1.05, math.pi * 1.95)
        r = 0.08 + rnd.random() * 0.22
        blobs.append((0.5 + math.cos(a) * r, 0.56 + math.sin(a) * r * 0.9, 0.07 + rnd.random() * 0.1))
    img = Image.new("RGBA", (s, s))
    px = img.load()
    for y in range(s):
        for x in range(s):
            u, v = x / s, y / s
            dens = 0.0
            for bx, by, br in blobs:
                d2 = ((u - bx) ** 2 + (v - by) ** 2) / (br * br)
                dens += math.exp(-d2 * 2.2)
            detail = n.fbm(u * 10, v * 10, 10, 10, 4)
            dens *= 0.55 + 0.9 * detail
            base = min(1.0, max(0.0, (0.8 - v) / 0.06))
            edge = max(0.0, 1 - (((u - 0.5) ** 2 + (v - 0.5) ** 2) ** 0.5) / 0.5)
            alpha = min(1.0, max(0.0, dens - 0.25) * 1.6) * min(1.0, edge * 3) * base
            light = 0.8 + 0.35 * (1 - v) ** 1.5 + 0.12 * (detail - 0.5)
            g = 255 * min(1.0, light)
            px[x, y] = (clamp(g), clamp(g + 1), clamp(g + 6), clamp(alpha * 255))
    return img


def cirrus():
    s = 256
    n = PeriodicNoise(51)
    img = Image.new("RGBA", (s, s))
    px = img.load()
    for y in range(s):
        for x in range(s):
            u, v = x / s, y / s
            warp = n.fbm(u * 3, v * 3, 3, 3, 3)
            fiber = n.fbm(u * 2 + warp * 0.6, v * 28 + warp * 4, 2, 28, 3)
            body = n.fbm(u * 4, v * 4, 4, 4, 4)
            alpha = max(0.0, (fiber - 0.48) * 3.2) * max(0.0, (body - 0.38) * 2.2)
            px[x, y] = (255, 255, 255, clamp(min(1.0, alpha) * 255))
    return img


def rain():
    w, h = 64, 128
    n = PeriodicNoise(31)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        v = y / h
        for x in range(w):
            u = x / w
            streak = n.fbm(u * 32, v * 2, 32, 2, 2)
            body = n.fbm(u * 4, v * 2, 4, 2, 3)
            alpha = 255 * min(1.0, max(0.0, (streak - 0.35) * 1.6) * 0.3 + 0.6 * body)
            g = 200 + 40 * streak
            px[x, y] = (clamp(g), clamp(g + 3), clamp(g + 10), clamp(alpha))
    return img


def cloud_base():
    s = 128
    n = PeriodicNoise(41)
    img = Image.new("RGBA", (s, s))
    px = img.load()
    for y in range(s):
        for x in range(s):
            u, v = x / s, y / s
            f = n.fbm(u * 6, v * 6, 6, 6, 5)
            g = 150 + 105 * f
            px[x, y] = (clamp(g), clamp(g), clamp(g + 5), clamp(200 + 55 * f))
    return img


tex = f"{out}/textures/environment"
funnel().save(f"{tex}/tornado_funnel.png")
puff(1).save(f"{tex}/cloud_puff.png")
rain().save(f"{tex}/rain_curtain.png")
cloud_base().save(f"{tex}/cloud_base.png")
cumulus(5).save(f"{tex}/cumulus_puff.png")
cirrus().save(f"{tex}/cirrus.png")
