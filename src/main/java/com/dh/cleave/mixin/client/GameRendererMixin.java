package com.dh.cleave.mixin.client;

import com.dh.cleave.client.CleaveClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void cleave$cancelViewBobbing(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (CleaveClient.hasCustomViewmodel())
            ci.cancel();
    }
}