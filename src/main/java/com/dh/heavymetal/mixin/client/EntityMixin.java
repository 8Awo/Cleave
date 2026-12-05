package com.dh.heavymetal.mixin.client;

import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.feature.greatsword.GreatswordAim;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double heavyMetal$limitYaw(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        GreatswordAim anchor = HeavyMetalClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float offset = Mth.wrapDegrees(player.getYRot() - anchor.yaw());
        float requested = offset + (float) delta * 0.15F;
        float limited = Mth.clamp(requested, -GreatswordAim.MAX_YAW, GreatswordAim.MAX_YAW);

        return (limited - offset) / 0.15F;
    }

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double heavyMetal$limitPitch(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        GreatswordAim anchor = HeavyMetalClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float requested = player.getXRot() + (float) delta * 0.15F;
        float limited = Mth.clamp(requested, anchor.pitch() - GreatswordAim.MAX_PITCH, anchor.pitch() + GreatswordAim.MAX_PITCH);
        limited = Mth.clamp(limited, -90.0F, 90.0F);

        return (limited - player.getXRot()) / 0.15F;
    }
}