package com.ballisticops.client;

import com.ballisticops.block.FlakBlockEntity;
import com.ballisticops.block.JammerBlock;
import com.ballisticops.block.RadarBlock;
import com.ballisticops.item.BombItem;
import com.ballisticops.item.PlaneItem;
import com.ballisticops.registry.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** 0.6: the reach of every device in its tooltip (detection, engagement, blast, speed...). */
public final class RangeInfo {
    private RangeInfo() {
    }

    private static Text line(String s) {
        return Text.literal(s).formatted(Formatting.AQUA);
    }

    public static void append(ItemStack stack, List<Text> lines) {
        Item item = stack.getItem();
        int radar = item == ModItems.RADAR_MK1 ? 1 : item == ModItems.RADAR_MK2 ? 2 : item == ModItems.RADAR_MK3 ? 3
                : item == ModItems.RADAR_MK4 ? 4 : item == ModItems.RADAR_MK5 ? 5 : 0;
        if (radar > 0) {
            lines.add(line("Detection range: " + RadarBlock.rangeFor(radar) + " blocks"));
            lines.add(line("Low flyers (cruise, supersonic): " + RadarBlock.lowRangeFor(radar) + " blocks, no alarm"));
            lines.add(line("Linked interceptors: " + RadarBlock.interceptRangeFor(radar) + " blocks, "
                    + Math.round(RadarBlock.hitChanceFor(radar) * 100) + "% hit chance"));
            if (radar >= 4) lines.add(line("Launch warning: " + RadarBlock.launchRangeFor(radar) + " blocks"));
            lines.add(line("Voice alert heard " + (int) com.ballisticops.util.RadarVoice.RANGE + " blocks around"));
            return;
        }
        if (item == ModItems.INTERCEPTOR_LAUNCHER) {
            lines.add(line("Needs a linked radar: fires at what it detects"));
            lines.add(line("Range: 1/4 of the radar range (150 - 750 blocks)"));
            return;
        }
        if (item == ModItems.SIREN) {
            lines.add(line("Heard up to " + (int) com.ballisticops.block.SirenBlockEntity.RANGE + " blocks away"));
            return;
        }
        if (item == ModItems.RADIO) {
            lines.add(line("Repeats the alerts of its radar anywhere"));
            return;
        }
        if (item == ModItems.RADAR_JAMMER) {
            lines.add(line("Jamming radius: " + JammerBlock.RANGE + " blocks"));
            return;
        }
        if (item == ModItems.FLAK) {
            lines.add(line("Manned gun: right click to take it"));
            lines.add(line("Time fuse up to " + (int) FlakBlockEntity.RANGE + " blocks (aircraft)"));
            return;
        }
        if (item instanceof BombItem bi) {
            lines.add(line("Blast: crater " + bi.bomb.tier.r1 + " blocks, damage zone " + bi.bomb.tier.r2 + " blocks"));
            return;
        }
        if (item instanceof PlaneItem pi) {
            lines.add(line("Top speed: " + Math.round(pi.type.maxSpeed * 20.0) + " blocks/s"));
        }
    }
}
