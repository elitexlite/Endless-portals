package com.jrock.infinity.worldgen;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Turns {@link ChaosTerrain}'s abstract material codes into real blocks.
 *
 * <p>Each dimension rolls its strata (8), flora (4) and glow block from <b>every block in the game</b>
 * ({@link BlockPool}); about a quarter of the picks come from a curated list of classic building blocks so
 * not everything is exotic. Avoids anything that falls, has a block entity or is a fluid.
 */
final class ChaosPalette {

    private ChaosPalette() {}

    private static List<Block> curated() {
        List<Block> p = new ArrayList<>();
        Collections.addAll(p,
                Blocks.TERRACOTTA, Blocks.RED_SANDSTONE, Blocks.SANDSTONE, Blocks.GRANITE, Blocks.DIORITE,
                Blocks.ANDESITE, Blocks.CALCITE, Blocks.TUFF, Blocks.BASALT, Blocks.SMOOTH_BASALT,
                Blocks.BLACKSTONE, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.AMETHYST_BLOCK,
                Blocks.PRISMARINE, Blocks.DARK_PRISMARINE, Blocks.MAGMA_BLOCK, Blocks.MOSS_BLOCK,
                Blocks.MYCELIUM, Blocks.PODZOL, Blocks.CLAY, Blocks.DRIPSTONE_BLOCK, Blocks.MUD,
                Blocks.BONE_BLOCK, Blocks.SOUL_SAND, Blocks.WARPED_WART_BLOCK, Blocks.NETHER_WART_BLOCK,
                Blocks.SLIME_BLOCK, Blocks.HONEYCOMB_BLOCK, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE,
                Blocks.BLUE_ICE, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.RAW_IRON_BLOCK,
                Blocks.RAW_GOLD_BLOCK, Blocks.DEEPSLATE, Blocks.COARSE_DIRT);
        return p;
    }

    private static BlockState from(Random rng, List<BlockState> all, List<Block> curated, int anyPercent) {
        if (rng.nextInt(100) < anyPercent) return all.get(rng.nextInt(all.size()));
        return curated.get(rng.nextInt(curated.size())).defaultBlockState();
    }

    /** @return an array indexed by {@link ChaosTerrain} material code. */
    static BlockState[] build(long seed, BlockState primary, BlockState surface, BlockState subsurface) {
        BlockState[] s = base(primary, surface, subsurface);
        Random rng = new Random(ChaosTerrain.mix(seed ^ 0x1CEB00DAL));
        List<BlockState> glow = BlockPool.glowing();
        s[ChaosTerrain.GLOW] = glow.get(rng.nextInt(glow.size()));

        List<BlockState> full = BlockPool.full(), any = BlockPool.any();
        List<Block> curated = curated();
        for (int i = 0; i < ChaosTerrain.STRATA_COUNT; i++) {
            s[ChaosTerrain.STRATA_BASE + i] = from(rng, full, curated, 75);
        }
        for (int i = 0; i < ChaosTerrain.FLORA_COUNT; i++) {
            s[ChaosTerrain.FLORA_BASE + i] = from(rng, any, curated, 70);
        }
        return s;
    }

    /** A believable, vanilla-looking palette for the named {@code farlands} dimension. */
    static BlockState[] buildNatural() {
        BlockState[] s = base(Blocks.STONE.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.DIRT.defaultBlockState());
        s[ChaosTerrain.GLOW] = Blocks.GLOWSTONE.defaultBlockState();
        Block[] strata = {Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.COARSE_DIRT, Blocks.TUFF,
                Blocks.CALCITE, Blocks.DEEPSLATE, Blocks.COAL_ORE};
        for (int i = 0; i < ChaosTerrain.STRATA_COUNT; i++) {
            s[ChaosTerrain.STRATA_BASE + i] = strata[i % strata.length].defaultBlockState();
        }
        Block[] flora = {Blocks.OAK_LOG, Blocks.MOSS_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK};
        for (int i = 0; i < ChaosTerrain.FLORA_COUNT; i++) {
            s[ChaosTerrain.FLORA_BASE + i] = flora[i % flora.length].defaultBlockState();
        }
        return s;
    }

    private static BlockState[] base(BlockState primary, BlockState surface, BlockState subsurface) {
        BlockState[] s = new BlockState[ChaosTerrain.MATERIAL_COUNT];
        s[ChaosTerrain.AIR] = Blocks.AIR.defaultBlockState();
        s[ChaosTerrain.BEDROCK] = Blocks.BEDROCK.defaultBlockState();
        s[ChaosTerrain.WATER] = Blocks.WATER.defaultBlockState();
        s[ChaosTerrain.LAVA] = Blocks.LAVA.defaultBlockState();
        s[ChaosTerrain.ICE] = Blocks.PACKED_ICE.defaultBlockState();
        s[ChaosTerrain.PRIMARY] = primary;
        s[ChaosTerrain.SURFACE] = surface;
        s[ChaosTerrain.SUBSURFACE] = subsurface;
        return s;
    }
}
