package com.dh.heavymetal.feature.greatsword.sound;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

public record SoundCue(List<SoundLayer> layers) {
    public SoundCue {
        layers = List.copyOf(layers);
    }

    public void play(Player player) {
        Level level = player.level();
        for (SoundLayer layer : layers) {
            float pitch = layer.samplePitch(player.getRandom());
            if (level.isClientSide)
                player.playSound(layer.sound(), layer.volume(), pitch);
            else
                level.playSound(null, player.getX(), player.getY(), player.getZ(), layer.sound(), SoundSource.PLAYERS, layer.volume(), pitch);
        }
    }
}