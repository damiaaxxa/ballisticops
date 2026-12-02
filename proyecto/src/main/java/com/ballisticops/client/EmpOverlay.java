package com.ballisticops.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.random.Random;

/** Static and flickering bands on the screen after being caught in an electromagnetic pulse. */
public final class EmpOverlay {
    private static int left;
    private static int total = 1;
    private static final Random RNG = Random.create();

    private EmpOverlay() {
    }

    public static void trigger(int ticks) {
        if (ticks > left) {
            left = ticks;
            total = Math.max(1, ticks);
        }
    }

    public static void tick(MinecraftClient client) {
        if (left > 0) left--;
    }

    public static void render(DrawContext ctx) {
        if (left <= 0) return;
        float k = left / (float) total;
        // fades out, with random bursts
        float burst = RNG.nextFloat() < 0.12f ? 1.0f : 0.45f;
        float s = Math.min(1.0f, k * 1.4f) * burst;
        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        int lines = (int) (40 * s) + 2;
        for (int i = 0; i < lines; i++) {
            int y = RNG.nextInt(Math.max(1, h));
            int hh = 1 + RNG.nextInt(3);
            int g = 120 + RNG.nextInt(135);
            int a = (int) ((30 + RNG.nextInt(90)) * s);
            ctx.fill(0, y, w, y + hh, (a << 24) | (g << 16) | (g << 8) | g);
        }
        int dots = (int) (260 * s);
        for (int i = 0; i < dots; i++) {
            int x = RNG.nextInt(Math.max(1, w));
            int y = RNG.nextInt(Math.max(1, h));
            int g = RNG.nextInt(256);
            ctx.fill(x, y, x + 1 + RNG.nextInt(2), y + 1, ((int) (160 * s) << 24) | (g << 16) | (g << 8) | g);
        }
        if (RNG.nextFloat() < 0.05f * s) ctx.fill(0, 0, w, h, ((int) (70 * s) << 24) | 0xA0C8FF);
    }
}
