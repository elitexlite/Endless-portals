#!/usr/bin/env python3
"""
Generates the animated rainbow bookshelf textures and portal model variants.

The portal references Minecraft's own animated Nether Portal texture; its hue is
animated by block state. The bookshelf textures are vertical animation strips.
"""
import colorsys, json, math, os, random
from PIL import Image

FRAMES = 32
SIZE = 16
ASSETS = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                         "src/main/resources/assets/endless_portals"))
ROOT = os.path.join(ASSETS, "textures", "block")
PREFIX = "endless_portal"
NS = "endless_portals"
os.makedirs(ROOT, exist_ok=True)

TAU = 2 * math.pi


def hsv(h, s, v):
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, max(0, min(1, s)), max(0, min(1, v)))
    return int(r * 255), int(g * 255), int(b * 255)


def write_mcmeta(png_name, frametime, interpolate=True):
    with open(os.path.join(ROOT, png_name + ".mcmeta"), "w") as f:
        json.dump({"animation": {"frametime": frametime, "interpolate": interpolate}}, f, indent=2)
        f.write("\n")


# --------------------------------------------------------------------------- portals
# The portal reuses Minecraft's animated vanilla texture and applies a client-side hue tint.
HUES = 32                                   # color property 0..31 (EndlessPortalBlock.COLOR)
for stale_name in [PREFIX, *(f"{PREFIX}_hue_{i:02}" for i in range(HUES))]:
    for extension in (".png", ".png.mcmeta"):
        stale_path = os.path.join(ROOT, stale_name + extension)
        if os.path.exists(stale_path):
            os.remove(stale_path)

# ---- models (one per axis and hue) and the blockstate that picks them by (axis, color)
models_dir = os.path.join(ASSETS, "models", "block")
states_dir = os.path.join(ASSETS, "blockstates")
os.makedirs(models_dir, exist_ok=True)
os.makedirs(states_dir, exist_ok=True)
variants = {}
for axis in ("x", "z"):
    for i in range(HUES):
        model = f"{PREFIX}_{axis}_{i}"
        with open(os.path.join(models_dir, model + ".json"), "w") as f:
            json.dump({"parent": f"{NS}:block/{PREFIX}_{axis}",
                       "textures": {"portal": "minecraft:block/nether_portal"}}, f, indent=2)
            f.write("\n")
        variants[f"axis={axis},color={i}"] = {"model": f"{NS}:block/{model}"}
with open(os.path.join(states_dir, PREFIX + ".json"), "w") as f:
    json.dump({"variants": variants}, f, indent=2)
    f.write("\n")

# --------------------------------------------------------------------------- bookshelf
# Vanilla-bookshelf layout: plank rails at rows 0-1, 7-8, 14-15; two rows of book spines.
# Each spine's hue = its position along the shelf + time, so a rainbow RIPPLES along the shelf.
PLANK_DARK = (92, 66, 36)
PLANK_LIGHT = (130, 96, 54)

# (row_start, row_end_inclusive) for the two book rows
BOOK_ROWS = [(2, 6), (9, 13)]


def shelf_side_strip():
    rng = random.Random(7)
    # build spine layout per row: list of (x_start, width, height_trim, row_phase)
    layouts = []
    for (r0, r1) in BOOK_ROWS:
        spines, x = [], 0
        while x < SIZE:
            wdt = rng.choice([1, 2, 2, 3])
            wdt = min(wdt, SIZE - x)
            spines.append((x, wdt, rng.choice([0, 0, 1]), rng.random() * 0.15))
            x += wdt
        layouts.append(spines)

    img = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    for f in range(FRAMES):
        t = f / FRAMES
        oy = f * SIZE
        # planks
        for y in range(SIZE):
            for x in range(SIZE):
                is_rail = y in (0, 1, 7, 8, 14, 15)
                if is_rail:
                    shade = PLANK_LIGHT if (y in (0, 7, 14)) else PLANK_DARK
                    # faint rainbow shimmer travelling along the rails
                    k = 0.5 + 0.5 * math.sin(TAU * (x / SIZE - t))
                    rr, gg, bb = hsv(x / SIZE + t, 0.55, 0.55)
                    col = tuple(int(shade[c] * (1 - 0.35 * k) + (rr, gg, bb)[c] * 0.35 * k) for c in range(3))
                    img.putpixel((x, oy + y), col + (255,))
        # books
        for (r0, r1), spines in zip(BOOK_ROWS, layouts):
            for (sx, wdt, trim, ph) in spines:
                hue = (sx + wdt / 2) / SIZE + t + ph
                for x in range(sx, sx + wdt):
                    for y in range(r0 + trim, r1 + 1):
                        # shade: left edge lit, right edge dark, top band slightly different
                        edge = 1.0 if x == sx else (0.7 if x == sx + wdt - 1 and wdt > 1 else 0.88)
                        band = 1.12 if (y == r0 + trim) else 1.0
                        r, g, b = hsv(hue, 0.85, min(1.0, 0.85 * edge * band))
                        img.putpixel((x, oy + y), (r, g, b, 255))
                    # gold title band on wider spines
                    if wdt >= 2:
                        yy = (r0 + r1) // 2
                        img.putpixel((sx, oy + yy), (235, 205, 110, 255))
            # backdrop behind short books
            for x in range(SIZE):
                for y in range(r0, r1 + 1):
                    if img.getpixel((x, oy + y))[3] == 0:
                        img.putpixel((x, oy + y), (40, 28, 18, 255))
    return img


def shelf_top_strip():
    # top/bottom: dark wood planks with a rainbow ring shimmer around the border
    img = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    rng = random.Random(21)
    grain = [[rng.random() for _ in range(SIZE)] for _ in range(SIZE)]
    for f in range(FRAMES):
        t = f / FRAMES
        for y in range(SIZE):
            for x in range(SIZE):
                base = PLANK_DARK if (y // 4) % 2 == 0 else PLANK_LIGHT
                gshade = 0.9 + 0.2 * grain[y][x]
                col = [base[c] * gshade for c in range(3)]
                border = min(x, y, SIZE - 1 - x, SIZE - 1 - y)
                if border <= 1:
                    # position around the ring (0..1) so the rainbow travels around the edge
                    ang = (math.atan2(y - 7.5, x - 7.5) / TAU) % 1.0
                    r, g, b = hsv(ang + t, 0.85, 0.95 if border == 0 else 0.75)
                    col = [r, g, b]
                img.putpixel((x, f * SIZE + y), tuple(int(c) for c in col) + (255,))
    return img


shelf_side_strip().save(os.path.join(ROOT, "rainbow_bookshelf_side.png"))
write_mcmeta("rainbow_bookshelf_side.png", frametime=3)
shelf_top_strip().save(os.path.join(ROOT, "rainbow_bookshelf_top.png"))
write_mcmeta("rainbow_bookshelf_top.png", frametime=3)

print("textures written to", ROOT)
