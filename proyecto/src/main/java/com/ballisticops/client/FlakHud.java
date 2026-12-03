package com.ballisticops.client;

import com.ballisticops.block.FlakBlockEntity;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * 0.6: the gunner's display of the manned flak gun, war-game style: ring sight, compass tape, elevation scale,
 * brackets on every aircraft in view, the rangefinder lock with its lead marker, the burst point of the fuse,
 * and the fuse / reload panel.
 */
public final class FlakHud {
    private static final int AMBER = 0xE0FFC040;
    private static final int AMBER_DIM = 0x90FFC040;
    private static final int GREEN = 0xE070FF90;
    private static final int RED = 0xF0FF4030;

    private FlakHud() {
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        FlakBlockEntity flak = FlakClient.manned(mc);
        if (flak == null || mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        int cx = w / 2;
        int cy = h / 2;
        long time = mc.world.getTime();
        boolean blink = (time / 6) % 2 == 0;

        // aircraft in view: brackets with distance
        Vec3d eye = mc.gameRenderer.getCamera().getCameraPos();
        for (PlaneEntity p : mc.world.getEntitiesByClass(PlaneEntity.class, mc.player.getBoundingBox().expand(700.0),
                e -> e.isAlive() && !e.hasPassenger(mc.player))) {
            bracket(ctx, tr, mc, p, eye, w, h, p == FlakClient.lock);
        }
        for (PlaneEntity p : FarPlanes.ghosts()) bracket(ctx, tr, mc, p, eye, w, h, p == FlakClient.lock);

        // firing solution of the locked aircraft
        if (FlakClient.lock != null && FlakClient.lead != null) {
            int[] l = PlaneHud.project(mc, FlakClient.lead, w, h);
            int[] t = PlaneHud.project(mc, FlakClient.lock.getEntityPos().add(0.0, FlakClient.lock.type.axisY, 0.0), w, h);
            if (l != null) {
                if (t != null) dotted(ctx, t[0], t[1], l[0], l[1], 0x80FF4030);
                diamond(ctx, l[0], l[1], 6, blink ? RED : 0xF0FFA090);
                ctx.drawText(tr, "LEAD", l[0] + 9, l[1] - 4, RED, false);
            }
        }
        // where the shell will burst with the current fuse
        Vec3d burst = flak.clientMuzzle().add(flak.clientDir().multiply(FlakClient.fuse()));
        int[] b = PlaneHud.project(mc, burst, w, h);
        if (b != null) circle(ctx, b[0], b[1], 4, 0xB0FFFFFF);

        // ring sight
        ringSight(ctx, cx, cy);

        // compass tape
        float heading = MathHelper.wrapDegrees(mc.player.getYaw() + 180.0f);
        if (heading < 0) heading += 360.0f;
        compass(ctx, tr, cx, 8, heading);

        // elevation scale
        float elev = MathHelper.clamp(-mc.player.getPitch(), -10.0f, 90.0f);
        elevation(ctx, tr, 18, cy, elev);

        // panel
        int px = 8;
        int py = h - 86;
        ctx.fill(px - 4, py - 4, px + 156, py + 74, 0x90101410);
        ctx.drawText(tr, "FLAK GUN", px, py, AMBER, false);
        ctx.drawText(tr, (FlakClient.autoFuse ? "AUTO" : "MANUAL"), px + 108, py, FlakClient.autoFuse ? GREEN : AMBER, false);
        ctx.drawText(tr, "FUSE  " + Math.round(FlakClient.fuse()) + " m", px, py + 14, 0xFFFFFFFF, false);
        if (FlakClient.lock != null) {
            double kmh = FlakClient.lock.speed() * 20.0 / FlakClient.lock.type.scale * 3.6;
            ctx.drawText(tr, "RNG   " + Math.round(FlakClient.lockRange) + " m", px, py + 26, RED, false);
            ctx.drawText(tr, FlakClient.lock.type.displayName.toUpperCase() + "  " + Math.round(kmh) + " km/h", px, py + 38, 0xFFFFB0A0, false);
        } else {
            ctx.drawText(tr, "RNG   ---", px, py + 26, AMBER_DIM, false);
            ctx.drawText(tr, "NO TARGET", px, py + 38, AMBER_DIM, false);
        }
        long since = time - flak.lastShot();
        float ready = MathHelper.clamp(since / (float) FlakBlockEntity.RELOAD, 0.0f, 1.0f);
        ctx.drawText(tr, ready >= 1.0f ? "READY" : "LOADING", px, py + 52, ready >= 1.0f ? GREEN : AMBER, false);
        ctx.fill(px + 50, py + 53, px + 150, py + 60, 0xFF202020);
        ctx.fill(px + 50, py + 53, px + 50 + (int) (100 * ready), py + 60, ready >= 1.0f ? 0xFF50D070 : 0xFFD0A040);
        if (FlakClient.zoom > 1.2f) ctx.drawText(tr, "x" + String.format("%.1f", FlakClient.zoom), cx + 46, cy + 46, AMBER, false);
        String help = "LMB fire   RMB zoom   Wheel fuse   R auto fuse   Shift leave";
        ctx.drawTextWithShadow(tr, help, cx - tr.getWidth(help) / 2, h - 36, 0xC0D0D0D0);
    }

    private static void bracket(DrawContext ctx, TextRenderer tr, MinecraftClient mc, PlaneEntity p, Vec3d eye, int w, int h, boolean locked) {
        Vec3d c = p.getEntityPos().add(0.0, p.type.axisY, 0.0);
        int[] s = PlaneHud.project(mc, c, w, h);
        if (s == null) return;
        double d = c.distanceTo(eye);
        int r = (int) MathHelper.clamp(p.type.halfSpan * 900.0 / Math.max(d, 1.0) * FlakClient.zoom, 5, 40);
        int col = locked ? RED : (d <= FlakBlockEntity.RANGE ? AMBER : AMBER_DIM);
        int k = Math.max(3, r / 3);
        corner(ctx, s[0] - r, s[1] - r, k, k, col);
        corner(ctx, s[0] + r, s[1] - r, -k, k, col);
        corner(ctx, s[0] - r, s[1] + r, k, -k, col);
        corner(ctx, s[0] + r, s[1] + r, -k, -k, col);
        ctx.drawText(tr, Math.round(d) + "m", s[0] + r + 3, s[1] - r, col, false);
    }

    private static void corner(DrawContext ctx, int x, int y, int dx, int dy, int col) {
        ctx.fill(Math.min(x, x + dx), y, Math.max(x, x + dx) + 1, y + 1, col);
        ctx.fill(x, Math.min(y, y + dy), x + 1, Math.max(y, y + dy) + 1, col);
    }

    /** Anti-aircraft ring sight: two lead rings, a cross with a gap and the centre dot. */
    private static void ringSight(DrawContext ctx, int cx, int cy) {
        circle(ctx, cx, cy, 20, AMBER);
        circle(ctx, cx, cy, 42, AMBER_DIM);
        ctx.fill(cx - 52, cy, cx - 6, cy + 1, AMBER);
        ctx.fill(cx + 7, cy, cx + 53, cy + 1, AMBER);
        ctx.fill(cx, cy - 52, cx + 1, cy - 6, AMBER);
        ctx.fill(cx, cy + 7, cx + 1, cy + 53, AMBER);
        ctx.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
        for (int i = -40; i <= 40; i += 10) {
            if (i == 0) continue;
            ctx.fill(cx + i, cy - 2, cx + i + 1, cy + 3, AMBER_DIM);
            ctx.fill(cx - 2, cy + i, cx + 3, cy + i + 1, AMBER_DIM);
        }
    }

    private static void compass(DrawContext ctx, TextRenderer tr, int cx, int y, float heading) {
        int half = 110;
        ctx.fill(cx - half - 4, y - 3, cx + half + 4, y + 20, 0x80101410);
        for (int ia = (int) Math.ceil(heading - 60.0f); ia <= (int) Math.floor(heading + 60.0f); ia++) {
            int m = Math.floorMod(ia, 360);
            int x = cx + (int) ((ia - heading) * half / 60.0f);
            if (x < cx - half || x > cx + half) continue;
            if (m % 10 == 0) ctx.fill(x, y + 10, x + 1, y + (m % 30 == 0 ? 17 : 14), AMBER);
            if (m % 30 == 0) {
                String label = switch (m) {
                    case 0 -> "N";
                    case 90 -> "E";
                    case 180 -> "S";
                    case 270 -> "W";
                    default -> String.valueOf(m);
                };
                ctx.drawText(tr, label, x - tr.getWidth(label) / 2, y, AMBER, false);
            }
        }
        ctx.fill(cx, y + 9, cx + 1, y + 20, 0xFFFFFFFF);
        String hd = String.format("%03d", Math.round(heading) % 360);
        ctx.drawText(tr, hd, cx - tr.getWidth(hd) / 2, y + 22, 0xFFFFFFFF, false);
    }

    private static void elevation(DrawContext ctx, TextRenderer tr, int x, int cy, float elev) {
        int top = cy - 90;
        int bottom = cy + 90;
        ctx.fill(x - 4, top - 6, x + 34, bottom + 6, 0x80101410);
        ctx.fill(x + 6, top, x + 7, bottom, AMBER_DIM);
        for (int e = 0; e <= 90; e += 10) {
            int y = bottom - (int) ((e + 10) / 100.0f * (bottom - top));
            ctx.fill(x + 3, y, x + 10, y + 1, AMBER);
            ctx.drawText(tr, String.valueOf(e), x + 13, y - 4, AMBER_DIM, false);
        }
        int y = bottom - (int) ((elev + 10) / 100.0f * (bottom - top));
        ctx.fill(x, y - 1, x + 12, y + 2, 0xFFFFFFFF);
    }

    private static void circle(DrawContext ctx, int cx, int cy, int r, int col) {
        int n = Math.max(16, r * 3);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            ctx.fill(px, py, px + 1, py + 1, col);
        }
    }

    private static void diamond(DrawContext ctx, int cx, int cy, int r, int col) {
        for (int i = -r; i <= r; i++) {
            int k = r - Math.abs(i);
            ctx.fill(cx + i, cy - k, cx + i + 1, cy - k + 1, col);
            ctx.fill(cx + i, cy + k, cx + i + 1, cy + k + 1, col);
        }
    }

    private static void dotted(DrawContext ctx, int x0, int y0, int x1, int y1, int col) {
        int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / 3;
        for (int i = 0; i <= n; i++) {
            int x = x0 + (x1 - x0) * i / Math.max(1, n);
            int y = y0 + (y1 - y0) * i / Math.max(1, n);
            ctx.fill(x, y, x + 1, y + 1, col);
        }
    }
}
