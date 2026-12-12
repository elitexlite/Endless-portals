package com.jrock.infinity.block;

/**
 * Portal tint colours (RGB).
 *
 * <ul>
 *   <li>Indices {@code 0..31}: the original 32-step rainbow, kept for <b>special</b> portals (named
 *       dimensions such as {@code library}, and return portals).</li>
 *   <li>Indices {@code 32..47}: <b>16 specific solid colours</b>, used by ordinary procedural dimensions.</li>
 * </ul>
 * No Minecraft imports, so both the server and the client can use it.
 */
public final class PortalColors {

    /** The 16 solid colours of normal (procedural) portals. */
    public static final int[] SOLID = {
            0xE53935, // red
            0xFB8C00, // orange
            0xFDD835, // yellow
            0x7CB342, // lime
            0x2E7D32, // green
            0x00BFA5, // teal
            0x00ACC1, // cyan
            0x1E88E5, // blue
            0x3949AB, // indigo
            0x8E24AA, // purple
            0xD81B60, // magenta
            0xF48FB1, // pink
            0xECEFF1, // white
            0x90A4AE, // silver
            0xFFB300, // gold
            0x6D4C41  // brown
    };

    public static final int SPECIAL_COLORS = 32;

    private PortalColors() {}

    public static int rgb(int index) {
        if (index >= SPECIAL_COLORS) return SOLID[Math.floorMod(index - SPECIAL_COLORS, SOLID.length)];
        return rainbow(index);
    }

    /** The old rainbow cycle: 32 evenly spaced hues. */
    private static int rainbow(int index) {
        float hue = index * (6.0f / 32.0f);
        int sector = (int) hue;
        int fraction = Math.round((hue - sector) * 255);
        int inverse = 255 - fraction;
        return switch (sector) {
            case 0 -> 0xFF0000 | fraction << 8;
            case 1 -> inverse << 16 | 0x00FF00;
            case 2 -> 0x00FF00 | fraction;
            case 3 -> inverse << 8 | 0x0000FF;
            case 4 -> fraction << 16 | 0x0000FF;
            default -> 0xFF0000 | inverse;
        };
    }
}
