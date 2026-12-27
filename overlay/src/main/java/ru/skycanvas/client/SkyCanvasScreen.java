package ru.skycanvas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import ru.skycanvas.config.SkyConfig;
import ru.skycanvas.config.SkyConfigManager;
import ru.skycanvas.config.SkyText;
import ru.skycanvas.network.SkyConfigUpdatePayload;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;

public final class SkyCanvasScreen extends Screen {
    private static final String[] ANIMATIONS = {"none", "pulse", "rainbow", "wave", "blink", "spin"};
    private static final String[] ANIMATION_NAMES = {"Нет", "Пульсация", "Радуга", "Волна", "Мигание", "Вращение"};

    private SkyConfig working;
    private int tab;
    private int selectedIndex = -1;
    private int panelLeft, panelTop, panelWidth, panelHeight;
    private int hueX, hueY, brightnessY, starsY, sliderWidth, activeSlider;
    private float hue, saturation, brightness;
    private int selectedColor;
    private boolean updatingFields;

    private EditBox redBox, greenBox, blueBox;
    private EditBox textBox, yawBox, pitchBox, scaleBox;
    private Button skyTabButton, textTabButton, imageTabButton, enabledButton;
    private Button previousButton, nextButton, animationButton, importImageButton, removeImageButton;
    private Button addButton, deleteButton, saveButton, closeButton;

    public SkyCanvasScreen() {
        super(Component.literal("SkyCanvas"));
        working = SkyConfigManager.fromJson(SkyConfigManager.toJson(ClientSkyState.get()));
        if (!working.texts.isEmpty()) selectedIndex = 0;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(440, width - 12);
        panelHeight = Math.min(258, height - 8);
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - panelHeight) / 2;
        hueX = panelLeft + 18;
        sliderWidth = panelWidth - 36;
        brightnessY = panelTop + 130;
        starsY = panelTop + 157;

        skyTabButton = addRenderableWidget(Button.builder(Component.literal("Небо"), b -> switchTab(0))
                .bounds(panelLeft + 16, panelTop + 26, 72, 20).build());
        textTabButton = addRenderableWidget(Button.builder(Component.literal("Текст"), b -> switchTab(1))
                .bounds(panelLeft + 94, panelTop + 26, 78, 20).build());
        imageTabButton = addRenderableWidget(Button.builder(Component.literal("Фото"), b -> switchTab(2))
                .bounds(panelLeft + 178, panelTop + 26, 72, 20).build());

        textBox = addRenderableWidget(new EditBox(font, panelLeft + 18, panelTop + 67, panelWidth - 36, 20, Component.literal("Текст надписи")));
        textBox.setMaxLength(128);
        previousButton = addRenderableWidget(Button.builder(Component.literal("◀"), b -> moveSelection(-1))
                .bounds(panelLeft + 18, panelTop + 96, 54, 19).build());
        nextButton = addRenderableWidget(Button.builder(Component.literal("▶"), b -> moveSelection(1))
                .bounds(panelLeft + 78, panelTop + 96, 54, 19).build());

        yawBox = addRenderableWidget(numberBox(panelLeft + 18, panelTop + 132, 62, "Yaw"));
        pitchBox = addRenderableWidget(numberBox(panelLeft + 90, panelTop + 132, 62, "Pitch"));
        scaleBox = addRenderableWidget(numberBox(panelLeft + 162, panelTop + 132, 62, "Scale"));

        animationButton = addRenderableWidget(Button.builder(Component.literal("Анимация: Нет"), b -> cycleAnimation())
                .bounds(panelLeft + 18, panelTop + 163, 154, 20).build());
        importImageButton = addRenderableWidget(Button.builder(Component.literal("Импорт фото"), b -> importImage())
                .bounds(panelLeft + 180, panelTop + 163, 112, 20).build());
        removeImageButton = addRenderableWidget(Button.builder(Component.literal("Убрать фото"), b -> removeImage())
                .bounds(panelLeft + 300, panelTop + 163, 112, 20).build());

        redBox = addRenderableWidget(rgbBox(panelLeft + 18, panelTop + 178));
        greenBox = addRenderableWidget(rgbBox(panelLeft + 72, panelTop + 178));
        blueBox = addRenderableWidget(rgbBox(panelLeft + 126, panelTop + 178));
        redBox.setResponder(v -> onRgbChanged());
        greenBox.setResponder(v -> onRgbChanged());
        blueBox.setResponder(v -> onRgbChanged());

        int rowY = panelTop + 235;
        enabledButton = addRenderableWidget(Button.builder(enabledLabel(), b -> {
            working.enabled = !working.enabled;
            b.setMessage(enabledLabel());
        }).bounds(panelLeft + 12, rowY, Math.max(64, (int)(panelWidth * 0.19)), 18).build());
        addButton = addRenderableWidget(Button.builder(Component.literal("+ Текст"), b -> addText())
                .bounds(panelLeft + (int)(panelWidth * 0.21), rowY, Math.max(55, (int)(panelWidth * 0.16)), 18).build());
        deleteButton = addRenderableWidget(Button.builder(Component.literal("Удалить"), b -> deleteText())
                .bounds(panelLeft + (int)(panelWidth * 0.38), rowY, Math.max(55, (int)(panelWidth * 0.16)), 18).build());
        saveButton = addRenderableWidget(Button.builder(Component.literal("Сохранить"), b -> save())
                .bounds(panelLeft + (int)(panelWidth * 0.55), rowY, Math.max(66, (int)(panelWidth * 0.18)), 18).build());
        closeButton = addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose())
                .bounds(panelLeft + (int)(panelWidth * 0.75), rowY, Math.max(70, (int)(panelWidth * 0.23)), 18).build());

        updateVisibility();
        loadColorFields();
        loadTextFields();
    }

    private EditBox numberBox(int x, int y, int w, String hint) {
        EditBox box = new EditBox(font, x, y, w, 18, Component.literal(hint));
        box.setMaxLength(8);
        return box;
    }

    private EditBox rgbBox(int x, int y) {
        EditBox box = new EditBox(font, x, y, 44, 18, Component.literal("RGB"));
        box.setMaxLength(3);
        return box;
    }

    private Component enabledLabel() {
        return Component.literal(working.enabled ? "Небо: ВКЛ" : "Небо: ВЫКЛ");
    }

    private void switchTab(int next) {
        if (tab == 1) captureTextFields();
        if (tab == 2) captureImageFields();
        tab = next;
        updateVisibility();
        loadColorFields();
        if (tab == 1) loadTextFields();
        if (tab == 2) loadImageFields();
    }

    private void updateVisibility() {
        boolean sky = tab == 0;
        boolean text = tab == 1;
        boolean photo = tab == 2;
        skyTabButton.setMessage(Component.literal(sky ? "• Небо" : "Небо"));
        textTabButton.setMessage(Component.literal(text ? "• Текст" : "Текст"));
        imageTabButton.setMessage(Component.literal(photo ? "• Фото" : "Фото"));

        textBox.visible = text;
        previousButton.visible = text;
        nextButton.visible = text;
        animationButton.visible = text;
        yawBox.visible = text || photo;
        pitchBox.visible = text || photo;
        scaleBox.visible = text || photo;
        importImageButton.visible = photo;
        removeImageButton.visible = photo;
        removeImageButton.active = working.imageBase64 != null && !working.imageBase64.isBlank();

        enabledButton.visible = sky;
        addButton.visible = text;
        deleteButton.visible = text;
        redBox.visible = sky || text;
        greenBox.visible = sky || text;
        blueBox.visible = sky || text;
        redBox.setY(panelTop + (sky ? 190 : 215));
        greenBox.setY(panelTop + (sky ? 190 : 215));
        blueBox.setY(panelTop + (sky ? 190 : 215));
        hueY = panelTop + (sky ? 82 : 193);
        brightnessY = panelTop + 130;
    }

    private SkyText selectedText() {
        if (selectedIndex < 0 || selectedIndex >= working.texts.size()) return null;
        return working.texts.get(selectedIndex);
    }

    private void loadTextFields() {
        SkyText selected = selectedText();
        if (selected == null) {
            textBox.setValue("");
            yawBox.setValue("0");
            pitchBox.setValue("-12");
            scaleBox.setValue("1");
            animationButton.setMessage(Component.literal("Анимация: Нет"));
            previousButton.active = false;
            nextButton.active = false;
            deleteButton.active = false;
            return;
        }
        textBox.setValue(selected.text);
        yawBox.setValue(Float.toString(selected.yaw));
        pitchBox.setValue(Float.toString(selected.pitch));
        scaleBox.setValue(Float.toString(selected.scale));
        animationButton.setMessage(Component.literal("Анимация: " + animationName(selected.animation)));
        previousButton.active = working.texts.size() > 1;
        nextButton.active = working.texts.size() > 1;
        deleteButton.active = true;
    }

    private void captureTextFields() {
        SkyText selected = selectedText();
        if (selected == null || textBox == null) return;
        selected.text = textBox.getValue();
        selected.yaw = parseFloat(yawBox.getValue(), selected.yaw, -180.0F, 180.0F);
        selected.pitch = parseFloat(pitchBox.getValue(), selected.pitch, -89.0F, 89.0F);
        selected.scale = parseFloat(scaleBox.getValue(), selected.scale, 0.1F, 5.0F);
        selected.sanitize();
    }

    private void loadImageFields() {
        yawBox.setValue(Float.toString(working.imageYaw));
        pitchBox.setValue(Float.toString(working.imagePitch));
        scaleBox.setValue(Float.toString(working.imageScale));
        removeImageButton.active = working.imageBase64 != null && !working.imageBase64.isBlank();
    }

    private void captureImageFields() {
        working.imageYaw = parseFloat(yawBox.getValue(), working.imageYaw, -180.0F, 180.0F);
        working.imagePitch = parseFloat(pitchBox.getValue(), working.imagePitch, -89.0F, 89.0F);
        working.imageScale = parseFloat(scaleBox.getValue(), working.imageScale, 0.2F, 5.0F);
    }

    private void addText() {
        captureTextFields();
        if (working.texts.size() >= 24) return;
        int number = working.texts.size() + 1;
        SkyText created = new SkyText("text_" + number, "Новая надпись", 0.0F, -12.0F, 1.0F, 0xFFFFFFFF);
        working.texts.add(created);
        selectedIndex = working.texts.size() - 1;
        loadTextFields();
        loadColorFields();
    }

    private void deleteText() {
        if (selectedText() == null) return;
        working.texts.remove(selectedIndex);
        if (working.texts.isEmpty()) selectedIndex = -1;
        else selectedIndex = Math.min(selectedIndex, working.texts.size() - 1);
        loadTextFields();
        loadColorFields();
    }

    private void moveSelection(int direction) {
        captureTextFields();
        if (working.texts.isEmpty()) return;
        selectedIndex = (selectedIndex + direction + working.texts.size()) % working.texts.size();
        loadTextFields();
        loadColorFields();
    }

    private void cycleAnimation() {
        SkyText selected = selectedText();
        if (selected == null) return;
        captureTextFields();
        int current = 0;
        for (int i = 0; i < ANIMATIONS.length; i++) if (ANIMATIONS[i].equals(selected.animation)) current = i;
        selected.animation = ANIMATIONS[(current + 1) % ANIMATIONS.length];
        animationButton.setMessage(Component.literal("Анимация: " + animationName(selected.animation)));
    }

    private String animationName(String id) {
        for (int i = 0; i < ANIMATIONS.length; i++) if (ANIMATIONS[i].equals(id)) return ANIMATION_NAMES[i];
        return "Нет";
    }

    private void importImage() {
        captureImageFields();
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Выбери картинку для неба");
            chooser.setFileFilter(new FileNameExtensionFilter("Изображения PNG/JPG", "png", "jpg", "jpeg"));
            if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return;
            File file = chooser.getSelectedFile();
            if (Files.size(file.toPath()) > 20L * 1024L * 1024L) {
                notifyPlayer("Файл слишком большой (лимит исходника 20 МБ).");
                return;
            }
            BufferedImage source = ImageIO.read(file);
            if (source == null || source.getWidth() < 1 || source.getHeight() < 1 || source.getWidth() > 8192 || source.getHeight() > 8192) {
                notifyPlayer("Не удалось прочитать изображение или его размер слишком большой.");
                return;
            }
            byte[] compressed = encodeJpeg(source, 128, 0.72F);
            if (compressed.length > 16_000) compressed = encodeJpeg(source, 96, 0.64F);
            if (compressed.length > 16_000) {
                notifyPlayer("Фото не удалось сжать до лимита 16 КБ. Выбери другое изображение.");
                return;
            }
            working.imageBase64 = Base64.getEncoder().encodeToString(compressed);
            removeImageButton.active = true;
            notifyPlayer("Фото добавлено. Нажми «Сохранить», чтобы отправить его всем игрокам.");
        } catch (Exception exception) {
            notifyPlayer("Ошибка импорта фото: " + exception.getMessage());
        }
    }

    private static byte[] encodeJpeg(BufferedImage source, int maxSide, float quality) throws Exception {
        double ratio = Math.min(1.0, maxSide / (double)Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int)Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int)Math.round(source.getHeight() * ratio));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setColor(java.awt.Color.BLACK);
        graphics.fillRect(0, 0, width, height);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IllegalStateException("JPEG encoder unavailable");
        ImageWriter writer = writers.next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(quality);
            writer.write(null, new IIOImage(scaled, null, null), params);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private void removeImage() {
        working.imageBase64 = "";
        removeImageButton.active = false;
        notifyPlayer("Фото удалено из проекта. Нажми «Сохранить», чтобы убрать его у всех.");
    }

    private void notifyPlayer(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) minecraft.player.displayClientMessage(Component.literal("SkyCanvas: " + message), false);
    }

    private void loadColorFields() {
        int color = tab == 0 ? working.skyColor : (tab == 1 && selectedText() != null ? selectedText().color : 0xFFFFFFFF);
        float[] hsv = rgbToHsv(color);
        hue = hsv[0];
        saturation = hsv[1] < 0.05F ? 0.92F : hsv[1];
        brightness = Math.max(0.12F, hsv[2]);
        selectedColor = color | 0xFF000000;
        if (redBox == null || tab == 2) return;
        updatingFields = true;
        redBox.setValue(Integer.toString((selectedColor >> 16) & 255));
        greenBox.setValue(Integer.toString((selectedColor >> 8) & 255));
        blueBox.setValue(Integer.toString(selectedColor & 255));
        updatingFields = false;
    }

    private void onRgbChanged() {
        if (updatingFields || redBox == null || tab == 2) return;
        try {
            int r = channel(redBox.getValue());
            int g = channel(greenBox.getValue());
            int b = channel(blueBox.getValue());
            selectedColor = 0xFF000000 | (r << 16) | (g << 8) | b;
            float[] hsv = rgbToHsv(selectedColor);
            hue = hsv[0];
            saturation = hsv[1];
            brightness = Math.max(0.12F, hsv[2]);
            applySelectedColor();
        } catch (NumberFormatException ignored) {
            // Let the user finish typing the channel value.
        }
    }

    private int channel(String value) {
        if (value == null || value.isBlank()) throw new NumberFormatException();
        int parsed = Integer.parseInt(value);
        if (parsed < 0 || parsed > 255) throw new NumberFormatException();
        return parsed;
    }

    private void applySelectedColor() {
        selectedColor |= 0xFF000000;
        if (tab == 0) working.skyColor = selectedColor;
        else if (tab == 1 && selectedText() != null) selectedText().color = selectedColor;
    }

    private void updateColorBoxes() {
        if (redBox == null || tab == 2) return;
        updatingFields = true;
        redBox.setValue(Integer.toString((selectedColor >> 16) & 255));
        greenBox.setValue(Integer.toString((selectedColor >> 8) & 255));
        blueBox.setValue(Integer.toString(selectedColor & 255));
        updatingFields = false;
    }

    private void updateHue(double mouseX) {
        hue = clamp01((float)((mouseX - hueX) / (sliderWidth - 1.0F)));
        updateSelectedColor();
    }

    private void updateBrightness(double mouseX) {
        float amount = clamp01((float)((mouseX - hueX) / (sliderWidth - 1.0F)));
        brightness = 0.12F + amount * 0.88F;
        updateSelectedColor();
    }

    private void updateStars(double mouseX) {
        working.stars = clamp01((float)((mouseX - hueX) / (sliderWidth - 1.0F)));
    }

    private void updateSelectedColor() {
        selectedColor = hsvToRgb(hue, saturation, brightness);
        applySelectedColor();
        updateColorBoxes();
    }

    private void save() {
        if (tab == 1) captureTextFields();
        if (tab == 2) captureImageFields();
        if (tab != 2) onRgbChanged();
        working.sanitize();
        String json = SkyConfigManager.toJson(working);
        if (Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(new SkyConfigUpdatePayload(json));
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Solid dim overlay: deliberately no vanilla blur pass (avoids 1.21.11 duplicate-blur crash).
        graphics.fill(0, 0, width, height, 0x99000000);
        graphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, 0xF0141B2B);
        graphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + 2, 0xFF60A5FA);
        graphics.drawCenteredString(font, "SKYCANVAS  •  РЕДАКТОР НЕБА", width / 2, panelTop + 8, 0xFFFFFFFF);
        graphics.drawString(font, "Настройки применяются ко всем игрокам сервера", panelLeft + 18, panelTop + 52, 0xFF9CA3AF, false);

        if (tab == 0) {
            graphics.drawString(font, "Цвет неба", panelLeft + 18, panelTop + 67, 0xFFE5E7EB, false);
            drawHueBar(graphics);
            drawMarker(graphics, hue, hueY);
            graphics.drawString(font, "Яркость", panelLeft + 18, panelTop + 111, 0xFFE5E7EB, false);
            drawBrightnessBar(graphics);
            drawMarker(graphics, (brightness - 0.12F) / 0.88F, brightnessY);
            graphics.drawString(font, "Яркость звёзд", panelLeft + 18, panelTop + 145, 0xFFE5E7EB, false);
            drawStarsBar(graphics);
            drawMarker(graphics, working.stars, starsY);
            graphics.drawString(font, "RGB (каждый канал 0–255)", panelLeft + 18, panelTop + 180, 0xFFE5E7EB, false);
            drawColorPreview(graphics, panelLeft + 200, panelTop + 186);
        } else if (tab == 1) {
            SkyText selected = selectedText();
            graphics.drawString(font, "Текст надписи", panelLeft + 18, panelTop + 56, 0xFFE5E7EB, false);
            graphics.drawString(font, selected == null ? "Нет надписей — нажми «+ Текст»" :
                    "Надпись " + (selectedIndex + 1) + " из " + working.texts.size(), panelLeft + 145, panelTop + 101, 0xFFFFFFFF, false);
            graphics.drawString(font, "Yaw", panelLeft + 18, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Высота", panelLeft + 90, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Размер", panelLeft + 162, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Анимация и цвет надписи", panelLeft + 18, panelTop + 184, 0xFFE5E7EB, false);
            drawHueBar(graphics);
            drawMarker(graphics, hue, hueY);
            drawColorPreview(graphics, panelLeft + 200, panelTop + 213);
        } else {
            graphics.drawString(font, "Изображение в небе", panelLeft + 18, panelTop + 68, 0xFFE5E7EB, false);
            graphics.drawString(font, working.imageBase64 == null || working.imageBase64.isBlank()
                    ? "Фото ещё не импортировано" : "Фото импортировано и готово к отправке всем игрокам",
                    panelLeft + 18, panelTop + 91, 0xFF94A3B8, false);
            graphics.drawString(font, "Yaw", panelLeft + 18, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Высота", panelLeft + 90, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Размер", panelLeft + 162, panelTop + 121, 0xFF9CA3AF, false);
            graphics.drawString(font, "Изображение сжимается перед отправкой (до 16 КБ)", panelLeft + 18, panelTop + 197, 0xFF94A3B8, false);
        }

        if (tab == 0 || tab == 1) {
            graphics.drawString(font, "R", panelLeft + 18, panelTop + (tab == 0 ? 180 : 205), 0xFF9CA3AF, false);
            graphics.drawString(font, "G", panelLeft + 72, panelTop + (tab == 0 ? 180 : 205), 0xFF9CA3AF, false);
            graphics.drawString(font, "B", panelLeft + 126, panelTop + (tab == 0 ? 180 : 205), 0xFF9CA3AF, false);
        }
        graphics.fill(panelLeft + 18, panelTop + panelHeight - 4, panelLeft + panelWidth - 18, panelTop + panelHeight - 3, 0xFF334155);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawHueBar(GuiGraphics graphics) {
        for (int i = 0; i < sliderWidth; i++) {
            graphics.fill(hueX + i, hueY, hueX + i + 1, hueY + 12, hsvToRgb(i / (float)(sliderWidth - 1), 1.0F, 1.0F));
        }
        graphics.fill(hueX - 1, hueY - 1, hueX + sliderWidth + 1, hueY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, hueY + 12, hueX + sliderWidth + 1, hueY + 13, 0xFFFFFFFF);
    }

    private void drawStarsBar(GuiGraphics graphics) {
        for (int i = 0; i < sliderWidth; i++) {
            int channel = Math.round(255.0F * i / (sliderWidth - 1.0F));
            int color = 0xFF000000 | (channel << 16) | (channel << 8) | channel;
            graphics.fill(hueX + i, starsY, hueX + i + 1, starsY + 10, color);
        }
        graphics.fill(hueX - 1, starsY - 1, hueX + sliderWidth + 1, starsY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, starsY + 10, hueX + sliderWidth + 1, starsY + 11, 0xFFFFFFFF);
    }

    private void drawBrightnessBar(GuiGraphics graphics) {
        for (int i = 0; i < sliderWidth; i++) {
            float value = 0.12F + 0.88F * i / (sliderWidth - 1.0F);
            graphics.fill(hueX + i, brightnessY, hueX + i + 1, brightnessY + 12, hsvToRgb(hue, saturation, value));
        }
        graphics.fill(hueX - 1, brightnessY - 1, hueX + sliderWidth + 1, brightnessY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, brightnessY + 12, hueX + sliderWidth + 1, brightnessY + 13, 0xFFFFFFFF);
    }

    private void drawMarker(GuiGraphics graphics, float value, int y) {
        int x = hueX + Math.round(clamp01(value) * (sliderWidth - 1));
        graphics.fill(x - 2, y - 3, x + 3, y + 16, 0xFF101010);
        graphics.fill(x - 1, y - 2, x + 2, y + 15, 0xFFFFFFFF);
    }

    private void drawColorPreview(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 42, y + 28, 0xFF000000);
        graphics.fill(x + 2, y + 2, x + 40, y + 26, selectedColor);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double x = click.x();
        double y = click.y();
        if (tab != 2 && click.button() == 0 && inside(x, y, hueX, hueY - 3, sliderWidth, 18)) {
            activeSlider = 1;
            updateHue(x);
            return true;
        }
        if (tab == 0 && click.button() == 0 && inside(x, y, hueX, brightnessY - 3, sliderWidth, 18)) {
            activeSlider = 2;
            updateBrightness(x);
            return true;
        }
        if (tab == 0 && click.button() == 0 && inside(x, y, hueX, starsY - 3, sliderWidth, 17)) {
            activeSlider = 3;
            updateStars(x);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        if (activeSlider == 1) {
            updateHue(click.x());
            return true;
        }
        if (activeSlider == 2) {
            updateBrightness(click.x());
            return true;
        }
        if (activeSlider == 3) {
            updateStars(click.x());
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

    private static boolean inside(double x, double y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    private static float parseFloat(String value, float fallback, float min, float max) {
        try {
            float parsed = Float.parseFloat(value);
            if (!Float.isFinite(parsed)) return fallback;
            return Math.max(min, Math.min(max, parsed));
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static int hsvToRgb(float h, float s, float v) {
        float scaled = (h - (float)Math.floor(h)) * 6.0F;
        int sector = (int)scaled;
        float f = scaled - sector;
        float p = v * (1.0F - s);
        float q = v * (1.0F - f * s);
        float t = v * (1.0F - (1.0F - f) * s);
        float r, g, b;
        switch (sector % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    private static float[] rgbToHsv(int color) {
        float r = ((color >> 16) & 255) / 255.0F;
        float g = ((color >> 8) & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h;
        if (delta == 0) h = 0;
        else if (max == r) h = ((g - b) / delta) % 6;
        else if (max == g) h = (b - r) / delta + 2;
        else h = (r - g) / delta + 4;
        h /= 6;
        if (h < 0) h += 1;
        return new float[]{h, max == 0 ? 0 : delta / max, max};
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