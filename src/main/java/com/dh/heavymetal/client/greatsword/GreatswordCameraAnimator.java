package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.CameraImpulse;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GreatswordCameraAnimator {
    public static void applyRotation(ViewportEvent.ComputeCameraAngles event, ViewmodelAnimation.Pose pose, CameraImpulse.Offset impulse) {
        Quaternionf rotation = new Quaternionf().rotationYXZ(Mth.PI - event.getYaw() * Mth.DEG_TO_RAD, -event.getPitch() * Mth.DEG_TO_RAD, -event.getRoll() * Mth.DEG_TO_RAD);
        rotation.rotateX(-impulse.pitch() * Mth.DEG_TO_RAD);
        rotation.rotateZ(-impulse.roll() * Mth.DEG_TO_RAD);
        rotation.mul(pose.cameraRotation()).normalize();

        Vector3f angles = rotation.getEulerAnglesYXZ(new Vector3f());
        event.setYaw(180.0f - angles.y * Mth.RAD_TO_DEG);
        event.setPitch(-angles.x * Mth.RAD_TO_DEG);
        event.setRoll(-angles.z * Mth.RAD_TO_DEG);
    }

    public static void applyFov(ViewportEvent.ComputeFov event, ViewmodelAnimation.Pose pose) {
        event.setFOV(Math.clamp(event.getFOV() + pose.cameraFovOffset(), 1.0, 180.0));
    }
}
