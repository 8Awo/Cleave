package com.dh.heavymetal.event;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordCombat;
import com.dh.heavymetal.feature.greatsword.GreatswordGuardBash;
import com.dh.heavymetal.feature.greatsword.GreatswordGuardRecoil;
import com.dh.heavymetal.feature.greatsword.GreatswordSounds;
import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.network.GuardImpactPayload;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordCombatEvents {
    private static final float AERIAL_KNOCKBACK_MULTIPLIER = 0.2F;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AerialMotion.tick(player);
            GreatswordGuardBash.tick(player);
            GreatswordCombat.tick(player);
            GreatswordGuardRecoil.tick(player);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide)
            AerialMotion.tick(mob);
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Mob mob && !event.getLevel().isClientSide)
            AerialMotion.clear(mob);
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

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        if (event.isCanceled() || !event.getBlocked())
            return;
        if (!player.isBlocking() || !player.getUseItem().is(ModItems.GREATSWORD.get()))
            return;

        float blockedDamage = event.getBlockedDamage();
        if (!Float.isFinite(blockedDamage) || blockedDamage <= 0.0F)
            return;

        GreatswordGuardRecoil.queue(player, event.getDamageSource(), blockedDamage);
        GreatswordSounds.playGuardImpact(player, blockedDamage);
        PacketDistributor.sendToPlayer(player, new GuardImpactPayload(blockedDamage));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAerialKnockback(LivingKnockBackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        if (!AerialMotion.isActive(player))
            return;

        event.setStrength(event.getStrength() * AERIAL_KNOCKBACK_MULTIPLIER);
    }
}