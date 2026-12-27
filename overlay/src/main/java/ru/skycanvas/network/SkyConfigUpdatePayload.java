package ru.skycanvas.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import ru.skycanvas.SkyCanvas;
import ru.skycanvas.config.SkyConfig;
import ru.skycanvas.config.SkyConfigManager;

public record SkyConfigUpdatePayload(int skyColor, boolean enabled) implements CustomPacketPayload {
    public static final Type<SkyConfigUpdatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(SkyCanvas.MOD_ID, "update_sky_config")
    );

    public static final StreamCodec<ByteBuf, SkyConfigUpdatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            SkyConfigUpdatePayload::skyColor,
            ByteBufCodecs.BOOL,
            SkyConfigUpdatePayload::enabled,
            SkyConfigUpdatePayload::new
    );

    public static void handle(SkyConfigUpdatePayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;

        if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
            player.sendSystemMessage(Component.literal("SkyCanvas: нужны права оператора, чтобы менять настройки неба."));
            return;
        }

        SkyConfig config = SkyConfigManager.get();
        config.skyColor = payload.skyColor() | 0xFF000000;
        config.enabled = payload.enabled();
        SkyConfigManager.saveAndSync(player.createCommandSourceStack().getServer());
        player.sendSystemMessage(Component.literal("SkyCanvas: настройки неба сохранены."));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}