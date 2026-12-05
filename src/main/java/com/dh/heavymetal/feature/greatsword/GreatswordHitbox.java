package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.network.DebugHitboxPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public final class GreatswordHitbox {
    public static AABB createBox(ServerPlayer player, GreatswordAttack attack) {
        Vec3 forward = player.getLookAngle();

        double halfSize = attack.hitboxSize * 0.5;
        Vec3 center = player.getEyePosition().add(forward.scale(halfSize));

        return new AABB(
                center.x - halfSize,
                center.y - halfSize,
                center.z - halfSize,
                center.x + halfSize,
                center.y + halfSize,
                center.z + halfSize
        );
    }

    public static int attack(ServerPlayer player, GreatswordAttack attack) {
        AABB box = createBox(player, attack);
        PacketDistributor.sendToPlayer(player, new DebugHitboxPayload(box));

        Vec3 forward = player.getLookAngle();
        List<LivingEntity> targets = player.level().getEntitiesOfClass(LivingEntity.class, box, target -> isValidTarget(player, target, forward));

        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage *= attack.damageMultiplier;

        int hitCount = 0;
        for (LivingEntity target : targets) {
            AABB targetBox = target.getBoundingBox();
            float previousHealth = target.getHealth();
            float previousAbsorption = target.getAbsorptionAmount();

            boolean accepted = target.hurt(player.damageSources().playerAttack(player), damage);
            if (!accepted)
                continue;

            boolean healthLost = target.getHealth() < previousHealth;
            boolean absorptionLost = target.getAbsorptionAmount() < previousAbsorption;
            if (healthLost || absorptionLost) {
                hitCount++;

                GreatswordImpactEffects.spawn(player, targetBox);
            }
        }

        return hitCount;
    }

    private static boolean isValidTarget(ServerPlayer player, LivingEntity target, Vec3 forward) {
        if (target == player || target instanceof Player)
            return false;

        if (!target.isAlive() || !target.isAttackable() || player.isAlliedTo(target))
            return false;

        Vec3 offset = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        if (offset.dot(forward) < 0.0)
            return false;

        return player.hasLineOfSight(target);
    }
}