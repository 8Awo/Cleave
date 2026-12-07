package com.dh.heavymetal.feature.greatsword.aerial;

import com.dh.heavymetal.feature.greatsword.GreatswordImpactEffects;
import com.dh.heavymetal.network.DebugHitboxPayload;
import com.dh.heavymetal.registry.ModDamageTypes;
import com.dh.heavymetal.util.OrientedBoundingBox;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

public final class PlungeMotion {
    private static final double DESCENT_VELOCITY = -1.2;
    private static final double MAX_KNOCKBACK_RESISTANCE = 0.95;
    private static final double MAX_HORIZONTAL_DISTANCE = 5.0;
    private static final double MAX_VERTICAL_DISTANCE = 6.0;

    private static final double HITBOX_WIDTH = 3.0;
    private static final double HITBOX_LENGTH = 4.0;
    private static final double HITBOX_UP = 1.0;
    private static final double HITBOX_DOWN = 1.25;

    private static final double PULL_OFFSET = 0.9;
    private static final double PULL_STRENGTH = 0.35;
    private static final double MAX_PULL_SPEED = 0.45;
    private static final double PULL_DEAD_ZONE = 0.15;

    private static final double DAMAGE_PER_BLOCK = 0.15;
    private static final double MAX_DAMAGE_BONUS = 1.5;
    private static final double MAX_IMPACT_DISTANCE = 5.0;

    private static final double IMPACT_WIDTH = 3.0;
    private static final double IMPACT_LENGTH = 4.0;
    private static final double IMPACT_UP = 2.0;
    private static final double IMPACT_DOWN = 0.5;

    private static final double SHOCKWAVE_RADIUS = 3.5;
    private static final double SHOCKWAVE_HEIGHT = 2.0;

    private static final double SHOCKWAVE_MIN_STRENGTH = 0.5;
    private static final double SHOCKWAVE_MAX_STRENGTH = 1.2;
    private static final double SHOCKWAVE_MAX_HEIGHT = 10.0;

    private static final Map<Mob, PlungeMotion> OWNERS = new IdentityHashMap<>();

    private final float baseDamage;
    private final double startY;
    private Vec3 impactPosition;

    private final Set<UUID> capturedEntities = new HashSet<>();
    private final List<Target> targets = new ArrayList<>();

    private static final class Target {
        final Mob mob;
        boolean landed;

        Target(Mob mob) {
            this.mob = mob;
        }

        boolean hasLanded() {
            return landed;
        }
    }

    private PlungeMotion(ServerPlayer player) {
        baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        startY = player.getY();
    }

    private void applyShockwave(ServerPlayer player) {
        double heightAlpha = Math.clamp(getFallDistance() / SHOCKWAVE_MAX_HEIGHT, 0.0, 1.0);
        double baseStrength = Mth.lerp(heightAlpha, SHOCKWAVE_MIN_STRENGTH, SHOCKWAVE_MAX_STRENGTH);

        AABB bounds = new AABB(impactPosition, impactPosition).inflate(SHOCKWAVE_RADIUS, SHOCKWAVE_HEIGHT, SHOCKWAVE_RADIUS);
        List<Mob> nearby = player.level().getEntitiesOfClass(Mob.class, bounds, mob -> isValidImpactTarget(player, mob));
        for (Mob mob : nearby) {
            PlungeMotion owner = OWNERS.get(mob);
            if (owner != null && owner != this)
                continue;
            if (mob.isPassenger() || !player.hasLineOfSight(mob))
                continue;

            Vec3 offset = mob.position().subtract(impactPosition);
            double distance = offset.horizontalDistance();
            if (distance >= SHOCKWAVE_RADIUS || Math.abs(offset.y) > SHOCKWAVE_HEIGHT)
                continue;

            double attenuation = 1.0 - distance / SHOCKWAVE_RADIUS;
            double strength = baseStrength * attenuation;
            Vec3 direction = new Vec3(offset.x, 0.0, offset.z).normalize();
            if (direction.lengthSqr() < 0.000001)
                direction = Vec3.directionFromRotation(0.0F, player.getYRot());

            mob.knockback(strength, -direction.x, -direction.z);
        }
    }

    public double getFallDistance() {
        if (impactPosition == null)
            return 0.0;

        return Math.max(0.0, startY - impactPosition.y);
    }

    private float calculateDamage() {
        double bonus = Math.min(getFallDistance() * DAMAGE_PER_BLOCK, MAX_DAMAGE_BONUS);
        return (float) (baseDamage * (1.0 + bonus));
    }

    private Set<Mob> collectImpactTargets(ServerPlayer player) {
        Set<Mob> result = new LinkedHashSet<>();
        for (Target target : targets)
            result.add(target.mob);

        OrientedBoundingBox box = createImpactHitbox(player);
        List<Mob> nearby = player.level().getEntitiesOfClass(Mob.class, box.enclosingAABB(), mob -> isValidImpactTarget(player, mob) && box.intersects(mob.getBoundingBox()));
        for (Mob mob : nearby) {
            PlungeMotion owner = OWNERS.get(mob);
            if (owner == null || owner == this)
                result.add(mob);
        }

        return result;
    }

    public int beginImpact(ServerPlayer player) {
        if (impactPosition != null)
            return 0;

        impactPosition = player.position();

        Set<Mob> impactTargets = collectImpactTargets(player);
        float damage = calculateDamage();
        int hitCount = 0;

        try {
            for (Mob mob : impactTargets) {
                if (!isValidImpactTarget(player, mob))
                    continue;
                if (mob.position().distanceToSqr(impactPosition) > MAX_IMPACT_DISTANCE * MAX_IMPACT_DISTANCE)
                    continue;
                if (!player.hasLineOfSight(mob))
                    continue;

                if (hurtTarget(player, mob, damage)) {
                    hitCount++;
                    GreatswordImpactEffects.spawn(player, mob.getBoundingBox());
                }
            }

            applyShockwave(player);
        } finally {
            releaseAll();
        }

        return hitCount;
    }

    private static OrientedBoundingBox createImpactHitbox(ServerPlayer player) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 center = player.position().add(forward.scale(IMPACT_LENGTH * 0.5)).add(0.0, (IMPACT_UP - IMPACT_DOWN) * 0.5, 0.0);
        return OrientedBoundingBox.fromYaw(center, player.getYRot(), IMPACT_WIDTH, IMPACT_UP + IMPACT_DOWN, IMPACT_LENGTH);
    }

    private static void applyMotion(ServerPlayer player, Mob mob) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 anchor = player.position().add(forward.scale(PULL_OFFSET));

        double dx = anchor.x - mob.getX();
        double dz = anchor.z - mob.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);

        double speed = Math.min(distance * PULL_STRENGTH, MAX_PULL_SPEED);
        double vx = 0.0;
        double vz = 0.0;

        if (distance > PULL_DEAD_ZONE) {
            vx = dx / distance * speed;
            vz = dz / distance * speed;
        }

        Vec3 velocity = mob.getDeltaMovement();
        double vy = mob.onGround() ? velocity.y : Math.min(velocity.y, DESCENT_VELOCITY);

        mob.setDeltaMovement(Mth.lerp(0.5, velocity.x, vx), vy, Mth.lerp(0.5, velocity.z, vz));
        mob.hasImpulse = true;
    }

    private static OrientedBoundingBox createHitbox(ServerPlayer player) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 center = player.position().add(forward.scale(HITBOX_LENGTH * 0.5)).add(0.0, (HITBOX_UP - HITBOX_DOWN) * 0.5, 0.0);
        return OrientedBoundingBox.fromYaw(center, player.getYRot(), HITBOX_WIDTH, HITBOX_UP + HITBOX_DOWN, HITBOX_LENGTH);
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

    private static boolean isValidImpactTarget(ServerPlayer player, Mob mob) {
        return mob.isAlive()
                && !mob.isRemoved()
                && mob.level() == player.level()
                && mob.isAttackable()
                && !player.isAlliedTo(mob);
    }

    public static PlungeMotion capture(ServerPlayer player) {
        PlungeMotion motion = new PlungeMotion(player);
        motion.tick(player);

        return motion;
    }

    private void captureNewTargets(ServerPlayer player) {
        OrientedBoundingBox box = createHitbox(player);
        AABB broadPhase = box.enclosingAABB();

        List<Mob> mobs = player.level().getEntitiesOfClass(Mob.class, broadPhase,
                mob -> !capturedEntities.contains(mob.getUUID())
                        && !OWNERS.containsKey(mob)
                        && isValidTarget(player, mob)
                        && box.intersects(mob.getBoundingBox())
                        && player.hasLineOfSight(mob));

        for (Mob mob : mobs) {
            if (capturedEntities.contains(mob.getUUID()))
                continue;
            if (OWNERS.putIfAbsent(mob, this) != null)
                continue;

            capturedEntities.add(mob.getUUID());
            targets.add(new Target(mob));
        }
    }

    private void releaseTarget(Iterator<Target> iterator, Target target) {
        OWNERS.remove(target.mob, this);
        iterator.remove();
    }

    public void releaseAll() {
        for (Target target : targets)
            OWNERS.remove(target.mob, this);

        targets.clear();
        capturedEntities.clear();
    }

    public void tick(ServerPlayer player) {
        captureNewTargets(player);

        Iterator<Target> iterator = targets.iterator();
        while (iterator.hasNext()) {
            Target target = iterator.next();
            Mob mob = target.mob;

            double dx = mob.getX() - player.getX();
            double dz = mob.getZ() - player.getZ();
            if (!isValidTarget(player, mob) || dx * dx + dz * dz > MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE || !player.hasLineOfSight(mob)) {
                releaseTarget(iterator, target);
                continue;
            }

            if (target.hasLanded())
                continue;

            if (mob.onGround()) {
                if (!player.onGround())
                    applyMotion(player, mob);

                target.landed = true;
                continue;
            }

            double dy = Math.abs(mob.getY() - player.getY());
            if (dy > MAX_VERTICAL_DISTANCE) {
                releaseTarget(iterator, target);
                continue;
            }

            if (!player.onGround())
                applyMotion(player, mob);
        }
    }

    private static boolean hurtTarget(ServerPlayer player, Mob mob, float damage) {
        float previousHealth = mob.getHealth();
        float previousAbsorption = mob.getAbsorptionAmount();
        if (!mob.hurt(ModDamageTypes.plunge(player), damage))
            return false;

        return mob.getHealth() < previousHealth || mob.getAbsorptionAmount() < previousAbsorption;
    }
}