package com.speedforce.network;

import com.speedforce.SpeedForce;
import com.speedforce.power.SpeedPowerHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: a control request (toggle speed, level up/down, toggle an ability). {@code arg} carries the
 * ability id for {@link SpeedPowerHandler.Action#TOGGLE_ABILITY}, and 1/0 (held/released) for
 * {@link SpeedPowerHandler.Action#PHASE}. The server validates everything.
 */
public record SpeedControlPayload(SpeedPowerHandler.Action action, int arg) implements CustomPacketPayload {
    public static final Type<SpeedControlPayload> TYPE = new Type<>(SpeedForce.id("control"));

    private static final StreamCodec<ByteBuf, SpeedPowerHandler.Action> ACTION_CODEC = ByteBufCodecs.VAR_INT.map(
            ordinal -> SpeedPowerHandler.Action.values()[Math.floorMod(ordinal, SpeedPowerHandler.Action.values().length)],
            SpeedPowerHandler.Action::ordinal);

    public static final StreamCodec<ByteBuf, SpeedControlPayload> STREAM_CODEC = StreamCodec.composite(
            ACTION_CODEC, SpeedControlPayload::action,
            ByteBufCodecs.VAR_INT, SpeedControlPayload::arg,
            SpeedControlPayload::new);

    public SpeedControlPayload(SpeedPowerHandler.Action action) {
        this(action, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
