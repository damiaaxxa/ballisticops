package com.ballisticops.client;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.network.TruckActionPayload;
import com.ballisticops.network.TruckDataPayload;
import com.ballisticops.vehicle.LauncherTruckEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Launch panel of the launcher truck: target, erector and fire controls. */
public class TruckScreen extends Screen {
    private static final String[] STATES = {"STOWED - ready to drive", "DEPLOYING LEGS", "RAISING MISSILE", "READY TO FIRE",
            "COUNTDOWN", "LOWERING", "RETRACTING LEGS"};
    private TruckDataPayload data;
    private int px, py, pw, ph;
    private TextFieldWidget fieldX;
    private TextFieldWidget fieldZ;

    public TruckScreen(TruckDataPayload data) {
        super(Text.literal("Launcher Truck"));
        this.data = data;
    }

    public int entityId() {
        return data.entityId();
    }

    public void update(TruckDataPayload d) {
        this.data = d;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // keep the world visible behind the panel
    }

    @Override
    protected void init() {
        pw = Math.min(this.width - 20, 300);
        ph = 176;
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        fieldX = field(px + 30, data.hasTarget() ? String.valueOf(data.target().getX()) : "");
        fieldZ = field(px + 120, data.hasTarget() ? String.valueOf(data.target().getZ()) : "");
        addDrawableChild(ButtonWidget.builder(Text.literal("SET TARGET"), b -> setTarget())
                .dimensions(px + 200, py + 72, pw - 208, 16).build());
        int bw = (pw - 24) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("DEPLOY / RAISE"), b -> send(TruckActionPayload.DEPLOY, 0, 0))
                .dimensions(px + 8, py + 98, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("LOWER / ABORT"), b -> send(TruckActionPayload.LOWER, 0, 0))
                .dimensions(px + 16 + bw, py + 98, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("FIRE"), b -> {
                    // use whatever coordinates are typed in, even if SET TARGET wasn't pressed
                    setTarget();
                    send(TruckActionPayload.LAUNCH, 0, 0);
                })
                .dimensions(px + 8, py + 122, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("UNLOAD MISSILE"), b -> send(TruckActionPayload.UNLOAD, 0, 0))
                .dimensions(px + 16 + bw, py + 122, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("CLOSE"), b -> close())
                .dimensions(px + pw - 70, py + ph - 24, 62, 16).build());
    }

    private TextFieldWidget field(int x, String value) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, x, py + 72, 70, 16, Text.literal("coordinate"));
        f.setMaxLength(9);
        f.setTextPredicate(s -> s.matches("-?\\d{0,8}"));
        f.setText(value);
        addDrawableChild(f);
        return f;
    }

    private void setTarget() {
        try {
            int x = Integer.parseInt(fieldX.getText().trim());
            int z = Integer.parseInt(fieldZ.getText().trim());
            send(TruckActionPayload.SET_TARGET, x, z);
        } catch (NumberFormatException ignored) {
            // empty or incomplete field
        }
    }

    private void send(int action, int x, int z) {
        ClientPlayNetworking.send(new TruckActionPayload(data.entityId(), action, x, z));
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        c.fill(px + 4, py + 4, px + pw + 4, py + ph + 4, 0x60000000);
        c.fill(px, py, px + pw, py + ph, 0xF0141A12);
        c.fill(px, py, px + pw, py + 14, 0xFF3A4A28);
        c.drawText(textRenderer, "MOBILE LAUNCHER  -  LAUNCH PANEL", px + 6, py + 3, 0xFFEFF5E0, false);
        MissileTier t = MissileTier.byIndex(data.tier());
        String payload = t == null ? "EMPTY (right-click the truck with a missile)" : t.displayName.toUpperCase();
        int st = Math.max(0, Math.min(STATES.length - 1, data.state()));
        c.drawText(textRenderer, "PAYLOAD: " + payload, px + 8, py + 22, t == null ? 0xFFB0B0A0 : 0xFFE8F0D0, false);
        int stColor = data.state() == LauncherTruckEntity.READY ? 0xFF7FE07F : data.state() == LauncherTruckEntity.COUNTDOWN ? 0xFFFF6040 : 0xFFE8D070;
        c.drawText(textRenderer, "STATUS:  " + STATES[st], px + 8, py + 34, stColor, false);
        String tgt;
        if (data.hasTarget()) {
            double dist = Math.hypot(data.target().getX() - data.x(), data.target().getZ() - data.z());
            String range = t == null ? "" : (dist > t.range ? "  OUT OF RANGE (" + t.range + ")" : "  in range");
            tgt = data.target().getX() + " " + data.target().getY() + " " + data.target().getZ() + "  (" + (int) dist + " blocks)" + range;
        } else {
            tgt = "not set";
        }
        c.drawText(textRenderer, "TARGET:  " + tgt, px + 8, py + 46, 0xFFC8D8B8, false);
        c.drawText(textRenderer, "X", px + 20, py + 76, 0xFFC8D8B8, false);
        c.drawText(textRenderer, "Z", px + 110, py + 76, 0xFFC8D8B8, false);
        c.drawText(textRenderer, "Park, get out, DEPLOY, then FIRE. Sneak + hit the truck to pick it up.", px + 8, py + 148,
                0xFF8A9A80, false);
        super.render(c, mouseX, mouseY, delta);
    }
}
