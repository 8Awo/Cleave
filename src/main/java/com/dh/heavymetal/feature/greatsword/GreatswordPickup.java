package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

public final class GreatswordPickup {
    private record Context(Player player, ItemEntity entity) {}

    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();

    public static boolean isManualPickup(Player player, ItemEntity entity) {
        Context context = CONTEXT.get();
        return context != null && context.player() == player && context.entity() == entity;
    }

    public static void pickup(ServerPlayer player, ItemEntity entity) {
        if (!entity.isAlive() || !entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        Context previous = CONTEXT.get();
        CONTEXT.set(new Context(player, entity));
        try {
            entity.playerTouch(player);
        } finally {
            if (previous == null)
                CONTEXT.remove();
            else
                CONTEXT.set(previous);
        }
    }

    public static void requestPickup(ServerPlayer player, int entityId) {
        ItemEntity target = GreatswordTargeting.findTarget(player);
        if (target == null || target.getId() != entityId)
            return;

        pickup(player, target);
    }
}