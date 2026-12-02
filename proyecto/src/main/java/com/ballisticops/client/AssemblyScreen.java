package com.ballisticops.client;

import com.ballisticops.screen.AssemblyScreenHandler;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

public class AssemblyScreen extends HandledScreen<AssemblyScreenHandler> {
    public AssemblyScreen(AssemblyScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 176;
        this.backgroundHeight = 166;
    }

    @Override
    protected void drawBackground(DrawContext c, float deltaTicks, int mouseX, int mouseY) {
        int x = this.x;
        int y = this.y;
        c.fill(x, y, x + backgroundWidth, y + backgroundHeight, 0xFF1B2128);
        c.fill(x + 1, y + 1, x + backgroundWidth - 1, y + 76, 0xFF222B34);
        for (int gx = x + 4; gx < x + backgroundWidth - 4; gx += 10) c.fill(gx, y + 1, gx + 1, y + 76, 0x14FFFFFF);
        for (int gy = y + 4; gy < y + 76; gy += 10) c.fill(x + 1, gy, x + backgroundWidth - 1, gy + 1, 0x14FFFFFF);
        c.fill(x, y, x + backgroundWidth, y + 1, 0xFF4A5868);
        c.fill(x, y + backgroundHeight - 1, x + backgroundWidth, y + backgroundHeight, 0xFF0C0F12);

        for (Slot s : this.handler.slots) {
            int sx = x + s.x - 1;
            int sy = y + s.y - 1;
            c.fill(sx, sy, sx + 18, sy + 18, 0xFF0E1217);
            c.fill(sx, sy, sx + 18, sy + 1, 0xFF06080A);
            c.fill(sx, sy, sx + 1, sy + 18, 0xFF06080A);
            c.fill(sx + 17, sy, sx + 18, sy + 18, 0xFF3A4654);
            c.fill(sx, sy + 17, sx + 18, sy + 18, 0xFF3A4654);
        }
        Slot upgrade = this.handler.slots.get(AssemblyScreenHandler.UPGRADE);
        int ux = x + upgrade.x;
        int uy = y + upgrade.y;
        c.fill(ux + 5, uy + 7, ux + 11, uy + 13, 0xFF6B7480);
        c.fill(ux + 6, uy + 3, ux + 7, uy + 7, 0xFF6B7480);
        c.fill(ux + 9, uy + 3, ux + 10, uy + 7, 0xFF6B7480);
        c.fill(ux + 6, uy + 3, ux + 10, uy + 4, 0xFF6B7480);

        Slot out = this.handler.slots.get(AssemblyScreenHandler.OUTPUT);
        int ax = x + 118;
        int ay = y + out.y + 6;
        c.fill(ax, ay, ax + 14, ay + 4, 0xFF39C0FF);
        c.fill(ax + 14, ay - 2, ax + 16, ay + 6, 0xFF39C0FF);
        c.fill(ax + 16, ay, ax + 18, ay + 4, 0xFF39C0FF);
    }

    @Override
    protected void drawForeground(DrawContext c, int mouseX, int mouseY) {
        c.drawText(textRenderer, title, titleX, titleY, 0xFFE8EEF5, false);
        c.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY, 0xFFB8C4D0, false);
        c.drawText(textRenderer, "Frame", 8, 34, 0xFF8FA3B8, false);
        c.drawText(textRenderer, "Eng.", 8, 60, 0xFF8FA3B8, false);
        c.drawText(textRenderer, "Chip", 80, 18, 0xFF8FA3B8, false);
        c.drawText(textRenderer, "Head", 80, 60, 0xFF8FA3B8, false);
        c.drawText(textRenderer, "Tune", 94, 54, 0xFF6B7480, false);
        int engines = this.handler.requiredEngines();
        if (engines > 0) c.drawText(textRenderer, "x" + engines, 44, 56, 0xFFF2C14E, false);
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta);
        this.drawMouseoverTooltip(c, mouseX, mouseY);
    }
}
