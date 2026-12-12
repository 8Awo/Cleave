package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.network.AttackRequestPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

public final class GreatswordCombat {
    private static final Map<ServerPlayer, GreatswordCombatController> CONTROLLERS = new HashMap<>();

    public static void requestAttack(ServerPlayer player) {
        if (!canAttack(player))
            return;

        GreatswordCombatController controller = CONTROLLERS.computeIfAbsent(player, ignored -> new GreatswordCombatController());

        controller.tick(player);
        controller.requestAttack(player);

        GreatswordMovement.apply(player, controller.getMovementMultiplier(player));
    }

    public static void handleAttackInput(ServerPlayer player, AttackRequestPayload.Action action) {
        if (action == AttackRequestPayload.Action.PRESS) {
            requestAttack(player);
            return;
        }

        GreatswordCombatController controller = CONTROLLERS.get(player);
        if (controller == null)
            return;

        if (action == AttackRequestPayload.Action.RELEASE)
            controller.releaseAttack(player);
        else
            controller.cancelAttackPreparation(player);

        GreatswordMovement.apply(player, controller.getMovementMultiplier(player));
    }

    public static void tick(ServerPlayer player) {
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
