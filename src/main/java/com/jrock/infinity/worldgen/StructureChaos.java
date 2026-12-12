package com.jrock.infinity.worldgen;

import com.jrock.infinity.EndlessPortals;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.Map;

/**
 * Messes with every structure in the game. Vanilla structures (villages, mansions, ancient cities, temples,
 * strongholds, mineshafts, bastions ...) can generate in procedural dimensions, because the dimension's
 * biomes are added to every {@code has_structure} biome tag (see the data pack). On top of that, about 60%
 * of dimensions swap the solid blocks of those structures for other blocks: cobblestone might become
 * amethyst, planks might become sea lanterns. The swap is the same everywhere in a dimension, so a village
 * still looks like one village, just built out of the wrong things.
 *
 * <p>It runs when a chunk has just been generated, so only new chunks are affected.
 */
public final class StructureChaos {

    private StructureChaos() {}

    public static void register() {
        ServerChunkEvents.CHUNK_LOAD.register(StructureChaos::onChunkLoad);
    }

    private static void onChunkLoad(ServerLevel level, LevelChunk chunk, boolean generated) {
        if (!generated) return;
        Identifier dimension = level.dimension().identifier();
        String path = dimension.getPath();
        if (!dimension.getNamespace().equals(EndlessPortals.MOD_ID) || path.length() != 32) return;
        long seed;
        try {
            seed = Long.parseUnsignedLong(path.substring(0, 16), 16);
        } catch (NumberFormatException e) {
            return;
        }
        Map<Structure, StructureStart> starts = chunk.getAllStarts();
        if (starts.isEmpty()) return;
        if (Math.floorMod(ChaosTerrain.mix(seed ^ 0x57A0C7L) >>> 20, 100L) >= 60) return;

        try {
            ChunkPos cp = chunk.getPos();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (StructureStart start : starts.values()) {
                if (!start.isValid()) continue;
                for (StructurePiece piece : start.getPieces()) {
                    BoundingBox box = piece.getBoundingBox();
                    int x0 = Math.max(box.minX(), cp.getMinBlockX()), x1 = Math.min(box.maxX(), cp.getMaxBlockX());
                    int z0 = Math.max(box.minZ(), cp.getMinBlockZ()), z1 = Math.min(box.maxZ(), cp.getMaxBlockZ());
                    for (int x = x0; x <= x1; x++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int y = box.minY(); y <= box.maxY(); y++) {
                                swap(level, pos.set(x, y, z), seed);
                            }
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            EndlessPortals.LOGGER.warn("Could not remix a structure in {}", dimension, e);
        }
    }

    private static void swap(ServerLevel level, BlockPos.MutableBlockPos pos, long seed) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return;
        Block block = state.getBlock();
        if (block instanceof FallingBlock || !state.isCollisionShapeFullBlock(level, pos)) return;
        if (!BlockPool.remapAllowed(seed, block)) return;
        BlockState replacement = BlockPool.remap(seed, block);
        if (replacement != state) level.setBlock(pos.immutable(), replacement, 2);
    }
}
