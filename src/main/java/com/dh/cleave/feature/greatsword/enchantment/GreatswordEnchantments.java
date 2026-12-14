package com.dh.cleave.feature.greatsword.enchantment;

import com.dh.cleave.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import net.minecraft.world.item.enchantment.Enchantments;

public final class GreatswordEnchantments {
    public static int getWindBurstLevel(Player player) {
        if (!GreatswordTwoHanded.isHoldingMainHand(player))
            return 0;

        Holder<Enchantment> enchantment = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.WIND_BURST);
        return player.getMainHandItem().getEnchantmentLevel(enchantment);
    }

    public static void applyFireAspect(ServerPlayer player, ItemStack weapon, LivingEntity target, DamageSource source) {
        Holder<Enchantment> enchantment = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FIRE_ASPECT);
        int level = weapon.getEnchantmentLevel(enchantment);
        if (level <= 0)
            return;

        EnchantedItemInUse context = new EnchantedItemInUse(weapon, EquipmentSlot.MAINHAND, player);
        enchantment.value().doPostAttack(player.serverLevel(), level, context, EnchantmentTarget.ATTACKER, target, source);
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