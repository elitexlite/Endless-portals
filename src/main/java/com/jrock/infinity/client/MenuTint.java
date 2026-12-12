package com.jrock.infinity.client;

import com.jrock.infinity.EndlessPortals;
import com.jrock.infinity.worldgen.ChaosTerrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Some procedural dimensions (about 45%) wash every menu (inventory, chests, pause screen ...) in a colour that
 * is a pure function of the dimension, so it is the same for every player. Purely cosmetic and client-side.
 */
@Environment(EnvType.CLIENT)
public final class MenuTint {

    private static final int ALPHA = 0x38;

    private MenuTint() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                    int rgb = tintFor(Minecraft.getInstance());
                    if (rgb >= 0) graphics.fill(0, 0, s.width, s.height, (ALPHA << 24) | rgb);
                }));
    }

    /** -1 when the current dimension does not tint menus, otherwise an RGB colour. */
    private static int tintFor(Minecraft mc) {
        if (mc.level == null) return -1;
        Identifier dimension = mc.level.dimension().identifier();
        String path = dimension.getPath();
        if (!dimension.getNamespace().equals(EndlessPortals.MOD_ID) || path.length() != 32) return -1;
        long seed;
        try {
            seed = Long.parseUnsignedLong(path.substring(0, 16), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
        long h = ChaosTerrain.mix(seed ^ 0x4D454E55L);
        if (Math.floorMod(h >>> 12, 100L) >= 45) return -1;
        float hue = (float) ((h >>> 20 & 0xFFFF) / 65536.0);
        return Mth.hsvToRgb(hue, 0.6f, 1.0f) & 0xFFFFFF;
    }
}
