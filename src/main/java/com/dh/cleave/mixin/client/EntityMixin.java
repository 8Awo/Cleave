package com.dh.cleave.mixin.client;

import com.dh.cleave.client.CleaveClient;
import com.dh.cleave.client.animation.RotationConstraint;
import com.dh.cleave.feature.greatsword.GreatswordAim;
import com.dh.cleave.registry.ModItems;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    private static final double TURN_SCALE = 0.15F;

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double cleave$limitYaw(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        GreatswordAim anchor = CleaveClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float offset = Mth.wrapDegrees(player.getYRot() - anchor.yaw());
        float release = CleaveClient.getRotationRelease(player);
        double limited = RotationConstraint.limit(offset, delta * TURN_SCALE, GreatswordAim.MAX_YAW, release);

        return limited / TURN_SCALE;
    }

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double cleave$limitPitch(double delta) {
        if (!((Object) this instanceof LocalPlayer player))
            return delta;

        if (CleaveClient.isPlungePitchLocked(player))
            return 0.0;

        GreatswordAim anchor = CleaveClient.getRotationAnchor(player);
        if (anchor == null)
            return delta;

        float offset = player.getXRot() - anchor.pitch();
        float release = CleaveClient.getRotationRelease(player);
        double limited = RotationConstraint.limit(offset, delta * TURN_SCALE, GreatswordAim.MAX_PITCH, release);

        return limited / TURN_SCALE;
    }

    @ModifyReturnValue(method = "getBoundingBoxForCulling", at = @At("RETURN"))
    private AABB cleave$expandGreatswordBounds(AABB bounds) {
        if (!((Object) this instanceof ItemEntity item) || !item.getItem().is(ModItems.GREATSWORD.get()))
            return bounds;

        return bounds.inflate(3.0).expandTowards(item.xOld - item.getX(), item.yOld - item.getY(), item.zOld - item.getZ());
    }
}