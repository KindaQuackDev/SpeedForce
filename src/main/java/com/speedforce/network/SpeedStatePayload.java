package com.speedforce.network;

import com.speedforce.SpeedForce;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedData;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;

/** Server → clients: a speedster's replicated state (sent to the player and everyone tracking them). */
public record SpeedStatePayload(int entityId, boolean speedster, boolean active, int level, LightningColor color, int abilities)
        implements CustomPacketPayload {
    public static final Type<SpeedStatePayload> TYPE = new Type<>(SpeedForce.id("state"));

    private static final StreamCodec<ByteBuf, LightningColor> COLOR_CODEC =
            ByteBufCodecs.VAR_INT.map(LightningColor::byId, LightningColor::ordinal);

    public static final StreamCodec<ByteBuf, SpeedStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpeedStatePayload::entityId,
            ByteBufCodecs.BOOL, SpeedStatePayload::speedster,
            ByteBufCodecs.BOOL, SpeedStatePayload::active,
            ByteBufCodecs.VAR_INT, SpeedStatePayload::level,
            COLOR_CODEC, SpeedStatePayload::color,
            ByteBufCodecs.VAR_INT, SpeedStatePayload::abilities,
            SpeedStatePayload::new);

    public static SpeedStatePayload of(Entity entity, SpeedData data) {
        return new SpeedStatePayload(entity.getId(), data.speedster(), data.active(), data.level(), data.color(), data.abilities());
    }

    public SpeedData toData() {
        return new SpeedData(speedster, active, level, color, abilities);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
