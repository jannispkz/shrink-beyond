"""Draws all textures of the mod. Run with: uv run --with pillow --with numpy tools/textures.py"""

import json
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).parent.parent / "src/main/resources/assets/shrinkbeyond/textures"


def save(name, pixels):
    path = OUT / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    pixels = np.clip(pixels, 0, 255).astype(np.uint8)
    Image.fromarray(pixels, "RGBA" if pixels.shape[2] == 4 else "RGB").save(path)


def noise(size, cells, seed):
    """Smooth noise from 0 to 1 that repeats at the edges."""
    grid = np.random.default_rng(seed).random((cells, cells))
    at = np.arange(size) * cells / size
    low = at.astype(int)
    blend = at - low
    blend = blend * blend * (3 - 2 * blend)
    rows = grid[low] * (1 - blend)[:, None] + grid[(low + 1) % cells] * blend[:, None]
    return rows[:, low] * (1 - blend) + rows[:, (low + 1) % cells] * blend


def mix(colours, amount):
    """Picks from a list of colours, one for every value from 0 to 1."""
    colours = np.array(colours, dtype=float)
    at = np.clip(amount, 0, 1) * (len(colours) - 1)
    low = np.minimum(at.astype(int), len(colours) - 2)
    part = (at - low)[..., None]
    return colours[low] * (1 - part) + colours[low + 1] * part


def steps(values, count):
    """A few flat shades look more like Minecraft than a smooth blend."""
    return np.round(values * (count - 1)) / (count - 1)


def blocks():
    save("block/hole", np.zeros((16, 16, 3)))

    goo = noise(16, 4, 1) * 0.6 + noise(16, 8, 2) * 0.4
    goo = (goo - goo.min()) / np.ptp(goo)
    save("block/goo", mix([(58, 8, 12), (96, 16, 18), (132, 24, 24), (176, 44, 34)], steps(goo, 6)))

    # The colour of the biome is added in the game.
    leaf = noise(16, 8, 8) * 0.6 + noise(16, 4, 9) * 0.4
    leaf = (leaf - leaf.min()) / np.ptp(leaf)
    save("block/leaf", mix([(132, 132, 132), (166, 166, 166), (196, 196, 196)], steps(leaf, 5)))

    cell = noise(16, 4, 3) * 0.7 + noise(16, 8, 4) * 0.3
    cell = (cell - cell.min()) / np.ptp(cell)
    save("block/red_cell", mix([(150, 18, 22), (184, 28, 30), (206, 44, 42), (226, 74, 64)], steps(cell, 5)))
    save("block/core", mix([(96, 40, 130), (140, 62, 176), (196, 104, 214), (246, 176, 240)], steps(1 - cell, 6)))

    skin = noise(16, 4, 5)
    edge = np.zeros((16, 16))
    edge[[0, 15], :] = edge[:, [0, 15]] = 1
    membrane = np.dstack([mix([(244, 150, 160), (255, 196, 196)], steps(skin, 4)), 70 + 60 * steps(skin, 3) + 20 * edge])
    save("block/membrane", membrane)

    for name, seed, colours, ink in [
        ("ochre", 20, [(176, 122, 44), (198, 144, 58), (214, 164, 78)], (112, 70, 24)),
        ("amber", 30, [(190, 98, 38), (210, 118, 50), (226, 142, 70)], (124, 52, 20)),
        ("cream", 40, [(206, 178, 124), (222, 196, 146), (236, 214, 170)], (150, 108, 62)),
    ]:
        sponge = mix(colours, steps(noise(16, 8, seed) * 0.6 + noise(16, 4, seed + 1) * 0.4, 6))
        for x, y in [(2, 2), (3, 2), (4, 3), (12, 6), (12, 7), (6, 13), (7, 13), (8, 12), (1, 9), (14, 14), (14, 1), (15, 1)]:
            sponge[y, x] = ink
        for x, y in [(7, 5), (8, 5), (6, 6), (9, 6), (6, 7), (9, 7), (7, 8), (8, 8), (3, 11), (4, 11), (2, 12), (5, 12), (3, 13), (4, 13)]:
            sponge[y, x] = (np.array(ink) * 0.7 + sponge[y, x] * 0.3)
        save(f"block/{name}_sponge", sponge)

    for name, seed, colours in [
        ("red", 110, [(170, 20, 34), (206, 34, 44), (236, 64, 62), (255, 132, 110)]),
        ("blue", 120, [(24, 40, 160), (36, 66, 204), (62, 108, 238), (130, 178, 255)]),
        ("golden", 130, [(190, 110, 20), (226, 148, 34), (248, 186, 62), (255, 226, 140)]),
    ]:
        save(f"block/{name}_marble", mix(colours, steps(noise(16, 2, seed) * 0.75 + noise(16, 8, seed + 1) * 0.25, 7)))

    # The colours of the rainbow are added in the game.
    threads = (np.indices((16, 16)).sum(axis=0) % 8) / 7
    save("block/string", mix([(176, 176, 176), (255, 255, 255)], steps(np.abs(threads * 2 - 1), 5)))
    foam = np.zeros((16, 16))
    for x, y, radius in [(4, 4, 3.4), (11, 3, 2.4), (13, 9, 3.0), (7, 11, 3.6), (1, 12, 2.2), (9, 7, 1.6)]:
        across, down = np.indices((16, 16))[::-1]
        away = np.hypot((across - x + 8) % 16 - 8, (down - y + 8) % 16 - 8)
        foam = np.maximum(foam, np.where(away < radius, 1 - np.abs(away - radius + 0.8) / 1.2, 0))
    save("block/foam", mix([(232, 232, 236), (255, 255, 255)], steps(np.clip(foam, 0, 1), 4)))

    save("block/white", np.full((16, 16, 3), 255))
    save("block/light", mix([(255, 188, 54), (255, 214, 106), (255, 238, 170)], steps(noise(16, 4, 140), 5)))
    zero = ["..####..", ".##..##.", ".##..##.", ".##..##.", ".##..##.", ".##..##.", ".##..##.", "..####.."]
    one = ["...##...", "..###...", ".####...", "...##...", "...##...", "...##...", "...##...", ".######."]
    for kind in range(6):
        random = np.random.default_rng(150 + kind)
        strip = np.zeros((32, 16, 3))
        for frame, digit in enumerate([zero, one]):
            for row, line in enumerate(digit):
                for column, dot in enumerate(line):
                    if dot == "#":
                        strip[frame * 16 + 4 + row, 4 + column] = (70, 255, 120) if row < 5 else (40, 206, 86)
        strip[:, 0] = strip[[0, 16]] = (4, 26, 10)
        save(f"block/number_{kind}", strip)
        frames = [{"index": (i + kind) % 2, "time": int(random.integers(10, 90))} for i in range(6)]
        (OUT / f"block/number_{kind}.png.mcmeta").write_text(json.dumps({"animation": {"frames": frames}}, indent=2) + "\n")


def sheet():
    return np.zeros((128, 128, 4))


def paint(pixels, x, y, width, height, colours, seed, alpha=255, grain=8):
    """Fills a part of a sheet with patches of a few colours."""
    blotches = noise(128, 128 // grain, seed) * 0.6 + noise(128, 64, seed + 1) * 0.4
    part = np.tile(mix(colours, steps((blotches - blotches.min()) / np.ptp(blotches), 7)), (1, 2, 1))[y : y + height, x : x + width]
    pixels[y : y + height, x : x + width, :3] = part
    pixels[y : y + height, x : x + width, 3] = alpha


def eyes(pixels, x, y):
    paint(pixels, x, y, 8, 6, [(14, 14, 20), (30, 28, 38)], 1)
    pixels[y + 1, x + 1] = pixels[y + 1, x + 2] = (250, 250, 250, 255)


def microbes():
    rod = sheet()
    paint(rod, 0, 0, 92, 44, [(70, 160, 60), (104, 196, 84), (150, 226, 120)], 50, 150)
    paint(rod, 0, 44, 34, 14, [(88, 180, 70), (134, 216, 108)], 51, 165)
    paint(rod, 100, 0, 12, 8, [(150, 226, 120), (180, 240, 150)], 52)
    paint(rod, 0, 70, 50, 24, [(30, 92, 60), (44, 122, 74), (214, 236, 140)], 53, grain=4)
    paint(rod, 64, 70, 14, 8, [(236, 220, 120), (250, 244, 180)], 54)
    paint(rod, 0, 100, 16, 8, [(104, 196, 84), (190, 244, 160)], 55)
    eyes(rod, 40, 44)
    save("entity/rod_bacterium", rod)

    balls = sheet()
    paint(balls, 0, 0, 36, 20, [(196, 140, 34), (230, 178, 56), (250, 214, 110)], 60, grain=4)
    eyes(balls, 64, 0)
    save("entity/ball_bacteria", balls)

    spiral = sheet()
    paint(spiral, 0, 0, 30, 14, [(90, 38, 132), (126, 60, 170), (168, 92, 206)], 70, grain=4)
    paint(spiral, 0, 20, 30, 14, [(160, 70, 180), (206, 106, 210), (240, 160, 232)], 71, grain=4)
    save("entity/spiral_bacterium", spiral)

    phage = sheet()
    paint(phage, 0, 0, 40, 18, [(54, 128, 150), (84, 168, 186), (150, 214, 222)], 80, grain=4)
    paint(phage, 0, 24, 30, 22, [(66, 146, 168), (110, 190, 204), (176, 228, 232)], 81, grain=4)
    paint(phage, 40, 0, 24, 8, [(44, 62, 80), (70, 92, 112)], 82)
    paint(phage, 64, 0, 32, 10, [(44, 62, 80), (70, 92, 112)], 83)
    paint(phage, 64, 24, 16, 14, [(120, 140, 156), (150, 170, 184)], 84)
    phage[28:38:2, 64:80, :3] *= 0.6
    paint(phage, 40, 24, 8, 8, [(230, 80, 70), (250, 130, 110)], 85)
    paint(phage, 0, 50, 40, 20, [(60, 80, 98), (96, 118, 136)], 86)
    save("entity/phage", phage)


def car():
    red = [(168, 24, 22), (196, 34, 30), (214, 50, 42)]
    body = np.concatenate([sheet(), sheet()], axis=1)
    for x, y, width, height in [(0, 0, 132, 54), (134, 0, 64, 20), (134, 22, 60, 35), (200, 0, 46, 12)]:
        paint(body, x, y, width, height, red, 90, grain=16)
    paint(body, 0, 56, 42, 4, [(40, 40, 46), (60, 60, 68)], 91)
    paint(body, 0, 60, 6, 10, [(40, 40, 46), (60, 60, 68)], 91)
    paint(body, 10, 60, 12, 6, [(250, 226, 130), (255, 246, 196)], 92)
    paint(body, 24, 60, 16, 6, [(50, 50, 56), (90, 90, 98)], 93, grain=4)
    paint(body, 42, 60, 44, 6, [(120, 122, 130), (160, 162, 170)], 94)
    paint(body, 0, 72, 44, 12, [(70, 44, 26), (92, 60, 36)], 95)
    paint(body, 0, 88, 28, 16, [(26, 26, 30), (46, 46, 52)], 96)
    paint(body, 30, 88, 16, 8, [(150, 152, 160), (196, 198, 206)], 97)
    save("entity/toy_car", body)

    picture = [
        "................",
        "................",
        "................",
        "......kkkkkk....",
        ".....k.....k....",
        ".....k.b...k....",
        "....kk.bb..kk...",
        ".rrrrrrrrrrrrrr.",
        "yrRRRRRrRRRRRRr.",
        "yrRRRRRrRRRRRRr.",
        "rrrkkkrrrrkkkrr.",
        "ggkkkkkrrkkkkkg.",
        "..kkgkk..kkgkk..",
        "..kkkkk..kkkkk..",
        "...kkk....kkk...",
        "................",
    ]
    colours = {".": (0, 0, 0, 0), "k": (34, 34, 40, 255), "r": (150, 22, 20, 255), "R": (206, 42, 36, 255), "y": (255, 232, 140, 255), "g": (160, 162, 170, 255), "b": (92, 60, 36, 255)}
    save("item/toy_car", np.array([[colours[pixel] for pixel in row] for row in picture]))


EGGS = {
    "rod_bacterium": (
        {"k": (28, 78, 32), "W": (216, 250, 190), "L": (150, 226, 120), "M": (104, 196, 84), "D": (66, 148, 58), "N": (34, 108, 62), "h": (134, 216, 108)},
        [
            "................",
            "......kkkk......",
            "..h..kLLMMk..h..",
            "...hkLLMMMMkh...",
            "....kLWLMMMk....",
            "..hkLLLMMNMMkh..",
            "...kLLMMMNMDk...",
            ".h.kLMMNMMMDk.h.",
            "..hkMMMNMMMDkh..",
            "...kMMMMMNMDk...",
            ".h.kMNMMMNDDk.h.",
            "..hkMNMMMMDDkh..",
            "....kDMMDDDk....",
            ".....kkkkkk.hh..",
            ".........h.h..h.",
            "..........h.....",
        ],
    ),
    "ball_bacteria": (
        {"k": (122, 78, 16), "W": (255, 246, 196), "L": (255, 222, 122), "M": (236, 184, 60), "D": (200, 144, 36)},
        [
            "................",
            "......kkkk......",
            ".....kLLMMk.....",
            "....kLWLMMMk....",
            "....kLLMMMMk....",
            "...kkMMMMMDkk...",
            "..kLLkDMMDkLMk..",
            ".kLWLMkDDkLLMMk.",
            ".kLLMMMkkLWLMMk.",
            ".kLMMMMkkLLMMDk.",
            ".kMMMMDkkMMMMDk.",
            ".kMMMDDkkMMMDDk.",
            "..kDDDk..kDDDk..",
            "...kkk....kkk...",
            "................",
            "................",
        ],
    ),
    "spiral_bacterium": (
        {"k": (50, 18, 78), "P": (240, 160, 232), "p": (206, 106, 210), "M": (126, 60, 170), "D": (90, 38, 132)},
        [
            "................",
            "......kkkk......",
            ".....kPPpMk.....",
            "....kPpMMMMk....",
            "....kMMMMPPk....",
            "...kMMMPPPpMk...",
            "...kMPPPpMMDk...",
            "...kPPpMMMMPk...",
            "..kPpMMMMPPPDk..",
            "..kMMMMPPPpMDk..",
            "..kMMPPPpMMDDk..",
            "..kPPPpMMMDPDk..",
            "...kpMMMDPPDk...",
            "....kkDPPDkk....",
            "......kkkk......",
            "................",
        ],
    ),
    "phage": (
        {"k": (28, 66, 84), "W": (236, 252, 252), "L": (170, 226, 232), "M": (100, 182, 200), "D": (62, 138, 160), "s": (44, 62, 80), "g": (150, 170, 184)},
        [
            "................",
            ".......kk.......",
            "......kLMk......",
            ".....kLLMMk.....",
            "....kLLLMMMk....",
            "...kLLLWMMMMk...",
            "...kkLLLMMMkk...",
            "...kMkkkkkkDk...",
            "...kMMMMDDDDk...",
            "....kMMMDDDk....",
            ".....kMMDDk.....",
            "..s...kkkk...s..",
            ".s.s..sggs..s.s.",
            "s...s.sggs.s...s",
            "s....ssggss....s",
            "s......gg......s",
        ],
    ),
}


def eggs():
    for name, (colours, picture) in EGGS.items():
        save(f"item/{name}_spawn_egg", np.array([[(*colours[pixel], 255) if pixel in colours else (0, 0, 0, 0) for pixel in row] for row in picture]))


blocks()
microbes()
eggs()
car()
