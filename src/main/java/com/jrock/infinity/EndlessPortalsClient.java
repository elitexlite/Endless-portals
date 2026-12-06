package com.jrock.infinity;

import com.jrock.infinity.block.EndlessPortalBlock;
import com.jrock.infinity.block.ModBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;

import java.util.List;

/**
 * Client-side initialiser.
 *
 * <p>The portal uses Minecraft's animated Nether Portal texture with a cycling RGB tint.
 */
@Environment(EnvType.CLIENT)
public class EndlessPortalsClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        BlockColorRegistry.register(
                List.of(state -> rainbowColor(state.getValue(EndlessPortalBlock.COLOR))),
                ModBlocks.ENDLESS_PORTAL
        );
    }

    private static int rainbowColor(int index) {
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
