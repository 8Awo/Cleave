package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.util.OrientedBoundingBox;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record DebugHitboxPayload(OrientedBoundingBox box) implements CustomPacketPayload {
    public static final Type<DebugHitboxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "debug_hitbox"));
    public static final StreamCodec<ByteBuf, DebugHitboxPayload> STREAM_CODEC = StreamCodec.of(DebugHitboxPayload::encode, DebugHitboxPayload::decode);

    private static void encode(ByteBuf buffer, DebugHitboxPayload payload) {
        OrientedBoundingBox box = payload.box();

        buffer.writeDouble(box.center().x);
        buffer.writeDouble(box.center().y);
        buffer.writeDouble(box.center().z);

        buffer.writeFloat(box.yaw());

        buffer.writeDouble(box.halfWidth() * 2.0);
        buffer.writeDouble(box.halfHeight() * 2.0);
        buffer.writeDouble(box.halfLength() * 2.0);
    }

    private static DebugHitboxPayload decode(ByteBuf buffer) {
        Vec3 center = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        float yaw = buffer.readFloat();

        double width = buffer.readDouble();
        double height = buffer.readDouble();
        double length = buffer.readDouble();

        return new DebugHitboxPayload(OrientedBoundingBox.fromYaw(center, yaw, width, height, length));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}