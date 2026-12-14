package com.dh.cleave.mixin.client;

import com.dh.cleave.client.CleaveClient;
import com.dh.cleave.client.animation.ViewmodelAnimation;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("RETURN"))
    private void cleave$applyCameraPosition(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (detached || !(entity instanceof LocalPlayer player))
            return;

        Camera camera = (Camera) (Object) this;
        ViewmodelAnimation.Pose pose = CleaveClient.getCameraPose(camera, partialTick);
        if (pose == null)
            return;

        float yaw = player.getViewYRot(partialTick);
        float pitch = CleaveClient.getBaseCameraPitch(player, player.getViewXRot(partialTick), partialTick);
        Quaternionf baseRotation = new Quaternionf().rotationYXZ(Mth.PI - yaw * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD, 0.0F);

        Vector3f offset = new Vector3f(pose.cameraPosition());
        baseRotation.transform(offset);

        Vec3 position = camera.getPosition();
        setPosition(position.x + offset.x, position.y + offset.y, position.z + offset.z);
    }
}
