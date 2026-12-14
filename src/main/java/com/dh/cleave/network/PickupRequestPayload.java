package com.dh.cleave.network;

import com.dh.cleave.Cleave;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record PickupRequestPayload(int entityId) implements CustomPacketPayload {
    public static final Type<PickupRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cleave.MOD_ID, "pickup_request"));

    public static final StreamCodec<ByteBuf, PickupRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeInt(payload.entityId()),
            buffer -> new PickupRequestPayload(buffer.readInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}