package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

public final class AnimationController {
    private static final float WALK_SPEED = 4.3F;
    private static final float SPRINT_SPEED = 5.6F;

    private static final double ATTACK_BLEND_TICKS = 8.0;
    private static final double LOCOMOTION_BLEND_TICKS = 6.0;
    private static final double SPRINT_BLEND_TICKS = 12.0;

    public enum State {
        EQUIP,
        IDLE,
        WALK,
        SPRINT,
        AIRBORNE,
        ATTACK
    }

    private final ViewmodelAnimation.Clips clips;

    private State state;
    private AnimationPlayer active;

    private State lastGroundedLocomotion = State.IDLE;
    private float lastGroundedSpeed;

    private ViewmodelAnimation.Pose blendFrom;
    private double blendStartTick;
    private double blendDurationTicks;

    private boolean moving;

    public AnimationController(ViewmodelAnimation.Clips clips, double nowTick) {
        this.clips = clips;
        if (clips.equip() != null && clips.equip().duration() > 0.0f) {
            state = State.EQUIP;
            active = new AnimationPlayer(clips.equip(), nowTick, false);
        } else {
            state = State.IDLE;
            active = new AnimationPlayer(clips.idle(), nowTick, true);
        }
    }

    public ViewmodelAnimation.Clips clips() {
        return clips;
    }

    public State getState() {
        return state;
    }

    private ViewmodelAnimation.Clip getClip(State state) {
        return switch (state) {
            case EQUIP -> clips.equip();
            case IDLE -> clips.idle();
            case WALK -> clips.walk();
            case SPRINT -> clips.sprint();
            case ATTACK -> clips.attack();
            case AIRBORNE -> clips.airborne();
        };
    }

    private static boolean isLocomotion(State state) {
        return state == State.IDLE || state == State.WALK || state == State.SPRINT || state == State.AIRBORNE;
    }

    private static boolean isGait(State state) {
        return state == State.WALK || state == State.SPRINT;
    }

    private void transitionTo(State next, double nowTick, double durationTicks) {
        if (state == next)
            return;

        ViewmodelAnimation.Clip clip = getClip(next);
        if (clip == null)
            return;

        ViewmodelAnimation.Pose source = sample(nowTick);
        AnimationPlayer target = new AnimationPlayer(clip, nowTick, isLocomotion(next));

        if (isGait(state) && isGait(next) && active.clip().duration() > 0.0f) {
            float phase = active.getTime(nowTick) / active.clip().duration();
            target.seek(nowTick, phase * clip.duration());
        }

        blendFrom = source;
        blendStartTick = nowTick;
        blendDurationTicks = durationTicks;

        active = target;
        state = next;
    }

    public ViewmodelAnimation.Pose sample(double nowTick) {
        ViewmodelAnimation.Pose target = active.sample(nowTick);
        if (blendFrom == null || blendDurationTicks <= 0.0)
            return target;

        float alpha = Mth.clamp((float) ((nowTick - blendStartTick) / blendDurationTicks), 0.0f, 1.0f);
        if (alpha >= 1.0f)
            return target;

        alpha = alpha * alpha * (3.0f - 2.0f * alpha);
        return ViewmodelAnimation.Pose.blend(blendFrom, target, alpha);
    }

    public void tick(double nowTick, float speed, boolean sprinting, boolean grounded) {
        if (grounded) {
            moving = moving ? speed > 0.12F : speed > 0.25F;
            lastGroundedLocomotion = getLocomotionState(sprinting);
            lastGroundedSpeed = speed;
        }

        if (!isLocomotion(state) && !active.isFinished(nowTick))
            return;

        State desired = grounded || clips.airborne() == null ? lastGroundedLocomotion : State.AIRBORNE;
        if (state != desired) {
            double blendTicks;
            if (desired == State.AIRBORNE)
                blendTicks = 5.0;
            else if (state == State.AIRBORNE)
                blendTicks = 6.0;
            else if (isGait(state) && isGait(desired))
                blendTicks = SPRINT_BLEND_TICKS;
            else
                blendTicks = LOCOMOTION_BLEND_TICKS;

            transitionTo(desired, nowTick, blendTicks);
        }

        float locomotionSpeed = grounded ? speed : lastGroundedSpeed;
        float targetRate = switch (state) {
            case WALK -> Math.clamp(locomotionSpeed / WALK_SPEED, 0.35F, 2.0F);
            case SPRINT -> Math.clamp(locomotionSpeed / SPRINT_SPEED, 0.35F, 2.0F);
            default -> 1.0F;
        };

        float rate = Mth.lerp(0.35F, active.playbackRate(), targetRate);
        active.setPlaybackRate(nowTick, rate);
    }

    private State getLocomotionState(boolean sprinting) {
        if (!moving)
            return State.IDLE;
        if (sprinting && clips.sprint() != null)
            return State.SPRINT;
        if (clips.walk() != null)
            return State.WALK;

        return State.IDLE;
    }

    public boolean requestAttack(double nowTick) {
        if (clips.attack().duration() <= 0.0f)
            return false;

        if (state == State.ATTACK) {
            if (!active.isFinished(nowTick))
                return false;

            transitionTo(State.IDLE, nowTick, LOCOMOTION_BLEND_TICKS);
        }

        double blendTicks = Math.min(ATTACK_BLEND_TICKS, clips.attack().duration() * 5.0);
        transitionTo(State.ATTACK, nowTick, blendTicks);

        return true;
    }
}
