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

import java.awt.EventQueue;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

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
    private boolean importingImage;
    private boolean removeBackground;
    private String imageStatus = "Фото ещё не выбрано";
    private String textStatus = "Надпись повторится по всему небу, как созвездие.";

    private EditBox redBox, greenBox, blueBox;
    private EditBox textBox, yawBox, pitchBox, scaleBox;
    private Button skyTabButton, textTabButton, imageTabButton, enabledButton;
    private Button previousButton, nextButton, animationButton, importImageButton, removeImageButton;
    private Button addButton, deleteButton, saveButton, closeButton, backgroundButton;

    public SkyCanvasScreen() {
        super(Component.literal("SkyCanvas"));
        working = SkyConfigManager.fromJson(SkyConfigManager.toJson(ClientSkyState.get()));
        selectedIndex = working.texts.isEmpty() ? -1 : 0;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(460, width - 12);
        panelHeight = Math.min(260, height - 8);
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - panelHeight) / 2;
        hueX = panelLeft + 18;
        sliderWidth = panelWidth - 36;
        brightnessY = panelTop + 126;
        starsY = panelTop + 166;

        skyTabButton = addRenderableWidget(Button.builder(Component.literal("Небо"), b -> switchTab(0))
                .bounds(panelLeft + 16, panelTop + 30, 78, 20).build());
        textTabButton = addRenderableWidget(Button.builder(Component.literal("Текст"), b -> switchTab(1))
                .bounds(panelLeft + 100, panelTop + 30, 82, 20).build());
        imageTabButton = addRenderableWidget(Button.builder(Component.literal("Фото"), b -> switchTab(2))
                .bounds(panelLeft + 188, panelTop + 30, 78, 20).build());

        textBox = addRenderableWidget(new EditBox(font, panelLeft + 18, panelTop + 84, panelWidth - 36, 18, Component.literal("Введите текст")));
        textBox.setMaxLength(128);
        textBox.setResponder(value -> {
            SkyText selected = selectedText();
            if (selected != null) selected.text = value;
        });

        previousButton = addRenderableWidget(Button.builder(Component.literal("◀"), b -> moveSelection(-1))
                .bounds(panelLeft + 18, panelTop + 109, 42, 18).build());
        nextButton = addRenderableWidget(Button.builder(Component.literal("▶"), b -> moveSelection(1))
                .bounds(panelLeft + 66, panelTop + 109, 42, 18).build());

        yawBox = addRenderableWidget(numberBox(panelLeft + 18, panelTop + 152, 72, "0"));
        pitchBox = addRenderableWidget(numberBox(panelLeft + 108, panelTop + 152, 72, "-35"));
        scaleBox = addRenderableWidget(numberBox(panelLeft + 198, panelTop + 152, 72, "0.85"));

        animationButton = addRenderableWidget(Button.builder(Component.literal("Анимация: Нет"), b -> cycleAnimation())
                .bounds(panelLeft + 18, panelTop + 179, 164, 18).build());

        importImageButton = addRenderableWidget(Button.builder(Component.literal("Выбрать изображение…"), b -> importImage())
                .bounds(panelLeft + 18, panelTop + 102, 190, 22).build());
        removeImageButton = addRenderableWidget(Button.builder(Component.literal("Убрать фото"), b -> removeImage())
                .bounds(panelLeft + 220, panelTop + 102, 130, 22).build());

        backgroundButton = addRenderableWidget(Button.builder(Component.literal("Фон: оставить"), b -> {
            removeBackground = !removeBackground;
            b.setMessage(Component.literal(removeBackground ? "Фон: убрать" : "Фон: оставить"));
        }).bounds(panelLeft + 18, panelTop + 194, 190, 18).build());

        redBox = addRenderableWidget(rgbBox(panelLeft + 18, panelTop + 201));
        greenBox = addRenderableWidget(rgbBox(panelLeft + 82, panelTop + 201));
        blueBox = addRenderableWidget(rgbBox(panelLeft + 146, panelTop + 201));
        redBox.setResponder(v -> onRgbChanged());
        greenBox.setResponder(v -> onRgbChanged());
        blueBox.setResponder(v -> onRgbChanged());

        int footerY = panelTop + panelHeight - 26;
        enabledButton = addRenderableWidget(Button.builder(enabledLabel(), b -> {
            working.enabled = !working.enabled;
            b.setMessage(enabledLabel());
        }).bounds(panelLeft + 14, footerY, 96, 18).build());

        addButton = addRenderableWidget(Button.builder(Component.literal("+ Добавить"), b -> addText())
                .bounds(panelLeft + 14, footerY, 94, 18).build());
        deleteButton = addRenderableWidget(Button.builder(Component.literal("Удалить"), b -> deleteText())
                .bounds(panelLeft + 114, footerY, 78, 18).build());
        saveButton = addRenderableWidget(Button.builder(Component.literal("Сохранить"), b -> save())
                .bounds(panelLeft + 202, footerY, 98, 18).build());
        closeButton = addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose())
                .bounds(panelLeft + 310, footerY, 96, 18).build());

        updateVisibility();
        loadColorFields();
        loadTextFields();
    }

    private EditBox numberBox(int x, int y, int w, String initial) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.literal("Число"));
        box.setMaxLength(8);
        box.setValue(initial);
        return box;
    }

    private EditBox rgbBox(int x, int y) {
        EditBox box = new EditBox(font, x, y, 52, 18, Component.literal("RGB"));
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

        int footerY = panelTop + panelHeight - 26;
        enabledButton.setY(footerY);
        addButton.setY(footerY);
        deleteButton.setY(footerY);
        saveButton.setY(footerY);
        closeButton.setY(footerY);

        textBox.visible = text;
        textBox.setY(panelTop + 84);
        previousButton.visible = text;
        previousButton.setY(panelTop + 109);
        nextButton.visible = text;
        nextButton.setY(panelTop + 109);
        animationButton.visible = text;
        animationButton.setY(panelTop + 179);

        yawBox.visible = text || photo;
        pitchBox.visible = text || photo;
        scaleBox.visible = text || photo;
        int geometryY = panelTop + (photo ? 166 : 150);
        yawBox.setY(geometryY);
        pitchBox.setY(geometryY);
        scaleBox.setY(geometryY);

        backgroundButton.visible = photo;
        backgroundButton.active = !importingImage;
        importImageButton.visible = photo;
        importImageButton.setY(panelTop + 102);
        removeImageButton.visible = photo;
        removeImageButton.setY(panelTop + 102);
        removeImageButton.active = working.imageBase64 != null && !working.imageBase64.isBlank();

        enabledButton.visible = sky;
        addButton.visible = text;
        deleteButton.visible = text;
        deleteButton.active = working.texts.size() > 1 || selectedText() != null;

        redBox.visible = sky;
        greenBox.visible = sky;
        blueBox.visible = sky;
        redBox.setY(panelTop + 201);
        greenBox.setY(panelTop + 201);
        blueBox.setY(panelTop + 201);

        hueY = panelTop + (sky ? 86 : 210);
        brightnessY = panelTop + 124;
        starsY = panelTop + 162;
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
            pitchBox.setValue("-35");
            scaleBox.setValue("0.55");
            animationButton.setMessage(Component.literal("Анимация: Нет"));
            previousButton.active = false;
            nextButton.active = false;
            deleteButton.active = false;
            textStatus = "Нет надписей. Нажми «+ Новая надпись», чтобы добавить слой.";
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
        textStatus = "Надпись появится в небе после сохранения.";
    }

    private void captureTextFields() {
        SkyText selected = selectedText();
        if (selected == null || textBox == null) return;
        selected.text = textBox.getValue();
        selected.yaw = parseFloat(yawBox.getValue(), selected.yaw, -180.0F, 180.0F);
        selected.pitch = parseFloat(pitchBox.getValue(), selected.pitch, -82.0F, -8.0F);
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
        if (working.texts.size() >= 24) {
            textStatus = "Достигнут лимит: 24 текстовых слоя.";
            return;
        }
        String id = "text_" + Long.toUnsignedString(System.nanoTime(), 36);
        SkyText created = new SkyText(id, "", 0.0F, -35.0F, 0.85F, 0xFFE8F2FF);
        working.texts.add(created);
        selectedIndex = working.texts.size() - 1;
        loadTextFields();
        loadColorFields();
        textBox.setFocused(true);
        textBox.setCursorPosition(0);
        textStatus = "Новая надпись создана. Введи текст в поле выше.";
    }

    private void deleteText() {
        if (selectedText() == null) return;
        working.texts.remove(selectedIndex);
        if (working.texts.isEmpty()) {
            selectedIndex = -1;
        } else {
            selectedIndex = Math.min(selectedIndex, working.texts.size() - 1);
        }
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
        for (int i = 0; i < ANIMATIONS.length; i++) {
            if (ANIMATIONS[i].equals(selected.animation)) current = i;
        }
        selected.animation = ANIMATIONS[(current + 1) % ANIMATIONS.length];
        animationButton.setMessage(Component.literal("Анимация: " + animationName(selected.animation)));
    }

    private String animationName(String id) {
        for (int i = 0; i < ANIMATIONS.length; i++) {
            if (ANIMATIONS[i].equals(id)) return ANIMATION_NAMES[i];
        }
        return "Нет";
    }

    /**
     * The native file dialog runs on AWT's event thread, never on Minecraft's render thread.
     * Image decoding and JPEG compression are also done asynchronously.
     */
    private void importImage() {
        if (importingImage) return;
        captureImageFields();
        final boolean cutBackground = removeBackground;
        importingImage = true;
        importImageButton.active = false;
        backgroundButton.active = false;
        imageStatus = "Открываю системный выбор файла…";

        Minecraft minecraft = Minecraft.getInstance();
        EventQueue.invokeLater(() -> {
            File selected = null;
            Exception dialogError = null;
            try {
                FileDialog dialog = new FileDialog((Frame) null, "Выбери изображение для неба", FileDialog.LOAD);
                dialog.setFilenameFilter((directory, name) -> {
                    String lower = name.toLowerCase(Locale.ROOT);
                    return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
                });
                dialog.setVisible(true);
                if (dialog.getFile() != null) {
                    selected = new File(dialog.getDirectory(), dialog.getFile());
                }
            } catch (Exception exception) {
                dialogError = exception;
            }

            File chosenFile = selected;
            Exception chooserFailure = dialogError;
            minecraft.execute(() -> {
                if (minecraft.screen != this) return;
                if (chooserFailure != null) {
                    importingImage = false;
                    importImageButton.active = true;
                    backgroundButton.active = true;
                    imageStatus = "Не удалось открыть окно выбора файла: " + safeMessage(chooserFailure);
                    return;
                }
                if (chosenFile == null) {
                    importingImage = false;
                    importImageButton.active = true;
                    backgroundButton.active = true;
                    imageStatus = "Импорт отменён. Можно выбрать другое фото.";
                    return;
                }

                imageStatus = "Обрабатываю фото в фоне…";
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return StickerImport.prepare(chosenFile, cutBackground);
                    } catch (Exception exception) {
                        throw new CompletionException(exception);
                    }
                }).whenComplete((encoded, error) -> minecraft.execute(() -> {
                    if (minecraft.screen != this) return;
                    importingImage = false;
                    importImageButton.active = true;
                    backgroundButton.active = true;
                    if (error != null) {
                        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                        imageStatus = "Ошибка импорта: " + safeMessage(cause);
                    } else {
                        working.imageBase64 = encoded;
                        removeImageButton.active = true;
                        imageStatus = "Фото готово. Нажми «Сохранить», чтобы показать его всем.";
                    }
                }));
            });
        });
    }

    private static String prepareImage(File file) throws Exception {
        if (Files.size(file.toPath()) > 20L * 1024L * 1024L) {
            throw new IllegalArgumentException("исходный файл больше 20 МБ");
        }
        BufferedImage source = ImageIO.read(file);
        if (source == null || source.getWidth() < 1 || source.getHeight() < 1
                || source.getWidth() > 8192 || source.getHeight() > 8192) {
            throw new IllegalArgumentException("неподдерживаемый формат или слишком большое изображение");
        }

        byte[] compressed = encodeJpeg(source, 128, 0.72F);
        if (compressed.length > 16_000) compressed = encodeJpeg(source, 96, 0.62F);
        if (compressed.length > 16_000) compressed = encodeJpeg(source, 80, 0.50F);
        if (compressed.length > 16_000) {
            throw new IllegalArgumentException("не удалось сжать фото до лимита 16 КБ");
        }
        return Base64.getEncoder().encodeToString(compressed);
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) return throwable.getClass().getSimpleName();
        return message.length() > 90 ? message.substring(0, 90) : message;
    }

    private static byte[] encodeJpeg(BufferedImage source, int maxSide, float quality) throws Exception {
        double ratio = Math.min(1.0, maxSide / (double) Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.setColor(java.awt.Color.BLACK);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IllegalStateException("JPEG encoder недоступен");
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
        imageStatus = "Фото удалено из проекта. Нажми «Сохранить», чтобы убрать его у всех.";
    }

    private void loadColorFields() {
        int color = tab == 0 ? working.skyColor : (tab == 1 && selectedText() != null ? selectedText().color : 0xFFE8F2FF);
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
            // Let the user finish entering the RGB channel.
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
        hue = clamp01((float) ((mouseX - hueX) / (sliderWidth - 1.0F)));
        saturation = 1.0F;
        brightness = tab == 1 ? 1.0F : Math.max(0.12F, brightness);
        if (tab == 1 && selectedText() != null && "rainbow".equals(selectedText().animation)) {
            selectedText().animation = "none";
            animationButton.setMessage(Component.literal("Анимация: Нет"));
        }
        updateSelectedColor();
    }

    private void updateBrightness(double mouseX) {
        float amount = clamp01((float) ((mouseX - hueX) / (sliderWidth - 1.0F)));
        brightness = 0.12F + amount * 0.88F;
        updateSelectedColor();
    }

    private void updateStars(double mouseX) {
        working.stars = clamp01((float) ((mouseX - hueX) / (sliderWidth - 1.0F)));
    }

    private void updateSelectedColor() {
        selectedColor = hsvToRgb(hue, saturation, brightness);
        applySelectedColor();
        updateColorBoxes();
    }

    private void save() {
        if (importingImage) return;
        if (tab == 1) {
            captureTextFields();
            if (selectedText() != null) selectedText().color = selectedColor | 0xFF000000;
        }
        if (tab == 2) captureImageFields();
        if (tab == 0) onRgbChanged();
        working.sanitize();
        if (Minecraft.getInstance().getConnection() == null) {
            notifyPlayer("Подключись к серверу, чтобы применить настройки.");
            return;
        }
        ClientPacketDistributor.sendToServer(new SkyConfigUpdatePayload(SkyConfigManager.toJson(working)));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xB0000000);
        graphics.fill(panelLeft - 2, panelTop - 2, panelLeft + panelWidth + 2, panelTop + panelHeight + 2, 0xD9000000);
        graphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, 0xF011192A);
        graphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + 3, 0xFF58B5FF);
        graphics.fill(panelLeft + 12, panelTop + 58, panelLeft + panelWidth - 12, panelTop + panelHeight - 34, 0x402B3A52);
        graphics.drawCenteredString(font, "SKYCANVAS  /  РЕДАКТОР НЕБА", width / 2, panelTop + 11, 0xFFF8FAFC);
        graphics.drawString(font, "Настройки применятся всем игрокам после сохранения", panelLeft + 18, panelTop + 59, 0xFF9AAAC0, false);

        if (tab == 0) {
            graphics.drawString(font, "ЦВЕТ НЕБА", panelLeft + 18, panelTop + 73, 0xFFE8F1FC, false);
            drawHueBar(graphics);
            drawMarker(graphics, hue, hueY);
            graphics.drawString(font, "ЯРКОСТЬ", panelLeft + 18, panelTop + 111, 0xFFE8F1FC, false);
            drawBrightnessBar(graphics);
            drawMarker(graphics, (brightness - 0.12F) / 0.88F, brightnessY);
            graphics.drawString(font, "ЗВЁЗДЫ", panelLeft + 18, panelTop + 149, 0xFFE8F1FC, false);
            drawStarsBar(graphics);
            drawMarker(graphics, working.stars, starsY);
            graphics.drawString(font, "RGB  /  значения от 0 до 255", panelLeft + 18, panelTop + 188, 0xFFB9C7D9, false);
            drawRgbLabels(graphics, panelTop + 192);
            drawColorPreview(graphics, panelLeft + 230, panelTop + 201);
        } else if (tab == 1) {
            SkyText selected = selectedText();
            graphics.drawString(font, "ТЕКСТ НАДПИСИ", panelLeft + 18, panelTop + 73, 0xFFE8F1FC, false);
            graphics.drawCenteredString(font, "СЛОЙ " + (selectedIndex + 1) + " / " + working.texts.size(),
                    panelLeft + panelWidth - 80, panelTop + 112, 0xFFB9C7D9);
            graphics.drawString(font, fitText(textStatus, panelWidth - 36), panelLeft + 18, panelTop + 129, 0xFF83C5FF, false);
            graphics.drawString(font, "СМЕЩЕНИЕ", panelLeft + 18, panelTop + 139, 0xFF9AAAC0, false);
            graphics.drawString(font, "ВЫСОТА", panelLeft + 108, panelTop + 139, 0xFF9AAAC0, false);
            graphics.drawString(font, "РАЗМЕР (до 5)", panelLeft + 198, panelTop + 139, 0xFF9AAAC0, false);
            graphics.drawString(font, "АНИМАЦИЯ", panelLeft + 18, panelTop + 169, 0xFFB9C7D9, false);
            graphics.drawString(font, "ЦВЕТ ТЕКСТА", panelLeft + 18, panelTop + 198, 0xFFB9C7D9, false);
            graphics.fill(panelLeft + 112, panelTop + 197, panelLeft + 124, panelTop + 207, selectedColor);
            graphics.drawString(font, String.format(Locale.ROOT, "#%06X", selectedColor & 0xFFFFFF), panelLeft + 130, panelTop + 198, selectedColor, false);
            drawHueBar(graphics);
            drawMarker(graphics, hue, hueY);
        } else {
            graphics.drawString(font, "ИЗОБРАЖЕНИЕ В НЕБЕ", panelLeft + 18, panelTop + 75, 0xFFE8F1FC, false);
            graphics.drawString(font, fitText(imageStatus, panelWidth - 36), panelLeft + 18, panelTop + 91, 0xFF83C5FF, false);
            graphics.fill(panelLeft + 18, panelTop + 132, panelLeft + panelWidth - 18, panelTop + 151, 0xFF1B2A40);
            if (working.imageBase64 != null && !working.imageBase64.isBlank()) {
                graphics.drawCenteredString(font, "ФОТО ЗАГРУЖЕНО  ✓", panelLeft + panelWidth / 2, panelTop + 138, 0xFF86E3B1);
            } else {
                graphics.drawCenteredString(font, "Здесь появится выбранное изображение", panelLeft + panelWidth / 2, panelTop + 138, 0xFF94A3B8);
            }
            graphics.drawString(font, "Yaw", panelLeft + 18, panelTop + 157, 0xFF9AAAC0, false);
            graphics.drawString(font, "Высота", panelLeft + 108, panelTop + 157, 0xFF9AAAC0, false);
            graphics.drawString(font, "Размер", panelLeft + 198, panelTop + 157, 0xFF9AAAC0, false);
            graphics.drawString(font, "PNG / JPG • до 20 МБ", panelLeft + 220, panelTop + 200, 0xFF9AAAC0, false);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
        drawCustomButtons(graphics, mouseX, mouseY);
    }

    private void drawCustomButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        drawButton(graphics, panelLeft + 16, panelTop + 30, 78, 20, "НЕБО", true, tab == 0, mouseX, mouseY);
        drawButton(graphics, panelLeft + 100, panelTop + 30, 82, 20, "ТЕКСТ", true, tab == 1, mouseX, mouseY);
        drawButton(graphics, panelLeft + 188, panelTop + 30, 78, 20, "ФОТО", true, tab == 2, mouseX, mouseY);

        if (tab == 0) {
            drawButton(graphics, panelLeft + 14, panelTop + panelHeight - 26, 96, 18,
                    working.enabled ? "НЕБО  ВКЛ" : "НЕБО  ВЫКЛ", true, working.enabled, mouseX, mouseY);
        } else if (tab == 1) {
            drawButton(graphics, panelLeft + 18, panelTop + 109, 42, 18, "‹", previousButton.active, false, mouseX, mouseY);
            drawButton(graphics, panelLeft + 66, panelTop + 109, 42, 18, "›", nextButton.active, false, mouseX, mouseY);
            SkyText selected = selectedText();
            String animation = selected == null ? "Нет" : animationName(selected.animation);
            drawButton(graphics, panelLeft + 18, panelTop + 179, 164, 18,
                    "АНИМАЦИЯ  /  " + animation.toUpperCase(Locale.ROOT), animationButton.active, false, mouseX, mouseY);
            drawButton(graphics, panelLeft + 14, panelTop + panelHeight - 26, 94, 18,
                    "+ НОВАЯ НАДПИСЬ", true, true, mouseX, mouseY);
            drawButton(graphics, panelLeft + 114, panelTop + panelHeight - 26, 78, 18,
                    "УДАЛИТЬ", deleteButton.active, false, mouseX, mouseY);
        } else {
            drawButton(graphics, panelLeft + 18, panelTop + 102, 190, 22,
                    importingImage ? "ЗАГРУЗКА..." : "ВЫБРАТЬ ФОТО", importImageButton.active, true, mouseX, mouseY);
            drawButton(graphics, panelLeft + 220, panelTop + 102, 130, 22,
                    "УБРАТЬ ФОТО", removeImageButton.active, false, mouseX, mouseY);
            drawButton(graphics, panelLeft + 18, panelTop + 194, 190, 18,
                    removeBackground ? "ФОН: УБРАТЬ" : "ФОН: ОСТАВИТЬ", backgroundButton.active, removeBackground, mouseX, mouseY);
        }

        int footerY = panelTop + panelHeight - 26;
        drawButton(graphics, panelLeft + 202, footerY, 98, 18, "СОХРАНИТЬ", saveButton.active, true, mouseX, mouseY);
        drawButton(graphics, panelLeft + 310, footerY, 96, 18, "ЗАКРЫТЬ", closeButton.active, false, mouseX, mouseY);
    }

    private void drawButton(GuiGraphics graphics, int x, int y, int w, int h, String label,
                            boolean enabled, boolean primary, int mouseX, int mouseY) {
        boolean hovered = enabled && inside(mouseX, mouseY, x, y, w, h);
        int fill = !enabled ? 0xFF202A39 : hovered ? 0xFF315A78 : primary ? 0xFF174967 : 0xFF202E43;
        int border = !enabled ? 0xFF354154 : hovered ? 0xFF9AD8FF : primary ? 0xFF5AB7E8 : 0xFF52657E;
        int text = enabled ? 0xFFF3F7FC : 0xFF75849A;
        graphics.fill(x + 2, y, x + w - 2, y + h, fill);
        graphics.fill(x, y + 2, x + w, y + h - 2, fill);
        graphics.fill(x + 2, y, x + w - 2, y + 1, border);
        graphics.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
        graphics.fill(x, y + 2, x + 1, y + h - 2, border);
        graphics.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        graphics.fill(x + 4, y + 2, x + w - 4, y + 3, hovered ? 0xFF6CBCE8 : 0xFF344A63);
        graphics.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, text);
    }

    private void drawRgbLabels(GuiGraphics graphics, int y) {
        graphics.drawString(font, "R", panelLeft + 18, y, 0xFF94A3B8, false);
        graphics.drawString(font, "G", panelLeft + 82, y, 0xFF94A3B8, false);
        graphics.drawString(font, "B", panelLeft + 146, y, 0xFF94A3B8, false);
    }

    private void drawHueBar(GuiGraphics graphics) {
        for (int i = 0; i < sliderWidth; i++) {
            graphics.fill(hueX + i, hueY, hueX + i + 1, hueY + 10,
                    hsvToRgb(i / (float) (sliderWidth - 1), 1.0F, 1.0F));
        }
        graphics.fill(hueX - 1, hueY - 1, hueX + sliderWidth + 1, hueY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, hueY + 10, hueX + sliderWidth + 1, hueY + 11, 0xFFFFFFFF);
    }

    private void drawBrightnessBar(GuiGraphics graphics) {
        for (int i = 0; i < sliderWidth; i++) {
            float value = 0.12F + 0.88F * i / (sliderWidth - 1.0F);
            graphics.fill(hueX + i, brightnessY, hueX + i + 1, brightnessY + 10,
                    hsvToRgb(hue, saturation, value));
        }
        graphics.fill(hueX - 1, brightnessY - 1, hueX + sliderWidth + 1, brightnessY, 0xFFFFFFFF);
        graphics.fill(hueX - 1, brightnessY + 10, hueX + sliderWidth + 1, brightnessY + 11, 0xFFFFFFFF);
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

    private void drawMarker(GuiGraphics graphics, float value, int y) {
        int x = hueX + Math.round(clamp01(value) * (sliderWidth - 1));
        graphics.fill(x - 2, y - 3, x + 3, y + 14, 0xFF101010);
        graphics.fill(x - 1, y - 2, x + 2, y + 13, 0xFFFFFFFF);
    }

    private void drawColorPreview(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 42, y + 18, 0xFF000000);
        graphics.fill(x + 2, y + 2, x + 40, y + 16, selectedColor);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double x = click.x();
        double y = click.y();
        if ((tab == 0 || tab == 1) && click.button() == 0 && inside(x, y, hueX, hueY - 3, sliderWidth, 17)) {
            activeSlider = 1;
            updateHue(x);
            return true;
        }
        if (tab == 0 && click.button() == 0 && inside(x, y, hueX, brightnessY - 3, sliderWidth, 17)) {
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
        float scaled = (h - (float) Math.floor(h)) * 6.0F;
        int sector = (int) scaled;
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

    private String fitText(String value, int maxWidth) {
        if (value == null) return "";
        String result = value;
        while (!result.isEmpty() && font.width(result) > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        if (!result.equals(value) && result.length() > 3) result = result.substring(0, result.length() - 3) + "...";
        return result;
    }

    private void notifyPlayer(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) minecraft.player.displayClientMessage(Component.literal("SkyCanvas: " + message), false);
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