# World generation

How an Endless Portals dimension gets its look and feel. Everything below is a pure function of the
dimension's seed (which comes from the book), so the same book always leads to the same world.

## What is random per dimension

| Layer | What varies | Where |
| --- | --- | --- |
| **Terrain** | One of 29 shapes. 11 are chaotic: patchwork, warped, swiss, shattered, strata, spires, mixed sea, cracked, **Nether** (bedrock-roofed cavern, lava sea), **End** (big central island plus drifting islands, tall pillars) and **Layers** (superflat-style stacked layers). 18 are calmer classic shapes. Scale, height and sea level are rolled per dimension. | `ChaosTerrain`, `InfinityChunkGenerator` |
| **Blocks** | Surface, subsurface and stone blocks, plus 8 "strata" blocks and 4 "flora" blocks from a pool of unrelated blocks | `InfinityBlockPalette`, `ChaosPalette` |
| **Features** | On the ground: poles, blob trees, mushrooms, crystals, boulders; lakes of water, lava or frozen water; towers, pyramids, arches and stone rings of random blocks. In the sky: giant floating spheres, cubes and rings. | `ChaosTerrain` |
| **Biomes** | 1 to 5 biomes laid out as irregular patches of roughly 150 blocks; about 75% from the chaos pool | `InfinityBiomeSource` |
| **Per biome** | Sky, fog, water, water-fog, grass, foliage colors; ambient particles; ambient sounds; background music; natural mob spawns, with the occasional giant or ender dragon | `worldgen/biome/chaos_*.json` |
| **Dimension type** | One of 48: **Overworld-style**, **End-style** (End skybox, frozen time, End sky flash) or **Nether-style** (no sky, flat lighting, fast lava). Rolls light tint, sky/fog/cloud colors, cloud height, fog distance, moon phase, daytime stars, bed rules (sleep, set spawn, or explode), respawn anchors, water evaporation, mob light levels. | `dimension_type/chaos_*.json` |
| **Day length** | Overworld-style dimensions get their own clock and day timeline: a day from 5 seconds to 80 minutes, a sun that runs backwards, brighter stars, or a sky frozen at morning, noon, dusk, midnight or pre-dawn | `timeline/`, `world_clock/` |
| **Physics** | About 58% of procedural dimensions change gravity (0.12x to 3x). Jump strength is compensated so heavy dimensions never trap you. Players only. | `DimensionProfile`, `DimensionPhysics` |
| **Portal color** | Minecraft's animated Nether Portal texture cycles through the full RGB hue wheel; the destination selects a different starting hue. | `EndlessPortalBlock`, `EndlessPortalsClient`, `tools/gen_textures.py` |

Dimensions that already exist keep their chunks; only newly generated chunks, and the sky, lighting
and time of the dimension, change when you update.

**Safe arrival.** Every chaotic dimension clears a landing pad at the destination spawn and a shaft above
it all the way to the build limit, so the pad is always the highest block there: a heightmap-based spawn
or return portal can never land on a floating island, the Nether roof, or anything else overhead.

## How the data pools are made

The 26.x data format moved sky, fog, sounds, particles, mob spawns, time and lighting into
**environment attributes** and **timelines**, and a single wrong id inside a biome stops the server from
starting. So the pools are not hand-written:

```
python3 tools/gen_chaos_data.py           # (re)generate biomes, dimension types, clocks and timelines
python3 tools/gen_chaos_data.py --check   # validate and verify the files on disk are up to date
python3 tools/gen_textures.py             # bookshelf animations, portal models and blockstate
python3 tools/gen_icon.py                 # the mod icon
```

* The templates mirror the real vanilla 26.3 files (`plains`, `overworld`, `the_end`, `the_nether`, and the
  `day` timeline), so the structure is known good.
* Every sound, particle, mob and attribute id is checked against `tools/data/registry_ids_26_3.json`, the
  real 26.3 registries. Ids that do not exist are dropped, not written. (Two of the first draft's ids, the
  `cherry_leaf` particle and `music.overworld.jungle_and_forest`, did not exist in 26.3 and were caught
  this way.) Mobs of the `MISC` category (villagers, golems) are deliberately never used.
* Every custom day timeline has **its own clock and no time markers**, so nothing can collide with the
  vanilla clocks or markers.
* The generator is deterministic, and `--check` also confirms `ChaosTerrain.BIOME_COUNT` and
  `DIMENSION_TYPE_COUNT` match the number of files. The **Validate generated data** workflow runs it on
  every push.

**Updating for a new Minecraft version:** replace `tools/data/registry_ids_26_3.json` with the new
version's registries (the `registries/data.min.json` file of the
[misode/mcmeta](https://github.com/misode/mcmeta) `<version>-summary` branch, keeping the
`sound_event`, `entity_type`, `particle_type`, `environment_attribute`, `world_clock`, `timeline`,
`dimension_type` and `worldgen/biome` entries), re-check the templates (including
`tools/data/vanilla_day_timeline_26_3.json`) against the new vanilla files, then run the generator.

## Compared with 20w14&infin;

| 20w14&infin; feature | Status |
| --- | --- |
| Random terrain per dimension | Done (29 shapes) |
| Overworld, Nether and End style generation | Done (Nether family, End family, plus layered superflat) |
| Random blocks in the terrain | Done |
| Funky flora made of random blocks | Done (poles, trees, mushrooms, crystals, boulders) |
| Lakes of random fluids | Done (water, lava, frozen) |
| Random structures | Done as custom structures (towers, pyramids, arches, henges, raised bridges, floating sky citadels, broken rings and ziggurats built from random blocks); vanilla structures are not used |
| Shapes in the sky | Done (floating spheres, cubes, rings) |
| Several biomes per dimension | Done (1 to 5 patches) |
| Random sky, fog, water, grass and foliage colors | Done |
| Random ambient particles, sounds and music | Done |
| Random mobs per biome, including giants and dragons | Done |
| Overworld, End and Nether style skies | Done |
| Random day length, frozen time | Done |
| Moon phase, daytime stars, sun direction | Done |
| Odd lighting, exploding beds, respawn anchors, fast lava | Done |
| Whole-world color tint | Partial: lit surfaces and the lightmap are tinted; menus and the HUD are not |
| Random gravity | Done for players; mobs and items keep normal gravity |
| Portal color matching the destination | Done (32 hues) |
| Random trees, ores and lakes using vanilla placed features | Replaced by the custom features above |
| Random sun and moon size, extra moons | **Not done** |
| Random star density | **Not possible as data** (the star pattern is fixed in 26.3; only brightness and angle vary) |
| Pitch-shifted sounds | **Not done** |
| Whole-screen post-processing shader | **Not done** |

### Why the rendering features are not in

Sun and moon size, extra moons, pitch shifting and a screen shader all need code that runs inside the
client's renderer or sound engine. That code changes between Minecraft versions, and I cannot compile
against 26.3 or run the client where this was written. Hooks guessed from other versions would silently do
nothing, which is worse than being honest about it. What I verified from public sources:

* Iris's mixins for 26.x target `SkyRenderer.renderSun(float, PoseStack)` and
  `renderMoon(MoonPhase, float, PoseStack)`.
* Documentation verified against **26.3** describes a different design: `SkyRenderer` builds every buffer
  (stars, moon phases) in its constructor and fills a per-frame `SkyRenderState`, so hooks written for the
  older methods would not match.

To write them properly, run the **Dump client sources** workflow (Actions tab). It decompiles Minecraft and
uploads `SkyRenderer`, `SoundEngine` and the related classes as `client-sources.tar.gz`. With those real
files the hooks can be written against what 26.3 actually contains.

## Credits

The idea of generating a full set of random sky, biome and dimension properties per dimension is also the
approach of [Infinite Dimensions](https://tangled.org/codexarchonic.nekoweb.org/ProjectInfinity) by
codexarchonic and Cassian, whose documentation was used as a reference for what a 1:1 recreation of
20w14&infin; involves. No code, assets or data from that project are used here; everything in this
repository is written from scratch against the vanilla 26.3 data format.
