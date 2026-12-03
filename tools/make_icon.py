import math
import random
import sys
from PIL import Image

N = 64
rnd = random.Random(5)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def step(c, q=6):
    return tuple(max(0, min(255, q * round(v / q))) for v in c)


def cloud_edge(x):
    return 15 + 2.2 * math.sin(x * 0.31) + 1.4 * math.sin(x * 0.83 + 1.3) + (2 if 18 <= x <= 44 else 0) + (1.5 if 22 <= x <= 40 else 0)


def centre(y):
    t = (y - 15) / 37
    return 29 + 7 * math.sin(t * 3.0 + 0.2) - 5 * t


def width(y):
    t = (y - 15) / 37
    return 1.3 + 8.5 * (1 - t) ** 1.7


def draw():
    img = Image.new("RGB", (N, N))
    px = img.load()
    for y in range(N):
        for x in range(N):
            t = y / 54
            sky = mix((30, 36, 48), (96, 112, 100), t ** 1.4)
            edge = abs(x - 32) / 32
            px[x, y] = step(mix(sky, (24, 28, 36), 0.35 * edge ** 2))
    for x in range(N):
        e = cloud_edge(x)
        for y in range(N):
            if y < e:
                depth = (e - y) / e
                c = mix((92, 98, 108), (44, 48, 58), depth ** 0.6)
                lump = math.sin(x * 0.45 + y * 0.2) + math.sin(x * 0.17 - y * 0.6 + 2)
                c = mix(c, (110, 116, 126) if lump > 1.1 else (34, 38, 48), 0.25 if abs(lump) > 1.1 else 0)
                px[x, y] = step(c)
            elif y < e + 1.2:
                px[x, y] = step((70, 76, 86))
    for i in range(5):
        mx, my, r = 8 + i * 12 + rnd.randint(-2, 2), int(cloud_edge(8 + i * 12)) + 1, 2
        for y in range(my - r, my + r):
            for x in range(mx - r, mx + r + 1):
                if (x - mx) ** 2 + (y - my + 1) ** 2 <= r * r and 0 <= x < N:
                    px[x, y] = step((64, 70, 80))
    for y in range(13, 53):
        cx, w = centre(y), width(y)
        for x in range(int(cx - w) - 1, int(cx + w) + 2):
            d = (x + 0.5 - cx) / w
            if abs(d) > 1 or not 0 <= x < N:
                continue
            light = 0.5 - 0.45 * d
            band = 0.1 if (y + int(d * 3)) % 4 == 0 else 0
            base = mix((196, 198, 204), (132, 124, 116), (y - 15) / 37)
            c = mix(base, (78, 80, 90), 1 - light + band)
            if abs(d) > 0.82:
                c = mix(c, px[x, y], 0.45)
            px[x, y] = step(c)
    for i in range(140):
        a = rnd.random() * math.tau
        r = rnd.random() ** 0.7
        x = int(centre(52) + math.cos(a) * r * 13)
        y = int(51 + math.sin(a) * r * 4.5 - r * 2)
        if 0 <= x < N and 0 <= y < N:
            px[x, y] = step(mix((124, 100, 76), (72, 58, 46), rnd.random()))
    for i in range(16):
        x = int(centre(48) + rnd.uniform(-15, 15))
        y = int(rnd.uniform(36, 49))
        px[x, y] = step((58, 48, 40))
    for y in range(54, N):
        for x in range(N):
            c = (74, 116, 54) if y == 54 else mix((52, 88, 42), (34, 58, 30), (y - 55) / 9)
            if (x * 5 + y * 3) % 7 == 0:
                c = mix(c, (30, 50, 26), 0.5)
            px[x, y] = step(c)
    for y, x0, x1, c in ((49, 10, 12, (92, 46, 40)), (50, 9, 13, (110, 54, 46)), (51, 8, 14, (92, 46, 40)), (52, 9, 13, (150, 120, 84)), (53, 9, 13, (150, 120, 84))):
        for x in range(x0, x1 + 1):
            px[x, y] = c
    px[11, 53] = (52, 38, 30)
    px[10, 52] = (230, 200, 110)
    bolt, x = [], 50
    for y in range(int(cloud_edge(50)), 54):
        bolt.append((x, y))
        if rnd.random() < 0.45:
            x += rnd.choice((-1, -1, 1))
            bolt.append((x, y))
    bx, by = bolt[len(bolt) // 3]
    for k in range(1, 7):
        bolt.append((bx + k, by + k + (k > 3)))
    for x, y in bolt:
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            q = px[x + dx, y + dy]
            px[x + dx, y + dy] = step(mix(q, (150, 164, 214), 0.55))
    for x, y in bolt:
        px[x, y] = (244, 246, 255)
    for i in range(22):
        x, y = rnd.randint(2, 62), rnd.randint(20, 50)
        for k in range(3):
            if 0 <= x - k < N and y + k < 54 and abs(x - k - centre(y + k)) > width(y + k) + 1:
                px[x - k, y + k] = step(mix(px[x - k, y + k], (150, 160, 170), 0.35))
    return img


if __name__ == "__main__":
    size = int(sys.argv[2]) if len(sys.argv) > 2 else 256
    draw().resize((size, size), Image.NEAREST).save(sys.argv[1])
