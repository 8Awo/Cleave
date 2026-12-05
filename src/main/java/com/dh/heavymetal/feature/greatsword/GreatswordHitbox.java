package com.dh.heavymetal.feature.greatsword;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class GreatswordHitbox {
    public static AABB createBox(ServerPlayer player, GreatswordAttack attack) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());

        double halfSize = attack.hitboxSize * 0.5;
        Vec3 center = player.position().add(forward.scale(halfSize));

        return new AABB(
                center.x - halfSize,
                center.y - halfSize,
                center.z - halfSize,
                center.x + halfSize,
                center.y + halfSize,
                center.z + halfSize
        );
    }

    public static void attack(ServerPlayer player, GreatswordAttack attack) {
        AABB box = createBox(player, attack);
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        List<LivingEntity> targets = player.level().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> isValidTarget(player, target, forward)
        );

        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage *= attack.damageMultiplier;

        for (LivingEntity target : targets) {
            target.hurt(player.damageSources().playerAttack(player), damage);
        }
    }

    private static boolean isValidTarget(ServerPlayer player, LivingEntity target, Vec3 forward) {
        if (target == player || target instanceof Player)
            return false;

        if (!target.isAlive() || !target.isAttackable() || player.isAlliedTo(target))
            return false;

        Vec3 offset = target.getBoundingBox().getCenter().subtract(player.position());
        if (offset.dot(forward) < 0.0)
            return false;

        return player.hasLineOfSight(target);
    }
}