import os
import random
import sys
from PIL import Image

out = sys.argv[1]
rnd = random.Random(11)
CLEAR = (0, 0, 0, 0)


def canvas(base=None):
    return Image.new("RGBA", (16, 16), (base + (255,)) if base else CLEAR)


def shade(c, d):
    return tuple(max(0, min(255, v + d)) for v in c)


def speckle(img, amount):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            if px[x, y][3]:
                px[x, y] = shade(px[x, y][:3], rnd.randint(-amount, amount)) + (px[x, y][3],)
    return img


def rect(img, x1, y1, x2, y2, c):
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            img.putpixel((x, y), c + (255,))


def save(img, name, sub="block"):
    os.makedirs(os.path.join(out, sub), exist_ok=True)
    img.save(os.path.join(out, sub, name + ".png"))


def bitmap(img, x0, y0, rows, palette):
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x0 + x, y0 + y), palette[ch] + (255,))


def formwork(base=(136, 137, 133), joints=((9, 4), (2, 12)), ties=((4, 5), (12, 13)), stain=None, crack=None, patch=None):
    img = canvas(base)
    for b in range(4):
        rect(img, 0, b * 4, 15, b * 4 + 2, shade(base, rnd.randint(-3, 3)))
        rect(img, 0, b * 4 + 3, 15, b * 4 + 3, shade(base, -15))
    for x, y0 in joints:
        for y in range(y0, y0 + 3):
            img.putpixel((x, y), shade(base, -9) + (255,))
    px = img.load()
    for _ in range(5):
        cx, cy, r, d = rnd.randint(0, 15), rnd.randint(0, 15), rnd.randint(2, 4), rnd.choice((-7, -5, 5, 6))
        for y in range(16):
            for x in range(16):
                ddx, ddy = min(abs(x - cx), 16 - abs(x - cx)), min(abs(y - cy), 16 - abs(y - cy))
                if ddx * ddx + ddy * ddy <= r * r:
                    px[x, y] = shade(px[x, y][:3], d) + (255,)
    for cx, cy in ties:
        img.putpixel((cx, cy), shade(base, -48) + (255,))
        img.putpixel((cx + 1, cy), shade(base, -22) + (255,))
    if patch:
        x1, y1, x2, y2, d = patch
        for y in range(y1, y2 + 1):
            for x in range(x1, x2 + 1):
                img.putpixel((x, y), shade(img.getpixel((x, y))[:3], d) + (255,))
        rect(img, x1, y1, x2, y1, shade(base, d - 30))
    if stain:
        x, n = stain
        for y in range(n):
            if y % 4 != 3:
                for dx, d in ((0, -14), (1, -6)):
                    px = img.getpixel(((x + dx) % 16, y))
                    img.putpixel(((x + dx) % 16, y), (px[0] + d // 2, px[1] + d, px[2] + d, 255))
    if crack:
        for x, y in crack:
            img.putpixel((x, y), shade(base, -28) + (255,))
    return speckle(img, 4)


def sealed_floor(joint=None, scuffs=0, base=(98, 100, 103)):
    img = speckle(canvas(base), 3)
    rect(img, 0, 0, 15, 0, shade(base, -16))
    rect(img, 0, 0, 0, 15, shade(base, -16))
    rect(img, 1, 1, 15, 1, shade(base, 10))
    if joint:
        axis, at = joint
        for i in range(16):
            img.putpixel((i, at) if axis == "y" else (at, i), shade(base, -14) + (255,))
    for _ in range(10):
        img.putpixel((rnd.randint(2, 15), rnd.randint(2, 15)), shade(base, 14) + (255,))
    for _ in range(scuffs):
        x, y = rnd.randint(2, 12), rnd.randint(2, 14)
        for i in range(3):
            img.putpixel((x + i, y), shade(base, -22) + (255,))
    return img


def paint(base=(102, 124, 112), chips=2):
    img = canvas(base)
    for b in range(4):
        rect(img, 0, b * 4 + 3, 15, b * 4 + 3, shade(base, -16))
    for _ in range(chips):
        x, y = rnd.randint(1, 13), rnd.randint(1, 14)
        rect(img, x, y, x + rnd.randint(0, 1), y, (126, 127, 123))
    return speckle(img, 3)


def hazard():
    img = canvas()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), ((222, 176, 30) if ((x + y) // 4) % 2 == 0 else (36, 36, 38)) + (255,))
    speckle(img, 7)
    for _ in range(8):
        img.putpixel((rnd.randint(0, 15), rnd.randint(0, 15)), (120, 118, 108, 255))
    return img


def metal(base, edge_hi, edge_lo):
    img = speckle(canvas(base), 4)
    rect(img, 0, 0, 15, 0, edge_hi)
    rect(img, 0, 0, 0, 15, edge_hi)
    rect(img, 0, 15, 15, 15, edge_lo)
    rect(img, 15, 0, 15, 15, edge_lo)
    return img


def shelf_goods():
    img = canvas()
    box = metal((168, 124, 78), (190, 148, 98), (118, 84, 50))
    rect(box, 3, 0, 4, 15, (206, 184, 134))
    rect(box, 5, 5, 6, 6, (238, 236, 228))
    img.paste(box.crop((0, 0, 8, 8)), (0, 0))
    tin = canvas((70, 140, 72))
    rect(tin, 0, 0, 7, 0, (176, 180, 186))
    rect(tin, 0, 7, 7, 7, (150, 154, 160))
    rect(tin, 4, 1, 7, 6, (176, 54, 46))
    rect(tin, 0, 3, 7, 4, (236, 232, 214))
    img.paste(tin, (8, 0))
    bottle = canvas((112, 172, 228))
    rect(bottle, 0, 0, 7, 1, (236, 238, 240))
    rect(bottle, 0, 3, 7, 4, (60, 112, 190))
    rect(bottle, 2, 5, 7, 7, (150, 200, 240))
    img.paste(bottle, (0, 8))
    crate = metal((72, 104, 150), (96, 130, 176), (46, 70, 108))
    rect(crate, 2, 3, 5, 4, (30, 46, 76))
    img.paste(crate.crop((0, 0, 8, 8)), (8, 8))
    return speckle(img, 3)


def canister():
    img = metal((46, 98, 196), (82, 138, 232), (26, 62, 138))
    for i in range(2, 13):
        for x in (i, 15 - i):
            img.putpixel((x, i), (82, 132, 224, 255))
    rect(img, 0, 7, 15, 7, (30, 70, 150))
    rect(img, 0, 14, 7, 15, (40, 42, 46))
    rect(img, 8, 14, 15, 15, (26, 28, 32))
    return speckle(img, 3)


def lamp():
    img = canvas()
    img.paste(metal((74, 78, 84), (110, 114, 120), (44, 46, 50)).crop((0, 0, 8, 16)), (0, 0))
    glass = canvas((255, 238, 176))
    rect(glass, 2, 2, 5, 5, (255, 252, 224))
    img.paste(glass.crop((0, 0, 8, 8)), (8, 0))
    wire = canvas((44, 46, 52))
    rect(wire, 0, 0, 7, 0, (92, 96, 104))
    img.paste(wire.crop((0, 0, 8, 8)), (8, 8))
    return img


def ventilator():
    img = canvas()
    body = metal((86, 108, 88), (118, 142, 118), (54, 72, 56))
    for y in (2, 4, 6):
        rect(body, 3, y, 12, y, (48, 62, 50))
    for x, y in ((1, 1), (14, 1), (1, 8), (14, 8)):
        body.putpixel((x, y), (150, 170, 148, 255))
    rect(body, 4, 8, 11, 9, (226, 196, 56))
    rect(body, 5, 8, 6, 8, (40, 40, 40))
    rect(body, 8, 9, 10, 9, (40, 40, 40))
    img.paste(body.crop((0, 0, 16, 10)), (0, 0))
    drum = canvas((62, 66, 72))
    for y in (11, 13):
        rect(drum, 0, y, 15, y, (86, 90, 98))
    img.paste(drum.crop((0, 0, 16, 5)), (0, 10))
    rect(img, 0, 15, 7, 15, (190, 52, 42))
    rect(img, 8, 15, 15, 15, (44, 48, 52))
    return speckle(img, 3)


def exit_sign():
    img = canvas((240, 240, 236))
    rect(img, 1, 4, 14, 11, (22, 138, 72))
    rect(img, 1, 4, 14, 4, (236, 236, 230))
    rect(img, 1, 11, 14, 11, (236, 236, 230))
    bitmap(img, 2, 5, [
        "..##...",
        "..##...",
        ".####.#",
        "#.##.#.",
        "..##...",
        ".#..#..",
    ], {"#": (246, 246, 240)})
    rect(img, 10, 5, 13, 10, (246, 246, 240))
    rect(img, 11, 6, 12, 9, (22, 138, 72))
    bitmap(img, 8, 7, [".#", "##"], {"#": (246, 246, 240)})
    return img


def first_aid():
    img = canvas((232, 234, 230))
    rect(img, 0, 0, 15, 0, (190, 194, 192))
    rect(img, 0, 15, 15, 15, (170, 174, 172))
    rect(img, 0, 0, 0, 15, (190, 194, 192))
    rect(img, 15, 0, 15, 15, (170, 174, 172))
    rect(img, 6, 3, 9, 12, (30, 150, 72))
    rect(img, 3, 6, 12, 9, (30, 150, 72))
    rect(img, 13, 7, 14, 8, (120, 124, 128))
    return speckle(img, 2)


def door(top):
    img = metal((82, 90, 88), (118, 126, 124), (50, 56, 54))
    for y in ((3, 12) if top else (2, 13)):
        rect(img, 1, y, 14, y, (62, 68, 66))
    for x in (2, 13):
        for y in range(2, 15, 4):
            rect(img, x, y, x, y, (150, 156, 152))
    if top:
        rect(img, 5, 5, 10, 8, (26, 30, 34))
        rect(img, 5, 6, 10, 6, (60, 70, 78))
        rect(img, 6, 5, 6, 8, (118, 124, 122))
        rect(img, 9, 5, 9, 8, (118, 124, 122))
        rect(img, 0, 0, 15, 1, (214, 170, 30))
        for x in range(0, 16, 4):
            rect(img, x, 0, x + 1, 1, (34, 34, 36))
    else:
        rect(img, 4, 4, 11, 11, (70, 78, 76))
        rect(img, 4, 4, 11, 4, (104, 112, 110))
        rect(img, 12, 1, 14, 3, (214, 170, 30))
        rect(img, 4, 14, 11, 15, (214, 170, 30))
        for x in range(4, 12, 4):
            rect(img, x, 14, x + 1, 15, (34, 34, 36))
    return speckle(img, 3)


def door_icon():
    img = canvas()
    rect(img, 4, 1, 11, 14, (76, 84, 82))
    rect(img, 4, 1, 11, 1, (118, 126, 124))
    rect(img, 4, 14, 11, 14, (44, 50, 48))
    rect(img, 6, 3, 9, 5, (26, 30, 34))
    rect(img, 4, 7, 11, 7, (52, 58, 56))
    rect(img, 9, 8, 10, 9, (214, 170, 30))
    rect(img, 3, 0, 3, 15, (40, 44, 44))
    rect(img, 12, 0, 12, 15, (40, 44, 44))
    return speckle(img, 3)


save(formwork(ties=((4, 5),)), "bunker_concrete")
save(formwork(joints=((3, 0), (12, 8)), ties=(), stain=(6, 10), base=(133, 134, 131)), "bunker_concrete_b")
save(formwork(joints=((13, 4), (6, 12)), ties=((12, 9),), crack=((5, 9), (6, 10), (6, 11), (7, 12)), base=(139, 138, 133)), "bunker_concrete_c")
save(formwork(ties=(), base=(131, 132, 129), stain=(11, 14), patch=(2, 4, 9, 6, 9)), "bunker_concrete_d")
save(sealed_floor(), "bunker_concrete_floor")
save(sealed_floor(("x", 8), 2), "bunker_concrete_floor_b")
save(sealed_floor(("y", 8), 4, (94, 96, 99)), "bunker_concrete_floor_c")
save(paint(), "bunker_paint")
save(paint((98, 120, 108), 3), "bunker_paint_b")
save(paint((106, 128, 116), 1), "bunker_paint_c")
save(hazard(), "bunker_hazard_stripe")
save(metal((74, 90, 106), (112, 130, 148), (44, 56, 68)), "steel_shelf")
save(shelf_goods(), "shelf_goods")
save(canister(), "water_canister")
save(lamp(), "bunker_lamp")
save(ventilator(), "ventilation_unit")
save(exit_sign(), "exit_sign")
save(first_aid(), "first_aid_cabinet")
save(door(False), "blast_door_bottom")
save(door(True), "blast_door_top")
save(door_icon(), "blast_door", "item")
