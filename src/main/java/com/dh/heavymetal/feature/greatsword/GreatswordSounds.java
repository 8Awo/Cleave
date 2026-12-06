package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.sound.SoundCue;
import com.dh.heavymetal.feature.greatsword.sound.SoundLayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

public final class GreatswordSounds {
    public static final SoundCue SWING = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_SWEEP, 0.85F, 0.70F, 0.04F),
            new SoundLayer(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.40F, 0.60F, 0.04F),
            new SoundLayer(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.15F, 0.85F, 0.03F)
    ));

    private static final SoundCue FIRST_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_STRONG, 0.85F, 0.85F, 0.04F),
            new SoundLayer(SoundEvents.IRON_GOLEM_ATTACK, 0.45F, 0.65F, 0.04F),
            new SoundLayer(SoundEvents.ANVIL_HIT, 0.18F, 1.25F, 0.05F)
    ));

    private static final SoundCue SECOND_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_STRONG, 0.90F, 0.75F, 0.04F),
            new SoundLayer(SoundEvents.IRON_GOLEM_ATTACK, 0.55F, 0.60F, 0.04F),
            new SoundLayer(SoundEvents.ANVIL_HIT, 0.22F, 1.10F, 0.05F)
    ));

    public static void playImpact(ServerPlayer player, GreatswordAttack attack) {
        SoundCue cue = attack == GreatswordAttack.FIRST ? FIRST_IMPACT : SECOND_IMPACT;
        cue.play(player);
    }
}