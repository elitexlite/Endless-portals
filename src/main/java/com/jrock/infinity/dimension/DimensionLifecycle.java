package com.jrock.infinity.dimension;

import com.jrock.infinity.EndlessPortals;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Decides when a procedural dimension must NOT be deleted for being barely used. A dimension becomes
 * permanent as soon as any of these happens inside it:
 * <ul>
 *   <li>a player places a block (or empties a bucket),</li>
 *   <li>a player dies there (so the dropped items are never lost, picked up or not),</li>
 *   <li>item entities are still lying around when it is about to be retired.</li>
 * </ul>
 * Mining 20 blocks keeps working as before.
 */
public final class DimensionLifecycle {

    private DimensionLifecycle() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClientSide() && world instanceof ServerLevel level) {
                ItemStack held = player.getItemInHand(hand);
                if (held.getItem() instanceof BlockItem || held.getItem() instanceof BucketItem) protect(level);
            }
            return InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer && entity.level() instanceof ServerLevel level) protect(level);
        });
    }

    /** Makes the dimension of {@code level} permanent (no-op outside procedural dimensions). */
    public static void protect(ServerLevel level) {
        Identifier id = level.dimension().identifier();
        if (!id.getNamespace().equals(EndlessPortals.MOD_ID) || !isProceduralId(id.getPath())) return;
        level.getServer().getDataStorage().computeIfAbsent(DimensionUsageData.TYPE).protect(id.getPath());
    }

    public static boolean hasLooseItems(ServerLevel level) {
        return !level.getEntities(EntityTypeTest.forClass(ItemEntity.class), item -> true).isEmpty();
    }

    public static boolean isProceduralId(String id) {
        if (id.length() != 32) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }
}
