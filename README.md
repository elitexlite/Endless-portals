<div align="center">

<img src="src/main/resources/assets/endless_portals/icon.png" alt="Endless Portals" width="128" height="128">

# Endless Portals

### Throw a book into a Nether Portal. Walk into a world written by its words.

A Fabric mod for Minecraft **26.3** that revives the *20w14∞* April Fools snapshot: corrupted terrain and Far Lands,
every block in the game, structures built out of the wrong things, and portals that glow in their own colour.

[![Build](https://github.com/elitexlite/Endless-portals/actions/workflows/build.yml/badge.svg)](https://github.com/elitexlite/Endless-portals/actions/workflows/build.yml)
![Minecraft](https://img.shields.io/badge/Minecraft-26.3-62B47A?style=flat-square)
![Fabric](https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-25-ED8B00?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

[Install](#installation) · [Quick start](#quick-start) · [Dimensions that last](#dimensions-that-last) · [Worlds](#procedural-worlds) · [Secret books](#secret-books) · [Building](#building-from-source)

</div>

---

## Highlights

| | |
|---|---|
| 📖 **Books are worlds** | The same words always open the same dimension, on any server. Every distinct book is its own world. |
| 🧱 **Any block in the game** | Terrain, strata, flora and structures draw from *every* block, modded ones included. |
| 🌀 **Corrupted terrain** | Far Lands, chunk errors, glitched biome patches, integer-overflow stripes and more, on top of the original chaos styles. |
| 🏰 **Every structure, remixed** | Villages, mansions, ancient cities, strongholds... generate anywhere, often built from swapped blocks. |
| 🎨 **Fog, particles, colours, light** | Per-dimension skies, fog distances, ambient particles, light tints, and the occasional tinted menu. |
| 🪐 **Gravity that matters** | Floaty or crushing gravity, with fall damage that follows it. |
| 🌈 **Portals with identity** | Solid, specific colours for normal portals, rainbow for special ones, and a loading animation in the same colour. |
| 🛡️ **Safe exploring** | Dimensions you never touched clean up after themselves. Placing a block or dying keeps one forever. |

---

## Installation

| Requirement | Version |
| --- | --- |
| Minecraft: Java Edition | 26.3 |
| Java | 25 or newer |
| [Fabric Loader](https://fabricmc.net/use/) | 0.20.1 or newer |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.166.2+26.3 or newer |

1. Install Fabric Loader for Minecraft 26.3 and put **Fabric API** in your `mods` folder.
2. Download the latest `EndlessPortals-*.zip` from the [Releases page](https://github.com/elitexlite/Endless-portals/releases/latest).
3. Extract it and copy the **`.jar`** (not the zip) into `.minecraft/mods`.

The mod is needed on **both client and server**.

## Quick start

1. **Get a book.** Craft a [Box of Infinite Books](#box-of-infinite-books) or a [Rainbow Infinite Bookshelf](#rainbow-infinite-bookshelf), or write and sign your own.
2. Build and light a standard **Nether Portal**.
3. **Throw the book into it.** The frame becomes an Endless Portal.
4. Stand in the portal and watch it fill with its colour, then step out the other side. A return portal waits near spawn.

Want a specific place? Sign a book titled `library`, `farlands` or any other [secret title](#secret-books).

---

## Features

### Rainbow Infinite Bookshelf

A glowing bookshelf that hands out a **freshly written, signed book on every right-click**. Recipe (shapeless): 1 Box of Infinite Books + the 7 rainbow dyes. Every book takes the next number from a counter saved with the world, printed in the title and on the last page, so **no two books ever lead to the same dimension**.

### Box of Infinite Books

Recipe: 8 books around a bookshelf. Right-click for a book; the box always gives the same book for its position. Right-click with an **Echo Shard** to bind the seed permanently (the box glows, and keeps its seed when broken and replaced).

### Endless Portal

- **Specific colours.** Ordinary procedural dimensions use one of **16 solid colours** (red, orange, yellow, lime, green, teal, cyan, blue, indigo, purple, magenta, pink, white, silver, gold, brown). **Special** portals (secret-title dimensions and return portals) keep the rainbow hues.
- **Travel animation in the portal's colour.** Standing in a portal plays the familiar swirl, and a wash in the portal's own colour fades in over about four seconds.
- **Breaks as one.** Breaking any portal block removes the whole portal; breaking a frame block collapses it.
- **Redirect.** Throw a different book into an existing portal to point it elsewhere.
- **Return portals** appear near the destination's spawn on first arrival.

---

## Dimensions that last

A brand-new procedural dimension is **temporary** until you commit to it. When the last visitor leaves, it is deleted, unless any of these is true:

| It stays forever if... | |
| --- | --- |
| 💀 **a player died in it** | Your items are never lost, picked up or not. |
| 🧱 **a player placed a block** | Blocks, buckets of water or lava, anything. |
| ⛏️ **20 or more blocks were mined** | As before. |
| 🎒 **items are still lying around** | At cleanup time any loose item makes the dimension permanent. |

Named dimensions are never deleted automatically.

### Delete codes

You can delete a dimension on purpose with a **delete-code book**: a signed Written Book whose title **or** first page starts with the obfuscation code `§k` followed by one of `delete`, `erase`, `purge`, `destroy`, `unmake`, `collapse`, `oblivion`.

- **Throw it into the Endless Portal that leads there, from the overworld** (or any dimension outside this mod's). The book is consumed, anyone still inside is sent to the overworld spawn, and the dimension and its files are deleted.
- **Dropped on the ground inside the dimension, or thrown into its return portal, nothing happens.** The book is kept.
- A delete-code book never creates or redirects a portal.
- Named dimensions cannot be deleted. The portal stays, and its dimension is regenerated from scratch the next time anyone enters, which makes it a reset.

The vanilla book editor strips `§`, so make code books with a command, for example:

```
/give @s written_book[written_book_content={title:"§kdelete",author:"Admin",pages:["§kdelete"]}]
```

---

## How books choose a dimension

The first rule that matches wins:

1. **Delete code.** See above; never a destination.
2. **Generated book.** 16 pages of two lowercase hex characters each spell a 32-character dimension id (the Box of Infinite Books format).
3. **Secret title.** The trimmed, lowercased title exactly matches a [secret book](#secret-books).
4. **Content hash.** Otherwise all page text is lowercased and hashed with MD5. The title is ignored.

Different titles with identical pages go to the same place; one changed letter goes somewhere else entirely. A book with no title is rejected.

---

## Procedural worlds

Roughly two out of three dimensions are **chaotic**; the rest use one of 18 calm classic styles. Everything is a pure function of the book, so a world looks the same for everyone.

### Any block in the game

Terrain, strata, veins, flora and glow blocks are drawn from **every block** (sorted by id, so load order never changes a world): full cubes for terrain, anything with a collision shape for flora. Blocks that fall, hold items, are fluids or are technical (barriers, command blocks...) are skipped.

### Chaotic terrain

| Style | What it is |
| --- | --- |
| Patchwork · Warped · Swiss · Shattered · Strata · Spires · Mixed sea · Cracked · Nether · End · Layers | The original families: Voronoi landforms, overhangs and arches, tunnel-riddled rock, drifting islands, banded canyons, needle peaks, lava seas, floating End islands... |
| **Far Lands East** | Normal terrain until x=96, then the noise overflows: terrain stops changing along X and becomes endless walls and sheets. |
| **Far Lands Ring** | The same, radially: spokes of wall and sheet beyond 112 blocks. |
| **Chunk errors** | Every chunk has its own height error. Some are missing, some are towers. |
| **Corrupt biomes** | Hard-edged cells, each a different mini-landform: lava pit, pillar field, spikes, checkerboard, floating slab, sheer tower. |
| **Overflow** | 4×4 columns of height from wrapped integer arithmetic: stripes and staircase glitches. |
| **Sheets** | Thin, hole-ridden vertical walls repeating in both directions. |
| **Voxel soup** | Random 6-block cubes that thin out with height. |
| **Hanging** | Mountains hanging from the sky above a low floor. |
| **Steps** | Terrain quantised into 8-block steps with sheer walls. |
| **Sawtooth** | Diagonal ramps that snap back down, like a wrapped coordinate. |

Chaotic dimensions also grow flora (poles, blob trees, mushrooms, crystals, boulders), lakes of random fluids, giant floating shapes, and seeded ruins built from the dimension's palette. Every one carves a flat landing pad at spawn.

### Structures

- **Vanilla structures generate everywhere.** The dimension's biomes are added to every `has_structure` biome tag, so villages, pillager outposts, mansions, ancient cities, trial chambers, mineshafts, strongholds, temples, bastions, ruined portals and the rest all appear, with their normal spacing.
- **Built from the wrong things.** About 60% of dimensions swap the solid blocks of those structures for other blocks, consistently per dimension: one world's cobblestone might be amethyst everywhere, its planks sea lanterns. Containers, doors and other non-cube blocks keep their identity.

### Skies, fog, particles, colour and light

Each dimension picks one of 48 dimension types (Overworld-, End- and Nether-style) and up to five of 128 generated biomes, which randomise:

- **Sky, cloud and water colours**, day length (a 5-second day to 80 minutes, frozen skies, backwards suns).
- **Fog**: start and end distance for air, water, sky and clouds, per dimension and per biome.
- **Particles**: several ambient particle kinds at once (ash, spores, fireflies, honey drips, smoke...).
- **Light**: ambient light level, sky and ambient light tints, directionless shading, even a dimmer sky.
- **Mob lists, ambient sounds, music** and bed rules.
- **Menus**: about 45% of dimensions tint inventories and menus in their own colour (client-side only).

### Gravity and falling

About 58% of dimensions have different gravity, from a floaty 0.12× to a crushing 3×. **Fall damage scales with gravity**: you land with speed proportional to √(g·h), so damage is proportional to g. In a 0.12× dimension a big fall hurts about 12% as much; at 3× it hurts three times as much.

---

## Secret books

Sign a book with one of these titles. Pages can say anything.

| Title | What you get |
| --- | --- |
| **`farlands`** | **The Far Lands**: natural terrain around spawn, then the noise overflows into endless walls and sheets in every direction. |
| `ancient` | Deepslate, tuff and moss flat world |
| `ant` | White concrete floor |
| `cave` · `underground` | Dense stone with 3D-carved voids |
| `checkers` · `chess` · `clubs` | Black and white checkerboard, 4×4 squares |
| `colors` | Four-quadrant floor: blue, red, green, yellow |
| `dark` | Stone below, obsidian surface |
| `farm` | One bedrock floor, normal day cycle, pillager outposts for raid farms |
| `flat` | Standard grass flat world |
| `floating` | Circular grass islands at y=80 |
| `gallery` · `library` · `museum` | Infinite 8×8 bookshelf rooms linked by small passages |
| `grid` · `wall` | Stone pillars on a 4-block grid over the void |
| `holes` | Flat world with circular holes every 48 blocks |
| `inverted` | Stone ceiling, open void below |
| `llama` | Stone below, lime carpet |
| `message` · `void` | One bedrock block, otherwise empty |
| `patterns` | Black and white concrete in a bitcount pattern |
| `skygrid` | Single blocks floating in a sparse grid |
| `slime` | Solid slime up to y=64 |
| `sponge` | Menger sponge fractal |

---

## Technical notes

- **Ids.** Mod id `endless_portals`; portal block `endless_portals:endless_portal`. Portals from the older `infinity_dimensions` builds are not recognised.
- **Portal colour index.** The `color` block property runs `0..63`: `0..31` rainbow (special), `32..47` the 16 solid colours.
- **Persistence.** Dimensions and their usage are saved in world data. "Permanent" is stored as a very large block-break count.
- **Deletion is deferred** to the end of the server tick, so the level map is never modified mid-iteration.
- **Structure remixing** runs once, when a chunk is first generated, so existing chunks never change.
- **Upgrading.** New terrain families and palettes only change chunks you have not generated yet; dimensions that already exist may show a seam at the edge of explored land.
- **Mixins:** `NetherPortalMixin`, `WeatherCycleMixin`, `MinecraftServerAccessor`.

### Project layout

```
src/main/java/com/jrock/infinity/
├── block/       Box, Rainbow Bookshelf, Endless Portal, PortalColors, break handler
├── client/      Portal travel overlay, menu tint
├── dimension/   Manager, lifecycle rules, delete codes, physics, hashing, named dimensions
├── mixin/       Portal, weather and server-access mixins
└── worldgen/    Chunk generators, ChaosTerrain, FarTerrain, BlockPool, StructureChaos, palettes
src/main/resources/
├── assets/endless_portals/   Models, blockstates, textures, lang
└── data/                     Dimensions, dimension types, biomes, timelines, structure tags
tools/                        Data generators and helper scripts
```

## Building from source

Requirements: **JDK 25**.

```
git clone https://github.com/elitexlite/Endless-portals.git
cd Endless-portals
python3 tools/gen_chaos_data.py     # only after changing the generators; commit the output
./gradlew build
```

Versions live in `gradle.properties`; keep the `minecraft` range in `fabric.mod.json` in step. `python3 tools/gen_chaos_data.py --check` fails if the generated data is out of date (CI runs it).

## Troubleshooting

**Incompatible mod set.** Use Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API 0.166.2+26.3 or newer, Java 25.

**Nothing happens when I throw a book in.** It must be a *signed* Written Book with a title, thrown into a lit Nether Portal.

**My dimension disappeared.** It was temporary: nothing placed, fewer than 20 blocks mined, nobody died, no items left. Place one block and it stays.

**My delete-code book did nothing.** It must start with `§k` + a keyword and be thrown into the portal from outside the mod's dimensions. Dropping it inside the dimension is deliberately ignored.

**I can't break a portal in survival.** Like vanilla portals; use Creative or `/setblock ~ ~ ~ air`.

Found a bug? Open an [issue](https://github.com/elitexlite/Endless-portals/issues) with your versions and `latest.log`.

## Credits

- Concept: Mojang Studios, *20w14∞* April Fools snapshot. Unofficial fan project, not affiliated with Mojang or Microsoft.
- Based on [Eclipseth3sun/infinity-dimensions](https://github.com/Eclipseth3sun/infinity-dimensions).
- Mod: **jrock**. Built with [Fabric](https://fabricmc.net/).

## License

MIT
