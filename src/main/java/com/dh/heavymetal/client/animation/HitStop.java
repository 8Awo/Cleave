package com.dh.heavymetal.client.animation;

public final class HitStop {
    private static final double RATE = 0.15;

    private double start = Double.NEGATIVE_INFINITY;
    private double duration;
    private double recovery;

    public void trigger(double nowTick, double durationTicks) {
        if (nowTick - start < duration + recovery)
            return;

        start = nowTick;
        duration = durationTicks;
        recovery = Math.max(3.0, durationTicks * 1.5);
    }

    public void reset() {
        start = Double.NEGATIVE_INFINITY;
    }

    public double sample(double nowTick) {
        double elapsed = nowTick - start;
        if (elapsed <= 0.0 || elapsed >= duration + recovery)
            return nowTick;
        if (elapsed <= duration)
            return start + elapsed * RATE;

        // Regain the lost time before the next server-driven phase.
        return nowTick - duration * (1.0 - RATE) * (1.0 - (elapsed - duration) / recovery);
    }
}
