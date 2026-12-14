package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record GuardImpactPayload(int entityId, float blockedDamage) implements CustomPacketPayload {
    public static final Type<GuardImpactPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "guard_impact"));

    public static final StreamCodec<ByteBuf, GuardImpactPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> VarInt.write(buffer, payload.entityId()).writeFloat(payload.blockedDamage()),
            buffer -> new GuardImpactPayload(VarInt.read(buffer), buffer.readFloat())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
