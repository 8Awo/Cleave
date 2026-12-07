package com.dh.heavymetal.feature.greatsword;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class GreatswordGuardRecoil {
    private static final float MIN_DAMAGE = 6.0F;
    private static final double RECOIL_FACTOR = 0.035;
    private static final double MAX_RECOIL = 0.65;

    private static final Map<ServerPlayer, Vec3> PENDING = new HashMap<>();

    public static void queue(ServerPlayer player, DamageSource source, float blockedDamage) {
        if (blockedDamage <= MIN_DAMAGE || source.is(DamageTypeTags.NO_KNOCKBACK))
            return;

        Vec3 sourcePosition = source.getSourcePosition();
        if (sourcePosition == null)
            return;

        Vec3 direction = player.position().subtract(sourcePosition);
        direction = new Vec3(direction.x, 0.0, direction.z);
        if (direction.lengthSqr() < 0.000001)
            return;

        double strength = Math.min((blockedDamage - MIN_DAMAGE) * RECOIL_FACTOR, MAX_RECOIL);
        Vec3 impulse = direction.normalize().scale(strength);

        PENDING.merge(player, impulse, GreatswordGuardRecoil::strongerImpulse);
    }

    public static void tick(ServerPlayer player) {
        Vec3 impulse = PENDING.remove(player);
        if (impulse == null || !player.isAlive() || player.isPassenger())
            return;

        double resistance = Math.clamp(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (resistance >= 1.0)
            return;

        player.setDeltaMovement(player.getDeltaMovement().add(impulse.scale(1.0 - resistance)));

        player.hasImpulse = true;
        player.hurtMarked = true;
    }

    public static void clear(ServerPlayer player) {
        PENDING.remove(player);
    }

    private static Vec3 strongerImpulse(Vec3 previous, Vec3 next) {
        return next.lengthSqr() > previous.lengthSqr() ? next : previous;
    }
}