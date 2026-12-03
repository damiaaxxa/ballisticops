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
            return;
        }
        if (item == ModItems.RADAR_JAMMER) {
            lines.add(line("Jamming radius: " + JammerBlock.RANGE + " blocks"));
            return;
        }
        if (item == ModItems.FLAK) {
            lines.add(line("Range: " + (int) FlakBlockEntity.RANGE + " blocks (aircraft only)"));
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
