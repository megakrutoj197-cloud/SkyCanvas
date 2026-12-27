package ru.skycanvas.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import ru.skycanvas.SkyCanvas;
import ru.skycanvas.config.SkyConfig;
import ru.skycanvas.config.SkyText;

@EventBusSubscriber(modid = SkyCanvas.MOD_ID, value = Dist.CLIENT)
public final class ClientRenderEvents {
    private static final float SKY_TEXT_DISTANCE = 145.0F;
    private static final float BASE_TEXT_SCALE = 0.052F;
    private static final int FULL_BRIGHT = 15_728_880;
    private static final int STAMPS_PER_TEXT = 20;
    private static final int MAX_TOTAL_STAMPS = 160;

    private ClientRenderEvents() {
    }

    @SubscribeEvent
    public static void onExtractLevelRenderState(ExtractLevelRenderStateEvent event) {
        SkyConfig config = ClientSkyState.get();
        if (!config.enabled) return;
        LevelRenderState state = event.getRenderState();
        state.skyRenderState.skyColor = config.skyColor;
        state.skyRenderState.starBrightness = config.stars;
        state.skyRenderState.sunriseAndSunsetColor = 0;
    }

    /**
     * Keep the air fog in the same color family as the custom sky to avoid
     * the dark ring at the horizon. Fluids retain their vanilla fog.
     */
    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        SkyConfig config = ClientSkyState.get();
        if (!config.enabled || event.getCamera().getFluidInCamera() != FogType.NONE) return;

        int color = config.skyColor;
        event.setRed(((color >> 16) & 255) / 255.0F);
        event.setGreen(((color >> 8) & 255) / 255.0F);
        event.setBlue((color & 255) / 255.0F);
    }

    @SubscribeEvent
    public static void onAfterSky(RenderLevelStageEvent.AfterSky event) {
        SkyConfig config = ClientSkyState.get();
        boolean hasImage = config.imageBase64 != null && !config.imageBase64.isBlank();
        if (!config.enabled || (config.texts.isEmpty() && !hasImage)) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        LevelRenderState levelState = event.getLevelRenderState();
        if (!levelState.cameraRenderState.initialized || levelState.cameraRenderState.orientation == null) return;

        Font font = minecraft.font;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Quaternionf cameraOrientation = new Quaternionf(levelState.cameraRenderState.orientation);
        double time = System.currentTimeMillis() / 1000.0;
        int renderedStamps = 0;

        for (SkyText skyText : config.texts) {
            if (skyText.text == null || skyText.text.isBlank() || renderedStamps >= MAX_TOTAL_STAMPS) continue;

            // Stable pseudo-random positions make each saved text layer look like a small
            // constellation spread around the whole sky, rather than one easy-to-miss sign.
            long seed = 0x9E3779B97F4A7C15L
                    ^ ((long) skyText.id.hashCode() * 0xBF58476D1CE4E5B9L)
                    ^ ((long) skyText.text.hashCode() * 0x94D049BB133111EBL);
            Random random = new Random(seed);
            double yawPhase = random.nextDouble() * 360.0;
            float centerElevation = clamp(-skyText.pitch, 8.0F, 82.0F);

            for (int i = 0; i < STAMPS_PER_TEXT && renderedStamps < MAX_TOTAL_STAMPS; i++) {
                double yaw = Math.toRadians(skyText.yaw + yawPhase + i * 137.507764 + (random.nextDouble() - 0.5) * 10.0);
                float elevation = clamp(centerElevation + (random.nextFloat() - 0.5F) * 38.0F, 8.0F, 82.0F);
                double pitch = Math.toRadians(elevation);
                float cosPitch = (float) Math.cos(pitch);
                float directionX = (float) (-Math.sin(yaw) * cosPitch);
                float directionY = (float) Math.sin(pitch);
                float directionZ = (float) (Math.cos(yaw) * cosPitch);

                Matrix4f pose = new Matrix4f(event.getModelViewMatrix());
                pose.translate(directionX * SKY_TEXT_DISTANCE, directionY * SKY_TEXT_DISTANCE, directionZ * SKY_TEXT_DISTANCE);
                // Counter-rotate the camera view so the text remains a readable billboard.
                pose.rotate(cameraOrientation);

                double animationTime = time + i * 0.19;
                float animatedScale = 1.0F;
                float verticalOffset = 0.0F;
                int animatedColor = skyText.color;
                int alpha = 105 + random.nextInt(66);

                switch (skyText.animation) {
                    case "pulse" -> animatedScale = 0.88F + 0.16F * (float) Math.sin(animationTime * 2.2);
                    case "rainbow" -> animatedColor = hsvToRgb((float) ((animationTime * 0.10) % 1.0), 0.88F, 1.0F);
                    case "wave" -> verticalOffset = (float) Math.sin(animationTime * 2.0) * 1.1F;
                    case "blink" -> {
                        if (((long) (animationTime * 1.7)) % 2L == 0L) alpha = 24;
                    }
                    case "spin" -> pose.rotateZ((float) Math.sin(animationTime * 1.3) * 0.20F);
                    default -> { }
                }

                pose.translate(0.0F, verticalOffset, 0.0F);
                float sizeJitter = 0.82F + random.nextFloat() * 0.36F;
                float scale = BASE_TEXT_SCALE * skyText.scale * animatedScale * sizeJitter;
                float textWidth = font.width(skyText.text);
                pose.translate(-textWidth / 2.0F, -font.lineHeight / 2.0F, 0.0F);
                pose.scale(scale, -scale, scale);

                int drawColor = (alpha << 24) | (animatedColor & 0x00FFFFFF);
                font.drawInBatch(skyText.text, 0.0F, 0.0F, drawColor, true, pose, buffers,
                        Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
                renderedStamps++;
            }
        }

        SkyImageRenderer.render(config, event.getModelViewMatrix(), cameraOrientation, buffers);
        buffers.endBatch();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int hsvToRgb(float hue, float saturation, float value) {
        float h = (hue - (float) Math.floor(hue)) * 6.0F;
        int sector = (int) h;
        float f = h - sector;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - f * saturation);
        float t = value * (1.0F - (1.0F - f) * saturation);
        float r, g, b;
        switch (sector % 6) {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }
}