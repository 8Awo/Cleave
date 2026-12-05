package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.network.CombatStatePayload;
import com.dh.heavymetal.network.HitFeedbackPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GreatswordCombatController {
    private static final int INPUT_BUFFER_TICKS = 10;
    private static final int RECOVERY_CHAIN_TICKS = 6;

    private static final double WINDUP_MOVEMENT = 0.55;
    private static final double SWING_MOVEMENT = 0.25;
    private static final double FOLLOW_THROUGH_MOVEMENT = 0.45;
    private static final double RECOVERY_MOVEMENT = 0.65;

    private static final int SWING_BEFORE_HIT = 4;
    private static final int SWING_AFTER_HIT = 2;

    private enum State {
        IDLE,
        ATTACK,
        RECOVERY
    }

    private State state = State.IDLE;
    private GreatswordAttack attack;

    private int startTick;
    private boolean attackQueued;
    private boolean hitExecuted;
    private boolean cancelled;

    private ItemStack weapon;

    public void tick(ServerPlayer player) {
        if (state == State.IDLE)
            return;

        if (!cancelled && (!GreatswordCombat.canAttack(player) || player.getMainHandItem() != weapon)) {
            cancelled = true;
            attackQueued = false;

            sendPhase(player, CombatStatePayload.Phase.IDLE);
        }

        int elapsed = player.tickCount - startTick;
        if (state == State.ATTACK) {
            if (!hitExecuted && elapsed >= attack.hitTick) {
                hitExecuted = true;
                if (!cancelled) {
                    int hitCount = GreatswordHitbox.attack(player, attack);
                    if (hitCount > 0)
                        onSuccessfulHit(player, hitCount);
                }
            }

            if (elapsed >= attack.durationTicks) {
                if (attackQueued && attack == GreatswordAttack.FIRST && !cancelled)
                    startAttack(player, GreatswordAttack.SECOND);
                else
                    startRecovery(player);
            }

            return;
        }

        if (state == State.RECOVERY && elapsed >= attack.recoveryTicks) {
            state = State.IDLE;
            weapon = null;
            cancelled = false;

            sendPhase(player, CombatStatePayload.Phase.IDLE);
        }
    }

    public double getMovementMultiplier(ServerPlayer player) {
        if (state == State.IDLE || cancelled || attack == null)
            return 1.0;

        int elapsed = Math.max(0, player.tickCount - startTick);
        return switch (state) {
            case ATTACK -> {
                int swingStart = Math.max(0, attack.hitTick - SWING_BEFORE_HIT);
                int swingEnd = attack.hitTick + SWING_AFTER_HIT;
                if (elapsed < swingStart)
                    yield WINDUP_MOVEMENT;
                if (elapsed <= swingEnd)
                    yield SWING_MOVEMENT;

                yield FOLLOW_THROUGH_MOVEMENT;
            }

            case RECOVERY -> elapsed < attack.recoveryTicks / 2 ? RECOVERY_MOVEMENT : 1.0;
            case IDLE -> 1.0;
        };
    }

    private void onSuccessfulHit(ServerPlayer player, int hitCount) {
        int attackIndex = attack == GreatswordAttack.FIRST ? 1 : 2;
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
            case IDLE -> startAttack(player, GreatswordAttack.FIRST);

            case ATTACK -> {
                if (attack == GreatswordAttack.FIRST && attack.durationTicks - elapsed <= INPUT_BUFFER_TICKS)
                    attackQueued = true;
            }

            case RECOVERY -> {
                if (attack == GreatswordAttack.FIRST && elapsed < RECOVERY_CHAIN_TICKS)
                    startAttack(player, GreatswordAttack.SECOND);
            }
        }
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

        sendPhase(player, attack == GreatswordAttack.FIRST ? CombatStatePayload.Phase.ATTACK_01 : CombatStatePayload.Phase.ATTACK_02);
    }

    private void startRecovery(ServerPlayer player) {
        state = State.RECOVERY;
        startTick = player.tickCount;
        attackQueued = false;

        if (!cancelled)
            sendPhase(player, attack == GreatswordAttack.FIRST ? CombatStatePayload.Phase.RECOVERY_01 : CombatStatePayload.Phase.RECOVERY_02);
    }

    public boolean isIdle() {
        return state == State.IDLE;
    }
}