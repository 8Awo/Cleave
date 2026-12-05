package com.dh.heavymetal.event;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordTwoHandedEvents {
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.OFF_HAND)
            return;
        if (!GreatswordTwoHanded.isHoldingMainHand(player))
            return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.OFF_HAND)
            return;
        if (!GreatswordTwoHanded.isHoldingMainHand(player))
            return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }
}