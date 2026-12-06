package com.dh.heavymetal.client.animation;

public final class CameraImpulse {
    private static final double OMEGA = 12.0;
    private static final double DURATION = 0.4;

    private long startTime;
    private float pitchVelocity;
    private float rollVelocity;
    private boolean active;

    public record Offset(float pitch, float roll) {}

    public void trigger(float pitchVelocity, float rollVelocity) {
        this.pitchVelocity = pitchVelocity;
        this.rollVelocity = rollVelocity;

        startTime = System.nanoTime();
        active = true;
    }

    public Offset sample() {
        if (!active)
            return new Offset(0.0F, 0.0F);

        double elapsed = (System.nanoTime() - startTime) * 1.0E-9;
        if (elapsed >= DURATION) {
            reset();
            return new Offset(0.0F, 0.0F);
        }

        double fade = Math.clamp((DURATION - elapsed) / 0.15, 0.0, 1.0);
        fade = fade * fade * (3.0 - 2.0 * fade);

        float response = (float) (elapsed * Math.exp(-OMEGA * elapsed) * fade);
        return new Offset(pitchVelocity * response, rollVelocity * response);
    }

    public void reset() {
        active = false;
        pitchVelocity = 0.0F;
        rollVelocity = 0.0F;
    }
}