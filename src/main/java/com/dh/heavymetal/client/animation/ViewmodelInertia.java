package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

public final class ViewmodelInertia {
    private static final float MAX_ROLL = 7.0F;
    private static final float MAX_PITCH = 5.0F;
    private static final float REFERENCE_SPEED = 4.3F;
    private static final float VERTICAL_STRENGTH = 0.009F;
    private static final float MAX_VERTICAL_OFFSET = 0.085F;
    private static final float LANDING_STRENGTH = 0.2F;
    private static final float MAX_LANDING_SPEED = 12.0F;

    private static final float CROUCH_GUARD_ROLL = -4.0F;
    private static final float CROUCH_GUARD_PITCH = 4.0F;
    private static final float CROUCH_GUARD_VERTICAL_OFFSET = -0.04F;

    private final Spring crouchGuard = new Spring(90.0F, 18.0F);
    private final Spring vertical = new Spring(100.0F, 15.0F);

    private boolean wasAirborne;
    private float previousVerticalSpeed;

    private final Spring roll = new Spring(90.0F, 13.0F);
    private final Spring pitch = new Spring(75.0F, 12.0F);

    public void tick(float lateralSpeed, float forwardSpeed, float verticalSpeed, boolean grounded, boolean enabled, boolean crouchGuarding) {
        float targetRoll = enabled ? Mth.clamp(lateralSpeed / REFERENCE_SPEED, -1.0F, 1.0F) * MAX_ROLL : 0.0F;
        float targetPitch = enabled ? Mth.clamp(forwardSpeed / REFERENCE_SPEED, -1.0F, 1.0F) * MAX_PITCH : 0.0F;
        float targetVertical = enabled && !grounded ? Mth.clamp(-verticalSpeed * VERTICAL_STRENGTH, -MAX_VERTICAL_OFFSET, MAX_VERTICAL_OFFSET) : 0.0F;

        if (enabled && wasAirborne && grounded) {
            float impactSpeed = Math.max(0.0F, -Math.min(previousVerticalSpeed, verticalSpeed));
            impactSpeed = Math.min(impactSpeed, MAX_LANDING_SPEED);

            vertical.addVelocity(-impactSpeed * LANDING_STRENGTH);
        }

        roll.tick(targetRoll);
        pitch.tick(targetPitch);
        vertical.tick(targetVertical);

        wasAirborne = !grounded;
        previousVerticalSpeed = grounded ? 0.0F : verticalSpeed;
        crouchGuard.tick(crouchGuarding ? 1.0F : 0.0F);
    }

    public float getRoll(float partialTick) {
        return roll.sample(partialTick) + crouchGuard.sample(partialTick) * CROUCH_GUARD_ROLL;
    }

    public float getPitch(float partialTick) {
        return pitch.sample(partialTick) + crouchGuard.sample(partialTick) * CROUCH_GUARD_PITCH;
    }

    public float getVerticalOffset(float partialTick) {
        return vertical.sample(partialTick) + crouchGuard.sample(partialTick) * CROUCH_GUARD_VERTICAL_OFFSET;
    }

    public void reset() {
        roll.reset();
        pitch.reset();
        vertical.reset();
        crouchGuard.reset();

        wasAirborne = false;
        previousVerticalSpeed = 0.0F;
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

        public void addVelocity(float impulse) {
            velocity += impulse;
        }
    }
}