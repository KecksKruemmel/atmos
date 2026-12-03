import math
import random
import sys
from PIL import Image, ImageDraw

out = sys.argv[1]
rnd = random.Random(7)


def noise(img, amount):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            d = rnd.randint(-amount, amount)
            px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a)
    return img


def plain(base, amount, edge=None):
    img = Image.new("RGBA", (16, 16), base + (255,))
    if edge:
        ImageDraw.Draw(img).rectangle([0, 0, 15, 15], outline=edge + (255,))
    return noise(img, amount)


def metal(base=(118, 124, 132)):
    return plain(base, 6, (78, 82, 90))


def slots():
    img = metal((132, 138, 146))
    d = ImageDraw.Draw(img)
    for x in range(1, 16, 4):
        d.rectangle([x, 4, x + 1, 11], fill=(26, 28, 32, 255))
    d.line([0, 2, 15, 2], fill=(92, 96, 104, 255))
    d.line([0, 13, 15, 13], fill=(92, 96, 104, 255))
    return img


def roof():
    img = metal((104, 110, 118))
    d = ImageDraw.Draw(img)
    for r in (7, 5, 3):
        d.ellipse([8 - r, 8 - r, 7 + r, 7 + r], outline=(84, 88, 96, 255))
    return img


def lamp(on):
    img = plain((255, 80, 48) if on else (120, 34, 30), 4)
    if on:
        ImageDraw.Draw(img).rectangle([5, 5, 10, 10], fill=(255, 190, 150, 255))
    return img


def horn_inner():
    img = plain((34, 32, 28), 3)
    d = ImageDraw.Draw(img)
    for r, c in ((7, 52), (5, 40), (3, 24)):
        d.ellipse([8 - r, 8 - r, 7 + r, 7 + r], outline=(c, c - 2, c - 6, 255))
    return img


def panel():
    img = plain((232, 234, 236), 3, (160, 164, 170))
    d = ImageDraw.Draw(img)
    for y in range(4, 13, 2):
        d.line([3, y, 12, y], fill=(150, 154, 160, 255))
    return img


def horn_grid():
    img = plain((48, 50, 54), 3)
    d = ImageDraw.Draw(img)
    for i in range(0, 16, 4):
        d.line([i, 0, i, 15], fill=(90, 94, 100, 255))
        d.line([0, i, 15, i], fill=(90, 94, 100, 255))
    return img


def dome():
    img = plain((238, 240, 242), 3)
    d = ImageDraw.Draw(img)
    d.line([0, 5, 15, 5], fill=(200, 204, 210, 255))
    d.line([0, 11, 15, 11], fill=(200, 204, 210, 255))
    for x in (2, 10):
        d.line([x, 0, x + 3, 5], fill=(206, 210, 216, 255))
        d.line([x + 4, 6, x + 1, 11], fill=(206, 210, 216, 255))
    return img


def concrete():
    img = plain((160, 160, 156), 7)
    d = ImageDraw.Draw(img)
    d.line([0, 15, 15, 15], fill=(120, 120, 118, 255))
    return img


def stator():
    img = metal((150, 156, 162))
    d = ImageDraw.Draw(img)
    for x in (1, 9):
        d.rectangle([x, 3, x + 5, 12], fill=(0, 0, 0, 0))
    d.line([0, 1, 15, 1], fill=(110, 114, 122, 255))
    d.line([0, 14, 15, 14], fill=(110, 114, 122, 255))
    return img


def rotor():
    img = plain((46, 48, 52), 3)
    d = ImageDraw.Draw(img)
    for x in range(0, 16, 4):
        d.rectangle([x, 0, x + 1, 15], fill=(120, 124, 130, 255))
    return img


def bottom():
    img = metal((96, 100, 108))
    px = img.load()
    for x, y in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        px[x, y] = (170, 174, 180, 255)
    return img


def icon():
    s = 128
    img = Image.new("RGBA", (s, s))
    d = ImageDraw.Draw(img)
    for y in range(s):
        t = y / s
        d.line([0, y, s, y], fill=(int(40 + 50 * t), int(48 + 52 * t), int(62 + 40 * t), 255))
    for i in range(26):
        x, y, r = rnd.randint(-10, 138), rnd.randint(-6, 34), rnd.randint(14, 30)
        g = rnd.randint(52, 80)
        d.ellipse([x - r, y - r // 2, x + r, y + r // 2], fill=(g, g + 4, g + 12, 255))
    for y in range(28, 118):
        t = (y - 28) / 90
        w = 26 * (1 - t) ** 1.6 + 3
        cx = 64 + 10 * math.sin(t * 3.2)
        shade = int(150 - 60 * t)
        d.ellipse([cx - w, y - 2, cx + w, y + 2], fill=(shade, shade, shade + 6, 255))
    d.rectangle([0, 116, s, s], fill=(52, 86, 44, 255))
    for i in range(60):
        a = rnd.random() * math.tau
        r = 8 + rnd.random() * 22
        x, y = 64 + math.cos(a) * r, 114 + math.sin(a) * r * 0.25
        d.ellipse([x - 3, y - 2, x + 3, y + 2], fill=(110, 92, 72, 255))
    return img


tex = f"{out}/textures/block"
textures = {
    "siren_metal": metal(),
    "siren_slots": slots(),
    "siren_roof": roof(),
    "siren_lamp": lamp(False),
    "siren_lamp_on": lamp(True),
    "siren_us_paint": plain((206, 176, 52), 6, (150, 124, 34)),
    "siren_horn_inner": horn_inner(),
    "siren_pneumatic_panel": panel(),
    "siren_pneumatic_grid": horn_grid(),
    "radar_dome": dome(),
    "radar_concrete": concrete(),
    "metal_bottom": bottom(),
}
for name, img in textures.items():
    img.save(f"{tex}/{name}.png")
icon().save(f"{out}/icon.png")
for name, img in {"siren_stator": stator(), "siren_rotor": rotor()}.items():
    img.save(f"{tex}/{name}.png")


def shelter_sign():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([1, 1, 14, 14], fill=(236, 116, 20, 255), outline=(190, 84, 10, 255))
    for row in range(10):
        k = row // 2
        d.line([(7 - k, 3 + row), (8 + k, 3 + row)], fill=(24, 74, 162, 255))
    return img


shelter_sign().save(f"{tex}/shelter_sign.png")
