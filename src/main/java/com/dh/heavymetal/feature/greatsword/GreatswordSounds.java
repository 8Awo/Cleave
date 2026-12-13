package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.sound.SoundCue;
import com.dh.heavymetal.feature.greatsword.sound.SoundLayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class GreatswordSounds {
    private static final double MAX_PLUNGE_SOUND_HEIGHT = 10.0;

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

    public static final SoundCue EQUIP = new SoundCue(List.of(
            new SoundLayer(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.60F, 0.85F, 0.04F),
            new SoundLayer(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 0.30F, 0.70F, 0.03F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.12F, 1.20F, 0.04F)
    ));

    public static final SoundCue GUARD_ENTER = new SoundCue(List.of(
            new SoundLayer(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.35F, 1.05F, 0.04F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.15F, 0.90F, 0.04F)
    ));

    private static final SoundCue GUARD_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.ANVIL_HIT, 0.55F, 1.20F, 0.05F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.40F, 0.80F, 0.04F),
            new SoundLayer(SoundEvents.ANVIL_LAND, 0.12F, 1.30F, 0.05F)
    ));

    private static final SoundCue LANDING = new SoundCue(List.of(
            new SoundLayer(SoundEvents.ANVIL_LAND, 0.18F, 0.85F, 0.05F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.25F, 0.75F, 0.04F)
    ));

    public static final SoundCue GUARD_BASH = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.75F, 0.65F, 0.04F),
            new SoundLayer(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.45F, 0.80F, 0.04F)
    ));

    public static final SoundCue GUARD_BASH_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.IRON_GOLEM_ATTACK, 0.65F, 0.75F, 0.04F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.25F, 0.65F, 0.04F)
    ));

    private static final SoundCue RISING_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_STRONG, 0.75F, 0.95F, 0.04F),
            new SoundLayer(SoundEvents.IRON_GOLEM_ATTACK, 0.30F, 0.85F, 0.04F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.20F, 1.35F, 0.05F)
    ));

    private static final SoundCue AERIAL_IMPACT = new SoundCue(List.of(
            new SoundLayer(SoundEvents.PLAYER_ATTACK_STRONG, 0.65F, 1.10F, 0.04F),
            new SoundLayer(SoundEvents.PLAYER_ATTACK_SWEEP, 0.35F, 0.90F, 0.04F),
            new SoundLayer(SoundEvents.METAL_HIT, 0.12F, 1.40F, 0.05F)
    ));

    public static void playImpact(ServerPlayer player, GreatswordAttack attack) {
        SoundCue cue = switch (attack) {
            case FIRST -> FIRST_IMPACT;
            case SECOND, HEAVY -> SECOND_IMPACT;
            case RISING -> RISING_IMPACT;
            case AERIAL -> AERIAL_IMPACT;
        };

        cue.play(player);
    }

    public static void playLanding(ServerLevel level, Vec3 position, float strength) {
        float normalized = Math.clamp(strength / 2.0F, 0.0F, 1.0F);
        float pitch = Mth.lerp(normalized, 1.10F, 0.80F);
        LANDING.play(level, position, SoundSource.BLOCKS, strength, pitch);
    }

    public static void playGuardImpact(ServerPlayer player, float blockedDamage) {
        float strength = Math.clamp(blockedDamage / 16.0F, 0.0F, 1.0F);
        float volume = Mth.lerp(strength, 0.55F, 1.35F);
        float pitch = Mth.lerp(strength, 1.08F, 0.80F);
        GUARD_IMPACT.play(player.serverLevel(), player.position(), SoundSource.PLAYERS, volume, pitch);
    }

    public static void playPlungeImpact(ServerPlayer player, double fallDistance) {
        float strength = (float) Math.sqrt(Math.clamp(fallDistance / MAX_PLUNGE_SOUND_HEIGHT, 0.0, 1.0));

        ServerLevel level = player.serverLevel();
        Vec3 position = player.position();

        playPlungeLayer(level, position, SoundEvents.ANVIL_LAND,
                Mth.lerp(strength, 0.08F, 0.25F),
                Mth.lerp(strength, 0.70F, 0.45F));

        playPlungeLayer(level, position, SoundEvents.IRON_GOLEM_ATTACK,
                Mth.lerp(strength, 0.45F, 1.10F),
                Mth.lerp(strength, 0.95F, 0.60F));

        playPlungeLayer(level, position, SoundEvents.METAL_HIT,
                Mth.lerp(strength, 0.25F, 0.35F),
                Mth.lerp(strength, 1.10F, 0.90F));
    }

    private static void playPlungeLayer(ServerLevel level, Vec3 position, SoundEvent sound, float volume, float pitch) {
        float variation = (level.getRandom().nextFloat() * 2.0F - 1.0F) * 0.025F;
        level.playSound(null, position.x, position.y, position.z, sound, SoundSource.PLAYERS, volume, pitch + variation);
    }
}