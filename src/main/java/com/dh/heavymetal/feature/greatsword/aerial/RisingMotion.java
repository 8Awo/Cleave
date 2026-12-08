package com.dh.heavymetal.feature.greatsword.aerial;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class RisingMotion {
    private static final double MAX_HORIZONTAL_DISTANCE = 4.5;
    private static final double MAX_VERTICAL_DISTANCE = 2.5;

    private static final double HEIGHT_CORRECTION = 0.25;
    private static final double MIN_VERTICAL_SPEED = -0.2;
    private static final double MAX_VERTICAL_SPEED = 0.25;
    private static final double GRAVITY_COMPENSATION = 0.08;

    private final List<Mob> targets = new ArrayList<>();

    public void addTarget(LivingEntity entity) {
        if (entity instanceof Mob mob)
            targets.add(mob);
    }

    public void tick(ServerPlayer player) {
        if (player.onGround() || !AerialMotion.isValidEnvironment(player)) {
            targets.clear();
            return;
        }

        Iterator<Mob> iterator = targets.iterator();
        while (iterator.hasNext()) {
            Mob mob = iterator.next();
            if (!isValidTarget(player, mob)) {
                iterator.remove();
                continue;
            }

            double heightError = player.getY() - mob.getY();
            double verticalSpeed = Math.clamp(heightError * HEIGHT_CORRECTION + GRAVITY_COMPENSATION, MIN_VERTICAL_SPEED, MAX_VERTICAL_SPEED);
            Vec3 velocity = mob.getDeltaMovement();

            mob.setDeltaMovement(velocity.x, verticalSpeed, velocity.z);
            mob.hasImpulse = true;
        }
    }

    private static boolean isValidTarget(ServerPlayer player, Mob mob) {
        return mob.isAlive()
                && !mob.isRemoved()
                && mob.level() == player.level()
                && !mob.onGround()
                && !mob.isPassenger()
                && !mob.isInWater()
                && !mob.isInLava()
                && !mob.onClimbable()
                && !mob.isNoGravity()
                && !player.isAlliedTo(mob)
                && !PlungeMotion.isCaptured(mob)
                && Math.abs(player.getY() - mob.getY()) <= MAX_VERTICAL_DISTANCE
                && player.position().subtract(mob.position()).horizontalDistanceSqr() <= MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE
                && player.hasLineOfSight(mob);
    }
}