package com.dh.heavymetal.event;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordDropEvents {
    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        ItemEntity entity = event.getEntity();
        if (entity.level().isClientSide)
            return;
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        Vec3 forward = event.getPlayer().getLookAngle();
        Vec3 velocity = forward.scale(0.55).add(0.0, 0.12, 0.0);

        entity.setDeltaMovement(velocity);
        entity.hasImpulse = true;
    }

    @SubscribeEvent
    public static void onItemTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity entity))
            return;
        if (entity.level().isClientSide)
            return;
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;
        if (!entity.onGround() || entity.isInWater() || entity.isInLava())
            return;
        if (entity.getDeltaMovement().lengthSqr() < 0.000001)
            return;

        entity.setDeltaMovement(Vec3.ZERO);
        entity.hasImpulse = true;
        entity.hurtMarked = true;
    }
}