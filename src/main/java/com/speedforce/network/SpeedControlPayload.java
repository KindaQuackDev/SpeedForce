package com.speedforce.network;

import com.speedforce.SpeedForce;
import com.speedforce.power.SpeedPowerHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: "toggle my speed" / "next level" / "previous level". The server validates everything. */
public record SpeedControlPayload(SpeedPowerHandler.Action action) implements CustomPacketPayload {
    public static final Type<SpeedControlPayload> TYPE = new Type<>(SpeedForce.id("control"));

    public static final StreamCodec<ByteBuf, SpeedControlPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
            ordinal -> new SpeedControlPayload(SpeedPowerHandler.Action.values()[
                    Math.floorMod(ordinal, SpeedPowerHandler.Action.values().length)]),
            payload -> payload.action().ordinal());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
