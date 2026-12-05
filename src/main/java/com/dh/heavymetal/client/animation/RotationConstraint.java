package com.dh.heavymetal.client.animation;

public final class RotationConstraint {
    private static final double SOFT_START = 0.0;
    public static double limit(double offset, double delta, double limit, float release) {
        if (delta == 0.0 || release >= 1.0F)
            return delta;

        double sign = Math.signum(delta);
        double position = offset * sign;
        double distance = Math.abs(delta);

        double softStart = limit * SOFT_START;
        double softWidth = limit - softStart;

        double freeDistance = Math.clamp(softStart - position, 0.0, distance);

        position += freeDistance;
        distance -= freeDistance;

        double remaining = Math.max(0.0, limit - position);

        double resistedDistance = remaining * -Math.expm1(-distance / softWidth);
        double constrained = sign * (freeDistance + resistedDistance);

        return constrained + (delta - constrained) * release;
    }
}