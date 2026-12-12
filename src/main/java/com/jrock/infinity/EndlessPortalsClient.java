package com.jrock.infinity;

import com.jrock.infinity.block.EndlessPortalBlock;
import com.jrock.infinity.block.ModBlocks;
import com.jrock.infinity.block.PortalColors;
import com.jrock.infinity.client.MenuTint;
import com.jrock.infinity.client.PortalOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;

import java.util.List;

/**
 * Client-side initialiser.
 *
 * <p>The portal uses Minecraft's animated Nether Portal texture, tinted per portal: ordinary portals get one
 * of 16 solid colours, special portals keep the rainbow hues. The portal travel overlay is tinted to match,
 * and some dimensions also tint menus (see {@link MenuTint}).
 */
@Environment(EnvType.CLIENT)
public class EndlessPortalsClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        BlockColorRegistry.register(
                List.of(state -> PortalColors.rgb(state.getValue(EndlessPortalBlock.COLOR))),
                ModBlocks.ENDLESS_PORTAL
        );
        PortalOverlay.register();
        MenuTint.register();
    }
}
