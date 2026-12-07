package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.feature.greatsword.aerial.PlungeMotion;
import com.dh.heavymetal.feature.greatsword.enchantment.GreatswordEnchantments;
import com.dh.heavymetal.network.CombatStatePayload;
import com.dh.heavymetal.network.HitFeedbackPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GreatswordCombatController {
    public static final int INPUT_BUFFER_TICKS = 16;
    public static final int RECOVERY_CHAIN_TICKS = 6;
    public static final int RECOVERY_CANCEL_TICKS = 10;
    public static final int AERIAL_CHAIN_TICKS = 16;
    public static final int AERIAL_BUFFER_TICK = GreatswordAttack.SECOND.getSwingStartTick();
    public static final int AERIAL_CHAIN_START_TICK = GreatswordAttack.SECOND.getSwingEndTick() + 1;

    private static final double WINDUP_MOVEMENT = 0.75;
    private static final double SWING_MOVEMENT = 0.55;
    private static final double FOLLOW_THROUGH_MOVEMENT = 0.75;
    private static final double RECOVERY_MOVEMENT = 0.85;

    public static final int PLUNGE_BUFFER_TICK = GreatswordAttack.AERIAL.getSwingStartTick();
    public static final int PLUNGE_CHAIN_TICK = 20;

    private static final int PLUNGE_WINDUP_TICKS = 12;
    public static final int PLUNGE_RECOVERY_TICKS = 34;
    private static final int PLUNGE_TIMEOUT_TICKS = 100;

    private boolean plungeLandingHit;
    private Vec3 plungeLandingPosition;

    private enum State {
        IDLE,
        ATTACK,
        RECOVERY,
        PLUNGE_WINDUP,
        PLUNGE,
        PLUNGE_RECOVERY
    }

    private State state = State.IDLE;
    private GreatswordAttack attack;
    private GreatswordAim rotationAnchor;
    private PlungeMotion plungeMotion;

    private int startTick;
    private boolean attackQueued;
    private boolean swingSoundPlayed;
    private boolean hitExecuted;
    private boolean cancelled;

    private int lastProcessedTick = Integer.MIN_VALUE;

    private ItemStack weapon;

    public void tick(ServerPlayer player) {
        if (state == State.IDLE)
            return;
        if (lastProcessedTick == player.tickCount)
            return;

        lastProcessedTick = player.tickCount;

        if (state == State.PLUNGE_WINDUP || state == State.PLUNGE || state == State.PLUNGE_RECOVERY) {
            tickPlunge(player);
            return;
        }

        if (!cancelled && (!GreatswordCombat.canAttack(player) || player.getMainHandItem() != weapon)) {
            cancelled = true;
            attackQueued = false;

            sendPhase(player, CombatStatePayload.Phase.IDLE);
        }

        int elapsed = player.tickCount - startTick;
        updateRotationAnchor(player, elapsed);

        if (state == State.ATTACK) {
            if (!cancelled && !swingSoundPlayed && elapsed >= attack.getSwingSoundTick()) {
                swingSoundPlayed = true;
                GreatswordSounds.SWING.play(player);
            }

            if (!hitExecuted && elapsed >= attack.hitTick) {
                hitExecuted = true;
                if (!cancelled) {
                    int hitCount = GreatswordHitbox.attack(player, attack, getAttackAim(player));
                    if (hitCount > 0)
                        onSuccessfulHit(player, hitCount);
                }
            }

            if (!cancelled && attack == GreatswordAttack.SECOND && attackQueued) {
                if (player.onGround()) {
                    attackQueued = false;
                } else if (elapsed >= AERIAL_CHAIN_START_TICK) {
                    attackQueued = false;
                    if (AerialMotion.start(player)) {
                        startAttack(player, GreatswordAttack.AERIAL);
                        return;
                    }
                }
            }

            if (!cancelled && attack == GreatswordAttack.AERIAL && attackQueued && elapsed >= PLUNGE_CHAIN_TICK) {
                attackQueued = false;
                if (tryStartPlunge(player))
                    return;
            }

            if (elapsed >= attack.durationTicks) {
                if (attack == GreatswordAttack.AERIAL)
                    finishRecovery(player);
                else if (player.onGround() && attackQueued && attack == GreatswordAttack.FIRST && !cancelled)
                    startAttack(player, GreatswordAttack.SECOND);
                else
                    startRecovery(player);
            }

            return;
        }

        if (state == State.RECOVERY && elapsed >= attack.recoveryTicks)
            finishRecovery(player);
    }

    void discardPlunge() {
        if (plungeMotion == null)
            return;

        plungeMotion.releaseAll();
        plungeMotion = null;
    }

    private void tickPlunge(ServerPlayer player) {
        if (!canContinuePlunge(player)) {
            finishRecovery(player);
            return;
        }

        int elapsed = player.tickCount - startTick;

        if (state == State.PLUNGE_RECOVERY) {
            if (elapsed >= PLUNGE_RECOVERY_TICKS)
                finishRecovery(player);

            return;
        }

        if (!isValidPlungeEnvironment(player)) {
            finishRecovery(player);
            return;
        }

        if (state == State.PLUNGE_WINDUP) {
            if (player.onGround()) {
                finishRecovery(player);
                return;
            }

            if (elapsed >= PLUNGE_WINDUP_TICKS) {
                if (!AerialMotion.releasePlunge(player)) {
                    finishRecovery(player);
                    return;
                }

                plungeMotion = PlungeMotion.capture(player);
                state = State.PLUNGE;
                startTick = player.tickCount;
            }

            return;
        }

        if (player.onGround()) {
            resolvePlungeLanding(player);
            return;
        }

        if (elapsed >= PLUNGE_TIMEOUT_TICKS) {
            finishRecovery(player);
            return;
        }

        if (plungeMotion != null)
            plungeMotion.tick(player);
    }

    private boolean canContinuePlunge(ServerPlayer player) {
        return GreatswordCombat.canAttack(player)
                && player.getMainHandItem() == weapon
                && GreatswordEnchantments.hasPlungeAttack(player);
    }

    private static boolean isValidPlungeEnvironment(ServerPlayer player) {
        return !player.isInWater()
                && !player.isInLava()
                && !player.isPassenger()
                && !player.isFallFlying()
                && !player.onClimbable()
                && !player.getAbilities().flying
                && !player.isNoGravity();
    }

    private boolean resolvePlungeLanding(ServerPlayer player) {
        if (state != State.PLUNGE || plungeMotion == null)
            return false;
        if (!canContinuePlunge(player) || !isValidPlungeEnvironment(player))
            return false;

        state = State.PLUNGE_RECOVERY;
        startTick = player.tickCount;

        int hitCount = plungeMotion.beginImpact(player);
        plungeLandingHit = hitCount > 0;
        plungeLandingPosition = player.position();

        GreatswordSounds.playPlungeImpact(player, plungeMotion.getFallDistance());
        GreatswordImpactEffects.spawnPlungeImpact(player);

        discardPlunge();
        sendPhase(player, CombatStatePayload.Phase.PLUNGE_RECOVERY);

        return plungeLandingHit;
    }

    public boolean tryNegatePlungeFall(ServerPlayer player) {
        if (state == State.PLUNGE)
            resolvePlungeLanding(player);

        if (state != State.PLUNGE_RECOVERY || !plungeLandingHit || plungeLandingPosition == null)
            return false;

        int elapsed = player.tickCount - startTick;
        if (elapsed > 1 || player.position().distanceToSqr(plungeLandingPosition) > 0.25)
            return false;

        plungeLandingHit = false;
        plungeLandingPosition = null;

        return true;
    }

    private boolean tryStartPlunge(ServerPlayer player) {
        if (!AerialMotion.tryPreparePlunge(player))
            return false;

        state = State.PLUNGE_WINDUP;
        startTick = player.tickCount;
        attackQueued = false;
        rotationAnchor = null;
        plungeLandingHit = false;
        plungeLandingPosition = null;

        sendPhase(player, CombatStatePayload.Phase.PLUNGE);

        return true;
    }

    private boolean canChainAerial(ServerPlayer player) {
        return state == State.RECOVERY
                && attack == GreatswordAttack.SECOND
                && !cancelled
                && !player.onGround()
                && player.getMainHandItem() == weapon
                && GreatswordEnchantments.hasAerialAttack(player)
                && player.tickCount - startTick < AERIAL_CHAIN_TICKS;
    }

    public boolean canCancelRecovery(ServerPlayer player) {
        if (state != State.RECOVERY || cancelled || attack == null)
            return false;

        if (player.getMainHandItem() != weapon)
            return false;

        int elapsed = player.tickCount - startTick;
        int remaining = attack.recoveryTicks - elapsed;

        return remaining <= RECOVERY_CANCEL_TICKS;
    }

    private GreatswordAim getAttackAim(ServerPlayer player) {
        if (rotationAnchor == null)
            return new GreatswordAim(player.getYRot(), player.getXRot());

        return rotationAnchor.clamp(player.getYRot(), player.getXRot());
    }

    private void updateRotationAnchor(ServerPlayer player, int elapsed) {
        if (cancelled || state != State.ATTACK || !attack.isSwinging(elapsed)) {
            rotationAnchor = null;
            return;
        }

        if (rotationAnchor == null)
            rotationAnchor = new GreatswordAim(player.getYRot(), player.getXRot());
    }

    public double getMovementMultiplier(ServerPlayer player) {
        if (state == State.PLUNGE_WINDUP || state == State.PLUNGE)
            return 0.2;
        if (state == State.PLUNGE_RECOVERY)
            return 0.5;
        if (state == State.IDLE || cancelled || attack == null || attack == GreatswordAttack.AERIAL)
            return 1.0;

        int elapsed = Math.max(0, player.tickCount - startTick);
        return switch (state) {
            case ATTACK -> {
                if (elapsed < attack.getSwingStartTick())
                    yield WINDUP_MOVEMENT;
                if (attack.isSwinging(elapsed))
                    yield SWING_MOVEMENT;

                yield FOLLOW_THROUGH_MOVEMENT;
            }

            case RECOVERY -> elapsed < attack.recoveryTicks / 2 ? RECOVERY_MOVEMENT : 1.0;
            case PLUNGE_WINDUP, PLUNGE -> 0.2;
            case PLUNGE_RECOVERY -> 0.5;
            case IDLE -> 1.0;
        };
    }

    private void onSuccessfulHit(ServerPlayer player, int hitCount) {
        int attackIndex = switch (attack) {
            case FIRST -> 1;
            case SECOND -> 2;
            case AERIAL -> HitFeedbackPayload.AERIAL;
        };

        GreatswordSounds.playImpact(player, attack);
        PacketDistributor.sendToPlayer(player, new HitFeedbackPayload(attackIndex, hitCount));
    }

    public void requestAttack(ServerPlayer player) {
        if (!GreatswordCombat.canAttack(player))
            return;

        if (cancelled && state != State.IDLE)
            return;

        int elapsed = player.tickCount - startTick;
        switch (state) {
            case IDLE -> startReadyAttack(player);

            case ATTACK -> {
                if (player.onGround() && attack == GreatswordAttack.FIRST && attack.durationTicks - elapsed <= INPUT_BUFFER_TICKS)
                    attackQueued = true;
                else if (attack == GreatswordAttack.SECOND && !player.onGround() && elapsed >= AERIAL_BUFFER_TICK && GreatswordEnchantments.hasAerialAttack(player))
                    attackQueued = true;
                else if (attack == GreatswordAttack.AERIAL && !player.onGround() && elapsed >= PLUNGE_BUFFER_TICK && GreatswordEnchantments.hasPlungeAttack(player))
                    attackQueued = true;
            }

            case PLUNGE_WINDUP, PLUNGE, PLUNGE_RECOVERY -> { }

            case RECOVERY -> {
                if (canChainAerial(player)) {
                    if (AerialMotion.start(player))
                        startAttack(player, GreatswordAttack.AERIAL);
                } else if (player.onGround() && attack == GreatswordAttack.FIRST && elapsed < RECOVERY_CHAIN_TICKS)
                    startAttack(player, GreatswordAttack.SECOND);
                else if (canCancelRecovery(player))
                    startReadyAttack(player);
            }
        }
    }

    public boolean tryCancelRecovery(ServerPlayer player) {
        if (!canCancelRecovery(player))
            return false;

        finishRecovery(player);
        return true;
    }

    private void finishRecovery(ServerPlayer player) {
        AerialMotion.cancelPlungePreparation(player);
        discardPlunge();

        plungeMotion = null;

        state = State.IDLE;
        attack = null;
        weapon = null;
        rotationAnchor = null;

        attackQueued = false;
        hitExecuted = false;
        cancelled = false;
        swingSoundPlayed = false;
        plungeLandingHit = false;
        plungeLandingPosition = null;

        sendPhase(player, CombatStatePayload.Phase.IDLE);
    }

    private void sendPhase(ServerPlayer player, CombatStatePayload.Phase phase) {
        PacketDistributor.sendToPlayer(player, new CombatStatePayload(phase));
    }

    private void startAttack(ServerPlayer player, GreatswordAttack attack) {
        this.attack = attack;
        this.startTick = player.tickCount;
        this.weapon = player.getMainHandItem();

        state = State.ATTACK;
        attackQueued = false;
        hitExecuted = false;
        cancelled = false;
        rotationAnchor = null;
        swingSoundPlayed = false;

        sendPhase(player, switch (attack) {
            case FIRST -> CombatStatePayload.Phase.ATTACK_01;
            case SECOND -> CombatStatePayload.Phase.ATTACK_02;
            case AERIAL -> CombatStatePayload.Phase.AERIAL_ATTACK;
        });
    }

    private void startReadyAttack(ServerPlayer player) {
        if (player.onGround() || !GreatswordEnchantments.hasAerialAttack(player)) {
            startAttack(player, GreatswordAttack.FIRST);
            return;
        }

        if (AerialMotion.start(player))
            startAttack(player, GreatswordAttack.AERIAL);
    }

    private void startRecovery(ServerPlayer player) {
        state = State.RECOVERY;
        startTick = player.tickCount;
        attackQueued = false;
        rotationAnchor = null;

        if (!cancelled)
            sendPhase(player, attack == GreatswordAttack.FIRST ? CombatStatePayload.Phase.RECOVERY_01 : CombatStatePayload.Phase.RECOVERY_02);
    }

    public boolean isIdle() {
        return state == State.IDLE;
    }
}