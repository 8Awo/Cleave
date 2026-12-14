package com.dh.cleave.feature.greatsword;

import com.dh.cleave.network.CombatStatePayload;
import com.dh.cleave.network.HitFeedbackPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GreatswordGuardBash {
    private static final double RANGE = 2.5;
    private static final double HALF_ANGLE = Math.toRadians(45.0);
    private static final double COS_HALF_ANGLE = Math.cos(HALF_ANGLE);
    private static final double SIN_HALF_ANGLE = Math.sin(HALF_ANGLE);

    private static final double KNOCKBACK = 0.8;
    private static final double MIN_KNOCKBACK = 0.35;
    public static final int COOLDOWN_TICKS = 40;

    public static final int DURATION_TICKS = 15;
    public static final int HIT_TICK = 9;

    private static final Map<ServerPlayer, BashState> ACTIVE = new HashMap<>();

    private static final Map<ServerPlayer, Long> COOLDOWNS = new HashMap<>();

    private static final class BashState {
        final int startTick;
        final ItemStack weapon;

        boolean hitExecuted;

        BashState(ServerPlayer player) {
            startTick = player.tickCount;
            weapon = player.getMainHandItem();
        }
    }

    public static void execute(ServerPlayer player) {
        if (!canBash(player))
            return;

        long now = player.level().getGameTime();
        COOLDOWNS.put(player, now + COOLDOWN_TICKS);
        ACTIVE.put(player, new BashState(player));

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new CombatStatePayload(player.getId(), CombatStatePayload.Phase.GUARD_BASH, 0));
    }

    public static void tick(ServerPlayer player) {
        BashState state = ACTIVE.get(player);
        if (state == null)
            return;

        if (!isGuarding(player) || player.getMainHandItem() != state.weapon) {
            finish(player);
            return;
        }

        int elapsed = player.tickCount - state.startTick;
        if (!state.hitExecuted && elapsed >= HIT_TICK) {
            state.hitExecuted = true;
            applyBash(player);
        }

        if (elapsed >= DURATION_TICKS)
            finish(player);
    }

    public static void clear(ServerPlayer player) {
        ACTIVE.remove(player);
        COOLDOWNS.remove(player);
    }

    public static boolean canBash(ServerPlayer player) {
        if (!isGuarding(player) || isActive(player))
            return false;

        long now = player.level().getGameTime();
        return now >= COOLDOWNS.getOrDefault(player, 0L);
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player);
    }

    static int elapsedTicks(ServerPlayer player) {
        BashState state = ACTIVE.get(player);
        return state == null ? -1 : player.tickCount - state.startTick;
    }

    private static boolean isGuarding(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && GreatswordTwoHanded.canUse(player)
                && player.isBlocking()
                && player.getUsedItemHand() == InteractionHand.MAIN_HAND
                && GreatswordTwoHanded.isGreatsword(player.getUseItem());
    }

    private static void finish(ServerPlayer player) {
        ACTIVE.remove(player);

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new CombatStatePayload(player.getId(), CombatStatePayload.Phase.IDLE, 0));
    }

    private static void applyBash(ServerPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        AABB box = player.getBoundingBox().inflate(RANGE, 0.5, RANGE);
        List<Mob> targets = player.level().getEntitiesOfClass(Mob.class, box, target -> isValidTarget(player, target, forward));

        int hitCount = 0;
        for (Mob target : targets) {
            Vec3 direction = player.position().subtract(target.position());
            if (direction.horizontalDistanceSqr() < 0.000001)
                direction = forward.scale(-1.0);

            if (!applyKnockback(target, direction))
                continue;

            hitCount++;
            GreatswordImpactEffects.spawnBash(player, target.getBoundingBox());
        }

        GreatswordSounds.GUARD_BASH.play(player);
        if (hitCount > 0) {
            GreatswordSounds.GUARD_BASH_IMPACT.play(player);
            PacketDistributor.sendToPlayer(player, new HitFeedbackPayload(player.getId(), HitFeedbackPayload.GUARD_BASH, hitCount));
        }
    }

    private static boolean isValidTarget(ServerPlayer player, Mob target, Vec3 forward) {
        if (!target.isAlive() || !target.isAttackable() || player.isAlliedTo(target))
            return false;
        if (!intersectsSector(player.position(), forward, target.getBoundingBox()))
            return false;

        return player.hasLineOfSight(target);
    }

    private static boolean intersectsSector(Vec3 origin, Vec3 forward, AABB bounds) {
        Vec3 closest = getClosestPoint(origin, bounds);
        Vec3 offset = closest.subtract(origin);

        double distanceSqr = offset.lengthSqr();
        if (distanceSqr > RANGE * RANGE)
            return false;
        if (distanceSqr < 0.000001)
            return true;
        if (forward.dot(offset.normalize()) >= COS_HALF_ANGLE)
            return true;

        Vec3 left = new Vec3(forward.x * COS_HALF_ANGLE - forward.z * SIN_HALF_ANGLE, 0.0, forward.x * SIN_HALF_ANGLE + forward.z * COS_HALF_ANGLE);
        Vec3 right = new Vec3(forward.x * COS_HALF_ANGLE + forward.z * SIN_HALF_ANGLE, 0.0, -forward.x * SIN_HALF_ANGLE + forward.z * COS_HALF_ANGLE);
        Vec3 start = new Vec3(origin.x, bounds.getCenter().y, origin.z);
        return bounds.clip(start, start.add(left.scale(RANGE))).isPresent() || bounds.clip(start, start.add(right.scale(RANGE))).isPresent();
    }

    private static Vec3 getClosestPoint(Vec3 origin, AABB bounds) {
        return new Vec3(Math.clamp(origin.x, bounds.minX, bounds.maxX), origin.y, Math.clamp(origin.z, bounds.minZ, bounds.maxZ));
    }

    private static boolean applyKnockback(Mob target, Vec3 direction) {
        LivingKnockBackEvent event = CommonHooks.onLivingKnockBack(target, (float) KNOCKBACK, direction.x, direction.z);
        if (event.isCanceled())
            return false;

        double strength = event.getStrength();
        if (!Double.isFinite(strength) || strength <= 0.0)
            return false;

        double resistance = Math.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        strength = Math.min(strength, Math.max(MIN_KNOCKBACK, strength * (1.0 - resistance)));

        double x = event.getRatioX();
        double z = event.getRatioZ();
        if (!Double.isFinite(x) || !Double.isFinite(z))
            return false;

        Vec3 impulse = new Vec3(-x, 0.0, -z).normalize().scale(strength);
        if (impulse.lengthSqr() < 0.000001)
            return false;

        Vec3 velocity = target.getDeltaMovement();

        target.setDeltaMovement(velocity.x * 0.5 + impulse.x, target.onGround() ? Math.min(0.4, velocity.y * 0.5 + strength) : velocity.y, velocity.z * 0.5 + impulse.z);

        target.hasImpulse = true;
        target.hurtMarked = true;

        return true;
    }
}
