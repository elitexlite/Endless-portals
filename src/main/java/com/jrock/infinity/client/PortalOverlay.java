package com.jrock.infinity.client;

import com.jrock.infinity.EndlessPortals;
import com.jrock.infinity.block.EndlessPortalBlock;
import com.jrock.infinity.block.ModBlocks;
import com.jrock.infinity.block.PortalColors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The "loading" animation while you stand in an Endless Portal, in the portal's own colour.
 *
 * <p>Vanilla draws the swirling Nether Portal overlay (the portal block now asks for it, see
 * {@code EndlessPortalBlock#getLocalTransition}). On top of that this fades a full-screen wash in the portal's
 * colour, growing at the same pace as a Nether Portal (about 4 seconds) and fading out after you leave.
 */
@Environment(EnvType.CLIENT)
public final class PortalOverlay {

    private static final float RISE_PER_TICK = 0.0125f;   // 80 ticks to fill, like a Nether Portal
    private static final float FALL_PER_TICK = 0.05f;
    private static final float MAX_ALPHA = 0.62f;

    private static float intensity;
    private static float previous;
    private static int color = 0xFFFFFF;

    private PortalOverlay() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PortalOverlay::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, "portal_overlay"),
                PortalOverlay::extract);
    }

    private static void tick(Minecraft mc) {
        previous = intensity;
        boolean inside = false;
        if (mc.player != null && mc.level != null) {
            BlockPos feet = mc.player.blockPosition();
            BlockState state = mc.level.getBlockState(feet);
            if (!state.is(ModBlocks.ENDLESS_PORTAL)) state = mc.level.getBlockState(feet.above());
            if (state.is(ModBlocks.ENDLESS_PORTAL)) {
                inside = true;
                color = PortalColors.rgb(state.getValue(EndlessPortalBlock.COLOR));
            }
        }
        intensity = inside ? Math.min(1.0f, intensity + RISE_PER_TICK) : Math.max(0.0f, intensity - FALL_PER_TICK);
    }

    private static void extract(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
        float t = Mth.lerp(tracker.getGameTimeDeltaPartialTick(false), previous, intensity);
        if (t <= 0.0f) return;
        Minecraft mc = Minecraft.getInstance();
        int alpha = (int) (Mth.clamp(t, 0.0f, 1.0f) * MAX_ALPHA * 255.0f);
        graphics.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(),
                (alpha << 24) | (color & 0xFFFFFF));
    }
}
