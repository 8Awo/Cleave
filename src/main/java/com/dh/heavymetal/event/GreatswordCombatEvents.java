package com.dh.heavymetal.event;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordCombat;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordCombatEvents {
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player)
            GreatswordCombat.tick(player);
    }

    @SubscribeEvent
    public static void onVanillaAttack(AttackEntityEvent event) {
        if (event.getEntity().getMainHandItem().is(ModItems.GREATSWORD.get()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        GreatswordCombat.clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        GreatswordCombat.clear(event.getOriginal());
        GreatswordCombat.clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        GreatswordCombat.clear(event.getEntity());
    }
}