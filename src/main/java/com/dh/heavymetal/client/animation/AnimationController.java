package com.dh.heavymetal.client.animation;

import com.dh.heavymetal.feature.greatsword.GreatswordCombatController;
import com.dh.heavymetal.network.CombatStatePayload.Phase;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.function.Consumer;

public final class AnimationController {
    private static final float WALK_SPEED = 4.3F;
    private static final float SPRINT_SPEED = 5.6F;

    private static final float CROUCH_WALK_SPEED = 1.3F;
    private static final double CROUCH_BLEND_TICKS = 6.0;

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

    private static final double RECOVERY_TAIL_BLEND_TICKS = 10.0;
    private static final double GUARD_TAIL_BLEND_TICKS = 6.0;

    private static final double GUARD_BASH_ENTER_BLEND_TICKS = 2.0;
    private static final double GUARD_BASH_EXIT_BLEND_TICKS = 3.0;

    private static final float PLUNGE_MAX_PITCH = 15.0F;
    private static final double PLUNGE_CAMERA_BLEND_TICKS = 8.0;

    private static final float PLUNGE_SWAY_AMPLITUDE = 2.5F;
    private static final double PLUNGE_SWAY_FREQUENCY = 3.0;
    private static final double PLUNGE_SWAY_BLEND_TICKS = 2.0;

    private static final double HIT_STOP_RATE = 0.15;

    private double hitStopDurationTicks;
    private double hitStopRecoverTicks;

    private double hitStopStartTick = Double.NEGATIVE_INFINITY;
    private double lastSampleTick = Double.NEGATIVE_INFINITY;

    public enum State {
        EQUIP,
        IDLE,
        WALK,
        SPRINT,
        CROUCH_IDLE,
        CROUCH_WALK,
        AIRBORNE,
        ATTACK,
        ATTACK_PREPARE,
        RECOVERY,
        GUARD_ENTER,
        GUARD,
        GUARD_EXIT,
        GUARD_BASH,
        PLUNGE,
        PLUNGE_IMPACT,
        PLUNGE_RECOVERY,
        HEAVY_CHARGE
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

    private double plungeStartTick;
    private State desiredLocomotion = State.IDLE;

    private ViewmodelAnimation.Pose returnPose;
    private double returnBlendTicks;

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

    public void tick(double nowTick, float speed, boolean sprinting, boolean grounded, boolean guarding, boolean crouching) {
        active.updateNotifies(nowTick, notifyHandler);

        if (grounded) {
            moving = moving ? speed > 0.12F : speed > 0.25F;

            lastGroundedLocomotion = getLocomotionState(sprinting, crouching);
            lastGroundedSpeed = speed;
        }

        State desired = grounded || clips.airborne() == null ? lastGroundedLocomotion : State.AIRBORNE;
        desiredLocomotion = desired;
        updateReturnBlend(nowTick);

        if (isPlunging(state)) {
            updatePlungeAnimation(nowTick);
            return;
        }

        if (state == State.ATTACK_PREPARE || state == State.HEAVY_CHARGE || state == State.ATTACK || state == State.RECOVERY || state == State.GUARD_BASH)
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

    public void triggerHitStop(double nowTick, double durationTicks) {
        if (state != State.ATTACK && state != State.GUARD_BASH)
            return;

        double elapsed = nowTick - hitStopStartTick;
        if (elapsed < hitStopDurationTicks + hitStopRecoverTicks)
            return;

        hitStopDurationTicks = durationTicks;
        hitStopRecoverTicks = Math.max(3.0, durationTicks * 1.5);
        hitStopStartTick = Math.max(nowTick, lastSampleTick);
    }

    public double getAnimationTick(double nowTick) {
        double elapsed = nowTick - hitStopStartTick;
        double duration = hitStopDurationTicks + hitStopRecoverTicks;
        if (elapsed <= 0.0 || elapsed >= duration)
            return nowTick;
        if (elapsed <= hitStopDurationTicks)
            return hitStopStartTick + elapsed * HIT_STOP_RATE;

        double lostTicks = hitStopDurationTicks * (1.0 - HIT_STOP_RATE);
        double recoveryElapsed = elapsed - hitStopDurationTicks;
        double recoveryRate = 1.0 + lostTicks / hitStopRecoverTicks;

        return hitStopStartTick + hitStopDurationTicks * HIT_STOP_RATE + recoveryElapsed * recoveryRate;
    }

    public void applyCombatPhase(Phase phase, double nowTick, int elapsedTicks, boolean guarding) {
        switch (phase) {
            case ATTACK_PREPARE -> {
                startAttack(1, nowTick, ATTACK_BLEND_TICKS);
                state = State.ATTACK_PREPARE;
            }

            case ATTACK_01 -> {
                if (state == State.ATTACK_PREPARE) {
                    state = State.ATTACK;

                    double animationStartTick = nowTick - active.getTime(nowTick) * 20.0;
                    weaponTrail.begin(active.clip(), animationStartTick);

                    return;
                }

                startAttack(1, nowTick, ATTACK_BLEND_TICKS);
            }
            case ATTACK_02 -> startAttack(2, nowTick, ATTACK_CHAIN_BLEND_TICKS);
            case AERIAL_ATTACK -> {
                boolean chained = (state == State.ATTACK || state == State.RECOVERY) && attackIndex == 2;
                boolean fromRising = state == State.ATTACK && attackIndex == 4;

                ViewmodelAnimation.Clip clip = chained ? clips.aerialAttackCombo() : clips.aerialAttack();
                double blendTicks = fromRising ? 4.0 : chained ? 3.0 : 2.0;

                startAttack(3, clip, nowTick, blendTicks);
            }
            case RECOVERY_01, RECOVERY_02 -> {
                attackIndex = phase == Phase.RECOVERY_01 ? 1 : 2;
                startRecovery(nowTick);
            }

            case IDLE -> {
                if (state == State.GUARD_BASH) {
                    State next = guarding ? State.GUARD : State.GUARD_EXIT;
                    transitionTo(next, nowTick, GUARD_BASH_EXIT_BLEND_TICKS);
                } else if (state == State.ATTACK_PREPARE || state == State.HEAVY_CHARGE || state == State.ATTACK || state == State.RECOVERY || isPlunging(state)) {
                    attackIndex = 0;
                    transitionTo(desiredLocomotion, nowTick, RECOVERY_EXIT_BLEND_TICKS);
                }
            }

            case GUARD_BASH -> transitionTo(State.GUARD_BASH, nowTick, GUARD_BASH_ENTER_BLEND_TICKS);
            case PLUNGE -> {
                transitionTo(State.PLUNGE, nowTick, 2.0);
                plungeStartTick = nowTick - elapsedTicks;
            }
            case PLUNGE_RECOVERY -> {
                startPlungeRecovery(nowTick, elapsedTicks);
                return;
            }
            case RISING_ATTACK -> startAttack(4, nowTick, 4.0);
            case HEAVY_CHARGE -> transitionTo(State.HEAVY_CHARGE, nowTick, 2.0);
            case HEAVY_ATTACK -> startAttack(5, nowTick, 2.0);
        }

        if (phase != Phase.IDLE && elapsedTicks > 0) {
            active.seekSilently(nowTick, elapsedTicks / 20.0F);
            blendFrom = null;
        }

        if (state == State.ATTACK && (phase == Phase.ATTACK_01
                || phase == Phase.ATTACK_02
                || phase == Phase.AERIAL_ATTACK
                || phase == Phase.RISING_ATTACK
                || phase == Phase.HEAVY_ATTACK))
            weaponTrail.begin(active.clip(), nowTick - elapsedTicks);
    }

    public ViewmodelAnimation.Pose sample(double nowTick) {
        lastSampleTick = Math.max(lastSampleTick, nowTick);
        ViewmodelAnimation.Pose pose = active.sample(getAnimationTick(nowTick));
        if (state == State.PLUNGE)
            pose = applyPlungePose(pose, nowTick);

        if (blendFrom != null && blendDurationTicks > 0.0) {
            float alpha = Mth.clamp((float) ((nowTick - blendStartTick) / blendDurationTicks), 0.0F, 1.0F);
            if (alpha < 1.0F)
                pose = ViewmodelAnimation.Pose.blend(blendFrom, pose, smoothstep(alpha));
        }

        if (returnPose != null && returnBlendTicks > 0.0) {
            double remaining = active.getRemainingTicks(nowTick);
            float alpha = Mth.clamp((float) (1.0 - remaining / returnBlendTicks), 0.0F, 1.0F);
            pose = ViewmodelAnimation.Pose.blend(pose, returnPose, smoothstep(alpha));
        }

        return pose;
    }

    public ViewmodelAnimation.Clips clips() {
        return clips;
    }

    public boolean isLocomotion() {
        return isLocomotion(state);
    }

    public WeaponTrail weaponTrail() {
        return weaponTrail;
    }

    private void transitionTo(State next, double nowTick, double durationTicks) {
        if (state == next)
            return;

        ViewmodelAnimation.Clip clip = getClip(next);
        if (clip != null)
            beginTransition(next, clip, nowTick, durationTicks);
    }

    private void beginTransition(State next, ViewmodelAnimation.Clip clip, double nowTick, double durationTicks) {
        weaponTrail.end(nowTick, getAnimationTick(nowTick));
        active.updateNotifies(nowTick, notifyHandler);

        ViewmodelAnimation.Pose source = sample(nowTick);
        hitStopStartTick = Double.NEGATIVE_INFINITY;
        returnPose = null;
        returnBlendTicks = 0.0;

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
        startAttack(index, clips.attack(index), nowTick, blendTicks);
    }

    private void startAttack(int index, ViewmodelAnimation.Clip clip, double nowTick, double blendTicks) {
        double duration = Math.min(blendTicks, clip.duration() * 5.0);
        beginTransition(State.ATTACK, clip, nowTick, duration);
        attackIndex = index;
    }

    private void startRecovery(double nowTick) {
        ViewmodelAnimation.Clip clip = clips.recovery(attackIndex);
        double blendTicks = Math.min(RECOVERY_ENTER_BLEND_TICKS, clip.duration() * 5.0);
        beginTransition(State.RECOVERY, clip, nowTick, blendTicks);
    }

    private void updateReturnBlend(double currentTick) {
        if (returnPose != null)
            return;

        double blendTicks = switch (state) {
            case RECOVERY -> RECOVERY_TAIL_BLEND_TICKS;
            case GUARD_EXIT -> GUARD_TAIL_BLEND_TICKS;
            case PLUNGE_RECOVERY -> 6.0;
            default -> 0.0;
        };

        if (blendTicks <= 0.0)
            return;

        double remaining = active.getRemainingTicks(currentTick);
        if (remaining <= 0.0 || remaining > blendTicks)
            return;

        ViewmodelAnimation.Clip clip = getClip(desiredLocomotion);
        if (clip == null)
            return;

        returnPose = clip.sample(0.0F);
        returnBlendTicks = remaining;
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
            case GUARD_BASH -> clips.guardBash();
            case PLUNGE -> clips.plungeEnter();
            case PLUNGE_IMPACT -> clips.plungeImpact();
            case PLUNGE_RECOVERY -> clips.plungeRecovery();
            case HEAVY_CHARGE -> clips.heavyCharge();
            case ATTACK_PREPARE, ATTACK, RECOVERY -> throw new IllegalArgumentException("Action clip requires an attack index");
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

    private void startPlungeRecovery(double nowTick, int elapsedTicks) {
        int impactTicks = (int) Math.ceil(clips.plungeImpact().duration() * 20.0);
        if (elapsedTicks < impactTicks) {
            transitionTo(State.PLUNGE_IMPACT, nowTick, 2.0);
            if (elapsedTicks > 0) {
                active.seekSilently(nowTick, elapsedTicks / 20.0F);
                blendFrom = null;
            }

            return;
        }

        transitionTo(State.PLUNGE_RECOVERY, nowTick, 0.0);

        float recoveryTime = (elapsedTicks - impactTicks) / 20.0F;
        active.seekSilently(nowTick, recoveryTime);
        blendFrom = null;
    }

    private void updatePlungeAnimation(double nowTick) {
        if (state == State.PLUNGE_IMPACT && active.isFinished(nowTick))
            transitionTo(State.PLUNGE_RECOVERY, nowTick, 1.0);
    }

    private static boolean isPlunging(State state) {
        return switch (state) {
            case PLUNGE, PLUNGE_IMPACT, PLUNGE_RECOVERY -> true;
            default -> false;
        };
    }

    private ViewmodelAnimation.Pose applyPlungePose(ViewmodelAnimation.Pose pose, double nowTick) {
        double elapsed = nowTick - plungeStartTick - GreatswordCombatController.PLUNGE_WINDUP_TICKS;
        if (elapsed <= 0.0)
            return pose;

        float cameraAlpha = (float) Math.clamp(elapsed / PLUNGE_CAMERA_BLEND_TICKS, 0.0, 1.0);
        float cameraPitch = PLUNGE_MAX_PITCH * smoothstep(cameraAlpha);
        Quaternionf cameraRotation = new Quaternionf(pose.cameraRotation()).rotateX(-cameraPitch * Mth.DEG_TO_RAD).normalize();

        double time = elapsed / 20.0;
        float swayAlpha = (float) Math.clamp(elapsed / PLUNGE_SWAY_BLEND_TICKS, 0.0, 1.0);
        float amplitude = PLUNGE_SWAY_AMPLITUDE * smoothstep(swayAlpha);

        float pitch = sampleSway(time, PLUNGE_SWAY_FREQUENCY, 0.0) * amplitude;
        float yaw = sampleSway(time, PLUNGE_SWAY_FREQUENCY * 0.8, 1.5) * amplitude * 0.4F;
        float roll = sampleSway(time, PLUNGE_SWAY_FREQUENCY * 1.2, 2.8) * amplitude * 0.65F;

        Quaternionf swayRotation = new Quaternionf().rotationYXZ(yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
        Vector3f pivot = pose.rightArm() != null ? new Vector3f(0.0F, 4.0F / 16.0F, 0.0F).rotate(pose.rightArm().rotation()).add(pose.rightArm().position()) : new Vector3f(pose.position());

        return new ViewmodelAnimation.Pose(
                rotateAroundPivot(pose.position(), pivot, swayRotation),
                new Quaternionf(swayRotation).mul(pose.rotation()).normalize(),
                pose.cameraPosition(),
                cameraRotation,
                pose.cameraFovOffset(),
                rotateArm(pose.rightArm(), pivot, swayRotation),
                rotateArm(pose.leftArm(), pivot, swayRotation)
        );
    }

    private static float sampleSway(double time, double frequency, double phase) {
        double angle = time * Math.PI * 2.0 * frequency;
        return (float) (Math.sin(angle + phase) * 0.7 + Math.sin(angle * 0.57 + phase) * 0.3);
    }

    private static Vector3f rotateAroundPivot(Vector3f position, Vector3f pivot, Quaternionf rotation) {
        return new Vector3f(position).sub(pivot).rotate(rotation).add(pivot);
    }

    private static ViewmodelAnimation.ArmPose rotateArm(ViewmodelAnimation.ArmPose arm, Vector3f pivot, Quaternionf rotation) {
        if (arm == null)
            return null;

        return new ViewmodelAnimation.ArmPose(
                rotateAroundPivot(arm.position(), pivot, rotation),
                new Quaternionf(rotation).mul(arm.rotation()).normalize()
        );
    }

    private static float smoothstep(float alpha) {
        return alpha * alpha * (3.0F - 2.0F * alpha);
    }
}
