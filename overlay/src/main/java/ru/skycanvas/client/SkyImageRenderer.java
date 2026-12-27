package ru.skycanvas.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ru.skycanvas.config.SkyConfig;

import java.util.Base64;
import java.util.Objects;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

public final class SkyImageRenderer {
    private static final Identifier IMAGE_TEXTURE = Identifier.fromNamespaceAndPath("skycanvas", "uploaded_sky_image");
    private static final float DISTANCE = 105.0F;
    private static final int FULL_BRIGHT = 15_728_880;

    private static String loadedData = "";
    private static float aspectRatio = 1.0F;
    private static boolean failed;
    private static final Logger LOGGER = LogUtils.getLogger();

    private SkyImageRenderer() {
    }

    public static void render(SkyConfig config, org.joml.Matrix4f modelView,
                              org.joml.Quaternionf cameraOrientation,
                              MultiBufferSource.BufferSource buffers) {
        if (config.imageBase64 == null || config.imageBase64.isBlank()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (!ensureTexture(config.imageBase64, minecraft)) return;

        double yaw = Math.toRadians(config.imageYaw);
        double pitch = Math.toRadians(config.imagePitch);
        float cosPitch = (float) Math.cos(pitch);
        float dx = (float) (-Math.sin(yaw) * cosPitch);
        float dy = (float) (-Math.sin(pitch));
        float dz = (float) (Math.cos(yaw) * cosPitch);

        org.joml.Matrix4f pose = new org.joml.Matrix4f(modelView);
        pose.translate(dx * DISTANCE, dy * DISTANCE, dz * DISTANCE);
        pose.rotate(cameraOrientation);

        float height = 16.0F * config.imageScale;
        float width = height * aspectRatio;
        VertexConsumer consumer = buffers.getBuffer(RenderTypes.text(IMAGE_TEXTURE));
        consumer.addVertex(pose, -width / 2, -height / 2, 0).setColor(0xFFFFFFFF).setUv(0, 1).setOverlay(0).setLight(FULL_BRIGHT).setNormal(0, 0, 1);
        consumer.addVertex(pose, -width / 2, height / 2, 0).setColor(0xFFFFFFFF).setUv(0, 0).setOverlay(0).setLight(FULL_BRIGHT).setNormal(0, 0, 1);
        consumer.addVertex(pose, width / 2, height / 2, 0).setColor(0xFFFFFFFF).setUv(1, 0).setOverlay(0).setLight(FULL_BRIGHT).setNormal(0, 0, 1);
        consumer.addVertex(pose, width / 2, -height / 2, 0).setColor(0xFFFFFFFF).setUv(1, 1).setOverlay(0).setLight(FULL_BRIGHT).setNormal(0, 0, 1);
    }

    private static boolean ensureTexture(String encoded, Minecraft minecraft) {
        if (Objects.equals(loadedData, encoded)) return !failed;
        loadedData = encoded;
        failed = false;
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            if (bytes.length == 0 || bytes.length > 16_500) throw new IllegalArgumentException("Image payload too large");
            NativeImage image = NativeImage.read(bytes);
            if (image.getWidth() > 256 || image.getHeight() > 256) {
                image.close();
                throw new IllegalArgumentException("Image dimensions exceed 256x256");
            }
            aspectRatio = Math.max(0.25F, Math.min(4.0F, image.getWidth() / (float) image.getHeight()));
            minecraft.getTextureManager().register(IMAGE_TEXTURE, new DynamicTexture(() -> "SkyCanvas imported image", image));
            return true;
        } catch (Exception exception) {
            failed = true;
            loadedData = encoded;
            LOGGER.error("SkyCanvas could not decode the uploaded sky image", exception);
            return false;
        }
    }
}