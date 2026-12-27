package ru.skycanvas.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import ru.skycanvas.network.SkyStatePayload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SkyConfigManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static SkyConfig config = SkyConfig.defaults();
    private static Path configPath;

    private SkyConfigManager() {
    }

    public static synchronized SkyConfig get() {
        return config;
    }

    public static synchronized void load(MinecraftServer server) {
        configPath = server.getWorldPath(LevelResource.ROOT).resolve("skycanvas.json");
        if (!Files.exists(configPath)) {
            config = SkyConfig.defaults();
            save();
            return;
        }
        try {
            config = fromJson(Files.readString(configPath));
            LOGGER.info("Loaded SkyCanvas settings from {}", configPath);
        } catch (Exception exception) {
            LOGGER.error("Could not load SkyCanvas settings; using defaults", exception);
            config = SkyConfig.defaults();
        }
    }

    public static synchronized void save() {
        if (configPath == null) return;
        try {
            config.sanitize();
            Path parent = configPath.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(configPath, GSON.toJson(config));
        } catch (IOException exception) {
            LOGGER.error("Could not save SkyCanvas settings", exception);
        }
    }

    public static synchronized String toJson(SkyConfig value) {
        value.sanitize();
        return GSON.toJson(value);
    }

    public static synchronized SkyConfig fromJson(String json) {
        try {
            if (json == null || json.length() > 28_000) return SkyConfig.defaults();
            SkyConfig decoded = GSON.fromJson(json, SkyConfig.class);
            if (decoded == null) decoded = SkyConfig.defaults();
            decoded.sanitize();
            return decoded;
        } catch (RuntimeException exception) {
            LOGGER.warn("Received invalid SkyCanvas configuration", exception);
            return SkyConfig.defaults();
        }
    }

    public static synchronized void replaceAndSync(String json, MinecraftServer server) {
        if (json == null || json.length() > 28_000) return;
        config = fromJson(json);
        save();
        syncAll(server);
    }

    public static synchronized void saveAndSync(MinecraftServer server) {
        save();
        syncAll(server);
    }

    public static synchronized void syncAll(MinecraftServer server) {
        PacketDistributor.sendToAllPlayers(new SkyStatePayload(toJson(config)));
    }

    public static synchronized void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SkyStatePayload(toJson(config)));
    }
}