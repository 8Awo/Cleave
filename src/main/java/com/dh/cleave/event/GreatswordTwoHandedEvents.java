package com.dh.cleave.event;

import com.dh.cleave.Cleave;
import com.dh.cleave.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = Cleave.MOD_ID)
public final class GreatswordTwoHandedEvents {
    private static boolean blocksOffhand(PlayerInteractEvent event) {
        return event.getHand() == InteractionHand.OFF_HAND && GreatswordTwoHanded.isHoldingMainHand(event.getEntity());
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!blocksOffhand(event))
            return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!blocksOffhand(event))
            return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
    }
}