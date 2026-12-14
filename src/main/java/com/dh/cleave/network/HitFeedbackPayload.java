package com.dh.cleave.network;

import com.dh.cleave.Cleave;
import com.dh.cleave.network.CombatStatePayload.Phase;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HitFeedbackPayload(int entityId, int attackIndex, int hitCount) implements CustomPacketPayload {
    public static final Type<HitFeedbackPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cleave.MOD_ID, "hit_feedback"));
    public static final int FIRST = 1;
    public static final int SECOND = 2;
    public static final int GUARD_BASH = 3;
    public static final int AERIAL = 4;
    public static final int RISING = 5;

    public static final StreamCodec<ByteBuf, HitFeedbackPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                VarInt.write(buffer, payload.entityId());
                buffer.writeByte(payload.attackIndex());
                VarInt.write(buffer, payload.hitCount());
            },
            buffer -> new HitFeedbackPayload(VarInt.read(buffer), buffer.readUnsignedByte(), VarInt.read(buffer))
    );

    public Phase phase() {
        return switch (attackIndex) {
            case FIRST -> Phase.ATTACK_01;
            case SECOND -> Phase.ATTACK_02;
            case GUARD_BASH -> Phase.GUARD_BASH;
            case AERIAL -> Phase.AERIAL_ATTACK;
            case RISING -> Phase.RISING_ATTACK;
            default -> null;
        };
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
