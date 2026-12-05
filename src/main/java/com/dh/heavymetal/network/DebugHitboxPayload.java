package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

public record DebugHitboxPayload(AABB box) implements CustomPacketPayload {
    public static final Type<DebugHitboxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "debug_hitbox"));

    public static final StreamCodec<ByteBuf, DebugHitboxPayload> STREAM_CODEC = StreamCodec.of(DebugHitboxPayload::encode, DebugHitboxPayload::decode);

    private static void encode(ByteBuf buffer, DebugHitboxPayload payload) {
        AABB box = payload.box();

        buffer.writeDouble(box.minX);
        buffer.writeDouble(box.minY);
        buffer.writeDouble(box.minZ);
        buffer.writeDouble(box.maxX);
        buffer.writeDouble(box.maxY);
        buffer.writeDouble(box.maxZ);
    }

    private static DebugHitboxPayload decode(ByteBuf buffer) {
        AABB box = new AABB(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());

        return new DebugHitboxPayload(box);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}