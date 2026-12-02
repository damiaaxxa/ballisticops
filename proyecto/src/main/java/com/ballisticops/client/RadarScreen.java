package com.ballisticops.client;

import com.ballisticops.network.RadarActionPayload;
import com.ballisticops.network.RadarDataPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Radar console: sweep scope, contacts, power and voice-warning settings. */
public class RadarScreen extends Screen {
    private static final String[] VOICES = {"MALE", "FEMALE", "NEUTRAL"};
    private RadarDataPayload data;
    private int ticks;
    private int px, py, pw, ph;
    private ButtonWidget powerButton;
    private ButtonWidget voiceButton;
    private ButtonWidget voiceTypeButton;

    public RadarScreen(RadarDataPayload data) {
        super(Text.literal("Radar"));
        this.data = data;
    }

    public BlockPos getRadarPos() {
        return data.pos();
    }

    public void update(RadarDataPayload d) {
        this.data = d;
        refreshLabels();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // World stays visible behind the console.
    }

    @Override
    protected void init() {
        pw = Math.min(this.width - 20, 320);
        ph = 190;
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        int bx = px + pw - 118;
        int bw = 110;
        powerButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> send(RadarActionPayload.TOGGLE_POWER))
                .dimensions(bx, py + 92, bw, 18).build());
        voiceButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> send(RadarActionPayload.TOGGLE_VOICE))
                .dimensions(bx, py + 114, bw, 18).build());
        voiceTypeButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> send(RadarActionPayload.NEXT_VOICE))
                .dimensions(bx, py + 136, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("TEST VOICE"), b -> send(RadarActionPayload.TEST_VOICE))
                .dimensions(bx, py + 158, bw, 18).build());
        refreshLabels();
    }

    private void refreshLabels() {
        if (powerButton == null) return;
        powerButton.setMessage(Text.literal(data.enabled() ? "POWER: ON" : "POWER: OFF"));
        voiceButton.setMessage(Text.literal(data.voiceOn() ? "VOICE ALERT: ON" : "VOICE ALERT: OFF"));
        voiceTypeButton.setMessage(Text.literal("VOICE: " + VOICES[Math.floorMod(data.voice(), 3)]));
    }

    private void send(int action) {
        ClientPlayNetworking.send(new RadarActionPayload(data.pos(), action));
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        if (ticks % 10 == 0) send(RadarActionPayload.REFRESH);
        if (this.client != null && this.client.player != null
                && this.client.player.squaredDistanceTo(Vec3d.ofCenter(data.pos())) > 100) this.close();
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        c.fill(px + 4, py + 4, px + pw + 4, py + ph + 4, 0x60000000);
        c.fill(px, py, px + pw, py + ph, 0xF0101A14);
        border(c, px, py, pw, ph, 0xFF2E5A3C);
        c.fill(px, py, px + pw, py + 14, 0xFF1E4A2C);
        c.drawText(textRenderer, "RADAR MK " + roman(data.tier()) + "  -  " + data.range() + " m RANGE", px + 6, py + 3, 0xFFE8FFE8, false);

        int r = 78;
        int ox = px + 10 + r;
        int oy = py + 20 + r;
        drawScope(c, ox, oy, r);

        int tx = px + pw - 118;
        int ty = py + 22;
        String status = !data.enabled() ? "OFFLINE" : data.jammed() ? "JAMMED" : data.alert() ? "MISSILE DETECTED" : "SCANNING";
        int sc = !data.enabled() ? 0xFF808080 : data.jammed() ? ((ticks / 4) % 2 == 0 ? 0xFFF2C14E : 0xFF8A6A20)
                : data.alert() ? ((ticks / 6) % 2 == 0 ? 0xFFFF4040 : 0xFFB02020) : 0xFF4CD97B;
        c.drawText(textRenderer, "STATUS", tx, ty, 0xFF7FC99A, false);
        c.drawText(textRenderer, status, tx, ty + 10, sc, false);
        c.drawText(textRenderer, "CONTACTS: " + data.blips().size(), tx, ty + 26, 0xFFE8FFE8, false);
        c.drawText(textRenderer, "SIRENS:   " + data.sirens(), tx, ty + 38, 0xFFB8D4C0, false);
        c.drawText(textRenderer, "LAUNCHERS: " + data.defenses(), tx, ty + 50, 0xFFB8D4C0, false);
        super.render(c, mouseX, mouseY, delta);
    }

    private void drawScope(DrawContext c, int ox, int oy, int r) {
        c.fill(ox - r, oy - r, ox + r, oy + r, 0x00000000);
        for (int ring = 1; ring <= 4; ring++) circle(c, ox, oy, r * ring / 4, 0x802E8A50);
        c.fill(ox - r, oy, ox + r, oy + 1, 0x402E8A50);
        c.fill(ox, oy - r, ox + 1, oy + r, 0x402E8A50);
        if (data.enabled()) {
            double ang = ticks * 0.12;
            for (int k = 0; k < 10; k++) {
                double a = ang - k * 0.05;
                int alpha = 220 - k * 20;
                for (int i = 4; i < r; i += 2) {
                    int x = ox + (int) (Math.cos(a) * i);
                    int y = oy + (int) (Math.sin(a) * i);
                    c.fill(x, y, x + 1, y + 1, (alpha << 24) | 0x4CD97B);
                }
            }
            double scale = r / (double) Math.max(1, data.range());
            for (Vec3d b : data.blips()) {
                int x = ox + (int) ((b.x - data.pos().getX()) * scale);
                int y = oy + (int) ((b.z - data.pos().getZ()) * scale);
                if ((x - ox) * (x - ox) + (y - oy) * (y - oy) > r * r) continue;
                int col = (ticks / 5) % 2 == 0 ? 0xFFFF4040 : 0xFFFFA0A0;
                c.fill(x - 2, y - 2, x + 2, y + 2, col);
            }
        }
        if (data.enabled() && data.jammed()) {
            java.util.Random rng = new java.util.Random(ticks * 31L);
            for (int i = 0; i < 260; i++) {
                double a = rng.nextDouble() * Math.PI * 2;
                double d = Math.sqrt(rng.nextDouble()) * r;
                int x = ox + (int) (Math.cos(a) * d);
                int y = oy + (int) (Math.sin(a) * d);
                int g = 80 + rng.nextInt(150);
                c.fill(x, y, x + 1 + rng.nextInt(2), y + 1, 0xC0000000 | (g << 16) | (g << 8) | (g / 2));
            }
        }
        c.fill(ox - 1, oy - 1, ox + 2, oy + 2, 0xFFE8FFE8);
    }

    private static void circle(DrawContext c, int ox, int oy, int r, int color) {
        int steps = Math.max(24, r * 4);
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            int x = ox + (int) Math.round(Math.cos(a) * r);
            int y = oy + (int) Math.round(Math.sin(a) * r);
            c.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void border(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x, y, x + w, y + 1, color);
        c.fill(x, y + h - 1, x + w, y + h, color);
        c.fill(x, y, x + 1, y + h, color);
        c.fill(x + w - 1, y, x + w, y + h, color);
    }

    static String roman(int t) {
        return switch (t) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> "V";
        };
    }
}
