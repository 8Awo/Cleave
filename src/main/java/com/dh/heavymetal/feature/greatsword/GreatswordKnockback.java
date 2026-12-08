package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.HeavyMetal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import java.util.function.Consumer;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID)
public final class GreatswordKnockback {
    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();
    private static final double MIN_RISING_VELOCITY = 0.75;

    private static final class Context {
        final LivingEntity target;
        final GreatswordAttack attack;
        final double directionX;
        final double directionZ;
        final float enchantmentKnockback;

        LivingKnockBackEvent event;
        Context(LivingEntity target, GreatswordAttack attack, float yaw, float enchantmentKnockback) {
            this.target = target;
            this.attack = attack;
            this.directionX = -Mth.sin(yaw);
            this.directionZ = Mth.cos(yaw);
            this.enchantmentKnockback = enchantmentKnockback;
        }
    }

    public static boolean hurt(ServerPlayer player, LivingEntity target, GreatswordAttack attack, DamageSource source, float damage, GreatswordAim aim, Consumer<LivingEntity> onLaunch) {
        float yaw = (aim.yaw() + attack.knockbackAngle) * Mth.DEG_TO_RAD;
        Context previous = CONTEXT.get();
        float knockback = EnchantmentHelper.modifyKnockback(player.serverLevel(), player.getMainHandItem(), target, source, 0.0F);
        if (!Float.isFinite(knockback))
            knockback = 0.0F;

        knockback = Math.max(0.0F, knockback);
        Context context = new Context(target, attack, yaw, knockback);

        float previousHealth = target.getHealth();
        float previousAbsorption = target.getAbsorptionAmount();
        CONTEXT.set(context);
        try {
            boolean accepted = target.hurt(source, damage);
            if (!accepted)
                return false;

            boolean damaged = target.getHealth() < previousHealth || target.getAbsorptionAmount() < previousAbsorption;
            if (damaged && target.isAlive() && context.event != null && !context.event.isCanceled() && context.event.getStrength() > 0.0F) {
                boolean launched = applyVertical(target, attack);
                if (launched && onLaunch != null)
                    onLaunch.accept(target);
            }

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

        float strength = event.getStrength() + context.enchantmentKnockback * 0.5F;
        event.setStrength(strength * context.attack.knockbackMultiplier);
        event.setRatioX(-context.directionX);
        event.setRatioZ(-context.directionZ);
    }

    private static boolean applyVertical(LivingEntity target, GreatswordAttack attack) {
        float strength = attack.knockbackY;
        if (strength == 0.0F)
            return false;

        double resistance = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        double vertical = strength * (1.0 - resistance);
        if (attack == GreatswordAttack.RISING)
            vertical = Mth.lerp(resistance, strength, Math.min(MIN_RISING_VELOCITY, strength));
        if (vertical == 0.0)
            return false;

        Vec3 velocity = target.getDeltaMovement();
        target.setDeltaMovement(velocity.x, vertical, velocity.z);
        target.hasImpulse = true;
        target.hurtMarked = true;

        return vertical > 0.0;
    }
}