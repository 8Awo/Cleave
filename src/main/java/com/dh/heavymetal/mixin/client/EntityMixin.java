package com.dh.heavymetal.mixin.client;

import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.client.animation.RotationConstraint;
import com.dh.heavymetal.feature.greatsword.GreatswordAim;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    private static final double TURN_SCALE = 0.15F;

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double heavyMetal$limitYaw(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        GreatswordAim anchor = HeavyMetalClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float offset = Mth.wrapDegrees(player.getYRot() - anchor.yaw());
        float release = HeavyMetalClient.getRotationRelease(player);
        double limited = RotationConstraint.limit(offset, delta * TURN_SCALE, GreatswordAim.MAX_YAW, release);

        return limited / TURN_SCALE;
    }

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double heavyMetal$limitPitch(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        if (HeavyMetalClient.isPlungePitchLocked(player))
            return 0.0;

        GreatswordAim anchor = HeavyMetalClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float offset = player.getXRot() - anchor.pitch();
        float release = HeavyMetalClient.getRotationRelease(player);
        double limited = RotationConstraint.limit(offset, delta * TURN_SCALE, GreatswordAim.MAX_PITCH, release);

        return limited / TURN_SCALE;
    }
}