package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.enchantment.GreatswordEnchantments;
import com.dh.heavymetal.network.DebugHitboxPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.Consumer;

public final class GreatswordHitbox {
    public static int attack(ServerPlayer player, GreatswordAttack attack, GreatswordAim aim) {
        return attack(player, attack, aim, null);
    }

    public static int attack(ServerPlayer player, GreatswordAttack attack, GreatswordAim aim, Consumer<LivingEntity> onLaunch) {
        Vec3 forward = aim.direction();
        ItemStack weapon = player.getMainHandItem();
        DamageSource source = player.damageSources().playerAttack(player);

        AABB box = createBox(player, attack, forward);
        PacketDistributor.sendToPlayer(player, new DebugHitboxPayload(box));

        List<LivingEntity> targets = player.level().getEntitiesOfClass(LivingEntity.class, box, target -> isValidTarget(player, target, forward));
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        int hitCount = 0;

        for (LivingEntity target : targets) {
            if (weapon.isEmpty() || player.getMainHandItem() != weapon)
                break;

            float damage = EnchantmentHelper.modifyDamage(player.serverLevel(), weapon, target, source, baseDamage);
            damage *= attack.damageMultiplier;
            if (!Float.isFinite(damage) || damage <= 0.0F)
                continue;

            AABB targetBox = target.getBoundingBox();
            if (!GreatswordKnockback.hurt(player, target, attack, source, damage, aim, onLaunch))
                continue;

            GreatswordEnchantments.applyFireAspect(player, weapon, target, source);

            hitCount++;
            GreatswordImpactEffects.spawn(player, targetBox);
        }

        return hitCount;
    }

    public static AABB createBox(ServerPlayer player, GreatswordAttack attack, Vec3 forward) {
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