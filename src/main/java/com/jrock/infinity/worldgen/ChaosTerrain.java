package com.jrock.infinity.worldgen;

import java.util.Arrays;

/**
 * Chaotic terrain for Endless Portals dimensions, in the spirit of 20w14&infin;'s
 * "whacky terrain ... and funky flora made of random blocks".
 *
 * <p><b>No Minecraft imports on purpose</b>: it returns abstract material codes, and
 * {@code InfinityChunkGenerator} maps them to block states. That keeps the whole thing runnable (and
 * testable) with plain {@code java}.
 *
 * <p>Everything is a pure function of {@code (seed, style, x, z)}, so it is safe to call from several
 * worldgen threads and neighbouring chunks always line up. (A small per-thread cache of ground heights is
 * kept for the current chunk purely as an optimisation; it never changes the result.)
 *
 * <h3>Styles</h3>
 * <ol start="0">
 *   <li><b>Patchwork</b>  - Voronoi regions that each pick a different landform (plains, hills, mesa,
 *       lake, spires, lava pit, bottomless chasm, terraces), blended at the borders, in mismatched colors.</li>
 *   <li><b>Warped</b>     - domain-warped mountains with real 3-D overhangs and arches.</li>
 *   <li><b>Swiss</b>      - ground riddled with spaghetti tunnels, huge caverns, lava and bottomless shafts.</li>
 *   <li><b>Shattered</b>  - lens-shaped islands drifting at many altitudes over the void.</li>
 *   <li><b>Strata</b>     - terraced mesas and canyons striped in bands of random blocks.</li>
 *   <li><b>Spires</b>     - needle peaks rising out of a sea, pierced by natural arches.</li>
 *   <li><b>Mixed sea</b>  - continents and archipelagos; each ocean is water, lava or ice-capped.</li>
 *   <li><b>Cracked</b>    - a tiled plateau split by deep V-shaped, lava-bottomed canyons.</li>
 *   <li><b>Nether</b>     - a bedrock-roofed cavern with a lava sea, pillars and stalactites (20w14&infin;'s Nether family).</li>
 *   <li><b>End</b>        - a big central island plus drifting islands over the void, with tall pillars (End family).</li>
 *   <li><b>Layers</b>     - a superflat-style world of random stacked layers (superflat family).</li>
 * </ol>
 * On top of the terrain every style except Shattered and Spires gets lakes of random fluids, flora and
 * structures built from random blocks (poles, blob trees, mushrooms, crystals, boulders, towers, pyramids,
 * arches, stone rings); every style except Nether gets giant floating spheres, cubes and rings.
 */
public final class ChaosTerrain {

    public static final int STYLE_COUNT = 11;
    /** Out of 256: how often a dimension uses a chaos style instead of one of the 18 classic ones. */
    public static final int CHAOS_CHANCE_256 = 166; // about 65 %

    /**
     * Sizes of the data-driven pools written by tools/gen_chaos_data.py. Keep in sync: the generator's
     * --check mode (run in CI) fails if these numbers and the generated files disagree.
     */
    public static final int BIOME_COUNT = 128;          // worldgen/biome/chaos_000 .. chaos_127
    public static final int DIMENSION_TYPE_COUNT = 48;  // dimension_type/chaos_00 .. chaos_47

    public static final int MIN_Y = -64;
    public static final int HEIGHT = 384;
    public static final int MAX_Y = MIN_Y + HEIGHT - 1;

    // ---- material codes (the chunk generator maps these to blocks) ----------------------------
    public static final int AIR = 0, BEDROCK = 1, WATER = 2, LAVA = 3, ICE = 4;
    public static final int PRIMARY = 5, SURFACE = 6, SUBSURFACE = 7, GLOW = 8;
    public static final int STRATA_BASE = 9, STRATA_COUNT = 8;   // 9..16
    public static final int FLORA_BASE = 17, FLORA_COUNT = 4;    // 17..20
    public static final int MATERIAL_COUNT = 21;

    private static final int SOLID = -1; // internal, replaced by shade()

    /** Return-portal landing pad, always carved out and floored. */
    private static final int PAD_X = 8, PAD_Z = 8, PAD_R = 8, PAD_Y = 63;

    private final long seed;
    private final int style;
    private final double hs;       // horizontal scale multiplier (per dimension)
    private final double vs;       // vertical amplitude multiplier (per dimension)
    private final int seaLevel;
    private final int lavaLevel;
    private final int[] layerMat, layerTop;     // Layers family
    private final boolean layerHills;
    private final FarTerrain far;          // Far Lands, chunk errors, corrupt biomes ...
    private final int[][] pillars;              // End family: {x, z, radius, height}

    public ChaosTerrain(long seed, int style) {
        this.seed = seed;
        this.style = Math.floorMod(style, STYLE_COUNT + FarTerrain.COUNT);
        long h = mix(seed ^ 0xA5A5A5A5DEADBEEFL);
        this.hs = 0.7 + 0.9 * unit(h);
        this.vs = 0.8 + 0.5 * unit(mix(h));
        this.seaLevel = 52 + (int) (unit(mix(h + 1)) * 26);
        this.lavaLevel = -6 + (int) (unit(mix(h + 2)) * 26);

        // ---- Layers family: a random stack of materials, bottom to top, topping out at y 56..110
        long lh = mix(h + 3);
        int n = 4 + (int) (unit(lh) * 7);
        int[] mats = new int[n], tops = new int[n], thick = new int[n];
        int others = 0;
        for (int i = 1; i < n; i++) {
            thick[i] = 1 + (int) (unit(mix(lh + 17L * (i + 1))) * 12);
            others += thick[i];
        }
        int target = 56 + (int) (unit(mix(lh + 7)) * 54);
        thick[0] = Math.max(20, target - (MIN_Y + 3) - others);
        int y = MIN_Y + 3;
        for (int i = 0; i < n; i++) {
            long r = mix(lh + 31L * (i + 1));
            y += thick[i];
            int pick = (int) (unit(r) * 100);
            mats[i] = pick < 6 ? WATER : pick < 10 ? GLOW : pick < 28 ? PRIMARY
                    : pick < 40 ? SUBSURFACE : STRATA_BASE + (int) (unit(mix(r + 1)) * STRATA_COUNT);
            tops[i] = y;
        }
        mats[0] = PRIMARY;                                         // the deep layer is always solid
        if (unit(mix(lh + 99)) < 0.45) mats[n - 1] = SURFACE;
        this.layerMat = mats;
        this.layerTop = tops;
        this.layerHills = unit(mix(lh + 5)) < 0.4;

        // ---- End family: tall pillars ringed around the central island
        int pc = 6 + (int) (unit(mix(h + 4)) * 6);
        int[][] pil = new int[pc][4];
        for (int i = 0; i < pc; i++) {
            double ang = (i + 0.35 * unit(mix(h + 40 + i))) / pc * Math.PI * 2;
            double rad = 34 + 22 * unit(mix(h + 70 + i));
            pil[i][0] = PAD_X + (int) Math.round(Math.cos(ang) * rad);
            pil[i][1] = PAD_Z + (int) Math.round(Math.sin(ang) * rad);
            pil[i][2] = 2 + (int) (unit(mix(h + 100 + i)) * 3);          // radius
            pil[i][3] = 16 + (int) (unit(mix(h + 130 + i)) * 40);        // height
        }
        this.pillars = pil;
        this.far = new FarTerrain(seed, hs, vs);
    }

    public int style() { return style; }

    // ============================================================================== public API

    /** Fills {@code out[0..HEIGHT)} with the material codes of column (x, z); index = y - MIN_Y. */
    public void column(int x, int z, int[] out) {
        Arrays.fill(out, 0, HEIGHT, AIR);
        int[] top = {-1};
        Ctx c = ctx(x, z);
        terrain(x, z, out, top);
        shade(x, z, out, top[0]);
        boolean grounded = style != 3 && style != 5;       // shattered islands / spires have no walkable "ground"
        if (grounded) {
            lakes(x, z, out, c);
            flora(x, z, out, c);
            structures(x, z, out, c);
        }
        if (style != 8) skyShapes(x, z, out);
        if (style == 9) endPillars(x, z, out);
        bedrock(x, z, out);
        landingPad(x, z, out);
    }

    /** The per-style terrain: fills SOLID placeholders (or final materials) and fluids. */
    private void terrain(int x, int z, int[] out, int[] top) {
        switch (style) {
            case 0 -> patchwork(x, z, out, top);
            case 1 -> warped(x, z, out);
            case 2 -> swiss(x, z, out);
            case 3 -> shattered(x, z, out);
            case 4 -> strata(x, z, out);
            case 5 -> spires(x, z, out);
            case 6 -> mixedSea(x, z, out);
            case 7 -> cracked(x, z, out, top);
            case 8 -> nether(x, z, out);
            case 9 -> endIslands(x, z, out);
            case 10 -> layers(x, z, out);
            default -> far.fill(style - STYLE_COUNT, x, z, out, top);
        }
    }

    /** Y of the highest solid block (ignoring fluids), or MIN_Y if the column is empty. */
    public int surfaceY(int x, int z) {
        int[] col = new int[HEIGHT];
        column(x, z, col);
        for (int i = HEIGHT - 1; i >= 0; i--) {
            int m = col[i];
            if (m != AIR && m != WATER && m != LAVA) return MIN_Y + i;
        }
        return MIN_Y;
    }

    // ================================================================================ hashing

    /** SplitMix64 finaliser. */
    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private static double unit(long h) { return (h >>> 11) * (1.0 / (1L << 53)); }

    private double rnd(long x, long y, long z, int salt) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL)
                 ^ (z * 0x165667B19E3779F9L) ^ ((long) salt * 0xD6E8FEB86659FD93L);
        return unit(mix(h));
    }

    // =================================================================================== noise

    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + t * (b - a); }
    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }

    /** 2-D value noise in [-1, 1]. */
    private double vn2(double x, double z, int salt) {
        long ix = (long) Math.floor(x), iz = (long) Math.floor(z);
        double fx = smooth(x - ix), fz = smooth(z - iz);
        double a = rnd(ix, 0, iz, salt), b = rnd(ix + 1, 0, iz, salt);
        double c = rnd(ix, 0, iz + 1, salt), d = rnd(ix + 1, 0, iz + 1, salt);
        return lerp(lerp(a, b, fx), lerp(c, d, fx), fz) * 2 - 1;
    }

    /** 3-D value noise in [-1, 1]. */
    private double vn3(double x, double y, double z, int salt) {
        long ix = (long) Math.floor(x), iy = (long) Math.floor(y), iz = (long) Math.floor(z);
        double fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz);
        double c000 = rnd(ix, iy, iz, salt),         c100 = rnd(ix + 1, iy, iz, salt);
        double c010 = rnd(ix, iy + 1, iz, salt),     c110 = rnd(ix + 1, iy + 1, iz, salt);
        double c001 = rnd(ix, iy, iz + 1, salt),     c101 = rnd(ix + 1, iy, iz + 1, salt);
        double c011 = rnd(ix, iy + 1, iz + 1, salt), c111 = rnd(ix + 1, iy + 1, iz + 1, salt);
        double x00 = lerp(c000, c100, fx), x10 = lerp(c010, c110, fx);
        double x01 = lerp(c001, c101, fx), x11 = lerp(c011, c111, fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz) * 2 - 1;
    }

    /** Fractal 2-D noise, roughly [-1, 1]. Each octave is rotated so the lattice never shows. */
    private double fbm2(double x, double z, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * vn2(x, z, salt + i * 31);
            norm += amp;
            double nx = x * 1.6 - z * 1.2 + 31.7, nz = x * 1.2 + z * 1.6 - 17.3; // rotate + 2.0x freq
            x = nx; z = nz;
            amp *= 0.5;
        }
        return sum / norm;
    }

    private double fbm3(double x, double y, double z, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * vn3(x, y, z, salt + i * 37);
            norm += amp;
            double nx = x * 1.6 - z * 1.2 + 11.3, nz = x * 1.2 + z * 1.6 - 29.1;
            x = nx; z = nz; y = y * 2.0 + 7.9;
            amp *= 0.5;
        }
        return sum / norm;
    }

    /** Ridged noise in [0, 1]: sharp crests where the underlying noise crosses zero. */
    private double ridged2(double x, double z, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            double r = 1 - Math.abs(vn2(x, z, salt + i * 41));
            sum += amp * r * r;
            norm += amp;
            double nx = x * 1.6 - z * 1.2 + 5.1, nz = x * 1.2 + z * 1.6 + 23.9;
            x = nx; z = nz;
            amp *= 0.5;
        }
        return sum / norm;
    }

    // ================================================================================ voronoi

    /** Jittered-grid Voronoi: nearest two feature points. */
    private static final class Vor {
        double d1 = 1e18, d2 = 1e18;
        long c1x, c1z, c2x, c2z;
    }

    private Vor voronoi(double x, double z, double cell, int salt) {
        Vor v = new Vor();
        long gx = (long) Math.floor(x / cell), gz = (long) Math.floor(z / cell);
        for (long dz = -1; dz <= 1; dz++) {
            for (long dx = -1; dx <= 1; dx++) {
                long cx = gx + dx, cz = gz + dz;
                double px = (cx + 0.15 + 0.7 * rnd(cx, 1, cz, salt)) * cell;
                double pz = (cz + 0.15 + 0.7 * rnd(cx, 2, cz, salt)) * cell;
                double d = Math.hypot(px - x, pz - z);
                if (d < v.d1) {
                    v.d2 = v.d1; v.c2x = v.c1x; v.c2z = v.c1z;
                    v.d1 = d; v.c1x = cx; v.c1z = cz;
                } else if (d < v.d2) {
                    v.d2 = d; v.c2x = cx; v.c2z = cz;
                }
            }
        }
        return v;
    }

    // ============================================================================== styles

    private static void solidTo(int[] out, int topY) {
        int hi = Math.min(topY, MAX_Y);
        for (int y = MIN_Y; y <= hi; y++) out[y - MIN_Y] = SOLID;
    }

    private static void fluid(int[] out, int fromY, int toY, int mat) {
        int lo = Math.max(fromY, MIN_Y), hi = Math.min(toY, MAX_Y);
        for (int y = lo; y <= hi; y++) if (out[y - MIN_Y] == AIR) out[y - MIN_Y] = mat;
    }

    // ---- 0: PATCHWORK -------------------------------------------------------------------------
    private int patchKind(long cx, long cz) { return (int) (rnd(cx, 9, cz, 101) * 8); }

    private double patchHeight(int kind, long cx, long cz, double x, double z) {
        return switch (kind) {
            case 0 -> 66 + 5 * vs * fbm2(x * 0.02 * hs, z * 0.02 * hs, 3, 111);                       // plains
            case 1 -> 72 + 34 * vs * fbm2(x * 0.011 * hs, z * 0.011 * hs, 5, 112);                     // hills
            case 2 -> 120 + 3 * fbm2(x * 0.05, z * 0.05, 2, 113);                                      // mesa
            case 3 -> 44 + 7 * fbm2(x * 0.03, z * 0.03, 3, 114);                                       // lake basin
            case 4 -> 38 + 125 * vs * Math.pow(ridged2(x * 0.012 * hs, z * 0.012 * hs, 4, 115), 3.0);  // spires
            case 5 -> 34 + 6 * fbm2(x * 0.04, z * 0.04, 3, 116);                                       // lava pit
            case 6 -> MIN_Y;                                                                            // chasm
            default -> {                                                                                // terraces
                double v = fbm2(x * 0.009 * hs, z * 0.009 * hs, 4, 117) * 0.5 + 0.5;
                yield 52 + Math.floor(v * 9) * 7.5 * vs;
            }
        };
    }

    private void patchwork(int x, int z, int[] out, int[] top) {
        Vor v = voronoi(x, z, 84 * hs, 100);
        int k1 = patchKind(v.c1x, v.c1z), k2 = patchKind(v.c2x, v.c2z);
        double h1 = patchHeight(k1, v.c1x, v.c1z, x, z), h2 = patchHeight(k2, v.c2x, v.c2z, x, z);
        double w1 = 0.5 + 0.5 * smooth(clamp((v.d2 - v.d1) / 14.0, 0, 1)); // 0.5 on the border, 1 inside
        double h = h1 * w1 + h2 * (1 - w1);
        solidTo(out, (int) Math.floor(h));
        if (k1 == 3) fluid(out, MIN_Y, 62, WATER);
        if (k1 == 5) fluid(out, MIN_Y, 45, LAVA);
        // every region gets its own top color about half the time
        double c = rnd(v.c1x, 7, v.c1z, 102);
        top[0] = c < 0.55 ? STRATA_BASE + (int) (c / 0.55 * STRATA_COUNT) : -1;
    }

    // ---- 1: WARPED ----------------------------------------------------------------------------
    private void warped(int x, int z, int[] out) {
        double wx = x + 70 * fbm2(x * 0.004, z * 0.004, 3, 201);
        double wz = z + 70 * fbm2(x * 0.004 + 9.1, z * 0.004 + 5.3, 3, 202);
        double base = 92 + 82 * vs * fbm2(wx * 0.0065 * hs, wz * 0.0065 * hs, 5, 203);
        double amp3 = 44 * vs;
        int lo = (int) Math.floor(base - amp3 * 1.1) - 1, hi = (int) Math.ceil(base + amp3 * 1.1) + 1;
        solidTo(out, lo);
        for (int y = Math.max(lo + 1, MIN_Y); y <= Math.min(hi, MAX_Y); y++) {
            double d = base - y + amp3 * fbm3(wx * 0.021 * hs, y * 0.026, wz * 0.021 * hs, 3, 204);
            if (d > 0) out[y - MIN_Y] = SOLID;
        }
        fluid(out, MIN_Y, seaLevel - 6, WATER);
    }

    // ---- 2: SWISS -----------------------------------------------------------------------------
    private void swiss(int x, int z, int[] out) {
        double h = 96 + 62 * vs * fbm2(x * 0.0065 * hs, z * 0.0065 * hs, 4, 301);
        int top = (int) Math.floor(h);
        solidTo(out, top);
        boolean shaft = vn2(x * 0.016, z * 0.016, 302) > 0.80;
        for (int y = MIN_Y + 3; y <= Math.min(top, MAX_Y); y++) {
            boolean carve = shaft && y > lavaLevel;
            if (!carve) {
                double n1 = vn3(x * 0.028, y * 0.038, z * 0.028, 303);
                double n2 = vn3(x * 0.028, y * 0.038, z * 0.028, 304);
                carve = Math.abs(n1) < 0.16 && Math.abs(n2) < 0.16;                      // spaghetti
                if (!carve) carve = fbm3(x * 0.011, y * 0.015, z * 0.011, 3, 305) > 0.17; // caverns
            }
            if (carve) out[y - MIN_Y] = AIR;
        }
        fluid(out, MIN_Y + 3, lavaLevel, LAVA);
    }

    // ---- 3: SHATTERED -------------------------------------------------------------------------
    private void shattered(int x, int z, int[] out) {
        for (int y = 24; y <= 250; y++) {
            double n = fbm3(x * 0.011 * hs, y * 0.019, z * 0.011 * hs, 3, 401);
            double detail = 0.10 * vn3(x * 0.08, y * 0.08, z * 0.08, 402);
            // mild preference for mid altitudes so the cloud of islands has a "layer" feel
            double bias = 0.00004 * (y - 135) * (y - 135);
            if (n + detail - bias > 0.265) out[y - MIN_Y] = SOLID;
        }
    }

    // ---- 4: STRATA ----------------------------------------------------------------------------
    private void strata(int x, int z, int[] out) {
        double v = fbm2(x * 0.0055 * hs, z * 0.0055 * hs, 4, 501) * 0.5 + 0.5;
        v = Math.pow(clamp(v, 0, 1), 1.3);
        double t = v * 8, f = Math.floor(t), fr = t - f;
        double step = f + smooth(clamp((fr - 0.78) / 0.22, 0, 1));          // flat tiers, steep risers
        double h = 28 + step / 8.0 * 150 * vs;
        int top = (int) Math.floor(h);
        solidTo(out, top);
        // canyons: where a ridged field peaks, cut a trench
        double r = 1 - Math.abs(fbm2(x * 0.0075 * hs, z * 0.0075 * hs, 3, 502));
        if (r > 0.935) {
            int floor = 14 + (int) ((1 - (r - 0.935) / 0.065) * 40);
            for (int y = Math.max(floor, MIN_Y); y <= Math.min(top, MAX_Y); y++) out[y - MIN_Y] = AIR;
            fluid(out, MIN_Y, 12, LAVA);
        }
    }

    // ---- 5: SPIRES ----------------------------------------------------------------------------
    private void spires(int x, int z, int[] out) {
        double rd = ridged2(x * 0.0065 * hs, z * 0.0065 * hs, 4, 601);
        double h = 20 + 235 * vs * Math.pow(clamp(rd, 0, 1), 2.15);
        int top = (int) Math.floor(h);
        solidTo(out, top);
        for (int y = 36; y <= Math.min(top, 170); y++) {                      // natural arches
            if (vn3(x * 0.034, y * 0.048, z * 0.034, 602) > 0.56
                    && vn3(x * 0.012, y * 0.02, z * 0.012, 603) > -0.1) out[y - MIN_Y] = AIR;
        }
        fluid(out, MIN_Y, Math.min(seaLevel, 46), WATER);
    }

    // ---- 6: MIXED SEA -------------------------------------------------------------------------
    private int mixedSeaLevel() { return Math.max(seaLevel, 60); }

    private double mixedSeaHeight(double x, double z) {
        double cont = fbm2(x * 0.0045 * hs, z * 0.0045 * hs, 5, 701);
        double isl = vn2(x * 0.03, z * 0.03, 702);
        double mtn = Math.max(0, fbm2(x * 0.010 * hs, z * 0.010 * hs, 4, 704) + 0.04);
        return 62 + 44 * vs * cont + 330 * vs * mtn * mtn + (isl > 0.55 ? (isl - 0.55) * 40 : 0);
    }

    private void mixedSea(int x, int z, int[] out) {
        double h = mixedSeaHeight(x, z);
        solidTo(out, (int) Math.floor(h));
        int sea = mixedSeaLevel();
        double region = vn2(x * 0.0016, z * 0.0016, 703);
        int mat = region < -0.22 ? LAVA : WATER;
        fluid(out, MIN_Y, sea, mat);
        if (region > 0.38 && sea >= MIN_Y && sea <= MAX_Y) {                  // ice-capped ocean
            for (int y = sea; y >= sea - 2 && y >= MIN_Y; y--) if (out[y - MIN_Y] == WATER) out[y - MIN_Y] = ICE;
        }
    }

    // ---- 7: CRACKED ---------------------------------------------------------------------------
    private double crackWidth(double x, double z) { return 6 + 6 * (vn2(x * 0.01, z * 0.01, 801) * 0.5 + 0.5); }

    private void cracked(int x, int z, int[] out, int[] top) {
        Vor v = voronoi(x, z, 96 * hs, 800);
        double plateau = 96 + 20 * vs * fbm2(x * 0.012, z * 0.012, 4, 802) + 44 * (rnd(v.c1x, 3, v.c1z, 803) - 0.5);
        double edge = v.d2 - v.d1;
        double w = crackWidth(x, z);
        double h = plateau;
        if (edge < w) {
            double k = edge / w;                                     // 0 at the crack, 1 at the lip
            h = lerp(8, plateau, k * k);                             // V-shaped canyon
        }
        solidTo(out, (int) Math.floor(h));
        fluid(out, MIN_Y, 16, LAVA);
        double c = rnd(v.c1x, 7, v.c1z, 804);
        top[0] = c < 0.7 ? STRATA_BASE + (int) (c / 0.7 * STRATA_COUNT) : -1;
    }

    // ================================================================================= shading

    /**
     * Turns the SOLID placeholder into real materials: grass-like top, a few subsurface layers, and an
     * interior that is plain stone with colorful veins (or full stripes for the Strata style).
     */
    private void shade(int x, int z, int[] out, int topOverride) {
        int depth = 0;
        int above = AIR;
        for (int y = MAX_Y; y >= MIN_Y; y--) {
            int i = y - MIN_Y;
            int m = out[i];
            if (m == SOLID) {
                boolean wet = above == WATER || above == LAVA || above == ICE;
                int mat;
                if (style == 4) {
                    // tiers are striped in bands; the very top of a tier uses SURFACE
                    mat = depth == 0 && !wet ? SURFACE : strataBand(x, y, z);
                } else if (depth == 0) {
                    mat = wet ? SUBSURFACE : (topOverride >= 0 ? topOverride : SURFACE);
                } else if (depth <= 3) {
                    mat = topOverride >= 0 && depth == 1 && !wet ? topOverride : SUBSURFACE;
                } else {
                    mat = interior(x, y, z);
                }
                out[i] = mat;
                depth++;
            } else {
                depth = 0;
            }
            above = out[i];
        }
    }

    private int strataBand(int x, int y, int z) {
        double warp = 3.5 * vn2(x * 0.03, z * 0.03, 901) + 1.5 * vn2(x * 0.11, z * 0.11, 902);
        int band = (int) Math.floor((y + warp) / 3.0);
        return STRATA_BASE + Math.floorMod(band * 5 + 3, STRATA_COUNT);
    }

    private int interior(int x, int y, int z) {
        // colorful veins of "random blocks" running through the stone
        double v = vn3(x * 0.075, y * 0.075, z * 0.075, 910);
        if (v > 0.72) return STRATA_BASE + Math.floorMod((int) Math.floor(vn3(x * 0.02, y * 0.02, z * 0.02, 911) * 40), STRATA_COUNT);
        if (rnd(x, y, z, 912) > 0.9992) return GLOW;
        return PRIMARY;
    }

    private void bedrock(int x, int z, int[] out) {
        out[0] = BEDROCK;
        if (rnd(x, 1, z, 920) < 0.5) out[1] = BEDROCK;
        if (rnd(x, 2, z, 921) < 0.25) out[2] = BEDROCK;
    }

    private void landingPad(int x, int z, int[] out) {
        int dx = x - PAD_X, dz = z - PAD_Z;
        int d2 = dx * dx + dz * dz;
        if (d2 > PAD_R * PAD_R) return;
        // Clear the shaft above the pad all the way to the build limit (for every style: through the Nether
        // roof, past floating shapes and islands). That makes the pad the HIGHEST block at spawn, so a
        // heightmap-based spawn / return portal always lands on it instead of on something overhead.
        int headTop = MAX_Y;
        for (int y = PAD_Y + 1; y <= headTop; y++) out[y - MIN_Y] = AIR;          // headroom for the portal
        out[PAD_Y - MIN_Y] = SURFACE;
        for (int y = PAD_Y - 1; y >= PAD_Y - 3; y--) out[y - MIN_Y] = SUBSURFACE;
        for (int y = PAD_Y - 4; y >= PAD_Y - 12; y--) {
            int i = y - MIN_Y;
            if (out[i] == AIR || out[i] == WATER || out[i] == LAVA) out[i] = PRIMARY;
        }
    }

    // ========================================================================= ground / cache

    /** Per-thread, per-chunk cache of ground heights; purely an optimisation. */
    private static final class Ctx {
        ChaosTerrain owner;
        long chunk = Long.MIN_VALUE;
        final java.util.HashMap<Long, Integer> ground = new java.util.HashMap<>();
        final int[] tmp = new int[HEIGHT];
    }

    private static final ThreadLocal<Ctx> CTX = ThreadLocal.withInitial(Ctx::new);
    private static final int NO_GROUND = Integer.MIN_VALUE;

    private Ctx ctx(int x, int z) {
        Ctx c = CTX.get();
        long key = ((long) Math.floorDiv(x, 16) << 32) ^ (Math.floorDiv(z, 16) & 0xffffffffL);
        if (c.owner != this || c.chunk != key) {
            c.owner = this;
            c.chunk = key;
            c.ground.clear();
        }
        return c;
    }

    /** Walkable ground at (x, z): the top solid block with no fluid over it, else NO_GROUND. */
    private int ground(Ctx c, int x, int z) {
        long k = ((long) x << 32) ^ (z & 0xffffffffL);
        Integer cached = c.ground.get(k);
        if (cached != null) return cached;
        int[] t = c.tmp;
        Arrays.fill(t, AIR);
        terrain(x, z, t, new int[]{-1});
        int g = NO_GROUND;
        for (int i = HEIGHT - 1; i >= 0; i--) {
            int m = t[i];
            if (m == AIR) continue;
            g = (m == WATER || m == LAVA || m == ICE) ? NO_GROUND : MIN_Y + i;
            break;
        }
        c.ground.put(k, g);
        return g;
    }

    /** Highest non-air, non-fluid cell of a finished column, or NO_GROUND. */
    private static int topSolid(int[] out) {
        for (int i = HEIGHT - 1; i >= 0; i--) {
            int m = out[i];
            if (m != AIR && m != WATER && m != LAVA) return MIN_Y + i;
        }
        return NO_GROUND;
    }

    // =================================================================================== lakes

    private static final int LAKE_CELL = 48;

    /** If a lake covers (x, z): {centerX, centerZ, radius*100, fluidKind, groundY}; else null. */
    private int[] lakeFor(Ctx c, int x, int z) {
        long gx = Math.floorDiv(x, LAKE_CELL), gz = Math.floorDiv(z, LAKE_CELL);
        for (long cz = gz - 1; cz <= gz + 1; cz++) {
            for (long cx = gx - 1; cx <= gx + 1; cx++) {
                if (rnd(cx, 70, cz, 970) > 0.26) continue;
                int lx = (int) (cx * LAKE_CELL + 8 + rnd(cx, 71, cz, 971) * (LAKE_CELL - 16));
                int lz = (int) (cz * LAKE_CELL + 8 + rnd(cx, 72, cz, 972) * (LAKE_CELL - 16));
                double r = 5 + 7 * rnd(cx, 73, cz, 973);
                if (Math.hypot(x - lx, z - lz) > r) continue;
                if (Math.hypot(lx - PAD_X, lz - PAD_Z) < PAD_R + r + 6) continue;
                int gy = ground(c, lx, lz);
                if (gy == NO_GROUND || gy < MIN_Y + 12 || gy > 230) continue;
                int roll = (int) (rnd(cx, 74, cz, 974) * 100);
                int kind = roll < 55 ? WATER : roll < 78 ? LAVA : ICE;     // ICE = water with a frozen top
                return new int[]{lx, lz, (int) (r * 100), kind, gy};
            }
        }
        return null;
    }

    private void lakes(int x, int z, int[] out, Ctx c) {
        int[] lake = lakeFor(c, x, z);
        if (lake == null) return;
        int ty = topSolid(out);
        int gy = lake[4];
        if (ty == NO_GROUND || ty < gy - 3 || ty > gy + 3) return;       // column far from the lake plane
        double r = lake[2] / 100.0;
        double d = Math.hypot(x - lake[0], z - lake[1]) / r;
        int level = gy - 1;
        int depth = 1 + (int) Math.round(3 * (1 - d * d));
        int bottom = Math.max(level - depth + 1, MIN_Y + 6);
        int fluidMat = lake[3] == LAVA ? LAVA : WATER;
        for (int y = bottom; y <= ty; y++) out[y - MIN_Y] = y <= level ? fluidMat : AIR;
        if (lake[3] == ICE && level >= MIN_Y && level <= MAX_Y) out[level - MIN_Y] = ICE;
    }

    // ============================================================================== sky shapes

    private static final int SHAPE_CELL = 112;

    /** Giant floating spheres, cubes and rings of random blocks (20w14&infin;'s "shapes in the sky"). */
    private void skyShapes(int x, int z, int[] out) {
        long gx = Math.floorDiv(x, SHAPE_CELL), gz = Math.floorDiv(z, SHAPE_CELL);
        for (long cz = gz - 1; cz <= gz + 1; cz++) {
            for (long cx = gx - 1; cx <= gx + 1; cx++) {
                if (rnd(cx, 80, cz, 980) > 0.20) continue;
                double px = cx * SHAPE_CELL + 20 + rnd(cx, 81, cz, 981) * (SHAPE_CELL - 40);
                double pz = cz * SHAPE_CELL + 20 + rnd(cx, 82, cz, 982) * (SHAPE_CELL - 40);
                int cy = 120 + (int) (rnd(cx, 83, cz, 983) * 110);
                int kind = (int) (rnd(cx, 84, cz, 984) * 3);
                int size = 6 + (int) (rnd(cx, 85, cz, 985) * 16);
                int mat = rnd(cx, 86, cz, 986) < 0.18 ? GLOW
                        : STRATA_BASE + (int) (rnd(cx, 87, cz, 987) * STRATA_COUNT);
                double dx = x - px, dz = z - pz;
                int y0, y1;
                if (kind == 0) {                                   // sphere
                    double q = (double) size * size - dx * dx - dz * dz;
                    if (q < 0) continue;
                    double dy = Math.sqrt(q);
                    y0 = (int) Math.ceil(cy - dy);
                    y1 = (int) Math.floor(cy + dy);
                } else if (kind == 1) {                            // cube
                    int half = size * 3 / 4 + 3;
                    if (Math.abs(dx) > half || Math.abs(dz) > half) continue;
                    y0 = cy - half;
                    y1 = cy + half;
                } else {                                           // ring (torus lying flat)
                    double big = size + 4, small = 2 + size / 6.0;
                    double q = Math.hypot(dx, dz) - big;
                    if (Math.abs(q) > small) continue;
                    double dy = Math.sqrt(small * small - q * q);
                    y0 = (int) Math.ceil(cy - dy);
                    y1 = (int) Math.floor(cy + dy);
                }
                for (int y = Math.max(y0, MIN_Y); y <= Math.min(y1, MAX_Y); y++) put(out, y, mat);
            }
        }
    }

    // ============================================================================== structures

    private static final int STRUCT_CELL = 80;

    private double structureChance() { return style == 9 ? 0.12 : style == 8 ? 0.22 : 0.30; }

    /** Seeded ruins, bridges and sky fortresses built from each dimension's random palette. */
    private void structures(int x, int z, int[] out, Ctx c) {
        long gx = Math.floorDiv(x, STRUCT_CELL), gz = Math.floorDiv(z, STRUCT_CELL);
        for (long cz = gz - 1; cz <= gz + 1; cz++) {
            for (long cx = gx - 1; cx <= gx + 1; cx++) {
                if (rnd(cx, 90, cz, 990) > structureChance()) continue;
                int sx = (int) (cx * STRUCT_CELL + 16 + rnd(cx, 91, cz, 991) * (STRUCT_CELL - 32));
                int sz = (int) (cz * STRUCT_CELL + 16 + rnd(cx, 92, cz, 992) * (STRUCT_CELL - 32));
                int dx = x - sx, dz = z - sz;
                if (Math.abs(dx) > 18 || Math.abs(dz) > 18) continue;
                if (Math.hypot(sx - PAD_X, sz - PAD_Z) < PAD_R + 24) continue;
                if (lakeFor(c, sx, sz) != null) continue;
                int gy = ground(c, sx, sz);
                if (gy == NO_GROUND || gy < MIN_Y + 12 || gy > 220) continue;
                buildStructure(cx, cz, gy, dx, dz, x, z, out);
            }
        }
    }

    private void buildStructure(long cx, long cz, int gy, int dx, int dz, int x, int z, int[] out) {
        int kind = (int) (rnd(cx, 93, cz, 993) * 8);
        int wall = STRATA_BASE + (int) (rnd(cx, 94, cz, 994) * STRATA_COUNT);
        int floor = STRATA_BASE + (int) (rnd(cx, 95, cz, 995) * STRATA_COUNT);
        double r = rnd(cx, 96, cz, 996), r2 = rnd(cx, 97, cz, 997);
        switch (kind) {
            case 0 -> {                                            // TOWER (round or square, windows, floors, ruined top)
                int rad = 3 + (int) (r * 3);
                int height = 14 + (int) (r2 * 32);
                boolean round = rnd(cx, 98, cz, 998) < 0.5;
                double dist = round ? Math.hypot(dx, dz) : Math.max(Math.abs(dx), Math.abs(dz));
                boolean isWall = round ? dist <= rad + 0.5 && dist > rad - 1.0 : Math.round(dist) == rad;
                boolean inside = round ? dist <= rad - 1.0 : dist < rad;
                int hc = height - (int) (rnd(x, 3, z, 999) * 5);
                if (isWall) {
                    for (int k = 1; k <= hc; k++) {
                        boolean window = (k % 6 == 3 || k % 6 == 4) && (dx == 0 || dz == 0);
                        if (!window) put(out, gy + k, wall);
                    }
                } else if (inside) {
                    for (int k = 8; k <= hc; k += 8) put(out, gy + k, floor);
                }
            }
            case 1 -> {                                            // PYRAMID (stepped)
                int half = 6 + (int) (r * 9);
                int m = Math.max(Math.abs(dx), Math.abs(dz));
                if (m <= half) {
                    int layers = half - m + 1;
                    for (int k = 1; k <= layers; k++) put(out, gy + k, k % 2 == 0 ? wall : floor);
                    if (m == 0) put(out, gy + layers + 1, GLOW);
                }
            }
            case 2 -> {                                            // ARCH
                boolean alongX = rnd(cx, 98, cz, 998) < 0.5;
                int u = alongX ? dx : dz, v = alongX ? dz : dx;
                int span = 8 + 2 * (int) (r * 5);
                int height = 10 + (int) (r2 * 12);
                if (Math.abs(v) <= 1) {
                    int hc = height - (int) (rnd(x, 4, z, 999) * 3);
                    if (Math.abs(Math.abs(u) - span / 2) <= 1) {
                        for (int k = 1; k <= hc; k++) put(out, gy + k, wall);
                    }
                    if (Math.abs(u) <= span / 2 + 1) {
                        put(out, gy + height + 1, floor);
                        put(out, gy + height + 2, wall);
                    }
                }
            }
            case 3 -> {                                           // HENGE (ring of pillars + altar)
                int ring = 8 + (int) (r * 7);
                int count = 8 + (int) (r2 * 5);
                for (int j = 0; j < count; j++) {
                    double a = j * Math.PI * 2 / count;
                    double pxx = Math.cos(a) * ring, pzz = Math.sin(a) * ring;
                    if (Math.hypot(dx - pxx, dz - pzz) <= 1.2) {
                        int hp = 5 + (int) (rnd(cx, 100 + j, cz, 1000) * 8);
                        for (int k = 1; k <= hp; k++) put(out, gy + k, wall);
                        if (j % 2 == 0) put(out, gy + hp + 1, GLOW);
                    }
                }
                if (Math.hypot(dx, dz) <= 1.5) {
                    put(out, gy + 1, floor);
                    put(out, gy + 2, floor);
                    put(out, gy + 3, GLOW);
                }
            }
            case 4 -> {                                           // ARCHING BRIDGE with raised rails
                boolean alongX = rnd(cx, 98, cz, 998) < 0.5;
                int u = alongX ? dx : dz, v = alongX ? dz : dx;
                int span = 12 + (int) (r * 10);
                if (Math.abs(u) <= span && Math.abs(v) <= 2) {
                    double t = u / (double) span;
                    int deckY = gy + 5 + (int) Math.round(9 * (1 - t * t));
                    put(out, deckY, floor);
                    if (Math.abs(v) == 2) {
                        put(out, deckY + 1, wall);
                        if (Math.abs(u) > span - 3) {
                            for (int k = 1; k < deckY - gy; k++) put(out, gy + k, wall);
                        }
                    }
                    if (Math.abs(u) % 6 == 0 && Math.abs(v) <= 1) put(out, deckY + 2, GLOW);
                }
            }
            case 5 -> {                                           // RUINED SKY CITADEL
                int base = Math.min(gy + 30 + (int) (r2 * 14), MAX_Y - 10);
                int edge = Math.max(Math.abs(dx), Math.abs(dz));
                if (edge <= 10) {
                    for (int k = 0; k <= 8; k++) {
                        if (edge >= 8 || k == 0 || k == 8) put(out, base + k, floor);
                        else if ((Math.abs(dx) == 8 || Math.abs(dz) == 8)
                                && !(Math.abs(dx) == 8 && Math.abs(dz) == 8 && k < 5)) {
                            if ((k + dx + dz) % 5 != 2) put(out, base + k, wall);
                        }
                    }
                    if (edge == 8 && Math.abs(dx) == Math.abs(dz)) {
                        for (int k = 1; k <= 5; k++) put(out, base + 8 + k, wall);
                        put(out, base + 14, GLOW);
                    }
                    if (edge <= 2 && Math.abs(dx) + Math.abs(dz) == 2) put(out, base + 9, GLOW);
                }
                if (Math.abs(dx) == 10 && Math.abs(dz) == 10) {
                    for (int y = gy + 1; y < base; y++) put(out, y, wall);
                }
            }
            case 6 -> {                                           // FLOATING, BROKEN RING
                int base = Math.min(gy + 20 + (int) (r2 * 12), MAX_Y - 12);
                double distance = Math.hypot(dx, dz);
                int radius = 12 + (int) (r * 7);
                double angle = Math.atan2(dz, dx);
                int rise = (int) Math.round(5 * Math.sin(angle * 3 + r2 * Math.PI));
                if (Math.abs(distance - radius) <= 1.4) {
                    put(out, base + rise, wall);
                    if (rnd(x, 6, z, 1001) > 0.28) put(out, base + rise + 1, floor);
                    if ((dx + dz) % 7 == 0) put(out, base + rise + 2, GLOW);
                }
            }
            default -> {                                           // MULTI-LEVEL ZIGGURAT
                int half = 13 + (int) (r * 6);
                int distance = Math.max(Math.abs(dx), Math.abs(dz));
                if (distance <= half) {
                    int tier = Math.max(0, half - distance);
                    int y = gy + 2 + tier * 2;
                    put(out, y, (tier & 1) == 0 ? wall : floor);
                    if (tier > 2 && (dx == 0 || dz == 0)) put(out, y + 1, GLOW);
                    if (distance == 0) {
                        for (int k = 1; k <= 5; k++) put(out, y + k, wall);
                        put(out, y + 6, GLOW);
                    }
                }
            }
        }
    }

    // ============================================================================ new families

    private int netherCeil(int x, int z) { return 118 + (int) Math.floor(10 * fbm2(x * 0.012, z * 0.012, 3, 1101)); }

    /** NETHER family: a bedrock-roofed cavern with a lava sea, pillars, stalactites and stalagmites. */
    private void nether(int x, int z, int[] out) {
        int floor = (int) Math.floor(46 + 26 * vs * fbm2(x * 0.009 * hs, z * 0.009 * hs, 4, 1102));
        int ceil = netherCeil(x, z);
        solidTo(out, floor);
        for (int y = ceil; y <= Math.min(ceil + 12, MAX_Y); y++) out[y - MIN_Y] = SOLID;       // the roof mass
        for (int y = Math.max(floor + 6, ceil - 34); y < ceil; y++) {                          // stalactites
            double d = fbm3(x * 0.06, y * 0.09, z * 0.06, 2, 1103) - (ceil - y) / 34.0 * 0.9;
            if (d > 0.18) out[y - MIN_Y] = SOLID;
        }
        for (int y = floor + 1; y <= floor + 26; y++) {                                        // stalagmites
            double d = fbm3(x * 0.06, y * 0.09, z * 0.06, 2, 1104) - (y - floor) / 26.0 * 0.9;
            if (d > 0.22) out[y - MIN_Y] = SOLID;
        }
        if (vn2(x * 0.032, z * 0.032, 1105) > 0.80) {                                          // floor-to-roof pillars
            for (int y = floor + 1; y < ceil; y++) out[y - MIN_Y] = SOLID;
        }
        fluid(out, MIN_Y, 32 + lavaLevel / 4, LAVA);                                          // lava sea
        int bed = 2 + (int) (rnd(x, 5, z, 1106) * 3);                                          // ragged bedrock roof
        for (int y = ceil + 12; y > ceil + 12 - bed && y >= MIN_Y; y--) out[y - MIN_Y] = BEDROCK;
    }

    private void solidRange(int[] out, int y0, int y1) {
        for (int y = Math.max(y0, MIN_Y); y <= Math.min(y1, MAX_Y); y++) out[y - MIN_Y] = SOLID;
    }

    /** END family: a big central island with a domed underside, plus drifting islands over the void. */
    private void endIslands(int x, int z, int[] out) {
        double dx = x - PAD_X, dz = z - PAD_Z;
        double dist = Math.hypot(dx, dz);
        double r0 = 70 * hs + 18;
        double edge = r0 * (1 + 0.28 * fbm2(x * 0.02, z * 0.02, 3, 1201));
        if (dist < edge) {
            double t = 1 - dist / edge;
            int thick = (int) (52 * Math.pow(t, 0.55)) + 2;
            int top = 62 + (int) Math.round(3 * fbm2(x * 0.05, z * 0.05, 2, 1202));
            solidRange(out, top - thick, top);
        }
        double n = fbm2(x * 0.011 * hs + 4.2, z * 0.011 * hs - 9.1, 3, 1203);
        if (dist > r0 * 1.35 && n > 0.22) {
            double k = clamp((n - 0.22) / 0.4, 0, 1);
            int top = 48 + (int) (36 * vn2(x * 0.02, z * 0.02, 1204)) + (int) (8 * vn2(x * 0.2, z * 0.2, 1205));
            int thick = 4 + (int) (44 * Math.pow(k, 0.7));
            solidRange(out, top - thick, top);
        }
    }

    /** The End's tall pillars, drawn after shading so they keep their own banded blocks. */
    private void endPillars(int x, int z, int[] out) {
        for (int i = 0; i < pillars.length; i++) {
            int[] p = pillars[i];
            if (Math.hypot(x - p[0], z - p[1]) > p[2] + 0.5) continue;
            int topY = 62 + p[3];
            for (int y = 44; y <= topY; y++) {
                int mat = y >= topY - 1 ? GLOW : STRATA_BASE + Math.floorMod(y / 3 + i, STRATA_COUNT);
                if (y > 62 || out[y - MIN_Y] == AIR) out[y - MIN_Y] = mat;
            }
        }
    }

    /** LAYERS family: a superflat-style world made of a random stack of materials. */
    private void layers(int x, int z, int[] out) {
        int bump = layerHills ? (int) Math.round(5 * fbm2(x * 0.02, z * 0.02, 3, 1301)) : 0;
        int prev = MIN_Y;
        for (int i = 0; i < layerMat.length; i++) {
            int top = layerTop[i] + (i == layerMat.length - 1 ? bump : i == layerMat.length - 2 ? bump / 2 : 0);
            for (int y = Math.max(prev + 1, MIN_Y); y <= Math.min(top, MAX_Y); y++) out[y - MIN_Y] = layerMat[i];
            prev = Math.max(prev, top);
        }
    }

    // =================================================================================== flora

    private static final int FLORA_CELL = 7;

    private double floraDensity() { return style == 9 ? 0.10 : style == 8 ? 0.18 : style == 10 ? 0.28 : 0.34; }

    private int floraMat(int variant) { return FLORA_BASE + Math.floorMod(variant, FLORA_COUNT); }

    private void flora(int x, int z, int[] out, Ctx c) {
        long gx = Math.floorDiv(x, FLORA_CELL), gz = Math.floorDiv(z, FLORA_CELL);
        for (long cz = gz - 1; cz <= gz + 1; cz++) {
            for (long cx = gx - 1; cx <= gx + 1; cx++) {
                if (rnd(cx, 50, cz, 950) > floraDensity()) continue;
                int fx = (int) (cx * FLORA_CELL + (int) (rnd(cx, 51, cz, 951) * FLORA_CELL));
                int fz = (int) (cz * FLORA_CELL + (int) (rnd(cx, 52, cz, 952) * FLORA_CELL));
                int dx = x - fx, dz = z - fz;
                if (Math.abs(dx) > 4 || Math.abs(dz) > 4) continue;
                if (Math.hypot(fx - PAD_X, fz - PAD_Z) < PAD_R + 4) continue;
                if (lakeFor(c, fx, fz) != null) continue;
                int gy = ground(c, fx, fz);
                if (gy == NO_GROUND || gy < MIN_Y + 12 || gy > 230) continue;
                growFlora(cx, cz, gy, dx, dz, out);
            }
        }
    }

    private void put(int[] out, int y, int mat) {
        if (y < MIN_Y || y > MAX_Y) return;
        if (out[y - MIN_Y] == AIR) out[y - MIN_Y] = mat;
    }

    private void growFlora(long cx, long cz, int gy, int dx, int dz, int[] out) {
        int kind = (int) (rnd(cx, 60, cz, 960) * 5);
        int v = (int) (rnd(cx, 61, cz, 961) * 1000);
        double r = rnd(cx, 62, cz, 962);
        switch (kind) {
            case 0 -> { // POLE: a tall striped pillar
                if (dx != 0 || dz != 0) return;
                int hgt = 6 + (int) (r * 18);
                for (int k = 1; k <= hgt; k++) put(out, gy + k, floraMat(v + k / 2));
            }
            case 1 -> { // BLOB TREE
                int trunk = 4 + (int) (r * 6), rad = 2 + (v % 2);
                if (dx == 0 && dz == 0) for (int k = 1; k <= trunk; k++) put(out, gy + k, floraMat(v));
                int cy = gy + trunk + 1;
                for (int y = cy - rad; y <= cy + rad; y++) {
                    double d = dx * dx + dz * dz + (y - cy) * (y - cy) * 1.5;
                    if (d <= rad * rad + 0.5) put(out, y, floraMat(v + 1));
                }
            }
            case 2 -> { // MUSHROOM
                int stem = 3 + (int) (r * 6), rad = 3;
                if (dx == 0 && dz == 0) for (int k = 1; k <= stem; k++) put(out, gy + k, floraMat(v + 2));
                int d2 = dx * dx + dz * dz;
                if (d2 <= rad * rad) put(out, gy + stem + 1, floraMat(v + 3));
                if (d2 <= (rad - 1) * (rad - 1) + 1 && d2 >= 1) put(out, gy + stem, floraMat(v + 3));
            }
            case 3 -> { // CRYSTAL SPIKE, glowing at the core
                int hgt = 4 + (int) (r * 8);
                for (int k = 1; k <= hgt; k++) {
                    double rr = 2.4 * (1.0 - (double) k / hgt);
                    if (dx * dx + dz * dz <= rr * rr) {
                        put(out, gy + k, dx == 0 && dz == 0 && k % 3 == 0 ? GLOW : floraMat(v + 3));
                    }
                }
            }
            default -> { // BOULDER, half sunk into the ground
                int rad = 2 + (v % 3);
                for (int y = gy - 1; y <= gy + rad; y++) {
                    double d = dx * dx + dz * dz + (y - gy) * (y - gy) * 1.2;
                    if (d <= rad * rad) put(out, y, PRIMARY);
                }
            }
        }
    }
}
