# World generation

How an Endless Portals dimension gets its look. Everything below is a pure function of the dimension's
seed (which comes from the book), so the same book always leads to the same world.

## What is random per dimension

| Layer | What varies | Where |
| --- | --- | --- |
| **Terrain** | One of 26 shapes: 8 chaotic ones (patchwork, warped, swiss, shattered, strata, spires, mixed sea, cracked) and 18 classic ones. Scale, height and sea level are rolled per dimension. | `ChaosTerrain`, `InfinityChunkGenerator` |
| **Blocks** | Surface, subsurface and stone blocks, plus 8 "strata" blocks and 4 "flora" blocks taken from a pool of unrelated blocks | `InfinityBlockPalette`, `ChaosPalette` |
| **Flora** | Poles, blob trees, mushrooms, crystals and boulders built from the random flora blocks | `ChaosTerrain` |
| **Biomes** | 1 to 5 biomes laid out as irregular patches of roughly 150 blocks. About 75% come from the chaos pool, the rest are vanilla biomes. | `InfinityBiomeSource` |
| **Per biome** | Sky, fog, water, water-fog, grass, foliage and dry-foliage colors; ambient particles; ambient sounds (loop, mood, additions); background music; natural mob spawns, including the occasional giant or ender dragon | `worldgen/biome/chaos_*.json` |
| **Dimension type** | One of 48: **Overworld-style**, **End-style** (End skybox, frozen time) or **Nether-style** (no sky, flat lighting, fast lava). Each rolls ambient light, sky light, sky/fog/cloud colors, cloud height, fog distance, bed rules (sleep, set spawn, or explode), respawn anchors, water evaporation, mob light levels. | `dimension_type/chaos_*.json` |

Dimensions that already exist keep their chunks; only newly generated chunks and the dimension's sky
and lighting change when you update.

## How the data pools are made

The 26.x data format moved sky, fog, sounds, particles and mob spawns into **environment attributes**,
and a single wrong id inside a biome stops the server from starting. So the pools are not hand-written:

```
python3 tools/gen_chaos_data.py           # (re)generate the 128 biomes and 48 dimension types
python3 tools/gen_chaos_data.py --check   # validate and verify the files on disk are up to date
```

* The templates inside the generator mirror the real vanilla 26.3 `plains`, `overworld`, `the_end`
  and `the_nether` files, so the structure is known good.
* Every sound, particle, mob and attribute id is checked against `tools/data/registry_ids_26_3.json`,
  the real 26.3 registries. Ids that do not exist are dropped, not written. (Two of the first draft's ids,
  the `cherry_leaf` particle and `music.overworld.jungle_and_forest`, did not exist in 26.3 and were
  caught this way.) Mobs of the `MISC` category (villagers, golems) are deliberately never used, to stay on the
  safe side of what spawn lists accept.
* The generator is deterministic, and `--check` also confirms `ChaosTerrain.BIOME_COUNT` and
  `DIMENSION_TYPE_COUNT` match the number of files. The **Validate generated data** workflow runs it on
  every push.

**Updating for a new Minecraft version:** replace `tools/data/registry_ids_26_3.json` with the new
version's registries (the `registries/data.min.json` file of the
[misode/mcmeta](https://github.com/misode/mcmeta) `<version>-summary` branch, keeping the
`sound_event`, `entity_type`, `particle_type`, `environment_attribute`, `world_clock`, `timeline`,
`dimension_type` and `worldgen/biome` entries), re-check the templates against the new vanilla files, then
run the generator.

## Compared with 20w14&infin;

The original snapshot randomized far more than terrain. This is where Endless Portals stands:

| 20w14&infin; feature | Status |
| --- | --- |
| Random terrain per dimension | Done (26 shapes, 8 of them chaotic) |
| Random blocks in the terrain | Done |
| Funky flora made of random blocks | Done for 3 chaotic shapes |
| Several biomes per dimension | Done (1 to 5 patches) |
| Random sky, fog, water, grass and foliage colors | Done |
| Random ambient particles, sounds and music | Done |
| Random mobs per biome, including giants and dragons | Done |
| Overworld, End and Nether style skies | Done (End skybox and no sky) |
| Frozen time in some dimensions | Done (End-style and Nether-style) |
| Odd lighting, exploding beds, respawn anchors, fast lava | Done |
| Random day length (fast and slow cycles) | **Not yet** (needs custom timelines, see below) |
| Random sun and moon size, extra moons, star density | **Not yet** (client rendering) |
| Whole-screen color tint | **Not yet** (client post-processing) |
| Random gravity | **Not yet** |
| Pitch-shifted sounds | **Not yet** |
| Portal color matching the destination (continuous hue) | Partial (9 rainbow variants) |
| Random vanilla features (trees, ores, lakes with swapped blocks) | **Not yet** |
| Random structures | **Not yet** |
| Terrain families: Nether with a bedrock ceiling, End islands | **Not yet** |

### Why the "not yet" items are separate steps

* **Day length.** 26.x defines the day with *timelines* and *world clocks*. A custom day timeline would
  share clock and time-marker ids with the vanilla ones, and I could not verify that duplicates are safe
  to load, so this step needs testing in game.
* **Sun, moon, tint, gravity, pitch.** These are client-side or need new attributes; they need real
  rendering code that the CI server smoke test cannot exercise.
* **Features and structures.** They need generated placed-feature JSON built from random blocks.

## Credits

The idea of generating a full set of random sky, biome and dimension properties per dimension is also the
approach of [Infinite Dimensions](https://tangled.org/codexarchonic.nekoweb.org/ProjectInfinity) by
codexarchonic and Cassian, whose documentation was used as a reference for what a 1:1 recreation of
20w14&infin; involves. No code, assets or data from that project are used here; everything in this
repository is written from scratch against the vanilla 26.3 data format.
