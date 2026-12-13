package com.dh.heavymetal.feature.greatsword;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GreatswordImpactEffects {
    public static void spawn(ServerPlayer player, AABB targetBox) {
        Vec3 position = calculateImpactPosition(player, targetBox);
        player.serverLevel().sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 6, 0.06, 0.06, 0.06, 0.12);
    }

    public static void spawn(ServerPlayer player, AABB targetBox, GreatswordAttack attack) {
        Vec3 position = calculateImpactPosition(player, targetBox);
        ServerLevel level = player.serverLevel();

        switch (attack) {
            case FIRST -> level.sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 6, 0.08, 0.06, 0.08, 0.12);
            case SECOND -> level.sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 10, 0.12, 0.08, 0.12, 0.18);
            case RISING -> level.sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 7, 0.05, 0.18, 0.05, 0.14);
            case AERIAL -> level.sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 5, 0.10, 0.04, 0.10, 0.10);
            case HEAVY -> level.sendParticles(ParticleTypes.CRIT, position.x, position.y, position.z, 12, 0.08, 0.08, 0.08, 0.22);
        }
    }

    public static void spawnBash(ServerPlayer player, AABB targetBox) {
        Vec3 position = calculateImpactPosition(player, targetBox);
        player.serverLevel().sendParticles(ParticleTypes.POOF, position.x, position.y, position.z, 3, 0.08, 0.08, 0.08, 0.04);
    }

    public static void spawnPlungeImpact(ServerPlayer player) {
        ServerLevel level = player.serverLevel();

        Vec3 position = player.position();
        BlockPos groundPos = player.getOnPos();
        BlockState ground = level.getBlockState(groundPos);

        if (!ground.isAir()) {
            BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            level.sendParticles(particle, position.x, position.y + 0.1, position.z, 32, 0.65, 0.12, 0.65, 0.22);
        }

        level.sendParticles(ParticleTypes.POOF, position.x, position.y + 0.15, position.z, 12, 0.8, 0.08, 0.8, 0.06);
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
}