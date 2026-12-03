import json
import sys
from pathlib import Path

FACES = ("north", "south", "east", "west", "up", "down")


def box(frm, to, tex, faces=None, rot=None, light=None):
    faces = faces or {}
    el = {"from": list(frm), "to": list(to), "faces": {}}
    for f in FACES:
        t = faces.get(f, tex)
        if t is None:
            continue
        face = {"texture": "#" + t}
        if f == "down" and frm[1] == 0:
            face["cullface"] = "down"
        el["faces"][f] = face
    if rot is not None:
        el["rotation"] = {"origin": [8, (frm[1] + to[1]) / 2, 8], "axis": "y", "angle": rot}
    if light:
        el["light_emission"] = light
    return el


def octagon(y0, y1, r, tex, cap=None):
    faces = {"up": cap or tex, "down": cap or tex}
    w = round(r * 0.65 * 2) / 2
    return [box((8 - r, y0, 8 - w), (8 + r, y1, 8 + w), tex, faces),
            box((8 - w, y0, 8 - r), (8 + w, y1, 8 + r), tex, faces)]


def model(textures, elements, particle):
    tex = {k: "atmos:block/" + v for k, v in textures.items()}
    tex["particle"] = "atmos:block/" + particle
    return {"parent": "minecraft:block/block", "textures": tex, "elements": elements}


def siren_base(on):
    return model({"metal": "siren_metal", "bottom": "metal_bottom", "stator": "siren_stator", "roof": "siren_roof",
                  "lamp": "siren_lamp_on" if on else "siren_lamp"}, [
        box((3, 0, 3), (13, 1, 13), "metal", {"down": "bottom"}),
        box((7, 1, 7), (9, 3, 9), "metal"),
        *octagon(3, 8, 3.5, "metal"),
        box((11, 5, 7), (12, 7, 9), "lamp", light=15 if on else None),
        *octagon(8, 13, 6, "stator", cap="metal"),
        *octagon(13, 14, 7, "roof"),
        *octagon(14, 15, 5, "roof"),
        box((7, 15, 7), (9, 16, 9), "metal"),
    ], "siren_metal")


def siren_head():
    return model({"rotor": "siren_rotor"}, [box((3.5, 8.5, 3.5), (12.5, 12.5, 12.5), "rotor")], "siren_rotor")


def siren_us_base(on):
    return model({"metal": "siren_metal", "bottom": "metal_bottom", "lamp": "siren_lamp_on" if on else "siren_lamp"}, [
        box((3, 0, 3), (13, 1, 13), "metal", {"down": "bottom"}),
        *octagon(1, 5, 3, "metal"),
        box((5, 2, 10), (7, 4, 11), "lamp", light=15 if on else None),
    ], "siren_metal")


def siren_us_head():
    return model({"paint": "siren_us_paint", "inner": "siren_horn_inner"}, [
        *octagon(5, 10, 4, "paint"),
        box((7, 10, 7), (9, 11, 9), "paint"),
        box((11, 6, 6), (13, 10, 10), "paint"),
        box((13, 5, 5), (15, 11, 11), "paint"),
        box((15, 3.5, 3.5), (16, 12.5, 12.5), "paint", {"east": "inner"}),
    ], "siren_us_paint")


def siren_pneumatic_base(on):
    return model({"panel": "siren_pneumatic_panel", "bottom": "metal_bottom", "metal": "siren_metal",
                  "lamp": "siren_lamp_on" if on else "siren_lamp"}, [
        box((2, 0, 2), (14, 6, 14), "panel", {"down": "bottom", "up": "metal"}),
        box((12, 4, 1), (14, 6, 2), "lamp", light=15 if on else None),
        box((7, 6, 7), (9, 7, 9), "metal"),
    ], "siren_pneumatic_panel")


def siren_pneumatic_head():
    els = [box((4, 7, 3), (8, 15, 13), "panel")]
    for y in (7, 11):
        for z in (3, 8):
            els.append(box((8, y, z), (16, y + 4, z + 5), "panel", {"east": "grid"}))
    return model({"panel": "siren_pneumatic_panel", "grid": "siren_pneumatic_grid"}, els, "siren_pneumatic_panel")


def radar():
    els = [box((1, 0, 1), (15, 2, 15), "concrete")]
    for x, z in ((3, 3), (12, 3), (3, 12), (12, 12)):
        els.append(box((x, 2, z), (x + 1, 8, z + 1), "metal"))
    els += [
        box((2, 8, 2), (14, 9, 14), "metal"),
        *octagon(9, 10, 4.5, "dome"),
        *octagon(10, 11, 5.5, "dome"),
        *octagon(11, 13, 6, "dome"),
        *octagon(13, 14, 5.5, "dome"),
        *octagon(14, 15, 4.5, "dome"),
        *octagon(15, 16, 3, "dome"),
    ]
    return model({"concrete": "radar_concrete", "metal": "siren_metal", "dome": "radar_dome"}, els, "radar_dome")


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def main(root):
    root = Path(root)
    models = root / "models/block"
    for name, base, head in (("siren", siren_base, siren_head), ("siren_us", siren_us_base, siren_us_head),
                             ("siren_pneumatic", siren_pneumatic_base, siren_pneumatic_head)):
        write(models / f"{name}.json", base(False))
        write(models / f"{name}_on.json", base(True))
        write(models / f"{name}_head.json", head())
        write(root / f"blockstates/{name}.json", {"variants": {
            "powered=false": {"model": f"atmos:block/{name}"},
            "powered=true": {"model": f"atmos:block/{name}_on"}}})
        write(root / f"blockstates/{name}_head.json", {"variants": {"": {"model": f"atmos:block/{name}_head"}}})
        write(root / f"items/{name}.json", {"model": {"type": "minecraft:composite", "models": [
            {"type": "minecraft:model", "model": f"atmos:block/{name}"},
            {"type": "minecraft:model", "model": f"atmos:block/{name}_head"}]}})
    write(models / "radar.json", radar())


if __name__ == "__main__":
    main(sys.argv[1])
