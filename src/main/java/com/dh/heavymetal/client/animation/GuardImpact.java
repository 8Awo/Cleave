package com.dh.heavymetal.client.animation;

import java.util.Random;

public final class GuardImpact {
    private final Random random = new Random();

    private final DampedSpring x = new DampedSpring(22.0);
    private final DampedSpring y = new DampedSpring(22.0);
    private final DampedSpring z = new DampedSpring(20.0);

    private final DampedSpring pitch = new DampedSpring(20.0);
    private final DampedSpring roll = new DampedSpring(18.0);

    public record Offset(float x, float y, float z, float pitch, float roll) {}

    public void trigger(float damage) {
        long now = System.nanoTime();

        float strength = Math.clamp(damage / 6.0F, 0.5F, 1.6F);
        strength *= randomRange(0.85F, 1.15F);

        float side = randomRange(-1.0F, 1.0F);

        x.addImpulse(now, side * 0.9F * strength, 2.0);
        y.addImpulse(now, randomRange(-1.4F, -0.5F) * strength, 3.0);
        z.addImpulse(now, randomRange(3.5F, 4.5F) * strength, 8.0);

        pitch.addImpulse(now, randomRange(-160.0F, -100.0F) * strength, 300.0);
        roll.addImpulse(now, side * 140.0F * strength, 260.0);
    }

    public Offset sample() {
        long now = System.nanoTime();

        return new Offset(
                (float) x.sample(now),
                (float) y.sample(now),
                (float) z.sample(now),
                (float) pitch.sample(now),
                (float) roll.sample(now)
        );
    }

    private float randomRange(float min, float max) {
        return min + random.nextFloat() * (max - min);
    }

    public void reset() {
        x.reset();
        y.reset();
        z.reset();
        pitch.reset();
        roll.reset();
    }
}