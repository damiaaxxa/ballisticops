package com.ballisticops.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Red civil-defense banner for people inside the predicted impact zone of a radar-tracked missile. */
public final class WarningHud {
    private static int left;
    private static int eta;
    private static String label = "";
    private static int ticks;

    private WarningHud() {
    }

    public static void show(int etaTicks, String what) {
        left = 25;
        eta = etaTicks;
        label = what;
    }

    public static void tick(MinecraftClient c) {
        ticks++;
        if (left > 0) {
            left--;
            if (eta > 0) eta--;
        }
    }

    public static void render(DrawContext ctx) {
        if (left <= 0) return;
        MinecraftClient c = MinecraftClient.getInstance();
        TextRenderer tr = c.textRenderer;
        int w = ctx.getScaledWindowWidth();
        boolean blink = (ticks / 6) % 2 == 0;
        String l1 = "INCOMING MISSILE - TAKE COVER";
        String l2 = "IMPACT IN " + Math.max(0, (eta + 19) / 20) + " s   (" + label + ")";
        int bw = Math.max(tr.getWidth(l1), tr.getWidth(l2)) + 24;
        int x = (w - bw) / 2;
        int y = 34;
        ctx.fill(x, y, x + bw, y + 28, blink ? 0xD0B01010 : 0xD0701010);
        ctx.fill(x, y, x + bw, y + 1, 0xFFFF6060);
        ctx.fill(x, y + 27, x + bw, y + 28, 0xFFFF6060);
        ctx.fill(x, y, x + 1, y + 28, 0xFFFF6060);
        ctx.fill(x + bw - 1, y, x + bw, y + 28, 0xFFFF6060);
        ctx.drawCenteredTextWithShadow(tr, l1, w / 2, y + 5, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(tr, l2, w / 2, y + 16, 0xFFFFD0D0);
    }
}
