package ru.skycanvas.network;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class NetworkHandler {
    private NetworkHandler() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(SkyStatePayload.TYPE, SkyStatePayload.STREAM_CODEC);
        registrar.playToServer(SkyConfigUpdatePayload.TYPE, SkyConfigUpdatePayload.STREAM_CODEC, SkyConfigUpdatePayload::handle);
    }
}