package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.animation.HitStop;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.animation.WeaponTrail;
import com.dh.heavymetal.client.greatsword.ThirdPersonClips.Clip;
import com.dh.heavymetal.client.greatsword.ThirdPersonClips.Motion;
import com.dh.heavymetal.client.render.HeavyMetalRenderTypes;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.dh.heavymetal.network.CombatStatePayload;
import com.dh.heavymetal.network.CombatStatePayload.Phase;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.Map;

import static com.dh.heavymetal.client.greatsword.ThirdPersonClips.*;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class ThirdPersonAnimation {
    private static final Map<AbstractClientPlayer, ThirdPersonAnimation> PLAYERS = new IdentityHashMap<>();
    private static Vec3 worldCamera;
    private static int frame;
    private static boolean hasBlades;

    final GreatswordPlayerRenderer renderer = new GreatswordPlayerRenderer();
    private final WeaponTrail trail = new WeaponTrail();
    private BladeHistory currentBlade;
    private BladeHistory previousBlade;
    private int capturedFrame = -1;
    private final HitStop hitStop = new HitStop();
    private final float[] from = new float[CHANNELS];
    private final float[] pose = new float[CHANNELS];
    private final float[] returnPose = new float[CHANNELS];

    private Motion motion = Motion.EQUIP;
    private Motion movement = Motion.IDLE;
    private Phase phase = Phase.IDLE;
    private int started;
    private int blendStart;
    private int blendTicks;
    private float lastSample;
    private float motionTime;
    private float lastSwing;
    private int impactTick;
    private float impactStrength;

    ThirdPersonAnimation(int tick) {
        started = tick;
    }

    private static ThirdPersonAnimation getOrCreate(AbstractClientPlayer player) {
        return PLAYERS.computeIfAbsent(player, actor -> new ThirdPersonAnimation(actor.tickCount));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player))
            return;

        if (!canAnimate(player)) {
            PLAYERS.remove(player);
            return;
        }

        ThirdPersonAnimation animation = getOrCreate(player);
        animation.movement = locomotion(player);
        if (animation.phase == Phase.IDLE)
            animation.updateMovement(player);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer player)
            PLAYERS.remove(player);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level)
            PLAYERS.keySet().removeIf(player -> player.level() == level);
    }

    static boolean canAnimate(AbstractClientPlayer player) {
        return GreatswordTwoHanded.canUse(player) && player.isAlive() && !player.isSleeping() && !player.isSpectator();
    }

    static ThirdPersonAnimation get(AbstractClientPlayer player) {
        return PLAYERS.get(player);
    }

    public static void onPhase(AbstractClientPlayer player, CombatStatePayload payload) {
        if (payload.phase() != Phase.IDLE) {
            getOrCreate(player).startAction(payload, player.tickCount);
            return;
        }

        ThirdPersonAnimation animation = PLAYERS.get(player);
        if (animation == null || animation.phase == Phase.IDLE)
            return;

        Motion next = animation.phase == Phase.GUARD_BASH ? Motion.GUARD_EXIT : locomotion(player);
        animation.phase = Phase.IDLE;
        animation.transition(guarding(player) ? Motion.GUARD_IDLE : next, player.tickCount, 0, 5);
    }

    void startAction(CombatStatePayload payload, int tick) {
        if (phase == payload.phase())
            return;

        phase = payload.phase();
        Motion next = switch (phase) {
            case ATTACK_01 -> Motion.ATTACK_01;
            case ATTACK_02 -> Motion.ATTACK_02;
            case RECOVERY_01 -> Motion.RECOVERY_01;
            case RECOVERY_02 -> Motion.RECOVERY_02;
            case RISING_ATTACK -> Motion.RISING_ATTACK;
            case AERIAL_ATTACK -> payload.aerialCombo() ? Motion.AERIAL_ATTACK_COMBO : Motion.AERIAL_ATTACK;
            case PLUNGE -> Motion.PLUNGE;
            case PLUNGE_RECOVERY -> Motion.PLUNGE_RECOVERY;
            case GUARD_BASH -> Motion.GUARD_BASH;
            case IDLE -> throw new IllegalArgumentException("Expected a combat action");
        };

        int blend = switch (phase) {
            case PLUNGE_RECOVERY -> 1;
            case GUARD_BASH, PLUNGE, RECOVERY_01, RECOVERY_02 -> 2;
            case ATTACK_01 -> 5;
            default -> 4;
        };
        transition(next, tick, payload.elapsedTicks(), payload.elapsedTicks() > 0 ? 0 : blend);
    }

    public static void onHit(AbstractClientPlayer player, Phase attack, double duration) {
        ThirdPersonAnimation animation = PLAYERS.get(player);
        if (animation != null && animation.phase == attack)
            animation.hitStop.trigger(Math.max(player.tickCount, animation.lastSample), duration);
    }

    public static void onBlock(AbstractClientPlayer player, float damage) {
        ThirdPersonAnimation animation = PLAYERS.get(player);
        if (animation == null || animation.phase != Phase.IDLE)
            return;

        animation.impactTick = player.tickCount;
        animation.impactStrength = Math.clamp(damage / 6.0F, 0.5F, 1.5F);
    }

    private void updateMovement(AbstractClientPlayer player) {
        int tick = player.tickCount;
        Clip clip = INSTANCE.get(motion);
        if (clip == null)
            return;

        boolean finished = tick - started >= clip.duration();
        if (guarding(player)) {
            if (motion == Motion.GUARD_ENTER && finished)
                transition(Motion.GUARD_IDLE, tick, 0, 2);
            else if (motion != Motion.GUARD_ENTER && motion != Motion.GUARD_IDLE)
                switchGuard(Motion.GUARD_ENTER, tick);
            return;
        }

        if (motion == Motion.GUARD_IDLE || motion == Motion.GUARD_ENTER) {
            switchGuard(Motion.GUARD_EXIT, tick);
            return;
        }
        if ((motion == Motion.EQUIP || motion == Motion.GUARD_EXIT) && !finished)
            return;

        if (movement != motion)
            transition(movement, tick, 0, movement == Motion.AIRBORNE ? 4 : 6);
    }

    private void switchGuard(Motion next, int tick) {
        int elapsed = 0;
        if (motion == Motion.GUARD_ENTER || motion == Motion.GUARD_EXIT) {
            // A quick release or re-press should reverse the current lift instead of replaying it.
            float progress = Math.clamp((tick - started) / INSTANCE.get(motion).duration(), 0.0F, 1.0F);
            elapsed = Math.round((1 - progress) * INSTANCE.get(next).duration());
        }

        transition(next, tick, elapsed, 2);
    }

    private static boolean guarding(AbstractClientPlayer player) {
        return player.isUsingItem() && GreatswordTwoHanded.isGreatsword(player.getUseItem());
    }

    private static Motion locomotion(AbstractClientPlayer player) {
        if (!player.onGround() && !player.isPassenger())
            return Motion.AIRBORNE;

        boolean moving = player.walkAnimation.speed() > 0.04F;
        if (player.isCrouching())
            return moving ? Motion.CROUCH_WALK : Motion.CROUCH_IDLE;
        if (!moving)
            return Motion.IDLE;
        return player.isSprinting() ? Motion.SPRINT : Motion.WALK;
    }

    private void transition(Motion next, int tick, int elapsed, int blend) {
        if (INSTANCE.get(motion) == null)
            blend = 0;
        if (blend > 0)
            System.arraycopy(sample(tick, lastSwing), 0, from, 0, CHANNELS);

        if (trail.current() != null) {
            trail.end(tick, hitStop.sample(tick));
            previousBlade = currentBlade;
            currentBlade = null;
        }
        motion = next;
        started = tick - elapsed;
        ViewmodelAnimation.Clip action = actionClip(next);
        if (action != null && action.blade() != null && action.states().length > 0)
            trail.begin(action, started);
        blendStart = tick;
        blendTicks = blend;
        impactStrength = 0;
        hitStop.reset();
    }

    float[] sample(float tick, float limbSwing) {
        Clip clip = INSTANCE.get(motion);
        if (clip == null)
            return null;

        lastSample = tick;
        lastSwing = limbSwing;
        motionTime = (float) (hitStop.sample(tick) - started);
        clip.sample(sampleTime(motion, clip, motionTime, limbSwing), pose);

        // End in the current gait at the correct step of the walking cycle.
        int tail = switch (motion) {
            case GUARD_EXIT -> 5;
            case EQUIP, RECOVERY_01, RECOVERY_02, PLUNGE_RECOVERY -> 7;
            default -> 0;
        };
        if (movement != Motion.IDLE && tail > 0 && motionTime > clip.duration() - tail) {
            Clip target = INSTANCE.get(movement);
            target.sample(sampleTime(movement, target, 0, limbSwing), returnPose);
            blendTo(returnPose, 1 - (clip.duration() - motionTime) / tail);
        }
        if (blendTicks > 0 && tick - blendStart < blendTicks)
            blendTo(from, 1 - (tick - blendStart) / blendTicks);

        float sinceImpact = tick - impactTick;
        if (impactStrength > 0 && sinceImpact >= 0 && sinceImpact < 7) {
            float recoil = impactStrength * Mth.sin(sinceImpact * 0.9F) * (1 - sinceImpact / 7);
            pose[REACH] -= recoil * 1.35F;
            pose[BLADE_LIFT] += recoil * 8;
            pose[LEAN] -= recoil * 5;
            pose[HEAD_PITCH] -= recoil * 5;
        }
        if (motion == Motion.PLUNGE && motionTime > 13)
            pose[ROLL] += Mth.sin((motionTime - 13) * 0.9F) * 3;

        return pose;
    }

    private static ViewmodelAnimation.Clip actionClip(Motion motion) {
        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (clips == null)
            return null;
        return switch (motion) {
            case ATTACK_01 -> clips.attack();
            case ATTACK_02 -> clips.attack2();
            case AERIAL_ATTACK -> clips.aerialAttack();
            case AERIAL_ATTACK_COMBO -> clips.aerialAttackCombo();
            case RISING_ATTACK -> clips.risingAttack();
            case PLUNGE -> clips.plungeEnter();
            default -> null;
        };
    }

    void captureBlade(Matrix4f transform) {
        if (worldCamera == null || capturedFrame == frame || (trail.current() == null && previousBlade == null))
            return;
        if (capturedFrame != frame - 1) {
            if (currentBlade != null)
                currentBlade.clear();
            previousBlade = null;
        }
        capturedFrame = frame;
        hasBlades = true;
        if (trail.current() != null) {
            if (currentBlade == null)
                currentBlade = new BladeHistory(trail.current().clip().blade());
            currentBlade.record(transform, worldCamera, motionTime / 20);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // Ignore inventory previews and batch the visible players after opaque entity rendering.
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            worldCamera = event.getCamera().getPosition();
            frame++;
            hasBlades = false;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && worldCamera != null) {
            if (hasBlades) {
                MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                for (ThirdPersonAnimation animation : PLAYERS.values()) {
                    if (animation.capturedFrame == frame)
                        animation.renderTrails(event.getPoseStack(), buffers);
                }
                buffers.endBatch(HeavyMetalRenderTypes.WEAPON_TRAIL);
            }
            worldCamera = null;
        }
    }

    private void renderTrails(PoseStack poses, MultiBufferSource buffers) {
        if (previousBlade != null && trail.previous().getTime(lastSample) >= trail.previous().cutoffTime() + WeaponTrail.LIFETIME)
            previousBlade = null;
        if (previousBlade != null && previousBlade.prepare(worldCamera))
            GreatswordTrailRenderer.renderTrack(poses, buffers, trail.previous(), lastSample, previousBlade.firstTime(), previousBlade.lastTime(), previousBlade);
        if (currentBlade != null && currentBlade.prepare(worldCamera))
            GreatswordTrailRenderer.renderTrack(poses, buffers, trail.current(), started + (double) motionTime, currentBlade.firstTime(), currentBlade.lastTime(), currentBlade);
    }

    private void blendTo(float[] target, float progress) {
        float t = Math.clamp(progress, 0.0F, 1.0F);
        float weight = t * t * (3 - 2 * t);
        for (int i = 1; i < CHANNELS; i++)
            pose[i] = Mth.lerp(weight, pose[i], target[i]);
    }

    private static float sampleTime(Motion motion, Clip clip, float elapsed, float limbSwing) {
        return switch (motion) {
            case WALK, SPRINT, CROUCH_WALK -> (limbSwing * 0.6662F / Mth.TWO_PI % 1.0F) * clip.duration();
            case IDLE, CROUCH_IDLE, GUARD_IDLE -> elapsed % clip.duration();
            default -> elapsed;
        };
    }
}
