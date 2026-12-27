package ru.skycanvas.config;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class SkyConfig {
    public boolean enabled = true;
    public int skyColor = 0xFF78AFFF;
    public float stars = 0.9F;
    /** Base64-encoded, downscaled JPEG shared by the server with every client. */
    public String imageBase64 = "";
    public float imageYaw = 0.0F;
    public float imagePitch = -10.0F;
    public float imageScale = 1.0F;
    public List<SkyText> texts = new ArrayList<>();

    public void sanitize() {
        skyColor |= 0xFF000000;
        if (!Float.isFinite(stars)) stars = 0.9F;
        stars = Math.max(0.0F, Math.min(1.0F, stars));
        if (imageBase64 == null || imageBase64.length() > 22_000) imageBase64 = "";
        imageYaw = clamp(imageYaw, -180.0F, 180.0F);
        imagePitch = clamp(imagePitch, -89.0F, 89.0F);
        imageScale = clamp(imageScale, 0.2F, 5.0F);
        if (texts == null) texts = new ArrayList<>();

        Iterator<SkyText> iterator = texts.iterator();
        while (iterator.hasNext()) {
            SkyText text = iterator.next();
            if (text == null) {
                iterator.remove();
                continue;
            }
            text.sanitize();
            if (text.id.isBlank() || text.text.isBlank()) iterator.remove();
        }
        if (texts.size() > 24) texts = new ArrayList<>(texts.subList(0, 24));
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    public static SkyConfig defaults() {
        return new SkyConfig();
    }
}