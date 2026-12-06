package com.dh.heavymetal.mixin;

import com.dh.heavymetal.registry.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    private static final double WATER_GRAVITY = 0.045;
    private static final double WATER_DRAG = 0.75;
    private static final double MAX_SINK_SPEED = 0.22;

    @Inject(method = "setUnderwaterMovement", at = @At("HEAD"), cancellable = true)
    private void heavyMetal$sinkGreatsword(CallbackInfo ci) {
        ItemEntity entity = (ItemEntity) (Object) this;
        if (!entity.getItem().is(ModItems.GREATSWORD.get()))
            return;

        Vec3 velocity = entity.getDeltaMovement();
        double x = velocity.x * WATER_DRAG;
        double y = Math.max(-MAX_SINK_SPEED, velocity.y * WATER_DRAG - WATER_GRAVITY);
        double z = velocity.z * WATER_DRAG;
        entity.setDeltaMovement(x, y, z);

        ci.cancel();
    }
}