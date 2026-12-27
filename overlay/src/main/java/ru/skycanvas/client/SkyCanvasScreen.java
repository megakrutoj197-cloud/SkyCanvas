package ru.skycanvas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import ru.skycanvas.config.SkyConfig;
import ru.skycanvas.network.SkyConfigUpdatePayload;

import java.util.Locale;

public final class SkyCanvasScreen extends Screen {
    private static final int PANEL_WIDTH = 350;
    private static final int PANEL_HEIGHT = 220;
    private static final int HUE_WIDTH = 252;
    private static final int BRIGHTNESS_WIDTH = 252;

    private int panelLeft;
    private int panelTop;
    private int hueX;
    private int hueY;
    private int brightnessX;
    private int brightnessY;

    private float hue;
    private float saturation;
    private float brightness;
    private int selectedColor;
    private boolean enabled;
    private int activeSlider;
    private double dragMouseX;

    public SkyCanvasScreen() {
        super(Component.literal("SkyCanvas"));
        SkyConfig config = ClientSkyState.get();
        float[] hsv = rgbToHsv(config.skyColor);
        hue = hsv[0];
        saturation = Math.max(0.35F, hsv[1]);
        brightness = Math.max(0.35F, hsv[2]);
        selectedColor = config.skyColor | 0xFF000000;
        enabled = config.enabled;
    }

    @Override
    protected void init() {
        panelLeft = (width - PANEL_WIDTH) / 2;
        panelTop = (height - PANEL_HEIGHT) / 2;
        hueX = panelLeft + 82;
        hueY = panelTop + 82;
        brightnessX = panelLeft + 82;
        brightnessY = panelTop + 137;

        addRenderableWidget(Button.builder(toggleLabel(), button -> {
            enabled = !enabled;
            button.setMessage(toggleLabel());
        }).bounds(panelLeft + 16, panelTop + 184, 104, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Сохранить"), button -> save())
                .bounds(panelLeft + 128, panelTop + 184, 104, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Закрыть"), button -> onClose())
                .bounds(panelLeft + 240, panelTop + 184, 94, 20).build());
    }

    private Component toggleLabel() {
        return Component.literal(enabled ? "Небо: ВКЛ" : "Небо: ВЫКЛ");
    }

    private void save() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null) {
            ClientPacketDistributor.sendToServer(new SkyConfigUpdatePayload(selectedColor, enabled));
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Do not call Screen.renderBackground here: on 1.21.11 it requests a blur pass,
        // which can crash when another screen/background hook already blurred this frame.
        graphics.fill(0, 0, width, height, 0x80000000);
        graphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xEE111827);
        graphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + 2, 0xFF65B8FF);
        graphics.drawCenteredString(font, "Настройки неба SkyCanvas", width / 2, panelTop + 14, 0xFFFFFFFF);

        graphics.drawString(font, "Выбранный цвет", panelLeft + 16, panelTop + 51, 0xFFE5E7EB, false);
        graphics.fill(panelLeft + 18, panelTop + 66, panelLeft + 64, panelTop + 112, 0xFF000000);
        graphics.fill(panelLeft + 20, panelTop + 68, panelLeft + 62, panelTop + 110, selectedColor);
        String hex = String.format(Locale.ROOT, "#%06X", selectedColor & 0xFFFFFF);
        graphics.drawString(font, hex, panelLeft + 16, panelTop + 119, 0xFFFFFFFF, false);

        graphics.drawString(font, "Цвет — передвигай ползунок", hueX, panelTop + 65, 0xFFE5E7EB, false);
        drawHueBar(graphics);
        drawSliderMarker(graphics, hueX, hueY, HUE_WIDTH, hue);

        graphics.drawString(font, "Яркость цвета", brightnessX, panelTop + 120, 0xFFE5E7EB, false);
        drawBrightnessBar(graphics);
        drawSliderMarker(graphics, brightnessX, brightnessY, BRIGHTNESS_WIDTH, (brightness - 0.12F) / 0.88F);

        graphics.drawCenteredString(font, "Нажми O в игре, чтобы снова открыть это меню", width / 2, panelTop + 162, 0xFF9CA3AF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawHueBar(GuiGraphics graphics) {
        for (int i = 0; i < HUE_WIDTH; i++) {
            int color = hsvToRgb(i / (float) (HUE_WIDTH - 1), 1.0F, 1.0F);
            graphics.fill(hueX + i, hueY, hueX + i + 1, hueY + 14, color);
        }
        graphics.fill(hueX - 1, hueY - 1, hueX + HUE_WIDTH + 1, hueY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, hueY + 14, hueX + HUE_WIDTH + 1, hueY + 15, 0xFFFFFFFF);
    }

    private void drawBrightnessBar(GuiGraphics graphics) {
        for (int i = 0; i < BRIGHTNESS_WIDTH; i++) {
            float value = 0.12F + 0.88F * i / (BRIGHTNESS_WIDTH - 1.0F);
            int color = hsvToRgb(hue, saturation, value);
            graphics.fill(brightnessX + i, brightnessY, brightnessX + i + 1, brightnessY + 12, color);
        }
        graphics.fill(brightnessX - 1, brightnessY - 1, brightnessX + BRIGHTNESS_WIDTH + 1, brightnessY, 0xFFFFFFFF);
        graphics.fill(brightnessX - 1, brightnessY + 12, brightnessX + BRIGHTNESS_WIDTH + 1, brightnessY + 13, 0xFFFFFFFF);
    }

    private static void drawSliderMarker(GuiGraphics graphics, int x, int y, int sliderWidth, float value) {
        int markerX = x + Math.round(clamp01(value) * (sliderWidth - 1));
        graphics.fill(markerX - 2, y - 3, markerX + 3, y + 17, 0xFF101010);
        graphics.fill(markerX - 1, y - 2, markerX + 2, y + 16, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        if (click.button() == 0 && inside(mouseX, mouseY, hueX, hueY - 3, HUE_WIDTH, 20)) {
            activeSlider = 1;
            dragMouseX = mouseX;
            updateHue(mouseX);
            return true;
        }
        if (click.button() == 0 && inside(mouseX, mouseY, brightnessX, brightnessY - 3, BRIGHTNESS_WIDTH, 20)) {
            activeSlider = 2;
            dragMouseX = mouseX;
            updateBrightness(mouseX);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        if (activeSlider != 0) {
            dragMouseX += offsetX;
            if (activeSlider == 1) updateHue(dragMouseX);
            else updateBrightness(dragMouseX);
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (activeSlider != 0) {
            activeSlider = 0;
            return true;
        }
        return super.mouseReleased(click);
    }

    private void updateHue(double mouseX) {
        hue = clamp01((float) ((mouseX - hueX) / (HUE_WIDTH - 1.0F)));
        updateSelectedColor();
    }

    private void updateBrightness(double mouseX) {
        float amount = clamp01((float) ((mouseX - brightnessX) / (BRIGHTNESS_WIDTH - 1.0F)));
        brightness = 0.12F + amount * 0.88F;
        updateSelectedColor();
    }

    private void updateSelectedColor() {
        selectedColor = hsvToRgb(hue, saturation, brightness);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static int hsvToRgb(float h, float s, float v) {
        float scaled = (h - (float) Math.floor(h)) * 6.0F;
        int sector = (int) scaled;
        float fraction = scaled - sector;
        float p = v * (1.0F - s);
        float q = v * (1.0F - fraction * s);
        float t = v * (1.0F - (1.0F - fraction) * s);
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return 0xFF000000 | (Math.round(r * 255.0F) << 16) | (Math.round(g * 255.0F) << 8) | Math.round(b * 255.0F);
    }

    private static float[] rgbToHsv(int argb) {
        float r = ((argb >> 16) & 255) / 255.0F;
        float g = ((argb >> 8) & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h;
        if (delta == 0.0F) h = 0.0F;
        else if (max == r) h = ((g - b) / delta) % 6.0F;
        else if (max == g) h = (b - r) / delta + 2.0F;
        else h = (r - g) / delta + 4.0F;
        h /= 6.0F;
        if (h < 0.0F) h += 1.0F;
        float s = max == 0.0F ? 0.0F : delta / max;
        return new float[]{h, s, max};
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}