package com.dh.heavymetal.client.animation;

public final class DampedSpring {
    private final double omega;

    private double position;
    private double velocity;
    private long anchorTime = System.nanoTime();

    public DampedSpring(double omega) {
        this.omega = omega;
    }

    public double sample(long now) {
        double t = elapsed(now);
        double coefficient = velocity + omega * position;

        return (position + coefficient * t) * Math.exp(-omega * t);
    }

    public double sampleVelocity(long now) {
        double t = elapsed(now);
        double coefficient = velocity + omega * position;

        return (velocity - omega * coefficient * t) * Math.exp(-omega * t);
    }

    public void addImpulse(long now, double impulse, double maxVelocity) {
        double currentPosition = sample(now);
        double currentVelocity = sampleVelocity(now);

        position = currentPosition;
        velocity = Math.clamp(currentVelocity + impulse, -maxVelocity, maxVelocity);
        anchorTime = now;
    }

    public void reset() {
        position = 0.0;
        velocity = 0.0;
        anchorTime = System.nanoTime();
    }

    private double elapsed(long now) {
        return Math.max(0.0, (now - anchorTime) * 1.0E-9);
    }
}