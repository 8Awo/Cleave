package com.dh.heavymetal.feature.greatsword.sound;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public record SoundCue(List<SoundLayer> layers) {
    public SoundCue {
        layers = List.copyOf(layers);
    }

    public void play(Player player) {
        if (player.level() instanceof ServerLevel level) {
            play(level, player.position(), SoundSource.PLAYERS, 1.0F, 1.0F);
            return;
        }

        if (player.level().isClientSide) {
            for (SoundLayer layer : layers)
                player.playSound(layer.sound(), layer.volume(), layer.samplePitch(player.getRandom()));
        }
    }

    public void play(ServerLevel level, Vec3 position, SoundSource source, float volumeScale, float pitchScale) {
        for (SoundLayer layer : layers) {
            float volume = layer.volume() * volumeScale;
            float pitch = layer.samplePitch(level.getRandom()) * pitchScale;
            level.playSound(null, position.x, position.y, position.z, layer.sound(), source, volume, pitch);
        }
    }
}