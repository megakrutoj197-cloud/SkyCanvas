package ru.skycanvas.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.slf4j.Logger;
import ru.skycanvas.config.SkyConfig;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.Iterator;
import java.util.Objects;

public final class SkyImageRenderer {
    private static final Identifier IMAGE_TEXTURE =
            Identifier.fromNamespaceAndPath("skycanvas", "uploaded_sky_image");
    private static final float DISTANCE = 105.0F;
    private static final int FULL_BRIGHT = 15_728_880;

    private static String loadedData = "";
    private static float aspectRatio = 1.0F;
    private static boolean failed;
    private static final Logger LOGGER = LogUtils.getLogger();

    private SkyImageRenderer() {
    }

    /**
     * Distributes eight copies over two staggered rings on the sky dome.
     * Four images per ring are separated by 90 degrees; the upper ring is
     * rotated by 45 degrees so images never form vertical stacks.
     */
    public static void render(SkyConfig config, Matrix4f modelView,
                              Quaternionf cameraOrientation,
                              MultiBufferSource.BufferSource buffers) {
        if (config.imageBase64 == null || config.imageBase64.isBlank()) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (!ensureTexture(config.imageBase64, minecraft)) return;

        float scale = Math.max(0.2F, Math.min(5.0F, config.imageScale));
        // Keep very wide source images from covering the whole sky at high scale.
        float height = 12.0F * scale * Math.min(1.0F, 2.2F / Math.max(1.0F, aspectRatio));

        for (int ring = 0; ring < 2; ring++) {
            float elevation = ring == 0
                    ? clamp(-config.imagePitch + 6.0F, 14.0F, 34.0F)
                    : clamp(-config.imagePitch + 46.0F, 48.0F, 72.0F);
            float pitch = -elevation;
            float stagger = ring == 0 ? 0.0F : 45.0F;

            for (int column = 0; column < 4; column++) {
                float yaw = config.imageYaw + stagger + column * 90.0F;
                renderStamp(modelView, cameraOrientation, buffers, yaw, pitch, height);
            }
        }
    }

    private static void renderStamp(Matrix4f modelView, Quaternionf cameraOrientation,
                                    MultiBufferSource.BufferSource buffers,
                                    float yawDegrees, float pitchDegrees, float height) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        float cosPitch = (float) Math.cos(pitch);
        float dx = (float) (-Math.sin(yaw) * cosPitch);
        float dy = (float) (-Math.sin(pitch));
        float dz = (float) (Math.cos(yaw) * cosPitch);

        Matrix4f pose = new Matrix4f(modelView);
        pose.translate(dx * DISTANCE, dy * DISTANCE, dz * DISTANCE);
        pose.rotate(cameraOrientation);

        float width = height * aspectRatio;
        VertexConsumer consumer = buffers.getBuffer(RenderTypes.textSeeThrough(IMAGE_TEXTURE));

        // Consistent winding and UVs keep the image visible from the sky-facing side.
        consumer.addVertex(pose, -width / 2.0F,  height / 2.0F, 0.0F)
                .setColor(0xFFFFFFFF).setUv(0.0F, 0.0F).setLight(FULL_BRIGHT);
        consumer.addVertex(pose, -width / 2.0F, -height / 2.0F, 0.0F)
                .setColor(0xFFFFFFFF).setUv(0.0F, 1.0F).setLight(FULL_BRIGHT);
        consumer.addVertex(pose,  width / 2.0F, -height / 2.0F, 0.0F)
                .setColor(0xFFFFFFFF).setUv(1.0F, 1.0F).setLight(FULL_BRIGHT);
        consumer.addVertex(pose,  width / 2.0F,  height / 2.0F, 0.0F)
                .setColor(0xFFFFFFFF).setUv(1.0F, 0.0F).setLight(FULL_BRIGHT);
    }

    // The server stores compact JPEG data. ImageIO decodes it before copying
    // ARGB pixels into NativeImage, whose built-in reader only accepts PNG.
    private static NativeImage decodeImage(byte[] bytes) throws Exception {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IllegalArgumentException("Invalid image stream");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Unknown image format");

            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 256 || height > 256) {
                    throw new IllegalArgumentException("Image dimensions exceed 256x256");
                }

                BufferedImage source = reader.read(0);
                NativeImage result = new NativeImage(width, height, false);
                try {
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            result.setPixel(x, y, source.getRGB(x, y));
                        }
                    }
                    return result;
                } catch (RuntimeException exception) {
                    result.close();
                    throw exception;
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean ensureTexture(String encoded, Minecraft minecraft) {
        if (Objects.equals(loadedData, encoded)) return !failed;

        loadedData = encoded;
        failed = false;
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            if (bytes.length == 0 || bytes.length > 16_500) {
                throw new IllegalArgumentException("Image payload too large");
            }

            NativeImage image = decodeImage(bytes);
            try {
                aspectRatio = clamp(image.getWidth() / (float) image.getHeight(), 0.25F, 4.0F);
                minecraft.getTextureManager().register(
                        IMAGE_TEXTURE,
                        new DynamicTexture(() -> "SkyCanvas imported image", image)
                );
                return true;
            } catch (RuntimeException exception) {
                image.close();
                throw exception;
            }
        } catch (Exception exception) {
            failed = true;
            LOGGER.error("SkyCanvas could not decode the uploaded sky image", exception);
            return false;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
