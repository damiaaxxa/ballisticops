package com.ballisticops.client;

import com.ballisticops.missile.BombType;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Cockpit instruments (0.5): speed, altitude, throttle, hull, gear and bombs, plus two markers in the view:
 * a ring where the nose points (the plane turns toward the crosshair) and a diamond where the next bomb would land.
 */
public final class PlaneHud {
    private PlaneHud() {
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        if (!(mc.player.getVehicle() instanceof PlaneEntity plane)) return;
        TextRenderer tr = mc.textRenderer;
        PlaneType t = plane.type;
        boolean pilot = plane.getControllingPassenger() == mc.player;
        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        long time = mc.world != null ? mc.world.getTime() : 0;
        boolean blink = (time / 6) % 2 == 0;

        if (pilot && t.fighter()) {
            // 0.6 gunsight: where the guns converge
            int[] g = project(mc, plane.gunAim(), w, h);
            if (g != null) gunsight(ctx, g[0], g[1], plane.flag(PlaneEntity.F_JAMMED) ? 0xE0FF5040 : plane.ammo() <= 0 ? 0x90A0A0A0 : 0xE070FF70);
        } else if (pilot) {
            // where the nose points
            Vec3d nose = plane.getEntityPos().add(0.0, t.axisY, 0.0).add(Vec3d.fromPolar(plane.getPitch(), plane.getYaw()).multiply(150.0));
            int[] n = project(mc, nose, w, h);
            if (n != null) ring(ctx, n[0], n[1], 7, 0xC0FFFFFF);
        }
        if (pilot) {
            // where the next bomb lands
            List<BombType> bombs = plane.bombs();
            if (!bombs.isEmpty() && plane.airborne()) {
                Vec3d hit = predictImpact(plane, bombs.get(0));
                if (hit != null) {
                    int[] b = project(mc, hit, w, h);
                    if (b != null) {
                        int col = 0xE0FF5040;
                        diamond(ctx, b[0], b[1], 6, col);
                        ctx.fill(b[0] - 1, b[1] - 1, b[0] + 1, b[1] + 1, col);
                    }
                }
            }
        }

        // instrument panel, bottom left
        int x = 8;
        boolean guns = t.fighter();
        int extra = guns ? (t.maxBombs > 0 ? 24 : 12) : 0;
        int y = h - 92 - extra;
        ctx.fill(x - 4, y - 4, x + 170, y + 84 + extra, 0x90101410);
        ctx.fill(x - 4, y - 4, x + 170, y - 3, 0xFF6A7A5A);
        ctx.drawText(tr, t.displayName.toUpperCase(), x, y, 0xFFE8D890, false);
        if (pilot) {
            String mode = PlaneClient.freeMode ? "FREE FLIGHT [V]" : "MOUSE AIM [V]";
            ctx.drawText(tr, mode, x + 166 - tr.getWidth(mode), y, 0xFF9AB0C0, false);
        }
        double kmh = plane.speed() * 20.0 / t.scale * 3.6;
        World world = plane.getEntityWorld();
        int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(plane.getX()), MathHelper.floor(plane.getZ()));
        int agl = (int) Math.max(0, plane.getY() - ground);
        ctx.drawText(tr, String.format("SPD %3d km/h   ALT %3d m", (int) Math.round(kmh), (int) Math.round(plane.getY())), x, y + 12, 0xFFFFFFFF, false);
        ctx.drawText(tr, "AGL " + agl + " m" + (plane.airborne() ? "" : "   ON GROUND"), x, y + 22, 0xFFC0C0C0, false);
        bar(ctx, tr, x, y + 34, "THR", plane.throttle(), 0xFF60C060);
        bar(ctx, tr, x, y + 46, "HULL", plane.health() / t.health, plane.health() / t.health < 0.3f ? 0xFFE04030 : 0xFFD0C060);
        String gear = plane.gearUp() ? "GEAR UP" : "GEAR DOWN";
        String brk = plane.brakes() ? (t == PlaneType.DIVE ? "  DIVE BRAKES" : "  FLAPS") : "";
        ctx.drawText(tr, gear + brk, x, y + 58, plane.gearUp() ? 0xFF90A0B0 : 0xFF70E070, false);
        if (guns) {
            int ammo = plane.ammo();
            boolean jam = plane.flag(PlaneEntity.F_JAMMED);
            ctx.drawText(tr, "GUNS " + ammo, x, y + 70, ammo <= 0 ? 0xFFFF5040 : ammo < t.ammo / 5 ? 0xFFFFB040 : 0xFFFFFFFF, false);
            int bx = x + 64;
            int bw = 66;
            float heat = plane.heat();
            ctx.drawText(tr, "HEAT", bx, y + 70, 0xFFC0C0C0, false);
            ctx.fill(bx + 26, y + 70, bx + 26 + bw, y + 78, 0xFF202020);
            int col = jam ? 0xFFFF3020 : heat > 0.7f ? 0xFFFF8020 : 0xFFD0C060;
            ctx.fill(bx + 26, y + 70, bx + 26 + (int) (bw * MathHelper.clamp(heat, 0.0f, 1.0f)), y + 78, col);
            if (t.maxBombs > 0) ctx.drawText(tr, bombText(plane), x, y + 82, 0xFFFFC060, false);
            if (pilot && jam && blink) ctx.drawCenteredTextWithShadow(tr, "GUNS OVERHEATED", w / 2, h / 2 + 54, 0xFFFF5040);
            else if (pilot && ammo <= 0 && plane.airborne() && blink) ctx.drawCenteredTextWithShadow(tr, "OUT OF AMMO", w / 2, h / 2 + 54, 0xFFFF5040);
        } else {
            ctx.drawText(tr, bombText(plane), x, y + 70, 0xFFFFC060, false);
        }

        // warnings
        if (pilot && plane.airborne()) {
            double vy = plane.getY() - plane.lastY;
            if (plane.speed() < t.stallSpeed * 1.1 && blink) {
                ctx.drawCenteredTextWithShadow(tr, "STALL", w / 2, h / 2 + 30, 0xFFFF4040);
            } else if (agl < 30 && vy < -0.45 && blink) {
                ctx.drawCenteredTextWithShadow(tr, "PULL UP", w / 2, h / 2 + 30, 0xFFFF4040);
            }
        }
        if (plane.flag(PlaneEntity.F_BURNING) && blink) {
            ctx.drawCenteredTextWithShadow(tr, plane.dead() ? "ENGINES DEAD - BAIL OUT (SHIFT)" : "FIRE ON BOARD", w / 2, h / 2 + 42, 0xFFFF8020);
        }
    }

    private static String bombText(PlaneEntity plane) {
        List<BombType> bombs = plane.bombs();
        if (bombs.isEmpty()) return "BOMB BAY EMPTY";
        Map<BombType, Integer> count = new EnumMap<>(BombType.class);
        for (BombType b : bombs) count.merge(b, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<BombType, Integer> e : count.entrySet()) {
            if (!sb.isEmpty()) sb.append("  ");
            sb.append(e.getValue()).append("x ").append(e.getKey().displayName);
        }
        return sb.toString();
    }

    private static void bar(DrawContext ctx, TextRenderer tr, int x, int y, String label, float v, int color) {
        ctx.drawText(tr, label, x, y, 0xFFC0C0C0, false);
        int bx = x + 30;
        int bw = 100;
        ctx.fill(bx, y, bx + bw, y + 8, 0xFF202020);
        ctx.fill(bx, y, bx + (int) (bw * MathHelper.clamp(v, 0.0f, 1.0f)), y + 8, color);
        ctx.drawText(tr, Math.round(v * 100) + "%", bx + bw + 4, y, 0xFFFFFFFF, false);
    }

    private static void ring(DrawContext ctx, int cx, int cy, int r, int col) {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI * 2 / 16;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            ctx.fill(px, py, px + 1, py + 1, col);
        }
        ctx.fill(cx - r - 4, cy, cx - r, cy + 1, col);
        ctx.fill(cx + r + 1, cy, cx + r + 5, cy + 1, col);
    }

    /** Reflector gunsight: a ring with a centre dot and four pips. */
    private static void gunsight(DrawContext ctx, int cx, int cy, int col) {
        int r = 12;
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI * 2 / 32;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            ctx.fill(px, py, px + 1, py + 1, col);
        }
        ctx.fill(cx, cy, cx + 1, cy + 1, col);
        ctx.fill(cx - r - 5, cy, cx - r - 1, cy + 1, col);
        ctx.fill(cx + r + 2, cy, cx + r + 6, cy + 1, col);
        ctx.fill(cx, cy - r - 5, cx + 1, cy - r - 1, col);
        ctx.fill(cx, cy + r + 2, cx + 1, cy + r + 6, col);
    }

    private static void diamond(DrawContext ctx, int cx, int cy, int r, int col) {
        for (int i = 0; i <= r; i++) {
            ctx.fill(cx - r + i, cy - i, cx - r + i + 1, cy - i + 1, col);
            ctx.fill(cx + r - i, cy - i, cx + r - i + 1, cy - i + 1, col);
            ctx.fill(cx - r + i, cy + i, cx - r + i + 1, cy + i + 1, col);
            ctx.fill(cx + r - i, cy + i, cx + r - i + 1, cy + i + 1, col);
        }
    }

    /** World point to scaled screen coordinates, or null when it is behind the camera. */
    private static int[] project(MinecraftClient mc, Vec3d p, int w, int h) {
        Camera cam = mc.gameRenderer.getCamera();
        Vec3d fwd = Vec3d.fromPolar(cam.getPitch(), cam.getYaw());
        if (p.subtract(cam.getCameraPos()).dotProduct(fwd) <= 0.5) return null;
        Vec3d ndc = mc.gameRenderer.project(p);
        if (Math.abs(ndc.x) > 1.2 || Math.abs(ndc.y) > 1.2) return null;
        return new int[]{(int) Math.round((ndc.x + 1.0) * 0.5 * w), (int) Math.round((1.0 - ndc.y) * 0.5 * h)};
    }

    /** Same ballistics as the server's bomb: gravity 0.05, drag 0.996 per tick. */
    private static Vec3d predictImpact(PlaneEntity plane, BombType type) {
        World world = plane.getEntityWorld();
        Vec3d pos = plane.toWorld(plane.type.bay.add(0.0, -0.3, 0.0));
        Vec3d vel = new Vec3d(plane.getX() - plane.lastX, plane.getY() - plane.lastY, plane.getZ() - plane.lastZ).add(0.0, -0.06, 0.0);
        for (int i = 0; i < 900; i++) {
            if (type.parachute() && i >= 30) vel = new Vec3d(vel.x * 0.93, vel.y * 0.9 - 0.05, vel.z * 0.93);
            else vel = vel.multiply(0.996).add(0.0, -0.05, 0.0);
            pos = pos.add(vel);
            int g = world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(pos.x), MathHelper.floor(pos.z));
            if (pos.y <= g) return new Vec3d(pos.x, g + 0.1, pos.z);
            if (pos.y < world.getBottomY()) return null;
        }
        return null;
    }
}
