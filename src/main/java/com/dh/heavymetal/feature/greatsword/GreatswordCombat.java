package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.network.CombatStatePayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

public final class GreatswordCombat {
    private static final Map<ServerPlayer, GreatswordCombatController> CONTROLLERS = new HashMap<>();

    private static final int KNOCKBACK_GROUND_GRACE_TICKS = 5;
    private static final Map<ServerPlayer, Integer> AERIAL_BLOCKS = new HashMap<>();

    public static void syncTo(ServerPlayer player, ServerPlayer viewer) {
        int bashTicks = GreatswordGuardBash.elapsedTicks(player);
        if (bashTicks >= 0) {
            PacketDistributor.sendToPlayer(viewer, new CombatStatePayload(player.getId(), CombatStatePayload.Phase.GUARD_BASH, bashTicks));
            return;
        }

        GreatswordCombatController controller = CONTROLLERS.get(player);
        if (controller == null)
            return;

        CombatStatePayload payload = controller.snapshot(player);
        if (payload.phase() != CombatStatePayload.Phase.IDLE)
            PacketDistributor.sendToPlayer(viewer, payload);
    }

    public static void onKnockback(ServerPlayer player) {
        AERIAL_BLOCKS.put(player, player.tickCount);
        GreatswordCombatController controller = CONTROLLERS.get(player);
        if (controller != null)
            controller.cancelQueuedJumpAerial();
    }

    static boolean canRequestJumpAerial(ServerPlayer player) {
        return player.hurtTime == 0 && !AERIAL_BLOCKS.containsKey(player);
    }

    public static void requestAttack(ServerPlayer player, boolean aerialRequested) {
        if (!canAttack(player))
            return;

        GreatswordCombatController controller = CONTROLLERS.computeIfAbsent(player, ignored -> new GreatswordCombatController());
        controller.tick(player);
        controller.requestAttack(player, aerialRequested && canRequestJumpAerial(player));

        GreatswordMovement.apply(player, controller.getMovementMultiplier(player));
    }

    public static void tick(ServerPlayer player) {
        Integer knockbackTick = AERIAL_BLOCKS.get(player);
        if (knockbackTick != null && player.onGround() && player.tickCount - knockbackTick >= KNOCKBACK_GROUND_GRACE_TICKS)
            AERIAL_BLOCKS.remove(player);

        GreatswordCombatController controller = CONTROLLERS.get(player);
        if (controller == null)
            return;

        controller.tick(player);
        if (controller.isIdle()) {
            GreatswordMovement.clear(player);
            CONTROLLERS.remove(player);
            return;
        }

        GreatswordMovement.apply(player, controller.getMovementMultiplier(player));
    }

    public static boolean tryStartGuard(ServerPlayer player) {
        if (!canAttack(player))
            return false;

        GreatswordCombatController controller = CONTROLLERS.get(player);
        if (controller == null)
            return true;

        controller.tick(player);
        if (!controller.isIdle() && !controller.tryCancelRecovery(player))
            return false;

        CONTROLLERS.remove(player);
        GreatswordMovement.clear(player);

        return true;
    }

    public static boolean tryNegatePlungeFall(ServerPlayer player) {
        GreatswordCombatController controller = CONTROLLERS.get(player);
        return controller != null && controller.tryNegatePlungeFall(player);
    }

    public static void clear(Player player) {
        GreatswordCombatController controller = CONTROLLERS.remove(player);
        if (controller != null)
            controller.discardPlunge();

        if (player instanceof ServerPlayer serverPlayer) {
            GreatswordMovement.clear(serverPlayer);
            GreatswordGuardRecoil.clear(serverPlayer);
            GreatswordGuardBash.clear(serverPlayer);
            AerialMotion.clear(serverPlayer);
        }

        AERIAL_BLOCKS.remove(player);
    }

    public static boolean canAttack(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && !player.isUsingItem()
                && !GreatswordGuardBash.isActive(player)
                && GreatswordTwoHanded.canUse(player);
    }
}
