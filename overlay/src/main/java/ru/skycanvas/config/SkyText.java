package ru.skycanvas.config;

public final class SkyText {
    public String id = "";
    public String text = "";
    public float yaw = 0.0F;
    public float pitch = -12.0F;
    public float scale = 1.0F;
    public int color = 0xFFFFFFFF;
    /** none, pulse, rainbow, wave, blink, spin */
    public String animation = "none";

    public SkyText() {
    }

    public SkyText(String id, String text, float yaw, float pitch, float scale, int color) {
        this.id = id;
        this.text = text;
        this.yaw = yaw;
        this.pitch = pitch;
        this.scale = scale;
        this.color = color;
    }

    public void sanitize() {
        if (id == null) id = "sign";
        if (text == null) text = "";
        if (animation == null) animation = "none";
        if (id.length() > 32) id = id.substring(0, 32);
        if (text.length() > 128) text = text.substring(0, 128);
        yaw = clamp(yaw, -180.0F, 180.0F);
        pitch = clamp(pitch, -89.0F, 89.0F);
        scale = clamp(scale, 0.1F, 5.0F);
        color |= 0xFF000000;
        if (!animation.equals("none") && !animation.equals("pulse") && !animation.equals("rainbow")
                && !animation.equals("wave") && !animation.equals("blink") && !animation.equals("spin")) {
            animation = "none";
        }
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}