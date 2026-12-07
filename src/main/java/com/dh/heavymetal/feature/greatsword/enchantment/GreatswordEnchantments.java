package com.dh.heavymetal.feature.greatsword.enchantment;

import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public final class GreatswordEnchantments {
    public static int getWindBurstLevel(Player player) {
        if (!GreatswordTwoHanded.isHoldingMainHand(player))
            return 0;

        Holder<Enchantment> enchantment = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.WIND_BURST);
        return EnchantmentHelper.getItemEnchantmentLevel(enchantment, player.getMainHandItem());
    }

    public static boolean hasAerialAttack(Player player) {
        return getWindBurstLevel(player) >= 1;
    }

    public static boolean hasPlungeAttack(Player player) {
        return getWindBurstLevel(player) >= 2;
    }

    public static boolean hasRisingAttack(Player player) {
        return getWindBurstLevel(player) >= 3;
    }
}