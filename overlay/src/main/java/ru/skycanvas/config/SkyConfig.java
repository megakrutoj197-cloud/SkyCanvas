package ru.skycanvas.config;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class SkyConfig {
    public boolean enabled = true;
    public int skyColor = 0xFF78AFFF;
    public float stars = 0.9F;
    public List<SkyText> texts = new ArrayList<>();

    public void sanitize() {
        skyColor |= 0xFF000000;
        if (!Float.isFinite(stars)) stars = 0.9F;
        stars = Math.max(0.0F, Math.min(1.0F, stars));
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

    public static SkyConfig defaults() {
        return new SkyConfig();
    }
}