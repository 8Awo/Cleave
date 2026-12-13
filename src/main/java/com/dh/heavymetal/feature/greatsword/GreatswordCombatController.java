package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.feature.greatsword.aerial.PlungeMotion;
import com.dh.heavymetal.feature.greatsword.aerial.RisingMotion;
import com.dh.heavymetal.feature.greatsword.enchantment.GreatswordEnchantments;
import com.dh.heavymetal.network.CombatStatePayload;
import com.dh.heavymetal.network.HitFeedbackPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public final class GreatswordCombatController {
    public static final int INPUT_BUFFER_TICKS = 16;
    public static final int RECOVERY_CHAIN_TICKS = 6;
    public static final int RECOVERY_CANCEL_TICKS = 14;
    public static final int AERIAL_CHAIN_TICKS = 16;
    public static final int AERIAL_BUFFER_TICK = GreatswordAttack.SECOND.getSwingStartTick();
    public static final int AERIAL_CHAIN_START_TICK = GreatswordAttack.SECOND.getSwingEndTick() + 1;

    private static final double WINDUP_MOVEMENT = 0.75;
    private static final double SWING_MOVEMENT = 0.55;
    private static final double FOLLOW_THROUGH_MOVEMENT = 0.75;
    private static final double RECOVERY_MOVEMENT = 0.85;

    public static final int PLUNGE_BUFFER_TICK = GreatswordAttack.AERIAL.getSwingStartTick();
    public static final int PLUNGE_CHAIN_TICK = 20;

    public static final int PLUNGE_WINDUP_TICKS = 11;
    public static final int PLUNGE_RECOVERY_TICKS = 32;
    private static final int PLUNGE_TIMEOUT_TICKS = 100;

    public static final int RISING_BUFFER_TICK = GreatswordAttack.RISING.hitTick;
    public static final int RISING_CHAIN_TICK = 24;

    private static final double RISING_VELOCITY = 0.95;
    private static final float MIN_AERIAL_FALL_DISTANCE = 0.3F;

    public static final int HEAVY_THRESHOLD_TICKS = 6;
    public static final int HEAVY_READY_TICKS = 10;
    public static final int HEAVY_MAX_CHARGE_TICKS = 24;

    private static final double HEAVY_CHARGE_MOVEMENT = 0.45;
    private static final float HEAVY_MAX_DAMAGE_MULTIPLIER = 2.0F;

    private float heavyDamageMultiplier = GreatswordAttack.HEAVY.damageMultiplier;

    private boolean heavyReleaseQueued;
    private boolean risingLaunched;
    private double attackStartY;

    private enum State {
        IDLE,
        ATTACK_PREPARE,
        HEAVY_CHARGE,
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
    private RisingMotion risingMotion;

    private int startTick;
    private boolean attackQueued;
    private boolean swingSoundPlayed;
    private boolean hitExecuted;
    private boolean cancelled;
    private boolean attackStartedGrounded;

    private int lastProcessedTick = Integer.MIN_VALUE;

    private Vec3 plungeHitPosition;

    private ItemStack weapon;

    public void requestAttack(ServerPlayer player) {
        if (!GreatswordCombat.canAttack(player))
            return;

        if (cancelled && state != State.IDLE)
            return;

        int elapsed = player.tickCount - startTick;
        switch (state) {
            case IDLE -> {
                if (player.onGround() && !player.isShiftKeyDown())
                    startAttack(player, GreatswordAttack.FIRST, true);
                else
                    startReadyAttack(player);
            }

            case ATTACK_PREPARE, HEAVY_CHARGE -> { }

            case ATTACK -> {
                if (canChainSecond(player) && attack.durationTicks - elapsed <= INPUT_BUFFER_TICKS)
                    attackQueued = true;
                else if (attack == GreatswordAttack.SECOND && !player.onGround() && elapsed >= AERIAL_BUFFER_TICK && GreatswordEnchantments.hasAerialAttack(player))
                    attackQueued = true;
                else if (attack == GreatswordAttack.AERIAL && !player.onGround() && elapsed >= PLUNGE_BUFFER_TICK && GreatswordEnchantments.hasPlungeAttack(player))
                    attackQueued = true;
                else if (attack == GreatswordAttack.RISING && risingLaunched && !player.onGround() && elapsed >= RISING_BUFFER_TICK)
                    attackQueued = true;
            }

            case PLUNGE_WINDUP, PLUNGE, PLUNGE_RECOVERY -> { }

            case RECOVERY -> {
                if (canChainAerial(player)) {
                    if (AerialMotion.start(player))
                        startAttack(player, GreatswordAttack.AERIAL);
                } else if (canChainSecond(player) && elapsed < RECOVERY_CHAIN_TICKS)
                    startAttack(player, GreatswordAttack.SECOND);
                else if (canCancelRecovery(player))
                    startReadyAttack(player);
            }
        }
    }

    private void startHeavyCharge(ServerPlayer player) {
        state = State.HEAVY_CHARGE;
        heavyReleaseQueued = false;

        sendPhase(player, CombatStatePayload.Phase.HEAVY_CHARGE);
    }

    private void consumeAttackDurability(ServerPlayer player) {
        if (weapon == null || weapon.isEmpty() || player.getMainHandItem() != weapon)
            return;

        weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
    }

    public void tick(ServerPlayer player) {
        if (state == State.IDLE)
            return;
        if (lastProcessedTick == player.tickCount)
            return;

        lastProcessedTick = player.tickCount;
        if (state == State.ATTACK_PREPARE) {
            tickAttackPreparation(player);
            return;
        }
        if (state == State.HEAVY_CHARGE) {
            tickHeavyCharge(player);
            return;
        }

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
            tickAttack(player, elapsed);
            return;
        }

        if (state == State.RECOVERY && elapsed >= attack.recoveryTicks)
            finishRecovery(player);
    }

    private void commitPreparedAttack(ServerPlayer player) {
        state = State.ATTACK;
        sendPhase(player, CombatStatePayload.Phase.ATTACK_01);
    }

    public void releaseAttack(ServerPlayer player) {
        if (state != State.ATTACK_PREPARE && state != State.HEAVY_CHARGE)
            return;

        if (!canContinuePreparation(player)) {
            finishRecovery(player);
            return;
        }

        int elapsed = player.tickCount - startTick;
        if (state == State.ATTACK_PREPARE) {
            if (elapsed < HEAVY_THRESHOLD_TICKS) {
                commitPreparedAttack(player);
                return;
            }

            startHeavyCharge(player);
        }

        if (elapsed >= HEAVY_READY_TICKS)
            releaseHeavyAttack(player);
        else
            heavyReleaseQueued = true;
    }

    public void cancelAttackPreparation(ServerPlayer player) {
        if (state == State.ATTACK_PREPARE || state == State.HEAVY_CHARGE)
            finishRecovery(player);
    }

    private boolean canContinuePreparation(ServerPlayer player) {
        return GreatswordCombat.canAttack(player)
                && player.getMainHandItem() == weapon
                && player.onGround();
    }

    private void tickAttackPreparation(ServerPlayer player) {
        if (!canContinuePreparation(player)) {
            finishRecovery(player);
            return;
        }

        int elapsed = player.tickCount - startTick;
        if (elapsed >= HEAVY_THRESHOLD_TICKS)
            startHeavyCharge(player);
    }

    private void tickHeavyCharge(ServerPlayer player) {
        if (!canContinuePreparation(player)) {
            finishRecovery(player);
            return;
        }

        int elapsed = player.tickCount - startTick;
        if (elapsed >= HEAVY_MAX_CHARGE_TICKS || (heavyReleaseQueued && elapsed >= HEAVY_READY_TICKS))
            releaseHeavyAttack(player);
    }

    private void releaseHeavyAttack(ServerPlayer player) {
        int elapsed = player.tickCount - startTick;
        float charge = Math.clamp((float) (elapsed - HEAVY_READY_TICKS) / (HEAVY_MAX_CHARGE_TICKS - HEAVY_READY_TICKS), 0.0F, 1.0F);
        float minDamage = GreatswordAttack.HEAVY.damageMultiplier;

        heavyDamageMultiplier = minDamage + (HEAVY_MAX_DAMAGE_MULTIPLIER - minDamage) * charge;
        startAttack(player, GreatswordAttack.HEAVY);
    }

    private void tickAttack(ServerPlayer player, int elapsed) {
        if (cancelled) {
            risingMotion = null;
        } else if (risingMotion != null) {
            if (attack == GreatswordAttack.RISING && risingLaunched)
                risingMotion.tickSpacing(player);
            else if (attack == GreatswordAttack.AERIAL)
                risingMotion.tick(player);
        }

        if (!cancelled && !swingSoundPlayed && elapsed >= attack.getSwingSoundTick()) {
            swingSoundPlayed = true;
            GreatswordSounds.SWING.play(player);
        }

        if (!hitExecuted && elapsed >= attack.hitTick) {
            hitExecuted = true;
            if (!cancelled) {
                if (attack == GreatswordAttack.RISING && !canLaunchRising(player)) {
                    finishRecovery(player);
                    return;
                }

                GreatswordAim aim = getAttackAim(player);
                if (attack == GreatswordAttack.RISING)
                    aim = new GreatswordAim(aim.yaw(), 0.0F);

                int hitCount;
                if (attack == GreatswordAttack.RISING) {
                    risingMotion = new RisingMotion();
                    hitCount = GreatswordHitbox.attack(player, attack, aim, target -> risingMotion.addTarget(player, target));
                } else if (attack == GreatswordAttack.HEAVY)
                    hitCount = GreatswordHitbox.attack(player, attack, aim, null, heavyDamageMultiplier);
                else
                    hitCount = GreatswordHitbox.attack(player, attack, aim);

                if (hitCount > 0) {
                    if (attack == GreatswordAttack.RISING)
                        launchRising(player);

                    onSuccessfulHit(player, hitCount);
                    consumeAttackDurability(player);
                }
            }
        }

        if (!cancelled && attack == GreatswordAttack.RISING && attackQueued && elapsed >= RISING_CHAIN_TICK) {
            attackQueued = false;
            if (risingLaunched && !player.onGround() && AerialMotion.start(player)) {
                if (risingMotion != null)
                    risingMotion.beginAerial(player);

                startAttack(player, GreatswordAttack.AERIAL);
                return;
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

        if (elapsed < attack.durationTicks)
            return;

        if (attack == GreatswordAttack.AERIAL || attack == GreatswordAttack.RISING || attack == GreatswordAttack.HEAVY)
            finishRecovery(player);
        else if (attackQueued && canChainSecond(player))
            startAttack(player, GreatswordAttack.SECOND);
        else
            startRecovery(player);
    }

    private void startReadyAttack(ServerPlayer player) {
        if (player.onGround()
                && player.isShiftKeyDown()
                && GreatswordEnchantments.hasRisingAttack(player)
                && AerialMotion.isValidEnvironment(player)) {
            startAttack(player, GreatswordAttack.RISING);
            return;
        }

        if (canStartAerialAttack(player) && AerialMotion.start(player)) {
            startAttack(player, GreatswordAttack.AERIAL);
            return;
        }

        startAttack(player, GreatswordAttack.FIRST);
    }

    private void launchRising(ServerPlayer player) {
        if (!canLaunchRising(player))
            return;

        Vec3 velocity = player.getDeltaMovement();

        player.setDeltaMovement(velocity.x * 0.3, RISING_VELOCITY, velocity.z * 0.3);
        player.hasImpulse = true;
        player.hurtMarked = true;

        risingLaunched = true;
    }

    private void startAttack(ServerPlayer player, GreatswordAttack attack) {
        startAttack(player, attack, false);
    }

    private void startAttack(ServerPlayer player, GreatswordAttack attack, boolean preparing) {
        if (this.attack != GreatswordAttack.RISING || attack != GreatswordAttack.AERIAL)
            risingMotion = null;

        this.attack = attack;
        this.startTick = player.tickCount;
        this.weapon = player.getMainHandItem();
        this.attackStartedGrounded = player.onGround();
        this.attackStartY = player.getY();

        state = preparing ? State.ATTACK_PREPARE : State.ATTACK;
        heavyReleaseQueued = false;
        attackQueued = false;
        hitExecuted = false;
        cancelled = false;
        swingSoundPlayed = false;
        risingLaunched = false;
        rotationAnchor = null;

        sendPhase(player, preparing ? CombatStatePayload.Phase.ATTACK_PREPARE : switch (attack) {
            case FIRST -> CombatStatePayload.Phase.ATTACK_01;
            case SECOND -> CombatStatePayload.Phase.ATTACK_02;
            case AERIAL -> CombatStatePayload.Phase.AERIAL_ATTACK;
            case RISING -> CombatStatePayload.Phase.RISING_ATTACK;
            case HEAVY -> CombatStatePayload.Phase.HEAVY_ATTACK;
        });
    }

    private boolean canStartAerialAttack(ServerPlayer player) {
        return !player.onGround()
                && player.fallDistance >= MIN_AERIAL_FALL_DISTANCE
                && player.hurtTime == 0
                && GreatswordEnchantments.hasAerialAttack(player);
    }

    private boolean canLaunchRising(ServerPlayer player) {
        if (!AerialMotion.isValidEnvironment(player))
            return false;
        if (player.onGround())
            return true;

        return attackStartedGrounded && player.hurtTime > 0 && Math.abs(player.getY() - attackStartY) <= 1.0;
    }

    private boolean canChainSecond(ServerPlayer player) {
        return attack == GreatswordAttack.FIRST && !cancelled && (attackStartedGrounded || player.onGround());
    }

    private void startRecovery(ServerPlayer player) {
        state = State.RECOVERY;
        startTick = player.tickCount;
        attackQueued = false;
        rotationAnchor = null;

        if (!cancelled)
            sendPhase(player, attack == GreatswordAttack.FIRST ? CombatStatePayload.Phase.RECOVERY_01 : CombatStatePayload.Phase.RECOVERY_02);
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

    public boolean tryCancelRecovery(ServerPlayer player) {
        if (!canCancelRecovery(player))
            return false;

        finishRecovery(player);
        return true;
    }

    private void finishRecovery(ServerPlayer player) {
        AerialMotion.cancelPlungePreparation(player);
        discardPlunge();

        state = State.IDLE;
        attack = null;
        weapon = null;
        rotationAnchor = null;
        plungeHitPosition = null;
        risingMotion = null;

        heavyReleaseQueued = false;
        attackQueued = false;
        hitExecuted = false;
        cancelled = false;
        swingSoundPlayed = false;
        risingLaunched = false;

        sendPhase(player, CombatStatePayload.Phase.IDLE);
    }

    private boolean tryStartPlunge(ServerPlayer player) {
        if (!AerialMotion.tryPreparePlunge(player))
            return false;

        state = State.PLUNGE_WINDUP;
        startTick = player.tickCount;
        attackQueued = false;
        rotationAnchor = null;
        plungeHitPosition = null;

        sendPhase(player, CombatStatePayload.Phase.PLUNGE);

        return true;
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

        if (!AerialMotion.isValidEnvironment(player)) {
            finishRecovery(player);
            return;
        }

        if (state == State.PLUNGE_WINDUP) {
            if (player.onGround()) {
                finishRecovery(player);
                return;
            }

            if (elapsed < PLUNGE_WINDUP_TICKS) {
                if (risingMotion != null)
                    risingMotion.tick(player);

                return;
            }

            if (!AerialMotion.releasePlunge(player)) {
                finishRecovery(player);
                return;
            }

            List<Mob> comboTargets = risingMotion != null ? risingMotion.getActiveTargets(player) : List.of();
            risingMotion = null;
            plungeMotion = PlungeMotion.capture(player, comboTargets);

            state = State.PLUNGE;
            startTick = player.tickCount;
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

    private void resolvePlungeLanding(ServerPlayer player) {
        if (state != State.PLUNGE || plungeMotion == null)
            return;
        if (!canContinuePlunge(player) || !AerialMotion.isValidEnvironment(player))
            return;

        state = State.PLUNGE_RECOVERY;
        startTick = player.tickCount;

        int hitCount = plungeMotion.beginImpact(player);
        plungeHitPosition = hitCount > 0 ? player.position() : null;
        if (hitCount > 0)
            consumeAttackDurability(player);

        GreatswordSounds.playPlungeImpact(player, plungeMotion.getFallDistance());
        GreatswordImpactEffects.spawnPlungeImpact(player);

        discardPlunge();
        sendPhase(player, CombatStatePayload.Phase.PLUNGE_RECOVERY);
    }

    public boolean tryNegatePlungeFall(ServerPlayer player) {
        if (state == State.PLUNGE)
            resolvePlungeLanding(player);

        if (state != State.PLUNGE_RECOVERY || plungeHitPosition == null)
            return false;

        int elapsed = player.tickCount - startTick;
        if (elapsed > 1 || player.position().distanceToSqr(plungeHitPosition) > 0.25)
            return false;

        plungeHitPosition = null;

        return true;
    }

    void discardPlunge() {
        if (plungeMotion == null)
            return;

        plungeMotion.releaseAll();
        plungeMotion = null;
    }

    private boolean canContinuePlunge(ServerPlayer player) {
        return GreatswordCombat.canAttack(player)
                && player.getMainHandItem() == weapon
                && GreatswordEnchantments.hasPlungeAttack(player);
    }

    private void updateRotationAnchor(ServerPlayer player, int elapsed) {
        if (cancelled || state != State.ATTACK || !attack.isSwinging(elapsed)) {
            rotationAnchor = null;
            return;
        }

        if (rotationAnchor == null)
            rotationAnchor = new GreatswordAim(player.getYRot(), player.getXRot());
    }

    private GreatswordAim getAttackAim(ServerPlayer player) {
        if (rotationAnchor == null)
            return new GreatswordAim(player.getYRot(), player.getXRot());

        return rotationAnchor.clamp(player.getYRot(), player.getXRot());
    }

    public double getMovementMultiplier(ServerPlayer player) {
        return switch (state) {
            case IDLE -> 1.0;
            case PLUNGE_WINDUP, PLUNGE -> 0.2;
            case PLUNGE_RECOVERY -> 0.5;
            case ATTACK, RECOVERY -> {
                if (cancelled || attack == null || attack == GreatswordAttack.AERIAL)
                    yield 1.0;

                int elapsed = Math.max(0, player.tickCount - startTick);
                if (state == State.RECOVERY)
                    yield elapsed < attack.recoveryTicks / 2 ? RECOVERY_MOVEMENT : 1.0;
                if (elapsed < attack.getSwingStartTick())
                    yield WINDUP_MOVEMENT;
                if (attack.isSwinging(elapsed))
                    yield SWING_MOVEMENT;

                yield FOLLOW_THROUGH_MOVEMENT;
            }
            case ATTACK_PREPARE -> WINDUP_MOVEMENT;
            case HEAVY_CHARGE -> HEAVY_CHARGE_MOVEMENT;
        };
    }

    private void onSuccessfulHit(ServerPlayer player, int hitCount) {
        int attackIndex = switch (attack) {
            case FIRST -> 1;
            case SECOND -> 2;
            case AERIAL -> HitFeedbackPayload.AERIAL;
            case RISING -> HitFeedbackPayload.RISING;
            case HEAVY -> HitFeedbackPayload.HEAVY;
        };

        GreatswordSounds.playImpact(player, attack);
        PacketDistributor.sendToPlayer(player, new HitFeedbackPayload(attackIndex, hitCount));
    }

    private void sendPhase(ServerPlayer player, CombatStatePayload.Phase phase) {
        PacketDistributor.sendToPlayer(player, new CombatStatePayload(phase));
    }

    public boolean isIdle() {
        return state == State.IDLE;
    }
}