package com.dh.heavymetal.feature.greatsword;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GreatswordGuardBash {
    private static final double RANGE = 2.5;
    private static final double HALF_ANGLE = 45.0;
    private static final double MIN_DOT = Math.cos(Math.toRadians(HALF_ANGLE));

    private static final double KNOCKBACK = 1.2;
    private static final int COOLDOWN_TICKS = 20;

    private static final Map<ServerPlayer, Long> COOLDOWNS = new HashMap<>();

    public static boolean canBash(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping())
            return false;
        if (!GreatswordTwoHanded.canUse(player))
            return false;
        if (!player.isBlocking() || player.getUsedItemHand() != InteractionHand.MAIN_HAND)
            return false;
        if (!GreatswordTwoHanded.isGreatsword(player.getUseItem()))
            return false;

        long now = player.level().getGameTime();
        return now >= COOLDOWNS.getOrDefault(player, 0L);
    }

    private static boolean isValidTarget(ServerPlayer player, Mob target, Vec3 forward) {
        if (!target.isAlive() || !target.isAttackable() || player.isAlliedTo(target))
            return false;

        Vec3 offset = target.position().subtract(player.position());
        Vec3 horizontal = new Vec3(offset.x, 0.0, offset.z);

        double distanceSqr = horizontal.lengthSqr();
        if (distanceSqr > RANGE * RANGE || distanceSqr < 0.00001)
            return false;
        if (forward.dot(horizontal.normalize()) < MIN_DOT)
            return false;

        return player.hasLineOfSight(target);
    }

    public static void execute(ServerPlayer player) {
        if (!canBash(player))
            return;

        long now = player.level().getGameTime();
        COOLDOWNS.put(player, now + COOLDOWN_TICKS);

        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));

        AABB box = player.getBoundingBox().inflate(RANGE, 0.5, RANGE);
        List<Mob> targets = player.level().getEntitiesOfClass(Mob.class, box, target -> isValidTarget(player, target, forward));
        for (Mob target : targets) {
            Vec3 direction = player.position().subtract(target.position());
            target.knockback(KNOCKBACK, direction.x, direction.z);
        }

        GreatswordSounds.SWING.play(player);
    }

    public static void clear(ServerPlayer player) {
        COOLDOWNS.remove(player);
    }
}