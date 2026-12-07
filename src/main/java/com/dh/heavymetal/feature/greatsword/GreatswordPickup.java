package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class GreatswordPickup {
    private record Context(Player player, ItemEntity entity) {}

    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();

    public static void requestPickup(ServerPlayer player, int entityId) {
        ItemEntity target = GreatswordTargeting.findTarget(player);
        if (target == null || target.getId() != entityId)
            return;

        pickup(player, target);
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

    public static boolean addToInventory(Inventory inventory, ItemEntity entity, ItemStack stack) {
        if (isManualPickup(inventory.player, entity) && stack.is(ModItems.GREATSWORD.get())) {
            int selected = inventory.selected;
            if (Inventory.isHotbarSlot(selected) && inventory.getItem(selected).isEmpty())
                return inventory.add(selected, stack);
        }

        return inventory.add(stack);
    }

    public static boolean isManualPickup(Player player, ItemEntity entity) {
        Context context = CONTEXT.get();
        return context != null && context.player() == player && context.entity() == entity;
    }
}