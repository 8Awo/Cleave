package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

public final class DroppedWeaponMotion {
    private static final double TUMBLE_DAMPING = 0.16;
    private static final double LANDING_DAMPING = 0.45;

    private double tumbleOffset;

    private float yaw;
    private float elevation;

    private final float restingElevation;

    private double previousTime;
    private double landingTime = Double.NaN;
    private boolean wasGrounded;

    public DroppedWeaponMotion(ItemEntity entity, double now) {
        long seed = entity.getUUID().getLeastSignificantBits();
        yaw = (seed & 0xFFFFL) / 65536.0F * 360.0F;
        restingElevation = -86.0F + ((seed >>> 16) & 0xFFL) / 255.0F * 10.0F;

        Vec3 velocity = entity.getDeltaMovement();
        double horizontal = Math.hypot(velocity.x, velocity.z);
        if (horizontal > 0.01)
            yaw = (float) Math.toDegrees(Math.atan2(-velocity.z, velocity.x));

        wasGrounded = isGrounded(entity);
        elevation = wasGrounded ? restingElevation : (float) Math.toDegrees(Math.atan2(velocity.y, horizontal));

        previousTime = now;

        double random = ((seed >>> 24) & 0xFFL) / 255.0;
        tumbleOffset = wasGrounded ? 0.0 : 110.0 + random * 50.0;
    }

    public void update(ItemEntity entity, double now, double groundDistance) {
        double dt = Math.clamp(now - previousTime, 0.0, 10.0);
        previousTime = now;

        Vec3 velocity = entity.getDeltaMovement();
        double horizontal = Math.hypot(velocity.x, velocity.z);

        boolean grounded = isGrounded(entity) && groundDistance <= 0.08;
        float alpha = (float) -Math.expm1(-0.45 * dt);
        if (!grounded && horizontal > 0.025) {
            float targetYaw = (float) Math.toDegrees(Math.atan2(-velocity.z, velocity.x));
            yaw += Mth.wrapDegrees(targetYaw - yaw) * alpha;
        }

        float targetElevation = elevation;
        if (velocity.lengthSqr() > 0.0001)
            targetElevation = (float) Math.toDegrees(Math.atan2(velocity.y, horizontal));

        float approach = getGroundBlend(groundDistance);

        targetElevation = Mth.lerp(approach, targetElevation, restingElevation);
        if (grounded)
            targetElevation = restingElevation;

        elevation = Mth.lerp(alpha, elevation, targetElevation);
        if (grounded) {
            if (!wasGrounded)
                landingTime = now;

            elevation = restingElevation;
            tumbleOffset = 0.0;
        } else {
            landingTime = Double.NaN;

            elevation = Mth.lerp(alpha, elevation, targetElevation);

            double tumbleDamping = TUMBLE_DAMPING + approach * LANDING_DAMPING;
            tumbleOffset *= Math.exp(-tumbleDamping * dt);
        }

        wasGrounded = grounded;
    }

    public float getEmbedProgress(double now) {
        if (!wasGrounded)
            return 0.0F;

        if (Double.isNaN(landingTime))
            return 1.0F;

        double t = Math.clamp(now - landingTime, 0.0, 1.0);
        return (float) (1.0 - 0.5 * Math.pow(1.0 - t, 3.0));
    }

    public float getYaw() {
        return yaw;
    }

    public float getRotation(double now) {
        return elevation - 45.0F + (float) tumbleOffset + getLandingOscillation(now);
    }

    private float getLandingOscillation(double now) {
        if (Double.isNaN(landingTime))
            return 0.0F;

        double t = Math.max(0.0, (now - landingTime) / 20.0);
        return (float) (10.0 * Math.sin(42.0 * t) * Math.exp(-20.0 * t));
    }

    public static float getGroundBlend(double distance) {
        float t = (float) Math.clamp(1.0 - distance / 1.4, 0.0, 1.0);
        return t * t * (3.0F - 2.0F * t);
    }

    private static boolean isGrounded(ItemEntity entity) {
        return entity.onGround() && !entity.isInLava();
    }
}