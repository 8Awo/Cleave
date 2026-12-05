package com.dh.heavymetal.feature.greatsword;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record GreatswordAim(float yaw, float pitch) {
    public static final float MAX_YAW = 20.0F;
    public static final float MAX_PITCH = 15.0F;

    public GreatswordAim clamp(float targetYaw, float targetPitch) {
        float yawOffset = Mth.wrapDegrees(targetYaw - yaw);
        float pitchOffset = targetPitch - pitch;

        float limitedYaw = yaw + Mth.clamp(yawOffset, -MAX_YAW, MAX_YAW);
        float limitedPitch = pitch + Mth.clamp(pitchOffset, -MAX_PITCH, MAX_PITCH);

        return new GreatswordAim(limitedYaw, Mth.clamp(limitedPitch, -90.0f, 90.0f));
    }

    public Vec3 direction() {
        return Vec3.directionFromRotation(pitch, yaw);
    }
}