package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AttackRequestPayload(boolean aerialRequested) implements CustomPacketPayload {
    public static final Type<AttackRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "attack_request"));
    public static final StreamCodec<ByteBuf, AttackRequestPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, AttackRequestPayload::aerialRequested, AttackRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}