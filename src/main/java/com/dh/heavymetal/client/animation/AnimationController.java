package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

public final class AnimationController {
    private static final double ATTACK_BLEND_TICKS = 2.0;
    private static final double RECOVERY_BLEND_TICKS = 3.0;

    public enum State {
        IDLE,
        ATTACK,
        RECOVERY
    }

    private final ViewmodelAnimation.Clips clips;
    private final AnimationPlayer idle;

    private AnimationPlayer attack;
    private ViewmodelAnimation.Pose entryPose;

    public AnimationController(ViewmodelAnimation.Clips clips, double nowTick) {
        this.clips = clips;
        this.idle = new AnimationPlayer(clips.idle(), nowTick, true);
    }

    public ViewmodelAnimation.Clips clips() {
        return clips;
    }

    public State getState(double nowTick) {
        if (attack == null)
            return State.IDLE;
        if (!attack.isFinished(nowTick))
            return State.ATTACK;
        if (nowTick < attack.getEndTick() + RECOVERY_BLEND_TICKS)
            return State.RECOVERY;

        return State.IDLE;
    }

    public boolean requestAttack(double nowTick) {
        if (getState(nowTick) == State.ATTACK || clips.attack().duration() <= 0.0F)
            return false;

        entryPose = sample(nowTick);
        attack = new AnimationPlayer(clips.attack(), nowTick, false);

        return true;
    }

    public ViewmodelAnimation.Pose sample(double nowTick) {
        return switch (getState(nowTick)) {
            case IDLE -> idle.sample(nowTick);
            case ATTACK -> sampleAttack(nowTick);
            case RECOVERY -> sampleRecovery(nowTick);
        };
    }

    private ViewmodelAnimation.Pose sampleAttack(double nowTick) {
        ViewmodelAnimation.Pose target = attack.sample(nowTick);

        double elapsed = nowTick - attack.startTick();
        double blendTicks = Math.min(ATTACK_BLEND_TICKS, attack.clip().duration() * 5.0);

        float alpha = smoothstep((float) (elapsed / blendTicks));
        if (alpha >= 1.0F)
            return target;

        return ViewmodelAnimation.Pose.blend(entryPose, target, alpha);
    }

    private ViewmodelAnimation.Pose sampleRecovery(double nowTick) {
        ViewmodelAnimation.Pose from = attack.sample(attack.getEndTick());
        ViewmodelAnimation.Pose to = idle.sample(nowTick);

        double elapsed = nowTick - attack.getEndTick();
        float alpha = smoothstep((float) (elapsed / RECOVERY_BLEND_TICKS));

        return ViewmodelAnimation.Pose.blend(from, to, alpha);
    }

    private static float smoothstep(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
