package com.dh.heavymetal.feature.greatsword;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class GreatswordSounds {
    public static void playImpact(ServerPlayer player, GreatswordAttack attack) {
        float volume = 0.85F;
        float pitch = attack == GreatswordAttack.FIRST ? 0.85F : 0.75F;
        pitch += (player.getRandom().nextFloat() - 0.5F) * 0.08F;
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, volume, pitch);
    }
}