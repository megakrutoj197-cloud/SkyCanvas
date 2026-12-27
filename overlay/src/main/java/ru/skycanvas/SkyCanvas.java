package ru.skycanvas;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import ru.skycanvas.client.ClientKeyEvents;
import ru.skycanvas.client.ClientModEvents;
import ru.skycanvas.network.NetworkHandler;
import ru.skycanvas.server.ServerEvents;

@Mod(SkyCanvas.MOD_ID)
public final class SkyCanvas {
    public static final String MOD_ID = "skycanvas";

    public SkyCanvas(IEventBus modEventBus) {
        modEventBus.addListener(NetworkHandler::registerPayloads);
        NeoForge.EVENT_BUS.register(ServerEvents.class);

        if (FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.CLIENT) {
            modEventBus.addListener(ClientModEvents::registerKeyMappings);
            NeoForge.EVENT_BUS.register(ClientKeyEvents.class);
        }
    }
}