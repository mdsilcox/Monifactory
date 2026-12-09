"""Draws the resource systems' item and casing textures: original pixel art for this fork, kept as a script so it
can be rebuilt and tweaked.

Every texture is drawn here: hand-placed 16x16 pixel grids (ASCII rows, one character per pixel) and small shape
functions (the drill cone, the anchor ring), shaded with ramps built from each casing's GregTech material color.
The planet samples composite Ad Astra's own stone texture into the rock inside each capsule, and the Mk II star
lifter casing lays heat-shield tiles over GT's animated infinity texture.

    python draw_textures.py <ad_astra jar> <repo root> [--preview <png>]

Needs Pillow. Outputs are committed. Casings: one PNG, its ldlib connected-texture sheet (<id>_ctm.png) and its
.mcmeta per entry of casings.json (the ids and material colors come from there). A casing is an interior that tiles
plus a frame (one strip per side, outermost pixel first). The ctm sheet's four 16x16 quadrants are the states
ldlib needs for each 8x8 corner of a face: top left all connected (interior only), top right connected up and down
(left and right strips), bottom left connected sideways (top and bottom strips), bottom right connected both ways
but not diagonally (corner caps only). --preview draws every texture large, with a connected wall of each casing.
"""
import colorsys
import io
import json
import math
import sys
import zipfile
import zlib
from pathlib import Path

from PIL import Image, ImageDraw

CASING_OUT = "kubejs/assets/kubejs/textures/block/forkres/casing"
ITEM_OUT = "kubejs/assets/kubejs/textures/item"
INFINITY = "kubejs/assets/gtceu/textures/block/material_sets/infinity/block.png"
N = 16

# ---------------------------------------------------------------------------------------------------------------
# Colors


def rgba(h: int, a: int = 255) -> tuple:
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, a)


def scale(c: tuple, f: float) -> tuple:
    return tuple(max(0, min(255, round(v * f))) for v in c[:3]) + (c[3],)


def mix(a: tuple, b: tuple, t: float) -> tuple:
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(4))


def ramp(color: int, lo: float = 0.30, hi: float = 0.64) -> dict:
    """Six shades '0' (outline) to '5' (highlight) around a material color. The base lightness is clamped to
    [lo, hi] so pale and near-black materials still get a readable ramp. Shadows lean cool, highlights warm."""
    r, g, b, _ = rgba(color)
    h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
    chroma = s * (1 - abs(2 * l - 1))  # kept when the lightness moves, so a pale steel stays pale gray
    l = min(max(l, lo), hi)
    s = min(1.0, chroma / max(0.01, 1 - abs(2 * l - 1)))
    out = {}
    for i, dl in enumerate((-0.27, -0.18, -0.09, 0.0, 0.10, 0.20)):
        if s > 0.06:
            target = 0.66 if dl < 0 else 0.13
            delta = ((target - h + 0.5) % 1) - 0.5
            hh, ss = h + delta * abs(dl) * 0.35, min(1.0, s * (1.12 if dl < 0 else 0.92))
        else:
            hh, ss = 0.64, s + (0.07 if dl < 0 else 0.03)
        rr, gg, bb = colorsys.hls_to_rgb(hh % 1, min(max(l + dl, 0.05), 0.96), ss)
        out[str(i)] = (round(rr * 255), round(gg * 255), round(bb * 255), 255)
    return out


def noise(x: int, y: int, salt: int, amt: int) -> int:
    h = ((x % N) * 73856093 ^ (y % N) * 19349663 ^ salt * 83492791) & 0xFFFFFF
    h = (h ^ (h >> 7)) * 2654435761 & 0xFFFF
    return (h % (2 * amt + 1)) - amt


def jitter(c: tuple, x: int, y: int, salt: int, amt: int = 5) -> tuple:
    d = noise(x, y, salt, amt)
    return tuple(max(0, min(255, v + d)) for v in c[:3]) + (c[3],)


# Accent palettes, shared by the designs
VOID = {"W": rgba(0xFFD8FF), "V": rgba(0xE07EFF), "v": rgba(0xA040E0), "u": rgba(0x4A1678), "n": rgba(0x220A3A)}
GREEN = {"G": rgba(0xB8FFC8), "g": rgba(0x52D878), "q": rgba(0x1E6E3C)}
GOLD = {"O": rgba(0xFFE27A), "o": rgba(0xD6A23A), "p": rgba(0x825A1E)}
EMBER = {"F": rgba(0xFFD678), "f": rgba(0xFF8C28), "r": rgba(0x962F10), "s": rgba(0x46180C)}
GLINT = {"k": (255, 255, 255, 170), "K": (255, 255, 255, 95)}

# ---------------------------------------------------------------------------------------------------------------
# Grids


def grid(src, pal: dict, salt: int = 0, rough: str = "3", amt: int = 5) -> list:
    """16x16 colors from ASCII rows or a function (x, y) -> char. '.' is transparent; chars in `rough` get a
    little per-pixel noise (brushed metal)."""
    rows = [[src(x, y) for x in range(N)] for y in range(N)] if callable(src) else src
    assert len(rows) == N, f"{len(rows)} rows"
    out = []
    for y, row in enumerate(rows):
        assert len(row) == N, f"row {y} has {len(row)} pixels: {row!r}"
        line = []
        for x, ch in enumerate(row):
            if ch == ".":
                line.append((0, 0, 0, 0))
                continue
            c = pal[ch] if not callable(pal[ch]) else pal[ch](x, y)
            line.append(jitter(c, x, y, salt, amt) if ch in rough else c)
        out.append(line)
    return out


def to_image(g: list) -> Image.Image:
    img = Image.new("RGBA", (len(g[0]), len(g)))
    img.putdata([c for row in g for c in row])
    return img


def copy(g: list) -> list:
    return [list(r) for r in g]


def outline(g: list, color: tuple) -> list:
    """Adds a 1px outline (4-neighbors) around the opaque pixels."""
    out = copy(g)
    for y in range(N):
        for x in range(N):
            if g[y][x][3]:
                continue
            if any(0 <= x + dx < N and 0 <= y + dy < N and g[y + dy][x + dx][3] > 200
                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out[y][x] = color
    return out


# ---------------------------------------------------------------------------------------------------------------
# Casings: interior + frame -> base texture and ldlib connected-texture sheet


class Frame:
    """Strips per side, outermost first: each strip is 16 colors along the side (left to right, top to bottom)."""

    def __init__(self, top, bottom, left, right, caps=None):
        self.top, self.bottom, self.left, self.right = top, bottom, left, right
        self.w = len(top)
        self.caps = caps  # optional w x w colors for every corner cap, drawn as seen at the top left corner

    def paint_h(self, g):
        for d in range(self.w):
            for x in range(N):
                g[d][x] = self.top[d][x]
                g[N - 1 - d][x] = self.bottom[d][x]

    def paint_v(self, g):
        for d in range(self.w):
            for y in range(N):
                g[y][d] = self.left[d][y]
                g[y][N - 1 - d] = self.right[d][y]

    def paint_caps(self, g):
        w = self.w
        for top in (True, False):
            for left in (True, False):
                for dy in range(w):
                    for dx in range(w):
                        x = dx if left else N - 1 - dx
                        y = dy if top else N - 1 - dy
                        if self.caps:
                            c = self.caps[dy][dx]
                        elif dy < dx or (dy == dx and top):
                            c = (self.top if top else self.bottom)[dy][x]
                        else:
                            c = (self.left if left else self.right)[dx][y]
                        g[y][x] = c


def strips(spec: list, pal: dict, salt: int, along_x: bool = True) -> list:
    """Frame strips from per-depth specs: a 1-char string (solid) or 16 chars along the side."""
    out = []
    for d, s in enumerate(spec):
        s = s * N if len(s) == 1 else s
        assert len(s) == N, s
        out.append([jitter(pal[ch], i if along_x else d, d if along_x else i, salt, 3) if ch in "12345" else pal[ch]
                    for i, ch in enumerate(s)])
    return out


def bevel(pal, salt, lit=("1", "5"), dark=("0", "2"), caps=None) -> Frame:
    """Frame lit from the top left: `lit` strips on top and left, `dark` on bottom and right."""
    return Frame(strips(list(lit), pal, salt), strips(list(dark), pal, salt), strips(list(lit), pal, salt, False),
                 strips(list(dark), pal, salt, False), caps)


def casing_tiles(interior: list, frame: Frame) -> tuple:
    base = copy(interior)
    frame.paint_h(base)
    frame.paint_v(base)
    frame.paint_caps(base)
    vert, horiz, caps = copy(interior), copy(interior), copy(interior)
    frame.paint_v(vert)
    frame.paint_h(horiz)
    frame.paint_caps(caps)
    sheet = Image.new("RGBA", (2 * N, 2 * N))
    for img, pos in ((interior, (0, 0)), (vert, (N, 0)), (horiz, (0, N)), (caps, (N, N))):
        sheet.paste(to_image(img), pos)
    return to_image(base), sheet


# --- Interiors ---------------------------------------------------------------------------------------------------

VM1 = [  # stainless rig plate: rivets and louvers
    "3333333333333333",
    "3333333333333333",
    "3333333333333333",
    "3335433333354333",
    "3332133333321333",
    "3333333333333333",
    "3333000000003333",
    "3333444444443333",
    "3333000000003333",
    "3333444444443333",
    "3333000000003333",
    "3333444444443333",
    "3335433333354333",
    "3332133333321333",
    "3333333333333333",
    "3333333333333333",
]

VM2 = [  # tungstensteel: cross bracing that tiles into a lattice, a bolt with a void gem
    "4133333333333314",
    "3413333333333143",
    "3341333333331433",
    "3334133333314333",
    "3333413333143333",
    "3333341331433333",
    "3333331441333333",
    "3333334Vv1333333",
    "3333334vu1333333",
    "3333331221333333",
    "3333143333413333",
    "3331433333341333",
    "3314333333334133",
    "3143333333333413",
    "1433333333333341",
    "4333333333333334",
]


def vm3(x, y):  # HSSS: a recessed void channel with glowing nodes between gripped plates
    if x == 5:
        return "1"
    if x == 10:
        return "4"
    if x in (6, 9):
        return "0"
    if x in (7, 8):
        k = y % 8
        if k == 3:
            return "W" if x == 7 else "V"
        if k == 4:
            return "V" if x == 7 else "v"
        return "v" if k in (2, 5) else "n" if k == 0 else "u"
    k = (x + y) % 4
    return "2" if k == 0 else "4" if k == 1 else "3"


def vm4(x, y):  # trinium armor: a void eye, chamfered corners that tile into diamonds
    dx, dy = x - 7.5, y - 7.5
    d = math.hypot(dx, dy)
    if d < 1.2:
        return "W"
    if d < 2.3:
        return "V"
    if d < 3.2:
        return "v"
    if d < 4.0:
        return "u"
    if d < 5.1:
        return "5" if dx + dy < -1 else "1" if dx + dy > 1 else "3"
    if d < 5.9:
        return "0"
    s, t = x + y, x - y
    if s in (3, 27) or t in (12, -12):
        return "1"
    if s in (4, 26) or t in (11, -11):
        return "4"
    return "3"


def vm_accent(x, y):  # darmstadtium conduit: chevrons pointing down the drill
    k = (y + int(abs(x - 7.5))) % 8
    return "G" if k == 0 else "g" if k == 1 else "q" if k == 2 else "4" if k == 3 else "2" if k == 7 else "3"


# Space elevator, the Lunar Gantry look the owner picked in feedback round 1 (2026-12-08): regolith-gray ceramic,
# gold foil, a black anchor and dark solar glass.
SE_REGOLITH, SE_GOLD, SE_ANCHOR, SE_SOLAR = 0xBDB8AC, 0xD9A520, 0x2A2A30, 0x22304E


def se_regolith(mk2: bool):
    """Ceramic tiles dusted with regolith: seams lit on their top and left edges, gold rivets. Mk II has smaller
    tiles and a gold foil inlay band across the middle, so the grander station reads richer up close."""
    size = 4 if mk2 else 8

    def f(x, y):
        if mk2 and y in (7, 8):
            return "O" if y == 7 else "o"
        if mk2 and y in (6, 9):
            return "1"
        if (x, y) in ((2, 2), (10, 10)) or (mk2 and (x, y) in ((2, 12), (13, 3))):
            return "O"
        if x % size == size - 1 or y % size == size - 1:
            return "1"
        if x % size == 0 or y % size == 0:
            return "5"
        n = noise(x, y, 31, 50)
        return "4" if n > 38 else "2" if n < -40 else "3"
    return f


def se_foil(x, y):
    """Crinkled gold foil, like spacecraft insulation: creases at two angles, catching the light unevenly."""
    a = (x + 2 * y + noise(x, y, 5, 1)) % 7
    b = (2 * x - y + 16) % 5
    if a == 0:
        return "5"
    if b == 0:
        return "1"
    if a == 1:
        return "4"
    return "3" if noise(x, y, 17, 50) > -20 else "2"


def se_foil_mk2(x, y):
    """Gold foil panel held in a gunmetal trinium frame with rivets at the corners."""
    if x in (0, 15) or y in (0, 15):
        return "b"
    if x in (1, 14) or y in (1, 14):
        return "B" if (x, y) not in ((1, 1), (14, 1), (1, 14), (14, 14)) else "O"
    return se_foil(x, y)


def se_solar(x, y):
    """Dark solar glass: 4x4 cells with lighter grid lines and a busbar."""
    if x % 4 == 3 or y % 4 == 3:
        return "Q"
    if x % 8 == 1 and y % 4 == 1:
        return "q"
    return None


def anchor(x, y):  # zenithium anchor plate: a gold clamp ring with four radial bars
    dx, dy = x - 7.5, y - 7.5
    d = math.hypot(dx, dy)
    if d < 1.0:
        return "O"
    if d < 2.1:
        return "0"
    if d < 3.3:
        return "O" if dx + dy < 0 else "o"
    if d < 4.1:
        return "p"
    if abs(dx) < 1.0 or abs(dy) < 1.0:
        return "5" if (dx < 0 if abs(dx) < 1.0 else dy < 0) else "4"
    if abs(dx) < 2.0 or abs(dy) < 2.0:
        return "1"
    return "2" if (x + y) % 4 == 0 else "3"


def heat_tiles(x, y):
    """Star lifter heat shield: offset tiles, ember seams. Returns 'seam', 'top', 'bottom', 'left' or 'fill<k>'."""
    band = y // 4
    off = 4 if band % 2 else 0
    if y % 4 == 3 or (x + off) % 8 == 7:
        return "seam"
    if y % 4 == 0:
        return "top"
    if (x + off) % 8 == 0:
        return "left"
    if y % 4 == 2:
        return "bottom"
    return f"fill{(band * 7 + (x + off) // 8 * 3) % 4}"


def star_casing(x, y):
    t = heat_tiles(x, y)
    if t == "seam":
        n = noise(x, y, 99, 50) + 50
        return "F" if n > 92 else "f" if n > 62 else "r"
    return {"top": "4", "left": "4", "bottom": "2"}.get(t, "2" if t == "fill0" else "3")


def glass_interior(tint: str, extra=None):
    glints = {(5, 4): "k", (4, 5): "k", (3, 6): "K", (12, 10): "k", (11, 11): "K"}

    def f(x, y):
        if extra:
            ch = extra(x, y)
            if ch:
                return ch
        return glints.get((x, y), tint)
    return f


def corner_dist(x, y):
    return min(x, N - 1 - x) + min(y, N - 1 - y)


def vm_glass4(x, y):  # void crystals that meet at block corners
    d = corner_dist(x, y)
    return "V" if d <= 3 else "v" if d <= 5 else "u" if d == 6 else None


def vm_glass3(x, y):  # drifting void motes
    return "m" if noise(x, y, 7, 50) > 46 else None


def filament(x, y):
    on_x, on_y = x % 8 == 3, y % 8 == 3
    return "f" if on_x and on_y else "r" if on_x or on_y else None


# --- Casing table: id -> drawing ---------------------------------------------------------------------------------


def casing_designs(entries: dict) -> dict:
    """id -> (interior grid, Frame). Material ramps come from casings.json."""
    def pal(cid, lo=0.30, hi=0.64, **extra):
        p = ramp(int(entries[cid]["rgb"], 16), lo, hi)
        p.update(GLINT)
        for k, v in extra.items():
            p[k] = v
        return p

    def salt(cid):
        return zlib.crc32(cid.encode()) & 0xFFFF

    out = {}

    def add(cid, src, frame_fn, p, **kw):
        s = salt(cid)
        out[cid] = (grid(src, p, s, **kw), frame_fn(p, s))

    tint_void = (60, 20, 92, 78)

    add("void_miner_casing_mk1", VM1, bevel, pal("void_miner_casing_mk1", hi=0.60))
    add("void_miner_casing_mk2", VM2, bevel, pal("void_miner_casing_mk2", **VOID))
    add("void_miner_casing_mk3", vm3, bevel, pal("void_miner_casing_mk3", **VOID))
    add("void_miner_casing_mk4", vm4, lambda p, s: bevel(p, s, ("0", "4", "u"), ("0", "1", "u")),
        pal("void_miner_casing_mk4", **VOID))
    add("void_miner_accent_mk4", vm_accent, lambda p, s: bevel(p, s, ("0", "4"), ("0", "1")),
        pal("void_miner_accent_mk4", lo=0.26, hi=0.40, **GREEN))
    add("void_miner_glass_mk1", glass_interior("t"), lambda p, s: bevel(p, s, ("1", "4"), ("0", "2")),
        pal("void_miner_glass_mk1", t=tint_void), rough="")
    gem = [["0", "0", "0"], ["0", "V", "0"], ["0", "0", "0"]]
    add("void_miner_glass_mk2", glass_interior("t"),
        lambda p, s: bevel(p, s, ("0", "4", "2"), ("0", "1", "2"), [[p[c] for c in r] for r in gem]),
        pal("void_miner_glass_mk2", lo=0.34, **VOID, t=tint_void), rough="")
    add("void_miner_glass_mk3", glass_interior("t", vm_glass3), lambda p, s: bevel(p, s, ("0", "4", "1"), ("0", "2", "1")),
        pal("void_miner_glass_mk3", t=tint_void, m=(214, 140, 255, 150)), rough="")
    add("void_miner_glass_mk4", glass_interior("t", vm_glass4), lambda p, s: bevel(p, s, ("0", "3"), ("0", "1")),
        pal("void_miner_glass_mk4", lo=0.20, hi=0.40, **VOID, t=(40, 12, 64, 96)), rough="")

    # Space elevator: the owner's palette, not the casing materials' own colors (see SE_REGOLITH above).
    def se_pal(color, lo, hi, **extra):
        p = ramp(color, lo, hi)
        p.update(GLINT)
        p.update(extra)
        return p

    gunmetal = {"B": rgba(0x5A5C62), "b": rgba(0x3A3C42)}
    add("space_elevator_casing", se_regolith(False), lambda p, s: bevel(p, s, ("1",), ("0",)),
        se_pal(SE_REGOLITH, 0.62, 0.70, **GOLD))
    add("space_elevator_casing_mk2", se_regolith(True), lambda p, s: bevel(p, s, ("0", "5"), ("0", "1")),
        se_pal(SE_REGOLITH, 0.66, 0.74, **GOLD))
    add("space_elevator_trim", se_foil, lambda p, s: bevel(p, s, ("1",), ("0",)),
        se_pal(SE_GOLD, 0.44, 0.52), rough="")
    add("space_elevator_trim_mk2", se_foil_mk2, lambda p, s: bevel(p, s, ("0",), ("0",)),
        se_pal(SE_GOLD, 0.48, 0.56, **gunmetal, **GOLD), rough="")
    add("space_elevator_anchor_casing", anchor,
        lambda p, s: bevel(p, s, ("0", "4"), ("0", "1"), [[p["o"], p["o"]], [p["o"], p["O"]]]),
        se_pal(SE_ANCHOR, 0.14, 0.20, **GOLD))
    add("space_elevator_glass", glass_interior("t", se_solar), lambda p, s: bevel(p, s, ("1", "4"), ("0", "2")),
        se_pal(SE_REGOLITH, 0.58, 0.66, t=(24, 34, 62, 200), Q=(70, 96, 150, 220), q=(150, 170, 210, 230)),
        rough="")

    add("star_lifter_casing", star_casing, lambda p, s: bevel(p, s, ("0", "3"), ("0", "1")),
        pal("star_lifter_casing", lo=0.24, hi=0.34, **EMBER))
    add("star_lifter_glass", glass_interior("t", filament), lambda p, s: bevel(p, s, ("0", "3"), ("0", "1")),
        pal("star_lifter_glass", lo=0.24, hi=0.34, t=(52, 36, 34, 120), r=(190, 64, 20, 200),
            f=(255, 160, 60, 235)), rough="")
    out["star_lifter_glass_mk2"] = (grid(glass_interior("t"), {"t": (255, 255, 255, 36), **GLINT}), iridescent_frame())
    return out


def iridescent_frame() -> Frame:
    """Infinity glass: a pastel rainbow frame whose hue runs along each side (it continues across blocks)."""
    def side(offset, light):
        return [[(*(round(v * 255) for v in colorsys.hls_to_rgb((i / N + offset + d * 0.06) % 1,
                                                                  light - d * 0.14, 0.75)), 255)
                 for i in range(N)] for d in range(2)]
    return Frame(side(0.0, 0.80), side(0.5, 0.62), side(0.25, 0.80), side(0.75, 0.62))


def star_lifter_mk2(root: Path) -> Image.Image:
    """Heat-shield tiles over GT's animated infinity texture: silver tiles tinted by it, the seams show it whole."""
    anim = Image.open(root / INFINITY).convert("RGBA")
    w = anim.width
    frames = []
    for i in range(0, anim.height, w):
        f = anim.crop((0, i, w, i + w)).resize((N, N), Image.NEAREST)
        px = f.load()
        for y in range(N):
            for x in range(N):
                t = heat_tiles(x, y)
                c = px[x, y]
                if t == "seam":
                    px[x, y] = scale(c, 1.15)
                else:
                    silver = mix(c, (236, 236, 246, 255), 0.58)
                    px[x, y] = scale(silver, {"top": 1.06, "left": 1.02, "bottom": 0.80, "fill0": 0.90}.get(t, 0.95))
        frames.append(f)
    sheet = Image.new("RGBA", (N, N * len(frames)))
    for i, f in enumerate(frames):
        sheet.paste(f, (0, i * N))
    return sheet


# ---------------------------------------------------------------------------------------------------------------
# Items

INK = rgba(0x1A1424)
GUN = {"a": rgba(0x3E4250), "b": rgba(0x6C7282), "c": rgba(0xA4AABA), "d": rgba(0xDCE0EA)}


def drill_head() -> list:
    """A fluted drill cone with a void-glowing tip and spiral, a gold collar and a hex shank."""
    steel = ramp(0x8A90AC)
    tip, end = (14.4, 1.6), (2.0, 14.0)
    L = math.dist(tip, end)
    ax = ((end[0] - tip[0]) / L, (end[1] - tip[1]) / L)
    perp = (-ax[1], ax[0])  # points up and left: the lit side
    cone, collar, shank = 10.6, 12.4, 16.2
    g = [[(0, 0, 0, 0)] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            vx, vy = x + 0.5 - tip[0], y + 0.5 - tip[1]
            t, d = vx * ax[0] + vy * ax[1], vx * perp[0] + vy * perp[1]
            if 0 <= t <= cone:
                r = 0.5 + t * 0.34
                if abs(d) > r:
                    continue
                s = d / r
                if t < 1.5:
                    c = VOID["W"]
                elif t < 2.6:
                    c = VOID["V"]
                else:
                    groove = math.floor(t * 0.62 + s * 1.5) % 2 == 0 and abs(s) < 0.92
                    if groove:
                        c = VOID["V"] if t < 4.5 else VOID["v"] if t < 7.0 else VOID["u"] if t < 9.0 else steel["1"]
                    else:
                        c = steel["5" if s > 0.45 else "4" if s > 0.0 else "3" if s > -0.5 else "2"]
                g[y][x] = c
            elif cone < t <= collar and abs(d) <= 4.4:
                s = d / 4.4
                g[y][x] = GOLD["O"] if s > 0.3 else GOLD["o"] if s > -0.4 else GOLD["p"]
            elif collar < t <= shank and abs(d) <= 1.5:
                g[y][x] = steel["4" if d > 0.5 else "2" if d > -0.5 else "1"]
    return outline(g, INK)


FREIGHT = [
    "................",
    "......0000......",
    ".....0dccb0.....",
    ".000000aa000000.",
    ".0dccccccccccb0.",
    ".0cb53424241ba0.",
    ".0cb53424241ba0.",
    ".0cb53424241ba0.",
    ".0cbcddddddbba0.",
    ".0cbdLLLLLLcba0.",
    ".0cbbcccccccba0.",
    ".0cb53424241ba0.",
    ".0cb53424241ba0.",
    ".0baaaaaaaaaaa0.",
    ".00000000000000.",
    "..0bb0....0bb0..",
]

PUMP = [
    "................",
    ".....0RRRRR0....",
    ".......0a0......",
    "......0bcb0.....",
    "..000000000000..",
    "..0dccccccccb0..",
    "000c0WWWWWW0b000",
    "dd0c0wwwwww0b0dd",
    "bb0c0wwwwww0a0bb",
    "000c0xxxxxx0a000",
    "..0bbbbbbbbba0..",
    "..0aaaaaaaaaa0..",
    "..000000000000..",
    "...0bb0..0bb0...",
    "................",
    "................",
]

CAPSULE_TOP = ["................", "....000000000...", "...0dcccccccb0..", "...0aPPPPPPPa0.."]
CAPSULE_BOTTOM = ["...0abbbbbbba0..", "...0dcccccccb0..", "....000000000..."]

SAMPLES = {
    # planet -> (Ad Astra stone texture, contents rows (9 x 9), extra colors)
    "moon": ("moon_stone", [  # regolith with a fleck of glassy ilmenite
        "gGggggggh",
        "gGggggggh",
        "gGggggggh",
        "gGggggggh",
        "gGgSSgggh",
        "gSSRRSRgh",
        "SRRRIRRRr",
        "RRSRRRRrr",
        "rRRrrRrrr",
    ], {"I": rgba(0x2A2C34)}),
    "mars": ("mars_stone", [
        "gGggggggh",
        "gGggggggh",
        "gGggggggh",
        "gGgSSRggh",
        "ggSRRRRgh",
        "gSRRRRRrh",
        "gRRRRRrrh",
        "DDRRrrrDD",
        "dDDDDDDDd",
    ], {}),
    "venus": ("venus_stone", [
        "gGggggggh",
        "gGgggXggh",
        "gXgggXzgh",
        "gXzgXXzgh",
        "XXzgXXzXh",
        "XXzXXxzXz",
        "RRRRRRRRr",
        "RSRRRRrRr",
        "rRRrRRRrr",
    ], {"X": rgba(0xFFF07A), "x": rgba(0xE8C83A), "z": rgba(0xA87E1A)}),
    "mercury": ("mercury_stone", [
        "gGggggggh",
        "gGggggggh",
        "gGgSSgggh",
        "gGSRRSggh",
        "gSRMRRSgh",
        "gRRRRMRrh",
        "SRMRRRRrh",
        "RRRRrRMrr",
        "rRRrrRrrr",
    ], {"M": rgba(0xFFECAA)}),
    "glacio": ("glacio_stone", [
        "gGggggggh",
        "gGggXgggh",
        "gXggXzgXh",
        "gXzXXzgXz",
        "XXzXxzXxz",
        "XxzXxzXxz",
        "RRRRRRRRr",
        "RSRRRrRRr",
        "rRRrRRrrr",
    ], {"X": rgba(0xE6FAFF), "x": rgba(0x96D2F0), "z": rgba(0x508CC8)}),
}


def sample(stone: Image.Image, rows: list, extra: dict) -> list:
    """A sealed sample capsule: metal caps banded in the planet's color, glass, and planet rock inside whose
    pixels come from Ad Astra's stone texture."""
    st = stone.convert("RGBA").crop((0, 0, N, N)).load()
    avg = [sum(st[x, y][i] for x in range(N) for y in range(N)) // (N * N) for i in range(3)]
    h, l, s = colorsys.rgb_to_hls(*(v / 255 for v in avg))
    band = tuple(round(v * 255) for v in colorsys.hls_to_rgb(h, min(max(l, 0.45), 0.6), min(1, s * 1.6 + 0.1))) + (255,)

    def stone_px(f):
        return lambda x, y: scale(st[x, y], f)
    pal = {"0": INK, **GUN, "P": band, "g": (190, 225, 255, 70), "G": (255, 255, 255, 205), "h": (255, 255, 255, 110),
           "R": stone_px(1.0), "r": stone_px(0.72), "S": stone_px(1.28), "D": stone_px(1.18), "d": stone_px(0.86),
           **extra}
    body = ["...0" + r + "0.." for r in rows]
    return grid(CAPSULE_TOP + body + CAPSULE_BOTTOM, pal, rough="")


def items(ad_astra: zipfile.ZipFile) -> dict:
    out = {"forkres/void_drill_head": drill_head()}
    orange = ramp(0xFFB347, 0.40, 0.58)
    out["space_elevator/freight_module"] = grid(FREIGHT, {"0": INK, **GUN, **{k: v for k, v in orange.items() if k != "0"},
                                                          "L": rgba(0x7FFFFF)}, rough="")
    out["space_elevator/pump_module"] = grid(PUMP, {"0": INK, **GUN, "R": rgba(0xE04848), "W": rgba(0x9CCBFF),
                                                    "w": rgba(0x3A7BFF), "x": rgba(0x1E3E9A)}, rough="")
    for planet, (tex, rows, extra) in SAMPLES.items():
        stone = Image.open(io.BytesIO(ad_astra.read(f"assets/ad_astra/textures/block/{tex}.png")))
        out[f"space_elevator/sample_{planet}"] = sample(stone, rows, extra)
    return out


# ---------------------------------------------------------------------------------------------------------------
# Preview


def wall(base: Image.Image, sheet: Image.Image, cols: int = 3, rows: int = 2) -> Image.Image:
    """A cols x rows wall of one connected casing, composed the way ldlib does it, per 8x8 corner."""
    tiles = {"base": base, "all": sheet.crop((0, 0, N, N)), "vert": sheet.crop((N, 0, 2 * N, N)),
             "horiz": sheet.crop((0, N, N, 2 * N)), "caps": sheet.crop((N, N, 2 * N, 2 * N))}
    img = Image.new("RGBA", (cols * N, rows * N))
    h = N // 2
    for by in range(rows):
        for bx in range(cols):
            for qy in (0, 1):
                for qx in (0, 1):
                    sx, sy = (1 if qx else -1), (1 if qy else -1)
                    hn = 0 <= bx + sx < cols
                    vn = 0 <= by + sy < rows
                    dn = hn and vn
                    key = ("all" if dn else "caps") if hn and vn else "horiz" if hn else "vert" if vn else "base"
                    img.paste(tiles[key].crop((qx * h, qy * h, qx * h + h, qy * h + h)), (bx * N + qx * h, by * N + qy * h))
    return img


def preview(path: Path, casings: dict, item_imgs: dict) -> None:
    z = 6
    cells = [(name, img.resize((N * z, N * z), Image.NEAREST)) for name, img in item_imgs.items()]
    walls = [(cid, wall(b, s).resize((3 * N * z // 2, 2 * N * z // 2), Image.NEAREST)) for cid, (b, s) in casings.items()]
    singles = [(cid, b.crop((0, 0, N, N)).resize((N * z, N * z), Image.NEAREST)) for cid, (b, s) in casings.items()]
    # Items in rows of 7, then each casing as one block beside a connected wall, three casings per row
    cw, pad, per_row = 160, 10, 3
    rows_items = (len(cells) + 6) // 7
    casing_rows = (len(casings) + per_row - 1) // per_row
    height = 40 + rows_items * 130 + 40 + casing_rows * 130
    sheet = Image.new("RGBA", (max(per_row * 380, 7 * cw) + pad, height), (36, 36, 42, 255))
    d = ImageDraw.Draw(sheet)
    d.text((pad, 12), "Items", fill=(240, 240, 240, 255))
    y0 = 34
    for i, (name, img) in enumerate(cells):
        x, y = pad + (i % 7) * cw, y0 + (i // 7) * 130
        checker(sheet, x, y, img.width, img.height)
        sheet.alpha_composite(img, (x, y))
        d.text((x, y + img.height + 4), name.split("/")[-1], fill=(220, 220, 220, 255))
    y0 += rows_items * 130 + 10
    d.text((pad, y0), "Casings: one block, then a connected 3x2 wall", fill=(240, 240, 240, 255))
    y0 += 24
    for i, ((cid, single), (_, w)) in enumerate(zip(singles, walls)):
        x, y = pad + (i % per_row) * 380, y0 + (i // per_row) * 130
        checker(sheet, x, y, single.width, single.height)
        sheet.alpha_composite(single, (x, y))
        checker(sheet, x + single.width + 8, y, w.width, w.height)
        sheet.alpha_composite(w, (x + single.width + 8, y))
        d.text((x, y + single.height + 4), cid, fill=(220, 220, 220, 255))
    sheet.save(path)
    print(f"preview: {path} {sheet.size}")


def checker(img: Image.Image, x: int, y: int, w: int, h: int) -> None:
    d = ImageDraw.Draw(img)
    for yy in range(0, h, 12):
        for xx in range(0, w, 12):
            d.rectangle([x + xx, y + yy, x + min(xx + 11, w - 1), y + min(yy + 11, h - 1)],
                        fill=(78, 78, 86, 255) if (xx + yy) // 12 % 2 else (64, 64, 72, 255))


# ---------------------------------------------------------------------------------------------------------------


def main(argv: list) -> None:
    if len(argv) not in (3, 5):
        sys.exit(__doc__)
    ad_astra_jar, root = argv[1], Path(argv[2])
    preview_path = Path(argv[4]) if len(argv) == 5 and argv[3] == "--preview" else None
    entries = {e["id"]: e for e in json.loads((Path(__file__).parent / "casings.json").read_text())["casings"]}
    cas_dir, item_dir = root / CASING_OUT, root / ITEM_OUT
    cas_dir.mkdir(parents=True, exist_ok=True)

    drawn = {}
    for cid, (interior, frame) in casing_designs(entries).items():
        base, sheet = casing_tiles(interior, frame)
        base.save(cas_dir / f"{cid}.png")
        sheet.save(cas_dir / f"{cid}_ctm.png")
        meta = {"ldlib": {"connection": f"kubejs:block/forkres/casing/{cid}_ctm"}}
        (cas_dir / f"{cid}.png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n", newline="\n")
        drawn[cid] = (base, sheet)
    cid = "star_lifter_casing_mk2"
    anim = star_lifter_mk2(root)
    anim.save(cas_dir / f"{cid}.png")
    (cas_dir / f"{cid}.png.mcmeta").write_text((root / (INFINITY + ".mcmeta")).read_text(), newline="\n")
    skipped = sorted(set(entries) - set(drawn) - {cid})
    print(f"casings: {len(drawn) + 1} drawn; kept as they are: {', '.join(skipped) or 'none'}")

    with zipfile.ZipFile(ad_astra_jar) as jar:
        item_imgs = {name: to_image(g) for name, g in items(jar).items()}
    for name, img in item_imgs.items():
        (item_dir / name).parent.mkdir(parents=True, exist_ok=True)
        img.save(item_dir / f"{name}.png")
    print(f"items: {len(item_imgs)} drawn")

    if preview_path:
        frames = [anim.crop((0, i, N, i + N)) for i in range(0, anim.height, N)]
        extra = {f"{cid} (frame {i + 1})": frames[i] for i in (0, len(frames) // 2)}
        preview(preview_path, drawn, {**item_imgs, **extra})


if __name__ == "__main__":
    main(sys.argv)
