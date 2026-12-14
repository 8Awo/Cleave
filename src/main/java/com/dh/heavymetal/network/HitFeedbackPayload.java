package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HitFeedbackPayload(int entityId, int attackIndex, int hitCount) implements CustomPacketPayload {
    public static final Type<HitFeedbackPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "hit_feedback"));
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

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
