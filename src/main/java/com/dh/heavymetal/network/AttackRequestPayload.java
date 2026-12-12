package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AttackRequestPayload(Action action) implements CustomPacketPayload {
    public enum Action {
        PRESS,
        RELEASE,
        CANCEL
    }

    public static final AttackRequestPayload PRESS = new AttackRequestPayload(Action.PRESS);
    public static final AttackRequestPayload RELEASE = new AttackRequestPayload(Action.RELEASE);
    public static final AttackRequestPayload CANCEL = new AttackRequestPayload(Action.CANCEL);

    public static final Type<AttackRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "attack_request"));

    public static final StreamCodec<ByteBuf, AttackRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeByte(payload.action().ordinal()),
            buffer -> switch (buffer.readUnsignedByte()) {
                case 0 -> PRESS;
                case 1 -> RELEASE;
                case 2 -> CANCEL;
                default -> throw new IllegalArgumentException("Invalid attack input");
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}