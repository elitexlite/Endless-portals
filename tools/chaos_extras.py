"""
More variety for the chaos data pools: fog, particles, colours and light.

Imported by tools/gen_chaos_data.py (apply_features.py adds the hook). It wraps biome() and dimension_type()
and layers extra, separately-seeded randomness on top, so the original rolls stay as they were.
Every attribute id used here is checked against the 26.3 registry dump before it is written.
"""
import random


def install(g):
    orig_biome, orig_dim = g.biome, g.dimension_type

    extra_parts = g.keep("particle", [
        "firefly", "dripping_water", "dripping_lava", "dripping_honey", "falling_nectar", "enchant",
        "white_smoke", "campfire_cosy_smoke", "campfire_signal_smoke", "angry_villager", "underwater"],
        g.PARTICLES)
    pool = list(g.PARTS) + extra_parts

    def check(attrs):
        for name in attrs:
            assert name.split(":", 1)[1] in g.ATTRS, f"unknown attribute {name}"

    def biome(i):
        d = orig_biome(i)
        rng = random.Random(0xFA77 * 100003 + i)
        a = d["attributes"]
        key = "minecraft:visual/ambient_particles"
        if pool and rng.random() < 0.65:                       # several particle kinds at once
            entries = a[key]["argument"] if key in a else []
            for _ in range(rng.randint(1, 3)):
                entries.append({"particle": {"type": g.mc(rng.choice(pool))},
                                "probability": round(rng.choice([0.002, 0.005, 0.01, 0.02, 0.05, 0.1, 0.2]), 4)})
            a[key] = {"argument": entries, "modifier": "append"}
        if rng.random() < 0.55:                                # per-biome fog
            a["minecraft:visual/fog_start_distance"] = float(rng.randint(0, 20))
            a["minecraft:visual/fog_end_distance"] = float(rng.randint(24, 160))
        if rng.random() < 0.25:
            a["minecraft:visual/water_fog_start_distance"] = float(rng.randint(0, 8))
            a["minecraft:visual/water_fog_end_distance"] = float(rng.randint(8, 96))
        if rng.random() < 0.15:
            a["minecraft:visual/sky_fog_end_distance"] = float(rng.randint(16, 120))
        check(a)
        return d

    def dimension_type(i):
        d = orig_dim(i)
        rng = random.Random(0x11A7 * 100003 + i)
        a = d["attributes"]
        kind = ("overworld" if i < g.OVERWORLD_TYPES
                else "end" if i < g.OVERWORLD_TYPES + g.END_TYPES else "nether")
        # light
        if rng.random() < 0.5:
            d["ambient_light"] = rng.choice([0.0, 0.05, 0.1, 0.25, 0.4, 0.6, 0.8, 1.0])
        if kind != "nether" and rng.random() < 0.12:
            d["cardinal_light"] = "nether"                     # flat, directionless shading
        if kind != "nether" and rng.random() < 0.15:
            a["minecraft:gameplay/sky_light_level"] = rng.choice([2.0, 4.0, 8.0, 15.0])
        if rng.random() < 0.6:
            h = rng.random()
            a["minecraft:visual/ambient_light_color"] = g.hexcol(h, rng.uniform(0.3, 1.0), rng.uniform(0.15, 0.6))
            a["minecraft:visual/sky_light_color"] = g.hexcol(h + rng.uniform(-0.2, 0.2), rng.uniform(0.3, 1.0),
                                                             rng.uniform(0.7, 1.0))
        # fog
        if rng.random() < 0.45:
            a["minecraft:visual/fog_start_distance"] = float(rng.randint(0, 16))
            a["minecraft:visual/fog_end_distance"] = float(rng.randint(24, 200))
        if rng.random() < 0.30:
            a["minecraft:visual/cloud_fog_end_distance"] = float(rng.randint(32, 400))
        if rng.random() < 0.25:
            a["minecraft:visual/sky_fog_end_distance"] = float(rng.randint(16, 160))
        if rng.random() < 0.30:
            a["minecraft:visual/water_fog_start_distance"] = float(rng.randint(0, 8))
            a["minecraft:visual/water_fog_end_distance"] = float(rng.randint(6, 120))
        if rng.random() < 0.5:
            a["minecraft:visual/fog_color"] = g.hexcol(rng.random(), rng.uniform(0.2, 1.0), rng.uniform(0.2, 1.0))
        check(a)
        return d

    g.biome = biome
    g.dimension_type = dimension_type
