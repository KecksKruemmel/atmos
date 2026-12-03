import os
import sys
from PIL import Image

out = sys.argv[1]
os.makedirs(out, exist_ok=True)


def sprite(rows, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x, y), palette[ch] + (255,))
    return img


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


CAN = [
    "................",
    "................",
    "....oooooooo....",
    "...oLLLLLLWWo...",
    "...oLssssssso...",
    "...oooooooooo...",
    "...oSSSSSSSSo...",
    "...orrrrrrrro...",
    "...orwwrwwrro...",
    "...orwwrwwrro...",
    "...orrrrrrrro...",
    "...oSSSSSSsso...",
    "...oooooooooo...",
    "...oSssssssSo...",
    "....oooooooo....",
    "................",
]
CAN_PAL = {"o": hexc("#2b2b33"), "L": hexc("#dfe3e8"), "W": hexc("#ffffff"), "s": hexc("#a9b0b9"),
           "S": hexc("#c4c9d0"), "r": hexc("#b3332c"), "w": hexc("#f3d98a")}

RATION = [
    "................",
    "................",
    "................",
    "..o.oo.oo.oo.o..",
    ".oggoggoggoggo..",
    ".ogGGGGGGGGGgo..",
    ".ogGyyGGGGGGgo..",
    ".ogGyyGGkkkGgo..",
    ".ogGGGGGGGGGgo..",
    ".ogggggggggggo..",
    "..oooooooooooo..",
    "..o.oo.oo.oo.o..",
    "................",
    "................",
    "................",
    "................",
]
RATION_PAL = {"o": hexc("#2d3321"), "g": hexc("#5d6b3a"), "G": hexc("#7e8e4f"), "y": hexc("#e0c040"), "k": hexc("#3f4a28")}

KIT = [
    "................",
    "......oooo......",
    ".....oHHHHo.....",
    ".....oH..Ho.....",
    "..oooooooooooo..",
    ".orrrrrrrrrrrro.",
    ".orRRRRwwRRRRro.",
    ".orRRRRwwRRRRro.",
    ".orRwwwwwwwwRro.",
    ".orRwwwwwwwwRro.",
    ".orRRRRwwRRRRro.",
    ".orRRRRwwRRRRro.",
    ".orrrrrrrrrrrro.",
    ".oooooooooooooo.",
    ".oSS........SSo.",
    "..oo........oo..",
]
KIT_PAL = {"o": hexc("#3a1210"), "r": hexc("#8f1f1b"), "R": hexc("#c4302b"), "w": hexc("#f4f4f4"),
           "H": hexc("#bfc3c9"), "S": hexc("#7a7f87")}

RADIO = [
    "..............a.",
    ".............a..",
    "............a...",
    "...........a....",
    "..oooooooooaoo..",
    ".obbbbbbbbbbbbo.",
    ".obdddddddgdddo.",
    ".obdyyyyyydgddo.",
    ".obdddddddddddo.",
    ".obbbbbbbbbbbbo.",
    ".obsssbbbkkkbbo.",
    ".obsssbbbkokbbo.",
    ".obsssbbbkkkbbo.",
    ".obbbbbbbbbbbbo.",
    "..oooooooooooo..",
    "................",
]
RADIO_PAL = {"o": hexc("#16181c"), "b": hexc("#3d4350"), "d": hexc("#1e2a2c"), "g": hexc("#4ad66d"), "y": hexc("#d9c14a"),
             "s": hexc("#232830"), "k": hexc("#9aa1ad"), "a": hexc("#c9ced6")}

for name, rows, pal in (("canned_food", CAN, CAN_PAL), ("emergency_ration", RATION, RATION_PAL),
                        ("first_aid_kit", KIT, KIT_PAL), ("weather_radio", RADIO, RADIO_PAL)):
    assert all(len(r) == 16 for r in rows) and len(rows) == 16, name
    sprite(rows, pal).save(os.path.join(out, name + ".png"))
