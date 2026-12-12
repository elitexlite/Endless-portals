#!/usr/bin/env python3
"""
Generates the "chaos" data pools that make every Endless Portals dimension look different,
in the spirit of 20w14infinity (random sky / fog / water / grass colors, random particles, ambient
sounds, music and mob spawns, End / Nether style skies, exploding beds, odd lighting ...):

    data/endless_portals/worldgen/biome/chaos_000 .. chaos_127.json   (128 biomes)
    data/endless_portals/dimension_type/chaos_00  .. chaos_47.json    (48 dimension types)
    data/endless_portals/world_clock/cycle_NN, frozen_NN.json         (21 clocks, each just {})
    data/endless_portals/timeline/cycle_NN, frozen_NN.json            (21 day timelines)

The timelines give Overworld-style dimensions a random day length (from a 5 second cycle to 80 minutes),
sometimes with the sun running backwards or brighter stars, or freeze the sky at morning / noon /
dusk / midnight / pre-dawn. They are scaled or flattened copies of the real vanilla 26.3 day timeline
(tools/data/vanilla_day_timeline_26_3.json). Each has its OWN clock and no time markers, so nothing can
collide with the vanilla clocks or markers.

    python3 tools/gen_chaos_data.py           # (re)write the files
    python3 tools/gen_chaos_data.py --check   # validate + make sure the files on disk are up to date

Why a generator and not hand-written JSON?
  * The 26.x data format changed a lot (environment attributes). The templates in this script mirror
    the real vanilla 26.3 files (plains, overworld, the_end, the_nether), so the structure is known good.
  * EVERY sound, particle, mob and attribute id is checked against tools/data/registry_ids_26_3.json
    (the real 26.3 registries). An unknown id inside a biome makes the whole server fail to start, so
    ids that do not exist are dropped (with a warning) instead of being written.
  * It is deterministic, so --check can run in CI.

The pools are picked by seed at runtime: InfinityBiomeSource (biomes) and InfinityDimensionManager
(dimension types).
"""
import argparse
import colorsys
import json
import pathlib
import random
import sys

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent
NS = "endless_portals"

BIOME_COUNT = 128
OVERWORLD_TYPES, END_TYPES, NETHER_TYPES = 24, 12, 12
DIM_TYPE_COUNT = OVERWORLD_TYPES + END_TYPES + NETHER_TYPES   # 48 - keep in sync with ChaosTerrain

REG = json.load(open(HERE / "data" / "registry_ids_26_3.json"))
DAY = json.load(open(HERE / "data" / "vanilla_day_timeline_26_3.json"))

# (period_ticks, sun runs backwards, star brightness multiplier): cycle_00 .. cycle_15
CYCLES = [
    (24000, False, 1.0),                                                    # vanilla length
    (100, False, 1.0), (240, False, 1.0), (600, False, 1.0), (1200, False, 1.0),   # 5 s .. 1 min days
    (2400, False, 1.0), (6000, False, 1.0), (12000, False, 1.0),            # 2 .. 10 min
    (48000, False, 1.0), (96000, False, 1.0),                               # 40 / 80 min
    (24000, True, 1.0), (2400, True, 1.0), (600, True, 1.0), (12000, True, 1.0),   # the sun runs backwards
    (24000, False, 2.0), (6000, False, 2.0),                                # brighter stars
]
FROZEN = [1000, 6000, 12500, 18000, 23000]   # morning, noon, dusk, midnight, pre-dawn: frozen_00 .. frozen_04
MOON_PHASES = ["full_moon", "waning_gibbous", "third_quarter", "waning_crescent",
               "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous"]
SOUNDS, PARTICLES, ENTITIES = set(REG["sound_event"]), set(REG["particle_type"]), set(REG["entity_type"])
ATTRS = set(REG["environment_attribute"])
WARNINGS = []


def mc(name):
    return "minecraft:" + name


def keep(kind, names, pool):
    """Filter a candidate list down to ids that really exist in 26.3."""
    good = [n for n in names if n in pool]
    for n in names:
        if n not in pool:
            WARNINGS.append(f"dropped unknown {kind} id: {n}")
    return good


# ------------------------------------------------------------------------------------------ pools
LOOPS = keep("sound", ["ambient.crimson_forest.loop", "ambient.nether_wastes.loop", "ambient.soul_sand_valley.loop",
                       "ambient.basalt_deltas.loop", "ambient.warped_forest.loop"], SOUNDS)
MOODS = keep("sound", ["ambient.cave", "ambient.crimson_forest.mood", "ambient.nether_wastes.mood",
                       "ambient.soul_sand_valley.mood", "ambient.basalt_deltas.mood",
                       "ambient.warped_forest.mood"], SOUNDS)
ADDITIONS = keep("sound", [
    "ambient.crimson_forest.additions", "ambient.nether_wastes.additions", "ambient.soul_sand_valley.additions",
    "ambient.basalt_deltas.additions", "ambient.warped_forest.additions", "entity.horse.death",
    "entity.ghast.scream", "entity.enderman.scream", "entity.cow.ambient", "entity.villager.ambient",
    "entity.zombie.ambient", "entity.creeper.primed", "block.note_block.bell", "block.anvil.land",
    "block.portal.ambient", "entity.lightning_bolt.thunder", "entity.elder_guardian.curse",
    "entity.wither.ambient", "entity.phantom.ambient", "entity.warden.heartbeat"], SOUNDS)
MUSIC = keep("sound", [
    "music.game", "music.creative", "music.end", "music.nether.crimson_forest", "music.nether.nether_wastes",
    "music.nether.soul_sand_valley", "music.nether.basalt_deltas", "music.nether.warped_forest",
    "music.overworld.deep_dark", "music.overworld.dripstone_caves", "music.overworld.grove",
    "music.overworld.jagged_peaks", "music.overworld.lush_caves", "music.overworld.meadow",
    "music.overworld.frozen_peaks", "music.overworld.jungle_and_forest", "music.overworld.swamp",
    "music.overworld.cherry_grove", "music.overworld.flower_forest", "music.overworld.old_growth_taiga",
    "music.overworld.desert", "music.overworld.badlands"], SOUNDS)
PARTS = keep("particle", [
    "ash", "white_ash", "crimson_spore", "warped_spore", "end_rod", "portal", "snowflake", "glow",
    "spore_blossom_air", "happy_villager", "heart", "flame", "small_flame", "soul", "soul_fire_flame",
    "cloud", "firework", "totem_of_undying", "crit", "cherry_leaf", "electric_spark", "witch", "squid_ink",
    "bubble", "composter", "poof", "sneeze", "wax_on", "lava", "mycelium", "smoke", "large_smoke"], PARTICLES)

# Only mob categories that are valid in spawn lists (never MISC: villager / iron_golem / snow_golem).
MONSTERS = keep("entity", ["zombie", "skeleton", "creeper", "spider", "cave_spider", "enderman", "witch", "slime",
                           "magma_cube", "husk", "stray", "drowned", "wither_skeleton", "blaze", "ghast", "piglin",
                           "piglin_brute", "zombified_piglin", "hoglin", "zoglin", "phantom", "pillager",
                           "vindicator", "evoker", "ravager", "vex", "shulker", "silverfish", "endermite",
                           "guardian", "bogged", "zombie_villager", "illusioner", "breeze", "creaking"], ENTITIES)
EXOTIC = keep("entity", ["giant", "wither", "ender_dragon", "warden", "elder_guardian"], ENTITIES)
CREATURES = keep("entity", ["pig", "sheep", "cow", "chicken", "horse", "donkey", "mule", "llama", "trader_llama",
                            "wolf", "fox", "ocelot", "cat", "parrot", "rabbit", "panda", "polar_bear", "turtle",
                            "mooshroom", "goat", "frog", "camel", "sniffer", "armadillo", "bee", "strider",
                            "allay", "wandering_trader", "skeleton_horse", "zombie_horse"], ENTITIES)
WATER = keep("entity", ["squid", "dolphin"], ENTITIES)
WATER_AMBIENT = keep("entity", ["cod", "salmon", "pufferfish", "tropical_fish"], ENTITIES)


# ----------------------------------------------------------------------------------------- colors
def hexcol(h, s, v):
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, max(0.0, min(1.0, s)), max(0.0, min(1.0, v)))
    return "#%02x%02x%02x" % (round(r * 255), round(g * 255), round(b * 255))


def argb(h, s, v, a):
    return "#%02x%s" % (a, hexcol(h, s, v)[1:])


def palette(rng):
    """One random 'mood' for a biome: returns a dict of colors."""
    mood = rng.choice(["natural", "neon", "neon", "dark", "pastel", "toxic", "monochrome", "inverted"])
    h = rng.random()
    if mood == "natural":
        sky, fog = hexcol(0.58 + rng.uniform(-0.08, 0.08), rng.uniform(0.35, 0.6), rng.uniform(0.85, 1)), None
        fog = hexcol(0.58 + rng.uniform(-0.05, 0.05), rng.uniform(0.1, 0.3), 1.0)
        water = hexcol(0.6 + rng.uniform(-0.1, 0.1), rng.uniform(0.6, 0.8), rng.uniform(0.7, 0.9))
        grass = hexcol(0.27 + rng.uniform(-0.08, 0.08), rng.uniform(0.4, 0.7), rng.uniform(0.6, 0.85))
    elif mood == "neon":
        sky = hexcol(h, 1.0, 1.0)
        fog = hexcol(h + rng.uniform(-0.15, 0.15), rng.uniform(0.7, 1.0), 1.0)
        water = hexcol(h + rng.uniform(0.2, 0.6), 1.0, rng.uniform(0.7, 1.0))
        grass = hexcol(h + rng.uniform(0.3, 0.7), 1.0, rng.uniform(0.7, 1.0))
    elif mood == "dark":
        sky = hexcol(h, rng.uniform(0.5, 1.0), rng.uniform(0.04, 0.22))
        fog = hexcol(h + rng.uniform(-0.1, 0.1), rng.uniform(0.4, 0.9), rng.uniform(0.05, 0.3))
        water = hexcol(h + rng.uniform(0.0, 0.5), rng.uniform(0.5, 1.0), rng.uniform(0.15, 0.45))
        grass = hexcol(h + rng.uniform(0.0, 0.5), rng.uniform(0.4, 0.9), rng.uniform(0.2, 0.5))
    elif mood == "pastel":
        sky = hexcol(h, rng.uniform(0.2, 0.4), 1.0)
        fog = hexcol(h + rng.uniform(-0.1, 0.1), rng.uniform(0.1, 0.3), 1.0)
        water = hexcol(h + rng.uniform(0.1, 0.5), rng.uniform(0.3, 0.5), 1.0)
        grass = hexcol(h + rng.uniform(0.2, 0.6), rng.uniform(0.25, 0.45), 1.0)
    elif mood == "toxic":
        base = rng.choice([0.25, 0.3, 0.75, 0.85])
        sky = hexcol(base, rng.uniform(0.7, 1.0), rng.uniform(0.5, 0.9))
        fog = hexcol(base + 0.05, rng.uniform(0.6, 1.0), rng.uniform(0.4, 0.8))
        water = hexcol(base + rng.uniform(-0.1, 0.1), 1.0, rng.uniform(0.5, 0.9))
        grass = hexcol(base + rng.uniform(-0.1, 0.1), 1.0, rng.uniform(0.4, 0.8))
    elif mood == "monochrome":
        v = rng.uniform(0.15, 1.0)
        sky = hexcol(h, 0.0, v)
        fog = hexcol(h, 0.0, max(0.0, v - rng.uniform(0.0, 0.2)))
        water = hexcol(h, rng.uniform(0.0, 0.15), rng.uniform(0.3, 0.8))
        grass = hexcol(h, 0.0, rng.uniform(0.3, 0.8))
    else:  # inverted: red skies, green water, purple grass...
        sky = hexcol(rng.choice([0.0, 0.02, 0.95]), rng.uniform(0.7, 1.0), rng.uniform(0.6, 1.0))
        fog = hexcol(rng.choice([0.0, 0.05, 0.9]), rng.uniform(0.6, 1.0), rng.uniform(0.5, 0.9))
        water = hexcol(rng.choice([0.33, 0.15, 0.4]), rng.uniform(0.7, 1.0), rng.uniform(0.6, 1.0))
        grass = hexcol(rng.choice([0.78, 0.83, 0.1]), rng.uniform(0.6, 1.0), rng.uniform(0.6, 1.0))
    water_fog = hexcol(h + 0.5, rng.uniform(0.5, 1.0), rng.uniform(0.05, 0.4))
    foliage = hexcol(h + rng.uniform(0.2, 0.8), rng.uniform(0.5, 1.0), rng.uniform(0.5, 1.0))
    dry = hexcol(h + rng.uniform(0.1, 0.9), rng.uniform(0.4, 1.0), rng.uniform(0.5, 1.0))
    return dict(sky=sky, fog=fog, water=water, water_fog=water_fog, grass=grass, foliage=foliage, dry=dry)


# ----------------------------------------------------------------------------------- spawn lists
def count(rng, lo=1, hi=4):
    if rng.random() < 0.7:
        return rng.randint(lo, hi)
    a = rng.randint(lo, max(lo, hi - 1))
    return {"type": mc("uniform"), "min_inclusive": a, "max_inclusive": a + rng.randint(1, 3)}


def entries(rng, names, how_many, weight_lo, weight_hi, lo=1, hi=4):
    chosen = rng.sample(names, min(how_many, len(names)))
    return [{"type": mc(n), "count": count(rng, lo, hi), "weight": rng.randint(weight_lo, weight_hi)}
            for n in chosen]


def spawns(rng):
    by_cat = {}
    by_cat["monster"] = entries(rng, MONSTERS, rng.randint(1, 7), 5, 100)
    if rng.random() < 0.07 and EXOTIC:                      # the odd giant / wither / dragon, rarely
        by_cat["monster"].append({"type": mc(rng.choice(EXOTIC)), "count": 1, "weight": rng.randint(1, 4)})
    if rng.random() < 0.85:
        by_cat["creature"] = entries(rng, CREATURES, rng.randint(1, 5), 3, 14)
    if rng.random() < 0.40:
        by_cat["ambient"] = [{"type": mc("bat"), "count": 8, "weight": 10}]
    if WATER and rng.random() < 0.30:
        by_cat["water_creature"] = entries(rng, WATER, rng.randint(1, len(WATER)), 3, 15, 1, 4)
    if WATER_AMBIENT and rng.random() < 0.30:
        by_cat["water_ambient"] = entries(rng, WATER_AMBIENT, rng.randint(1, len(WATER_AMBIENT)), 5, 20, 3, 8)
    return {"argument": {"spawn_costs": {}, "spawns_by_category": by_cat}, "modifier": "overlay"}


# ----------------------------------------------------------------------------------------- biomes
def biome(i):
    rng = random.Random(0xB10 * 100003 + i)
    c = palette(rng)
    attrs = {
        "minecraft:gameplay/natural_mob_spawns": spawns(rng),
        "minecraft:visual/sky_color": c["sky"],
        "minecraft:visual/fog_color": c["fog"],
        "minecraft:visual/water_fog_color": c["water_fog"],
    }
    if PARTS and rng.random() < 0.40:
        attrs["minecraft:visual/ambient_particles"] = {
            "argument": [{"particle": {"type": mc(rng.choice(PARTS))},
                          "probability": round(rng.choice([0.002, 0.005, 0.01, 0.02, 0.05, 0.1]), 4)}],
            "modifier": "append"}
    if rng.random() < 0.55:
        amb = {}
        if LOOPS and rng.random() < 0.35:
            amb["loop"] = mc(rng.choice(LOOPS))
        if MOODS and rng.random() < 0.6:
            amb["mood"] = {"block_search_extent": 8, "offset": 2.0, "sound": mc(rng.choice(MOODS)),
                           "tick_delay": rng.choice([2000, 4000, 6000, 8000])}
        if ADDITIONS and rng.random() < 0.7:
            amb["additions"] = {"sound": mc(rng.choice(ADDITIONS)),
                                "tick_chance": round(rng.choice([0.0005, 0.001, 0.0111, 0.0222, 0.05]), 4)}
        if amb:
            attrs["minecraft:audio/ambient_sounds"] = amb
    if MUSIC and rng.random() < 0.45:
        lo = rng.choice([600, 3000, 6000, 12000])
        attrs["minecraft:audio/background_music"] = {
            "default": {"max_delay": lo * 2, "min_delay": lo, "sound": mc(rng.choice(MUSIC))}}
    for a in attrs:
        assert a.split(":", 1)[1] in ATTRS, f"unknown attribute {a}"
    return {
        "attributes": attrs,
        "carvers": [],
        "downfall": round(rng.uniform(0.0, 1.0), 2),
        "effects": {"water_color": c["water"], "grass_color": c["grass"],
                    "foliage_color": c["foliage"], "dry_foliage_color": c["dry"]},
        "features": [[] for _ in range(11)],
        "has_precipitation": rng.random() < 0.6,
        "temperature": round(rng.uniform(-0.5, 2.0), 2),
    }



# ---------------------------------------------------------------------------------- timelines
ANGLE_TRACKS = ("minecraft:visual/sun_angle", "minecraft:visual/moon_angle", "minecraft:visual/star_angle")


def timeline_cycle(index):
    period, flip, star_scale = CYCLES[index]
    f = period / 24000.0
    tracks = {}
    for name, track in DAY["tracks"].items():
        t = json.loads(json.dumps(track))
        kfs = t["keyframes"]
        for k in kfs:
            k["ticks"] = max(0, min(period - 1, int(round(k["ticks"] * f))))
        if name in ANGLE_TRACKS:
            if flip:                                   # swap the two values: the sun now moves the other way
                kfs[0]["value"], kfs[1]["value"] = kfs[1]["value"], kfs[0]["value"]
        else:
            dedup = []                                  # equal ticks would make zero-length segments
            for k in kfs:
                if dedup and dedup[-1]["ticks"] == k["ticks"]:
                    dedup[-1] = k
                else:
                    dedup.append(k)
            t["keyframes"] = dedup
        if name == "minecraft:visual/star_brightness" and star_scale != 1.0:
            for k in t["keyframes"]:
                k["value"] = round(min(1.0, k["value"] * star_scale), 3)
        tracks[name] = t
    return {"clock": f"{NS}:cycle_{index:02d}", "period_ticks": period, "tracks": tracks}


def timeline_frozen(index):
    at = FROZEN[index]
    sun = ((at - 6000) / 24000.0 * 360.0) % 360.0
    tracks = {}
    for name, track in DAY["tracks"].items():
        t = {k: v for k, v in track.items() if k not in ("keyframes", "ease")}
        if name == "minecraft:visual/sun_angle" or name == "minecraft:visual/star_angle":
            value = round(sun, 3)
        elif name == "minecraft:visual/moon_angle":
            value = round((sun + 180.0) % 360.0, 3)
        else:                                           # step-sample the vanilla keyframes at tick `at`
            before = [k for k in track["keyframes"] if k["ticks"] <= at]
            value = (before[-1] if before else track["keyframes"][-1])["value"]
        t["keyframes"] = [{"ticks": 0, "value": value}, {"ticks": 1, "value": value}]
        tracks[name] = t
    return {"clock": f"{NS}:frozen_{index:02d}", "period_ticks": 24000, "tracks": tracks}


def timeline_names():
    return [f"cycle_{i:02d}" for i in range(len(CYCLES))] + [f"frozen_{i:02d}" for i in range(len(FROZEN))]

# ----------------------------------------------------------------------------- dimension types
def bed_rule(rng, kind):
    msg = {"translate": "block.minecraft.bed.no_sleep"}
    r = rng.random()
    if kind == "overworld":
        if r < 0.55:
            return {"can_set_spawn": "always", "can_sleep": "when_dark", "error_message": msg}
        if r < 0.75:
            return {"can_set_spawn": "never", "can_sleep": "when_dark", "error_message": msg}
    elif r < 0.25 and kind == "end":
        return {"can_set_spawn": "always", "can_sleep": "when_dark", "error_message": msg}
    return {"can_set_spawn": "never", "can_sleep": "never", "destroy_on_use": True}   # the bed explodes


def spawn_level(rng):
    r = rng.random()
    if r < 0.55:
        return {"type": mc("uniform"), "max_inclusive": 7, "min_inclusive": 0}
    if r < 0.70:
        return 7
    if r < 0.85:
        return 15
    return {"type": mc("uniform"), "max_inclusive": 15, "min_inclusive": 0}


def ambient_light(rng):
    return rng.choice([0.0, 0.0, 0.0, 0.05, 0.1, 0.1, 0.25, 0.25, 0.5, 1.0])


def tint(rng, lo=0.0, hi=0.4):
    return hexcol(rng.random(), rng.uniform(0.0, 0.9), rng.uniform(lo, hi))


def base_dim(rng):
    return {
        "coordinate_scale": 1.0,
        "has_ender_dragon_fight": False,
        "height": 384,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 384,
        "min_y": -64,
        "monster_spawn_block_light_limit": 0,
    }


def dim_overworld(rng, index):
    d = base_dim(rng)
    names = timeline_names()
    if index % 6 == 0:                                          # a few ordinary days, so the pool is not all odd
        tl = "cycle_00"
    elif rng.random() < 0.30:                                   # frozen sky
        tl = f"frozen_{rng.randrange(len(FROZEN)):02d}"
    else:                                                       # a (possibly very short or very long) day
        tl = f"cycle_{rng.choices(range(len(CYCLES)), weights=[5] + [2] * (len(CYCLES) - 1))[0]:02d}"
    assert tl in names
    d.update({
        "ambient_light": ambient_light(rng),
        "default_clock": f"{NS}:{tl}",
        "has_ceiling": False,
        "has_fixed_time": False,
        "has_skylight": rng.random() < 0.9,
        "monster_spawn_light_level": spawn_level(rng),
        "timelines": [f"{NS}:{tl}"],
    })
    if rng.random() < 0.2:
        d["monster_spawn_block_light_limit"] = 15
    sky_h = rng.random()
    a = {
        "minecraft:audio/ambient_sounds": {"mood": {"block_search_extent": 8, "offset": 2.0,
                                                    "sound": mc("ambient.cave"), "tick_delay": 6000}},
        "minecraft:audio/background_music": {
            "creative": {"max_delay": 24000, "min_delay": 12000, "sound": mc("music.creative")},
            "default": {"max_delay": 24000, "min_delay": 12000, "sound": mc("music.game")}},
        "minecraft:gameplay/bed_rule": bed_rule(rng, "overworld"),
        "minecraft:gameplay/nether_portal_spawns_piglin": rng.random() < 0.5,
        "minecraft:gameplay/respawn_anchor_works": rng.random() < 0.2,
        "minecraft:gameplay/straw_bed_rule": {"can_set_spawn": "never", "can_sleep": "when_dark",
                                               "destroy_on_leave": True,
                                               "error_message": {"translate": "block.minecraft.bed.no_sleep"}},
        "minecraft:visual/ambient_light_color": tint(rng),
        "minecraft:visual/cloud_color": argb(sky_h, rng.uniform(0.0, 0.5), 1.0, rng.choice([0xcc, 0xff, 0x99])),
        "minecraft:visual/cloud_height": round(rng.uniform(96.0, 380.0), 2),
        "minecraft:visual/fog_color": hexcol(sky_h, rng.uniform(0.1, 0.6), rng.uniform(0.7, 1.0)),
        "minecraft:visual/sky_color": hexcol(sky_h + rng.uniform(-0.05, 0.05), rng.uniform(0.3, 0.9),
                                              rng.uniform(0.7, 1.0)),
    }
    a["minecraft:visual/moon_phase"] = rng.choice(MOON_PHASES)
    if rng.random() < 0.15:
        a["minecraft:visual/star_brightness"] = 0.5            # stars shine in broad daylight
    if rng.random() < 0.45:                                    # tint the whole lit world
        h = rng.random()
        a["minecraft:visual/sky_light_color"] = hexcol(h, rng.uniform(0.45, 1.0), rng.uniform(0.75, 1.0))
        a["minecraft:visual/ambient_light_color"] = hexcol(h + rng.uniform(-0.1, 0.1), rng.uniform(0.4, 1.0),
                                                           rng.uniform(0.15, 0.5))
    if rng.random() < 0.08:
        a["minecraft:gameplay/water_evaporates"] = True
    if rng.random() < 0.10:
        a["minecraft:gameplay/fast_lava"] = True
    if rng.random() < 0.20:
        a["minecraft:gameplay/snow_golem_melts"] = True
    if rng.random() < 0.20:                                   # thick fog
        a["minecraft:visual/fog_start_distance"] = float(rng.randint(0, 12))
        a["minecraft:visual/fog_end_distance"] = float(rng.randint(40, 140))
    d["attributes"] = a
    return d


def dim_end(rng):
    d = base_dim(rng)
    d.update({
        "ambient_light": rng.choice([0.0, 0.1, 0.25, 0.25, 0.5]),
        "default_clock": mc("the_end"),
        "has_ceiling": False,
        "has_fixed_time": True,
        "has_skylight": True,
        "monster_spawn_light_level": rng.choice([15, 15, 7, {"type": mc("uniform"), "max_inclusive": 15,
                                                               "min_inclusive": 0}]),
        "skybox": "end",
        "timelines": "#minecraft:in_end",
    })
    d["attributes"] = {
        "minecraft:audio/ambient_sounds": {"mood": {"block_search_extent": 8, "offset": 2.0,
                                                    "sound": mc("ambient.cave"), "tick_delay": 6000}},
        "minecraft:audio/background_music": {"default": {"max_delay": 24000, "min_delay": 6000,
                                                          "replace_current_music": True,
                                                          "sound": mc("music.end")}},
        "minecraft:gameplay/bed_rule": bed_rule(rng, "end"),
        "minecraft:gameplay/respawn_anchor_works": rng.random() < 0.3,
        "minecraft:gameplay/straw_bed_rule": {"can_set_spawn": "never", "can_sleep": "never",
                                               "destroy_on_use": True},
        "minecraft:visual/ambient_light_color": tint(rng, 0.1, 0.5),
        "minecraft:visual/fog_color": tint(rng, 0.03, 0.3),
        "minecraft:visual/sky_color": rng.choice(["#000000", "#000000", tint(rng, 0.0, 0.25)]),
        "minecraft:visual/sky_light_color": hexcol(rng.random(), rng.uniform(0.3, 1.0), rng.uniform(0.6, 1.0)),
        "minecraft:visual/sky_light_factor": rng.choice([0.0, 0.0, 0.25, 0.5, 1.0]),
    }
    return d


def dim_nether(rng):
    d = base_dim(rng)
    d.update({
        "ambient_light": rng.choice([0.0, 0.05, 0.1, 0.1, 0.2, 0.4]),
        "cardinal_light": "nether",
        "has_ceiling": False,
        "has_fixed_time": True,
        "has_skylight": False,
        "monster_spawn_block_light_limit": 15,
        "monster_spawn_light_level": 7,
        "skybox": "none",
        "timelines": "#minecraft:in_nether",
    })
    a = {
        "minecraft:gameplay/bed_rule": bed_rule(rng, "nether"),
        "minecraft:gameplay/can_start_raid": False,
        "minecraft:gameplay/fast_lava": rng.random() < 0.8,
        "minecraft:gameplay/piglins_zombify": False,
        "minecraft:gameplay/respawn_anchor_works": True,
        "minecraft:gameplay/sky_light_level": 4.0,
        "minecraft:gameplay/snow_golem_melts": True,
        "minecraft:gameplay/straw_bed_rule": {"can_set_spawn": "never", "can_sleep": "never",
                                               "destroy_on_use": True},
        "minecraft:gameplay/water_evaporates": rng.random() < 0.7,
        "minecraft:visual/ambient_light_color": tint(rng, 0.1, 0.5),
        "minecraft:visual/default_dripstone_particle": {"type": mc("dripping_dripstone_lava")},
        "minecraft:visual/fog_end_distance": float(rng.randint(40, 200)),
        "minecraft:visual/fog_start_distance": float(rng.randint(0, 24)),
        "minecraft:visual/sky_light_color": rng.choice(["#7a7aff", "#7a7aff", hexcol(rng.random(), 0.8, 1.0)]),
        "minecraft:visual/sky_light_factor": 0.0,
    }
    d["attributes"] = a
    return d


def dimension_type(i):
    rng = random.Random(0xD1E * 100003 + i)
    if i < OVERWORLD_TYPES:
        d = dim_overworld(rng, i)
    elif i < OVERWORLD_TYPES + END_TYPES:
        d = dim_end(rng)
    else:
        d = dim_nether(rng)
    for a in d["attributes"]:
        assert a.split(":", 1)[1] in ATTRS, f"unknown attribute {a}"
    return d


# ---------------------------------------------------------------------------------------- output
def dump(obj):
    return json.dumps(obj, indent=2, sort_keys=True) + "\n"


def planned(root):
    out = {}
    for i in range(BIOME_COUNT):
        out[root / "worldgen" / "biome" / f"chaos_{i:03d}.json"] = dump(biome(i))
    for i in range(DIM_TYPE_COUNT):
        out[root / "dimension_type" / f"chaos_{i:02d}.json"] = dump(dimension_type(i))
    for i in range(len(CYCLES)):
        out[root / "world_clock" / f"cycle_{i:02d}.json"] = "{}\n"
        out[root / "timeline" / f"cycle_{i:02d}.json"] = dump(timeline_cycle(i))
    for i in range(len(FROZEN)):
        out[root / "world_clock" / f"frozen_{i:02d}.json"] = "{}\n"
        out[root / "timeline" / f"frozen_{i:02d}.json"] = dump(timeline_frozen(i))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="validate and compare with disk; write nothing")
    ap.add_argument("--namespace", default=NS)
    args = ap.parse_args()
    root = ROOT / "src/main/resources/data" / args.namespace
    files = planned(root)

    # structural validation of everything we are about to write
    problems = []
    java = ROOT / "src/main/java/com/jrock/infinity/worldgen/ChaosTerrain.java"
    if java.exists():
        import re
        src = java.read_text()
        for name, value in (("BIOME_COUNT", BIOME_COUNT), ("DIMENSION_TYPE_COUNT", DIM_TYPE_COUNT)):
            m = re.search(rf"{name}\s*=\s*(\d+)", src)
            if not m or int(m.group(1)) != value:
                problems.append(f"ChaosTerrain.{name} is {m.group(1) if m else 'missing'} "
                                f"but the generator produces {value}")
    for path, text in files.items():
        obj = json.loads(text)
        if "worldgen" in path.parts:
            if len(obj["features"]) != 11:
                problems.append(f"{path.name}: features must be 11 lists")
            cats = obj["attributes"]["minecraft:gameplay/natural_mob_spawns"]["argument"]["spawns_by_category"]
            for cat, lst in cats.items():
                for e in lst:
                    if e["type"].split(":", 1)[1] not in ENTITIES:
                        problems.append(f"{path.name}: unknown entity {e['type']}")
        elif "timeline" in path.parts:
            if obj["period_ticks"] <= 0:
                problems.append(f"{path.name}: period_ticks must be positive")
            for tname, track in obj["tracks"].items():
                if tname.split(":", 1)[1] not in ATTRS:
                    problems.append(f"{path.name}: unknown attribute {tname}")
                ticks = [k["ticks"] for k in track["keyframes"]]
                if ticks != sorted(ticks) or min(ticks) < 0 or max(ticks) >= obj["period_ticks"]:
                    problems.append(f"{path.name}: {tname} keyframe ticks out of order or outside the period")
            if obj["clock"].split(":", 1)[1] not in {n for n in timeline_names()}:
                problems.append(f"{path.name}: clock {obj['clock']} has no matching world_clock file")
        elif "world_clock" in path.parts:
            pass
        else:
            if (obj["min_y"], obj["height"], obj["logical_height"]) != (-64, 384, 384):
                problems.append(f"{path.name}: world height must stay -64/384 to match ChaosTerrain")
            for ref in ([obj["default_clock"]] if "default_clock" in obj else []) + (
                    obj["timelines"] if isinstance(obj["timelines"], list) else []):
                if ref.startswith(NS + ":") and ref.split(":", 1)[1] not in set(timeline_names()):
                    problems.append(f"{path.name}: references unknown {ref}")
    if problems:
        print("\n".join("ERROR " + p for p in problems))
        sys.exit(1)

    if args.check:
        stale = [p for p, t in files.items() if not p.exists() or p.read_text() != t]
        print(f"{len(files)} files validated against 26.3 registries; {len(stale)} out of date")
        for w in sorted(set(WARNINGS)):
            print("note:", w)
        if stale:
            print("run:  python3 tools/gen_chaos_data.py")
            sys.exit(1)
        return

    for path, text in files.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)
    print(f"wrote {BIOME_COUNT} biomes and {DIM_TYPE_COUNT} dimension types to {root}")
    for w in sorted(set(WARNINGS)):
        print("note:", w)


try:  # optional extras: more fog, particle, colour and light variety
    import chaos_extras
    chaos_extras.install(sys.modules[__name__])
except ImportError:
    pass

if __name__ == "__main__":
    main()
