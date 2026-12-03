package com.dh.heavymetal.feature.greatsword;

import net.minecraft.world.item.*;

public class GreatswordItem extends SwordItem {
    public GreatswordItem(Tier tier, Item.Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return repairCandidate.is(Items.BREEZE_ROD);
    }
}
