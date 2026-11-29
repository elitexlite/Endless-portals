package com.jrock.infinity.worldgen;

import com.jrock.infinity.EndlessPortals;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Biome source for procedural dimensions, modelled on 20w14&infin;: every dimension gets <b>1 to 5
 * biomes</b>, laid out as irregular patches, so a single dimension can have several different sky, fog,
 * water and grass colors, ambient particles, sounds, music and mob lists.
 *
 * <p>About three quarters of the biomes come from the <b>chaos pool</b>: 128 data-driven biomes
 * ({@code data/endless_portals/worldgen/biome/chaos_000..127.json}, written by
 * {@code tools/gen_chaos_data.py}). The rest are vanilla biomes. If the chaos pool is missing from the
 * data pack the source quietly falls back to vanilla biomes only, so it can never prevent a world from
 * loading.
 *
 * <p>Everything is a pure function of the dimension seed and the coordinates.
 */
public class InfinityBiomeSource extends BiomeSource {

    public static final MapCodec<InfinityBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.LONG.fieldOf("seed").forGetter(s -> s.seed)
            ).apply(instance, InfinityBiomeSource::fromCodec)
    );

    @SuppressWarnings("unchecked")
    private static final ResourceKey<Biome>[] BIOME_POOL = new ResourceKey[]{
            Biomes.PLAINS,             Biomes.DESERT,
            Biomes.FOREST,             Biomes.TAIGA,
            Biomes.SWAMP,              Biomes.JUNGLE,
            Biomes.SAVANNA,            Biomes.BADLANDS,
            Biomes.OCEAN,              Biomes.DEEP_OCEAN,
            Biomes.COLD_OCEAN,         Biomes.WARM_OCEAN,
            Biomes.FROZEN_OCEAN,       Biomes.RIVER,
            Biomes.FROZEN_RIVER,       Biomes.BEACH,
            Biomes.SNOWY_PLAINS,       Biomes.ICE_SPIKES,
            Biomes.MUSHROOM_FIELDS,    Biomes.DARK_FOREST,
            Biomes.BIRCH_FOREST,       Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.FLOWER_FOREST,      Biomes.SUNFLOWER_PLAINS,
            Biomes.WINDSWEPT_HILLS,    Biomes.WINDSWEPT_GRAVELLY_HILLS,
            Biomes.STONY_SHORE,        Biomes.MEADOW,
            Biomes.CHERRY_GROVE,       Biomes.GROVE,
            Biomes.JAGGED_PEAKS,       Biomes.FROZEN_PEAKS,
    };

    /** Cell size of a biome patch, in quart (4-block) units: 36 quarts = 144 blocks. */
    private static final double PATCH_CELL = 36.0;

    private final long seed;
    private final List<Holder<Biome>> biomes;

    public InfinityBiomeSource(RegistryAccess registryAccess, long seed) {
        this.seed   = seed;
        this.biomes = resolveBiomes(registryAccess, seed);
    }

    /** Codec path - biomes are null until the full registry constructor is used. */
    private InfinityBiomeSource(long seed) {
        this.seed   = seed;
        this.biomes = null;
    }

    private static InfinityBiomeSource fromCodec(long seed) {
        return new InfinityBiomeSource(seed);
    }

    // ── BiomeSource ───────────────────────────────────────────────────────────

    @Override
    protected MapCodec<? extends BiomeSource> codec() { return CODEC; }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        if (biomes == null) throw new IllegalStateException(
                "InfinityBiomeSource not fully initialised (seed=" + seed + ")");
        final List<Holder<Biome>> list = List.copyOf(biomes);
        final long s = seed;
        if (list.size() == 1) {
            final Holder<Biome> only = list.get(0);
            return (x, y, z) -> only;
        }
        // x / z are quart (4-block) coordinates; the biome is the same for the whole column.
        return (x, y, z) -> list.get(regionIndex(s, x, z, list.size()));
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return biomes != null ? biomes.stream() : Stream.empty();
    }

    // ── Registration ──────────────────────────────────────────────────────────

    public static void register() {
        Registry.register(BuiltInRegistries.BIOME_SOURCE,
                Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, "infinity"),
                CODEC);
    }

    // ── Biome selection ───────────────────────────────────────────────────────

    private static Holder<Biome> vanilla(HolderGetter<Biome> lookup, int index) {
        return lookup.getOrThrow(BIOME_POOL[Math.floorMod(index, BIOME_POOL.length)]);
    }

    private static List<Holder<Biome>> resolveBiomes(RegistryAccess registryAccess, long seed) {
        HolderGetter<Biome> lookup = registryAccess.lookupOrThrow(Registries.BIOME);
        long h = ChaosTerrain.mix(seed ^ 0xB10CB10CL);

        // 1 biome 25%, 2: 25%, 3: 20%, 4: 15%, 5: 15%
        int roll = (int) Math.floorMod(h >>> 8, 100L);
        int count = roll < 25 ? 1 : roll < 50 ? 2 : roll < 70 ? 3 : roll < 85 ? 4 : 5;

        // LinkedHashMap keeps the order stable and drops duplicates
        Map<String, Holder<Biome>> chosen = new LinkedHashMap<>();
        for (int i = 0; i < count * 4 && chosen.size() < count; i++) {
            long r = ChaosTerrain.mix(h + 0x9E3779B97F4A7C15L * (i + 1));
            boolean chaos = Math.floorMod(r >>> 8, 100L) < 75;
            Holder<Biome> holder;
            String id;
            if (chaos) {
                int idx = (int) Math.floorMod(r >>> 24, (long) ChaosTerrain.BIOME_COUNT);
                id = String.format("chaos_%03d", idx);
                ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME,
                        Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, id));
                Optional<Holder.Reference<Biome>> found = lookup.get(key);
                if (found.isEmpty()) continue; // chaos pool missing: try again, vanilla picks follow
                holder = found.get();
            } else {
                int idx = (int) Math.floorMod(r >>> 24, (long) BIOME_POOL.length);
                id = "vanilla_" + idx;
                holder = vanilla(lookup, idx);
            }
            chosen.putIfAbsent(id, holder);
        }
        if (chosen.isEmpty()) {
            chosen.put("fallback", vanilla(lookup, (int) Math.floorMod(seed, (long) BIOME_POOL.length)));
        }
        return new ArrayList<>(chosen.values());
    }

    /**
     * Which of {@code n} biomes owns quart column ({@code qx}, {@code qz}): nearest point of a jittered
     * grid (Voronoi patches), with gently wavy borders.
     */
    static int regionIndex(long seed, int qx, int qz, int n) {
        double fx = qx + 5.0 * Math.sin(qz * 0.21 + (seed & 0xFF));
        double fz = qz + 5.0 * Math.sin(qx * 0.19 + ((seed >>> 8) & 0xFF));
        long gx = (long) Math.floor(fx / PATCH_CELL);
        long gz = (long) Math.floor(fz / PATCH_CELL);
        double best = Double.MAX_VALUE;
        long bx = 0, bz = 0;
        for (long dz = -1; dz <= 1; dz++) {
            for (long dx = -1; dx <= 1; dx++) {
                long cx = gx + dx, cz = gz + dz;
                long hh = ChaosTerrain.mix(seed ^ (cx * 0x9E3779B97F4A7C15L) ^ (cz * 0xC2B2AE3D27D4EB4FL));
                double px = (cx + 0.15 + 0.7 * unit(hh)) * PATCH_CELL;
                double pz = (cz + 0.15 + 0.7 * unit(ChaosTerrain.mix(hh))) * PATCH_CELL;
                double d = (px - fx) * (px - fx) + (pz - fz) * (pz - fz);
                if (d < best) { best = d; bx = cx; bz = cz; }
            }
        }
        long h = ChaosTerrain.mix(seed ^ 0xB1A5EDL ^ (bx * 31L) ^ (bz * 0x27D4EB2F165667C5L));
        return (int) Math.floorMod(h >>> 33, (long) n);
    }

    private static double unit(long h) { return (h >>> 11) * (1.0 / (1L << 53)); }

    public long getSeed() { return seed; }
}
