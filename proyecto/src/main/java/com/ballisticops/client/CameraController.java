package com.ballisticops.client;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Missile Cam: views the world from a missile in flight, with an analog-static overlay.
 * Minecraft only sends the world near the player, so when the missile flies beyond that the feed
 * switches to TELEMETRY (data only) and comes back to video when the missile is in range again.
 */
public final class CameraController {
    private static final Random RNG = new Random();
    private static int missileId = -1;
    private static int lost;
    private static int ticks;
    private static boolean telemetry;
    private static String label = "";

    private CameraController() {
    }

    public static boolean active() {
        return missileId >= 0 || lost > 0;
    }

    public static boolean start(int id, String name) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null || c.player == null || id < 0) return false;
        Entity e = c.world.getEntityById(id);
        boolean live = e != null && !e.isRemoved();
        if (!live && FarMissiles.get(id) == null) return false;
        missileId = id;
        label = name;
        lost = 0;
        ticks = 0;
        telemetry = !live;
        c.setCameraEntity(live ? e : c.player);
        c.player.playSound(ModSounds.CAMERA_STATIC.value(), 0.5f, 1.0f);
        return true;
    }

    public static void stop() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player != null) c.setCameraEntity(c.player);
        missileId = -1;
        lost = 0;
        telemetry = false;
    }

    public static void tick(MinecraftClient c) {
        if (!active()) return;
        ticks++;
        if (c.player == null || c.world == null) {
            missileId = -1;
            lost = 0;
            return;
        }
        if (lost > 0) {
            lost--;
            if (lost == 0) stop();
            return;
        }
        if (c.options.sneakKey.isPressed()) {
            stop();
            return;
        }
        Entity e = c.world.getEntityById(missileId);
        if (e != null && !e.isRemoved()) {
            if (telemetry) {
                telemetry = false;
                c.player.playSound(ModSounds.CAMERA_STATIC.value(), 0.6f, 1.2f);
            }
            if (c.getCameraEntity() != e) c.setCameraEntity(e);
            return;
        }
        if (FarMissiles.get(missileId) != null) {
            if (!telemetry) {
                telemetry = true;
                c.setCameraEntity(c.player);
                c.player.playSound(ModSounds.CAMERA_STATIC.value(), 0.6f, 0.8f);
            }
            return;
        }
        c.setCameraEntity(c.player);
        missileId = -1;
        telemetry = false;
        lost = 50;
        c.player.playSound(ModSounds.CAMERA_STATIC.value(), 0.8f, 0.9f);
    }

    public static void renderHud(DrawContext ctx) {
        if (!active()) return;
        MinecraftClient c = MinecraftClient.getInstance();
        TextRenderer tr = c.textRenderer;
        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        boolean lostSignal = lost > 0;
        if (telemetry && !lostSignal) {
            renderTelemetry(ctx, c, tr, w, h);
            return;
        }
        int noise = lostSignal ? 1600 : 240;
        for (int i = 0; i < noise; i++) {
            int x = RNG.nextInt(w);
            int y = RNG.nextInt(h);
            int s = 1 + RNG.nextInt(lostSignal ? 4 : 2);
            int g = 120 + RNG.nextInt(136);
            int a = lostSignal ? 200 : 40 + RNG.nextInt(50);
            ctx.fill(x, y, x + s, y + s, (a << 24) | (g << 16) | (g << 8) | g);
        }
        for (int y = (ticks % 3); y < h; y += 3) ctx.fill(0, y, w, y + 1, 0x16000000);
        if (lostSignal) {
            ctx.fill(0, 0, w, h, 0x90101010);
            ctx.drawCenteredTextWithShadow(tr, "SIGNAL LOST", w / 2, h / 2 - 4, 0xFFFF4040);
            return;
        }
        int roll = (int) (Math.sin(ticks * 0.9) * 2);
        ctx.fill(0, roll, w, roll + 1, 0x30FFFFFF);
        int cx = w / 2;
        int cy = h / 2;
        int b = 18;
        int col = 0xC0E8FFE8;
        ctx.fill(cx - b, cy - b, cx - b + 7, cy - b + 1, col);
        ctx.fill(cx - b, cy - b, cx - b + 1, cy - b + 7, col);
        ctx.fill(cx + b - 7, cy - b, cx + b, cy - b + 1, col);
        ctx.fill(cx + b - 1, cy - b, cx + b, cy - b + 7, col);
        ctx.fill(cx - b, cy + b - 1, cx - b + 7, cy + b, col);
        ctx.fill(cx - b, cy + b - 7, cx - b + 1, cy + b, col);
        ctx.fill(cx + b - 7, cy + b - 1, cx + b, cy + b, col);
        ctx.fill(cx + b - 1, cy + b - 7, cx + b, cy + b, col);
        ctx.fill(cx - 1, cy - 1, cx + 1, cy + 1, col);

        Entity e = c.world == null ? null : c.world.getEntityById(missileId);
        ctx.drawText(tr, "MISSILE CAM - " + label, 8, 8, 0xFFE8FFE8, true);
        if ((ticks / 10) % 2 == 0) ctx.drawText(tr, "● REC", w - 40, 8, 0xFFFF4040, true);
        if (e != null) {
            double dx = e.getX() - e.lastX;
            double dy = e.getY() - e.lastY;
            double dz = e.getZ() - e.lastZ;
            int speed = (int) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0);
            ctx.drawText(tr, "ALT  " + (int) e.getY() + " m", 8, h - 50, 0xFFE8FFE8, true);
            ctx.drawText(tr, "SPD  " + speed + " m/s", 8, h - 40, 0xFFE8FFE8, true);
            ctx.drawText(tr, "POS  " + (int) e.getX() + " / " + (int) e.getZ(), 8, h - 30, 0xFFE8FFE8, true);
            if (e instanceof MissileEntity m && m.eta() >= 0) {
                ctx.drawText(tr, "ETA  " + (m.eta() + 19) / 20 + " s", 8, h - 20, 0xFFFFD27F, true);
            }
        }
        ctx.drawText(tr, "[SHIFT] EXIT CAMERA", w - 118, h - 20, 0xFFB8C4D0, true);
    }

    private static void renderTelemetry(DrawContext ctx, MinecraftClient c, TextRenderer tr, int w, int h) {
        ctx.fill(0, 0, w, h, 0xE6061008);
        for (int y = (ticks % 3); y < h; y += 3) ctx.fill(0, y, w, y + 1, 0x20000000);
        for (int x = 0; x < w; x += 24) ctx.fill(x, 0, x + 1, h, 0x1830FF60);
        for (int y = 0; y < h; y += 24) ctx.fill(0, y, w, y + 1, 0x1830FF60);
        FarMissiles.Entry f = FarMissiles.get(missileId);
        Vec3d p = FarMissiles.position(missileId);
        int green = 0xFF7CFF9A;
        ctx.drawText(tr, "MISSILE TELEMETRY - " + label, 8, 8, green, true);
        ctx.drawText(tr, "VIDEO: OUT OF RANGE (data link only)", 8, 20, 0xFFF2C14E, true);
        if ((ticks / 10) % 2 == 0) ctx.drawText(tr, "● LINK", w - 44, 8, 0xFF4CD97B, true);
        if (f != null && p != null) {
            MissileTier tier = MissileTier.byIndex(f.tier);
            double sp = f.vel.length() * 20.0;
            double heading = Math.toDegrees(Math.atan2(f.vel.x, -f.vel.z));
            if (heading < 0) heading += 360;
            double climb = f.vel.y * 20.0;
            int y0 = h / 2 - 40;
            int x0 = w / 2 - 90;
            ctx.drawText(tr, "TYPE      " + (tier == null ? "?" : tier.displayName), x0, y0, green, true);
            ctx.drawText(tr, "ALTITUDE  " + (int) p.y + " m", x0, y0 + 12, green, true);
            ctx.drawText(tr, "SPEED     " + (int) sp + " m/s", x0, y0 + 24, green, true);
            ctx.drawText(tr, "CLIMB     " + (int) climb + " m/s", x0, y0 + 36, green, true);
            ctx.drawText(tr, "HEADING   " + (int) heading + " deg", x0, y0 + 48, green, true);
            ctx.drawText(tr, "POSITION  " + (int) p.x + " / " + (int) p.z, x0, y0 + 60, green, true);
            int eta = f.eta - f.age;
            if (eta >= 0) ctx.drawText(tr, "IMPACT IN " + (eta + 19) / 20 + " s", x0, y0 + 76, 0xFFFFD27F, true);
            if ((f.flags & MissileEntity.FLAG_FAILED) != 0) ctx.drawText(tr, "!! MALFUNCTION !!", x0, y0 + 90, 0xFFFF4040, true);
            // Simple artificial horizon.
            int hx = w / 2 + 110;
            int hy = h / 2;
            int r = 30;
            ctx.fill(hx - r, hy - r, hx + r, hy + r, 0x40000000);
            int pitch = (int) Math.max(-r, Math.min(r, -f.vel.normalize().y * r));
            ctx.fill(hx - r, hy + pitch, hx + r, hy + pitch + 1, green);
            ctx.fill(hx - 6, hy, hx + 6, hy + 1, 0xFFFFFFFF);
        }
        ctx.drawText(tr, "[SHIFT] EXIT", w - 80, h - 20, 0xFFB8C4D0, true);
    }
}
