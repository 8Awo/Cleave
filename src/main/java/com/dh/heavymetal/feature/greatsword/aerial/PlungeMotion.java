package com.dh.heavymetal.feature.greatsword.aerial;

import com.dh.heavymetal.network.DebugHitboxPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class PlungeMotion {
    private static final double HITBOX_RADIUS = 1.5;
    private static final double HITBOX_DEPTH = 2.5;

    private static final double DESCENT_VELOCITY = -0.9;
    private static final double HORIZONTAL_MULTIPLIER = 0.2;
    private static final double MAX_KNOCKBACK_RESISTANCE = 0.8;
    private static final double MAX_HORIZONTAL_DISTANCE = 5.0;

    private final List<Target> targets = new ArrayList<>();

    private static final class Target {
        final Mob mob;
        final double startY;

        double landingY = Double.NaN;

        Target(Mob mob) {
            this.mob = mob;
            this.startY = mob.getY();
        }

        boolean hasLanded() {
            return !Double.isNaN(landingY);
        }
    }

    private static AABB createHitbox(ServerPlayer player) {
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        return new AABB(x - HITBOX_RADIUS, y - HITBOX_DEPTH, z - HITBOX_RADIUS, x + HITBOX_RADIUS, y + 1.0, z + HITBOX_RADIUS);
    }

    private static boolean isValidTarget(ServerPlayer player, Mob mob) {
        return mob.isAlive()
                && !mob.isRemoved()
                && mob.level() == player.level()
                && mob.isAttackable()
                && !player.isAlliedTo(mob)
                && !mob.isPassenger()
                && !mob.onClimbable()
                && mob.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < MAX_KNOCKBACK_RESISTANCE;
    }

    public static PlungeMotion capture(ServerPlayer player) {
        PlungeMotion motion = new PlungeMotion();

        AABB box = createHitbox(player);
        PacketDistributor.sendToPlayer(player, new DebugHitboxPayload(box));

        List<Mob> mobs = player.level().getEntitiesOfClass(Mob.class, box, mob -> isValidTarget(player, mob) && player.hasLineOfSight(mob));
        for (Mob mob : mobs) {
            Target target = new Target(mob);
            motion.targets.add(target);
            if (mob.onGround()) {
                target.landingY = mob.getY();
                continue;
            }

            Vec3 velocity = mob.getDeltaMovement();
            mob.setDeltaMovement(velocity.x * HORIZONTAL_MULTIPLIER,
                    Math.min(velocity.y, DESCENT_VELOCITY),
                    velocity.z * HORIZONTAL_MULTIPLIER);

            mob.hasImpulse = true;
            mob.hurtMarked = true;
        }

        return motion;
    }

    public void tick(ServerPlayer player) {
        Iterator<Target> iterator = targets.iterator();

        while (iterator.hasNext()) {
            Target target = iterator.next();
            Mob mob = target.mob;

            double dx = mob.getX() - player.getX();
            double dz = mob.getZ() - player.getZ();
            if (!isValidTarget(player, mob) || dx * dx + dz * dz > MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE) {
                iterator.remove();
                continue;
            }

            if (target.hasLanded())
                continue;

            if (mob.onGround()) {
                target.landingY = mob.getY();
                continue;
            }

            if (player.onGround())
                continue;

            Vec3 velocity = mob.getDeltaMovement();
            if (velocity.y > DESCENT_VELOCITY) {
                mob.setDeltaMovement(velocity.x, DESCENT_VELOCITY, velocity.z);
                mob.hasImpulse = true;
            }
        }
    }
}