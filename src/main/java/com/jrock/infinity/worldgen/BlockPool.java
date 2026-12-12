package com.jrock.infinity.worldgen;

import com.jrock.infinity.EndlessPortals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Every block in the game (modded ones included), sorted by id so the order never depends on load order.
 *
 * <ul>
 *   <li>{@link #full()}: full-cube solid blocks, used for terrain, strata and structure remapping.</li>
 *   <li>{@link #any()}: anything with a collision shape (slabs, stairs, fences, glass ...), used for flora.</li>
 *   <li>{@link #glowing()}: full-cube light sources.</li>
 * </ul>
 * Left out: blocks with block entities (chests, signs ...), falling blocks, fluids, blocks without an item
 * (technical ones) and a few admin blocks such as barriers and command blocks.
 */
public final class BlockPool {

    private static final Set<String> EXCLUDED = Set.of("barrier", "light", "structure_void", "jigsaw",
            "command_block", "chain_command_block", "repeating_command_block", "structure_block",
            "test_block", "test_instance_block", "end_portal_frame");

    private static List<BlockState> full, any, glowing;

    private BlockPool() {}

    public static List<BlockState> full() { init(); return full; }
    public static List<BlockState> any() { init(); return any; }
    public static List<BlockState> glowing() { init(); return glowing; }

    private static synchronized void init() {
        if (full != null) return;
        List<Block> blocks = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) blocks.add(block);
        blocks.sort(Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString()));
        List<BlockState> f = new ArrayList<>(), a = new ArrayList<>(), g = new ArrayList<>();
        for (Block block : blocks) {
            if (!usable(block)) continue;
            BlockState state = block.defaultBlockState();
            boolean isFull = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            boolean hasShape = isFull || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
            if (isFull) {
                f.add(state);
                if (state.getLightEmission() > 0) g.add(state);
            }
            if (hasShape) a.add(state);
        }
        if (f.isEmpty()) f.add(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        if (a.isEmpty()) a.addAll(f);
        if (g.isEmpty()) g.add(net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState());
        any = a;
        glowing = g;
        full = f;
    }

    private static boolean usable(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        if (id.getNamespace().equals(EndlessPortals.MOD_ID)) return false;
        if (id.getNamespace().equals("minecraft") && EXCLUDED.contains(id.getPath())) return false;
        if (block.asItem() == Items.AIR) return false;
        if (block instanceof FallingBlock || block instanceof LiquidBlock) return false;
        BlockState state = block.defaultBlockState();
        return !state.hasBlockEntity() && state.getFluidState().isEmpty();
    }

    // ── Structure remapping ───────────────────────────────────────────────────

    private static long nameHash(long seed, Block original) {
        long n = BuiltInRegistries.BLOCK.getKey(original).toString().hashCode();
        return ChaosTerrain.mix(seed ^ (n * 0x9E3779B97F4A7C15L));
    }

    /** Whether this dimension swaps {@code original}; about 1 in 8 block types is left alone. */
    public static boolean remapAllowed(long seed, Block original) {
        return ((nameHash(seed, original) >>> 50) & 7L) != 0L;
    }

    /** The replacement for {@code original} in this dimension: always the same one. */
    public static BlockState remap(long seed, Block original) {
        List<BlockState> all = full();
        return all.get((int) Math.floorMod(nameHash(seed, original) >>> 8, (long) all.size()));
    }
}
