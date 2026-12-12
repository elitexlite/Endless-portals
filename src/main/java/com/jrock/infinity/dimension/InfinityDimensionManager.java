package com.jrock.infinity.dimension;

import com.google.common.collect.ImmutableList;
import com.jrock.infinity.EndlessPortals;
import com.jrock.infinity.block.EndlessPortalBlock;
import com.jrock.infinity.block.EndlessPortalBlockEntity;
import com.jrock.infinity.block.ModBlocks;
import com.jrock.infinity.mixin.MinecraftServerAccessor;
import com.jrock.infinity.worldgen.InfinityBiomeSource;
import com.jrock.infinity.worldgen.ChaosTerrain;
import com.jrock.infinity.worldgen.InfinityChunkGenerator;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.DerivedLevelData;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Central manager for all infinity dimensions.
 *
 * - On server start: re-registers every procedural dimension persisted in InfinityWorldData.
 * - On book-thrown-in-portal: derives the dimension ID, ensures the world exists,
 *   converts the portal frame to EndlessPortalBlocks.
 * - On teleport request: finds or creates the target ServerLevel and sends the player there.
 *
 * <h3>Thread-safety note</h3>
 * {@link #ensureProceduralDimension} deliberately does NOT call {@code server.execute()} to
 * defer the {@code levels.put()} because {@code MinecraftServer.execute()} can run the task
 * synchronously when called from the server thread, which would mutate the levels map while
 * {@code tickChildren()} is iterating it (→ CME).  Instead we enqueue into
 * {@link #PENDING_CREATIONS} and drain it in {@link #processPendingCreations()}, which is
 * called from a {@code ServerTickEvents.END_SERVER_TICK} listener registered in
 * {@link com.jrock.infinity.EndlessPortals} — guaranteed to run after
 * {@code tickChildren()} completes.
 */
public final class InfinityDimensionManager {

    private static final int BLOCKS_TO_KEEP_DIMENSION = 20;
    private static final Map<String, ResourceKey<Level>> ACTIVE_KEYS = new HashMap<>();
    private static final Map<UUID, ResourceKey<Level>> PLAYER_DIMENSIONS = new HashMap<>();
    private static final Set<String> PENDING_RETIREMENTS = new HashSet<>();
    private static final Set<String> PENDING_DELETIONS = new HashSet<>();
    private static MinecraftServer server;

    /**
     * Maps dimension-ID path (e.g. "a3f7…" or "cave") → the GlobalPos of the most recently
     * activated entry portal in the source world.  Updated every time a book is thrown into
     * any portal targeting that dimension, so it always reflects the current portal location
     * within a server session.  Cleared on server stop; falls back to the BlockEntity's
     * stored arrivalPos across restarts.
     */
    private static final Map<String, GlobalPos> ENTRY_PORTAL_POSITIONS = new HashMap<>();

    /** Pending procedural-dimension creations — drained at END_SERVER_TICK. */
    private static final Deque<PendingCreation> PENDING_CREATIONS = new ArrayDeque<>();

    private record PendingCreation(String hexId, ResourceKey<Level> key, ChunkGenerator generator) {}

    private InfinityDimensionManager() {}

    // ── Server lifecycle ───────────────────────────────────────────────────────

    public static void onServerStart(MinecraftServer srv) {
        server = srv;
        ACTIVE_KEYS.clear();
        PLAYER_DIMENSIONS.clear();
        PENDING_CREATIONS.clear();
        PENDING_RETIREMENTS.clear();

        // Named dimensions are registered via data pack — just cache keys for fast lookup.
        for (NamedDimension named : NamedDimension.values()) {
            ResourceKey<Level> key = worldKey(named.getId());
            if (srv.getLevel(key) != null) {
                ACTIVE_KEYS.put(named.getId(), key);
            }
        }

        // Re-register procedural dimensions from the previous session.
        InfinityWorldData data = srv.getDataStorage().computeIfAbsent(InfinityWorldData.TYPE);
        DimensionUsageData usage = srv.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE);
        for (String id : data.getDimensionIds()) {
            // Dimensions saved by older mod versions predate usage tracking; keep them intact.
            usage.initialize(id, BLOCKS_TO_KEEP_DIMENSION);
            ensureProceduralDimension(id);
        }

        // Drain immediately — tickChildren() has not started yet, so levels.put() is safe here.
        // This ensures all persisted dimensions are live before the first player logs in,
        // preventing players from being ejected to overworld spawn on rejoin.
        processPendingCreations();

        EndlessPortals.LOGGER.info("Endless Portals: {} world(s) active.", ACTIVE_KEYS.size());
    }

    public static void onServerStop(MinecraftServer srv) {
        ACTIVE_KEYS.clear();
        PLAYER_DIMENSIONS.clear();
        PENDING_CREATIONS.clear();
        PENDING_RETIREMENTS.clear();
        ENTRY_PORTAL_POSITIONS.clear();
        server = null;
    }

    /**
     * Drains the pending-creation queue.  Must only be called after
     * {@code tickChildren()} has finished for the current tick (i.e., from
     * {@code ServerTickEvents.END_SERVER_TICK}).
     */
    public static void processPendingCreations() {
        if (server == null) return;

        PendingCreation pending;
        while ((pending = PENDING_CREATIONS.poll()) != null) {
            final String hexId = pending.hexId();
            ServerLevel newWorld = createServerLevel(pending.key(), pending.generator());
            if (newWorld != null) {
                InfinityWorldData data = server.getDataStorage().computeIfAbsent(InfinityWorldData.TYPE);
                data.addDimension(hexId);
                server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).initialize(hexId, 0);
                ServerLevelEvents.LOAD.invoker().onLevelLoad(server, newWorld);
            } else {
                // Creation failed — remove the optimistic key so it can be retried.
                ACTIVE_KEYS.remove(hexId);
                EndlessPortals.LOGGER.error("Failed to create procedural dimension '{}'", hexId);
            }
        }

        trackPlayerDimensions();
        processPendingRetirements();
    }

    /** Counts player-mined blocks in procedural worlds; named dimensions are permanent. */
    public static void recordBlockBreak(ServerLevel world) {
        Identifier dimensionId = world.dimension().identifier();
        String path = dimensionId.getPath();
        if (!dimensionId.getNamespace().equals(EndlessPortals.MOD_ID) || !isProceduralId(path)) return;
        world.getServer().getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).recordBlockBreak(path);
    }

    // ── Entry-portal tracking ─────────────────────────────────────────────────

    /**
     * Records the current location of the portal that leads into {@code dimensionId}.
     * Called whenever a book is thrown into any portal (new or existing) so the map
     * always reflects where the portal currently is, not where it was originally built.
     *
     * @param world       the level containing the portal block
     * @param portalPos   any block position within the portal frame
     * @param dimensionId the path-only dimension ID (e.g. {@code "a3f7…"} or {@code "cave"})
     */
    public static void recordEntryPortal(ServerLevel world, BlockPos portalPos, String dimensionId) {
        ENTRY_PORTAL_POSITIONS.put(dimensionId, GlobalPos.of(world.dimension(), portalPos.immutable()));
    }

    /**
     * Returns the last recorded entry-portal location for {@code dimensionIdPath}, or
     * {@code null} if no book has been thrown into this dimension's portal this session.
     */
    public static @Nullable GlobalPos getEntryPortal(String dimensionIdPath) {
        return ENTRY_PORTAL_POSITIONS.get(dimensionIdPath);
    }

    // ── Book-in-portal entry point ────────────────────────────────────────────

    public static void onBookThrownIntoPortal(ServerLevel world, BlockPos portalPos, String dimensionId) {
        recordEntryPortal(world, portalPos, dimensionId);
        ensureDimension(dimensionId);
        convertPortalFrame(world, portalPos, dimensionId);
    }

    // ── Teleportation ─────────────────────────────────────────────────────────

    public static void teleportPlayer(ServerPlayer player, ServerLevel fromWorld, String dimensionId) {
        if (server == null) return;

        ResourceKey<Level> key = ACTIVE_KEYS.get(dimensionId);
        if (key == null) {
            ensureDimension(dimensionId);
            key = ACTIVE_KEYS.get(dimensionId);
        }
        if (key == null) {
            EndlessPortals.LOGGER.warn("Dimension '{}' could not be created.", dimensionId);
            return;
        }

        ServerLevel target = server.getLevel(key);
        if (target == null) {
            EndlessPortals.LOGGER.warn("ServerLevel for '{}' is null — creation may be pending.", dimensionId);
            return;
        }

        // Use the chunk generator to find the actual surface Y at (8, 8) so players never
        // spawn floating in air (the DerivedLevelData spawn position is copied from the
        // overworld and is meaningless for our custom dimensions).
        int spawnX = 8, spawnZ = 8;
        ChunkGenerator gen = target.getChunkSource().getGenerator();
        int surfaceY = gen.getBaseHeight(spawnX, spawnZ, Heightmap.Types.MOTION_BLOCKING,
                target, target.getChunkSource().randomState());
        // Clamp to a sane range; for void dimensions surfaceY ≈ minY so add 1 for safety.
        double spawnY = Math.max(target.getMinY() + 1, surfaceY);

        player.teleportTo(target, spawnX + 0.5, spawnY, spawnZ + 0.5,
                Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
    }

    // ── Internal: ensure dimension ────────────────────────────────────────────

    public static @Nullable ResourceKey<Level> getKey(String id) {
        return ACTIVE_KEYS.get(id);
    }

    public static void ensureDimension(String id) {
        if (ACTIVE_KEYS.containsKey(id)) return;

        if (NamedDimension.isNamed(id)) {
            ACTIVE_KEYS.put(id, worldKey(id));
        } else {
            ensureProceduralDimension(id);
        }
    }

    private static void trackPlayerDimensions() {
        Map<UUID, ResourceKey<Level>> currentDimensions = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ResourceKey<Level> current = player.level().dimension();
            ResourceKey<Level> previous = PLAYER_DIMENSIONS.put(player.getUUID(), current);
            currentDimensions.put(player.getUUID(), current);
            if (previous != null && !previous.equals(current)) {
                scheduleRetirement(previous);
            }
        }
        PLAYER_DIMENSIONS.keySet().retainAll(currentDimensions.keySet());
    }

    private static void scheduleRetirement(ResourceKey<Level> dimension) {
        Identifier identifier = dimension.identifier();
        String id = identifier.getPath();
        if (!identifier.getNamespace().equals(EndlessPortals.MOD_ID) || !isProceduralId(id)) return;

        DimensionUsageData usage = server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE);
        if (usage.getBlockBreaks(id) >= BLOCKS_TO_KEEP_DIMENSION) return;

        if (server.getLevel(dimension) != null) PENDING_RETIREMENTS.add(id);
    }

    private static void processPendingRetirements() {
        processPendingDeletions();
        if (PENDING_RETIREMENTS.isEmpty()) return;
        for (String id : Set.copyOf(PENDING_RETIREMENTS)) {
            ResourceKey<Level> key = ACTIVE_KEYS.get(id);
            ServerLevel level = key == null ? null : server.getLevel(key);
            if (level == null) {
                PENDING_RETIREMENTS.remove(id);
                continue;
            }
            if (server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE)
                    .getBlockBreaks(id) >= BLOCKS_TO_KEEP_DIMENSION) {
                PENDING_RETIREMENTS.remove(id);
                continue;
            }
            if (!level.players().isEmpty()) continue;
            if (DimensionLifecycle.hasLooseItems(level)) {
                // Items are still lying here (a death drop, a dropped stack): never delete this dimension.
                server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).protect(id);
                PENDING_RETIREMENTS.remove(id);
                continue;
            }
            PENDING_RETIREMENTS.remove(id);
            retireDimension(id, key, level);
        }
    }

    private static void retireDimension(String id, ResourceKey<Level> key, ServerLevel level) {
        try {
            ServerLevelEvents.UNLOAD.invoker().onLevelUnload(server, level);
            level.save(null, true, true);
            level.close();
        } catch (IOException | RuntimeException e) {
            EndlessPortals.LOGGER.error("Failed to close unused procedural dimension '{}'", id, e);
            return;
        }

        MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
        accessor.getLevels().remove(key, level);
        ACTIVE_KEYS.remove(id);
        ENTRY_PORTAL_POSITIONS.remove(id);

        Path dimensionPath = accessor.getStorageSource().getDimensionPath(key).normalize();
        Path parent = dimensionPath.getParent();
        if (parent == null || parent.getFileName() == null
                || !parent.getFileName().toString().equals(EndlessPortals.MOD_ID)
                || !dimensionPath.getFileName().toString().equals(id)) {
            EndlessPortals.LOGGER.error("Refusing to delete unexpected dimension path for '{}': {}", id, dimensionPath);
            return;
        }

        try {
            if (Files.exists(dimensionPath, LinkOption.NOFOLLOW_LINKS)) {
                Files.walkFileTree(dimensionPath, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs)
                            throws IOException {
                        Files.delete(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path directory, IOException error) throws IOException {
                        if (error != null) throw error;
                        Files.delete(directory);
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        } catch (IOException e) {
            EndlessPortals.LOGGER.error("Failed to delete unused procedural dimension '{}'", id, e);
            return;
        }

        server.getDataStorage().computeIfAbsent(InfinityWorldData.TYPE).removeDimension(id);
        server.getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).remove(id);
        EndlessPortals.LOGGER.info("Deleted procedural dimension '{}' after fewer than {} blocks were mined.",
                id, BLOCKS_TO_KEEP_DIMENSION);
    }

    /**
     * Queues the deletion of a procedural dimension (a delete-code book was thrown into a portal leading to it).
     * Runs at the end of the tick; players still inside are sent to the overworld spawn first.
     *
     * @return false if {@code id} is not a deletable (procedural, active) dimension
     */
    public static boolean requestDeletion(String id) {
        if (server == null || !isProceduralId(id) || !ACTIVE_KEYS.containsKey(id)) return false;
        PENDING_DELETIONS.add(id);
        return true;
    }

    private static void processPendingDeletions() {
        if (PENDING_DELETIONS.isEmpty()) return;
        for (String id : Set.copyOf(PENDING_DELETIONS)) {
            PENDING_DELETIONS.remove(id);
            ResourceKey<Level> key = ACTIVE_KEYS.get(id);
            ServerLevel level = key == null ? null : server.getLevel(key);
            if (level == null) continue;
            ServerLevel overworld = server.overworld();
            BlockPos spawn = overworld.getRespawnData().pos();
            overworld.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
            int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
            for (ServerPlayer player : List.copyOf(level.players())) {
                player.teleportTo(overworld, spawn.getX() + 0.5, y, spawn.getZ() + 0.5,
                        Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
            }
            PENDING_RETIREMENTS.remove(id);
            retireDimension(id, key, level);
        }
    }

    private static boolean isProceduralId(String id) {
        if (id.length() != 32) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }

    private static void ensureProceduralDimension(String hexId) {
        if (ACTIVE_KEYS.containsKey(hexId) || server == null) return;

        ResourceKey<Level> key = worldKey(hexId);
        if (server.getLevel(key) != null) {
            ACTIVE_KEYS.put(hexId, key);
            return;
        }

        // Pre-register the key so re-entrant calls won't queue a second creation
        // while the first is still pending in PENDING_CREATIONS.
        ACTIVE_KEYS.put(hexId, key);

        long seed = hexToSeed(hexId);
        ChunkGenerator generator = new InfinityChunkGenerator(
                new InfinityBiomeSource(server.registryAccess(), seed),
                seed
        );

        // Enqueue — actual levels.put() happens at END_SERVER_TICK, safely after tickChildren().
        PENDING_CREATIONS.offer(new PendingCreation(hexId, key, generator));
    }

    // ── Internal: ServerLevel creation ───────────────────────────────────────

    /**
     * Picks one of the 48 generated chaos dimension types from the dimension's seed: Overworld-style,
     * End-style (End skybox, frozen time) or Nether-style (no sky, flat lighting), each with its own sky,
     * fog and cloud colors, lighting, bed rules and mob light levels (tools/gen_chaos_data.py).
     * Falls back to the plain Overworld type if the pool is missing from the data pack.
     */
    private static Holder<DimensionType> pickDimensionType(long seed) {
        HolderGetter<DimensionType> lookup = server.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE);
        int index = (int) Math.floorMod(ChaosTerrain.mix(seed ^ 0xD1A7E5L) >>> 16,
                (long) ChaosTerrain.DIMENSION_TYPE_COUNT);
        ResourceKey<DimensionType> key = ResourceKey.create(Registries.DIMENSION_TYPE,
                Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, String.format("chaos_%02d", index)));
        Optional<Holder.Reference<DimensionType>> chosen = lookup.get(key);
        if (chosen.isPresent()) return chosen.get();
        EndlessPortals.LOGGER.warn("Chaos dimension type {} is missing from the data pack; using the overworld type.",
                key.identifier());
        return lookup.getOrThrow(BuiltinDimensionTypes.OVERWORLD);
    }

    @Nullable
    private static ServerLevel createServerLevel(ResourceKey<Level> key, ChunkGenerator generator) {
        try {
            MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;

            LevelStem stem = new LevelStem(
                    pickDimensionType(hexToSeed(key.identifier().getPath())),
                    generator
            );

            DerivedLevelData derivedData = new DerivedLevelData(
                    accessor.getWorldData(), accessor.getWorldData().overworldData());

            ServerLevel world = new ServerLevel(
                    server,
                    accessor.getWorkerExecutor(),
                    accessor.getStorageSource(),
                    derivedData,
                    key,
                    stem,
                    false,
                    hexToSeed(key.identifier().getPath()),
                    ImmutableList.of(),
                    false
            );

            accessor.getLevels().put(key, world);
            return world;
        } catch (Exception e) {
            EndlessPortals.LOGGER.error("Failed to create infinity dimension '{}'", key, e);
            return null;
        }
    }

    // ── Internal: portal frame conversion ─────────────────────────────────────

    private static void convertPortalFrame(ServerLevel world, BlockPos origin, String dimensionId) {
        List<BlockPos> frame = new ArrayList<>();
        collectPortalBlocks(world, origin, frame, new HashSet<>(), 64);

        Direction.Axis axis = world.getBlockState(origin)
                .getOptionalValue(net.minecraft.world.level.block.NetherPortalBlock.AXIS)
                .orElse(Direction.Axis.X);

        BlockState portalState = ModBlocks.ENDLESS_PORTAL.defaultBlockState()
                .setValue(EndlessPortalBlock.AXIS, axis)
                .setValue(EndlessPortalBlock.COLOR, EndlessPortalBlock.colorIndexForId(dimensionId));

        for (BlockPos pos : frame) {
            world.setBlock(pos, portalState, 3);
            BlockEntity be = world.getBlockEntity(pos);
            if (be instanceof EndlessPortalBlockEntity portal) {
                portal.setDimensionId(dimensionId);
            }
        }
    }

    private static void collectPortalBlocks(ServerLevel world, BlockPos pos,
                                             List<BlockPos> result,
                                             HashSet<BlockPos> visited, int limit) {
        if (visited.contains(pos) || result.size() >= limit) return;
        visited.add(pos);
        if (!world.getBlockState(pos).is(Blocks.NETHER_PORTAL)) return;
        result.add(pos.immutable());
        for (Direction dir : Direction.values()) {
            collectPortalBlocks(world, pos.relative(dir), result, visited, limit);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static ResourceKey<Level> worldKey(String id) {
        return ResourceKey.create(Registries.DIMENSION,
                Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, id));
    }

    private static long hexToSeed(String hex) {
        try {
            if (hex.length() >= 16) return Long.parseUnsignedLong(hex.substring(0, 16), 16);
        } catch (NumberFormatException ignored) {}
        return hex.hashCode();
    }
}
