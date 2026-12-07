package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.CameraImpulse;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GreatswordCameraAnimator {
    public static void applyRotation(ViewportEvent.ComputeCameraAngles event, ViewmodelAnimation.Pose pose, CameraImpulse.Offset impulse, boolean plunging) {
        float weight = plunging ? getPitchWeight(event.getPitch()) : 1.0F;
        if (weight <= 0.0001F)
            return;

        Quaternionf rotation = new Quaternionf().rotationYXZ(Mth.PI - event.getYaw() * Mth.DEG_TO_RAD, -event.getPitch() * Mth.DEG_TO_RAD, -event.getRoll() * Mth.DEG_TO_RAD);
        rotation.rotateX(-impulse.pitch() * weight * Mth.DEG_TO_RAD);
        rotation.rotateZ(-impulse.roll() * weight * Mth.DEG_TO_RAD);

        Quaternionf cameraOffset = new Quaternionf().slerp(pose.cameraRotation(), weight);
        rotation.mul(cameraOffset).normalize();

        Vector3f angles = rotation.getEulerAnglesYXZ(new Vector3f());
        event.setYaw(180.0F - angles.y * Mth.RAD_TO_DEG);
        event.setPitch(-angles.x * Mth.RAD_TO_DEG);
        event.setRoll(-angles.z * Mth.RAD_TO_DEG);
    }

    public static void applyFov(ViewportEvent.ComputeFov event, ViewmodelAnimation.Pose pose) {
        event.setFOV(Math.clamp(event.getFOV() + pose.cameraFovOffset(), 1.0, 180.0));
    }

    private static float getPitchWeight(float pitch) {
        float alpha = Math.clamp((Math.abs(pitch) - 55.0F) / 25.0F, 0.0F, 1.0F);
        return 1.0F - alpha * alpha * (3.0F - 2.0F * alpha);
    }
}
