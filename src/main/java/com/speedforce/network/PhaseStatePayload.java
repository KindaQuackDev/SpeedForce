package com.speedforce.network;

import com.speedforce.SpeedForce;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> other clients: whether a speedster is holding the phase key (transient, drives the vibration visual). */
public record PhaseStatePayload(int entityId, boolean held) implements CustomPacketPayload {
    public static final Type<PhaseStatePayload> TYPE = new Type<>(SpeedForce.id("phase"));

    public static final StreamCodec<ByteBuf, PhaseStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PhaseStatePayload::entityId,
            ByteBufCodecs.BOOL, PhaseStatePayload::held,
            PhaseStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
