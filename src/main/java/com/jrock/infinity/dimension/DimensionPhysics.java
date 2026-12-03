package com.jrock.infinity.dimension;

import com.jrock.infinity.EndlessPortals;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Applies each procedural dimension's {@link DimensionProfile} (gravity and jump strength) to the players
 * inside it, and takes it off again when they leave.
 *
 * <p>Implemented as a light poll every half second instead of dimension-change events, so it is correct
 * however a player arrives (portal, respawn, login, command). The modifiers are transient, so nothing is
 * ever saved into a player file, and they cannot outlive the mod.
 */
public final class DimensionPhysics {

    private static final Identifier GRAVITY_MODIFIER =
            Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, "dimension_gravity");
    private static final Identifier JUMP_MODIFIER =
            Identifier.fromNamespaceAndPath(EndlessPortals.MOD_ID, "dimension_jump");

    private static boolean disabled;

    private DimensionPhysics() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (disabled || server.getTickCount() % 10 != 0) return;
            try {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) apply(player);
            } catch (RuntimeException | LinkageError e) {
                // Physics are decoration: if anything about the attribute API is off, switch them off
                // instead of taking the server down, and say so once.
                disabled = true;
                EndlessPortals.LOGGER.error("Dimension physics disabled after an error", e);
            }
        });
    }

    private static void apply(ServerPlayer player) {
        Identifier dimension = player.level().dimension().identifier();
        DimensionProfile profile = dimension.getNamespace().equals(EndlessPortals.MOD_ID)
                ? DimensionProfile.forPath(dimension.getPath()) : null;
        double gravity = profile == null ? 1.0 : profile.gravity;
        double jump = profile == null ? 1.0 : profile.jump;
        setMultiplier(player.getAttribute(Attributes.GRAVITY), GRAVITY_MODIFIER, gravity);
        setMultiplier(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP_MODIFIER, jump);
    }

    /** Makes {@code instance}'s value {@code multiplier} times its base (1.0 removes the modifier). */
    private static void setMultiplier(AttributeInstance instance, Identifier id, double multiplier) {
        if (instance == null) return;
        AttributeModifier current = instance.getModifier(id);
        if (Math.abs(multiplier - 1.0) < 1e-6) {
            if (current != null) instance.removeModifier(id);
            return;
        }
        double amount = multiplier - 1.0;
        if (current != null && Math.abs(current.amount() - amount) < 1e-9) return;   // already correct
        instance.addOrUpdateTransientModifier(
                new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
