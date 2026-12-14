"""Builds the spawner, vault, copper grate and metal bar models out of little cubes, one for every pixel you see. Spawners
and vaults have a floor inside, grates are holed on every side.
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
# Grates and spawners only look like this close to a tiny player, see Cages.java.
CLOSE = ROOT / "src/main/resources/assets/shrinkbeyond/models/block/cage"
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
# A grate looks the same on all sides, and opposite sides line up so one can see straight through grates in a row.
THROUGH = PLACES | {
    "south": lambda c, r: (15 - c, 15 - r, 15),
    "east": lambda c, r: (15, 15 - r, c),
    "down": lambda c, r: (c, 0, r),
}
# For every way a cube can face: the axis it faces along and which direction.
FACES = {"west": (0, -1), "east": (0, 1), "down": (1, -1), "up": (1, 1), "north": (2, -1), "south": (2, 1)}
# Which way the texture runs across a face: right and then down, as positions in the block.
ACROSS = {
    "north": lambda x, y, z: (-x, -y), "south": lambda x, y, z: (x, -y),
    "west": lambda x, y, z: (z, -y), "east": lambda x, y, z: (-z, -y),
    "up": lambda x, y, z: (x, z), "down": lambda x, y, z: (x, -z),
}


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


def lattice(texture):
    """Every filled cube of a grate."""
    return {place(*at): (texture, at, colour) for place in THROUGH.values() for at, colour in pixels(texture).items() if colour[3]}


def rectangles(cells):
    """Covers the faces on one plane with rectangles in which every face keeps its own texture pixel. Tiny players see
    a fine grain in every pixel of a texture, which would be pulled long if one pixel covered several."""
    left = dict(cells)
    while left:
        u, v = min(left, key=lambda cell: (cell[1], cell[0]))
        c, r = left[u, v]
        best = None
        # The texture may run either way across the rectangle.
        for right, down in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
            fits = lambda i, j: left.get((u + i, v + j)) == (c + right * i, r + down * j)
            width = 1
            while fits(width, 0):
                width += 1
            height = 1
            while all(fits(i, height) for i in range(width)):
                height += 1
            if best is None or width * height > best[0] * best[1]:
                best = width, height, right, down
        width, height, right, down = best
        for i in range(width):
            for j in range(height):
                del left[u + i, v + j]
        uv = [c + (right < 0), r + (down < 0)]
        yield u, v, width, height, uv + [uv[0] + right * width, uv[1] + down * height]


def bars(texture):
    """The pieces of metal bars: the post in the middle that is always there, and the arms to the north and to the south
    of it. Turned, those are the arms to the east and to the west. The same cubes tiny players walk between."""
    colours = pixels(texture)
    post = {(x, y, z): (texture, (x, 15 - y), None) for x in (7, 8) for y in range(16) for z in (7, 8)}
    north, south = (
        {(x, y, z): (texture, (15 - z, 15 - y), None) for x in (7, 8) for y in range(16) for z in along if colours[15 - z, 15 - y][3]}
        for along in (range(7), range(9, 16))
    )
    return post, north, south


def elements(filled, names, cull, around):
    # Faces that show, grouped by the plane they are on and their texture.
    groups = {}
    for position, (texture, source, _) in filled.items():
        for face, (axis, step) in FACES.items():
            next_to = list(position)
            next_to[axis] += step
            if tuple(next_to) not in filled and tuple(next_to) not in around:
                groups.setdefault((face, position[axis], texture), {})[ACROSS[face](*position)] = source
    for (face, layer, texture), cells in sorted(groups.items()):
        axis, step = FACES[face]
        for u, v, width, height, uv in rectangles(cells):
            # The two corners of the rectangle, back as positions in the block.
            corners = []
            for across, down in ((u, v), (u + width - 1, v + height - 1)):
                corner = [0, 0, 0]
                corner[axis] = layer
                for i in (0, 1, 2):
                    if i != axis:
                        unit = [int(j == i) for j in range(3)]
                        right, below = ACROSS[face](*unit)
                        corner[i] = across * right + down * below
                corners.append(corner)
            start = [min(a, b) for a, b in zip(*corners)]
            end = [max(a, b) + 1 for a, b in zip(*corners)]
            start[axis] = end[axis] = layer + (step > 0)
            side = {"uv": uv, "texture": f"#{names[texture]}"}
            if face in cull and start[axis] in (0, 16):
                side["cullface"] = face
            yield {"from": start, "to": end, "faces": {face: side}}


def model(name, textures, filled, cull=tuple(FACES), around=(), out=OUT):
    names = {texture: key for key, texture in textures.items()}
    shared = {key: f"minecraft:block/{texture}" for key, texture in textures.items() if names[texture] == key}
    shared["particle"] = f"minecraft:block/{textures['side']}"
    result = {"parent": "minecraft:block/block", "textures": shared, "elements": list(elements(filled, names, cull, around))}
    (out / f"{name}.json").write_text(json.dumps(result, separators=(",", ":")) + "\n")
    print(name, len(result["elements"]), "faces")


OUT.mkdir(parents=True, exist_ok=True)
CLOSE.mkdir(parents=True, exist_ok=True)
spawner = {"side": "spawner", "top": "spawner", "bottom": "spawner"}
model("spawner", spawner, voxels(spawner, pattern("CAGE"), pattern("CAGE"), 1), out=CLOSE)
for path in JAR.namelist():
    found = re.fullmatch(r"assets/minecraft/models/block/(trial_spawner\w*)\.json", path)
    if found:
        textures = json.loads(JAR.read(path))["textures"]
        textures = {key: textures[key].split("/")[-1] for key in ("side", "top", "bottom")}
        model(found[1], textures, voxels(textures, pattern("TRIAL_CAGE"), pattern("TRIAL_CAGE"), 1), out=CLOSE)
    found = re.fullmatch(r"assets/minecraft/models/block/(vault\w*)\.json", path)
    if found:
        textures = json.loads(JAR.read(path))["textures"]
        front = pattern("OMINOUS_VAULT_FRONT" if found[1].endswith("ominous") else "VAULT_FRONT")
        textures = {key: textures[key].split("/")[-1] for key in ("side", "top", "bottom", "front")}
        model(found[1], textures, voxels(textures, front, pattern("VAULT_SIDE"), 3))
for stage in ("", "exposed_", "weathered_", "oxidized_"):
    grate = f"{stage}copper_grate"
    # Grates do not draw the faces they share with each other, and here the two walls do not cover the same pixels.
    model(grate, {"side": grate, "top": grate, "bottom": grate}, lattice(grate), cull=(), out=CLOSE)

states = ROOT / "src/main/resources/assets/minecraft/blockstates"
states.mkdir(parents=True, exist_ok=True)
for name in ("iron_bars", "copper_bars", "exposed_copper_bars", "weathered_copper_bars", "oxidized_copper_bars"):
    post, north, south = bars(name)
    metal = {"side": name}
    # Only the ends of an arm are hidden by what it meets: bars above or below need not cover them.
    model(f"{name}_post_ends", metal, post, cull=())
    model(f"{name}_side", metal, north, cull=("north",), around=post)
    model(f"{name}_side_alt", metal, south, cull=("south",), around=post)
    # The post is always there, so the game's extra pieces for lone posts and the ends of rows are left out.
    parts = [{"apply": {"model": f"minecraft:block/{name}_post_ends"}}]
    for side, piece, turn in (("north", "side", 0), ("east", "side", 90), ("south", "side_alt", 0), ("west", "side_alt", 90)):
        apply = {"model": f"minecraft:block/{name}_{piece}"} | ({"y": turn} if turn else {})
        parts.append({"when": {side: "true"}, "apply": apply})
    (states / f"{name}.json").write_text(json.dumps({"multipart": parts}, indent=2) + "\n")
