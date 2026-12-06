package com.dh.heavymetal.client.animation;

import com.dh.heavymetal.network.CombatStatePayload.Phase;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

public final class AnimationController {
    private static final float WALK_SPEED = 4.3F;
    private static final float SPRINT_SPEED = 5.6F;

    private static final float CROUCH_WALK_SPEED = 1.3F;
    private static final double CROUCH_BLEND_TICKS = 8.0;

    private static final double ATTACK_BLEND_TICKS = 8.0;
    private static final double LOCOMOTION_BLEND_TICKS = 6.0;
    private static final double SPRINT_BLEND_TICKS = 12.0;

    private static final double ATTACK_CHAIN_BLEND_TICKS = 4.0;
    private static final double RECOVERY_ENTER_BLEND_TICKS = 4.0;
    private static final double RECOVERY_EXIT_BLEND_TICKS = 6.0;

    private static final double GUARD_ENTER_BLEND_TICKS = 3.0;
    private static final double GUARD_IDLE_BLEND_TICKS = 3.0;
    private static final double GUARD_EXIT_BLEND_TICKS = 3.0;
    private static final double GUARD_LOCOMOTION_BLEND_TICKS = 3.0;

    public enum State {
        EQUIP,
        IDLE,
        WALK,
        SPRINT,
        CROUCH_IDLE,
        CROUCH_WALK,
        AIRBORNE,
        ATTACK,
        RECOVERY,
        GUARD_ENTER,
        GUARD,
        GUARD_EXIT
    }

    private final ViewmodelAnimation.Clips clips;
    private final Consumer<ViewmodelAnimation.Notify> notifyHandler;

    private final WeaponTrail weaponTrail = new WeaponTrail();

    private State state;
    private AnimationPlayer active;

    private State lastGroundedLocomotion = State.IDLE;
    private float lastGroundedSpeed;

    private ViewmodelAnimation.Pose blendFrom;
    private double blendStartTick;
    private double blendDurationTicks;

    private boolean moving;

    private int attackIndex;

    public AnimationController(ViewmodelAnimation.Clips clips, double nowTick, Consumer<ViewmodelAnimation.Notify> notifyHandler) {
        this.clips = clips;
        this.notifyHandler = notifyHandler;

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
            case CROUCH_IDLE -> clips.crouchIdle();
            case CROUCH_WALK -> clips.crouchWalk();
            case AIRBORNE -> clips.airborne();
            case GUARD_ENTER -> clips.guardEnter();
            case GUARD -> clips.guard();
            case GUARD_EXIT -> clips.guardExit();
            case ATTACK, RECOVERY -> throw new IllegalArgumentException("Action clip requires an attack index");
        };
    }

    private static boolean isLooping(State state) {
        return isLocomotion(state) || state == State.GUARD;
    }

    private static boolean isLocomotion(State state) {
        return switch (state) {
            case IDLE, WALK, SPRINT, CROUCH_IDLE, CROUCH_WALK, AIRBORNE -> true;
            default -> false;
        };
    }

    private static boolean isGait(State state) {
        return state == State.WALK || state == State.SPRINT || state == State.CROUCH_WALK;
    }

    private static boolean isCrouch(State state) {
        return state == State.CROUCH_IDLE || state == State.CROUCH_WALK;
    }

    private void transitionTo(State next, double nowTick, double durationTicks) {
        if (state == next)
            return;

        ViewmodelAnimation.Clip clip = getClip(next);
        if (clip != null)
            beginTransition(next, clip, nowTick, durationTicks);
    }

    private void beginTransition(State next, ViewmodelAnimation.Clip clip, double nowTick, double durationTicks) {
        weaponTrail.end(nowTick);
        active.updateNotifies(nowTick, notifyHandler);

        ViewmodelAnimation.Pose source = sample(nowTick);
        AnimationPlayer target = new AnimationPlayer(clip, nowTick, isLooping(next));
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
    }

    private void startRecovery(double nowTick) {
        ViewmodelAnimation.Clip clip = clips.recovery(attackIndex);
        double blendTicks = Math.min(RECOVERY_ENTER_BLEND_TICKS, clip.duration() * 5.0);
        beginTransition(State.RECOVERY, clip, nowTick, blendTicks);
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

    public void tick(double nowTick, float speed, boolean sprinting, boolean grounded, boolean guarding, boolean crouching) {
        active.updateNotifies(nowTick, notifyHandler);

        if (grounded) {
            moving = moving ? speed > 0.12F : speed > 0.25F;

            lastGroundedLocomotion = getLocomotionState(sprinting, crouching);
            lastGroundedSpeed = speed;
        }

        State desired = grounded || clips.airborne() == null ? lastGroundedLocomotion : State.AIRBORNE;
        if (state == State.ATTACK || state == State.RECOVERY)
            return;

        if (updateGuard(nowTick, guarding, desired))
            return;

        if (!isLocomotion(state) && !active.isFinished(nowTick))
            return;

        if (state != desired) {
            double blendTicks;
            if (desired == State.AIRBORNE)
                blendTicks = 5.0;
            else if (state == State.AIRBORNE)
                blendTicks = 6.0;
            else if (isCrouch(state) != isCrouch(desired))
                blendTicks = CROUCH_BLEND_TICKS;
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
            case CROUCH_WALK -> Math.clamp(locomotionSpeed / CROUCH_WALK_SPEED, 0.35F, 2.0F);
            default -> 1.0F;
        };

        float rate = Mth.lerp(0.35F, active.playbackRate(), targetRate);
        active.setPlaybackRate(nowTick, rate);
    }

    private boolean updateGuard(double nowTick, boolean guarding, State desired) {
        if (guarding) {
            if (state == State.GUARD_ENTER) {
                if (active.isFinished(nowTick))
                    transitionTo(State.GUARD, nowTick, GUARD_IDLE_BLEND_TICKS);
            } else if (state != State.GUARD)
                transitionTo(State.GUARD_ENTER, nowTick, GUARD_ENTER_BLEND_TICKS);

            return true;
        }

        if (state == State.GUARD_ENTER || state == State.GUARD) {
            transitionTo(State.GUARD_EXIT, nowTick, GUARD_EXIT_BLEND_TICKS);
            return true;
        }

        if (state == State.GUARD_EXIT) {
            if (active.isFinished(nowTick))
                transitionTo(desired, nowTick, GUARD_LOCOMOTION_BLEND_TICKS);

            return true;
        }

        return false;
    }

    private State getLocomotionState(boolean sprinting, boolean crouching) {
        if (crouching)
            return moving ? State.CROUCH_WALK : State.CROUCH_IDLE;
        if (!moving)
            return State.IDLE;
        if (sprinting && clips.sprint() != null)
            return State.SPRINT;
        if (clips.walk() != null)
            return State.WALK;

        return State.IDLE;
    }

    public void applyCombatPhase(Phase phase, double nowTick, int elapsedTicks) {
        switch (phase) {
            case ATTACK_01 -> startAttack(1, nowTick, ATTACK_BLEND_TICKS);
            case ATTACK_02 -> startAttack(2, nowTick, ATTACK_CHAIN_BLEND_TICKS);
            case RECOVERY_01, RECOVERY_02 -> {
                attackIndex = phase == Phase.RECOVERY_01 ? 1 : 2;
                startRecovery(nowTick);
            }

            case IDLE -> {
                if (state == State.ATTACK || state == State.RECOVERY) {
                    attackIndex = 0;
                    transitionTo(lastGroundedLocomotion, nowTick, RECOVERY_EXIT_BLEND_TICKS);
                }
            }
        }

        if (phase != Phase.IDLE && elapsedTicks > 0) {
            active.seekSilently(nowTick, elapsedTicks / 20.0F);
            blendFrom = null;
        }

        if (state == State.ATTACK && (phase == Phase.ATTACK_01 || phase == Phase.ATTACK_02))
            weaponTrail.begin(active.clip(), nowTick - elapsedTicks);
    }

    public WeaponTrail weaponTrail() {
        return weaponTrail;
    }
}
