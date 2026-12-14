package com.dh.heavymetal.network;

import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.client.greatsword.GreatswordDebugRenderer;
import com.dh.heavymetal.feature.greatsword.GreatswordCombat;
import com.dh.heavymetal.feature.greatsword.GreatswordGuardBash;
import com.dh.heavymetal.feature.greatsword.GreatswordPickup;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("9");
        registrar.playToServer(
                AttackRequestPayload.TYPE,
                AttackRequestPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player)
                        GreatswordCombat.requestAttack(player, payload.aerialRequested());
                }
        );
        registrar.playToClient(
                DebugHitboxPayload.TYPE,
                DebugHitboxPayload.STREAM_CODEC,
                (payload, context) -> GreatswordDebugRenderer.show(payload.box())
        );
        registrar.playToClient(
                CombatStatePayload.TYPE,
                CombatStatePayload.STREAM_CODEC,
                (payload, context) -> HeavyMetalClient.onCombatPhase(payload.phase())
        );
        registrar.playToClient(
                HitFeedbackPayload.TYPE,
                HitFeedbackPayload.STREAM_CODEC,
                (payload, context) -> HeavyMetalClient.onHitFeedback(payload)
        );
        registrar.playToClient(
                GuardImpactPayload.TYPE,
                GuardImpactPayload.STREAM_CODEC,
                (payload, context) -> HeavyMetalClient.onGuardImpact(payload)
        );
        registrar.playToServer(
                PickupRequestPayload.TYPE,
                PickupRequestPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player)
                        GreatswordPickup.requestPickup(player, payload.entityId());
                }
        );
        registrar.playToServer(
                GuardBashRequestPayload.TYPE,
                GuardBashRequestPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player)
                        GreatswordGuardBash.execute(player);
                }
        );
    }
}
