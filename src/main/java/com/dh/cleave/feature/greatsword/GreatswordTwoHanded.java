package com.dh.cleave.feature.greatsword;

import com.dh.cleave.registry.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class GreatswordTwoHanded {
    public static boolean isGreatsword(ItemStack stack) {
        return stack.is(ModItems.GREATSWORD.get());
    }

    public static boolean isHoldingMainHand(Player player) {
        return player != null && isGreatsword(player.getMainHandItem());
    }

    public static boolean isGuarding(Player player) {
        return player != null && player.isUsingItem() && isGreatsword(player.getUseItem());
    }

    public static boolean canUse(Player player) {
        return isHoldingMainHand(player) && player.getOffhandItem().isEmpty();
    }
}