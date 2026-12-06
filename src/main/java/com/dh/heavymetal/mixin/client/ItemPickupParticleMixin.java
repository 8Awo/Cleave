package com.dh.heavymetal.mixin.client;

import com.dh.heavymetal.registry.ModItems;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemPickupParticle.class)
public abstract class ItemPickupParticleMixin {
    @Shadow
    @Final
    private Entity itemEntity;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void heavyMetal$hideGreatswordPickup(VertexConsumer buffer, Camera camera, float partialTick, CallbackInfo ci) {
        if (itemEntity instanceof ItemEntity item && item.getItem().is(ModItems.GREATSWORD.get()))
            ci.cancel();
    }
}