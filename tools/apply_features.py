#!/usr/bin/env python3
"""
Applies the code edits that go with the files in this update (run it from the repository root, once):

    python3 tools/apply_features.py

It is idempotent: edits that are already applied are skipped, and an edit whose anchor text cannot be found
is reported (nothing is written for that edit), so you can make it by hand from the message. At the end it
regenerates the chaos data pools (python3 tools/gen_chaos_data.py) so the new fog, particle and light variety
takes effect.
"""
import pathlib
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/jrock/infinity"
problems = []


def patch(path, old, new, label):
    p = path if isinstance(path, pathlib.Path) else ROOT / path
    if not p.exists():
        problems.append(f"{label}: {p} not found")
        return
    text = p.read_text(encoding="utf-8")
    if new in text:
        print(f"  skip   {label} (already applied)")
        return
    if old not in text:
        problems.append(f"{label}: anchor not found in {p.name}:\n      {old.strip().splitlines()[0]}")
        return
    p.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"  patched {label}")


# ---- ChaosTerrain: new terrain families -----------------------------------------------------------------
ct = JAVA / "worldgen/ChaosTerrain.java"
patch(ct, "        this.style = Math.floorMod(style, STYLE_COUNT);",
      "        this.style = Math.floorMod(style, STYLE_COUNT + FarTerrain.COUNT);", "ChaosTerrain style range")
patch(ct, "    private final boolean layerHills;",
      "    private final boolean layerHills;\n    private final FarTerrain far;          // Far Lands, chunk errors, corrupt biomes ...",
      "ChaosTerrain far field")
patch(ct, "        this.pillars = pil;",
      "        this.pillars = pil;\n        this.far = new FarTerrain(seed, hs, vs);", "ChaosTerrain far init")
patch(ct, "            default -> layers(x, z, out);",
      "            case 10 -> layers(x, z, out);\n            default -> far.fill(style - STYLE_COUNT, x, z, out, top);",
      "ChaosTerrain dispatch")

# ---- InfinityChunkGenerator: choose the new families ------------------------------------------------------
patch(JAVA / "worldgen/InfinityChunkGenerator.java",
      "                ? NUM_STYLES + (int) (((chaosRoll >>> 8) & 0x7FFFFFFFL) % ChaosTerrain.STYLE_COUNT)",
      "                ? NUM_STYLES + FarTerrain.pickStyle(seed, chaosRoll)", "chunk generator style pick")

# ---- InfinityBlockPalette: any block in the game ----------------------------------------------------------
bp = JAVA / "worldgen/InfinityBlockPalette.java"
patch(bp, "        primary = pick(rng, PRIMARY_POOL).defaultBlockState();",
      "        primary = pickAny(rng, PRIMARY_POOL);", "palette primary")
patch(bp, "pick(rng, SURFACE_POOL).defaultBlockState();", "pickAny(rng, SURFACE_POOL);", "palette surface")
patch(bp, "pick(rng, SUBSURFACE_POOL).defaultBlockState();", "pickAny(rng, SUBSURFACE_POOL);", "palette subsurface")
patch(bp, "    private static Block pick(Random rng, Block[] pool) {",
      "    /** 70% of the time ANY full block in the game (see BlockPool), otherwise a curated block. */\n"
      "    private static BlockState pickAny(Random rng, Block[] curated) {\n"
      "        if (rng.nextInt(100) < 70) {\n"
      "            java.util.List<BlockState> all = BlockPool.full();\n"
      "            return all.get(rng.nextInt(all.size()));\n"
      "        }\n"
      "        return pick(rng, curated).defaultBlockState();\n"
      "    }\n\n"
      "    private static Block pick(Random rng, Block[] pool) {", "palette helper")

# ---- Named dimensions: the secret 'farlands' book ---------------------------------------------------------
patch(JAVA / "dimension/NamedDimension.java", '("farm");', '("farm"),\n    FARLANDS    ("farlands");',
      "NamedDimension farlands")
ng = JAVA / "worldgen/NamedChunkGenerator.java"
patch(ng, "    private final NamedDimension theme;",
      "    private final NamedDimension theme;\n    private final ChaosTerrain farlands;          // only for the 'farlands' theme\n"
      "    private final BlockState[] farlandsStates;", "named generator fields")
patch(ng, "        this.theme = d != null ? d : NamedDimension.FLAT;",
      "        this.theme = d != null ? d : NamedDimension.FLAT;\n"
      "        if (this.theme == NamedDimension.FARLANDS) {\n"
      "            this.farlands = new ChaosTerrain(20200401L, FarTerrain.NAMED_FARLANDS_STYLE);\n"
      "            this.farlandsStates = ChaosPalette.buildNatural();\n"
      "        } else {\n"
      "            this.farlands = null;\n"
      "            this.farlandsStates = null;\n"
      "        }", "named generator ctor")
patch(ng, "        BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();",
      "        if (farlands != null) return fillFarlands(chunk);\n        BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();",
      "named generator buildTerrain")
patch(ng, "LevelHeightAccessor world, RandomState cfg) { return 65; }",
      "LevelHeightAccessor world, RandomState cfg) {\n        return farlands != null ? farlands.surfaceY(x, z) + 1 : 65;\n    }",
      "named generator height")
patch(ng, "        int h = world.getHeight(), bot = world.getMinY();",
      "        if (farlands != null) {\n"
      "            int fh = world.getHeight(), fbot = world.getMinY();\n"
      "            int[] fcol = new int[ChaosTerrain.HEIGHT];\n"
      "            farlands.column(x, z, fcol);\n"
      "            BlockState[] fs = new BlockState[fh];\n"
      "            for (int i = 0; i < fh; i++) {\n"
      "                int idx = fbot + i - ChaosTerrain.MIN_Y;\n"
      "                fs[i] = idx >= 0 && idx < fcol.length ? farlandsStates[fcol[idx]] : Blocks.AIR.defaultBlockState();\n"
      "            }\n"
      "            return new NoiseColumn(fbot, fs);\n"
      "        }\n"
      "        int h = world.getHeight(), bot = world.getMinY();", "named generator column")
patch(ng, "    private static BlockState farm(int x, int y, int z) {",
      "    private CompletableFuture<ChunkAccess> fillFarlands(ChunkAccess chunk) {\n"
      "        int[] col = new int[ChaosTerrain.HEIGHT];\n"
      "        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();\n"
      "        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();\n"
      "        for (int lx = 0; lx < 16; lx++) {\n"
      "            for (int lz = 0; lz < 16; lz++) {\n"
      "                farlands.column(x0 + lx, z0 + lz, col);\n"
      "                for (int i = 0; i < ChaosTerrain.HEIGHT; i++) {\n"
      "                    if (col[i] == ChaosTerrain.AIR) continue;\n"
      "                    chunk.setBlockState(mutable.set(x0 + lx, ChaosTerrain.MIN_Y + i, z0 + lz), farlandsStates[col[i]], 0);\n"
      "                }\n"
      "            }\n"
      "        }\n"
      "        return CompletableFuture.completedFuture(chunk);\n"
      "    }\n\n"
      "    private static BlockState farm(int x, int y, int z) {", "named generator fill")

# ---- Dimension lifecycle: never lose items, placed blocks keep a dimension, delete codes -------------------
patch(JAVA / "dimension/DimensionUsageData.java", "    public void remove(String dimensionId) {",
      "    /** Marks a dimension permanent: a block was placed, a player died there, items were left behind. */\n"
      "    public void protect(String dimensionId) {\n"
      "        if (blockBreaks.getOrDefault(dimensionId, 0) < PROTECTED) {\n"
      "            blockBreaks.put(dimensionId, PROTECTED);\n"
      "            setDirty();\n"
      "        }\n"
      "    }\n\n"
      "    public static final int PROTECTED = 1_000_000;\n\n"
      "    public void remove(String dimensionId) {", "usage data protect")
dm = JAVA / "dimension/InfinityDimensionManager.java"
patch(dm, "    private static final Set<String> PENDING_RETIREMENTS = new HashSet<>();",
      "    private static final Set<String> PENDING_RETIREMENTS = new HashSet<>();\n"
      "    private static final Set<String> PENDING_DELETIONS = new HashSet<>();", "manager deletions field")
patch(dm, "        if (PENDING_RETIREMENTS.isEmpty()) return;",
      "        processPendingDeletions();\n        if (PENDING_RETIREMENTS.isEmpty()) return;", "manager deletions hook")
patch(dm, "            if (!level.players().isEmpty()) continue;",
      "            if (!level.players().isEmpty()) continue;\n"
      "            if (DimensionLifecycle.hasLooseItems(level)) {\n"
      "                // Items are still lying here (a death drop, a dropped stack): never delete this dimension.\n"
      "                server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).protect(id);\n"
      "                PENDING_RETIREMENTS.remove(id);\n"
      "                continue;\n"
      "            }", "manager loose items")
patch(dm, "    private static boolean isProceduralId(String id) {",
      "    /**\n"
      "     * Queues the deletion of a procedural dimension (a delete-code book was thrown into a portal leading to it).\n"
      "     * Runs at the end of the tick; players still inside are sent to the overworld spawn first.\n"
      "     *\n"
      "     * @return false if {@code id} is not a deletable (procedural, active) dimension\n"
      "     */\n"
      "    public static boolean requestDeletion(String id) {\n"
      "        if (server == null || !isProceduralId(id) || !ACTIVE_KEYS.containsKey(id)) return false;\n"
      "        PENDING_DELETIONS.add(id);\n"
      "        return true;\n"
      "    }\n\n"
      "    private static void processPendingDeletions() {\n"
      "        if (PENDING_DELETIONS.isEmpty()) return;\n"
      "        for (String id : Set.copyOf(PENDING_DELETIONS)) {\n"
      "            PENDING_DELETIONS.remove(id);\n"
      "            ResourceKey<Level> key = ACTIVE_KEYS.get(id);\n"
      "            ServerLevel level = key == null ? null : server.getLevel(key);\n"
      "            if (level == null) continue;\n"
      "            ServerLevel overworld = server.overworld();\n"
      "            BlockPos spawn = overworld.getRespawnData().pos();\n"
      "            overworld.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);\n"
      "            int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());\n"
      "            for (ServerPlayer player : List.copyOf(level.players())) {\n"
      "                player.teleportTo(overworld, spawn.getX() + 0.5, y, spawn.getZ() + 0.5,\n"
      "                        Set.<Relative>of(), player.getYRot(), player.getXRot(), false);\n"
      "            }\n"
      "            PENDING_RETIREMENTS.remove(id);\n"
      "            retireDimension(id, key, level);\n"
      "        }\n"
      "    }\n\n"
      "    private static boolean isProceduralId(String id) {", "manager request deletion")

# ---- Books: delete codes are never dimension books ---------------------------------------------------------
patch(JAVA / "dimension/DimensionHasher.java",
      "        if (!stack.is(Items.WRITTEN_BOOK)) return null;",
      "        if (!stack.is(Items.WRITTEN_BOOK)) return null;\n        if (DeleteCodes.isDeleteCode(stack)) return null;",
      "hasher delete codes")

# ---- Portal block: 64 colours, vanilla travel animation, delete codes -----------------------------------
pb = JAVA / "block/EndlessPortalBlock.java"
patch(pb, 'IntegerProperty.create("color", 0, 31)', 'IntegerProperty.create("color", 0, 63)', "portal colour range")
patch(pb, "        return (int) Math.floorMod(h, NUM_COLORS);",
      "        // Special portals (named dimensions, return portals to vanilla dimensions) keep the old rainbow hues;\n"
      "        // ordinary procedural dimensions get one of 16 specific solid colours.\n"
      "        boolean special = dimId.indexOf(':') >= 0 || com.jrock.infinity.dimension.NamedDimension.isNamed(dimId);\n"
      "        if (special) return (int) Math.floorMod(h, (long) NUM_COLORS);\n"
      "        return NUM_COLORS + (int) Math.floorMod(h ^ (h >>> 17), (long) PortalColors.SOLID.length);",
      "portal colour index")
patch(pb, "            ItemStack stack = itemEntity.getItem();\n            if (stack.is(Items.WRITTEN_BOOK)) {",
      "            ItemStack stack = itemEntity.getItem();\n"
      "            if (com.jrock.infinity.dimension.DeleteCodes.isDeleteCode(stack)) {\n"
      "                handleDeleteCode((ServerLevel) level, pos, itemEntity);\n"
      "                return;\n"
      "            }\n"
      "            if (stack.is(Items.WRITTEN_BOOK)) {", "portal delete code hook")
patch(pb, "    public int getPortalTransitionTime(ServerLevel level, Entity entity) {",
      "    public Portal.Transition getLocalTransition() {\n"
      "        // Without this the portal had no travel animation at all (the default is NONE).\n"
      "        return Portal.Transition.CONFUSION;\n"
      "    }\n\n"
      "    /**\n"
      "     * A delete-code book thrown into a portal that stands OUTSIDE this mod's dimensions deletes the\n"
      "     * dimension the portal leads to. Anywhere else (dropped on the ground, thrown into a return portal)\n"
      "     * nothing happens and the book stays.\n"
      "     */\n"
      "    private static void handleDeleteCode(ServerLevel level, BlockPos pos, ItemEntity book) {\n"
      "        if (level.dimension().identifier().getNamespace().equals(com.jrock.infinity.EndlessPortals.MOD_ID)) return;\n"
      "        if (!(level.getBlockEntity(pos) instanceof EndlessPortalBlockEntity portal)) return;\n"
      "        String dimId = portal.getDimensionId();\n"
      "        if (dimId == null || !InfinityDimensionManager.requestDeletion(dimId)) return;\n"
      "        book.discard();\n"
      "        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GLASS_BREAK,\n"
      "                net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 0.5f);\n"
      "        level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,\n"
      "                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.5, 0.8, 0.5, 0.1);\n"
      "    }\n\n"
      "    @Override\n"
      "    public int getPortalTransitionTime(ServerLevel level, Entity entity) {", "portal transition + delete")

# ---- Data generator hook (fog / particles / light variety) -----------------------------------------------
gen = ROOT / "tools/gen_chaos_data.py"
patch(gen, 'if __name__ == "__main__":\n    main()',
      'try:  # optional extras: more fog, particle, colour and light variety\n    import chaos_extras\n'
      '    chaos_extras.install(sys.modules[__name__])\nexcept ImportError:\n    pass\n\n'
      'if __name__ == "__main__":\n    main()', "gen_chaos_data hook")

# ---- Portal blockstate: 64 colour states, all using the same tinted model ------------------------------------
import json
bs = ROOT / "src/main/resources/assets/endless_portals/blockstates/endless_portal.json"
variants = {}
for axis in ("x", "z"):
    for c in range(64):
        variants[f"axis={axis},color={c}"] = {"model": f"endless_portals:block/endless_portal_{axis}_0"}
new_bs = json.dumps({"variants": variants}, indent=2) + "\n"
if bs.exists() and bs.read_text(encoding="utf-8") != new_bs:
    bs.write_text(new_bs, encoding="utf-8")
    print("  wrote  portal blockstate (64 colours)")

print()
if problems:
    print("COULD NOT APPLY:")
    for p in problems:
        print("  - " + p)
    print("\nFix those by hand (see the anchor text) and re-run; applied edits are skipped.")
    sys.exit(1)
print("All edits applied. Regenerating chaos data ...")
res = subprocess.run([sys.executable, str(ROOT / "tools/gen_chaos_data.py")], cwd=ROOT)
if res.returncode != 0:
    print("gen_chaos_data.py failed: run it yourself and read its message.")
    sys.exit(res.returncode)
print("Done. Now: ./gradlew build")
