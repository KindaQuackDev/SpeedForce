package com.speedforce.network;

import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedPowerHandler;
import com.speedforce.power.SpeedStates;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Payload registration. Handlers run on the main thread (the 1.21.1 default). */
public final class ModNetwork {
    private static final String PROTOCOL = "1";

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        registrar.playToServer(SpeedControlPayload.TYPE, SpeedControlPayload.STREAM_CODEC, ModNetwork::handleControl);
        registrar.playToClient(SpeedStatePayload.TYPE, SpeedStatePayload.STREAM_CODEC, ModNetwork::handleState);
    }

    private static void handleControl(SpeedControlPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            SpeedPowerHandler.handle(player, payload.action());
        }
    }

    /** Client side, but touches only the side-neutral cache so this class stays safe to load on servers. */
    private static void handleState(SpeedStatePayload payload, IPayloadContext context) {
        SpeedStates.putClient(payload.entityId(), new SpeedData(payload.active(), payload.level(), payload.color()));
    }

    private ModNetwork() {}
}
