package com.dh.heavymetal.client.animation;

public record AnimationPlayer(ViewmodelAnimation.Clip clip, double startTick, boolean looping) {
    public float getTime(double nowTick) {
        double elapsed = Math.max(0.0, nowTick - startTick) / 20.0;
        float duration = clip.duration();
        if (duration <= 0.0f)
            return 0.0f;
        if (looping)
            return (float) (elapsed / duration);

        return (float) Math.min(elapsed, duration);
    }

    public double getEndTick() {
        return startTick + clip.duration() * 20.0;
    }

    public boolean isFinished(double nowTick) {
        return !looping && nowTick >= getEndTick();
    }

    public ViewmodelAnimation.Pose sample(double nowTick) {
        return clip.sample(getTime(nowTick));
    }
}
