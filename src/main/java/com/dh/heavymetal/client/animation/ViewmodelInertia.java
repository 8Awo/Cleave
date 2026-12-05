package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

public final class ViewmodelInertia {
    private static final float MAX_ROLL = 7.0F;
    private static final float MAX_PITCH = 5.0F;
    private static final float REFERENCE_SPEED = 4.3F;

    private final Spring roll = new Spring(90.0F, 13.0F);
    private final Spring pitch = new Spring(75.0F, 12.0F);

    public void tick(float lateralSpeed, float forwardSpeed, boolean enabled) {
        float targetRoll = enabled ? Mth.clamp(lateralSpeed / REFERENCE_SPEED, -1.0F, 1.0F) * MAX_ROLL : 0.0F;
        float targetPitch = enabled ? Mth.clamp(forwardSpeed / REFERENCE_SPEED, -1.0F, 1.0F) * MAX_PITCH : 0.0F;

        roll.tick(targetRoll);
        pitch.tick(targetPitch);
    }

    public float getRoll(float partialTick) {
        return roll.sample(partialTick);
    }

    public float getPitch(float partialTick) {
        return pitch.sample(partialTick);
    }

    public void reset() {
        roll.reset();
        pitch.reset();
    }

    private static final class Spring {
        private static final int SUBSTEPS = 4;
        private static final float DELTA_TIME = 1.0F / 20.0F / SUBSTEPS;

        private final float stiffness;
        private final float damping;

        private float previousValue;
        private float value;
        private float velocity;

        private Spring(float stiffness, float damping) {
            this.stiffness = stiffness;
            this.damping = damping;
        }

        public void tick(float target) {
            previousValue = value;
            for (int i = 0; i < SUBSTEPS; i++) {
                float acceleration = stiffness * (target - value) - damping * velocity;

                velocity += acceleration * DELTA_TIME;
                value += velocity * DELTA_TIME;
            }
        }

        public float sample(float partialTick) {
            return Mth.lerp(partialTick, previousValue, value);
        }

        public void reset() {
            previousValue = 0.0F;
            value = 0.0F;
            velocity = 0.0F;
        }
    }
}