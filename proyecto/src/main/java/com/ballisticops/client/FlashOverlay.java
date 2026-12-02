package com.ballisticops.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** White-out flash from a detonation: full white, then a slow fade back to normal vision. */
public final class FlashOverlay {
    private static float intensity;
    private static int hold;
    private static int fade;
    private static int age;
    private static boolean active;

    private FlashOverlay() {
    }

    public static void trigger(float i, int h, int f) {
        if (i >= current()) {
            intensity = i;
            hold = h;
            fade = Math.max(1, f);
            age = 0;
            active = true;
        }
    }

    public static void tick(MinecraftClient client) {
        if (!active) return;
        age++;
        if (age > hold + fade) active = false;
    }

    private static float current() {
        if (!active) return 0.0f;
        if (age < hold) return intensity;
        float t = (age - hold) / (float) fade;
        return intensity * (float) Math.pow(Math.max(0.0f, 1.0f - t), 1.6);
    }

    public static void render(DrawContext ctx) {
        float a = current();
        if (a <= 0.004f) return;
        int alpha = (int) (Math.min(1.0f, a) * 255.0f);
        ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), (alpha << 24) | 0xFFF8EC);
    }
}
