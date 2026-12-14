package com.dh.heavymetal.mixin.client;

import com.dh.heavymetal.client.greatsword.GreatswordPlayerRenderer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Shadow @Final private boolean slim;

    @Unique private final Vector3f heavyMetal$head = new Vector3f();
    @Unique private final Vector3f heavyMetal$body = new Vector3f();
    @Unique private boolean heavyMetal$posed;

    // PlayerModel is shared between players. Vanilla leaves these offsets untouched in setupAnim.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void heavyMetal$restoreOffsets(LivingEntity entity, float limbSwing, float amount, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        if (!heavyMetal$posed)
            return;

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.head.x = heavyMetal$head.x;
        model.head.z = heavyMetal$head.z;
        model.head.zRot = heavyMetal$head.y;
        model.body.x = heavyMetal$body.x;
        model.body.z = heavyMetal$body.z;
        model.body.zRot = heavyMetal$body.y;
        heavyMetal$posed = false;
    }

    // Let vanilla copy the completed pose into the sleeves, jacket and pants.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", shift = At.Shift.AFTER))
    private void heavyMetal$poseGreatsword(LivingEntity entity, float limbSwing, float amount, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player))
            return;

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        heavyMetal$head.set(model.head.x, model.head.zRot, model.head.z);
        heavyMetal$body.set(model.body.x, model.body.zRot, model.body.z);
        heavyMetal$posed = GreatswordPlayerRenderer.pose(player, model, slim, limbSwing, amount, ageInTicks, headYaw, headPitch);
    }
}
