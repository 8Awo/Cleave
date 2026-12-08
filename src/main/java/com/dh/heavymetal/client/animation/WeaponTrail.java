package com.dh.heavymetal.client.animation;

public final class WeaponTrail {
    public static final float LIFETIME = 0.18F;
    public static final int SAMPLE_RATE = 60;

    public record Track(ViewmodelAnimation.Clip clip, double startTick, float cutoffTime) {
        public float getTime(double nowTick) {
            return (float) Math.max(0.0, (nowTick - startTick) / 20.0);
        }
    }

    private Track current;
    private Track previous;

    public void begin(ViewmodelAnimation.Clip clip, double startTick) {
        current = new Track(clip, startTick, clip.duration());
    }

    public void end(double nowTick, double animationTick) {
        if (current == null)
            return;

        float time = current.getTime(animationTick);
        float cutoff = Math.min(time, current.cutoffTime());

        previous = new Track(current.clip(), nowTick - time * 20.0, cutoff);
        current = null;
    }

    public Track current() {
        return current;
    }

    public Track previous() {
        return previous;
    }
}