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
import ru.skycanvas.config.SkyConfigManager;

public record SkyConfigUpdatePayload(String json) implements CustomPacketPayload {
    public static final Type<SkyConfigUpdatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(SkyCanvas.MOD_ID, "update_sky_config")
    );

    public static final StreamCodec<ByteBuf, SkyConfigUpdatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            SkyConfigUpdatePayload::json,
            SkyConfigUpdatePayload::new
    );

    public static void handle(SkyConfigUpdatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (payload.json() == null || payload.json().length() > 28_000) {
                player.sendSystemMessage(Component.literal("SkyCanvas: настройки слишком большие."));
                return;
            }
            if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                player.sendSystemMessage(Component.literal("SkyCanvas: менять небо может только оператор."));
                return;
            }
            SkyConfigManager.replaceAndSync(payload.json(), player.createCommandSourceStack().getServer());
            player.sendSystemMessage(Component.literal("SkyCanvas: настройки сохранены для всех игроков."));
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}