package com.dh.heavymetal.feature.greatsword.aerial;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class RisingMotion {
    private static final double MAX_HORIZONTAL_DISTANCE = 4.5;
    private static final double MAX_VERTICAL_DISTANCE = 3.5;

    private static final double HEIGHT_CORRECTION = 0.25;
    private static final double VELOCITY_BLEND = 0.35;
    private static final double MIN_VERTICAL_SPEED = -0.25;
    private static final double MAX_VERTICAL_SPEED = 0.35;
    private static final double GRAVITY_COMPENSATION = 0.08;

    private static final double MIN_HEIGHT_OFFSET = -1.0;
    private static final double MAX_HEIGHT_OFFSET = 0.75;

    private static final class Target {
        final Mob mob;
        double heightOffset;

        Target(Mob mob) {
            this.mob = mob;
        }
    }

    private final List<Target> targets = new ArrayList<>();

    private double previousPlayerY;

    public void addTarget(LivingEntity entity) {
        if (entity instanceof Mob mob)
            targets.add(new Target(mob));
    }

    public void beginAerial(ServerPlayer player) {
        previousPlayerY = player.getY();
        for (Target target : targets)
            target.heightOffset = Math.clamp(target.mob.getY() - player.getY(), MIN_HEIGHT_OFFSET, MAX_HEIGHT_OFFSET);
    }

    public void tick(ServerPlayer player) {
        if (player.onGround() || !AerialMotion.isValidEnvironment(player)) {
            targets.clear();
            return;
        }

        double playerY = player.getY();
        double playerVerticalSpeed = Math.clamp(playerY - previousPlayerY, MIN_VERTICAL_SPEED, MAX_VERTICAL_SPEED);

        previousPlayerY = playerY;
        Iterator<Target> iterator = targets.iterator();
        while (iterator.hasNext()) {
            Target target = iterator.next();
            Mob mob = target.mob;

            if (!isValidTarget(player, mob)) {
                iterator.remove();
                continue;
            }

            double desiredY = playerY + target.heightOffset;
            double heightError = desiredY - mob.getY();

            double desiredSpeed = Math.clamp(playerVerticalSpeed + heightError * HEIGHT_CORRECTION + GRAVITY_COMPENSATION, MIN_VERTICAL_SPEED, MAX_VERTICAL_SPEED);
            Vec3 velocity = mob.getDeltaMovement();
            double verticalSpeed = Mth.lerp(VELOCITY_BLEND, velocity.y, desiredSpeed);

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