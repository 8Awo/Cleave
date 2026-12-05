package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

public final class ViewmodelInertia {
    private static final float STIFFNESS = 90.0F;
    private static final float DAMPING = 13.0F;
    private static final float MAX_ROLL = 7.0F;

    private static final int SUBSTEPS = 4;
    private static final float DELTA_TIME = 1.0F / 20.0F / SUBSTEPS;

    private float previousRoll;
    private float roll;
    private float rollVelocity;

    public void tick(float lateralSpeed, boolean enabled) {
        previousRoll = roll;
        float target = enabled ? Mth.clamp(lateralSpeed / 4.3F, -1.0F, 1.0F) * MAX_ROLL : 0.0F;
        for (int i = 0; i < SUBSTEPS; i++) {
            float acceleration = STIFFNESS * (target - roll) - DAMPING * rollVelocity;

            rollVelocity += acceleration * DELTA_TIME;
            roll += rollVelocity * DELTA_TIME;
        }
    }

    public float getRoll(float partialTick) {
        return Mth.lerp(partialTick, previousRoll, roll);
    }

    public void reset() {
        previousRoll = 0.0F;
        roll = 0.0F;
        rollVelocity = 0.0F;
    }
}
