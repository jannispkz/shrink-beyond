"""Hand-built pixel art icon, 64x64 RGBA: a tiny Steve sitting in the middle of a grass block."""
import math, os, random, struct, sys, zlib

OUT = sys.argv[1]
SIZE = sys.argv[2] if len(sys.argv) > 2 else "small"  # "small" or "tiny"
N = 64


def png(path, px, w, h):
    raw = b"".join(b"\x00" + bytes(c for p in px[y * w:(y + 1) * w] for c in p) for y in range(h))
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


rnd = random.Random(21)
GRASS = [[rnd.choices([(106, 170, 58), (90, 150, 48), (124, 186, 70), (78, 134, 42)], [5, 3, 2, 1])[0]
          for _ in range(16)] for _ in range(16)]
DIRT = [[rnd.choices([(134, 94, 62), (116, 80, 52), (152, 108, 72), (98, 68, 46), (120, 112, 104)],
                     [5, 3, 2, 2, 1])[0] for _ in range(16)] for _ in range(16)]
OUTLINE = (22, 20, 38)

canvas = {}


def composite(layer, outline=True):
    """Puts a layer on the canvas, with a dark outline around its shape."""
    if outline:
        for (x, y) in layer:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + dx, y + dy) not in layer:
                    canvas[(x + dx, y + dy)] = OUTLINE
    canvas.update(layer)


def solve(p, o, eu, ev):
    det = eu[0] * ev[1] - eu[1] * ev[0]
    dx, dy = p[0] - o[0], p[1] - o[1]
    return (dx * ev[1] - dy * ev[0]) / det, (eu[0] * dy - eu[1] * dx) / det


# --- The grass block, with the proportions of a real Minecraft block icon ---
# Half as wide as 26 pixels, so the sides are 32 pixels tall (a cube seen from 30 degrees above).
TOP, LEFT, MID, SIDE = (32, 3), (6, 16), (32, 29), 32
block = {}
for y in range(N):
    for x in range(N):
        p = (x + 0.5, y + 0.5)
        u, v = solve(p, TOP, (26, 13), (-26, 13))
        if 0 <= u < 1 and 0 <= v < 1:
            block[(x, y)] = GRASS[int(v * 8)][int(u * 8)]
            continue
        for origin, eu, light, shift in ((LEFT, (26, 13), 0.82, 0), (MID, (26, -13), 0.62, 8)):
            u, v = solve(p, origin, eu, (0, SIDE))
            if 0 <= u < 1 and 0 <= v < 1:
                col, row = int(u * 8) + shift, int(v * 8)
                overhang = 2 + (col * 7 + shift) % 3  # how far the grass hangs down, in 16ths
                c = GRASS[row][col] if v * 16 < overhang else DIRT[row][col]
                block[(x, y)] = shade(c, light)
                break
composite(block)

STEVE = {
    "H": (68, 44, 24), "S": (198, 146, 108), "W": (240, 240, 240), "E": (78, 56, 140),
    "N": (160, 108, 76), "M": (106, 64, 40), "C": (36, 176, 176), "c": (26, 140, 142),
    "P": (72, 62, 166), "p": (52, 44, 128), "G": (96, 96, 104),
}
# Sitting on the grass, facing us, legs stretched out and hands on the ground
SITTING = {
    "small": [
        "..HHHHHH..",
        "..HHHHHH..",
        "..HSSSSH..",
        "..WESSEW..",
        "..SSNNSS..",
        "..SMMMMS..",
        ".CCCCCCCC.",
        "CCcCCCCcCC",
        "SScCCCCcSS",
        "S.PPPPPP.S",
        "..PPppPP..",
        ".PPP..PPP.",
        ".GGG..GGG.",
    ],
    "tiny": [
        "HHHHH",
        "HSSSH",
        "WESEW",
        "SSNSS",
        "SMMMS",
        "CCCCC",
        "SCCCS",
        "SPPPS",
        "PP.PP",
        "GG.GG",
    ],
}[SIZE]
w, h = len(SITTING[0]), len(SITTING)
X0, Y0 = 32 - w // 2, 16 - h // 2
# His shadow on the grass
for y in range(Y0 + h - 5, Y0 + h + 2):
    for x in range(X0 - 3, X0 + w + 3):
        if ((x + 0.5 - 32) / (w * 0.75)) ** 2 + ((y + 0.5 - (Y0 + h - 1.5)) / (h * 0.2)) ** 2 < 1 and (x, y) in block:
            canvas[(x, y)] = shade(canvas[(x, y)], 0.76)
composite({(X0 + k, Y0 + r): STEVE[ch] for r, row in enumerate(SITTING) for k, ch in enumerate(row) if ch in STEVE})

out = [canvas.get((x, y)) for y in range(N) for x in range(N)]
out = [(c + (255,)) if c else (0, 0, 0, 0) for c in out]
png(os.path.join(OUT, f"pixel-icon-{SIZE}.png"), out, N, N)
