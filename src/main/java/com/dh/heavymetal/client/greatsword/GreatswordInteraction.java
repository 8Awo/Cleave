package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordTargeting;
import com.dh.heavymetal.network.PickupRequestPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class GreatswordInteraction {
    private static ItemEntity target;

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Pre event) {
        target = findTarget();
    }

    @SubscribeEvent
    public static void onUseItem(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem())
            return;

        ItemEntity entity = findTarget();
        if (entity == null)
            return;

        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.getHand() == InteractionHand.MAIN_HAND)
            PacketDistributor.sendToServer(new PickupRequestPayload(entity.getId()));
    }

    public static ItemEntity findTarget() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null || minecraft.getOverlay() != null)
            return null;
        if (!minecraft.options.getCameraType().isFirstPerson())
            return null;

        return GreatswordTargeting.findTarget(minecraft.player);
    }

    public static boolean isTargeted(ItemEntity entity) {
        return target == entity && entity.isAlive();
    }
}