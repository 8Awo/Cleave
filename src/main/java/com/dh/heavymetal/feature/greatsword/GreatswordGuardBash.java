package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.network.CombatStatePayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GreatswordGuardBash {
    private static final double RANGE = 3.0;
    private static final double HALF_ANGLE = 45.0;
    private static final double MIN_DOT = Math.cos(Math.toRadians(HALF_ANGLE));

    private static final double KNOCKBACK = 0.8;
    private static final int COOLDOWN_TICKS = 20;

    public static final int DURATION_TICKS = 10;
    public static final int HIT_TICK = 4;

    private static final Map<ServerPlayer, BashState> ACTIVE = new HashMap<>();

    private static final class BashState {
        final int startTick;
        final ItemStack weapon;

        boolean hitExecuted;

        BashState(ServerPlayer player) {
            startTick = player.tickCount;
            weapon = player.getMainHandItem();
        }
    }

    private static final Map<ServerPlayer, Long> COOLDOWNS = new HashMap<>();

    private static boolean isGuarding(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && GreatswordTwoHanded.canUse(player)
                && player.isBlocking()
                && player.getUsedItemHand() == InteractionHand.MAIN_HAND
                && GreatswordTwoHanded.isGreatsword(player.getUseItem());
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

    private static boolean isValidTarget(ServerPlayer player, Mob target, Vec3 forward) {
        if (!target.isAlive() || !target.isAttackable() || player.isAlliedTo(target))
            return false;
        if (!intersectsSector(player.position(), forward, target.getBoundingBox()))
            return false;

        return player.hasLineOfSight(target);
    }

    public static void execute(ServerPlayer player) {
        if (!canBash(player))
            return;

        long now = player.level().getGameTime();
        COOLDOWNS.put(player, now + COOLDOWN_TICKS);
        ACTIVE.put(player, new BashState(player));

        PacketDistributor.sendToPlayer(player, new CombatStatePayload(CombatStatePayload.Phase.GUARD_BASH));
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

    private static void finish(ServerPlayer player) {
        ACTIVE.remove(player);

        PacketDistributor.sendToPlayer(player, new CombatStatePayload(CombatStatePayload.Phase.IDLE));
    }

    private static void applyBash(ServerPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        AABB box = player.getBoundingBox().inflate(RANGE, 0.5, RANGE);
        List<Mob> targets = player.level().getEntitiesOfClass(Mob.class, box, target -> isValidTarget(player, target, forward));

        for (Mob target : targets) {
            Vec3 direction = player.position().subtract(target.position());
            target.knockback(KNOCKBACK, direction.x, direction.z);
        }

        GreatswordSounds.GUARD_BASH.play(player);
        if (!targets.isEmpty())
            GreatswordSounds.GUARD_BASH_IMPACT.play(player);
    }

    public static void clear(ServerPlayer player) {
        ACTIVE.remove(player);
        COOLDOWNS.remove(player);
    }

    private static boolean intersectsSector(Vec3 origin, Vec3 forward, AABB bounds) {
        Vec3 closest = getClosestPoint(origin, bounds);
        Vec3 offset = closest.subtract(origin);

        double distanceSqr = offset.lengthSqr();
        if (distanceSqr > RANGE * RANGE)
            return false;
        if (distanceSqr < 0.000001)
            return true;
        if (forward.dot(offset.normalize()) >= MIN_DOT)
            return true;

        double sin = Math.sin(Math.toRadians(HALF_ANGLE));
        double cos = MIN_DOT;

        Vec3 left = new Vec3(forward.x * cos - forward.z * sin, 0.0, forward.x * sin + forward.z * cos);
        Vec3 right = new Vec3(forward.x * cos + forward.z * sin, 0.0, -forward.x * sin + forward.z * cos);
        Vec3 start = new Vec3(origin.x, bounds.getCenter().y, origin.z);
        return bounds.clip(start, start.add(left.scale(RANGE))).isPresent() || bounds.clip(start, start.add(right.scale(RANGE))).isPresent();
    }

    private static Vec3 getClosestPoint(Vec3 origin, AABB bounds) {
        return new Vec3(Math.clamp(origin.x, bounds.minX, bounds.maxX), origin.y, Math.clamp(origin.z, bounds.minZ, bounds.maxZ));
    }
}