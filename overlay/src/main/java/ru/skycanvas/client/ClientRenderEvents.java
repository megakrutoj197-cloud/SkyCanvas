package ru.skycanvas.client;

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
    private static final float SKY_TEXT_DISTANCE = 120.0F;
    private static final float BASE_TEXT_SCALE = 0.06F;
    private static final int FULL_BRIGHT = 15_728_880;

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
     * Match the air fog to the custom sky color. Vanilla otherwise leaves a dark
     * horizon fog behind the recolored sky disc, which creates a black seam.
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
        if (!config.enabled || (config.texts.isEmpty() && (config.imageBase64 == null || config.imageBase64.isBlank()))) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        LevelRenderState levelState = event.getLevelRenderState();
        if (!levelState.cameraRenderState.initialized || levelState.cameraRenderState.orientation == null) return;

        Font font = minecraft.font;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Quaternionf cameraOrientation = new Quaternionf(levelState.cameraRenderState.orientation);
        double time = System.currentTimeMillis() / 1000.0;

        for (SkyText skyText : config.texts) {
            if (skyText.text == null || skyText.text.isBlank()) continue;
            double yaw = Math.toRadians(skyText.yaw);
            double pitch = Math.toRadians(skyText.pitch);
            float cosPitch = (float) Math.cos(pitch);
            float directionX = (float) (-Math.sin(yaw) * cosPitch);
            float directionY = (float) (-Math.sin(pitch));
            float directionZ = (float) (Math.cos(yaw) * cosPitch);

            Matrix4f pose = new Matrix4f(event.getModelViewMatrix());
            pose.translate(directionX * SKY_TEXT_DISTANCE, directionY * SKY_TEXT_DISTANCE, directionZ * SKY_TEXT_DISTANCE);
            pose.rotate(cameraOrientation);

            float animatedScale = 1.0F;
            float verticalOffset = 0.0F;
            int animatedColor = skyText.color;
            switch (skyText.animation) {
                case "pulse" -> animatedScale = 1.0F + 0.16F * (float) Math.sin(time * 2.5);
                case "rainbow" -> animatedColor = hsvToRgb((float) ((time * 0.12) % 1.0), 0.92F, 1.0F);
                case "wave" -> verticalOffset = (float) Math.sin(time * 2.4 + skyText.yaw * 0.04) * 2.5F;
                case "blink" -> {
                    if (((long) (time * 2.0)) % 2L == 0L) animatedColor = (animatedColor & 0x00FFFFFF) | 0x55000000;
                }
                case "spin" -> pose.rotateZ((float) Math.sin(time * 1.4) * 0.22F);
                default -> { }
            }
            pose.translate(0.0F, verticalOffset, 0.0F);

            float scale = BASE_TEXT_SCALE * skyText.scale * animatedScale;
            float textWidth = font.width(skyText.text);
            pose.translate(-textWidth / 2.0F, -font.lineHeight / 2.0F, 0.0F);
            pose.scale(scale, -scale, scale);

            font.drawInBatch(skyText.text, 0.0F, 0.0F, animatedColor, true, pose, buffers,
                    Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        }
        SkyImageRenderer.render(config, event.getModelViewMatrix(), cameraOrientation, buffers);
        buffers.endBatch();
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