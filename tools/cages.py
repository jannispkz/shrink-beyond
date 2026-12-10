"""Builds the spawner, vault and copper grate models out of little cubes, one for every pixel of the cage, with a floor
inside.
Run with: uv run --with pillow tools/cages.py <minecraft client jar>

The walls have the same gaps that tiny players walk through, read from Rooms.java."""

import io
import json
import re
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).parent.parent
OUT = ROOT / "src/main/resources/assets/minecraft/models/block"
JAR = zipfile.ZipFile(sys.argv[1])

# Where pixel (column, row) of a wall's texture sits in the block, the same way a plain cube shows it.
PLACES = {
    "north": lambda c, r: (15 - c, 15 - r, 0),
    "south": lambda c, r: (c, 15 - r, 15),
    "east": lambda c, r: (15, 15 - r, 15 - c),
    "west": lambda c, r: (0, 15 - r, c),
    "up": lambda c, r: (c, 15, r),
    "down": lambda c, r: (c, 0, 15 - r),
}
# For every way a cube can face: the axis it faces along and which direction.
FACES = {"west": (0, -1), "east": (0, 1), "down": (1, -1), "up": (1, 1), "north": (2, -1), "south": (2, 1)}


def pattern(name):
    source = (ROOT / "src/main/java/shrinkbeyond/interact/Rooms.java").read_text()
    body = re.search(rf"String\[\] {name} = \{{(.*?)\}};", source, re.S).group(1)
    return re.findall(r'"([#.]{16})"', body)


def pixels(texture):
    data = JAR.read(f"assets/minecraft/textures/block/{texture}.png")
    image = Image.open(io.BytesIO(data)).convert("RGBA")
    return {(c, r): image.getpixel((c, r)) for r in range(16) for c in range(16)}


def voxels(textures, front, side, floor_height):
    """Every filled cube of the cage, with the texture pixel that colours it. The front is the north wall."""
    filled = {}
    floor = pixels(textures["bottom"])
    dark = min((at for at in floor if floor[at][3]), key=lambda at: sum(floor[at][:3]))
    for at, colour in floor.items():
        # The floor is solid: where the texture has a hole there is a dark plate.
        source = at if colour[3] else dark
        filled[PLACES["down"](*at)] = (textures["bottom"], source, floor[source])
    for wall in ("north", "south", "east", "west", "up"):
        key = "top" if wall == "up" else "front" if wall == "north" and "front" in textures else "side"
        texture = textures[key]
        gaps = front if wall == "north" else side
        for (c, r), colour in pixels(texture).items():
            if colour[3] and (wall == "up" or gaps[r][c] == "#"):
                filled.setdefault(PLACES[wall](c, r), (texture, (c, r), colour))
    # A vault stands on a thick base, with the same colours all the way up.
    for (x, _, z), cube in [item for item in filled.items() if item[0][1] == 0]:
        if 0 < x < 15 and 0 < z < 15:
            for y in range(1, floor_height):
                filled.setdefault((x, y, z), cube)
    return filled


def rectangles(cells):
    """Covers a set of flat cells with as few rectangles as it easily can."""
    left = set(cells)
    while left:
        u, v = min(left, key=lambda cell: (cell[1], cell[0]))
        width = 1
        while (u + width, v) in left:
            width += 1
        height = 1
        while all((u + i, v + height) in left for i in range(width)):
            height += 1
        left -= {(u + i, v + j) for i in range(width) for j in range(height)}
        yield u, v, width, height


def elements(filled, names, cull):
    # Faces that show, grouped by where they are and what colour they have.
    groups = {}
    for position, (texture, source, colour) in filled.items():
        for face, (axis, step) in FACES.items():
            next_to = list(position)
            next_to[axis] += step
            if tuple(next_to) not in filled:
                flat = tuple(position[i] for i in range(3) if i != axis)
                group = groups.setdefault((face, position[axis], texture, colour), {})
                group[flat] = source
    for (face, layer, texture, _), cells in sorted(groups.items()):
        axis, step = FACES[face]
        plane = layer + (step > 0)
        c, r = min(cells.values())
        for u, v, width, height in rectangles(cells):
            start, end = [u, v], [u + width, v + height]
            start.insert(axis, plane)
            end.insert(axis, plane)
            side = {"uv": [c, r, c + 1, r + 1], "texture": f"#{names[texture]}"}
            if cull and plane in (0, 16):
                side["cullface"] = face
            yield {"from": start, "to": end, "faces": {face: side}}


def model(name, textures, front, side=None, floor_height=1, cull=True):
    names = {texture: key for key, texture in textures.items()}
    shared = {key: f"minecraft:block/{texture}" for key, texture in textures.items() if names[texture] == key}
    shared["particle"] = f"minecraft:block/{textures['side']}"
    result = {"parent": "minecraft:block/block", "textures": shared, "elements": list(elements(voxels(textures, front, side or front, floor_height), names, cull))}
    (OUT / f"{name}.json").write_text(json.dumps(result, separators=(",", ":")) + "\n")
    print(name, len(result["elements"]), "faces")


OUT.mkdir(parents=True, exist_ok=True)
model("spawner", {"side": "spawner", "top": "spawner", "bottom": "spawner"}, pattern("CAGE"))
for path in JAR.namelist():
    found = re.fullmatch(r"assets/minecraft/models/block/(trial_spawner\w*)\.json", path)
    if found:
        textures = json.loads(JAR.read(path))["textures"]
        model(found[1], {key: textures[key].split("/")[-1] for key in ("side", "top", "bottom")}, pattern("TRIAL_CAGE"))
    found = re.fullmatch(r"assets/minecraft/models/block/(vault\w*)\.json", path)
    if found:
        textures = json.loads(JAR.read(path))["textures"]
        front = pattern("OMINOUS_VAULT_FRONT" if found[1].endswith("ominous") else "VAULT_FRONT")
        model(found[1], {key: textures[key].split("/")[-1] for key in ("side", "top", "bottom", "front")}, front, pattern("VAULT_SIDE"), 3)
for stage in ("", "exposed_", "weathered_", "oxidized_"):
    grate = f"{stage}copper_grate"
    # Grates do not draw the faces they share with each other, and here the two walls do not cover the same pixels.
    model(grate, {"side": grate, "top": grate, "bottom": grate}, pattern("GRATE"), cull=False)
