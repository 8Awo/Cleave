package com.dh.cleave.registry;

import com.dh.cleave.Cleave;
import com.dh.cleave.feature.greatsword.GreatswordItem;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Cleave.MOD_ID);

    private static final Tier GREATSWORD_TIER = new SimpleTier(
            Tiers.IRON.getIncorrectBlocksForDrops(),
            1200,
            Tiers.IRON.getSpeed(),
            Tiers.IRON.getAttackDamageBonus(),
            Tiers.IRON.getEnchantmentValue(),
            () -> Ingredient.of(Items.BREEZE_ROD)
    );
    public static final DeferredItem<GreatswordItem> GREATSWORD = ITEMS.register("greatsword", () ->
            new GreatswordItem(GREATSWORD_TIER, new Item.Properties().attributes(SwordItem.createAttributes(GREATSWORD_TIER, 7, -3.2F))));
}
