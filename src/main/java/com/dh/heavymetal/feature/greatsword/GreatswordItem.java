package com.dh.heavymetal.feature.greatsword;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

public class GreatswordItem extends SwordItem {
    public GreatswordItem(Tier tier, Item.Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return repairCandidate.is(Items.BREEZE_ROD);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ability == ItemAbilities.SHIELD_BLOCK || super.canPerformAction(stack, ability);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (hand != InteractionHand.MAIN_HAND || !player.getOffhandItem().isEmpty())
            return InteractionResultHolder.fail(stack);

        if (player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);

        if (player instanceof ServerPlayer serverPlayer) {
            if (!GreatswordCombat.canStartGuard(serverPlayer))
                return InteractionResultHolder.fail(stack);

            player.startUsingItem(hand);
        }

        return InteractionResultHolder.consume(stack);
    }
}
