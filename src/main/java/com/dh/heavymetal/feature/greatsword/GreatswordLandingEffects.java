package com.dh.heavymetal.feature.greatsword;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GreatswordLandingEffects {
    public static void play(ServerLevel level, ItemEntity entity, double fallSpeed) {
        Vec3 position = entity.position();
        BlockHitResult hit = level.clip(new ClipContext(position.add(0.0, 0.1, 0.0), position.add(0.0, -0.5, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (hit.getType() == HitResult.Type.MISS)
            return;

        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir())
            return;

        Vec3 contact = hit.getLocation();
        float strength = (float) Math.clamp(fallSpeed / 0.65, 0.25, 2.0);

        spawnParticles(level, state, contact, strength);
        playSound(level, entity, state, pos, contact, strength);
    }

    private static void spawnParticles(ServerLevel level, BlockState state, Vec3 position, float strength) {
        int count = Math.round(10.0F * strength);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), position.x, position.y + 0.06, position.z, count, 0.12, 0.04, 0.12, 0.08 * strength);
    }

    private static void playSound(ServerLevel level, ItemEntity entity, BlockState state, BlockPos pos, Vec3 position, float strength) {
        SoundType sound = state.getSoundType(level, pos, entity);
        float pitch = 0.85F + level.getRandom().nextFloat() * 0.2F;

        level.playSound(null, position.x, position.y, position.z, sound.getHitSound(), SoundSource.BLOCKS, strength * 0.65F, pitch);
        level.playSound(null, position.x, position.y, position.z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, strength * 0.18F, pitch * 0.85F);
    }
}