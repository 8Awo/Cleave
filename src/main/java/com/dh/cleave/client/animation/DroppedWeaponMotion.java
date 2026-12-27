package com.dh.cleave.client.animation;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

public final class DroppedWeaponMotion {
    private static final double TUMBLE_DAMPING = 0.16;
    private static final double LANDING_DAMPING = 0.45;
    private static final float OUTLINE_FADE_TICKS = 2.0F;

    private double tumbleOffset;

    private float yaw;
    private float elevation;

    private final float restingElevation;

    private double previousTime;
    private double landingTime = Double.NaN;
    private boolean wasGrounded;

    private float outlineProgress;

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

    public void update(ItemEntity entity, double now, double groundDistance, boolean targeted) {
        double dt = Math.clamp(now - previousTime, 0.0, 10.0);
        previousTime = now;

        float step = (float) dt / OUTLINE_FADE_TICKS;
        outlineProgress = Math.clamp(outlineProgress + (targeted ? step : -step), 0.0F, 1.0F);

        if (isGrounded(entity) && groundDistance <= 0.08) {
            if (!wasGrounded)
                landingTime = now;
            wasGrounded = true;
            elevation = restingElevation;
            tumbleOffset = 0.0;
            return;
        }

        wasGrounded = false;
        landingTime = Double.NaN;
        Vec3 velocity = entity.getDeltaMovement();
        double horizontal = Math.hypot(velocity.x, velocity.z);
        float alpha = (float) -Math.expm1(-0.45 * dt);
        if (horizontal > 0.025) {
            float targetYaw = (float) Math.toDegrees(Math.atan2(-velocity.z, velocity.x));
            yaw += Mth.wrapDegrees(targetYaw - yaw) * alpha;
        }

        float approach = getGroundBlend(groundDistance);
        float flightAngle = velocity.lengthSqr() > 0.0001 ? (float) Math.toDegrees(Math.atan2(velocity.y, horizontal)) : elevation;
        float targetElevation = Mth.lerp(approach, flightAngle, restingElevation);
        // Elevation uses two smoothing passes per yaw update.
        float intermediate = Mth.lerp(alpha, elevation, targetElevation);
        elevation = Mth.lerp(alpha, intermediate, targetElevation);

        double tumbleDamping = TUMBLE_DAMPING + approach * LANDING_DAMPING;
        tumbleOffset *= Math.exp(-tumbleDamping * dt);
    }

    public float getOutlineOpacity() {
        float t = outlineProgress;
        return t * t * (3.0F - 2.0F * t);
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