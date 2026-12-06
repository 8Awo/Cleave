package com.dh.heavymetal.feature.greatsword;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GreatswordImpactEffects {
    public static void spawn(ServerPlayer player, AABB targetBox) {
        Vec3 position = calculateImpactPosition(player, targetBox);
        player.serverLevel().sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 6, 0.06, 0.06, 0.06, 0.12);
    }

    private static Vec3 calculateImpactPosition(ServerPlayer player, AABB box) {
        Vec3 center = box.getCenter();
        Vec3 direction = player.getEyePosition().subtract(center);
        if (direction.lengthSqr() < 0.00001)
            direction = player.getLookAngle().scale(-1.0);

        double halfX = Math.max((box.maxX - box.minX) * 0.5, 0.00001);
        double halfY = Math.max((box.maxY - box.minY) * 0.5, 0.00001);
        double halfZ = Math.max((box.maxZ - box.minZ) * 0.5, 0.00001);

        double ratioX = Math.abs(direction.x) / halfX;
        double ratioY = Math.abs(direction.y) / halfY;
        double ratioZ = Math.abs(direction.z) / halfZ;

        double scale = 1.0 / Math.max(ratioX, Math.max(ratioY, ratioZ));

        Vec3 surface = center.add(direction.scale(scale));

        return surface.add(direction.normalize().scale(0.04));
    }

    public static void spawnBash(ServerPlayer player, AABB targetBox) {
        Vec3 position = calculateImpactPosition(player, targetBox);
        player.serverLevel().sendParticles(ParticleTypes.POOF, position.x, position.y, position.z, 5, 0.08, 0.08, 0.08, 0.04);
    }
}