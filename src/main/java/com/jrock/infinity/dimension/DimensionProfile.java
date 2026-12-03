package com.jrock.infinity.dimension;

import com.jrock.infinity.worldgen.ChaosTerrain;

/**
 * Per-dimension physics, a pure function of the dimension's seed (no Minecraft imports, so it is
 * identical on every machine and unit-testable). 20w14&infin; randomized gravity per dimension; here
 * about 58% of procedural dimensions have non-standard gravity, from a floaty 0.12x to a crushing 3x.
 *
 * <p>Jump strength is scaled with the square root of gravity when gravity is higher than normal, so the
 * jump <i>height</i> stays about the same and you can still climb a block under 3x gravity.
 */
public final class DimensionProfile {

    /** Multiplier of vanilla gravity (1.0 = normal). */
    public final double gravity;
    /** Multiplier of vanilla jump strength. */
    public final double jump;

    private DimensionProfile(double gravity, double jump) {
        this.gravity = gravity;
        this.jump = jump;
    }

    public static final DimensionProfile NORMAL = new DimensionProfile(1.0, 1.0);

    private static final double[] GRAVITIES = {0.12, 0.25, 0.4, 0.6, 1.5, 2.2, 3.0};

    public static DimensionProfile of(long seed) {
        long h = ChaosTerrain.mix(seed ^ 0x6A41717L);
        if (Math.floorMod(h >>> 8, 100L) < 42) return NORMAL;
        double g = GRAVITIES[(int) Math.floorMod(h >>> 24, (long) GRAVITIES.length)];
        return new DimensionProfile(g, g > 1.0 ? Math.sqrt(g) : 1.0);
    }

    /**
     * The profile for a dimension path, or {@code null} when the path is not a procedural dimension
     * (named dimensions such as {@code library} or {@code farm} keep normal physics).
     * Procedural paths are 32 lowercase hex characters; the seed is the first 16, like the dimension manager.
     */
    public static DimensionProfile forPath(String path) {
        if (path == null || path.length() != 32) return null;
        for (int i = 0; i < 32; i++) {
            char c = path.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return null;
        }
        return of(Long.parseUnsignedLong(path.substring(0, 16), 16));
    }
}
