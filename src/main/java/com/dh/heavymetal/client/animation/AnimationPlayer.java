package com.dh.heavymetal.client.animation;

import java.util.function.Consumer;

public class AnimationPlayer {
    private final ViewmodelAnimation.Clip clip;
    private final boolean looping;

    private double anchorTick;
    private double anchorTime;
    private float playbackRate;

    private int nextNotifyIndex;
    private float previousEventTime;

    public record WindowSlice(ViewmodelAnimation.Clip clip, ViewmodelAnimation.NotifyState state, float from, float to) {}

    public AnimationPlayer(ViewmodelAnimation.Clip clip, double nowTick, boolean looping) {
        this.clip = clip;
        this.looping = looping;
        this.anchorTick = nowTick;
        this.playbackRate = 1.0F;
    }

    public void updateEvents(double nowTick, Consumer<ViewmodelAnimation.Notify> notifyHandler, Consumer<WindowSlice> stateHandler) {
        if (looping)
            return;

        float currentTime = isFinished(nowTick) ? clip.duration() : getTime(nowTick);
        ViewmodelAnimation.Notify[] notifies = clip.notifies();
        while (nextNotifyIndex < notifies.length) {
            ViewmodelAnimation.Notify notify = notifies[nextNotifyIndex];
            if (notify.time() > currentTime)
                break;

            nextNotifyIndex++;
            notifyHandler.accept(notify);
        }

        if (currentTime <= previousEventTime)
            return;

        for (ViewmodelAnimation.NotifyState state : clip.states()) {
            if (state.start() >= currentTime)
                break;

            float from = Math.max(previousEventTime, state.start());
            float to = Math.min(currentTime, state.end());
            if (from < to)
                stateHandler.accept(new WindowSlice(clip, state, from, to));
        }

        previousEventTime = currentTime;
    }

    private double getElapsedTime(double nowTick) {
        return anchorTime + Math.max(0.0, nowTick - anchorTick) / 20.0 * playbackRate;
    }

    public float getTime(double nowTick) {
        float duration = clip.duration();
        if (duration <= 0.0f)
                return 0.0f;

        double elapsed = getElapsedTime(nowTick);
        if (looping)
            return (float) (elapsed % duration);

        return (float) Math.min(elapsed, duration);
    }

    public void setPlaybackRate(double nowTick, float rate) {
        float nextRate = Math.clamp(rate, 0.35f, 2.0f);
        if (playbackRate == nextRate)
            return;

        anchorTime = getTime(nowTick);
        anchorTick = nowTick;
        playbackRate = nextRate;
    }

    public void seek(double nowTick, float time) {
        anchorTime = Math.clamp(time, 0.0f, clip.duration());
        anchorTick = nowTick;
    }

    public void seekSilently(double nowTick, float time) {
        seek(nowTick, time);

        previousEventTime = getTime(nowTick);
        nextNotifyIndex = 0;

        ViewmodelAnimation.Notify[] notifies = clip.notifies();
        while (nextNotifyIndex < notifies.length && notifies[nextNotifyIndex].time() <= previousEventTime)
            nextNotifyIndex++;
    }

    public boolean isFinished(double nowTick) {
        return !looping && getRemainingTicks(nowTick) <= 0.00001;
    }

    public ViewmodelAnimation.Pose sample(double nowTick) {
        return clip.sample(getTime(nowTick));
    }

    public ViewmodelAnimation.Clip clip() {
        return clip;
    }

    public float playbackRate() {
        return playbackRate;
    }

    public double getRemainingTicks(double nowTick) {
        if (looping)
            return Double.POSITIVE_INFINITY;

        double remaining = Math.max(0.0, clip.duration() - getElapsedTime(nowTick));
        return remaining * 20.0 / playbackRate;
    }
}
