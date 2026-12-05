package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.HeavyMetal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordKnockback {
    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();

    private static final class Context {
        final LivingEntity target;
        final GreatswordAttack attack;
        final double directionX;
        final double directionZ;

        LivingKnockBackEvent event;
        Context(LivingEntity target, GreatswordAttack attack, float yaw) {
            this.target = target;
            this.attack = attack;
            this.directionX = -Mth.sin(yaw);
            this.directionZ = Mth.cos(yaw);
        }
    }

    public static boolean hurt(ServerPlayer player, LivingEntity target, GreatswordAttack attack, float damage, GreatswordAim aim) {
        float yaw = (aim.yaw() + attack.knockbackAngle) * Mth.DEG_TO_RAD;
        Context previous = CONTEXT.get();
        Context context = new Context(target, attack, yaw);

        float previousHealth = target.getHealth();
        float previousAbsorption = target.getAbsorptionAmount();
        CONTEXT.set(context);
        try {
            boolean accepted = target.hurt(player.damageSources().playerAttack(player), damage);
            if (!accepted)
                return false;

            boolean damaged = target.getHealth() < previousHealth || target.getAbsorptionAmount() < previousAbsorption;
            if (damaged && target.isAlive() && context.event != null && !context.event.isCanceled() && context.event.getStrength() > 0.0F)
                applyVertical(target, attack.knockbackY);

            return damaged;
        } finally {
            if (previous == null)
                CONTEXT.remove();
            else
                CONTEXT.set(previous);
        }
    }

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        Context context = CONTEXT.get();
        if (context == null || event.getEntity() != context.target || context.event != null)
            return;
        if (event.getEntity().level().isClientSide)
            return;

        context.event = event;

        event.setStrength(event.getStrength() * context.attack.knockbackMultiplier);
        event.setRatioX(-context.directionX);
        event.setRatioZ(-context.directionZ);
    }

    private static void applyVertical(LivingEntity target, float strength) {
        if (strength == 0.0F)
            return;

        double resistance = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (resistance >= 1.0)
            return;

        double vertical = strength * (1.0 - resistance);
        Vec3 velocity = target.getDeltaMovement();

        target.setDeltaMovement(velocity.x, vertical, velocity.z);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }
}