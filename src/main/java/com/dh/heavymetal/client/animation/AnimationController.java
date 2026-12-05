package com.dh.heavymetal.client.animation;

import net.minecraft.util.Mth;

import java.util.function.Consumer;

public final class AnimationController {
    private static final float WALK_SPEED = 4.3F;
    private static final float SPRINT_SPEED = 5.6F;

    private static final double ATTACK_BLEND_TICKS = 8.0;
    private static final double LOCOMOTION_BLEND_TICKS = 6.0;
    private static final double SPRINT_BLEND_TICKS = 12.0;

    private static final double INPUT_BUFFER_TICKS = 10.0;
    private static final double RECOVERY_CHAIN_TICKS = 6.0;
    private static final double ATTACK_CHAIN_BLEND_TICKS = 4.0;
    private static final double RECOVERY_ENTER_BLEND_TICKS = 4.0;
    private static final double RECOVERY_EXIT_BLEND_TICKS = 6.0;

    public enum State {
        EQUIP,
        IDLE,
        WALK,
        SPRINT,
        AIRBORNE,
        ATTACK,
        RECOVERY
    }

    private final ViewmodelAnimation.Clips clips;
    private final Consumer<ViewmodelAnimation.Notify> notifyHandler;
    private final Consumer<AnimationPlayer.WindowSlice> stateHandler;

    private State state;
    private AnimationPlayer active;

    private State lastGroundedLocomotion = State.IDLE;
    private float lastGroundedSpeed;

    private ViewmodelAnimation.Pose blendFrom;
    private double blendStartTick;
    private double blendDurationTicks;

    private boolean moving;

    private int attackIndex;
    private boolean attackQueued;

    public AnimationController(ViewmodelAnimation.Clips clips, double nowTick, Consumer<ViewmodelAnimation.Notify> notifyHandler, Consumer<AnimationPlayer.WindowSlice> stateHandler) {
        this.clips = clips;
        this.notifyHandler = notifyHandler;
        this.stateHandler = stateHandler;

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
            case AIRBORNE -> clips.airborne();
            case ATTACK, RECOVERY -> throw new IllegalArgumentException("Action clip requires an attack index");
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
        if (clip != null)
            beginTransition(next, clip, nowTick, durationTicks);
    }

    private void beginTransition(State next, ViewmodelAnimation.Clip clip, double nowTick, double durationTicks) {
        active.updateEvents(nowTick, notifyHandler, stateHandler);

        ViewmodelAnimation.Pose source = sample(nowTick);
        AnimationPlayer target = new AnimationPlayer(clip, nowTick, isLocomotion(next));
        if (isGait(state) && isGait(next) && active.clip().duration() > 0.0F) {
            float phase = active.getTime(nowTick) / active.clip().duration();
            target.seek(nowTick, phase * clip.duration());
        }

        blendFrom = source;
        blendStartTick = nowTick;
        blendDurationTicks = durationTicks;

        active = target;
        state = next;
    }

    private void startAttack(int index, double nowTick, double blendTicks) {
        ViewmodelAnimation.Clip clip = clips.attack(index);
        double duration = Math.min(blendTicks, clip.duration() * 5.0);
        beginTransition(State.ATTACK, clip, nowTick, duration);

        attackIndex = index;
        attackQueued = false;
    }

    private void startRecovery(double nowTick) {
        ViewmodelAnimation.Clip clip = clips.recovery(attackIndex);
        double blendTicks = Math.min(RECOVERY_ENTER_BLEND_TICKS, clip.duration() * 5.0);
        beginTransition(State.RECOVERY, clip, nowTick, blendTicks);

        attackQueued = false;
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
        active.updateEvents(nowTick, notifyHandler, stateHandler);

        if (grounded) {
            moving = moving ? speed > 0.12f : speed > 0.25f;

            lastGroundedLocomotion = getLocomotionState(sprinting);
            lastGroundedSpeed = speed;
        }

        State desired = grounded || clips.airborne() == null ? lastGroundedLocomotion : State.AIRBORNE;
        if (state == State.ATTACK) {
            if (!active.isFinished(nowTick))
                return;

            if (attackIndex == 1 && attackQueued)
                startAttack(2, nowTick, ATTACK_CHAIN_BLEND_TICKS);
            else
                startRecovery(nowTick);

            return;
        }

        if (state == State.RECOVERY) {
            if (!active.isFinished(nowTick))
                return;

            attackIndex = 0;
            transitionTo(desired, nowTick, RECOVERY_EXIT_BLEND_TICKS);
        }

        if (!isLocomotion(state) && !active.isFinished(nowTick))
            return;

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
            case WALK -> Math.clamp(locomotionSpeed / WALK_SPEED, 0.35f, 2.0f);
            case SPRINT -> Math.clamp(locomotionSpeed / SPRINT_SPEED, 0.35f, 2.0f);
            default -> 1.0f;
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
        if (state == State.ATTACK) {
            if (attackIndex == 2 || attackQueued)
                return false;

            if (active.isFinished(nowTick)) {
                startAttack(2, nowTick, ATTACK_CHAIN_BLEND_TICKS);
                return true;
            }

            if (active.getRemainingTicks(nowTick) <= INPUT_BUFFER_TICKS) {
                attackQueued = true;
                return true;
            }

            return false;
        }

        if (state == State.RECOVERY && !active.isFinished(nowTick)) {
            if (attackIndex != 1)
                return false;

            double elapsedTicks = active.getTime(nowTick) * 20.0;
            if (elapsedTicks >= RECOVERY_CHAIN_TICKS)
                return false;

            startAttack(2, nowTick, ATTACK_CHAIN_BLEND_TICKS);
            return true;
        }

        startAttack(1, nowTick, ATTACK_BLEND_TICKS);
        return true;
    }
}
