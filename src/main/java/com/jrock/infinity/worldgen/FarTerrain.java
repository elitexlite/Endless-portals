package com.jrock.infinity.worldgen;

import static com.jrock.infinity.worldgen.ChaosTerrain.*;

/**
 * Extra chaotic terrain families, mostly "corrupted generation": Far Lands, chunk errors, glitched biome
 * patches, integer-overflow stripes and similar. Like {@link ChaosTerrain} it has no Minecraft imports and
 * is a pure function of (seed, x, z), so neighbouring chunks always line up.
 *
 * <ol start="0">
 *   <li><b>Far Lands East</b> - normal terrain until x=96, then the noise "overflows": terrain stops changing
 *       along X and turns into endless walls and sheets that run along X.</li>
 *   <li><b>Far Lands Ring</b> - the same, radially: spokes of wall and sheet beyond 112 blocks of spawn.</li>
 *   <li><b>Chunk errors</b> - every 16x16 chunk gets its own height error; some chunks are missing, some are towers.</li>
 *   <li><b>Corrupt biomes</b> - hard-edged cells, each an unrelated mini-landform (pit, pillar field, checker, slab ...).</li>
 *   <li><b>Overflow</b> - 4x4 blocks of height from wrapped integer arithmetic: stripes and staircase glitches.</li>
 *   <li><b>Sheets</b> - thin vertical walls, full of holes, repeating in both directions.</li>
 *   <li><b>Voxel soup</b> - random 6-block cubes, thinning with height.</li>
 *   <li><b>Hanging</b> - mountains hanging from the sky over a low floor.</li>
 *   <li><b>Steps</b> - terrain quantised into 8-block steps with sheer walls.</li>
 *   <li><b>Sawtooth</b> - diagonal ramps that snap back down, like a wrapped coordinate.</li>
 * </ol>
 */
final class FarTerrain {

    static final int COUNT = 10;
    static final int KIND_EAST = 0, KIND_RING = 1, KIND_CHUNKS = 2, KIND_BIOMES = 3, KIND_OVERFLOW = 4,
            KIND_SHEETS = 5, KIND_VOXELS = 6, KIND_HANGING = 7, KIND_STEPS = 8, KIND_SAWTOOTH = 9;

    /** The named {@code farlands} dimension uses the ring family. */
    static final int NAMED_FARLANDS_STYLE = ChaosTerrain.STYLE_COUNT + KIND_RING;

    private static final int SOLID = -1;
    private static final int PAD_X = 8, PAD_Z = 8;

    private final long seed;
    private final double hs, vs;

    FarTerrain(long seed, double hs, double vs) {
        this.seed = seed;
        this.hs = hs;
        this.vs = vs;
    }

    /** Picks the chaos style index (0 .. STYLE_COUNT + COUNT - 1); ~39% of chaotic dimensions use the new families. */
    static int pickStyle(long seed, long chaosRoll) {
        long extra = ChaosTerrain.mix(seed ^ 0xFA11A4D5L);
        if (((extra >>> 40) & 0xFF) < 100) {
            return ChaosTerrain.STYLE_COUNT
                    + (int) Math.floorMod(ChaosTerrain.mix(seed ^ 0xC0FFEE11L) >>> 8, (long) COUNT);
        }
        return (int) (((chaosRoll >>> 8) & 0x7FFFFFFFL) % ChaosTerrain.STYLE_COUNT);
    }

    void fill(int kind, int x, int z, int[] out, int[] top) {
        top[0] = -1;
        switch (kind) {
            case KIND_EAST -> east(x, z, out, top);
            case KIND_RING -> ring(x, z, out, top);
            case KIND_CHUNKS -> chunks(x, z, out, top);
            case KIND_BIOMES -> biomes(x, z, out, top);
            case KIND_OVERFLOW -> overflow(x, z, out, top);
            case KIND_SHEETS -> sheets(x, z, out, top);
            case KIND_VOXELS -> voxels(x, z, out, top);
            case KIND_HANGING -> hanging(x, z, out);
            case KIND_STEPS -> steps(x, z, out, top);
            default -> sawtooth(x, z, out, top);
        }
    }

    // ================================================================================= families

    private void east(int x, int z, int[] out, int[] top) {
        double base = naturalHeight(x, z);
        double over = Math.max(0, x - 96);
        if (over <= 0) { natural(out, base); return; }
        farlands(out, 96 + over * 0.012, z, base, over, 1402);
        top[0] = strata(Math.floorDiv(z, 40), 1405);
    }

    private void ring(int x, int z, int[] out, int[] top) {
        double dx = x - PAD_X, dz = z - PAD_Z, r = Math.hypot(dx, dz);
        double base = naturalHeight(x, z);
        double over = Math.max(0, r - 112);
        if (over <= 0) { natural(out, base); return; }
        double k = (112 + over * 0.012) / r;
        farlands(out, PAD_X + dx * k, PAD_Z + dz * k, base, over, 1412);
        top[0] = strata((long) Math.floor(Math.atan2(dz, dx) * 6), 1415);
    }

    private double naturalHeight(int x, int z) {
        return 72 + 34 * vs * fbm2(x * 0.008 * hs, z * 0.008 * hs, 4, 1401);
    }

    private void natural(int[] out, double base) {
        solidTo(out, (int) Math.floor(base));
        fluid(out, MIN_Y, 62, WATER);
    }

    /** The Far Lands look: the sampled coordinate barely moves while the noise amplitude explodes. */
    private void farlands(int[] out, double xs, double zs, double base, double over, int salt) {
        double amp = Math.min(1 + over * 0.01, 7.0);
        for (int y = MIN_Y; y <= MAX_Y; y++) {
            double n = fbm3(xs * 0.03 * hs, y * 0.02, zs * 0.03 * hs, 3, salt);
            double d = (base - y) * 0.012 + n * amp - 0.05;
            if (d > 0) out[y - MIN_Y] = SOLID;
        }
    }

    private void chunks(int x, int z, int[] out, int[] top) {
        long cx = Math.floorDiv(x, 16), cz = Math.floorDiv(z, 16);
        double flip = rnd(cx, 1, cz, 1502);
        if (flip < 0.06) return;                                              // a missing chunk
        double h = 82 + 34 * vs * fbm2(x * 0.012 * hs, z * 0.012 * hs, 4, 1501)
                + (rnd(cx, 0, cz, 1503) - 0.5) * 64;                          // per-chunk height error
        if (flip > 0.94) h = 170 + 60 * rnd(cx, 2, cz, 1504);                 // a tower chunk
        solidTo(out, (int) Math.floor(h));
        fluid(out, MIN_Y, rnd(cx, 3, cz, 1505) < 0.2 ? 70 : 62, rnd(cx, 3, cz, 1505) < 0.2 ? LAVA : WATER);
        if (rnd(cx, 4, cz, 1506) < 0.5) top[0] = strata(cx * 31 + cz, 1507);
    }

    private void biomes(int x, int z, int[] out, int[] top) {
        double cell = 26 + 10 * hs;
        long gx = (long) Math.floor(x / cell), gz = (long) Math.floor(z / cell);
        double best = 1e18, bpx = 0, bpz = 0;
        long bx = 0, bz = 0;
        for (long dz = -1; dz <= 1; dz++) {
            for (long dx = -1; dx <= 1; dx++) {
                long cx = gx + dx, cz = gz + dz;
                double px = (cx + 0.1 + 0.8 * rnd(cx, 1, cz, 1600)) * cell;
                double pz = (cz + 0.1 + 0.8 * rnd(cx, 2, cz, 1600)) * cell;
                double d = Math.hypot(px - x, pz - z);
                if (d < best) { best = d; bx = cx; bz = cz; bpx = px; bpz = pz; }
            }
        }
        int kind = (int) (rnd(bx, 9, bz, 1601) * 8);
        double level = 56 + 40 * rnd(bx, 8, bz, 1602);
        switch (kind) {
            case 0 -> solidTo(out, (int) level);                                              // flat
            case 1 -> { solidTo(out, 20); fluid(out, MIN_Y, 44, LAVA); }                      // lava pit
            case 2 -> solidTo(out, vn2(x * 0.2, z * 0.2, 1603) > 0.25 ? 150 : 60);            // pillar field
            case 3 -> solidTo(out, (int) (60 + 70 * Math.abs(vn2(x * 0.05, z * 0.05, 1604)))); // spikes
            case 4 -> { solidTo(out, 40); fluid(out, MIN_Y, 62, WATER); }                     // basin
            case 5 -> { solidTo(out, 40); solidRange(out, 120, 130); }                        // floor + slab
            case 6 -> solidTo(out, (((Math.floorDiv(x, 4) + Math.floorDiv(z, 4)) & 1) == 0) ? 64 : 72); // checker
            default -> solidTo(out, Math.hypot(x - bpx, z - bpz) < 8 ? 200 : 50);             // sheer tower
        }
        if (rnd(bx, 7, bz, 1605) < 0.7) top[0] = strata(bx * 7 + bz, 1606);
    }

    private void overflow(int x, int z, int[] out, int[] top) {
        long bx = Math.floorDiv(x, 4), bz = Math.floorDiv(z, 4);
        long w = bx * bx * 2654435761L + bz * bz * 40503L + bx * bz * 0x9E37L;   // wraps on purpose
        int chaos = (int) ((w >>> 6) & 0xFF);
        solidTo(out, 36 + (int) (chaos * 0.58));
        if ((chaos & 7) == 0) fluid(out, MIN_Y, 60, LAVA);
        if ((chaos & 3) == 0) top[0] = STRATA_BASE + (chaos >> 2) % STRATA_COUNT;
    }

    private void sheets(int x, int z, int[] out, int[] top) {
        solidTo(out, 30 + (int) (8 * fbm2(x * 0.02, z * 0.02, 3, 1700)));
        double period = 20 + 12 * hs;
        double u = x + 10 * vn2(z * 0.015, 0, 1701);
        double v = z + 10 * vn2(x * 0.015, 0, 1704);
        double fu = u / period - Math.floor(u / period), fv = v / (period * 1.6) - Math.floor(v / (period * 1.6));
        double thick = 0.12 + 0.10 * (vn2(z * 0.03, 0, 1702) * 0.5 + 0.5);
        int wallTop = -1;
        if (fu < thick) wallTop = 110 + (int) (100 * fbm2(z * 0.012, Math.floor(u / period) * 0.5, 3, 1703));
        if (fv < thick * 0.8) wallTop = Math.max(wallTop, 90 + (int) (60 * fbm2(x * 0.012, Math.floor(v / period), 3, 1707)));
        if (wallTop > 0) {
            for (int y = 31; y <= Math.min(wallTop, MAX_Y); y++) {
                if (vn3(x * 0.1, y * 0.1, z * 0.1, 1705) > 0.6) continue;          // holes
                out[y - MIN_Y] = SOLID;
            }
            top[0] = strata((long) Math.floor(u / period), 1706);
        }
    }

    private void voxels(int x, int z, int[] out, int[] top) {
        final int c = 6;
        long cx = Math.floorDiv(x, c), cz = Math.floorDiv(z, c);
        for (int cy = Math.floorDiv(MIN_Y, c); cy <= Math.floorDiv(MAX_Y, c); cy++) {
            int y0 = cy * c;
            double density = y0 < 30 ? 0.9 : 0.55 - (y0 - 40) * 0.0035;
            if (rnd(cx, cy, cz, 1801) >= density) continue;
            for (int y = Math.max(y0, MIN_Y); y < Math.min(y0 + c, MAX_Y + 1); y++) out[y - MIN_Y] = SOLID;
        }
        if (rnd(cx, 0, cz, 1802) < 0.5) top[0] = strata(cx * 13 + cz, 1803);
    }

    private void hanging(int x, int z, int[] out) {
        double ceil = 118 + 50 * vs * fbm2(x * 0.009 * hs, z * 0.009 * hs, 4, 1901);
        solidTo(out, 26 + (int) (12 * fbm2(x * 0.02, z * 0.02, 3, 1902)));
        for (int y = (int) Math.ceil(ceil); y <= MAX_Y - 4; y++) out[y - MIN_Y] = SOLID;
    }

    private void steps(int x, int z, int[] out, int[] top) {
        double v = fbm2(x * 0.007 * hs, z * 0.007 * hs, 4, 2001) * 0.5 + 0.5;
        long cx = Math.floorDiv(x, 24), cz = Math.floorDiv(z, 24);
        double h = 8 * Math.floor((24 + v * 150 * vs) / 8) + 8 * Math.floor(rnd(cx, 0, cz, 2002) * 3) - 8;
        solidTo(out, (int) h);
        fluid(out, MIN_Y, 60, WATER);
        if (rnd(cx, 1, cz, 2004) < 0.4) top[0] = strata(cx * 5 + cz, 2005);
    }

    private void sawtooth(int x, int z, int[] out, int[] top) {
        double u = x * 0.016 * hs + z * 0.009 + 2.2 * fbm2(x * 0.004, z * 0.004, 3, 2101);
        double f = u - Math.floor(u);
        solidTo(out, (int) (36 + 110 * vs * f + 10 * fbm2(x * 0.05, z * 0.05, 2, 2102)));
        fluid(out, MIN_Y, 34, LAVA);
        top[0] = strata((long) Math.floor(u), 2103);
    }

    // ================================================================================== helpers

    private int strata(long key, int salt) {
        return STRATA_BASE + (int) (rnd(key, 0, 0, salt) * STRATA_COUNT);
    }

    private static void solidTo(int[] out, int topY) {
        int hi = Math.min(topY, MAX_Y);
        for (int y = MIN_Y; y <= hi; y++) out[y - MIN_Y] = SOLID;
    }

    private static void solidRange(int[] out, int y0, int y1) {
        for (int y = Math.max(y0, MIN_Y); y <= Math.min(y1, MAX_Y); y++) out[y - MIN_Y] = SOLID;
    }

    private static void fluid(int[] out, int fromY, int toY, int mat) {
        for (int y = Math.max(fromY, MIN_Y); y <= Math.min(toY, MAX_Y); y++) if (out[y - MIN_Y] == AIR) out[y - MIN_Y] = mat;
    }

    private static double unit(long h) { return (h >>> 11) * (1.0 / (1L << 53)); }

    private double rnd(long x, long y, long z, int salt) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL)
                ^ (z * 0x165667B19E3779F9L) ^ ((long) salt * 0xD6E8FEB86659FD93L);
        return unit(ChaosTerrain.mix(h));
    }

    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + t * (b - a); }

    private double vn2(double x, double z, int salt) {
        long ix = (long) Math.floor(x), iz = (long) Math.floor(z);
        double fx = smooth(x - ix), fz = smooth(z - iz);
        return lerp(lerp(rnd(ix, 0, iz, salt), rnd(ix + 1, 0, iz, salt), fx),
                lerp(rnd(ix, 0, iz + 1, salt), rnd(ix + 1, 0, iz + 1, salt), fx), fz) * 2 - 1;
    }

    private double vn3(double x, double y, double z, int salt) {
        long ix = (long) Math.floor(x), iy = (long) Math.floor(y), iz = (long) Math.floor(z);
        double fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz);
        double x00 = lerp(rnd(ix, iy, iz, salt), rnd(ix + 1, iy, iz, salt), fx);
        double x10 = lerp(rnd(ix, iy + 1, iz, salt), rnd(ix + 1, iy + 1, iz, salt), fx);
        double x01 = lerp(rnd(ix, iy, iz + 1, salt), rnd(ix + 1, iy, iz + 1, salt), fx);
        double x11 = lerp(rnd(ix, iy + 1, iz + 1, salt), rnd(ix + 1, iy + 1, iz + 1, salt), fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz) * 2 - 1;
    }

    private double fbm2(double x, double z, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * vn2(x, z, salt + i * 31);
            norm += amp;
            double nx = x * 1.6 - z * 1.2 + 31.7, nz = x * 1.2 + z * 1.6 - 17.3;
            x = nx; z = nz; amp *= 0.5;
        }
        return sum / norm;
    }

    private double fbm3(double x, double y, double z, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * vn3(x, y, z, salt + i * 37);
            norm += amp;
            double nx = x * 1.6 - z * 1.2 + 11.3, nz = x * 1.2 + z * 1.6 - 29.1;
            x = nx; z = nz; y = y * 2.0 + 7.9; amp *= 0.5;
        }
        return sum / norm;
    }
}
