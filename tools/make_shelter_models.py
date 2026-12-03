import json
import os
import sys

root = sys.argv[1]
assets = root + "/assets/atmos"
data = root + "/data/atmos"
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
FACES = ("north", "south", "east", "west", "up", "down")
PIXEL = [0, 0, 1, 1]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(json.dumps(obj, indent=2, ensure_ascii=False) + "\n")


def auto_uv(face, a, b, region):
    x1, y1, z1 = a
    x2, y2, z2 = b
    if face in ("north", "south"):
        uv = [x1, 16 - y2, x2, 16 - y1]
    elif face in ("east", "west"):
        uv = [z1, 16 - y2, z2, 16 - y1]
    else:
        uv = [x1, z1, x2, z2]
    if region:
        rx, ry, rw, rh = region
        uv = [rx, ry, rx + min(uv[2] - uv[0], rw), ry + min(uv[3] - uv[1], rh)]
    return uv


def element(a, b, tex, region=None, emit=None, uv=None):
    el = {"from": list(a), "to": list(b), "faces": {}}
    for f in FACES:
        el["faces"][f] = {"uv": (uv or {}).get(f) or auto_uv(f, a, b, region), "texture": "#" + tex}
    if emit:
        el["light_emission"] = emit
    return el


def model(name, textures, elements):
    write(f"{assets}/models/block/{name}.json", {"parent": "minecraft:block/block", "textures": textures, "elements": elements})


def item(name, target=None):
    write(f"{assets}/items/{name}.json", {"model": {"type": "minecraft:model", "model": target or f"atmos:block/{name}"}})


def loot(name, condition=None):
    entry = {"type": "minecraft:item", "name": f"atmos:{name}"}
    if condition:
        entry["conditions"] = [condition]
    write(f"{data}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def facing_state(name):
    write(f"{assets}/blockstates/{name}.json", {"variants": {
        f"facing={d}": {"model": f"atmos:block/{name}"} | ({"y": r} if r else {}) for d, r in ROT.items()}})


def simple(name, textures, elements):
    model(name, {"particle": textures[next(iter(textures))]} | textures, elements)
    facing_state(name)
    item(name)
    loot(name)


def cube(name, looks):
    variants = []
    for suffix, weight in looks.items():
        model_name = name + suffix
        write(f"{assets}/models/block/{model_name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"atmos:block/{model_name}"}})
        for y in (0, 90, 180, 270):
            variants.append({"model": f"atmos:block/{model_name}", "weight": weight} | ({"y": y} if y else {}))
    write(f"{assets}/blockstates/{name}.json", {"variants": {"": variants}})
    item(name)
    loot(name)


cube("bunker_concrete", {"": 6, "_b": 3, "_c": 2, "_d": 2})
cube("bunker_concrete_floor", {"": 5, "_b": 3, "_c": 3})
cube("bunker_paint", {"": 5, "_b": 3, "_c": 2})
cube("bunker_hazard_stripe", {"": 1})

BOX, TIN, BOTTLE, CRATE = (0, 0, 8, 8), (8, 0, 8, 8), (0, 8, 8, 8), (8, 8, 8, 8)
shelf = [element((x, 0, z), (x + 1, 16, z + 1), "m") for x in (0, 15) for z in (4, 15)]
shelf += [element((0, y, 4), (16, y + 1, 16), "m") for y in (0, 5, 10, 15)]
shelf += [element((1, 1, 6), (7, 5, 14), "g", BOX), element((8, 1, 6), (14, 4, 13), "g", CRATE),
          element((2, 6, 6), (5, 10, 9), "g", TIN), element((6, 6, 6), (9, 10, 9), "g", TIN), element((2, 6, 10), (5, 10, 13), "g", TIN),
          element((10, 6, 7), (12, 11, 9), "g", BOTTLE), element((13, 6, 7), (15, 11, 9), "g", BOTTLE), element((10, 6, 11), (12, 11, 13), "g", BOTTLE),
          element((2, 11, 6), (8, 15, 14), "g", BOX), element((9, 11, 7), (12, 15, 10), "g", TIN), element((13, 11, 7), (15, 15, 9), "g", BOTTLE),
          element((10, 11, 11), (15, 14, 14), "g", CRATE)]
simple("steel_shelf", {"m": "atmos:block/steel_shelf", "g": "atmos:block/shelf_goods"}, shelf)

BODY = (0, 0, 16, 13)
simple("water_canister", {"c": "atmos:block/water_canister"}, [
    element((1, 0, 5), (8, 11, 12), "c", BODY), element((9, 0, 6), (15, 10, 13), "c", BODY),
    element((3, 11, 7), (5, 13, 9), "c", (0, 14, 8, 2)), element((10, 10, 8), (12, 12, 10), "c", (0, 14, 8, 2)),
    element((2, 11, 9), (7, 12, 11), "c", (8, 14, 8, 2)), element((9.5, 10, 10.5), (14.5, 11, 12.5), "c", (8, 14, 8, 2))])

simple("ventilation_unit", {"v": "atmos:block/ventilation_unit"}, [
    element((1, 0, 5), (15, 10, 15), "v", (0, 0, 16, 10)), element((3, 10, 7), (13, 15, 13), "v", (0, 10, 16, 5)),
    element((6, 15, 9), (10, 16, 11), "v", (0, 10, 16, 5)),
    element((7.5, 5.5, 3), (8.5, 6.5, 5), "v", (8, 15, 8, 1)), element((7.5, 2.5, 2.5), (8.5, 6.5, 3.5), "v", (8, 15, 8, 1)),
    element((7.5, 2.5, 1), (8.5, 3.5, 3.5), "v", (0, 15, 8, 1))])


def lamp(ceiling):
    def box(a, b, region, emit=None):
        if ceiling:
            a, b = (a[0], a[2], a[1]), (b[0], b[2], b[1])
        return element(a, b, "t", region, emit)

    casing, glass, cage = (0, 0, 8, 16), (8, 0, 8, 8), (8, 8, 8, 8)
    els = [box((4, 4, 14), (12, 12, 16), casing), box((5, 5, 9), (11, 11, 14), glass, 15)]
    els += [box((x, y, 9), (x + 1, y + 1, 14), cage) for x in (4, 11) for y in (4, 11)]
    els += [box((4, 4, 8), (12, 5, 9), cage), box((4, 11, 8), (12, 12, 9), cage), box((4, 5, 8), (5, 11, 9), cage), box((11, 5, 8), (12, 11, 9), cage)]
    return els


tex = {"particle": "atmos:block/bunker_lamp", "t": "atmos:block/bunker_lamp"}
model("bunker_lamp", tex, lamp(False))
model("bunker_lamp_ceiling", tex, lamp(True))
variants = {}
for d, r in ROT.items():
    variants[f"face=wall,facing={d}"] = {"model": "atmos:block/bunker_lamp"} | ({"y": r} if r else {})
    variants[f"face=ceiling,facing={d}"] = {"model": "atmos:block/bunker_lamp_ceiling"} | ({"y": r} if r else {})
    variants[f"face=floor,facing={d}"] = {"model": "atmos:block/bunker_lamp_ceiling", "x": 180, "y": r}
write(f"{assets}/blockstates/bunker_lamp.json", {"variants": variants})
item("bunker_lamp")
loot("bunker_lamp")

rim = {f: PIXEL for f in ("south", "east", "west", "up", "down")}
simple("exit_sign", {"s": "atmos:block/exit_sign"}, [element((1, 4, 14), (15, 12, 16), "s", emit=12, uv=rim | {"north": [1, 4, 15, 12]})])
simple("first_aid_cabinet", {"f": "atmos:block/first_aid_cabinet"}, [element((2, 1, 11), (14, 15, 16), "f", uv=rim | {"north": [2, 1, 14, 15]})])

for half in ("bottom", "top"):
    for hinge in ("left", "right"):
        for opened in ("", "_open"):
            write(f"{assets}/models/block/blast_door_{half}_{hinge}{opened}.json", {
                "parent": f"minecraft:block/door_{half}_{hinge}{opened}",
                "textures": {"bottom": "atmos:block/blast_door_bottom", "top": "atmos:block/blast_door_top"}})
variants = {}
for facing, y in {"east": 0, "south": 90, "west": 180, "north": 270}.items():
    for half, part in (("lower", "bottom"), ("upper", "top")):
        for hinge in ("left", "right"):
            for opened in (False, True):
                r = (y + (90 if hinge == "left" else 270)) % 360 if opened else y
                m = f"atmos:block/blast_door_{part}_{hinge}" + ("_open" if opened else "")
                variants[f"facing={facing},half={half},hinge={hinge},open={str(opened).lower()}"] = {"model": m} | ({"y": r} if r else {})
write(f"{assets}/blockstates/blast_door.json", {"variants": variants})
write(f"{assets}/models/item/blast_door.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "atmos:item/blast_door"}})
item("blast_door", "atmos:item/blast_door")
loot("blast_door", {"condition": "minecraft:block_state_property", "block": "atmos:blast_door", "properties": {"half": "lower"}})
