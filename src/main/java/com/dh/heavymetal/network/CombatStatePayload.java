package com.dh.heavymetal.network;

import com.dh.heavymetal.HeavyMetal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CombatStatePayload(Phase phase) implements CustomPacketPayload {
    public enum Phase {
        IDLE(0),
        ATTACK_01(1),
        ATTACK_02(2),
        RECOVERY_01(3),
        RECOVERY_02(4),
        GUARD_BASH(5),
        AERIAL_ATTACK(6),
        PLUNGE(7),
        PLUNGE_RECOVERY(8),
        RISING_ATTACK(9),
        ATTACK_PREPARE(10),
        HEAVY_CHARGE(11),
        HEAVY_ATTACK(12);

        private final int id;

        Phase(int id) {
            this.id = id;
        }

        public static Phase fromId(int id) {
            return switch (id) {
                case 0 -> IDLE;
                case 1 -> ATTACK_01;
                case 2 -> ATTACK_02;
                case 3 -> RECOVERY_01;
                case 4 -> RECOVERY_02;
                case 5 -> GUARD_BASH;
                case 6 -> AERIAL_ATTACK;
                case 7 -> PLUNGE;
                case 8 -> PLUNGE_RECOVERY;
                case 9 -> RISING_ATTACK;
                case 10 -> ATTACK_PREPARE;
                case 11 -> HEAVY_CHARGE;
                case 12 -> HEAVY_ATTACK;
                default -> throw new IllegalArgumentException("Invalid combat phase: " + id);
            };
        }
    }

    public static final Type<CombatStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "combat_state"));

    public static final StreamCodec<ByteBuf, CombatStatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeByte(payload.phase().id),
            buffer -> new CombatStatePayload(Phase.fromId(buffer.readUnsignedByte()))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}