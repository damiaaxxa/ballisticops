package com.ballisticops.client;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.vehicle.LauncherTruckEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Tooltip lines with the main numbers of each missile and the real missile it is based on. */
public final class MissileInfo {
    private MissileInfo() {
    }

    private static String basedOn(MissileTier t) {
        return switch (t) {
            case STRIKER -> "R-17 \"Scud\"";
            case TEMPEST -> "Pershing II";
            case TITAN -> "LGM-118 Peacekeeper";
            case CLUSTER -> "MGM-140 ATACMS";
            case PERFORATOR -> "GBU-28 bunker buster";
            case NAPALM -> "incendiary rocket";
            case CRUISE -> "BGM-109 Tomahawk";
            case TACTICAL -> "9K720 Iskander";
            case ICBM -> "RT-2PM2 Topol-M";
            case THERMOBARIC -> "fuel-air explosive";
            case SUPERSONIC -> "BrahMos";
        };
    }

    public static void append(MissileTier t, List<Text> lines) {
        double topSpeed = t.profile == MissileTier.Profile.CRUISE ? t.maxSpeed : t.maxSpeed * 1.6;
        lines.add(Text.literal("Based on: " + basedOn(t)).formatted(Formatting.DARK_GRAY));
        lines.add(Text.literal("Range: " + t.range + " blocks   Top speed: Mach " + String.format("%.1f", topSpeed / ClientMissileFx.MACH1))
                .formatted(Formatting.GRAY));
        lines.add(Text.literal("Blast: crater " + t.r1 + "  damage zone " + t.r2 + "  accuracy +/-" + String.format("%.1f", t.cep))
                .formatted(Formatting.GRAY));
        String launch = t.coldLaunch() ? "cold launch" : t.profile == MissileTier.Profile.CRUISE ? "terrain-hugging cruise" : "ballistic arc";
        lines.add(Text.literal("Flight: " + launch + "   Fuel: " + t.fuel + "   Size: " + t.segments + " blocks").formatted(Formatting.GRAY));
        if (LauncherTruckEntity.canCarry(t)) lines.add(Text.literal("Fits the launcher truck").formatted(Formatting.DARK_GREEN));
    }
}
