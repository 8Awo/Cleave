package com.dh.heavymetal.event;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordLandingEffects;
import com.dh.heavymetal.feature.greatsword.GreatswordPickup;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordDropEvents {
    private static final Map<ItemEntity, Double> FALL_SPEEDS = new WeakHashMap<>();

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide)
            return;
        if (!(event.getEntity() instanceof ItemEntity entity))
            return;
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        entity.setUnlimitedLifetime();
    }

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
    public static void onItemTickPre(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ItemEntity entity))
            return;
        if (entity.level().isClientSide)
            return;
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        FALL_SPEEDS.remove(entity);
        if (entity.onGround() || entity.isInLava())
            return;

        double fallSpeed = -entity.getDeltaMovement().y;
        if (fallSpeed > 0.12)
            FALL_SPEEDS.put(entity, fallSpeed);
    }

    @SubscribeEvent
    public static void onItemTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity entity))
            return;
        if (!(entity.level() instanceof ServerLevel level))
            return;

        Double fallSpeed = FALL_SPEEDS.remove(entity);
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;
        if (!entity.onGround() || entity.isInLava())
            return;

        if (fallSpeed != null)
            GreatswordLandingEffects.play(level, entity, fallSpeed);
        if (entity.getDeltaMovement().lengthSqr() < 0.00001)
            return;

        entity.setDeltaMovement(Vec3.ZERO);
        entity.hasImpulse = true;
        entity.hurtMarked = true;
    }

    @SubscribeEvent
    public static void onItemPickup(ItemEntityPickupEvent.Pre event) {
        ItemEntity entity = event.getItemEntity();
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        if (!GreatswordPickup.isManualPickup(event.getPlayer(), entity))
            event.setCanPickup(TriState.FALSE);
    }
}
