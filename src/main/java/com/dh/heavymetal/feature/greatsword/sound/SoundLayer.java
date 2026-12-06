package com.dh.heavymetal.feature.greatsword.sound;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

public record SoundLayer(SoundEvent sound, float volume, float pitch, float pitchVariation) {
    public float samplePitch(RandomSource random) {
        return pitch + (random.nextFloat() * 2.0F - 1.0F) * pitchVariation;
    }
}